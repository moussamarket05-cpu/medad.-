package com.medad.reader

import android.graphics.Bitmap
import com.medad.reader.ocr.OcrBitmapRecognizer
import com.medad.reader.ocr.OcrState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrInterfaceTest {
    private class FakeRecognizer(private val shouldInit: Boolean) : OcrBitmapRecognizer {
        var stopCalled = false
        var releaseCalled = false

        override suspend fun init(dataPath: String, language: String): Boolean = shouldInit
        override suspend fun recognize(bitmap: Bitmap): String = "نص عربي مستخرج"
        override fun requestStop() {
            stopCalled = true
        }
        override fun release() {
            releaseCalled = true
        }
    }

    @Test
    fun ocrStateTransitionsAndCancellationInterfaceWork() {
        val fake = FakeRecognizer(shouldInit = true)
        fake.requestStop()
        fake.release()
        assertTrue(fake.stopCalled)
        assertTrue(fake.releaseCalled)

        val running = OcrState.Running(currentPage = 2, totalPages = 5, completedPages = 1)
        assertEquals(2, running.currentPage)
        assertEquals(5, running.totalPages)

        val failed = OcrState.Failed("تعذّر التهيئة")
        assertEquals("تعذّر التهيئة", failed.message)
    }
}
