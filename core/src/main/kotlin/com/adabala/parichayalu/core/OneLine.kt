package com.adabala.parichayalu.core

import java.time.DayOfWeek
import java.time.LocalDate

/** Understands "Ravi plumber KPHB 98480 00077". It learns companies, trades, areas and groups from the book itself. */
class OneLine(book: List<Contact>) {
    data class Draft(val given: String = "", val family: String = "", val phones: List<String> = emptyList(), val email: String = "", val work: String = "", val company: String = "", val area: String = "", val groups: List<String> = emptyList(), val note: String = "")

    private class Words(list: List<String>) {
        private val byFold = list.filter { it.isNotBlank() }.groupBy { Telugu.fold(it.trim()) }.mapValues { (_, v) -> v.groupingBy { it.trim() }.eachCount().maxBy { it.value }.key }
        operator fun get(s: String) = byFold[Telugu.fold(s)]
    }
    private val works = Words(TRADES + book.map { it.jobTitle }); private val companies = Words(book.flatMap { listOf(it.company) + it.pastCompanies })
    private val areas = Words(book.flatMap { c -> c.addresses.flatMap { listOf(it.extended, it.city) } }); private val families = Words(book.map { it.name.family }); private val groups = Words(book.flatMap { it.groups })
    private val helpers = book.flatMap { it.groups }.firstOrNull { By.WORK in Splits.usual(it) }

    fun read(line: String): Draft {
        var text = " $line "; val phones = ArrayList<String>(); var email = ""
        MAIL.find(text)?.let { email = it.value; text = text.replace(it.value, " , ") }
        // a number is 7 or more digits, with the spaces and dashes people put in them
        PHONE.findAll(text).filter { m -> m.value.count { it.isDigit() } in 7..15 }.toList().forEach { phones += it.value.trim(); text = text.replace(it.value, " , ") }
        val parts = text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
        var work = ""; var company = ""; var area = ""; var name = ""; val inGroups = LinkedHashSet<String>(); val notes = ArrayList<String>()

        parts.forEachIndexed { at, part ->
            val words = part.split(Regex("\\s+")).toMutableList(); val used = arrayOfNulls<Char>(words.size) // w work, c company, a area, g group, p a joining word
            /** Longest known phrase first, so "AC repair" beats "repair". */
            fun take(list: Words, mark: Char, from: Int = 0): String? {
                for (n in minOf(3, words.size) downTo 1) for (i in from..words.size - n) if ((i until i + n).all { used[it] == null }) list[words.subList(i, i + n).joinToString(" ")]?.let { hit -> (i until i + n).forEach { used[it] = mark }; return hit }
                return null
            }
            val first = if (at == 0) 1 else 0 // the line starts with a name, even if the name is also a place
            if (work.isEmpty()) take(works, 'w', first)?.let { work = it }
            if (company.isEmpty()) take(companies, 'c', first)?.let { company = it }
            if (area.isEmpty()) take(areas, 'a', first)?.let { area = it }
            while (true) inGroups += take(groups, 'g', first) ?: break
            // "from Schneider", "at Amex", "in Miyapur": the word says what follows, even when it's new
            for (i in words.indices) if (i >= first && used[i] == null && words[i].lowercase() in setOf("from", "at", "in", "near")) {
                val end = (i + 1 until words.size).firstOrNull { used[it] != null } ?: words.size; val rest = (i + 1 until minOf(end, i + 4)).toList()
                if (rest.isEmpty()) { used[i] = 'p'; continue }
                val said = rest.joinToString(" ") { words[it] }; val place = words[i].lowercase() in setOf("in", "near") || work.isNotEmpty() && Telugu.fold(work) in TRADE_KEYS
                if (place && area.isEmpty()) { area = said; (listOf(i) + rest).forEach { used[it] = 'a' } } else if (!place && company.isEmpty()) { company = said; (listOf(i) + rest).forEach { used[it] = 'c' } }
            }
            val free = words.indices.filter { used[it] == null }
            if (at == 0 || name.isEmpty()) {
                val stop = words.indices.firstOrNull { used[it] != null } ?: words.size
                name = free.filter { it < stop }.joinToString(" ") { words[it] }.ifEmpty { free.joinToString(" ") { words[it] } }
                val after = free.filter { it >= stop && stop < words.size && it > 0 }.joinToString(" ") { words[it] }.takeIf { it != name }.orEmpty()
                // what follows a trade is nearly always the place: "plumber KPHB"
                if (after.isNotEmpty()) if (area.isEmpty() && work.isNotEmpty() && after.split(' ').size <= 3) area = after else notes += after
            } else if (free.size == words.size) notes += part else if (free.isNotEmpty()) notes += free.joinToString(" ") { words[it] }
        }
        val n = name.split(' ').filter { it.isNotEmpty() }
        // a last word is a family name when the book already knows it as one, or when there are just two words
        val family = if (n.size >= 2 && (families[n.last()] != null || n.size == 2)) families[n.last()] ?: n.last() else ""
        if (helpers != null && work.isNotEmpty() && Telugu.fold(work) in TRADE_KEYS) inGroups += helpers
        return Draft((if (family.isEmpty()) n else n.dropLast(1)).joinToString(" "), family, phones, email, work, company, area, inGroups.toList(), notes.joinToString(". "))
    }

