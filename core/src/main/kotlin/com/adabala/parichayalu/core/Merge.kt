package com.adabala.parichayalu.core

enum class Match { LIKELY, POSSIBLE }

/** [LIKELY][Match.LIKELY]: same number or email and a matching name. [POSSIBLE][Match.POSSIBLE]: only one of the two; ask the user. */
data class Duplicate(val ids: List<String>, val match: Match, val reason: String)

/** What a merge would do. [conflicts] lists details that differed and where the second value was kept. */
data class MergePreview(val result: Contact, val mergedIds: List<String>, val conflicts: List<String>)

/** Whether another name for someone says anything new. "Acme: Varma Arjun" doesn't, for a Varma Arjun in the group Acme. "Ajju" does, and so does the name in other letters. */
object Nicks {
    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }
    fun worth(c: Contact, nick: String): Boolean {
        val known = words((listOf(c.displayName, c.name.full, c.company, c.jobTitle, c.area) + c.groups + c.pastCompanies).joinToString(" ")).toSet()
        return words(nick).any { it !in known }
    }
}

class Merger(private val phones: Phones = Phones()) {
    /**
     * Whose name and place stay when [people] become one: whoever has been in the book longest, as theirs is the name that has been looked after.
     * A copy that came in later must not bring an old name back. [born] is each person's first change; without one they came before the history began.
     */
    fun lead(people: List<Contact>, born: Map<String, Long>): Contact = people.minWith(compareBy({ unnamed(it) }, { born[it.id] ?: 0 }, { p -> -(p.label.length + p.phones.size * 5 + p.emails.size * 5 + if (p.photo != null) 20 else 0) }))

    private fun words(c: Contact): Set<String> = c.label.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()

    private fun namesAgree(a: Contact, b: Contact): Boolean {
        val x = words(a); val y = words(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x.containsAll(y) || y.containsAll(x))
    }

    private fun unnamed(c: Contact) = c.copy(phones = emptyList(), emails = emptyList()).label.isBlank()

    fun findDuplicates(contacts: List<Contact>): List<Duplicate> {
        val byId = contacts.associateBy { it.id }
        val parent = HashMap<String, String>()
        fun root(x: String): String { var r = x; while (parent.getOrDefault(r, r) != r) r = parent.getValue(r); return r }
        val possible = LinkedHashMap<Set<String>, String>()
        val reasons = HashMap<String, String>()

        fun compare(ids: List<String>, reason: String) {
            for (i in ids.indices) for (j in i + 1 until ids.size) {
                val a = byId.getValue(ids[i]); val b = byId.getValue(ids[j])
                if (namesAgree(a, b) || unnamed(a) || unnamed(b)) {
                    val ra = root(a.id); val rb = root(b.id)
                    if (ra != rb) parent[rb] = ra
                    reasons.putIfAbsent(a.id, reason); reasons.putIfAbsent(b.id, reason)
                } else possible.putIfAbsent(setOf(a.id, b.id), "$reason, different names")
            }
        }
        fun index(key: (Contact) -> List<String>): Collection<List<String>> {
            val map = LinkedHashMap<String, LinkedHashSet<String>>()
            contacts.forEach { c -> key(c).filter { it.isNotEmpty() }.forEach { map.getOrPut(it) { LinkedHashSet() } += c.id } }
            return map.values.filter { it.size in 2..MAX_SHARED }.map { it.toList() }
        }
        index { c -> c.phones.map { phones.normalize(it.value) }.filter { it.length >= 7 } }.forEach { compare(it, "Same number") }
        index { c -> c.emails.map { it.value.trim().lowercase() } }.forEach { compare(it, "Same email") }
        index { c -> if (unnamed(c)) emptyList() else listOf(words(c).sorted().joinToString(" ")) }.forEach { ids ->
            for (i in ids.indices) for (j in i + 1 until ids.size) possible.putIfAbsent(setOf(ids[i], ids[j]), "Same name")
        }
        val likely = contacts.groupBy { root(it.id) }.values.filter { it.size > 1 }
            .map { g -> Duplicate(g.map { it.id }, Match.LIKELY, g.firstNotNullOf { reasons[it.id] }) }
        return likely + possible.filterKeys { k -> k.map(::root).distinct().size > 1 }.map { Duplicate(it.key.toList(), Match.POSSIBLE, it.value) }
    }

