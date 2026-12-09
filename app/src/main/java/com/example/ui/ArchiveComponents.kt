package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai_provider.EpistemicStatus
import com.example.settings.BridgeSettings
import com.example.ui.theme.LocalArchiveColors

@Composable
fun BridgeStatusPill(
    settings: BridgeSettings,
    isReachable: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val archiveColors = LocalArchiveColors.current
    val (dotColor, icon, label) = when {
        settings.useMockProvider -> Triple(
            MaterialTheme.colorScheme.primary,
            Icons.Filled.Science,
            "Mock AI (Dev)"
        )
        isReachable == true -> Triple(
            archiveColors.connectedBadge,
            Icons.Filled.CheckCircle,
            settings.selectedModel.ifBlank { "Bridge Connected" }.take(20)
        )
        else -> Triple(
            MaterialTheme.colorScheme.secondary,
            Icons.Filled.CloudOff,
            if (settings.bridgeConfigured) "Bridge Offline" else "Setup Termux Bridge"
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f)),
        modifier = modifier
            .testTag("bridge_status_pill")
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(7.dp))
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = dotColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun EpistemicStatusBadge(
    statusWire: String,
    modifier: Modifier = Modifier
) {
    val archiveColors = LocalArchiveColors.current
    val status = EpistemicStatus.fromWire(statusWire)
    val accent = when (status) {
        EpistemicStatus.EXPLICIT_FACT -> archiveColors.explicitFact
        EpistemicStatus.AI_INTERPRETATION -> archiveColors.aiInterpretation
        EpistemicStatus.UNCERTAIN -> archiveColors.uncertainWarning
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Text(
            text = status.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun SourcePageChip(
    pageNumber: Int,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable { onJumpToPage(pageNumber) }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = "Jump to page $pageNumber",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "p. $pageNumber",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
fun EntityTypePill(
    type: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = accent.copy(alpha = 0.16f),
        modifier = modifier
    ) {
        Text(
            text = type.replace('_', ' ').uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
