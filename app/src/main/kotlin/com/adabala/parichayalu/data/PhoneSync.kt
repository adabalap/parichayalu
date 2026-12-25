package com.adabala.parichayalu.data

import android.accounts.AbstractAccountAuthenticator
import android.accounts.Account
import android.accounts.AccountAuthenticatorResponse
import android.accounts.AccountManager
import android.app.Service
import android.content.ContentProviderOperation
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Published
import com.adabala.parichayalu.core.Publisher
import java.time.LocalDate

/**
 * Copies the chosen names and numbers into Android's shared contacts, where the dialer, WhatsApp and the car can read them.
 * They sit in this app's own account, which has no server, and only records in that account are ever touched.
 */
class PhoneSync(private val context: Context) {
    private val resolver get() = context.contentResolver
    private val account = Account(NAME, TYPE)

    private fun Uri.asOwner(): Uri = buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER, "true")
        .appendQueryParameter(RawContacts.ACCOUNT_NAME, NAME).appendQueryParameter(RawContacts.ACCOUNT_TYPE, TYPE).build()

    private fun current(): Map<String, Pair<Long, String>> {
        val out = HashMap<String, Pair<Long, String>>()
        resolver.query(RawContacts.CONTENT_URI.asOwner(), arrayOf(RawContacts._ID, RawContacts.SOURCE_ID, RawContacts.SYNC1),
            "${RawContacts.ACCOUNT_TYPE} = ? AND ${RawContacts.DELETED} = 0", arrayOf(TYPE), null)?.use {
            while (it.moveToNext()) out[it.getString(1) ?: continue] = it.getLong(0) to (it.getString(2) ?: "")
        }
        return out
    }

    /** Makes the phone match the book. Returns how many people other apps can now see. */
    fun publish(contacts: List<Contact>, ringtone: (Contact) -> String = { "" }): Int {
        AccountManager.get(context).addAccountExplicitly(account, null, null) // does nothing if it is already there
        resolver.insert(ContactsContract.Settings.CONTENT_URI.asOwner(), ContentValues().apply {
            put(ContactsContract.Settings.ACCOUNT_NAME, NAME); put(ContactsContract.Settings.ACCOUNT_TYPE, TYPE)
            put(ContactsContract.Settings.UNGROUPED_VISIBLE, 1)
        })
        val now = current()
        val plan = Publisher.plan(contacts, now.mapValues { it.value.second }, LocalDate.now().toString(), ringtone = ringtone)
        val ops = ArrayList<ContentProviderOperation>()
        fun flush() { if (ops.isNotEmpty()) { resolver.applyBatch(ContactsContract.AUTHORITY, ops); ops.clear() } }

        plan.delete.forEach { id ->
            ops += ContentProviderOperation.newDelete(RawContacts.CONTENT_URI.asOwner()).withSelection("${RawContacts._ID} = ?", arrayOf(now.getValue(id).first.toString())).build()
            if (ops.size > 300) flush()
        }
        plan.update.forEach { p ->
            val raw = now.getValue(p.id).first
            ops += ContentProviderOperation.newDelete(Data.CONTENT_URI.asOwner()).withSelection("${Data.RAW_CONTACT_ID} = ?", arrayOf(raw.toString())).build()
            ops += ContentProviderOperation.newUpdate(RawContacts.CONTENT_URI.asOwner()).withSelection("${RawContacts._ID} = ?", arrayOf(raw.toString()))
                .withValue(RawContacts.SYNC1, p.fingerprint).withValue(RawContacts.CUSTOM_RINGTONE, p.ringtone.ifEmpty { null }).build()
            rows(p).forEach { ops += it.withValue(Data.RAW_CONTACT_ID, raw).build() }
            if (ops.size > 300) flush()
        }
        plan.insert.forEach { p ->
            val at = ops.size
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI.asOwner()).withValue(RawContacts.ACCOUNT_NAME, NAME).withValue(RawContacts.ACCOUNT_TYPE, TYPE)
                .withValue(RawContacts.SOURCE_ID, p.id).withValue(RawContacts.SYNC1, p.fingerprint).withValue(RawContacts.CUSTOM_RINGTONE, p.ringtone.ifEmpty { null }).build()
            rows(p).forEach { ops += it.withValueBackReference(Data.RAW_CONTACT_ID, at).build() }
            if (ops.size > 300) flush()
        }
        flush()
        return now.size + plan.insert.size - plan.delete.size
    }

    /** Where another app can read one shared detail, or the whole person when [value] is null. Null if it isn't shared. */
    fun address(id: String, value: String?): Uri? {
        val raw = current()[id]?.first ?: return null
        if (value != null) return resolver.query(Data.CONTENT_URI, arrayOf(Data._ID), "${Data.RAW_CONTACT_ID} = ? AND ${Data.DATA1} = ?", arrayOf(raw.toString(), value), null)
            ?.use { if (it.moveToFirst()) android.content.ContentUris.withAppendedId(Data.CONTENT_URI, it.getLong(0)) else null }
        return resolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID), "${RawContacts._ID} = ?", arrayOf(raw.toString()), null)
            ?.use { if (it.moveToFirst()) ContactsContract.Contacts.getLookupUri(resolver, android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, it.getLong(0))) else null }
    }

    /** Takes back everything this app shared. Contacts from Google, Samsung and others are left alone. */
    fun withdraw() {
        resolver.delete(RawContacts.CONTENT_URI.asOwner(), "${RawContacts.ACCOUNT_TYPE} = ?", arrayOf(TYPE))
        AccountManager.get(context).removeAccountExplicitly(account)
    }

    private fun rows(p: Published): List<ContentProviderOperation.Builder> {
        fun row(type: String) = ContentProviderOperation.newInsert(Data.CONTENT_URI.asOwner()).withValue(Data.MIMETYPE, type)
        val out = ArrayList<ContentProviderOperation.Builder>()
        out += row(StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, p.name)
        p.phones.forEach {
            val type = when (it.label) {
                "mobile" -> Phone.TYPE_MOBILE; "home" -> Phone.TYPE_HOME; "work" -> Phone.TYPE_WORK; "main" -> Phone.TYPE_MAIN
                "work mobile" -> Phone.TYPE_WORK_MOBILE; "work fax" -> Phone.TYPE_FAX_WORK; "home fax" -> Phone.TYPE_FAX_HOME
                "", "other" -> Phone.TYPE_OTHER; else -> Phone.TYPE_CUSTOM
            }
            out += row(Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, it.value).withValue(Phone.TYPE, type)
                .withValue(Phone.LABEL, if (type == Phone.TYPE_CUSTOM) it.label else null)
        }
        p.emails.forEach { out += row(Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, it.value).withValue(Email.TYPE, Email.TYPE_OTHER) }
        if (p.company.isNotEmpty() || p.jobTitle.isNotEmpty()) out += row(Organization.CONTENT_ITEM_TYPE).withValue(Organization.COMPANY, p.company).withValue(Organization.TITLE, p.jobTitle)
        p.addresses.forEach {
            out += row(StructuredPostal.CONTENT_ITEM_TYPE).withValue(StructuredPostal.STREET, listOf(it.extended, it.street).filter(String::isNotEmpty).joinToString("\n"))
                .withValue(StructuredPostal.CITY, it.city).withValue(StructuredPostal.REGION, it.region).withValue(StructuredPostal.POSTCODE, it.postcode)
                .withValue(StructuredPostal.COUNTRY, it.country).withValue(StructuredPostal.TYPE, StructuredPostal.TYPE_OTHER)
        }
        return out
    }

    companion object {
        const val TYPE = "com.adabala.parichayalu"
        const val NAME = "Parichayalu"
    }
}

