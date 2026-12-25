package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class HelpersTest {
    private val yadagiri = Contact(id = "y", name = Name(given = "Yadagiri"), phones = listOf(Entry("9848000077")), notes = listOf("Plumber, Kompally")).tidy()
    private val secret = Contact(id = "s", name = Name(given = "Secret"), notes = listOf("Plumber too"), privacy = Privacy.PRIVATE).tidy()
    private val search = Search(listOf(yadagiri, secret))

    private class Fake(val on: Boolean = true, val answer: () -> Reply?) : Helper {
        var seen = emptyList<Brief>()
        override val name = "Fake"
        override fun available() = on
        override fun ask(question: String, people: List<Brief>): Reply? { seen = people; return answer() }
        override fun suggest(person: Brief, others: List<Brief>) = listOf(Suggestion.Link("ghost", "friend", ""), Suggestion.Group("Home repairs", "Plumber"))
    }

    @Test fun worksWithNothingPluggedIn() = assertEquals(listOf("y", "s"), Helpers().ask("plumber", search).people)

    @Test fun aHelperSeesOnlyWhatItNeeds() {
        val f = Fake { Reply(listOf("ghost", "y", "y", "s"), "The plumber", "Fake") }
        assertEquals(Reply(listOf("y"), "The plumber", "Fake"), Helpers(listOf(f)).ask("who fixed the terrace", search))
        assertEquals(listOf("y"), f.seen.map { it.id }); assertFalse("98480" in f.seen.toString())
        Helpers(listOf(f), includePrivate = { true }).ask("x", search); assertEquals(2, f.seen.size)
    }

    @Test fun aBrokenHelperNeverBreaksTheApp() {
        for (f in listOf(Fake { error("crash") }, Fake { null }, Fake { Reply(emptyList(), "", "Fake") }, Fake(on = false) { error("never called") }))
            assertEquals(listOf("y", "s"), Helpers(listOf(f)).ask("plumber", search).people)
    }

    @Test fun suggestionsWaitForAYes() {
        val book = ContactBook(MemoryStore()); book.saveAll(listOf(yadagiri, secret), "Added")
        val h = Helpers(listOf(Fake { null }))
        val s = h.suggest(yadagiri, book.all()); assertEquals(1, s.size); assertTrue(book.get("y")!!.groups.isEmpty())
        assertTrue(h.suggest(secret, book.all()).isEmpty())
        val id = book.accept("y", s.single())!!; assertEquals(listOf("Home repairs"), book.get("y")!!.groups); book.undo(id); assertEquals(yadagiri, book.get("y"))
    }

    @Test fun severalPeopleChangeAndUndoTogether() {
        val book = ContactBook(MemoryStore()); book.saveAll(listOf(yadagiri, secret), "Added")
        val id = book.saveAll(book.all().map { it.copy(groups = it.groups + "Home") })!!
        assertTrue(book.all().all { it.groups == listOf("Home") }); assertEquals(UndoResult.Done, book.undo(id)); assertTrue(book.all().all { it.groups.isEmpty() })
    }

    @Test fun aSharedCardCarriesNoPrivateNotes() {
        val c = yadagiri.copy(groups = listOf("GROUP"), relations = listOf(Relation("REL", "friend")), nicknames = listOf("NICK"), dates = listOf(Entry("1980-01-01", "birthday")), extras = listOf(RawProperty("X-A", emptyList(), "EXTRA")), starred = true, ringtone = "RING")
        val v = VCard.write(listOf(c.card())); assertTrue("9848000077" in v)
        listOf("Plumber", "GROUP", "REL", "NICK", "1980", "EXTRA", "starred", "RING", "PARICHAYALU").forEach { assertFalse(it, it in v) }
    }
}
