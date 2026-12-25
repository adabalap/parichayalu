package com.adabala.parichayalu.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A date worth knowing about. [years] is the age or number of years reached, when the year is known. */
data class Upcoming(val contact: Contact, val label: String, val inDays: Int, val years: Int?)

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
    }.sortedBy { it.inDays }

    /** Temporary contacts whose day has passed. They are hidden from other apps but never deleted without asking. */
    fun lapsed(contacts: List<Contact>, today: LocalDate) = contacts.filter { it.expiresOn.isNotEmpty() && it.expiresOn < today.toString() }
}
