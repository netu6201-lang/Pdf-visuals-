package com.example.ai_provider

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

data class ValidatedAnalysisResult(
    val payload: StructuredAnalysisPayload,
    val canonicalJson: String,
    val warnings: List<String>
)

object SchemaValidator {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val analysisAdapter = moshi.adapter(StructuredAnalysisPayload::class.java)
    private val askAdapter = moshi.adapter(AskBookResponse::class.java)

    /**
     * Strips markdown code fences and locates the outermost JSON object in raw LLM output.
     */
    fun extractJsonObject(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        if (firstBrace < 0 || lastBrace <= firstBrace) return null
        return trimmed.substring(firstBrace, lastBrace + 1)
    }

    /**
     * Parses, validates, sanitizes, and normalizes AI JSON responses before rendering.
     * Guarantees valid source_pages references and rejects fabricated/out-of-range coordinates.
     */
    fun validateAnalysisJson(
        rawText: String,
        expectedPageNumber: Int,
        analyzedPages: List<Int>
    ): Result<ValidatedAnalysisResult> {
        val warnings = mutableListOf<String>()
        val defaultPages = analyzedPages.ifEmpty { listOf(expectedPageNumber) }.distinct().sorted()
        val jsonObject = extractJsonObject(rawText)
            ?: return Result.failure(
                IllegalArgumentException("AI response did not contain a valid JSON object.")
            )

        val parsed = runCatching { analysisAdapter.fromJson(jsonObject) }.getOrElse { err ->
            return Result.failure(
                IllegalArgumentException("Schema JSON parse failed: ${err.message}")
            )
        } ?: return Result.failure(IllegalArgumentException("Parsed JSON payload was empty."))

        val validPageSet = defaultPages.toSet()
        fun sanitizePages(pages: List<Int>): List<Int> {
            val filtered = pages.filter { it > 0 && (validPageSet.isEmpty() || it in validPageSet) }.distinct()
            return if (filtered.isNotEmpty()) filtered else listOf(expectedPageNumber)
        }

        if (parsed.schemaVersion != CURRENT_SCHEMA_VERSION) {
            warnings += "Normalized schema_version '${parsed.schemaVersion}' to '$CURRENT_SCHEMA_VERSION'."
        }

        val normalizedEntities = parsed.entities
            .filter { it.name.isNotBlank() }
            .mapIndexed { idx, entity ->
                val cleanId = entity.id.trim().ifBlank { "entity_${idx + 1}" }
                entity.copy(
                    id = cleanId,
                    name = entity.name.trim(),
                    type = entity.type.lowercase().trim().ifBlank { "concept" },
                    description = entity.description.trim(),
                    backgroundInfo = entity.backgroundInfo.trim(),
                    contextBridge = entity.contextBridge.trim(),
                    epistemicStatus = EpistemicStatus.fromWire(entity.epistemicStatus).wireValue,
                    sourcePages = sanitizePages(entity.sourcePages)
                )
            }

        val entityIds = normalizedEntities.map { it.id }.toSet()

        val normalizedEvents = parsed.events
            .filter { it.name.isNotBlank() }
            .mapIndexed { idx, ev ->
                ev.copy(
                    id = ev.id.trim().ifBlank { "event_${idx + 1}" },
                    name = ev.name.trim(),
                    startDate = ev.startDate?.trim()?.takeIf { it.isNotEmpty() },
                    endDate = ev.endDate?.trim()?.takeIf { it.isNotEmpty() },
                    track = ev.track.trim().ifBlank { "Primary" },
                    backgroundInfo = ev.backgroundInfo.trim(),
                    epistemicStatus = EpistemicStatus.fromWire(ev.epistemicStatus).wireValue,
                    sourcePages = sanitizePages(ev.sourcePages)
                )
            }

        val normalizedRelationships = parsed.relationships
            .filter { it.sourceId.isNotBlank() && it.targetId.isNotBlank() && it.relationship.isNotBlank() }
            .map { rel ->
                if (rel.sourceId !in entityIds || rel.targetId !in entityIds) {
                    warnings += "Relationship '${rel.relationship}' references an external or unmatched entity ID."
                }
                rel.copy(
                    epistemicStatus = EpistemicStatus.fromWire(rel.epistemicStatus).wireValue,
                    sourcePages = sanitizePages(rel.sourcePages)
                )
            }

        val normalizedLocations = parsed.locations
            .filter { it.name.isNotBlank() }
            .mapIndexed { idx, loc ->
                val hasValidCoords = loc.latitude != null && loc.longitude != null &&
                    loc.latitude in -90.0..90.0 && loc.longitude in -180.0..180.0 &&
                    !(loc.latitude == 0.0 && loc.longitude == 0.0)
                if ((loc.latitude != null || loc.longitude != null) && !hasValidCoords) {
                    warnings += "Dropped invalid or unverified coordinates for location '${loc.name}'."
                }
                loc.copy(
                    id = loc.id.trim().ifBlank { "loc_${idx + 1}" },
                    name = loc.name.trim(),
                    backgroundInfo = loc.backgroundInfo.trim(),
                    latitude = if (hasValidCoords) loc.latitude else null,
                    longitude = if (hasValidCoords) loc.longitude else null,
                    sourcePages = sanitizePages(loc.sourcePages)
                )
            }

        val normalizedComparisons = parsed.comparisons
            .filter { it.subjectA.isNotBlank() && it.subjectB.isNotBlank() }
            .mapIndexed { idx, cmp ->
                cmp.copy(
                    id = cmp.id.trim().ifBlank { "cmp_${idx + 1}" },
                    title = cmp.title.trim().ifBlank { "${cmp.subjectA} vs. ${cmp.subjectB}" },
                    epistemicStatus = EpistemicStatus.fromWire(cmp.epistemicStatus).wireValue,
                    sourcePages = sanitizePages(cmp.sourcePages)
                )
            }

        val normalizedCausal = parsed.causalChains
            .filter { it.cause.isNotBlank() && it.consequence.isNotBlank() }
            .mapIndexed { idx, chain ->
                chain.copy(
                    id = chain.id.trim().ifBlank { "causal_${idx + 1}" },
                    epistemicStatus = EpistemicStatus.fromWire(chain.epistemicStatus).wireValue,
                    sourcePages = sanitizePages(chain.sourcePages)
                )
            }

        val normalizedQuotes = parsed.quotations
            .filter { it.quote.isNotBlank() }
            .map { q -> q.copy(sourcePages = sanitizePages(q.sourcePages)) }

        val normalizedUncertainties = parsed.uncertainties
            .filter { it.detail.isNotBlank() || it.topic.isNotBlank() }
            .map { u -> u.copy(sourcePages = sanitizePages(u.sourcePages)) }

        val recommendations = parsed.visualizationRecommendations
            .filter { VisualizationMode.fromWire(it.type) != null }
            .ifEmpty {
                deriveAutomaticRecommendations(
                    entities = normalizedEntities,
                    events = normalizedEvents,
                    locations = normalizedLocations,
                    comparisons = normalizedComparisons,
                    causalChains = normalizedCausal
                )
            }

        val finalSummary = parsed.summary.trim().ifBlank {
            warnings += "Summary field was missing; synthesized minimal overview notice."
            "Structured intelligence extracted from page(s) ${defaultPages.joinToString(", ")}."
        }

        val sanitized = StructuredAnalysisPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            pageNumber = expectedPageNumber,
            analyzedPages = defaultPages,
            summary = finalSummary,
            pageContextSummary = parsed.pageContextSummary.trim(),
            entities = normalizedEntities,
            events = normalizedEvents,
            relationships = normalizedRelationships,
            locations = normalizedLocations,
            comparisons = normalizedComparisons,
            causalChains = normalizedCausal,
            quotations = normalizedQuotes,
            visualizationRecommendations = recommendations,
            uncertainties = normalizedUncertainties
        )

