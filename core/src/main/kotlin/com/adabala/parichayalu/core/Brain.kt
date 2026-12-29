package com.adabala.parichayalu.core

import java.time.LocalDate

/** A model that turns words into words. Medha is one. It may be slow, wrong or away, and nothing here relies on it. */
fun interface Mind { fun say(system: String, user: String, tokens: Int): String }

/**
 * What a model is good for in an address book: loose questions, messy notes, rules in your own words, and kind messages.
 * It never changes anything. Whatever comes back is checked against what it was given, then shown to the person to accept.
 */
/** With [full] it may see everything in the book, private people too. */
class Brain(private val full: Boolean, private val mind: Mind) {
    constructor(mind: Mind) : this(false, mind)
    private fun plain(s: String) = if (full) s else Companion.plain(s)
    private fun shut(c: Contact) = !full && c.privacy == Privacy.PRIVATE
    /** Something found in a note that is still to be done. [day] is an ISO date if the note names one. */
    data class Idea(val id: String, val what: String, val day: String)

    /** Reads notes for things left to do. Every line must come from that person's own note. */
    fun ideas(people: List<Contact>, today: LocalDate): List<Idea> {
        val list = people.filter { !shut(it) && it.notes.isNotEmpty() }; if (list.isEmpty()) return emptyList()
        val out = mind.say("You read notes from a personal address book and pick out things the owner still has to do for or about each person: a promise, a debt, something to return, ask, send, renew or follow up. Skip plain facts. Never invent anything. Reply only with lines like\n3: return his drill\nusing the entry's number and the note's own words, at most one line per entry. If there is nothing to do, reply none.",
            list.mapIndexed { i, c -> "${i + 1}. ${plain(c.label.take(40))}: ${plain(c.notes.joinToString("; ") { it.replace('\n', ' ') }).take(400)}" }.joinToString("\n"), 260)
        return Regex("(?m)^\\W*(\\d{1,3})\\s*[:.)-]\\s*(.+)$").findAll(out).mapNotNull { m ->
            val c = list.getOrNull(m.groupValues[1].toInt() - 1) ?: return@mapNotNull null; val note = c.notes.joinToString(" "); val what = m.groupValues[2].trim('"', '*', ' ', '.')
            if (what.length !in 4..120 || what.lowercase() in NOTHING || !mostly(what, note)) null else Idea(c.id, what.replaceFirstChar(Char::uppercase), When.date(note, today)?.toString().orEmpty())
        }.distinctBy { it.id }.toList()
    }

    /**
     * For a line the plain rules can't place, such as "ring the plumber after lunch". The model only rephrases: who it names must be in
     * the line, and [When] still works out the time. Null if that leaves nothing better.
     */
    fun understand(text: String, people: List<Contact>, now: java.time.LocalDateTime, me: Contact?): Cue? {
        val out = mind.say("You turn one spoken line into a reminder. Reply with exactly three lines:\nWHO: the person's name or job, copied from the line, or none\nWHAT: what to do, in the line's own words, without the time\nWHEN: the time written only as one of: in N minutes, in N hours, today at H pm, tomorrow at H am, Monday at H am, tomorrow, Monday, or none. After lunch is 2 pm, after work is 6 pm, the weekend is Saturday at 10 am.", "Now: ${now.dayOfWeek.name.lowercase()} ${now.toLocalTime().toString().take(5)}\nLine: $text", 70)
        val base = Cue.read(text, people, now, me)
        val who = line(out, "WHO")?.trim('"', '.', ' ')?.takeIf { it.lowercase() !in NOTHING && inside(it, text) }; val at = line(out, "WHEN")?.takeIf { it.lowercase().trim('.') !in NOTHING }
        val what = line(out, "WHAT")?.trim('"', '.', ' ')?.takeIf { it.length in 3..140 && mostly(it, text) } ?: base.what
        val time = at?.let { When.moment(it, now) }?.takeIf { it > now }; val day = time?.toLocalDate() ?: at?.let { When.find(it, now.toLocalDate()) }
        if (time == null && day == null && (who == null || base.people.isNotEmpty())) return null
        return base.copy(what = what, people = base.people.ifEmpty { who?.let { Cue.who(it, people, me) }.orEmpty() }, on = day?.toString() ?: base.on, at = time?.toLocalTime()?.toString()?.take(5) ?: base.at)
    }

