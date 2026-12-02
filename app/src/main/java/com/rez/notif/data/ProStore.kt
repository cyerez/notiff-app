package com.rez.notif.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rez.notif.classify.Pro

/** The Pro unlock on this phone: the chosen Google account email and its code (checked again on every start). */
object ProStore {
    private const val FILE = "pro"

    var isPro: Boolean by mutableStateOf(false)
        private set
    var email: String by mutableStateOf("")
        private set
    /** A license key entered in Settings (works without an email). */
    var license: String by mutableStateOf("")
        private set

    /** Saves a license key when it is valid. Returns true on success. */
    fun enterLicense(context: Context, key: String): Boolean {
        if (!Pro.verifyLicense(key)) return false
        val k = key.filter { !it.isWhitespace() }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("license", k).apply()
        license = k
        isPro = true
        return true
    }

    fun load(context: Context) {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        email = sp.getString("email", "").orEmpty()
        license = sp.getString("license", "").orEmpty()
        isPro = Pro.verify(email, sp.getString("code", "").orEmpty()) || Pro.verifyLicense(license)
    }

    fun setEmail(context: Context, value: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("email", value.trim()).apply()
        email = value.trim()
    }

    /** Saves the code when it fits the email. Returns true on success. */
    fun unlock(context: Context, code: String): Boolean {
        if (!Pro.verify(email, code)) return false
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("code", code.filter { !it.isWhitespace() }).apply()
        isPro = true
        return true
    }
}
