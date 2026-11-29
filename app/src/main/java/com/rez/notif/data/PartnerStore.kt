package com.rez.notif.data

import android.content.Context
import com.rez.notif.classify.PartnerShare
import com.rez.notif.security.Sealed

/** The partner's last summary on this phone (kept locked by the keystore), and my name for files I send. */
object PartnerStore {
    private const val FILE = "partner"
    private const val ALIAS = "partner_snapshot"

    fun myName(context: Context): String = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("my_name", "").orEmpty()

    fun setMyName(context: Context, name: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("my_name", name.trim()).apply()
    }

    fun partner(context: Context): PartnerShare.Snapshot? {
        val sealed = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("snapshot", null) ?: return null
        return Sealed.open(ALIAS, sealed)?.let { PartnerShare.decode(it) }
    }

    fun savePartner(context: Context, s: PartnerShare.Snapshot) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("snapshot", Sealed.seal(ALIAS, PartnerShare.encode(s))).apply()
    }

    fun forget(context: Context) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().remove("snapshot").apply()
    }
}
