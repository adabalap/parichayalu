package com.adabala.parichayalu.core

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class AlbumTest {
    private val shelf = HashMap<String, Photo>()
    private val pass = "correct horse battery".toCharArray()
    private fun pic(n: Int, size: Int = 60_000) = Photo(java.util.Base64.getEncoder().encodeToString(ByteArray(size) { (it * n + n).toByte() }))
    private fun away(n: Int) = "k$n".let { shelf[it] = pic(n); Photo(uri = Album.MARK + it) }
    private fun p(n: Int, photo: Photo?) = Contact(id = "i$n", name = Name(given = "Person $n"), phones = listOf(Entry("98480000$n", "mobile")), notes = listOf("END:VCARD\nBEGIN:VCARD $n"), photo = photo)
    init { Album.open = { shelf[it] } }
    @After fun close() { Album.open = { null } }

    @Test fun aBackupHoldsThePicturesAndNotTheirMarks() {
        val list = (1..60).map { p(it, if (it % 4 == 0) null else away(it)) } // several megabytes, so it is read in pieces
        val file = Backup.create(list, pass, "a=1"); val back = Backup.openAll(file, pass)
        assertEquals(list.map { it.copy(photo = it.photo?.full()) }, back.contacts); assertEquals("a=1", back.setup); assertEquals(pic(1), back.contacts[0].photo)
    }
    @Test fun aLostPictureDoesNotStopABackup() { shelf.clear(); assertNull(Backup.open(Backup.create(listOf(p(1, Photo(uri = Album.MARK + "gone"))), pass), pass).single().photo) }
    @Test fun otherAppsNeverSeeAMark() {
        val c = p(1, away(1)); assertTrue("ENCODING=b" in VCard.write(listOf(c))); assertFalse(Album.MARK in VCard.write(listOf(c)).replace("\r\n ", "")); assertFalse(Album.MARK in ContactsCsv.writeGoogle(listOf(c)))
        assertEquals(c, VCard.read(VCard.write(listOf(c), complete = true, marks = true)).contacts.single())
        shelf.clear(); assertFalse("PHOTO" in VCard.write(listOf(c)))
    }
    @Test fun savingTheSamePictureAgainIsNoChange() {
        val inner = MemoryStore(); val store = object : ContactStore by inner { override fun hold(c: Contact) = c.photo?.takeIf { it.base64.isNotEmpty() }?.let { x -> val k = "h" + x.base64.hashCode(); shelf[k] = x; c.copy(photo = Photo(uri = Album.MARK + k)) } ?: c }
        val book = ContactBook(store); val c = p(1, pic(3)); val first = book.save(c); assertNotNull(first); assertTrue(book.get("i1")!!.photo!!.away); assertNull(book.save(c)); assertNull(book.import(listOf(c)))
        assertEquals(pic(3), book.get("i1")!!.full().photo); book.save(book.get("i1")!!.copy(photo = null)); assertEquals(UndoResult.Done, book.undo(book.history().first().id)); assertEquals(pic(3), book.get("i1")!!.full().photo)
    }
    @Test fun theMainNumberAndTheSim() {
        val c = Contact(id = "a", name = Name(given = "Anu"), phones = listOf(Entry("1111111", "mobile"), Entry("2222222", "work")))
        assertEquals("1111111", c.main); val d = c.withMain("2222222"); assertEquals("2222222", d.main); assertEquals("1111111", d.withMain("1111111").main); assertEquals(1, d.withMain("1111111").phones.count { it.primary })
        assertNull(c.sim); assertEquals(2, c.withSim(2).sim); assertEquals(1, c.withSim(2).withSim(1).sim); assertEquals(c, c.withSim(2).withSim(null)); assertEquals(2, VCard.read(VCard.write(listOf(c.withSim(2)), complete = true)).contacts.single().sim)
    }
    @Test fun aNewPassphraseMustBeWorthHaving() {
        assertNotNull(Backup.weak("hyderabad1")); assertNotNull(Backup.weak("aaaaaaaaaaaaaaaaaaaa")); assertNotNull(Backup.weak("1212121212121212")); assertNull(Backup.weak("correct horse battery"))
        val words = listOf("river", "stone", "mango", "cloud", "tiger", "paper", "lemon", "engine"); val s = Backup.suggest(words); assertEquals(6, s.split(' ').size); assertTrue(s.split(' ').all { it in words })
    }
}
