package com.adabala.parichayalu.core

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM (NIST SP 800-38D) a piece at a time. Android's own keeps the whole message in memory until the end, and a book with
 * a thousand photos doesn't fit. The encryption itself is still Android's AES; only the check value (GHASH) is worked out here.
 * The result is the same, byte for byte, as `AES/GCM/NoPadding`, and the tests hold it to that.
 *
 * Use one object once, for one message. [seal] and [opened] change their buffer in place. When opening, run [seen] over the whole
 * message and compare [tag] before anything from [opened] is believed.
 */
internal class Gcm(key: SecretKeySpec, nonce: ByteArray, aad: ByteArray) {
    private val stream = Cipher.getInstance("AES/CTR/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, IvParameterSpec(nonce + byteArrayOf(0, 0, 0, 1))) }
    private val mask = stream.update(ByteArray(16)) // the first block hides the check value; the message starts at the second
    // H times every byte, high and low halves, and what falls off the end when shifting by eight
    private val hi = LongArray(256); private val lo = LongArray(256); private val fall = LongArray(256)
    private var yh = 0L; private var yl = 0L
    private val part = ByteArray(16); private var held = 0
    private val aadBits = aad.size * 8L; private var length = 0L

    init {
        val h = Cipher.getInstance("AES/ECB/NoPadding").run { init(Cipher.ENCRYPT_MODE, key); doFinal(ByteArray(16)) }
        var a = long(h, 0); var b = long(h, 8); var i = 128
        while (i > 0) { hi[i] = a; lo[i] = b; val c = b and 1; b = (b ushr 1) or (a shl 63); a = (a ushr 1) xor (if (c == 1L) TOP else 0); i = i shr 1 }
        var n = 2; while (n < 256) { for (k in 1 until n) { hi[n + k] = hi[n] xor hi[k]; lo[n + k] = lo[n] xor lo[k] }; n = n shl 1 }
        for (r in 0..255) { var x = 0L; var y = r.toLong(); repeat(8) { val c = y and 1; y = (y ushr 1) or (x shl 63); x = (x ushr 1) xor (if (c == 1L) TOP else 0) }; fall[r] = x }
        feed(aad, 0, aad.size); pad()
    }

    fun seal(b: ByteArray, from: Int, n: Int) { stream.update(b, from, n, b, from); seen(b, from, n) }
    fun seen(b: ByteArray, from: Int, n: Int) { feed(b, from, n); length += n }
    fun opened(b: ByteArray, from: Int, n: Int) { stream.update(b, from, n, b, from) }

    fun tag(): ByteArray {
        pad(); mix(aadBits, length * 8)
        return ByteArray(16) { i -> ((if (i < 8) yh ushr (56 - 8 * i) else yl ushr (120 - 8 * i)).toInt() xor mask[i].toInt()).toByte() }
    }
    fun matches(tag: ByteArray) = MessageDigest.isEqual(tag(), tag) // takes as long whether right or wrong

    private fun long(b: ByteArray, at: Int): Long { var v = 0L; for (i in 0..7) v = (v shl 8) or (b[at + i].toLong() and 0xff); return v }
    private fun feed(b: ByteArray, from: Int, n: Int) {
        var i = from; val end = from + n
        if (held > 0) { while (held < 16 && i < end) part[held++] = b[i++]; if (held < 16) return; mix(long(part, 0), long(part, 8)); held = 0 }
        while (i + 16 <= end) { mix(long(b, i), long(b, i + 8)); i += 16 }
        while (i < end) part[held++] = b[i++]
    }
    private fun pad() { if (held > 0) { part.fill(0, held, 16); mix(long(part, 0), long(part, 8)); held = 0 } }
    /** Adds a block and multiplies by H. */
    private fun mix(a: Long, b: Long) {
        val h = yh xor a; val l = yl xor b
        var k = (l and 0xff).toInt(); var zh = hi[k]; var zl = lo[k]
        for (i in 14 downTo 0) {
            k = ((if (i >= 8) l ushr (120 - 8 * i) else h ushr (56 - 8 * i)) and 0xff).toInt(); val r = (zl and 0xff).toInt()
            zl = ((zl ushr 8) or (zh shl 56)) xor lo[k]; zh = (zh ushr 8) xor fall[r] xor hi[k]
        }
        yh = zh; yl = zl
    }
    private companion object { val TOP = 0xE1L shl 56 }
}
