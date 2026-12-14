package com.example.ai_provider

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

const val CURRENT_SCHEMA_VERSION = "1.0"

enum class EpistemicStatus(val wireValue: String, val label: String) {
    EXPLICIT_FACT("explicit_fact", "Explicit Fact"),
    AI_INTERPRETATION("ai_interpretation", "AI Interpretation"),
    UNCERTAIN("uncertain", "Uncertain / Missing");

    companion object {
        fun fromWire(value: String?): EpistemicStatus = when (value?.lowercase()?.trim()) {
            "explicit_fact", "explicit", "fact", "source" -> EXPLICIT_FACT
            "ai_interpretation", "interpretation", "inferred", "inference", "context", "background" -> AI_INTERPRETATION
            "uncertain", "missing", "unverified" -> UNCERTAIN
            else -> EXPLICIT_FACT
        }
    }
}

enum class VisualizationMode(val wireValue: String, val title: String, val shortLabel: String) {
    PAGE_SPACE_3D("page_space_3d", "3D Page Space", "3D Page"),
    INVESTIGATION_BOARD("investigation_board", "Investigation Board", "Board"),
    TIMELINE("timeline", "Historical Timeline", "Timeline"),
    GEOGRAPHIC_ATLAS("geographic_atlas", "Geographic Atlas", "Atlas"),
    KNOWLEDGE_GRAPH("knowledge_graph", "Knowledge Graph", "Graph"),
    COMPARISON_BOARD("comparison_board", "Comparison Board", "Compare"),
    CAUSE_EFFECT("cause_effect", "Cause & Effect", "Causal");

    companion object {
        fun fromWire(value: String?): VisualizationMode? = when (value?.lowercase()?.trim()) {
            "page_space_3d", "3d_page_space", "3d_space", "page_3d" -> PAGE_SPACE_3D
            "investigation_board", "board", "investigation" -> INVESTIGATION_BOARD
            "timeline", "chronology" -> TIMELINE
            "geographic_atlas", "atlas", "map", "geography" -> GEOGRAPHIC_ATLAS
            "knowledge_graph", "graph", "network" -> KNOWLEDGE_GRAPH
            "comparison_board", "comparison", "compare" -> COMPARISON_BOARD
            "cause_effect", "cause_and_effect", "causal" -> CAUSE_EFFECT
            else -> null
        }
    }
}

@JsonClass(generateAdapter = true)
data class StructuredAnalysisPayload(
    @Json(name = "schema_version") val schemaVersion: String = CURRENT_SCHEMA_VERSION,
    @Json(name = "page_number") val pageNumber: Int = 1,
    @Json(name = "analyzed_pages") val analyzedPages: List<Int> = emptyList(),
    @Json(name = "summary") val summary: String = "",
    @Json(name = "page_context_summary") val pageContextSummary: String = "",
    @Json(name = "entities") val entities: List<ExtractedEntity> = emptyList(),
    @Json(name = "events") val events: List<ExtractedEvent> = emptyList(),
    @Json(name = "relationships") val relationships: List<ExtractedRelationship> = emptyList(),
    @Json(name = "locations") val locations: List<ExtractedLocation> = emptyList(),
    @Json(name = "comparisons") val comparisons: List<ExtractedComparison> = emptyList(),
    @Json(name = "causal_chains") val causalChains: List<ExtractedCausalChain> = emptyList(),
    @Json(name = "quotations") val quotations: List<ExtractedQuotation> = emptyList(),
    @Json(name = "visualization_recommendations") val visualizationRecommendations: List<VisualizationRecommendation> = emptyList(),
    @Json(name = "uncertainties") val uncertainties: List<UncertaintyNote> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExtractedEntity(
    @Json(name = "id") val id: String = "",
    @Json(name = "name") val name: String = "",
    @Json(name = "type") val type: String = "concept",
    @Json(name = "description") val description: String = "",
    @Json(name = "background_info") val backgroundInfo: String = "",
    @Json(name = "context_bridge") val contextBridge: String = "",
    @Json(name = "epistemic_status") val epistemicStatus: String = "explicit_fact",
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExtractedEvent(
    @Json(name = "id") val id: String = "",
    @Json(name = "name") val name: String = "",
    @Json(name = "start_date") val startDate: String? = null,
    @Json(name = "end_date") val endDate: String? = null,
    @Json(name = "is_date_uncertain") val isDateUncertain: Boolean = false,
    @Json(name = "period") val period: String? = null,
    @Json(name = "track") val track: String = "Primary",
    @Json(name = "location") val location: String? = null,
    @Json(name = "description") val description: String = "",
    @Json(name = "background_info") val backgroundInfo: String = "",
    @Json(name = "epistemic_status") val epistemicStatus: String = "explicit_fact",
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExtractedRelationship(
    @Json(name = "source_id") val sourceId: String = "",
    @Json(name = "target_id") val targetId: String = "",
    @Json(name = "relationship") val relationship: String = "",
    @Json(name = "evidence") val evidence: String = "",
    @Json(name = "epistemic_status") val epistemicStatus: String = "explicit_fact",
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExtractedLocation(
    @Json(name = "id") val id: String = "",
    @Json(name = "name") val name: String = "",
    @Json(name = "region_type") val regionType: String = "place",
    @Json(name = "description") val description: String = "",
    @Json(name = "background_info") val backgroundInfo: String = "",
    @Json(name = "latitude") val latitude: Double? = null,
    @Json(name = "longitude") val longitude: Double? = null,
    @Json(name = "route_to") val routeTo: String? = null,
    @Json(name = "route_type") val routeType: String? = null,
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExtractedComparison(
    @Json(name = "id") val id: String = "",
    @Json(name = "title") val title: String = "",
    @Json(name = "category") val category: String = "general",
    @Json(name = "subject_a") val subjectA: String = "",
    @Json(name = "subject_b") val subjectB: String = "",
    @Json(name = "similarities") val similarities: List<String> = emptyList(),
    @Json(name = "differences") val differences: List<String> = emptyList(),
    @Json(name = "conflicts") val conflicts: List<String> = emptyList(),
    @Json(name = "epistemic_status") val epistemicStatus: String = "explicit_fact",
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExtractedCausalChain(
    @Json(name = "id") val id: String = "",
    @Json(name = "cause") val cause: String = "",
    @Json(name = "intermediate") val intermediate: String? = null,
    @Json(name = "consequence") val consequence: String = "",
    @Json(name = "relationship_kind") val relationshipKind: String = "direct",
    @Json(name = "evidence") val evidence: String = "",
    @Json(name = "epistemic_status") val epistemicStatus: String = "explicit_fact",
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExtractedQuotation(
    @Json(name = "quote") val quote: String = "",
    @Json(name = "speaker") val speaker: String? = null,
    @Json(name = "context") val context: String = "",
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class VisualizationRecommendation(
    @Json(name = "type") val type: String = "",
    @Json(name = "reason") val reason: String = ""
)

@JsonClass(generateAdapter = true)
data class UncertaintyNote(
    @Json(name = "topic") val topic: String = "",
    @Json(name = "detail") val detail: String = "",
    @Json(name = "source_pages") val sourcePages: List<Int> = emptyList()
)

@JsonClass(generateAdapter = true)
data class AskBookResponse(
    @Json(name = "answer") val answer: String = "",
    @Json(name = "cited_pages") val citedPages: List<Int> = emptyList(),
    @Json(name = "epistemic_note") val epistemicNote: String = ""
)
