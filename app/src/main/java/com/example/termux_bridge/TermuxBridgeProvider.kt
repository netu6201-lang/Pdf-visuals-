package com.example.termux_bridge

import com.example.ai_provider.AiModelInfo
import com.example.ai_provider.AiProvider
import com.example.ai_provider.AnalysisRequest
import com.example.ai_provider.AskBookRequest
import com.example.ai_provider.AskBookResponse
import com.example.ai_provider.BridgeHealthStatus
import com.example.ai_provider.CURRENT_SCHEMA_VERSION
import com.example.ai_provider.QueuedJobSubmission
import com.example.ai_provider.ReadyQueueJob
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
 * Local HTTP bridge adapter for C-3PO Archive Queue (and optional local REST / OpenAI endpoints).
 * Uses a shared singleton OkHttpClient pool to prevent thread/socket leaks across requests.
 */
class TermuxBridgeProvider(
    private val settings: BridgeSettings
) : AiProvider {

    override val providerName: String
        get() = when (settings.protocol) {
            BridgeProtocol.C3PO_QUEUE -> "C-3PO MCP Queue Bridge"
            BridgeProtocol.OPENCODE_CUSTOM -> "Custom Local REST Bridge"
            BridgeProtocol.OPENAI_COMPATIBLE -> "Local OpenAI-Compatible Bridge"
        }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildClient(): OkHttpClient {
        val timeout = settings.timeoutSeconds.toLong().coerceIn(15L, 300L)
        return sharedClient.newBuilder()
            .connectTimeout(10L, TimeUnit.SECONDS)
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
            BridgeProtocol.C3PO_QUEUE, BridgeProtocol.OPENCODE_CUSTOM -> "${baseUrl()}/health"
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
                    val map = parseJsonMap(body)
                    val version = (map?.get("version") as? String).orEmpty()
                    val pending = (map?.get("pending_count") as? Number)?.toInt() ?: 0
                    val ready = (map?.get("ready_count") as? Number)?.toInt() ?: 0
                    val queueInfo = if (settings.protocol == BridgeProtocol.C3PO_QUEUE) {
                        " · Queue: $pending pending, $ready ready"
                    } else ""
                    BridgeHealthStatus(
                        reachable = true,
                        latencyMs = latency,
                        bridgeVersion = version.ifBlank { "HTTP ${response.code}" },
                        protocolLabel = settings.protocol.label,
                        message = "Connected to ${baseUrl()} (${latency}ms)$queueInfo",
                        pendingCount = pending,
                        readyCount = ready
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
            BridgeProtocol.C3PO_QUEUE, BridgeProtocol.OPENCODE_CUSTOM -> "${baseUrl()}/models"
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

    // --- Pure C-3PO MCP Queue Operations ---

    suspend fun submitAnalyzeQueueJob(request: AnalysisRequest): Result<QueuedJobSubmission> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = mapOf(
                    "book_id" to request.bookId,
                    "book_title" to request.bookTitle,
                    "book_author" to request.bookAuthor,
                    "page_number" to request.pageNumber,
                    "analyzed_pages" to request.analyzedPages,
                    "selection_label" to request.selectionLabel,
                    "prev_page_number" to request.prevPageNumber,
                    "prev_page_text" to request.prevPageText,
                    "content" to request.selectedText,
                    "next_page_number" to request.nextPageNumber,
                    "next_page_text" to request.nextPageText,
                    "page_image_base64" to request.pageImageBase64
                )
                val jsonBody = mapAdapter.toJson(payload)
                val req = Request.Builder()
                    .url("${baseUrl()}/analyze")
                    .post(jsonBody.toRequestBody(jsonMediaType))
                    .withAuthHeader()
                    .build()

                buildClient().newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        error(formatHttpFailure(response.code))
                    }
                    val body = response.body?.string().orEmpty()
                    val map = parseJsonMap(body) ?: error("Invalid bridge queue response")
                    QueuedJobSubmission(
                        jobId = (map["job_id"] as? String).orEmpty().ifBlank { "queued" },
                        type = (map["type"] as? String) ?: "analyze",
                        pageNumber = (map["page_number"] as? Number)?.toInt() ?: request.pageNumber,
                        hasImage = map["has_image"] as? Boolean ?: false,
                        hasPrevContext = map["has_prev_context"] as? Boolean ?: false,
                        hasNextContext = map["has_next_context"] as? Boolean ?: false,
                        message = (map["message"] as? String).orEmpty()
                            .ifBlank { "Page ${request.pageNumber} queued for C-3PO." }
                    )
                }
            }.recoverCatching { throw IOException(formatNetworkException(it), it) }
        }

    suspend fun submitAskQueueJob(request: AskBookRequest): Result<QueuedJobSubmission> =
        withContext(Dispatchers.IO) {
            runCatching {
                val contextBlock = buildString {
                    request.pageContexts.toSortedMap().forEach { (page, text) ->
                        appendLine("--- PAGE $page ---")
                        appendLine(text.take(3200))
                    }
                }
                val payload = mapOf(
                    "book_id" to request.bookId,
                    "book_title" to request.bookTitle,
                    "book_author" to request.bookAuthor,
                    "page_number" to request.pageNumber,
                    "pages" to request.pageContexts.keys.sorted(),
                    "question" to request.question,
                    "content" to contextBlock
                )
                val jsonBody = mapAdapter.toJson(payload)
                val req = Request.Builder()
                    .url("${baseUrl()}/ask")
                    .post(jsonBody.toRequestBody(jsonMediaType))
                    .withAuthHeader()
                    .build()

                buildClient().newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        error(formatHttpFailure(response.code))
                    }
                    val body = response.body?.string().orEmpty()
                    val map = parseJsonMap(body) ?: error("Invalid bridge queue response")
                    QueuedJobSubmission(
                        jobId = (map["job_id"] as? String).orEmpty().ifBlank { "queued" },
                        type = "ask",
                        pageNumber = request.pageNumber,
                        hasImage = false,
                        hasPrevContext = false,
                        hasNextContext = false,
                        message = (map["message"] as? String).orEmpty()
                            .ifBlank { "Question queued for C-3PO." }
                    )
                }
            }.recoverCatching { throw IOException(formatNetworkException(it), it) }
        }

    @Suppress("UNCHECKED_CAST")
    suspend fun fetchReadyJobs(): Result<List<ReadyQueueJob>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${baseUrl()}/queue/ready")
                .get()
                .withAuthHeader()
                .build()

            buildClient().newCall(req).execute().use { response ->
                if (!response.isSuccessful) {
                    error(formatHttpFailure(response.code))
                }
                val body = response.body?.string().orEmpty()
                val root = parseJsonMap(body) ?: return@runCatching emptyList()
                val rawJobs = root["jobs"] as? List<*> ?: return@runCatching emptyList()
                rawJobs.mapNotNull { item ->
                    val m = item as? Map<*, *> ?: return@mapNotNull null
                    val id = (m["id"] as? String).orEmpty()
                    if (id.isBlank()) return@mapNotNull null
                    val resultObj = m["result"]
                    val resultRaw = when (resultObj) {
                        is String -> resultObj
                        is Map<*, *> -> mapAdapter.toJson(resultObj as Map<String, Any?>)
                        else -> ""
                    }
                    if (resultRaw.isBlank()) return@mapNotNull null
                    val pagesRaw = (m["analyzed_pages"] as? List<*>)
                        ?.mapNotNull { (it as? Number)?.toInt() }
                        .orEmpty()
                    ReadyQueueJob(
                        id = id,
                        type = (m["type"] as? String) ?: "analyze",
                        bookId = (m["book_id"] as? Number)?.toLong(),
                        bookTitle = (m["book_title"] as? String).orEmpty(),
                        pageNumber = (m["page_number"] as? Number)?.toInt() ?: 1,
                        analyzedPages = pagesRaw,
                        selectionLabel = (m["selection_label"] as? String).orEmpty(),
                        question = (m["question"] as? String).orEmpty(),
                        resultRawJson = resultRaw
                    )
                }
            }
        }
    }

    suspend fun markJobConsumed(jobId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${baseUrl()}/queue/$jobId/consume")
                .post("{}".toRequestBody(jsonMediaType))
                .withAuthHeader()
                .build()
            buildClient().newCall(req).execute().use { Unit }
        }
    }

    // --- Synchronous Fallback Protocols (REST / OpenAI-Compatible) ---

    override suspend fun analyzeSelection(
        request: AnalysisRequest,
        onStreamChunk: (String) -> Unit
    ): Result<ValidatedAnalysisResult> = withContext(Dispatchers.IO) {
        if (request.modelId.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("No AI model selected. Configure C-3PO Bridge Settings first.")
            )
        }
        val systemPrompt = buildAnalysisSystemPrompt()
        val userPrompt = buildAnalysisUserPrompt(request)

        val rawResult = when (settings.protocol) {
            BridgeProtocol.C3PO_QUEUE, BridgeProtocol.OPENCODE_CUSTOM -> executeOpenCodeRequest(
                endpointPath = "/analyze",
                payload = mapOf(
                    "model" to request.modelId,
                    "schema_version" to CURRENT_SCHEMA_VERSION,
                    "stream" to settings.enableStreaming,
                    "book_id" to request.bookId,
                    "book_title" to request.bookTitle,
                    "book_author" to request.bookAuthor,
                    "page_number" to request.pageNumber,
                    "analyzed_pages" to request.analyzedPages,
                    "prev_page_number" to request.prevPageNumber,
                    "prev_page_text" to request.prevPageText,
                    "next_page_number" to request.nextPageNumber,
                    "next_page_text" to request.nextPageText,
                    "page_image_base64" to request.pageImageBase64,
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
                IllegalStateException("No AI model selected. Configure C-3PO Bridge Settings first.")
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
            BridgeProtocol.C3PO_QUEUE, BridgeProtocol.OPENCODE_CUSTOM -> executeOpenCodeRequest(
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
        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10L, TimeUnit.SECONDS)
                .readTimeout(120L, TimeUnit.SECONDS)
                .writeTimeout(30L, TimeUnit.SECONDS)
                .build()
        }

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
            408, 504 -> "Bridge timed out waiting for response (HTTP $code)."
            in 500..599 -> "C-3PO bridge server error (HTTP $code). Check Termux bridge logs."
            else -> "Bridge returned unexpected status HTTP $code."
        }

        fun formatNetworkException(e: Throwable): String = when (e) {
            is ConnectException -> "Cannot reach C-3PO bridge on 127.0.0.1:8787. Start it in Termux (bash ~/pdfv-bridge/ctl.sh start)."
            is SocketTimeoutException -> "Request timed out. Increase timeout in Bridge Settings."
            else -> e.message ?: "Bridge connection failed."
        }

        fun buildAnalysisSystemPrompt(): String = """
            You are Visual Archive's structured knowledge extraction engine.
            Analyze the provided primary PDF page using previous/next page context for deeper comprehension.
            Include rich `background_info` and `context_bridge` fields for each key concept so the reader understands the page deeply in 3D Page Space.
            Return ONLY valid JSON conforming to schema_version "$CURRENT_SCHEMA_VERSION".
        """.trimIndent()

        fun buildAnalysisUserPrompt(request: AnalysisRequest): String = buildString {
            appendLine("Book: ${request.bookTitle} by ${request.bookAuthor}")
            appendLine("Primary Page: ${request.pageNumber}")
            if (request.prevPageText.isNotBlank()) {
                appendLine("=== PREVIOUS PAGE (${request.prevPageNumber ?: request.pageNumber - 1}) CONTEXT ===")
                appendLine(request.prevPageText.take(2400))
            }
            appendLine("=== PRIMARY PAGE (${request.pageNumber}) ===")
            appendLine(request.selectedText.take(8000))
            if (request.nextPageText.isNotBlank()) {
                appendLine("=== NEXT PAGE (${request.nextPageNumber ?: request.pageNumber + 1}) CONTEXT ===")
                appendLine(request.nextPageText.take(2400))
            }
        }
    }
}
