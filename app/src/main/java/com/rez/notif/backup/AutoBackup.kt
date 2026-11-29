package com.rez.notif.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.rez.notif.NotifApp
import com.rez.notif.data.ProStore

/**
 * Pro: a password-locked backup written every week to one file the user picked once (Google Drive or anywhere
 * the phone's file picker offers). It runs when the app is opened and a week has passed. The backup password is
 * kept locked by the phone's keystore. The password wallet is left out (it needs a fingerprint); the manual
 * backup still has it.
 */
object AutoBackup {
    private const val FILE = "auto_backup"
    private const val ALIAS = "auto_backup_pass"
    private const val WEEK = 7L * 86_400_000L

    data class State(val on: Boolean, val uri: String, val last: Long, val error: String?)

    fun state(context: Context): State {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return State(sp.getString("uri", null) != null && sp.getString("pass", null) != null, sp.getString("uri", "").orEmpty(), sp.getLong("last", 0), sp.getString("error", null))
    }

    /** Turns it on for [uri] (kept readable/writable across restarts) with [password]. */
    fun enable(context: Context, uri: Uri, password: CharArray) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("uri", uri.toString())
            .putString("pass", com.rez.notif.security.Sealed.seal(ALIAS, String(password)))
            .putLong("last", 0)
            .remove("error")
            .apply()
    }

    fun disable(context: Context) {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        sp.getString("uri", null)?.let { u ->
            runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(u), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        sp.edit().clear().apply()
    }

    /** Backs up when Pro, on, and a week has passed (or [force]). Blocking: call off the main thread. Returns true when written. */
    suspend fun runIfDue(context: Context, force: Boolean = false): Boolean {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val uri = sp.getString("uri", null) ?: return false
        val sealed = sp.getString("pass", null) ?: return false
        if (!ProStore.isPro) return false
        val now = System.currentTimeMillis()
        if (!force && now - sp.getLong("last", 0) < WEEK) return false
        return try {
            val pass = com.rez.notif.security.Sealed.open(ALIAS, sealed) ?: error("password lost")
            NotifApp.repo(context).exportBackup(Uri.parse(uri), pass.toCharArray(), includeWallet = false)
            sp.edit().putLong("last", now).remove("error").apply()
            true
        } catch (e: Exception) {
            sp.edit().putString("error", e.message ?: e.javaClass.simpleName).apply()
            false
        }
    }
}
