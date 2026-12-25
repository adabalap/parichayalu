package com.adabala.parichayalu.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.RawContacts
import android.util.Base64
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Photo
import com.adabala.parichayalu.core.VCard
import java.io.ByteArrayOutputStream
import java.util.UUID

data class PhonePerson(val key: String, val name: String, val starred: Boolean) {
    /** The same person copied twice gets the same id, so they are recognised the second time. */
    val bookId: String get() = UUID.nameUUIDFromBytes("phone:$key".toByteArray()).toString()
}

/** Reads the phone's shared contacts. Used only after the person chooses to copy from them. Never changes them. */
class PhoneContacts(private val context: Context) {
    private val resolver get() = context.contentResolver

    fun list(): List<PhonePerson> {
        val ours = HashSet<Long>()
        val others = HashSet<Long>()
        resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_TYPE), "${RawContacts.DELETED} = 0", null, null)?.use {
            while (it.moveToNext()) (if (it.getString(1) == PhoneSync.TYPE) ours else others) += it.getLong(0)
        }
        val out = ArrayList<PhonePerson>()
        resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED), null, null, null)?.use {
            while (it.moveToNext()) {
                if (it.getLong(0) in ours && it.getLong(0) !in others) continue // a name this app shared
                out += PhonePerson(it.getString(1) ?: continue, it.getString(2) ?: continue, it.getInt(3) == 1)
            }
        }
        return out.sortedBy { it.name.lowercase() }
    }

    /** [onProgress] gets the number done. People who could not be read are returned by name. */
    fun copy(people: List<PhonePerson>, onProgress: (Int) -> Unit): Pair<List<Contact>, List<String>> {
        val failed = ArrayList<String>()
        val contacts = people.mapIndexedNotNull { i, p ->
            val c = runCatching {
                val uri = Uri.withAppendedPath(Contacts.CONTENT_VCARD_URI, Uri.encode(p.key))
                val bytes = resolver.openAssetFileDescriptor(uri, "r")!!.createInputStream().use { it.readBytes() }
                VCard.read(bytes).contacts.single()
            }.getOrNull()
            onProgress(i + 1)
            if (c == null) { failed += p.name; null } else c.copy(id = p.bookId, starred = p.starred, photo = c.photo?.let(::shrink))
        }
        return contacts to failed
    }

    /** What another app asked us to open: a contact's name and numbers, or the id of one we shared ourselves. */
    fun resolve(uri: Uri): Pair<String?, List<String>> {
        var id: String? = null
        val numbers = ArrayList<String>()
        val contact = if (uri.pathSegments.firstOrNull() == "raw_contacts") {
            resolver.query(uri, arrayOf(RawContacts.CONTACT_ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
        } else resolver.query(uri, arrayOf(Contacts._ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
        if (contact != null) {
            resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.SOURCE_ID), "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.ACCOUNT_TYPE} = ? AND ${RawContacts.DELETED} = 0",
                arrayOf(contact.toString(), PhoneSync.TYPE), null)?.use { if (it.moveToFirst()) id = it.getString(0) }
            resolver.query(Phone.CONTENT_URI, arrayOf(Phone.NUMBER), "${Phone.CONTACT_ID} = ?", arrayOf(contact.toString()), null)
                ?.use { while (it.moveToNext()) it.getString(0)?.let(numbers::add) }
        }
        return id to numbers
    }

    companion object {
        private const val SIDE = 512

        /** Keeps photos small, so a big one cannot make the book slow or a record too large to read. */
        fun shrink(photo: Photo): Photo? {
            if (photo.base64.isEmpty()) return photo
            val bytes = runCatching { Base64.decode(photo.base64, Base64.DEFAULT) }.getOrNull() ?: return null
            return shrink(bytes, keepIfSmall = photo)
        }

        fun shrink(bytes: ByteArray, keepIfSmall: Photo? = null): Photo? {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
            if (size.outWidth <= 0) return null
            if (keepIfSmall != null && bytes.size < 200_000 && maxOf(size.outWidth, size.outHeight) <= 1024) return keepIfSmall
            var sample = 1
            while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= SIDE) sample *= 2
            val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            val side = minOf(full.width, full.height)
            val square = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
            val out = ByteArrayOutputStream()
            Bitmap.createScaledBitmap(square, minOf(SIDE, side), minOf(SIDE, side), true).compress(Bitmap.CompressFormat.JPEG, 85, out)
            return Photo(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), "JPEG")
        }
    }
}
