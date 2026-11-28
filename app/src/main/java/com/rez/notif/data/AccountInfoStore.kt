package com.rez.notif.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rez.notif.classify.AccountInfo
import com.rez.notif.security.Sealed

/** Card details the user saved for each ledger account, kept locked by the phone's keystore. */
object AccountInfoStore {
    private const val FILE = "accounts"
    private const val ALIAS = "account_info"

    var all: Map<String, AccountInfo> by mutableStateOf(emptyMap())
        private set

    fun load(context: Context) {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        all = sp.all.mapNotNull { (k, v) -> (v as? String)?.let { s -> Sealed.open(ALIAS, s)?.let { k to AccountInfo.decode(it) } } }.toMap()
    }

    fun save(context: Context, account: String, info: AccountInfo) {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (info.isEmpty) sp.edit().remove(account).apply() else sp.edit().putString(account, Sealed.seal(ALIAS, AccountInfo.encode(info))).apply()
        all = if (info.isEmpty) all - account else all + (account to info)
    }
}
