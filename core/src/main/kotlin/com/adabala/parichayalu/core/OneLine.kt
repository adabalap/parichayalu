package com.adabala.parichayalu.core

import java.time.DayOfWeek
import java.time.LocalDate

/** Understands "Ravi plumber KPHB 98480 00077". It learns companies, trades, areas and groups from the book itself. */
class OneLine(book: List<Contact>) {
    data class Draft(val given: String = "", val family: String = "", val phones: List<String> = emptyList(), val email: String = "", val work: String = "", val company: String = "", val area: String = "", val groups: List<String> = emptyList(), val note: String = "",
        val web: String = "", val birthday: String = "", val anniversary: String = "", val nickname: String = "",
        /** Which of work, company and area are words the book or the list of trades already knows. */ val known: Set<Spot> = emptySet(),
        /** False when some of it was a guess, so a second reader may do better. */ val sure: Boolean = true)

    private class Words(list: List<String>) {
        private val byFold = list.filter { it.isNotBlank() }.groupBy { Telugu.fold(it.trim()) }.mapValues { (_, v) -> v.groupingBy { it.trim() }.eachCount().maxBy { it.value }.key }
        operator fun get(s: String) = byFold[Telugu.fold(s)]
    }
    private val works = Words(TRADES + book.map { it.jobTitle }); private val companies = Words(book.flatMap { listOf(it.company) + it.pastCompanies })
    private val areas = Words(book.flatMap { c -> c.addresses.flatMap { listOf(it.extended, it.city) } }); private val families = Words(book.map { it.name.family }); private val groups = Words(book.flatMap { it.groups })
    private val helpers = book.flatMap { it.groups }.firstOrNull { By.WORK in Splits.usual(it) }

