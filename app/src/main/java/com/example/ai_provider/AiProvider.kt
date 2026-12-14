package com.example.ai_provider

data class BridgeHealthStatus(
    val reachable: Boolean,
    val latencyMs: Long,
    val bridgeVersion: String = "",
    val protocolLabel: String = "",
    val message: String = "",
    val pendingCount: Int = 0,
    val readyCount: Int = 0
)

data class AiModelInfo(
    val id: String,
    val displayName: String,
    val provider: String = ""
)

data class AnalysisRequest(
    val bookTitle: String,
    val bookAuthor: String,
    val pageNumber: Int,
    val analyzedPages: List<Int>,
    val selectedText: String,
    val modelId: String,
    val selectionLabel: String = "Page $pageNumber",
    val bookId: Long? = null,
    val prevPageNumber: Int? = null,
    val prevPageText: String = "",
    val nextPageNumber: Int? = null,
    val nextPageText: String = "",
    val pageImageBase64: String? = null
)

data class AskBookRequest(
    val bookTitle: String,
    val bookAuthor: String,
    val question: String,
    val pageContexts: Map<Int, String>,
    val modelId: String,
    val bookId: Long? = null,
    val pageNumber: Int = 1
)

data class QueuedJobSubmission(
    val jobId: String,
    val type: String,
    val pageNumber: Int,
    val hasImage: Boolean,
    val hasPrevContext: Boolean,
    val hasNextContext: Boolean,
    val message: String
)

data class ReadyQueueJob(
    val id: String,
    val type: String,
    val bookId: Long?,
    val bookTitle: String,
    val pageNumber: Int,
    val analyzedPages: List<Int>,
    val selectionLabel: String,
    val question: String,
    val resultRawJson: String
)

interface AiProvider {
    val providerName: String

    suspend fun testConnection(): BridgeHealthStatus

    suspend fun fetchAvailableModels(): Result<List<AiModelInfo>>

    suspend fun analyzeSelection(
        request: AnalysisRequest,
        onStreamChunk: (String) -> Unit = {}
    ): Result<ValidatedAnalysisResult>

    suspend fun askBook(
        request: AskBookRequest,
        onStreamChunk: (String) -> Unit = {}
    ): Result<AskBookResponse>
}
