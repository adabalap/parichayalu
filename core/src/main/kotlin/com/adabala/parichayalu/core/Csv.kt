package com.adabala.parichayalu.core

/** Minimal RFC 4180 CSV, tolerant of what spreadsheets do to files. */
object Csv {
    fun parse(text: String): List<List<String>> {
        val delimiter = delimiter(text)
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endCell() { row.add(cell.toString()); cell.clear() }
        fun endRow() { endCell(); if (row.any { it.isNotBlank() }) rows += row; row = ArrayList() }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && text.getOrNull(i + 1) == '"' -> { cell.append('"'); i++ }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                c == '"' && cell.isBlank() -> { cell.clear(); quoted = true }
                c == delimiter -> endCell()
                c == '\r' && text.getOrNull(i + 1) == '\n' -> Unit
                c == '\n' || c == '\r' -> endRow()
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private fun delimiter(text: String): Char {
        var quoted = false
        val counts = HashMap<Char, Int>()
        for (c in text) {
            if (c == '"') quoted = !quoted
            if (!quoted && (c == '\n' || c == '\r')) break
            if (!quoted && c in ",;\t") counts.merge(c, 1, Int::plus)
        }
        return counts.maxByOrNull { it.value }?.key ?: ','
    }

    fun write(rows: List<List<String>>): String = rows.joinToString("") { row ->
        row.joinToString(",") { v -> if (v.any { it in ",\"\r\n" } || v != v.trim()) "\"" + v.replace("\"", "\"\"") + "\"" else v } + "\r\n"
    }
}

/** Google Contacts and Outlook CSV files. The kind is worked out from the header row. */
object ContactsCsv {
    private const val MULTI = " ::: "
    /** Holds a CSV column we do not model, so it survives in the app and its backups. */
    private const val EXTRA = "X-PARICHAYALU-CSV"
    private val ISO = Regex("(\\d{4}|-)-(\\d{1,2})-(\\d{1,2})(?:[T ].*)?")
    private val SLASHED = Regex("(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})(?: .*)?")

    /** [dayFirst] is only used when the file itself doesn't show which way round its dates are. */
    fun read(bytes: ByteArray, dayFirst: Boolean = false): ImportResult = read(decodeText(bytes), dayFirst)

    fun read(text: String, dayFirst: Boolean = false): ImportResult {
        val rows = Csv.parse(text)
        if (rows.isEmpty()) return ImportResult(emptyList(), emptyList())
        val header = rows[0].map { it.trim() }
        val h = header.map { it.lowercase() }.toSet()
        val google = "phone 1 - value" in h || "e-mail 1 - value" in h || "given name" in h || "organization name" in h
        val outlook = "e-mail address" in h || "mobile phone" in h || "business phone" in h
        if (!google && !outlook) return ImportResult(emptyList(),
            listOf(ImportProblem(0, "This CSV is not from Google Contacts or Outlook", rows[0].joinToString(","), skipped = true)))
        val dates = DateReader(rows.drop(1).flatMap { r -> r.filterIndexed { i, _ -> header.getOrElse(i) { "" }.let { n ->
            n.contains("birthday", true) || n.contains("anniversary", true) || (n.startsWith("Event", true) && n.endsWith("Value", true)) } } }, dayFirst)
        val contacts = ArrayList<Contact>()
        val problems = ArrayList<ImportProblem>()
        rows.drop(1).forEachIndexed { index, cells ->
            val raw = Csv.write(listOf(cells)).trimEnd()
            try {
                val row = Row(header, cells)
                val warnings = ArrayList<String>()
                val c = (if (google) google(row, dates, warnings) else outlook(row, dates, warnings)).tidy()
                if (cells.size > header.size) warnings += "This row has more columns than the header"
                if (c.hasContent) contacts += c
                else problems += ImportProblem(index + 1, "The record is empty", raw, skipped = true)
                if (c.hasContent) warnings.forEach { problems += ImportProblem(index + 1, it, raw, skipped = false) }
            } catch (e: Exception) {
                problems += ImportProblem(index + 1, e.message ?: e.javaClass.simpleName, raw, skipped = true)
            }
        }
        return ImportResult(contacts, problems)
    }

