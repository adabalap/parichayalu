package com.adabala.parichayalu.core

import java.io.ByteArrayOutputStream
import java.util.Base64

/** Reads vCard 2.1, 3.0 and 4.0. Writes 3.0, which Google, Outlook, Samsung and Apple all accept. */
object VCard {
    private const val X = "X-PARICHAYALU-"
    private val NOISE = setOf("VOICE", "PREF", "INTERNET", "MSG", "X-INTERNET")
    private val DATE = Regex("(\\d{4})-?(\\d{2})-?(\\d{2})(?:[T ].*)?")
    private val SHORT_DATE = Regex("--(\\d{2})-?(\\d{2})(?:[T ].*)?")
    private val EVENT_TYPES = mapOf("1" to "anniversary", "2" to "other", "3" to "birthday")
    private val RELATION_TYPES = listOf(
        "", "assistant", "brother", "child", "domestic partner", "father", "friend", "manager",
        "mother", "parent", "partner", "referred by", "relative", "sister", "spouse",
    )

    // ---------- reading ----------

    fun read(bytes: ByteArray): ImportResult = read(decodeText(bytes))

    /**
     * Reads a file one card at a time, so a file full of photos is never in memory as a whole. [keep] sees each person as they come,
     * and can put a photo away before the next one.
     */
    fun read(from: java.io.InputStream, keep: (Contact) -> Contact): ImportResult {
        val i = from.buffered(1 shl 16); i.mark(4); val a = i.read(); val b = i.read(); i.reset()
        // two bytes to a letter: old and rare, so it is read the simple way
        if (a == 0xFF && b == 0xFE || a == 0xFE && b == 0xFF) return read(i.readBytes()).let { r -> ImportResult(r.contacts.map(keep), r.problems) }
        val contacts = ArrayList<Contact>(); val problems = ArrayList<ImportProblem>(); var before = 0
        val card = ByteArrayOutputStream(); val line = StringBuilder(); var any = false
        fun flush() {
            if (!any) return
            val r = read(card.toByteArray()); card.reset(); any = false
            r.problems.forEach { problems += it.copy(record = it.record + before) }
            before += r.contacts.size + r.problems.count { it.skipped }; r.contacts.forEach { contacts += keep(it) }
        }
        while (true) {
            val n = i.read(); if (n < 0) break
            card.write(n)
            if (n == 10 || n == 13) { val end = line.length in 9..40 && line.trimEnd().toString().equals("END:VCARD", true); line.setLength(0); if (end) flush() }
            else { if (line.length < 41) line.append(n.toChar()); any = true }
        }
        flush()
        return ImportResult(contacts, problems)
    }

    fun read(text: String): ImportResult {
        val contacts = ArrayList<Contact>()
        val problems = ArrayList<ImportProblem>()
        var card: ArrayList<String>? = null
        var number = 0

        fun finish(complete: Boolean) {
            val lines = card ?: return
            card = null
            number++
            val raw by lazy(LazyThreadSafetyMode.NONE) { lines.joinToString("\r\n") }
            try {
                val warnings = ArrayList<String>()
                val contact = toContact(lines, warnings)
                if (contact.hasContent) contacts += contact
                else problems += ImportProblem(number, "The record is empty", raw, skipped = true)
                if (!complete) warnings += "The record has no end marker"
                if (contact.hasContent) warnings.forEach { problems += ImportProblem(number, it, raw, skipped = false) }
            } catch (e: Exception) {
                problems += ImportProblem(number, e.message ?: e.javaClass.simpleName, raw, skipped = true)
            }
        }

        for (line in text.lineSequence()) {
            // a leading space means folded text, not a marker. Most lines are pieces of a photo, so only likely ones are looked at closely
            val mark = if (line.isEmpty() || line[0] !in "BbEe" || ':' !in line) "" else line.trimEnd().uppercase()
            when {
                mark == "BEGIN:VCARD" -> { finish(false); card = ArrayList() }
                mark == "END:VCARD" -> finish(true)
                else -> card?.add(line)
            }
        }
        finish(false)
        return ImportResult(contacts, problems)
    }

    private class Prop(val group: String, val name: String, val params: List<Pair<String, String>>, val value: String) {
        val types = params.filter { it.first == "TYPE" }.flatMap { it.second.split(',') }
            .map { it.trim().uppercase() }.filter { it.isNotEmpty() }
        val preferred = "PREF" in types || params.any { it.first == "PREF" }
        fun raw() = RawProperty(name, params, value, group)
    }

