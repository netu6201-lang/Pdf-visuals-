package com.example.investigation_board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.local_database.KnowledgeEdgeEntity
import com.example.local_database.KnowledgeNodeEntity
import com.example.local_database.VisualBoardEntity
import com.example.ui.EntityTypePill
import com.example.ui.EpistemicStatusBadge
import com.example.ui.SourcePageChip
import com.example.ui.theme.AntiqueBrass
import com.example.ui.theme.ArchivalCrimson
import com.example.ui.theme.LocalArchiveColors
import com.example.ui.theme.NodeConceptAccent
import com.example.ui.theme.NodeEventAccent
import com.example.ui.theme.NodeLocationAccent
import com.example.ui.theme.NodeOrgAccent
import com.example.ui.theme.NodePersonAccent
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InvestigationBoardCanvas(
    board: VisualBoardEntity?,
    nodes: List<KnowledgeNodeEntity>,
    edges: List<KnowledgeEdgeEntity>,
    currentReaderPage: Int,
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
    val archiveColors = LocalArchiveColors.current
    val density = LocalDensity.current
    val cardWidthDp = 186.dp
    val cardWidthPx = with(density) { cardWidthDp.toPx() }

    var canvasScale by remember { mutableFloatStateOf(0.92f) }
    var canvasOffset by remember { mutableStateOf(Offset(-20f, -10f)) }

    // Local live drag overrides so dragging cards runs at smooth 60fps before committing to Room
    val livePositions = remember(board?.id) { mutableStateMapOf<Long, Offset>() }

    var inspectedNodeId by remember { mutableStateOf<Long?>(null) }
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var showConnectDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }

    fun nodePos(node: KnowledgeNodeEntity): Offset =
        livePositions[node.id] ?: Offset(node.posX, node.posY)

    Column(modifier = modifier.fillMaxSize()) {
        // Investigation Board Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = board?.title ?: "Investigation Workspace",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${nodes.size} evidence cards · ${edges.size} threads · ${(canvasScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showAddNoteDialog = true },
                        modifier = Modifier.testTag("board_add_note_button")
                    ) {
                        Icon(Icons.Filled.NoteAdd, contentDescription = "Add manual note", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = { showConnectDialog = true },
                        enabled = nodes.size >= 2,
                        modifier = Modifier.testTag("board_connect_nodes_button")
                    ) {
                        Icon(Icons.Filled.AddLink, contentDescription = "Connect nodes")
                    }
                    IconButton(
                        onClick = { showSaveDialog = true },
                        enabled = board != null,
                        modifier = Modifier.testTag("board_save_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save board")
                    }
                    IconButton(
                        onClick = onExportPng,
                        enabled = nodes.isNotEmpty(),
                        modifier = Modifier.testTag("board_export_png_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "Export board as PNG")
                    }
                    IconButton(
                        onClick = {
                            canvasScale = 0.92f
                            canvasOffset = Offset(-20f, -10f)
                        }
                    ) {
                        Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Reset board viewport")
                    }
                }
            }
        }

        // Interactive Dark Corkboard Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .background(archiveColors.corkboardSurface)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        canvasScale = (canvasScale * zoom).coerceIn(0.45f, 2.2f)
                        canvasOffset += pan
                    }
                }
        ) {
            // Subtle corkboard walnut grain backdrop
            Image(
                painter = painterResource(id = R.drawable.img_corkboard_texture_1796753616790),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.38f,
                modifier = Modifier.fillMaxSize()
            )

            // Corkboard Grid + Red-Thread Relationship Lines
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridStep = 72f * canvasScale
                val startX = canvasOffset.x % gridStep
                val startY = canvasOffset.y % gridStep
                var gx = startX
                while (gx < size.width) {
                    drawLine(
                        color = archiveColors.corkboardGrid.copy(alpha = 0.45f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, size.height),
                        strokeWidth = 1f
                    )
                    gx += gridStep
                }
                var gy = startY
                while (gy < size.height) {
                    drawLine(
                        color = archiveColors.corkboardGrid.copy(alpha = 0.45f),
                        start = Offset(0f, gy),
                        end = Offset(size.width, gy),
                        strokeWidth = 1f
                    )
                    gy += gridStep
                }

                val nodeMap = nodes.associateBy { it.id }
                val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)

                edges.forEach { edge ->
                    val src = nodeMap[edge.sourceNodeId] ?: return@forEach
                    val dst = nodeMap[edge.targetNodeId] ?: return@forEach
                    val sp = nodePos(src)
                    val dp = nodePos(dst)
                    val startScreen = Offset(
                        x = (sp.x + cardWidthPx / 2f) * canvasScale + canvasOffset.x,
                        y = (sp.y + 18f) * canvasScale + canvasOffset.y
                    )
                    val endScreen = Offset(
                        x = (dp.x + cardWidthPx / 2f) * canvasScale + canvasOffset.x,
                        y = (dp.y + 18f) * canvasScale + canvasOffset.y
                    )
                    drawLine(
                        color = if (edge.isInferred) AntiqueBrass else ArchivalCrimson,
                        start = startScreen,
                        end = endScreen,
                        strokeWidth = (2.6f * canvasScale).coerceIn(1.5f, 5f),
                        pathEffect = if (edge.isInferred) dashedEffect else null
                    )
                }
            }

            if (nodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Investigation Corkboard Ready",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Text(
                                text = "Analyze a page in the Reader to populate evidence cards and crimson relationship threads—or pin your first manual field note right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = { showAddNoteDialog = true }) {
                                Text("Pin Manual Note")
                            }
                        }
                    }
                }
            } else {
                // Edge midpoint relationship tags
                val nodeMap = remember(nodes) { nodes.associateBy { it.id } }
                edges.forEach { edge ->
                    val src = nodeMap[edge.sourceNodeId]
                    val dst = nodeMap[edge.targetNodeId]
                    if (src != null && dst != null) {
                        val sp = nodePos(src)
                        val dp = nodePos(dst)
                        val midX = (((sp.x + dp.x) / 2f + cardWidthPx / 2f) * canvasScale + canvasOffset.x).roundToInt() - 48
                        val midY = (((sp.y + dp.y) / 2f + 18f) * canvasScale + canvasOffset.y).roundToInt() - 12
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xE6141213),
                            border = BorderStroke(
                                1.dp,
                                if (edge.isInferred) AntiqueBrass.copy(alpha = 0.7f)
                                else ArchivalCrimson.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier.offset { IntOffset(midX, midY) }
                        ) {
                            Text(
                                text = edge.relationship.take(22),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFEDEAE2),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Draggable Evidence Cards & Pinned Notes
                nodes.forEach { node ->
                    val pos = nodePos(node)
                    val screenX = (pos.x * canvasScale + canvasOffset.x).roundToInt()
                    val screenY = (pos.y * canvasScale + canvasOffset.y).roundToInt()
                    val accent = accentForNodeType(node.type)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (node.isManualNote) archiveColors.manualNoteSurface
                        else Color(0xF51D1C21),
                        border = BorderStroke(
                            width = if (inspectedNodeId == node.id) 2.dp else 1.2.dp,
                            color = if (inspectedNodeId == node.id) AntiqueBrass else accent.copy(alpha = 0.75f)
                        ),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .offset { IntOffset(screenX, screenY) }
                            .graphicsLayer {
                                scaleX = canvasScale
                                scaleY = canvasScale
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                            }
                            .width(cardWidthDp)
                            .pointerInput(node.id, canvasScale) {
                                detectDragGestures(
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val current = livePositions[node.id] ?: Offset(node.posX, node.posY)
                                        livePositions[node.id] = Offset(
                                            x = (current.x + dragAmount.x / canvasScale).coerceIn(-600f, 2400f),
                                            y = (current.y + dragAmount.y / canvasScale).coerceIn(-600f, 2000f)
                                        )
                                    },
                                    onDragEnd = {
                                        livePositions[node.id]?.let { finalPos ->
                                            onUpdateNodePosition(node.id, finalPos.x, finalPos.y)
                                        }
                                    }
                                )
                            }
                            .clickable { inspectedNodeId = node.id }
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            // Top pushpin + entity badge row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(if (node.isManualNote) AntiqueBrass else ArchivalCrimson)
                                )
                                EntityTypePill(type = node.type, accent = accent)
                                Icon(
                                    imageVector = iconForNodeType(node.type, node.isManualNote),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = node.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFFEDEAE2),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (node.description.isNotBlank()) {
                                Text(
                                    text = node.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB5AFA4),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val pages = node.sourcePages.split(",").mapNotNull { it.trim().toIntOrNull() }
                            if (pages.isNotEmpty()) {
                                Text(
                                    text = "SOURCE: p. ${pages.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AntiqueBrass
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Node Inspector Sheet ---
    val inspectedNode = remember(inspectedNodeId, nodes) {
        nodes.firstOrNull { it.id == inspectedNodeId }
    }
    if (inspectedNode != null) {
        ModalBottomSheet(
            onDismissRequest = { inspectedNodeId = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            val relatedEdges = edges.filter {
                it.sourceNodeId == inspectedNode.id || it.targetNodeId == inspectedNode.id
            }
            val nodeLookup = nodes.associateBy { it.id }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EntityTypePill(type = inspectedNode.type, accent = accentForNodeType(inspectedNode.type))
                    EpistemicStatusBadge(inspectedNode.epistemicStatus)
                }
                Text(inspectedNode.title, style = MaterialTheme.typography.headlineMedium)
                if (inspectedNode.description.isNotBlank()) {
                    Text(
                        text = inspectedNode.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Jump to original PDF source pages
                val sourcePages = inspectedNode.sourcePages.split(",").mapNotNull { it.trim().toIntOrNull() }
                if (sourcePages.isNotEmpty()) {
                    Text("SOURCE REFERENCES", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        sourcePages.forEach { pg ->
                            SourcePageChip(pageNumber = pg, onJumpToPage = {
                                inspectedNodeId = null
                                onJumpToPage(it)
                            })
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Connected threads
                Text("CONNECTED THREADS (${relatedEdges.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (relatedEdges.isEmpty()) {
                    Text(
                        text = "No threads connected yet. Use the Connect button in the board toolbar to link this card.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    relatedEdges.forEach { edge ->
                        val otherId = if (edge.sourceNodeId == inspectedNode.id) edge.targetNodeId else edge.sourceNodeId
                        val otherTitle = nodeLookup[otherId]?.title ?: "Unknown Node"
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${edge.relationship} → $otherTitle", style = MaterialTheme.typography.titleSmall)
                                    if (edge.evidence.isNotBlank()) {
                                        Text(edge.evidence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(onClick = { onDeleteEdge(edge.id) }) {
                                    Icon(Icons.Filled.LinkOff, contentDescription = "Remove connection", tint = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = {
                            onDeleteNode(inspectedNode.id)
                            inspectedNodeId = null
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove Card")
                    }
                    Button(onClick = { inspectedNodeId = null }) { Text("Done") }
                }
            }
        }
    }

    // --- Add Manual Note Dialog ---
    if (showAddNoteDialog) {
        var noteTitle by remember { mutableStateOf("") }
        var noteBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            title = { Text("Pin Field Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Note Heading") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteBody,
                        onValueChange = { noteBody = it },
                        label = { Text("Observation or hypothesis") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddManualNote(noteTitle, noteBody, currentReaderPage)
                        showAddNoteDialog = false
                    },
                    enabled = noteTitle.isNotBlank() || noteBody.isNotBlank()
                ) { Text("Pin to Board") }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) { Text("Cancel") }
            }
        )
    }

    // --- Connect Two Nodes Dialog ---
    if (showConnectDialog && nodes.size >= 2) {
        var sourceId by remember { mutableStateOf(nodes.first().id) }
        var targetId by remember { mutableStateOf(nodes.getOrNull(1)?.id ?: nodes.first().id) }
        var relLabel by remember { mutableStateOf("") }
        var relEvidence by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showConnectDialog = false },
            title = { Text("Connect Evidence Cards") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("From Card:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        nodes.take(8).forEach { n ->
                            FilterChip(
                                selected = sourceId == n.id,
                                onClick = { sourceId = n.id },
                                label = { Text(n.title.take(18)) }
                            )
                        }
                    }
                    Text("To Card:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        nodes.take(8).forEach { n ->
                            FilterChip(
                                selected = targetId == n.id,
                                onClick = { targetId = n.id },
                                label = { Text(n.title.take(18)) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = relLabel,
                        onValueChange = { relLabel = it },
                        label = { Text("Relationship (e.g. opposed, financed, triggered)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = relEvidence,
                        onValueChange = { relEvidence = it },
                        label = { Text("Source note or evidence (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddConnection(sourceId, targetId, relLabel, relEvidence)
                        showConnectDialog = false
                    },
                    enabled = sourceId != targetId && relLabel.isNotBlank()
                ) { Text("Link") }
            },
            dismissButton = {
                TextButton(onClick = { showConnectDialog = false }) { Text("Cancel") }
            }
        )
    }

    // --- Save / Rename Board Dialog ---
    if (showSaveDialog && board != null) {
        var titleDraft by remember(board.id) { mutableStateOf(board.title) }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Investigation Board") },
            text = {
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it },
                    label = { Text("Board Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onSaveBoardTitle(titleDraft)
                    showSaveDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}

private fun accentForNodeType(type: String): Color = when (type.lowercase()) {
    "person" -> NodePersonAccent
    "historical_event", "event" -> NodeEventAccent
    "location" -> NodeLocationAccent
    "organization", "civilization" -> NodeOrgAccent
    else -> NodeConceptAccent
}

private fun iconForNodeType(type: String, isManualNote: Boolean) = when {
    isManualNote -> Icons.Filled.StickyNote2
    type.lowercase() == "person" -> Icons.Filled.Person
    type.lowercase() in setOf("historical_event", "event") -> Icons.Filled.Schedule
    type.lowercase() == "location" -> Icons.Filled.Place
    type.lowercase() in setOf("organization", "civilization") -> Icons.Filled.Public
    else -> Icons.Filled.PushPin
}
