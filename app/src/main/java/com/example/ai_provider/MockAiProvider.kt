package com.example.ai_provider

import kotlinx.coroutines.delay

/**
 * Deterministic local development/testing AI provider that extracts entities, dates,
 * quotes, causal statements, and concepts strictly from the submitted PDF text without
 * fabricating external facts or coordinates.
 */
class MockAiProvider : AiProvider {
    override val providerName: String = "Mock AI Provider (Local Dev Mode)"

    override suspend fun testConnection(): BridgeHealthStatus {
        delay(120)
        return BridgeHealthStatus(
            reachable = true,
            latencyMs = 12,
            bridgeVersion = "mock-dev-1.0",
            protocolLabel = "Local Deterministic Parser",
            message = "Mock AI Provider active for offline UI & schema testing."
        )
    }

    override suspend fun fetchAvailableModels(): Result<List<AiModelInfo>> {
        delay(80)
        return Result.success(
            listOf(
                AiModelInfo(
                    id = "mock-extractive-v1",
                    displayName = "Mock Extractive Analyzer (Dev)",
                    provider = "local-mock"
                )
            )
        )
    }

    override suspend fun analyzeSelection(
        request: AnalysisRequest,
        onStreamChunk: (String) -> Unit
    ): Result<ValidatedAnalysisResult> {
        onStreamChunk("Scanning ${request.selectionLabel} locally (Mock Dev Mode)...\n")
        delay(180)
        val text = request.selectedText.trim()
        val pages = request.analyzedPages.ifEmpty { listOf(request.pageNumber) }

        val sentences = text.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.length > 20 }

        // Extract proper noun phrases from the actual source passage
        val properNounRegex = Regex("""\b([A-Z][a-z]{2,}(?:\s+(?:of|the|de|la|du|van|von)?\s*[A-Z][a-z]{2,}){0,3})\b""")
        val stopWords = setOf(
            "The", "This", "That", "These", "Those", "There", "Here", "When", "Where", "While",
            "After", "Before", "During", "Because", "However", "Although", "Moreover", "Therefore",
            "Chapter", "Page", "Section", "Figure", "Table"
        )
        val candidateNames = properNounRegex.findAll(text)
            .map { it.groupValues[1].trim() }
            .filter { it !in stopWords && it.length >= 4 }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(8)

        val entities = candidateNames.mapIndexed { idx, name ->
            val contextSentence = sentences.firstOrNull { it.contains(name) }
                ?: "Referenced in ${request.selectionLabel} of ${request.bookTitle}."
            val inferredType = when {
                name.contains("Revolution", ignoreCase = true) ||
                    name.contains("War", ignoreCase = true) ||
                    name.contains("Treaty", ignoreCase = true) -> "historical_event"
                name.contains("Empire", ignoreCase = true) ||
                    name.contains("Assembly", ignoreCase = true) ||
                    name.contains("Republic", ignoreCase = true) ||
                    name.contains("Church", ignoreCase = true) -> "organization"
                name.contains("Paris", ignoreCase = true) ||
                    name.contains("France", ignoreCase = true) ||
                    name.contains("Europe", ignoreCase = true) ||
                    name.contains("London", ignoreCase = true) ||
                    name.contains("Rome", ignoreCase = true) -> "location"
                else -> if (idx % 2 == 0) "person" else "concept"
            }
            ExtractedEntity(
                id = "ent_${idx + 1}",
                name = name,
                type = inferredType,
                description = contextSentence.take(220),
                epistemicStatus = EpistemicStatus.EXPLICIT_FACT.wireValue,
                sourcePages = pages
            )
        }.ifEmpty {
            listOf(
                ExtractedEntity(
                    id = "ent_1",
                    name = request.bookTitle.take(40),
                    type = "concept",
                    description = sentences.firstOrNull()?.take(200)
                        ?: "Selected passage from ${request.selectionLabel}.",
                    epistemicStatus = EpistemicStatus.EXPLICIT_FACT.wireValue,
                    sourcePages = pages
                )
            )
        }

        // Extract dates/years directly from text
        val yearRegex = Regex("""\b(\d{3,4}(?:\s*(?:BCE|CE|BC|AD))?)\b""")
        val events = sentences.mapNotNull { sentence ->
            val match = yearRegex.find(sentence) ?: return@mapNotNull null
            match.groupValues[1] to sentence
        }.take(6).mapIndexed { idx, (date, sentence) ->
            ExtractedEvent(
                id = "ev_${idx + 1}",
                name = sentence.take(64).trimEnd('.', ',', ';') + if (sentence.length > 64) "…" else "",
                startDate = date,
                endDate = null,
                isDateUncertain = sentence.contains("circa", true) || sentence.contains("around", true),
                period = "Source Chronology",
                track = if (idx % 2 == 0) "Primary" else "Context",
                description = sentence.take(240),
                epistemicStatus = EpistemicStatus.EXPLICIT_FACT.wireValue,
                sourcePages = pages
            )
        }

        // Build co-occurrence relationships strictly from shared sentences
        val relationships = mutableListOf<ExtractedRelationship>()
        for (i in entities.indices) {
            for (j in i + 1 until entities.size) {
                val a = entities[i]
                val b = entities[j]
                val shared = sentences.firstOrNull { it.contains(a.name) && it.contains(b.name) }
                if (shared != null) {
                    relationships += ExtractedRelationship(
                        sourceId = a.id,
                        targetId = b.id,
                        relationship = "Co-referenced in passage",
                        evidence = shared.take(180),
                        epistemicStatus = EpistemicStatus.EXPLICIT_FACT.wireValue,
                        sourcePages = pages
                    )
                }
            }
        }
        if (relationships.isEmpty() && entities.size >= 2) {
            relationships += ExtractedRelationship(
                sourceId = entities[0].id,
                targetId = entities[1].id,
                relationship = "Contextual link (same page)",
                evidence = "Both appear within ${request.selectionLabel}.",
                epistemicStatus = EpistemicStatus.AI_INTERPRETATION.wireValue,
                sourcePages = pages
            )
        }

