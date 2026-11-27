package com.textsnap.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "textsnap_prefs")

enum class ThemeMode(val value: Int, val label: String) {
    SYSTEM(0, "System Default"),
    LIGHT(1, "Light"),
    DARK(2, "Dark");

    companion object {
        fun fromValue(value: Int): ThemeMode = entries.firstOrNull { it.value == value } ?: SYSTEM
    }
}

enum class OcrLanguageMode(val value: Int, val label: String, val tessLang: String) {
    MIXED_BANGLA_ENGLISH(0, "Bangla + English (Mixed)", "ben+eng"),
    ENGLISH(1, "English", "eng"),
    BANGLA(2, "Bangla (বাংলা)", "ben");

    companion object {
        fun fromValue(value: Int): OcrLanguageMode =
            entries.firstOrNull { it.value == value } ?: MIXED_BANGLA_ENGLISH
    }
}

enum class ExportFormat(val value: Int, val label: String, val extension: String) {
    PDF(0, "PDF Document (.pdf)", "pdf"),
    TXT(1, "Plain Text (.txt)", "txt"),
    CSV(2, "CSV Table (.csv)", "csv"),
    XLSX(3, "Excel Workbook (.xlsx)", "xlsx");

    companion object {
        fun fromValue(value: Int): ExportFormat = entries.firstOrNull { it.value == value } ?: PDF
    }
}

data class UserPreferences(
    val autoSaveOcrToNote: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val storeOriginalScanImages: Boolean = true,
    val defaultFolderId: Long? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultOcrLanguage: OcrLanguageMode = OcrLanguageMode.MIXED_BANGLA_ENGLISH,
    val defaultExportFormat: ExportFormat = ExportFormat.PDF
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val AUTO_SAVE_OCR = booleanPreferencesKey("auto_save_ocr_to_note")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback_enabled")
        val STORE_ORIGINAL_IMAGES = booleanPreferencesKey("store_original_scan_images")
        val DEFAULT_FOLDER_ID = longPreferencesKey("default_folder_id")
        val THEME_MODE = intPreferencesKey("theme_mode")
        val DEFAULT_OCR_LANG = intPreferencesKey("default_ocr_language")
        val DEFAULT_EXPORT_FORMAT = intPreferencesKey("default_export_format")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            autoSaveOcrToNote = prefs[Keys.AUTO_SAVE_OCR] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            storeOriginalScanImages = prefs[Keys.STORE_ORIGINAL_IMAGES] ?: true,
            defaultFolderId = prefs[Keys.DEFAULT_FOLDER_ID]?.takeIf { it > 0L },
            themeMode = ThemeMode.fromValue(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.value),
            defaultOcrLanguage = OcrLanguageMode.fromValue(
                prefs[Keys.DEFAULT_OCR_LANG] ?: OcrLanguageMode.MIXED_BANGLA_ENGLISH.value
            ),
            defaultExportFormat = ExportFormat.fromValue(
                prefs[Keys.DEFAULT_EXPORT_FORMAT] ?: ExportFormat.PDF.value
            )
        )
    }

    suspend fun setAutoSaveOcr(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE_OCR] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setStoreOriginalImages(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STORE_ORIGINAL_IMAGES] = enabled }
    }

    suspend fun setDefaultFolderId(folderId: Long?) {
        context.dataStore.edit { prefs ->
            if (folderId == null) prefs.remove(Keys.DEFAULT_FOLDER_ID)
            else prefs[Keys.DEFAULT_FOLDER_ID] = folderId
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.value }
    }

    suspend fun setDefaultOcrLanguage(language: OcrLanguageMode) {
        context.dataStore.edit { it[Keys.DEFAULT_OCR_LANG] = language.value }
    }

    suspend fun setDefaultExportFormat(format: ExportFormat) {
        context.dataStore.edit { it[Keys.DEFAULT_EXPORT_FORMAT] = format.value }
    }
}
