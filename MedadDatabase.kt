package com.medad.reader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentEntity::class,
        FavoriteEntity::class,
        ReadingProgressEntity::class,
        BookmarkEntity::class,
        NoteEntity::class,
        HighlightEntity::class,
        ReadingHistoryEntity::class,
        DocumentPreferenceEntity::class,
        ExtractedPageTextEntity::class,
        OcrMetadataEntity::class,
        UserCollectionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MedadDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun noteDao(): NoteDao
    abstract fun highlightDao(): HighlightDao
    abstract fun readingHistoryDao(): ReadingHistoryDao
    abstract fun documentPreferenceDao(): DocumentPreferenceDao
    abstract fun extractedPageTextDao(): ExtractedPageTextDao
    abstract fun ocrMetadataDao(): OcrMetadataDao
    abstract fun userCollectionDao(): UserCollectionDao

    companion object {
        @Volatile
        private var INSTANCE: MedadDatabase? = null

        fun getInstance(context: Context): MedadDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MedadDatabase::class.java,
                    "medad.db"
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
