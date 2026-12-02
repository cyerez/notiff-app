package com.rez.notif.classify

/**
 * The to-do list ("کارها"): lists (each with a color) and tasks with an optional due time, reminder, amount and
 * person. Shared with a team or friends as a file (no server): each side edits its copy and [merge] joins them, the
 * newest change of each task winning. Every task and list has a random [uid] so copies on different phones match.
 * Pure Kotlin, tested.
 */
object Todos {
    data class TodoList(
        val id: Long = 0,
        val uid: String,
        val name: String,
        /** ARGB. */
        val color: Long = 0xFF5B8CFF,
        val updated: Long = 0,
    )

    data class Todo(
        val id: Long = 0,
        val uid: String,
        val listUid: String,
        val title: String,
        val done: Boolean = false,
        /** Epoch millis, 0 = no date. */
        val due: Long = 0,
        /** Epoch millis of the reminder, 0 = none. */
        val remindAt: Long = 0,
        /** Toman, 0 = none. When ticked, it can go to the ledger as a spending. */
        val toman: Long = 0,
        /** Who should do it (a name), "" = anyone. */
        val assignee: String = "",
        val note: String = "",
        val updated: Long = 0,
        /** Deleted on some phone: kept as a "tombstone" so a merge does not bring it back. */
        val deleted: Boolean = false,
    )

    val COLORS = listOf(0xFF5B8CFF, 0xFF3FB27F, 0xFFF2A93B, 0xFFE57BB8, 0xFF8E6CEF, 0xFFE0604E, 0xFF26A6B5)

    fun newUid(rnd: kotlin.random.Random = kotlin.random.Random.Default): String =
        (1..16).map { "0123456789abcdefghijklmnopqrstuvwxyz"[rnd.nextInt(36)] }.joinToString("")

    // ---------- merging ----------

    data class Merged(val lists: List<TodoList>, val todos: List<Todo>, val added: Int, val changed: Int)

    /** Joins [incoming] into [mine]: new ones are added, and for the same uid the newer [updated] wins. */
    fun merge(mine: List<TodoList>, mineTodos: List<Todo>, incoming: List<TodoList>, incomingTodos: List<Todo>): Merged {
        val lists = LinkedHashMap<String, TodoList>()
        mine.forEach { lists[it.uid] = it }
        incoming.forEach { l -> val m = lists[l.uid]; if (m == null || l.updated > m.updated) lists[l.uid] = l.copy(id = m?.id ?: 0) }
        val todos = LinkedHashMap<String, Todo>()
        mineTodos.forEach { todos[it.uid] = it }
        var added = 0; var changed = 0
        incomingTodos.forEach { t ->
            val m = todos[t.uid]
            when {
                m == null -> { todos[t.uid] = t.copy(id = 0); if (!t.deleted) added++ }
                t.updated > m.updated -> { todos[t.uid] = t.copy(id = m.id); changed++ }
            }
        }
        return Merged(lists.values.toList(), todos.values.toList(), added, changed)
    }

    // ---------- the shared file ----------

    private const val MAGIC = "shakhegav-todos"

    fun encode(lists: List<TodoList>, todos: List<Todo>, from: String): String = Records.encode(buildList {
        add(listOf(MAGIC, "1", from))
        lists.forEach { add(listOf("list", it.uid, it.name, it.color.toString(), it.updated.toString())) }
        todos.forEach {
            add(listOf("todo", it.uid, it.listUid, it.title, if (it.done) "1" else "0", it.due.toString(), it.remindAt.toString(),
                it.toman.toString(), it.assignee, it.note, it.updated.toString(), if (it.deleted) "1" else "0"))
        }
    })

    data class Shared(val from: String, val lists: List<TodoList>, val todos: List<Todo>)

    /** Null when the text is not a to-do file. */
    fun decode(text: String): Shared? = runCatching {
        val rows = Records.decode(text)
        val head = rows.firstOrNull() ?: return null
        if (head.firstOrNull() != MAGIC) return null
        Shared(
            from = head.getOrElse(2) { "" },
            lists = rows.filter { it[0] == "list" }.map { TodoList(0, it[1], it[2], it[3].toLong(), it[4].toLong()) },
            todos = rows.filter { it[0] == "todo" }.map {
                Todo(0, it[1], it[2], it[3], it[4] == "1", it[5].toLong(), it[6].toLong(), it[7].toLong(), it[8], it[9], it[10].toLong(), it[11] == "1")
            },
        )
    }.getOrNull()

    /** A plain checklist to paste in a chat ("☐ buy bread  ·  Reza"). */
    fun asText(list: TodoList, todos: List<Todo>): String = buildString {
        append("📝 ").append(list.name).append('\n')
        todos.filter { !it.deleted && it.listUid == list.uid }.sortedBy { it.done }.forEach {
            append(if (it.done) "☑ " else "☐ ").append(it.title)
            if (it.assignee.isNotBlank()) append("  ·  ").append(it.assignee)
            append('\n')
        }
    }

    /** Tasks still open on [day] (epoch day of [dueDay]) or overdue, oldest first. */
    fun openUntil(todos: List<Todo>, dueDay: (Long) -> Long, day: Long): List<Todo> =
        todos.filter { !it.done && !it.deleted && it.due > 0 && dueDay(it.due) <= day }.sortedBy { it.due }
}
