package com.adabala.parichayalu.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A date worth knowing about. [with] is the other half of a couple whose day it is. [years] is the age or number of years reached, when the year is known. */
data class Upcoming(val contact: Contact, val label: String, val inDays: Int, val years: Int?, val with: Contact? = null)

object Calendar {
    fun upcoming(contacts: List<Contact>, today: LocalDate, days: Int = 14): List<Upcoming> = contacts.flatMap { c ->
        c.dates.mapNotNull { d ->
            val year = d.value.take(4).toIntOrNull()?.takeIf { !d.value.startsWith("-") }
            val month = d.value.takeLast(5).take(2).toIntOrNull() ?: return@mapNotNull null
            val day = d.value.takeLast(2).toIntOrNull() ?: return@mapNotNull null
            fun on(y: Int): LocalDate? = runCatching {
                if (month == 2 && day == 29 && !java.time.Year.isLeap(y.toLong())) LocalDate.of(y, 2, 28) else LocalDate.of(y, month, day)
            }.getOrNull()
            val next = on(today.year)?.let { if (it < today) on(today.year + 1) else it } ?: return@mapNotNull null
            val away = ChronoUnit.DAYS.between(today, next).toInt()
            if (away > days) null else Upcoming(c, d.label.ifEmpty { "date" }, away, year?.let { next.year - it }?.takeIf { it > 0 })
        }
    }.sortedBy { it.inDays }.let(::couples)

    /** A couple has one anniversary, not two. */
    private fun couples(l: List<Upcoming>): List<Upcoming> {
        val told = HashSet<String>(); val wed = l.filter { it.label.equals(ANNIVERSARY, true) }; if (wed.isEmpty()) return l
        return l.mapNotNull { u -> if (u !in wed) return@mapNotNull u; if (u.contact.id in told) return@mapNotNull null
            val half = u.contact.partner(wed.filter { it.inDays == u.inDays }.map { it.contact }) ?: return@mapNotNull u; told += half.id; val o = wed.first { it.contact.id == half.id }; u.copy(with = half, years = u.years ?: o.years) }
    }

    /** Temporary contacts whose day has passed. They are hidden from other apps but never deleted without asking. */
    fun lapsed(contacts: List<Contact>, today: LocalDate) = contacts.filter { it.expiresOn.isNotEmpty() && it.expiresOn < today.toString() }
}
