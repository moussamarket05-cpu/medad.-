package com.medad.reader.engine.text

import android.content.Context
import android.net.Uri
import com.medad.reader.data.model.DocumentFormat
import com.medad.reader.engine.common.DocumentEngine
import com.medad.reader.engine.common.DocumentOpenResult
import com.medad.reader.engine.common.RenderedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.safety.Safelist

object HtmlSanitizer {
    fun sanitizeAndExtract(rawHtml: String, isRtlDefault: Boolean = true): Pair<String, String> {
        val doc = Jsoup.parse(rawHtml)
        doc.select("script, iframe, object, embed, form, link[rel=import]").remove()

        // Block external network image/media fetches for privacy
        doc.select("[src]").forEach { el ->
            val src = el.attr("src").trim().lowercase()
            if (src.startsWith("http://") || src.startsWith("https://")) {
                el.removeAttr("src")
            }
        }

        val safelist = Safelist.relaxed()
            .addAttributes(":all", "dir", "lang", "style")
            .addProtocols("img", "src", "data", "file")

        val cleanBody = Jsoup.clean(doc.body()?.html() ?: rawHtml, safelist)
        val title = doc.title().takeIf { it.isNotBlank() }
        val plainText = Jsoup.parse(cleanBody).text()
        val dirAttr = if (isRtlDefault) "rtl" else "auto"

        val wrappedHtml = """
            <!DOCTYPE html>
            <html dir="$dirAttr" lang="ar">
            <head>
                <meta charset="UTF-8" />
                <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                <style>
                    body { font-family: sans-serif; line-height: 1.7; padding: 16px; margin: 0; word-wrap: break-word; }
                    img { max-width: 100%; height: auto; border-radius: 6px; }
                    table { border-collapse: collapse; width: 100%; margin: 12px 0; }
                    th, td { border: 1px solid #888; padding: 6px 8px; }
                </style>
            </head>
            <body>
                ${if (title != null) "<h2>$title</h2>" else ""}
                $cleanBody
            </body>
            </html>
        """.trimIndent()

        return wrappedHtml to plainText
    }
}

class HtmlDocumentEngine(
    private val context: Context,
    private val uri: Uri
) : DocumentEngine {

    override val format: DocumentFormat = DocumentFormat.HTML
    private var sanitizedHtml: String = ""
    private var plainText: String = ""
    private var docTitle: String? = null

    override suspend fun open(password: String?): DocumentOpenResult = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext DocumentOpenResult.Error("تعذّر فتح ملف HTML.", isPermissionError = true)
            val raw = TextEncodingHelper.decodeBytes(bytes)
            val parsed = Jsoup.parse(raw)
            docTitle = parsed.title().takeIf { it.isNotBlank() }
            val (clean, text) = HtmlSanitizer.sanitizeAndExtract(raw)
            sanitizedHtml = clean
            plainText = text
            DocumentOpenResult.Success(pageCount = 1)
        } catch (_: SecurityException) {
            DocumentOpenResult.Error("تم فقدان صلاحية الوصول إلى الملف.", isPermissionError = true)
        } catch (e: Exception) {
            DocumentOpenResult.Error(e.message ?: "تعذّر قراءة ملف HTML.")
        }
    }

    override suspend fun getPageCount(): Int = 1

    override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): RenderedPage =
        RenderedPage.HtmlPage(
            pageIndex = 0,
            title = docTitle,
            sanitizedHtml = sanitizedHtml,
            plainText = plainText
        )

    override suspend fun extractPageText(pageIndex: Int): String = plainText

    override suspend fun close() {
        sanitizedHtml = ""
        plainText = ""
    }
}