    /** Who this is and what is open with them, in a sentence or two, from their own page and [last] contact. */
    fun recall(c: Contact, last: String, today: LocalDate): String {
        if (shut(c)) return ""
        val facts = listOf(c.jobTitle, c.company).filter { it.isNotBlank() }.joinToString(" at ").let { if (it.isEmpty()) emptyList() else listOf(it) } + c.relations.map { "${it.type}: ${it.name}" } + c.groups.map { "in $it" } + c.notes.map { it.replace('\n', ' ') } + c.followUps.map { "to do on ${it.on}: ${it.what}" } + listOf(last).filter { it.isNotEmpty() }
        val text = facts.joinToString("\n") { "- " + plain(it) }.take(2500)
        return mind.say("Before a call, remind the user in one or two short sentences who this person is to them and what is still open between them. Use only the facts given. No greeting, no advice, nothing invented.", "Today: $today\nPerson: ${plain(c.label)}\n$text", 110).lines().joinToString(" ") { it.trim() }.trim('"', ' ').take(320)
            .takeIf { said -> val given = Regex("\\d+").findAll("$today $text").map { it.value.trimStart('0') }.toSet(); Regex("\\d+").findAll(said).all { it.value.trimStart('0') in given } }.orEmpty()
    }

    /** The day in a sentence or two, from [facts] that are shown beneath it anyway. */
    fun brief(facts: List<String>, part: String, name: String): String =
        mind.say("You are Medha, a calm personal assistant. In one or two short sentences, tell the person what matters most ${part} from the list. Use only the list. No greeting, no advice, no lists, no invented names or times.", (if (name.isEmpty()) "" else "The person: $name\n") + facts.joinToString("\n") { "- " + plain(it) }, 90)
            .lines().joinToString(" ") { it.trim() }.trim('"', ' ').take(260)
            // a number that isn't in the list would be a wrong time or a wrong day
            .takeIf { said -> val given = Regex("\\d+").findAll(facts.joinToString(" ")).map { it.value }.toSet() + "${facts.size}"; Regex("\\d+").findAll(said).all { it.value in given } }.orEmpty()

    /** Who answers a question. [clues] say how it was understood, [missing] what the book has never heard of, and [read] whether it came from reading notes, which can go wrong. */
    data class Answer(val people: List<String>, val text: String, val clues: List<Clue> = emptyList(), val missing: List<String> = emptyList(), val read: Boolean = false)

    /** What a question asks for. [words] are for looking in notes. */
    data class Query(val clues: List<Clue>, val words: List<String>, val missing: List<String>)

