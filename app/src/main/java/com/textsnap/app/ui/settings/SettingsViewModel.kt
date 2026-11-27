package com.textsnap.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.data.local.ExportFormat
import com.textsnap.app.data.local.FolderEntity
import com.textsnap.app.data.local.OcrLanguageMode
import com.textsnap.app.data.local.ThemeMode
import com.textsnap.app.data.local.UserPreferences
import com.textsnap.app.data.local.UserPreferencesRepository
import com.textsnap.app.data.repository.FolderRepository
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.ocr.ImageUtils
import com.textsnap.app.ocr.TessDataManager
import com.textsnap.app.ocr.TessDataStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val folders: List<FolderEntity> = emptyList(),
    val scanCount: Int = 0,
    val scanBytes: Long = 0L,
    val tessDataStatus: TessDataStatus = TessDataStatus(false, false, "")
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val folderRepository: FolderRepository,
    private val noteRepository: NoteRepository,
    private val tessDataManager: TessDataManager
) : ViewModel() {

    private val storageInfo = MutableStateFlow(0 to 0L)
    private val tessStatus = MutableStateFlow(TessDataStatus(false, false, ""))

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        folderRepository.observeAllFolders(),
        storageInfo,
        tessStatus
    ) { prefs, folders, (count, bytes), tess ->
        SettingsUiState(
            preferences = prefs,
            folders = folders,
            scanCount = count,
            scanBytes = bytes,
            tessDataStatus = tess
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    init {
        refreshInfo()
    }

    fun refreshInfo() {
        viewModelScope.launch {
            storageInfo.value = ImageUtils.getScansStorageInfo(context)
            tessStatus.value = tessDataManager.getStatus()
        }
    }

    fun setAutoSaveOcr(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoSaveOcr(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHapticFeedback(enabled) }
    }

    fun setStoreOriginalImages(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setStoreOriginalImages(enabled) }
    }

    fun setDefaultFolderId(folderId: Long?) {
        viewModelScope.launch { preferencesRepository.setDefaultFolderId(folderId) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDefaultOcrLanguage(language: OcrLanguageMode) {
        viewModelScope.launch { preferencesRepository.setDefaultOcrLanguage(language) }
    }

    fun setDefaultExportFormat(format: ExportFormat) {
        viewModelScope.launch { preferencesRepository.setDefaultExportFormat(format) }
    }

    fun importTrainedData(uri: Uri, targetFileName: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            tessDataManager.importTrainedData(uri, targetFileName)
                .onSuccess {
                    refreshInfo()
                    onResult("Imported $targetFileName successfully")
                }
                .onFailure { err ->
                    onResult("Import failed: ${err.localizedMessage}")
                }
        }
    }

    fun cleanupOrphanedScans(onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val referenced = noteRepository.getAllReferencedImagePaths()
            val deleted = ImageUtils.cleanupOrphanedScans(context, referenced)
            refreshInfo()
            onDone(deleted)
        }
    }
}
