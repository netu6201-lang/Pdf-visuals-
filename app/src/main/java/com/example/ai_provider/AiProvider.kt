package com.example.ai_provider

data class BridgeHealthStatus(
    val reachable: Boolean,
    val latencyMs: Long,
    val bridgeVersion: String = "",
    val protocolLabel: String = "",
    val message: String = ""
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
    val selectionLabel: String = "Page $pageNumber"
)

data class AskBookRequest(
    val bookTitle: String,
    val bookAuthor: String,
    val question: String,
    val pageContexts: Map<Int, String>,
    val modelId: String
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
