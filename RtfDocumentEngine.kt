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

object RtfParser {
    private val skipDestinations = setOf(
        "fonttbl", "colortbl", "stylesheet", "info", "pict", "object",
        "header", "footer", "headerl", "headerr", "headerf", "footerl", "footerr", "footerf",
        "footnote", "fldinst", "datastore", "themedata", "colorschememapping", "latentstyles"
    )

    fun parseToParagraphs(rtfContent: String): List<StyledParagraph> {
        val result = mutableListOf<StyledParagraph>()
        val currentText = StringBuilder()
        var bold = false
        var italic = false
        var isRtl = true
        var ansicpg = 1256 // Default Arabic codepage fallback

        data class GroupState(
            val bold: Boolean,
            val italic: Boolean,
            val isRtl: Boolean,
            val ucCount: Int,
            val skip: Boolean
        )

        val stack = ArrayDeque<GroupState>()
        var ucCount = 1
        var skip = false
        var i = 0
        val len = rtfContent.length

        fun flushParagraph() {
            val txt = currentText.toString().trimEnd()
            if (txt.isNotEmpty() || result.isEmpty()) {
                result.add(
                    StyledParagraph(
                        text = txt,
                        isBold = bold,
                        isItalic = italic,
                        isRtl = isRtl
                    )
                )
            }
            currentText.clear()
        }

        while (i < len) {
            val ch = rtfContent[i]
            when (ch) {
                '{' -> {
                    stack.addLast(GroupState(bold, italic, isRtl, ucCount, skip))
                    i++
                }
                '}' -> {
                    val prev = stack.removeLastOrNull()
                    if (prev != null) {
                        bold = prev.bold
                        italic = prev.italic
                        isRtl = prev.isRtl
                        ucCount = prev.ucCount
                        skip = prev.skip
                    }
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= len) break
                    val next = rtfContent[i]
                    when (next) {
                        '\\', '{', '}' -> {
                            if (!skip) currentText.append(next)
                            i++
                        }
                        '*' -> {
                            skip = true
                            i++
                        }
                        '\'' -> {
                            // Hex escape \'hh
                            if (i + 2 < len) {
                                val hex = rtfContent.substring(i + 1, i + 3)
                                val byteVal = hex.toIntOrNull(16)
                                if (!skip && byteVal != null) {
                                    val charset = runCatching { Charset.forName("windows-$ansicpg") }
                                        .getOrDefault(Charsets.ISO_8859_1)
                                    currentText.append(String(byteArrayOf(byteVal.toByte()), charset))
                                }
                                i += 3
                            } else {
                                i++
                            }
                        }
                        '\n', '\r' -> {
                            if (!skip) flushParagraph()
                            i++
                        }
                        '~' -> {
                            if (!skip) currentText.append('\u00A0')
                            i++
                        }
                        else -> {
                            val wordStart = i
                            while (i < len && rtfContent[i].isLetter()) i++
                            val word = rtfContent.substring(wordStart, i)
                            val paramStart = i
                            if (i < len && (rtfContent[i] == '-' || rtfContent[i].isDigit())) {
                                i++
                                while (i < len && rtfContent[i].isDigit()) i++
                            }
                            val param = rtfContent.substring(paramStart, i).toIntOrNull()
                            if (i < len && rtfContent[i] == ' ') i++

                            if (word in skipDestinations) {
                                skip = true
                            }
                            if (!skip) {
                                when (word) {
                                    "ansicpg" -> if (param != null) ansicpg = param
                                    "uc" -> if (param != null) ucCount = param.coerceAtLeast(0)
                                    "u" -> {
                                        if (param != null) {
                                            val codePoint = if (param < 0) param + 65536 else param
                                            currentText.append(codePoint.toChar())
                                            // Skip ucCount fallback characters
                                            var skipped = 0
                                            while (skipped < ucCount && i < len && rtfContent[i] != '\\' && rtfContent[i] != '{' && rtfContent[i] != '}') {
                                                i++
                                                skipped++
                                            }
                                        }
                                    }
                                    "par", "line" -> flushParagraph()
                                    "tab" -> currentText.append("    ")
                                    "b" -> bold = (param != 0)
                                    "i" -> italic = (param != 0)
                                    "rtlpar", "rtlch" -> isRtl = true
                                    "ltrpar", "ltrch" -> isRtl = false
                                }
                            }
                        }
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (!skip) currentText.append(ch)
                    i++
                }
            }
        }
        if (currentText.isNotEmpty()) {
            flushParagraph()
        }
        return result.ifEmpty { listOf(StyledParagraph("")) }
    }
}

class RtfDocumentEngine(
    private val context: Context,
    private val uri: Uri
) : DocumentEngine {

    override val format: DocumentFormat = DocumentFormat.RTF
    private var pages: List<List<StyledParagraph>> = emptyList()

    override suspend fun open(password: String?): DocumentOpenResult = withContext(Dispatchers.IO) {
        try {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.ISO_8859_1).readText()
            } ?: return@withContext DocumentOpenResult.Error("تعذّر فتح ملف RTF.", isPermissionError = true)

            val paragraphs = RtfParser.parseToParagraphs(raw)
            pages = paginateParagraphs(paragraphs)
            DocumentOpenResult.Success(pageCount = pages.size)
        } catch (_: SecurityException) {
            DocumentOpenResult.Error("تم فقدان صلاحية الوصول إلى الملف.", isPermissionError = true)
        } catch (e: Exception) {
            DocumentOpenResult.Error(e.message ?: "تعذّر قراءة ملف RTF.")
        }
    }

    private fun paginateParagraphs(paragraphs: List<StyledParagraph>, maxChars: Int = 2200): List<List<StyledParagraph>> {
        val result = mutableListOf<List<StyledParagraph>>()
        var current = mutableListOf<StyledParagraph>()
        var count = 0
        for (p in paragraphs) {
            if (count + p.text.length > maxChars && current.isNotEmpty()) {
                result.add(current)
                current = mutableListOf()
                count = 0
            }
            current.add(p)
            count += p.text.length
        }
        if (current.isNotEmpty()) result.add(current)
        if (result.isEmpty()) result.add(listOf(StyledParagraph("")))
        return result
    }

    override suspend fun getPageCount(): Int = pages.size.coerceAtLeast(1)

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage {
        val pageParagraphs = pages.getOrElse(pageIndex) { emptyList() }
        return RenderedPage.TextPage(
            pageIndex = pageIndex,
            paragraphs = pageParagraphs,
            plainText = pageParagraphs.joinToString("\n") { it.text }
        )
    }

    override suspend fun extractPageText(pageIndex: Int): String =
        pages.getOrElse(pageIndex) { emptyList() }.joinToString("\n") { it.text }

    override suspend fun close() {
        pages = emptyList()
    }
}
