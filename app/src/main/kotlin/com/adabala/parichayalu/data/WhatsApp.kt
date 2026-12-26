package com.adabala.parichayalu.data

import android.content.Context
import android.provider.ContactsContract.Data

/** Which numbers WhatsApp knows. It leaves a row in the phone's contacts for each saved number that uses it, and tells apps nothing more. */
class WhatsApp(private val context: Context) {
    /** Numbers in full form, such as +919848000001. */
    fun numbers(): Set<String> {
        val out = HashSet<String>()
        context.contentResolver.query(Data.CONTENT_URI, arrayOf(Data.DATA1, Data.DATA3), "${Data.MIMETYPE} IN (?, ?)", arrayOf(ROW + "com.whatsapp.profile", ROW + "com.whatsapp.w4b.profile"), null)?.use {
            while (it.moveToNext()) (digits(it.getString(0)?.substringBefore('@')) ?: digits(it.getString(1)))?.let { d -> out += "+$d" }
        }
        return out
    }
    private fun digits(s: String?) = s?.filter { it.isDigit() }?.takeIf { it.length in 8..15 }
    fun installed() = listOf("com.whatsapp", "com.whatsapp.w4b").any { p -> runCatching { context.packageManager.getPackageInfo(p, 0) }.isSuccess }
    private companion object { const val ROW = "vnd.android.cursor.item/vnd." }
}
