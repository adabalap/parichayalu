package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** With PARICHAYALU_SHEETS set, real spreadsheet programs join in: see docs/ARCHITECTURE.md. */
class SheetTest {
    private val anu = Contact(id = "anu", name = Name(prefix = "Dr", given = "అను", family = "Rao"), phones = listOf(Entry("+91 98480 00006", "mobile", true), Entry("04023450000", "work"), Entry("007", "")), emails = listOf(Entry("a@example.com", "home")),
        addresses = listOf(Address(street = "12 Lake Road\nFlat 3", extended = "Block B", city = "Pune", postcode = "011001", label = "home"), Address(city = "Second")), dates = listOf(Entry("--12-25", "birthday"), Entry("2010-05-01", "anniversary")),
        notes = listOf("one", "two & <three> \"four\" _x0041_"), groups = listOf("High school", "A, B"), relations = listOf(Relation("Ravi", "friend", "ravi")), photo = Photo("QUJD"), privacy = Privacy.FULL, starred = true).tidy()
    private val ravi = Contact(id = "ravi", displayName = "Ravi Teja", phones = listOf(Entry("9848000002", "mobile")), company = "=1+1", jobTitle = "+cmd").tidy()
    private val only = Contact(id = "n", phones = listOf(Entry("9000000000", "mobile")), notes = listOf("x".repeat(40_000))).tidy()
    private val all = listOf(anu, ravi, only)

    @Test fun anUntouchedSheetChangesNothing() = assertEquals(SheetPlan(emptyList(), emptyList(), emptyList(), emptyList()), Sheet.plan(Sheet.write(all), all))

    @Test fun phoneEditsSinceThenAreKept() {
        val now = listOf(anu.copy(company = "New Co", phones = anu.phones.reversed()), ravi, only)
        assertEquals(0, Sheet.plan(Sheet.write(all), now).edits.size)
    }
    @Test fun badFilesAreRefusedPlainly() {
        for (b in listOf("PK\u0003\u0004nonsense".toByteArray(), byteArrayOf('P'.code.toByte(), 'K'.code.toByte(), 3, 4), Sheet.write(all).copyOf(900))) assertThrows(SheetException::class.java) { Sheet.plan(b, all) }
        assertTrue(Sheet.isSheet(Sheet.write(all))); assertFalse(Sheet.isSheet("BEGIN:VCARD".toByteArray()))
    }
    @Test fun oneStepCoversEverythingAndUndoes() {
        val store = MemoryStore(); val book = ContactBook(store); book.import(all); val before = store.all().toSet()
        val id = book.fromSheet(listOf(ravi.copy(company = "X"), Contact(id = "new", displayName = "New")), listOf("n"))!!
        assertEquals(setOf("anu", "ravi", "new"), store.all().map { it.id }.toSet()); assertEquals(UndoResult.Done, book.undo(id)); assertEquals(before, store.all().toSet())
    }

    /** Written for ci-free local use: first run saves files, a spreadsheet program edits them, the second run checks. */
    @Test fun realPrograms() {
        val dir = File(System.getenv("PARICHAYALU_SHEETS") ?: return)
        val edited = File(dir, "edited.xlsx"); val same = File(dir, "same.xlsx"); val web = File(dir, "web.xlsx")
        if (!edited.exists()) { File(dir, "book.xlsx").writeBytes(Sheet.write(all)); File(dir, "book.prchbk").writeBytes(Backup.create(all, "correct horse battery".toCharArray())); return }
        assertEquals("opened and saved again", SheetPlan(emptyList(), emptyList(), emptyList(), emptyList()), Sheet.plan(same.readBytes(), all))
        val p = Sheet.plan(edited.readBytes(), all); println(p.edits.map { it.what }); println(p.problems)
        val a = p.edits.single { it.before.id == "anu" }.after
        assertEquals(listOf(Entry("+91 98480 99999", "mobile", true), Entry("007", "")), a.phones); assertEquals("Hyderabad", a.addresses[0].city); assertEquals("Block B", a.addresses[0].extended); assertEquals(anu.addresses[1], a.addresses[1])
        assertEquals(listOf(Entry("1986-12-25", "birthday"), Entry("2010-05-01", "anniversary")), a.dates); assertEquals(anu.notes, a.notes); assertEquals(anu.relations, a.relations); assertEquals(anu.photo, a.photo); assertEquals("Dr", a.name.prefix); assertEquals(anu.privacy, a.privacy); assertEquals(listOf("High school", "Relatives"), a.groups)
        val r = p.edits.single { it.before.id == "ravi" }.after; assertEquals("రవి", r.label); assertEquals("a real date cell", "1990-02-01", r.dates.single().value); assertEquals("=1+1", r.company)
        val n = p.added.single(); assertEquals("Yadagiri", n.label); assertEquals("a number typed as a number", "9848000077", n.phones.single().value); assertEquals("Plumber", n.jobTitle)
        assertEquals(listOf("n"), p.missing.map { it.id }); assertEquals(listOf("The column \"My own\" isn't used"), p.problems)
        if (web.exists()) assertEquals("the page for Windows makes the same file", SheetPlan(emptyList(), emptyList(), emptyList(), emptyList()), Sheet.plan(web.readBytes(), all))
    }
}
