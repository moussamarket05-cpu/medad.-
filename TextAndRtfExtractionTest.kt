package com.medad.reader

import com.medad.reader.engine.text.HtmlSanitizer
import com.medad.reader.engine.text.RtfParser
import com.medad.reader.engine.text.TextEncodingHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class TextAndRtfExtractionTest {
    @Test
    fun decodesUtf8AndWindows1256ArabicText() {
        val arabic = "بسم الله الرحمن الرحيم"
        val utf8Bytes = arabic.toByteArray(Charsets.UTF_8)
        assertEquals(arabic, TextEncodingHelper.decodeBytes(utf8Bytes))

        val win1256Bytes = arabic.toByteArray(Charset.forName("windows-1256"))
        assertEquals(arabic, TextEncodingHelper.decodeBytes(win1256Bytes))
    }

    @Test
    fun parsesRtfArabicUnicodeEscapesAndSkipsFontTable() {
        val rtf = """{\rtf1\ansi\ansicpg1256{\fonttbl{\f0 Arial;}}\rtlpar\u1605?\u1583?\u1575?\u1583?\par}"""
        val paragraphs = RtfParser.parseToParagraphs(rtf)
        assertTrue(paragraphs.any { it.text.contains("مداد") })
        assertFalse(paragraphs.any { it.text.contains("Arial") })
    }

    @Test
    fun sanitizesDangerousHtmlTagsAndExternalScripts() {
        val raw = """
            <html><head><title>اختبار</title><script>alert(1)</script></head>
            <body><p>مرحباً بكم في مِداد</p><img src="https://evil.example/tracker.png"/></body></html>
        """.trimIndent()
        val (cleanHtml, plainText) = HtmlSanitizer.sanitizeAndExtract(raw)
        assertFalse(cleanHtml.contains("<script"))
        assertFalse(cleanHtml.contains("https://evil.example"))
        assertTrue(plainText.contains("مرحباً بكم في مِداد"))
    }
}
