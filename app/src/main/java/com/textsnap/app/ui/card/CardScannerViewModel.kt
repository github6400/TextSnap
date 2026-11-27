package com.textsnap.app.ui.card

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.card.BusinessCardData
import com.textsnap.app.card.BusinessCardParser
import com.textsnap.app.data.local.UserPreferencesRepository
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.ocr.ImageUtils
import com.textsnap.app.ocr.TextRecognitionEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CardScannerUiState(
    val imagePath: String? = null,
    val cardData: BusinessCardData = BusinessCardData(),
    val isProcessing: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class CardScannerViewModel @Inject constructor(
    private val textRecognitionEngine: TextRecognitionEngine,
    private val noteRepository: NoteRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CardScannerUiState())
    val uiState: StateFlow<CardScannerUiState> = _uiState.asStateFlow()

    fun scanFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val path = ImageUtils.copyUriToInternalScanFile(context, uri)
            if (path != null) {
                scanFromPath(path)
            } else {
                _uiState.update { it.copy(isProcessing = false, errorMessage = "Unable to load card image.") }
            }
        }
    }

    fun scanFromPath(path: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, imagePath = path, errorMessage = null) }
            val bitmap = ImageUtils.loadCorrectedBitmapFromFile(path)
            if (bitmap == null) {
                _uiState.update { it.copy(isProcessing = false, errorMessage = "Unable to read image.") }
                return@launch
            }
            val prefs = preferencesRepository.preferencesFlow.first()
            textRecognitionEngine.recognizeFromBitmap(bitmap, prefs.defaultOcrLanguage)
                .onSuccess { result ->
                    val parsed = BusinessCardParser.parse(result.fullText)
                    _uiState.update { it.copy(cardData = parsed, isProcessing = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "OCR failed")
                    }
                }
            bitmap.recycle()
        }
    }

    fun updateField(transform: (BusinessCardData) -> BusinessCardData) {
        _uiState.update { it.copy(cardData = transform(it.cardData)) }
    }

    fun saveCardAsNote(onSaved: (Long) -> Unit) {
        val card = _uiState.value.cardData
        val body = buildString {
            if (card.fullName.isNotBlank()) appendLine("Name: ${card.fullName}")
            if (card.jobTitle.isNotBlank()) appendLine("Title: ${card.jobTitle}")
            if (card.company.isNotBlank()) appendLine("Company: ${card.company}")
            if (card.phone.isNotBlank()) appendLine("Mobile: ${card.phone}")
            if (card.email.isNotBlank()) appendLine("Email: ${card.email}")
            if (card.website.isNotBlank()) appendLine("Website: ${card.website}")
            if (card.address.isNotBlank()) appendLine("Address: ${card.address}")
        }.trim()
        if (body.isEmpty()) return

        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val noteId = noteRepository.saveNote(
                title = card.fullName.ifBlank { card.company.ifBlank { "Visiting Card" } },
                content = body,
                rawOcrText = card.rawText,
                folderId = prefs.defaultFolderId,
                tags = "visiting-card",
                imagePath = _uiState.value.imagePath
            )
            onSaved(noteId)
        }
    }
}
