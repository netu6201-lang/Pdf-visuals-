package com.example.local_database

import kotlinx.coroutines.flow.Flow

class ArchiveRepository(private val db: VisualArchiveDatabase) {
    private val bookDao = db.bookDao()
    private val textCacheDao = db.pageTextCacheDao()
    private val analysisDao = db.pageAnalysisDao()
    private val boardDao = db.visualBoardDao()
    private val graphDao = db.knowledgeGraphDao()
    private val bookmarkDao = db.bookmarkDao()
    private val questionDao = db.bookQuestionDao()

    // Books
    fun observeAllBooks(): Flow<List<BookEntity>> = bookDao.observeAllBooks()
    fun observeBook(bookId: Long): Flow<BookEntity?> = bookDao.observeBook(bookId)
    suspend fun getBookById(bookId: Long): BookEntity? = bookDao.getBookById(bookId)
    suspend fun getBookByUri(uri: String): BookEntity? = bookDao.getBookByUri(uri)
    suspend fun insertBook(book: BookEntity): Long = bookDao.insertBook(book)
    suspend fun updateBook(book: BookEntity) = bookDao.updateBook(book)
    suspend fun updateReadingProgress(bookId: Long, page: Int, totalPages: Int) {
        val clamped = page.coerceIn(1, totalPages.coerceAtLeast(1))
        val progress = (clamped.toFloat() / totalPages.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        bookDao.updateProgress(bookId, clamped, progress, System.currentTimeMillis())
    }
    suspend fun deleteBook(bookId: Long) = bookDao.deleteBookById(bookId)

    // Page text cache
    suspend fun getCachedPageText(bookId: Long, pageNumber: Int): PageTextCacheEntity? =
        textCacheDao.getCachedPage(bookId, pageNumber)

    suspend fun getCachedPageRange(bookId: Long, startPage: Int, endPage: Int): List<PageTextCacheEntity> =
        textCacheDao.getCachedRange(bookId, startPage, endPage)

    suspend fun cachePageText(cache: PageTextCacheEntity) = textCacheDao.upsertPageText(cache)

    // Page analyses
    fun observeAnalysesForBook(bookId: Long): Flow<List<PageAnalysisEntity>> =
        analysisDao.observeAnalysesForBook(bookId)

    fun observeAllAnalyses(): Flow<List<PageAnalysisEntity>> = analysisDao.observeAllAnalyses()

    suspend fun getLatestAnalysisForPage(bookId: Long, pageNumber: Int): PageAnalysisEntity? =
        analysisDao.getLatestAnalysisForPage(bookId, pageNumber)

    suspend fun getAnalysesForBookOnce(bookId: Long): List<PageAnalysisEntity> =
        analysisDao.getAnalysesForBookOnce(bookId)

    suspend fun insertAnalysis(analysis: PageAnalysisEntity): Long = analysisDao.insertAnalysis(analysis)

    suspend fun deleteAnalysis(id: Long) = analysisDao.deleteAnalysis(id)

    // Visual boards & investigation canvas
    fun observeAllBoards(): Flow<List<VisualBoardEntity>> = boardDao.observeAllBoards()
    fun observeBoardsForBook(bookId: Long): Flow<List<VisualBoardEntity>> = boardDao.observeBoardsForBook(bookId)
    fun observeBoard(boardId: Long): Flow<VisualBoardEntity?> = boardDao.observeBoard(boardId)
    suspend fun getBoardById(boardId: Long): VisualBoardEntity? = boardDao.getBoardById(boardId)
    suspend fun insertBoard(board: VisualBoardEntity): Long = boardDao.insertBoard(board)
    suspend fun updateBoard(board: VisualBoardEntity) =
        boardDao.updateBoard(board.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteBoard(boardId: Long) = boardDao.deleteBoard(boardId)

    // Knowledge nodes & edges
    fun observeNodesForBoard(boardId: Long): Flow<List<KnowledgeNodeEntity>> =
        graphDao.observeNodesForBoard(boardId)

    fun observeEdgesForBoard(boardId: Long): Flow<List<KnowledgeEdgeEntity>> =
        graphDao.observeEdgesForBoard(boardId)

    suspend fun getNodesForBoardOnce(boardId: Long): List<KnowledgeNodeEntity> =
        graphDao.getNodesForBoardOnce(boardId)

    suspend fun getEdgesForBoardOnce(boardId: Long): List<KnowledgeEdgeEntity> =
        graphDao.getEdgesForBoardOnce(boardId)

    suspend fun insertNode(node: KnowledgeNodeEntity): Long = graphDao.insertNode(node)
    suspend fun insertEdge(edge: KnowledgeEdgeEntity): Long = graphDao.insertEdge(edge)
    suspend fun updateNodePosition(nodeId: Long, x: Float, y: Float) = graphDao.updateNodePosition(nodeId, x, y)
    suspend fun updateNodeContent(nodeId: Long, title: String, description: String) =
        graphDao.updateNodeContent(nodeId, title, description)

    suspend fun deleteNodeAndEdges(nodeId: Long) {
        graphDao.deleteEdgesForNode(nodeId)
        graphDao.deleteNode(nodeId)
    }

    suspend fun deleteEdge(edgeId: Long) = graphDao.deleteEdge(edgeId)

    // Bookmarks
    fun observeBookmarksForBook(bookId: Long): Flow<List<BookmarkEntity>> =
        bookmarkDao.observeBookmarksForBook(bookId)

    fun observeAllBookmarks(): Flow<List<BookmarkEntity>> = bookmarkDao.observeAllBookmarks()
    suspend fun addBookmark(bookmark: BookmarkEntity): Long = bookmarkDao.insertBookmark(bookmark)
    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteBookmark(id)
    suspend fun deleteBookmarkAtPage(bookId: Long, pageNumber: Int) =
        bookmarkDao.deleteBookmarkAtPage(bookId, pageNumber)

    // Ask the Book history
    fun observeQuestionsForBook(bookId: Long): Flow<List<BookQuestionEntity>> =
        questionDao.observeQuestionsForBook(bookId)

    suspend fun saveQuestion(question: BookQuestionEntity): Long = questionDao.insertQuestion(question)
    suspend fun clearQuestionsForBook(bookId: Long) = questionDao.clearQuestionsForBook(bookId)
}
