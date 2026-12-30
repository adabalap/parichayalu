package com.adabala.parichayalu.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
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
    private const val CHUNK = 1 shl 20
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

    fun keyFor(passphrase: CharArray): Key {
        if (passphrase.size < MIN_PASSPHRASE) throw BackupException("Use a passphrase of at least $MIN_PASSPHRASE characters")
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        return Key(salt, key(passphrase, salt, ITERATIONS).encoded)
    }

    /** What was in a backup. [setup] is empty in one made before 0.21. */
    class Opened(val contacts: List<Contact>, val setup: String)

    fun create(contacts: List<Contact>, passphrase: CharArray, setup: String = ""): ByteArray = create(contacts, keyFor(passphrase), setup)

    fun create(contacts: List<Contact>, with: Key, setup: String = ""): ByteArray {
        val salt = with.salt
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).putInt(ITERATIONS).put(salt).put(nonce).put(0).array()
        val key = SecretKeySpec(with.key, "AES")
        // photos are fetched one person at a time, and nothing big is held longer than it is needed
        val file = seal(body(contacts, setup), key, nonce, header)
        // A backup nobody has opened is a guess, so open it before saying it worked.
        var n = 0; var same = true
        val said = read(file, key, nonce, header) { got -> got.forEach { c -> if (same) same = n < contacts.size && c == contacts[n].tidy().full(); n++ } }
        if (!same || n != contacts.size || said != setup) throw BackupException("The backup did not match your contacts, so it was not saved")
        return file
    }

    private fun body(contacts: List<Contact>, setup: String): ByteArray = ByteArrayOutputStream().apply {
        write(("COUNT:${contacts.size}\r\n" + if (setup.isEmpty()) "" else SETUP + java.util.Base64.getEncoder().encodeToString(setup.toByteArray()) + "\r\n").toByteArray())
        contacts.forEach { write(VCard.write(listOf(it.tidy()), complete = true).toByteArray()) }
    }.toByteArray()

    private fun seal(body: ByteArray, key: SecretKeySpec, nonce: ByteArray, header: ByteArray): ByteArray {
        val cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce, header); val file = header.copyOf(HEADER + cipher.getOutputSize(body.size))
        val n = cipher.doFinal(body, 0, body.size, file, HEADER)
        return if (HEADER + n == file.size) file else file.copyOf(HEADER + n)
    }

    fun open(file: ByteArray, passphrase: CharArray): List<Contact> = openAll(file, passphrase).contacts

    fun openAll(file: ByteArray, passphrase: CharArray): Opened {
        if (file.size < HEADER + 16 || !file.copyOf(8).contentEquals(MAGIC)) throw BackupException("This is not a Parichayalu backup")
        val header = file.copyOf(HEADER)
        val buffer = ByteBuffer.wrap(header, 8, HEADER - 8)
        val iterations = buffer.int
        if (iterations !in 100_000..10_000_000) throw BackupException("This backup is damaged")
        val salt = ByteArray(16).also { buffer.get(it) }
        val nonce = ByteArray(12).also { buffer.get(it) }
        val all = ArrayList<Contact>(); val setup = read(file, key(passphrase, salt, iterations), nonce, header) { all += it }
        return Opened(all, setup)
    }

    /** Hands over the people a few at a time, and returns the setup. */
    private fun read(file: ByteArray, key: SecretKeySpec, nonce: ByteArray, header: ByteArray, onPeople: (List<Contact>) -> Unit): String {
        val body = try {
            cipher(Cipher.DECRYPT_MODE, key, nonce, header).doFinal(file, HEADER, file.size - HEADER)
        } catch (_: AEADBadTagException) {
            throw BackupException("Wrong passphrase, or the backup is damaged")
        }
        var at = 0
        fun line(): String { var e = at; while (e < body.size && body[e] != '\n'.code.toByte()) e++; return String(body, at, e - at).trimEnd('\r').also { at = minOf(e + 1, body.size) } }
        val expected = line().removePrefix("COUNT:").toIntOrNull(); var setup = ""
        val mark = SETUP.toByteArray(); if (body.size - at > mark.size && mark.indices.all { body[at + it] == mark[it] }) setup = runCatching { String(java.util.Base64.getDecoder().decode(line().removePrefix(SETUP))) }.getOrDefault("")
        var n = 0; val end = "\nEND:VCARD\r\n".toByteArray()
        while (at < body.size) {
            // up to the end of a card, once there is enough to be worth reading
            var e = minOf(at + CHUNK, body.size)
            while (e < body.size && !(e >= end.size && end.indices.all { body[e - end.size + it] == end[it] })) e++
            val got = VCard.read(String(body, at, e - at)).contacts; n += got.size; onPeople(got); at = e
        }
        if (n != expected) throw BackupException("The backup holds $expected contacts but $n could be read")
        return setup
    }

    /** Deliberately slow, so guessing passphrases is expensive. */
    private fun key(pass: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(pass, salt, iterations, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(key, "AES")
    }

    private fun cipher(mode: Int, key: SecretKeySpec, nonce: ByteArray, aad: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, key, GCMParameterSpec(128, nonce)); updateAAD(aad) }
}
