package com.textsnap.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.textsnap.app.ui.card.CardScannerScreen
import com.textsnap.app.ui.card.CardScannerViewModel
import com.textsnap.app.ui.edit.ImageEditScreen
import com.textsnap.app.ui.editor.NoteEditorScreen
import com.textsnap.app.ui.home.HomeScreen
import com.textsnap.app.ui.notes.NotesListScreen
import com.textsnap.app.ui.notes.TrashScreen
import com.textsnap.app.ui.ocr.TextSelectionScreen
import com.textsnap.app.ui.pdf.PdfScannerScreen
import com.textsnap.app.ui.pdf.PdfScannerViewModel
import com.textsnap.app.ui.scanner.ScannerScreen
import com.textsnap.app.ui.settings.SettingsScreen
import com.textsnap.app.ui.table.TableScannerScreen
import com.textsnap.app.ui.table.TableScannerViewModel
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object Routes {
    const val HOME = "home"
    const val NOTES_LIST = "notes_list"
    const val SCANNER = "scanner?returnResult={returnResult}"
    const val IMAGE_EDIT = "image_edit/{imagePath}"
    const val TEXT_SELECTION = "text_selection/{imagePath}"
    const val NOTE_EDITOR = "note_editor/{noteId}"
    const val PDF_SCANNER = "pdf_scanner"
    const val CARD_SCANNER = "card_scanner"
    const val TABLE_SCANNER = "table_scanner"
    const val TRASH = "trash"
    const val SETTINGS = "settings"

    fun scanner(returnResult: Boolean = false): String = "scanner?returnResult=$returnResult"

    fun imageEdit(imagePath: String): String {
        val encoded = URLEncoder.encode(imagePath, StandardCharsets.UTF_8.name())
        return "image_edit/$encoded"
    }

    fun textSelection(imagePath: String): String {
        val encoded = URLEncoder.encode(imagePath, StandardCharsets.UTF_8.name())
        return "text_selection/$encoded"
    }

    fun noteEditor(noteId: Long = 0L): String = "note_editor/$noteId"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab(Routes.HOME, "Home", Icons.Default.Home),
    BottomNavTab(Routes.NOTES_LIST, "Notes", Icons.Default.Description),
    BottomNavTab(Routes.scanner(false), "Scan", Icons.Default.CameraAlt),
    BottomNavTab(Routes.SETTINGS, "Settings", Icons.Default.Settings)
)