/** Android requires this for an app to hold its own contacts. There is no sign-in, so every request is declined. */
class AccountService : Service() {
    private val authenticator by lazy {
        object : AbstractAccountAuthenticator(this) {
            override fun editProperties(r: AccountAuthenticatorResponse?, t: String?): Bundle? = null
            override fun addAccount(r: AccountAuthenticatorResponse?, t: String?, a: String?, f: Array<out String>?, o: Bundle?): Bundle =
                Bundle().apply { putInt(AccountManager.KEY_ERROR_CODE, AccountManager.ERROR_CODE_UNSUPPORTED_OPERATION); putString(AccountManager.KEY_ERROR_MESSAGE, "Turn on sharing inside Parichayalu") }
            override fun confirmCredentials(r: AccountAuthenticatorResponse?, a: Account?, o: Bundle?): Bundle? = null
            override fun getAuthToken(r: AccountAuthenticatorResponse?, a: Account?, t: String?, o: Bundle?): Bundle? = null
            override fun getAuthTokenLabel(t: String?): String? = null
            override fun updateCredentials(r: AccountAuthenticatorResponse?, a: Account?, t: String?, o: Bundle?): Bundle? = null
            override fun hasFeatures(r: AccountAuthenticatorResponse?, a: Account?, f: Array<out String>?): Bundle = Bundle().apply { putBoolean(AccountManager.KEY_BOOLEAN_RESULT, false) }
        }
    }
    override fun onBind(intent: Intent?): IBinder? = authenticator.iBinder
}
