package com.medad.reader.engine.text

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.engine.common.DocumentEngine
import com.medad.reader.engine.common.DocumentOpenResult
import com.medad.reader.engine.common.RenderedPage
import com.medad.reader.engine.common.StyledParagraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.util.zip.ZipInputStream

class DocxDocumentEngine(
    private val context: Context,
    private val uri: Uri,
    private val documentId: String
) : DocumentEngine {

    override val format: DocumentFormat = DocumentFormat.DOCX
    private var pages: List<List<StyledParagraph>> = emptyList()
    private var unsupportedWarning: String? = null
    private val mediaDir by lazy {
        File(context.cacheDir, "docx_media/$documentId").apply { mkdirs() }
    }

    override suspend fun open(password: String?): DocumentOpenResult = withContext(Dispatchers.IO) {
        try {
            var documentXml: String? = null
            var relsXml: String? = null
            val mediaFiles = mutableMapOf<String, String>()
            var hasUnsupportedElements = false

            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            when {
                                entry.name == "word/document.xml" -> {
                                    documentXml = zip.readBytes().toString(Charsets.UTF_8)
                                }
                                entry.name == "word/_rels/document.xml.rels" -> {
                                    relsXml = zip.readBytes().toString(Charsets.UTF_8)
                                }
                                entry.name.startsWith("word/media/") -> {
                                    val fileName = entry.name.substringAfterLast('/')
                                    val outFile = File(mediaDir, fileName)
                                    outFile.writeBytes(zip.readBytes())
                                    mediaFiles["media/$fileName"] = outFile.absolutePath
                                    mediaFiles[entry.name] = outFile.absolutePath
                                }
                                entry.name.contains("diagrams/") || entry.name.contains("charts/") -> {
                                    hasUnsupportedElements = true
                                }
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: return@withContext DocumentOpenResult.Error("تعذّر فتح ملف DOCX.", isPermissionError = true)

            val docXml = documentXml
                ?: return@withContext DocumentOpenResult.Error("ملف DOCX غير صالح (يفتقد word/document.xml).")

            val relMap = relsXml?.let { parseRelationships(it) } ?: emptyMap()
            val parsed = parseDocumentXml(docXml, relMap, mediaFiles)
            if (parsed.second) hasUnsupportedElements = true

            val paragraphs = parsed.first.ifEmpty { listOf(StyledParagraph("مستند فارغ")) }
            pages = paginate(paragraphs)

            unsupportedWarning = buildString {
                append("ملاحظة: يتم عرض ملفات DOCX عبر محرك محلي مبسّط وقد يختلف التنسيق الدقيق عن Microsoft Word.")
                if (hasUnsupportedElements) {
                    append(" يحتوي المستند على عناصر متقدمة (مثل المخططات أو المعادلات أو الأشكال العائمة) تم تقديم بديل نصي مبسط لها.")
                }
            }

            DocumentOpenResult.Success(
                pageCount = pages.size,
                warningMessage = unsupportedWarning
            )
        } catch (_: SecurityException) {
            DocumentOpenResult.Error("تم فقدان صلاحية الوصول إلى الملف.", isPermissionError = true)
        } catch (e: Exception) {
            DocumentOpenResult.Error(e.message ?: "تعذّر قراءة ملف DOCX.")
        }
    }

    private fun parseRelationships(xml: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name?.endsWith("Relationship") == true) {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    map[id] = target.removePrefix("/")
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun parseDocumentXml(
        xml: String,
        relMap: Map<String, String>,
        mediaFiles: Map<String, String>
    ): Pair<List<StyledParagraph>, Boolean> {
        val paragraphs = mutableListOf<StyledParagraph>()
        var hasUnsupported = false

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var inParagraph = false
        var inTableCell = false
        var isHeading = false
        var isBold = false
        var isItalic = false
        var isRtl = true
        val paraText = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name ?: ""
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (tag) {
                        "w:p" -> {
                            inParagraph = true
                            isHeading = false
                            isBold = false
                            isItalic = false
                            isRtl = true
                            paraText.clear()
                        }
                        "w:tc" -> inTableCell = true
                        "w:pStyle" -> {
                            val styleVal = parser.getAttributeValue(null, "w:val") ?: ""
                            if (styleVal.contains("Heading", ignoreCase = true) ||
                                styleVal.contains("Title", ignoreCase = true)
                            ) {
                                isHeading = true
                            }
                        }
                        "w:b" -> isBold = parser.getAttributeValue(null, "w:val") != "0"
                        "w:i" -> isItalic = parser.getAttributeValue(null, "w:val") != "0"
                        "w:bidi" -> isRtl = parser.getAttributeValue(null, "w:val") != "0"
                        "w:t" -> {
                            if (inParagraph) {
                                paraText.append(parser.nextText())
                            }
                        }
                        "w:tab" -> if (inParagraph) paraText.append("    ")
                        "w:br" -> if (inParagraph) paraText.append("\n")
                        "a:blip" -> {
                            val embedId = parser.getAttributeValue(null, "r:embed")
                            val target = embedId?.let { relMap[it] }
                            val path = target?.let { mediaFiles[it] ?: mediaFiles["word/$it"] }
                            if (path != null) {
                                paragraphs.add(StyledParagraph(text = "", imagePath = path))
                            }
                        }
                        "m:oMath", "m:oMathPara", "w:drawing", "v:shape", "w:smartTag" -> {
                            if (tag != "w:drawing") hasUnsupported = true
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (tag) {
                        "w:p" -> {
                            val text = paraText.toString().trimEnd()
                            if (text.isNotEmpty()) {
                                val prefix = if (inTableCell) "• " else ""
                                paragraphs.add(
                                    StyledParagraph(
                                        text = prefix + text,
                                        isHeading = isHeading,
                                        isBold = isBold,
                                        isItalic = isItalic,
                                        isRtl = isRtl
                                    )
                                )
                            }
                            inParagraph = false
                        }
                        "w:tc" -> inTableCell = false
                    }
                }
            }
            event = parser.next()
        }
        return paragraphs to hasUnsupported
    }

    private fun paginate(paragraphs: List<StyledParagraph>, maxChars: Int = 2000): List<List<StyledParagraph>> {
        val result = mutableListOf<List<StyledParagraph>>()
        var current = mutableListOf<StyledParagraph>()
        var chars = 0
        for (p in paragraphs) {
            if (chars + p.text.length > maxChars && current.isNotEmpty()) {
                result.add(current)
                current = mutableListOf()
                chars = 0
            }
            current.add(p)
            chars += p.text.length + (if (p.imagePath != null) 400 else 0)
        }
        if (current.isNotEmpty()) result.add(current)
        if (result.isEmpty()) result.add(listOf(StyledParagraph("")))
        return result
    }

    override suspend fun getPageCount(): Int = pages.size.coerceAtLeast(1)

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage {
        val list = pages.getOrElse(pageIndex) { emptyList() }
        return RenderedPage.TextPage(
            pageIndex = pageIndex,
            paragraphs = list,
            plainText = list.mapNotNull { it.text.takeIf(String::isNotBlank) }.joinToString("\n"),
            embeddedImagePaths = list.mapNotNull { it.imagePath },
            unsupportedWarning = if (pageIndex == 0) unsupportedWarning else null
        )
    }

    override suspend fun extractPageText(pageIndex: Int): String =
        pages.getOrElse(pageIndex) { emptyList() }.joinToString("\n") { it.text }

    override suspend fun close() {
        pages = emptyList()
    }
}
