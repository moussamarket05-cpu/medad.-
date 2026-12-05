package com.medad.reader

import com.medad.reader.data.model.DocumentFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentFormatTest {
    @Test
    fun detectsFormatsByMimeAndExtension() {
        assertEquals(DocumentFormat.PDF, DocumentFormat.detect("book.pdf", "application/pdf"))
        assertEquals(DocumentFormat.TXT, DocumentFormat.detect("notes.txt", "text/plain"))
        assertEquals(DocumentFormat.DOC, DocumentFormat.detect("old.doc", "application/msword"))
        assertEquals(
            DocumentFormat.DOCX,
            DocumentFormat.detect("report.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        )
        assertEquals(DocumentFormat.RTF, DocumentFormat.detect("sample.rtf", "application/rtf"))
        assertEquals(DocumentFormat.EPUB, DocumentFormat.detect("novel.epub", "application/epub+zip"))
        assertEquals(DocumentFormat.HTML, DocumentFormat.detect("index.htm", "text/html"))
    }

    @Test
    fun fallsBackToExtensionWhenMimeIsGeneric() {
        assertEquals(DocumentFormat.EPUB, DocumentFormat.detect("arabic_book.EPUB", "application/octet-stream"))
        assertEquals(DocumentFormat.DOCX, DocumentFormat.detect("letter.docx", null))
        assertTrue(DocumentFormat.PDF.isSupported)
        assertFalse(DocumentFormat.detect("archive.zip", "application/zip").isSupported)
    }
}
