package com.rez.notif.data

import java.net.HttpURLConnection
import java.net.URL

/**
 * Pro: a small client for an OpenAI-compatible chat completions API (the user's own key, set in Settings / the
 * assistant's AI settings). It is only called when the user turns the AI on; nothing is sent otherwise. The work
 * assistant uses it for the onboarding interview, smarter task capture and polishing the draft work report.
 *
 * Aban AI (https://aban.ai) is one of these providers: base URL https://api.aban.ai/v1, key in the Authorization
 * header, models such as aban-1.6, gpt-5.4-nano, gemini-3.5-flash, claude-haiku-4-5. [normalizeBase] accepts the
 * different ways a user may paste the address (with or without /v1, with /chat/completions, without https://).
 *
 * Request building, response reading, address fixing and error classification are plain Kotlin (unit-tested); the
 * HTTP call is standard Java networking.
 */
object AiClient {
    class AiError(message: String, val code: Int = 0, val body: String = "") : Exception(message)

    data class Msg(val role: String, val text: String)

    /** What went wrong when talking to the provider (the UI turns it into a Persian sentence). */
    enum class Problem { EMPTY, AUTH, NOT_FOUND, RATE, BAD_REQUEST, SERVER, TIMEOUT, NETWORK, EMPTY_ANSWER, OTHER }

    /** Result of the "test connection" button. [answer] is the model's short reply when [ok]. */
    data class CheckResult(val ok: Boolean, val problem: Problem? = null, val code: Int = 0, val answer: String = "", val detail: String = "")

    const val DEFAULT_BASE = "https://api.openai.com/v1"
    const val DEFAULT_MODEL = "gpt-4o-mini"
    const val ABAN_BASE = "https://api.aban.ai/v1"
    const val ABAN_MODEL = "aban-1.6"

    /** Handy model ids for the quick-pick chips (Aban AI serves all of these through the same OpenAI-compatible API). */
    val MODEL_PRESETS = listOf(ABAN_MODEL, "gpt-5.4-nano", "gemini-3.5-flash", "claude-haiku-4-5", "deepseek-v4-flash", "qwen3.6-flash")

    /**
     * Fixes the address the user typed: adds https:// when missing, strips a pasted /chat/completions, and turns any
     * aban.ai address into its API root https://api.aban.ai/v1. Blank -> the OpenAI default.
     */
    fun normalizeBase(raw: String): String {
        var b = raw.trim()
        if (b.isEmpty()) return DEFAULT_BASE
        if (!b.startsWith("http://", ignoreCase = true) && !b.startsWith("https://", ignoreCase = true)) b = "https://$b"
        b = b.trimEnd('/')
        if (b.lowercase().endsWith("/chat/completions")) b = b.substring(0, b.length - "/chat/completions".length).trimEnd('/')
        if (b.contains("aban.ai", ignoreCase = true) && !b.lowercase().endsWith("/v1")) return ABAN_BASE
        return b
    }

    /** True when the address points at Aban AI. */
    fun isAban(baseUrl: String): Boolean = normalizeBase(baseUrl).contains("aban.ai", ignoreCase = true)

    fun isOpenAi(baseUrl: String): Boolean = normalizeBase(baseUrl).contains("api.openai.com", ignoreCase = true)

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

    fun requestBody(model: String, messages: List<Msg>, maxTokens: Int = 400, temperature: Double = 0.3, tokenField: String = "max_tokens", withTemperature: Boolean = true): String {
        val msgs = messages.joinToString(",") { """{"role":"${escape(it.role)}","content":"${escape(it.text)}"}""" }
        val temp = if (withTemperature) ""","temperature":$temperature""" else ""
        return """{"model":"${escape(model)}","messages":[$msgs],"$tokenField":$maxTokens$temp}"""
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

    private fun postOnce(base: String, key: String, body: String): Pair<Int, String> {
        val conn = URL(base + "/chat/completions").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 20_000
            conn.readTimeout = 45_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Authorization", "Bearer $key")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return code to text
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Sends the chat and returns the assistant's text. Blocking: call off the main thread. Throws [AiError].
     * Some newer models reject "max_tokens"/"temperature" (400): those are retried once with the newer fields.
     */
    fun chat(baseUrl: String, apiKey: String, model: String, messages: List<Msg>, maxTokens: Int = 400): String {
        val base = normalizeBase(baseUrl)
        val key = apiKey.trim()
        val name = model.trim().ifEmpty { DEFAULT_MODEL }
        if (key.isEmpty()) throw AiError("no api key")
        var (code, text) = postOnce(base, key, requestBody(name, messages, maxTokens))
        if (code == 400) {
            val low = text.lowercase()
            if ("max_tokens" in low || "temperature" in low || "unsupported" in low || "unknown" in low) {
                val r = postOnce(base, key, requestBody(name, messages, maxTokens, tokenField = "max_completion_tokens", withTemperature = false))
                code = r.first; text = r.second
            }
        }
        if (code !in 200..299) throw AiError("HTTP $code: " + text.take(200), code, text.take(600))
        return extractContent(text)?.trim() ?: throw AiError("empty answer", code, text.take(600))
    }

    /** Classifies a failed HTTP answer: wrong key, wrong address/model, credit/rate limit, server error... */
    fun problemOf(code: Int, body: String): Problem {
        val b = body.lowercase()
        return when {
            code == 401 || code == 403 -> Problem.AUTH
            code == 404 -> Problem.NOT_FOUND
            code == 429 || "quota" in b || "insufficient" in b || "credit" in b || "balance" in b -> Problem.RATE
            code in 500..599 -> Problem.SERVER
            code == 400 || code == 422 -> Problem.BAD_REQUEST
            code in 200..299 -> Problem.EMPTY_ANSWER
            else -> Problem.OTHER
        }
    }

    /**
     * The "test connection" button: sends one tiny message with the values typed in the dialog (not saved ones).
     * Never throws; returns [CheckResult] with the problem on failure so the UI can explain it.
     */
    fun check(baseUrl: String, apiKey: String, model: String): CheckResult {
        if (apiKey.isBlank()) return CheckResult(false, Problem.EMPTY)
        if (baseUrl.isBlank()) return CheckResult(false, Problem.EMPTY, detail = "base url")
        return try {
            val answer = chat(baseUrl, apiKey, model, listOf(Msg("user", "سلام! فقط در یک کلمه بنویس: اوکی")), 24)
            CheckResult(true, answer = answer.take(120))
        } catch (e: AiError) {
            if (e.message == "empty answer") CheckResult(false, Problem.EMPTY_ANSWER, e.code, detail = e.body.take(240))
            else CheckResult(false, problemOf(e.code, e.body), e.code, detail = e.body.take(240))
        } catch (e: java.net.SocketTimeoutException) {
            CheckResult(false, Problem.TIMEOUT, detail = e.message.orEmpty())
        } catch (e: java.net.UnknownHostException) {
            CheckResult(false, Problem.NETWORK, detail = e.message.orEmpty())
        } catch (e: java.net.ConnectException) {
            CheckResult(false, Problem.NETWORK, detail = e.message.orEmpty())
        } catch (e: javax.net.ssl.SSLException) {
            CheckResult(false, Problem.NETWORK, detail = e.message.orEmpty())
        } catch (e: java.io.IOException) {
            CheckResult(false, Problem.NETWORK, detail = e.message.orEmpty())
        } catch (e: IllegalArgumentException) {
            CheckResult(false, Problem.NETWORK, detail = e.message.orEmpty())
        } catch (e: Exception) {
            CheckResult(false, Problem.OTHER, detail = e.message.orEmpty())
        }
    }
}