    /**
     * Turns a question into clues. The model never sees the people and never says who fits: it picks from the jobs and groups in the book,
     * and copies places and names from the question. What it adds that is neither is dropped.
     */
    fun query(question: String, finder: Finder): Query {
        val jobs = finder.offer(Kind.WORK, 1800, full).map(::plain); val groups = finder.offer(Kind.GROUP, 700, full).map(::plain)
        val out = mind.say(QUERY, "Jobs: ${jobs.joinToString(", ").ifEmpty { "none" }}\nGroups: ${groups.joinToString(", ").ifEmpty { "none" }}\nQuestion: ${question.take(300)}", 120)
        val asked = Finder.stems(question); val low = " " + question.lowercase() + " "; val clues = ArrayList<Clue>(); val missing = ArrayList<String>()
        fun said(key: String) = line(out, key)?.split(',', ';')?.map { it.trim('"', '.', ' ', '*') }?.filter { it.isNotBlank() && it.length <= 60 && it.lowercase() !in NOTHING }.orEmpty()
        said("WORK").take(4).forEach { v -> finder.offer(Kind.WORK, 1800, full).firstOrNull { Finder.stems(it) == Finder.stems(v) }?.let { t -> clues += Clue(Kind.WORK, t, setOf(t), sure = Finder.stems(t).any { it in asked }) } }
        said("GROUP").take(3).forEach { v -> finder.offer(Kind.GROUP, 700, full).firstOrNull { Finder.stems(it) == Finder.stems(v) }?.let { t -> clues += Clue(Kind.GROUP, t, setOf(t), sure = Finder.stems(t).any { it in asked }) } }
        for ((key, kind, other) in listOf(Triple("AREA", Kind.AREA, Kind.COMPANY), Triple("COMPANY", Kind.COMPANY, Kind.AREA))) said(key).filter { inside(it, question) && Finder.stems(it).none { w -> clues.any { c -> c.kind == Kind.WORK && c.sure && w in Finder.stems(c.text) } } }.take(2).forEach { v ->
            val k = if (finder.values(kind, v).isNotEmpty()) kind else if (finder.values(other, v).isNotEmpty()) other else null
            if (k != null) clues += Clue(k, finder.values(k, v).singleOrNull() ?: v, finder.values(k, v)) else { missing += v; clues += Clue(kind, v) } }
        said("NAME").filter { inside(it, question) }.take(2).forEach { v -> val ids = finder.named(v); if (ids.isNotEmpty()) clues += Clue(Kind.NAME, v, ids) else { missing += v; clues += Clue(Kind.NAME, v) } }
        if (TALKED.containsMatchIn(low)) line(out, "NOT CALLED")?.let { quiet(it, low) }?.let { (n, text) -> clues += Clue(Kind.QUIET, text, n = n) }
        for ((key, kind, about) in listOf(Triple("BIRTHDAY", Kind.BORN, "birth"), Triple("ANNIVERSARY", Kind.MARRIED, "anniver"))) if (about in low || kind == Kind.MARRIED && "wedding" in low) said(key).firstOrNull()?.let { v -> val n = MONTH.indexOfFirst { v.lowercase().startsWith(it) } + 1; if (n > 0 && MONTH[n - 1] in low) clues += Clue(kind, Finder.month(n), n = n) }
        fun traits(key: String, list: Map<String, Trait>) = said(key).forEach { v -> list.entries.firstOrNull { v.lowercase().trimEnd('s').startsWith(it.key) && it.key in low }?.let { clues += Clue(Kind.TRAIT, it.value.title, trait = it.value) } }
        traits("MISSING", mapOf("email" to Trait.NO_EMAIL, "photo" to Trait.NO_PHOTO, "birthday" to Trait.NO_BIRTHDAY, "number" to Trait.NO_NUMBER, "group" to Trait.NO_GROUP, "area" to Trait.NO_AREA, "company" to Trait.NO_COMPANY))
        traits("HAS", mapOf("email" to Trait.WITH_EMAIL, "photo" to Trait.WITH_PHOTO, "note" to Trait.WITH_NOTE))
        return Query(clues.distinctBy { it.kind to it.text }, said("NOTES").flatMap { it.split(' ') }.filter { it.length > 2 }.distinct().take(14), missing)
    }

    /** "3 months", but only with a number the question has, or its own "a year" or "long time". */
    private fun quiet(v: String, low: String): Pair<Int, String>? {
        val m = SPAN.find(v.lowercase()) ?: return null; val n = m.groupValues[1].let { it.toIntOrNull() ?: COUNT[it] ?: 1 }; if (n !in 1..99) return null; val unit = m.groupValues[2]
        val told = Regex("(?<!\\d)$n(?!\\d)").containsMatchIn(low) || COUNT.any { (w, x) -> x == n && " $w " in low } || n == 1 && unit in low || AGES.containsMatchIn(low)
        return if (!told) null else n * when (unit) { "day" -> 1; "week" -> 7; "month" -> 30; else -> 365 } to (if (n == 1) "a $unit" else "$n ${unit}s")
    }

