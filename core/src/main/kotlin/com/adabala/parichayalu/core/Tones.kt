package com.adabala.parichayalu.core

/** A sound on this phone. [uri] means nothing on another phone, so tones are kept outside the book and its backups. */
data class Tone(val uri: String, val title: String)

/** Who rings with what. A person's own tone comes first, then the first of their groups that has one, A to Z. */
data class Tones(val people: Map<String, Tone> = emptyMap(), val groups: Map<String, Tone> = emptyMap()) {
    /** The tone for [c], and the group it comes from, if any. */
    fun of(c: Contact): Pair<Tone, String?>? = people[c.id]?.let { it to null } ?: c.groups.sorted().firstNotNullOfOrNull { g -> groups[g]?.let { it to g } }

    fun person(id: String, t: Tone?) = copy(people = if (t == null) people - id else people + (id to t))
    fun group(name: String, t: Tone?) = copy(groups = if (t == null) groups - name else groups + (name to t))
    fun renamed(old: String, new: String) = if (old == new) this else groups[old]?.let { copy(groups = groups - old + (new to (groups[new] ?: it))) } ?: this
    /** After a join, the kept person keeps a tone if any of them had one. */
    fun joined(main: String, others: List<String>) = (listOf(main) + others).firstNotNullOfOrNull { people[it] }.let { t -> copy(people = people - others.toSet() + (if (t == null) emptyMap() else mapOf(main to t))) }

    fun write(): String = (people.map { (k, t) -> listOf("p", k, t.uri, t.title) } + groups.map { (k, t) -> listOf("g", k, t.uri, t.title) }).joinToString("\n") { row -> row.joinToString("\t") { it.replace(Regex("[\\t\\n\\r]"), " ") } }

    /** What to write on the phone's contact: the tone to set, which of them is ours, and what was there before us. */
    data class Change(val set: String, val ours: String, val before: String)

    companion object {
        /** [want] is what the book asks for, [now] what the phone has, [ours] what we last set. Null when nothing needs doing. */
        fun next(want: String, now: String, ours: String, before: String): Change? = when {
            want.isNotEmpty() -> if (now == want && ours == want) null else Change(want, want, if (ours.isNotEmpty() && now == ours) before else if (now == want) "" else now)
            ours.isEmpty() -> null
            else -> Change(if (now == ours) before else now, "", "") // changed elsewhere since: leave it
        }

        fun read(s: String): Tones {
            val rows = s.lines().map { it.split('\t') }.filter { it.size == 4 }
            fun map(kind: String) = rows.filter { it[0] == kind }.associate { it[1] to Tone(it[2], it[3]) }
            return Tones(map("p"), map("g"))
        }
    }
}
