package com.adabala.parichayalu.calls

import android.content.ContentValues
import android.content.Context
import android.provider.CallLog.Calls
import android.telecom.TelecomManager
import com.adabala.parichayalu.core.CallEntry
import com.adabala.parichayalu.core.CallKind

/** The phone's own call list. Android writes it; this reads it and removes entries when asked. */
class CallHistory(private val context: Context) {
    private val resolver = context.contentResolver

    fun read(limit: Int = 3000): List<CallEntry> {
        val out = ArrayList<CallEntry>()
        resolver.query(Calls.CONTENT_URI.buildUpon().appendQueryParameter(Calls.LIMIT_PARAM_KEY, "$limit").build(), arrayOf(Calls._ID, Calls.NUMBER, Calls.DATE, Calls.TYPE, Calls.DURATION), null, null, Calls.DEFAULT_SORT_ORDER)?.use {
            while (it.moveToNext()) out += CallEntry(it.getLong(0), it.getString(1).orEmpty(), it.getLong(2), when (it.getInt(3)) {
                Calls.OUTGOING_TYPE -> CallKind.OUTGOING
                Calls.MISSED_TYPE -> CallKind.MISSED
                Calls.REJECTED_TYPE, Calls.BLOCKED_TYPE -> CallKind.DECLINED
                else -> CallKind.INCOMING
            }, it.getLong(4))
        }
        return out
    }

    /** Missed calls nobody has looked at yet, newest first. */
    fun unseen(): List<CallEntry> {
        val out = ArrayList<CallEntry>()
        resolver.query(Calls.CONTENT_URI, arrayOf(Calls._ID, Calls.NUMBER, Calls.DATE), "${Calls.NEW} = 1 AND ${Calls.TYPE} = ${Calls.MISSED_TYPE}", null, Calls.DEFAULT_SORT_ORDER)?.use { while (it.moveToNext()) out += CallEntry(it.getLong(0), it.getString(1).orEmpty(), it.getLong(2), CallKind.MISSED) }
        return out
    }

    fun remove(ids: List<Long>) { ids.chunked(200).forEach { resolver.delete(Calls.CONTENT_URI, "${Calls._ID} IN (${it.joinToString(",")})", null) } }

    /** The person has looked, so the missed call notice can go. */
    fun seen() {
        resolver.update(Calls.CONTENT_URI, ContentValues().apply { put(Calls.NEW, 0); put(Calls.IS_READ, 1) }, "${Calls.NEW} = 1 AND ${Calls.TYPE} = ${Calls.MISSED_TYPE}", null)
        context.getSystemService(android.app.NotificationManager::class.java).cancel(7)
        context.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification()
    }
}
