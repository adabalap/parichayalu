package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class PhoneRowsTest {
    private fun row(type: String, vararg d: String?, primary: Boolean = false) = PhoneRow("vnd.android.cursor.item/$type", d.toList(), primary)

    @Test fun onePersonInSeveralAccountsBecomesOne() {
        val odd = ArrayList<String>()
        val c = PhoneRows.toContact("Ravi Teja", listOf(
            row("name", "Ravi Teja", "Ravi", "Teja"), row("phone_v2", "98480 00012", "2"), row("phone_v2", "+919848000012", "7"), row("phone_v2", "040 2345 0000", "0", "Farm"),
            row("name", "Ravi Office", "Ravi", "Office"), row("vnd.com.whatsapp.profile", "919848000012@s.whatsapp.net", "WhatsApp"), row("group_membership", "7"), row("group_membership", "99"),
            row("contact_event", "19800504", "3"), row("contact_event", "--12-01", "1"), row("organization", "Acme", null, null, "Manager", "Sales"), row("note", "")), mapOf("7" to "Friends"), skipped = { odd += it })
        assertEquals("Ravi Teja", c.label); assertEquals(listOf("Ravi Office"), c.nicknames)
        assertEquals(listOf(Entry("98480 00012", "mobile"), Entry("040 2345 0000", "Farm")), c.phones)
        assertEquals(listOf(Entry("1980-05-04", "birthday"), Entry("--12-01", "anniversary")), c.dates); assertEquals(listOf("Friends"), c.groups)
        assertEquals("Manager", c.jobTitle); assertEquals(1, odd.size)
    }

    @Test fun awkwardEntriesStillComeIn() {
        assertEquals("", PhoneRows.toContact("98480 00012", listOf(row("phone_v2", "+91 98480 00012", "2"))).displayName)
        assertEquals("a@b.in", PhoneRows.toContact("a@b.in", listOf(row("email_v2", "a@b.in", "1"))).label)
        assertEquals("Only a name", PhoneRows.toContact("Only a name", emptyList()).label)
        assertEquals("Acme", PhoneRows.toContact("", listOf(row("organization", "Acme"))).label)
        assertFalse(PhoneRows.toContact("", listOf(row("vnd.com.whatsapp.profile", "x"))).hasContent)
        assertEquals("*121#", PhoneRows.toContact("Balance", listOf(row("phone_v2", "*121#", "99"))).phones.single().value)
    }

    @Test fun nonsenseRowsNeverLoseThePerson() {
        val r = Random(7); val types = listOf("name", "phone_v2", "email_v2", "postal-address_v2", "organization", "contact_event", "im", "relation", "group_membership", "website", "nickname", "odd")
        val bits = listOf(null, "", "0", "-1", "999999999999", "BEGIN:VCARD", "\n", "రవి", "\u0000", "2020-13-45", ";;;")
        repeat(5000) {
            val c = PhoneRows.toContact("Kept", List(r.nextInt(8)) { row(types[r.nextInt(types.size)], *Array(r.nextInt(12)) { bits[r.nextInt(bits.size)] }) })
            assertTrue(c.hasContent)
            assertEquals(listOf(c), VCard.read(VCard.write(listOf(c), complete = true)).contacts) // and it can be stored
        }
    }
}
