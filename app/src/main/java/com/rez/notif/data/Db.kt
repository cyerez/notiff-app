package com.rez.notif.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import com.rez.notif.security.DbKey
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper
import java.io.File

/**
 * Encrypted SQLite storage on the phone (SQLCipher, AES-256). No internet, nothing leaves the device.
 * The key is random, made on this phone and wrapped by the hardware keystore (see DbKey).
 * Use [Db.open]; it also moves data from the old unencrypted file (v0.1 to v0.4) once.
 */
class Db private constructor(
    context: Context,
    private val file: File,
    /** Hex key, or "" when running unencrypted because the move failed (data is never thrown away for this). */
    private val key: String,
) : SQLiteOpenHelper(context, file.name, key.toByteArray(Charsets.US_ASCII), null, VERSION, 0, null, null, false) {

    val encrypted: Boolean get() = key.isNotEmpty()

    companion object {
        const val VERSION = 14
        private const val PLAIN = "notif.db"
        private const val SECURE = "notif-secure.db"

        fun open(context: Context): Db {
            System.loadLibrary("sqlcipher")
            val plain = context.getDatabasePath(PLAIN)
            val secure = context.getDatabasePath(SECURE)
            val key = DbKey.get(context)
            if (key == null) {
                // The phone lost the wrapping key (very rare). Keep the old file aside and start fresh.
                if (secure.exists()) secure.renameTo(File(secure.path + ".locked-" + System.currentTimeMillis()))
                return if (plain.exists()) Db(context, plain, "") else Db(context, secure, DbKey.get(context) ?: "")
            }
            if (plain.exists() && !secure.exists()) {
                val moved = runCatching { encryptFile(plain, secure, key) }.isSuccess
                if (!moved) {
                    secure.delete()
                    return Db(context, plain, "")
                }
                deleteWithSidecars(plain)
            }
            return Db(context, secure, key)
        }

        /** Copies an unencrypted database into a new encrypted one and checks nothing was lost. */
        private fun encryptFile(source: File, target: File, key: String) {
            val tmp = File(target.path + ".tmp")
            deleteWithSidecars(tmp)
            SQLiteDatabase.openDatabase(source.path, "", null, SQLiteDatabase.OPEN_READWRITE, null, null).use { db ->
                val version = db.version
                db.execSQL("ATTACH DATABASE ? AS enc KEY ?", arrayOf<Any>(tmp.path, key))
                db.rawQuery("SELECT sqlcipher_export('enc')", null).use { it.moveToFirst() }
                db.execSQL("PRAGMA enc.user_version = $version")
                db.execSQL("DETACH DATABASE enc")
            }
            val before = countItems(source, "")
            val after = countItems(tmp, key)
            check(before == after) { "row count changed: $before -> $after" }
            deleteWithSidecars(target)
            check(tmp.renameTo(target)) { "rename failed" }
        }

        private fun countItems(f: File, key: String): Long =
            SQLiteDatabase.openDatabase(f.path, key, null, SQLiteDatabase.OPEN_READONLY, null, null).use { db ->
                db.rawQuery("SELECT COUNT(*) FROM items", null).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            }

        private fun deleteWithSidecars(f: File) {
            listOf("", "-wal", "-shm", "-journal").forEach { File(f.path + it).delete() }
        }
    }

    /** Writes an unencrypted copy of the whole database to [target] (it is locked with the backup password right after). */
    fun snapshotTo(target: File) {
        deleteWithSidecars(target)
        val db = writableDatabase
        if (!encrypted) {
            db.execSQL("VACUUM INTO ?", arrayOf<Any>(target.absolutePath))
            return
        }
        db.execSQL("ATTACH DATABASE ? AS plain KEY ''", arrayOf<Any>(target.absolutePath))
        try {
            db.rawQuery("SELECT sqlcipher_export('plain')", null).use { it.moveToFirst() }
            db.execSQL("PRAGMA plain.user_version = ${db.version}")
        } finally {
            db.execSQL("DETACH DATABASE plain")
        }
    }

    /** Replaces everything with the unencrypted database in [source] (from a backup). */
    fun restoreFrom(source: File) {
        close()
        if (encrypted) {
            encryptFile(source, file, key)
        } else {
            deleteWithSidecars(file)
            source.copyTo(file, overwrite = true)
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                source TEXT NOT NULL,
                source_key TEXT NOT NULL UNIQUE,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                sender TEXT NOT NULL,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                sim_slot INTEGER NOT NULL DEFAULT 0,
                category TEXT NOT NULL,
                is_ad INTEGER NOT NULL DEFAULT 0,
                is_valuable INTEGER NOT NULL DEFAULT 0,
                is_starred INTEGER NOT NULL DEFAULT 0,
                is_read INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        createV2(db)
        createV3(db)
        createV4(db)
        createV5(db)
        createV6(db)
        createV7(db)
        createV8(db)
        createV9(db)
        createV10(db)
        createV11(db)
        createV12(db)
        createV13(db)
        createV14(db)
        db.execSQL("CREATE INDEX idx_items_cat_time ON items(category, timestamp DESC)")
        db.execSQL("CREATE INDEX idx_items_time ON items(timestamp DESC)")
        db.execSQL("CREATE INDEX idx_items_sender ON items(sender)")
        // What the user taught the app: "everything from this sender goes to that category".
        db.execSQL("CREATE TABLE sender_overrides (sender_key TEXT PRIMARY KEY, category TEXT NOT NULL)")
    }

    /** Version 2: chosen people, soft delete. */
    private fun createV2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE items ADD COLUMN vip_id INTEGER NOT NULL DEFAULT 0")
        // Deleted items stay as a hidden row, so a later SMS sync does not bring them back.
        db.execSQL("ALTER TABLE items ADD COLUMN is_deleted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE INDEX idx_items_vip ON items(vip_id, timestamp DESC)")
        db.execSQL("CREATE VIEW live_items AS SELECT * FROM items WHERE is_deleted = 0")
        db.execSQL("CREATE TABLE vip (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, numbers TEXT NOT NULL, created INTEGER NOT NULL)")
    }

    /** Version 3: offline password wallet. `data` is locked by the wallet's hardware key (WalletVault). */
    private fun createV3(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, kind TEXT NOT NULL, data BLOB NOT NULL, updated INTEGER NOT NULL)")
    }

    /** Version 4: the user's own rules, and "remind me later". */
    private fun createV4(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS rules (id INTEGER PRIMARY KEY AUTOINCREMENT, pos INTEGER NOT NULL, data TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS reminders (item_id INTEGER PRIMARY KEY, at INTEGER NOT NULL, repeats INTEGER NOT NULL DEFAULT 0)")
    }

    /** Version 5: bills and installments the user entered by hand (amount in toman, Persian day of month). */
    private fun createV5(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS bills (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, amount INTEGER NOT NULL, day INTEGER NOT NULL, remaining INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
    }

    /** Version 6: dong (shared costs) trips; the whole trip is one text field (see classify/Dong.kt). */
    private fun createV6(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS trips (id INTEGER PRIMARY KEY AUTOINCREMENT, data TEXT NOT NULL, updated INTEGER NOT NULL)")
    }

    /** Version 7: monthly income and spending lines (classify/Budget.kt). Amount in toman, month as Persian yyyymm. */
    private fun createV7(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS budget (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, amount INTEGER NOT NULL, income INTEGER NOT NULL, monthly INTEGER NOT NULL, month INTEGER NOT NULL, until INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
    }

    /**
     * Version 8: the ledger (classify/Ledger.kt). ledger_tags: category the user picked for one bank message.
     * ledger_learn: party ("card:4521" / "shop:...") -> category, also "__own" for the user's own cards.
     * ledger_manual: hand-entered spending/income and named gaps (rial; account as in Ledger.accountOf).
     */
    private fun createV8(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_tags (item_id INTEGER PRIMARY KEY, category TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_learn (party TEXT PRIMARY KEY, category TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_manual (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, account TEXT NOT NULL, out_rial INTEGER NOT NULL, in_rial INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL DEFAULT '')")
    }

    /** Version 9: monthly limit per category, debts/credits, cheques, savings goals (classify/Commitments.kt). Toman. */
    private fun createV9(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_limits (category TEXT PRIMARY KEY, toman INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS debts (id INTEGER PRIMARY KEY AUTOINCREMENT, person TEXT NOT NULL, toman INTEGER NOT NULL, i_owe INTEGER NOT NULL, due INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '', settled INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS cheques (id INTEGER PRIMARY KEY AUTOINCREMENT, person TEXT NOT NULL, toman INTEGER NOT NULL, due INTEGER NOT NULL, incoming INTEGER NOT NULL, number TEXT NOT NULL DEFAULT '', status TEXT NOT NULL DEFAULT 'PENDING', created INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS goals (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, target INTEGER NOT NULL, saved INTEGER NOT NULL DEFAULT 0, monthly INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
    }

    /** v10: the calendar (events, planned expenses, trips) and a start month for installments. */
    private fun createV10(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS events (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, start INTEGER NOT NULL, end_day INTEGER NOT NULL, kind TEXT NOT NULL, toman INTEGER NOT NULL DEFAULT 0, remind_at INTEGER NOT NULL DEFAULT 0, note TEXT NOT NULL DEFAULT '', trip_id INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL)")
        runCatching { db.execSQL("ALTER TABLE bills ADD COLUMN start INTEGER NOT NULL DEFAULT 0") }
    }

    /** v11: the to-do list (lists and tasks, shared between phones by uid). */
    private fun createV11(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS todo_lists (id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, name TEXT NOT NULL, color INTEGER NOT NULL, updated INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS todos (id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL UNIQUE, list_uid TEXT NOT NULL, title TEXT NOT NULL, done INTEGER NOT NULL DEFAULT 0, due INTEGER NOT NULL DEFAULT 0, remind_at INTEGER NOT NULL DEFAULT 0, toman INTEGER NOT NULL DEFAULT 0, assignee TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '', updated INTEGER NOT NULL, deleted INTEGER NOT NULL DEFAULT 0)")
    }

    /**
     * v12: the work assistant and the user's own tags.
     * assistant_kv: the assistant's memory (profile: its name, the user, personal brand, company...).
     * assistant_notes: notes and reports the assistant wrote (encrypted with the rest of the database).
     * ledger_cats: tags (categories) the user made for the ledger.
     */
    private fun createV12(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS assistant_kv (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS assistant_notes (id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, kind TEXT NOT NULL, world TEXT NOT NULL DEFAULT '', body TEXT NOT NULL, text_hash TEXT NOT NULL UNIQUE)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ledger_cats (name TEXT PRIMARY KEY, created INTEGER NOT NULL)")
    }

    /** v13: recurring tasks and priority on the to-do list (additive columns). */
    private fun createV13(db: SQLiteDatabase) {
        runCatching { db.execSQL("ALTER TABLE todos ADD COLUMN repeat TEXT NOT NULL DEFAULT ''") }
        runCatching { db.execSQL("ALTER TABLE todos ADD COLUMN priority INTEGER NOT NULL DEFAULT 0") }
    }

    /**
     * v14: detailed installments on the user's own bills (additive columns, old rows keep working):
     * total = how many installments in all (0 = forever / not detailed),
     * start_day = epoch day of the first installment (0 = unknown), note = free text.
     */
    private fun createV14(db: SQLiteDatabase) {
        runCatching { db.execSQL("ALTER TABLE bills ADD COLUMN total INTEGER NOT NULL DEFAULT 0") }
        runCatching { db.execSQL("ALTER TABLE bills ADD COLUMN start_day INTEGER NOT NULL DEFAULT 0") }
        runCatching { db.execSQL("ALTER TABLE bills ADD COLUMN note TEXT NOT NULL DEFAULT ''") }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Never drop user data here; only add.
        if (oldVersion < 2) {
            createV2(db)
            // v0.1 marked every old SMS as unread; anything older than a day counts as read.
            db.execSQL("UPDATE items SET is_read = 1 WHERE timestamp < ?", arrayOf<Any>(System.currentTimeMillis() - 86_400_000L))
        }
        if (oldVersion < 3) createV3(db)
        if (oldVersion < 4) createV4(db)
        if (oldVersion < 5) createV5(db)
        if (oldVersion < 6) createV6(db)
        if (oldVersion < 7) createV7(db)
        if (oldVersion < 8) createV8(db)
        if (oldVersion < 9) createV9(db)
        if (oldVersion < 10) createV10(db)
        if (oldVersion < 11) createV11(db)
        if (oldVersion < 12) createV12(db)
        if (oldVersion < 13) createV13(db)
        if (oldVersion < 14) createV14(db)
    }

    // ---------- the assistant's memory ----------

    fun kvGet(key: String): String? =
        readableDatabase.rawQuery("SELECT v FROM assistant_kv WHERE k = ?", arrayOf(key)).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun kvPut(key: String, value: String) {
        writableDatabase.insertWithOnConflict("assistant_kv", null, ContentValues().apply { put("k", key); put("v", value) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    data class AssistantNote(val id: Long, val time: Long, val kind: String, val world: String, val body: String)

    fun assistantNotes(limit: Int = 200): List<AssistantNote> =
        readableDatabase.rawQuery("SELECT id, time, kind, world, body FROM assistant_notes ORDER BY time DESC, id DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            val l = ArrayList<AssistantNote>()
            while (c.moveToNext()) l += AssistantNote(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3), c.getString(4))
            l
        }

    /** Adds a note; the same text twice about the same day is kept once. Returns the id, or 0 when it was a duplicate. */
    fun addAssistantNote(time: Long, kind: String, world: String, body: String, hash: String): Long =
        writableDatabase.insertWithOnConflict(
            "assistant_notes", null,
            ContentValues().apply { put("time", time); put("kind", kind); put("world", world); put("body", body); put("text_hash", hash) },
            SQLiteDatabase.CONFLICT_IGNORE,
        )

    fun deleteAssistantNote(id: Long) {
        writableDatabase.delete("assistant_notes", "id = ?", arrayOf(id.toString()))
    }

    // ---------- tags the user made ----------

    fun customCats(): List<String> =
        readableDatabase.rawQuery("SELECT name FROM ledger_cats ORDER BY created, name", null).use { c ->
            val l = ArrayList<String>()
            while (c.moveToNext()) l += c.getString(0)
            l
        }

    fun addCustomCat(name: String) {
        writableDatabase.insertWithOnConflict("ledger_cats", null, ContentValues().apply { put("name", name); put("created", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    /** Removing a tag keeps the transactions that used it as they are; they just point to a name no longer offered. */
    fun removeCustomCat(name: String) {
        writableDatabase.delete("ledger_cats", "name = ?", arrayOf(name))
    }

    // ---------- password wallet ----------

    /** Wallet rows: the readable part and the still-locked secret data. */
    fun walletRows(): List<Pair<com.rez.notif.wallet.WalletEntry, ByteArray>> =
        readableDatabase.rawQuery("SELECT id, title, kind, data, updated FROM wallet ORDER BY title COLLATE NOCASE", null).use { c ->
            val l = ArrayList<Pair<com.rez.notif.wallet.WalletEntry, ByteArray>>()
            while (c.moveToNext()) {
                val kind = runCatching { com.rez.notif.wallet.WalletKind.valueOf(c.getString(2)) }.getOrDefault(com.rez.notif.wallet.WalletKind.LOGIN)
                l += com.rez.notif.wallet.WalletEntry(id = c.getLong(0), title = c.getString(1), kind = kind, updated = c.getLong(4)) to c.getBlob(3)
            }
            l
        }

    fun walletCount(): Int = count("1=1", null, table = "wallet")

    /** Inserts (id 0) or replaces a wallet row. Returns its id. */
    fun walletPut(id: Long, title: String, kind: String, data: ByteArray, updated: Long): Long {
        val v = ContentValues().apply {
            if (id > 0) put("id", id)
            put("title", title); put("kind", kind); put("data", data); put("updated", updated)
        }
        return writableDatabase.insertWithOnConflict("wallet", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun walletDelete(id: Long) {
        writableDatabase.delete("wallet", "id = ?", arrayOf(id.toString()))
    }

    // ---------- rules and reminders ----------

    fun rules(): List<com.rez.notif.classify.Rule> =
        readableDatabase.rawQuery("SELECT id, data FROM rules ORDER BY pos, id", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.Rule>()
            while (c.moveToNext()) com.rez.notif.classify.Rules.decode(c.getLong(0), c.getString(1))?.let { l += it }
            l
        }

    fun saveRule(r: com.rez.notif.classify.Rule): Long {
        val db = writableDatabase
        val data = com.rez.notif.classify.Rules.encode(r)
        if (r.id > 0) {
            db.execSQL("UPDATE rules SET data = ? WHERE id = ?", arrayOf<Any>(data, r.id))
            return r.id
        }
        val pos = db.rawQuery("SELECT COALESCE(MAX(pos), 0) + 1 FROM rules", null).use { it.moveToFirst(); it.getInt(0) }
        return db.insert("rules", null, ContentValues().apply { put("pos", pos); put("data", data) })
    }

    fun deleteRule(id: Long) {
        writableDatabase.delete("rules", "id = ?", arrayOf(id.toString()))
    }

    /** Saves the rules' order (first match wins). */
    fun reorderRules(ids: List<Long>) {
        val db = writableDatabase
        ids.forEachIndexed { i, id -> db.execSQL("UPDATE rules SET pos = ? WHERE id = ?", arrayOf<Any>(i, id)) }
    }

    fun putReminder(itemId: Long, at: Long, repeats: Int) {
        writableDatabase.insertWithOnConflict(
            "reminders", null,
            ContentValues().apply { put("item_id", itemId); put("at", at); put("repeats", repeats) },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun removeReminder(itemId: Long) {
        writableDatabase.delete("reminders", "item_id = ?", arrayOf(itemId.toString()))
    }

    /** (item id, time, repeats left), soonest first. */
    fun reminders(): List<Triple<Long, Long, Int>> =
        readableDatabase.rawQuery("SELECT item_id, at, repeats FROM reminders ORDER BY at", null).use { c ->
            val l = ArrayList<Triple<Long, Long, Int>>()
            while (c.moveToNext()) l += Triple(c.getLong(0), c.getLong(1), c.getInt(2))
            l
        }

    /**
     * A bill or installment the user entered: due on Persian [day] each month; [remaining] 0 = no end.
     * [startYm]: Persian yyyymm of the first installment (0 = from now).
     * Detailed plan (v14): [total] installments in all (0 = not detailed), the first one on [startDay]
     * (epoch day, 0 = unknown), the user's [note]. [remaining] is always how many are still ahead.
     */
    data class MyBill(
        val id: Long = 0, val title: String, val amount: Long, val day: Int, val remaining: Int = 0, val startYm: Int = 0,
        val total: Int = 0, val startDay: Long = 0, val note: String = "",
    )

    fun myBills(): List<MyBill> =
        readableDatabase.rawQuery("SELECT id, title, amount, day, remaining, start, total, start_day, note FROM bills ORDER BY day", null).use { c ->
            val l = ArrayList<MyBill>()
            while (c.moveToNext()) l += MyBill(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3), c.getInt(4), c.getInt(5), c.getInt(6), c.getLong(7), c.getString(8) ?: "")
            l
        }

    fun myBill(id: Long): MyBill? = myBills().firstOrNull { it.id == id }

    fun saveMyBill(b: MyBill): Long {
        val v = ContentValues().apply {
            put("title", b.title); put("amount", b.amount); put("day", b.day); put("remaining", b.remaining); put("start", b.startYm)
            put("total", b.total); put("start_day", b.startDay); put("note", b.note)
            put("created", System.currentTimeMillis())
        }
        return if (b.id > 0) { writableDatabase.update("bills", v, "id = ?", arrayOf(b.id.toString())); b.id } else writableDatabase.insert("bills", null, v)
    }

    // ---------- calendar ----------

    fun events(): List<com.rez.notif.classify.Planner.PlanEvent> =
        readableDatabase.rawQuery("SELECT id, title, start, end_day, kind, toman, remind_at, note, trip_id FROM events ORDER BY start", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.Planner.PlanEvent>()
            while (c.moveToNext()) l += com.rez.notif.classify.Planner.PlanEvent(
                c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3),
                runCatching { com.rez.notif.classify.Planner.Kind.valueOf(c.getString(4)) }.getOrDefault(com.rez.notif.classify.Planner.Kind.EVENT),
                c.getLong(5), c.getLong(6), c.getString(7), c.getLong(8),
            )
            l
        }

    fun event(id: Long) = events().firstOrNull { it.id == id }

    fun saveEvent(e: com.rez.notif.classify.Planner.PlanEvent): Long {
        val v = ContentValues().apply {
            put("title", e.title); put("start", e.start); put("end_day", e.end); put("kind", e.kind.name); put("toman", e.toman)
            put("remind_at", e.remindAt); put("note", e.note); put("trip_id", e.tripId); put("created", System.currentTimeMillis())
        }
        return if (e.id > 0) { writableDatabase.update("events", v, "id = ?", arrayOf(e.id.toString())); e.id } else writableDatabase.insert("events", null, v)
    }

    // ---------- to-dos ----------

    fun todoLists(): List<com.rez.notif.classify.Todos.TodoList> =
        readableDatabase.rawQuery("SELECT id, uid, name, color, updated FROM todo_lists ORDER BY id", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.Todos.TodoList>()
            while (c.moveToNext()) l += com.rez.notif.classify.Todos.TodoList(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3), c.getLong(4))
            l
        }

    fun saveTodoList(t: com.rez.notif.classify.Todos.TodoList): Long {
        val v = ContentValues().apply { put("uid", t.uid); put("name", t.name); put("color", t.color); put("updated", t.updated) }
        return if (t.id > 0) { writableDatabase.update("todo_lists", v, "id = ?", arrayOf(t.id.toString())); t.id }
        else writableDatabase.insertWithOnConflict("todo_lists", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteTodoList(uid: String) {
        writableDatabase.delete("todo_lists", "uid = ?", arrayOf(uid))
        writableDatabase.delete("todos", "list_uid = ?", arrayOf(uid))
    }

    /** All tasks, deleted ones too (they are kept so a shared copy does not bring them back). */
    fun todos(): List<com.rez.notif.classify.Todos.Todo> =
        readableDatabase.rawQuery("SELECT id, uid, list_uid, title, done, due, remind_at, toman, assignee, note, updated, deleted, repeat, priority FROM todos ORDER BY done, due = 0, due, id", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.Todos.Todo>()
            while (c.moveToNext()) l += com.rez.notif.classify.Todos.Todo(
                c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getInt(4) == 1, c.getLong(5), c.getLong(6),
                c.getLong(7), c.getString(8), c.getString(9), c.getLong(10), c.getInt(11) == 1,
                c.getString(12).orEmpty(), c.getInt(13),
            )
            l
        }

    fun todo(id: Long) = todos().firstOrNull { it.id == id }

    fun saveTodo(t: com.rez.notif.classify.Todos.Todo): Long {
        val v = ContentValues().apply {
            put("uid", t.uid); put("list_uid", t.listUid); put("title", t.title); put("done", if (t.done) 1 else 0); put("due", t.due)
            put("remind_at", t.remindAt); put("toman", t.toman); put("assignee", t.assignee); put("note", t.note); put("updated", t.updated)
            put("deleted", if (t.deleted) 1 else 0)
            put("repeat", t.repeat); put("priority", t.priority)
        }
        return if (t.id > 0) { writableDatabase.update("todos", v, "id = ?", arrayOf(t.id.toString())); t.id }
        else writableDatabase.insertWithOnConflict("todos", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteEvent(id: Long) {
        writableDatabase.delete("events", "id = ?", arrayOf(id.toString()))
    }

    fun deleteMyBill(id: Long) {
        writableDatabase.delete("bills", "id = ?", arrayOf(id.toString()))
    }

    // ---------- dong trips ----------

    fun trips(): List<com.rez.notif.classify.DongTrip> =
        readableDatabase.rawQuery("SELECT id, data, updated FROM trips ORDER BY updated DESC", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.DongTrip>()
            while (c.moveToNext()) com.rez.notif.classify.Dong.decode(c.getLong(0), c.getString(1), c.getLong(2))?.let { l += it }
            l
        }

    fun saveTrip(t: com.rez.notif.classify.DongTrip): Long {
        val v = ContentValues().apply { put("data", com.rez.notif.classify.Dong.encode(t)); put("updated", System.currentTimeMillis()) }
        return if (t.id > 0) { writableDatabase.update("trips", v, "id = ?", arrayOf(t.id.toString())); t.id } else writableDatabase.insert("trips", null, v)
    }

    fun deleteTrip(id: Long) {
        writableDatabase.delete("trips", "id = ?", arrayOf(id.toString()))
    }

    // ---------- ledger ----------

    fun ledgerTags(): Map<Long, String> = readableDatabase.rawQuery("SELECT item_id, category FROM ledger_tags", null).use { c ->
        val m = HashMap<Long, String>()
        while (c.moveToNext()) m[c.getLong(0)] = c.getString(1)
        m
    }

    fun setLedgerTag(itemId: Long, category: String?) {
        if (category == null) writableDatabase.delete("ledger_tags", "item_id = ?", arrayOf(itemId.toString()))
        else writableDatabase.insertWithOnConflict("ledger_tags", null, ContentValues().apply { put("item_id", itemId); put("category", category) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun ledgerLearned(): Map<String, String> = readableDatabase.rawQuery("SELECT party, category FROM ledger_learn", null).use { c ->
        val m = HashMap<String, String>()
        while (c.moveToNext()) m[c.getString(0)] = c.getString(1)
        m
    }

    fun setLearned(party: String, category: String?) {
        if (category == null) writableDatabase.delete("ledger_learn", "party = ?", arrayOf(party))
        else writableDatabase.insertWithOnConflict("ledger_learn", null, ContentValues().apply { put("party", party); put("category", category) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    data class ManualTx(val id: Long, val time: Long, val account: String, val outRial: Long, val inRial: Long, val category: String, val note: String)

    fun manualTxs(since: Long = 0, until: Long = Long.MAX_VALUE): List<ManualTx> =
        readableDatabase.rawQuery(
            "SELECT id, time, account, out_rial, in_rial, category, note FROM ledger_manual WHERE time >= ? AND time < ? ORDER BY time DESC",
            arrayOf(since.toString(), until.toString()),
        ).use { c ->
            val l = ArrayList<ManualTx>()
            while (c.moveToNext()) l += ManualTx(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), c.getLong(4), c.getString(5), c.getString(6))
            l
        }

    fun saveManualTx(m: ManualTx): Long {
        val v = ContentValues().apply {
            put("time", m.time); put("account", m.account); put("out_rial", m.outRial); put("in_rial", m.inRial)
            put("category", m.category); put("note", m.note)
        }
        return if (m.id > 0) { writableDatabase.update("ledger_manual", v, "id = ?", arrayOf(m.id.toString())); m.id } else writableDatabase.insert("ledger_manual", null, v)
    }

    fun deleteManualTx(id: Long) {
        writableDatabase.delete("ledger_manual", "id = ?", arrayOf(id.toString()))
    }

    // ---------- limits, debts, cheques, goals ----------

    fun limits(): Map<String, Long> = readableDatabase.rawQuery("SELECT category, toman FROM ledger_limits", null).use { c ->
        val m = HashMap<String, Long>()
        while (c.moveToNext()) m[c.getString(0)] = c.getLong(1)
        m
    }

    fun setLimit(category: String, toman: Long) {
        if (toman <= 0) writableDatabase.delete("ledger_limits", "category = ?", arrayOf(category))
        else writableDatabase.insertWithOnConflict("ledger_limits", null, ContentValues().apply { put("category", category); put("toman", toman) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun debts(): List<com.rez.notif.classify.Debt> =
        readableDatabase.rawQuery("SELECT id, person, toman, i_owe, due, note, settled, created FROM debts ORDER BY settled, created DESC", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.Debt>()
            while (c.moveToNext()) l += com.rez.notif.classify.Debt(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1, c.getLong(4), c.getString(5), c.getInt(6) == 1, c.getLong(7))
            l
        }

    fun saveDebt(d: com.rez.notif.classify.Debt): Long {
        val v = ContentValues().apply {
            put("person", d.person); put("toman", d.toman); put("i_owe", if (d.iOwe) 1 else 0); put("due", d.due)
            put("note", d.note); put("settled", if (d.settled) 1 else 0); put("created", if (d.created > 0) d.created else System.currentTimeMillis())
        }
        return if (d.id > 0) { writableDatabase.update("debts", v, "id = ?", arrayOf(d.id.toString())); d.id } else writableDatabase.insert("debts", null, v)
    }

    fun deleteDebt(id: Long) { writableDatabase.delete("debts", "id = ?", arrayOf(id.toString())) }

    fun cheques(): List<com.rez.notif.classify.Cheque> =
        readableDatabase.rawQuery("SELECT id, person, toman, due, incoming, number, status, created FROM cheques ORDER BY due", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.Cheque>()
            while (c.moveToNext()) {
                val st = runCatching { com.rez.notif.classify.Cheque.Status.valueOf(c.getString(6)) }.getOrDefault(com.rez.notif.classify.Cheque.Status.PENDING)
                l += com.rez.notif.classify.Cheque(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getInt(4) == 1, c.getString(5), st, c.getLong(7))
            }
            l
        }

    fun saveCheque(q: com.rez.notif.classify.Cheque): Long {
        val v = ContentValues().apply {
            put("person", q.person); put("toman", q.toman); put("due", q.due); put("incoming", if (q.incoming) 1 else 0)
            put("number", q.number); put("status", q.status.name); put("created", if (q.created > 0) q.created else System.currentTimeMillis())
        }
        return if (q.id > 0) { writableDatabase.update("cheques", v, "id = ?", arrayOf(q.id.toString())); q.id } else writableDatabase.insert("cheques", null, v)
    }

    fun deleteCheque(id: Long) { writableDatabase.delete("cheques", "id = ?", arrayOf(id.toString())) }

    fun goals(): List<com.rez.notif.classify.Goal> =
        readableDatabase.rawQuery("SELECT id, title, target, saved, monthly, created FROM goals ORDER BY created", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.Goal>()
            while (c.moveToNext()) l += com.rez.notif.classify.Goal(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3), c.getLong(4), c.getLong(5))
            l
        }

    fun saveGoal(g: com.rez.notif.classify.Goal): Long {
        val v = ContentValues().apply {
            put("title", g.title); put("target", g.target); put("saved", g.saved); put("monthly", g.monthly)
            put("created", if (g.created > 0) g.created else System.currentTimeMillis())
        }
        return if (g.id > 0) { writableDatabase.update("goals", v, "id = ?", arrayOf(g.id.toString())); g.id } else writableDatabase.insert("goals", null, v)
    }

    fun deleteGoal(id: Long) { writableDatabase.delete("goals", "id = ?", arrayOf(id.toString())) }

    // ---------- monthly budget ----------

    fun budgetLines(): List<com.rez.notif.classify.BudgetLine> =
        readableDatabase.rawQuery("SELECT id, title, amount, income, monthly, month, until FROM budget ORDER BY amount DESC", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.BudgetLine>()
            while (c.moveToNext()) l += com.rez.notif.classify.BudgetLine(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1, c.getInt(4) == 1, c.getInt(5), c.getInt(6))
            l
        }

    fun saveBudgetLine(b: com.rez.notif.classify.BudgetLine): Long {
        val v = ContentValues().apply {
            put("title", b.title); put("amount", b.amount); put("income", if (b.income) 1 else 0); put("monthly", if (b.monthly) 1 else 0)
            put("month", b.month); put("until", b.until); put("created", System.currentTimeMillis())
        }
        return if (b.id > 0) { writableDatabase.update("budget", v, "id = ?", arrayOf(b.id.toString())); b.id } else writableDatabase.insert("budget", null, v)
    }

    fun deleteBudgetLine(id: Long) {
        writableDatabase.delete("budget", "id = ?", arrayOf(id.toString()))
    }

    // ---------- writes ----------

    /** Inserts, or skips when source_key already exists. Returns true when inserted. */
    fun insert(item: Item): Boolean =
        writableDatabase.insertWithOnConflict("items", null, item.toValues(), SQLiteDatabase.CONFLICT_IGNORE) != -1L

    fun insertAll(items: List<Item>): Int {
        val db = writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            for (item in items) {
                if (db.insertWithOnConflict("items", null, item.toValues(), SQLiteDatabase.CONFLICT_IGNORE) != -1L) n++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    fun updateCategory(id: Long, category: String, isAd: Boolean) {
        val v = ContentValues().apply {
            put("category", category)
            put("is_ad", if (isAd) 1 else 0)
        }
        writableDatabase.update("items", v, "id = ?", arrayOf(id.toString()))
    }

    fun updateCategoryForSender(sender: String, source: Source, category: String, isAd: Boolean): Int {
        val v = ContentValues().apply {
            put("category", category)
            put("is_ad", if (isAd) 1 else 0)
        }
        return if (source == Source.SMS) {
            writableDatabase.update("items", v, "source = ? AND sender = ?", arrayOf(source.name, sender))
        } else {
            writableDatabase.update("items", v, "source = ? AND package_name = ?", arrayOf(source.name, sender))
        }
    }

    fun setStarred(id: Long, starred: Boolean) {
        val v = ContentValues().apply { put("is_starred", if (starred) 1 else 0) }
        writableDatabase.update("items", v, "id = ?", arrayOf(id.toString()))
    }

    fun markRead(ids: List<Long>) {
        if (ids.isEmpty()) return
        val v = ContentValues().apply { put("is_read", 1) }
        ids.chunked(500).forEach { chunk ->
            writableDatabase.update("items", v, "id IN (${chunk.joinToString(",")})", null)
        }
    }

    fun markCategoryRead(category: String) {
        val v = ContentValues().apply { put("is_read", 1) }
        writableDatabase.update("items", v, "category = ?", arrayOf(category))
    }

    /** Soft delete: hidden everywhere, but kept so a sync does not re-import it. */
    fun delete(ids: List<Long>, deleted: Boolean = true) {
        if (ids.isEmpty()) return
        val v = ContentValues().apply { put("is_deleted", if (deleted) 1 else 0) }
        ids.chunked(500).forEach { chunk ->
            writableDatabase.update("items", v, "id IN (${chunk.joinToString(",")})", null)
        }
    }

    /** SMS items by id, deleted or not (to remove them from, or put them back in, the phone's inbox). */
    fun smsByIds(ids: List<Long>): List<Item> = ids.chunked(500).flatMap { chunk ->
        readableDatabase.rawQuery("SELECT * FROM items WHERE source = 'SMS' AND id IN (${chunk.joinToString(",")})", null).use { c ->
            val l = ArrayList<Item>(c.count)
            while (c.moveToNext()) l += c.toItem()
            l
        }
    }

    /** Ids matching a query (used by cleanup and "delete all from sender"). */
    fun ids(q: ItemQuery): List<Long> {
        val (where, args) = whereOf(q)
        return readableDatabase.rawQuery("SELECT id FROM live_items WHERE $where", args).use { c ->
            val l = ArrayList<Long>(c.count)
            while (c.moveToNext()) l += c.getLong(0)
            l
        }
    }

    // ---------- chosen people ----------

    fun vips(): List<com.rez.notif.classify.VipPerson> =
        readableDatabase.rawQuery("SELECT id, name, numbers FROM vip ORDER BY name", null).use { c ->
            val l = ArrayList<com.rez.notif.classify.VipPerson>()
            while (c.moveToNext()) {
                l += com.rez.notif.classify.VipPerson(c.getLong(0), c.getString(1), c.getString(2).split(",").filter { it.isNotBlank() })
            }
            l
        }

    fun addVip(name: String, numbers: List<String>): Long {
        val v = ContentValues().apply {
            put("name", name)
            put("numbers", numbers.joinToString(","))
            put("created", System.currentTimeMillis())
        }
        return writableDatabase.insert("vip", null, v)
    }

    fun updateVip(id: Long, name: String, numbers: List<String>) {
        writableDatabase.update(
            "vip",
            ContentValues().apply { put("name", name); put("numbers", numbers.joinToString(",")) },
            "id = ?", arrayOf(id.toString()),
        )
    }

    /** Folds chosen people with the same name into one (all their numbers, all their items). */
    fun mergeVipsByName(): Boolean {
        val groups = vips().groupBy { it.name.trim().lowercase() }.values.filter { it.size > 1 }
        if (groups.isEmpty()) return false
        val w = writableDatabase
        w.beginTransaction()
        try {
            for (g in groups) {
                val keep = g.minBy { it.id }
                val numbers = g.flatMap { it.numbers }.distinct()
                w.update("vip", ContentValues().apply { put("numbers", numbers.joinToString(",")) }, "id = ?", arrayOf(keep.id.toString()))
                for (other in g) if (other.id != keep.id) {
                    w.update("items", ContentValues().apply { put("vip_id", keep.id) }, "vip_id = ?", arrayOf(other.id.toString()))
                    w.delete("vip", "id = ?", arrayOf(other.id.toString()))
                }
            }
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        return true
    }

    fun removeVip(id: Long) {
        writableDatabase.delete("vip", "id = ?", arrayOf(id.toString()))
        val v = ContentValues().apply { put("vip_id", 0) }
        writableDatabase.update("items", v, "vip_id = ?", arrayOf(id.toString()))
    }

    fun setVip(ids: List<Long>, vipId: Long) {
        if (ids.isEmpty()) return
        val v = ContentValues().apply { put("vip_id", vipId) }
        ids.chunked(500).forEach { chunk ->
            writableDatabase.update("items", v, "id IN (${chunk.joinToString(",")})", null)
        }
    }

    /** Every item (also deleted ones) for re-tagging chosen people: id, source, sender, title, body. */
    fun allForVipScan(): List<Array<String>> =
        readableDatabase.rawQuery("SELECT id, source, sender, title, body FROM items", null).use { c ->
            val l = ArrayList<Array<String>>(c.count)
            while (c.moveToNext()) l += arrayOf(c.getLong(0).toString(), c.getString(1), c.getString(2), c.getString(3), c.getString(4))
            l
        }

    fun vipCounts(): Map<Long, Pair<Int, Long>> =
        readableDatabase.rawQuery("SELECT vip_id, COUNT(*), MAX(timestamp) FROM live_items WHERE vip_id > 0 GROUP BY vip_id", null).use { c ->
            val m = HashMap<Long, Pair<Int, Long>>()
            while (c.moveToNext()) m[c.getLong(0)] = c.getInt(1) to c.getLong(2)
            m
        }

    fun deleteAll() {
        writableDatabase.delete("items", null, null)
    }

    fun putOverride(senderKey: String, category: String) {
        val v = ContentValues().apply {
            put("sender_key", senderKey)
            put("category", category)
        }
        writableDatabase.insertWithOnConflict("sender_overrides", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun removeOverride(senderKey: String) {
        writableDatabase.delete("sender_overrides", "sender_key = ?", arrayOf(senderKey))
    }

    /** Recent categorized messages for the small offline model: (text, category id). */
    fun trainingSamples(limit: Int = 6000): List<Pair<String, String>> =
        readableDatabase.rawQuery(
            "SELECT title, body, category FROM live_items WHERE category != 'other' AND is_ad = 0 OR category = 'ads' " +
                "ORDER BY timestamp DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c ->
            val l = ArrayList<Pair<String, String>>()
            while (c.moveToNext()) l += (c.getString(0) + " " + c.getString(1)) to c.getString(2)
            l
        }

    /** SMS the rules left in "Other" (not chosen people): (id, text). */
    fun uncategorizedSms(): List<Pair<Long, String>> =
        readableDatabase.rawQuery(
            "SELECT id, body FROM live_items WHERE category = 'other' AND source = 'SMS' AND vip_id = 0",
            null,
        ).use { c ->
            val l = ArrayList<Pair<Long, String>>()
            while (c.moveToNext()) l += c.getLong(0) to c.getString(1)
            l
        }

    fun overrides(): Map<String, String> {
        val out = HashMap<String, String>()
        readableDatabase.rawQuery("SELECT sender_key, category FROM sender_overrides", null).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getString(1)
        }
        return out
    }

    // ---------- reads ----------

    fun idOf(sourceKey: String): Long? =
        readableDatabase.rawQuery("SELECT id FROM live_items WHERE source_key = ?", arrayOf(sourceKey)).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }

    fun get(id: Long): Item? =
        readableDatabase.rawQuery("SELECT * FROM live_items WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (c.moveToFirst()) c.toItem() else null
        }

    private fun whereOf(q: ItemQuery): Pair<String, Array<String>> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        q.category?.let { where += "category = ?"; args += it }
        q.source?.let { where += "source = ?"; args += it.name }
        q.simSlot?.let { where += "sim_slot = ?"; args += it.toString() }
        q.sinceMillis?.let { where += "timestamp >= ?"; args += it.toString() }
        if (q.onlyValuable) where += "(is_valuable = 1 OR is_starred = 1)"
        q.vipId?.let { where += "vip_id = ?"; args += it.toString() }
        if (q.onlyVip) where += "vip_id > 0"
        q.beforeMillis?.let { where += "timestamp < ?"; args += it.toString() }
        q.sender?.let { where += "sender = ?"; args += it }
        q.packageName?.let { where += "package_name = ?"; args += it }
        if (q.excludeKept) where += "vip_id = 0 AND is_starred = 0 AND is_valuable = 0"
        if (q.onlyUnread) where += "is_read = 0"
        if (q.categories.isNotEmpty()) {
            where += "category IN (" + q.categories.joinToString(",") { "?" } + ")"
            args += q.categories
        }
        if (q.excludeCategories.isNotEmpty()) {
            where += "category NOT IN (" + q.excludeCategories.joinToString(",") { "?" } + ")"
            args += q.excludeCategories
        }
        if (q.onlyAds) where += "is_ad = 1" else if (!q.includeAds && q.category == null) where += "is_ad = 0"
        q.text?.trim()?.takeIf { it.isNotEmpty() }?.let { t ->
            val tails = q.textSenderTails.take(50)
            where += "(body LIKE ? OR title LIKE ? OR sender LIKE ? OR app_name LIKE ?" + tails.joinToString("") { " OR sender LIKE ?" } + ")"
            val like = "%$t%"
            repeat(4) { args += like }
            tails.forEach { args += "%$it" }
        }
        return (if (where.isEmpty()) "1=1" else where.joinToString(" AND ")) to args.toTypedArray()
    }

    fun query(q: ItemQuery): List<Item> {
        val (where, args) = whereOf(q)
        val sql = "SELECT * FROM live_items WHERE $where ORDER BY timestamp DESC LIMIT ${q.limit}"
        return readableDatabase.rawQuery(sql, args).use { c ->
            val list = ArrayList<Item>(c.count)
            while (c.moveToNext()) list += c.toItem()
            list
        }
    }

    fun count(q: ItemQuery): Int {
        val (where, args) = whereOf(q)
        return count(where, args)
    }

    /** Newest stored SMS time, to import only newer messages on sync. */
    fun latestSmsTime(): Long =
        readableDatabase.rawQuery("SELECT MAX(timestamp) FROM items WHERE source = 'SMS'", null).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        }

    fun categoryCounts(): List<CategoryCount> =
        readableDatabase.rawQuery(
            "SELECT category, COUNT(*), SUM(CASE WHEN is_read = 0 THEN 1 ELSE 0 END) FROM live_items GROUP BY category",
            null,
        ).use { c ->
            val list = ArrayList<CategoryCount>()
            while (c.moveToNext()) list += CategoryCount(c.getString(0), c.getInt(1), c.getInt(2))
            list
        }

    fun count(where: String = "1=1", args: Array<String>? = null, table: String = "live_items"): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $table WHERE $where", args).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    fun stats(dayStarts: List<Long>): Stats {
        val db = readableDatabase
        val topApps = db.rawQuery(
            "SELECT app_name, package_name, COUNT(*) n FROM live_items WHERE source = 'NOTIFICATION' " +
                "GROUP BY package_name ORDER BY n DESC LIMIT 6",
            null,
        ).use { c ->
            val l = ArrayList<AppCount>()
            while (c.moveToNext()) l += AppCount(c.getString(0), c.getString(1), c.getInt(2))
            l
        }
        val topSenders = db.rawQuery(
            "SELECT sender, '', COUNT(*) n FROM live_items WHERE source = 'SMS' GROUP BY sender ORDER BY n DESC LIMIT 6",
            null,
        ).use { c ->
            val l = ArrayList<AppCount>()
            while (c.moveToNext()) l += AppCount(c.getString(0), c.getString(1), c.getInt(2))
            l
        }
        val days = dayStarts.mapIndexed { i, start ->
            val end = dayStarts.getOrNull(i + 1) ?: (start + 86_400_000L)
            val args = arrayOf(start.toString(), end.toString())
            DayCount(
                dayStart = start,
                total = count("timestamp >= ? AND timestamp < ?", args),
                ads = count("timestamp >= ? AND timestamp < ? AND is_ad = 1", args),
            )
        }
        // Hours and the 30-day trend are counted here from timestamps (local time zone).
        val monthStart = dayStarts.first() - 23 * 86_400_000L
        val byHour = IntArray(24)
        val perDay = IntArray(30)
        val cal = java.util.Calendar.getInstance()
        db.rawQuery("SELECT timestamp FROM live_items WHERE timestamp >= ?", arrayOf(monthStart.toString())).use { c ->
            while (c.moveToNext()) {
                val ts = c.getLong(0)
                cal.timeInMillis = ts
                byHour[cal.get(java.util.Calendar.HOUR_OF_DAY)]++
                val day = ((ts - monthStart) / 86_400_000L).toInt()
                if (day in 0..29) perDay[day]++
            }
        }
        return Stats(
            byHour = byHour.toList(),
            last30Days = perDay.toList(),
            sim1 = count("source = 'SMS' AND sim_slot = 1"),
            sim2 = count("source = 'SMS' AND sim_slot = 2"),
            total = count(),
            sms = count("source = 'SMS'"),
            notifications = count("source = 'NOTIFICATION'"),
            ads = count("is_ad = 1"),
            valuable = count("is_valuable = 1 OR is_starred = 1"),
            byCategory = categoryCounts().sortedByDescending { it.total },
            topApps = topApps,
            topSenders = topSenders,
            last7Days = days,
        )
    }

    // ---------- mapping ----------

    private fun Item.toValues() = ContentValues().apply {
        put("source", source.name)
        put("source_key", sourceKey)
        put("package_name", packageName)
        put("app_name", appName)
        put("sender", sender)
        put("title", title)
        put("body", body)
        put("timestamp", timestamp)
        put("sim_slot", simSlot)
        put("category", category)
        put("is_ad", if (isAd) 1 else 0)
        put("is_valuable", if (isValuable) 1 else 0)
        put("is_starred", if (isStarred) 1 else 0)
        put("is_read", if (isRead) 1 else 0)
        put("vip_id", vipId)
    }

    private fun Cursor.toItem(): Item {
        fun s(name: String) = getString(getColumnIndexOrThrow(name)) ?: ""
        fun i(name: String) = getInt(getColumnIndexOrThrow(name))
        return Item(
            id = getLong(getColumnIndexOrThrow("id")),
            source = runCatching { Source.valueOf(s("source")) }.getOrDefault(Source.SMS),
            sourceKey = s("source_key"),
            packageName = s("package_name"),
            appName = s("app_name"),
            sender = s("sender"),
            title = s("title"),
            body = s("body"),
            timestamp = getLong(getColumnIndexOrThrow("timestamp")),
            simSlot = i("sim_slot"),
            category = s("category"),
            isAd = i("is_ad") == 1,
            isValuable = i("is_valuable") == 1,
            isStarred = i("is_starred") == 1,
            isRead = i("is_read") == 1,
            vipId = getLong(getColumnIndexOrThrow("vip_id")),
        )
    }
}