    companion object {
        private val MAIL = Regex("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+")
        private val PHONE = Regex("(?<![\\w])[+]?\\(?\\d[\\d ()-]{5,18}\\d(?!\\w)")
        val TRADES = listOf("Plumber", "Electrician", "Carpenter", "Painter", "Mechanic", "Driver", "Cook", "Maid", "Gardener", "Tailor", "Tutor", "Teacher", "Doctor", "Dentist", "Lawyer", "Accountant", "Broker", "Mason", "Welder", "Barber", "Milkman", "Watchman", "Priest", "Photographer", "Physiotherapist", "Nurse", "Vet",
            "AC repair", "Fridge repair", "TV repair", "Phone repair", "Laundry", "Ironing", "Water supply", "Gas supply", "Pest control", "Courier", "Security", "Interior designer", "Builder", "Contractor")
        private val TRADE_KEYS = TRADES.map(Telugu::fold).toSet()
    }
}

/** Finds a day in ordinary words: "call back Tuesday", "in 3 days", "5 Jan". */
object When {
    private val DAYS = DayOfWeek.entries.associateBy { it.name.take(3).lowercase() }
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val NEXT = Regex("\\b(?:next|coming|this|on)?\\s*(mon|tue|wed|thu|fri|sat|sun)(?:day|sday|nesday|rsday|urday)?\\b", RegexOption.IGNORE_CASE)
    private val COUNT = Regex("\\b(?:in|after)\\s+(\\d{1,3}|a|one|two|three|four|five|six)\\s+(day|week|month)s?\\b", RegexOption.IGNORE_CASE)
    private val DATE = Regex("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\b", RegexOption.IGNORE_CASE)
    private val SLASH = Regex("\\b(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?\\b")

    fun find(text: String, today: LocalDate): LocalDate? = runCatching {
        fun has(s: String) = Regex("\\b$s\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        fun soon(m: Int, d: Int) = LocalDate.of(today.year, m, d).let { if (it < today) it.plusYears(1) else it }
        COUNT.find(text)?.destructured?.let { (n, unit) -> val k = n.toLongOrNull() ?: (listOf("one", "two", "three", "four", "five", "six").indexOf(n.lowercase()) + 1L).coerceAtLeast(1); return when (unit.lowercase()) { "day" -> today.plusDays(k); "week" -> today.plusWeeks(k); else -> today.plusMonths(k) } }
        DATE.find(text)?.destructured?.let { (d, m) -> return soon(MONTHS.indexOf(m.lowercase()) + 1, d.toInt()) }
        SLASH.find(text)?.destructured?.let { (d, m, y) -> return if (y.isEmpty()) soon(m.toInt(), d.toInt()) else LocalDate.of(y.toInt(), m.toInt(), d.toInt()).takeIf { it >= today } }
        when {
            has("day after tomorrow") -> today.plusDays(2)
            has("tomorrow") -> today.plusDays(1)
            has("today") || has("tonight") -> today
            has("next week") -> today.plusWeeks(1)
            has("next month") -> today.plusMonths(1)
            else -> NEXT.findAll(text).firstOrNull { m -> m.value.trim().split(Regex("\\s+")).last().let { w -> w.length > 3 || w[0].isUpperCase() } }?.let { m -> val want = DAYS.getValue(m.groupValues[1].lowercase()); (1L..7).map(today::plusDays).first { it.dayOfWeek == want } }
        }
    }.getOrNull()
}