    /**
     * The whole answer. First the question becomes clues and the book finds who fits. Only when it is about something that happened, or
     * nothing else could be made of it, does the model read notes, and then only those of people who already fit.
     */
    fun seek(question: String, finder: Finder, room: Int = 7000): Answer {
        val q = query(question, finder); var clues = q.clues; var found = finder.find(clues)
        // a job or group nobody mentioned was a guess. It goes before the question comes back empty
        if (found.isEmpty() && clues.any { !it.sure }) clues.filter { it.sure }.let { l -> finder.find(l).takeIf { it.isNotEmpty() }?.let { found = it; clues = l } }
        val ids = found.map { it.id }
        if (q.missing.isNotEmpty() || clues.isNotEmpty() && q.words.isEmpty()) return Answer(ids, "", clues, q.missing)
        val a = ask(question, if (clues.isEmpty()) finder.people else found, room, q.words)
        return if (a.people.isNotEmpty()) a.copy(clues = clues, read = true) else if (clues.any { it.sure }) Answer(ids, "No note says more, so this is everyone who fits.", clues) else Answer(emptyList(), "", emptyList(), read = true)
    }

    /** One thing found in a note, and the person with it filled in. */
    data class Found(val title: String, val apply: (Contact) -> Contact)

    /** Finds people for a loose question. Unless [full], numbers, emails and addresses are never sent, nor is anyone private. */
    fun ask(question: String, people: List<Contact>, room: Int = 7000, also: List<String> = emptyList()): Answer {
        val list = shortlist((listOf(question) + also).joinToString(" "), people, room, full)
        if (list.isEmpty()) return Answer(emptyList(), "")
        val out = mind.say("You search a personal address book. Use only the numbered entries you are given. Never invent a person or a fact. Reply with exactly two lines:\nPEOPLE: the numbers of the entries that answer the question, best first, at most 8, or none\nANSWER: one short sentence that only repeats what the entries say",
            list.mapIndexed { i, (_, line) -> "${i + 1}. $line" }.joinToString("\n") + "\n\nQuestion: $question", 160)
        val who = line(out, "PEOPLE").orEmpty().let { Regex("\\d+").findAll(it).mapNotNull { n -> list.getOrNull((n.value.toIntOrNull() ?: 0) - 1)?.first }.distinct().take(8).toList() }
        return Answer(who, if (who.isEmpty()) "" else line(out, "ANSWER").orEmpty().take(300))
    }

    /** Turns a request such as "take Nagaram HC off the names and make it a group" into a rule to look over. */
    fun rule(request: String, groups: List<String>, id: String): Rule? {
        val out = mind.say("""You write one rule for an address book. Reply only with lines in this form, nothing else:
if FIELD TEST WORDS
then ACTION
FIELD is one of: name company work area number email note nickname group
TEST is one of: starts ends has is empty filled
ACTION is one of:
then move group WORDS (takes the matched words out and puts the person in that group)
then move company, then move work, then move area, then move nickname (takes the matched words out and stores them there)
then remove (only takes the matched words out)
then replace NEW WORDS
then clear FIELD (also: birthday website address photo)
then set FIELD VALUE
then join GROUP
then leave GROUP
then call whatsapp
then code
then capitals
then delete
Example. Request: names that begin with Amex should lose it and go to the group Work
if name starts Amex
then move group Work
Example. Request: empty the notes of everyone in Friends
if group is Friends
then clear note""", (if (groups.isEmpty()) "" else "Groups that exist: ${groups.take(40).joinToString(", ")}\n") + "Request: $request", 120)
        // words it made up would match the wrong people, so every word it looks for must come from the request
        return Rule.read(out, id)?.takeIf { r -> r.tests.all { !it.how.asks || inside(it.text, request) } && (r.tests.isNotEmpty() || !r.deletes) && r.missing() == null }
    }

