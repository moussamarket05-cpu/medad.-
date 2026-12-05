package com.medad.reader.engine.text

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.engine.common.ChapterInfo
import com.medad.reader.engine.common.DocumentEngine
import com.medad.reader.engine.common.DocumentOpenResult
import com.medad.reader.engine.common.RenderedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.StringReader
import java.util.zip.ZipInputStream

class EpubDocumentEngine(
    private val context: Context,
    private val uri: Uri,
    private val documentId: String
) : DocumentEngine {

    override val format: DocumentFormat = DocumentFormat.EPUB

    private data class SpineChapter(
        val title: String,
        val htmlContent: String,
        val plainText: String,
        val baseUrl: String
    )

    private var chapters: List<SpineChapter> = emptyList()
    private val epubCacheDir by lazy {
        File(context.cacheDir, "epub/$documentId").apply { mkdirs() }
    }

    override suspend fun open(password: String?): DocumentOpenResult = withContext(Dispatchers.IO) {
        try {
            // Unpack EPUB entries safely into app cache so embedded images and chapters load locally
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val outFile = File(epubCacheDir, entry.name).canonicalFile
                        if (outFile.path.startsWith(epubCacheDir.canonicalPath)) {
                            if (entry.isDirectory) {
                                outFile.mkdirs()
                            } else {
                                outFile.parentFile?.mkdirs()
                                outFile.writeBytes(zip.readBytes())
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: return@withContext DocumentOpenResult.Error("تعذّر فتح ملف EPUB.", isPermissionError = true)

            val opfRelPath = parseContainerOpfPath(File(epubCacheDir, "META-INF/container.xml"))
                ?: return@withContext DocumentOpenResult.Error("ملف EPUB غير صالح (لا يحتوي على container.xml).")

            val opfFile = File(epubCacheDir, opfRelPath)
            if (!opfFile.exists()) {
                return@withContext DocumentOpenResult.Error("تعذّر العثور على فهرس الكتاب (OPF).")
            }

            val opfDir = opfFile.parentFile ?: epubCacheDir
            val (manifest, spineIds) = parseOpf(opfFile.readText(Charsets.UTF_8))

            val loadedChapters = mutableListOf<SpineChapter>()
            spineIds.forEachIndexed { idx, itemId ->
                val href = manifest[itemId] ?: return@forEachIndexed
                val chapterFile = File(opfDir, href)
                if (chapterFile.exists()) {
                    val rawHtml = chapterFile.readText(Charsets.UTF_8)
                    val doc = Jsoup.parse(rawHtml)
                    val title = doc.title().takeIf { it.isNotBlank() }
                        ?: doc.selectFirst("h1, h2, h3")?.text()?.takeIf { it.isNotBlank() }
                        ?: "الفصل ${idx + 1}"
                    val (cleanHtml, plain) = HtmlSanitizer.sanitizeAndExtract(rawHtml)
                    val base = "file://${chapterFile.parentFile?.absolutePath}/"
                    loadedChapters.add(
                        SpineChapter(
                            title = title,
                            htmlContent = cleanHtml,
                            plainText = plain,
                            baseUrl = base
                        )
                    )
                }
            }

            if (loadedChapters.isEmpty()) {
                return@withContext DocumentOpenResult.Error("لم يتم العثور على فصول مقروءة داخل ملف EPUB.")
            }

            chapters = loadedChapters
            val chapterInfos = chapters.mapIndexed { index, ch ->
                ChapterInfo(index = index, title = ch.title, pageIndex = index)
            }
            DocumentOpenResult.Success(pageCount = chapters.size, chapters = chapterInfos)
        } catch (_: SecurityException) {
            DocumentOpenResult.Error("تم فقدان صلاحية الوصول إلى الملف.", isPermissionError = true)
        } catch (e: Exception) {
            DocumentOpenResult.Error(e.message ?: "تعذّر فتح ملف EPUB.")
        }
    }

    private fun parseContainerOpfPath(containerFile: File): String? {
        if (!containerFile.exists()) return null
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(containerFile.readText(Charsets.UTF_8)))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "rootfile") {
                val fullPath = parser.getAttributeValue(null, "full-path")
                if (!fullPath.isNullOrBlank()) return fullPath
            }
            event = parser.next()
        }
        return null
    }

    private fun parseOpf(opfXml: String): Pair<Map<String, String>, List<String>> {
        val manifest = mutableMapOf<String, String>()
        val spine = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(opfXml))
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name?.substringAfter(':')) {
                    "item" -> {
                        val id = parser.getAttributeValue(null, "id")
                        val href = parser.getAttributeValue(null, "href")
                        if (!id.isNullOrBlank() && !href.isNullOrBlank()) {
                            manifest[id] = href
                        }
                    }
                    "itemref" -> {
                        val idref = parser.getAttributeValue(null, "idref")
                        if (!idref.isNullOrBlank()) {
                            spine.add(idref)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return manifest to spine
    }

    override suspend fun getPageCount(): Int = chapters.size.coerceAtLeast(1)

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage {
        val ch = chapters.getOrNull(pageIndex) ?: return RenderedPage.HtmlPage(
            pageIndex = pageIndex,
            sanitizedHtml = "",
            plainText = ""
        )
        return RenderedPage.HtmlPage(
            pageIndex = pageIndex,
            title = ch.title,
            sanitizedHtml = ch.htmlContent,
            baseUrl = ch.baseUrl,
            plainText = ch.plainText
        )
    }

    override suspend fun extractPageText(pageIndex: Int): String =
        chapters.getOrNull(pageIndex)?.plainText ?: ""

    override suspend fun close() {
        chapters = emptyList()
    }
}
