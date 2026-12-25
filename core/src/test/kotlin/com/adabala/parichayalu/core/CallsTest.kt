package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class CallsTest {
    private fun p(id: String, name: String, vararg n: String) = Contact(id = id, displayName = name, phones = n.map { Entry(it, "mobile") }).tidy()
    private val pad = Keypad(listOf(p("r", "Ravi Teja", "9848000002"), p("l", "లక్ష్మి", "+91 98480 00001"), p("e", "Élan", "04023450000", "7000000009"), p("n", "No number")))
    private fun ids(q: String) = pad.find(q).map { it.contact.id }

    @Test fun lettersOnTheKeysFindNames() {
        assertEquals(listOf("r"), ids("7284")); assertEquals("across words", listOf("r"), ids("728483")); assertEquals("second word", listOf("r"), ids("8352"))
        assertEquals("LAKS finds a Telugu name", listOf("l"), ids("5257")); assertEquals("ELAN", listOf("e"), ids("3526"))
        assertEquals(emptyList<String>(), ids("6666666")); assertEquals("one key is too little to go on", emptyList<String>(), ids("7"))
    }
    @Test fun numbersFindPeopleHoweverTheyAreTyped() {
        for (q in listOf("9848000001", "098480 00001", "+919848000001", "+91 98480 00001", "00001")) assertEquals(q, listOf("l"), ids(q))
        assertEquals(listOf("7000000009"), pad.find("700000").map { it.number }); assertEquals(emptyList<String>(), ids("*#06#"))
    }
    @Test fun whatCanBeDialled() {
        assertEquals("+919848000001", Keypad.diallable("+91 98480-00001")); assertEquals("9848", Keypad.diallable("౯౮౪౮")); assertEquals("*123#", Keypad.diallable("*123#")); assertEquals("04023,5;1", Keypad.diallable("(040) 23,5;1x")); assertEquals("12", Keypad.diallable("1+2"))
    }
    @Test fun repeatedCallsBecomeOneLine() {
        val day = 86_400_000L; fun e(id: Long, n: String, at: Long) = CallEntry(id, n, at, CallKind.INCOMING)
        val b = bundle(listOf(e(1, "9848000001", 10), e(2, "+919848000001", 20), e(3, "555", 30), e(4, "9848000001", 40), e(5, "", 50), e(6, "", 60), e(7, "9848000001", day + 5)), Phones()) { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
        assertEquals(listOf(listOf(7L), listOf(6L), listOf(5L), listOf(4L), listOf(3L), listOf(2L, 1L)), b.map { x -> x.entries.map { it.id } })
    }
    @Test fun times() = assertEquals(listOf("0:07", "12:34", "1:02:03", "0:00"), listOf(7L, 754, 3723, -5).map(::clock))
}
