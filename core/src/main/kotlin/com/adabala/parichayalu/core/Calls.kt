package com.adabala.parichayalu.core

import java.text.Normalizer
import java.time.LocalDate

enum class CallKind { INCOMING, OUTGOING, MISSED, DECLINED }

data class CallEntry(val id: Long, val number: String, val at: Long, val kind: CallKind, val seconds: Long = 0)

/** Calls with the same number, one after another on the same day, shown as one line. Newest first. */
data class CallBundle(val entries: List<CallEntry>) {
    val latest get() = entries.first()
    val number get() = latest.number
}

fun bundle(entries: List<CallEntry>, phones: Phones, day: (Long) -> LocalDate): List<CallBundle> {
    val out = ArrayList<MutableList<CallEntry>>()
    for (e in entries.sortedByDescending { it.at }) {
        val last = out.lastOrNull()?.last()
        // hidden numbers have nothing in common but being hidden
        val same = last != null && e.number.isNotEmpty() && (e.number == last.number || phones.same(e.number, last.number)) && day(e.at) == day(last.at)
        if (same) out.last() += e else out += mutableListOf(e)
    }
    return out.map(::CallBundle)
}

/** 0:07, 12:34, 1:02:03 */
fun clock(seconds: Long): String {
    val s = maxOf(0, seconds); val h = s / 3600
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.ROOT, h, s / 60 % 60, s % 60) else "%d:%02d".format(java.util.Locale.ROOT, s / 60, s % 60)
}

/** Finds people as a number is typed: by any part of the number, or by the letters on the keys, in either script. */
class Keypad(people: List<Contact>) {
    data class Match(val contact: Contact, val number: String)
    private class Row(val contact: Contact, val numbers: List<Pair<String, String>>, val names: List<String>)

    private val rows = people.filter { it.phones.isNotEmpty() }.map { c ->
        val spellings = (listOf(c.label, c.name.full) + c.nicknames).filter { it.isNotEmpty() }.flatMap { n -> listOf(plain(Telugu.toEnglish(n)), Telugu.fold(n)) }.distinct()
        // from each word onwards, so "Ravi Teja" is found by RAVI, TEJA and RAVITE
        val names = spellings.flatMap { s -> val w = s.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }; w.indices.map { i -> keys(w.drop(i).joinToString("")) } }.distinct()
        Row(c, c.phones.map { it.value to only(it.value) }, names)
    }

    fun find(typed: String, limit: Int = 20): List<Match> {
        val q = only(typed)
        if (q.length < 2 || typed.any { it == '*' || it == '#' }) return emptyList()
        val local = if (typed.startsWith("+" + Countries.home.code)) q.drop(Countries.home.code.length) else q.trimStart('0').ifEmpty { q } // 098480… and +91 98480… both find 98480…
        val byName = if (typed.startsWith("+")) emptyList() else rows.filter { r -> r.names.any { it.startsWith(q) } }.map { r -> Match(r.contact, r.numbers.first().first) }
        val byNumber = if (local.isEmpty()) emptyList() else rows.flatMap { r -> r.numbers.filter { local in it.second }.map { n -> (n.second.indexOf(local)) to Match(r.contact, n.first) } }.sortedBy { it.first }.map { it.second }
        return (byName + byNumber).distinctBy { it.contact.id to it.number }.take(limit)
    }

    companion object {
        private val LETTERS = mapOf('2' to "abc", '3' to "def", '4' to "ghi", '5' to "jkl", '6' to "mno", '7' to "pqrs", '8' to "tuv", '9' to "wxyz").flatMap { (d, s) -> s.map { it to d } }.toMap()
        private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("(?<=[a-zA-Z])\\p{M}+"), "").lowercase()
        private fun keys(s: String) = s.map { LETTERS[it] ?: it }.joinToString("")
        private fun only(s: String) = s.mapNotNull { c -> Character.digit(c, 10).takeIf { it >= 0 } }.joinToString("")

        /** What can be dialled from [s]: digits in any Indian script, * # + and pauses. */
        fun diallable(s: String): String = buildString { for (c in s) { val d = Character.digit(c, 10); if (d >= 0) append(d) else if (c in "*#,;" || (c == '+' && isEmpty())) append(c) } }
    }
}
