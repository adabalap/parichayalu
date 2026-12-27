package com.adabala.parichayalu.data

import android.Manifest
import android.accounts.AccountManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.provider.ContactsContract.RawContacts

/** An app with leave to read the phone's own contacts, or change them. */
data class Reader(val pkg: String, val name: String, val changes: Boolean, val internet: Boolean, val cameWithPhone: Boolean)
/** Everything one app or account keeps in the phone's own contacts. */
data class Keeper(val name: String, val people: Int, val ours: Boolean)

/** Who can reach the phone's own contacts. Android tells no app what another one has actually read, only what it may read. */
class Readers(private val context: Context) {
    private val packages get() = context.packageManager

    fun apps(): List<Reader> = packages.getInstalledPackages(PackageManager.GET_PERMISSIONS).mapNotNull { p ->
        val app = p.applicationInfo ?: return@mapNotNull null
        if (p.packageName == context.packageName) return@mapNotNull null
        val changes = p.may(Manifest.permission.WRITE_CONTACTS)
        if (!changes && !p.may(Manifest.permission.READ_CONTACTS)) null
        else Reader(p.packageName, packages.getApplicationLabel(app).toString(), changes, p.may(Manifest.permission.INTERNET), app.flags and ApplicationInfo.FLAG_SYSTEM != 0)
    }.sortedWith(compareBy({ it.cameWithPhone }, { it.name.lowercase() }))

    private fun PackageInfo.may(what: String): Boolean {
        val i = requestedPermissions?.indexOf(what) ?: -1
        return i >= 0 && (requestedPermissionsFlags?.getOrNull(i) ?: 0) and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0
    }

    /** Needs leave to read contacts. */
    fun keepers(): List<Keeper> {
        val count = HashMap<String, Int>()
        context.contentResolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_TYPE), "${RawContacts.DELETED} = 0", null, null)?.use { while (it.moveToNext()) count.merge(it.getString(0).orEmpty(), 1, Int::plus) }
        val owners = AccountManager.get(context).authenticatorTypes.associate { it.type to it.packageName }
        return count.entries.groupBy({ (type, _) -> name(type, owners[type]) }, { it.value }).map { (n, c) -> Keeper(n, c.sum(), n == OURS) }.sortedByDescending { it.people }
    }

    fun name(type: String, owner: String?): String = when {
        owner == context.packageName -> OURS
        type == "com.google" -> "Google"
        "sim" in type.lowercase() -> "SIM card"
        type.isEmpty() || type.startsWith("vnd.sec.contact") || type.endsWith(".local") || type.endsWith(".phone") -> HERE
        else -> owner?.let { o -> runCatching { packages.getApplicationLabel(packages.getApplicationInfo(o, 0)).toString() }.getOrNull() } ?: type
    }
    companion object { const val HERE = "This phone"; private const val OURS = "Shared by Parichayalu" }
}
