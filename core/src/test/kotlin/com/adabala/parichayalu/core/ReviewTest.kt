package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

/** One test for each fault found while reading the whole app through. */
class ReviewTest {
    private val ph = Phones("91", 10)
    private fun p(id: String, name: String, vararg n: String, mail: String = "", groups: List<String> = emptyList()) = Contact(id = id, name = Name(given = name), phones = n.map { Entry(it, "mobile") }, emails = listOf(mail).filter { it.isNotEmpty() }.map { Entry(it) }, groups = groups)

    @Test fun aNumberSharedWithSomeoneArchivedIsNotADoubt() {
        val now = p("a", "Anu", "9848000001"); val old = p("b", "Ravi", "+91 98480 00001").archive()
        assertEquals(listOf("a"), Shared.callers(listOf(old, now), "+919848000001", ph).map { it.id }); assertEquals("alone, the archived one is still named", listOf("b"), Shared.callers(listOf(old), "09848000001", ph).map { it.id })
        assertEquals(listOf("a", "c"), Shared.callers(listOf(now, p("c", "Meera", "9848000001")), "9848000001", ph).map { it.id }); assertEquals(0, Shared.callers(listOf(now), "", ph).size)
    }
    @Test fun samePersonUnderANewIdIsAlreadyHere() {
        fun o(n: String, ph: List<String> = emptyList(), m: List<String> = emptyList()) = Elsewhere.Other(n, ph, m)
        val mine = listOf(p("a", "Anu Sharma", "9848000001"), p("b", "Ravi", mail = "ravi@x.in"), p("c", "Old Friend"))
        assertEquals(listOf(true, true, true, false, false, false), Elsewhere.here(mine, listOf(o("Anu", listOf("+91 98480 00001")), o("Ravi", m = listOf("Ravi@X.in")), o("Friend Old"), o("Suresh", listOf("9848000001")), o("Anu Sharma", listOf("9000000009")), o("")), ph))
    }
    @Test fun rulesFollowARenamedGroup() {
        val r = Rule("r", listOf(Test(Field.GROUP, How.IS, "Nagaram")), listOf(Step(Do.JOIN, text = "nagaram"), Step(Do.MOVE, spot = Spot.GROUP, text = "Work"))).renamed("Nagaram", "Nagaram HC")
        assertEquals("Nagaram HC", r.tests[0].text); assertEquals(listOf("Nagaram HC", "Work"), r.steps.map { it.text }); val blank = Rule("b", listOf(Test(Field.NAME, How.STARTS, "Nagaram")), listOf(Step(Do.MOVE, spot = Spot.GROUP))); assertEquals(blank, blank.renamed("Nagaram", "X"))
    }
    @Test fun somethingToRememberIsNotAnOrder() {
        listOf("Remove stitches on Monday", "replace the tap washer", "Move money to savings tomorrow", "Clear the dues with Ravi").forEach { assertFalse(it, Cue.orders(it)) }
        listOf("remove HC from all names", "Move Nagaram to a group", "delete everyone from Acme", "replace \"Hyd\" with Hyderabad", "clear notes for Work").forEach { assertTrue(it, Cue.orders(it)) }
    }
    @Test fun historyIsShownWithoutReadingEveryone() {
        val b = ContactBook(MemoryStore()); b.saveAll(listOf(p("a", "Anu"), p("b", "Ravi"), p("c", "Meera")), "Imported"); b.delete(listOf("b")); val h = b.history()
        assertEquals(listOf(Past(2, h[0].at, "Deleted", listOf("Ravi"), 1), Past(1, h[1].at, "Imported", listOf("Anu", "Ravi"), 3)), h)
    }
    @Test fun aBookOfPhotosOpensQuickly() {
        val pic = Photo(java.util.Base64.getEncoder().encodeToString(ByteArray(45_000) { it.toByte() })); val cards = (0 until 800).map { VCard.write(listOf(p("c$it", "Anu", "9848000001").copy(photo = pic, notes = listOf("a\\b; c, d\ne"))), complete = true) }
        VCard.read(cards[0]); val t = System.nanoTime(); val all = cards.map { VCard.read(it).contacts.single() }; val ms = (System.nanoTime() - t) / 1_000_000; println("ZZ 800 photos in $ms ms")
        assertEquals(pic, all[5].photo); assertEquals("a\\b; c, d\ne", all[5].notes.single()); assertTrue("took $ms ms", ms < 3000)
        val odd = "BEGIN:VCARD\rVERSION:3.0\rN:Rao;Anu\rNOTE:one\r  END:VCARD\rEND:VCARD\rbegin:vcard\r\nFN:Two\r\nend:vcard  \r\n"; assertEquals(listOf("one END:VCARD", null), VCard.read(odd).contacts.map { it.notes.firstOrNull() })
    }
}
