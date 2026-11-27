package com.textsnap.app.ui.pdf

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.data.local.UserPreferencesRepository
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.ocr.DocumentFilter
import com.textsnap.app.ocr.ImageProcessor
import com.textsnap.app.ocr.ImageUtils
import com.textsnap.app.ocr.TextRecognitionEngine
import com.textsnap.app.pdf.PdfGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class PdfPageItem(
    val id: String,
    val imagePath: String,
    val filter: DocumentFilter = DocumentFilter.MAGIC_COLOR
)

data class PdfScannerUiState(
    val pages: List<PdfPageItem> = emptyList(),
    val isBusy: Boolean = false,
    val generatedPdfFile: File? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class PdfScannerViewModel @Inject constructor(
    private val pdfGenerator: PdfGenerator,
    private val textRecognitionEngine: TextRecognitionEngine,
    private val noteRepository: NoteRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PdfScannerUiState())
    val uiState: StateFlow<PdfScannerUiState> = _uiState.asStateFlow()

    fun addPageFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val path = ImageUtils.copyUriToInternalScanFile(context, uri)
            if (path != null) {
                addPageFromPath(path)
            }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun addPageFromPath(path: String) {
        _uiState.update { state ->
            state.copy(
                pages = state.pages + PdfPageItem(
                    id = "${System.currentTimeMillis()}_${state.pages.size}",
                    imagePath = path
                ),
                generatedPdfFile = null
            )
        }
    }

    fun movePageUp(index: Int) {
        if (index <= 0) return
        _uiState.update { state ->
            val mutable = state.pages.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(index - 1, item)
            state.copy(pages = mutable, generatedPdfFile = null)
        }
    }

    fun movePageDown(index: Int) {
        _uiState.update { state ->
            if (index >= state.pages.lastIndex) return@update state
            val mutable = state.pages.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(index + 1, item)
            state.copy(pages = mutable, generatedPdfFile = null)
        }
    }

    fun removePage(index: Int) {
        _uiState.update { state ->
            val mutable = state.pages.toMutableList()
            if (index in mutable.indices) mutable.removeAt(index)
            state.copy(pages = mutable, generatedPdfFile = null)
        }
    }

    fun enhancePage(index: Int, filter: DocumentFilter) {
        val page = _uiState.value.pages.getOrNull(index) ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bitmap = ImageUtils.loadCorrectedBitmapFromFile(page.imagePath)
            if (bitmap != null) {
                val filtered = ImageProcessor.applyFilter(bitmap, filter)
                ImageProcessor.saveBitmapToFile(filtered, page.imagePath)
                bitmap.recycle()
                if (filtered !== bitmap) filtered.recycle()
                _uiState.update { state ->
                    val updated = state.pages.toMutableList()
                    updated[index] = page.copy(filter = filter)
                    state.copy(pages = updated, isBusy = false, generatedPdfFile = null)
                }
            } else {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun generatePdf(context: Context, onPdfCreated: (File) -> Unit = {}) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = null) }
            pdfGenerator.createPdfFromImagePaths(context, pages.map { it.imagePath })
                .onSuccess { file ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            generatedPdfFile = file,
                            statusMessage = "PDF created (${pages.size} pages)"
                        )
                    }
                    onPdfCreated(file)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = "PDF error: ${err.localizedMessage}"
                        )
                    }
                }
        }
    }

    fun extractOcrFromAllPages(onNoteCreated: (Long) -> Unit) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = null) }
            val prefs = preferencesRepository.preferencesFlow.first()
            val combined = StringBuilder()

            pages.forEachIndexed { idx, page ->
                val bitmap = ImageUtils.loadCorrectedBitmapFromFile(page.imagePath)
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

            val text = combined.toString().trim()
            val noteId = noteRepository.saveNote(
                title = "PDF Scan OCR (${pages.size} pages)",
                content = text.ifEmpty { "No text detected in scanned PDF pages." },
                rawOcrText = text,
                folderId = prefs.defaultFolderId,
                imagePath = pages.firstOrNull()?.imagePath,
                ocrLanguage = prefs.defaultOcrLanguage.tessLang
            )
            _uiState.update { it.copy(isBusy = false) }
            onNoteCreated(noteId)
        }
    }
}