    private class Row(header: List<String>, cells: List<String>) {
        private val names = header
        private val values = LinkedHashMap<String, String>().apply {
            header.forEachIndexed { i, n -> putIfAbsent(n.lowercase(), cells.getOrElse(i) { "" }.trim()) }
        }
        private val used = HashSet<String>()
        operator fun get(vararg options: String): String {
            var found = ""
            for (o in options) { val k = o.lowercase(); used += k; if (found.isEmpty()) found = values[k].orEmpty() }
            return found
        }
        fun ignore(vararg options: String) { options.forEach { used += it.lowercase() } }
        fun rest() = names.distinctBy { it.lowercase() }.filter { it.lowercase() !in used && it.isNotEmpty() && !values[it.lowercase()].isNullOrEmpty() }
            .map { RawProperty(EXTRA, listOf("COLUMN" to it.replace('"', '\'')), values[it.lowercase()]!!
                .replace("\\", "\\\\").replace("\r\n", "\n").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")) }
        fun highest(prefix: String): Int = values.keys.mapNotNull {
            if (it.startsWith("$prefix ")) it.removePrefix("$prefix ").substringBefore(' ').toIntOrNull() else null }.maxOrNull() ?: 0
    }

    private class DateReader(samples: List<String>, fallback: Boolean) {
        private val parts = samples.mapNotNull { SLASHED.matchEntire(it.trim())?.destructured?.let { (a, b, _) -> a.toInt() to b.toInt() } }
        private val dayFirst = if (parts.any { it.first > 12 }) true else if (parts.any { it.second > 12 }) false else fallback
        private val certain = parts.any { it.first > 12 } != parts.any { it.second > 12 }
        fun read(value: String, warnings: MutableList<String>): String {
            val v = value.trim()
            if (v.isEmpty() || v == "0/0/00") return ""
            ISO.matchEntire(v)?.destructured?.let { (y, m, d) ->
                return (if (y == "-" || y == "1604") "--" else "$y-") + m.padStart(2, '0') + "-" + d.padStart(2, '0') }
            SLASHED.matchEntire(v)?.destructured?.let { (a, b, y) ->
                val (d, m) = if (dayFirst) a to b else b to a
                if (m.toInt() in 1..12 && d.toInt() in 1..31) {
                    if (!certain && a != b) warnings += "Check the date $v: the file doesn't show whether the day or month comes first"
                    return "$y-${m.padStart(2, '0')}-${d.padStart(2, '0')}"
                }
            }
            warnings += "Kept a date we could not read as a note: $v"
            return v
        }
    }

    // ---------- Google ----------

    private fun label(s: String) = s.removePrefix("* ").trim().let {
        when (it.lowercase()) {
            "mobile", "home", "work", "main", "other", "pager", "birthday", "anniversary" -> it.lowercase()
            "work fax", "workfax" -> "work fax"; "home fax", "homefax" -> "home fax"
            else -> it
        }
    }

    private fun google(r: Row, dates: DateReader, warnings: MutableList<String>): Contact {
        fun entries(kind: String, valueName: String = "Value"): List<Entry> = (1..r.highest(kind.lowercase())).flatMap { i ->
            val l = r["$kind $i - Label", "$kind $i - Type"]
            r["$kind $i - $valueName"].split(MULTI.trim()).map { Entry(it.trim(), label(l), l.startsWith("* ")) }.filter { it.value.isNotEmpty() }
        }
        val labels = r["Labels", "Group Membership"].split(":::").map { it.trim().removePrefix("* ") }.filter { it.isNotEmpty() }
        val addresses = (1..r.highest("address")).map { i ->
            fun a(n: String) = r["Address $i - $n"]
            val formatted = a("Formatted")
            Address(a("Street"), a("Extended Address"), a("PO Box"), a("City"), a("Region"), a("Postal Code"), a("Country"),
                label(r["Address $i - Label", "Address $i - Type"])).let { if (it.isEmpty) it.copy(street = formatted) else it }
        }
        val photo = r["Photo"]
        val display = r["Name"]
        val name = Name(r["Name Prefix"], r["First Name", "Given Name"], r["Middle Name", "Additional Name"],
            r["Last Name", "Family Name"], r["Name Suffix"])
        val c = Contact(
            name = name,
            displayName = r["File As"].ifEmpty { if (name.full.isEmpty()) display else "" }.let { if (it == name.full) "" else it },
            nicknames = listOf(r["Nickname"]),
            phones = entries("Phone"), emails = entries("E-mail"), addresses = addresses,
            company = r["Organization Name", "Organization 1 - Name"],
            departments = listOf(r["Organization Department", "Organization 1 - Department"]),
            jobTitle = r["Organization Title", "Organization 1 - Title"],
            websites = entries("Website"),
            dates = listOf(Entry(dates.read(r["Birthday"], warnings), "birthday")) +
                entries("Event").map { it.copy(value = dates.read(it.value, warnings)) },
            ims = entries("IM"),
            notes = listOf(r["Notes"]),
            groups = labels,
            relations = entries("Relation").map { Relation(it.value, it.label.lowercase()) },
            photo = if (photo.isEmpty()) null else Photo(uri = photo),
            starred = labels.any { it.equals("starred", true) },
        )
        return c.copy(extras = r.rest())
    }

    fun writeGoogle(contacts: List<Contact>): String {
        val list = contacts.map { it.tidy() }
        fun most(f: (Contact) -> Int) = maxOf(1, list.maxOfOrNull(f) ?: 1)
        val events = { c: Contact -> c.dates.filterIndexed { i, d -> !(i == 0 && d.label == "birthday") } }
        val custom = { c: Contact -> c.ims.map { it.label.ifEmpty { "IM" } to it.value } + c.departments.drop(1).map { "Department" to it } }
        val phones = most { it.phones.size }; val emails = most { it.emails.size }; val addresses = most { it.addresses.size }
        val sites = most { it.websites.size }; val relations = most { it.relations.size }
        val dates = most { events(it).size }; val customs = most { custom(it).size }
        val header = listOf("First Name", "Middle Name", "Last Name", "Name Prefix", "Name Suffix", "Nickname", "File As",
            "Organization Name", "Organization Title", "Organization Department", "Birthday", "Notes", "Photo", "Labels") +
            (1..emails).flatMap { listOf("E-mail $it - Label", "E-mail $it - Value") } +
            (1..phones).flatMap { listOf("Phone $it - Label", "Phone $it - Value") } +
            (1..addresses).flatMap { i -> listOf("Label", "Country", "Street", "Extended Address", "City", "Region", "Postal Code", "PO Box").map { "Address $i - $it" } } +
            (1..relations).flatMap { listOf("Relation $it - Label", "Relation $it - Value") } +
            (1..sites).flatMap { listOf("Website $it - Label", "Website $it - Value") } +
            (1..dates).flatMap { listOf("Event $it - Label", "Event $it - Value") } +
            (1..customs).flatMap { listOf("Custom Field $it - Label", "Custom Field $it - Value") }
        fun name(s: String) = if (s in setOf("home fax", "work fax", "mobile", "home", "work", "main", "other", "pager", "anniversary"))
            s.split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) } else s
        fun pairs(e: List<Entry>, n: Int) = (0 until n).flatMap { i -> e.getOrNull(i)?.let { listOf((if (it.primary) "* " else "") + name(it.label), it.value) } ?: listOf("", "") }
        val rows = list.map { c ->
            val birthday = c.dates.firstOrNull()?.takeIf { it.label == "birthday" }?.value.orEmpty()
            listOf(c.name.given, c.name.middle, c.name.family, c.name.prefix, c.name.suffix, c.nicknames.joinToString(", "), c.displayName,
                c.company, c.jobTitle, c.departments.firstOrNull().orEmpty(), birthday, c.notes.joinToString("\n"), c.photo?.takeIf { !it.away }?.uri.orEmpty(),
                (c.groups + "* myContacts" + (if (c.starred) listOf("* starred") else emptyList())).joinToString(MULTI)) +
                pairs(c.emails, emails) + pairs(c.phones, phones) +
                (0 until addresses).flatMap { i -> (c.addresses.getOrNull(i) ?: Address()).let {
                    listOf(name(it.label), it.country, it.street, it.extended, it.city, it.region, it.postcode, it.poBox) } } +
                pairs(c.relations.map { Entry(it.name, it.type) }, relations) + pairs(c.websites, sites) + pairs(events(c), dates) +
                (0 until customs).flatMap { i -> custom(c).getOrNull(i)?.toList() ?: listOf("", "") }
        }
        return Csv.write(listOf(header) + rows)
    }

