package com.example.visual_engine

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import com.example.ai_provider.EpistemicStatus
import com.example.ai_provider.ExtractedCausalChain
import com.example.ai_provider.ExtractedComparison
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ui.EpistemicStatusBadge
import com.example.ui.SourcePageChip
import com.example.ui.theme.LocalArchiveColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComparisonBoardView(
    payload: StructuredAnalysisPayload?,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val comparisons = payload?.comparisons.orEmpty()
    val entities = payload?.entities.orEmpty()

    if (comparisons.isEmpty() && entities.size < 2) {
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
                    imageVector = Icons.Filled.CompareArrows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text("No Comparisons Available", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Analyze pages discussing contrasting thinkers, civilizations, ideologies, or events to inspect side-by-side comparisons.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    var customA by remember(entities) { mutableStateOf(entities.firstOrNull()?.id) }
    var customB by remember(entities) { mutableStateOf(entities.getOrNull(1)?.id) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (comparisons.isNotEmpty()) {
            item {
                Text(
                    text = "STRUCTURED COMPARISONS (${comparisons.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            items(comparisons, key = { "${it.id}_${it.title}" }) { cmp ->
                ComparisonCard(comparison = cmp, onJumpToPage = onJumpToPage)
            }
        }

        // Interactive Entity Side-by-Side Comparison Matrix
        if (entities.size >= 2) {
            item {
                val entA = entities.firstOrNull { it.id == customA } ?: entities[0]
                val entB = entities.firstOrNull { it.id == customB } ?: entities[1]
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "INTERACTIVE ENTITY MATRIX",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            entities.take(8).forEach { ent ->
                                FilterChip(
                                    selected = ent.id == entA.id || ent.id == entB.id,
                                    onClick = {
                                        if (ent.id != entA.id) {
                                            customB = customA
                                            customA = ent.id
                                        }
                                    },
                                    label = { Text(ent.name.take(18)) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(entA.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(entA.type.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(entA.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(entB.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                                    Text(entB.type.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(entB.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparisonCard(
    comparison: ExtractedComparison,
    onJumpToPage: (Int) -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(comparison.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                EpistemicStatusBadge(comparison.epistemicStatus)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = comparison.subjectA,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = comparison.subjectB,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (comparison.similarities.isNotEmpty()) {
                Text("SIMILARITIES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                comparison.similarities.forEach { s ->
                    Text("• $s", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (comparison.differences.isNotEmpty()) {
                Text("KEY DIFFERENCES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                comparison.differences.forEach { d ->
                    Text("• $d", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (comparison.conflicts.isNotEmpty()) {
                Text("CONFLICTING IDEAS / THEORIES", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                comparison.conflicts.forEach { c ->
                    Text("• $c", style = MaterialTheme.typography.bodySmall)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                comparison.sourcePages.forEach { pg ->
                    SourcePageChip(pageNumber = pg, onJumpToPage = onJumpToPage)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CauseEffectDiagramView(
    payload: StructuredAnalysisPayload?,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val chains = payload?.causalChains.orEmpty()
    if (chains.isEmpty()) {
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
                    imageVector = Icons.Filled.DeviceHub,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Text("No Causal Chains Detected", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Analyze passages explaining historical causes, economic catalysts, or logical consequences to visualize causal diagrams.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "CAUSE-AND-EFFECT DIAGRAMS (${chains.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(chains, key = { "${it.id}_${it.cause.take(20)}" }) { chain ->
            CausalChainCard(chain = chain, onJumpToPage = onJumpToPage)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CausalChainCard(
    chain: ExtractedCausalChain,
    onJumpToPage: (Int) -> Unit
) {
    val archiveColors = LocalArchiveColors.current
    val isExplicit = EpistemicStatus.fromWire(chain.epistemicStatus) == EpistemicStatus.EXPLICIT_FACT
    val borderColor = if (isExplicit) archiveColors.explicitFact else archiveColors.aiInterpretation

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.2.dp, borderColor.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${chain.relationshipKind.uppercase()} CAUSAL LINK",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                EpistemicStatusBadge(chain.epistemicStatus)
            }

            CausalStageBox(label = "ROOT CAUSE", text = chain.cause, accent = MaterialTheme.colorScheme.primary)

            Icon(
                imageVector = Icons.Filled.ArrowDownward,
                contentDescription = "Leads to",
                tint = borderColor,
                modifier = Modifier.size(20.dp)
            )

            if (!chain.intermediate.isNullOrBlank()) {
                CausalStageBox(
                    label = "INTERMEDIATE CATALYST",
                    text = chain.intermediate,
                    accent = MaterialTheme.colorScheme.tertiary
                )
                Icon(
                    imageVector = Icons.Filled.ArrowDownward,
                    contentDescription = "Results in",
                    tint = borderColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            CausalStageBox(label = "CONSEQUENCE", text = chain.consequence, accent = MaterialTheme.colorScheme.secondary)

            if (chain.evidence.isNotBlank()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Evidence: ${chain.evidence}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(2.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                chain.sourcePages.forEach { pg ->
                    SourcePageChip(pageNumber = pg, onJumpToPage = onJumpToPage)
                }
            }
        }
    }
}

@Composable
private fun CausalStageBox(
    label: String,
    text: String,
    accent: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