    /** Joins folded lines. A photo is hundreds of them, so they are gathered in one buffer and not re-copied line by line. */
    private fun unfold(lines: List<String>): List<String> {
        val out = ArrayList<StringBuilder>()
        var quoted = false
        for (line in lines) {
            when {
                quoted -> { // quoted-printable soft break: drop the "=" and join
                    out.last().run { setLength(length - 1); append(line) }
                    quoted = line.endsWith("=")
                }
                line.isNotEmpty() && (line[0] == ' ' || line[0] == '\t') && out.isNotEmpty() -> out.last().append(line, 1, line.length)
                line.isBlank() -> Unit
                else -> {
                    out += StringBuilder(line)
                    quoted = line.endsWith("=") && line.substringBefore(':').uppercase().contains("QUOTED-PRINTABLE")
                }
            }
        }
        return out.map { it.toString() }
    }

    private fun parseLine(line: String): Prop? {
        var inQuotes = false
        var colon = -1
        val cuts = ArrayList<Int>()
        for (i in line.indices) {
            when (line[i]) {
                '"' -> inQuotes = !inQuotes
                ';' -> if (!inQuotes) cuts += i
                ':' -> if (!inQuotes) { colon = i; break }
            }
        }
        if (colon <= 0) return null
        val head = ArrayList<String>()
        var from = 0
        for (cut in cuts + colon) { head += line.substring(from, cut); from = cut + 1 }
        val group = head[0].substringBeforeLast('.', "")
        val name = head[0].substringAfterLast('.').trim().uppercase()
        if (name.isEmpty()) return null
        var params = head.drop(1).filter { it.isNotBlank() }.map { p ->
            if ('=' in p) p.substringBefore('=').trim().uppercase() to p.substringAfter('=').trim().trim('"')
            else p.trim().uppercase().let { if (it == "QUOTED-PRINTABLE" || it == "BASE64") "ENCODING" to it else "TYPE" to it }
        }
        var value = line.substring(colon + 1)
        if (params.any { it.first == "ENCODING" && it.second.uppercase() in setOf("QUOTED-PRINTABLE", "Q") }) {
            val cs = params.firstOrNull { it.first == "CHARSET" }?.second
            val charset = cs?.let { runCatching { charset(it) }.getOrNull() } ?: Charsets.UTF_8
            value = decodeQuotedPrintable(value, charset).replace("\r\n", "\n").replace("\n", "\\n")
            params = params.filter { it.first != "ENCODING" && it.first != "CHARSET" }
        } else {
            params = params.filter { it.first != "CHARSET" }
        }
        return Prop(group, name, params, value)
    }

    private fun decodeQuotedPrintable(s: String, charset: java.nio.charset.Charset): String {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val hex = if (c == '=' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (hex != null) { out.write(hex); i += 3 } else {
                val n = Character.charCount(s.codePointAt(i))
                out.write(s.substring(i, i + n).toByteArray(charset)); i += n
            }
        }
        return String(out.toByteArray(), charset)
    }

