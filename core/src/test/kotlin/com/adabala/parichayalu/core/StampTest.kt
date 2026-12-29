package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class StampTest {
    private val day = 86_400_000L; private val now = 1_800_000_000_000L
    private val a = Contact(id = "a", name = Name(given = "Anu"))

    @Test fun someoneAddedIsNewForAWeekOrUntilLookedAt() {
        val s = Stamp.after(null, null, a, now, 1, null, false)
        assertEquals(Stamp(now, 0, true), s); assertTrue(s.isNew(now + 6 * day)); assertFalse(s.isNew(now + 8 * day))
        assertFalse("the look right after adding", s.seen(now + 60_000)); assertTrue(s.seen(now + day))
    }
    @Test fun manyAtOnceAndPeopleComingBackAreNotNew() {
        assertFalse(Stamp.after(null, null, a, now, 2000, null, false).fresh); assertTrue(Stamp.after(null, null, a, now, Stamp.FEW, null, false).fresh)
        assertEquals(Stamp(now - 90 * day, 0, false), Stamp.after(null, null, a, now, 1, now - 90 * day, true))
    }
    @Test fun aStarIsNotAnEditButAWordIs() {
        val had = Stamp(now - day, 0, true)
        assertEquals(had, Stamp.after(had, a, a.copy(starred = true), now, 0, null, false)); assertEquals(now, Stamp.after(had, a, a.copy(company = "Acme"), now, 0, null, false).edited)
        assertEquals("someone from before dates were kept", Stamp(0, now, false), Stamp.after(null, a, a.copy(company = "Acme"), now, 0, null, false))
    }
    @Test fun sortingPutsUnknownDatesLast() {
        val l = listOf("a", "b", "c").map { Contact(id = it, name = Name(given = it)) }; val t = Talks(l, emptyList(), Phones())
        val s = mapOf("b" to Stamp(5, 1), "c" to Stamp(9, 0))
        assertEquals("cba", arrange(l, Order.ADDED, t, s).joinToString("") { it.id }); assertEquals("bac", arrange(l, Order.EDITED, t, s).joinToString("") { it.id })
    }
    @Test fun theFileSaysWhenInTheStandardWay() {
        val f = VCard.write(listOf(a), edited = { 1_767_225_600_000 }); assertTrue(f, "\r\nREV:2026-01-01T00:00:00Z\r\n" in f); assertFalse("REV" in VCard.write(listOf(a)))
        assertEquals(a.name, VCard.read(f).contacts.single().name); assertTrue(VCard.read(f).problems.isEmpty())
    }
}
