package com.example.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai_provider.AiModelInfo
import com.example.ai_provider.AiProvider
import com.example.ai_provider.AnalysisRequest
import com.example.ai_provider.AskBookRequest
import com.example.ai_provider.BridgeHealthStatus
import com.example.ai_provider.MockAiProvider
import com.example.ai_provider.SchemaValidator
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ai_provider.VisualizationMode
import com.example.investigation_board.BoardPngExporter
import com.example.local_database.ArchiveRepository
import com.example.local_database.BookEntity
import com.example.local_database.BookQuestionEntity
import com.example.local_database.BookmarkEntity
import com.example.local_database.KnowledgeEdgeEntity
import com.example.local_database.KnowledgeNodeEntity
import com.example.local_database.PageAnalysisEntity
import com.example.local_database.VisualArchiveDatabase
import com.example.local_database.VisualBoardEntity
import com.example.pdf_processing.ExtractedPageContent
import com.example.pdf_processing.PdfProcessingEngine
import com.example.pdf_reader.PdfRenderSession
import com.example.settings.BridgeProtocol
import com.example.settings.BridgeSettings
import com.example.settings.SettingsRepository
import com.example.termux_bridge.TermuxBridgeProvider
import com.example.visual_engine.BoardFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MainDestination(val route: String, val label: String) {
    LIBRARY("library", "Library"),
    READER("reader", "Reader"),
    EXPLORE("explore", "Explore"),
    SAVED_BOARDS("saved_boards", "Saved Boards")
}

data class C3poQueueUiState(
    val pendingCount: Int = 0,
    val readyCount: Int = 0,
    val isSyncing: Boolean = false,
    val lastSyncedNote: String? = null
)

data class ReaderTransientState(
    val currentPage: Int = 1,
    val totalPages: Int = 0,
    val zoomScale: Float = 1f,
    val isExtractingText: Boolean = false,
    val extractedPage: ExtractedPageContent? = null,
    val selectedParagraphIndices: Set<Int> = emptySet(),
    val isAnalyzing: Boolean = false,
    val streamPreview: String = "",
    val batchProgressLabel: String? = null,
    val latestAnalysis: StructuredAnalysisPayload? = null,
    val latestValidationWarnings: List<String> = emptyList(),
    val isAskingBook: Boolean = false,
    val readerError: String? = null,
    val jumpRequestId: Long = 0L,
    val jumpTargetPage: Int = 1
)

