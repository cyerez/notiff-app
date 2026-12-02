package com.rez.notif.classify

import java.security.KeyFactory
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
