package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class MassTest {
    private fun p(id: String, given: String, family: String = "", phone: String = "", company: String = "", email: String = "", work: String = "", vararg g: String) =
        Contact(id = id, name = Name(given = given, family = family), phones = listOfNotNull(phone.takeIf { it.isNotEmpty() }?.let { Entry(it, "mobile") }), company = company, jobTitle = work, emails = listOfNotNull(email.takeIf { it.isNotEmpty() }?.let { Entry(it) }), groups = g.toList()).tidy()

    @Test fun wordsComeOutOfNames() {
        assertEquals("Ravi", p("a", "Ravi", "Cognizant").withoutWords("cognizant")!!.label); assertEquals("Ravi Teja", p("a", "Ravi Teja (Cognizant)").withoutWords("Cognizant")!!.label)
        assertEquals("Ravi", p("a", "Ravi AC", "Repair").withoutWords("ac repair")!!.label); assertEquals("Ravi", p("a", "Ravi - Amex").withoutWords("amex")!!.label)
        val c = p("a", "Cognizant", "Ravi").withoutWords("Cognizant")!!; assertEquals("Ravi" to "", c.name.given to c.name.family)
        assertNull("nothing would be left", p("a", "Cognizant").withoutWords("cognizant")); assertNull(p("a", "Ravi").withoutWords("avi"))
        assertEquals("Ravi", Contact(displayName = "Ravi Amex").withoutWords("Amex")!!.label)
        assertEquals("a filled place keeps what it has, and the word becomes a note", "Amex" to listOf("Citi"), p("a", "Ravi", company = "Amex").put(Spot.COMPANY, "Citi").let { it.company to it.notes })
    }
    @Test fun oneEditTeachesTheRest() {
        val before = p("a", "Ravi", "Cognizant", "9848000001"); val rest = listOf(p("b", "Meera Cognizant"), p("c", "Sai", "COGNIZANT", company = "Amex"), p("d", "Anu", "Reddy"), p("e", "Cognizant"))
        val l = Lessons.learn(before, before.copy(name = Name(given = "Ravi"), company = "Cognizant"), rest + before)!!
        assertEquals("2 more names have \"Cognizant\" in them", l.title); assertEquals(listOf("Meera" to "Cognizant", "Sai" to "Amex"), l.edits.map { it.after.label to it.after.company }); assertEquals(listOf("Cognizant"), l.edits[1].after.notes)
        assertNull("an ordinary edit teaches nothing", Lessons.learn(p("d", "Anu", "Reddy"), p("d", "Anitha", "Reddy"), rest))
        val s = listOf(p("b", "Meera", company = "Schnieder"), p("c", "Sai", company = "Amex")); val x = p("a", "Ravi", company = "Schnieder")
        assertEquals(listOf("Schneider"), Lessons.learn(x, x.copy(company = "Schneider"), s)!!.edits.map { it.after.company })
        assertNull("he changed jobs, the others didn't", Lessons.learn(x, x.copy(company = "Amex").withPast(listOf("Schnieder")), s))
        assertEquals(listOf("Sai Kumar"), Lessons.learn(p("a", "RAVI TEJA"), p("a", "Ravi Teja"), listOf(p("b", "SAI KUMAR"), p("c", "Anu")))!!.edits.map { it.after.label })
        assertEquals(listOf("+91 98480 00002"), Lessons.learn(before, before.copy(phones = listOf(Entry("+91 98480 00001", "mobile"))), listOf(p("b", "Anu", phone = "098480-00002"), p("c", "Sai", phone = "+1 415 555 0100"), p("d", "Bank", phone = "1800123456")).filter { it.id != "d" })!!.edits.map { it.after.phones[0].value })
        assertEquals(listOf("b"), Lessons.learn(p("a", "Ravi", email = "r@amex.com"), p("a", "Ravi", email = "r@amex.com", company = "Amex"), listOf(p("b", "Anu", email = "a@amex.com"), p("c", "Sai", email = "s@gmail.com")))!!.edits.map { it.after.id })
    }
    @Test fun tidyFindsWhatNeedsDoing() {
        val people = listOf(p("a", "Ravi", "Amex", "9848000001"), p("b", "Meera", "Amex", "+91 98480 00002"), p("c", "Sai", "Amex"), p("d", "ANU REDDY", phone = "+919848000004", company = "Schneider", work = "Plumber"), p("e", "Kiran plumber", company = "schneider"), p("f", "Lakshmi Rao", company = "Schneider"), Contact(id = "g", phones = listOf(Entry("23456", ""))).tidy(), Contact(id = "h", phones = listOf(Entry("+91 98480 00009", ""), Entry("9848000009", ""))).tidy())
        val f = Tidy.find(people); fun k(s: String) = f.single { it.key.startsWith(s) }
        assertEquals(listOf("a", "b", "c"), k("word amex").people.map { it.id }); assertEquals("Amex", k("word amex").word); assertEquals(listOf("e"), k("word plumber").people.map { it.id })
        assertEquals(listOf("Ravi" to "Amex", "Meera" to "Amex", "Sai" to "Amex"), Tidy.place("Amex", Spot.COMPANY, people).map { it.after.label to it.after.company })
        assertEquals(listOf("+91 98480 00001"), k("codes").edits.filter { it.before.id == "a" }.map { it.after.phones[0].value }); assertEquals(listOf("Anu Reddy"), k("capitals").edits.map { it.after.label }); assertEquals(listOf("Schneider"), k("spellings").edits.map { it.after.company })
        assertEquals(1, k("repeats").edits.single().after.phones.size); assertEquals(listOf("c", "e", "f"), k("noway").people.map { it.id }); assertEquals(listOf("g", "h"), k("noname").people.map { it.id })
        assertEquals("a tidy book has nothing to say", emptyList<Finding>(), Tidy.find(listOf(p("a", "Ravi", "Teja", "+91 98480 00001"), p("b", "Meera", "Nair", "+91 98480 00002"))))
        val clan = (1..5).map { p("r$it", "Ravi$it", "Reddy", "+91 98480 0000$it") } + (1..3).map { p("k$it", "Anu$it", "KPHB", "+91 98480 0001$it") }
        assertEquals("a family name is where it belongs", listOf("KPHB"), Tidy.find(clan).mapNotNull { it.word })
        assertEquals("KTR Rao", properCase("KTR RAO")); assertEquals("Mary-Ann D'souza", properCase("MARY-ANN D'SOUZA"))
    }
    private val now = Instant.parse("2026-12-26T06:00:00Z").toEpochMilli(); private val day = 86_400_000L
    private val book = listOf(p("a", "Ravi", "Teja", "9848000001", "Amex", g = arrayOf("Friends")), p("b", "Meera", "Nair", "+14155550100"), p("c", "Anu", "", "9848000003", "Amex").copy(dates = listOf(Entry("1986-12-25", "birthday"))), p("d", "Latha", "Rao"))
    private val asked = Wishes(Search(book), listOf(CallEntry(1, "+919848000001", now - 3 * day, CallKind.OUTGOING, 60), CallEntry(2, "9848000003", now - 100 * day, CallKind.INCOMING, 60)), Phones(), now, ZoneOffset.UTC)
    private fun who(s: String) = asked.read(s)?.people?.joinToString("") { it.id }
    @Test fun plainRequestsAreUnderstood() {
        assertEquals("bcd", who("no group")); assertEquals("bcd", who("everyone without a group")); assertEquals("b", who("from other countries")); assertEquals("b", who("people in the US")); assertEquals("bc", who("not called in 3 months")); assertEquals("d", who("who has no number"))
        assertEquals("c", who("birthday this month")); assertEquals("c", who("birthdays in december")); assertEquals("", who("born in may")); assertEquals("c", who("amex with no group")); assertEquals("d", who("names ending with rao")); assertEquals("bd", who("never called"))
        asked.read("add everyone at Amex to colleagues")!!.let { assertEquals(Act.INTO, it.act); assertEquals("Colleagues", it.group); assertEquals("ac", it.people.joinToString("") { p -> p.id }) }
        asked.read("add amex to friends")!!.let { assertEquals("Friends", it.group); assertEquals("only those not in it yet", "c", it.people.joinToString("") { p -> p.id }) }
        asked.read("take ravi out of friends")!!.let { assertEquals(Act.OUT_OF, it.act); assertEquals("a", it.people.single().id) }
        assertEquals(Act.CALL to "b", asked.read("call meera")!!.let { it.act to it.people.single().id }); assertEquals(Act.WHATSAPP, asked.read("whatsapp anu")!!.act); assertEquals(Act.DELETE to "d", asked.read("delete people without a number")!!.let { it.act to it.people.single().id })
        assertTrue(asked.read("not called in 6 months")!!.note.contains("2026-09-17"))
        for (s in listOf("ravi", "meera nair", "amex", "delete everyone", "delete", "hello there", "9848", "call")) assertNull(s, asked.read(s))
    }
    @Test fun mergingTheWayYouChoose() {
        val a = p("a", "Ravi", "T", "9848000001", "Amex", g = arrayOf("Friends")).copy(notes = listOf("old")); val b = p("b", "Ravi Teja", "", "9848000002", "Citi", "r@x.com").copy(photo = Photo("AAAA")); val m = Merger(); val c = m.choices(listOf(a, b))
        assertEquals(listOf("Company"), c.singles.map { it.field }); assertEquals(listOf("Numbers", "Emails", "Groups", "Notes"), c.many.map { it.field })
        val r = m.combine(listOf(a, b), Merger.Picks(name = "b", single = mapOf("Company" to "Citi"), dropped = mapOf("Numbers" to setOf("9848000001"), "Notes" to setOf("old")), otherNames = false))
        assertEquals(listOf("a", "Ravi Teja", "Citi", "9848000002", ""), listOf(r.id, r.label, r.company, r.phones.joinToString { it.value }, r.notes.joinToString())); assertEquals(emptyList<String>(), r.nicknames); assertNotNull(r.photo)
        assertEquals("the other name stays if wanted", listOf("Ravi T"), m.combine(listOf(a, b), Merger.Picks(name = "b")).nicknames)
        val book = ContactBook(MemoryStore()); book.saveAll(listOf(a, b, p("c", "Anu").copy(relations = listOf(Relation("Ravi", "friend", "b"))), p("d", "Anu X")))
        val id = book.mergeAll(listOf(listOf("a", "b"), listOf("c", "d")))!!; assertEquals(2, book.all().size); assertEquals("a", book.get("c")!!.relations.single().targetId)
        assertEquals("one undo brings all four back", UndoResult.Done, book.undo(id)); assertEquals(4, book.all().size)
    }
    @Test fun goingBackToAPoint() {
        val book = ContactBook(MemoryStore()); book.save(p("a", "Ravi")); book.mark("Before cleaning"); val start = book.all()
        val first = book.save(p("a", "Ravi Teja"))!!; book.save(p("b", "Meera")); book.save(p("a", "Ravi T")); book.delete(listOf("a")); val end = book.all()
        assertEquals(listOf("a") to listOf("b"), book.before(first).let { (s, d) -> s.map { it.id } to d }); val back = book.goBack(first)!!; assertEquals(start, book.all())
        assertEquals(UndoResult.Done, book.undo(back)); assertEquals("going back can be taken back", end, book.all())
        assertNull("already there", book.goBack(99))
    }
    @Test fun peopleAbroad() {
        val ph = Phones(); assertEquals("US or Canada", abroad(book[1], ph)!!.name); assertNull(abroad(book[0], ph)); assertEquals(Way.WHATSAPP, wayFor(book[1], Way.WHATSAPP, ph)); assertEquals(Way.PHONE, wayFor(book[0], Way.WHATSAPP, ph)); assertEquals(Way.SIGNAL, wayFor(book[0].withCallBy(Way.SIGNAL), Way.WHATSAPP, ph))
        assertEquals(book[0].withCallBy(Way.SIGNAL), VCard.read(VCard.write(listOf(book[0].withCallBy(Way.SIGNAL)), complete = true)).contacts.single())
        val us = Countries.of("+14155550100")!!; assertEquals(listOf(22, 1), Countries.clocks(us, Instant.ofEpochMilli(now)).map { it.hour }); assertTrue(Countries.asleep(us, Instant.ofEpochMilli(now))); assertFalse(Countries.asleep(us, Instant.parse("2026-12-26T18:00:00Z")))
        for (c in Countries.all) c.zones.forEach { java.time.ZoneId.of(it) }
        try { Countries.home = Countries.byIso("ae")!!; assertEquals("+971501234567", Phones().normalize("050 123 4567")); assertEquals("+971 5012 34567", withCode("0501234567", Phones())) } finally { Countries.home = Countries.all[0] }
    }
    @Test fun orderAndFilters() {
        val t = Talks(book, listOf(CallEntry(1, "9848000003", now, CallKind.INCOMING, 9), CallEntry(2, "9848000001", now - day, CallKind.OUTGOING, 9), CallEntry(3, "9848000001", now - day, CallKind.OUTGOING, 9)), Phones())
        assertEquals("cabd", arrange(book, Order.LAST, t).joinToString("") { it.id }); assertEquals("acbd", arrange(book, Order.MOST, t).joinToString("") { it.id }); assertEquals("acbd", arrange(book, Order.COMPANY, t).joinToString("") { it.id }); assertEquals("bdac", arrange(book, Order.LONGEST, t).joinToString("") { it.id })
        assertEquals("bd", book.filter { it.has(Trait.QUIET, Phones(), t) }.joinToString("") { it.id })
    }
}
