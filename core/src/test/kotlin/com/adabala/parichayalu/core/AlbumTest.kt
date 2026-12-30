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
    /** Android's own way of doing it, which every backup before 0.28 was made with, and which the page for computers uses. */
    @Test fun ourPiecesMakeTheSameAsTheWhole() {
        val r = java.util.Random(5); fun some(n: Int) = ByteArray(n).also(r::nextBytes)
        for (size in listOf(0, 1, 15, 16, 17, 255, 4096, 70_001, 300_000)) for (extra in listOf(0, 13, 16, 41)) {
            val key = javax.crypto.spec.SecretKeySpec(some(32), "AES"); val nonce = some(12); val aad = some(extra); val text = some(size)
            val whole = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").run { init(1, key, javax.crypto.spec.GCMParameterSpec(128, nonce)); updateAAD(aad); doFinal(text) }
            val g = Gcm(key, nonce, aad); val b = text.copyOf(); var at = 0; while (at < size) { val n = minOf(1 + r.nextInt(5000), size - at); g.seal(b, at, n); at += n }
            assertArrayEquals("$size with $extra", whole, b + g.tag())
            val o = Gcm(key, nonce, aad); o.seen(b, 0, size); assertTrue(o.matches(whole.copyOfRange(size, size + 16))); Gcm(key, nonce, aad).opened(b, 0, size); assertArrayEquals(text, b)
        }
    }
    @Test fun aBackupIsStillTheOldKindAndAnyDamageIsCaught() {
        val list = (1..9).map { p(it, away(it)) }; val key = Backup.keyFor(pass); val file = java.io.File.createTempFile("backup", ".prchbk"); Backup.create(list, key, "s", file); val b = file.readBytes()
        val body = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding").run { init(2, javax.crypto.spec.SecretKeySpec(key.toBytes().copyOfRange(16, 48), "AES"), javax.crypto.spec.GCMParameterSpec(128, b.copyOfRange(28, 40))); updateAAD(b, 0, 41); String(doFinal(b, 41, b.size - 41)) }
        assertTrue(body.startsWith("COUNT:9\r\nSETUP:")); assertEquals(9, VCard.read(body).contacts.size)
        assertEquals(list.map { it.full() }, Backup.openAll(file, pass) { it }.contacts); assertEquals("s", Backup.openAll(file, pass) { it }.setup)
        for (i in listOf(5, 9, 20, 35, 40, 41, 5000, b.size - 17, b.size - 1)) { file.writeBytes(b.copyOf().also { it[i] = (it[i] + 1).toByte() }); var got = 0; assertThrows("byte $i", BackupException::class.java) { Backup.openAll(file, pass) { got++; it } }; assertEquals(0, got) }
        file.writeBytes(b.copyOf(b.size - 100)); assertThrows(BackupException::class.java) { Backup.openAll(file, pass) { it } }; file.delete()
    }
}
