package com.example.pdf_reader

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ai_provider.VisualizationMode
import com.example.app.C3poQueueUiState
import com.example.app.ReaderTransientState
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.ViewInAr
import com.example.local_database.BookEntity
import com.example.local_database.BookQuestionEntity
import com.example.local_database.BookmarkEntity
import com.example.ui.EpistemicStatusBadge
import com.example.ui.SourcePageChip

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(
    book: BookEntity?,
    readerState: ReaderTransientState,
    queueUiState: C3poQueueUiState,
    bookmarks: List<BookmarkEntity>,
    questions: List<BookQuestionEntity>,
    renderSession: PdfRenderSession,
    onPageChanged: (Int) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onZoomChange: (Float) -> Unit,
    onToggleParagraph: (Int) -> Unit,
    onClearParagraphs: () -> Unit,
    onAnalyzeSelection: (String?) -> Unit,
    onAnalyzeCrossPageRange: (Int, Int) -> Unit,
    onCancelAnalysis: () -> Unit,
    onSyncC3poQueue: () -> Unit,
    onOpenBookWideSynthesis: () -> Unit,
    onAddBookmark: (Int, String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onAskBook: (String) -> Unit,
    onOpenVisualization: (VisualizationMode, StructuredAnalysisPayload?) -> Unit,
    onImportPdfClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (book == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "No Volume Open",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Select a PDF from your Library or import a new book to start distraction-free reading and AI investigation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onImportPdfClick) { Text("Import PDF Volume") }
            }
        }
        return
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (readerState.currentPage - 1).coerceAtLeast(0)
    )
    var panOffsetX by remember { mutableFloatStateOf(0f) }

    var showParagraphSheet by remember { mutableStateOf(false) }
    var showIntelligenceSheet by remember { mutableStateOf(false) }
    var showAskBookSheet by remember { mutableStateOf(false) }
    var showCrossPageDialog by remember { mutableStateOf(false) }
    var showPageJumpDialog by remember { mutableStateOf(false) }
    var showBookmarkSheet by remember { mutableStateOf(false) }

    // Scroll to exact target page when requested from Explore / Ask the Book / Jump dialog
    LaunchedEffect(readerState.jumpRequestId) {
        if (readerState.jumpRequestId > 0L) {
            val targetIdx = (readerState.jumpTargetPage - 1).coerceIn(0, (book.totalPages - 1).coerceAtLeast(0))
            listState.scrollToItem(targetIdx)
        }
    }

    val visiblePage by remember {
        derivedStateOf { (listState.firstVisibleItemIndex + 1).coerceIn(1, book.totalPages.coerceAtLeast(1)) }
    }
    LaunchedEffect(visiblePage) {
        onPageChanged(visiblePage)
    }

    // Automatically open Intelligence Sheet when fresh analysis arrives
    LaunchedEffect(readerState.latestAnalysis, readerState.isAnalyzing) {
        if (!readerState.isAnalyzing && readerState.latestAnalysis != null &&
            readerState.latestAnalysis.pageNumber == readerState.currentPage
        ) {
            // Keep accessible via intelligence badge without stealing scroll during browsing
        }
    }

    val isCurrentPageBookmarked = remember(bookmarks, readerState.currentPage) {
        bookmarks.any { it.pageNumber == readerState.currentPage }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Compact Editorial Reader Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .testTag("page_indicator_chip")
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showPageJumpDialog = true }
                        ) {
                            Text(
                                text = "Page ${readerState.currentPage} / ${book.totalPages}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (readerState.latestAnalysis != null) {
                            Text(
                                text = "Analyzed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onZoomChange(readerState.zoomScale - 0.25f) }) {
                        Icon(Icons.Filled.ZoomOut, contentDescription = "Zoom out")
                    }
                    IconButton(onClick = { onZoomChange(readerState.zoomScale + 0.25f) }) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom in")
                    }
                    IconButton(
                        onClick = { showBookmarkSheet = true },
                        modifier = Modifier.testTag("bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isCurrentPageBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "Bookmarks",
                            tint = if (isCurrentPageBookmarked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // C-3PO MCP Queue Status Bar (shows pending/ready jobs + 1-tap Sync & 3D Space)
        AnimatedVisibility(visible = queueUiState.pendingCount > 0 || queueUiState.readyCount > 0 || readerState.latestAnalysis != null) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val statusText = when {
                        queueUiState.readyCount > 0 -> "C-3PO Ready: ${queueUiState.readyCount} · Pending: ${queueUiState.pendingCount}"
                        queueUiState.pendingCount > 0 -> "C-3PO Queue: ${queueUiState.pendingCount} pending (±1 ctx)"
                        else -> "Page ${readerState.currentPage} analyzed"
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (queueUiState.pendingCount > 0 || queueUiState.readyCount > 0) {
                            TextButton(
                                onClick = onSyncC3poQueue,
                                enabled = !queueUiState.isSyncing,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (queueUiState.isSyncing) "Syncing…" else "Sync")
                            }
                        }
                        if (readerState.latestAnalysis != null) {
                            TextButton(
                                onClick = { onOpenVisualization(VisualizationMode.PAGE_SPACE_3D, readerState.latestAnalysis) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.ViewInAr, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("3D Space")
                            }
                        }
                    }
                }
            }
        }

        // Streaming / Batch Analysis Progress Bar
        AnimatedVisibility(visible = readerState.isAnalyzing) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = readerState.batchProgressLabel ?: "Preparing C-3PO context…",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        TextButton(onClick = onCancelAnalysis) {
                            Text("Cancel", color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (readerState.streamPreview.isNotBlank()) {
                        Text(
                            text = readerState.streamPreview.takeLast(180),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // PDF Page Viewport (Vertical Scrolling + Pinch Zoom & Pan)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (readerState.readerError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = readerState.readerError,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(book.totalPages, key = { idx -> "${book.id}_page_$idx" }) { pageIdx ->
                        PdfPageTile(
                            pageIndexZeroBased = pageIdx,
                            renderSession = renderSession,
                            zoomScale = readerState.zoomScale,
                            panOffsetX = panOffsetX
                        )
                    }
                }
            }
        }

        // Bottom Editorial Investigation Action Dock
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showParagraphSheet = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("select_passage_button")
                ) {
                    Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Select", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = {
                        onAnalyzeSelection(null)
                        showIntelligenceSheet = true
                    },
                    enabled = !readerState.isAnalyzing,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("analyze_page_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("C-3PO p.${readerState.currentPage} (±1)", maxLines = 1)
                }

                IconButton(
                    onClick = { showIntelligenceSheet = true },
                    modifier = Modifier.testTag("open_intelligence_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hub,
                        contentDescription = "Page Intelligence Results",
                        tint = if (readerState.latestAnalysis != null) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { showCrossPageDialog = true },
                    modifier = Modifier.testTag("cross_page_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = "Cross-Page Intelligence",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { showAskBookSheet = true },
                    modifier = Modifier.testTag("ask_book_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Forum,
                        contentDescription = "Ask the Book",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // --- Paragraph & Custom Passage Selector Sheet ---
    if (showParagraphSheet) {
        ModalBottomSheet(
            onDismissRequest = { showParagraphSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            var manualPassage by remember { mutableStateOf("") }
            val paragraphs = readerState.extractedPage?.paragraphs.orEmpty()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Select Text · Page ${readerState.currentPage}",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Tap paragraphs extracted by PDFBox or enter a custom passage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (readerState.selectedParagraphIndices.isNotEmpty()) {
                        TextButton(onClick = onClearParagraphs) { Text("Clear") }
                    }
                }

                if (readerState.isExtractingText) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Extracting page text with PDFBox…", style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (paragraphs.isEmpty()) {
                    Text(
                        text = "This page appears to be scanned or image-only (no embedded text layer). Paste or transcribe a passage below to analyze it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(paragraphs) { index, paragraph ->
                            val selected = index in readerState.selectedParagraphIndices
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleParagraph(index) }
                            ) {
                                Text(
                                    text = paragraph,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = manualPassage,
                    onValueChange = { manualPassage = it },
                    label = { Text("Or paste / refine exact passage (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onClearParagraphs()
                            showParagraphSheet = false
                            onAnalyzeSelection(null)
                            showIntelligenceSheet = true
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Full Page") }
                    Button(
                        onClick = {
                            showParagraphSheet = false
                            onAnalyzeSelection(manualPassage.takeIf { it.isNotBlank() })
                            showIntelligenceSheet = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            if (manualPassage.isNotBlank()) "Analyze Passage"
                            else if (readerState.selectedParagraphIndices.isNotEmpty())
                                "Analyze (${readerState.selectedParagraphIndices.size})"
                            else "Analyze Page"
                        )
                    }
                }
            }
        }
    }

    // --- AI Page Intelligence Sheet ---
    if (showIntelligenceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showIntelligenceSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            val payload = readerState.latestAnalysis
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "AI Page Intelligence",
                    style = MaterialTheme.typography.headlineMedium
                )
                if (readerState.isAnalyzing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = readerState.batchProgressLabel ?: "Receiving structured analysis from bridge…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (payload == null) {
                    Text(
                        text = "No analysis stored for page ${readerState.currentPage} yet. Tap \"Analyze p.${readerState.currentPage}\" to extract entities, dates, locations, causal chains, and visual boards.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { onAnalyzeSelection(null) }) {
                        Text("Analyze Page ${readerState.currentPage}")
                    }
                } else {
                    Text(
                        text = payload.summary,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (readerState.latestValidationWarnings.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Schema Validation Notes", style = MaterialTheme.typography.labelLarge)
                                readerState.latestValidationWarnings.forEach { warn ->
                                    Text("• $warn", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    // Recommended visualizations
                    Text(
                        text = "RECOMMENDED VISUAL MODES",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        payload.visualizationRecommendations.forEach { rec ->
                            val mode = VisualizationMode.fromWire(rec.type) ?: return@forEach
                            Button(
                                onClick = {
                                    showIntelligenceSheet = false
                                    onOpenVisualization(mode, payload)
                                }
                            ) {
                                Text("Open ${mode.shortLabel}")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                showIntelligenceSheet = false
                                onOpenBookWideSynthesis()
                            }
                        ) {
                            Text("Book-Wide Synthesis")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Entities
                    if (payload.entities.isNotEmpty()) {
                        Text(
                            text = "EXTRACTED ENTITIES (${payload.entities.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        payload.entities.forEach { ent ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(ent.name, style = MaterialTheme.typography.titleMedium)
                                        EpistemicStatusBadge(ent.epistemicStatus)
                                    }
                                    if (ent.description.isNotBlank()) {
                                        Text(
                                            text = ent.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ent.sourcePages.forEach { pg ->
                                            SourcePageChip(pageNumber = pg, onJumpToPage = {
                                                showIntelligenceSheet = false
                                                onJumpToPage(it)
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quotations
                    if (payload.quotations.isNotEmpty()) {
                        Text(
                            text = "IMPORTANT QUOTATIONS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        payload.quotations.forEach { q ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("“${q.quote}”", style = MaterialTheme.typography.bodyMedium)
                                    q.speaker?.let {
                                        Text("— $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }

                    // Uncertainties
                    if (payload.uncertainties.isNotEmpty()) {
                        Text(
                            text = "UNCERTAIN OR MISSING INFORMATION",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        payload.uncertainties.forEach { u ->
                            Text(
                                text = "• ${u.topic}: ${u.detail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Ask the Book Q&A Sheet ---
    if (showAskBookSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAskBookSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            var questionInput by remember { mutableStateOf("") }
            val starterPrompts = listOf(
                "Explain this page in simple language",
                "Why is this historical event important?",
                "What does the author mean here?",
                "Compare the key ideas on this page"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Ask the Book", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Answers are grounded in page ${readerState.currentPage} and your analyzed pages, with clickable source citations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    starterPrompts.forEach { prompt ->
                        AssistChip(
                            onClick = {
                                questionInput = prompt
                                onAskBook(prompt)
                            },
                            label = { Text(prompt, style = MaterialTheme.typography.bodySmall) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = questionInput,
                        onValueChange = { questionInput = it },
                        placeholder = { Text("Ask a question about ${book.title}…") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ask_book_input")
                    )
                    Button(
                        onClick = {
                            if (questionInput.isNotBlank()) {
                                onAskBook(questionInput)
                                questionInput = ""
                            }
                        },
                        enabled = !readerState.isAskingBook && questionInput.isNotBlank(),
                        modifier = Modifier.testTag("ask_book_send_button")
                    ) {
                        if (readerState.isAskingBook) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Ask")
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(questions, key = { it.id }) { qa ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = qa.question,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = qa.answer,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val cited = qa.citedPages.split(",").mapNotNull { it.trim().toIntOrNull() }
                                if (cited.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        cited.forEach { pg ->
                                            SourcePageChip(pageNumber = pg, onJumpToPage = {
                                                showAskBookSheet = false
                                                onJumpToPage(it)
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Bookmarks Sheet ---
    if (showBookmarkSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBookmarkSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            var noteInput by remember { mutableStateOf("") }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Bookmarks · ${book.title}", style = MaterialTheme.typography.headlineSmall)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Note for page ${readerState.currentPage}") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onAddBookmark(readerState.currentPage, noteInput)
                            noteInput = ""
                        }
                    ) { Text("Pin") }
                }
                if (bookmarks.isEmpty()) {
                    Text(
                        text = "No bookmarks yet in this volume.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    bookmarks.forEach { bm ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showBookmarkSheet = false
                                    onJumpToPage(bm.pageNumber)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Page ${bm.pageNumber}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text(bm.note, style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Delete bookmark")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Cross-Page Batch Analysis Dialog ---
    if (showCrossPageDialog) {
        var startStr by remember { mutableStateOf(readerState.currentPage.toString()) }
        var endStr by remember {
            mutableStateOf((readerState.currentPage + 4).coerceAtMost(book.totalPages).toString())
        }
        AlertDialog(
            onDismissRequest = { showCrossPageDialog = false },
            title = { Text("Cross-Page Intelligence") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Analyze a user-approved page range (max 25 pages per batch) to connect recurring actors, timelines, and locations across pages.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = startStr,
                            onValueChange = { startStr = it.filter(Char::isDigit) },
                            label = { Text("Start Page") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endStr,
                            onValueChange = { endStr = it.filter(Char::isDigit) },
                            label = { Text("End Page") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            showCrossPageDialog = false
                            onOpenBookWideSynthesis()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Merge Already-Analyzed Pages")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val s = startStr.toIntOrNull() ?: readerState.currentPage
                    val e = endStr.toIntOrNull() ?: s
                    showCrossPageDialog = false
                    onAnalyzeCrossPageRange(s, e)
                }) { Text("Run Batch Analysis") }
            },
            dismissButton = {
                TextButton(onClick = { showCrossPageDialog = false }) { Text("Cancel") }
            }
        )
    }

    // --- Page Jump Dialog ---
    if (showPageJumpDialog) {
        var pageInput by remember { mutableStateOf(readerState.currentPage.toString()) }
        AlertDialog(
            onDismissRequest = { showPageJumpDialog = false },
            title = { Text("Jump to Page") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter(Char::isDigit) },
                    label = { Text("Page (1–${book.totalPages})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = pageInput.toIntOrNull() ?: readerState.currentPage
                    showPageJumpDialog = false
                    onJumpToPage(target)
                }) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { showPageJumpDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PdfPageTile(
    pageIndexZeroBased: Int,
    renderSession: PdfRenderSession,
    zoomScale: Float,
    panOffsetX: Float
) {
    val widthBucket = if (zoomScale > 1.35f) 1480 else 1020
    val bitmap by produceState<Bitmap?>(initialValue = null, pageIndexZeroBased, widthBucket) {
        value = renderSession.renderPage(pageIndexZeroBased, widthBucket)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = zoomScale
                scaleY = zoomScale
                translationX = panOffsetX
            }
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Box {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF Page ${pageIndexZeroBased + 1}",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${pageIndexZeroBased + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
