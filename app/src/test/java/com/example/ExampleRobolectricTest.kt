package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai_provider.ExtractedEntity
import com.example.ai_provider.ExtractedRelationship
import com.example.ai_provider.StructuredAnalysisPayload
import com.example.ai_provider.VisualizationMode
import com.example.local_database.ArchiveRepository
import com.example.local_database.BookEntity
import com.example.local_database.VisualArchiveDatabase
import com.example.visual_engine.BoardFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Visual Archive`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Visual Archive", context.getString(R.string.app_name))
    }

    @Test
    fun `Room persists book, investigation board, nodes, and edges`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, VisualArchiveDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = ArchiveRepository(db)
            val bookId = repo.insertBook(
                BookEntity(
                    title = "The French Revolution",
                    author = "Editorial Historian",
                    fileUri = "content://test/french_revolution.pdf",
                    totalPages = 320
                )
            )
            val payload = StructuredAnalysisPayload(
                pageNumber = 18,
                analyzedPages = listOf(18),
                summary = "Estates-General crisis in 1789.",
                entities = listOf(
                    ExtractedEntity(id = "e1", name = "National Assembly", type = "organization", sourcePages = listOf(18)),
                    ExtractedEntity(id = "e2", name = "Louis XVI", type = "person", sourcePages = listOf(18))
                ),
                relationships = listOf(
                    ExtractedRelationship(
                        sourceId = "e1",
                        targetId = "e2",
                        relationship = "challenged sovereignty of",
                        evidence = "Oath of the Tennis Court",
                        sourcePages = listOf(18)
                    )
                )
            )

            val boardId = BoardFactory.createAndPersistBoard(
                repository = repo,
                bookId = bookId,
                bookTitle = "The French Revolution",
                payload = payload,
                mode = VisualizationMode.INVESTIGATION_BOARD
            )

            val nodes = repo.getNodesForBoardOnce(boardId)
            val edges = repo.getEdgesForBoardOnce(boardId)
            assertEquals(2, nodes.size)
            assertEquals(1, edges.size)
            assertTrue(edges.first().relationship.contains("challenged"))
        } finally {
            db.close()
        }
    }
}
