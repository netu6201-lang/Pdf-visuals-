package com.example.visual_engine

import com.example.ai_provider.CURRENT_SCHEMA_VERSION
import com.example.ai_provider.EpistemicStatus
import com.example.ai_provider.ExtractedCausalChain
import com.example.ai_provider.ExtractedComparison
import com.example.ai_provider.ExtractedEntity
import com.example.ai_provider.ExtractedEvent
import com.example.ai_provider.ExtractedLocation
import com.example.ai_provider.ExtractedQuotation
import com.example.ai_provider.ExtractedRelationship
import com.example.ai_provider.SchemaValidator
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ai_provider.UncertaintyNote
import com.example.ai_provider.VisualizationMode
import com.example.ai_provider.VisualizationRecommendation
import com.example.local_database.ArchiveRepository
import com.example.local_database.KnowledgeEdgeEntity
import com.example.local_database.KnowledgeNodeEntity
import com.example.local_database.PageAnalysisEntity
import com.example.local_database.VisualBoardEntity
import kotlin.math.cos
import kotlin.math.sin

object BoardFactory {

    /**
     * Converts a validated AI analysis payload into a persisted interactive Investigation Board
     * with initial radial-clustered corkboard positions and source-linked edges.
     */
    suspend fun createAndPersistBoard(
        repository: ArchiveRepository,
        bookId: Long,
        bookTitle: String,
        payload: StructuredAnalysisPayload,
        mode: VisualizationMode = VisualizationMode.INVESTIGATION_BOARD,
        customTitle: String? = null
    ): Long {
        val pagesLabel = formatPageRange(payload.analyzedPages.ifEmpty { listOf(payload.pageNumber) })
        val title = customTitle?.takeIf { it.isNotBlank() }
            ?: "${bookTitle.take(28)} · $pagesLabel"

        val boardId = repository.insertBoard(
            VisualBoardEntity(
                bookId = bookId,
                title = title,
                visualizationType = mode.wireValue,
                boardJson = SchemaValidator.serializePayload(payload),
                sourcePagesLabel = pagesLabel
            )
        )

        val externalIdToDbId = mutableMapOf<String, Long>()
        val items = buildList {
            payload.entities.forEach { add(it) }
            // Also include standalone events that don't duplicate an entity name
            val entityNames = payload.entities.map { it.name.lowercase() }.toSet()
            payload.events.filter { it.name.lowercase() !in entityNames }.take(6).forEach { ev ->
                add(
                    ExtractedEntity(
                        id = ev.id.ifBlank { "ev_${ev.name.hashCode()}" },
                        name = ev.name,
                        type = "historical_event",
                        description = buildString {
                            ev.startDate?.let { append("[$it] ") }
                            append(ev.description.ifBlank { ev.location.orEmpty() })
                        },
                        epistemicStatus = ev.epistemicStatus,
                        sourcePages = ev.sourcePages
                    )
                )
            }
        }

        val count = items.size.coerceAtLeast(1)
        val centerX = 560f
        val centerY = 440f
        val radiusX = if (count <= 4) 260f else 360f
        val radiusY = if (count <= 4) 200f else 280f

        items.forEachIndexed { index, ent ->
            val angle = (2.0 * Math.PI * index.toDouble() / count.toDouble()) - (Math.PI / 2.0)
            val x = if (index == 0 && count > 3) {
                centerX - 110f
            } else {
                (centerX + radiusX * cos(angle)).toFloat() - 110f
            }
            val y = if (index == 0 && count > 3) {
                centerY - 70f
            } else {
                (centerY + radiusY * sin(angle)).toFloat() - 70f
            }
            val nodeId = repository.insertNode(
                KnowledgeNodeEntity(
                    boardId = boardId,
                    externalId = ent.id,
                    title = ent.name,
                    type = ent.type,
                    description = ent.description,
                    epistemicStatus = ent.epistemicStatus,
                    sourcePages = ent.sourcePages.joinToString(","),
                    posX = x.coerceAtLeast(40f),
                    posY = y.coerceAtLeast(40f),
                    isManualNote = false
                )
            )
            externalIdToDbId[ent.id] = nodeId
        }

        // Insert relationship edges
        payload.relationships.forEach { rel ->
            val sourceDb = externalIdToDbId[rel.sourceId]
            val targetDb = externalIdToDbId[rel.targetId]
            if (sourceDb != null && targetDb != null && sourceDb != targetDb) {
                repository.insertEdge(
                    KnowledgeEdgeEntity(
                        boardId = boardId,
                        sourceNodeId = sourceDb,
                        targetNodeId = targetDb,
                        relationship = rel.relationship,
                        evidence = rel.evidence,
                        isInferred = EpistemicStatus.fromWire(rel.epistemicStatus) != EpistemicStatus.EXPLICIT_FACT
                    )
                )
            }
        }

        return boardId
    }

