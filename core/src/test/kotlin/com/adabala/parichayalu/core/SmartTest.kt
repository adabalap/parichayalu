package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class SmartTest {
    private fun p(id: String, first: String = id, family: String = "", company: String = "", work: String = "", area: String = "", vararg g: String) = Contact(id = id, name = Name(given = first, family = family), company = company, jobTitle = work, addresses = if (area.isEmpty()) emptyList() else listOf(Address(city = area)), groups = g.toList(), phones = listOf(Entry("98480000${id.hashCode().mod(90) + 10}", "mobile"))).tidy()

    @Test fun groupsDivideThemselves() {
        assertEquals(listOf(By.COMPANY), Splits.usual("Colleagues")); assertEquals(listOf(By.FAMILY), Splits.usual("బంధువులు")); assertEquals(listOf(By.WORK, By.AREA), Splits.usual("Helpers")); assertEquals(emptyList<By>(), Splits.usual("High school"))
        val a = p("a", company = "Cognizant"); val b = p("b", company = "Citizens").withPast(listOf("cognizant", "Amex")); val c = p("c")
        val parts = Splits.parts(listOf(a, b, c), By.COMPANY); assertEquals(listOf("Cognizant" to 2, "Amex" to 1, "Citizens" to 1, "" to 1), parts.map { it.title to it.people.size })
        assertEquals(listOf("Reddy" to 3), Splits.parts(listOf(p("x", family = "Reddy"), p("y", family = "రెడ్డి"), p("z", family = "Reddy")), By.FAMILY).map { it.title to it.people.size })
        assertEquals("nothing filled in, so nothing to divide", emptyList<Part>(), Splits.parts(listOf(c), By.COMPANY))
    }
    @Test fun pastCompaniesAndFollowUpsSurviveABackup() {
        val c = p("a").withPast(listOf("Schneider; Electric", "Amex\\nn")).withFollowUps(listOf(FollowUp("2026-12-29", "call back,\nask \\ price"))).tidy()
        assertEquals(c, VCard.read(VCard.write(listOf(c), complete = true)).contacts.single()); assertEquals(listOf("Schneider; Electric", "Amex\\nn"), c.pastCompanies); assertEquals("call back,\nask \\ price", c.followUps.single().what)
        assertEquals("only what was asked is replaced", c.followUps, c.withPast(emptyList()).followUps)
    }
    private val line = OneLine(listOf(p("a", company = "Schneider Electric", family = "Adabala"), p("b", company = "Amex"), p("c", work = "Plumber", area = "KPHB", g = arrayOf("Helpers")), p("d", g = arrayOf("High school"))))
    private fun d(s: String) = line.read(s).run { listOf(given, family, phones.joinToString("|"), work, company, area, groups.joinToString("|"), note) }
    @Test fun oneLineBecomesAPerson() {
        assertEquals(listOf("Ravi", "", "98480 00077", "Plumber", "", "KPHB", "Helpers", ""), d("Ravi plumber KPHB 98480 00077"))
        assertEquals(listOf("Ravi", "", "+91 98480-00077", "AC repair", "", "Miyapur", "Helpers", ""), d("+91 98480-00077 Ravi ac repair Miyapur"))
        assertEquals(listOf("Suresh", "Kumar", "9848000012", "", "Schneider Electric", "", "", ""), d("Suresh Kumar from schneider electric 9848000012"))
        assertEquals(listOf("Meera", "", "", "", "Deloitte", "", "", "met at the Diwali party"), d("Meera at Deloitte, met at the Diwali party"))
        assertEquals(listOf("Sai Krishna", "Adabala", "9848000001", "", "", "", "High school", ""), d("Sai Krishna adabala high school 9848000001"))
        assertEquals(listOf("లక్ష్మి", "", "9848000001", "", "", "", "", ""), d("లక్ష్మి 9848000001")); assertEquals(listOf("", "", "9848000001", "", "", "", "", ""), d("9848000001")); assertEquals("", line.read("").given)
        assertEquals("flat 402 is not a phone number", "", line.read("Ramu watchman flat 402").phones.joinToString()); assertEquals("a@b.co", line.read("Anu a@b.co").email)
    }
    @Test fun daysInOrdinaryWords() {
        val fri = LocalDate.of(2026, 12, 25); fun w(s: String) = When.find(s, fri)?.toString()
        assertEquals("2026-12-29", w("call back Tuesday about the quote")); assertEquals("2027-01-01", w("next friday")); assertEquals("2026-12-26", w("Send it tomorrow")); assertEquals("2026-12-27", w("the day after tomorrow")); assertEquals("2026-12-28", w("in 3 days"))
        assertEquals("2027-01-08", w("after two weeks")); assertEquals("2027-01-05", w("pay on 5 Jan")); assertEquals("2027-01-05", w("5/1")); assertEquals("2027-01-01", w("next week"))
        for (s in listOf("He sat down", "wed in May", "nice person", "likes the sun", "")) assertNull(s, w(s))
    }
    private val now = 1_800_000_000_000L; private val day = 86_400_000L
    private fun call(n: String, daysAgo: Double, k: CallKind, s: Long = 60) = CallEntry((daysAgo * 1000).toLong() + n.hashCode(), n, now - (daysAgo * day).toLong(), k, if (k == CallKind.MISSED) 0 else s)
    @Test fun insightsAreTrueAndFew() {
        val amma = Contact(id = "amma", displayName = "Amma", phones = listOf(Entry("9848000001", "mobile"), Entry("9848000002", "home"))); val ravi = Contact(id = "ravi", displayName = "Ravi", phones = listOf(Entry("9848000003", "mobile")))
        fun find(calls: List<CallEntry>, people: List<Contact> = listOf(amma, ravi)) = Insights.find(people, setOf("amma"), calls, now, ZoneOffset.UTC)
        assertEquals(emptyList<Insight>(), find(emptyList()))
        assertEquals("ravi", (find(listOf(call("+919848000003", 0.5, CallKind.MISSED))).single() as Insight.Missed).contact!!.id)
        assertEquals("called back", 0, find(listOf(call("9848000003", 1.0, CallKind.MISSED), call("9848000003", 0.5, CallKind.OUTGOING))).size)
        assertEquals("called back from the other number", 0, find(listOf(call("9848000001", 1.0, CallKind.MISSED), call("9848000002", 0.5, CallKind.INCOMING))).size)
        assertEquals("one missed stranger is noise, two is not", listOf(0, 1), listOf(1, 2).map { n -> find((1..n).map { call("7000000001", it * 0.3, CallKind.MISSED) }).size })
        val steady = (0..6).map { call("9848000001", 12.0 + it * 3, CallKind.OUTGOING) }; assertEquals(Insight.Quiet(amma, 3, 12), find(steady).single()); assertEquals("not yet", 0, find((0..6).map { call("9848000001", 5.0 + it * 3, CallKind.OUTGOING) }).size)
        assertEquals("only people on Home", 0, find((0..6).map { call("9848000003", 12.0 + it * 3, CallKind.OUTGOING) }).size)
        assertEquals(Insight.Unsaved("7000000001", 3), find((1..3).map { call("7000000001", it.toDouble(), CallKind.OUTGOING) }).single()); assertEquals("a call centre that rings you isn't someone to save", 0, find((1..5).map { call("7000000001", it.toDouble(), CallKind.INCOMING) }).size)
        val today = java.time.Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate(); val todo = ravi.withFollowUps(listOf(FollowUp(today.minusDays(1).toString(), "quote"), FollowUp(today.plusDays(3).toString(), "later")))
        assertEquals(listOf("quote" to 1), find(emptyList(), listOf(todo)).map { (it as Insight.Due).what.what to it.late })
    }
}
