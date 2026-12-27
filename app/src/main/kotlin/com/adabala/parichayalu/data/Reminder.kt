package com.adabala.parichayalu.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.adabala.parichayalu.MainActivity
import com.adabala.parichayalu.R
import com.adabala.parichayalu.core.archived
import com.adabala.parichayalu.core.Calendar
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.followUps
import com.adabala.parichayalu.ui.describe
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** One quiet note in the morning, only on days that have something: a birthday, or what the person asked to be reminded of. */
object Reminder {
    private const val JOB = 2
    private const val CHANNEL = "mornings"
    private const val HOUR = 9
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** What to say on [day]: a line each, with whose it is. */
    fun lines(people: List<Contact>, day: LocalDate): List<Pair<Contact, String>> =
        people.flatMap { p -> p.followUps.filter { it.on == day.toString() }.map { p to "${p.name.given.ifEmpty { p.label }}: ${it.what}" + if (it.at.isEmpty()) "" else ", ${com.adabala.parichayalu.ui.timeText(it.at)}" } } + Calendar.upcoming(people, day, 0).map { it.contact to describe(it) }

    /** Sets the next morning that has something to say, if there is one in the next two months. */
    fun plan(c: Context, people: List<Contact>) {
        runCatching { Alarm.plan(c, people) }.onFailure { Trail.fault("setting a reminder", it) }
        val jobs = c.getSystemService(JobScheduler::class.java)
        val now = LocalDateTime.now(); val said = prefs(c).getString("said", null)
        val next = if (!prefs(c).getBoolean("mornings", true)) null else {
            val days = people.flatMap { p -> p.followUps.mapNotNull { runCatching { LocalDate.parse(it.on) }.getOrNull() } } + Calendar.upcoming(people, now.toLocalDate(), 60).map { now.toLocalDate().plusDays(it.inDays.toLong()) } +
                Calendar.upcoming(people, now.toLocalDate().plusDays(1), 60).map { now.toLocalDate().plusDays(1L + it.inDays) }
            days.filter { it.atTime(HOUR, 0) > now && it.toString() != said }.minOrNull()
        }
        if (next == null) { jobs.cancel(JOB); return }
        val wait = ChronoUnit.MILLIS.between(now, next.atTime(HOUR, 0)).coerceAtLeast(1000)
        jobs.schedule(JobInfo.Builder(JOB, ComponentName(c, ReminderJob::class.java)).setMinimumLatency(wait).setOverrideDeadline(wait + 45 * 60_000L).setPersisted(true).build())
    }

    /** Shows today's note once, then sets the next. Slow; never call it on the main thread. */
    fun ring(c: Context) = try {
        val people = Vault.shared(c).all().filter { !it.archived }; val today = LocalDate.now(); val list = lines(people, today)
        if (!c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) { if (list.isNotEmpty()) Trail.note("Morning note: notifications are off") }
        else if (list.isNotEmpty() && prefs(c).getString("said", null) != today.toString()) {
            val n = c.getSystemService(NotificationManager::class.java)
            n.createNotificationChannel(NotificationChannel(CHANNEL, "Morning reminders", NotificationManager.IMPORTANCE_DEFAULT))
            val open = Intent(c, MainActivity::class.java).apply { if (list.size == 1) setAction(HomeScreen.OPEN).putExtra("id", list[0].first.id) else setAction(Intent.ACTION_MAIN) }
            fun note() = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_call).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c, 2, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val plain = note().setContentTitle(if (list.size == 1) "Something to remember today" else "${list.size} things to remember today").build()
            val hide = prefs(c).getBoolean("lock", false) // a locked book gives nothing away
            n.notify(20, if (hide) plain else note().setContentTitle(if (list.size == 1) list[0].second else "${list.size} things to remember today").setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(plain)
                .apply { if (list.size > 1) { setContentText(list.joinToString(", ") { it.second }); setStyle(NotificationCompat.BigTextStyle().bigText(list.joinToString("\n") { it.second })) } }.build())
            prefs(c).edit().putString("said", today.toString()).apply()
            Trail.note("Morning note: ${list.size}")
        }
        plan(c, people)
    } catch (e: Exception) { Trail.fault("the morning note", e) }
}

class ReminderJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean { Thread { Reminder.ring(applicationContext); jobFinished(p, false) }.start(); return true }
    override fun onStopJob(p: JobParameters) = true
}
