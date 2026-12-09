package com.example.timeline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.ai_provider.ExtractedEvent
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ui.EpistemicStatusBadge
import com.example.ui.SourcePageChip
import com.example.ui.theme.LocalArchiveColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimelineModeView(
    payload: StructuredAnalysisPayload?,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val events = payload?.events.orEmpty()
    if (events.isEmpty()) {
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
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text("No Chronological Events Extracted", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Analyze pages containing historical events, dates, or eras to generate an interactive parallel timeline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val tracks = remember(events) { listOf("All Tracks") + events.map { it.track }.distinct() }
    var selectedTrack by remember { mutableStateOf("All Tracks") }
    val visibleEvents = remember(events, selectedTrack) {
        if (selectedTrack == "All Tracks") events else events.filter { it.track == selectedTrack }
    }
    val archiveColors = LocalArchiveColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("HISTORICAL CHRONOLOGY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (tracks.size > 2) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tracks.forEach { track ->
                            FilterChip(
                                selected = selectedTrack == track,
                                onClick = { selectedTrack = track },
                                label = { Text(track) }
                            )
                        }
                    }
                }
            }
        }

        itemsIndexed(visibleEvents, key = { idx, ev -> "${ev.id}_$idx" }) { index, event ->
            TimelineEventRow(
                event = event,
                isLast = index == visibleEvents.lastIndex,
                uncertainColor = archiveColors.uncertainWarning,
                onJumpToPage = onJumpToPage
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineEventRow(
    event: ExtractedEvent,
    isLast: Boolean,
    uncertainColor: androidx.compose.ui.graphics.Color,
    onJumpToPage: (Int) -> Unit
) {
    val dateLabel = buildString {
        if (event.isDateUncertain) append("≈ ")
        append(event.startDate ?: "Date Unspecified")
        if (!event.endDate.isNullOrBlank()) {
            append(" – ")
            append(event.endDate)
        }
    }
    val markerColor = if (event.isDateUncertain || event.startDate == null) {
        uncertainColor
    } else {
        MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Chronological vertical spine
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(markerColor)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(110.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(
                width = 1.dp,
                color = if (event.isDateUncertain) uncertainColor.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = markerColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = markerColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (event.isDateUncertain || event.startDate == null) {
                            Icon(
                                imageVector = Icons.Filled.HelpOutline,
                                contentDescription = "Approximate or unspecified date",
                                tint = uncertainColor,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    EpistemicStatusBadge(event.epistemicStatus)
                }

                if (!event.period.isNullOrBlank()) {
                    Text(
                        text = "${event.period}  ·  ${event.track}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = event.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (event.description.isNotBlank()) {
                    Text(
                        text = event.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!event.location.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Place,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = event.location,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        event.sourcePages.forEach { pg ->
                            SourcePageChip(pageNumber = pg, onJumpToPage = onJumpToPage)
                        }
                    }
                }
            }
        }
    }
}
