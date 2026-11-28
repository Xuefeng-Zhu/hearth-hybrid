package com.frankzhu.hearthhybrid.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactorVectorsTest {
    private fun loadResourceText(name: String): String {
        val stream = checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing test resource: $name (run android/scripts/sync-shared-vectors.sh)"
        }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun allSharedRedactionTestVectorsPass() {
        val root = JSONObject(loadResourceText("redaction-test-vectors.json"))
        val vectors = root.getJSONArray("vectors")
        assertTrue("Expected at least 8 shared redaction vectors", vectors.length() >= 8)

        for (i in 0 until vectors.length()) {
            val vec = vectors.getJSONObject(i)
            val id = vec.getString("id")
            val input = vec.getString("input")
            val expectedRedacted = vec.getString("expected_redacted")
            val expectedMappingJson = vec.getJSONObject("expected_mapping")

            val expectedMapping = linkedMapOf<String, String>()
            val keys = expectedMappingJson.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                expectedMapping[key] = expectedMappingJson.getString(key)
            }

            val result = Redactor.redact(input)
            assertEquals("$id: redacted text mismatch", expectedRedacted, result.redacted)
            assertEquals("$id: mapping mismatch", expectedMapping, result.mapping)

            // Round-trip restoration must exactly recover the original input
            val restored = Redactor.reinsert(result.redacted, result.mapping)
            assertEquals("$id: round-trip reinsert mismatch", input, restored)
        }
    }

    @Test
    fun reinsertLeavesUnknownPlaceholdersUntouchedAndHandlesDollarSigns() {
        val mapping = mapOf(
            "[PERSON_1]" to "Maya Chen",
            "[MONEY_1]" to "$1,250.00",
        )
        val cloudReply = "Reminder for [PERSON_1]: budget [MONEY_1] and confirm [UNKNOWN_9]."
        val restored = Redactor.reinsert(cloudReply, mapping)
        assertEquals(
            "Reminder for Maya Chen: budget $1,250.00 and confirm [UNKNOWN_9].",
            restored,
        )
    }
}
