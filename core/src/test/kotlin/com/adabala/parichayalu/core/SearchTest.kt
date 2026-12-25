package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SearchTest {
    private fun c(name: String, note: String = "", phone: String = "") = Contact(id = name, name = Name(given = name), notes = listOf(note), phones = listOf(Entry(phone))).tidy()
    private val book = Search(listOf(c("లక్ష్మి"), c("Sita Rao"), c("సురేష్", phone = "+91 98480 00012"), c("Yadagiri", "Plumber, fixed the terrace line in Kompally"), c("Meera"), c("సంజయ్"), c("Soorya")))
    private fun find(q: String) = book.find(q).map { it.id }

    @Test fun findsAcrossScriptsAndSpellings() {
        listOf("Lakshmi", "laxmi", "లక్ష్మి", "lak").forEach { assertEquals(it, listOf("లక్ష్మి"), find(it)) }
        listOf("సీత", "Seetha", "sita r").forEach { assertEquals(it, listOf("Sita Rao"), find(it)) }
        assertEquals(listOf("సురేష్"), find("suresh")); assertEquals(listOf("సంజయ్"), find("Sanjay")); assertEquals(listOf("Soorya"), find("surya"))
    }
    @Test fun findsByNoteAndNumber() {
        assertEquals(listOf("Yadagiri"), find("plumber kompally")); assertEquals(listOf("సురేష్"), find("848000")); assertEquals(7, find("  ").size); assertTrue(find("nobody").isEmpty())
    }
    @Test fun initials() {
        mapOf("Anu" to "అ", "Suresh" to "సు", "Dr. Prasad" to "ప్ర", "Meera" to "మీ", "Krishna" to "కృ", "లక్ష్మి" to "ల", "శ్రీను" to "శ్రీ", "Kiran K" to "కి", "9848" to "#", "" to "?", "Zoë" to "జో", "Élan" to "É", "日本" to "日")
            .forEach { (n, i) -> assertEquals(n, i, Telugu.initial(n)) }
        assertEquals("S", Telugu.initial("suresh", telugu = false))
    }
    @Test fun oneAlphabetForBothScripts() {
        assertEquals(listOf("98480", "అను", "Kiran", "లక్ష్మి", "Meera"), listOf("Meera", "లక్ష్మి", "98480", "Kiran", "అను").sortedBy(Telugu::sortKey))
        assertEquals("#AKL", listOf("98480", "అను", "Kiran", "లక్ష్మి").map(Telugu::section).joinToString("")); assertEquals('E', Telugu.section("Élan")); assertEquals('#', Telugu.section("日本")); assertEquals('#', Telugu.section(""))
    }
    @Test fun upcomingDates() {
        val today = LocalDate.of(2026, 12, 25)
        fun d(v: String) = Contact(name = Name(given = v), dates = listOf(Entry(v, "birthday")))
        val r = Calendar.upcoming(listOf(d("1986-12-25"), d("--01-02"), d("1990-06-01"), d("2026-12-26"), d("1980-13-45")), today)
        assertEquals(listOf(0 to 40, 1 to null, 8 to null), r.map { it.inDays to it.years })
        assertEquals(0, Calendar.upcoming(listOf(d("2000-02-29")), LocalDate.of(2027, 2, 28)).single().inDays)
    }
}
