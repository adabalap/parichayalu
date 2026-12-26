package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class SharedTest {
    private val ph = Phones("91", 10); private val desk = "+91 40 2345 0000"
    private fun p(id: String, name: String, family: String = "", vararg n: String, org: String = "", mail: String = "") = Contact(id = id, name = Name(given = name, family = family), phones = n.map { Entry(it, "work") }, company = org, emails = listOf(mail).filter { it.isNotEmpty() }.map { Entry(it) })
    private val team = listOf(p("k", "Kulasekar", "Damodharan", "04023450000", org = "Acme"), p("m", "Munazeera", "Mustafa", desk, "+91 98480 00001", org = "Acme"), p("s", "Saravanan", "Rajagopal", "040-2345-0000", org = "acme"), p("s2", "Saravanan", "", desk), p("x", "Else", "", "+91 98480 00009"))

    @Test fun oneCardNotManyPairs() {
        val s = Shared.find(team, ph).single(); assertEquals(listOf("+914023450000", 4, "Acme", true), listOf(s.value, s.people.size, s.company, s.desk)); assertEquals("Acme reception", s.deskName()); assertEquals(listOf("k", "s", "s2"), s.stranded.map { it.id })
        assertEquals("settled stays settled", 0, Shared.find(team, ph, setOf(s.key)).size); assertEquals("until someone else gets it", 1, Shared.find(team + p("n", "New", "", desk), ph, setOf(s.key)).size)
        val all = s.toDesk("Acme reception"); val made = all[0]; assertEquals(5, all.size); assertEquals("Acme reception", made.label)
        val now = (team.associateBy { it.id } + all.associateBy { it.id }).values.toList(); assertEquals(0, Shared.find(now, ph).size); assertEquals(listOf("+91 98480 00001"), now.first { it.id == "m" }.phones.map { it.value })
        assertEquals("each keeps a way back to the desk", Relation("Acme reception", "office", made.id), now.first { it.id == "k" }.relations.single()); assertEquals(1, now.count { c -> c.phones.any { ph.same(it.value, desk) } })
    }
    @Test fun ownerAndFamily() {
        val home = listOf(p("a", "Anu", "Reddy", "04027000000"), p("r", "Ravi", "Reddy", "04027000000"), p("j", "Jaya", "Reddi", "04027000000")); val s = Shared.find(home, ph).single(); assertFalse(s.desk); assertEquals("Reddy family", s.groupName())
        assertEquals(listOf("r", "j"), s.toOwner("a").map { it.id }); assertTrue(s.toOwner("a").all { it.phones.isEmpty() }); assertEquals("Anu or 2 others", Shared.names(home, "or")); assertEquals("Anu or Ravi", Shared.names(home.take(2), "or"))
        assertEquals("one person saved twice is a double, not a shared number", 0, Shared.find(listOf(p("1", "Suresh", "K", desk), p("2", "Suresh", "", desk)), ph).size); assertEquals("Suresh K", Shared.names(listOf(p("2", "Suresh", "", desk), p("1", "Suresh", "K", desk)), "or"))
        assertEquals("an email can be shared too", listOf(true), Shared.find(listOf(p("1", "Anu", mail = "info@acme.in"), p("2", "Ravi", mail = "Info@acme.in")), ph).map { it.email })
    }
    @Test fun elsewhere() {
        val ours = listOf(p("a", "Anu", "Sharma", "+91 98480 00001"), p("b", "Ravi", "", "+91 98480 00002"), p("d", "Desk", "", desk), p("e", "Priya", "Menon"))
        fun o(n: String, ph: List<String>, m: List<String> = emptyList()) = Elsewhere.Other(n, ph, m)
        val got = Elsewhere.additions(ours, listOf(o("Anu Sharma", listOf("9848000001", "+91 98480 00011", desk), listOf("anu@x.in")), o("Ravi", listOf("+91 98480 55555")), o("Priya Menon", listOf("+91 98480 00033")), o("Somebody", listOf("+91 98480 77777"))), ph)
        assertEquals(listOf("a" to listOf("+91 98480 00001", "+91 98480 00011"), "e" to listOf("+91 98480 00033")), got.map { it.after.id to it.after.phones.map { x -> x.value } }); assertEquals(listOf("anu@x.in"), got[0].after.emails.map { it.value })
        assertEquals("two of them elsewhere is a guess, so nothing", 0, Elsewhere.additions(ours, listOf(o("Priya Menon", listOf("+91 98480 00033")), o("Menon Priya", listOf("+91 98480 00034"))), ph).size)
    }
    @Test fun looseWords() {
        val now = LocalDateTime.of(2026, 12, 26, 11, 0); val pl = Contact(id = "y", name = Name(given = "Yadagiri"), jobTitle = "Plumber", notes = listOf("Fixed the terrace line")); val all = listOf(pl, p("a", "Anu"))
        assertEquals(listOf("y"), Cue.who("ring the plumber", all).map { it.id }); assertTrue(Cue.vague("ring the plumber after lunch", Cue.read("ring the plumber after lunch", all, now)))
        val q = Brain { _, _, _ -> "WHO: plumber\nWHAT: ring the plumber\nWHEN: today at 2 pm" }.understand("ring the plumber after lunch", all, now, null)!!; assertEquals(listOf(listOf("y"), "ring the plumber", "2026-12-26", "14:00"), listOf(q.people.map { it.id }, q.what, q.on, q.at))
        assertNull(Brain { _, _, _ -> "WHO: Batman\nWHAT: fly\nWHEN: none" }.understand("ring the plumber after lunch", all, now, null))
        assertEquals("Your plumber, who fixed the terrace line.", Brain { _, _, _ -> "Your plumber, who fixed the terrace line." }.recall(pl, "", LocalDate.of(2026, 12, 26))); assertEquals("", Brain { _, _, _ -> "He fixed 3 taps." }.recall(pl, "", LocalDate.of(2026, 12, 26)))
    }
    @Test fun backToAPointLongAgo() {
        val book = ContactBook(MemoryStore()); book.save(p("a", "Anu")); book.save(p("b", "Ravi")); val point = book.mark("Long ago")
        book.save(p("a", "Anu", "Changed early")); book.delete(listOf("b")); repeat(150) { book.save(p("c", "Busy$it")) }
        book.goBack(point); assertEquals("changes older than the last hundred count too", listOf("a" to "Anu", "b" to "Ravi"), book.all().map { it.id to it.label }.sortedBy { it.first })
    }
}
