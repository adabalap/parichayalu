package com.adabala.parichayalu.core

/** One row of Android's contact details table: its type and its numbered columns ([data] starts at DATA1). */
data class PhoneRow(val mime: String, val data: List<String?>, val primary: Boolean = false) {
    operator fun get(n: Int): String = data.getOrNull(n - 1)?.trim().orEmpty()
}

/**
 * Turns Android's rows into a contact. Each row is handled on its own, so an odd one costs a detail and never the person.
 * The same person saved in several accounts arrives as one long list; repeats are folded together.
 */
object PhoneRows {
    private const val P = "vnd.android.cursor.item/"
    private val PHONES = mapOf("1" to "home", "2" to "mobile", "3" to "work", "4" to "work fax", "5" to "home fax", "6" to "pager", "7" to "other", "8" to "callback", "9" to "car",
        "10" to "main", "11" to "isdn", "12" to "main", "13" to "other fax", "14" to "radio", "15" to "telex", "16" to "tty", "17" to "work mobile", "18" to "work pager", "19" to "assistant", "20" to "mms")
    private val EMAILS = mapOf("1" to "home", "2" to "work", "3" to "other", "4" to "mobile")
    private val PLACES = mapOf("1" to "home", "2" to "work", "3" to "other")
    private val EVENTS = mapOf("1" to "anniversary", "2" to "other", "3" to "birthday")
    private val CHATS = mapOf("0" to "aim", "1" to "msn", "2" to "yahoo", "3" to "skype", "4" to "qq", "5" to "google talk", "6" to "icq", "7" to "jabber")
    private val RELATIONS = listOf("", "assistant", "brother", "child", "domestic partner", "father", "friend", "manager", "mother", "parent", "partner", "referred by", "relative", "sister", "spouse")
    private val DATE = Regex("(\\d{4})[-/.]?(\\d{1,2})[-/.]?(\\d{1,2})(?:[T ].*)?")
    private val SHORT = Regex("--(\\d{1,2})-?(\\d{1,2})(?:[T ].*)?")

    private fun date(s: String): String {
        SHORT.matchEntire(s)?.destructured?.let { (m, d) -> return "--${m.padStart(2, '0')}-${d.padStart(2, '0')}" }
        DATE.matchEntire(s)?.destructured?.let { (y, m, d) -> return "$y-${m.padStart(2, '0')}-${d.padStart(2, '0')}" }
        return s // kept as a note by tidy()
    }

    /** [groups] maps the phone's group ids to names. [skipped] is told the type of each row that could not be used. */
    fun toContact(shownName: String, rows: List<PhoneRow>, groups: Map<String, String> = emptyMap(), phones: Phones = Phones(), skipped: (String) -> Unit = {}): Contact {
        var c = Contact()
        val names = ArrayList<Name>()
        for (r in rows.sortedByDescending { it.primary }) try {
            fun label(known: Map<String, String>) = if (r[2] == "0" || r[2] == "") r[3] else known[r[2]].orEmpty()
            when (r.mime.removePrefix(P)) {
                "name" -> Name(r[4], r[2], r[5], r[3], r[6]).let { if (it.full.isNotEmpty()) names += it else if (r[1].isNotEmpty()) names += Name(given = r[1]) }
                "phone_v2" -> if (r[1].isNotEmpty()) c = c.copy(phones = c.phones + Entry(r[1], label(PHONES), r.primary))
                "email_v2" -> if (r[1].isNotEmpty()) c = c.copy(emails = c.emails + Entry(r[1], label(EMAILS), r.primary))
                "postal-address_v2" -> {
                    val a = Address(listOf(r[4], r[6]).filter { it.isNotEmpty() }.joinToString("\n"), "", r[5], r[7], r[8], r[9], r[10], label(PLACES))
                    val filled = if (a.isEmpty) a.copy(street = r[1]) else a
                    if (!filled.isEmpty) c = c.copy(addresses = c.addresses + filled)
                }
                "organization" -> {
                    if (c.company.isEmpty()) c = c.copy(company = r[1])
                    if (c.jobTitle.isEmpty()) c = c.copy(jobTitle = r[4])
                    if (c.departments.isEmpty() && r[5].isNotEmpty()) c = c.copy(departments = listOf(r[5]))
                }
                "contact_event" -> if (r[1].isNotEmpty()) c = c.copy(dates = c.dates + Entry(date(r[1]), label(EVENTS).ifEmpty { "other" }))
                "note" -> if (r[1].isNotEmpty()) c = c.copy(notes = c.notes + r[1])
                "nickname" -> if (r[1].isNotEmpty()) c = c.copy(nicknames = c.nicknames + r[1])
                "website" -> if (r[1].isNotEmpty()) c = c.copy(websites = c.websites + Entry(r[1]))
                "im" -> if (r[1].isNotEmpty()) c = c.copy(ims = c.ims + Entry(r[1], if (r[5] == "-1") r[6] else CHATS[r[5]].orEmpty()))
                "sip_address" -> if (r[1].isNotEmpty()) c = c.copy(ims = c.ims + Entry(r[1], "sip"))
                "relation" -> if (r[1].isNotEmpty()) c = c.copy(relations = c.relations + Relation(r[1], if (r[2] == "0" || r[2] == "") r[3] else RELATIONS.getOrElse(r[2].toIntOrNull() ?: 0) { "" }))
                "group_membership" -> groups[r[1]]?.let { c = c.copy(groups = c.groups + it) }
                "photo", "identity" -> Unit
                else -> skipped(r.mime) // WhatsApp and others keep their own private rows here
            }
        } catch (_: Exception) { skipped(r.mime) }

        val name = names.firstOrNull() ?: Name()
        // The phone shows a number or email as the name when there is none. That isn't a name.
        val shown = shownName.trim().takeIf { s -> names.isEmpty() && s.isNotEmpty() && c.phones.none { it.value == s || phones.same(it.value, s) } && c.emails.none { it.value.equals(s, true) } }.orEmpty()
        return c.copy(
            name = name, displayName = shown,
            nicknames = c.nicknames + names.drop(1).map { it.full }.filter { !it.equals(name.full, true) },
            phones = c.phones.groupBy { phones.normalize(it.value).ifEmpty { it.value } }.values.map { same -> same.first().copy(label = same.firstOrNull { it.label.isNotEmpty() }?.label.orEmpty()) },
            emails = c.emails.distinctBy { it.value.lowercase() }, addresses = c.addresses.distinctBy { it.copy(label = "") }, dates = c.dates.distinct(),
            websites = c.websites.distinctBy { it.value.trimEnd('/').lowercase() }, ims = c.ims.distinct(), notes = c.notes.distinct(), relations = c.relations.distinct(),
        ).tidy()
    }
}