    fun read(line: String): Draft {
        var text = " $line "; val phones = ArrayList<String>(); var email = ""; var web = ""; val known = HashSet<Spot>(); var guessed = false
        MAIL.find(text)?.let { email = it.value; text = text.replace(it.value, " , ") }
        WEB.find(text)?.let { web = it.value.trimEnd('.', ',', ')'); text = text.replace(it.value, " , ") }
        var birthday = ""; var wed = ""
        // a day only when the word beside it says which day it is
        DAY.findAll(text).toList().forEach { m -> val iso = day(m) ?: return@forEach; val born = m.groupValues[1].lowercase().startsWith("b") || m.groupValues[1].lowercase().startsWith("d"); if ((if (born) birthday else wed).isNotEmpty()) return@forEach; if (born) birthday = iso else wed = iso; text = text.replace(m.value, " , ") }
        // a number is 7 or more digits, with the spaces and dashes people put in them
        PHONE.findAll(text).filter { m -> m.value.count { it.isDigit() } in 7..15 }.toList().forEach { phones += it.value.trim(); text = text.replace(it.value, " , ") }
        // "M:" and "Email:" on a pasted card only say what stood beside them
        val parts = text.replace(TAG, " , ").split(',', ';', '\n', '(', ')', '|').map { it.trim() }.filter { it.isNotEmpty() }
        var work = ""; var company = ""; var area = ""; var name = ""; val inGroups = LinkedHashSet<String>(); val notes = ArrayList<String>()

        parts.forEachIndexed { at, part ->
            val words = part.split(Regex("\\s+")).toMutableList(); val used = arrayOfNulls<Char>(words.size) // w work, c company, a area, g group, p a joining word
            /** Longest known phrase first, so "AC repair" beats "repair". */
            fun take(list: Words, mark: Char, from: Int = 0): String? {
                for (n in minOf(3, words.size) downTo 1) for (i in from..words.size - n) if ((i until i + n).all { used[it] == null }) list[words.subList(i, i + n).joinToString(" ")]?.let { hit -> (i until i + n).forEach { used[it] = mark }; return hit }
                return null
            }
            val first = if (at == 0) 1 else 0 // the line starts with a name, even if the name is also a place
            if (work.isEmpty()) take(works, 'w', first)?.let { work = it; known += Spot.WORK }
            if (company.isEmpty()) take(companies, 'c', first)?.let { company = it; known += Spot.COMPANY }
            if (area.isEmpty()) take(areas, 'a', first)?.let { area = it; known += Spot.AREA }
            // "Services" in "Tata Consultancy Services", or "school" in "school friend", is not the group of that name
            while (true) { val was = used.copyOf(); val g = take(groups, 'g', first) ?: break; val i = words.indices.first { used[it] == 'g' && was[it] == null }
                if (at > 0 && (i > 0 && was[i - 1] == null || words.indices.any { it > i && used[it] == null })) { was.copyInto(used); break }; inGroups += g }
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
                if (after.isNotEmpty()) if (area.isEmpty() && work.isNotEmpty() && after.split(' ').size <= 3) { area = after; guessed = true } else notes += after
            } else if (free.size == words.size) notes += part else if (free.isNotEmpty()) notes += free.joinToString(" ") { words[it] }
        }
        val (given, family) = split(name)
        if (helpers != null && work.isNotEmpty() && Telugu.fold(work) in TRADE_KEYS) inGroups += helpers
        return Draft(given, family, phones, email, work, company, area, inGroups.toList(), notes.joinToString(". "), web, birthday = birthday, anniversary = wed, known = known, sure = !guessed && notes.isEmpty() && name.split(' ').count { it.length > 2 } <= 2)
    }

    /** A last word is a family name when the book already knows it as one, or when there are just two words. Names typed in small letters get capitals. */
    fun split(name: String): Pair<String, String> {
        val n = name.split(' ').filter { it.isNotEmpty() }.map { w -> if (name == name.lowercase()) w.replaceFirstChar(Char::uppercase) else w }
        val known = families[n.lastOrNull().orEmpty()]
        // the spelling typed wins, or "Rao" would become "RAO" because one other person is written that way
        val family = if (n.size == 2 && n[0].trimEnd('.').lowercase() !in TITLES || n.size >= 2 && known != null) n.last().let { w -> if (w == w.lowercase()) known?.takeIf { it != it.uppercase() } ?: w.replaceFirstChar(Char::uppercase) else w } else ""
        return (if (family.isEmpty()) n else n.dropLast(1)).joinToString(" ") to family
    }

    private fun day(m: MatchResult): String? {
        val d = m.groupValues[2].toInt(); val mon = m.groupValues[3].let { it.toIntOrNull() ?: (MONTHS.indexOf(it.take(3).lowercase()) + 1) }; val y = m.groupValues[4].toIntOrNull()
        return runCatching { java.time.LocalDate.of(y ?: 2000, mon, d) }.getOrNull()?.let { if (y == null) "--" + it.toString().drop(5) else it.toString() }
    }

    companion object {
        /** The line without the days that [read] understands by itself. */
        fun dayless(line: String) = line.replace(DAY, " , ")
        private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        private val DAY = Regex("(?<![\\p{L}])(birthday|bday|b'day|born|dob|(?:marriage |wedding )?anniversary)\\s*(?:is|on|:|-)?\\s*(\\d{1,2})(?:st|nd|rd|th)?[\\s/.-]+(jan[a-z]*|feb[a-z]*|mar[a-z]*|apr[a-z]*|may|jun[a-z]*|jul[a-z]*|aug[a-z]*|sep[a-z]*|oct[a-z]*|nov[a-z]*|dec[a-z]*|\\d{1,2})(?:[\\s,/.-]+((?:19|20)\\d\\d)(?!\\d))?(?![\\d])", RegexOption.IGNORE_CASE)
        private val MAIL = Regex("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+")
        private val PHONE = Regex("(?<![\\w])[+]?\\(?\\d[\\d ()-]{5,18}\\d(?!\\w)")
        private val WEB = Regex("(?:https?://|www\\.)[^\\s,;]+", RegexOption.IGNORE_CASE)
        private val TAG = Regex("(?<![\\p{L}\\p{N}])(?:m|t|p|o|e|w|tel|ph|phone|mob|mobile|cell|direct|office|fax|e-?mail|mail|web|website|whats\\s?app|contact|number)\\s*:", RegexOption.IGNORE_CASE)
        private val TITLES = setOf("dr", "mr", "mrs", "ms", "prof", "sri", "smt")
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

    private val SOON = Regex("\\b(?:in|after)\\s+(?:about\\s+)?(half an|\\d{1,3}|an?|one|two|three|four|five|ten|fifteen|twenty|thirty)\\s*(min(?:ute)?s?|h(?:ou)?rs?)\\b", RegexOption.IGNORE_CASE)
    private val CLOCK = Regex("\\b(?:(?:at|by|around)\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?\\s*([ap])\\.?m\\b\\.?|\\b(?:at|by|around)\\s+(\\d{1,2})(?:[:.](\\d{2}))?\\b(?!\\s*(?:/|days?|weeks?|months?|st\\b|nd\\b|rd\\b|th\\b))|\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b", RegexOption.IGNORE_CASE)
    private val PART = Regex("\\b(?:in the |this )?(morning|noon|afternoon|evening|tonight|night)\\b", RegexOption.IGNORE_CASE)
    private val WORDS = Regex("\\b(?:on\\s+|by\\s+)?(?:day after tomorrow|tomorrow|today|next week|next month)\\b", RegexOption.IGNORE_CASE)
    private val NUMBER = mapOf("half an" to 30L, "a" to 1L, "an" to 1L, "one" to 1L, "two" to 2L, "three" to 3L, "four" to 4L, "five" to 5L, "ten" to 10L, "fifteen" to 15L, "twenty" to 20L, "thirty" to 30L)

    /** Only a date that means the same whenever it is read. "Tomorrow" in an old note has long passed. */
    fun date(text: String, today: LocalDate): LocalDate? = (DATE.find(text) ?: SLASH.find(text))?.let { find(it.value, today) }

    /** The minute meant by "in 15 mins", "tomorrow at 5" or "Sunday morning". Null when no time was said, only a day or nothing. */
    fun moment(text: String, now: java.time.LocalDateTime): java.time.LocalDateTime? = runCatching {
        SOON.find(text)?.destructured?.let { (n, unit) -> val word = n.lowercase(); val k = word.toLongOrNull() ?: NUMBER.getValue(word); return now.plusMinutes(if (unit[0].lowercaseChar() == 'h' && word != "half an") k * 60 else k).let { if (it.second > 0) it.plusMinutes(1) else it }.withSecond(0).withNano(0) }
        val day = find(text, now.toLocalDate()); val part = PART.find(text)?.groupValues?.get(1)?.lowercase()
        val m = CLOCK.find(text)
        val time = if (m == null) when (part) { "morning" -> 9 to 0; "noon" -> 12 to 0; "afternoon" -> 15 to 0; "evening" -> 18 to 0; "tonight", "night" -> 20 to 0; else -> return null }
        else {
            val g = m.groupValues; val h = (g[1] + g[4] + g[6]).toInt(); val min = (g[2] + g[5] + g[7]).ifEmpty { "0" }.toInt(); val half = g[3].lowercase()
            (when {
                half == "p" -> if (h < 12) h + 12 else h
                half == "a" -> if (h == 12) 0 else h
                h > 12 || g[6].isNotEmpty() && g[6].length == 2 -> h
                part == "morning" -> h
                part in setOf("afternoon", "evening", "tonight", "night") -> if (h < 12) h + 12 else h
                h < 7 || h == 12 -> if (h == 12) 12 else h + 12 // "at 5" is nearly always the afternoon
                day != null && day > now.toLocalDate() -> h
                now.toLocalTime() >= java.time.LocalTime.of(h, min) -> h + 12
                else -> h
            }) to min
        }
        val at = java.time.LocalTime.of(time.first, time.second)
        (day ?: now.toLocalDate()).atTime(at).let { if (day == null && it <= now) it.plusDays(1) else it }
    }.getOrNull()

    /** The words without the day and time, which are shown beside them. All of them if nothing else is left. */
    fun strip(text: String): String = text.replace(SOON, " ").replace(CLOCK, " ").replace(PART, " ").replace(WORDS, " ").replace(COUNT, " ").replace(DATE, " ").replace(SLASH, " ")
        .replace(Regex("\\b(?:next|coming|this|on)\\s+(?:mon|tues?|wed(?:nes)?|thu(?:rs)?|fri|sat(?:ur)?|sun)(?:day)?\\b|\\b(?:mon|tues|wednes|thurs|fri|satur|sun)day\\b", RegexOption.IGNORE_CASE), " ")
        .replace(Regex("\\s+"), " ").replace(Regex("\\s+([,.!?])"), "$1").trim(' ', ',').replace(Regex("\\s+(?:on|at|by|in)$", RegexOption.IGNORE_CASE), "").ifBlank { text.trim() }

    fun find(text: String, today: LocalDate): LocalDate? = runCatching {
        fun has(s: String) = Regex("\\b$s\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        fun soon(m: Int, d: Int) = LocalDate.of(today.year, m, d).let { if (it < today) it.plusYears(1) else it }
        COUNT.find(text)?.destructured?.let { (n, unit) -> val k = n.toLongOrNull() ?: (listOf("one", "two", "three", "four", "five", "six").indexOf(n.lowercase()) + 1L).coerceAtLeast(1); return when (unit.lowercase()) { "day" -> today.plusDays(k); "week" -> today.plusWeeks(k); else -> today.plusMonths(k) } }
        DATE.find(text)?.destructured?.let { (d, m) -> return soon(MONTHS.indexOf(m.lowercase()) + 1, d.toInt()) }
        SLASH.find(text)?.destructured?.let { (d, m, y) -> return if (y.isEmpty()) soon(m.toInt(), d.toInt()) else LocalDate.of(y.toInt(), m.toInt(), d.toInt()).takeIf { it >= today } }
        when {
            has("day after tomorrow") -> today.plusDays(2)
            has("tomorrow") -> today.plusDays(1)
            has("today") || has("tonight") || has("this evening") || has("this afternoon") -> today
            has("next week") -> today.plusWeeks(1)
            has("next month") -> today.plusMonths(1)
            else -> NEXT.findAll(text).firstOrNull { m -> m.value.trim().split(Regex("\\s+")).last().let { w -> w.length > 3 || w[0].isUpperCase() } }?.let { m -> val want = DAYS.getValue(m.groupValues[1].lowercase()); (1L..7).map(today::plusDays).first { it.dayOfWeek == want } }
        }
    }.getOrNull()
}
