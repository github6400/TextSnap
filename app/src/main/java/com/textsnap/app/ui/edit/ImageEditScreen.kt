package com.textsnap.app.ui.edit

import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textsnap.app.ocr.DocumentFilter
import kotlin.math.hypot
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageEditScreen(
    onBack: () -> Unit,
    onContinueToOcr: (String) -> Unit,
    viewModel: ImageEditViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Crop & Enhance", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::rotate90, enabled = !uiState.isBusy) {
                        Icon(Icons.Default.RotateRight, contentDescription = "Rotate 90°")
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF121212)),
                contentAlignment = Alignment.Center
            ) {
                val bitmap = uiState.previewBitmap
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

                        var activeCornerIdx by remember { mutableIntStateOf(-1) }

                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "Edit preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(renderedW, renderedH, offsetX, offsetY) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            val pts = uiState.corners.map { c ->
                                                Offset(offsetX + c.x * renderedW, offsetY + c.y * renderedH)
                                            }
                                            activeCornerIdx = pts.indices.minByOrNull { i ->
                                                hypot(pts[i].x - start.x, pts[i].y - start.y)
                                            } ?: -1
                                        },
                                        onDragEnd = { activeCornerIdx = -1 },
                                        onDragCancel = { activeCornerIdx = -1 },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            if (activeCornerIdx in 0..3) {
                                                val normX = (change.position.x - offsetX) / renderedW
                                                val normY = (change.position.y - offsetY) / renderedH
                                                viewModel.updateCorner(activeCornerIdx, PointF(normX, normY))
                                            }
                                        }
                                    )
                                }
                        ) {
                            val pts = uiState.corners.map { c ->
                                Offset(offsetX + c.x * renderedW, offsetY + c.y * renderedH)
                            }
                            if (pts.size == 4) {
                                val path = Path().apply {
                                    moveTo(pts[0].x, pts[0].y)
                                    lineTo(pts[1].x, pts[1].y)
                                    lineTo(pts[2].x, pts[2].y)
                                    lineTo(pts[3].x, pts[3].y)
                                    close()
                                }
                                drawPath(path, Color(0xFF42A5F5).copy(alpha = 0.14f))
                                drawPath(path, Color(0xFF42A5F5), style = Stroke(width = 4f))
                                pts.forEach { p ->
                                    drawCircle(Color.White, radius = 16f, center = p)
                                    drawCircle(Color(0xFF3949AB), radius = 11f, center = p)
                                }
                            }
                        }
                    }
                }

                if (uiState.isBusy) {
                    CircularProgressIndicator(color = Color.White)
                }
            }

            Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    LazyRow(
                        contentPadding = PaddingValues(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(DocumentFilter.entries) { filter ->
                            FilterChip(
                                selected = uiState.selectedFilter == filter,
                                onClick = { viewModel.selectFilter(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { viewModel.applyAndSave(onContinueToOcr) },
                            enabled = !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Extract Text")
                        }
                    }
                }
            }
        }
    }
}
