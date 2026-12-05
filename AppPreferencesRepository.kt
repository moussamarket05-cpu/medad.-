package com.medad.reader.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "medad_settings")

enum class ThemeMode(val labelAr: String) {
    SYSTEM("تلقائي (حسب النظام)"),
    LIGHT("فاتح"),
    DARK("داكن")
}

enum class ReadingBackground(val labelAr: String, val colorHex: Long, val textColorHex: Long) {
    PAPER("ورقي دافئ", 0xFFF7F2E8, 0xFF1F1B16),
    WHITE("أبيض نقي", 0xFFFFFFFF, 0xFF141414),
    SEPIA("سيبيا هادئ", 0xFFEDE0C8, 0xFF3E2C1C),
    NIGHT("ليلي مريح", 0xFF1A1D21, 0xFFE6E1D8),
    AMOLED("أسود AMOLED", 0xFF000000, 0xFFDADADA)
}

enum class ReadingDirection(val labelAr: String) {
    VERTICAL("عمودي مستمر"),
    HORIZONTAL("أفقي (صفحة بصفحة)")
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val readingBackground: ReadingBackground = ReadingBackground.PAPER,
    val fontSizeSp: Float = 18f,
    val lineSpacing: Float = 1.6f,
    val defaultReadingDirection: ReadingDirection = ReadingDirection.VERTICAL,
    val defaultColorInversion: Boolean = false,
    val keepScreenOn: Boolean = true,
    val brightnessLevel: Float = -1f, // -1f = system brightness
    val defaultAutoScrollSeconds: Int = 180,
    val biometricLockEnabled: Boolean = false,
    val isGridLayout: Boolean = false
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READING_BG = stringPreferencesKey("reading_bg")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val LINE_SPACING = floatPreferencesKey("line_spacing")
        val READING_DIR = stringPreferencesKey("reading_dir")
        val DEFAULT_INVERSION = booleanPreferencesKey("default_inversion")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val BRIGHTNESS = floatPreferencesKey("brightness")
        val AUTO_SCROLL_SEC = intPreferencesKey("auto_scroll_sec")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val GRID_LAYOUT = booleanPreferencesKey("grid_layout")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        AppPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            readingBackground = prefs[Keys.READING_BG]?.let { runCatching { ReadingBackground.valueOf(it) }.getOrNull() }
                ?: ReadingBackground.PAPER,
            fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 18f,
            lineSpacing = prefs[Keys.LINE_SPACING] ?: 1.6f,
            defaultReadingDirection = prefs[Keys.READING_DIR]?.let { runCatching { ReadingDirection.valueOf(it) }.getOrNull() }
                ?: ReadingDirection.VERTICAL,
            defaultColorInversion = prefs[Keys.DEFAULT_INVERSION] ?: false,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            brightnessLevel = prefs[Keys.BRIGHTNESS] ?: -1f,
            defaultAutoScrollSeconds = prefs[Keys.AUTO_SCROLL_SEC] ?: 180,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            isGridLayout = prefs[Keys.GRID_LAYOUT] ?: false
        )
    }

    suspend fun getSnapshot(): AppPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setReadingBackground(bg: ReadingBackground) {
        context.dataStore.edit { it[Keys.READING_BG] = bg.name }
    }

    suspend fun setFontSizeSp(size: Float) {
        context.dataStore.edit { it[Keys.FONT_SIZE_SP] = size.coerceIn(12f, 34f) }
    }

    suspend fun setLineSpacing(spacing: Float) {
        context.dataStore.edit { it[Keys.LINE_SPACING] = spacing.coerceIn(1.1f, 2.5f) }
    }

    suspend fun setDefaultReadingDirection(dir: ReadingDirection) {
        context.dataStore.edit { it[Keys.READING_DIR] = dir.name }
    }

    suspend fun setDefaultColorInversion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DEFAULT_INVERSION] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setBrightnessLevel(level: Float) {
        context.dataStore.edit { it[Keys.BRIGHTNESS] = level }
    }

    suspend fun setDefaultAutoScrollSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.AUTO_SCROLL_SEC] = seconds.coerceIn(10, 3600) }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setGridLayout(grid: Boolean) {
        context.dataStore.edit { it[Keys.GRID_LAYOUT] = grid }
    }

    suspend fun restoreFromBackup(prefs: AppPreferences) {
        context.dataStore.edit { edit ->
            edit[Keys.THEME_MODE] = prefs.themeMode.name
            edit[Keys.READING_BG] = prefs.readingBackground.name
            edit[Keys.FONT_SIZE_SP] = prefs.fontSizeSp
            edit[Keys.LINE_SPACING] = prefs.lineSpacing
            edit[Keys.READING_DIR] = prefs.defaultReadingDirection.name
            edit[Keys.DEFAULT_INVERSION] = prefs.defaultColorInversion
            edit[Keys.KEEP_SCREEN_ON] = prefs.keepScreenOn
            edit[Keys.BRIGHTNESS] = prefs.brightnessLevel
            edit[Keys.AUTO_SCROLL_SEC] = prefs.defaultAutoScrollSeconds
            edit[Keys.BIOMETRIC_LOCK] = prefs.biometricLockEnabled
            edit[Keys.GRID_LAYOUT] = prefs.isGridLayout
        }
    }
}
