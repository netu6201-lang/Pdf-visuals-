package com.example.termux_bridge

import com.example.ai_provider.AiModelInfo
import com.example.ai_provider.AiProvider
import com.example.ai_provider.AnalysisRequest
import com.example.ai_provider.AskBookRequest
import com.example.ai_provider.AskBookResponse
import com.example.ai_provider.BridgeHealthStatus
import com.example.ai_provider.CURRENT_SCHEMA_VERSION
import com.example.ai_provider.SchemaValidator
import com.example.ai_provider.ValidatedAnalysisResult
import com.example.settings.BridgeProtocol
import com.example.settings.BridgeSettings
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/**
 * Configurable local HTTP bridge adapter for OpenCode running in Termux.
 * Supports both the dedicated OpenCode Bridge REST contract and OpenAI-compatible local APIs.
 * Uses pure-JVM Moshi serialization (zero org.json dependency) and never logs auth credentials.
 */
class TermuxBridgeProvider(
    private val settings: BridgeSettings
) : AiProvider {

    override val providerName: String
        get() = when (settings.protocol) {
            BridgeProtocol.OPENCODE_CUSTOM -> "Termux OpenCode Bridge"
            BridgeProtocol.OPENAI_COMPATIBLE -> "Local OpenAI-Compatible Bridge"
        }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(): OkHttpClient {
        val timeout = settings.timeoutSeconds.toLong().coerceIn(15L, 300L)
        return OkHttpClient.Builder()
            .connectTimeout(15L, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .writeTimeout(30L, TimeUnit.SECONDS)
            .build()
    }

    private fun Request.Builder.withAuthHeader(): Request.Builder {
        val token = settings.authToken.trim()
        if (token.isNotEmpty()) {
            header("Authorization", "Bearer $token")
        }
        return this
    }

    private fun baseUrl(): String = settings.endpointUrl.trim().trimEnd('/')

    override suspend fun testConnection(): BridgeHealthStatus = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val url = when (settings.protocol) {
            BridgeProtocol.OPENCODE_CUSTOM -> "${baseUrl()}/health"
            BridgeProtocol.OPENAI_COMPATIBLE -> "${baseUrl()}/v1/models"
        }
        try {
            val request = Request.Builder()
                .url(url)
                .get()
                .withAuthHeader()
                .build()
            buildClient().newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - start
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val version = (parseJsonMap(body)?.get("version") as? String).orEmpty()
                    BridgeHealthStatus(
                        reachable = true,
                        latencyMs = latency,
                        bridgeVersion = version.ifBlank { "HTTP ${response.code}" },
                        protocolLabel = settings.protocol.label,
                        message = "Connected to ${baseUrl()} (${latency}ms)"
                    )
                } else {
                    BridgeHealthStatus(
                        reachable = false,
                        latencyMs = latency,
                        protocolLabel = settings.protocol.label,
                        message = formatHttpFailure(response.code)
                    )
                }
            }
        } catch (e: Exception) {
            BridgeHealthStatus(
                reachable = false,
                latencyMs = System.currentTimeMillis() - start,
                protocolLabel = settings.protocol.label,
                message = formatNetworkException(e)
            )
        }
    }

    override suspend fun fetchAvailableModels(): Result<List<AiModelInfo>> = withContext(Dispatchers.IO) {
        val url = when (settings.protocol) {
            BridgeProtocol.OPENCODE_CUSTOM -> "${baseUrl()}/models"
            BridgeProtocol.OPENAI_COMPATIBLE -> "${baseUrl()}/v1/models"
        }
        runCatching {
            val request = Request.Builder()
                .url(url)
                .get()
                .withAuthHeader()
                .build()

            buildClient().newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error(formatHttpFailure(response.code))
                }
                val body = response.body?.string().orEmpty()
                parseModelsResponse(body)
            }
        }
    }

    override suspend fun analyzeSelection(
        request: AnalysisRequest,
        onStreamChunk: (String) -> Unit
    ): Result<ValidatedAnalysisResult> = withContext(Dispatchers.IO) {
        if (request.modelId.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("No AI model selected. Fetch available models in Bridge Settings first.")
            )
        }
        val systemPrompt = buildAnalysisSystemPrompt()
        val userPrompt = buildAnalysisUserPrompt(request)

        val rawResult = when (settings.protocol) {
            BridgeProtocol.OPENCODE_CUSTOM -> executeOpenCodeRequest(
                endpointPath = "/analyze",
                payload = mapOf(
                    "model" to request.modelId,
                    "schema_version" to CURRENT_SCHEMA_VERSION,
                    "stream" to settings.enableStreaming,
                    "book_title" to request.bookTitle,
                    "book_author" to request.bookAuthor,
                    "page_number" to request.pageNumber,
                    "analyzed_pages" to request.analyzedPages,
                    "system_prompt" to systemPrompt,
                    "content" to request.selectedText
                ),
                onStreamChunk = onStreamChunk
            )
            BridgeProtocol.OPENAI_COMPATIBLE -> executeOpenAiChatRequest(
                modelId = request.modelId,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                stream = settings.enableStreaming,
                onStreamChunk = onStreamChunk
            )
        }

        rawResult.fold(
            onSuccess = { rawText ->
                SchemaValidator.validateAnalysisJson(
                    rawText = rawText,
                    expectedPageNumber = request.pageNumber,
                    analyzedPages = request.analyzedPages
                )
            },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun askBook(
        request: AskBookRequest,
        onStreamChunk: (String) -> Unit
    ): Result<AskBookResponse> = withContext(Dispatchers.IO) {
        if (request.modelId.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("No AI model selected. Fetch available models in Bridge Settings first.")
            )
        }
        val allowedPages = request.pageContexts.keys.sorted()
        val systemPrompt = """
            You are an academic research investigator answering questions strictly from the provided PDF book excerpts.
            Never invent facts, dates, or page numbers. Cite exact page numbers from the provided excerpts.
            Return ONLY valid JSON:
            {"answer": "clear explanation citing [p. N]", "cited_pages": [1], "epistemic_note": "distinguish source fact vs interpretation"}
        """.trimIndent()

        val contextBlock = buildString {
            appendLine("Book: ${request.bookTitle} by ${request.bookAuthor}")
            appendLine("Question: ${request.question}")
            appendLine()
            appendLine("Source Excerpts:")
            request.pageContexts.toSortedMap().forEach { (page, text) ->
                appendLine("--- PAGE $page ---")
                appendLine(text.take(3200))
            }
        }

        val rawResult = when (settings.protocol) {
            BridgeProtocol.OPENCODE_CUSTOM -> executeOpenCodeRequest(
                endpointPath = "/ask",
                payload = mapOf(
                    "model" to request.modelId,
                    "stream" to settings.enableStreaming,
                    "book_title" to request.bookTitle,
                    "question" to request.question,
                    "system_prompt" to systemPrompt,
                    "content" to contextBlock,
                    "pages" to allowedPages
                ),
                onStreamChunk = onStreamChunk
            )
            BridgeProtocol.OPENAI_COMPATIBLE -> executeOpenAiChatRequest(
                modelId = request.modelId,
                systemPrompt = systemPrompt,
                userPrompt = contextBlock,
                stream = settings.enableStreaming,
                onStreamChunk = onStreamChunk
            )
        }

        rawResult.map { rawText ->
            SchemaValidator.parseAskBookResponse(rawText, allowedPages)
        }
    }

    private fun executeOpenCodeRequest(
        endpointPath: String,
        payload: Map<String, Any?>,
        onStreamChunk: (String) -> Unit
    ): Result<String> = runCatching {
        val jsonBody = mapAdapter.toJson(payload)
        val req = Request.Builder()
            .url("${baseUrl()}$endpointPath")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .withAuthHeader()
            .build()

        buildClient().newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                error(formatHttpFailure(response.code))
            }
            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.contains("text/event-stream", ignoreCase = true)) {
                readSseStream(response.body?.byteStream(), onStreamChunk)
            } else {
                val rawBody = response.body?.string().orEmpty()
                unwrapOpenCodeBody(rawBody)
            }
        }
    }.recoverCatching { throw IOException(formatNetworkException(it), it) }

    private fun executeOpenAiChatRequest(
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        stream: Boolean,
        onStreamChunk: (String) -> Unit
    ): Result<String> = runCatching {
        val payload = mapOf(
            "model" to modelId,
            "stream" to stream,
            "temperature" to 0.2,
            "response_format" to mapOf("type" to "json_object"),
            "messages" to listOf(
                mapOf("role" to "system", "content" to systemPrompt),
                mapOf("role" to "user", "content" to userPrompt)
            )
        )
        val jsonBody = mapAdapter.toJson(payload)

        val req = Request.Builder()
            .url("${baseUrl()}/v1/chat/completions")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .withAuthHeader()
            .build()

        buildClient().newCall(req).execute().use { response ->
            if (!response.isSuccessful) {
                error(formatHttpFailure(response.code))
            }
            val contentType = response.header("Content-Type").orEmpty()
            if (stream && contentType.contains("text/event-stream", ignoreCase = true)) {
                readSseStream(response.body?.byteStream(), onStreamChunk)
            } else {
                val rawBody = response.body?.string().orEmpty()
                extractOpenAiMessageContent(rawBody)
            }
        }
    }.recoverCatching { throw IOException(formatNetworkException(it), it) }

    companion object ProtocolParsers {
        private val moshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        private val mapType = Types.newParameterizedType(
            Map::class.java,
            String::class.java,
            Any::class.java
        )
        private val listType = Types.newParameterizedType(List::class.java, Any::class.java)
        private val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)
        private val listAdapter = moshi.adapter<List<Any?>>(listType)

        fun parseJsonMap(json: String): Map<String, Any?>? =
            runCatching { mapAdapter.fromJson(json) }.getOrNull()

        fun parseModelsResponse(body: String): List<AiModelInfo> {
            val root = parseJsonMap(body)
            val rawList: List<*>? = when {
                root?.get("models") is List<*> -> root["models"] as List<*>
                root?.get("data") is List<*> -> root["data"] as List<*>
                else -> runCatching { listAdapter.fromJson(body) }.getOrNull()
            }
            if (rawList == null) return emptyList()

            val result = mutableListOf<AiModelInfo>()
            for (item in rawList) {
                when (item) {
                    is String -> if (item.isNotBlank()) {
                        result += AiModelInfo(id = item, displayName = item)
                    }
                    is Map<*, *> -> {
                        val id = (item["id"] as? String).orEmpty()
                            .ifBlank { (item["name"] as? String).orEmpty() }
                        if (id.isNotBlank()) {
                            val display = (item["display_name"] as? String).orEmpty().ifBlank { id }
                            val prov = (item["owned_by"] as? String).orEmpty()
                                .ifBlank { (item["provider"] as? String).orEmpty() }
                            result += AiModelInfo(id = id, displayName = display, provider = prov)
                        }
                    }
                }
            }
            return result
        }

        @Suppress("UNCHECKED_CAST")
        fun unwrapOpenCodeBody(rawBody: String): String {
            val obj = parseJsonMap(rawBody) ?: return rawBody
            val resultObj = obj["result"]
            if (resultObj is Map<*, *>) {
                return mapAdapter.toJson(resultObj as Map<String, Any?>)
            }
            (obj["output"] as? String)?.takeIf { it.isNotBlank() }?.let { return it }
            (obj["content"] as? String)?.takeIf { it.isNotBlank() }?.let { return it }
            return rawBody
        }

        fun extractOpenAiMessageContent(rawBody: String): String {
            val obj = parseJsonMap(rawBody) ?: return rawBody
            val choices = obj["choices"] as? List<*> ?: return rawBody
            val first = choices.firstOrNull() as? Map<*, *> ?: return rawBody
            val message = first["message"] as? Map<*, *> ?: return rawBody
            return (message["content"] as? String)?.takeIf { it.isNotBlank() } ?: rawBody
        }

        fun parseSseLineError(line: String): String? {
            if (!line.startsWith("data:")) return null
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") return null
            val obj = parseJsonMap(payload) ?: return null
            return (obj["error"] as? String)?.takeIf { it.isNotBlank() }
        }

        fun parseSseLineDelta(line: String): String? {
            if (!line.startsWith("data:")) return null
            val payload = line.removePrefix("data:").trim()
            if (payload.isEmpty() || payload == "[DONE]") return null
            val obj = parseJsonMap(payload) ?: return payload
            val choices = obj["choices"] as? List<*>
            if (!choices.isNullOrEmpty()) {
                val delta = (choices.firstOrNull() as? Map<*, *>)?.get("delta") as? Map<*, *>
                val token = (delta?.get("content") as? String).orEmpty()
                if (token.isNotEmpty()) return token
            }
            val chunk = (obj["delta"] as? String).orEmpty()
                .ifBlank { (obj["chunk"] as? String).orEmpty() }
            return chunk.ifEmpty { null }
        }

        private fun readSseStream(
            inputStream: java.io.InputStream?,
            onStreamChunk: (String) -> Unit
        ): String {
            if (inputStream == null) return ""
            val accumulated = StringBuilder()
            BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                var line: String? = reader.readLine()
                while (line != null) {
                    parseSseLineError(line)?.let { streamErr ->
                        throw IOException("Bridge stream error: $streamErr")
                    }
                    val delta = parseSseLineDelta(line)
                    if (delta != null) {
                        accumulated.append(delta)
                        onStreamChunk(delta)
                    }
                    line = reader.readLine()
                }
            }
            return accumulated.toString()
        }

        fun formatHttpFailure(code: Int): String = when (code) {
            401, 403 -> "Bridge authentication rejected (HTTP $code). Verify your bearer token."
            404 -> "Bridge endpoint not found (HTTP 404). Check protocol mode and URL."
            408, 504 -> "Bridge timed out waiting for the local model (HTTP $code)."
            in 500..599 -> "Termux bridge server error (HTTP $code). Check Termux logs."
            else -> "Bridge returned unexpected status HTTP $code."
        }

        fun formatNetworkException(e: Throwable): String = when (e) {
            is ConnectException -> "Cannot reach Termux bridge. Ensure your OpenCode HTTP bridge is running in Termux."
            is SocketTimeoutException -> "Request timed out. Increase timeout in Bridge Settings for larger local models."
            else -> e.message ?: "Bridge connection failed."
        }

        fun buildAnalysisSystemPrompt(): String = """
            You are Visual Archive's structured knowledge extraction engine.
            Analyze ONLY the provided PDF source text. Never invent facts, citations, dates, or geographic coordinates.
            Clearly tag epistemic_status as "explicit_fact", "ai_interpretation", or "uncertain".
            Include latitude/longitude ONLY if the location is unambiguously known and verified; otherwise leave them null.
            Return ONLY valid JSON conforming to schema_version "$CURRENT_SCHEMA_VERSION":
            {
              "schema_version": "$CURRENT_SCHEMA_VERSION",
              "page_number": 1,
              "analyzed_pages": [1],
              "summary": "concise scholarly summary",
              "entities": [{"id":"ent_1","name":"","type":"person|organization|civilization|historical_event|concept|theory","description":"","epistemic_status":"explicit_fact","source_pages":[1]}],
              "events": [{"id":"ev_1","name":"","start_date":"YYYY or null","end_date":null,"is_date_uncertain":false,"period":"","track":"Primary","location":"","description":"","epistemic_status":"explicit_fact","source_pages":[1]}],
              "relationships": [{"source_id":"ent_1","target_id":"ent_2","relationship":"","evidence":"","epistemic_status":"explicit_fact","source_pages":[1]}],
              "locations": [{"id":"loc_1","name":"","region_type":"city|territory|route","description":"","latitude":null,"longitude":null,"route_to":null,"route_type":null,"source_pages":[1]}],
              "comparisons": [{"id":"cmp_1","title":"","category":"ideology|person|theory|civilization","subject_a":"","subject_b":"","similarities":[],"differences":[],"conflicts":[],"epistemic_status":"explicit_fact","source_pages":[1]}],
              "causal_chains": [{"id":"cc_1","cause":"","intermediate":null,"consequence":"","relationship_kind":"direct|indirect","evidence":"","epistemic_status":"explicit_fact","source_pages":[1]}],
              "quotations": [{"quote":"","speaker":null,"context":"","source_pages":[1]}],
              "visualization_recommendations": [{"type":"investigation_board|timeline|geographic_atlas|knowledge_graph|comparison_board|cause_effect","reason":""}],
              "uncertainties": [{"topic":"","detail":"","source_pages":[1]}]
            }
        """.trimIndent()

        fun buildAnalysisUserPrompt(request: AnalysisRequest): String = buildString {
            appendLine("Book Title: ${request.bookTitle}")
            appendLine("Author: ${request.bookAuthor}")
            appendLine("Selection: ${request.selectionLabel}")
            appendLine("Primary Page Number: ${request.pageNumber}")
            appendLine("Analyzed Pages: ${request.analyzedPages.joinToString(", ")}")
            appendLine()
            appendLine("SOURCE TEXT:")
            appendLine(request.selectedText.take(12000))
        }
    }
}
