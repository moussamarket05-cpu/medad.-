package com.medad.reader.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.medad.reader.data.db.BookmarkEntity
import com.medad.reader.data.db.DocumentEntity
import com.medad.reader.data.db.DocumentPreferenceEntity
import com.medad.reader.data.db.FavoriteEntity
import com.medad.reader.data.db.HighlightEntity
import com.medad.reader.data.db.MedadDatabase
import com.medad.reader.data.db.NoteEntity
import com.medad.reader.data.db.ReadingHistoryEntity
import com.medad.reader.data.db.ReadingProgressEntity
import com.medad.reader.data.db.UserCollectionEntity
import com.medad.reader.data.preferences.AppPreferences
import com.medad.reader.data.preferences.AppPreferencesRepository
import com.medad.reader.data.preferences.ReadingBackground
import com.medad.reader.data.preferences.ReadingDirection
import com.medad.reader.data.preferences.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BackupManager(
    private val context: Context,
    private val db: MedadDatabase,
    private val prefsRepo: AppPreferencesRepository
) {
    suspend fun exportToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        return@withContext try {
            val prefs = prefsRepo.getSnapshot()
            val docs = db.documentDao().getAllOnce()
            val payload = BackupPayload(
                createdAt = System.currentTimeMillis(),
                settings = BackupSettings(
                    themeMode = prefs.themeMode.name,
                    readingBackground = prefs.readingBackground.name,
                    fontSizeSp = prefs.fontSizeSp,
                    lineSpacing = prefs.lineSpacing,
                    defaultReadingDirection = prefs.defaultReadingDirection.name,
                    defaultColorInversion = prefs.defaultColorInversion,
                    keepScreenOn = prefs.keepScreenOn,
                    brightnessLevel = prefs.brightnessLevel,
                    defaultAutoScrollSeconds = prefs.defaultAutoScrollSeconds,
                    biometricLockEnabled = prefs.biometricLockEnabled,
                    isGridLayout = prefs.isGridLayout
                ),
                documentIndex = docs.map {
                    BackupDocumentMeta(
                        id = it.id,
                        title = it.title,
                        uriString = it.uriString,
                        format = it.format,
                        fileSizeBytes = it.fileSizeBytes,
                        pageCount = it.pageCount,
                        category = it.category,
                        folderName = it.folderName,
                        isPinned = it.isPinned,
                        importedAt = it.importedAt,
                        lastOpenedAt = it.lastOpenedAt
                    )
                },
                favorites = db.favoriteDao().getAllOnce().map { BackupFavorite(it.documentId, it.addedAt) },
                bookmarks = db.bookmarkDao().getAllOnce().map { BackupBookmark(it.documentId, it.pageNumber, it.label, it.createdAt) },
                notes = db.noteDao().getAllOnce().map { BackupNote(it.documentId, it.pageNumber, it.content, it.createdAt, it.updatedAt) },
                highlights = db.highlightDao().getAllOnce().map {
                    BackupHighlight(it.documentId, it.pageNumber, it.selectedText, it.colorHex, it.startOffset, it.endOffset, it.isNativeAnnotation, it.createdAt)
                },
                readingProgress = db.readingProgressDao().getAllOnce().map {
                    BackupReadingProgress(it.documentId, it.currentPage, it.scrollOffsetY, it.chapterIndex, it.progressPercent, it.totalReadingTimeSeconds, it.updatedAt)
                },
                readingHistory = db.readingHistoryDao().getAllOnce().map { BackupReadingHistory(it.documentId, it.openedAt, it.durationSeconds) },
                documentPreferences = db.documentPreferenceDao().getAllOnce().map {
                    BackupDocumentPreference(
                        it.documentId,
                        it.colorInversionOverride,
                        it.excludeFromGlobalInversion,
                        it.autoScrollDurationSeconds,
                        it.readingBackground,
                        it.fontSizeSp,
                        it.lineSpacing,
                        it.readingDirection,
                        it.twoPageMode
                    )
                },
                collections = db.userCollectionDao().getAllOnce().map { BackupCollection(it.name, it.createdAt) }
            )
            val encoded = BackupSerializer.encode(payload)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(encoded.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: return@withContext Result.failure(IllegalStateException("تعذّر فتح ملف الوجهة للكتابة."))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun parseBackupFromUri(uri: Uri): Result<BackupPayload> = withContext(Dispatchers.IO) {
        return@withContext try {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: return@withContext Result.failure(IllegalStateException("تعذّر قراءة ملف النسخ الاحتياطي."))
            BackupSerializer.decodeAndValidate(raw)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun applyBackup(payload: BackupPayload): Result<Unit> = withContext(Dispatchers.IO) {
        return@withContext try {
            val restoredPrefs = AppPreferences(
                themeMode = runCatching { ThemeMode.valueOf(payload.settings.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
                readingBackground = runCatching { ReadingBackground.valueOf(payload.settings.readingBackground) }.getOrDefault(ReadingBackground.PAPER),
                fontSizeSp = payload.settings.fontSizeSp,
                lineSpacing = payload.settings.lineSpacing,
                defaultReadingDirection = runCatching { ReadingDirection.valueOf(payload.settings.defaultReadingDirection) }.getOrDefault(ReadingDirection.VERTICAL),
                defaultColorInversion = payload.settings.defaultColorInversion,
                keepScreenOn = payload.settings.keepScreenOn,
                brightnessLevel = payload.settings.brightnessLevel,
                defaultAutoScrollSeconds = payload.settings.defaultAutoScrollSeconds,
                biometricLockEnabled = payload.settings.biometricLockEnabled,
                isGridLayout = payload.settings.isGridLayout
            )
            prefsRepo.restoreFromBackup(restoredPrefs)

            db.withTransaction {
                db.favoriteDao().deleteAll()
                db.bookmarkDao().deleteAll()
                db.noteDao().deleteAll()
                db.highlightDao().deleteAll()
                db.readingProgressDao().deleteAll()
                db.readingHistoryDao().deleteAll()
                db.documentPreferenceDao().deleteAll()
                db.userCollectionDao().deleteAll()

                payload.documentIndex.forEach { doc ->
                    val existing = db.documentDao().getById(doc.id)
                    if (existing == null) {
                        db.documentDao().upsert(
                            DocumentEntity(
                                id = doc.id,
                                title = doc.title,
                                uriString = doc.uriString,
                                format = doc.format,
                                fileSizeBytes = doc.fileSizeBytes,
                                pageCount = doc.pageCount,
                                category = doc.category,
                                folderName = doc.folderName,
                                isPinned = doc.isPinned,
                                importedAt = doc.importedAt,
                                lastOpenedAt = doc.lastOpenedAt,
                                isMissingPermission = true // SAF URI may need re-grant after restore
                            )
                        )
                    }
                }

                val existingIds = db.documentDao().getAllOnce().map { it.id }.toSet()

                payload.collections.forEach { db.userCollectionDao().insert(UserCollectionEntity(name = it.name, createdAt = it.createdAt)) }
                payload.favorites.filter { it.documentId in existingIds }.forEach {
                    db.favoriteDao().addFavorite(FavoriteEntity(it.documentId, it.addedAt))
                }
                payload.bookmarks.filter { it.documentId in existingIds }.forEach {
                    db.bookmarkDao().insert(BookmarkEntity(documentId = it.documentId, pageNumber = it.pageNumber, label = it.label, createdAt = it.createdAt))
                }
                payload.notes.filter { it.documentId in existingIds }.forEach {
                    db.noteDao().insert(NoteEntity(documentId = it.documentId, pageNumber = it.pageNumber, content = it.content, createdAt = it.createdAt, updatedAt = it.updatedAt))
                }
                payload.highlights.filter { it.documentId in existingIds }.forEach {
                    db.highlightDao().insert(HighlightEntity(documentId = it.documentId, pageNumber = it.pageNumber, selectedText = it.selectedText, colorHex = it.colorHex, startOffset = it.startOffset, endOffset = it.endOffset, isNativeAnnotation = it.isNativeAnnotation, createdAt = it.createdAt))
                }
                payload.readingProgress.filter { it.documentId in existingIds }.forEach {
                    db.readingProgressDao().upsert(ReadingProgressEntity(it.documentId, it.currentPage, it.scrollOffsetY, it.chapterIndex, it.progressPercent, it.totalReadingTimeSeconds, it.updatedAt))
                }
                payload.readingHistory.filter { it.documentId in existingIds }.forEach {
                    db.readingHistoryDao().insert(ReadingHistoryEntity(documentId = it.documentId, openedAt = it.openedAt, durationSeconds = it.durationSeconds))
                }
                payload.documentPreferences.filter { it.documentId in existingIds }.forEach {
                    db.documentPreferenceDao().upsert(DocumentPreferenceEntity(it.documentId, it.colorInversionOverride, it.excludeFromGlobalInversion, it.autoScrollDurationSeconds, it.readingBackground, it.fontSizeSp, it.lineSpacing, it.readingDirection, it.twoPageMode))
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
