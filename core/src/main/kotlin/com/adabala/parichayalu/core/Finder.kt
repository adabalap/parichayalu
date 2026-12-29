package com.adabala.parichayalu.core

import java.time.Month
import java.util.Locale

/** What a question can be about. */
enum class Kind(val title: String) { WORK("Work"), GROUP("Group"), AREA("Area"), COMPANY("Company"), NAME("Name"), QUIET("No calls for"), BORN("Birthday"), MARRIED("Anniversary"), TRAIT("") }

/**
 * One part of a question, in the book's own terms: Work is Plumber. [any] are the values in the book that fit it, and [n] is days or a month.
 * [who] only have the word somewhere else, such as "plumber" in the name or a note. [sure] is false when a model chose it without the question using the word.
 */
data class Clue(val kind: Kind, val text: String, val any: Set<String> = emptySet(), val n: Int = 0, val trait: Trait? = null, val sure: Boolean = true, val who: Set<String> = emptySet()) {
    val label get() = if (kind == Kind.TRAIT) text else "${kind.title}${if (kind == Kind.QUIET) "" else ":"} $text"
}

/** Finds people by clues. Everything is worked out from the book here, so an answer can only ever be real people who really fit. */
class Finder(val people: List<Contact>, private val talks: Talks, private val phones: Phones, private val now: Long) {
    private class Shelf(val titles: Map<String, Set<String>>) { val words = titles.keys.associateWith(::stems) }
    private val shelves by lazy {
        listOf(Kind.WORK to By.WORK, Kind.AREA to By.AREA, Kind.COMPANY to By.COMPANY).associate { (k, by) -> k to Shelf(Splits.parts(people, by).filter { it.title.isNotBlank() }.associate { p -> p.title to p.people.map { it.id }.toSet() }) } +
            (Kind.GROUP to Shelf(people.flatMap { it.groups }.distinct().associateWith { g -> people.filter { g in it.groups }.map { it.id }.toSet() }))
    }

    // plenty of people are kept as "Ravi plumber Kompally", with the boxes empty
    private val words by lazy { people.associate { p -> p.id to stems((listOf(p.label, p.name.full, p.jobTitle, p.company) + p.nicknames + p.groups + p.notes + p.addresses.flatMap { listOf(it.extended, it.street, it.city) }).joinToString(" ")) } }
    /** Everyone with all the words of [said] anywhere: in the name, a note, a group or an address. */
    fun mentioned(said: String): Set<String> { val w = stems(said); return if (w.isEmpty()) emptySet() else words.filter { (_, t) -> t.containsAll(w) }.keys }
    /** A clue about [kind], or null if nobody in the book has anything to do with [said]. */
    fun clue(kind: Kind, said: String, sure: Boolean = true): Clue? { val v = values(kind, said); val who = mentioned(said); return if (v.isEmpty() && who.isEmpty()) null else Clue(kind, v.singleOrNull() ?: said, v, sure = sure, who = who) }

    /** The commonest values of one kind, for a model to choose from. Those that only private people have are left out unless [full]. */
    fun offer(kind: Kind, room: Int, full: Boolean): List<String> {
        val hidden = if (full) emptySet() else people.filter { it.privacy == Privacy.PRIVATE }.map { it.id }.toSet(); var left = room
        val own = shelves.getValue(kind).titles.toMutableMap()
        if (kind == Kind.WORK) { val have = own.keys.map(::stems).toSet(); OneLine.TRADES.forEach { t -> if (stems(t) !in have) own[t] = mentioned(t) } }
        return own.mapNotNull { (t, ids) -> (ids - hidden).size.takeIf { it > 0 }?.let { t to it } }.sortedByDescending { it.second }.map { it.first }.takeWhile { left -= it.length + 2; left >= 0 }
    }

    /** The values that hold every word of [said]: "miyapur" is "Miyapur" and "Miyapur Colony". */
    fun values(kind: Kind, said: String): Set<String> { val w = stems(said); return if (w.isEmpty()) emptySet() else shelves.getValue(kind).words.filter { (_, t) -> t.containsAll(w) }.keys }

    /** People whose name holds every word of [said]. */
    fun named(said: String): Set<String> { val w = stems(said); return if (w.isEmpty()) emptySet() else people.filter { p -> stems((listOf(p.label, p.name.full) + p.nicknames).joinToString(" ")).containsAll(w) }.map { it.id }.toSet() }