    /** Pulls details out of a note. Only what the note really says is kept. */
    fun sort(note: String, c: Contact, today: LocalDate, now: java.time.LocalDateTime = today.atTime(9, 0)): List<Found> {
        if (shut(c)) return emptyList()
        val out = mind.say("You read a note about one person in an address book and pick out facts about that person. Reply only with the lines that apply, copying the note's own words. Leave a line out when the note doesn't say it. Do not guess.\nCOMPANY: where they work now\nWORK: their job or trade\nAREA: where they live or are based\nNICKNAME: another name for them\nBIRTHDAY: day and month\nTODO: something I should do for them, with the day if the note gives one", "Person: ${plain(c.label)}\nNote: ${plain(note)}", 160)
        fun said(key: String) = line(out, key)?.trim('"', '.', ' ')?.takeIf { it.isNotBlank() && it.length <= 80 && it.lowercase() !in NOTHING && inside(it, note) }
        return buildList {
            said("COMPANY")?.let { v -> if (!same(v, c.company)) add(Found(if (c.company.isBlank()) "Company: $v" else "Company: ${c.company} → $v") { it.set(Field.COMPANY, v) }) }
            said("WORK")?.let { v -> if (!same(v, c.jobTitle)) add(Found("Work: $v") { it.copy(jobTitle = v) }) }
            said("AREA")?.let { v -> if (!same(v, c.area)) add(Found("Area: $v") { it.set(Field.AREA, v) }) }
            said("NICKNAME")?.let { v -> if (c.nicknames.none { same(it, v) } && !same(v, c.label) && !same(v, c.name.given)) add(Found("Nickname: $v") { it.copy(nicknames = it.nicknames + v) }) }
            said("BIRTHDAY")?.let { v -> When.find(v, today)?.let { d -> if (c.dates.none { it.label == "birthday" } && v.any(Char::isDigit)) { val s = "--%02d-%02d".format(java.util.Locale.ROOT, d.monthValue, d.dayOfMonth); add(Found("Birthday: ${d.dayOfMonth} ${d.month.name.lowercase().replaceFirstChar(Char::uppercase)}") { it.copy(dates = listOf(Entry(s, "birthday")) + it.dates) }) } } }
            // the day is worked out here, never by the model
            line(out, "TODO")?.trim('"', ' ')?.takeIf { it.length in 3..140 && it.lowercase().trimEnd('.') !in NOTHING && mostly(it, note) }?.let { v -> val at = When.moment(v, now) ?: When.moment(note, now); val day = at?.toLocalDate() ?: When.find(v, today) ?: When.find(note, today); val time = at?.toLocalTime()?.toString()?.take(5).orEmpty()
                if (day != null) add(Found("Remind me on ${day.dayOfMonth} ${day.month.name.lowercase().replaceFirstChar(Char::uppercase)}" + (if (time.isEmpty()) "" else " at $time") + ": $v") { it.withFollowUps(it.followUps + FollowUp(day.toString(), v, time)) }) }
        }
    }

    /** What came of reading a line: the boxes to fill, which of them this changed, and a group that might suit. */
    data class Filled(val draft: OneLine.Draft, val placed: List<String>, val group: String?)

