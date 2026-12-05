package com.medad.reader

import com.medad.reader.data.backup.BackupBookmark
import com.medad.reader.data.backup.BackupPayload
import com.medad.reader.data.backup.BackupSerializer
import com.medad.reader.data.backup.BackupSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializerTest {
    @Test
    fun encodesAndDecodesValidBackupPayload() {
        val payload = BackupPayload(
            createdAt = 1700000000000L,
            settings = BackupSettings(
                themeMode = "DARK",
                readingBackground = "NIGHT",
                fontSizeSp = 20f,
                lineSpacing = 1.7f,
                defaultReadingDirection = "VERTICAL",
                defaultColorInversion = true,
                keepScreenOn = true,
                brightnessLevel = 0.8f,
                defaultAutoScrollSeconds = 240,
                biometricLockEnabled = false,
                isGridLayout = true
            ),
            bookmarks = listOf(BackupBookmark("doc-1", 4, "فصل 1", 1700000001000L))
        )

        val encoded = BackupSerializer.encode(payload)
        val decoded = BackupSerializer.decodeAndValidate(encoded)
        assertTrue(decoded.isSuccess)
        assertEquals(1, decoded.getOrThrow().bookmarks.size)
        assertEquals(240, decoded.getOrThrow().settings.defaultAutoScrollSeconds)
    }

    @Test
    fun rejectsCorruptedOrIncompatibleBackups() {
        assertTrue(BackupSerializer.decodeAndValidate("").isFailure)
        assertTrue(BackupSerializer.decodeAndValidate("{ invalid json").isFailure)
        val wrongApp = """{"formatVersion":1,"appId":"com.other.app","createdAt":1,"settings":{"themeMode":"SYSTEM","readingBackground":"PAPER","fontSizeSp":18,"lineSpacing":1.6,"defaultReadingDirection":"VERTICAL","defaultColorInversion":false,"keepScreenOn":true,"brightnessLevel":-1,"defaultAutoScrollSeconds":180,"biometricLockEnabled":false,"isGridLayout":false}}"""
        assertTrue(BackupSerializer.decodeAndValidate(wrongApp).isFailure)
    }
}