    /**
     * Merges multiple persisted page analyses for a single book into a unified cross-page
     * StructuredAnalysisPayload without fabricating pages that were never analyzed.
     */
    fun mergeBookAnalyses(analyses: List<PageAnalysisEntity>): StructuredAnalysisPayload? {
        if (analyses.isEmpty()) return null
        val parsed = analyses.mapNotNull { SchemaValidator.parseStoredPayload(it.analysisJson) }
        if (parsed.isEmpty()) return null

        val allPages = parsed.flatMap { it.analyzedPages.ifEmpty { listOf(it.pageNumber) } }
            .distinct()
            .sorted()

        // Deduplicate entities by normalized name while merging their source pages
        val entityByName = LinkedHashMap<String, ExtractedEntity>()
        val idRemap = mutableMapOf<String, String>()

        parsed.forEach { payload ->
            payload.entities.forEach { ent ->
                val key = ent.name.lowercase().trim()
                val existing = entityByName[key]
                if (existing == null) {
                    val canonicalId = "merged_${entityByName.size + 1}"
                    idRemap[ent.id] = canonicalId
                    entityByName[key] = ent.copy(
                        id = canonicalId,
                        sourcePages = ent.sourcePages.distinct().sorted()
                    )
                } else {
                    idRemap[ent.id] = existing.id
                    val mergedDesc = if (existing.description.length >= ent.description.length) {
                        existing.description
                    } else ent.description
                    entityByName[key] = existing.copy(
                        description = mergedDesc,
                        sourcePages = (existing.sourcePages + ent.sourcePages).distinct().sorted()
                    )
                }
            }
        }

        val mergedRelationships = mutableListOf<ExtractedRelationship>()
        val seenRelKeys = mutableSetOf<String>()
        parsed.forEach { payload ->
            payload.relationships.forEach { rel ->
                val src = idRemap[rel.sourceId] ?: return@forEach
                val dst = idRemap[rel.targetId] ?: return@forEach
                if (src == dst) return@forEach
                val key = "$src->$dst:${rel.relationship.lowercase()}"
                if (seenRelKeys.add(key)) {
                    mergedRelationships += rel.copy(sourceId = src, targetId = dst)
                }
            }
        }

        val mergedEvents = parsed.flatMap { it.events }
            .distinctBy { "${it.name.lowercase()}|${it.startDate}" }
        val mergedLocations = parsed.flatMap { it.locations }
            .distinctBy { it.name.lowercase() }
        val mergedComparisons = parsed.flatMap { it.comparisons }
            .distinctBy { "${it.subjectA.lowercase()}|${it.subjectB.lowercase()}" }
        val mergedCausal = parsed.flatMap { it.causalChains }
            .distinctBy { "${it.cause.lowercase()}|${it.consequence.lowercase()}" }
        val mergedQuotes = parsed.flatMap { it.quotations }
            .distinctBy { it.quote.take(60).lowercase() }
        val mergedUncertainties = parsed.flatMap { it.uncertainties }
            .distinctBy { it.detail.take(60).lowercase() }
        val mergedRecs = parsed.flatMap { it.visualizationRecommendations }
            .distinctBy { it.type }

        val summary = buildString {
            append("Cross-page synthesis across ${allPages.size} analyzed page(s) (${formatPageRange(allPages)}). ")
            append(parsed.first().summary)
        }

        return StructuredAnalysisPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            pageNumber = allPages.firstOrNull() ?: 1,
            analyzedPages = allPages,
            summary = summary,
            entities = entityByName.values.toList(),
            events = mergedEvents,
            relationships = mergedRelationships,
            locations = mergedLocations,
            comparisons = mergedComparisons,
            causalChains = mergedCausal,
            quotations = mergedQuotes,
            visualizationRecommendations = mergedRecs,
            uncertainties = mergedUncertainties
        )
    }

    fun formatPageRange(pages: List<Int>): String {
        val sorted = pages.filter { it > 0 }.distinct().sorted()
        if (sorted.isEmpty()) return "p. 1"
        if (sorted.size == 1) return "p. ${sorted.first()}"
        val isContiguous = sorted.last() - sorted.first() + 1 == sorted.size
        return if (isContiguous) {
            "pp. ${sorted.first()}–${sorted.last()}"
        } else {
            "pp. ${sorted.take(4).joinToString(", ")}" + if (sorted.size > 4) " (+${sorted.size - 4})" else ""
        }
    }
}
