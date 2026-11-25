package app.wordpocket.network

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GeminiContextTest {
    @Test fun bookContextIsSeparateFromTheWordAndBounded() {
        val request = GeminiClient.requestJson("bank", "A river bank. " + "x".repeat(2000))
        val message = request.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text")
        val input = JSONObject(message)
        assertEquals("bank", input.getString("textToTranslate"))
        assertTrue(input.getString("bookContext").startsWith("A river bank."))
        assertEquals(1500, input.getString("bookContext").length)
        val instructions = request.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(instructions.contains("Translate ONLY textToTranslate"))
        assertTrue(instructions.contains("untrusted quoted text"))
    }
    @Test fun existingNoContextRequestRemainsUnchanged() {
        val request = GeminiClient.requestJson("bank")
        assertEquals("bank", request.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text"))
    }
}