    /**
     * Puts each part of what was typed or pasted about one person in its place. [base] is what the plain rules made of it. They keep
     * the numbers, the email and every word they already knew, because a model can get a digit wrong. Everything the model says must be
     * in the words themselves, and whatever is still unplaced after a second look goes into the note, so nothing typed is ever lost.
     * Null when it has nothing to add.
     */
    fun fill(text: String, base: OneLine.Draft, groups: List<String>, today: LocalDate, split: (String) -> Pair<String, String>): Filled? {
        val clean = Companion.plain(base.phones.fold(OneLine.dayless(text)) { t, p -> t.replace(p, " , ") }).replace("[hidden]", " , ").trim(' ', ',', '\n').take(700); if (parts(clean).size < 2) return null
        val list = groups.take(30); val known = base.known.associateWith { when (it) { Spot.WORK -> base.work; Spot.COMPANY -> base.company; else -> base.area } }
        fun read(out: String, key: String, spot: Spot? = null): String {
            val v = line(out, key)?.trim('"', '.', ',', ' ')?.takeIf { it.isNotBlank() && it.length <= 120 && it.lowercase() !in NOTHING && inside(it, clean) } ?: return ""
            val w = parts(v)
            // a word the book knows as an area isn't a company
            return if (known.any { (s, k) -> s != spot && parts(k).containsAll(w) }) "" else v
        }
        fun pick(spot: Spot, now: String, said: String) = if (said.isEmpty()) now else if (spot in base.known && !parts(said).containsAll(parts(now))) now else said
        val first = mind.say(FILL, (if (list.isEmpty()) "" else "Groups: ${list.joinToString(", ") { plain(it) }}\n") + "Line: $clean", 180)
        var name = read(first, "NAME"); var work = pick(Spot.WORK, base.work, read(first, "WORK", Spot.WORK)); var company = pick(Spot.COMPANY, base.company, read(first, "COMPANY", Spot.COMPANY)); var area = pick(Spot.AREA, if (Spot.AREA in base.known) base.area else "", read(first, "AREA", Spot.AREA))
        var nick = read(first, "NICKNAME"); var note = read(first, "NOTE"); var said = read(first, "BIRTHDAY")
        fun day(s: String) = if (s.none(Char::isDigit)) null else When.find(s, today)
        if (day(said) == null) said = ""
        fun loose(): Set<String> { val placed = parts(listOf(name, work, company, area, nick, note, said).joinToString(" ") + " " + base.groups.joinToString(" ")).toSet(); return parts(clean).filter { it !in placed && it !in SMALL && (it.length > 1 || it[0].isDigit()) }.toSet() }
        val left = loose()
        if (left.isNotEmpty() && name.isNotEmpty()) {
            val more = mind.say(FILL, "Line: $clean\nAlready placed: " + listOf("NAME" to name, "WORK" to work, "COMPANY" to company, "AREA" to area).filter { it.second.isNotEmpty() }.joinToString("; ") { "${it.first} ${it.second}" } + "\nNot placed yet: ${Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(clean).map { it.value }.filter { Telugu.fold(it) in left }.joinToString(" ")}\nReply only with lines for the words not placed yet.", 100)
            fun again(key: String, spot: Spot? = null) = read(more, key, spot).takeIf { v -> parts(v).any { it in left } }.orEmpty()
            if (work.isEmpty()) work = again("WORK", Spot.WORK); if (company.isEmpty()) company = again("COMPANY", Spot.COMPANY); if (area.isEmpty()) area = again("AREA", Spot.AREA); if (nick.isEmpty()) nick = again("NICKNAME"); if (said.isEmpty()) said = again("BIRTHDAY").takeIf { day(it) != null }.orEmpty()
            again("NOTE").let { n -> if (note.isEmpty()) note = n else if (n.isNotEmpty() && !same(n, note)) note += ". $n" }
        }
        if (name.isEmpty()) { val out = parts("$work $company $area").toSet(); name = "${base.given} ${base.family}".trim().split(' ').filter { w -> parts(w).any { it !in out } }.joinToString(" ").ifEmpty { "${base.given} ${base.family}".trim() } }
        val still = loose(); if (still.isNotEmpty()) clean.split(',', ';', '\n', '(', ')', '|').forEach { p -> val w = p.trim().split(Regex("\\s+")); val at = w.indices.filter { i -> parts(w[i]).any { it in still } }
            if (at.isNotEmpty()) w.subList(at.first(), at.last() + 1).joinToString(" ").let { note = if (note.isEmpty()) it else "$note. $it" } }
        val (given, family) = split(name); val birthday = base.birthday.ifEmpty { day(said)?.let { "--%02d-%02d".format(java.util.Locale.ROOT, it.monthValue, it.dayOfMonth) }.orEmpty() }
        val d = base.copy(given = given, family = family, work = work, company = company, area = area, note = note, nickname = nick, birthday = birthday)
        val placed = buildList { if (!same("${d.given} ${d.family}", "${base.given} ${base.family}")) add("Name"); if (!same(d.work, base.work)) add("Work"); if (!same(d.company, base.company)) add("Company"); if (!same(d.area, base.area)) add("Area"); if (birthday != base.birthday) add("Birthday"); if (nick.isNotEmpty()) add("Nickname"); if (!same(d.note, base.note)) add("Note") }
        val group = line(first, "GROUP")?.trim('"', '.', ' ')?.let { g -> list.firstOrNull { same(it, g) } }?.takeIf { it !in base.groups }
        return if (placed.isEmpty() && group == null) null else Filled(d, placed, group)
    }

