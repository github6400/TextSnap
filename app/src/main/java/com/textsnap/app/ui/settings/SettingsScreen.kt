package com.textsnap.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.textsnap.app.BuildConfig
import com.textsnap.app.data.local.ExportFormat
import com.textsnap.app.data.local.OcrLanguageMode
import com.textsnap.app.data.local.ThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showFolderMenu by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showLanguageMenu by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    val importBenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importTrainedData(uri, "ben.traineddata") { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            }
        }
    }

    val importEngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importTrainedData(uri, "eng.traineddata") { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            SectionHeader("OCR & Language Models")

            Box {
                ListItem(
                    headlineContent = { Text("Default OCR language") },
                    supportingContent = { Text(uiState.preferences.defaultOcrLanguage.label) },
                    modifier = Modifier.clickable { showLanguageMenu = true }
                )
                DropdownMenu(
                    expanded = showLanguageMenu,
                    onDismissRequest = { showLanguageMenu = false }
                ) {
                    OcrLanguageMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            onClick = {
                                viewModel.setDefaultOcrLanguage(mode)
                                showLanguageMenu = false
                            }
                        )
                    }
                }
            }

            ListItem(
                headlineContent = { Text("Tesseract Bangla (ben.traineddata)") },
                supportingContent = {
                    Text(
                        if (uiState.tessDataStatus.hasBangla) "Installed & ready offline"
                        else "Not installed — tap Import to load ben.traineddata"
                    )
                },
                trailingContent = {
                    OutlinedButton(onClick = { importBenLauncher.launch(arrayOf("*/*")) }) {
                        Text(if (uiState.tessDataStatus.hasBangla) "Replace" else "Import")
                    }
                }
            )

            ListItem(
                headlineContent = { Text("Tesseract English (eng.traineddata)") },
                supportingContent = {
                    Text(
                        if (uiState.tessDataStatus.hasEnglish) "Installed & ready offline"
                        else "Optional for mixed ben+eng (ML Kit English is built-in)"
                    )
                },
                trailingContent = {
                    OutlinedButton(onClick = { importEngLauncher.launch(arrayOf("*/*")) }) {
                        Text(if (uiState.tessDataStatus.hasEnglish) "Replace" else "Import")
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            SectionHeader("Notes & Export")

            ListItem(
                headlineContent = { Text("Auto-save scanned text") },
                supportingContent = { Text("Automatically create a note right after OCR completes") },
                trailingContent = {
                    Switch(
                        checked = uiState.preferences.autoSaveOcrToNote,
                        onCheckedChange = viewModel::setAutoSaveOcr
                    )
                }
            )

            val defaultFolderName = uiState.folders
                .firstOrNull { it.id == uiState.preferences.defaultFolderId }
                ?.name ?: "None (Unassigned)"

            Box {
                ListItem(
                    headlineContent = { Text("Default folder") },
                    supportingContent = { Text(defaultFolderName) },
                    modifier = Modifier.clickable { showFolderMenu = true }
                )
                DropdownMenu(
                    expanded = showFolderMenu,
                    onDismissRequest = { showFolderMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("None (Unassigned)") },
                        onClick = {
                            viewModel.setDefaultFolderId(null)
                            showFolderMenu = false
                        }
                    )
                    uiState.folders.forEach { folder ->
                        DropdownMenuItem(
                            text = { Text(folder.name) },
                            onClick = {
                                viewModel.setDefaultFolderId(folder.id)
                                showFolderMenu = false
                            }
                        )
                    }
                }
            }

            Box {
                ListItem(
                    headlineContent = { Text("Default export format") },
                    supportingContent = { Text(uiState.preferences.defaultExportFormat.label) },
                    modifier = Modifier.clickable { showExportMenu = true }
                )
                DropdownMenu(
                    expanded = showExportMenu,
                    onDismissRequest = { showExportMenu = false }
                ) {
                    ExportFormat.entries.forEach { format ->
                        DropdownMenuItem(
                            text = { Text(format.label) },
                            onClick = {
                                viewModel.setDefaultExportFormat(format)
                                showExportMenu = false
                            }
                        )
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            SectionHeader("Appearance")

            Box {
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = { Text(uiState.preferences.themeMode.label) },
                    modifier = Modifier.clickable { showThemeMenu = true }
                )
                DropdownMenu(
                    expanded = showThemeMenu,
                    onDismissRequest = { showThemeMenu = false }
                ) {
                    ThemeMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            onClick = {
                                viewModel.setThemeMode(mode)
                                showThemeMenu = false
                            }
                        )
                    }
                }
            }

            ListItem(
                headlineContent = { Text("Haptic feedback") },
                supportingContent = { Text("Vibrate when selecting OCR text regions") },
                trailingContent = {
                    Switch(
                        checked = uiState.preferences.hapticFeedbackEnabled,
                        onCheckedChange = viewModel::setHapticFeedback
                    )
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            SectionHeader("Privacy & Storage")

            ListItem(
                headlineContent = { Text("Store original scan images") },
                supportingContent = { Text("Keep captured photos attached to notes locally on device") },
                trailingContent = {
                    Switch(
                        checked = uiState.preferences.storeOriginalScanImages,
                        onCheckedChange = viewModel::setStoreOriginalImages
                    )
                }
            )

            val mb = String.format("%.2f MB", uiState.scanBytes / (1024.0 * 1024.0))
            ListItem(
                headlineContent = { Text("Local scan storage") },
                supportingContent = { Text("${uiState.scanCount} images • $mb used (100% offline)") }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.cleanupOrphanedScans { deleted ->
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Removed $deleted unused image(s)")
                            }
                        }
                    }
                ) {
                    Text("Clean Up Unused Scans")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            SectionHeader("About TextSnap")

            ListItem(
                headlineContent = { Text("TextSnap – Smart OCR Scanner & Notes") },
                supportingContent = {
                    Text("Version ${BuildConfig.VERSION_NAME} • Offline-first Bangla (Tesseract) & English (ML Kit) OCR")
                }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}
