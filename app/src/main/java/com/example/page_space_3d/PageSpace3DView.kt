package com.example.page_space_3d

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ui.EpistemicStatusBadge
import androidx.compose.ui.text.style.TextAlign
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

data class SpaceConceptDetail(
    val id: String,
    val title: String,
    val category: String,
    val typeLabel: String,
    val description: String,
    val backgroundInfo: String,
    val contextBridge: String,
    val epistemicStatus: String,
    val sourcePages: List<Int>,
    val relatedIds: List<Pair<String, String>> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PageSpace3DView(
    payload: StructuredAnalysisPayload?,
    bookTitle: String,
    pageSnapshotBase64: String?,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (payload == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ViewInAr,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "3D Page Space Awaits Analysis",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Open any PDF page in the Reader and tap C-3PO p.N (±1) to place the page in interactive 3D space with clickable concepts & background context.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    val conceptMap = remember(payload) { buildConceptDetailMap(payload) }
    val sceneJson = remember(payload, bookTitle, pageSnapshotBase64) {
        buildSceneJson(payload, bookTitle, pageSnapshotBase64, conceptMap)
    }

    var selectedDetail by remember(payload) { mutableStateOf<SpaceConceptDetail?>(null) }
    var activeFilter by remember { mutableStateOf("all") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(pageLoaded, sceneJson) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.loadScene($sceneJson);", null)
        }
    }

    LaunchedEffect(pageLoaded, activeFilter) {
        if (pageLoaded) {
            webViewRef?.evaluateJavascript("window.setFilter('$activeFilter');", null)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                @SuppressLint("SetJavaScriptEnabled")
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.parseColor("#0A0908"))
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = true
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onNodeSelected(id: String) {
                                post {
                                    selectedDetail = conceptMap[id]
                                }
                            }
                        },
                        "AndroidBridge"
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageLoaded = true
                            view?.evaluateJavascript("window.loadScene($sceneJson);", null)
                        }
                    }
                    loadUrl("file:///android_asset/page_space_3d.html")
                    webViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD: Category Filters + Reset View
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters = listOf(
                "all" to "All (${conceptMap.size - 1})",
                "concept" to "Concepts",
                "event" to "Events",
                "location" to "Places",
                "causal" to "Causal",
                "quote" to "Quotes"
            )
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filters, key = { it.first }) { (key, label) ->
                    FilterChip(
                        selected = activeFilter == key,
                        onClick = { activeFilter = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            FilledTonalIconButton(
                onClick = { webViewRef?.evaluateJavascript("window.resetCamera();", null) }
            ) {
                Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Reset 3D Camera")
            }
        }
    }

    // Rich Background Information & Context Popup Sheet
    selectedDetail?.let { detail ->
        ModalBottomSheet(
            onDismissRequest = { selectedDetail = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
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
                    Text(
                        text = detail.typeLabel.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    EpistemicStatusBadge(statusWire = detail.epistemicStatus)
                }

                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                // On This Page Explanation
                if (detail.description.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ON THIS PAGE (p. ${detail.sourcePages.joinToString(", ")})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = detail.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Deep Background Information Callout
                if (detail.backgroundInfo.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF231D14),
                        border = BorderStroke(1.dp, Color(0xFFD4A853).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.HistoryEdu,
                                    contentDescription = null,
                                    tint = Color(0xFFE6BE6A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "BACKGROUND INFORMATION & DEEPER CONTEXT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFE6BE6A)
                                )
                            }
                            Text(
                                text = detail.backgroundInfo,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFF5EFE2)
                            )
                        }
                    }
                }

                // Previous / Next Page Context Bridge
                if (detail.contextBridge.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "PREV / NEXT PAGE FLOW",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = detail.contextBridge,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Connected Concepts (clickable to jump inside 3D Space)
                if (detail.relatedIds.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "CONNECTED CONCEPTS IN 3D SPACE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        detail.relatedIds.forEach { (relId, relLabel) ->
                            val target = conceptMap[relId]
                            if (target != null) {
                                AssistChip(
                                    onClick = {
                                        selectedDetail = target
                                        webViewRef?.evaluateJavascript("window.focusNode('$relId');", null)
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(14.dp))
                                    },
                                    label = { Text("${target.title} ($relLabel)") }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = {
                        val page = detail.sourcePages.firstOrNull() ?: payload.pageNumber
                        selectedDetail = null
                        onJumpToPage(page)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Jump to Source Page ${detail.sourcePages.firstOrNull() ?: payload.pageNumber}")
                }
            }
        }
    }
}

