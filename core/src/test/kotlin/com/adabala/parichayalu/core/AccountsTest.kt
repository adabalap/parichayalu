package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class AccountsTest {
    private val ph = Phones("91", 10); private val day = "2026-12-27"
    private fun p(id: String, name: String, vararg n: String, groups: List<String> = emptyList(), nick: List<String> = emptyList()) = Contact(id = id, name = Name(given = name), phones = n.map { Entry(it, "mobile") }, groups = groups, nicknames = nick)
    private fun card(raw: Long, name: String, vararg n: String, contact: Long = raw, mail: String = "") = Card(raw, "g", name, n.toList(), listOf(mail).filter { it.isNotEmpty() }, contact)

    @Test fun theBookLeads() {
        val people = listOf(p("a", "Varma Arjun", "9848000001", "9848000009"), p("b", "Meera Nair", "9848000002"), p("c", "Anu", "9848000003").copy(privacy = Privacy.PRIVATE), p("d", "Old Friend", "9848000004").archive(), p("e", "Ravi", "040230000"), p("f", "Sita", "040230000"))
        val cards = listOf(card(1, "Acme: Arjun", "+91 98480 00001"), card(2, "Meera Nair", "09848000002"), card(3, "Anu Work", "9848000003"), card(4, "Friend", "9848000004"), card(5, "Sita Office", "040230000"), card(6, "Front Desk", "040230000"), card(7, "Somebody Else", "9848000002"), card(8, "Arjun G", "9848000001"), card(9, "Nobody", "9999999999"))
        val plan = Accounts.plan(people, cards, day, ph).associateBy { it.card.raw }
        assertEquals(setOf(1L, 5L, 8L), plan.keys); assertEquals("Varma Arjun", plan.getValue(1).name); assertEquals("the number it lacks", listOf("+919848000009"), plan.getValue(1).numbers); assertEquals("given once, not to every card", emptyList<String>(), plan.getValue(8).numbers); assertEquals("Sita", plan.getValue(5).name)
        val o = Accounts.owners(people, cards, ph); assertNull("could be either", o[6]); assertEquals("the same number under another name is linked, never renamed", false, o.getValue(7).sure); assertNull(o[9])
    }
    @Test fun aCardWithMoreOnItIsNotTheirs() {
        assertNull(Accounts.owners(listOf(p("a", "Ravi", "9848000001")), listOf(card(1, "Lakshmi", "9848000001", "9848000077")), ph)[1])
        assertEquals("a", Accounts.owners(listOf(p("a", "Ravi").copy(emails = listOf(Entry("R@x.in")))), listOf(card(1, "Ravi T", mail = "r@X.in")), ph)[1]!!.who.id)
    }
    @Test fun cardsAreLinkedButPeopleNeverJoined() {
        val people = listOf(p("a", "Arjun", "9848000001"), p("b", "Meera", "9848000002")); val ours = mapOf("a" to card(10, "Arjun", contact = 100), "b" to card(11, "Meera", contact = 200))
        val cards = listOf(card(1, "Acme: Arjun", "9848000001", contact = 300), card(2, "Arjun", "9848000001", contact = 100), card(3, "Arjun K", "9848000001", contact = 200))
        assertEquals(listOf(10L to 1L), Accounts.apart(ours, Accounts.owners(people, cards, ph), cards))
    }
    @Test fun aLaterCopyNeverBringsAnOldNameBack() {
        val book = ContactBook(MemoryStore()); val mine = p("a", "Varma Arjun", "9848000001", groups = listOf("Acme")); book.save(mine)
        val copy = p("b", "Acme: Varma Arjun", "9848000001", "9848000002").copy(photo = Photo("AAAA")); book.import(listOf(copy)); val m = Merger(ph); val born = MemoryStore().born()
        assertEquals("without a history the fuller one leads", "b", m.lead(listOf(mine, copy), born).id); assertEquals("a", m.lead(listOf(copy, mine), mapOf("a" to 1L, "b" to 2L)).id)
        assertEquals("a number is not a name", "b", m.lead(listOf(Contact(id = "n", phones = listOf(Entry("9848000001"))), copy), mapOf("n" to 1L, "b" to 2L)).id)
        val one = m.preview(mine, listOf(copy)).result; assertEquals("Varma Arjun", one.label); assertEquals("nothing new in the old name", emptyList<String>(), one.nicknames); assertEquals(2, one.phones.size); assertNotNull(one.photo)
        assertEquals(emptyList<String>(), m.combine(listOf(mine, copy), Merger.Picks()).nicknames)
    }
    @Test fun onlyRealOtherNamesStay() {
        val c = p("a", "Varma Arjun", groups = listOf("Acme"))
        listOf("Varma Arjun", "Varma Arjun Arjun", "acme: arjun", "Arjun").forEach { assertFalse(it, Nicks.worth(c, it)) }; listOf("Ajju", "అర్జున్", "Arjun Kumar").forEach { assertTrue(it, Nicks.worth(c, it)) }
        val f = Tidy.find(listOf(c.copy(nicknames = listOf("Varma Arjun Arjun", "Ajju"))), ph).first { it.key == "echo" }; assertEquals(listOf("Ajju"), f.edits.single().after.nicknames)
        assertEquals("one typed by hand survives joining", listOf("Arjun"), Merger(ph).preview(c.copy(nicknames = listOf("Arjun")), listOf(p("b", "Arjun Varma"))).result.nicknames)
    }
    @Test fun bornIsTheFirstChange() { val s = MemoryStore(); val b = ContactBook(s); b.save(p("a", "Anu")); b.save(p("b", "Ravi")); b.save(p("a", "Anu Rao")); assertEquals(mapOf("a" to 1L, "b" to 2L), s.born()) }
}
