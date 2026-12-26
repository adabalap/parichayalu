package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ArchiveTest {
    private val c = Contact(id = "a", name = Name(given = "Ravi"), phones = listOf(Entry("+91 98480 00001")), groups = listOf("Work", "Hyderabad"), starred = true)
    @Test fun thereAndBack() {
        assertTrue(c.archive().archived); assertEquals("exactly as they were", c, c.archive().restore()); assertEquals(c.archive(), c.archive().archive())
        for (n in listOf("Archived", "archive", " ARCHIVED ")) assertTrue(n, c.copy(groups = listOf("Work", n)).archived)
        assertFalse(c.copy(groups = listOf("Archived projects")).archived)
        val back = VCard.read(VCard.write(listOf(c.archive()))).contacts.single(); assertTrue("a backup remembers", back.archived); assertEquals(listOf("Work", "Hyderabad"), back.restore().groups)
    }
    @Test fun aMissedCallIsStillNamed() {
        val zone = ZoneId.of("Asia/Kolkata"); val now = LocalDateTime.of(2026, 12, 27, 10, 0).atZone(zone).toInstant().toEpochMilli(); val h = 3_600_000L
        val gone = c.archive().withFollowUps(listOf(FollowUp("2026-12-27", "Call him"))); val calls = listOf(CallEntry(1, "+919848000001", now - h, CallKind.MISSED)) + (2..6L).map { CallEntry(it, "+919848000001", now - it * 24 * h, CallKind.OUTGOING, 60) }
        val got = Insights.find(emptyList(), setOf("a"), calls, now, zone, Phones("91", 10), archived = listOf(gone))
        assertEquals("their call, and nothing else about them", listOf("a"), got.map { (it as Insight.Missed).contact?.id })
    }
}
