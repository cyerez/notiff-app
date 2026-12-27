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
}
