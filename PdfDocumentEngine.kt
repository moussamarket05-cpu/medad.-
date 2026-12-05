package com.medad.reader.engine.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.engine.common.DocumentEngine
import com.medad.reader.engine.common.DocumentOpenResult
import com.medad.reader.engine.common.RenderedPage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.PDFRenderer as PdfBoxRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class PdfDocumentEngine(
    private val context: Context,
    private val uri: Uri
) : DocumentEngine {

    override val format: DocumentFormat = DocumentFormat.PDF

    private val mutex = Mutex()
    private var pfd: ParcelFileDescriptor? = null
    private var nativeRenderer: PdfRenderer? = null
    private var pdDocument: PDDocument? = null
    private var pdfBoxRenderer: PdfBoxRenderer? = null
    private var isPasswordProtectedMode = false
    private var cachedPageCount = 0

    // Bounded LRU cache in KiB (~24 MiB max) so large PDFs never OOM
    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 10L).toInt().coerceIn(8192, 32768)
    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val textCache = mutableMapOf<Int, String>()

    override suspend fun open(password: String?): DocumentOpenResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
            try {
                // First try loading with PDFBox to inspect encryption and enable text extraction
                val loadedPdDoc = context.contentResolver.openInputStream(uri)?.use { stream ->
                    if (password != null) PDDocument.load(stream, password) else PDDocument.load(stream)
                } ?: return@withLock DocumentOpenResult.Error("تعذّر فتح ملف PDF.", isPermissionError = true)

                pdDocument = loadedPdDoc
                cachedPageCount = loadedPdDoc.numberOfPages.coerceAtLeast(1)

                if (password != null || loadedPdDoc.isEncrypted) {
                    isPasswordProtectedMode = true
                    pdfBoxRenderer = PdfBoxRenderer(loadedPdDoc)
                } else {
                    val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                    if (descriptor != null) {
                        pfd = descriptor
                        try {
                            nativeRenderer = PdfRenderer(descriptor)
                            cachedPageCount = nativeRenderer?.pageCount ?: cachedPageCount
                            isPasswordProtectedMode = false
                        } catch (_: SecurityException) {
                            // Encrypted with empty owner password or restricted; use PDFBox renderer
                            isPasswordProtectedMode = true
                            pdfBoxRenderer = PdfBoxRenderer(loadedPdDoc)
                        }
                    } else {
                        isPasswordProtectedMode = true
                        pdfBoxRenderer = PdfBoxRenderer(loadedPdDoc)
                    }
                }

                DocumentOpenResult.Success(pageCount = cachedPageCount)
            } catch (_: InvalidPasswordException) {
                closeInternal()
                DocumentOpenResult.PasswordRequired(isRetryAfterWrongPassword = password != null)
            } catch (_: SecurityException) {
                closeInternal()
                DocumentOpenResult.Error("تم فقدان صلاحية الوصول إلى ملف PDF.", isPermissionError = true)
            } catch (e: Exception) {
                closeInternal()
                DocumentOpenResult.Error(e.message ?: "تعذّر فتح ملف PDF.")
            }
        }
    }

    override suspend fun getPageCount(): Int = cachedPageCount

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage = withContext(Dispatchers.IO) {
        mutex.withLock {
            val safeWidth = targetWidthPx.coerceIn(320, 2200)
            val cacheKey = "${pageIndex}_$safeWidth"
            val cached = bitmapCache.get(cacheKey)
            val text = extractPageTextLocked(pageIndex)
            val isScanned = text.isBlank()

            if (cached != null && !cached.isRecycled) {
                return@withLock RenderedPage.BitmapPage(
                    pageIndex = pageIndex,
                    bitmap = cached,
                    widthPx = cached.width,
                    heightPx = cached.height,
                    extractedText = text.ifBlank { null },
                    isScannedWithoutText = isScanned
                )
            }

            val bitmap = if (!isPasswordProtectedMode && nativeRenderer != null) {
                renderWithNative(pageIndex, safeWidth)
            } else {
                renderWithPdfBox(pageIndex, safeWidth)
            }

            bitmapCache.put(cacheKey, bitmap)
            RenderedPage.BitmapPage(
                pageIndex = pageIndex,
                bitmap = bitmap,
                widthPx = bitmap.width,
                heightPx = bitmap.height,
                extractedText = text.ifBlank { null },
                isScannedWithoutText = isScanned
            )
        }
    }

    suspend fun renderForOcr(pageIndex: Int): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if (!isPasswordProtectedMode && nativeRenderer != null) {
                    renderWithNative(pageIndex, 1600)
                } else {
                    renderWithPdfBox(pageIndex, 1600)
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun renderWithNative(pageIndex: Int, targetWidthPx: Int): Bitmap {
        val renderer = nativeRenderer ?: throw IllegalStateException("PdfRenderer not initialized")
        val page = renderer.openPage(pageIndex)
        return page.use {
            val aspect = if (it.width > 0) it.height.toFloat() / it.width.toFloat() else 1.414f
            val width = targetWidthPx
            val height = (width * aspect).toInt().coerceIn(200, 4096)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            it.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }

    private fun renderWithPdfBox(pageIndex: Int, targetWidthPx: Int): Bitmap {
        val renderer = pdfBoxRenderer ?: throw IllegalStateException("PDFBox renderer not initialized")
        val scale = (targetWidthPx / 600f).coerceIn(1.0f, 2.5f)
        return renderer.renderImage(pageIndex, scale)
    }

    override suspend fun extractPageText(pageIndex: Int): String = withContext(Dispatchers.IO) {
        mutex.withLock {
            extractPageTextLocked(pageIndex)
        }
    }

    private fun extractPageTextLocked(pageIndex: Int): String {
        textCache[pageIndex]?.let { return it }
        val doc = pdDocument ?: return ""
        if (pageIndex < 0 || pageIndex >= doc.numberOfPages) return ""
        return try {
            val stripper = PDFTextStripper().apply {
                startPage = pageIndex + 1
                endPage = pageIndex + 1
                sortByPosition = true
            }
            val extracted = stripper.getText(doc)?.trim() ?: ""
            textCache[pageIndex] = extracted
            extracted
        } catch (_: Exception) {
            ""
        }
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
        }
    }

    private fun closeInternal() {
        bitmapCache.evictAll()
        textCache.clear()
        runCatching { nativeRenderer?.close() }
        nativeRenderer = null
        runCatching { pfd?.close() }
        pfd = null
        runCatching { pdDocument?.close() }
        pdDocument = null
        pdfBoxRenderer = null
        isPasswordProtectedMode = false
    }
}
