package com.medad.reader.engine.text

import android.content.Context
import android.net.Uri
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.engine.common.DocumentEngine
import com.medad.reader.engine.common.DocumentOpenResult
import com.medad.reader.engine.common.RenderedPage
import com.medad.reader.engine.common.StyledParagraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure Kotlin best-effort text extractor for legacy binary .doc (Word 97-2003 OLE2) files.
 * Avoids desktop-only Apache POI / java.awt dependencies on Android while providing a safe fallback.
 */
class DocLegacyDocumentEngine(
    private val context: Context,
    private val uri: Uri
) : DocumentEngine {

    override val format: DocumentFormat = DocumentFormat.DOC
    private var pages: List<List<StyledParagraph>> = emptyList()
    private val warningText =
        "تنبيه: ملفات DOC الثنائية القديمة تُقرأ عبر مستخرج نصي محلي متوافق مع أندرويد؛ قد لا يظهر التنسيق مطابقاً لـ Microsoft Word."

    override suspend fun open(password: String?): DocumentOpenResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext DocumentOpenResult.Error("تعذّر فتح ملف DOC.", isPermissionError = true)

            val extracted = extractReadableRuns(bytes)
            val lines = TextEncodingHelper.paginateText(extracted)
            pages = lines.map { pageLines ->
                pageLines.map { StyledParagraph(text = it, isRtl = true) }
            }
            DocumentOpenResult.Success(pageCount = pages.size, warningMessage = warningText)
        } catch (_: SecurityException) {
            DocumentOpenResult.Error("تم فقدان صلاحية الوصول إلى الملف.", isPermissionError = true)
        } catch (e: Exception) {
            DocumentOpenResult.Error(e.message ?: "تعذّر قراءة ملف DOC.")
        }
    }

    private fun extractReadableRuns(bytes: ByteArray): String {
        val runs = mutableListOf<String>()
        val current = StringBuilder()

        // Scan UTF-16LE sequences common in Word97-2003 WordDocument streams
        var i = 0
        while (i + 1 < bytes.size) {
            val low = bytes[i].toInt() and 0xFF
            val high = bytes[i + 1].toInt() and 0xFF
            val code = (high shl 8) or low
            val ch = code.toChar()
            val isReadable = ch in '\u0600'..'\u06FF' ||
                ch in '\u0750'..'\u077F' ||
                ch in '\uFB50'..'\uFDFF' ||
                ch in '\uFE70'..'\uFEFF' ||
                ch in ' '..'~' ||
                ch == '\n' || ch == '\r' || ch == '\t'
            if (isReadable) {
                current.append(if (ch == '\r') '\n' else ch)
                i += 2
            } else {
                if (current.length >= 12) {
                    val cleaned = current.toString().trim()
                    if (cleaned.any { it.isLetter() }) {
                        runs.add(cleaned)
                    }
                }
                current.clear()
                i += 2
            }
        }
        if (current.length >= 12) {
            runs.add(current.toString().trim())
        }

        val combined = runs.joinToString("\n\n")
        return combined.ifBlank {
            "تعذّر استخراج نص مقروء من هذا الملف الثنائي القديم (.doc). يُنصح بتحويله إلى DOCX أو PDF."
        }
    }

    override suspend fun getPageCount(): Int = pages.size.coerceAtLeast(1)

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage {
        val list = pages.getOrElse(pageIndex) { emptyList() }
        return RenderedPage.TextPage(
            pageIndex = pageIndex,
            paragraphs = list,
            plainText = list.joinToString("\n") { it.text },
            unsupportedWarning = if (pageIndex == 0) warningText else null
        )
    }

    override suspend fun extractPageText(pageIndex: Int): String =
        pages.getOrElse(pageIndex) { emptyList() }.joinToString("\n") { it.text }

    override suspend fun close() {
        pages = emptyList()
    }
}
