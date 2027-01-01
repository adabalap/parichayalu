package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class RestoreTest {
    private val pass = "correct horse battery".toCharArray()
    private val ravi = Contact(id = "r", name = Name(given = "Ravi"), phones = listOf(Entry("9848012345", "mobile"))); private val sita = Contact(id = "s", name = Name(given = "Sita"), phones = listOf(Entry("9848012346")))
    private fun edited() = ContactBook(MemoryStore()).also { it.import(listOf(ravi, sita)); it.save(ravi.copy(jobTitle = "Plumber")); it.delete(listOf("s")) }

    @Test fun aDateWithNoLabelNeverStopsABackup() {
        val anu = ContactsCsv.read("First Name,Last Name,Phone 1 - Value,Event 1 - Label,Event 1 - Value\nAnu,,9848000001,,2020-05-05\n").contacts
        assertEquals("other", Backup.open(Backup.create(anu, pass), pass).single().dates.single().label)
    }
    @Test fun everyRestoreKeepsOneOfEach() {
        val backup = Backup.open(Backup.create(listOf(ravi, sita), pass), pass)
        val mine = edited(); assertEquals(listOf("r"), mine.differing(backup).map { it.id }); mine.restoreFrom(backup, theirs = false)
        assertEquals(setOf("Ravi Plumber", "Sita "), mine.all().map { it.label + " " + it.jobTitle }.toSet())
        val theirs = edited(); val step = theirs.restoreFrom(backup, theirs = true)!!; assertEquals(setOf("Ravi ", "Sita "), theirs.all().map { it.label + " " + it.jobTitle }.toSet()); assertTrue(theirs.differing(backup).isEmpty())
        theirs.undo(step); assertEquals("undo brings my version back", "Plumber", theirs.all().single().jobTitle)
        assertNull("nothing to do a second time", mine.restoreFrom(backup, theirs = false))
    }
    @Test fun aFileIsReadCardByCardAsItIsReadWhole() {
        val text = VCard.write(List(50) { Contact(id = "$it", name = Name(given = "రవి $it"), notes = listOf("END:VCARD\nBEGIN:VCARD"), photo = Photo("aGVsbG8=".repeat(900))) }) + "BEGIN:VCARD\nVERSION:3.0\nEND:VCARD\nBEGIN:VCARD\nFN:No end\nTEL:1"
        for (bytes in listOf(text.toByteArray(), text.replace("\r\n", "\n").toByteArray(), text.replace("\r\n", "\r").replace("\n", "\r").toByteArray(), "\uFEFF$text".toByteArray(), byteArrayOf(-1, -2) + text.toByteArray(Charsets.UTF_16LE), "BEGIN:VCARD\nFN:Zo\u00EB\nEND:VCARD\n".toByteArray(Charsets.ISO_8859_1))) {
            val whole = VCard.read(bytes); var n = 0; val slow = object : java.io.FilterInputStream(bytes.inputStream()) { override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 7)) }
            val one = VCard.read(slow) { n++; it }
            fun plain(l: List<Contact>) = l.map { it.copy(id = "") }
            assertEquals(plain(whole.contacts), plain(one.contacts)); assertEquals(whole.problems, one.problems); assertEquals(one.contacts.size, n); assertTrue(n > 0)
        }
    }
}
