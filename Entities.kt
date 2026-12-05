package com.medad.reader.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "documents",
    indices = [
        Index(value = ["uriString"], unique = true),
        Index(value = ["title"]),
        Index(value = ["lastOpenedAt"])
    ]
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val title: String,
    val uriString: String,
    val format: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val category: String = "عام",
    val folderName: String? = null,
    val isPinned: Boolean = false,
    val importedAt: Long,
    val lastOpenedAt: Long? = null,
    val isMissingPermission: Boolean = false
)

@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class FavoriteEntity(
    @PrimaryKey val documentId: String,
    val addedAt: Long
)

@Entity(
    tableName = "reading_progress",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ReadingProgressEntity(
    @PrimaryKey val documentId: String,
    val currentPage: Int = 0,
    val scrollOffsetY: Int = 0,
    val chapterIndex: Int = 0,
    val progressPercent: Float = 0f,
    val totalReadingTimeSeconds: Long = 0L,
    val updatedAt: Long
)

@Entity(
    tableName = "bookmarks",
    indices = [Index(value = ["documentId"])],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String,
    val pageNumber: Int,
    val label: String,
    val createdAt: Long
)

@Entity(
    tableName = "notes",
    indices = [Index(value = ["documentId"])],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String,
    val pageNumber: Int,
    val content: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "highlights",
    indices = [Index(value = ["documentId"])],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class HighlightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String,
    val pageNumber: Int,
    val selectedText: String,
    val colorHex: String,
    val startOffset: Int = 0,
    val endOffset: Int = 0,
    val isNativeAnnotation: Boolean = false,
    val createdAt: Long
)

@Entity(
    tableName = "reading_history",
    indices = [Index(value = ["documentId"]), Index(value = ["openedAt"])],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ReadingHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: String,
    val openedAt: Long,
    val durationSeconds: Long = 0L
)

@Entity(
    tableName = "document_preferences",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class DocumentPreferenceEntity(
    @PrimaryKey val documentId: String,
    val colorInversionOverride: Boolean? = null,
    val excludeFromGlobalInversion: Boolean = false,
    val autoScrollDurationSeconds: Int = 180,
    val readingBackground: String? = null,
    val fontSizeSp: Float? = null,
    val lineSpacing: Float? = null,
    val readingDirection: String? = null,
    val twoPageMode: Boolean? = null
)

@Entity(
    tableName = "extracted_page_text",
    primaryKeys = ["documentId", "pageNumber"],
    indices = [Index(value = ["documentId"])],
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ExtractedPageTextEntity(
    val documentId: String,
    val pageNumber: Int,
    val text: String,
    val sourceType: String, // TEXT_LAYER, OCR, PARSED
    val updatedAt: Long
)

@Entity(
    tableName = "ocr_metadata",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class OcrMetadataEntity(
    @PrimaryKey val documentId: String,
    val status: String, // NONE, IN_PROGRESS, COMPLETED, PARTIAL, FAILED
    val processedPages: Int = 0,
    val totalPages: Int = 0,
    val engineName: String = "Tesseract4Android",
    val modelName: String = "ara",
    val lastError: String? = null,
    val updatedAt: Long
)

@Entity(tableName = "user_collections")
data class UserCollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long
)
