package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class CueTest {
    private val now = LocalDateTime.of(2026, 12, 26, 13, 6, 20) // a Saturday
    private fun w(s: String) = When.moment(s, now)?.toString()
    private fun p(id: String, name: String, family: String = "", nick: String = "", star: Boolean = false) = Contact(id = id, name = Name(given = name, family = family), nicknames = listOf(nick).filter { it.isNotEmpty() }, starred = star)

    @Test fun times() {
        assertEquals(listOf("2026-12-26T13:22", "2026-12-26T15:07", "2026-12-26T13:37", "2026-12-27T17:00", "2026-12-26T17:30", "2026-12-26T21:15", "2026-12-28T09:00", "2026-12-26T20:00", "2026-12-26T18:00", "2026-12-27T09:00", "2026-12-27T10:00", "2026-12-26T14:07"),
            listOf("call mom in 15 mins", "in 2 hours", "after half an hour", "call Ravi tomorrow at 5", "at 5:30pm", "ring her 21:15", "Monday morning", "tonight", "this evening", "9 am", "tomorrow by 10", "in an hour").map(::w))
        for (s in listOf("call Ravi tomorrow", "flat 402", "pay 500", "at 5 days", "meet on 12/01/2027", "in 3 days", "1990")) assertNull(s, w(s))
    }
    @Test fun words() {
        assertEquals(listOf("call mom", "call Ravi", "wish Anu", "pay rent", "tomorrow", "meet Kiran, bring the file"), listOf("call mom in 15 mins", "call Ravi tomorrow at 5", "wish Anu on Monday", "pay rent on 5 January", "tomorrow", "meet Kiran next week, bring the file").map(When::strip))
        assertNull(When.date("call him tomorrow", now.toLocalDate())); assertEquals("2027-03-05", When.date("lease ends 5 March", now.toLocalDate()).toString())
    }
    @Test fun people() {
        val amma = p("m", "Amma"); val ravi = p("r", "Ravi", "Kumar", star = true); val ravi2 = p("r2", "Ravi", "Teja"); val will = p("w", "Will"); val lakshmi = p("l", "Lakshmi"); val all = listOf(amma, ravi2, ravi, will, lakshmi, p("t", "రాజు"))
        fun who(s: String, me: Contact? = null) = Cue.who(s, all, me).map { it.id }
        assertEquals(listOf("m"), who("call mom in 15 mins")); assertEquals(listOf("r", "r2"), who("call Ravi tomorrow")); assertEquals(listOf("r2"), who("call ravi teja tomorrow")); assertEquals(emptyList<String>(), who("I will call")); assertEquals(listOf("t"), who("ring Raju"))
        assertEquals("a linked mother comes first", listOf("l"), who("call mom", Contact(relations = listOf(Relation("Lakshmi", "mother", "l")))))
        val q = Cue.read("Call mom in 15 mins", all, now); assertEquals(listOf("Call mom", "2026-12-26", "13:22", Deed.CALL), listOf(q.what, q.on, q.at, q.act)); assertEquals(Deed.WRITE, Cue.act("whatsapp Ravi to call")); assertTrue(Cue.asks("who fixed the leak") && !Cue.asks("call mom"))
    }
    @Test fun reminderKeepsItsTime() { val f = listOf(FollowUp("2026-12-26", "Call\nmom", "13:22"), FollowUp("2026-12-27", "2026-12-27T10:00 is a trick")); val c = Contact(name = Name(given = "A")).withFollowUps(f).tidy(); assertEquals(f, c.followUps); assertEquals("2026-12-26T13:22", f[0].moment().toString()); assertNull(f[1].moment()) }
    @Test fun callers() {
        fun t(s: String?) = Caller.read(s).title("+918067337200")
        assertEquals(listOf("Spam: +918067337200", "Spam: Rahul Loans", "Spam: HDFC BANK", "RAVI KUMAR", "+918067337200", "+918067337200", "Spam: +918067337200", "Priya Idea Works", "Spam: Acme"), listOf("Airtel Warning: SPAM", "Airtel Warning: SPAM Rahul Loans", "Suspected Spam - HDFC BANK", "RAVI KUMAR", null, "Unknown", "Spam Risk", "Priya Idea Works", "[SPAM] Acme").map(::t))
    }
    @Test fun wholeBook() {
        var sent = ""; val c = Contact(id = "a", name = Name(given = "Anu"), phones = listOf(Entry("+919848000006", "mobile")), emails = listOf(Entry("anu@x.in")), notes = listOf("PIN 4471. Return her drill by 5 March"), privacy = Privacy.PRIVATE); val day = LocalDate.of(2026, 12, 26)
        val m = Mind { _, u, _ -> sent = u; if ("Question" in u) "PEOPLE: 1\nANSWER: Anu" else "1: Return her drill\n1: buy a boat\n9: x" }
        assertEquals(listOf("a"), Brain(true, m).ask("whose number ends 006", listOf(c)).people); assertTrue(sent, "+919848000006" in sent && "anu@x.in" in sent && "4471" in sent)
        assertEquals(listOf(Brain.Idea("a", "Return her drill", "2027-03-05")), Brain(true, m).ideas(listOf(c), day)); sent = ""; assertEquals(0, Brain(m).ideas(listOf(c), day).size); assertEquals("", sent)
        assertEquals(0, Brain(true) { _, _, _ -> "1: Buy a boat for the trip" }.ideas(listOf(c), day).size)
    }
    @Test fun briefSaysOnlyWhatIsThere() {
        val f = listOf("Call mom, today at 1:22 PM", "Missed call from Ravi"); assertEquals("Call mom at 1:22 PM.", Brain { _, _, _ -> "\"Call mom at 1:22 PM.\"" }.brief(f, "this afternoon", "")); assertEquals("", Brain { _, _, _ -> "Call mom at 4 PM." }.brief(f, "this afternoon", ""))
    }
}
