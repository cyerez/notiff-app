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
        /** Repeat key: "" (none), [REPEAT_DAILY], [REPEAT_WEEKLY], [REPEAT_MONTHLY]. */
        val repeat: String = "",
        /** [PRIORITY_NONE], [PRIORITY_HIGH] or [PRIORITY_URGENT]. */
        val priority: Int = PRIORITY_NONE,
    ) {
        val repeats: Boolean get() = repeat.isNotEmpty()
    }

    const val REPEAT_DAILY = "daily"
    const val REPEAT_WEEKLY = "weekly"
    const val REPEAT_MONTHLY = "monthly"
    const val PRIORITY_NONE = 0
    const val PRIORITY_HIGH = 1
    const val PRIORITY_URGENT = 2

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
                it.toman.toString(), it.assignee, it.note, it.updated.toString(), if (it.deleted) "1" else "0",
                it.repeat, it.priority.toString()))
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
                Todo(
                    id = 0, uid = it[1], listUid = it[2], title = it[3], done = it[4] == "1", due = it[5].toLong(),
                    remindAt = it[6].toLong(), toman = it[7].toLong(), assignee = it[8], note = it[9], updated = it[10].toLong(),
                    deleted = it[11] == "1", repeat = it.getOrNull(12).orEmpty(),
                    priority = it.getOrNull(13)?.toIntOrNull() ?: PRIORITY_NONE,
                )
            },
        )
    }.getOrNull()

    // ---------- repeat, priority, search ----------

    /** Epoch day -> next occurrence for a repeat key, keeping the same time of day. [today] is the day it was ticked. */
    fun nextRepeatDay(day: Long, repeat: String, today: Long): Long = when (repeat) {
        REPEAT_DAILY -> maxOf(day + 1, today + 1)
        REPEAT_WEEKLY -> maxOf(day + 7, today + 1)
        REPEAT_MONTHLY -> {
            val j = Jalali.ofEpochDay(day)
            val (ny, nm) = Jalali.plusMonths(j.y, j.m, 1)
            maxOf(Jalali.toEpochDay(ny, nm, minOf(j.d, Jalali.daysInMonth(ny, nm))), today + 1)
        }
        else -> day
    }

    /**
     * The next copy of a repeating task when it is ticked: fresh uid, same time of day moved to [nextRepeatDay],
     * reminder kept only if the old one had one. Null when the task does not repeat.
     */
    fun nextOccurrence(t: Todo, today: Long, dueDay: (Long) -> Long, now: Long = System.currentTimeMillis()): Todo? {
        if (t.repeat.isEmpty() || t.due <= 0) return null
        val oldDay = dueDay(t.due)
        val newDay = nextRepeatDay(oldDay, t.repeat, today)
        val newDue = t.due + (newDay - oldDay) * 86_400_000L
        return t.copy(
            id = 0, uid = newUid(), done = false, deleted = false, updated = now,
            due = newDue, remindAt = if (t.remindAt > 0) newDue else 0,
        )
    }

    /** Puts the urgent / high tasks first, then the dated ones soonest first. */
    fun sortByPriority(list: List<Todo>): List<Todo> =
        list.sortedWith(compareByDescending<Todo> { it.priority }.thenBy { it.due == 0L }.thenBy { it.due })

    /** Tasks whose title or note contains [query] (case-insensitive, Persian letters normalized); empty -> all. */
    fun search(todos: List<Todo>, query: String): List<Todo> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return todos
        return todos.filter { !it.deleted && (it.title.lowercase().contains(q) || it.note.lowercase().contains(q)) }
    }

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