    /** Merges [others] into [main]. Nothing is thrown away: a value that loses its place moves to a nickname, date or note. */
    fun preview(main: Contact, others: List<Contact>): MergePreview {
        val conflicts = ArrayList<String>()
        var m = main
        for (o in others) {
            val notes = ArrayList<String>()
            fun pick(field: String, a: String, b: String): String {
                if (a.isNotEmpty() && b.isNotEmpty() && !a.equals(b, true)) {
                    conflicts += "$field: kept \"$a\", moved \"$b\" to notes"; notes += "$field: $b"
                }
                return a.ifEmpty { b }
            }
            val nicknames = ArrayList(m.nicknames + o.nicknames)
            val oldName = m.name.full; val newName = o.name.full
            var name = m.name
            var display = m.displayName
            if (oldName.isEmpty() && display.isEmpty()) { name = o.name; display = o.displayName }
            else {
                for (n in listOf(newName, o.displayName)) if (n.isNotEmpty() && !n.equals(oldName, true) && !n.equals(display, true)) {
                    conflicts += "Name: kept \"${m.label}\", added \"$n\" as a nickname"; nicknames += n
                }
            }
            val dates = ArrayList(m.dates)
            for (d in o.dates) if (dates.none { it.value == d.value && it.label == d.label }) {
                if (d.label == "birthday" && dates.any { it.label == "birthday" }) {
                    conflicts += "Birthday: kept ${dates.first { it.label == "birthday" }.value}, added ${d.value} as another date"
                    dates += d.copy(label = "other birthday")
                } else dates += d
            }
            val company = pick("Company", m.company, o.company)
            val sameCompany = company.equals(o.company, true) || o.company.isEmpty()
            if (m.photo != null && o.photo != null && m.photo != o.photo) conflicts += "Photo: kept the first one"
            m = m.copy(
                name = name, displayName = display, nicknames = nicknames.distinctBy { it.lowercase() },
                phones = union(m.phones, o.phones) { phones.normalize(it) },
                emails = union(m.emails, o.emails) { it.trim().lowercase() },
                websites = union(m.websites, o.websites) { it.trim().trimEnd('/').lowercase() },
                ims = union(m.ims, o.ims) { it.trim().lowercase() },
                addresses = (m.addresses + o.addresses).distinctBy { it.copy(label = "").toString().lowercase() },
                company = company,
                departments = if (m.departments.isEmpty() && sameCompany) o.departments
                    else m.departments.also { if (o.departments.isNotEmpty() && o.departments != it) pick("Department", it.joinToString(" / ").ifEmpty { "(none)" }, o.departments.joinToString(" / ")) },
                jobTitle = pick("Job title", m.jobTitle, o.jobTitle),
                dates = dates,
                groups = (m.groups + o.groups).distinct(),
                relations = (m.relations + o.relations).distinct(),
                photo = m.photo ?: o.photo,
                starred = m.starred || o.starred,
                ringtone = pick("Ringtone", m.ringtone, o.ringtone),
                privacy = minOf(m.privacy, o.privacy), // the more private setting always wins
                expiresOn = if (m.expiresOn.isEmpty() || o.expiresOn.isEmpty()) "" else maxOf(m.expiresOn, o.expiresOn),
                notes = (m.notes + o.notes + notes).distinct(),
                extras = (m.extras + o.extras).distinct(),
            )
        }
        val ids = others.map { it.id }.toSet() + main.id
        val typed = (listOf(main) + others).flatMap { it.nicknames }.toSet(); val whole = m // names left over from joining go if they say nothing new
        m = m.copy(nicknames = m.nicknames.filter { it in typed || Nicks.worth(whole, it) }, relations = m.relations.filterNot { it.targetId in ids }) // no relation to oneself
        return MergePreview(m.tidy(), others.map { it.id }, conflicts)
    }

