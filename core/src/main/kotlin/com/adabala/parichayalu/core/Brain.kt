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

    data class Answer(val people: List<String>, val text: String)
    /** One thing found in a note, and the person with it filled in. */
    data class Found(val title: String, val apply: (Contact) -> Contact)

    /** Finds people for a loose question. Unless [full], numbers, emails and addresses are never sent, nor is anyone private. */
    fun ask(question: String, people: List<Contact>, room: Int = 7000): Answer {
        val list = shortlist(question, people, room, full)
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

    /** What a word found in many names probably is. A guess, shown as one. */
    fun guess(word: String, names: List<String>): Spot? {
        val out = mind.say("Many names in someone's phone contain the same extra word. Say what kind of word it is. Reply with one word only: COMPANY, WORK, AREA, GROUP or NAME.\nCOMPANY is an employer or shop. WORK is a job or trade. AREA is a town or neighbourhood. GROUP is a housing society, school, class or club. NAME is a personal or family name.", "Word: $word\nNames: ${names.take(5).joinToString("; ") { plain(it) }}", 8)
        return Regex("COMPANY|WORK|AREA|GROUP").find(out.uppercase())?.value?.let(Spot::valueOf)
    }

    /** A short message to look over and send. */
    fun message(c: Contact, about: String, from: String): String = if (shut(c)) "" else
        mind.say("You draft short, warm, natural messages for a phone. Write only the message, two or three sentences, no subject, no options, no quotation marks. Use only the facts given.", "To: ${plain(c.name.given.ifEmpty { c.label })}\n" + (if (from.isEmpty()) "" else "From: $from\n") + (if (c.notes.isEmpty()) "" else "What I know about them: ${plain(c.notes.joinToString(". ")).take(400)}\n") + "Message for: $about", 160).trim().trim('"').take(700)

    companion object {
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
