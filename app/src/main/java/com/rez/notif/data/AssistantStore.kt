package com.rez.notif.data

import com.rez.notif.classify.Assistant
import com.rez.notif.classify.Records

/** The work assistant's memory on the phone: its profile (who it is, who the user is, brand and company). Stored inside the encrypted database. */
object AssistantStore {
    private const val KEY = "profile"

    fun load(db: Db): Assistant.Profile {
        val raw = db.kvGet(KEY) ?: return Assistant.Profile()
        val rows = runCatching { Records.decode(raw) }.getOrNull() ?: return Assistant.Profile()
        val p = rows.firstOrNull { it.getOrNull(0) == "profile" } ?: return Assistant.Profile()
        fun f(i: Int) = p.getOrNull(i).orEmpty()
        return Assistant.Profile(
            onboarded = f(1) == "1",
            assistantName = f(2),
            userName = f(3),
            brandName = f(4),
            brandAbout = f(5),
            companyName = f(6),
            companyRole = f(7),
            companyAbout = f(8),
            reportStyle = f(9).ifEmpty { "رسمی" },
        )
    }

    fun save(db: Db, p: Assistant.Profile) {
        db.kvPut(
            KEY,
            Records.encode(
                listOf(
                    listOf(
                        "profile", if (p.onboarded) "1" else "0", p.assistantName.trim(), p.userName.trim(), p.brandName.trim(),
                        p.brandAbout.trim(), p.companyName.trim(), p.companyRole.trim(), p.companyAbout.trim(),
                        p.reportStyle.ifBlank { "رسمی" },
                    ),
                ),
            ),
        )
    }
}