    /** Everything the person can decide when joining [people]. One value is right for a [single]; the rest can all stay. */
    data class Choice(val field: String, val options: List<String>)
    data class Choices(val names: List<Contact>, val photos: List<Contact>, val singles: List<Choice>, val many: List<Choice>)
    /** What they decided. A field that is missing keeps the usual rule. */
    data class Picks(val name: String? = null, val photo: String? = null, val single: Map<String, String> = emptyMap(), val dropped: Map<String, Set<String>> = emptyMap(), val otherNames: Boolean = true)

    fun choices(people: List<Contact>): Choices {
        val all = preview(people.first(), people.drop(1)).result
        fun single(field: String, read: (Contact) -> String) = Choice(field, people.map(read).filter { it.isNotEmpty() }.distinctBy { it.lowercase() })
        fun places(c: Contact) = c.addresses.map(::line)
        return Choices(people.filter { it.label.isNotBlank() }.distinctBy { it.label }, people.filter { it.photo != null }.distinctBy { it.photo },
            listOf(single("Company") { it.company }, single("Work") { it.jobTitle }, single("Birthday") { c -> c.dates.firstOrNull { it.label == "birthday" }?.value.orEmpty() }).filter { it.options.size > 1 },
            listOf(Choice("Numbers", all.phones.map { it.value }), Choice("Emails", all.emails.map { it.value }), Choice("Addresses", places(all)), Choice("Groups", all.groups), Choice("Notes", people.flatMap { it.notes }.distinct())).filter { it.options.isNotEmpty() })
    }
    private fun line(a: Address) = listOf(a.poBox, a.extended, a.street, a.city, a.region, a.postcode, a.country).filter { it.isNotEmpty() }.joinToString(", ")

    /** One person made from [people] the way [p] says. [people] starts with the one whose place in the book is kept. */
    fun combine(people: List<Contact>, p: Picks): Contact {
        val all = preview(people.first(), people.drop(1)).result
        fun off(field: String, v: String) = v in p.dropped[field].orEmpty()
        fun one(field: String, read: (Contact) -> String) = p.single[field] ?: people.map(read).firstOrNull { it.isNotEmpty() }.orEmpty()
        val named = people.firstOrNull { it.id == p.name } ?: people.firstOrNull { it.name.full.isNotEmpty() || it.displayName.isNotEmpty() } ?: people.first()
        val nicknames = people.flatMap { it.nicknames } + if (p.otherNames) people.map { it.name.full.ifEmpty { it.displayName } } else emptyList()
        val born = one("Birthday") { c -> c.dates.firstOrNull { it.label == "birthday" }?.value.orEmpty() }
        val typed = people.flatMap { it.nicknames }.toSet(); val whole = all.copy(name = named.name, displayName = named.displayName)
        return all.copy(name = named.name, displayName = named.displayName, nicknames = nicknames.filter { it.isNotEmpty() && (it in typed || Nicks.worth(whole, it)) && !it.equals(named.label, true) && !it.equals(named.name.full, true) }.distinctBy { it.lowercase() },
            photo = people.firstOrNull { it.id == p.photo }?.photo ?: all.photo, company = one("Company") { it.company }, jobTitle = one("Work") { it.jobTitle },
            dates = (if (born.isEmpty()) emptyList() else listOf(Entry(born, "birthday"))) + people.flatMap { it.dates }.filter { it.label != "birthday" }.distinct(),
            phones = all.phones.filter { !off("Numbers", it.value) }, emails = all.emails.filter { !off("Emails", it.value) }, addresses = all.addresses.filter { !off("Addresses", line(it)) },
            groups = all.groups.filter { !off("Groups", it) }, notes = people.flatMap { it.notes }.distinct().filter { !off("Notes", it) }).tidy()
    }

    private fun union(a: List<Entry>, b: List<Entry>, key: (String) -> String): List<Entry> {
        val out = LinkedHashMap<String, Entry>()
        for (e in a + b.map { it.copy(primary = it.primary && a.none { x -> x.primary }) }) {
            val k = key(e.value).ifEmpty { e.value }
            out[k] = out[k]?.let { if (it.label.isEmpty()) it.copy(label = e.label) else it } ?: e
        }
        return out.values.toList()
    }

    private companion object { const val MAX_SHARED = 25 } // an office switchboard is not evidence of a duplicate
}
