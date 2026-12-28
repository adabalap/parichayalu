package com.adabala.parichayalu.calls

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.PhoneLookup
import com.adabala.parichayalu.core.Way
import com.adabala.parichayalu.data.Trail

/**
 * Starts calls in other apps. WhatsApp and the others leave a row beside each person they know in the phone's own contacts,
 * and opening that row starts the call. Without one, the best anyone can do is open the chat.
 */
object Ways {
    private const val ITEM = "vnd.android.cursor.item/"
    private class Door(val app: String, val row: String)
    private val DOORS = mapOf(
        Way.WHATSAPP to listOf(Door("com.whatsapp", "vnd.com.whatsapp.voip.call"), Door("com.whatsapp.w4b", "vnd.com.whatsapp.w4b.voip.call")),
        Way.WHATSAPP_VIDEO to listOf(Door("com.whatsapp", "vnd.com.whatsapp.video.call"), Door("com.whatsapp.w4b", "vnd.com.whatsapp.w4b.video.call")),
        Way.TELEGRAM to listOf(Door("org.telegram.messenger", "vnd.org.telegram.messenger.android.call")),
        Way.SIGNAL to listOf(Door("org.thoughtcrime.securesms", "vnd.org.thoughtcrime.securesms.call")),
        Way.MEET to listOf(Door("com.google.android.apps.tachyon", "com.google.android.apps.tachyon.phone")),
    )

    fun apps(w: Way): List<String> = DOORS[w].orEmpty().map { it.app }
    fun installed(c: Context, w: Way) = w == Way.PHONE || DOORS.getValue(w).any { has(c, it.app) }
    private fun has(c: Context, app: String) = runCatching { c.packageManager.getPackageInfo(app, 0) }.isSuccess

    /** The call itself, or null when the app has no row for this [number]. Reads the phone's contacts, so not on the main thread. */
    fun direct(c: Context, w: Way, number: String): Intent? {
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val doors = DOORS[w] ?: return null
        val people = ArrayList<String>()
        c.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup.CONTACT_ID), null, null, null)?.use { while (it.moveToNext()) people += it.getLong(0).toString() }
        if (people.isEmpty()) return null
        val digits = number.filter { it.isDigit() }.takeLast(8)
        for (d in doors) {
            val rows = ArrayList<Pair<Long, String>>()
            c.contentResolver.query(Data.CONTENT_URI, arrayOf(Data._ID, Data.DATA1, Data.DATA3), "${Data.CONTACT_ID} IN (${people.joinToString(",")}) AND ${Data.MIMETYPE} = ?", arrayOf(ITEM + d.row), null)?.use {
                while (it.moveToNext()) rows += it.getLong(0) to (it.getString(1).orEmpty() + " " + it.getString(2).orEmpty()).filter { x -> x.isDigit() }
            }
            // someone with two numbers has a row for each
            val row = rows.firstOrNull { digits in it.second } ?: rows.singleOrNull() ?: continue
            return Intent(Intent.ACTION_VIEW).setDataAndType(ContentUris.withAppendedId(Data.CONTENT_URI, row.first), ITEM + d.row).setPackage(d.app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return null
    }

    /** Their chat, for when the call can't be started from here. [international] looks like +9198… */
    fun chat(c: Context, w: Way, international: String): List<Intent> {
        val link = when (w) { Way.WHATSAPP, Way.WHATSAPP_VIDEO -> "https://wa.me/" + international.drop(1); Way.TELEGRAM -> "https://t.me/$international"; Way.SIGNAL -> "https://signal.me/#p/$international"; else -> return emptyList() }
        return DOORS.getValue(w).filter { has(c, it.app) }.map { Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(it.app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }

    /**
     * WhatsApp's own links for a voice call. It asks "call this person?" and one tap starts it. There is none for video.
     * wa.me/call is the public one, but opened from outside it can stop at a web page with a "Continue" button. That page leads to
     * "calluser", so that is tried first.
     * [international] looks like +9198…
     */
    fun link(c: Context, w: Way, international: String): List<Intent> = if (w != Way.WHATSAPP || !international.startsWith("+")) emptyList()
        else DOORS.getValue(w).filter { has(c, it.app) }.flatMap { d -> international.drop(1).let { n -> listOf("whatsapp://calluser/?phone=$n", "https://api.whatsapp.com/calluser/?phone=$n", "https://wa.me/call/$n") }
            .map { Intent(Intent.ACTION_VIEW, Uri.parse(it)).setPackage(d.app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } }
            .filter { it.resolveActivity(c.packageManager) != null }

    /** One particular version of an app. It changes with every update. */
    fun version(c: Context, app: String): String = app + "@" + runCatching { c.packageManager.getPackageInfo(app, 0).lastUpdateTime }.getOrDefault(0)

    fun start(c: Context, i: Intent): Boolean = try { c.startActivity(i); true } catch (e: Exception) { Trail.fault("starting a call in ${i.`package`}", e); false }
}
