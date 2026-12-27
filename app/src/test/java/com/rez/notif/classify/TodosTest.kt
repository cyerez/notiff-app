package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodosTest {
    private val list = Todos.TodoList(1, "L1", "خرید\tخونه", 0xFF3FB27F, 100)
    private fun t(uid: String, title: String, updated: Long, done: Boolean = false, deleted: Boolean = false) =
        Todos.Todo(0, uid, "L1", title, done, updated = updated, deleted = deleted)

    @Test fun fileRoundTrip() {
        val todos = listOf(t("a", "نون\nبگیر", 5).copy(toman = 50_000, assignee = "سارا", due = 1_800_000_000_000, remindAt = 1_799_999_000_000))
        val s = Todos.decode(Todos.encode(listOf(list), todos, "رضا"))!!
        assertEquals("رضا", s.from)
        assertEquals(listOf(list.copy(id = 0)), s.lists)
        assertEquals(todos, s.todos)
        assertNull(Todos.decode("hello"))
    }

    @Test fun mergeNewestWinsAndAddsNew() {
        val mine = listOf(t("a", "نون", 10).copy(id = 7), t("b", "شیر", 10).copy(id = 8))
        val theirs = listOf(t("a", "نون", 20, done = true), t("b", "شیر قدیمی", 5), t("c", "تخم‌مرغ", 15))
        val m = Todos.merge(listOf(list), mine, listOf(list), theirs)
        val byUid = m.todos.associateBy { it.uid }
        assertTrue(byUid.getValue("a").done)           // their newer tick wins
        assertEquals(7L, byUid.getValue("a").id)       // and keeps my row id
        assertEquals("شیر", byUid.getValue("b").title) // my newer title stays
        assertEquals(0L, byUid.getValue("c").id)        // new one: to be inserted
        assertEquals(1, m.added); assertEquals(1, m.changed)
    }

    @Test fun deletedStaysDeleted() {
        val m = Todos.merge(emptyList(), listOf(t("a", "x", 30, deleted = true)), emptyList(), listOf(t("a", "x", 20)))
        assertTrue(m.todos.single().deleted)
    }

    @Test fun textChecklist() {
        val txt = Todos.asText(list, listOf(t("a", "نون", 1), t("b", "شیر", 1, done = true).copy(assignee = "علی")))
        assertTrue(txt.contains("☐ نون"))
        assertTrue(txt.contains("☑ شیر  ·  علی"))
    }

    @Test fun repeatAndPrioritySurviveTheSharedFile() {
        val todos = listOf(t("a", "گزارش هفتگی", 5).copy(repeat = Todos.REPEAT_WEEKLY, priority = Todos.PRIORITY_URGENT))
        val back = Todos.decode(Todos.encode(listOf(list), todos, "رضا"))!!
        assertEquals(Todos.REPEAT_WEEKLY, back.todos.single().repeat)
        assertEquals(Todos.PRIORITY_URGENT, back.todos.single().priority)
        // A file from the older version (no repeat/priority columns) still opens with defaults.
        val old = Records.encode(
            listOf(
                listOf("shakhegav-todos", "1", "سارا"),
                listOf("list", "L1", "کار", "123", "1"),
                listOf("todo", "x", "L1", "نون", "0", "0", "0", "0", "", "", "1", "0"),
            ),
        )
        val s = Todos.decode(old)!!
        assertEquals("", s.todos.single().repeat)
        assertEquals(Todos.PRIORITY_NONE, s.todos.single().priority)
        assertEquals("نون", s.todos.single().title)
    }

    @Test fun nextRepeatMovesTheDate() {
        val mon = Jalali.toEpochDay(1405, 9, 16) // Monday
        assertEquals(mon + 1, Todos.nextRepeatDay(mon, Todos.REPEAT_DAILY, mon))
        assertEquals(mon + 7, Todos.nextRepeatDay(mon, Todos.REPEAT_WEEKLY, mon))
        assertEquals(Jalali.toEpochDay(1405, 10, 16), Todos.nextRepeatDay(mon, Todos.REPEAT_MONTHLY, mon))
        // Ticked late: the next one is never in the past.
        assertEquals(mon + 1, Todos.nextRepeatDay(mon - 5, Todos.REPEAT_DAILY, mon))
        assertEquals(mon + 1, Todos.nextRepeatDay(mon - 20, Todos.REPEAT_WEEKLY, mon))
        // Monthly on the 31st clamps to the shorter month.
        val m31 = Jalali.toEpochDay(1405, 6, 31)
        assertEquals(Jalali.toEpochDay(1405, 7, 30), Todos.nextRepeatDay(m31, Todos.REPEAT_MONTHLY, m31))
        // The copy: new uid, open, same hour, reminder moves with it; seconds of a non-repeating task is null.
        val due = 1_800_000_000_000L
        val task = t("a", "ورزش", 1).copy(due = due, remindAt = due + 1, repeat = Todos.REPEAT_DAILY, done = true, priority = Todos.PRIORITY_HIGH)
        val day = java.time.Instant.ofEpochMilli(due).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val next = Todos.nextOccurrence(task, day, { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay() }, 42)!!
        assertTrue(next.uid != task.uid)
        assertTrue(!next.done)
        assertEquals(due + 86_400_000L, next.due)
        assertEquals(due + 86_400_000L, next.remindAt)
        assertEquals(Todos.REPEAT_DAILY, next.repeat)
        assertEquals(Todos.PRIORITY_HIGH, next.priority)
        assertEquals(42L, next.updated)
        assertNull(Todos.nextOccurrence(task.copy(repeat = ""), day, { it / 86_400_000L }))
    }

    @Test fun sortsByPriorityAndSearches() {
        val urgent = t("u", "گزارش فروش", 1).copy(priority = Todos.PRIORITY_URGENT)
        val high = t("h", "جلسه", 1).copy(priority = Todos.PRIORITY_HIGH)
        val dated = t("d", "خرید نان", 1).copy(due = 100L)
        val undated = t("n", "ایده", 1)
        assertEquals(listOf("u", "h", "d", "n"), Todos.sortByPriority(listOf(undated, dated, high, urgent)).map { it.uid })
        assertEquals(listOf("h"), Todos.search(listOf(urgent, high, dated, undated), "جلسه").map { it.uid })
        assertEquals(listOf("u"), Todos.search(listOf(urgent, high, dated), "فروش").map { it.uid })
        assertEquals(4, Todos.search(listOf(urgent, high, dated, undated), "  ").size)
        // Deleted tasks never show up in search results.
        assertEquals(0, Todos.search(listOf(urgent, undated.copy(deleted = true)), "ایده").size)
        assertEquals(1, Todos.search(listOf(urgent, undated), "ایده").size)
    }
}
