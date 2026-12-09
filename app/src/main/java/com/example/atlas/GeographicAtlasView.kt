package com.example.atlas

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ai_provider.ExtractedLocation
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ui.SourcePageChip
import org.json.JSONArray
import org.json.JSONObject

/**
 * Geographic Atlas using an OpenStreetMap-compatible Leaflet WebView for verified coordinates,
 * plus an archival gazetteer for ungeocoded places (strictly never fabricating coordinates).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeographicAtlasView(
    payload: StructuredAnalysisPayload?,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val locations = payload?.locations.orEmpty()
    if (locations.isEmpty()) {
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
                    imageVector = Icons.Filled.Explore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text("No Geographic References Yet", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Analyze passages referencing cities, historical territories, migration routes, or trade corridors to populate the Geographic Atlas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val geocoded = remember(locations) {
        locations.filter { it.latitude != null && it.longitude != null }
    }
    val ungeocoded = remember(locations) {
        locations.filter { it.latitude == null || it.longitude == null }
    }
    val mapHtml = remember(geocoded) { buildOsmLeafletHtml(geocoded) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (geocoded.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "OPENSTREETMAP ATLAS (${geocoded.size} VERIFIED MARKERS)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(14.dp))
                    ) {
                        OsmMapWebView(html = mapHtml, onJumpToPage = onJumpToPage)
                    }
                }
            }
        } else {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "None of the extracted locations included verified latitude/longitude coordinates. Visual Archive never fabricates coordinates—review the archival gazetteer below or run semantic analysis via your Termux bridge.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        item {
            Text(
                text = "GEOGRAPHIC GAZETTEER & ROUTES (${locations.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }

        items(locations, key = { "${it.id}_${it.name}" }) { loc ->
            LocationDossierCard(location = loc, onJumpToPage = onJumpToPage)
        }

        if (ungeocoded.isNotEmpty() && geocoded.isNotEmpty()) {
            item {
                Text(
                    text = "${ungeocoded.size} location(s) omitted from map pins because verified coordinates were not provided.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OsmMapWebView(
    html: String,
    onJumpToPage: (Int) -> Unit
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
                        fun jumpToPage(page: Int) {
                            post { onJumpToPage(page) }
                        }
                    },
                    "VisualArchiveAtlas"
                )
                loadDataWithBaseURL("https://tile.openstreetmap.org", html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL("https://tile.openstreetmap.org", html, "text/html", "UTF-8", null)
        },
        modifier = Modifier.fillMaxSize()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocationDossierCard(
    location: ExtractedLocation,
    onJumpToPage: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(location.name, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = location.regionType.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (location.latitude != null && location.longitude != null) {
                Text(
                    text = "COORD: ${"%.4f".format(location.latitude)}, ${"%.4f".format(location.longitude)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (location.description.isNotBlank()) {
                Text(
                    text = location.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!location.routeTo.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Route,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${location.routeType ?: "Route"} → ${location.routeTo}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                location.sourcePages.forEach { pg ->
                    SourcePageChip(pageNumber = pg, onJumpToPage = onJumpToPage)
                }
            }
        }
    }
}

private fun buildOsmLeafletHtml(locations: List<ExtractedLocation>): String {
    val jsonArray = JSONArray()
    locations.forEach { loc ->
        jsonArray.put(
            JSONObject().apply {
                put("name", loc.name)
                put("desc", loc.description)
                put("lat", loc.latitude)
                put("lng", loc.longitude)
                put("routeTo", loc.routeTo ?: "")
                put("page", loc.sourcePages.firstOrNull() ?: 1)
            }
        )
    }
    val dataJson = jsonArray.toString()

    return """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
  <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
  <style>
    html, body, #map { height: 100%; width: 100%; margin: 0; padding: 0; background: #141316; color: #EDEAE2; font-family: sans-serif; }
    .offline-fallback { padding: 16px; }
    .popup-btn { background: #C9A25B; color: #141210; border: none; border-radius: 6px; padding: 4px 10px; font-weight: 600; margin-top: 6px; cursor: pointer; }
  </style>
</head>
<body>
  <div id="map"></div>
  <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
  <script>
    const places = $dataJson;
    if (typeof L === 'undefined') {
      document.getElementById('map').innerHTML =
        '<div class="offline-fallback"><h3>Offline Coordinate Plot</h3>' +
        places.map(p => '<p><b>' + p.name + '</b> (' + p.lat.toFixed(2) + ', ' + p.lng.toFixed(2) + ')</p>').join('') +
        '</div>';
    } else {
      const map = L.map('map', { zoomControl: true }).setView([places[0].lat, places[0].lng], 5);
      L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 18,
        attribution: '&copy; OpenStreetMap contributors'
      }).addTo(map);
      const byName = {};
      const bounds = [];
      places.forEach(p => {
        byName[p.name.toLowerCase()] = p;
        bounds.push([p.lat, p.lng]);
        const marker = L.circleMarker([p.lat, p.lng], {
          radius: 8, color: '#B83B3B', fillColor: '#C9A25B', fillOpacity: 0.9, weight: 2
        }).addTo(map);
        marker.bindPopup(
          '<b>' + p.name + '</b><br/>' + p.desc +
          '<br/><button class="popup-btn" onclick="VisualArchiveAtlas.jumpToPage(' + p.page + ')">Open p. ' + p.page + '</button>'
        );
      });
      places.forEach(p => {
        if (p.routeTo) {
          const target = byName[p.routeTo.toLowerCase()];
          if (target) {
            L.polyline([[p.lat, p.lng], [target.lat, target.lng]], {
              color: '#B83B3B', weight: 2.5, dashArray: '6, 6'
            }).addTo(map);
          }
        }
      });
      if (bounds.length > 1) {
        map.fitBounds(bounds, { padding: [32, 32] });
      }
    }
  </script>
</body>
</html>
    """.trimIndent()
}
