package com.adabala.parichayalu.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.adabala.parichayalu.MainActivity
import com.adabala.parichayalu.R
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Cue
import com.adabala.parichayalu.core.Deed
import com.adabala.parichayalu.core.FollowUp
import com.adabala.parichayalu.core.archived
import com.adabala.parichayalu.core.followUps
import com.adabala.parichayalu.core.withFollowUps
import java.time.LocalDateTime
import java.time.ZoneId

/** Reminders with a time ring at that time. Those with only a day wait for the morning note. */
object Alarm {
    private const val CHANNEL = "due"
    const val RING = "com.adabala.parichayalu.RING"
    const val DONE = "com.adabala.parichayalu.DONE"
    const val LATER = "com.adabala.parichayalu.LATER"
    private fun prefs(c: Context) = c.getSharedPreferences("alarms", Context.MODE_PRIVATE)
    fun key(p: Contact, f: FollowUp) = "${p.id}|${f.on}|${f.at}|${f.what.hashCode()}"

    /** False when Android would swallow a reminder: notifications are off for the app, or for this kind. */
    fun canShow(c: Context): Boolean = c.getSystemService(NotificationManager::class.java).run { areNotificationsEnabled() && getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE }

    private data class One(val who: Contact, val what: FollowUp, val key: String, val due: Long)
    private fun all(c: Context, people: List<Contact>): List<One> {
        val later = prefs(c); val zone = ZoneId.systemDefault()
        return people.filter { !it.archived }.flatMap { p -> p.followUps.mapNotNull { f -> f.moment()?.let { t -> val k = key(p, f); One(p, f, k, maxOf(t.atZone(zone).toInstant().toEpochMilli(), later.getLong("later $k", 0))) } } }
    }

    /** Sets the next one. Anything that came due while the phone was off, in the last day, rings straight away. */
    @Synchronized fun plan(c: Context, people: List<Contact>) {
        val rung = prefs(c).getStringSet("rung", null).orEmpty(); val now = System.currentTimeMillis()
        val from = if (canShow(c)) now - 24 * 3_600_000L else now // what is due waits until it can be seen
        val next = all(c, people).filter { it.key !in rung && it.due > from }.minOfOrNull { it.due }
        val alarms = c.getSystemService(AlarmManager::class.java); val ring = PendingIntent.getBroadcast(c, 0, Intent(c, AlarmReceiver::class.java).setAction(RING), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (next == null) { alarms.cancel(ring); return }
        val at = maxOf(next, now + 500)
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring)
    }

    /** Shows everything that is due, once. Slow; never call it on the main thread. */
    @Synchronized fun ring(c: Context) {
        val people = Vault.shared(c).all(); val now = System.currentTimeMillis(); val rung = prefs(c).getStringSet("rung", null).orEmpty()
        val due = all(c, people).filter { it.key !in rung && it.due <= now + 1000 && it.due > now - 24 * 3_600_000L }
        if (due.isNotEmpty() && !canShow(c)) Trail.note("Reminders due: ${due.size}, but notifications are off")
        else if (due.isNotEmpty()) {
            val n = c.getSystemService(NotificationManager::class.java); n.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders with a time", NotificationManager.IMPORTANCE_HIGH))
            due.forEach { n.notify(it.key, 6, note(c, it)) }
            prefs(c).edit().putStringSet("rung", (rung intersect all(c, people).map { it.key }.toSet()) + due.map { it.key }).apply()
            Trail.note("Reminders rung: ${due.size}")
        }
        plan(c, people)
    }

    private fun note(c: Context, o: One): android.app.Notification {
        fun open(call: Boolean) = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).setAction(HomeScreen.OPEN).setData(Uri.parse("due:${Uri.encode(o.key)}/$call")).putExtra("id", o.who.id).putExtra("call", if (call) pass(c) else null), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun press(action: String) = PendingIntent.getBroadcast(c, 0, Intent(c, AlarmReceiver::class.java).setAction(action).setData(Uri.parse("due:" + Uri.encode(o.key))).putExtra("key", o.key), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun base() = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_call).setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(open(false))
        val plain = base().setContentTitle("A reminder is due").build()
        if (c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("lock", false)) return plain // a locked book gives nothing away
        return base().setContentTitle(o.what.what).setContentText(o.who.label).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(plain)
            .apply { if (Cue.act(o.what.what) == Deed.CALL && o.who.phones.isNotEmpty()) addAction(0, "Call", open(true)) }.addAction(0, "In 15 min", press(LATER)).addAction(0, "Done", press(DONE)).build()
    }

    fun later(c: Context, key: String) {
        prefs(c).edit().putLong("later $key", System.currentTimeMillis() + 15 * 60_000L).putStringSet("rung", prefs(c).getStringSet("rung", null).orEmpty() - key).apply()
        clear(c, key); plan(c, Vault.shared(c).all())
    }
    /** Proves that a request to call at once came from this app's own notice. Any app can send a request, but none can know this. */
    @Synchronized fun pass(c: Context): String = prefs(c).getString("pass", null) ?: java.util.UUID.randomUUID().toString().also { prefs(c).edit().putString("pass", it).apply() }
    /** The open app takes finished ones off the book, as it has them on screen. If it isn't open, they are taken off here, so the morning note doesn't mention them again. */
    fun done(c: Context, key: String) {
        prefs(c).edit().putStringSet("done", prefs(c).getStringSet("done", null).orEmpty() + key).remove("later $key").apply(); clear(c, key)
        val app = onDone; if (app != null) app() else { val list = without(Vault.shared(c).all(), setOf(key)); if (list.isNotEmpty()) com.adabala.parichayalu.core.ContactBook(Vault.shared(c)).saveAll(list, "Done"); forget(c, setOf(key)) }
    }
    /** Those of [people] who have one of [keys], without it. */
    fun without(people: List<Contact>, keys: Set<String>) = people.mapNotNull { p -> val left = p.followUps.filter { key(p, it) !in keys }; if (left.size == p.followUps.size) null else p.withFollowUps(left) }
    fun finished(c: Context): Set<String> = prefs(c).getStringSet("done", null).orEmpty()
    fun forget(c: Context, keys: Set<String>) = prefs(c).edit().putStringSet("done", finished(c) - keys).apply()
    fun clear(c: Context, key: String) = c.getSystemService(NotificationManager::class.java).cancel(key, 6)
    @Volatile var onDone: (() -> Unit)? = null
}

/** Android calls this when a reminder is due, when one of its buttons is pressed, and after a restart, which forgets alarms. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val wait = goAsync(); val app = c.applicationContext
        Thread {
            try { val key = i.getStringExtra("key").orEmpty(); when (i.action) { Alarm.RING -> Alarm.ring(app); Alarm.DONE -> Alarm.done(app, key); Alarm.LATER -> Alarm.later(app, key); else -> Alarm.plan(app, Vault.shared(app).all()) } }
            catch (e: Exception) { Trail.fault("a reminder", e) } finally { wait.finish() }
        }.start()
    }
}
