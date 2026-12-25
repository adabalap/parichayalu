package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class BookTest {
    private fun person(id: String, name: String, vararg phones: String) = Contact(id = id, name = Name(given = name), phones = phones.map { Entry(it, "mobile") })
    private val pass = "correct horse battery".toCharArray()

    // ---------- backup ----------
    @Test fun backupRestoresEverythingIncludingPrivateFields() {
        val list = listOf(person("1", "రవి", "98765 43210").copy(privacy = Privacy.PRIVATE, notes = listOf("  spaced  "), expiresOn = "2027-01-01"), Contact(id = "2", company = "Acme"))
        val file = Backup.create(list, pass)
        assertEquals(list.map { it.tidy() }, Backup.open(file, pass)); assertFalse("43210" in String(file, Charsets.ISO_8859_1))
    }
    private fun fails(file: ByteArray, p: CharArray = pass) = assertThrows(BackupException::class.java) { Backup.open(file, p) }
    @Test fun backupRejectsWrongPassphraseAndDamage() {
        val file = Backup.create(listOf(person("1", "Ravi")), pass)
        fails(file, "wrong passphrase".toCharArray())
        for (i in listOf(0, 13, 30, 40, 50, file.size - 1)) fails(file.clone().also { it[i] = (it[i].toInt() xor 1).toByte() })
        fails(file.copyOf(file.size - 5)); fails(ByteArray(3))
        assertThrows(BackupException::class.java) { Backup.create(emptyList(), "short".toCharArray()) }
    }

    @Test fun automaticBackupsOpenWithThePassphraseButDoNotHoldIt() {
        val saved = Backup.keyFor(pass).toBytes(); assertEquals(48, saved.size)
        val list = listOf(person("1", "Ravi", "1234567")); val a = Backup.create(list, Backup.Key(saved)); val b = Backup.create(list, Backup.Key(saved))
        assertEquals(list, Backup.open(a, pass)); assertEquals(list, Backup.open(b, pass)); assertFalse("every backup must differ", a.contentEquals(b)); fails(a, "wrong passphrase".toCharArray())
    }

    // ---------- phones ----------
    @Test fun phoneNumbersMatchHoweverTheyAreWritten() {
        val p = Phones()
        listOf("9876543210", "09876543210", "+91 98765-43210", "0091 98765 43210", "919876543210", "+91 (0) 98765 43210", "౯౮౭౬౫౪౩౨౧౦", "98765 43210,,123").forEach { assertEquals(it, "+919876543210", p.normalize(it)) }
        assertEquals("+12025550123", p.normalize("+1 (202) 555-0123")); assertEquals("100", p.normalize("100")); assertEquals("+914023456789", p.normalize("040-23456789"))
        assertEquals("https://wa.me/919876543210", p.whatsAppLink("098765 43210")); assertNull(p.whatsAppLink("100"))
    }

    // ---------- duplicates and merge ----------
    @Test fun duplicatesNeedMoreThanASharedNumber() {
        val d = Merger().findDuplicates(listOf(person("a", "Ravi Kumar", "9876543210"), person("b", "ravi", "+919876543210"),
            person("c", "Sita", "9876543210"), person("d", "Ravi Kumar", "9000000001"), person("e", "", "9000000009"), person("f", "Gopal", "09000000009")))
        assertEquals(setOf(setOf("a", "b"), setOf("e", "f")), d.filter { it.match == Match.LIKELY }.map { it.ids.toSet() }.toSet())
        assertTrue(d.any { it.match == Match.POSSIBLE && it.ids.toSet() == setOf("a", "d") }); assertTrue(d.any { it.match == Match.POSSIBLE && "c" in it.ids })
    }

    private fun book() = ContactBook(MemoryStore()).apply {
        save(person("a", "Ravi", "98765 43210").copy(company = "Acme", dates = listOf(Entry("1980-01-01", "birthday")), privacy = Privacy.FULL))
        save(person("b", "Ravi Kumar", "+919876543210", "040 23456789").copy(company = "Globex", dates = listOf(Entry("1981-01-01", "birthday")), privacy = Privacy.PRIVATE))
        save(person("s", "Sita", "9000000001")); relate("s", "b", "spouse")
    }

    @Test fun mergeLosesNothingAndStaysPrivate() {
        val b = book(); val p = b.previewMerge("a", listOf("b"))
        assertEquals(3, p.conflicts.size); assertEquals("previewing must not change anything", 3, b.all().size)
        b.merge("a", listOf("b"))
        val m = b.get("a")!!
        assertEquals(2, m.phones.size); assertEquals(Privacy.PRIVATE, m.privacy); assertTrue("Ravi Kumar" in m.nicknames)
        assertTrue(m.notes.any { "Globex" in it }); assertTrue(m.dates.any { it.value == "1981-01-01" }); assertNull(b.get("b"))
        assertEquals("a", b.get("s")!!.relations.single().targetId); assertEquals("s", m.relations.single().targetId)
    }

    @Test fun undoRestoresExactlyButNeverOverNewerEdits() {
        val b = book(); val before = b.all().toSet(); val id = b.merge("a", listOf("b"))!!
        assertEquals(UndoResult.Done, b.undo(id)); assertEquals(before, b.all().toSet())
        val again = b.merge("a", listOf("b"))!!
        val edit = b.save(b.get("a")!!.copy(jobTitle = "Engineer"))!!
        assertEquals(UndoResult.Blocked(listOf("a")), b.undo(again)); assertEquals("Engineer", b.get("a")!!.jobTitle)
        assertEquals(UndoResult.Done, b.undo(edit)); assertEquals(UndoResult.Done, b.undo(again)); assertEquals(before, b.all().toSet())
        val gone = b.delete(listOf("s"))!!; assertNull(b.get("s")); b.undo(gone); assertEquals(before, b.all().toSet())
    }

    @Test fun importNeverOverwrites() {
        val b = book(); val n = b.all().size
        val id = b.import(listOf(person("a", "Someone else", "1"), person("z", "Z", "2"), person("z", "Z2", "3")))!!
        assertEquals(n + 3, b.all().size); assertEquals("Ravi", b.get("a")!!.name.given)
        assertNull("importing the same contact again does nothing", b.import(listOf(b.get("a")!!))); b.undo(id); assertEquals(n, b.all().size)
    }

    @Test fun importedRelationsFollowRenamedContacts() {
        val b = ContactBook(MemoryStore()); b.save(person("x", "Existing"))
        b.import(listOf(person("x", "New Ram"), person("y", "Sita").copy(relations = listOf(Relation("New Ram", "spouse", "x")))))
        val ram = b.all().first { it.name.given == "New Ram" }
        assertEquals(ram.id, b.get("y")!!.relations.single().targetId)
    }

    // ---------- what other apps can see ----------
    @Test fun onlyChosenFieldsLeaveTheApp() {
        val today = "2026-12-25"
        val c = person("1", "Ravi", "098765 43210").copy(notes = listOf("SECRET"), emails = listOf(Entry("r@x.in")), nicknames = listOf("SECRET"), relations = listOf(Relation("SECRET", "x")))
        val v = Publisher.view(c, today)!!
        assertEquals(Published("1", "Ravi", listOf(Entry("+919876543210", "mobile"))), v)
        assertNull(Publisher.view(c.copy(privacy = Privacy.PRIVATE), today)); assertNull(Publisher.view(c.copy(expiresOn = "2026-12-24"), today)); assertNotNull(Publisher.view(c.copy(expiresOn = today), today))
        assertFalse("SECRET" in Publisher.view(c.copy(privacy = Privacy.FULL), today).toString())
        val first = Publisher.plan(listOf(c), emptyMap(), today); assertEquals(1, first.insert.size)
        val state = first.insert.associate { it.id to it.fingerprint }
        assertEquals(PublishPlan(emptyList(), emptyList(), emptyList()), Publisher.plan(listOf(c.copy(notes = listOf("changed"))), state, today))
        assertEquals(1, Publisher.plan(listOf(c.copy(name = Name(given = "R"))), state, today).update.size)
        assertEquals(listOf("1"), Publisher.plan(listOf(c.copy(privacy = Privacy.PRIVATE)), state, today).delete)
    }

    @Test fun portableExportCarriesNoAppSettings() = assertFalse("PARICHAYALU" in VCard.write(listOf(person("1", "R", "1").copy(privacy = Privacy.PRIVATE, ringtone = "x"))))
}
