package com.adabala.parichayalu.core

/** One number or email that sits on people with different names: a reception desk, a family phone, or someone's old number. */
data class Shared(val value: String, val shown: String, val email: Boolean, val people: List<Contact>) {
    val key get() = value + " " + people.map { it.id }.sorted().hashCode()
    /** The company most of them have, if most of them have one. */
    val company: String get() = people.map { it.company.trim() }.filter { it.isNotEmpty() }.groupBy(Telugu::fold).values.maxByOrNull { it.size }?.takeIf { it.size * 2 >= people.size && it.size > 1 }?.first().orEmpty()
    val family: String get() = people.map { it.name.family.trim() }.filter { it.length > 1 }.groupBy(Telugu::fold).values.maxByOrNull { it.size }?.takeIf { it.size * 2 >= people.size && it.size > 1 }?.first().orEmpty()
    /** Many people, or colleagues: more likely a desk than a person. */
    val desk get() = company.isNotEmpty() && family.isEmpty() || people.size > 5
    /** Who would be left with no way to reach them if it were taken off everyone. */
    val stranded get() = people.filter { c -> without(c).let { it.phones.isEmpty() && it.emails.isEmpty() } }

    private val phones = Phones()
    private fun holds(e: Entry) = if (email) e.value.trim().equals(value, true) else phones.normalize(e.value) == value
    fun without(c: Contact) = if (email) c.copy(emails = c.emails.filterNot(::holds)) else c.copy(phones = c.phones.filterNot(::holds))

    fun deskName() = if (company.isEmpty()) "Office reception" else "$company reception"
    fun groupName() = if (family.isNotEmpty()) "$family family" else names(people)

    /** A contact for the desk, and everyone without the number but with a link to it, so nothing is lost. */
    fun toDesk(name: String): List<Contact> {
        val desk = Contact(name = Name(given = name), company = company, phones = if (email) emptyList() else listOf(Entry(shown, "work", true)), emails = if (email) listOf(Entry(value, "work")) else emptyList())
        return listOf(desk) + people.map { without(it).copy(relations = it.relations + Relation(name, "office", desk.id)) }
    }
    /** Everyone but [owner] without it. */
    fun toOwner(owner: String): List<Contact> = people.filter { it.id != owner }.map(::without)

    companion object {
        private fun words(c: Contact) = Telugu.fold(c.label).split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
        private fun agree(a: Set<String>, b: Set<String>) = a.isNotEmpty() && b.isNotEmpty() && (a.containsAll(b) || b.containsAll(a))
        /** "Anu", "Anu or Ravi", "Anu or 6 others". Entries for the same person count once, under the fuller name. */
        fun distinct(people: List<Contact>): List<Contact> {
            val out = ArrayList<Contact>()
            for (c in people.sortedByDescending { words(it).size }) if (out.none { agree(words(it), words(c)) }) out += c
            return people.filter { it in out }
        }
        fun names(people: List<Contact>, or: String = "and"): String { val l = distinct(people).map { it.name.given.ifEmpty { it.label } }; return when (l.size) { 0 -> ""; 1 -> distinct(people)[0].label; 2 -> "${l[0]} $or ${l[1]}"; else -> "${l[0]} $or ${l.size - 1} others" } }

        /** Who a call from [number] could be. Someone in use wins over someone archived with the same number. */
        fun callers(people: List<Contact>, number: String, phones: Phones = Phones()): List<Contact> {
            val full = phones.normalize(number); if (full.isEmpty()) return emptyList()
            val all = people.filter { p -> p.phones.any { phones.normalize(it.value) == full } }
            return distinct(all.filter { !it.archived }.ifEmpty { all })
        }

        /** [settled] are keys the person has already answered. The most crowded comes first. */
        fun find(people: List<Contact>, phones: Phones = Phones(), settled: Set<String> = emptySet()): List<Shared> {
            fun group(email: Boolean, of: (Contact) -> List<Pair<String, String>>): List<Shared> {
                val by = LinkedHashMap<String, LinkedHashMap<String, Contact>>(); val shown = HashMap<String, String>()
                people.forEach { c -> of(c).forEach { (k, raw) -> by.getOrPut(k) { LinkedHashMap() }[c.id] = c; shown.putIfAbsent(k, raw) } }
                return by.entries.filter { it.value.size > 1 }.map { Shared(it.key, shown.getValue(it.key), email, it.value.values.toList()) }.filter { s -> distinct(s.people.filter { words(it.copy(phones = emptyList(), emails = emptyList())).isNotEmpty() }).size > 1 && s.key !in settled }
            }
            return (group(false) { c -> c.phones.map { phones.normalize(it.value) to it.value }.filter { it.first.length >= 7 } } + group(true) { c -> c.emails.map { it.value.trim().lowercase() to it.value.trim() } }).sortedByDescending { it.people.size }
        }
    }
}

