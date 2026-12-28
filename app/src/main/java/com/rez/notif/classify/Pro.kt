package com.rez.notif.classify

import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * "شاخ گاو حرفه‌ای" (Pro). Unlocked with a code made for the user's Google account email: the code is an
 * ECDSA P-256 signature of that email, made by the developer with tools/pro-code.js and a private key that is
 * never in this repo. The app only holds the public key, so it can check a code offline but nobody can make one.
 * Pure Kotlin, tested.
 */
object Pro {
    private const val PUBLIC_KEY =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1bcZP4EShZX0kFYXXDGLFgz2cOM5l1z/D0uqTpoT1tHnrCXLuloact8V4DtL1ct1gV8D6Q8rjiUVnK7yQbzIlg=="

    fun message(email: String): String = "shakhegav-pro:v1:" + email.trim().lowercase()

    /**
     * A license key, not tied to an email: "SGPRO-<id>-<signature>". The id (letters and digits) names who it was
     * given to (e.g. "REZA01"); the signature is made with the same private key (tools/pro-code.js --license).
     */
    fun verifyLicense(key: String): Boolean {
        val k = key.filter { !it.isWhitespace() }
        val m = LICENSE.matchEntire(k) ?: return false
        return check("shakhegav-pro:license:v1:" + m.groupValues[1].uppercase(), m.groupValues[2])
    }

    /** The id part of a valid license, for showing it. */
    fun licenseId(key: String): String? = LICENSE.matchEntire(key.filter { !it.isWhitespace() })?.groupValues?.get(1)?.uppercase()

    private val LICENSE = Regex("(?i)SGPRO-([A-Z0-9]{2,20})-([A-Za-z0-9_-]{80,90})")

    private fun check(msg: String, code: String): Boolean = runCatching {
        val raw = Base64.getUrlDecoder().decode(code.trimEnd('='))
        if (raw.size != 64) return false
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)))
        Signature.getInstance("SHA256withECDSA").run { initVerify(key); update(msg.toByteArray(Charsets.UTF_8)); verify(der(raw)) }
    }.getOrDefault(false)

    /** True when [code] (base64url of the 64-byte r||s signature; spaces and line breaks are ignored) fits [email]. */
    fun verify(email: String, code: String): Boolean = runCatching {
        if (email.isBlank()) return false
        val raw = Base64.getUrlDecoder().decode(code.filter { !it.isWhitespace() }.trimEnd('='))
        if (raw.size != 64) return false
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update(message(email).toByteArray(Charsets.UTF_8))
            verify(der(raw))
        }
    }.getOrDefault(false)

    /** r||s (32 + 32 bytes) to the DER form Java wants. */
    private fun der(raw: ByteArray): ByteArray {
        fun int(b: ByteArray): ByteArray {
            var v = b.dropWhile { it == 0.toByte() }.toByteArray()
            if (v.isEmpty()) v = byteArrayOf(0)
            if (v[0] < 0) v = byteArrayOf(0) + v
            return byteArrayOf(0x02, v.size.toByte()) + v
        }
        val body = int(raw.copyOfRange(0, 32)) + int(raw.copyOfRange(32, 64))
        return byteArrayOf(0x30, body.size.toByte()) + body
    }

    // ---------- secret one-time codes (the maker's own codes, typed in the hidden place) ----------

    /** Salt of the secret-code hashes. The codes themselves are NOT in the app: only their SHA-256, so nobody can read them out of the APK. */
    private const val SECRET_SALT = "shakhegav-pro:secret:v1:"

    /** Ten unique codes "GAU-XXXX-XXXX-XXXX-XXXX" as "P01".."P10" -> salted SHA-256 hex of SALT + id + ":" + code (letters and digits only, upper case). */
    internal val SECRET_CODES: List<Pair<String, String>> = listOf(
        "P01" to "d6961e4bc3cec8eac904631ba28d35800b2302774dd09be92133d5a9bbb42f62",
        "P02" to "75adb4597e158b076942f7904695269524317b36ce6645b5c5ecb7b11b0c9514",
        "P03" to "53ad4b9ef204b856f60c367b10b890ce2de5b930192797528ae9affc3eae2b7f",
        "P04" to "256ae4983c90d0e44ce1f4ce0d3189903e304da38536eb99d0020f5e5e5185d9",
        "P05" to "720fbf35b9a3cc616f79a6bdc6df998e96b68980bd11ce6cafebc3f7a5f8b7e9",
        "P06" to "627da45283717fc621379563ac100877e3f6f0617ffa044a371fa79b5cb9131b",
        "P07" to "11c28860a55dd84142bc4168a8bdce59fe21f73c1e195d8f8ca5e5237ab6095c",
        "P08" to "a6c157eab73eec949631ccc016f3de4214ba1502c67f19805b5cd8bdc5804946",
        "P09" to "1c6074c32813c411805f1335373b8b845804e9d1bec6b7aa394dc45393c86571",
        "P10" to "79b737e8b9935cabda57d04792f67eb726a12fde5c8c757743d548e0d6b12675",
    )

    /** Upper case, letters and digits only: "gau-gb9d …" and "GAU GB9D …" are the same code. */
    fun normalizeSecret(code: String): String = code.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }

    internal fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    /** The id of the matching code in [list], or null. Separated from [SECRET_CODES] so tests can use a made-up code. */
    internal fun secretMatches(code: String, list: List<Pair<String, String>>): String? {
        val norm = normalizeSecret(code)
        if (norm.length < 12) return null
        return list.firstOrNull { (id, hash) -> sha256Hex(SECRET_SALT + id + ":" + norm) == hash }?.first
    }

    /** The id ("P01".."P10") when [code] is one of the secret codes; null otherwise. */
    fun secretId(code: String): String? = secretMatches(code, SECRET_CODES)

    fun verifySecret(code: String): Boolean = secretId(code) != null

    /** Counts quick taps on a hidden spot: true on the [needed]-th tap when they came within [windowMs] of each other. */
    class TapCounter(private val needed: Int = 7, private val windowMs: Long = 3000L) {
        private var count = 0
        private var first = 0L
        fun tap(now: Long): Boolean {
            if (count == 0 || now - first > windowMs) { first = now; count = 0 }
            count++
            if (count >= needed) { count = 0; first = 0; return true }
            return false
        }
    }

    /** What Pro gives. [ready]: built already (the rest are coming). */
    enum class Feature(val title: String, val hint: String, val ready: Boolean) {
        THEMES("تم‌ها و ویجت‌های ویژه", "آبی شب، سایبرپانک، استیم‌پانک، رترو و دشت جیبلی", true),
        AUTO_BACKUP("پشتیبان خودکار هفتگی", "رمزدار، در گوگل درایو یا هر جای دیگه", true),
        PARTNER("اشتراک با پارتنر", "خرج و برنامه‌ها رو با همسر یا هم‌خونه شریک شو", true),
        REPORTS("گزارش‌های پیشرفته", "نمودار ماه‌به‌ماه، مقایسه و پیش‌بینی آخر ماه", false),
        GOALS("قلک و بودجه‌ی نامحدود", "چند هدف و بودجه هم‌زمان", false),
        EXPORT("خروجی PDF و Excel ماهانه", "با نمودار، برای حسابداری", false),
        ALERTS("هشدار هوشمند خرج", "«این هفته ۴۰٪ بیشتر از معمول خرج کردی»", false),
        DONG("دنگ پیشرفته", "چند ارز برای سفر خارجی", false),
        FUN("شوخی‌ها و مناسبت‌های بیشتر", "و صدای گاو!", false),
    }
}
