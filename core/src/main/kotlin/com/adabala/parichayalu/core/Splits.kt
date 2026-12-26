package com.adabala.parichayalu.core

/** What a group can divide itself by. */
enum class By(val title: String, val empty: String) { COMPANY("Company", "No company yet"), FAMILY("Family name", "No family name yet"), WORK("Work", "No work yet"), AREA("Area", "No area yet"), NONE("Nothing", "") }

/** Part of a group. An empty [title] holds those whose detail isn't filled in. */
data class Part(val title: String, val people: List<Contact>)

private const val PAST = "X-PAST-ORG"
private const val FOLLOW = "X-FOLLOW-UP"
private val TIMED = Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2} ")
private fun hide(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n")
private fun show(s: String) = Regex("\\\\(.)").replace(s) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] }

/** Companies someone has left. They stay findable, and stay among those colleagues. */
val Contact.pastCompanies: List<String> get() = extras.filter { it.name == PAST }.map { show(it.value) }
fun Contact.withPast(list: List<String>) = copy(extras = extras.filter { it.name != PAST } + list.map { it.trim() }.filter { it.isNotEmpty() }.distinct().map { RawProperty(PAST, emptyList(), hide(it)) })

/** Something to do about someone, on a day, and at a time (15:45) if one was given. */
data class FollowUp(val on: String, val what: String, val at: String = "") {
    /** When it falls due, or null if the day can't be read. */
    fun moment(): java.time.LocalDateTime? = runCatching { java.time.LocalDate.parse(on).atTime(java.time.LocalTime.parse(at)) }.getOrNull()
}
val Contact.followUps: List<FollowUp> get() = extras.filter { it.name == FOLLOW && it.value.length > 10 }.map { val timed = TIMED.matches(it.value.take(17)); FollowUp(it.value.take(10), show(it.value.drop(if (timed) 17 else 11)), if (timed) it.value.substring(11, 16) else "") }
fun Contact.withFollowUps(list: List<FollowUp>) = copy(extras = extras.filter { it.name != FOLLOW } + list.map { RawProperty(FOLLOW, emptyList(), it.on + (if (it.at.isEmpty()) "" else "T" + it.at) + " " + hide(it.what)) })

/** Where someone is, as you'd say it: the area if it's known, otherwise the city. */
val Contact.area: String get() = addresses.firstOrNull()?.let { it.extended.ifEmpty { it.city } }.orEmpty()

/** Groups that divide themselves, from details already on each person. Nothing is filed, so there is nothing to keep tidy. */
object Splits {
    /** A sensible start for common groups. The person can choose otherwise. */
    fun usual(group: String): List<By> {
        val g = Telugu.fold(group)
        fun any(vararg w: String) = w.any { Telugu.fold(it) in g }
        return when {
            any("colleague", "office", "coworker", "work") -> listOf(By.COMPANY)
            any("relative", "family", "bandhu", "cousin", "kutumb") -> listOf(By.FAMILY)
            any("helper", "service", "repair", "vendor") -> listOf(By.WORK, By.AREA)
            else -> emptyList()
        }
    }

    private fun titles(c: Contact, by: By): List<String> = when (by) {
        By.COMPANY -> listOf(c.company) + c.pastCompanies
        By.FAMILY -> listOf(c.name.family)
        By.WORK -> listOf(c.jobTitle)
        By.AREA -> listOf(c.area)
        By.NONE -> emptyList()
    }.filter { it.isNotBlank() }

    /** Spellings that differ only in capitals, script or habit (Reddy, రెడ్డి) count as one. The commonest is shown. */
    fun parts(people: List<Contact>, by: By): List<Part> {
        if (by == By.NONE) return emptyList()
        val found = LinkedHashMap<String, MutableList<Pair<String, Contact>>>(); val rest = ArrayList<Contact>()
        for (c in people) { val t = titles(c, by).distinctBy(Telugu::fold); if (t.isEmpty()) rest += c; t.forEach { found.getOrPut(Telugu.fold(it).trim()) { ArrayList() } += it.trim() to c } }
        val out = found.values.map { l -> Part(l.groupingBy { it.first }.eachCount().maxBy { it.value }.key, l.map { it.second }) }.sortedWith(compareByDescending<Part> { it.people.size }.thenBy { Telugu.sortKey(it.title) })
        return if (out.isEmpty()) emptyList() else if (rest.isEmpty()) out else out + Part("", rest)
    }
}
