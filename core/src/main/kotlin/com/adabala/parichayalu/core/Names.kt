package com.adabala.parichayalu.core

/** Keeps the five parts of a name from saying the same thing. Copies from other apps often have "Dr" and a middle name set apart, and the whole name in the first box as well. */
object Names {
    private fun words(s: String) = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
    private fun key(w: String) = w.lowercase().trim('.', ',', '(', ')')
    /** An initial may well be there twice, as in "K K Reddy". */
    private fun counts(w: String) = key(w).length > 1

    /** The title stays in its own place, so does the family name, and a middle name that is already in the name goes. */
    fun settle(n: Name): Name {
        val title = words(n.prefix); val family = words(n.family); var given = words(n.given)
        while (title.isNotEmpty() && given.size > title.size && title.indices.all { key(title[it]) == key(given[it]) }) given = given.drop(title.size)
        if (family.any(::counts) && given.size > family.size && family.indices.all { key(family[it]) == key(given[given.size - family.size + it]) }) given = given.dropLast(family.size)
        val said = (title + given + family).filter(::counts).map(::key).toSet()
        val middle = words(n.middle).filter { key(it) !in said }
        return if (given == words(n.given) && middle == words(n.middle)) n else n.copy(given = given.joinToString(" "), middle = middle.joinToString(" "))
    }

    private fun once(l: List<String>, seen: HashSet<String>) = l.filter { !counts(it) || seen.add(key(it)) }

    /** The person without words said twice in the name that is shown, or null when there are none. */
    fun once(c: Contact): Contact? {
        if (c.displayName.isNotBlank()) { val w = words(c.displayName); val o = once(w, HashSet()); return if (o.size == w.size) null else c.copy(displayName = o.joinToString(" "), name = parts(c.name)) }
        return parts(c.name).takeIf { it != c.name }?.let { c.copy(name = it) }
    }
    private fun parts(n: Name): Name {
        val s = settle(n); val seen = HashSet<String>(); val was = listOf(s.prefix, s.given, s.middle, s.family, s.suffix).map(::words); val now = was.map { once(it, seen) }
        if (was == now) return s
        val l = now.map { it.joinToString(" ") }; return Name(l[0], l[1], l[2], l[3], l[4]).let { if (it.given.isEmpty() && it.family.isNotEmpty()) it.copy(given = it.family, family = "") else it }
    }
}
