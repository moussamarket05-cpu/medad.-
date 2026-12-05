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
import java.nio.charset.Charset

object TextEncodingHelper {
    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        // Heuristic: if UTF-8 produces replacement chars, fallback to Windows-1256 (common Arabic legacy encoding)
        return if (utf8.contains('\uFFFD')) {
            runCatching { String(bytes, Charset.forName("windows-1256")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }

    fun paginateText(fullText: String, charsPerPage: Int = 2400): List<List<String>> {
        val normalized = fullText.replace("\r\n", "\n").replace("\r", "\n")
        val paragraphs = normalized.split("\n").map { it.trimEnd() }
        val pages = mutableListOf<List<String>>()
        var currentList = mutableListOf<String>()
        var currentChars = 0

        for (para in paragraphs) {
            if (currentChars + para.length > charsPerPage && currentList.isNotEmpty()) {
                pages.add(currentList)
                currentList = mutableListOf()
                currentChars = 0
            }
            currentList.add(para)
            currentChars += para.length + 1
        }
        if (currentList.isNotEmpty()) {
            pages.add(currentList)
        }
        if (pages.isEmpty()) {
            pages.add(listOf(""))
        }
        return pages
    }
}

class TxtDocumentEngine(
    private val context: Context,
    private val uri: Uri
) : DocumentEngine {

    override val format: DocumentFormat = DocumentFormat.TXT
    private var pages: List<List<String>> = emptyList()

    override suspend fun open(password: String?): DocumentOpenResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext DocumentOpenResult.Error("تعذّر فتح الملف النصي.", isPermissionError = true)
            val text = TextEncodingHelper.decodeBytes(bytes)
            pages = TextEncodingHelper.paginateText(text)
            DocumentOpenResult.Success(pageCount = pages.size)
        } catch (_: SecurityException) {
            DocumentOpenResult.Error("تم فقدان صلاحية الوصول إلى الملف.", isPermissionError = true)
        } catch (e: Exception) {
            DocumentOpenResult.Error(e.message ?: "تعذّر قراءة الملف النصي.")
        }
    }

    override suspend fun getPageCount(): Int = pages.size.coerceAtLeast(1)

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage {
        val lines = pages.getOrElse(pageIndex) { emptyList() }
        val paragraphs = lines.map { line ->
            StyledParagraph(
                text = line,
                isRtl = containsArabic(line) || line.isBlank()
            )
        }
        return RenderedPage.TextPage(
            pageIndex = pageIndex,
            paragraphs = paragraphs,
            plainText = lines.joinToString("\n")
        )
    }

    override suspend fun extractPageText(pageIndex: Int): String =
        pages.getOrElse(pageIndex) { emptyList() }.joinToString("\n")

    override suspend fun close() {
        pages = emptyList()
    }

    private fun containsArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
}
