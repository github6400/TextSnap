package com.textsnap.app.ui.scanner

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.mlkit.vision.common.InputImage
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

data class ScannerUiState(
    val liveTextEnabled: Boolean = true,
    val liveDetectedText: String = "",
    val isBatchMode: Boolean = false,
    val batchImagePaths: List<String> = emptyList(),
    val isExtractingBatch: Boolean = false
)

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val textRecognitionEngine: TextRecognitionEngine,
    private val noteRepository: NoteRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    private var lastLiveAnalysisMs = 0L
    private var isAnalyzingFrame = false

    fun toggleLiveText() {
        _uiState.update {
            it.copy(
                liveTextEnabled = !it.liveTextEnabled,
                liveDetectedText = if (it.liveTextEnabled) "" else it.liveDetectedText
            )
        }
    }

    fun toggleBatchMode() {
        _uiState.update {
            it.copy(
                isBatchMode = !it.isBatchMode,
                batchImagePaths = if (it.isBatchMode) emptyList() else it.batchImagePaths
            )
        }
    }

    fun addBatchImage(path: String) {
        _uiState.update { it.copy(batchImagePaths = it.batchImagePaths + path) }
    }

    fun removeLastBatchImage() {
        _uiState.update {
            it.copy(batchImagePaths = it.batchImagePaths.dropLast(1))
        }
    }

    @OptIn(ExperimentalGetImage::class)
    fun analyzeLiveFrame(imageProxy: ImageProxy) {
        val state = _uiState.value
        val now = System.currentTimeMillis()
        // Throttle to ~650ms for battery & thermal efficiency
        if (!state.liveTextEnabled || isAnalyzingFrame || (now - lastLiveAnalysisMs) < 650L) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        isAnalyzingFrame = true
        lastLiveAnalysisMs = now
        val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        viewModelScope.launch {
            try {
                textRecognitionEngine.recognizeLiveFrame(inputImage)
                    .onSuccess { result ->
                        _uiState.update { it.copy(liveDetectedText = result.fullText) }
                    }
            } finally {
                isAnalyzingFrame = false
                imageProxy.close()
            }
        }
    }

    fun saveLiveTextAsNote(onSaved: (Long) -> Unit) {
        val text = _uiState.value.liveDetectedText.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val noteId = noteRepository.saveNote(
                title = "",
                content = text,
                rawOcrText = text,
                folderId = prefs.defaultFolderId,
                ocrLanguage = prefs.defaultOcrLanguage.tessLang
            )
            onSaved(noteId)
        }
    }

    fun extractBatchToNote(onSaved: (Long) -> Unit) {
        val paths = _uiState.value.batchImagePaths
        if (paths.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExtractingBatch = true) }
            val prefs = preferencesRepository.preferencesFlow.first()
            val combined = StringBuilder()

            paths.forEachIndexed { idx, path ->
                val bitmap = ImageUtils.loadCorrectedBitmapFromFile(path)
                if (bitmap != null) {
                    textRecognitionEngine.recognizeFromBitmap(bitmap, prefs.defaultOcrLanguage)
                        .onSuccess { result ->
                            if (result.fullText.isNotBlank()) {
                                if (combined.isNotEmpty()) combined.append("\n\n--- Page ${idx + 1} ---\n\n")
                                combined.append(result.fullText)
                            }
                        }
                    bitmap.recycle()
                }
            }

            val finalText = combined.toString().trim()
            val noteId = noteRepository.saveNote(
                title = "Batch Scan (${paths.size} pages)",
                content = finalText.ifEmpty { "No text detected across ${paths.size} scanned pages." },
                rawOcrText = finalText,
                folderId = prefs.defaultFolderId,
                imagePath = paths.firstOrNull(),
                ocrLanguage = prefs.defaultOcrLanguage.tessLang
            )
            _uiState.update { it.copy(isExtractingBatch = false, batchImagePaths = emptyList()) }
            onSaved(noteId)
        }
    }

    fun importGalleryImage(context: Context, uri: Uri, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val path = ImageUtils.copyUriToInternalScanFile(context, uri)
            if (path != null) onReady(path)
        }
    }
}
