package com.adabala.parichayalu.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Act { CALL, MESSAGE, WHATSAPP, DELETE, INTO, OUT_OF, CLEAR }

/** What was asked for, who it means, and how it was understood. Nothing happens until the person taps. */
data class Wish(val act: Act?, val group: String, val people: List<Contact>, val said: List<String>, val note: String = "", val field: Field? = null)

/** Understands plain requests such as "not called in 6 months" or "add everyone at Amex to Colleagues". Rules only, so the same words always mean the same. */
class Wishes(private val search: Search, private val calls: List<CallEntry>, private val phones: Phones, private val now: Long, private val zone: ZoneId) {
    private val people = search.all
    private val talks by lazy { Talks(people, calls, phones) }
    val finder by lazy { Finder(people, talks, phones, now) }
    private val groups = people.flatMap { it.groups }.distinct()

    fun read(text: String): Wish? {
        val typed = text.trim(); if (typed.length < 4 || typed.none { it.isLetter() }) return null
        if (search.find(typed).isNotEmpty()) return null // the words are simply in the book
        var t = " " + typed.replace('’', '\'').replace(Regex("[?!.]+$"), "") + " "
        var act: Act? = null; var group = ""; var field: Field? = null
        INTO.matchEntire(t.trim())?.let { m -> act = Act.INTO; group = named(m.groupValues[2]); t = " ${m.groupValues[1]} " }
            ?: WIPE.matchEntire(t.trim())?.let { m -> fieldOf(m.groupValues[1])?.let { f -> act = Act.CLEAR; field = f; t = " ${m.groupValues[2]} " } }
            ?: OUT.matchEntire(t.trim())?.let { m -> groups.firstOrNull { same(it, m.groupValues[2]) }?.let { g -> act = Act.OUT_OF; group = g; t = " ${m.groupValues[1]} " } }
            ?: DOES.find(t.trim())?.let { m -> act = when (m.groupValues[1].lowercase()) { "call", "ring", "phone", "dial" -> Act.CALL; "message", "text", "sms" -> Act.MESSAGE; "whatsapp" -> Act.WHATSAPP; else -> Act.DELETE }; t = " " + t.trim().drop(m.value.length) + " " }

        val said = ArrayList<String>(); val tests = ArrayList<(Contact) -> Boolean>(); var note = ""
        fun eat(r: Regex, use: (MatchResult) -> Boolean) { while (true) { val m = r.find(t) ?: return; if (!use(m)) return; t = t.replaceRange(m.range, " ") } }
        fun trait(x: Trait) { said += x.title.replaceFirstChar(Char::lowercase); tests += { c -> c.has(x, phones, talks) } }

        eat(CALLED) { m ->
            val n = m.groupValues[1].lowercase().let { it.toLongOrNull() ?: NUMBERS[it] ?: 1L }; val unit = m.groupValues[2].lowercase()
            if (unit.isEmpty()) { said += "not in your call list"; tests += { c -> !talks.any(c) } }
            else {
                val today = Instant.ofEpochMilli(now).atZone(zone); val since = when (unit) { "day" -> today.minusDays(n); "week" -> today.minusWeeks(n); "month" -> today.minusMonths(n); else -> today.minusYears(n) }.toInstant().toEpochMilli()
                said += "no calls for " + if (n == 1L) "a $unit" else "$n ${unit}s"; tests += { c -> c.phones.isNotEmpty() && (talks.last(c) ?: 0) < since }
                if ((talks.oldest ?: now) > since) note = "Your phone's call list only goes back to ${Instant.ofEpochMilli(talks.oldest ?: now).atZone(zone).toLocalDate()}."
            }
            true
        }
        eat(BORN) { m ->
            val w = m.groupValues[1].lowercase(); val month = if (w == "month") Instant.ofEpochMilli(now).atZone(zone).monthValue else MONTHS.indexOf(w.take(3)) + 1
            said += "birthday in " + java.time.Month.of(month).name.lowercase().replaceFirstChar(Char::uppercase); tests += { c -> c.dates.any { it.label == "birthday" && it.value.takeLast(5).take(2) == "%02d".format(java.util.Locale.ROOT, month) } }; true
        }
        eat(WED) { m ->
            val w = m.groupValues[1].lowercase(); val month = if (w == "month") Instant.ofEpochMilli(now).atZone(zone).monthValue else MONTHS.indexOf(w.take(3)) + 1
            said += "anniversary in " + Finder.month(month); tests += { c -> c.anniversary.takeLast(5).take(2) == "%02d".format(java.util.Locale.ROOT, month) }; true
        }
        eat(DIGITS) { m -> val end = m.groupValues[1].lowercase().startsWith("e"); val has = m.groupValues[1].lowercase().let { it.startsWith("c") || it == "with" || it == "having" }; val x = Test(Field.NUMBER, if (has) How.HAS else if (end) How.ENDS else How.STARTS, m.groupValues[2]); said += "number ${x.how.title} ${x.text}"; tests += { c -> x.fits(c, phones, false) }; true }
        eat(LACKS) { m -> trait(when (m.groupValues[1].lowercase().trimEnd('s')) { "name" -> Trait.NO_NAME; "number", "phone" -> Trait.NO_NUMBER; "email" -> Trait.NO_EMAIL; "photo", "picture" -> Trait.NO_PHOTO; "group" -> Trait.NO_GROUP; "birthday" -> Trait.NO_BIRTHDAY; "area", "place", "addres" -> Trait.NO_AREA; else -> Trait.NO_COMPANY }); true }
        eat(HAS) { m -> trait(when (m.groupValues[1].lowercase().trimEnd('s')) { "email" -> Trait.WITH_EMAIL; "note" -> Trait.WITH_NOTE; else -> Trait.WITH_PHOTO }); true }
        eat(AWAY) { trait(Trait.ABROAD); true }
        for (c in Countries.all) for (w in (c.words + c.name.lowercase()).sortedByDescending { it.length }) eat(Regex("\\s(?:in|from)\\s+(?:the\\s+)?${Regex.escape(w)}(?=\\s)", RegexOption.IGNORE_CASE)) {
            said += "numbers from ${c.name}"; tests += { p -> p.phones.any { n -> Countries.of(phones.normalize(n.value)) == c } }; true }
        eat(EDGES) { m -> val w = squash(m.groupValues[2]); val first = m.groupValues[1].lowercase().startsWith("s") || m.groupValues[1].lowercase().startsWith("b"); said += "name ${if (first) "starts" else "ends"} with ${m.groupValues[2]}"; tests += { c -> squash(c.label).let { if (first) it.startsWith(w) else it.endsWith(w) } }; true }
        eat(Regex("\\sprivate(?=\\s)", RegexOption.IGNORE_CASE)) { trait(Trait.PRIVATE); true }
        eat(Regex("\\stemporary(?=\\s)", RegexOption.IGNORE_CASE)) { trait(Trait.TEMPORARY); true }

        val left = t.split(Regex("\\s+")).filter { it.isNotEmpty() && it.lowercase() !in FILLER }.joinToString(" ")
        // "plumbers near KPHB": when the book knows every word, there is nothing to guess
        val clues = if (left.isEmpty() || groups.any { same(it, left) } || search.find(left).isNotEmpty()) null else finder.plain(left)
        if (clues != null) { val ids = finder.find(clues).map { it.id }.toSet(); clues.asReversed().forEach { said.add(0, it.label) }; tests += { c -> c.id in ids } }
        if (act == null && tests.isEmpty()) return null
        val everyone = left.isEmpty() && Regex("\\b(everyone|everybody|all)\\b", RegexOption.IGNORE_CASE).containsMatchIn(typed)
        if (left.isEmpty() && tests.isEmpty() && !everyone) return null
        if (act == Act.DELETE && left.isEmpty() && tests.isEmpty()) return null // never offers to delete the whole book
        var found = if (left.isEmpty() || clues != null) people else groups.firstOrNull { same(it, left) }?.let { g -> people.filter { g in it.groups } } ?: search.find(left)
        if (left.isNotEmpty() && clues == null) said.add(0, left)
        found = found.filter { c -> tests.all { it(c) } }
        if (act == Act.OUT_OF) found = found.filter { group in it.groups } else if (act == Act.INTO) found = found.filter { group !in it.groups }
        field?.let { f -> found = found.filter { it.filled(f) } }
        return Wish(act, group, found, said, note, field)
    }

