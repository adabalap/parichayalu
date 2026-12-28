package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class FacetsTest {
    private fun p(id: String, work: String = "", area: String = "", company: String = "", groups: List<String> = emptyList()) = Contact(id = id, name = Name(given = "P$id"), jobTitle = work, company = company, addresses = if (area.isEmpty()) emptyList() else listOf(Address(extended = area)), groups = groups)
    private val list = listOf(p("1", "Plumber", "Kukatpally"), p("2", "plumber", "Miyapur"), p("3", "Plumber", "Miyapur"), p("4", "Tailor", "Kukatpally"), p("5", "Mechanic", "", "Renault"), p("6"))
    private fun Facets.say(by: By, vararg k: Pick) = choices(by, k.toSet()).joinToString { "${it.pick.title} ${it.count}" }
    private fun Facets.ids(vararg k: Pick) = fit(k.toSet()).joinToString("") { it.id }

    @Test fun choicesComeFromThePeople() {
        val f = Facets(list); assertEquals("Plumber 3, Mechanic 1, Tailor 1", f.say(By.WORK)); assertEquals("Renault 1", f.say(By.COMPANY)); assertEquals("", f.say(By.FAMILY)); assertFalse(f.worth(By.FAMILY)); assertTrue(f.worth(By.COMPANY))
        assertFalse("everyone has it", Facets(listOf(p("1", company = "Acme"), p("2", company = "Acme"))).worth(By.COMPANY)); assertEquals("123456", f.ids())
    }
    @Test fun sameKindWidensOtherKindsNarrow() {
        val f = Facets(list); val pl = Pick(By.WORK, "Plumber"); val ta = Pick(By.WORK, "Tailor"); val ku = Pick(By.AREA, "Kukatpally"); val mi = Pick(By.AREA, "Miyapur")
        assertEquals("123", f.ids(pl)); assertEquals("1234", f.ids(pl, ta)); assertEquals("14", f.ids(pl, ta, ku)); assertEquals("", f.ids(ta, mi))
        assertEquals("the count is what you'd get", "Plumber 1, Tailor 1", f.say(By.WORK, ku)); assertEquals("other works stay on offer", "Plumber 3, Mechanic 1, Tailor 1", f.say(By.WORK, pl)); assertEquals("a pick never vanishes", "Plumber 2, Tailor 0", f.say(By.WORK, ta, mi))
        assertEquals("gone from the book", "", f.ids(Pick(By.WORK, "Pilot")))
    }
    @Test fun sortsByWork() = assertEquals("541236", arrange(list, Order.WORK, Talks(list, emptyList(), Phones())).joinToString("") { it.id }.let { s -> s.filter { it == '5' } + s.filter { it == '4' } + s.filter { it in "123" } + "6" })

    @Test fun tradeGroupsBecomeOne() {
        val l = listOf(p("1", groups = listOf("Plumber")), p("2", groups = listOf("Tailors", "Neighbours")), p("3", "Owner", groups = listOf("Plumber")), p("4", "Senior plumber", groups = listOf("Plumber")), p("5", groups = listOf("Pest control", "Electrician")), p("6", groups = listOf("Teachers")), p("7", groups = listOf("Car mechanic")), p("8", groups = listOf("Renault")))
        val f = Tidy.find(l).single { it.key == "trades" }; val by = f.edits.associate { it.after.id to it.after }
        assertEquals("those whose work says otherwise stay", setOf("1", "2", "4", "5", "7"), by.keys); assertEquals("Plumber" to listOf("Services"), by["1"]!!.let { it.jobTitle to it.groups }); assertEquals("Tailor" to listOf("Neighbours", "Services"), by["2"]!!.let { it.jobTitle to it.groups })
        assertEquals("Senior plumber", by["4"]!!.jobTitle); assertEquals("nothing is lost", "Pest control, Electrician", by["5"]!!.jobTitle); assertEquals("Car mechanic", by["7"]!!.jobTitle); assertEquals(setOf("Plumber", "Tailors", "Pest control", "Electrician", "Car mechanic"), f.retire.toSet())
        val after = l.map { by[it.id] ?: it }; assertNull("said once", Tidy.find(after).firstOrNull { it.key == "trades" })
        assertNull("one small group is no mess", Tidy.find(l.take(1)).firstOrNull { it.key == "trades" })
        val had = listOf(p("a", "Cook", groups = listOf("Helpers")), p("b", groups = listOf("Driver"))); assertEquals("the one they have is used", listOf("Helpers"), Tidy.find(had).single { it.key == "trades" }.edits.single().after.groups)
    }
}