    /** Everyone who fits. Two clues of one kind widen (plumber or electrician), different kinds narrow. */
    fun find(clues: List<Clue>): List<Contact> {
        if (clues.isEmpty()) return emptyList()
        val sets = clues.filter { it.kind in SHELVED }.groupBy { it.kind }.map { (k, l) -> if (k == Kind.NAME) l.flatMap { it.any }.toSet() else l.flatMap { c -> c.any.flatMap { shelves.getValue(k).titles[it].orEmpty() } + c.who }.toSet() }
        // those whose own details say it come before those where it is only mentioned
        val firm = clues.filter { it.who.isNotEmpty() }.map { c -> c.any.flatMap { shelves.getValue(c.kind).titles[it].orEmpty() }.toSet() }
        val out = people.filter { p -> sets.all { p.id in it } && clues.all { c -> when (c.kind) {
            Kind.QUIET -> p.phones.isNotEmpty() && (talks.last(p) ?: 0) < now - c.n * 86_400_000L
            Kind.BORN -> on(p, "birthday", c.n); Kind.MARRIED -> on(p, ANNIVERSARY, c.n)
            Kind.TRAIT -> p.has(c.trait!!, phones, talks); else -> true
        } } }
        return if (clues.any { it.kind == Kind.QUIET }) out.sortedBy { talks.last(it) ?: 0 } else if (firm.isEmpty()) out else out.sortedByDescending { p -> firm.count { p.id in it } }
    }
    private fun on(p: Contact, label: String, month: Int) = p.dates.any { it.label.equals(label, true) && it.value.takeLast(5).take(2) == "%02d".format(Locale.ROOT, month) }

    /** How far back the phone's call list goes, if that is not far enough for [clues]. */
    fun short(clues: List<Clue>): Long? = clues.firstOrNull { it.kind == Kind.QUIET }?.let { c -> (talks.oldest ?: now).takeIf { it > now - c.n * 86_400_000L } }

    /** Words that are all known to the book, such as "plumbers KPHB". Null if even one isn't, because then it's only a guess. */
    fun plain(text: String): List<Clue>? {
        val w = WORD.findAll(text).map { it.value }.toList(); if (w.isEmpty() || w.size > 8) return null
        val out = ArrayList<Clue>(); var i = 0
        while (i < w.size) {
            var hit: Pair<Clue, Int>? = null
            for (n in minOf(4, w.size - i) downTo 1) { val said = w.subList(i, i + n).joinToString(" ")
                for (k in listOf(Kind.GROUP, Kind.WORK, Kind.AREA, Kind.COMPANY)) { val v = values(k, said).let { all -> if (k == Kind.GROUP) all.filter { stems(it) == stems(said) }.toSet() else all }
                    if (v.isNotEmpty() && said.length > 2) { hit = Clue(k, v.singleOrNull() ?: said, v) to n; break } }
                if (hit != null) break }
            out += (hit ?: return null).first; i += hit.second
        }
        return out
    }

    companion object {
        private val SHELVED = setOf(Kind.WORK, Kind.GROUP, Kind.AREA, Kind.COMPANY, Kind.NAME)
        private val WORD = Regex("[\\p{L}\\p{M}\\p{N}]+")
        /** Words with their plural ending off, so "plumbers" is "plumber". */
        internal fun stems(s: String): Set<String> = WORD.findAll(s).map { m -> val x = m.value.lowercase(); Telugu.fold(if (x.length > 3 && x.endsWith("s") && !x.endsWith("ss")) x.dropLast(1) else x) }.toSet()
        internal fun month(n: Int): String = Month.of(n).name.lowercase().replaceFirstChar(Char::uppercase)
    }
}

const val ANNIVERSARY = "anniversary"
/** The wedding anniversary, or nothing. */
val Contact.anniversary: String get() = dates.firstOrNull { it.label.equals(ANNIVERSARY, true) }?.value.orEmpty()
private val WED = setOf("spouse", "wife", "husband", "partner", "domestic partner")
/** Whoever they are married to, if the two are linked from either side. */
fun Contact.partner(people: List<Contact>): Contact? = relations.firstOrNull { it.type.trim().lowercase() in WED && it.targetId != null }?.let { r -> people.firstOrNull { it.id == r.targetId } }
    ?: people.firstOrNull { p -> p.id != id && p.relations.any { it.targetId == id && it.type.trim().lowercase() in WED } }
