package com.adabala.parichayalu.core

/** One person's entry in one account on the phone, such as Google. Android shows several cards for one person as a single contact. */
data class Card(val raw: Long, val account: String, val name: String, val phones: List<String>, val emails: List<String>, val contact: Long = 0)

/** What this book would change on a [card]: its name, and numbers it doesn't have. */
data class CardEdit(val card: Card, val who: Contact, val name: String?, val numbers: List<String>)

/** This book leads. It works out which card is whose, and what a card would need to match the book. It never removes anything from one. */
object Accounts {
    /** [sure] when the names have something in common as well. */
    data class Owner(val who: Contact, val sure: Boolean)

    private fun words(s: String) = Telugu.fold(s).split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.length > 1 }.toSet()

    fun owners(people: List<Contact>, cards: List<Card>, phones: Phones = Phones()): Map<Long, Owner> {
        val by = HashMap<String, LinkedHashSet<Contact>>(); val names = HashMap<String, Set<String>>(); val has = HashMap<String, Set<String>>()
        people.forEach { p ->
            val keys = keys(p.phones.map { it.value }, p.emails.map { it.value }, phones); has[p.id] = keys; names[p.id] = words((listOf(p.label, p.name.full) + p.nicknames).joinToString(" "))
            keys.forEach { by.getOrPut(it) { LinkedHashSet() } += p }
        }
        val out = HashMap<Long, Owner>()
        for (c in cards) {
            val keys = keys(c.phones, c.emails, phones); if (keys.isEmpty()) continue
            val who = keys.flatMap { by[it].orEmpty() }.distinctBy { it.id }; if (who.isEmpty()) continue
            val w = words(c.name); val alike = who.filter { p -> names.getValue(p.id).any { it in w } }
            // a number several people have goes by name; a different name altogether counts only when the card holds nothing else
            alike.singleOrNull()?.let { out[c.raw] = Owner(it, true) } ?: who.singleOrNull()?.let { p -> if (has.getValue(p.id).containsAll(keys)) out[c.raw] = Owner(p, false) }
        }
        return out
    }
    private fun keys(numbers: List<String>, emails: List<String>, phones: Phones) = (numbers.map(phones::normalize).filter { it.length >= 7 } + emails.map { it.trim().lowercase() }.filter { '@' in it }).toSet()

    /** What to change on the cards of one account. People set to Nothing, lapsed or archived are left as they are there. */
    fun plan(people: List<Contact>, cards: List<Card>, today: String, phones: Phones = Phones()): List<CardEdit> {
        val owners = owners(people, cards, phones); val given = HashSet<String>()
        val there = cards.groupBy { owners[it.raw]?.who?.id }.mapValues { (_, l) -> l.flatMap { it.phones }.map(phones::normalize).toSet() }
        return cards.mapNotNull { c ->
            val o = owners[c.raw]?.takeIf { it.sure && !it.who.archived } ?: return@mapNotNull null; val seen = Publisher.view(o.who, today, phones) ?: return@mapNotNull null
            val name = seen.name.takeIf { n -> n != c.name.trim() && n.any(Char::isLetter) }
            val numbers = if (given.add(o.who.id)) seen.phones.map { it.value }.filter { phones.normalize(it) !in there[o.who.id].orEmpty() } else emptyList()
            if (name == null && numbers.isEmpty()) null else CardEdit(c, o.who, name, numbers)
        }.sortedBy { Telugu.sortKey(it.who.label) }
    }

    /**
     * Our own cards that Android keeps apart from another card of the same person, as (ours, theirs). While they are apart, an app may show either name.
     * A contact that already holds another of our people is left alone, so two people never become one.
     */
    fun apart(ours: Map<String, Card>, owners: Map<Long, Owner>, others: List<Card>): List<Pair<Long, Long>> {
        val holds = ours.entries.groupBy({ it.value.contact }, { it.key })
        return others.mapNotNull { c -> val id = owners[c.raw]?.who?.id ?: return@mapNotNull null; val mine = ours[id] ?: return@mapNotNull null
            if (mine.contact == c.contact || holds[c.contact].orEmpty().any { it != id }) null else mine.raw to c.raw }
    }
}
