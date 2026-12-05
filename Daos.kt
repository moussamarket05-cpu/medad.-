package com.medad.reader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class DocumentWithDetails(
    val id: String,
    val title: String,
    val uriString: String,
    val format: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val category: String,
    val folderName: String?,
    val isPinned: Boolean,
    val importedAt: Long,
    val lastOpenedAt: Long?,
    val isMissingPermission: Boolean,
    val isFavorite: Boolean,
    val currentPage: Int?,
    val progressPercent: Float?,
    val totalReadingTimeSeconds: Long?
)

@Dao
interface DocumentDao {
    @Query(
        """
        SELECT d.*, 
               CASE WHEN f.documentId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite,
               rp.currentPage AS currentPage,
               rp.progressPercent AS progressPercent,
               rp.totalReadingTimeSeconds AS totalReadingTimeSeconds
        FROM documents d
        LEFT JOIN favorites f ON d.id = f.documentId
        LEFT JOIN reading_progress rp ON d.id = rp.documentId
        ORDER BY d.isPinned DESC, d.importedAt DESC
        """
    )
    fun observeAllWithDetails(): Flow<List<DocumentWithDetails>>

    @Query(
        """
        SELECT d.*, 
               1 AS isFavorite,
               rp.currentPage AS currentPage,
               rp.progressPercent AS progressPercent,
               rp.totalReadingTimeSeconds AS totalReadingTimeSeconds
        FROM documents d
        INNER JOIN favorites f ON d.id = f.documentId
        LEFT JOIN reading_progress rp ON d.id = rp.documentId
        ORDER BY f.addedAt DESC
        """
    )
    fun observeFavoritesWithDetails(): Flow<List<DocumentWithDetails>>

    @Query(
        """
        SELECT d.*, 
               CASE WHEN f.documentId IS NOT NULL THEN 1 ELSE 0 END AS isFavorite,
               rp.currentPage AS currentPage,
               rp.progressPercent AS progressPercent,
               rp.totalReadingTimeSeconds AS totalReadingTimeSeconds
        FROM documents d
        LEFT JOIN favorites f ON d.id = f.documentId
        LEFT JOIN reading_progress rp ON d.id = rp.documentId
        WHERE d.lastOpenedAt IS NOT NULL
        ORDER BY d.lastOpenedAt DESC
        LIMIT 30
        """
    )
    fun observeRecentWithDetails(): Flow<List<DocumentWithDetails>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE uriString = :uriString LIMIT 1")
    suspend fun getByUri(uriString: String): DocumentEntity?

    @Query("SELECT * FROM documents")
    suspend fun getAllOnce(): List<DocumentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(document: DocumentEntity)

    @Update
    suspend fun update(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE documents SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE documents SET category = :category, folderName = :folderName WHERE id = :id")
    suspend fun updateCategoryAndFolder(id: String, category: String, folderName: String?)

    @Query("UPDATE documents SET lastOpenedAt = :timestamp, isMissingPermission = 0 WHERE id = :id")
    suspend fun markOpened(id: String, timestamp: Long)

    @Query("UPDATE documents SET isMissingPermission = :missing WHERE id = :id")
    suspend fun setMissingPermission(id: String, missing: Boolean)

    @Query("UPDATE documents SET pageCount = :pageCount WHERE id = :id")
    suspend fun updatePageCount(id: String, pageCount: Int)
}

@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE documentId = :documentId")
    suspend fun removeFavorite(documentId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE documentId = :documentId)")
    fun observeIsFavorite(documentId: String): Flow<Boolean>

    @Query("SELECT * FROM favorites")
    suspend fun getAllOnce(): List<FavoriteEntity>

    @Query("DELETE FROM favorites")
    suspend fun deleteAll()
}

@Dao
interface ReadingProgressDao {
    @Query("SELECT * FROM reading_progress WHERE documentId = :documentId LIMIT 1")
    fun observeProgress(documentId: String): Flow<ReadingProgressEntity?>

