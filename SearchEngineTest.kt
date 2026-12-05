package com.medad.reader

import com.medad.reader.search.DocumentSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEngineTest {
    @Test
    fun findsArabicAndLatinMatchesAcrossPagesAndNavigates() {
        val pages = mapOf(
            0 to "مقدمة في القراءة الرقمية وتطبيق مِداد.",
            1 to "صفحة بدون نتائج مطابقة.",
            2 to "يدعم مِداد البحث في النصوص العربية و PDF."
        )
        val matches = DocumentSearchEngine.searchAcrossPages(pages, "مِداد")
        assertEquals(2, matches.size)
        assertEquals(0, matches[0].pageIndex)
        assertEquals(2, matches[1].pageIndex)
        assertTrue(matches[0].snippet.contains("مِداد"))

        assertEquals(1, DocumentSearchEngine.nextMatchIndex(0, matches.size))
        assertEquals(0, DocumentSearchEngine.nextMatchIndex(1, matches.size))
        assertEquals(1, DocumentSearchEngine.previousMatchIndex(0, matches.size))
    }
}
