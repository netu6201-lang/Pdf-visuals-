package com.example.knowledge_graph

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ai_provider.ExtractedEntity
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ui.EpistemicStatusBadge
import com.example.ui.SourcePageChip
import org.json.JSONArray
import org.json.JSONObject

/**
 * Interactive Cytoscape.js Knowledge Graph rendered in an embedded WebView with an automatic
 * self-contained offline SVG force-layout fallback so exploration works both online and offline.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KnowledgeGraphView(
    payload: StructuredAnalysisPayload?,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val entities = payload?.entities.orEmpty()
    val relationships = payload?.relationships.orEmpty()

    if (entities.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountTree,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text("Knowledge Graph Empty", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Analyze one or more pages to generate an interactive Cytoscape.js concept and relationship network.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val entityTypes = remember(entities) { listOf("all") + entities.map { it.type }.distinct() }
    var selectedType by remember { mutableStateOf("all") }
    var focusedEntityId by remember { mutableStateOf<String?>(null) }

    val filteredEntities = remember(entities, selectedType) {
        if (selectedType == "all") entities else entities.filter { it.type == selectedType }
    }
    val visibleIds = remember(filteredEntities) { filteredEntities.map { it.id }.toSet() }
    val filteredEdges = remember(relationships, visibleIds) {
        relationships.filter { it.sourceId in visibleIds && it.targetId in visibleIds }
    }

    val html = remember(filteredEntities, filteredEdges) {
        buildCytoscapeHtml(filteredEntities, filteredEdges)
    }

    val selectedEntity: ExtractedEntity? = remember(focusedEntityId, entities) {
        entities.firstOrNull { it.id == focusedEntityId }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Entity Type Filter Bar
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            entityTypes.forEach { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { selectedType = type },
                    label = { Text(type.replace('_', ' ').replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        // Cytoscape.js + Offline SVG Graph Viewport
        Surface(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
        ) {
            CytoscapeWebView(
                html = html,
                onNodeTapped = { id -> focusedEntityId = id }
            )
        }

        // Selected Node Dossier Footer
        if (selectedEntity != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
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
                        Text(selectedEntity.name, style = MaterialTheme.typography.titleMedium)
                        EpistemicStatusBadge(selectedEntity.epistemicStatus)
                    }
                    if (selectedEntity.description.isNotBlank()) {
                        Text(
                            text = selectedEntity.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        selectedEntity.sourcePages.forEach { pg ->
                            SourcePageChip(pageNumber = pg, onJumpToPage = onJumpToPage)
                        }
                    }
                }
            }
        } else {
            Text(
                text = "Tap any node in the graph to inspect its dossier and jump back to its PDF source page.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CytoscapeWebView(
    html: String,
    onNodeTapped: (String) -> Unit
) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                webViewClient = WebViewClient()
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onSelectNode(nodeId: String) {
                            post { onNodeTapped(nodeId) }
                        }
                    },
                    "VisualArchiveGraph"
                )
                loadDataWithBaseURL("https://unpkg.com", html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL("https://unpkg.com", html, "text/html", "UTF-8", null)
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun buildCytoscapeHtml(
    entities: List<ExtractedEntity>,
    relationships: List<com.example.ai_provider.ExtractedRelationship>
): String {
    val elements = JSONArray()
    entities.forEach { ent ->
        val color = when (ent.type.lowercase()) {
            "person" -> "#C9A25B"
            "historical_event", "event" -> "#B83B3B"
            "location" -> "#5A9AA8"
            "organization", "civilization" -> "#8C72B8"
            else -> "#5E9E76"
        }
        elements.put(
            JSONObject().put(
                "data",
                JSONObject()
                    .put("id", ent.id)
                    .put("label", ent.name)
                    .put("color", color)
            )
        )
    }
    relationships.forEachIndexed { idx, rel ->
        elements.put(
            JSONObject().put(
                "data",
                JSONObject()
                    .put("id", "e_$idx")
                    .put("source", rel.sourceId)
                    .put("target", rel.targetId)
                    .put("label", rel.relationship.take(24))
            )
        )
    }
    val elementsJson = elements.toString()

    return """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
  <style>
    html, body, #cy { width: 100%; height: 100%; margin: 0; padding: 0; background: #141316; overflow: hidden; font-family: sans-serif; }
  </style>
</head>
<body>
  <div id="cy"></div>
  <script src="https://unpkg.com/cytoscape@3.30.2/dist/cytoscape.min.js"></script>
  <script>
    const elements = $elementsJson;
    function renderOfflineSvg() {
      const container = document.getElementById('cy');
      const w = window.innerWidth || 400, h = window.innerHeight || 400;
      const nodes = elements.filter(e => !e.data.source);
      const edges = elements.filter(e => e.data.source);
      const cx = w / 2, cy = h / 2, r = Math.min(w, h) * 0.34;
      const pos = {};
      nodes.forEach((n, i) => {
        const a = (2 * Math.PI * i / Math.max(nodes.length, 1)) - Math.PI / 2;
        pos[n.data.id] = { x: cx + r * Math.cos(a), y: cy + r * Math.sin(a), color: n.data.color, label: n.data.label };
      });
      let svg = '<svg width="100%" height="100%" viewBox="0 0 ' + w + ' ' + h + '">';
      edges.forEach(e => {
        const s = pos[e.data.source], t = pos[e.data.target];
        if (s && t) {
          svg += '<line x1="'+s.x+'" y1="'+s.y+'" x2="'+t.x+'" y2="'+t.y+'" stroke="#B83B3B" stroke-width="2" opacity="0.8"/>';
          svg += '<text x="'+((s.x+t.x)/2)+'" y="'+((s.y+t.y)/2 - 4)+'" fill="#A09B90" font-size="10" text-anchor="middle">'+e.data.label+'</text>';
        }
      });
      Object.entries(pos).forEach(([id, p]) => {
        svg += '<g onclick="VisualArchiveGraph.onSelectNode(\''+id+'\')" style="cursor:pointer">';
        svg += '<circle cx="'+p.x+'" cy="'+p.y+'" r="20" fill="#1F1E24" stroke="'+p.color+'" stroke-width="2.5"/>';
        svg += '<text x="'+p.x+'" y="'+(p.y + 34)+'" fill="#EDEAE2" font-size="11" text-anchor="middle">'+p.label.slice(0, 18)+'</text></g>';
      });
      svg += '</svg>';
      container.innerHTML = svg;
    }

    if (typeof cytoscape === 'undefined') {
      renderOfflineSvg();
    } else {
      const cy = cytoscape({
        container: document.getElementById('cy'),
        elements: elements,
        style: [
          {
            selector: 'node',
            style: {
              'background-color': '#1F1E24',
              'border-color': 'data(color)',
              'border-width': 3,
              'label': 'data(label)',
              'color': '#EDEAE2',
              'font-size': 11,
              'text-valign': 'bottom',
              'text-margin-y': 6,
              'width': 36,
              'height': 36
            }
          },
          {
            selector: 'edge',
            style: {
              'width': 2,
              'line-color': '#B83B3B',
              'target-arrow-color': '#B83B3B',
              'target-arrow-shape': 'triangle',
              'curve-style': 'bezier',
              'label': 'data(label)',
              'font-size': 9,
              'color': '#A09B90',
              'text-background-color': '#141316',
              'text-background-opacity': 0.85,
              'text-background-padding': 2
            }
          }
        ],
        layout: { name: 'cose', animate: true, padding: 36 }
      });
      cy.on('tap', 'node', evt => {
        VisualArchiveGraph.onSelectNode(evt.target.id());
      });
    }
  </script>
</body>
</html>
    """.trimIndent()
}
