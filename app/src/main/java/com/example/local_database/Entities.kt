package com.example.local_database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val author: String,
    val fileUri: String,
    val thumbnailPath: String? = null,
    val totalPages: Int,
    val lastReadPage: Int = 1,
    val readingProgress: Float = 0f,
    val importedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "page_text_cache",
    primaryKeys = ["bookId", "pageNumber"],
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class PageTextCacheEntity(
    val bookId: Long,
    val pageNumber: Int,
    val extractedText: String,
    val paragraphsJson: String,
    val extractedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "page_analyses",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId"), Index("pageNumber")]
)
data class PageAnalysisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Long,
    val pageNumber: Int,
    val pageRangeLabel: String,
    val extractedText: String,
    val analysisJson: String,
    val schemaVersion: String = "1.0",
    val modelUsed: String = "",
    val providerType: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "visual_boards",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class VisualBoardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Long,
    val title: String,
    val visualizationType: String,
    val boardJson: String,
    val sourcePagesLabel: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "knowledge_nodes",
    foreignKeys = [
        ForeignKey(
            entity = VisualBoardEntity::class,
            parentColumns = ["id"],
            childColumns = ["boardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("boardId")]
)
data class KnowledgeNodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val boardId: Long,
    val externalId: String,
    val title: String,
    val type: String,
    val description: String,
    val epistemicStatus: String = "explicit_fact",
    val sourcePages: String, // comma-separated page numbers
    val posX: Float = 120f,
    val posY: Float = 120f,
    val isManualNote: Boolean = false
)

@Entity(
    tableName = "knowledge_edges",
    foreignKeys = [
        ForeignKey(
            entity = VisualBoardEntity::class,
            parentColumns = ["id"],
            childColumns = ["boardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("boardId")]
)
data class KnowledgeEdgeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val boardId: Long,
    val sourceNodeId: Long,
    val targetNodeId: Long,
    val relationship: String,
    val evidence: String,
    val isInferred: Boolean = false
)

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Long,
    val pageNumber: Int,
    val note: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "book_questions",
    foreignKeys = [
        ForeignKey(
            entity = BookEntity::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("bookId")]
)
data class BookQuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val bookId: Long,
    val question: String,
    val answer: String,
    val citedPages: String, // comma-separated page numbers
    val modelUsed: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