    private fun unescape(s: String): String = if ('\\' !in s) s else buildString {
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n', 'N' -> append('\n')
                    '\\', ',', ';', ':' -> append(n)
                    else -> { append('\\'); append(n) }
                }
                i += 2
            } else append(s[i++])
        }
    }

    private fun splitEscaped(s: String, separator: Char): List<String> {
        val out = ArrayList<String>()
        val part = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) { part.append(s[i]).append(s[i + 1]); i += 2; continue }
            if (s[i] == separator) { out += unescape(part.toString()); part.clear() } else part.append(s[i])
            i++
        }
        out += unescape(part.toString())
        return out
    }

    private fun readableLabel(s: String) = s.removePrefix("_\$!<").removeSuffix(">!\$_").let { t ->
        if (t != s) t.lowercase() else t
    }

    private fun toContact(lines: List<String>, warnings: MutableList<String>): Contact {
        val props = ArrayList<Prop>()
        for (line in unfold(lines)) {
            val p = parseLine(line)
            if (p == null) warnings += "Skipped a line that is not a contact field: ${line.take(60)}" else props += p
        }
        val labels = props.filter { it.name == "X-ABLABEL" && it.group.isNotEmpty() }.associate { it.group to readableLabel(unescape(it.value)) }
        val usedLabels = HashSet<String>()

        fun labelOf(p: Prop): String {
            labels[p.group]?.let { usedLabels += p.group; return it }
            val types = p.types.filter { it !in NOISE }.map { it.removePrefix("X-") }
            return when {
                "FAX" in types -> if ("HOME" in types) "home fax" else if ("OTHER" in types) "other fax" else "work fax"
                "CELL" in types && "WORK" in types -> "work mobile"
                "CELL" in types || "MOBILE" in types -> "mobile"
                else -> types.firstOrNull()?.lowercase().orEmpty()
            }
        }

        var c = Contact()
        var seenName = false
        var exactDisplayName: String? = null
        for (p in props) {
            val v = p.value
            fun text() = unescape(v).trim()
            fun keep() { c = c.copy(extras = c.extras + p.raw()) }
            fun entry(value: String = text(), label: String = labelOf(p)) = Entry(value, label, p.preferred)
            fun date(label: String) {
                val s = text()
                val iso = DATE.matchEntire(s)?.destructured?.let { (y, m, d) -> if (y == "1604") "--$m-$d" else "$y-$m-$d" }
                    ?: SHORT_DATE.matchEntire(s)?.destructured?.let { (m, d) -> "--$m-$d" }
                if (iso == null) {
                    if (s.isNotEmpty()) { keep(); warnings += "Kept a date we could not read: ${s.take(40)}" }
                } else c = c.copy(dates = c.dates + Entry(iso, label))
            }
            when (p.name) {
                "VERSION", "PRODID", "REV" -> Unit
                "X-ABLABEL" -> Unit
                "N" -> if (seenName) keep() else {
                    seenName = true
                    val n = splitEscaped(v, ';').map { it.trim() }
                    fun part(i: Int) = n.getOrElse(i) { "" }
                    c = c.copy(name = Name(part(3), part(1), part(2), part(0), part(4)))
                }
                "FN" -> if (c.displayName.isEmpty()) c = c.copy(displayName = text()) else keep()
                "NICKNAME" -> c = c.copy(nicknames = c.nicknames + splitEscaped(v, ',').map { it.trim() }.filter { it.isNotEmpty() })
                "TEL" -> text().removePrefix("tel:").let { if (it.isNotEmpty()) c = c.copy(phones = c.phones + entry(it)) }
                "EMAIL" -> if (text().isNotEmpty()) c = c.copy(emails = c.emails + entry())
                "URL" -> if (text().isNotEmpty()) c = c.copy(websites = c.websites + entry())
                "ADR" -> {
                    val a = splitEscaped(v, ';').map { it.trim() }
                    fun part(i: Int) = a.getOrElse(i) { "" }
                    val address = Address(part(2), part(1), part(0), part(3), part(4), part(5), part(6), labelOf(p))
                    if (!address.isEmpty) c = c.copy(addresses = c.addresses + address)
                }
                "ORG" -> if (c.company.isEmpty() && c.departments.isEmpty()) {
                    val o = splitEscaped(v, ';').map { it.trim() }
                    c = c.copy(company = o[0], departments = o.drop(1).filter { it.isNotEmpty() })
                } else keep()
                "TITLE" -> if (c.jobTitle.isEmpty()) c = c.copy(jobTitle = text()) else keep()
                "NOTE" -> if (text().isNotEmpty()) c = c.copy(notes = c.notes + text())
                "CATEGORIES" -> splitEscaped(v, ',').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                    if (it.equals("starred", true)) c = c.copy(starred = true)
                    else if (!it.equals("myContacts", true)) c = c.copy(groups = (c.groups + it).distinct())
                }
                "BDAY" -> date("birthday")
                "ANNIVERSARY", "X-ANNIVERSARY", "X-EVOLUTION-ANNIVERSARY" -> date("anniversary")
                "X-ABDATE" -> date(labelOf(p).ifEmpty { "other" })
                "X-ABRELATEDNAMES" -> c = c.copy(relations = c.relations + Relation(text(), labelOf(p)))
                "RELATED" -> if (p.params.any { it.first == "VALUE" && it.second.equals("text", true) })
                    c = c.copy(relations = c.relations + Relation(text(), labelOf(p))) else keep()
                "X-ANDROID-CUSTOM" -> {
                    val f = splitEscaped(v, ';').map { it.trim() }
                    fun part(i: Int) = f.getOrElse(i) { "" }
                    val custom = part(3)
                    when (part(0)) {
                        "vnd.android.cursor.item/nickname" -> if (part(1).isNotEmpty()) c = c.copy(nicknames = c.nicknames + part(1))
                        "vnd.android.cursor.item/contact_event" -> {
                            val label = custom.ifEmpty { EVENT_TYPES[part(2)] ?: "other" }
                            val m = DATE.matchEntire(part(1)); val s = SHORT_DATE.matchEntire(part(1))
                            if (m == null && s == null) keep()
                            else c = c.copy(dates = c.dates + Entry(part(1).take(10).trimEnd('T'), label))
                        }
                        "vnd.android.cursor.item/relation" -> if (part(1).isNotEmpty()) c = c.copy(relations = c.relations +
                            Relation(part(1), custom.ifEmpty { part(2).toIntOrNull()?.let { RELATION_TYPES.getOrNull(it) }.orEmpty() }))
                        else -> keep()
                    }
                }
                "IMPP" -> c = c.copy(ims = c.ims + Entry(text().substringAfter(':'), text().substringBefore(':', "").removePrefix("x-").ifEmpty { labelOf(p) }))
                "X-AIM", "X-MSN", "X-YAHOO", "X-ICQ", "X-JABBER", "X-QQ", "X-SKYPE", "X-SKYPE-USERNAME", "X-GOOGLE-TALK" ->
                    if (text().isNotEmpty()) c = c.copy(ims = c.ims + Entry(text(), p.name.removePrefix("X-").removeSuffix("-USERNAME").lowercase()))
                "PHOTO" -> {
                    val encoded = p.params.any { it.first == "ENCODING" && it.second.uppercase() in setOf("B", "BASE64") }
                    val photo = when {
                        v.startsWith("data:") && ";base64," in v ->
                            Photo(v.substringAfter(";base64,").filterNot { it.isWhitespace() }, v.substringAfter('/').substringBefore(';').uppercase())
                        encoded -> Photo(if (v.any { it.isWhitespace() }) v.filterNot { it.isWhitespace() } else v, p.types.firstOrNull() ?: "JPEG")
                        else -> Photo(uri = unescape(v).trim())
                    }
                    val ok = photo.base64.isEmpty() || runCatching { Base64.getDecoder().decode(photo.base64) }.isSuccess
                    when {
                        !ok -> warnings += "Skipped a damaged photo"
                        c.photo != null -> keep()
                        photo.base64.isNotEmpty() || photo.uri.isNotEmpty() -> c = c.copy(photo = photo)
                    }
                }
                "${X}ID" -> c = c.copy(id = text())
                "${X}DISPLAY" -> exactDisplayName = text()
                "${X}IM" -> splitEscaped(v, ';').let { c = c.copy(ims = c.ims + Entry(it.getOrElse(1) { "" }, it[0])) }
                "${X}STARRED" -> c = c.copy(starred = true)
                "${X}RINGTONE" -> c = c.copy(ringtone = text())
                "${X}EXPIRES" -> c = c.copy(expiresOn = text())
                "${X}PRIVACY" -> c = c.copy(privacy = runCatching { Privacy.valueOf(text()) }.getOrElse {
                    warnings += "Unknown privacy setting, so the contact was made private"; Privacy.PRIVATE
                })
                "${X}RELATION" -> splitEscaped(v, ';').let { r ->
                    c = c.copy(relations = c.relations + Relation(r[0], r.getOrElse(1) { "" }, r.getOrNull(2)?.ifEmpty { null }))
                }
                else -> keep()
            }
        }
        // a label whose field went to extras has to travel with it
        val extraGroups = c.extras.map { it.group }.toSet()
        props.filter { it.name == "X-ABLABEL" && it.group in extraGroups && it.group !in usedLabels }
            .forEach { c = c.copy(extras = c.extras + it.raw()) }
        // FN is often just N joined up. Store it only when it says something different.
        c = when {
            exactDisplayName != null -> c.copy(displayName = exactDisplayName)
            c.copy(displayName = "").label == c.displayName -> c.copy(displayName = "")
            else -> c
        }
        return c.copy(nicknames = c.nicknames.distinct())
    }

    // ---------- writing ----------

    /**
     * [complete] adds the app's own fields (privacy, linked relations, expiry, ringtone) for backups.
     * Leave it off for files going to other apps; relations are then written in the common form.
     * [marks] leaves a photo that is kept elsewhere as its mark. That only means something to our own database.
     */
    fun write(contacts: List<Contact>, complete: Boolean = false, marks: Boolean = false, edited: (String) -> Long = { 0 }): String =
        buildString { contacts.forEach { writeCard(if (marks) it else it.full(), complete, edited(it.id)) } }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\r\n", "\n").replace("\r", "\n")
        .replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun StringBuilder.line(s: String) { // fold at 75 bytes without splitting a character
        var used = 0
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val size = when { cp < 0x80 -> 1; cp < 0x800 -> 2; cp < 0x10000 -> 3; else -> 4 }
            if (used + size > 75) { append("\r\n "); used = 1 }
            appendCodePoint(cp); used += size; i += Character.charCount(cp)
        }
        append("\r\n")
    }

    private val KNOWN = mapOf(
        "mobile" to "CELL", "home" to "HOME", "work" to "WORK", "main" to "MAIN", "pager" to "PAGER", "other" to "OTHER",
        "home fax" to "HOME,FAX", "work fax" to "WORK,FAX", "other fax" to "OTHER,FAX", "work mobile" to "WORK,CELL",
    )

    private fun StringBuilder.writeCard(c: Contact, complete: Boolean, edited: Long) {
        val taken = c.extras.map { it.group.lowercase() }.toSet()
        var item = 0
        fun labelled(name: String, value: String, label: String, primary: Boolean = false) {
            val type = if (label.isEmpty()) "" else KNOWN[label]
            val pref = if (primary) "PREF" else ""
            if (type != null) {
                val t = listOf(type, pref).filter { it.isNotEmpty() }.joinToString(",")
                line(name + (if (t.isEmpty()) "" else ";TYPE=$t") + ":" + value)
            } else {
                do item++ while ("item$item" in taken)
                line("item$item.$name" + (if (pref.isEmpty()) "" else ";TYPE=$pref") + ":" + value)
                line("item$item.X-ABLabel:" + esc(label))
            }
        }
        line("BEGIN:VCARD")
        line("VERSION:3.0")
        if (edited > 0) line("REV:" + java.time.Instant.ofEpochSecond(edited / 1000)) // the standard's own word for "last changed"
        with(c.name) { line("N:" + listOf(family, given, middle, prefix, suffix).joinToString(";") { esc(it) }) }
        line("FN:" + esc(c.label))
        if (c.nicknames.isNotEmpty()) line("NICKNAME:" + c.nicknames.joinToString(",") { esc(it) })
        c.phones.forEach { labelled("TEL", esc(it.value), it.label, it.primary) }
        c.emails.forEach { labelled("EMAIL", esc(it.value), it.label, it.primary) }
        c.addresses.forEach { a ->
            labelled("ADR", listOf(a.poBox, a.extended, a.street, a.city, a.region, a.postcode, a.country).joinToString(";") { esc(it) }, a.label)
        }
        if (c.company.isNotEmpty() || c.departments.isNotEmpty())
            line("ORG:" + (listOf(c.company) + c.departments).joinToString(";") { esc(it) })
        if (c.jobTitle.isNotEmpty()) line("TITLE:" + esc(c.jobTitle))
        c.websites.forEach { labelled("URL", esc(it.value), it.label, it.primary) }
        var birthday = false
        c.dates.forEach { d ->
            if (d.label == "birthday" && !birthday) { birthday = true; line("BDAY:" + d.value) }
            else { // always a custom label, so "birthday" twice is not lost
                do item++ while ("item$item" in taken)
                line("item$item.X-ABDATE:" + d.value); line("item$item.X-ABLabel:" + esc(d.label))
            }
        }
        c.ims.forEach { if (complete) line("${X}IM:" + esc(it.label) + ";" + esc(it.value)) else line("IMPP:" + esc(it.label.ifEmpty { "x-other" }.replace(' ', '-') + ":" + it.value)) }
        c.notes.forEach { line("NOTE:" + esc(it)) }
        val groups = c.groups + if (c.starred && !complete) listOf("starred") else emptyList()
        if (groups.isNotEmpty()) line("CATEGORIES:" + groups.joinToString(",") { esc(it) })
        c.photo?.let {
            if (it.base64.isNotEmpty()) line("PHOTO;ENCODING=b;TYPE=${it.type}:" + it.base64)
            else line("PHOTO;VALUE=URI:" + it.uri)
        }
        c.relations.forEach { r ->
            if (complete) line("${X}RELATION:" + listOf(r.name, r.type, r.targetId.orEmpty()).joinToString(";") { esc(it) })
            else {
                do item++ while ("item$item" in taken)
                line("item$item.X-ABRELATEDNAMES:" + esc(r.name)); line("item$item.X-ABLabel:" + esc(r.type.ifEmpty { "relative" }))
            }
        }
        c.extras.forEach { p ->
            val params = p.params.joinToString("") { (k, v) ->
                ";$k=" + if (v.any { it in ":;," } && k != "TYPE") "\"$v\"" else v
            }
            line((if (p.group.isEmpty()) "" else p.group + ".") + p.name + params + ":" + p.value)
        }
        if (complete) {
            line("${X}ID:" + esc(c.id))
            line("${X}PRIVACY:" + c.privacy)
            line("${X}DISPLAY:" + esc(c.displayName))
            if (c.starred) line("${X}STARRED:1")
            if (c.expiresOn.isNotEmpty()) line("${X}EXPIRES:" + c.expiresOn)
            if (c.ringtone.isNotEmpty()) line("${X}RINGTONE:" + esc(c.ringtone))
        }
        line("END:VCARD")
    }
}