    private fun same(a: String, b: String) = Telugu.fold(a.trim()) == Telugu.fold(b.trim())
    private fun named(g: String) = groups.firstOrNull { same(it, g) } ?: g.trim().replaceFirstChar(Char::uppercase)

    private fun fieldOf(s: String): Field? = s.lowercase().removePrefix("the ").trim().let { x -> when (x.trimEnd('s')) { "note" -> Field.NOTE; "company", "companie" -> Field.COMPANY; "work", "job", "job title" -> Field.WORK; "area", "place" -> Field.AREA; "email" -> Field.EMAIL; "number", "phone number" -> Field.NUMBER; "nickname" -> Field.NICKNAME; "group" -> Field.GROUP; "addres", "addresse" -> Field.ADDRESS; "birthday" -> Field.BIRTHDAY; "website" -> Field.WEBSITE; "photo", "picture" -> Field.PHOTO; "past company", "past companie" -> Field.PAST; "reminder" -> Field.REMINDER; else -> null } }

    companion object {
        private val WIPE = Regex("(?:clear|empty|erase|wipe|remove|delete)\\s+(?:the\\s+|all\\s+)?([a-z ]+?)\\s+(?:of|for|from|in)\\s+(.+)", RegexOption.IGNORE_CASE)
        private val DIGITS = Regex("\\s(?:(?:people|contacts)\\s+(?:with|whose)\\s+)?(?:phone\\s+)?numbers?\\s+(starting|starts|start|beginning|ending|ends|end|containing|contains|with|having)\\s+(?:with\\s+|in\\s+)?([+]?\\d[\\d-]*)(?=\\s)", RegexOption.IGNORE_CASE)
        /** Shown as ideas where people search. */
        val IDEAS = listOf("no group", "from other countries", "not called in 3 months", "birthday this month", "no photo")
        private fun r(s: String) = Regex(s, RegexOption.IGNORE_CASE)
        private val INTO = r("(?:add|put|move)\\s+(.+)\\s+(?:to|into|in)\\s+(?:the\\s+|my\\s+)?(.+?)(?:\\s+group)?")
        private val OUT = r("(?:remove|take)\\s+(.+)\\s+(?:from|out of)\\s+(?:the\\s+|my\\s+)?(.+?)(?:\\s+group)?")
        private val DOES = r("^(call|ring|phone|dial|message|text|sms|whatsapp|delete|remove)\\s+")
        private val CALLED = r("\\s(?:not|haven't|havent|never|didn't|hasn't)\\s+(?:been\\s+)?(?:called|call|spoken|spoke|talked|speak|talk)(?:\\s+(?:to|with))?(?:\\s+(?:in|for|since)?\\s*(?:the\\s+)?(?:last\\s+|past\\s+)?(\\d{1,3}|an?|one|two|three|four|five|six|nine|twelve)?\\s*(day|week|month|year)s?)?(?=\\s)")
        private val BORN = r("\\s(?:(?:with|have|having|has|whose)\\s+)?(?:an?\\s+)?(?:birthdays?|born)\\s+(?:is\\s+)?(?:in\\s+|this\\s+)?(month|jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?=\\s)")
        private val WED = r("\\s(?:(?:with|have|having|has|whose)\\s+)?(?:an?\\s+)?(?:wedding\\s+|marriage\\s+)?anniversar(?:y|ies)\\s+(?:is\\s+)?(?:in\\s+|this\\s+)?(month|jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?=\\s)")
        private val LACKS = r("\\s(?:without|with no|has no|have no|having no|no|missing)\\s+(?:an?\\s+|any\\s+|the\\s+)?(names?|numbers?|phones?|emails?|photos?|pictures?|groups?|birthdays?|areas?|places?|address|company|companies)(?=\\s)")
        private val HAS = r("\\s(?:with|has|have|having)\\s+(?:an?\\s+)?(photos?|pictures?|emails?|notes?)(?=\\s)")
        private val AWAY = r("\\s(?:from\\s+|in\\s+)?(?:abroad|overseas|foreign(?:\\s+(?:numbers?|countries))?|(?:other|another)\\s+countr(?:y|ies)|outside\\s+(?:the\\s+)?(?:country|india))(?=\\s)")
        private val EDGES = r("\\s(?:names?\\s+)?(starting|starts|beginning|ending|ends)\\s+(?:with|in)\\s+(\\S.*?)(?=\\s*$|\\s+(?:in|at|with|without|and|who|from)\\s)")
        private val NUMBERS = mapOf("a" to 1L, "an" to 1L, "one" to 1L, "two" to 2L, "three" to 3L, "four" to 4L, "five" to 5L, "six" to 6L, "nine" to 9L, "twelve" to 12L)
        private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        private val FILLER = setOf("everyone", "everybody", "all", "people", "person", "contacts", "contact", "who", "whom", "i", "i've", "we", "anyone", "those", "the", "is", "are", "my", "me", "at", "in", "from", "of", "and", "have", "has", "with", "that", "show", "find", "list", "group", "numbers", "a", "on", "whose", "near", "around", "nearby", "any", "do", "know", "live", "lives", "living", "work", "works", "working", "need", "want", "for", "which", "there", "someone", "somebody", "am", "to")
    }
}
