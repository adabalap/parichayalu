package com.adabala.parichayalu.core

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class SeekTest {
    private val day = 86_400_000L; private val now = LocalDate.of(2026, 12, 30).atTime(10, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli(); private val phones = Phones()
    private fun p(id: String, given: String, n: String, work: String = "", area: String = "", company: String = "", groups: List<String> = emptyList(), notes: List<String> = emptyList(), privacy: Privacy = Privacy.FULL, dates: List<Entry> = emptyList()) =
        Contact(id = id, name = Name(given = given), phones = listOf(Entry("98480000$n", "mobile")), jobTitle = work, company = company, addresses = if (area.isEmpty()) emptyList() else listOf(Address(extended = area)), groups = groups, notes = notes, privacy = privacy, dates = dates)
    private val book = listOf(p("a", "Balu", "01", "Plumber", "KPHB", groups = listOf("Services")), p("b", "Chandu", "02", "Plumber", "Miyapur", groups = listOf("Services"), notes = listOf("Fixed the terrace leak last June")), p("c", "Dasu", "03", "Electrician", "KPHB", groups = listOf("Services")),
        p("d", "Meera", "04", "Architect", company = "Amex", groups = listOf("Friends"), dates = listOf(Entry("2010-05-12", "anniversary"))), p("e", "Suresh", "05", groups = listOf("Friends"), notes = listOf("Took my drill")), p("f", "Secret", "06", "Detective", groups = listOf("Hush"), privacy = Privacy.PRIVATE))
    private val calls = listOf(CallEntry(1, "9848000004", now - 5 * day, CallKind.OUTGOING, 60), CallEntry(1, "9848000005", now - 300 * day, CallKind.OUTGOING, 60), CallEntry(1, "9848000001", now - 400 * day, CallKind.OUTGOING, 60))
    private val finder = Finder(book, Talks(book, calls, phones), phones, now); private val asked = ArrayList<String>()
    private fun seek(q: String, vararg says: String, full: Boolean = false): Brain.Answer { asked.clear(); var i = 0; return Brain(full) { s, u, _ -> asked += "$s\n$u"; says.getOrElse(i++) { "" } }.seek(q, finder) }
    private fun plain(q: String) = Wishes(Search(book), calls, phones, now, ZoneId.of("Asia/Kolkata")).read(q)

    @Test fun simpleQuestionsNeedNoModel() {
        assertEquals(listOf("a"), plain("plumbers near KPHB")!!.people.map { it.id }); assertEquals(listOf("Work: Plumber", "Area: KPHB"), plain("plumbers near KPHB")!!.said)
        assertEquals(listOf("e"), plain("friends I haven't called in 6 months")!!.people.map { it.id }); assertEquals(listOf("d"), plain("wedding anniversary in May")!!.people.map { it.id })
        assertNull("one word the book doesn't know", plain("plumbers near Atlantis")); assertNull(plain("who can fix my tap"))
    }
    @Test fun aNeedBecomesAJob() {
        val a = seek("who can fix my tap in Miyapur", "WORK: Plumber\nAREA: Miyapur"); assertEquals(listOf("b"), a.people); assertEquals(listOf("Work: Plumber", "Area: Miyapur"), a.clues.map { it.label }); assertFalse(a.read); assertEquals(1, asked.size)
        assertFalse("nobody is shown to the model", asked.any { "Balu" in it || "98480" in it || "terrace" in it }); assertFalse("nor what only private people have", "Detective" in asked[0] || "Hush" in asked[0])
        assertEquals("one tap away from everyone who fits", listOf("a", "b"), finder.find(a.clues.dropLast(1)).map { it.id })
    }
    @Test fun aJobInTheNameOrANoteCounts() {
        val f = Finder(book + p("n", "Ravi Plumber Nagaram", "07") + p("m", "Yadagiri", "08", notes = listOf("Plumber, Kompally side")) + p("g", "Ganesh", "09", "Gardener", "Nagaram"), Talks(book, calls, phones), phones, now)
        fun ask(q: String, say: String) = Brain { s, u, _ -> asked += "$s\n$u"; say }.seek(q, f)
        assertEquals(listOf("m"), ask("who can stop a tap in Kompally", "WORK: Plumber\nAREA: Kompally").people); assertEquals(listOf("n"), ask("someone for a tap in Nagaram", "WORK: Plumber\nAREA: Nagaram").people)
        assertEquals("their own details come first", listOf("a", "b", "n", "m"), ask("a plumber", "WORK: Plumber").people); assertEquals("nobody at all", listOf("Pluto"), ask("a plumber on Pluto", "WORK: Plumber\nAREA: Pluto").missing)
        assertTrue("a trade kept only in names is on offer", "Plumber" in Finder(listOf(p("n", "Ravi Plumber", "07")), Talks(emptyList(), emptyList(), phones), phones, now).offer(Kind.WORK, 1800, false))
    }
    @Test fun inventedPartsAreDropped() {
        val a = seek("who can fix my tap", "WORK: Plumber, Astronaut\nAREA: Miyapur\nCOMPANY: Google\nNOT CALLED: 3 months\nBIRTHDAY: May\nNAME: Ravi"); assertEquals(listOf("Plumber"), a.clues.map { it.text }); assertEquals(listOf("a", "b"), a.people)
        assertEquals("a guessed group gives way", listOf("a", "b"), seek("plumbers please", "WORK: Plumber\nGROUP: Friends").people)
    }
    @Test fun timeComesFromTheQuestion() {
        assertEquals(listOf("e"), seek("which friends did I not speak to for six months", "GROUP: Friends\nNOT CALLED: 6 months").people); assertEquals(180, finderDays("which friends did I not speak to for six months", "NOT CALLED: 6 months"))
        assertEquals("the longest first", listOf("e", "d"), seek("friends I haven't talked to in a day", "GROUP: Friends\nNOT CALLED: 1 day").people); assertNotNull(finderDays("who have I not called in ages", "NOT CALLED: 1 year")); assertNull(finderDays("who have I not called in 2 weeks", "NOT CALLED: 5 months"))
    }
    private fun finderDays(q: String, say: String) = Brain { _, _, _ -> say }.query(q, finder).clues.firstOrNull { it.kind == Kind.QUIET }?.n
    @Test fun aPlaceNobodyLivesInIsSaidSo() { val a = seek("plumber in Atlantis", "WORK: Plumber\nAREA: Atlantis"); assertEquals(emptyList<String>(), a.people); assertEquals(listOf("Atlantis"), a.missing); assertEquals(listOf("a", "b"), finder.find(a.clues.filter { it.text != "Atlantis" }).map { it.id }) }
    @Test fun notesAreReadOnlyForWhatHappened() {
        val a = seek("who took my drilling machine", "NOTES: took, borrowed, drill, tool", "PEOPLE: 1\nANSWER: Suresh took your drill"); assertEquals(listOf("e"), a.people); assertTrue(a.read); assertEquals(2, asked.size); assertTrue("the drill's note comes first", "1. Suresh" in asked[1])
        val b = seek("which plumber fixed the terrace", "WORK: Plumber\nNOTES: terrace, roof, leak", "PEOPLE: 1\nANSWER: Chandu fixed it"); assertEquals(listOf("b"), b.people); assertFalse("only plumbers' notes", "Suresh" in asked[1])
        assertEquals("notes are silent", listOf("a", "b"), seek("which plumber has a red van", "WORK: Plumber\nNOTES: red, van", "PEOPLE: none\nANSWER: none").people)
    }
    @Test fun nonsenseFindsNobody() { for (s in listOf("", "I think you should call Balu, he is great!", "WORK:\nAREA: none", "{\"work\":\"Plumber\"}", "PEOPLE: 1, 2, 3")) { val a = seek("what is the meaning of life", s, s.takeIf { "PEOPLE" !in it } ?: "none"); assertEquals(s, emptyList<String>(), a.people) } }
    @Test fun oddAnswersNeverBreakIt() { val r = java.util.Random(5); val bits = listOf("WORK:", "AREA:", "NOT CALLED:", "Plumber", "KPHB", "99999999999 months", "\n", ",", "**", "NOTES:", "NAME:", "\u0c30\u0c35\u0c3f", "none", "BIRTHDAY: 13", "GROUP: Friends", ":", "[hidden]"); val ids = book.map { it.id }.toSet()
        repeat(3000) { val say = (0..r.nextInt(12)).joinToString(" ") { bits[r.nextInt(bits.size)] }; assertTrue(seek("plumber in KPHB not called for 3 months", say, say).people.all { it in ids }) } }

    @Test fun couplesHaveOneAnniversary() {
        val wed = listOf(Entry("2016-12-30", "anniversary")); val anu = Contact(id = "x", name = Name(given = "Anu"), dates = wed, relations = listOf(Relation("Ram", "spouse", "y"))); val ram = Contact(id = "y", name = Name(given = "Ram"), dates = wed)
        val u = Calendar.upcoming(listOf(anu, ram, book[3]), LocalDate.of(2026, 12, 30)); assertEquals(1, u.size); assertEquals("Ram" to 10, u[0].with!!.name.given to u[0].years); assertEquals("x", ram.partner(listOf(anu, ram))!!.id); assertNull(book[0].partner(book))
        assertEquals("strangers with the same day stay two", 2, Calendar.upcoming(listOf(anu.copy(relations = emptyList()), ram), LocalDate.of(2026, 12, 30)).size)
    }
    @Test fun daysInOneLine() {
        val o = OneLine(book); val d = o.read("Kavitha Rao, birthday 5 Jan 1986, wedding anniversary 12th May 98480 00123"); assertEquals(listOf("Kavitha", "Rao", "1986-01-05", "--05-12"), listOf(d.given, d.family, d.birthday, d.anniversary)); assertEquals(listOf("98480 00123"), d.phones); assertEquals("", d.note)
        assertEquals("--05-12", o.read("Anu anniversary 12/05").anniversary); for (s in listOf("Born Again Church 9848000077", "Anu birthday 45 Jan", "Anu birthday 9848000077", "Anniversary Hall 12")) assertEquals(s, "" to "", o.read(s).let { it.birthday to it.anniversary })
    }
}
