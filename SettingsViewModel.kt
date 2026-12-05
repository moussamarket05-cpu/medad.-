package com.medad.reader.ui.screens.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.medad.reader.data.backup.BackupManager
import com.medad.reader.data.backup.BackupPayload
import com.medad.reader.data.preferences.AppPreferences
import com.medad.reader.data.preferences.AppPreferencesRepository
import com.medad.reader.data.preferences.ReadingBackground
import com.medad.reader.data.preferences.ReadingDirection
import com.medad.reader.data.preferences.ThemeMode
import com.medad.reader.ocr.OcrModelInfo
import com.medad.reader.ocr.TessDataManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val prefsRepo: AppPreferencesRepository,
    private val backupManager: BackupManager,
    private val tessDataManager: TessDataManager
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    private val _ocrModelInfo = MutableStateFlow(tessDataManager.getModelInfo())
    val ocrModelInfo: StateFlow<OcrModelInfo> = _ocrModelInfo.asStateFlow()

    private val _pendingRestorePayload = MutableStateFlow<BackupPayload?>(null)
    val pendingRestorePayload: StateFlow<BackupPayload?> = _pendingRestorePayload.asStateFlow()

    private val _messages = MutableSharedFlow<String>()
    val messages = _messages.asSharedFlow()

    init {
        refreshOcrStatus()
    }

    fun refreshOcrStatus() {
        viewModelScope.launch {
            tessDataManager.ensureArabicModelReady()
            _ocrModelInfo.value = tessDataManager.getModelInfo()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun setReadingBackground(bg: ReadingBackground) {
        viewModelScope.launch { prefsRepo.setReadingBackground(bg) }
    }

    fun setFontSize(size: Float) {
        viewModelScope.launch { prefsRepo.setFontSizeSp(size) }
    }

    fun setLineSpacing(spacing: Float) {
        viewModelScope.launch { prefsRepo.setLineSpacing(spacing) }
    }

    fun setDefaultDirection(dir: ReadingDirection) {
        viewModelScope.launch { prefsRepo.setDefaultReadingDirection(dir) }
    }

    fun setDefaultInversion(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDefaultColorInversion(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setKeepScreenOn(enabled) }
    }

    fun setBrightness(level: Float) {
        viewModelScope.launch { prefsRepo.setBrightnessLevel(level) }
    }

    fun setDefaultAutoScrollSeconds(seconds: Int) {
        viewModelScope.launch { prefsRepo.setDefaultAutoScrollSeconds(seconds) }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setBiometricLockEnabled(enabled) }
    }

    fun importOcrModel(uri: Uri) {
        viewModelScope.launch {
            val res = tessDataManager.importModelFromUri(uri)
            if (res.isSuccess) {
                _ocrModelInfo.value = tessDataManager.getModelInfo()
                _messages.emit("تم استيراد نموذج اللغة العربية للـ OCR بنجاح.")
            } else {
                _messages.emit(res.exceptionOrNull()?.message ?: "فشل استيراد نموذج OCR.")
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.exportToUri(uri)
            if (res.isSuccess) {
                _messages.emit("تم تصدير النسخة الاحتياطية بنجاح.")
            } else {
                _messages.emit(res.exceptionOrNull()?.message ?: "تعذّر إنشاء النسخة الاحتياطية.")
            }
        }
    }

    fun prepareRestoreFromUri(uri: Uri) {
        viewModelScope.launch {
            val res = backupManager.parseBackupFromUri(uri)
            if (res.isSuccess) {
                _pendingRestorePayload.value = res.getOrNull()
            } else {
                _messages.emit(res.exceptionOrNull()?.message ?: "ملف النسخة الاحتياطية غير صالح.")
            }
        }
    }

    fun confirmRestore() {
        val payload = _pendingRestorePayload.value ?: return
        _pendingRestorePayload.value = null
        viewModelScope.launch {
            val res = backupManager.applyBackup(payload)
            if (res.isSuccess) {
                _messages.emit("تمت استعادة الإعدادات والبيانات بنجاح.")
            } else {
                _messages.emit(res.exceptionOrNull()?.message ?: "فشلت عملية الاستعادة.")
            }
        }
    }

    fun cancelRestore() {
        _pendingRestorePayload.value = null
    }

    class Factory(
        private val prefsRepo: AppPreferencesRepository,
        private val backupManager: BackupManager,
        private val tessDataManager: TessDataManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(prefsRepo, backupManager, tessDataManager) as T
    }
}
