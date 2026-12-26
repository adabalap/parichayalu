package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RulesTest {
    private val ph = Phones()
    private fun p(id: String, given: String, family: String = "", phone: String = "", company: String = "", email: String = "", vararg g: String) =
        Contact(id = id, name = Name(given = given, family = family), phones = listOfNotNull(phone.takeIf { it.isNotEmpty() }?.let { Entry(it, "mobile") }), company = company, emails = listOfNotNull(email.takeIf { it.isNotEmpty() }?.let { Entry(it) }), groups = g.toList()).tidy()
    private fun r(s: String) = Rule.read(s, "r")!!
    private fun Rule.on(l: List<Contact>) = l.mapNotNull { run(it, ph) }

    private val homes = listOf(p("a", "Nagaram HC Ravi"), p("b", "Nagaram", "HC Suresh"), p("c", "NAGARAM HC Meera Nair"), p("d", "Nagaram H.C. Anu"), p("e", "Nagaram HC-Kiran"), p("f", "Nagaram HC"), p("g", "Nagaram Sai"), p("h", "Nagaram HC - Latha"), p("i", "Nagaram HC (Vamsi)"), p("j", "Nagaram HCKiran"), Contact(id = "k", displayName = "Nagaram HC, Sneha").tidy())
    @Test fun aPrefixBecomesAGroup() {
        val done = r("if name starts Nagaram HC\nthen move group Nagaram HC").on(homes)
        assertEquals(listOf("Ravi", "Suresh", "Meera Nair", "Anu", "Kiran", "Latha", "Vamsi", "Sneha"), done.map { it.after.label }); assertTrue(done.all { it.after.groups == listOf("Nagaram HC") })
        assertEquals("tidy finds it alone", "Nagaram HC", Tidy.find(homes).first().word); assertEquals(8, Tidy.place("Nagaram HC", Spot.GROUP, homes).size)
        assertEquals("one edit teaches the rest", 7, Lessons.learn(homes[0], homes[0].copy(name = Name(given = "Ravi"), groups = listOf("Nagaram HC")), homes)!!.edits.size)
    }
    @Test fun firstNamesAreNotGroups() = assertEquals(emptyList<String>(), Tidy.find((1..7).map { p("r$it", "Ravi", "Teja$it", "+91 98480 0000$it") } + (1..4).map { p("s$it", "Sai Krishna", "K$it", "+91 98480 0001$it") }).mapNotNull { it.word })
    @Test fun findReplaceAndClear() {
        val l = listOf(p("a", "Ravi", company = "Amex India", email = "r@old.com", g = arrayOf("Work")).copy(notes = listOf("met at Amex", "tall")), p("b", "Meera", company = "Citi", phone = "1800 123 456"), p("c", "Anu", company = "Framex"))
        assertEquals(listOf("American Express India"), r("if company has amex\nthen replace American Express").on(l).map { it.after.company }); assertEquals(listOf("India"), r("if company starts Amex\nthen remove").on(l).map { it.after.company })
        assertEquals(listOf("met at", "tall"), r("if note has Amex\nthen remove").on(l).single().after.notes); assertEquals("r@new.com", r("if email ends @old.com\nthen replace @new.com").on(l).single().after.emails[0].value)
        val w = r("if group is work\nthen clear company\nthen clear note\nthen set area KPHB").on(l).single(); assertEquals(listOf("", "", "KPHB"), listOf(w.after.company, w.after.notes.joinToString(), w.after.area)); assertTrue(w.what.contains("Company: Amex India removed"))
        assertEquals(listOf("b"), l.filter { r("if number starts 1800\nthen delete").fits(it, ph) }.map { it.id }); assertTrue("never by itself", r("if number starts 1800\nthen delete").on(l).isEmpty())
        assertEquals("nothing to clear is no change", 0, r("then clear birthday").on(l).size); assertEquals(listOf("Amex India"), r("if company has Amex\nthen set company Citi").on(l).single().after.pastCompanies)
        assertEquals("the last number isn't cleared from someone with nothing else", 0, r("then clear number").on(listOf(Contact(id = "x", phones = listOf(Entry("9848000001", ""))).tidy())).size)
    }
    @Test fun numbersNamesAndTheRest() {
        assertEquals(listOf("+91 98480 00001", "+1 415 555 0132", "1800123456", "+971 501 234 567", "9848000001,,22"), listOf("098480-00001", "+14155550132", "1800123456", "+971501234567", "9848000001,,22").map { written(it, ph) })
        assertEquals("Ravi Teja", r("then plain").on(listOf(p("a", "Ravi 😀⭐", "Teja ❤️"))).single().after.label); assertEquals("అను", Contact(id = "a", name = Name(given = "అను 🌸")).let { r("then plain").run(it, ph)!!.after.label }); assertEquals(0, r("then plain").on(listOf(p("a", "లక్ష్మి"), p("b", "O'Neil-Smith Jr."))).size)
        assertEquals(Way.WHATSAPP, r("if name has ravi\nthen call whatsapp").on(listOf(p("a", "Ravi"))).single().after.callBy)
        val old = p("a", "Dr", phone = "04023450000"); assertEquals(listOf("+914023450000"), r("if number starts 040\nthen replace +9140").on(listOf(old)).map { it.after.phones[0].value })
        assertEquals(listOf("a"), listOf(p("a", "x", phone = "+91 98480 00001"), p("b", "y", phone = "+1 984 800 0001")).filter { r("if number starts 98480\nthen delete").fits(it, ph) }.map { it.id })
    }
    @Test fun rulesReadAndWriteThemselves() {
        for (s in STARTERS) { val full = s.second.copy(tests = s.second.tests.map { it.copy(text = "Nagaram HC") }, steps = s.second.steps.map { if (it.act in setOf(Do.SET, Do.JOIN, Do.REPLACE)) it.copy(text = "New value") else it }); assertEquals(full, Rule.read(full.write(), full.id)); assertNull(full.title, full.missing()) }
        assertEquals("If name starts with \"Nagaram HC\": move it to the group \"Nagaram HC\"", r("if name starts Nagaram HC\nthen move group").title); assertNotNull(Rule("x", emptyList(), listOf(Step(Do.DELETE))).missing())
        for (bad in listOf("", "hello", "if name starts\nthen remove", "if colour is red\nthen delete", "then explode", "then clear name")) assertNull(bad, Rule.read(bad, "x"))
    }
    @Test fun moreToTidy() {
        fun k(l: List<Contact>, key: String) = Tidy.find(l).singleOrNull { it.key == key }
        assertEquals(listOf("Ravi" to "98480 00001"), k(listOf(p("a", "Ravi 98480 00001")), "inname")!!.edits.map { it.after.label to it.after.phones[0].value }); assertEquals("Ravi Reddy", k(listOf(p("a", "Reddy, Ravi")), "commas")!!.edits.single().after.label); assertNull(k(listOf(p("a", "Ravi, plumber")), "commas"))
        assertEquals("Amex", k(listOf(p("a", "A", company = "Amex", email = "a@amex.com"), p("b", "B", company = "Amex", email = "b@amex.com"), p("c", "C", email = "c@amex.com"), p("d", "D", email = "d@gmail.com")), "mail")!!.edits.single().after.company)
        assertEquals(listOf("d"), k((1..3).map { p("$it", "P$it", company = "Amex", g = arrayOf("Work")) } + p("d", "D", company = "amex"), "teams")!!.edits.map { it.before.id })
        assertEquals("Infosys", k(listOf(p("a", "A", company = "Infosys"), p("b", "B", company = "Infosys"), p("c", "C", company = "Infosys Ltd.")), "spellings")!!.edits.single().after.company); assertEquals(1, k(listOf(p("a", "A", email = "a@b"), p("b", "B", email = "x@y.co")), "mails")!!.people.size)
    }
    private val people = listOf(p("a", "Yadagiri", phone = "9848000077").copy(jobTitle = "Plumber", notes = listOf("Fixed the terrace line")), p("b", "Ravi", g = arrayOf("Friends")), p("s", "Secret").copy(notes = listOf("terrace"), privacy = Privacy.PRIVATE), p("c", "Anu"))
    @Test fun requestsForNumbersAndClearing() {
        val w = Wishes(Search(people + p("n", "Sales", phone = "1800 111 222") + homes), emptyList(), ph, 0, ZoneOffset.UTC); fun q(s: String) = w.read(s)!!
        assertEquals(Act.DELETE to listOf("n"), q("delete numbers starting with 1800").let { it.act to it.people.map { p -> p.id } }); assertEquals(listOf("a"), q("numbers ending with 077").people.map { it.id }); assertEquals(9, q("names starting with Nagaram HC").people.size.let { if (it >= 9) 9 else it })
        q("clear notes for everyone").let { assertEquals(Act.CLEAR to Field.NOTE, it.act to it.field); assertEquals(2, it.people.size) }; assertEquals(listOf("b"), q("empty the groups of friends").people.map { it.id }); assertNull(w.read("clear everything"))
    }
    @Test fun aModelIsCheckedNotTrusted() {
        var sent = ""; fun brain(out: String) = Brain { s, u, _ -> sent = s + u; out }
        assertEquals(Brain.Answer(listOf("a"), "Yadagiri fixed it."), brain("PEOPLE: 1, 99\nANSWER: Yadagiri fixed it.").ask("who fixed our terrace leak", people)); assertTrue("1. Yadagiri: Plumber" in sent); assertFalse("numbers stay here", "98480" in sent); assertFalse("private people too", "Secret" in sent)
        assertEquals(Brain.Answer(emptyList(), ""), brain("I think it was Bob!").ask("terrace", people))
        assertEquals("if name starts Nagaram HC\nthen move group Nagaram HC", brain("```\nif name starts Nagaram HC\nthen move group Nagaram HC\n```").rule("take nagaram hc off names and make it a group", emptyList(), "x")!!.write()); assertNull("words nobody said", brain("if name starts Ravi\nthen delete").rule("tidy up please", emptyList(), "x")); assertNull(brain("then delete").rule("delete", emptyList(), "x"))
        val note = "Spoke to Ravi, he moved to Amex and lives in Miyapur now. Send the caterer's number on Tuesday"; val fri = LocalDate.of(2026, 12, 25); val ravi = p("b", "Ravi", company = "Citi")
        val f = brain("COMPANY: Amex\nWORK: none\nAREA: Kukatpally\nNICKNAME: Ravi\nTODO: Send the caterer's number").sort(note, ravi, fri); assertEquals("Kukatpally was never said", listOf("Company: Citi → Amex", "Remind me on 29 December: Send the caterer's number"), f.map { it.title })
        val done = f.fold(ravi) { c, x -> x.apply(c) }; assertEquals("Amex" to listOf("Citi"), done.company to done.pastCompanies); assertEquals("2026-12-29", done.followUps.single().on)
        assertEquals(Spot.GROUP, brain("**GROUP**").guess("Nagaram HC", listOf("Nagaram HC Ravi"))); assertNull(brain("NAME").guess("Teja", emptyList())); assertEquals("Happy birthday, Ravi!", brain("\"Happy birthday, Ravi!\"").message(ravi, "birthday", ""))
        assertTrue(Brain.shortlist("plumber", (1..900).map { people[0].copy(id = "$it") }, 7000).sumOf { it.second.length } <= 7000)
    }

    @Test fun secretsInNotesStayHere() {
        assertEquals("Gate [hidden], call [hidden] or [hidden], born 12/05/1990, flat 402, [hidden]", Brain.plain("Gate 4471, call 98480 33301 or +91-98480-33301, born 12/05/1990, flat 402, ravi@x.in"))
        var sent = ""; val b = Brain { _, u, _ -> sent += u; "COMPANY: Amex" }; val day = LocalDate.of(2026, 12, 25)
        val open = Contact(id = "o", name = Name(given = "Ravi 9848033301"), notes = listOf("PIN 4471, wife Secret Person"), relations = emptyList()); val shut = Contact(id = "s", name = Name(given = "Secret"), notes = listOf("x"), privacy = Privacy.PRIVATE)
        b.ask("who", listOf(open, shut)); b.sort("Works at Amex, 9848033301", open, day); b.message(open, "hi", ""); b.guess("Ravi", listOf("Ravi 9848033301")); assertFalse(sent, "9848033301" in sent || "4471" in sent); assertTrue("[hidden]" in sent)
        sent = ""; assertEquals(0, b.sort("Works at Amex", shut, day).size); assertEquals("", b.message(shut, "hi", "")); assertEquals("", sent)
    }
}