        // Locations without fabricating coordinates
        val locations = entities.filter { it.type == "location" }.mapIndexed { idx, ent ->
            ExtractedLocation(
                id = "loc_${idx + 1}",
                name = ent.name,
                regionType = "place",
                description = ent.description,
                latitude = null,
                longitude = null,
                sourcePages = pages
            )
        }

        // Causal connectors extracted directly from source sentences
        val causalRegex = Regex("""(?i)\b(because|therefore|led to|resulted in|caused|consequently|thus)\b""")
        val causalChains = sentences.filter { causalRegex.containsMatchIn(it) }
            .take(4)
            .mapIndexed { idx, s ->
                val parts = s.split(causalRegex, limit = 2)
                ExtractedCausalChain(
                    id = "cc_${idx + 1}",
                    cause = parts.getOrNull(0)?.trim()?.ifBlank { s.take(90) } ?: s.take(90),
                    intermediate = null,
                    consequence = parts.getOrNull(1)?.trim()?.ifBlank { "Consequence noted on p. ${request.pageNumber}" }
                        ?: "Consequence noted on p. ${request.pageNumber}",
                    relationshipKind = "direct",
                    evidence = s.take(220),
                    epistemicStatus = EpistemicStatus.EXPLICIT_FACT.wireValue,
                    sourcePages = pages
                )
            }

        // Comparisons if two+ distinct entities exist
        val comparisons = if (entities.size >= 2) {
            listOf(
                ExtractedComparison(
                    id = "cmp_1",
                    title = "${entities[0].name} vs. ${entities[1].name}",
                    category = entities[0].type,
                    subjectA = entities[0].name,
                    subjectB = entities[1].name,
                    similarities = listOf("Both appear in ${request.selectionLabel} of ${request.bookTitle}."),
                    differences = listOf(
                        "${entities[0].name}: ${entities[0].description.take(100)}",
                        "${entities[1].name}: ${entities[1].description.take(100)}"
                    ),
                    conflicts = emptyList(),
                    epistemicStatus = EpistemicStatus.AI_INTERPRETATION.wireValue,
                    sourcePages = pages
                )
            )
        } else emptyList()

        // Quoted text directly from page
        val quoteRegex = Regex("""[“"]([^”"]{18,220})[”"]""")
        val quotes = quoteRegex.findAll(text).take(3).map { m ->
            ExtractedQuotation(
                quote = m.groupValues[1].trim(),
                speaker = null,
                context = "Quoted verbatim in ${request.selectionLabel}.",
                sourcePages = pages
            )
        }.toList()

        val uncertainties = mutableListOf(
            UncertaintyNote(
                topic = "Mock Provider Active",
                detail = "Analyzed with local extractive mock parser. Connect your Termux OpenCode bridge for full semantic reasoning and verified coordinates.",
                sourcePages = pages
            )
        )

        val payload = StructuredAnalysisPayload(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            pageNumber = request.pageNumber,
            analyzedPages = pages,
            summary = sentences.take(2).joinToString(" ").ifBlank {
                "Extracted structured preview from ${request.selectionLabel}."
            }.take(340),
            entities = entities,
            events = events,
            relationships = relationships,
            locations = locations,
            comparisons = comparisons,
            causalChains = causalChains,
            quotations = quotes,
            visualizationRecommendations = emptyList(),
            uncertainties = uncertainties
        )

        val rawJson = SchemaValidator.serializePayload(payload)
        return SchemaValidator.validateAnalysisJson(rawJson, request.pageNumber, pages)
    }

    override suspend fun askBook(
        request: AskBookRequest,
        onStreamChunk: (String) -> Unit
    ): Result<AskBookResponse> {
        onStreamChunk("Searching cached pages locally (Mock Dev Mode)...\n")
        delay(150)
        val keywords = request.question.lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 4 }
            .toSet()

        val matches = mutableListOf<Pair<Int, String>>()
        request.pageContexts.toSortedMap().forEach { (page, content) ->
            val sentences = content.split(Regex("(?<=[.!?])\\s+"))
            val best = sentences.maxByOrNull { s ->
                val lower = s.lowercase()
                keywords.count { lower.contains(it) }
            }
            if (!best.isNullOrBlank()) {
                matches += page to best.trim()
            }
        }

        val answer = if (matches.isNotEmpty()) {
            buildString {
                appendLine("Based on the extracted passages in ${request.bookTitle} (Mock Dev Mode):")
                appendLine()
                matches.take(3).forEach { (page, excerpt) ->
                    appendLine("• [p. $page] \"${excerpt.take(220)}\"")
                }
                appendLine()
                append("Connect your Termux OpenCode bridge in Settings for deeper semantic Q&A synthesis.")
            }
        } else {
            "No matching excerpts were found in the currently loaded pages (${request.pageContexts.keys.sorted().joinToString(", ")}). Try extracting or analyzing additional pages first."
        }

        return Result.success(
            AskBookResponse(
                answer = answer,
                citedPages = matches.map { it.first }.distinct().sorted(),
                epistemicNote = "Generated by local extractive Mock AI Provider; citations point to exact cached PDF pages."
            )
        )
    }
}
