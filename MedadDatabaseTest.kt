package com.medad.reader

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.medad.reader.data.db.BookmarkEntity
import com.medad.reader.data.db.DocumentEntity
import com.medad.reader.data.db.DocumentPreferenceEntity
import com.medad.reader.data.db.FavoriteEntity
import com.medad.reader.data.db.MedadDatabase
import com.medad.reader.data.db.ReadingProgressEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MedadDatabaseTest {
    private lateinit var db: MedadDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MedadDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun persistsDocumentsFavoritesProgressBookmarksAndPreferences() = runBlocking {
        val doc = DocumentEntity(
            id = "doc-123",
            title = "مقدمة ابن خلدون.pdf",
            uriString = "content://com.android.providers.downloads/document/123",
            format = "PDF",
            fileSizeBytes = 1024000L,
            pageCount = 250,
            importedAt = 1000L
        )
        db.documentDao().upsert(doc)
        db.favoriteDao().addFavorite(FavoriteEntity("doc-123", 1001L))
        db.readingProgressDao().upsert(
            ReadingProgressEntity(
                documentId = "doc-123",
                currentPage = 42,
                progressPercent = 0.17f,
                updatedAt = 1002L
            )
        )
        db.bookmarkDao().insert(BookmarkEntity(documentId = "doc-123", pageNumber = 42, label = "فصل مهم", createdAt = 1003L))
        db.documentPreferenceDao().upsert(DocumentPreferenceEntity(documentId = "doc-123", autoScrollDurationSeconds = 210))

        val favs = db.documentDao().observeFavoritesWithDetails().first()
        assertEquals(1, favs.size)
        assertEquals(42, favs.first().currentPage)

        val bookmarks = db.bookmarkDao().observeForDocument("doc-123").first()
        assertEquals(1, bookmarks.size)
        assertEquals("فصل مهم", bookmarks.first().label)

        val pref = db.documentPreferenceDao().getPreference("doc-123")
        assertNotNull(pref)
        assertEquals(210, pref?.autoScrollDurationSeconds)
    }
}
