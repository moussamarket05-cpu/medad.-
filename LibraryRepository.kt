package com.medad.reader.data.repository

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.medad.reader.data.db.BookmarkEntity
import com.medad.reader.data.db.DocumentEntity
import com.medad.reader.data.db.DocumentPreferenceEntity
import com.medad.reader.data.db.DocumentWithDetails
import com.medad.reader.data.db.ExtractedPageTextEntity
import com.medad.reader.data.db.FavoriteEntity
import com.medad.reader.data.db.HighlightEntity
import com.medad.reader.data.db.MedadDatabase
import com.medad.reader.data.db.NoteEntity
import com.medad.reader.data.db.OcrMetadataEntity
import com.medad.reader.data.db.ReadingHistoryEntity
import com.medad.reader.data.db.ReadingProgressEntity
import com.medad.reader.data.db.UserCollectionEntity
import com.medad.reader.data.model.DocumentFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

sealed class ImportResult {
    data class Success(val document: DocumentEntity) : ImportResult()
    data class UnsupportedFormat(val fileName: String) : ImportResult()
    data class Failure(val reason: String) : ImportResult()
}

class LibraryRepository(
    private val context: Context,
    private val db: MedadDatabase
) {
    private val docDao = db.documentDao()
    private val favDao = db.favoriteDao()
    private val progressDao = db.readingProgressDao()
    private val bookmarkDao = db.bookmarkDao()
    private val noteDao = db.noteDao()
    private val highlightDao = db.highlightDao()
    private val historyDao = db.readingHistoryDao()
    private val docPrefDao = db.documentPreferenceDao()
    private val extractedTextDao = db.extractedPageTextDao()
    private val ocrDao = db.ocrMetadataDao()
    private val collectionDao = db.userCollectionDao()

    fun observeAllDocuments(): Flow<List<DocumentWithDetails>> = docDao.observeAllWithDetails()
    fun observeFavorites(): Flow<List<DocumentWithDetails>> = docDao.observeFavoritesWithDetails()
    fun observeRecent(): Flow<List<DocumentWithDetails>> = docDao.observeRecentWithDetails()
    fun observeCollections(): Flow<List<UserCollectionEntity>> = collectionDao.observeAll()
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    fun observeAllNotes(): Flow<List<NoteEntity>> = noteDao.observeAll()
    fun observeAllHighlights(): Flow<List<HighlightEntity>> = highlightDao.observeAll()

    fun observeIsFavorite(documentId: String): Flow<Boolean> = favDao.observeIsFavorite(documentId)
    fun observeProgress(documentId: String): Flow<ReadingProgressEntity?> = progressDao.observeProgress(documentId)
    fun observeDocumentPreference(documentId: String): Flow<DocumentPreferenceEntity?> = docPrefDao.observePreference(documentId)
    fun observeBookmarksForDoc(documentId: String): Flow<List<BookmarkEntity>> = bookmarkDao.observeForDocument(documentId)
    fun observeNotesForDoc(documentId: String): Flow<List<NoteEntity>> = noteDao.observeForDocument(documentId)
    fun observeHighlightsForDoc(documentId: String): Flow<List<HighlightEntity>> = highlightDao.observeForDocument(documentId)
    fun observeOcrMetadata(documentId: String): Flow<OcrMetadataEntity?> = ocrDao.observeForDocument(documentId)

    suspend fun getDocumentById(id: String): DocumentEntity? = docDao.getById(id)
    suspend fun getDocumentPreference(id: String): DocumentPreferenceEntity? = docPrefDao.getPreference(id)
    suspend fun getProgress(id: String): ReadingProgressEntity? = progressDao.getProgress(id)

    suspend fun importUri(uri: Uri, persistPermission: Boolean = true): ImportResult = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            if (persistPermission) {
                runCatching {
                    resolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }

            val meta = queryUriMetadata(resolver, uri)
            val format = DocumentFormat.detect(meta.displayName, meta.mimeType)
            if (!format.isSupported) {
                return@withContext ImportResult.UnsupportedFormat(meta.displayName)
            }

            val existing = docDao.getByUri(uri.toString())
            if (existing != null) {
                docDao.setMissingPermission(existing.id, false)
                return@withContext ImportResult.Success(existing.copy(isMissingPermission = false))
            }

            val now = System.currentTimeMillis()
            val doc = DocumentEntity(
                id = UUID.randomUUID().toString(),
                title = meta.displayName.ifBlank { "مستند بدون عنوان" },
                uriString = uri.toString(),
                format = format.name,
                fileSizeBytes = meta.sizeBytes,
                pageCount = 1,
                category = "عام",
                folderName = null,
                isPinned = false,
                importedAt = now,
                lastOpenedAt = null,
                isMissingPermission = false
            )
            docDao.upsert(doc)
            docPrefDao.upsert(DocumentPreferenceEntity(documentId = doc.id))
            ImportResult.Success(doc)
        } catch (e: SecurityException) {
            ImportResult.Failure("تعذّر الوصول إلى الملف بسبب صلاحيات النظام.")
        } catch (e: Exception) {
            ImportResult.Failure(e.message ?: "تعذّر استيراد المستند.")
        }
    }

    suspend fun checkUriAccessible(uriString: String): Boolean = withContext(Dispatchers.IO) {
        return@withContext try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun markPermissionMissing(documentId: String, missing: Boolean) {
        docDao.setMissingPermission(documentId, missing)
    }

    suspend fun markDocumentOpened(documentId: String) {
        val now = System.currentTimeMillis()
        docDao.markOpened(documentId, now)
        historyDao.insert(ReadingHistoryEntity(documentId = documentId, openedAt = now))
    }

    suspend fun updatePageCount(documentId: String, pageCount: Int) {
        if (pageCount > 0) docDao.updatePageCount(documentId, pageCount)
    }

    suspend fun saveReadingProgress(
        documentId: String,
        currentPage: Int,
        totalPages: Int,
        scrollOffsetY: Int = 0,
        chapterIndex: Int = 0,
        additionalSeconds: Long = 0L
    ) {
        val existing = progressDao.getProgress(documentId)
        val safeTotal = totalPages.coerceAtLeast(1)
        val percent = ((currentPage + 1).toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
        val updated = ReadingProgressEntity(
            documentId = documentId,
            currentPage = currentPage.coerceAtLeast(0),
            scrollOffsetY = scrollOffsetY,
            chapterIndex = chapterIndex,
            progressPercent = percent,
            totalReadingTimeSeconds = (existing?.totalReadingTimeSeconds ?: 0L) + additionalSeconds,
            updatedAt = System.currentTimeMillis()
        )
        progressDao.upsert(updated)
    }

    suspend fun toggleFavorite(documentId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            favDao.removeFavorite(documentId)
        } else {
            favDao.addFavorite(FavoriteEntity(documentId = documentId, addedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setPinned(documentId: String, pinned: Boolean) {
        docDao.setPinned(documentId, pinned)
    }

    suspend fun updateCategoryAndFolder(documentId: String, category: String, folderName: String?) {
        docDao.updateCategoryAndFolder(documentId, category, folderName?.takeIf { it.isNotBlank() })
    }

    suspend fun removeFromLibrary(documentId: String) {
        // Removes metadata from Room ONLY; never deletes the original source file.
        docDao.deleteById(documentId)
    }

    suspend fun createCollection(name: String) {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) {
            collectionDao.insert(UserCollectionEntity(name = trimmed, createdAt = System.currentTimeMillis()))
        }
    }

    suspend fun deleteCollection(id: Long) {
        collectionDao.deleteById(id)
    }

    suspend fun addBookmark(documentId: String, pageNumber: Int, label: String) {
        bookmarkDao.insert(
            BookmarkEntity(
                documentId = documentId,
                pageNumber = pageNumber,
                label = label.ifBlank { "صفحة ${pageNumber + 1}" },
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)

    suspend fun addNote(documentId: String, pageNumber: Int, content: String) {
        if (content.isBlank()) return
        val now = System.currentTimeMillis()
        noteDao.insert(
            NoteEntity(
                documentId = documentId,
                pageNumber = pageNumber,
                content = content.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun deleteNote(id: Long) = noteDao.deleteById(id)

    suspend fun addHighlight(
        documentId: String,
        pageNumber: Int,
        selectedText: String,
        colorHex: String,
        isNativeAnnotation: Boolean = false
    ) {
        if (selectedText.isBlank()) return
        highlightDao.insert(
            HighlightEntity(
                documentId = documentId,
                pageNumber = pageNumber,
                selectedText = selectedText.trim(),
                colorHex = colorHex,
                isNativeAnnotation = isNativeAnnotation,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteHighlight(id: Long) = highlightDao.deleteById(id)

    suspend fun saveDocumentPreference(pref: DocumentPreferenceEntity) {
        docPrefDao.upsert(pref)
    }

    suspend fun saveExtractedPageTexts(pages: List<ExtractedPageTextEntity>) {
        extractedTextDao.upsertAll(pages)
    }

    suspend fun saveExtractedPageText(page: ExtractedPageTextEntity) {
        extractedTextDao.upsert(page)
    }

    suspend fun getAllExtractedTexts(documentId: String): List<ExtractedPageTextEntity> =
        extractedTextDao.getAllForDocument(documentId)

    suspend fun saveOcrMetadata(metadata: OcrMetadataEntity) {
        ocrDao.upsert(metadata)
    }

    private data class UriMetadata(
        val displayName: String,
        val mimeType: String?,
        val sizeBytes: Long
    )

    private fun queryUriMetadata(resolver: ContentResolver, uri: Uri): UriMetadata {
        var name = uri.lastPathSegment ?: "document"
        var size = 0L
        val mime = resolver.getType(uri)
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        return UriMetadata(displayName = name, mimeType = mime, sizeBytes = size)
    }
}
