package com.adabala.parichayalu.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupException(message: String) : Exception(message)

/**
 * A backup is one file: a 41-byte header, then the contacts as a complete vCard file sealed with AES-256-GCM.
 * The key comes from the user's passphrase (PBKDF2-HMAC-SHA256), never from the phone, so it opens on a new phone.
 * The format is documented here on purpose: anyone with the passphrase can open it without this app.
 *
 * Before the contacts there may be one line, "SETUP:" and then Base64: how the app was arranged. Whoever doesn't know it can skip it.
 *
 * Header: "PRCHBK01" (8) | iterations (4, big endian) | salt (16) | nonce (12) | reserved 0 (1)
 */
object Backup {
    private val MAGIC = "PRCHBK01".toByteArray()
    private const val HEADER = 41
    private const val SETUP = "SETUP:"
    private const val PIECE = 1 shl 18
    private val CARD = "BEGIN:VCARD\r\n".toByteArray()
    private val END = "\nEND:VCARD\r\n".toByteArray()
    const val ITERATIONS = 600_000
    const val MIN_PASSPHRASE = 10

    /**
     * What automatic backups keep instead of the passphrase. It can make backups the passphrase opens,
     * but the passphrase cannot be worked out from it.
     */
    class Key internal constructor(internal val salt: ByteArray, internal val key: ByteArray) {
        constructor(saved: ByteArray) : this(saved.copyOf(16), saved.copyOfRange(16, 48)) { require(saved.size == 48) }
        fun toBytes() = salt + key
    }

    /** What is wrong with a new passphrase, or null. Whoever has a copy can go on guessing, so a short one is no use. An old backup opens whatever its passphrase. */
    fun weak(p: String): String? = when {
        p.length < 16 -> "Use at least 16 characters. Five or six random words are easier to write down than symbols."
        p.lowercase().filter { !it.isWhitespace() }.toSet().size < 8 -> "That repeats itself too much. Try a few random words."
        else -> null
    }
    /** Six words nobody chose. */
    fun suggest(words: List<String>): String { val r = SecureRandom(); return List(6) { words[r.nextInt(words.size)] }.joinToString(" ") }

    fun isOne(start: ByteArray) = start.size >= 8 && start.copyOf(8).contentEquals(MAGIC)

    fun keyFor(passphrase: CharArray): Key {
        if (passphrase.size < MIN_PASSPHRASE) throw BackupException("Use a passphrase of at least $MIN_PASSPHRASE characters")
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        return Key(salt, key(passphrase, salt, ITERATIONS).encoded)
    }

    /** What was in a backup. [setup] is empty in one made before 0.21. */
    class Opened(val contacts: List<Contact>, val setup: String)

    fun create(contacts: List<Contact>, passphrase: CharArray, setup: String = ""): ByteArray = create(contacts, keyFor(passphrase), setup)
    fun create(contacts: List<Contact>, with: Key, setup: String = ""): ByteArray {
        val out = ByteArrayOutputStream(); write(contacts, with, setup, out); return out.toByteArray().also { b -> verify(contacts, with, setup, b.size.toLong()) { b.inputStream() } }
    }

    /** Makes a backup in [to]. It holds one person at a time, so the size of the book doesn't matter. If anything is wrong, no file is left. */
    fun create(contacts: List<Contact>, with: Key, setup: String, to: File) {
        try { to.outputStream().buffered(PIECE).use { write(contacts, with, setup, it) }; verify(contacts, with, setup, to.length()) { to.inputStream() } } catch (e: Throwable) { to.delete(); throw e }
    }

