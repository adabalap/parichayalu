package com.adabala.parichayalu.calls

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import com.adabala.parichayalu.MainActivity
import com.adabala.parichayalu.R
import com.adabala.parichayalu.core.Phones
import com.adabala.parichayalu.data.Callers
import com.adabala.parichayalu.core.Shared
import com.adabala.parichayalu.data.SharedNames
import com.adabala.parichayalu.data.Trail
import com.adabala.parichayalu.data.Vault

/** The missed call notice. Its number is what the phone shows on the app's icon. */
object Missed {
    private const val CHANNEL = "missed"

    fun show(c: Context) {
        val n = c.getSystemService(NotificationManager::class.java)
        if (c.checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return
        val list = CallHistory(c).unseen(); if (list.isEmpty()) { n.cancel(7); return }
        val phones = Phones(); val said = Callers.all(c); val titles = SharedNames.all(c); val people = runCatching { Vault.shared(c).all() }.getOrDefault(emptyList())
        fun name(number: String): String = if (number.isEmpty()) "Hidden number" else Shared.callers(people, number, phones).let { l -> if (l.size > 1) titles[phones.normalize(number)] ?: Shared.names(l, "or") else l.firstOrNull()?.label } ?: said[phones.normalize(number)]?.title(number) ?: number
        val numbers = list.map { it.number }.distinctBy { phones.normalize(it) }
        n.createNotificationChannel(NotificationChannel(CHANNEL, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT).apply { setShowBadge(true) })
        val open = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setType(CallLog.Calls.CONTENT_TYPE), PendingIntent.FLAG_IMMUTABLE)
        fun base() = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_missed).setColor(0xFFD93025.toInt()).setCategory(NotificationCompat.CATEGORY_MISSED_CALL).setNumber(list.size).setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL).setWhen(list[0].at).setShowWhen(true).setAutoCancel(true).setContentIntent(open)
        val title = if (list.size == 1) "Missed call" else "${list.size} missed calls"
        val b = base().setContentTitle(title).setContentText(numbers.joinToString(", ") { name(it) }).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(base().setContentTitle(title).build())
        val one = numbers.singleOrNull()?.takeIf { it.isNotEmpty() && said[phones.normalize(it)]?.spam != true }
        if (one != null) {
            b.addAction(0, "Call back", PendingIntent.getActivity(c, 8, Intent(Intent.ACTION_CALL, Uri.fromParts("tel", one, null)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            b.addAction(0, "Message", PendingIntent.getActivity(c, 9, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", one, null)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        n.notify(7, b.build())
    }
}

/** Android tells the phone app about missed calls, and leaves showing them to it. */
class MissedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val wait = goAsync(); val count = i.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0)
        Thread {
            try {
                if (count == 0) c.getSystemService(NotificationManager::class.java).cancel(7)
                else { var tries = 0; while (CallHistory(c).unseen().isEmpty() && tries++ < 6) Thread.sleep(500); Missed.show(c) } // the call list can be a moment behind
            } catch (e: Exception) { Trail.fault("showing a missed call", e) } finally { wait.finish() }
        }.start()
    }
}
