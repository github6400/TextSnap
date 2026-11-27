package com.textsnap.app.ui.ocr

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textsnap.app.data.local.OcrLanguageMode
import com.textsnap.app.ocr.OcrRect
import com.textsnap.app.ocr.SelectionGranularity
import kotlinx.coroutines.launch
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextSelectionScreen(
    onBack: () -> Unit,
    onSavedToNote: (Long) -> Unit,
    viewModel: TextSelectionViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showLanguageMenu by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Extracted Text",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = uiState.ocrResult?.engineUsed ?: uiState.languageMode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showLanguageMenu = true }) {
                            Icon(Icons.Default.Translate, contentDescription = "OCR Language")
                        }
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false }
                        ) {
                            OcrLanguageMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            fontWeight = if (mode == uiState.languageMode) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            }
                                        )
                                    },
                                    onClick = {
                                        showLanguageMenu = false
                                        viewModel.setLanguageAndRescan(mode)
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = viewModel::selectAll) {
                        Icon(Icons.Default.SelectAll, contentDescription = "Select All")
                    }
                    IconButton(onClick = viewModel::clearSelectionAndText) {
                        Icon(Icons.Default.ClearAll, contentDescription = "Clear Text")
                    }
                    IconButton(onClick = { viewModel.runOcr() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (uiState.warningMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = uiState.warningMessage!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Interactive Image + Bounding Box Overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.95f)
                    .background(Color(0xFF121212)),
                contentAlignment = Alignment.Center
            ) {
                val bitmap = uiState.bitmap
                val ocrResult = uiState.ocrResult

                if (bitmap != null) {
                    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val density = LocalDensity.current
                        val containerW = with(density) { maxWidth.toPx() }
                        val containerH = with(density) { maxHeight.toPx() }

                        val imgW = bitmap.width.toFloat().coerceAtLeast(1f)
                        val imgH = bitmap.height.toFloat().coerceAtLeast(1f)
                        val scale = min(containerW / imgW, containerH / imgH)
                        val renderedW = imgW * scale
                        val renderedH = imgH * scale
                        val offsetX = (containerW - renderedW) / 2f
                        val offsetY = (containerH - renderedH) / 2f

                        val selectableRegions: List<Pair<String, OcrRect>> = remember(ocrResult, uiState.granularity) {
                            when (uiState.granularity) {
                                SelectionGranularity.BLOCK ->
                                    ocrResult?.blocks?.map { it.id to it.boundingBox }.orEmpty()
                                SelectionGranularity.LINE ->
                                    ocrResult?.allLines?.map { it.id to it.boundingBox }.orEmpty()
                                SelectionGranularity.WORD ->
                                    ocrResult?.allWords?.map { it.id to it.boundingBox }.orEmpty()
                            }
                        }

                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "Scanned Image",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(selectableRegions, scale, offsetX, offsetY) {
                                    detectTapGestures { tapOffset ->
                                        val imgTapX = (tapOffset.x - offsetX) / scale
                                        val imgTapY = (tapOffset.y - offsetY) / scale
                                        val hit = selectableRegions.lastOrNull { (_, rect) ->
                                            rect.contains(imgTapX, imgTapY, paddingPx = 12f / scale)
                                        }
                                        if (hit != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            viewModel.toggleItemSelection(hit.first)
                                        }
                                    }
                                }
                        ) {
                            selectableRegions.forEach { (id, rect) ->
                                val isSelected = id in uiState.selectedIds
                                val left = offsetX + rect.left * scale
                                val top = offsetY + rect.top * scale
                                val width = rect.width * scale
                                val height = rect.height * scale

                                val fillColor = if (isSelected) {
                                    Color(0xFF42A5F5).copy(alpha = 0.28f)
                                } else {
                                    Color.White.copy(alpha = 0.08f)
                                }
                                val strokeColor = if (isSelected) {
                                    Color(0xFF42A5F5)
                                } else {
                                    Color.White.copy(alpha = 0.5f)
                                }

                                drawRoundRect(
                                    color = fillColor,
                                    topLeft = Offset(left, top),
                                    size = Size(width, height),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = strokeColor,
                                    topLeft = Offset(left, top),
                                    size = Size(width, height),
                                    cornerRadius = CornerRadius(6f, 6f),
                                    style = Stroke(width = if (isSelected) 3f else 1.5f)
                                )
                            }
                        }
                    }
                }

                if (uiState.isProcessing) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text("Running ${uiState.languageMode.label} OCR...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Bottom Interactive Editor & Actions
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(SelectionGranularity.entries) { mode ->
                            FilterChip(
                                selected = uiState.granularity == mode,
                                onClick = { viewModel.setGranularity(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    if (uiState.errorMessage != null) {
                        Text(
                            text = uiState.errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }

                    OutlinedTextField(
                        value = uiState.editableText,
                        onValueChange = viewModel::onEditableTextChange,
                        placeholder = { Text("Extracted Bangla & English text appears here for editing...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp, max = 160.dp),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (uiState.editableText.isNotBlank()) {
                                    clipboardManager.setText(AnnotatedString(uiState.editableText))
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Copied to clipboard")
                                    }
                                }
                            },
                            enabled = uiState.editableText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy")
                        }

                        OutlinedButton(
                            onClick = {
                                if (uiState.editableText.isNotBlank()) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, uiState.editableText)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Extracted Text"))
                                }
                            },
                            enabled = uiState.editableText.isNotBlank(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share")
                        }

                        Button(
                            onClick = { viewModel.saveAsNote(createSeparate = false, onSaved = onSavedToNote) },
                            enabled = uiState.editableText.isNotBlank(),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (uiState.autoSavedNoteId != null) "Open" else "Save")
                        }
                    }

                    if (uiState.autoSavedNoteId != null && uiState.editableText.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { viewModel.saveAsNote(createSeparate = true, onSaved = onSavedToNote) }
                            ) {
                                Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Save Selection as Separate Note")
                            }
                        }
                    }
                }
            }
        }
    }
}
