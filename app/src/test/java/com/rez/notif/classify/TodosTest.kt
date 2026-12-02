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
}
