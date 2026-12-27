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

    fun keyFor(passphrase: CharArray): Key {
        if (passphrase.size < MIN_PASSPHRASE) throw BackupException("Use a passphrase of at least $MIN_PASSPHRASE characters")
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        return Key(salt, key(passphrase, salt, ITERATIONS).encoded)
    }

    /** What was in a backup. [setup] is empty in one made before 0.21. */
    class Opened(val contacts: List<Contact>, val setup: String)

    fun create(contacts: List<Contact>, passphrase: CharArray, setup: String = ""): ByteArray = create(contacts, keyFor(passphrase), setup)

    fun create(contacts: List<Contact>, with: Key, setup: String = ""): ByteArray {
        val tidy = contacts.map { it.tidy() }
        val salt = with.salt
        val nonce = ByteArray(12).also(SecureRandom()::nextBytes)
        val header = ByteBuffer.allocate(HEADER).put(MAGIC).putInt(ITERATIONS).put(salt).put(nonce).put(0).array()
        val body = ("COUNT:${contacts.size}\r\n" + (if (setup.isEmpty()) "" else SETUP + java.util.Base64.getEncoder().encodeToString(setup.toByteArray()) + "\r\n") + VCard.write(tidy, complete = true)).toByteArray()
        val key = SecretKeySpec(with.key, "AES")
        val cipher = cipher(Cipher.ENCRYPT_MODE, key, nonce, header)
        val file = ByteArrayOutputStream().apply { write(header); write(cipher.doFinal(body)) }.toByteArray()
        // A backup nobody has opened is a guess, so open it before saying it worked.
        val check = read(file, key, nonce, header)
        if (check.contacts != tidy || check.setup != setup) throw BackupException("The backup did not match your contacts, so it was not saved")
        return file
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
        return read(file, key(passphrase, salt, iterations), nonce, header)
    }

    private fun read(file: ByteArray, key: SecretKeySpec, nonce: ByteArray, header: ByteArray): Opened {
        val body = try {
            String(cipher(Cipher.DECRYPT_MODE, key, nonce, header).doFinal(file, HEADER, file.size - HEADER))
        } catch (_: AEADBadTagException) {
            throw BackupException("Wrong passphrase, or the backup is damaged")
        }
        val expected = body.substringBefore("\r\n").removePrefix("COUNT:").toIntOrNull()
        var rest = body.substringAfter("\r\n"); var setup = ""
        if (rest.startsWith(SETUP)) { setup = runCatching { String(java.util.Base64.getDecoder().decode(rest.substringBefore("\r\n").removePrefix(SETUP))) }.getOrDefault(""); rest = rest.substringAfter("\r\n", "") }
        val result = VCard.read(rest)
        if (result.contacts.size != expected) throw BackupException("The backup holds $expected contacts but ${result.contacts.size} could be read")
        return Opened(result.contacts, setup)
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
