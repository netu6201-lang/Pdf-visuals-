package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.MainDestination
import com.example.app.VisualArchiveViewModel
import com.example.pdf_reader.ReaderScreen
import com.example.settings.BridgeSettingsSheet
import com.example.ui.LibraryScreen
import com.example.ui.SavedBoardsScreen
import com.example.ui.theme.VisualArchiveTheme
import com.example.visual_engine.ExploreScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VisualArchiveApp()
        }
    }
}

@Composable
fun VisualArchiveApp(
    viewModel: VisualArchiveViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val books by viewModel.books.collectAsStateWithLifecycle()
    val allBoards by viewModel.allBoards.collectAsStateWithLifecycle()
    val currentDest by viewModel.currentDestination.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettingsSheet.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val activeBook by viewModel.activeBook.collectAsStateWithLifecycle()
    val activeBookmarks by viewModel.activeBookBookmarks.collectAsStateWithLifecycle()
    val activeQuestions by viewModel.activeBookQuestions.collectAsStateWithLifecycle()
    val activeBoard by viewModel.activeBoard.collectAsStateWithLifecycle()
    val activeBoardNodes by viewModel.activeBoardNodes.collectAsStateWithLifecycle()
    val activeBoardEdges by viewModel.activeBoardEdges.collectAsStateWithLifecycle()
    val activeExploreMode by viewModel.activeExploreMode.collectAsStateWithLifecycle()
    val activeExplorePayload by viewModel.activeExplorePayload.collectAsStateWithLifecycle()
    val activePageSnapshot by viewModel.activePageSnapshotBase64.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()
    val bridgeUiState by viewModel.bridgeUiState.collectAsStateWithLifecycle()
    val queueUiState by viewModel.queueUiState.collectAsStateWithLifecycle()
    val isImportingPdf by viewModel.isImportingPdf.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPdf(uri)
        }
    }

    fun launchPdfPicker() {
        pdfPickerLauncher.launch(arrayOf("application/pdf"))
    }

    BackHandler(enabled = currentDest != MainDestination.LIBRARY) {
        viewModel.navigateTo(MainDestination.LIBRARY)
    }

    VisualArchiveTheme(darkTheme = settings.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 640.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = navIconFor(dest, selected),
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = currentDest == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = navIconFor(dest, selected),
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (currentDest) {
                            MainDestination.LIBRARY -> LibraryScreen(
                                books = books,
                                settings = settings,
                                isBridgeReachable = bridgeUiState.healthStatus?.reachable,
                                isImporting = isImportingPdf,
                                onImportPdfClick = ::launchPdfPicker,
                                onOpenBook = { book -> viewModel.openBook(book) },
                                onDeleteBook = { book -> viewModel.deleteBook(book) },
                                onOpenBridgeSettings = { viewModel.setShowSettingsSheet(true) }
                            )

                            MainDestination.READER -> ReaderScreen(
                                book = activeBook,
                                readerState = readerState,
                                queueUiState = queueUiState,
                                bookmarks = activeBookmarks,
                                questions = activeQuestions,
                                renderSession = viewModel.pdfRenderSession,
                                onPageChanged = viewModel::onPageChanged,
                                onJumpToPage = viewModel::requestJumpInCurrentBook,
                                onZoomChange = viewModel::updateZoom,
                                onToggleParagraph = viewModel::toggleParagraphSelection,
                                onClearParagraphs = viewModel::clearParagraphSelection,
                                onAnalyzeSelection = viewModel::analyzeCurrentPageOrSelection,
                                onAnalyzeCrossPageRange = viewModel::analyzeCrossPageRange,
                                onCancelAnalysis = viewModel::cancelActiveAnalysis,
                                onSyncC3poQueue = { viewModel.syncC3poQueue(silent = false) },
                                onOpenBookWideSynthesis = viewModel::openBookWideSynthesis,
                                onAddBookmark = viewModel::addOrUpdateBookmark,
                                onDeleteBookmark = viewModel::deleteBookmark,
                                onAskBook = viewModel::askTheBook,
                                onOpenVisualization = viewModel::openVisualization,
                                onImportPdfClick = ::launchPdfPicker
                            )

                            MainDestination.EXPLORE -> ExploreScreen(
                                activeMode = activeExploreMode,
                                payload = activeExplorePayload,
                                bookTitle = activeBook?.title ?: activeBoard?.title.orEmpty(),
                                pageSnapshotBase64 = activePageSnapshot,
                                activeBoard = activeBoard,
                                boardNodes = activeBoardNodes,
                                boardEdges = activeBoardEdges,
                                currentReaderPage = readerState.currentPage,
                                onSelectMode = viewModel::selectExploreMode,
                                onUpdateNodePosition = viewModel::updateNodePosition,
                                onAddManualNote = viewModel::addManualNoteToBoard,
                                onAddConnection = viewModel::addConnectionToBoard,
                                onDeleteNode = viewModel::removeNodeFromBoard,
                                onDeleteEdge = viewModel::removeEdgeFromBoard,
                                onSaveBoardTitle = viewModel::saveCurrentBoardCopy,
                                onExportPng = viewModel::exportActiveBoardPng,
                                onJumpToPage = { pg -> viewModel.jumpToSourcePage(pg) }
                            )

                            MainDestination.SAVED_BOARDS -> SavedBoardsScreen(
                                boards = allBoards,
                                books = books,
                                onOpenBoard = viewModel::openSavedBoard,
                                onDeleteBoard = viewModel::deleteSavedBoard,
                                onOpenSettings = { viewModel.setShowSettingsSheet(true) }
                            )
                        }
                    }
                }
            }

            if (showSettings) {
                BridgeSettingsSheet(
                    settings = settings,
                    bridgeUiState = bridgeUiState,
                    onDismiss = { viewModel.setShowSettingsSheet(false) },
                    onSave = viewModel::saveBridgeSettings,
                    onTestConnection = viewModel::testBridgeConnection,
                    onFetchModels = viewModel::fetchAvailableModels,
                    onToggleDarkTheme = viewModel::setDarkTheme
                )
            }
        }
    }
}

private fun navIconFor(dest: MainDestination, selected: Boolean) = when (dest) {
    MainDestination.LIBRARY -> if (selected) Icons.AutoMirrored.Filled.LibraryBooks else Icons.AutoMirrored.Outlined.LibraryBooks
    MainDestination.READER -> if (selected) Icons.AutoMirrored.Filled.MenuBook else Icons.AutoMirrored.Outlined.MenuBook
    MainDestination.EXPLORE -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
    MainDestination.SAVED_BOARDS -> if (selected) Icons.Filled.Bookmarks else Icons.Outlined.Bookmarks
}
