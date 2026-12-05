package com.medad.reader.engine.common

import android.graphics.Bitmap
import com.medad.reader.data.model.DocumentFormat

data class ChapterInfo(
    val index: Int,
    val title: String,
    val pageIndex: Int
)

sealed class RenderedPage {
    data class BitmapPage(
        val pageIndex: Int,
        val bitmap: Bitmap,
        val widthPx: Int,
        val heightPx: Int,
        val extractedText: String?,
        val isScannedWithoutText: Boolean
    ) : RenderedPage()

    data class TextPage(
        val pageIndex: Int,
        val title: String? = null,
        val paragraphs: List<StyledParagraph>,
        val plainText: String,
        val embeddedImagePaths: List<String> = emptyList(),
        val unsupportedWarning: String? = null
    ) : RenderedPage()

    data class HtmlPage(
        val pageIndex: Int,
        val title: String? = null,
        val sanitizedHtml: String,
        val baseUrl: String? = null,
        val plainText: String,
        val unsupportedWarning: String? = null
    ) : RenderedPage()
}

data class StyledParagraph(
    val text: String,
    val isHeading: Boolean = false,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val isRtl: Boolean = true,
    val imagePath: String? = null
)

sealed class DocumentOpenResult {
    data class Success(
        val pageCount: Int,
        val chapters: List<ChapterInfo> = emptyList(),
        val warningMessage: String? = null
    ) : DocumentOpenResult()

    data class PasswordRequired(val isRetryAfterWrongPassword: Boolean = false) : DocumentOpenResult()
    data class Error(val message: String, val isPermissionError: Boolean = false) : DocumentOpenResult()
}

interface DocumentEngine {
    val format: DocumentFormat
    suspend fun open(password: String? = null): DocumentOpenResult
    suspend fun getPageCount(): Int
    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage
    suspend fun extractPageText(pageIndex: Int): String
    suspend fun close()
}
