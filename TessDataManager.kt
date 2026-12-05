package com.medad.reader.ocr

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class OcrModelInfo(
    val isAvailable: Boolean,
    val dataRootPath: String,
    val modelFilePath: String,
    val modelSizeBytes: Long,
    val engineName: String = "Tesseract4Android (Tesseract 5.5.1)",
    val modelName: String = "ara.traineddata (tessdata_fast)",
    val licenseName: String = "Apache License 2.0"
)

class TessDataManager(private val context: Context) {

    private val tesseractDir: File
        get() = File(context.filesDir, "tesseract")

    private val tessDataDir: File
        get() = File(tesseractDir, "tessdata")

    private val araModelFile: File
        get() = File(tessDataDir, "ara.traineddata")

    suspend fun ensureArabicModelReady(): Boolean = withContext(Dispatchers.IO) {
        if (araModelFile.exists() && araModelFile.length() > 100_000L) {
            return@withContext true
        }
        return@withContext try {
            tessDataDir.mkdirs()
            context.assets.open("tessdata/ara.traineddata").use { input ->
                araModelFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            araModelFile.exists() && araModelFile.length() > 100_000L
        } catch (_: Exception) {
            false
        }
    }

    suspend fun importModelFromUri(uri: Uri): Result<Long> = withContext(Dispatchers.IO) {
        return@withContext try {
            tessDataDir.mkdirs()
            val tempFile = File(tessDataDir, "ara.traineddata.tmp")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("تعذّر فتح ملف النموذج."))

            if (tempFile.length() < 100_000L) {
                tempFile.delete()
                return@withContext Result.failure(IllegalArgumentException("الملف المختار صغير جداً ولا يبدو نموذج traineddata صالحاً."))
            }
            if (araModelFile.exists()) araModelFile.delete()
            tempFile.renameTo(araModelFile)
            Result.success(araModelFile.length())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getModelInfo(): OcrModelInfo {
        val exists = araModelFile.exists() && araModelFile.length() > 100_000L
        return OcrModelInfo(
            isAvailable = exists,
            dataRootPath = tesseractDir.absolutePath,
            modelFilePath = araModelFile.absolutePath,
            modelSizeBytes = if (exists) araModelFile.length() else 0L
        )
    }
}
