package com.textsnap.app.ui.ocr

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.data.local.OcrLanguageMode
import com.textsnap.app.data.local.UserPreferencesRepository
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.ocr.ImageUtils
import com.textsnap.app.ocr.OcrResult
import com.textsnap.app.ocr.OcrTextAssembler
import com.textsnap.app.ocr.SelectionGranularity
import com.textsnap.app.ocr.TextRecognitionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject

data class TextSelectionUiState(
    val imagePath: String = "",
    val bitmap: Bitmap? = null,
    val ocrResult: OcrResult? = null,
    val languageMode: OcrLanguageMode = OcrLanguageMode.MIXED_BANGLA_ENGLISH,
    val granularity: SelectionGranularity = SelectionGranularity.BLOCK,
    val selectedIds: Set<String> = emptySet(),
    val editableText: String = "",
    val isProcessing: Boolean = true,
    val errorMessage: String? = null,
    val warningMessage: String? = null,
    val autoSavedNoteId: Long? = null
)

@HiltViewModel
class TextSelectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val textRecognitionEngine: TextRecognitionEngine,
    private val noteRepository: NoteRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val rawEncodedPath: String = savedStateHandle["imagePath"] ?: ""
    private val imagePath: String = URLDecoder.decode(rawEncodedPath, StandardCharsets.UTF_8.name())

    private val _uiState = MutableStateFlow(TextSelectionUiState(imagePath = imagePath))
    val uiState: StateFlow<TextSelectionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            _uiState.update { it.copy(languageMode = prefs.defaultOcrLanguage) }
            runOcr(prefs.defaultOcrLanguage)
        }
    }

    fun setLanguageAndRescan(languageMode: OcrLanguageMode) {
        _uiState.update { it.copy(languageMode = languageMode) }
        runOcr(languageMode)
    }

    fun runOcr(languageMode: OcrLanguageMode = _uiState.value.languageMode) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, warningMessage = null) }
            val bitmap = _uiState.value.bitmap ?: ImageUtils.loadCorrectedBitmapFromFile(imagePath)
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Unable to load scanned image."
                    )
                }
                return@launch
            }

            textRecognitionEngine.recognizeFromBitmap(bitmap, languageMode)
                .onSuccess { result ->
                    val allBlockIds = result.blocks.map { it.id }.toSet()
                    val initialText = if (allBlockIds.isNotEmpty()) {
                        OcrTextAssembler.assembleSelectedBlocks(result.blocks, allBlockIds)
                    } else {
                        result.fullText
                    }

                    val prefs = preferencesRepository.preferencesFlow.first()
                    val persistedImagePath = if (prefs.storeOriginalScanImages) {
                        imagePath
                    } else {
                        runCatching { File(imagePath).delete() }
                        null
                    }

                    var autoSavedId: Long? = null
                    if (prefs.autoSaveOcrToNote && initialText.isNotBlank()) {
                        autoSavedId = noteRepository.saveNote(
                            title = "",
                            content = initialText,
                            rawOcrText = result.fullText,
                            folderId = prefs.defaultFolderId,
                            imagePath = persistedImagePath,
                            ocrLanguage = languageMode.tessLang
                        )
                    }

                    _uiState.update {
                        it.copy(
                            bitmap = bitmap,
                            ocrResult = result,
                            granularity = SelectionGranularity.BLOCK,
                            selectedIds = allBlockIds,
                            editableText = initialText,
                            isProcessing = false,
                            warningMessage = result.warningMessage,
                            autoSavedNoteId = autoSavedId
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            bitmap = bitmap,
                            isProcessing = false,
                            errorMessage = error.localizedMessage ?: "OCR failed"
                        )
                    }
                }
        }
    }

    fun setGranularity(granularity: SelectionGranularity) {
        val result = _uiState.value.ocrResult ?: return
        val newSelectedIds = when (granularity) {
            SelectionGranularity.BLOCK -> result.blocks.map { it.id }.toSet()
            SelectionGranularity.LINE -> result.allLines.map { it.id }.toSet()
            SelectionGranularity.WORD -> result.allWords.map { it.id }.toSet()
        }
        val text = assembleText(result, granularity, newSelectedIds)
        _uiState.update {
            it.copy(
                granularity = granularity,
                selectedIds = newSelectedIds,
                editableText = text
            )
        }
    }

    fun toggleItemSelection(id: String) {
        val state = _uiState.value
        val result = state.ocrResult ?: return
        val updatedIds = if (id in state.selectedIds) {
            state.selectedIds - id
        } else {
            state.selectedIds + id
        }
        _uiState.update {
            it.copy(
                selectedIds = updatedIds,
                editableText = assembleText(result, state.granularity, updatedIds)
            )
        }
    }

    fun selectAll() {
        val state = _uiState.value
        val result = state.ocrResult ?: return
        val allIds = when (state.granularity) {
            SelectionGranularity.BLOCK -> result.blocks.map { it.id }.toSet()
            SelectionGranularity.LINE -> result.allLines.map { it.id }.toSet()
            SelectionGranularity.WORD -> result.allWords.map { it.id }.toSet()
        }
        _uiState.update {
            it.copy(
                selectedIds = allIds,
                editableText = assembleText(result, state.granularity, allIds)
            )
        }
    }

    fun clearSelectionAndText() {
        _uiState.update {
            it.copy(
                selectedIds = emptySet(),
                editableText = ""
            )
        }
    }

    fun onEditableTextChange(newText: String) {
        _uiState.update { it.copy(editableText = newText) }
    }

    fun saveAsNote(createSeparate: Boolean = false, onSaved: (Long) -> Unit) {
        val state = _uiState.value
        val textToSave = state.editableText.ifBlank { state.ocrResult?.fullText.orEmpty() }
        if (textToSave.isBlank()) return

        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val persistedImagePath = if (prefs.storeOriginalScanImages) imagePath else null
            val existingAutoId = if (createSeparate) null else state.autoSavedNoteId
            if (existingAutoId != null) {
                val existing = noteRepository.getNoteById(existingAutoId)
                noteRepository.saveNote(
                    id = existingAutoId,
                    title = existing?.title ?: "",
                    content = textToSave,
                    rawOcrText = state.ocrResult?.fullText,
                    folderId = existing?.folderId,
                    imagePath = persistedImagePath,
                    ocrLanguage = state.languageMode.tessLang
                )
                onSaved(existingAutoId)
            } else {
                val noteId = noteRepository.saveNote(
                    title = "",
                    content = textToSave,
                    rawOcrText = state.ocrResult?.fullText,
                    folderId = prefs.defaultFolderId,
                    imagePath = persistedImagePath,
                    ocrLanguage = state.languageMode.tessLang
                )
                onSaved(noteId)
            }
        }
    }

    private fun assembleText(
        result: OcrResult,
        granularity: SelectionGranularity,
        selectedIds: Set<String>
    ): String {
        return when (granularity) {
            SelectionGranularity.BLOCK -> OcrTextAssembler.assembleSelectedBlocks(result.blocks, selectedIds)
            SelectionGranularity.LINE -> OcrTextAssembler.assembleSelectedLines(result.allLines, selectedIds)
            SelectionGranularity.WORD -> OcrTextAssembler.assembleSelectedWords(result.allWords, selectedIds)
        }
    }
}
