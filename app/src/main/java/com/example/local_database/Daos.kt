package com.example.local_database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM books ORDER BY lastOpenedAt DESC")
    fun observeAllBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    fun observeBook(bookId: Long): Flow<BookEntity?>

    @Query("SELECT * FROM books WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: Long): BookEntity?

    @Query("SELECT * FROM books WHERE fileUri = :fileUri LIMIT 1")
    suspend fun getBookByUri(fileUri: String): BookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: BookEntity): Long

    @Update
    suspend fun updateBook(book: BookEntity)

    @Query("UPDATE books SET lastReadPage = :page, readingProgress = :progress, lastOpenedAt = :openedAt WHERE id = :bookId")
    suspend fun updateProgress(bookId: Long, page: Int, progress: Float, openedAt: Long)

    @Query("DELETE FROM books WHERE id = :bookId")
    suspend fun deleteBookById(bookId: Long)
}

@Dao
interface PageTextCacheDao {
    @Query("SELECT * FROM page_text_cache WHERE bookId = :bookId AND pageNumber = :pageNumber LIMIT 1")
    suspend fun getCachedPage(bookId: Long, pageNumber: Int): PageTextCacheEntity?

    @Query("SELECT * FROM page_text_cache WHERE bookId = :bookId AND pageNumber BETWEEN :startPage AND :endPage ORDER BY pageNumber ASC")
    suspend fun getCachedRange(bookId: Long, startPage: Int, endPage: Int): List<PageTextCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPageText(cache: PageTextCacheEntity)
}

@Dao
interface PageAnalysisDao {
    @Query("SELECT * FROM page_analyses WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeAnalysesForBook(bookId: Long): Flow<List<PageAnalysisEntity>>

    @Query("SELECT * FROM page_analyses ORDER BY createdAt DESC")
    fun observeAllAnalyses(): Flow<List<PageAnalysisEntity>>

    @Query("SELECT * FROM page_analyses WHERE bookId = :bookId AND pageNumber = :pageNumber ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestAnalysisForPage(bookId: Long, pageNumber: Int): PageAnalysisEntity?

    @Query("SELECT * FROM page_analyses WHERE bookId = :bookId ORDER BY pageNumber ASC")
    suspend fun getAnalysesForBookOnce(bookId: Long): List<PageAnalysisEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnalysis(analysis: PageAnalysisEntity): Long

    @Query("DELETE FROM page_analyses WHERE id = :id")
    suspend fun deleteAnalysis(id: Long)
}

@Dao
interface VisualBoardDao {
    @Query("SELECT * FROM visual_boards ORDER BY updatedAt DESC")
    fun observeAllBoards(): Flow<List<VisualBoardEntity>>

    @Query("SELECT * FROM visual_boards WHERE bookId = :bookId ORDER BY updatedAt DESC")
    fun observeBoardsForBook(bookId: Long): Flow<List<VisualBoardEntity>>

    @Query("SELECT * FROM visual_boards WHERE id = :boardId LIMIT 1")
    fun observeBoard(boardId: Long): Flow<VisualBoardEntity?>

    @Query("SELECT * FROM visual_boards WHERE id = :boardId LIMIT 1")
    suspend fun getBoardById(boardId: Long): VisualBoardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBoard(board: VisualBoardEntity): Long

    @Update
    suspend fun updateBoard(board: VisualBoardEntity)

    @Query("DELETE FROM visual_boards WHERE id = :boardId")
    suspend fun deleteBoard(boardId: Long)
}

@Dao
interface KnowledgeGraphDao {
    @Query("SELECT * FROM knowledge_nodes WHERE boardId = :boardId ORDER BY id ASC")
    fun observeNodesForBoard(boardId: Long): Flow<List<KnowledgeNodeEntity>>

    @Query("SELECT * FROM knowledge_edges WHERE boardId = :boardId ORDER BY id ASC")
    fun observeEdgesForBoard(boardId: Long): Flow<List<KnowledgeEdgeEntity>>

    @Query("SELECT * FROM knowledge_nodes WHERE boardId = :boardId ORDER BY id ASC")
    suspend fun getNodesForBoardOnce(boardId: Long): List<KnowledgeNodeEntity>

    @Query("SELECT * FROM knowledge_edges WHERE boardId = :boardId ORDER BY id ASC")
    suspend fun getEdgesForBoardOnce(boardId: Long): List<KnowledgeEdgeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNode(node: KnowledgeNodeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEdge(edge: KnowledgeEdgeEntity): Long

    @Query("UPDATE knowledge_nodes SET posX = :x, posY = :y WHERE id = :nodeId")
    suspend fun updateNodePosition(nodeId: Long, x: Float, y: Float)

    @Query("UPDATE knowledge_nodes SET title = :title, description = :description WHERE id = :nodeId")
    suspend fun updateNodeContent(nodeId: Long, title: String, description: String)

    @Query("DELETE FROM knowledge_nodes WHERE id = :nodeId")
    suspend fun deleteNode(nodeId: Long)

    @Query("DELETE FROM knowledge_edges WHERE id = :edgeId")
    suspend fun deleteEdge(edgeId: Long)

    @Query("DELETE FROM knowledge_edges WHERE sourceNodeId = :nodeId OR targetNodeId = :nodeId")
    suspend fun deleteEdgesForNode(nodeId: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY pageNumber ASC")
    fun observeBookmarksForBook(bookId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAllBookmarks(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmark(bookmarkId: Long)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId AND pageNumber = :pageNumber")
    suspend fun deleteBookmarkAtPage(bookId: Long, pageNumber: Int)
}

@Dao
interface BookQuestionDao {
    @Query("SELECT * FROM book_questions WHERE bookId = :bookId ORDER BY createdAt DESC")
    fun observeQuestionsForBook(bookId: Long): Flow<List<BookQuestionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestion(question: BookQuestionEntity): Long

    @Query("DELETE FROM book_questions WHERE bookId = :bookId")
    suspend fun clearQuestionsForBook(bookId: Long)
}
