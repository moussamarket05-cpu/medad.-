package com.medad.reader

import android.app.Application
import com.medad.reader.data.backup.BackupManager
import com.medad.reader.data.db.MedadDatabase
import com.medad.reader.data.preferences.AppPreferencesRepository
import com.medad.reader.data.repository.LibraryRepository
import com.medad.reader.ocr.TessDataManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AppContainer(application: Application) {
    val database: MedadDatabase = MedadDatabase.getInstance(application)
    val preferencesRepository: AppPreferencesRepository = AppPreferencesRepository(application)
    val libraryRepository: LibraryRepository = LibraryRepository(application, database)
    val tessDataManager: TessDataManager = TessDataManager(application)
    val backupManager: BackupManager = BackupManager(application, database, preferencesRepository)
}

class MedadApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        container = AppContainer(this)
    }
}