    private fun write(contacts: List<Contact>, with: Key, setup: String, out: OutputStream) {
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).putInt(ITERATIONS).put(with.salt).put(nonce).put(0).array()
        val gcm = Gcm(SecretKeySpec(with.key, "AES"), nonce, header); out.write(header)
        fun put(s: String) { val b = s.toByteArray(); gcm.seal(b, 0, b.size); out.write(b) }
        put("COUNT:${contacts.size}\r\n" + if (setup.isEmpty()) "" else SETUP + java.util.Base64.getEncoder().encodeToString(setup.toByteArray()) + "\r\n")
        contacts.forEach { put(VCard.write(listOf(it.tidy()), complete = true)) }
        out.write(gcm.tag())
    }

    /** A backup nobody has opened is a guess, so open it before saying it worked. */
    private fun verify(contacts: List<Contact>, with: Key, setup: String, size: Long, open: () -> InputStream) {
        var n = 0; var wrong: String? = null
        val said = read(size, open, { _, _ -> SecretKeySpec(with.key, "AES") }) { c -> if (wrong == null && (n >= contacts.size || c != contacts[n].tidy().full())) wrong = c.label; n++ }
        if (wrong != null) throw BackupException("The backup was not saved, because $wrong did not come back the same. Open them, tap Edit and Save, then try again")
        if (n != contacts.size || said != setup) throw BackupException("The backup did not match your contacts, so it was not saved")
    }

    fun open(file: ByteArray, passphrase: CharArray): List<Contact> = openAll(file, passphrase).contacts

    fun openAll(file: ByteArray, passphrase: CharArray): Opened { val all = ArrayList<Contact>(); val setup = read(file.size.toLong(), { file.inputStream() }, { s, n -> key(passphrase, s, n) }) { all += it }; return Opened(all, setup) }
    /** [keep] sees each person as they are read, so a photo can be put away before the next one comes. */
    fun openAll(file: File, passphrase: CharArray, keep: (Contact) -> Contact): Opened { val all = ArrayList<Contact>(); val setup = read(file.length(), { file.inputStream() }, { s, n -> key(passphrase, s, n) }) { all += keep(it) }; return Opened(all, setup) }

    /** Hands over the people one by one, and returns the setup. The whole file is checked first, so nothing from a damaged or altered one gets through. */
    private fun read(size: Long, open: () -> InputStream, keyOf: (ByteArray, Int) -> SecretKeySpec, onPerson: (Contact) -> Unit): String {
        val header = open().use { i -> ByteArray(HEADER).also { b -> var n = 0; while (n < HEADER) { val r = i.read(b, n, HEADER - n); if (r < 0) break; n += r } } }
        if (size < HEADER + 16 || !header.copyOf(8).contentEquals(MAGIC)) throw BackupException("This is not a Parichayalu backup")
        val buffer = ByteBuffer.wrap(header, 8, HEADER - 8)
        val iterations = buffer.int
        if (iterations !in 100_000..10_000_000) throw BackupException("This backup is damaged")
        val salt = ByteArray(16).also { buffer.get(it) }; val nonce = ByteArray(12).also { buffer.get(it) }
        val key = keyOf(salt, iterations); val length = size - HEADER - 16
        /** Runs over the sealed part, and gives back the check value at the end of the file. */
        fun pass(each: (ByteArray, Int) -> Unit): ByteArray = open().use { i ->
            fun fill(b: ByteArray, n: Int) { var at = 0; while (at < n) { val r = i.read(b, at, n - at); if (r < 0) throw BackupException("This backup is damaged"); at += r } }
            fill(ByteArray(HEADER), HEADER); val b = ByteArray(PIECE); var left = length
            while (left > 0) { val n = minOf(left, PIECE.toLong()).toInt(); fill(b, n); each(b, n); left -= n }
            ByteArray(16).also { fill(it, 16) }
        }
        val check = Gcm(key, nonce, header); val tag = pass { b, n -> check.seen(b, 0, n) }
        if (!check.matches(tag)) throw BackupException("Wrong passphrase, or the backup is damaged")

        var setup = ""; var expected: Int? = null; var started = false; var n = 0; val text = Held()
        fun people(bytes: Int) { if (bytes > 0) { VCard.read(text.take(bytes)).contacts.forEach { n++; onPerson(it) } } }
        val gcm = Gcm(key, nonce, header)
        pass { b, len ->
            gcm.opened(b, 0, len); text.add(b, len)
            if (!started) { // the first lines are not people. They may not all have come yet
                val end = text.indexOf(CARD, 0); if (end >= 0) { val lines = text.take(end).split("\r\n"); started = true
                    expected = lines[0].removePrefix("COUNT:").toIntOrNull(); lines.getOrNull(1)?.takeIf { it.startsWith(SETUP) }?.let { l -> setup = runCatching { String(java.util.Base64.getDecoder().decode(l.removePrefix(SETUP))) }.getOrDefault("") } }
            }
            if (started) people(text.lastIndexOf(END).let { if (it < 0) 0 else it + END.size })
        }
        if (!started) { val lines = text.take(text.size).split("\r\n"); expected = lines[0].removePrefix("COUNT:").toIntOrNull(); lines.getOrNull(1)?.takeIf { it.startsWith(SETUP) }?.let { l -> setup = runCatching { String(java.util.Base64.getDecoder().decode(l.removePrefix(SETUP))) }.getOrDefault("") } }
        else people(text.size)
        if (n != expected) throw BackupException("The backup holds $expected contacts but $n could be read")
        return setup
    }

    /** Bytes waiting to become whole cards. */
    private class Held {
        private var b = ByteArray(1 shl 16); var size = 0; private set
        fun add(from: ByteArray, n: Int) { if (size + n > b.size) b = b.copyOf(maxOf(b.size * 2, size + n)); System.arraycopy(from, 0, b, size, n); size += n }
        fun take(n: Int): String { val s = String(b, 0, n); System.arraycopy(b, n, b, 0, size - n); size -= n; return s }
        private fun at(i: Int, w: ByteArray): Boolean { for (k in w.indices) if (b[i + k] != w[k]) return false; return true }
        fun indexOf(w: ByteArray, from: Int): Int { for (i in from..size - w.size) if (at(i, w)) return i; return -1 }
        fun lastIndexOf(w: ByteArray): Int { for (i in size - w.size downTo 0) if (at(i, w)) return i; return -1 }
    }

    /** Deliberately slow, so guessing passphrases is expensive. */
    private fun key(pass: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(pass, salt, iterations, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(key, "AES")
    }
}