    // ---------- Outlook ----------

    private val OUTLOOK_PHONES = listOf(
        "Mobile Phone" to "mobile", "Home Phone" to "home", "Home Phone 2" to "home", "Business Phone" to "work",
        "Business Phone 2" to "work", "Company Main Phone" to "main", "Business Fax" to "work fax", "Home Fax" to "home fax",
        "Other Fax" to "other fax", "Pager" to "pager", "Other Phone" to "other", "Primary Phone" to "primary", "Car Phone" to "car",
        "Assistant's Phone" to "assistant", "Radio Phone" to "radio", "Callback" to "callback", "ISDN" to "isdn", "Telex" to "telex",
        "TTY/TDD Phone" to "tty",
    )
    private val OUTLOOK_RELATIONS = listOf("Spouse" to "spouse", "Children" to "child", "Manager's Name" to "manager", "Assistant's Name" to "assistant")

    private fun outlook(r: Row, dates: DateReader, warnings: MutableList<String>): Contact {
        val addresses = listOf("Home" to "home", "Business" to "work", "Other" to "other").map { (k, l) ->
            Address(listOf(r["$k Street"], r["$k Street 2"], r["$k Street 3"]).filter { it.isNotEmpty() }.joinToString("\n"),
                poBox = r["$k Address PO Box"], city = r["$k City"], region = r["$k State"], postcode = r["$k Postal Code"],
                country = r["$k Country/Region", "$k Country"], label = l)
        }
        // columns that say nothing about the person, or repeat another column
        r.ignore("E-mail Type", "E-mail 2 Type", "E-mail 3 Type", "E-mail Display Name", "E-mail 2 Display Name", "E-mail 3 Display Name",
            "Initials", "Priority", "Sensitivity")
        if (r["Gender"].equals("Unspecified", true)) r.ignore("Gender") 
        val private = r["Private"].equals("true", true)
        val c = Contact(
            name = Name(r["Title"], r["First Name"], r["Middle Name"], r["Last Name"], r["Suffix"]),
            nicknames = listOf(r["Nickname"]),
            phones = OUTLOOK_PHONES.map { (k, l) -> Entry(r[k], l) },
            emails = listOf(Entry(r["E-mail Address"]), Entry(r["E-mail 2 Address"]), Entry(r["E-mail 3 Address"])),
            addresses = addresses,
            company = r["Company"], departments = listOf(r["Department"]), jobTitle = r["Job Title"],
            websites = listOf(Entry(r["Web Page"]), Entry(r["Personal Web Page"], "home")),
            dates = listOf(Entry(dates.read(r["Birthday"], warnings), "birthday"), Entry(dates.read(r["Anniversary"], warnings), "anniversary")),
            notes = listOf(r["Notes"]),
            groups = r["Categories"].split(';'),
            relations = OUTLOOK_RELATIONS.flatMap { (k, l) -> r[k].split(if (l == "child") "," else "\u0000").map { Relation(it, l) } },
            privacy = if (private) Privacy.PRIVATE else Privacy.NAME_AND_NUMBER,
        )
        return c.copy(extras = r.rest().filterNot { it.params[0].second == "Gender" && it.value == "Unspecified" })
    }

