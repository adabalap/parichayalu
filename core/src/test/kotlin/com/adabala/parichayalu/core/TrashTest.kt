package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class TrashTest {
    private fun p(id: String, name: String, number: String = "", groups: List<String> = emptyList()) = Contact(id = id, name = Name(given = name), phones = listOf(number).filter { it.isNotEmpty() }.map { Entry(it, "mobile") }, groups = groups)
    private val day = 24 * 3_600_000L

    @Test fun deletedPeopleComeBackAsTheyWere() {
        var at = 1000 * day; val s = MemoryStore(); val b = ContactBook(s, now = { at }); val anu = p("a", "Anu", "9848000001", listOf("Work")); b.saveAll(listOf(anu, p("b", "Ravi", "9848000002"), p("c", "Ravi", "9848000002"), p("d", "Sita", "9848000003")))
        at += day; b.delete(listOf("a", "d")); at += day; b.merge("b", listOf("c"))
        assertEquals("joined people aren't gone", setOf("a", "d"), b.gone().map { it.who.id }.toSet()); assertEquals(1001 * day, b.gone()[0].at)
        val back = b.restore(listOf("a", "nobody")); assertEquals(anu, b.get("a")); assertEquals(listOf("d"), b.gone().map { it.who.id }); assertNull("already here", b.restore(listOf("a")))
        b.undo(back!!); assertEquals("undoing puts them back in the trash", setOf("a", "d"), b.gone().map { it.who.id }.toSet())
        at += 366 * day; assertTrue("a year is enough", b.gone().isEmpty())
    }
    @Test fun forgottenIsForgotten() {
        val s = MemoryStore(); val b = ContactBook(s); b.saveAll(listOf(p("a", "Anu"), p("b", "Ravi"))); b.mark("here"); b.delete(listOf("a")); b.save(p("b", "Ravi Rao")); b.forget(listOf("a", "b"))
        assertTrue(b.gone().isEmpty()); assertNull(b.restore(listOf("a"))); assertTrue(s.since(0).none { "a" in it.before || "a" in it.after }); assertEquals("someone in the book keeps their history", 2, s.since(0).count { "b" in it.after }); assertEquals("the mark stays", 3, s.since(0).size)
    }
    @Test fun oldChangesGoButMarkedPointsStillWork() {
        var at = 1000 * day; val s = MemoryStore(); val b = ContactBook(s, now = { at }); b.save(p("a", "Anu")); at += 10 * day; b.save(p("a", "Anu Rao")); at += 400 * day; b.save(p("a", "Anu Reddy"))
        assertEquals(2, b.prune()); assertEquals(1, b.history().size); assertEquals("Anu Reddy", b.get("a")!!.label); at += day; val m = b.mark("Good"); at += day; b.save(p("a", "Oops")); at += 500 * day
        assertEquals(1, b.prune()); b.goBack(m); assertEquals("Anu Reddy", b.get("a")!!.label)
    }
    @Test fun aBackupCarriesTheSetup() {
        val pass = "correct horse battery".toCharArray(); val l = listOf(p("a", "Anu", "9848000001")); val file = Backup.create(l, pass, "{\"seats\":\"a\\nబి\"}"); val o = Backup.openAll(file, pass)
        assertEquals(l, o.contacts); assertEquals("{\"seats\":\"a\\nబి\"}", o.setup); assertEquals("", Backup.openAll(Backup.create(l, pass), pass).setup); assertEquals("nobody yet", "x", Backup.openAll(Backup.create(emptyList(), pass, "x"), pass).setup)
        assertEquals("an older app skips the line", 1, VCard.read("SETUP:abcd\r\n" + VCard.write(l, complete = true)).contacts.size)
    }
    @Test fun aDeletedNumberIsNotOfferedAgain() {
        val ph = Phones("91", 10); val was = p("a", "Anu Rao", "9848000001").let { it.copy(phones = it.phones + Entry("98480 00002"), emails = listOf(Entry("A@x.in"))) }; val now = p("a", "Anu Rao", "9848000001"); val other = listOf(Elsewhere.Other("Anu Rao", listOf("9848000001", "+91 9848000002", "9848000003"), listOf("a@x.in")))
        val no = Elsewhere.refused(was, now, ph); assertEquals(setOf("a|+919848000002", "a|a@x.in"), no); assertEquals(3, Elsewhere.additions(listOf(now), other, ph).single().after.let { it.phones.size })
        val e = Elsewhere.additions(listOf(now), other, ph, no).single().after; assertEquals(listOf("9848000001", "9848000003"), e.phones.map { it.value }); assertTrue(e.emails.isEmpty())
    }
}
