package com.adabala.parichayalu.data

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.util.AtomicFile
import com.adabala.parichayalu.core.Card
import com.adabala.parichayalu.core.CardEdit
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** One account that keeps contacts on this phone. [app] is the app it belongs to. [takesChanges]: Android lets other apps change it, and it passes the change on. */
data class PhoneAccount(val key: String, val type: String, val name: String, val title: String, val people: Int, val app: String?, val takesChanges: Boolean) {
    val whatsApp get() = type.startsWith("com.whatsapp")
    val local get() = title == Readers.HERE
}

/** The other accounts on the phone: reading their cards, linking them to ours, and bringing the ones the person chose up to date with the book. */
class PhoneAccounts(private val context: Context) {
    private val resolver get() = context.contentResolver
    private val old = AtomicFile(File(context.noBackupFilesDir, "old-names"))

    fun list(): List<PhoneAccount> {
        val count = LinkedHashMap<Pair<String, String>, Int>()
        resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), "${RawContacts.DELETED} = 0", null, null)?.use { while (it.moveToNext()) { val t = it.getString(0).orEmpty(); if (t != PhoneSync.TYPE) count.merge(t to it.getString(1).orEmpty(), 1, Int::plus) } }
        val owners = AccountManager.get(context).authenticatorTypes.associate { it.type to it.packageName }
        val upload = ContentResolver.getSyncAdapterTypes().filter { it.authority == ContactsContract.AUTHORITY && it.supportsUploading() }.map { it.accountType }.toSet(); val readers = Readers(context)
        return count.map { (k, n) -> val (type, name) = k; val title = readers.name(type, owners[type]); PhoneAccount(key(type, name), type, name, title, n, owners[type], !type.startsWith("com.whatsapp") && (type in upload || title == Readers.HERE)) }.sortedByDescending { it.people }
    }

    /** Every card on the phone but ours. */
    fun cards(): List<Card> {
        class Row(val account: String, val contact: Long) { var name = ""; val phones = ArrayList<String>(); val emails = ArrayList<String>() }
        val rows = LinkedHashMap<Long, Row>()
        resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.CONTACT_ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME, RawContacts.DISPLAY_NAME_PRIMARY), "${RawContacts.DELETED} = 0", null, null)?.use {
            while (it.moveToNext()) { val t = it.getString(2).orEmpty(); if (t != PhoneSync.TYPE) rows[it.getLong(0)] = Row(key(t, it.getString(3).orEmpty()), it.getLong(1)).apply { name = it.getString(4).orEmpty() } }
        }
        resolver.query(Data.CONTENT_URI, arrayOf(Data.RAW_CONTACT_ID, Data.MIMETYPE, Data.DATA1), "${Data.MIMETYPE} IN (?, ?)", arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE), null)?.use {
            while (it.moveToNext()) { val r = rows[it.getLong(0)] ?: continue; val v = it.getString(2) ?: continue; (if (it.getString(1) == Email.CONTENT_ITEM_TYPE) r.emails else r.phones) += v }
        }
        return rows.map { (id, r) -> Card(id, r.account, r.name, r.phones, r.emails, r.contact) }
    }

    /** Our own cards, by the person's id in the book. */
    fun ours(): Map<String, Card> {
        val out = HashMap<String, Card>()
        resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.CONTACT_ID, RawContacts.SOURCE_ID, RawContacts.DISPLAY_NAME_PRIMARY), "${RawContacts.ACCOUNT_TYPE} = ? AND ${RawContacts.DELETED} = 0", arrayOf(PhoneSync.TYPE), null)?.use {
            while (it.moveToNext()) out[it.getString(2) ?: continue] = Card(it.getLong(0), PhoneSync.TYPE, it.getString(3).orEmpty(), emptyList(), emptyList(), it.getLong(1))
        }
        return out
    }

    /** Tells Android that each pair is one person. This stays on the phone: no account is changed or told. */
    fun link(pairs: List<Pair<Long, Long>>) = pairs.chunked(40).forEach { part ->
        resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(part.map { (a, b) -> ContentProviderOperation.newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
            .withValue(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER).withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, a).withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, b).build() }))
    }

    /** Where the phone still shows another card's name, asks again for ours. Returns how many show ours, and how many don't. */
    fun insist(): Pair<Int, Int> {
        fun wrong(): List<Long> { val ours = ours(); val shown = HashMap<Long, String>()
            resolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY), null, null, null)?.use { while (it.moveToNext()) shown[it.getLong(0)] = it.getString(1).orEmpty() }
            return ours.values.groupBy { it.contact }.values.filter { l -> l.none { it.name == shown[it.contact] } }.map { it[0].raw } }
        val before = wrong()
        before.chunked(40).forEach { part -> // Android ignores a change to the same value, so it goes off and on
            for (v in 0..1) resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList(part.map { raw -> ContentProviderOperation.newUpdate(Data.CONTENT_URI.buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true").build())
                .withSelection("${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?", arrayOf(raw.toString(), StructuredName.CONTENT_ITEM_TYPE)).withValue(Data.IS_PRIMARY, 1).withValue(Data.IS_SUPER_PRIMARY, v).build() }))
        }
        val left = if (before.isEmpty()) 0 else wrong().size
        return ours().size - left to left
    }

    /**
     * Changes the names, and adds the numbers, in an account the person chose. The account's own app then passes it on.
     * What was there is kept first, sealed, so [putBack] can return it. Returns how many cards were changed.
     */
    fun send(edits: List<CardEdit>): Int {
        val kept = kept(); var done = 0
        edits.chunked(50).forEach { part ->
            part.forEach { e -> val id = e.card.raw.toString(); if (!kept.has(id)) kept.put(id, JSONObject().put("account", e.card.account).put("name", names(e.card.raw) ?: JSONObject.NULL).put("numbers", JSONArray())) }
            keep(kept) // before anything is touched
            val ops = ArrayList<ContentProviderOperation>()
            part.forEach { e -> val raw = e.card.raw.toString()
                e.name?.let { n -> ops += if (kept.getJSONObject(raw).isNull("name")) ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, e.card.raw).withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, n).build()
                    else ContentProviderOperation.newUpdate(Data.CONTENT_URI).withSelection("${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?", arrayOf(raw, StructuredName.CONTENT_ITEM_TYPE)).apply { parts.forEach { p -> withValue(p, null) } }.withValue(StructuredName.DISPLAY_NAME, n).build() } // Android splits the new name itself, but keeps an old middle name unless told not to
                e.numbers.forEach { n -> ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, e.card.raw).withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, n).withValue(Phone.TYPE, Phone.TYPE_OTHER).build(); kept.getJSONObject(raw).getJSONArray("numbers").put(n) }
            }
            keep(kept); resolver.applyBatch(ContactsContract.AUTHORITY, ops)
            part.forEach { e -> val k = kept.getJSONObject(e.card.raw.toString()); if (e.name != null) k.put("asked", e.name).put("shows", shown(e.card.raw)) }
            keep(kept); done += part.size
        }
        return done
    }

    private fun shown(raw: Long): String = resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.DISPLAY_NAME_PRIMARY), "${RawContacts._ID} = ?", arrayOf(raw.toString()), null)?.use { if (it.moveToFirst()) it.getString(0) else null }.orEmpty()
    /** Without the names that were already sent and that Android writes in its own way, or they would be sent again at every sync. */
    fun fresh(edits: List<CardEdit>): List<CardEdit> { val kept = kept(); return edits.mapNotNull { e -> val k = kept.optJSONObject(e.card.raw.toString())
        if (e.name == null || k == null || k.optString("asked") != e.name || k.optString("shows") != e.card.name) e else if (e.numbers.isEmpty()) null else e.copy(name = null) } }

    private val parts = arrayOf(StructuredName.DISPLAY_NAME, StructuredName.GIVEN_NAME, StructuredName.FAMILY_NAME, StructuredName.PREFIX, StructuredName.MIDDLE_NAME, StructuredName.SUFFIX)
    private fun names(raw: Long): JSONArray? = resolver.query(Data.CONTENT_URI, parts, "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?", arrayOf(raw.toString(), StructuredName.CONTENT_ITEM_TYPE), null)?.use { c -> if (c.moveToFirst()) JSONArray(parts.indices.map { c.getString(it).orEmpty() }) else null }

    private fun kept(): JSONObject = if (!old.baseFile.exists()) JSONObject() else JSONObject(String(Vault.unseal(old.readFully())))
    private fun keep(o: JSONObject) { if (o.length() == 0) { old.delete(); return }; val out = old.startWrite(); try { out.write(Vault.seal(o.toString().toByteArray())); old.finishWrite(out) } catch (e: Exception) { old.failWrite(out); throw e } }

    /** How many cards in each account were changed, and can be put back. */
    fun changed(): Map<String, Int> = kept().let { k -> k.keys().asSequence().map { k.getJSONObject(it).getString("account") }.groupingBy { it }.eachCount() }

    /** Returns every card we changed in [account] to the name it had, and takes off the numbers we added. */
    fun putBack(account: String): Int {
        val kept = kept(); val ids = kept.keys().asSequence().filter { kept.getJSONObject(it).getString("account") == account }.toList()
        ids.chunked(50).forEach { part -> val ops = ArrayList<ContentProviderOperation>()
            part.forEach { raw -> val k = kept.getJSONObject(raw); val n = k.optJSONArray("name"); val name = "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?"
                if (n == null) ops += ContentProviderOperation.newDelete(Data.CONTENT_URI).withSelection(name, arrayOf(raw, StructuredName.CONTENT_ITEM_TYPE)).build()
                else ops += ContentProviderOperation.newUpdate(Data.CONTENT_URI).withSelection(name, arrayOf(raw, StructuredName.CONTENT_ITEM_TYPE)).apply { parts.forEachIndexed { i, p -> withValue(p, n.getString(i).ifEmpty { null }) } }.build()
                k.getJSONArray("numbers").let { l -> (0 until l.length()).forEach { ops += ContentProviderOperation.newDelete(Data.CONTENT_URI).withSelection("$name AND ${Data.DATA1} = ?", arrayOf(raw, Phone.CONTENT_ITEM_TYPE, l.getString(it))).build() } }
            }
            resolver.applyBatch(ContactsContract.AUTHORITY, ops); part.forEach { kept.remove(it) }; keep(kept) }
        return ids.size
    }

    companion object { fun key(type: String, name: String) = "$type|$name" }
}
