package com.adabala.parichayalu.core

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class FillTest {
    private val book = OneLine(listOf(Contact(name = Name(given = "Anu", family = "Reddy"), company = "Infosys", addresses = listOf(Address(extended = "Miyapur")), groups = listOf("Services", "School"))))
    private val day = LocalDate.of(2026, 12, 28); private val asked = ArrayList<String>()
    private fun fill(text: String, vararg says: String): Brain.Filled? { asked.clear(); var i = 0; return Brain { _, u, _ -> asked += u; says.getOrElse(i++) { "" } }.fill(text, book.read(text), listOf("Services", "School"), day, book::split) }

    @Test fun rulesReadBetter() {
        assertEquals("Venkat" to "school friend", book.read("Venkat (school friend) 9848000077").let { it.given to it.note })
        val card = book.read("Meera Nair\nSenior Architect\nTata Consultancy Services\nM: +91 98480 00077\nEmail: meera@tcs.com\nwww.tcs.com"); assertEquals(emptyList<String>(), card.groups); assertEquals("Senior Architect. Tata Consultancy Services", card.note); assertEquals("www.tcs.com", card.web); assertEquals("meera@tcs.com", card.email)
        assertEquals("Ravi", book.read("ravi plumber 9848000077").given); assertEquals(listOf("School"), book.read("Ravi School 9848000077").groups); assertEquals(listOf("School"), book.read("Ravi, 9848000077, School").groups)
        assertEquals("the spelling typed", "Kavitha" to "Rao", OneLine(listOf(Contact(name = Name(given = "A", family = "RAO")))).split("Kavitha Rao")); assertEquals("Dr. Suresh" to "", book.split("Dr. Suresh")); assertEquals("Lakshmi Priya" to "Reddy", book.split("Lakshmi Priya Reddy"))
    }
    @Test fun askedOnlyWhenItMayHelp() {
        for (s in listOf("Ravi 98480 00077", "Ravi Kumar 98480 00077", "Ravi plumber Miyapur 98480 00077", "Priya from Infosys Miyapur", "9848000077", "Imran AC repair near Tolichowki 9848000077")) assertTrue(s, book.read(s).sure)
        for (s in listOf("Lakshmi Priya Reddy HDFC bank Madhapur 9848000077", "Ravi plumber KPHB 98480 00077", "Venkat (school friend) 9848000077")) assertFalse(s, book.read(s).sure)
    }
    @Test fun eachPartFindsItsPlace() {
        val f = fill("Ravi, my daughter's maths teacher at Oakridge, Gachibowli, birthday 5 Jan 9848000077", "NAME: Ravi\nWORK: maths teacher\nCOMPANY: Oakridge\nAREA: Gachibowli\nBIRTHDAY: 5 Jan\nNOTE: my daughter's maths teacher\nGROUP: School")!!
        assertEquals(OneLine.Draft("Ravi", "", listOf("9848000077"), "", "maths teacher", "Oakridge", "Gachibowli", listOf("Services"), "my daughter's maths teacher", birthday = "--01-05", known = setOf(Spot.WORK), sure = false), f.draft)
        assertEquals(listOf("Work", "Company", "Area", "Birthday", "Note"), f.placed); assertEquals("only suggested", "School", f.group); assertEquals("nothing left, so asked once", 1, asked.size); assertFalse("numbers stay with the rules", asked.any { "98480" in it })
    }
    @Test fun aSecondLookForWhatIsLeft() {
        val f = fill("Suresh Kumar cardiologist Apollo Jubilee Hills very patient +91 98480 00077", "NAME: Suresh Kumar\nWORK: cardiologist\nCOMPANY: Apollo", "AREA: Jubilee Hills\nNOTE: very patient")!!
        assertEquals(2, asked.size); assertTrue(asked[1], "Not placed yet: Jubilee Hills very patient" in asked[1]); assertEquals(listOf("Suresh", "Kumar", "cardiologist", "Apollo", "Jubilee Hills", "very patient"), f.draft.run { listOf(given, family, work, company, area, note) })
    }
    @Test fun nothingInventedAndNothingLost() {
        val f = fill("Lakshmi Priya Reddy HDFC bank Madhapur 9848000077", "NAME: Lakshmi Priya Reddy\nWORK: manager\nCOMPANY: ICICI Bank\nAREA: Hyderabad\nBIRTHDAY: 3 Mar\nNOTE: Kavya's dance teacher\nGROUP: Friends")!!
        assertEquals("Lakshmi Priya" to "Reddy", f.draft.given to f.draft.family); assertEquals(listOf("", "", "", ""), f.draft.run { listOf(work, company, area, birthday) }); assertEquals("HDFC bank Madhapur", f.draft.note); assertNull(f.group)
        assertNull("the book knows better, so there is nothing to change", fill("Priya Infosys Miyapur tall lady with specs", "NAME: Priya\nCOMPANY: Miyapur\nAREA: specs\nNOTE: tall lady with specs"))
    }
    @Test fun anyAnswerIsSafe() {
        val r = java.util.Random(5); val words = "Ravi plumber Miyapur KPHB Infosys tall HDFC bank Jan teacher Reddy (friend) , రవి : NAME".split(' '); val keys = listOf("NAME", "WORK", "COMPANY", "AREA", "BIRTHDAY", "NICKNAME", "NOTE", "GROUP", "**NAME", "")
        repeat(3000) {
            val t = List(2 + r.nextInt(9)) { words[r.nextInt(words.size)] }.joinToString(" ") + " 98480 00077"; fun out() = List(r.nextInt(6)) { keys[r.nextInt(keys.size)] + ": " + List(1 + r.nextInt(3)) { words[r.nextInt(words.size)] }.joinToString(" ") }.joinToString("\n")
            val f = fill(t, out(), out()); val d = f?.draft ?: return@repeat; assertEquals(t, listOf("98480 00077"), d.phones)
            val kept = Telugu.fold(listOf(d.given, d.family, d.work, d.company, d.area, d.note, d.nickname, d.groups.joinToString(" ")).joinToString(" ")); for (w in listOf("KPHB", "HDFC", "Infosys", "tall", "Reddy", "Miyapur")) if (w in t) assertTrue("$w lost from [$t] in $d", Telugu.fold(w) in kept)
        }
    }
}