    @Query("SELECT * FROM reading_progress WHERE documentId = :documentId LIMIT 1")
    suspend fun getProgress(documentId: String): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress")
    suspend fun getAllOnce(): List<ReadingProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: ReadingProgressEntity)

    @Query("DELETE FROM reading_progress")
    suspend fun deleteAll()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId ORDER BY pageNumber ASC, createdAt DESC")
    fun observeForDocument(documentId: String): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks")
    suspend fun getAllOnce(): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks")
    suspend fun deleteAll()
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE documentId = :documentId ORDER BY pageNumber ASC, updatedAt DESC")
    fun observeForDocument(documentId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes")
    suspend fun getAllOnce(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity): Long

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

@Dao
interface HighlightDao {
    @Query("SELECT * FROM highlights WHERE documentId = :documentId ORDER BY pageNumber ASC, createdAt DESC")
    fun observeForDocument(documentId: String): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<HighlightEntity>>

    @Query("SELECT * FROM highlights")
    suspend fun getAllOnce(): List<HighlightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(highlight: HighlightEntity): Long

    @Query("DELETE FROM highlights WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM highlights")
    suspend fun deleteAll()
}

@Dao
interface ReadingHistoryDao {
    @Query("SELECT * FROM reading_history ORDER BY openedAt DESC LIMIT 100")
    fun observeRecentHistory(): Flow<List<ReadingHistoryEntity>>

    @Query("SELECT * FROM reading_history")
    suspend fun getAllOnce(): List<ReadingHistoryEntity>

    @Insert
    suspend fun insert(entry: ReadingHistoryEntity): Long

    @Query("DELETE FROM reading_history")
    suspend fun deleteAll()
}

@Dao
interface DocumentPreferenceDao {
    @Query("SELECT * FROM document_preferences WHERE documentId = :documentId LIMIT 1")
    fun observePreference(documentId: String): Flow<DocumentPreferenceEntity?>

    @Query("SELECT * FROM document_preferences WHERE documentId = :documentId LIMIT 1")
    suspend fun getPreference(documentId: String): DocumentPreferenceEntity?

    @Query("SELECT * FROM document_preferences")
    suspend fun getAllOnce(): List<DocumentPreferenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: DocumentPreferenceEntity)

    @Query("DELETE FROM document_preferences")
    suspend fun deleteAll()
}

@Dao
interface ExtractedPageTextDao {
    @Query("SELECT * FROM extracted_page_text WHERE documentId = :documentId ORDER BY pageNumber ASC")
    suspend fun getAllForDocument(documentId: String): List<ExtractedPageTextEntity>

    @Query("SELECT * FROM extracted_page_text WHERE documentId = :documentId AND pageNumber = :pageNumber LIMIT 1")
    suspend fun getPageText(documentId: String, pageNumber: Int): ExtractedPageTextEntity?

    @Query("SELECT * FROM extracted_page_text WHERE documentId = :documentId AND text LIKE '%' || :query || '%' ORDER BY pageNumber ASC")
    suspend fun searchInDocument(documentId: String, query: String): List<ExtractedPageTextEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ExtractedPageTextEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ExtractedPageTextEntity>)
}

@Dao
interface OcrMetadataDao {
    @Query("SELECT * FROM ocr_metadata WHERE documentId = :documentId LIMIT 1")
    fun observeForDocument(documentId: String): Flow<OcrMetadataEntity?>

    @Query("SELECT * FROM ocr_metadata WHERE documentId = :documentId LIMIT 1")
    suspend fun getForDocument(documentId: String): OcrMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: OcrMetadataEntity)
}

@Dao
interface UserCollectionDao {
    @Query("SELECT * FROM user_collections ORDER BY name ASC")
    fun observeAll(): Flow<List<UserCollectionEntity>>

    @Query("SELECT * FROM user_collections")
    suspend fun getAllOnce(): List<UserCollectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(collection: UserCollectionEntity): Long

    @Query("DELETE FROM user_collections WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM user_collections")
    suspend fun deleteAll()
}