private fun buildConceptDetailMap(payload: StructuredAnalysisPayload): Map<String, SpaceConceptDetail> {
    val map = linkedMapOf<String, SpaceConceptDetail>()

    // 0. Central Floating Page Detail
    map["__PAGE__"] = SpaceConceptDetail(
        id = "__PAGE__",
        title = "Page ${payload.pageNumber} — Core Synthesis",
        category = "page",
        typeLabel = "Analyzed Focus Page",
        description = payload.summary,
        backgroundInfo = payload.pageContextSummary.ifBlank {
            "This page was analyzed with surrounding book context so every orbiting concept links back to its exact argument."
        },
        contextBridge = if (payload.analyzedPages.size > 1) {
            "Context window covered pages: ${payload.analyzedPages.joinToString(", ")}."
        } else "",
        epistemicStatus = "explicit_fact",
        sourcePages = listOf(payload.pageNumber)
    )

    // Relationship adjacency map for Entities
    val relMap = mutableMapOf<String, MutableList<Pair<String, String>>>()
    payload.relationships.forEach { r ->
        relMap.getOrPut(r.sourceId) { mutableListOf() }.add(r.targetId to r.relationship)
        relMap.getOrPut(r.targetId) { mutableListOf() }.add(r.sourceId to r.relationship)
    }

    payload.entities.forEach { e ->
        map[e.id] = SpaceConceptDetail(
            id = e.id,
            title = e.name,
            category = "concept",
            typeLabel = e.type.replace('_', ' '),
            description = e.description,
            backgroundInfo = e.backgroundInfo,
            contextBridge = e.contextBridge,
            epistemicStatus = e.epistemicStatus,
            sourcePages = e.sourcePages.ifEmpty { listOf(payload.pageNumber) },
            relatedIds = relMap[e.id].orEmpty()
        )
    }

    payload.events.forEach { ev ->
        val dateStr = listOfNotNull(ev.startDate, ev.endDate).joinToString(" – ")
        map[ev.id] = SpaceConceptDetail(
            id = ev.id,
            title = if (dateStr.isNotBlank()) "${ev.name} ($dateStr)" else ev.name,
            category = "event",
            typeLabel = ev.period?.ifBlank { "Historical Event" } ?: "Historical Event",
            description = ev.description,
            backgroundInfo = ev.backgroundInfo.ifBlank {
                ev.location?.takeIf { it.isNotBlank() }?.let { "Occurred at/near $it." }.orEmpty()
            },
            contextBridge = "",
            epistemicStatus = ev.epistemicStatus,
            sourcePages = ev.sourcePages.ifEmpty { listOf(payload.pageNumber) }
        )
    }

    payload.locations.forEach { loc ->
        map[loc.id] = SpaceConceptDetail(
            id = loc.id,
            title = loc.name,
            category = "location",
            typeLabel = loc.regionType.replace('_', ' '),
            description = loc.description,
            backgroundInfo = loc.backgroundInfo,
            contextBridge = loc.routeTo?.takeIf { it.isNotBlank() }?.let { "Connected route toward $it." }.orEmpty(),
            epistemicStatus = "explicit_fact",
            sourcePages = loc.sourcePages.ifEmpty { listOf(payload.pageNumber) }
        )
    }

    payload.causalChains.forEach { c ->
        map[c.id] = SpaceConceptDetail(
            id = c.id,
            title = "${c.cause.take(36)} → ${c.consequence.take(36)}",
            category = "causal",
            typeLabel = "Cause & Effect",
            description = buildString {
                append("Cause: ${c.cause}\n")
                if (!c.intermediate.isNullOrBlank()) append("Bridge: ${c.intermediate}\n")
                append("Effect: ${c.consequence}")
            },
            backgroundInfo = c.evidence,
            contextBridge = "",
            epistemicStatus = c.epistemicStatus,
            sourcePages = c.sourcePages.ifEmpty { listOf(payload.pageNumber) }
        )
    }

    payload.quotations.forEachIndexed { idx, q ->
        val id = "quote_${idx + 1}"
        map[id] = SpaceConceptDetail(
            id = id,
            title = q.speaker?.takeIf { it.isNotBlank() }?.let { "Quote · $it" } ?: "Key Quotation",
            category = "quote",
            typeLabel = "Primary Quote",
            description = "“${q.quote}”",
            backgroundInfo = q.context,
            contextBridge = "",
            epistemicStatus = "explicit_fact",
            sourcePages = q.sourcePages.ifEmpty { listOf(payload.pageNumber) }
        )
    }

    return map
}

private fun buildSceneJson(
    payload: StructuredAnalysisPayload,
    bookTitle: String,
    pageSnapshotBase64: String?,
    conceptMap: Map<String, SpaceConceptDetail>
): String {
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    val nodes = conceptMap.values
        .filter { it.id != "__PAGE__" }
        .map { c ->
            mapOf(
                "id" to c.id,
                "label" to c.title,
                "category" to c.category,
                "type" to c.typeLabel.lowercase().replace(' ', '_')
            )
        }

    val edges = payload.relationships.map { r ->
        mapOf(
            "source" to r.sourceId,
            "target" to r.targetId,
            "label" to r.relationship
        )
    }

    val scene = mapOf(
        "page" to mapOf(
            "pageNumber" to payload.pageNumber,
            "bookTitle" to bookTitle,
            "summary" to payload.summary
        ),
        "pageImageBase64" to pageSnapshotBase64,
        "nodes" to nodes,
        "edges" to edges
    )
    return mapAdapter.toJson(scene)
}