@Composable
fun TextSnapNavGraph(
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(Routes.HOME, Routes.NOTES_LIST, Routes.SETTINGS)

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (tab.route.startsWith("scanner")) {
                                    navController.navigate(Routes.scanner(false))
                                } else {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenScanner = { navController.navigate(Routes.scanner(false)) },
                    onOpenNewNote = { navController.navigate(Routes.noteEditor(0L)) },
                    onOpenPdfScanner = { navController.navigate(Routes.PDF_SCANNER) },
                    onOpenCardScanner = { navController.navigate(Routes.CARD_SCANNER) },
                    onOpenTableScanner = { navController.navigate(Routes.TABLE_SCANNER) },
                    onOpenTrash = { navController.navigate(Routes.TRASH) },
                    onOpenNote = { noteId -> navController.navigate(Routes.noteEditor(noteId)) }
                )
            }

            composable(Routes.NOTES_LIST) {
                NotesListScreen(
                    onOpenScanner = { navController.navigate(Routes.scanner(false)) },
                    onOpenNewNote = { navController.navigate(Routes.noteEditor(0L)) },
                    onOpenNote = { noteId -> navController.navigate(Routes.noteEditor(noteId)) },
                    onOpenOcrSelection = { imagePath ->
                        navController.navigate(Routes.imageEdit(imagePath))
                    },
                    onOpenTrash = { navController.navigate(Routes.TRASH) }
                )
            }

            composable(
                route = Routes.SCANNER,
                arguments = listOf(navArgument("returnResult") {
                    type = NavType.BoolType
                    defaultValue = false
                })
            ) { backStackEntry ->
                val returnResult = backStackEntry.arguments?.getBoolean("returnResult") ?: false
                ScannerScreen(
                    onBack = { navController.popBackStack() },
                    onImageCaptured = { imagePath ->
                        if (returnResult) {
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.set("captured_image_path", imagePath)
                            navController.popBackStack()
                        } else {
                            navController.navigate(Routes.imageEdit(imagePath)) {
                                popUpTo(Routes.SCANNER) { inclusive = true }
                            }
                        }
                    },
                    onBatchSavedToNote = { noteId ->
                        navController.navigate(Routes.noteEditor(noteId)) {
                            popUpTo(Routes.HOME) { inclusive = false }
                        }
                    }
                )
            }

            composable(
                route = Routes.IMAGE_EDIT,
                arguments = listOf(navArgument("imagePath") { type = NavType.StringType })
            ) {
                ImageEditScreen(
                    onBack = { navController.popBackStack() },
                    onContinueToOcr = { editedPath ->
                        navController.navigate(Routes.textSelection(editedPath)) {
                            popUpTo(Routes.IMAGE_EDIT) { inclusive = true }
                        }
                    }
                )
            }

            composable(
                route = Routes.TEXT_SELECTION,
                arguments = listOf(navArgument("imagePath") { type = NavType.StringType })
            ) {
                TextSelectionScreen(
                    onBack = { navController.popBackStack() },
                    onSavedToNote = { noteId ->
                        navController.navigate(Routes.noteEditor(noteId)) {
                            popUpTo(Routes.HOME) { inclusive = false }
                        }
                    }
                )
            }

            composable(
                route = Routes.NOTE_EDITOR,
                arguments = listOf(navArgument("noteId") { type = NavType.LongType })
            ) {
                NoteEditorScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.PDF_SCANNER) { backStackEntry ->
                val pdfViewModel: PdfScannerViewModel = hiltViewModel()
                val capturedPath = backStackEntry.savedStateHandle.get<String>("captured_image_path")
                LaunchedEffect(capturedPath) {
                    if (capturedPath != null) {
                        pdfViewModel.addPageFromPath(capturedPath)
                        backStackEntry.savedStateHandle.remove<String>("captured_image_path")
                    }
                }
                PdfScannerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCameraForPdf = { navController.navigate(Routes.scanner(returnResult = true)) },
                    onEditImage = { path -> navController.navigate(Routes.imageEdit(path)) },
                    onNoteCreated = { noteId -> navController.navigate(Routes.noteEditor(noteId)) },
                    viewModel = pdfViewModel
                )
            }

            composable(Routes.CARD_SCANNER) { backStackEntry ->
                val cardViewModel: CardScannerViewModel = hiltViewModel()
                val capturedPath = backStackEntry.savedStateHandle.get<String>("captured_image_path")
                LaunchedEffect(capturedPath) {
                    if (capturedPath != null) {
                        cardViewModel.scanFromPath(capturedPath)
                        backStackEntry.savedStateHandle.remove<String>("captured_image_path")
                    }
                }
                CardScannerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCameraForCard = { navController.navigate(Routes.scanner(returnResult = true)) },
                    onNoteSaved = { noteId -> navController.navigate(Routes.noteEditor(noteId)) },
                    viewModel = cardViewModel
                )
            }

            composable(Routes.TABLE_SCANNER) { backStackEntry ->
                val tableViewModel: TableScannerViewModel = hiltViewModel()
                val capturedPath = backStackEntry.savedStateHandle.get<String>("captured_image_path")
                LaunchedEffect(capturedPath) {
                    if (capturedPath != null) {
                        tableViewModel.scanFromPath(capturedPath)
                        backStackEntry.savedStateHandle.remove<String>("captured_image_path")
                    }
                }
                TableScannerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenCameraForTable = { navController.navigate(Routes.scanner(returnResult = true)) },
                    onNoteSaved = { noteId -> navController.navigate(Routes.noteEditor(noteId)) },
                    viewModel = tableViewModel
                )
            }

            composable(Routes.TRASH) {
                TrashScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.SETTINGS) {
                SettingsScreen()
            }
        }
    }
}
