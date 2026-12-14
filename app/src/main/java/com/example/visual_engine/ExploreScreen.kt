package com.example.visual_engine

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ai_provider.VisualizationMode
import com.example.atlas.GeographicAtlasView
import com.example.investigation_board.InvestigationBoardCanvas
import com.example.knowledge_graph.KnowledgeGraphView
import com.example.local_database.KnowledgeEdgeEntity
import com.example.local_database.KnowledgeNodeEntity
import com.example.local_database.VisualBoardEntity
import com.example.page_space_3d.PageSpace3DView
import com.example.timeline.TimelineModeView

@Composable
fun ExploreScreen(
    activeMode: VisualizationMode,
    payload: StructuredAnalysisPayload?,
    bookTitle: String,
    pageSnapshotBase64: String?,
    activeBoard: VisualBoardEntity?,
    boardNodes: List<KnowledgeNodeEntity>,
    boardEdges: List<KnowledgeEdgeEntity>,
    currentReaderPage: Int,
    onSelectMode: (VisualizationMode) -> Unit,
    onUpdateNodePosition: (Long, Float, Float) -> Unit,
    onAddManualNote: (String, String, Int) -> Unit,
    onAddConnection: (Long, Long, String, String) -> Unit,
    onDeleteNode: (Long) -> Unit,
    onDeleteEdge: (Long) -> Unit,
    onSaveBoardTitle: (String) -> Unit,
    onExportPng: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val recommendedModes = remember(payload) {
        payload?.visualizationRecommendations
            ?.mapNotNull { VisualizationMode.fromWire(it.type) }
            ?.toSet()
            .orEmpty()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "VISUAL TRANSFORMATION ENGINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = activeMode.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (payload != null) {
                        Text(
                            text = BoardFactory.formatPageRange(
                                payload.analyzedPages.ifEmpty { listOf(payload.pageNumber) }
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(VisualizationMode.entries, key = { it.name }) { mode ->
                        val isRecommended = mode in recommendedModes
                        FilterChip(
                            selected = activeMode == mode,
                            onClick = { onSelectMode(mode) },
                            leadingIcon = {
                                Icon(
                                    imageVector = iconForMode(mode),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            trailingIcon = if (isRecommended) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = "AI Recommended",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            } else null,
                            label = { Text(mode.shortLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("explore_mode_${mode.wireValue}")
                        )
                    }
                }
            }
        }

        when (activeMode) {
            VisualizationMode.PAGE_SPACE_3D -> PageSpace3DView(
                payload = payload,
                bookTitle = bookTitle,
                pageSnapshotBase64 = pageSnapshotBase64,
                onJumpToPage = onJumpToPage,
                modifier = Modifier.weight(1f)
            )
            VisualizationMode.INVESTIGATION_BOARD -> InvestigationBoardCanvas(
                board = activeBoard,
                nodes = boardNodes,
                edges = boardEdges,
                currentReaderPage = currentReaderPage,
                onUpdateNodePosition = onUpdateNodePosition,
                onAddManualNote = onAddManualNote,
                onAddConnection = onAddConnection,
                onDeleteNode = onDeleteNode,
                onDeleteEdge = onDeleteEdge,
                onSaveBoardTitle = onSaveBoardTitle,
                onExportPng = onExportPng,
                onJumpToPage = onJumpToPage,
                modifier = Modifier.weight(1f)
            )
            VisualizationMode.TIMELINE -> TimelineModeView(
                payload = payload,
                onJumpToPage = onJumpToPage,
                modifier = Modifier.weight(1f)
            )
            VisualizationMode.GEOGRAPHIC_ATLAS -> GeographicAtlasView(
                payload = payload,
                onJumpToPage = onJumpToPage,
                modifier = Modifier.weight(1f)
            )
            VisualizationMode.KNOWLEDGE_GRAPH -> KnowledgeGraphView(
                payload = payload,
                onJumpToPage = onJumpToPage,
                modifier = Modifier.weight(1f)
            )
            VisualizationMode.COMPARISON_BOARD -> ComparisonBoardView(
                payload = payload,
                onJumpToPage = onJumpToPage,
                modifier = Modifier.weight(1f)
            )
            VisualizationMode.CAUSE_EFFECT -> CauseEffectDiagramView(
                payload = payload,
                onJumpToPage = onJumpToPage,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun iconForMode(mode: VisualizationMode) = when (mode) {
    VisualizationMode.PAGE_SPACE_3D -> Icons.Filled.ViewInAr
    VisualizationMode.INVESTIGATION_BOARD -> Icons.Filled.Dashboard
    VisualizationMode.TIMELINE -> Icons.Filled.Schedule
    VisualizationMode.GEOGRAPHIC_ATLAS -> Icons.Filled.Public
    VisualizationMode.KNOWLEDGE_GRAPH -> Icons.Filled.AccountTree
    VisualizationMode.COMPARISON_BOARD -> Icons.Filled.CompareArrows
    VisualizationMode.CAUSE_EFFECT -> Icons.Filled.DeviceHub
}
