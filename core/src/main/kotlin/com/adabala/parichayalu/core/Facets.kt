package com.adabala.parichayalu.core

/** One thing chosen to filter by: Work is Plumber. */
data class Pick(val by: By, val title: String) { internal val key get() = Telugu.fold(title).trim() }

/**
 * What [people] can be narrowed by, read from their own details. Two picks of one kind widen (Plumber or Electrician);
 * picks of different kinds narrow (Plumber, in Kukatpally).
 */
class Facets(val people: List<Contact>) {
    data class Choice(val pick: Pick, val count: Int)
    private class Side(val part: Part) { val ids = part.people.map { it.id }.toSet(); val key = Telugu.fold(part.title).trim() }
    private val sides: Map<By, List<Side>> = KINDS.associateWith { by -> Splits.parts(people, by).filter { it.title.isNotEmpty() }.map(::Side) }

    /** Everyone who fits [picks], in the order they came. */
    fun fit(picks: Set<Pick>): List<Contact> = allowed(picks, null).let { ok -> if (ok.isEmpty()) people else people.filter { p -> ok.all { p.id in it } } }

    /** The choices of one kind, commonest first and always in that order, each with how many would be left. Those that would leave nobody are out, unless picked. */
    fun choices(by: By, picks: Set<Pick>): List<Choice> {
        val ok = allowed(picks, by); val on = picks.filter { it.by == by }.map { it.key }
        return sides.getValue(by).mapNotNull { s -> val n = if (ok.isEmpty()) s.ids.size else s.ids.count { id -> ok.all { id in it } }; if (n == 0 && s.key !in on) null else Choice(Pick(by, s.part.title), n) }
    }

    /** Whether filtering by this would tell anyone apart. */
    fun worth(by: By): Boolean = sides.getValue(by).let { s -> s.size > 1 || s.any { it.ids.size < people.size } }

    private fun allowed(picks: Set<Pick>, except: By?): List<Set<String>> = picks.filter { it.by != except }.groupBy { it.by }.map { (by, l) -> val keys = l.map { it.key }.toSet(); sides.getValue(by).filter { it.key in keys }.flatMap { it.ids }.toSet() }

    companion object { val KINDS = listOf(By.WORK, By.AREA, By.COMPANY, By.FAMILY) }
}

/** Groups named after a trade, such as Plumber or Tailors. */
object Trades {
    /** These are as often a circle of people (her teachers, the doctors in the family) as someone to hire. */
    private val CIRCLES = setOf("Teacher", "Tutor", "Doctor", "Dentist", "Nurse")
    private val known = OneLine.TRADES.filter { it !in CIRCLES }.associateBy(Telugu::fold)
    private fun trade(group: String): String? { val f = Telugu.fold(group).trim(); known[f]?.let { return it }; if (f.endsWith("s")) known[f.dropLast(1)]?.let { return it }
        return group.trim().takeIf { ' ' in it && known.containsKey(f.substringAfterLast(' ').let { w -> if (known.containsKey(w)) w else w.removeSuffix("s") }) } } // "Car mechanic" stays as it is

    /** Each trade group with the work it stands for. */
    fun groups(all: List<String>): Map<String, String> = all.filter { By.WORK !in Splits.usual(it) }.mapNotNull { g -> trade(g)?.let { g to it } }.toMap()
    /** The group they belong in: one that already divides by work, or "Services". */
    fun home(people: List<Contact>): String = people.flatMap { it.groups }.filter { By.WORK in Splits.usual(it) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "Services"

    /** Null when nothing should change. Someone whose work says something else stays put, or the trade would be lost. */
    fun move(c: Contact, trades: Map<String, String>, home: String): Contact? {
        val mine = c.groups.filter { it in trades }; if (mine.isEmpty()) return null
        val words = mine.map { trades.getValue(it) }.distinct(); val work = Telugu.fold(c.jobTitle)
        if (c.jobTitle.isNotBlank() && words.any { Telugu.fold(it) !in work }) return null
        return c.copy(groups = (c.groups - mine.toSet() + home).distinct(), jobTitle = c.jobTitle.ifBlank { words.joinToString(", ") })
    }
}