/** What other apps on the phone know that this book doesn't. */
object Elsewhere {
    /** Someone as another app has them. */
    data class Other(val name: String, val phones: List<String>, val emails: List<String>)

    /**
     * Which of [others] are already here. An app's own id for someone changes when Android joins entries, so it can't be relied on:
     * they are the same person if a number or email matches and the names agree, or if there is only a name and it is here.
     */
    fun here(people: List<Contact>, others: List<Other>, phones: Phones = Phones()): List<Boolean> {
        fun words(s: String) = Telugu.fold(s).split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
        val by = HashMap<String, MutableList<Set<String>>>(); val names = HashSet<Set<String>>()
        people.forEach { c -> val w = words(c.label); names += w; (c.phones.map { phones.normalize(it.value) } + c.emails.map { it.value.trim().lowercase() }).filter { it.isNotEmpty() }.forEach { by.getOrPut(it) { ArrayList() } += w } }
        return others.map { o ->
            val w = words(o.name); val keys = o.phones.map(phones::normalize) + o.emails.map { it.trim().lowercase() }
            if (keys.isEmpty()) w.isNotEmpty() && w in names else keys.any { k -> by[k].orEmpty().any { x -> w.isEmpty() || x.isEmpty() || x.containsAll(w) || w.containsAll(x) } }
        }
    }

    /** Numbers and emails that are on [with] and not on [without], in the form [additions] is told to leave out. */
    fun refused(with: Contact, without: Contact, phones: Phones = Phones()): Set<String> {
        fun all(c: Contact) = (c.phones.map { phones.normalize(it.value) } + c.emails.map { it.value.trim().lowercase() }).filter { it.isNotEmpty() }.toSet()
        return (all(with) - all(without)).map { "${with.id}|$it" }.toSet()
    }

    /** Only ever adds. [no] holds what the person has already said no to, or deleted here themselves. A number that is already on anyone here is left alone, so what was sorted out stays sorted out. */
    fun additions(people: List<Contact>, others: List<Other>, phones: Phones = Phones(), no: Set<String> = emptySet()): List<Edit> {
        val numbers = HashMap<String, MutableSet<String>>(); val mails = HashMap<String, MutableSet<String>>(); val names = HashMap<String, MutableList<Contact>>()
        fun words(s: String) = Telugu.fold(s).split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }
        people.forEach { c -> c.phones.forEach { numbers.getOrPut(phones.normalize(it.value)) { HashSet() } += c.id }; c.emails.forEach { mails.getOrPut(it.value.trim().lowercase()) { HashSet() } += c.id }; names.getOrPut(words(c.label).sorted().joinToString(" ")) { ArrayList() } += c }
        val byId = people.associateBy { it.id }; val twice = others.groupingBy { words(it.name).sorted().joinToString(" ") }.eachCount(); val now = HashMap<String, Contact>()
        for (o in others) {
            val w = words(o.name); if (w.isEmpty()) continue
            val shares = (o.phones.flatMap { numbers[phones.normalize(it)].orEmpty() } + o.emails.flatMap { mails[it.trim().lowercase()].orEmpty() }).distinct().filter { id -> words(byId.getValue(id).label).let { x -> x.isNotEmpty() && (x.containsAll(w) || w.containsAll(x)) } }
            val key = w.sorted().joinToString(" ")
            val id = shares.singleOrNull() ?: if (shares.isEmpty() && w.size > 1 && twice[key] == 1) names[key]?.singleOrNull()?.id else null
            val c = now[id ?: continue] ?: byId.getValue(id)
            val p = o.phones.filter { phones.normalize(it).let { n -> n.length >= 7 && n !in numbers && "$id|$n" !in no } }.distinctBy(phones::normalize); val e = o.emails.map { it.trim() }.filter { '@' in it && it.lowercase() !in mails && "$id|${it.lowercase()}" !in no }.distinctBy { it.lowercase() }
            if (p.isEmpty() && e.isEmpty()) continue
            p.forEach { numbers.getOrPut(phones.normalize(it)) { HashSet() } += id }; e.forEach { mails.getOrPut(it.lowercase()) { HashSet() } += id }
            now[id] = c.copy(phones = c.phones + p.map { Entry(it, "") }, emails = c.emails + e.map { Entry(it, "") })
        }
        return now.mapNotNull { (id, c) -> edit(byId.getValue(id), c) }.sortedBy { Telugu.sortKey(it.before.label) }
    }
}
