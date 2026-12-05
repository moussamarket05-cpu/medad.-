package com.medad.reader.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupPayload(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val appId: String = "com.medad.reader",
    val createdAt: Long,
    val settings: BackupSettings,
    val documentIndex: List<BackupDocumentMeta> = emptyList(),
    val favorites: List<BackupFavorite> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList(),
    val notes: List<BackupNote> = emptyList(),
    val highlights: List<BackupHighlight> = emptyList(),
    val readingProgress: List<BackupReadingProgress> = emptyList(),
    val readingHistory: List<BackupReadingHistory> = emptyList(),
    val documentPreferences: List<BackupDocumentPreference> = emptyList(),
    val collections: List<BackupCollection> = emptyList()
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}

@Serializable
data class BackupSettings(
    val themeMode: String,
    val readingBackground: String,
    val fontSizeSp: Float,
    val lineSpacing: Float,
    val defaultReadingDirection: String,
    val defaultColorInversion: Boolean,
    val keepScreenOn: Boolean,
    val brightnessLevel: Float,
    val defaultAutoScrollSeconds: Int,
    val biometricLockEnabled: Boolean,
    val isGridLayout: Boolean
)

@Serializable
data class BackupDocumentMeta(
    val id: String,
    val title: String,
    val uriString: String,
    val format: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val category: String,
    val folderName: String? = null,
    val isPinned: Boolean = false,
    val importedAt: Long,
    val lastOpenedAt: Long? = null
)

@Serializable
data class BackupFavorite(val documentId: String, val addedAt: Long)

@Serializable
data class BackupBookmark(val documentId: String, val pageNumber: Int, val label: String, val createdAt: Long)

@Serializable
data class BackupNote(val documentId: String, val pageNumber: Int, val content: String, val createdAt: Long, val updatedAt: Long)

@Serializable
data class BackupHighlight(
    val documentId: String,
    val pageNumber: Int,
    val selectedText: String,
    val colorHex: String,
    val startOffset: Int = 0,
    val endOffset: Int = 0,
    val isNativeAnnotation: Boolean = false,
    val createdAt: Long
)

@Serializable
data class BackupReadingProgress(
    val documentId: String,
    val currentPage: Int,
    val scrollOffsetY: Int,
    val chapterIndex: Int,
    val progressPercent: Float,
    val totalReadingTimeSeconds: Long,
    val updatedAt: Long
)

@Serializable
data class BackupReadingHistory(val documentId: String, val openedAt: Long, val durationSeconds: Long)

@Serializable
data class BackupDocumentPreference(
    val documentId: String,
    val colorInversionOverride: Boolean? = null,
    val excludeFromGlobalInversion: Boolean = false,
    val autoScrollDurationSeconds: Int = 180,
    val readingBackground: String? = null,
    val fontSizeSp: Float? = null,
    val lineSpacing: Float? = null,
    val readingDirection: String? = null,
    val twoPageMode: Boolean? = null
)

@Serializable
data class BackupCollection(val name: String, val createdAt: Long)

object BackupSerializer {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: BackupPayload): String = json.encodeToString(BackupPayload.serializer(), payload)

    fun decodeAndValidate(raw: String): Result<BackupPayload> {
        if (raw.isBlank()) {
            return Result.failure(IllegalArgumentException("ملف النسخ الاحتياطي فارغ."))
        }
        return try {
            val payload = json.decodeFromString(BackupPayload.serializer(), raw)
            if (payload.appId != "com.medad.reader") {
                return Result.failure(IllegalArgumentException("ملف النسخ الاحتياطي لا يخص تطبيق مِداد."))
            }
            if (payload.formatVersion > BackupPayload.CURRENT_FORMAT_VERSION || payload.formatVersion < 1) {
                return Result.failure(IllegalArgumentException("إصدار النسخ الاحتياطي غير مدعوم (${payload.formatVersion})."))
            }
            Result.success(payload)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("ملف النسخ الاحتياطي تالف أو غير مكتمل: ${e.message}"))
        }
    }
}
