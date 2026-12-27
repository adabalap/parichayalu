package com.adabala.parichayalu.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.RawContacts
import android.util.Base64
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.PhoneRow
import com.adabala.parichayalu.core.PhoneRows
import com.adabala.parichayalu.core.Photo
import java.io.ByteArrayOutputStream
import java.util.UUID

data class PhonePerson(val id: Long, val key: String, val name: String, val starred: Boolean) {
    /** The same person copied twice gets the same id, so they are recognised the second time. */
    val bookId: String get() = UUID.nameUUIDFromBytes("phone:$key".toByteArray()).toString()
}

/** [missed] pairs a person's name with the reason they could not be copied. */
data class Copied(val contacts: List<Contact>, val missed: List<Pair<String, String>>)

/** Reads the phone's shared contacts. Used only after the person chooses to copy from them. Never changes them. */
class PhoneContacts(private val context: Context) {
    /** Accounts the person doesn't want people from, as [PhoneAccounts.key]. */
    var skip: Set<String> = emptySet()
    private fun skips(type: String?, name: String?) = type == PhoneSync.TYPE || skip.isNotEmpty() && PhoneAccounts.key(type.orEmpty(), name.orEmpty()) in skip
    private val resolver get() = context.contentResolver

    /** Changes whenever anyone on the phone is added, changed or removed. Much quicker than reading them all. */
    fun mark(): String = resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts.CONTACT_LAST_UPDATED_TIMESTAMP), null, null, null)?.use { var max = 0L; while (it.moveToNext()) max = maxOf(max, it.getLong(0)); "${it.count} $max" }.orEmpty()

    fun list(): List<PhonePerson> {
        val ours = HashSet<Long>() // ours, or from an account that isn't wanted
        val others = HashSet<Long>()
        resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), "${RawContacts.DELETED} = 0", null, null)?.use {
            while (it.moveToNext()) (if (skips(it.getString(1), it.getString(2))) ours else others) += it.getLong(0)
        }
        val out = ArrayList<PhonePerson>()
        var noKey = 0
        resolver.query(Contacts.CONTENT_URI, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED), null, null, null)?.use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                if (id in ours && id !in others) continue // a name this app shared
                val key = it.getString(1)
                if (key == null) noKey++
                out += PhonePerson(id, key ?: "id:$id", it.getString(2).orEmpty(), it.getInt(3) == 1)
            }
        }
        if (noKey > 0) Trail.note("Phone list: $noKey entries without a lookup key")
        return out.sortedWith(compareBy({ it.name.isEmpty() }, { it.name.lowercase() }))
    }

    private fun groupNames(): Map<String, String> = runCatching {
        val out = HashMap<String, String>()
        resolver.query(Groups.CONTENT_URI, arrayOf(Groups._ID, Groups.TITLE, Groups.SYSTEM_ID, Groups.AUTO_ADD), "${Groups.DELETED} = 0", null, null)?.use {
            while (it.moveToNext()) if (it.isNull(2) && it.getInt(3) == 0) it.getString(1)?.let { t -> out[it.getLong(0).toString()] = t }
        }
        out
    }.onFailure { Trail.fault("reading group names", it) }.getOrDefault(emptyMap())

    private val columns = arrayOf(Data.CONTACT_ID, Data.MIMETYPE, Data.IS_SUPER_PRIMARY, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME) + (1..10).map { "data$it" }

    /** Every detail row for [ids]. If a batch fails, each person is read alone, so one bad entry stays one bad entry. */
    private fun rows(ids: List<Long>, faults: MutableMap<Long, Throwable>): Map<Long, List<PhoneRow>> {
        val out = HashMap<Long, MutableList<PhoneRow>>()
        fun read(batch: List<Long>) = resolver.query(Data.CONTENT_URI, columns, "${Data.CONTACT_ID} IN (${batch.joinToString(",")})", null, Data._ID)!!.use {
            while (it.moveToNext()) {
                if (skips(it.getString(3), it.getString(4))) continue
                // a cell can hold something that is not text; that costs the cell, not the person
                out.getOrPut(it.getLong(0)) { ArrayList() } += PhoneRow(it.getString(1) ?: continue, (5..14).map { n -> runCatching { it.getString(n) }.getOrNull() }, it.getInt(2) != 0)
            }
        }
        try { read(ids) } catch (e: Exception) {
            Trail.fault("reading a batch of ${ids.size}", e)
            out.clear()
            ids.forEach { id -> try { read(listOf(id)) } catch (one: Exception) { faults[id] = one } }
        }
        return out
    }

    fun copy(people: List<PhonePerson>, onProgress: (Int) -> Unit): Copied {
        val contacts = ArrayList<Contact>()
        val missed = ArrayList<Pair<String, String>>()
        val odd = HashMap<String, Int>()
        val reasons = HashMap<String, Int>()
        val groups = groupNames()
        var photoFaults = 0
        people.chunked(50).forEach { batch ->
            val faults = HashMap<Long, Throwable>()
            val rows = rows(batch.map { it.id }, faults)
            batch.forEach { p ->
                fun miss(why: String, log: String) { missed += p.name.ifEmpty { "No name" } to why; reasons.merge(log, 1, Int::plus) }
                try {
                    val fault = faults[p.id]
                    val c = PhoneRows.toContact(p.name, rows[p.id].orEmpty(), groups, skipped = { t -> odd.merge(t, 1, Int::plus) })
                    when {
                        fault != null && !c.hasContent -> miss("The phone could not read this entry", Trail.fault(fault))
                        !c.hasContent -> miss("There is no name, number or email in this entry", "empty")
                        else -> {
                            val photo = try { photo(p.id) } catch (e: Throwable) { photoFaults++; null }
                            contacts += c.copy(id = p.bookId, starred = p.starred, photo = photo)
                        }
                    }
                } catch (e: Exception) { miss("This entry could not be understood", Trail.fault(e)) }
                onProgress(contacts.size + missed.size)
            }
        }
        Trail.note("Copy: asked ${people.size}, read ${contacts.size}, missed ${missed.size} $reasons, photos failed $photoFaults, unused row types $odd")
        return Copied(contacts, missed)
    }

    private fun photo(id: Long): Photo? = Contacts.openContactPhotoInputStream(resolver, ContentUris.withAppendedId(Contacts.CONTENT_URI, id), true)?.use { it.readBytes() }?.let { shrink(it, side = 256) }

    fun numbers(ids: List<Long>): Map<Long, List<String>> {
        val out = HashMap<Long, MutableList<String>>()
        ids.chunked(200).forEach { batch ->
            resolver.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER), "${Phone.CONTACT_ID} IN (${batch.joinToString(",")})", null, null)?.use { while (it.moveToNext()) it.getString(1)?.let { n -> out.getOrPut(it.getLong(0)) { ArrayList() } += n } }
        }
        return out
    }

    /** Names, numbers and emails only, from every account but our own. */
    fun outline(people: List<PhonePerson>): List<com.adabala.parichayalu.core.Elsewhere.Other> {
        val phones = HashMap<Long, MutableList<String>>(); val mails = HashMap<Long, MutableList<String>>(); val email = android.provider.ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
        resolver.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.MIMETYPE, RawContacts.ACCOUNT_TYPE, Data.DATA1, RawContacts.ACCOUNT_NAME), "${Data.MIMETYPE} IN (?, ?)", arrayOf(Phone.CONTENT_ITEM_TYPE, email), null)?.use {
            while (it.moveToNext()) { if (skips(it.getString(2), it.getString(4))) continue; val v = it.getString(3) ?: continue; (if (it.getString(1) == email) mails else phones).getOrPut(it.getLong(0)) { ArrayList() } += v }
        }
        return people.map { com.adabala.parichayalu.core.Elsewhere.Other(it.name, phones[it.id].orEmpty(), mails[it.id].orEmpty()) }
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

        fun shrink(bytes: ByteArray, keepIfSmall: Photo? = null, side: Int = SIDE): Photo? {
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
            if (size.outWidth <= 0) return null
            if (keepIfSmall != null && bytes.size < 200_000 && maxOf(size.outWidth, size.outHeight) <= 1024) return keepIfSmall
            var sample = 1
            while (minOf(size.outWidth, size.outHeight) / (sample * 2) >= side) sample *= 2
            val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
            val edge = minOf(full.width, full.height)
            val square = Bitmap.createBitmap(full, (full.width - edge) / 2, (full.height - edge) / 2, edge, edge)
            val out = ByteArrayOutputStream()
            Bitmap.createScaledBitmap(square, minOf(side, edge), minOf(side, edge), true).compress(Bitmap.CompressFormat.JPEG, 85, out)
            return Photo(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), "JPEG")
        }
    }
}