    /** Outlook has a fixed set of columns. Anything that does not fit goes into Notes, so nothing disappears silently. */
    fun writeOutlook(contacts: List<Contact>): String {
        val places = listOf("Home" to "home", "Business" to "work", "Other" to "other")
        val header = listOf("Title", "First Name", "Middle Name", "Last Name", "Suffix", "Nickname", "Company", "Department", "Job Title") +
            places.flatMap { (k, _) -> listOf("Street", "City", "State", "Postal Code", "Country/Region", "Address PO Box").map { "$k $it" } } +
            OUTLOOK_PHONES.map { it.first } + listOf("E-mail Address", "E-mail 2 Address", "E-mail 3 Address", "Web Page", "Personal Web Page",
            "Birthday", "Anniversary") + OUTLOOK_RELATIONS.map { it.first } + listOf("Categories", "Notes", "Private")
        val rows = contacts.map { it.tidy() }.map { c ->
            val cells = HashMap<String, String>()
            val spill = ArrayList<String>()
            fun put(column: String, value: String): Boolean = if (column in cells) false else { cells[column] = value; true }
            put("Title", c.name.prefix); put("First Name", c.name.given); put("Middle Name", c.name.middle); put("Last Name", c.name.family)
            put("Suffix", c.name.suffix); put("Company", c.company); put("Job Title", c.jobTitle)
            if (c.name.full.isEmpty() && c.displayName.isNotEmpty()) cells["First Name"] = c.displayName
            else if (c.displayName.isNotEmpty()) spill += "Shown as: ${c.displayName}"
            c.nicknames.forEachIndexed { i, n -> if (i == 0) put("Nickname", n) else spill += "Nickname: $n" }
            c.departments.forEachIndexed { i, n -> if (i == 0) put("Department", n) else spill += "Department: $n" }
            val free = setOf("Other Phone", "Primary Phone", "Callback")
            val unplaced = c.phones.sortedByDescending { it.primary }.filterNot { p ->
                OUTLOOK_PHONES.any { (column, l) -> l == (if (p.label == "work mobile") "mobile" else p.label) && put(column, p.value) } }
            unplaced.forEach { p ->
                val slot = if (p.label.isEmpty() || p.label == "mobile") (if (put("Mobile Phone", p.value)) true else free.any { put(it, p.value) }) else false
                if (!slot) spill += "Phone (${p.label.ifEmpty { "other" }}): ${p.value}"
            }
            val mails = listOf("E-mail Address", "E-mail 2 Address", "E-mail 3 Address")
            c.emails.sortedByDescending { it.primary }.forEach { e -> if (mails.none { put(it, e.value) }) spill += "Email: ${e.value}" }
            c.addresses.forEach { a ->
                val place = (places.filter { it.second == a.label } + ("Other" to "")).map { it.first }.firstOrNull { "$it Street" !in cells }
                if (place == null) spill += "Address (${a.label.ifEmpty { "other" }}): " +
                    listOf(a.poBox, a.extended, a.street, a.city, a.region, a.postcode, a.country).filter { it.isNotEmpty() }.joinToString(", ")
                else {
                    put("$place Street", listOf(a.extended, a.street).filter { it.isNotEmpty() }.joinToString("\n")); put("$place City", a.city)
                    put("$place State", a.region); put("$place Postal Code", a.postcode); put("$place Country/Region", a.country)
                    put("$place Address PO Box", a.poBox)
                }
            }
            c.websites.forEach { w -> if (listOf("Web Page", "Personal Web Page").none { put(it, w.value) }) spill += "Website: ${w.value}" }
            c.dates.forEach { d ->
                val column = when (d.label) { "birthday" -> "Birthday"; "anniversary" -> "Anniversary"; else -> null }
                if (d.value.startsWith("--") || column == null || !put(column, d.value)) spill += "${d.label.ifEmpty { "Date" }}: ${d.value}"
            }
            c.relations.groupBy { it.type }.forEach { (type, people) ->
                val column = OUTLOOK_RELATIONS.firstOrNull { it.second == type }?.first
                when {
                    column == null -> people.forEach { spill += "${type.ifEmpty { "Related" }}: ${it.name}" }
                    type == "child" -> put(column, people.joinToString(", ") { it.name })
                    else -> people.forEach { if (!put(column, it.name)) spill += "$type: ${it.name}" }
                }
            }
            c.ims.forEach { spill += "${it.label.ifEmpty { "IM" }}: ${it.value}" }
            put("Categories", c.groups.joinToString(";")); put("Notes", (c.notes + spill).joinToString("\n"))
            put("Private", if (c.privacy == Privacy.PRIVATE) "True" else "False")
            header.map { cells[it].orEmpty() }
        }
        return Csv.write(listOf(header) + rows)
    }
}