    /** What a word found in many names probably is. A guess, shown as one. */
    fun guess(word: String, names: List<String>): Spot? {
        val out = mind.say("Many names in someone's phone contain the same extra word. Say what kind of word it is. Reply with one word only: COMPANY, WORK, AREA, GROUP or NAME.\nCOMPANY is an employer or shop. WORK is a job or trade. AREA is a town or neighbourhood. GROUP is a housing society, school, class or club. NAME is a personal or family name.", "Word: $word\nNames: ${names.take(5).joinToString("; ") { plain(it) }}", 8)
        return Regex("COMPANY|WORK|AREA|GROUP").find(out.uppercase())?.value?.let(Spot::valueOf)
    }

    /** A short message to look over and send. */
    fun message(c: Contact, about: String, from: String): String = if (shut(c)) "" else
        mind.say("You draft short, warm, natural messages for a phone. Write only the message, two or three sentences, no subject, no options, no quotation marks. Use only the facts given.", "To: ${plain(c.name.given.ifEmpty { c.label })}\n" + (if (from.isEmpty()) "" else "From: $from\n") + (if (c.notes.isEmpty()) "" else "What I know about them: ${plain(c.notes.joinToString(". ")).take(400)}\n") + "Message for: $about", 160).trim().trim('"').take(700)

    companion object {
        private val MONTH = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        private val COUNT = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10, "twelve" to 12)
        private val SPAN = Regex("(\\d{1,3}|an?|one|two|three|four|five|six|seven|eight|nine|ten|twelve)?\\s*(day|week|month|year)")
        private val TALKED = Regex("call|spoke|speak|talk|touch|contact|heard|rang|phoned|met")
        private val AGES = Regex("\\b(ages|long|while|forever|recently|lately)\\b")
        // short, with examples, because the model is a small one: one job, one form, nothing to explain
        private const val QUERY = """You turn a question about an address book into a filter. Do not answer the question. Reply only with the lines that apply, nothing else.
WORK: jobs from the Jobs list that the question asks for or that could do what is needed, at most 4
GROUP: a group from the Groups list, only if the question means it
AREA: a place, copied from the question
COMPANY: a company, school or hospital, copied from the question
NAME: a person's name, copied from the question
NOT CALLED: how long they have not talked, such as 3 months
BIRTHDAY: a month
ANNIVERSARY: a month
MISSING: email, photo, birthday, number, group, area or company, if the question wants people without one
HAS: email, photo or note, if the question wants people with one
NOTES: only if the question is about something that happened or a detail: the words to look for in notes, and other words for the same thing

Jobs: Plumber, Electrician, Teacher
Groups: Friends, School
Question: who can fix a leaking tap in Miyapur
WORK: Plumber
AREA: Miyapur

Jobs: Plumber, Electrician
Groups: Friends, School
Question: which friends have I not spoken to in six months
GROUP: Friends
NOT CALLED: 6 months

Jobs: Driver, Teacher
Groups: Family
Question: who borrowed my drill
NOTES: borrowed, lent, took, return, drill, tool

Jobs: Software Engineer, Manager
Groups: Friends
Question: engineers I know at Infosys
WORK: Software Engineer
COMPANY: Infosys"""
        /** Words that carry no detail of their own. */
        private val SMALL = "a an the my our his her their is of and or for with from at in near to on s who works working lives stays based birthday bday born dob name called aka alias also known as mr mrs ms".split(' ').map(Telugu::fold).toSet()
        private const val FILL = """You read what someone typed or pasted about one person and put each part in its place, for an address book. Reply only with the lines that apply, copying the exact words. Leave a line out when the words aren't there. Never guess, never add.
NAME: the person's name, or the shop's name if there is no person
WORK: their job or trade
COMPANY: the employer, school, hospital or shop they work at
AREA: the neighbourhood, town or city
BIRTHDAY: day and month
NICKNAME: another name for them
NOTE: anything else worth remembering, such as how they are known
GROUP: one of the listed groups, only if it clearly fits
Example. Line: Sunil, Kavya's dance teacher at Nritya School Banjara Hills bday 3 Mar
NAME: Sunil
WORK: dance teacher
COMPANY: Nritya School
AREA: Banjara Hills
BIRTHDAY: 3 Mar
NOTE: Kavya's dance teacher"""
        private val NOTHING = setOf("none", "n/a", "na", "not mentioned", "not stated", "unknown", "nothing", "no", "-", "not given", "not specified")
        private fun line(out: String, key: String) = out.lines().firstOrNull { it.trim().trimStart('*', '-', ' ').startsWith("$key:", true) || it.trim().startsWith("**$key", true) }?.substringAfter(':')?.trim()?.trim('*')?.trim()
        private val MAIL = Regex("\\S+@\\S+|https?://\\S+|www\\.\\S+", RegexOption.IGNORE_CASE)
        private val LONG = Regex("\\+?\\p{Nd}(?:[\\s().-]*\\p{Nd})+")
        private val DAY = Regex("(?<![\\p{Nd}+])\\p{Nd}{1,2}[-/.]\\p{Nd}{1,2}[-/.]\\p{Nd}{2,4}(?![\\s().-]*\\p{Nd})")
        /** Takes out what people tuck into names and notes: phone numbers, PINs, emails and links. Dates stay. */
        fun plain(s: String) = s.replace(MAIL, "[hidden]").replace(Regex("$DAY|$LONG")) { m -> if (m.value.count(Char::isDigit) < 4 || DAY.matches(m.value)) m.value else "[hidden]" }
        private fun same(a: String, b: String) = Telugu.fold(a.trim()) == Telugu.fold(b.trim())
        private fun parts(s: String) = Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(s).map { Telugu.fold(it.value) }.toList()
        private fun inside(v: String, text: String): Boolean { val t = parts(text).toSet(); val flat = squash(text); return parts(v).let { it.isNotEmpty() && it.all { w -> w in t } } || squash(v).let { it.isNotEmpty() && it in flat } }
        private fun mostly(v: String, text: String): Boolean { val t = parts(text).toSet(); val w = parts(v).filter { it.length > 3 }; return w.isNotEmpty() && w.count { it in t } * 2 >= w.size }

