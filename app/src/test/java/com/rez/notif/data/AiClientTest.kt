package com.rez.notif.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiClientTest {
    @Test fun escapesSpecialCharacters() {
        assertEquals("a\\\"b\\\\c\\nd", AiClient.escape("a\"b\\c\nd"))
    }

    @Test fun buildsAnOpenAiCompatibleRequest() {
        val body = AiClient.requestBody("gpt-4o-mini", listOf(AiClient.Msg("system", "سلام"), AiClient.Msg("user", "فردا \"جلسه\" دارم")), 200)
        assertTrue(body.contains("\"model\":\"gpt-4o-mini\""))
        assertTrue(body.contains("\"role\":\"system\",\"content\":\"سلام\""))
        assertTrue(body.contains("\"content\":\"فردا \\\"جلسه\\\" دارم\""))
        assertTrue(body.contains("\"max_tokens\":200"))
    }

    @Test fun readsTheAnswerText() {
        val resp = """{"id":"x","object":"chat.completion","choices":[{"index":0,"message":{"role":"assistant","reasoning_content":"thinking","content":"خط اول\nخط \"دوم\" \\ok"},"finish_reason":"stop"}]}"""
        assertEquals("خط اول\nخط \"دوم\" \\ok", AiClient.extractContent(resp))
        // Reasoning models may put an empty reasoning under another key first: the real content is read.
        val resp2 = """{"choices":[{"message":{"reasoning":"...","content":"جواب"}}]}"""
        assertEquals("جواب", AiClient.extractContent(resp2))
        assertNull(AiClient.extractContent("""{"choices":[{"message":{"content":null}}]}"""))
        assertNull(AiClient.extractContent("not json"))
    }

    @Test fun unescapesUnicode() {
        assertEquals("سلام", AiClient.unescape("\\u0633\\u0644\\u0627\\u0645"))
    }

    @Test fun fixesTypedAddressesIncludingAban() {
        // Aban AI: any way of pasting aban.ai ends at its OpenAI-compatible API root.
        assertEquals("https://api.aban.ai/v1", AiClient.normalizeBase("https://api.aban.ai/v1"))
        assertEquals("https://api.aban.ai/v1", AiClient.normalizeBase("https://api.aban.ai/v1/"))
        assertEquals("https://api.aban.ai/v1", AiClient.normalizeBase("https://api.aban.ai/v1/chat/completions"))
        assertEquals("https://api.aban.ai/v1", AiClient.normalizeBase("api.aban.ai"))
        assertEquals("https://api.aban.ai/v1", AiClient.normalizeBase("https://aban.ai/developers"))
        assertEquals("https://api.aban.ai/v1", AiClient.normalizeBase("  https://api.aban.ai  "))
        // OpenAI and other compatible providers.
        assertEquals("https://api.openai.com/v1", AiClient.normalizeBase(""))
        assertEquals("https://api.openai.com/v1", AiClient.normalizeBase("https://api.openai.com/v1/chat/completions"))
        assertEquals("https://openrouter.ai/api/v1", AiClient.normalizeBase("https://openrouter.ai/api/v1/"))
        assertEquals("https://example.com/v1", AiClient.normalizeBase("example.com/v1"))
        assertTrue(AiClient.isAban("https://api.aban.ai/v1"))
        assertTrue(!AiClient.isAban("https://api.openai.com/v1"))
        assertTrue(AiClient.isOpenAi("https://api.openai.com/v1"))
    }

    @Test fun retryBodyUsesTheNewFields() {
        val body = AiClient.requestBody("gpt-5.4-nano", listOf(AiClient.Msg("user", "سلام")), 50, tokenField = "max_completion_tokens", withTemperature = false)
        assertTrue(body.contains("\"max_completion_tokens\":50"))
        assertTrue(!body.contains("max_tokens"))
        assertTrue(!body.contains("temperature"))
    }

    @Test fun explainsFailures() {
        assertEquals(AiClient.Problem.AUTH, AiClient.problemOf(401, "unauthorized"))
        assertEquals(AiClient.Problem.AUTH, AiClient.problemOf(403, "forbidden"))
        assertEquals(AiClient.Problem.NOT_FOUND, AiClient.problemOf(404, "model not found"))
        assertEquals(AiClient.Problem.RATE, AiClient.problemOf(429, "too many requests"))
        assertEquals(AiClient.Problem.RATE, AiClient.problemOf(402, "insufficient credit"))
        assertEquals(AiClient.Problem.SERVER, AiClient.problemOf(502, "bad gateway"))
        assertEquals(AiClient.Problem.BAD_REQUEST, AiClient.problemOf(400, "bad request"))
        assertEquals(AiClient.Problem.EMPTY_ANSWER, AiClient.problemOf(200, "{}"))
        // Blank key never touches the network.
        val r = AiClient.check("https://api.aban.ai/v1", "  ", "aban-1.6")
        assertTrue(!r.ok)
        assertEquals(AiClient.Problem.EMPTY, r.problem)
    }
}
