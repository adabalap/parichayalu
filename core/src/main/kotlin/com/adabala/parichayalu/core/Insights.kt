package com.adabala.parichayalu.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Something worth doing, and why. [key] stays the same while the reason does, so putting one aside lasts. */
sealed interface Insight {
    val key: String
    /** [late] days ago, or a negative number of days from now. */
    data class Due(val contact: Contact, val what: FollowUp, val late: Int) : Insight { override val key get() = "due ${contact.id} ${what.on} ${what.what}" }
    data class Missed(val contact: Contact?, val number: String, val at: Long, val times: Int) : Insight { override val key get() = "missed $number $at" }
    data class Unsaved(val number: String, val times: Int) : Insight { override val key get() = "unsaved $number" }
    data class Quiet(val contact: Contact, val usually: Int, val days: Int) : Insight { override val key get() = "quiet ${contact.id} ${days - days % 7}" }
}

/** Reads the call list for things a person would want to be told. It counts; it doesn't guess. */
object Insights {
    /** [spam] are numbers the network warned about; nobody is asked to call those back. */
    fun find(people: List<Contact>, home: Set<String>, calls: List<CallEntry>, now: Long, zone: ZoneId, phones: Phones = Phones(), limit: Int = 5, ahead: Int = 0, spam: Set<String> = emptySet(), archived: List<Contact> = emptyList()): List<Insight> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
        fun ago(at: Long) = ChronoUnit.DAYS.between(day(at), today).toInt()
        // someone archived is still named when they ring, but nothing else is suggested about them
        val who = (people + archived).asReversed().flatMap { p -> p.phones.map { phones.normalize(it.value) to p } }.toMap()
        val byNumber = calls.filter { it.number.isNotEmpty() && phones.normalize(it.number) !in spam }.groupBy { phones.normalize(it.number) }.mapValues { (_, l) -> l.sortedByDescending { it.at } }
        val byPerson = byNumber.entries.mapNotNull { (n, l) -> who[n]?.let { it to l } }.groupBy({ it.first.id }, { it.second }).mapValues { (_, l) -> l.flatten().sortedByDescending { it.at } }

        val due = people.flatMap { p -> p.followUps.mapNotNull { f -> runCatching { LocalDate.parse(f.on) }.getOrNull()?.takeIf { it <= today.plusDays(ahead.toLong()) }?.let { Insight.Due(p, f, ChronoUnit.DAYS.between(it, today).toInt()) } } }.sortedWith(compareBy({ it.what.on }, { it.what.at.ifEmpty { "~" } }))
        // missed, and nobody has called the other since, on any of that person's numbers
        val missed = byNumber.mapNotNull { (n, l) ->
            val p = who[n]; val all = p?.let { byPerson[it.id] } ?: l; val last = all.first()
            if (last.kind != CallKind.MISSED || ago(last.at) > 2 || last.number != l.first().number) null else if (p == null && all.count { it.kind == CallKind.MISSED && ago(it.at) <= 2 } < 2) null // one missed call from a stranger is usually a wrong or sales call
            else Insight.Missed(p, last.number, last.at, all.takeWhile { it.kind == CallKind.MISSED }.size)
        }.sortedWith(compareBy({ it.contact == null }, { it.contact?.id !in home }, { -it.at }))
        val unsaved = byNumber.filter { (n, l) -> n !in who && n.length >= 10 && l.any { it.kind == CallKind.OUTGOING } }.mapNotNull { (_, l) -> val talks = l.filter { it.seconds >= 20 && ago(it.at) <= 30 }; if (talks.size >= 3) Insight.Unsaved(l.first().number, talks.size) else null }.sortedByDescending { it.times }
        val quiet = people.filter { it.id in home }.mapNotNull { p ->
            val days = byPerson[p.id].orEmpty().filter { it.seconds > 0 }.map { day(it.at) }.distinct() // days you spoke, newest first
            if (days.size < 5) return@mapNotNull null
            val gaps = days.zipWithNext { a, b -> ChronoUnit.DAYS.between(b, a).toInt() }.sorted(); val usually = gaps[gaps.size / 2]; val since = ChronoUnit.DAYS.between(days.first(), today).toInt()
            if (usually > 45 || since < usually * 2 || since < usually + 4) null else Insight.Quiet(p, usually, since)
        }.sortedByDescending { it.days.toDouble() / it.usually }
        return (due.filter { it.late >= 0 } + missed.take(3) + due.filter { it.late < 0 } + quiet.take(2) + unsaved.take(1)).take(limit) // today before tomorrow
    }
}