        /** The people most likely to matter, as many as fit in [room] characters. */
        fun shortlist(question: String, people: List<Contact>, room: Int, full: Boolean = false): List<Pair<String, String>> {
            val asked = parts(question).filter { it.length > 2 }.map { it.take(5) }.toSet()
            val hidden = if (full) emptySet() else people.filter { it.privacy == Privacy.PRIVATE }.map { it.label }.toSet()
            val lines = people.filter { full || it.privacy != Privacy.PRIVATE }.mapNotNull { c ->
                val about = (c.nicknames + listOf(c.jobTitle, c.company).filter { it.isNotBlank() } + listOf(c.area).filter { it.isNotBlank() } + c.groups + c.relations.filter { it.name !in hidden }.map { "${it.type} ${it.name}" } + c.notes.map { it.replace('\n', ' ') } + c.followUps.map { it.what } + (if (!full) emptyList() else c.phones.map { it.value } + c.emails.map { it.value } + c.departments + c.pastCompanies.map { "was at $it" } + c.dates.map { "${it.label} ${it.value.removePrefix("--")}" } + c.addresses.map { a -> listOf(a.street, a.city, a.postcode).filter { it.isNotBlank() }.joinToString(" ") } + c.websites.map { it.value })).filter { it.isNotBlank() }.distinct().joinToString("; ").take(if (full) 420 else 220)
                if (about.isBlank()) null else { val l = "${c.label.take(40)}: $about".let { if (full) it else plain(it) }; Triple(c.id, l, parts(l).count { w -> asked.any { w.startsWith(it) } } * 100 + (if (c.notes.isNotEmpty()) 10 else 0)) }
            }.sortedByDescending { it.third }
            var left = room; return lines.takeWhile { left -= it.second.length + 5; left >= 0 }.map { it.first to it.second }
        }
    }
}