        return Result.success(
            ValidatedAnalysisResult(
                payload = sanitized,
                canonicalJson = analysisAdapter.toJson(sanitized),
                warnings = warnings
            )
        )
    }

    fun parseStoredPayload(json: String): StructuredAnalysisPayload? =
        runCatching { analysisAdapter.fromJson(json) }.getOrNull()

    fun serializePayload(payload: StructuredAnalysisPayload): String =
        analysisAdapter.toJson(payload)

    fun parseAskBookResponse(rawText: String, allowedPages: List<Int>): AskBookResponse {
        val jsonObj = extractJsonObject(rawText)
        if (jsonObj != null) {
            val parsed = runCatching { askAdapter.fromJson(jsonObj) }.getOrNull()
            if (parsed != null && parsed.answer.isNotBlank()) {
                val cleanPages = parsed.citedPages
                    .filter { it > 0 && (allowedPages.isEmpty() || it in allowedPages) }
                    .distinct()
                    .sorted()
                return parsed.copy(citedPages = cleanPages)
            }
        }
        val pageRegex = Regex("""(?i)(?:p\.|page)\s*(\d+)""")
        val foundPages = pageRegex.findAll(rawText)
            .mapNotNull { it.groupValues.getOrNull(1)?.toIntOrNull() }
            .filter { allowedPages.isEmpty() || it in allowedPages }
            .distinct()
            .sorted()
            .toList()
        return AskBookResponse(
            answer = rawText.trim(),
            citedPages = foundPages.ifEmpty { allowedPages.take(1) },
            epistemicNote = "Response parsed from plain text output."
        )
    }

    private fun deriveAutomaticRecommendations(
        entities: List<ExtractedEntity>,
        events: List<ExtractedEvent>,
        locations: List<ExtractedLocation>,
        comparisons: List<ExtractedComparison>,
        causalChains: List<ExtractedCausalChain>
    ): List<VisualizationRecommendation> {
        val recs = mutableListOf<VisualizationRecommendation>()
        recs += VisualizationRecommendation(
            type = VisualizationMode.PAGE_SPACE_3D.wireValue,
            reason = "Interactive 3D Page Space with clickable concepts, prev/next context & background info."
        )
        if (entities.size >= 2) {
            recs += VisualizationRecommendation(
                type = VisualizationMode.INVESTIGATION_BOARD.wireValue,
                reason = "${entities.size} interconnected entities identified for evidence board mapping."
            )
            recs += VisualizationRecommendation(
                type = VisualizationMode.KNOWLEDGE_GRAPH.wireValue,
                reason = "Concept and actor network suitable for interactive graph exploration."
            )
        }
        if (events.isNotEmpty()) {
            recs += VisualizationRecommendation(
                type = VisualizationMode.TIMELINE.wireValue,
                reason = "${events.size} chronological event(s) extracted from the passage."
            )
        }
        if (locations.isNotEmpty()) {
            recs += VisualizationRecommendation(
                type = VisualizationMode.GEOGRAPHIC_ATLAS.wireValue,
                reason = "${locations.size} geographic reference(s) identified."
            )
        }
        if (comparisons.isNotEmpty()) {
            recs += VisualizationRecommendation(
                type = VisualizationMode.COMPARISON_BOARD.wireValue,
                reason = "${comparisons.size} structured comparison(s) or contrasting perspectives found."
            )
        }
        if (causalChains.isNotEmpty()) {
            recs += VisualizationRecommendation(
                type = VisualizationMode.CAUSE_EFFECT.wireValue,
                reason = "${causalChains.size} cause-and-effect chain(s) detected."
            )
        }
        return recs
    }
}
