package com.example

import com.example.ai_provider.CURRENT_SCHEMA_VERSION
import com.example.ai_provider.SchemaValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SchemaValidatorTest {

    @Test
    fun `validates markdown-fenced JSON and preserves source pages`() {
        val raw = """
            ```json
            {
              "schema_version": "1.0",
              "page_number": 142,
              "summary": "The page discusses the Agricultural Revolution in the Fertile Crescent.",
              "entities": [
                {
                  "id": "event_001",
                  "name": "Agricultural Revolution",
                  "type": "historical_event",
                  "description": "Transition toward settled farming.",
                  "epistemic_status": "explicit_fact",
                  "source_pages": [142]
                }
              ],
              "events": [
                {
                  "name": "Development of agriculture",
                  "start_date": "10000 BCE",
                  "end_date": null,
                  "location": "Fertile Crescent",
                  "source_pages": [142]
                }
              ],
              "locations": [
                {
                  "name": "Fertile Crescent",
                  "latitude": 35.0,
                  "longitude": 42.0,
                  "source_pages": [142]
                },
                {
                  "name": "Invalid Island",
                  "latitude": 145.0,
                  "longitude": 0.0,
                  "source_pages": [142]
                }
              ]
            }
            ```
        """.trimIndent()

        val result = SchemaValidator.validateAnalysisJson(raw, 142, listOf(142))
        assertTrue(result.isSuccess)
        val validated = result.getOrThrow()
        assertEquals(CURRENT_SCHEMA_VERSION, validated.payload.schemaVersion)
        assertEquals(142, validated.payload.pageNumber)
        assertEquals(1, validated.payload.entities.size)
        assertEquals(listOf(142), validated.payload.entities.first().sourcePages)

        // Valid coordinates preserved, out-of-range coordinates dropped rather than plotted
        val validLoc = validated.payload.locations.first { it.name == "Fertile Crescent" }
        assertEquals(35.0, validLoc.latitude!!, 0.001)
        val invalidLoc = validated.payload.locations.first { it.name == "Invalid Island" }
        assertNull(invalidLoc.latitude)
        assertNull(invalidLoc.longitude)
        assertTrue(validated.warnings.any { it.contains("Dropped invalid") })
        assertTrue(validated.payload.visualizationRecommendations.isNotEmpty())
    }

    @Test
    fun `rejects non-JSON responses gracefully`() {
        val result = SchemaValidator.validateAnalysisJson("Not JSON at all", 10, listOf(10))
        assertTrue(result.isFailure)
    }

    @Test
    fun `parses Ask the Book JSON and filters invalid page citations`() {
        val raw = """{"answer":"See [p. 14] for details.","cited_pages":[14, 999],"epistemic_note":"Explicit source."}"""
        val response = SchemaValidator.parseAskBookResponse(raw, listOf(14, 15))
        assertEquals("See [p. 14] for details.", response.answer)
        assertEquals(listOf(14), response.citedPages)
    }
}
