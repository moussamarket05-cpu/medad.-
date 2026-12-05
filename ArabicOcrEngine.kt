package com.medad.reader.ocr

import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

sealed class OcrState {
    data object Idle : OcrState()
    data class Running(val currentPage: Int, val totalPages: Int, val completedPages: Int) : OcrState()
    data class Completed(val processedPages: Int) : OcrState()
    data object Cancelled : OcrState()
    data class Failed(val message: String) : OcrState()
}

interface OcrBitmapRecognizer {
    suspend fun init(dataPath: String, language: String): Boolean
    suspend fun recognize(bitmap: Bitmap): String
    fun requestStop()
    fun release()
}

class TesseractBitmapRecognizer : OcrBitmapRecognizer {
    private var api: TessBaseAPI? = null

    override suspend fun init(dataPath: String, language: String): Boolean = withContext(Dispatchers.IO) {
        release()
        val instance = TessBaseAPI()
        val ok = instance.init(dataPath, language)
        if (ok) {
            // Preserve Arabic + Latin mixed text and standard page segmentation
            instance.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            api = instance
            true
        } else {
            instance.recycle()
            false
        }
    }

    override suspend fun recognize(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val instance = api ?: throw IllegalStateException("محرك التعرف الضوئي غير مهيأ.")
        instance.setImage(bitmap)
        instance.utF8Text?.trim() ?: ""
    }

    override fun requestStop() {
        runCatching { api?.stop() }
    }

    override fun release() {
        runCatching { api?.recycle() }
        api = null
    }
}

class ArabicOcrProcessor(
    private val tessDataManager: TessDataManager,
    private val recognizer: OcrBitmapRecognizer = TesseractBitmapRecognizer()
) {
    private val _state = MutableStateFlow<OcrState>(OcrState.Idle)
    val state: StateFlow<OcrState> = _state.asStateFlow()

    @Volatile
    private var cancelRequested = false

    fun cancel() {
        cancelRequested = true
        recognizer.requestStop()
    }

    fun resetState() {
        cancelRequested = false
        _state.value = OcrState.Idle
    }

    suspend fun processPages(
        pageIndices: List<Int>,
        renderPageBitmap: suspend (Int) -> Bitmap?,
        onPageRecognized: suspend (pageIndex: Int, text: String) -> Unit
    ): OcrState = withContext(Dispatchers.IO) {
        if (pageIndices.isEmpty()) {
            val done = OcrState.Completed(0)
            _state.value = done
            return@withContext done
        }

        cancelRequested = false
        val ready = tessDataManager.ensureArabicModelReady()
        if (!ready) {
            val err = OcrState.Failed("ملف اللغة العربية (ara.traineddata) غير متوفر محلياً. يمكنك استيراده من الإعدادات.")
            _state.value = err
            return@withContext err
        }

        val info = tessDataManager.getModelInfo()
        val initialized = try {
            recognizer.init(info.dataRootPath, "ara")
        } catch (e: Exception) {
            false
        }

        if (!initialized) {
            val err = OcrState.Failed("تعذّر تهيئة محرك Tesseract للغة العربية.")
            _state.value = err
            return@withContext err
        }

        var processed = 0
        try {
            val total = pageIndices.size
            for ((idx, pageIndex) in pageIndices.withIndex()) {
                coroutineContext.ensureActive()
                if (cancelRequested) {
                    val cancelled = OcrState.Cancelled
                    _state.value = cancelled
                    return@withContext cancelled
                }

                _state.value = OcrState.Running(
                    currentPage = pageIndex + 1,
                    totalPages = total,
                    completedPages = idx
                )

                val bitmap = renderPageBitmap(pageIndex)
                if (bitmap != null) {
                    try {
                        val recognized = recognizer.recognize(bitmap)
                        if (recognized.isNotBlank()) {
                            onPageRecognized(pageIndex, recognized)
                        }
                        processed++
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                }
            }
            val completed = OcrState.Completed(processed)
            _state.value = completed
            completed
        } catch (_: CancellationException) {
            val cancelled = OcrState.Cancelled
            _state.value = cancelled
            cancelled
        } catch (e: Exception) {
            val failed = OcrState.Failed(e.message ?: "حدث خطأ أثناء التعرف الضوئي على النص.")
            _state.value = failed
            failed
        } finally {
            recognizer.release()
        }
    }
}
