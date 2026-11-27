package com.textsnap.app.ui.table

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.data.local.UserPreferencesRepository
import com.textsnap.app.data.repository.NoteRepository
import com.textsnap.app.ocr.ImageUtils
import com.textsnap.app.ocr.TextRecognitionEngine
import com.textsnap.app.table.TableData
import com.textsnap.app.table.TableExporter
import com.textsnap.app.table.TableExtractor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TableScannerUiState(
    val imagePath: String? = null,
    val tableData: TableData = TableData(emptyList()),
    val isProcessing: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class TableScannerViewModel @Inject constructor(
    private val textRecognitionEngine: TextRecognitionEngine,
    private val noteRepository: NoteRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(TableScannerUiState())
    val uiState: StateFlow<TableScannerUiState> = _uiState.asStateFlow()

    fun scanFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val path = ImageUtils.copyUriToInternalScanFile(context, uri)
            if (path != null) {
                scanFromPath(path)
            } else {
                _uiState.update { it.copy(isProcessing = false, errorMessage = "Unable to load image.") }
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
                    val extracted = TableExtractor.extractTable(result)
                    _uiState.update {
                        it.copy(
                            tableData = extracted,
                            isProcessing = false,
                            errorMessage = if (extracted.rowCount == 0) "No table structure detected." else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isProcessing = false, errorMessage = err.localizedMessage ?: "OCR failed")
                    }
                }
            bitmap.recycle()
        }
    }

    fun updateCell(rowIndex: Int, colIndex: Int, newValue: String) {
        _uiState.update { state ->
            val rows = state.tableData.normalizedRows().map { it.toMutableList() }.toMutableList()
            if (rowIndex in rows.indices && colIndex in rows[rowIndex].indices) {
                rows[rowIndex][colIndex] = newValue
            }
            state.copy(tableData = TableData(rows))
        }
    }

    fun addEmptyRow() {
        _uiState.update { state ->
            val cols = state.tableData.columnCount.coerceAtLeast(2)
            val rows = state.tableData.normalizedRows().toMutableList()
            rows.add(List(cols) { "" })
            state.copy(tableData = TableData(rows))
        }
    }

    fun saveTableAsNote(onSaved: (Long) -> Unit) {
        val markdown = TableExporter.toMarkdownNote(_uiState.value.tableData)
        if (markdown.isBlank()) return
        viewModelScope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val noteId = noteRepository.saveNote(
                title = "Extracted Table",
                content = markdown,
                rawOcrText = markdown,
                folderId = prefs.defaultFolderId,
                tags = "table",
                imagePath = _uiState.value.imagePath
            )
            onSaved(noteId)
        }
    }
}
