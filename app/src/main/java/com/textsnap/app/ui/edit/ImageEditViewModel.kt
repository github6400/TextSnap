package com.textsnap.app.ui.edit

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.textsnap.app.ocr.DocumentFilter
import com.textsnap.app.ocr.ImageProcessor
import com.textsnap.app.ocr.ImageUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject

data class ImageEditUiState(
    val imagePath: String = "",
    val baseBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val corners: List<PointF> = listOf(
        PointF(0.05f, 0.05f),
        PointF(0.95f, 0.05f),
        PointF(0.95f, 0.95f),
        PointF(0.05f, 0.95f)
    ),
    val selectedFilter: DocumentFilter = DocumentFilter.ORIGINAL,
    val isBusy: Boolean = true
)

@HiltViewModel
class ImageEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val rawEncoded: String = savedStateHandle["imagePath"] ?: ""
    private val imagePath: String = URLDecoder.decode(rawEncoded, StandardCharsets.UTF_8.name())

    private val _uiState = MutableStateFlow(ImageEditUiState(imagePath = imagePath))
    val uiState: StateFlow<ImageEditUiState> = _uiState.asStateFlow()

    init {
        loadImage()
    }

    private fun loadImage() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val bitmap = ImageUtils.loadCorrectedBitmapFromFile(imagePath)
            if (bitmap != null) {
                val detectedCorners = ImageProcessor.detectDocumentBounds(bitmap)
                _uiState.update {
                    it.copy(
                        baseBitmap = bitmap,
                        previewBitmap = bitmap,
                        corners = detectedCorners,
                        isBusy = false
                    )
                }
            } else {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    fun rotate90() {
        val current = _uiState.value.baseBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val rotated = ImageProcessor.rotate90(current)
            val filtered = ImageProcessor.applyFilter(rotated, _uiState.value.selectedFilter)
            val corners = ImageProcessor.detectDocumentBounds(rotated)
            _uiState.update {
                it.copy(
                    baseBitmap = rotated,
                    previewBitmap = filtered,
                    corners = corners,
                    isBusy = false
                )
            }
        }
    }

    fun updateCorner(index: Int, newPoint: PointF) {
        val current = _uiState.value.corners.toMutableList()
        if (index in current.indices) {
            current[index] = PointF(
                newPoint.x.coerceIn(0.01f, 0.99f),
                newPoint.y.coerceIn(0.01f, 0.99f)
            )
            _uiState.update { it.copy(corners = current) }
        }
    }

    fun selectFilter(filter: DocumentFilter) {
        val base = _uiState.value.baseBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, selectedFilter = filter) }
            val filtered = ImageProcessor.applyFilter(base, filter)
            _uiState.update { it.copy(previewBitmap = filtered, isBusy = false) }
        }
    }

    fun applyAndSave(onReady: (String) -> Unit) {
        val state = _uiState.value
        val base = state.baseBitmap ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val warped = ImageProcessor.perspectiveWarp(base, state.corners)
            val finalBitmap = ImageProcessor.applyFilter(warped, state.selectedFilter)
            ImageProcessor.saveBitmapToFile(finalBitmap, state.imagePath)
            _uiState.update { it.copy(isBusy = false) }
            onReady(state.imagePath)
        }
    }
}
