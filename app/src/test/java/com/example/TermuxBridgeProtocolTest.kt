package com.example

import com.example.ai_provider.AnalysisRequest
import com.example.ai_provider.MockAiProvider
import com.example.termux_bridge.TermuxBridgeProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TermuxBridgeProtocolTest {

    @Test
    fun `parses OpenCode custom models payload`() {
        val json = """{"models":[{"id":"qwen2.5-7b","display_name":"Qwen 2.5 7B","provider":"opencode"}]}"""
        val models = TermuxBridgeProvider.parseModelsResponse(json)
        assertEquals(1, models.size)
        assertEquals("qwen2.5-7b", models[0].id)
        assertEquals("Qwen 2.5 7B", models[0].displayName)
    }

    @Test
    fun `parses OpenAI-compatible models payload`() {
        val json = """{"object":"list","data":[{"id":"llama-3.1-local","owned_by":"ollama"}]}"""
        val models = TermuxBridgeProvider.parseModelsResponse(json)
        assertEquals(1, models.size)
        assertEquals("llama-3.1-local", models[0].id)
    }

    @Test
    fun `parses SSE streaming chunks for OpenAI and OpenCode formats`() {
        val openAiLine = """data: {"choices":[{"delta":{"content":"Hello "}}]}"""
        val openCodeLine = """data: {"delta":"world"}"""
        assertEquals("Hello ", TermuxBridgeProvider.parseSseLineDelta(openAiLine))
        assertEquals("world", TermuxBridgeProvider.parseSseLineDelta(openCodeLine))
        assertEquals(null, TermuxBridgeProvider.parseSseLineDelta("data: [DONE]"))
        assertEquals(
            "opencode timed out",
            TermuxBridgeProvider.parseSseLineError("""data: {"error":"opencode timed out"}""")
        )
        assertEquals(null, TermuxBridgeProvider.parseSseLineError(openCodeLine))
    }

    @Test
    fun `error formatting never exposes bearer tokens`() {
        val msg = TermuxBridgeProvider.formatHttpFailure(401)
        assertTrue(msg.contains("401"))
        assertFalse(msg.contains("secret_token"))
    }

    @Test
    fun `MockAiProvider extracts grounded entities and dates from submitted passage`() = runTest {
        val provider = MockAiProvider()
        val passage = """
            In 1789, Maximilien Robespierre and the National Assembly met in Paris.
            Because fiscal collapse worsened across France, popular unrest led to the Storming of the Bastille.
        """.trimIndent()

        val result = provider.analyzeSelection(
            AnalysisRequest(
                bookTitle = "History of France",
                bookAuthor = "Archivist",
                pageNumber = 42,
                analyzedPages = listOf(42),
                selectedText = passage,
                modelId = "mock-extractive-v1"
            )
        )
        assertTrue(result.isSuccess)
        val payload = result.getOrThrow().payload
        assertEquals(42, payload.pageNumber)
        assertTrue(payload.entities.isNotEmpty())
        assertTrue(payload.events.any { it.startDate == "1789" })
        assertTrue(payload.causalChains.isNotEmpty())
        // Mock provider never fabricates coordinates
        assertTrue(payload.locations.all { it.latitude == null && it.longitude == null })
    }
}