data class BridgeUiState(
    val isTesting: Boolean = false,
    val isFetchingModels: Boolean = false,
    val healthStatus: BridgeHealthStatus? = null,
    val availableModels: List<AiModelInfo> = emptyList(),
    val lastError: String? = null
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class VisualArchiveViewModel(application: Application) : AndroidViewModel(application) {

    private val db = VisualArchiveDatabase.getInstance(application)
    val repository = ArchiveRepository(db)
    val settingsRepository = SettingsRepository(application)
    val pdfEngine = PdfProcessingEngine(application, repository)
    val pdfRenderSession = PdfRenderSession(application)

    val settings: StateFlow<BridgeSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BridgeSettings())

    val books: StateFlow<List<BookEntity>> = repository.observeAllBooks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allBoards: StateFlow<List<VisualBoardEntity>> = repository.observeAllBoards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAnalyses: StateFlow<List<PageAnalysisEntity>> = repository.observeAllAnalyses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentDestination = MutableStateFlow(MainDestination.LIBRARY)
    val currentDestination: StateFlow<MainDestination> = _currentDestination.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _activeBookId = MutableStateFlow<Long?>(null)
    val activeBook: StateFlow<BookEntity?> = _activeBookId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeBook(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeBookBookmarks: StateFlow<List<BookmarkEntity>> = _activeBookId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeBookmarksForBook(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeBookAnalyses: StateFlow<List<PageAnalysisEntity>> = _activeBookId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeAnalysesForBook(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeBookQuestions: StateFlow<List<BookQuestionEntity>> = _activeBookId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeQuestionsForBook(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeBoardId = MutableStateFlow<Long?>(null)
    val activeBoard: StateFlow<VisualBoardEntity?> = _activeBoardId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeBoard(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeBoardNodes: StateFlow<List<KnowledgeNodeEntity>> = _activeBoardId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeNodesForBoard(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeBoardEdges: StateFlow<List<KnowledgeEdgeEntity>> = _activeBoardId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeEdgesForBoard(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeExploreMode = MutableStateFlow(VisualizationMode.PAGE_SPACE_3D)
    val activeExploreMode: StateFlow<VisualizationMode> = _activeExploreMode.asStateFlow()

    private val _activeExplorePayload = MutableStateFlow<StructuredAnalysisPayload?>(null)
    val activeExplorePayload: StateFlow<StructuredAnalysisPayload?> = _activeExplorePayload.asStateFlow()

    private val _activePageSnapshotBase64 = MutableStateFlow<String?>(null)
    val activePageSnapshotBase64: StateFlow<String?> = _activePageSnapshotBase64.asStateFlow()

    private val _readerState = MutableStateFlow(ReaderTransientState())
    val readerState: StateFlow<ReaderTransientState> = _readerState.asStateFlow()

    private val _bridgeUiState = MutableStateFlow(BridgeUiState())
    val bridgeUiState: StateFlow<BridgeUiState> = _bridgeUiState.asStateFlow()

    private val _queueUiState = MutableStateFlow(C3poQueueUiState())
    val queueUiState: StateFlow<C3poQueueUiState> = _queueUiState.asStateFlow()

    private val _isImportingPdf = MutableStateFlow(false)
    val isImportingPdf: StateFlow<Boolean> = _isImportingPdf.asStateFlow()

    private var activeAnalysisJob: Job? = null
    private var queuePollJob: Job? = null

    init {
        startQueueWatcher()
    }

    private fun startQueueWatcher() {
        queuePollJob?.cancel()
        queuePollJob = viewModelScope.launch {
            while (isActive) {
                val cur = settings.value
                if (!cur.useMockProvider && cur.protocol == BridgeProtocol.C3PO_QUEUE) {
                    refreshAndSyncQueueSilent()
                }
                delay(8000L)
            }
        }
    }

    private fun resolveAiProvider(currentSettings: BridgeSettings = settings.value): AiProvider {
        return if (currentSettings.useMockProvider) {
            MockAiProvider()
        } else {
            TermuxBridgeProvider(currentSettings)
        }
    }

    fun navigateTo(destination: MainDestination) {
        _currentDestination.value = destination
        if (destination == MainDestination.EXPLORE) {
            refreshActivePageSnapshot()
        }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _showSettingsSheet.value = show
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(message: String) {
        _snackbarMessage.value = message
    }

    // --- Library & PDF Import ---

    fun importPdf(uri: Uri) {
        viewModelScope.launch {
            _isImportingPdf.value = true
            val result = pdfEngine.importPdfFromUri(uri)
            _isImportingPdf.value = false
            result.fold(
                onSuccess = { book ->
                    postMessage("Imported \"${book.title}\" (${book.totalPages} pages)")
                    openBook(book, book.lastReadPage)
                },
                onFailure = { err ->
                    postMessage("Import failed: ${err.message ?: "Unable to read PDF"}")
                }
            )
        }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            if (_activeBookId.value == book.id) {
                _activeBookId.value = null
                pdfRenderSession.close()
                pdfEngine.closeDocumentCache()
            }
            repository.deleteBook(book.id)
            postMessage("Removed \"${book.title}\" from Library")
        }
    }

    fun openBook(book: BookEntity, targetPage: Int = book.lastReadPage) {
        viewModelScope.launch {
            val safePage = targetPage.coerceIn(1, book.totalPages.coerceAtLeast(1))
            _activeBookId.value = book.id
            _currentDestination.value = MainDestination.READER
            _readerState.update {
                it.copy(
                    currentPage = safePage,
                    totalPages = book.totalPages,
                    selectedParagraphIndices = emptySet(),
                    readerError = null,
                    jumpRequestId = System.nanoTime(),
                    jumpTargetPage = safePage
                )
            }
            val openResult = pdfRenderSession.open(book.fileUri)
            openResult.onFailure { err ->
                _readerState.update {
                    it.copy(readerError = err.message ?: "Could not open PDF document.")
                }
            }
            repository.updateReadingProgress(book.id, safePage, book.totalPages)
            loadPageContext(book, safePage)
        }
    }

    fun jumpToSourcePage(pageNumber: Int, bookId: Long? = null) {
        viewModelScope.launch {
            val targetBook = when {
                bookId != null -> repository.getBookById(bookId)
                activeBook.value != null -> activeBook.value
                activeBoard.value != null -> repository.getBookById(activeBoard.value!!.bookId)
                else -> books.value.firstOrNull()
            }
            if (targetBook == null) {
                postMessage("Original PDF source book is no longer in your Library.")
                return@launch
            }
            openBook(targetBook, pageNumber)
        }
    }

    fun onPageChanged(pageNumber: Int) {
        val book = activeBook.value ?: return
        val clamped = pageNumber.coerceIn(1, book.totalPages.coerceAtLeast(1))
        if (_readerState.value.currentPage == clamped) return
        _readerState.update {
            it.copy(currentPage = clamped, selectedParagraphIndices = emptySet())
        }
        viewModelScope.launch {
            repository.updateReadingProgress(book.id, clamped, book.totalPages)
            loadPageContext(book, clamped)
        }
    }

    fun requestJumpInCurrentBook(pageNumber: Int) {
        val book = activeBook.value ?: return
        val clamped = pageNumber.coerceIn(1, book.totalPages.coerceAtLeast(1))
        _readerState.update {
            it.copy(
                currentPage = clamped,
                jumpRequestId = System.nanoTime(),
                jumpTargetPage = clamped,
                selectedParagraphIndices = emptySet()
            )
        }
        viewModelScope.launch {
            repository.updateReadingProgress(book.id, clamped, book.totalPages)
            loadPageContext(book, clamped)
        }
    }

    fun updateZoom(scale: Float) {
        _readerState.update { it.copy(zoomScale = scale.coerceIn(1f, 3f)) }
    }

    private suspend fun loadPageContext(book: BookEntity, pageNumber: Int) {
        _readerState.update { it.copy(isExtractingText = true) }
        val extracted = pdfEngine.extractPageText(book, pageNumber)
        val cachedAnalysis = repository.getLatestAnalysisForPage(book.id, pageNumber)
        val parsed = cachedAnalysis?.let { SchemaValidator.parseStoredPayload(it.analysisJson) }
        _readerState.update {
            it.copy(
                isExtractingText = false,
                extractedPage = extracted,
                latestAnalysis = parsed,
                latestValidationWarnings = emptyList()
            )
        }
    }

    private fun refreshActivePageSnapshot(explicitPage: Int? = null) {
        viewModelScope.launch {
            val book = activeBook.value ?: activeBoard.value?.let { repository.getBookById(it.bookId) }
            val page = explicitPage
                ?: _activeExplorePayload.value?.pageNumber
                ?: _readerState.value.currentPage
            if (book != null) {
                pdfRenderSession.open(book.fileUri)
                val snap = pdfRenderSession.renderPageAsBase64Jpeg((page - 1).coerceAtLeast(0), 680, 72)
                _activePageSnapshotBase64.value = snap
            }
        }
    }

    fun toggleParagraphSelection(index: Int) {
        _readerState.update { state ->
            val next = if (index in state.selectedParagraphIndices) {
                state.selectedParagraphIndices - index
            } else {
                state.selectedParagraphIndices + index
            }
            state.copy(selectedParagraphIndices = next)
        }
    }

    fun clearParagraphSelection() {
        _readerState.update { it.copy(selectedParagraphIndices = emptySet()) }
    }

    // --- Bookmarks ---

    fun addOrUpdateBookmark(pageNumber: Int, note: String) {
        val book = activeBook.value ?: return
        viewModelScope.launch {
            repository.addBookmark(
                BookmarkEntity(
                    bookId = book.id,
                    pageNumber = pageNumber,
                    note = note.trim().ifBlank { "Bookmarked page $pageNumber" }
                )
            )
            postMessage("Bookmarked page $pageNumber")
        }
    }

    fun deleteBookmark(bookmarkId: Long) {
        viewModelScope.launch {
            repository.deleteBookmark(bookmarkId)
            postMessage("Bookmark removed")
        }
    }

    // --- Bridge Settings & Connection ---

    fun saveBridgeSettings(
        endpointUrl: String,
        protocol: BridgeProtocol,
        authToken: String,
        selectedModel: String,
        timeoutSeconds: Int,
        enableStreaming: Boolean,
        useMockProvider: Boolean
    ) {
        viewModelScope.launch {
            settingsRepository.saveBridgeSettings(
                endpointUrl = endpointUrl,
                protocol = protocol,
                authToken = authToken,
                selectedModel = selectedModel,
                timeoutSeconds = timeoutSeconds,
                enableStreaming = enableStreaming,
                useMockProvider = useMockProvider
            )
            postMessage("C-3PO bridge settings saved")
            syncC3poQueue(silent = true)
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setDarkTheme(enabled) }
    }

    fun testBridgeConnection(overrideSettings: BridgeSettings? = null) {
        viewModelScope.launch {
            val active = overrideSettings ?: settings.value
            _bridgeUiState.update { it.copy(isTesting = true, lastError = null) }
            val status = resolveAiProvider(active).testConnection()
            _bridgeUiState.update {
                it.copy(
                    isTesting = false,
                    healthStatus = status,
                    lastError = if (status.reachable) null else status.message
                )
            }
            if (status.reachable) {
                _queueUiState.update {
                    it.copy(pendingCount = status.pendingCount, readyCount = status.readyCount)
                }
            }
        }
    }

    fun fetchAvailableModels(overrideSettings: BridgeSettings? = null) {
        viewModelScope.launch {
            val active = overrideSettings ?: settings.value
            _bridgeUiState.update { it.copy(isFetchingModels = true, lastError = null) }
            val result = resolveAiProvider(active).fetchAvailableModels()
            result.fold(
                onSuccess = { models ->
                    _bridgeUiState.update {
                        it.copy(
                            isFetchingModels = false,
                            availableModels = models,
                            lastError = if (models.isEmpty()) "Bridge returned no engines." else null
                        )
                    }
                    if (models.isNotEmpty() && active.selectedModel.isBlank()) {
                        settingsRepository.setSelectedModel(models.first().id)
                    }
                },
                onFailure = { err ->
                    _bridgeUiState.update {
                        it.copy(
                            isFetchingModels = false,
                            lastError = err.message ?: "Failed to fetch engines"
                        )
                    }
                }
            )
        }
    }

    // --- Pure C-3PO Queue Sync ---

    fun syncC3poQueue(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _queueUiState.update { it.copy(isSyncing = true) }
            }
            val syncedCount = refreshAndSyncQueueSilent()
            if (!silent) {
                _queueUiState.update { it.copy(isSyncing = false) }
                if (syncedCount > 0) {
                    postMessage("Synced $syncedCount C-3PO result(s)! Opening 3D Page Space.")
                } else {
                    val p = _queueUiState.value.pendingCount
                    postMessage(if (p > 0) "$p job(s) waiting for C-3PO." else "Queue is up to date.")
                }
            }
        }
    }

    private suspend fun refreshAndSyncQueueSilent(): Int {
        val currentSettings = settings.value
        if (currentSettings.useMockProvider || currentSettings.protocol != BridgeProtocol.C3PO_QUEUE) {
            return 0
        }
        val bridge = TermuxBridgeProvider(currentSettings)
        val health = bridge.testConnection()
        if (!health.reachable) return 0

        _bridgeUiState.update { it.copy(healthStatus = health) }
        _queueUiState.update {
            it.copy(pendingCount = health.pendingCount, readyCount = health.readyCount)
        }

        if (health.readyCount <= 0) return 0

        val readyJobs = bridge.fetchReadyJobs().getOrNull().orEmpty()
        var synced = 0
        for (job in readyJobs) {
            val targetBook = job.bookId?.let { repository.getBookById(it) }
                ?: books.value.firstOrNull { it.title.equals(job.bookTitle, ignoreCase = true) }
                ?: activeBook.value
                ?: books.value.firstOrNull()
                ?: continue

            if (job.type == "ask") {
                val parsedAsk = SchemaValidator.parseAskBookResponse(job.resultRawJson, job.analyzedPages)
                repository.saveQuestion(
                    BookQuestionEntity(
                        bookId = targetBook.id,
                        question = job.question.ifBlank { "Question on page ${job.pageNumber}" },
                        answer = buildString {
                            append(parsedAsk.answer)
                            if (parsedAsk.epistemicNote.isNotBlank()) {
                                append("\n\n— ")
                                append(parsedAsk.epistemicNote)
                            }
                        },
                        citedPages = parsedAsk.citedPages.joinToString(","),
                        modelUsed = "C-3PO MCP"
                    )
                )
                bridge.markJobConsumed(job.id)
                synced++
            } else {
                val validated = SchemaValidator.validateAnalysisJson(
                    rawText = job.resultRawJson,
                    expectedPageNumber = job.pageNumber,
                    analyzedPages = job.analyzedPages.ifEmpty { listOf(job.pageNumber) }
                ).getOrNull() ?: continue

                repository.insertAnalysis(
                    PageAnalysisEntity(
                        bookId = targetBook.id,
                        pageNumber = job.pageNumber,
                        pageRangeLabel = job.selectionLabel.ifBlank { "Page ${job.pageNumber} (±1 context)" },
                        extractedText = validated.payload.summary,
                        analysisJson = validated.canonicalJson,
                        modelUsed = "C-3PO MCP",
                        providerType = "C-3PO Deep + Vision"
                    )
                )
                val boardId = BoardFactory.createAndPersistBoard(
                    repository = repository,
                    bookId = targetBook.id,
                    bookTitle = targetBook.title,
                    payload = validated.payload,
                    mode = VisualizationMode.PAGE_SPACE_3D
                )
                _activeBoardId.value = boardId
                _activeExplorePayload.value = validated.payload
                if (activeBook.value?.id == targetBook.id && _readerState.value.currentPage == job.pageNumber) {
                    _readerState.update {
                        it.copy(
                            latestAnalysis = validated.payload,
                            latestValidationWarnings = validated.warnings
                        )
                    }
                }
                refreshActivePageSnapshot(job.pageNumber)
                bridge.markJobConsumed(job.id)
                synced++
            }
        }

        if (synced > 0) {
            val after = bridge.testConnection()
            _queueUiState.update {
                it.copy(
                    pendingCount = after.pendingCount,
                    readyCount = after.readyCount,
                    lastSyncedNote = "Synced $synced C-3PO analysis result(s)"
                )
            }
        }
        return synced
    }

    // --- AI Page Intelligence (with Prev/Current/Next 3-Page Context + Vision Snapshot) ---

    fun cancelActiveAnalysis() {
        activeAnalysisJob?.cancel()
        activeAnalysisJob = null
        _readerState.update {
            it.copy(isAnalyzing = false, batchProgressLabel = null, streamPreview = "")
        }
        postMessage("Analysis cancelled")
    }

    fun analyzeCurrentPageOrSelection(customPassage: String? = null) {
        val book = activeBook.value ?: return
        val currentSettings = settings.value
        val provider = resolveAiProvider(currentSettings)
        val modelId = if (currentSettings.useMockProvider) {
            "mock-extractive-v1"
        } else {
            currentSettings.selectedModel.ifBlank { "c3po-deep-vision" }
        }

        activeAnalysisJob?.cancel()
        activeAnalysisJob = viewModelScope.launch {
            val page = _readerState.value.currentPage
            _readerState.update {
                it.copy(
                    isAnalyzing = true,
                    batchProgressLabel = "Preparing Page $page (+ prev/next context & snapshot)...",
                    streamPreview = ""
                )
            }

            // Always gather previous + current + next page context for deeper comprehension
            val threePage = pdfEngine.extractThreePageContext(book, page)
            val selectedIndices = _readerState.value.selectedParagraphIndices.sorted()
            val textToAnalyze = when {
                !customPassage.isNullOrBlank() -> customPassage.trim()
                selectedIndices.isNotEmpty() -> selectedIndices
                    .mapNotNull { threePage.currentPage.paragraphs.getOrNull(it) }
                    .joinToString("\n\n")
                else -> threePage.currentPage.fullText
            }

            // Always capture a compressed JPEG snapshot of page N (crucial for scanned/art PDFs & 3D Page Space)
            val snapshotBase64 = pdfRenderSession.renderPageAsBase64Jpeg(
                pageIndexZeroBased = (page - 1).coerceAtLeast(0),
                targetWidthPx = 820,
                quality = 74
            )
            _activePageSnapshotBase64.value = snapshotBase64

            val contextPages = listOfNotNull(
                threePage.prevPageNumber,
                page,
                threePage.nextPageNumber
            ).distinct().sorted()

            val label = when {
                !customPassage.isNullOrBlank() -> "Passage on p. $page (±1 context)"
                selectedIndices.isNotEmpty() -> "${selectedIndices.size} paragraph(s) p. $page (±1 context)"
                textToAnalyze.isBlank() -> "Vision Snapshot p. $page"
                else -> "Page $page (±1 context)"
            }

            // Pure C-3PO MCP Queue flow
            if (!currentSettings.useMockProvider && currentSettings.protocol == BridgeProtocol.C3PO_QUEUE) {
                val bridge = TermuxBridgeProvider(currentSettings)
                val queueResult = bridge.submitAnalyzeQueueJob(
                    AnalysisRequest(
                        bookId = book.id,
                        bookTitle = book.title,
                        bookAuthor = book.author,
                        pageNumber = page,
                        analyzedPages = contextPages,
                        selectedText = textToAnalyze,
                        modelId = modelId,
                        selectionLabel = label,
                        prevPageNumber = threePage.prevPageNumber,
                        prevPageText = threePage.prevPageText,
                        nextPageNumber = threePage.nextPageNumber,
                        nextPageText = threePage.nextPageText,
                        pageImageBase64 = snapshotBase64
                    )
                )
                _readerState.update { it.copy(isAnalyzing = false, batchProgressLabel = null, streamPreview = "") }
                queueResult.fold(
                    onSuccess = { sub ->
                        _queueUiState.update { it.copy(pendingCount = it.pendingCount + 1) }
                        postMessage(sub.message)
                    },
                    onFailure = { err ->
                        postMessage("Queue failed: ${err.message ?: "Start C-3PO bridge in Termux"}")
                    }
                )
                return@launch
            }

            // Fallback synchronous flow (Mock / Custom REST / OpenAI)
            if (textToAnalyze.isBlank()) {
                _readerState.update { it.copy(isAnalyzing = false, batchProgressLabel = null) }
                postMessage("Scanned/blank page detected. Switch to C-3PO MCP Queue mode for Vision analysis.")
                return@launch
            }

            val result = provider.analyzeSelection(
                request = AnalysisRequest(
                    bookId = book.id,
                    bookTitle = book.title,
                    bookAuthor = book.author,
                    pageNumber = page,
                    analyzedPages = contextPages,
                    selectedText = textToAnalyze,
                    modelId = modelId,
                    selectionLabel = label,
                    prevPageNumber = threePage.prevPageNumber,
                    prevPageText = threePage.prevPageText,
                    nextPageNumber = threePage.nextPageNumber,
                    nextPageText = threePage.nextPageText,
                    pageImageBase64 = snapshotBase64
                ),
                onStreamChunk = { chunk ->
                    _readerState.update { s ->
                        s.copy(streamPreview = (s.streamPreview + chunk).takeLast(900))
                    }
                }
            )

            result.fold(
                onSuccess = { validated ->
                    repository.insertAnalysis(
                        PageAnalysisEntity(
                            bookId = book.id,
                            pageNumber = page,
                            pageRangeLabel = label,
                            extractedText = textToAnalyze,
                            analysisJson = validated.canonicalJson,
                            modelUsed = modelId,
                            providerType = provider.providerName
                        )
                    )
                    val boardId = BoardFactory.createAndPersistBoard(
                        repository = repository,
                        bookId = book.id,
                        bookTitle = book.title,
                        payload = validated.payload,
                        mode = VisualizationMode.PAGE_SPACE_3D
                    )
                    _activeBoardId.value = boardId
                    _activeExplorePayload.value = validated.payload
                    _readerState.update {
                        it.copy(
                            isAnalyzing = false,
                            batchProgressLabel = null,
                            streamPreview = "",
                            latestAnalysis = validated.payload,
                            latestValidationWarnings = validated.warnings
                        )
                    }
                    postMessage("Page $page analyzed — ready in 3D Page Space!")
                },
                onFailure = { err ->
                    _readerState.update {
                        it.copy(isAnalyzing = false, batchProgressLabel = null, streamPreview = "")
                    }
                    postMessage("Analysis failed: ${err.message ?: "Bridge error"}")
                }
            )
        }
    }

    fun analyzeCrossPageRange(startPage: Int, endPage: Int) {
        val book = activeBook.value ?: return
        val currentSettings = settings.value
        val provider = resolveAiProvider(currentSettings)
        val modelId = if (currentSettings.useMockProvider) {
            "mock-extractive-v1"
        } else {
            currentSettings.selectedModel.ifBlank { "c3po-deep-vision" }
        }

        val clampedStart = startPage.coerceIn(1, book.totalPages)
        val clampedEnd = endPage.coerceIn(clampedStart, (clampedStart + 24).coerceAtMost(book.totalPages))
        val pageList = (clampedStart..clampedEnd).toList()

        activeAnalysisJob?.cancel()
        activeAnalysisJob = viewModelScope.launch {
            _readerState.update {
                it.copy(
                    isAnalyzing = true,
                    batchProgressLabel = "Extracting text for pp. $clampedStart–$clampedEnd...",
                    streamPreview = ""
                )
            }

            val extractedPages = pdfEngine.extractPageRange(book, clampedStart, clampedEnd) { done, total ->
                _readerState.update {
                    it.copy(batchProgressLabel = "Extracting PDF text ($done / $total pages)...")
                }
            }

            val combined = buildString {
                extractedPages.forEach { page ->
                    if (page.fullText.isNotBlank()) {
                        appendLine("=== PAGE ${page.pageNumber} ===")
                        appendLine(page.fullText.take(1800))
                        appendLine()
                    }
                }
            }

            val snapshotBase64 = pdfRenderSession.renderPageAsBase64Jpeg(
                pageIndexZeroBased = (clampedStart - 1).coerceAtLeast(0),
                targetWidthPx = 780,
                quality = 72
            )

            if (!currentSettings.useMockProvider && currentSettings.protocol == BridgeProtocol.C3PO_QUEUE) {
                val bridge = TermuxBridgeProvider(currentSettings)
                val queueRes = bridge.submitAnalyzeQueueJob(
                    AnalysisRequest(
                        bookId = book.id,
                        bookTitle = book.title,
                        bookAuthor = book.author,
                        pageNumber = clampedStart,
                        analyzedPages = pageList,
                        selectedText = combined,
                        modelId = modelId,
                        selectionLabel = "Cross-page range pp. $clampedStart–$clampedEnd",
                        pageImageBase64 = snapshotBase64
                    )
                )
                _readerState.update { it.copy(isAnalyzing = false, batchProgressLabel = null, streamPreview = "") }
                queueRes.fold(
                    onSuccess = { sub ->
                        _queueUiState.update { it.copy(pendingCount = it.pendingCount + 1) }
                        postMessage(sub.message)
                    },
                    onFailure = { err -> postMessage("Queue failed: ${err.message}") }
                )
                return@launch
            }

            if (combined.isBlank()) {
                _readerState.update { it.copy(isAnalyzing = false, batchProgressLabel = null) }
                postMessage("No extractable text found in pages $clampedStart–$clampedEnd.")
                return@launch
            }

            val result = provider.analyzeSelection(
                request = AnalysisRequest(
                    bookId = book.id,
                    bookTitle = book.title,
                    bookAuthor = book.author,
                    pageNumber = clampedStart,
                    analyzedPages = pageList,
                    selectedText = combined,
                    modelId = modelId,
                    selectionLabel = "Cross-page range pp. $clampedStart–$clampedEnd"
                ),
                onStreamChunk = { chunk ->
                    _readerState.update { s ->
                        s.copy(streamPreview = (s.streamPreview + chunk).takeLast(900))
                    }
                }
            )

            result.fold(
                onSuccess = { validated ->
                    repository.insertAnalysis(
                        PageAnalysisEntity(
                            bookId = book.id,
                            pageNumber = clampedStart,
                            pageRangeLabel = "pp. $clampedStart–$clampedEnd",
                            extractedText = combined.take(8000),
                            analysisJson = validated.canonicalJson,
                            modelUsed = modelId,
                            providerType = provider.providerName
                        )
                    )
                    val boardId = BoardFactory.createAndPersistBoard(
                        repository = repository,
                        bookId = book.id,
                        bookTitle = book.title,
                        payload = validated.payload,
                        mode = VisualizationMode.PAGE_SPACE_3D,
                        customTitle = "${book.title.take(22)} · pp. $clampedStart–$clampedEnd"
                    )
                    _activeBoardId.value = boardId
                    _activeExplorePayload.value = validated.payload
                    _readerState.update {
                        it.copy(
                            isAnalyzing = false,
                            batchProgressLabel = null,
                            streamPreview = "",
                            latestAnalysis = validated.payload,
                            latestValidationWarnings = validated.warnings
                        )
                    }
                    postMessage("Cross-page synthesis ready (pp. $clampedStart–$clampedEnd)")
                },
                onFailure = { err ->
                    _readerState.update {
                        it.copy(isAnalyzing = false, batchProgressLabel = null, streamPreview = "")
                    }
                    postMessage("Cross-page analysis failed: ${err.message}")
                }
            )
        }
    }

    fun openBookWideSynthesis() {
        val book = activeBook.value ?: return
        viewModelScope.launch {
            val analyses = repository.getAnalysesForBookOnce(book.id)
            val merged = BoardFactory.mergeBookAnalyses(analyses)
            if (merged == null) {
                postMessage("Analyze at least one page of \"${book.title}\" first.")
                return@launch
            }
            val boardId = BoardFactory.createAndPersistBoard(
                repository = repository,
                bookId = book.id,
                bookTitle = book.title,
                payload = merged,
                mode = VisualizationMode.KNOWLEDGE_GRAPH,
                customTitle = "${book.title.take(22)} · Analyzed Pages (${merged.analyzedPages.size})"
            )
            _activeBoardId.value = boardId
            _activeExplorePayload.value = merged
            _activeExploreMode.value = VisualizationMode.KNOWLEDGE_GRAPH
            _currentDestination.value = MainDestination.EXPLORE
            postMessage("Synthesized ${merged.analyzedPages.size} analyzed page(s)")
        }
    }

    // --- Ask the Book ---

    fun askTheBook(question: String) {
        val book = activeBook.value ?: return
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) return

        val currentSettings = settings.value
        val provider = resolveAiProvider(currentSettings)
        val modelId = if (currentSettings.useMockProvider) {
            "mock-extractive-v1"
        } else {
            currentSettings.selectedModel.ifBlank { "c3po-deep-vision" }
        }

        viewModelScope.launch {
            _readerState.update { it.copy(isAskingBook = true) }
            val currentPage = _readerState.value.currentPage
            val threePage = pdfEngine.extractThreePageContext(book, currentPage)

            val contexts = linkedMapOf<Int, String>()
            threePage.prevPageNumber?.let { if (threePage.prevPageText.isNotBlank()) contexts[it] = threePage.prevPageText }
            if (threePage.currentPage.fullText.isNotBlank()) contexts[currentPage] = threePage.currentPage.fullText
            threePage.nextPageNumber?.let { if (threePage.nextPageText.isNotBlank()) contexts[it] = threePage.nextPageText }

            repository.getAnalysesForBookOnce(book.id).takeLast(4).forEach { analysis ->
                if (analysis.pageNumber !in contexts && analysis.extractedText.isNotBlank()) {
                    contexts[analysis.pageNumber] = analysis.extractedText.take(2000)
                }
            }

            if (!currentSettings.useMockProvider && currentSettings.protocol == BridgeProtocol.C3PO_QUEUE) {
                val bridge = TermuxBridgeProvider(currentSettings)
                val qRes = bridge.submitAskQueueJob(
                    AskBookRequest(
                        bookId = book.id,
                        bookTitle = book.title,
                        bookAuthor = book.author,
                        question = cleanQuestion,
                        pageContexts = contexts,
                        modelId = modelId,
                        pageNumber = currentPage
                    )
                )
                _readerState.update { it.copy(isAskingBook = false) }
                qRes.fold(
                    onSuccess = { sub ->
                        _queueUiState.update { it.copy(pendingCount = it.pendingCount + 1) }
                        postMessage(sub.message)
                    },
                    onFailure = { err -> postMessage("Ask queue failed: ${err.message}") }
                )
                return@launch
            }

            val result = provider.askBook(
                AskBookRequest(
                    bookId = book.id,
                    bookTitle = book.title,
                    bookAuthor = book.author,
                    question = cleanQuestion,
                    pageContexts = contexts,
                    modelId = modelId,
                    pageNumber = currentPage
                )
            )

            _readerState.update { it.copy(isAskingBook = false) }
            result.fold(
                onSuccess = { response ->
                    repository.saveQuestion(
                        BookQuestionEntity(
                            bookId = book.id,
                            question = cleanQuestion,
                            answer = buildString {
                                append(response.answer)
                                if (response.epistemicNote.isNotBlank()) {
                                    append("\n\n— ")
                                    append(response.epistemicNote)
                                }
                            },
                            citedPages = response.citedPages.joinToString(","),
                            modelUsed = modelId
                        )
                    )
                },
                onFailure = { err ->
                    postMessage("Ask the Book failed: ${err.message ?: "Bridge error"}")
                }
            )
        }
    }

    // --- Explore & Visual Boards ---

    fun openVisualization(mode: VisualizationMode, payload: StructuredAnalysisPayload? = null) {
        val resolved = payload ?: _readerState.value.latestAnalysis ?: _activeExplorePayload.value
        if (resolved != null) {
            _activeExplorePayload.value = resolved
            refreshActivePageSnapshot(resolved.pageNumber)
        }
        _activeExploreMode.value = mode
        _currentDestination.value = MainDestination.EXPLORE
    }

    fun selectExploreMode(mode: VisualizationMode) {
        _activeExploreMode.value = mode
        if (mode == VisualizationMode.PAGE_SPACE_3D) {
            refreshActivePageSnapshot()
        }
    }

    fun openSavedBoard(board: VisualBoardEntity) {
        _activeBoardId.value = board.id
        _activeBookId.value = board.bookId
        SchemaValidator.parseStoredPayload(board.boardJson)?.let {
            _activeExplorePayload.value = it
            refreshActivePageSnapshot(it.pageNumber)
        }
        val mode = VisualizationMode.fromWire(board.visualizationType)
            ?: VisualizationMode.PAGE_SPACE_3D
        _activeExploreMode.value = mode
        _currentDestination.value = MainDestination.EXPLORE
    }

    fun saveCurrentBoardCopy(customTitle: String) {
        val board = activeBoard.value ?: return
        viewModelScope.launch {
            repository.updateBoard(board.copy(title = customTitle.trim().ifBlank { board.title }))
            postMessage("Investigation board saved")
        }
    }

    fun deleteSavedBoard(board: VisualBoardEntity) {
        viewModelScope.launch {
            if (_activeBoardId.value == board.id) {
                _activeBoardId.value = null
            }
            repository.deleteBoard(board.id)
            postMessage("Deleted \"${board.title}\"")
        }
    }

    fun updateNodePosition(nodeId: Long, x: Float, y: Float) {
        viewModelScope.launch {
            repository.updateNodePosition(nodeId, x, y)
        }
    }

    fun addManualNoteToBoard(title: String, body: String, sourcePage: Int) {
        val board = activeBoard.value
        viewModelScope.launch {
            val boardId = board?.id ?: run {
                val book = activeBook.value ?: books.value.firstOrNull() ?: return@launch
                repository.insertBoard(
                    VisualBoardEntity(
                        bookId = book.id,
                        title = "${book.title.take(26)} · Field Notes",
                        visualizationType = VisualizationMode.INVESTIGATION_BOARD.wireValue,
                        boardJson = "{}",
                        sourcePagesLabel = "p. $sourcePage"
                    )
                ).also { _activeBoardId.value = it }
            }
            val count = activeBoardNodes.value.size
            repository.insertNode(
                KnowledgeNodeEntity(
                    boardId = boardId,
                    externalId = "note_${System.currentTimeMillis()}",
                    title = title.trim().ifBlank { "Investigator Note" },
                    type = "manual_note",
                    description = body.trim(),
                    epistemicStatus = "ai_interpretation",
                    sourcePages = sourcePage.coerceAtLeast(1).toString(),
                    posX = 140f + (count % 4) * 210f,
                    posY = 140f + (count / 4) * 180f,
                    isManualNote = true
                )
            )
            postMessage("Pinned note to Investigation Board")
        }
    }

    fun addConnectionToBoard(sourceNodeId: Long, targetNodeId: Long, label: String, evidence: String) {
        val boardId = activeBoard.value?.id ?: return
        if (sourceNodeId == targetNodeId) return
        viewModelScope.launch {
            repository.insertEdge(
                KnowledgeEdgeEntity(
                    boardId = boardId,
                    sourceNodeId = sourceNodeId,
                    targetNodeId = targetNodeId,
                    relationship = label.trim().ifBlank { "Related to" },
                    evidence = evidence.trim().ifBlank { "Manual investigator link" },
                    isInferred = true
                )
            )
            postMessage("Connection added")
        }
    }

    fun removeNodeFromBoard(nodeId: Long) {
        viewModelScope.launch {
            repository.deleteNodeAndEdges(nodeId)
            postMessage("Node removed from board")
        }
    }

    fun removeEdgeFromBoard(edgeId: Long) {
        viewModelScope.launch {
            repository.deleteEdge(edgeId)
            postMessage("Connection removed")
        }
    }

    fun exportActiveBoardPng() {
        val board = activeBoard.value
        val nodes = activeBoardNodes.value
        val edges = activeBoardEdges.value
        if (board == null || nodes.isEmpty()) {
            postMessage("Open an Investigation Board with nodes before exporting PNG.")
            return
        }
        viewModelScope.launch {
            val result = BoardPngExporter.exportBoardToPng(getApplication(), board, nodes, edges)
            result.fold(
                onSuccess = { path -> postMessage("Exported PNG to $path") },
                onFailure = { err -> postMessage("Export failed: ${err.message}") }
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        queuePollJob?.cancel()
        viewModelScope.launch {
            pdfRenderSession.close()
            pdfEngine.closeDocumentCache()
        }
    }
}
