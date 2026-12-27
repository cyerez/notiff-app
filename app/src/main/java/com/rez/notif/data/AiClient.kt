package com.rez.notif.data

import java.net.HttpURLConnection
import java.net.URL

/**
 * Pro: a small client for an OpenAI-compatible chat completions API (the user's own key, set in Settings / the
 * assistant's AI settings). It is only called when the user turns the AI on; nothing is sent otherwise. The work
 * assistant uses it for the onboarding interview, smarter task capture and polishing the draft work report.
 *
 * Request building and response reading are plain Kotlin (unit-tested); the HTTP call is standard Java networking.
 */
object AiClient {
    class AiError(message: String) : Exception(message)

    data class Msg(val role: String, val text: String)

    fun escape(s: String): String = buildString(s.length + 16) {
        for (c in s) when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c < ' ') append(String.format("\\u%04x", c.code)) else append(c)
        }
    }

    fun requestBody(model: String, messages: List<Msg>, maxTokens: Int = 400, temperature: Double = 0.3): String {
        val msgs = messages.joinToString(",") { """{"role":"${escape(it.role)}","content":"${escape(it.text)}"}""" }
        return """{"model":"${escape(model)}","messages":[$msgs],"max_tokens":$maxTokens,"temperature":$temperature}"""
    }

    /** The text of choices[0].message.content, unescaped; null when the body has none. */
    fun extractContent(body: String): String? {
        val m = Regex("\"content\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(body) ?: return null
        return unescape(m.groupValues[1])
    }

    fun unescape(s: String): String = buildString(s.length) {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\' || i + 1 >= s.length) { append(c); i++; continue }
            val n = s[i + 1]
            when (n) {
                'n' -> append('\n')
                'r' -> append('\r')
                't' -> append('\t')
                'b' -> append('\b')
                'f' -> append('\u000C')
                '"' -> append('"')
                '\\' -> append('\\')
                '/' -> append('/')
                'u' -> {
                    val hex = s.substring(i + 2, minOf(i + 6, s.length))
                    val code = hex.toIntOrNull(16)
                    if (code != null) { append(code.toChar()); i += 4 } else append("\\u")
                }
                else -> append(n)
            }
            i += 2
        }
    }

    /** Sends the chat and returns the assistant's text. Blocking: call off the main thread. Throws [AiError]. */
    fun chat(baseUrl: String, apiKey: String, model: String, messages: List<Msg>, maxTokens: Int = 400): String {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) throw AiError("no base url")
        val url = URL(base + "/chat/completions")
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 45_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim())
            conn.outputStream.use { it.write(requestBody(model, messages, maxTokens).toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw AiError("HTTP $code: " + text.take(200))
            return extractContent(text)?.trim() ?: throw AiError("empty answer")
        } finally {
            conn.disconnect()
        }
    }
}
