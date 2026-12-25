package com.adabala.parichayalu.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

class SheetException(message: String) : Exception(message)

/** One person changed in the spreadsheet. [what] says each change in words. */
data class SheetEdit(val before: Contact, val after: Contact, val what: List<String>)

/** What an edited spreadsheet would do. Nothing happens until the person agrees. [missing] rows are only removed if they say so. */
data class SheetPlan(val edits: List<SheetEdit>, val added: List<Contact>, val missing: List<Contact>, val problems: List<String>)

/**
 * The book as an Excel file, and back again.
 *
 * A hidden second page keeps every cell as it was saved. Coming back, only cells that differ from it count as changes, so
 * edits made on the phone in the meantime are kept, and details the sheet doesn't show are never touched.
 */
object Sheet {
    const val MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val PEOPLE = "People"
    private const val ORIGINAL = "Original - do not edit"
    private const val LIMIT = 32_000 // Excel allows 32,767 characters in a cell
    private const val MOST = 80_000_000L

    private class Column(val name: String, val width: Int, val read: (Contact) -> String)

    /** The same rule as the edit screen: a person with only a display name shows it as the first name. */
    private fun first(c: Contact) = if (c.name.full.isEmpty()) c.displayName else c.name.given
    private fun birthday(c: Contact) = c.dates.firstOrNull { it.label == "birthday" }?.value.orEmpty()

    private fun columns(phones: Int, emails: Int): List<Column> = listOf(Column("ID", 12) { it.id }, Column("First name", 20, ::first), Column("Family name", 18) { it.name.family }) +
        (0 until phones).flatMap { i -> listOf(Column("Number ${i + 1}", 18) { it.phones.getOrNull(i)?.value.orEmpty() }, Column("Type ${i + 1}", 10) { it.phones.getOrNull(i)?.label.orEmpty() }) } +
        (0 until emails).map { i -> Column("Email ${i + 1}", 26) { it.emails.getOrNull(i)?.value.orEmpty() } } +
        listOf(Column("Company", 20) { it.company }, Column("Work", 18) { it.jobTitle }, Column("Birthday", 13, ::birthday), Column("Groups", 22) { it.groups.joinToString("; ") },
            Column("Street", 28) { it.addresses.firstOrNull()?.street.orEmpty() }, Column("City", 16) { it.addresses.firstOrNull()?.city.orEmpty() }, Column("State", 16) { it.addresses.firstOrNull()?.region.orEmpty() },
            Column("PIN code", 10) { it.addresses.firstOrNull()?.postcode.orEmpty() }, Column("Country", 12) { it.addresses.firstOrNull()?.country.orEmpty() }, Column("Website", 24) { it.websites.firstOrNull()?.value.orEmpty() },
            Column("Notes", 50) { it.notes.joinToString("\n\n") })

    // ---------- saving ----------

    fun write(people: List<Contact>): ByteArray {
        val columns = columns(maxOf(2, people.maxOfOrNull { it.phones.size } ?: 0), maxOf(1, people.maxOfOrNull { it.emails.size } ?: 0))
        val rows = listOf(columns.map { it.name }) + people.map { p -> columns.map { clean(it.read(p)) } }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun part(name: String, text: String) { zip.putNextEntry(ZipEntry(name)); zip.write((HEAD + text).toByteArray()); zip.closeEntry() }
            part("[Content_Types].xml", "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"$MIME.main+xml\"/>" +
                (1..2).joinToString("") { "<Override PartName=\"/xl/worksheets/sheet$it.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/></Types>")
            part("_rels/.rels", "<Relationships xmlns=\"$PACKAGE\"><Relationship Id=\"rId1\" Type=\"$OFFICE/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            part("xl/workbook.xml", "<workbook xmlns=\"$MAIN\" xmlns:r=\"$OFFICE\"><sheets><sheet name=\"$PEOPLE\" sheetId=\"1\" r:id=\"rId1\"/><sheet name=\"$ORIGINAL\" sheetId=\"2\" state=\"hidden\" r:id=\"rId2\"/></sheets></workbook>")
            part("xl/_rels/workbook.xml.rels", "<Relationships xmlns=\"$PACKAGE\"><Relationship Id=\"rId1\" Type=\"$OFFICE/worksheet\" Target=\"worksheets/sheet1.xml\"/><Relationship Id=\"rId2\" Type=\"$OFFICE/worksheet\" Target=\"worksheets/sheet2.xml\"/><Relationship Id=\"rId3\" Type=\"$OFFICE/styles\" Target=\"styles.xml\"/></Relationships>")
            // every cell is text (49), so Excel leaves +91 and leading zeros alone
            part("xl/styles.xml", "<styleSheet xmlns=\"$MAIN\"><fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts><fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF0B9A4A\"/></patternFill></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"3\"><xf numFmtId=\"0\" xfId=\"0\"/><xf numFmtId=\"49\" xfId=\"0\" applyNumberFormat=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\"/></xf><xf numFmtId=\"49\" fontId=\"1\" fillId=\"2\" xfId=\"0\" applyNumberFormat=\"1\" applyFont=\"1\" applyFill=\"1\"/></cellXfs></styleSheet>")
            fun cells() = buildString { rows.forEachIndexed { r, row -> append("<row r=\"${r + 1}\">"); row.forEachIndexed { i, v -> if (v.isNotEmpty()) append("<c r=\"${letters(i)}${r + 1}\" s=\"${if (r == 0) 2 else 1}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${escape(v)}</t></is></c>") }; append("</row>") } }
            val body = cells(); val last = letters(columns.lastIndex)
            // the ID column is hidden but inside the filter range, so it moves with its row when the sheet is sorted
            part("xl/worksheets/sheet1.xml", "<worksheet xmlns=\"$MAIN\"><sheetViews><sheetView workbookViewId=\"0\"><pane xSplit=\"3\" ySplit=\"1\" topLeftCell=\"D2\" activePane=\"bottomRight\" state=\"frozen\"/></sheetView></sheetViews><cols>" +
                columns.mapIndexed { i, c -> "<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"${c.width}\" style=\"1\" customWidth=\"1\"${if (i == 0) " hidden=\"1\"" else ""}/>" }.joinToString("") + "</cols><sheetData>$body</sheetData><autoFilter ref=\"A1:$last${rows.size}\"/></worksheet>")
            part("xl/worksheets/sheet2.xml", "<worksheet xmlns=\"$MAIN\"><sheetData>$body</sheetData></worksheet>")
        }
        return out.toByteArray()
    }

    private const val HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
    private const val MAIN = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    private const val OFFICE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val PACKAGE = "http://schemas.openxmlformats.org/package/2006/relationships"
    private val CODE = Regex("_x([0-9A-Fa-f]{4})_")

    /** The form both pages hold, so a cell nobody touched always matches. */
    private fun clean(s: String): String = s.replace("\r\n", "\n").replace('\r', '\n').filter { it >= ' ' && it != '\uFFFE' && it != '\uFFFF' || it == '\n' || it == '\t' }.trim().let { t -> if (t.length <= LIMIT) t else t.take(if (t[LIMIT - 1].isHighSurrogate()) LIMIT - 1 else LIMIT) }
    private fun escape(s: String) = CODE.replace(s) { "_x005F" + it.value }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    private fun letters(i: Int): String = if (i < 26) "${'A' + i}" else letters(i / 26 - 1) + ('A' + i % 26)

    // ---------- reading ----------

    fun isSheet(bytes: ByteArray) = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() && bytes[2].toInt() == 3

    /** A cell as text. Excel turns a typed number or date into a number, and [number] says so. */
    private class Cell(val text: String, val number: Boolean, val from1904: Boolean = false)
    private class Page(val heads: List<String>, val rows: List<Map<String, Cell>>)

    private fun parse(bytes: ByteArray, on: DefaultHandler) = SAXParserFactory.newInstance().apply { isNamespaceAware = false }.newSAXParser().parse(ByteArrayInputStream(bytes), on)

    private fun open(bytes: ByteArray): Pair<Page, Page?> {
        val parts = HashMap<String, ByteArray>(); var total = 0L
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (!e.name.endsWith(".xml") && !e.name.endsWith(".rels")) continue
                    val part = ByteArrayOutputStream(); val buffer = ByteArray(16_384)
                    while (true) { val n = zip.read(buffer); if (n < 0) break; total += n; if (total > MOST) throw SheetException("This file is too big"); part.write(buffer, 0, n) }
                    // spreadsheets never declare a document type; files that do can make a reader fetch or repeat things
                    if (String(part.toByteArray(), 0, minOf(part.size(), 2000), Charsets.ISO_8859_1).contains("<!DOCTYPE", true)) throw SheetException("This file can't be read safely")
                    parts[e.name.removePrefix("/")] = part.toByteArray()
                }
            }
            val book = parts["xl/workbook.xml"] ?: throw SheetException("This isn't an Excel file")
            val targets = HashMap<String, String>(); val names = ArrayList<Pair<String, String>>(); var from1904 = false
            parse(parts["xl/_rels/workbook.xml.rels"] ?: throw SheetException("This Excel file is damaged"), object : DefaultHandler() {
                override fun startElement(u: String?, l: String?, q: String, a: Attributes) { if (q.endsWith("Relationship")) targets[a.getValue("Id")] = a.getValue("Target").removePrefix("/").let { if (it.startsWith("xl/")) it else "xl/$it" } }
            })
            parse(book, object : DefaultHandler() {
                override fun startElement(u: String?, l: String?, q: String, a: Attributes) { when (q.substringAfter(':')) { "sheet" -> names += a.getValue("name") to a.getValue("r:id"); "workbookPr" -> from1904 = a.getValue("date1904") in setOf("1", "true") } }
            })
            val shared = ArrayList<String>()
            parts["xl/sharedStrings.xml"]?.let { parse(it, Strings(shared)) }
            fun page(name: String) = names.firstOrNull { it.first.equals(name, true) }?.let { parts[targets[it.second]] }?.let { Rows(shared, from1904).also { r -> parse(it, r) }.page() }
            val people = page(PEOPLE) ?: names.firstOrNull { it.first != ORIGINAL }?.let { page(it.first) } ?: throw SheetException("There is no page called People in this file")
            return people to page(ORIGINAL)
        } catch (e: SheetException) { throw e } catch (e: Exception) { throw SheetException("This Excel file is damaged") }
    }

    private fun decode(s: String) = CODE.replace(s) { it.groupValues[1].toInt(16).toChar().toString() }

    private class Strings(val out: MutableList<String>) : DefaultHandler() {
        private val text = StringBuilder(); private var inText = false; private var sound = false // furigana is not part of the value
        override fun startElement(u: String?, l: String?, q: String, a: Attributes) { when (q.substringAfter(':')) { "si" -> text.setLength(0); "rPh" -> sound = true; "t" -> inText = !sound } }
        override fun characters(c: CharArray, s: Int, n: Int) { if (inText) text.append(c, s, n) }
        override fun endElement(u: String?, l: String?, q: String) { when (q.substringAfter(':')) { "t" -> inText = false; "rPh" -> sound = false; "si" -> out += decode(text.toString()) } }
    }

    private class Rows(val shared: List<String>, val from1904: Boolean) : DefaultHandler() {
        private val rows = ArrayList<Map<Int, Cell>>(); private var row = HashMap<Int, Cell>(); private var at = -1; private var type = ""; private val text = StringBuilder(); private var on = false
        override fun startElement(u: String?, l: String?, q: String, a: Attributes) {
            when (q.substringAfter(':')) {
                "row" -> { row = HashMap(); at = -1 }
                "c" -> { type = a.getValue("t").orEmpty(); text.setLength(0); val ref = a.getValue("r"); at = if (ref == null) at + 1 else ref.takeWhile { it.isLetter() }.fold(0) { n, ch -> n * 26 + (ch.uppercaseChar() - 'A' + 1) } - 1 }
                "v", "t" -> on = true
            }
        }
        override fun characters(c: CharArray, s: Int, n: Int) { if (on) text.append(c, s, n) }
        override fun endElement(u: String?, l: String?, q: String) {
            when (q.substringAfter(':')) {
                "v", "t" -> on = false
                "c" -> if (text.isNotEmpty()) {
                    val raw = text.toString()
                    row[at] = when (type) {
                        "s" -> Cell(clean(shared[raw.trim().toInt()]), false); "inlineStr", "str" -> Cell(clean(decode(raw)), false); "b" -> Cell(if (raw == "1") "Yes" else "No", false); "e" -> Cell("", false)
                        "d" -> Cell(raw.take(10), false)
                        else -> Cell(BigDecimal(raw.trim()).stripTrailingZeros().toPlainString(), true, from1904)
                    }
                }
                "row" -> rows += row
            }
        }
        fun page(): Page {
            val heads = rows.firstOrNull().orEmpty().mapValues { it.value.text }
            return Page(heads.values.toList(), rows.drop(1).map { r -> r.mapNotNull { (i, c) -> heads[i]?.let { it.lowercase() to c } }.toMap() }.filter { r -> r.values.any { it.text.isNotEmpty() } })
        }
    }

    // ---------- working out what changed ----------

    private val DAY_FIRST = Regex("(\\d{1,2})[/. -](\\d{1,2})[/. -](\\d{4})")
    private val WORDS = Regex("(\\d{1,2})[ -]([A-Za-z]{3,9})[ ,-]+(\\d{4})")
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** A birthday however it was typed, day first as in India. Null if it isn't a date. */
    private fun date(c: Cell): String? = runCatching {
        val s = c.text
        when {
            c.number -> (if (c.from1904) LocalDate.of(1904, 1, 1) else LocalDate.of(1899, 12, 30)).plusDays(BigDecimal(s).toLong()).also { require(it.year in 1900..2100) }.toString()
            Regex("--\\d{2}-\\d{2}").matches(s) -> s
            Regex("\\d{4}-\\d{2}-\\d{2}").matches(s) -> LocalDate.parse(s).toString()
            else -> DAY_FIRST.matchEntire(s)?.destructured?.let { (d, m, y) -> LocalDate.of(y.toInt(), m.toInt(), d.toInt()).toString() }
                ?: WORDS.matchEntire(s)?.destructured?.let { (d, m, y) -> LocalDate.of(y.toInt(), MONTHS.indexOf(m.take(3).lowercase()) + 1, d.toInt()).toString() }
        }
    }.getOrNull()

    fun plan(bytes: ByteArray, current: List<Contact>): SheetPlan {
        val (people, original) = open(bytes)
        val heads = people.heads.map { it.lowercase() }
        if ("id" !in heads || "first name" !in heads) throw SheetException("This Excel file wasn't saved from this app, or its headings were changed")
        val book = current.associateBy { it.id }
        val phones = heads.count { Regex("number \\d+").matches(it) }; val emails = heads.count { Regex("email \\d+").matches(it) }
        val known = columns(maxOf(phones, 40), maxOf(emails, 40)).associateBy { it.name.lowercase() }
        val problems = ArrayList<String>()
        people.heads.filter { it.isNotEmpty() && it.lowercase() !in known }.forEach { problems += "The column \"$it\" isn't used" }
        val was = original?.rows.orEmpty().mapNotNull { r -> r["id"]?.text?.let { it to r } }.toMap()

        val edits = ArrayList<SheetEdit>(); val added = ArrayList<Contact>(); val seen = HashSet<String>()
        for (row in people.rows) {
            val id = row["id"]?.text.orEmpty(); val c = book[id]
            fun now(h: String) = row[h]?.text.orEmpty()
            val name = listOf(now("first name"), now("family name")).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { now("number 1") }.ifEmpty { "A row without a name" }
            if (id.isNotEmpty() && c == null && id in was) { problems += "$name was deleted on the phone, so that row was left out"; continue }
            val fresh = c == null || !seen.add(id) // no ID, or a copied row: someone new
            val base = if (fresh) Contact() else c
            val before: (String) -> String = { h -> if (fresh) "" else was[id]?.let { if (h in original!!.heads.map(String::lowercase)) it[h]?.text.orEmpty() else null } ?: clean(known.getValue(h).read(c)) }
            val changed = heads.filter { it in known && it != "id" && now(it) != before(it) }.toSet()
            if (changed.isEmpty()) continue
            val after = change(base, changed, before, row, name, problems).tidy()
            if (fresh) { if (after.hasContent) added += after; continue }
            if (!after.hasContent) { problems += "$name has nothing left, so that row was left out"; continue }
            if (after == base) continue // the phone already has the same change
            edits += SheetEdit(base, after, known.values.filter { it.name.lowercase() in changed }.mapNotNull { col ->
                val a = col.read(base); val b = col.read(after); if (a == b) null else if (a.isEmpty()) "${col.name}: ${short(b)}" else if (b.isEmpty()) "${col.name}: ${short(a)} removed" else "${col.name}: ${short(a)} is now ${short(b)}"
            }.ifEmpty { listOf("Details changed") })
        }
        val left = people.rows.mapNotNull { it["id"]?.text }.toSet()
        return SheetPlan(edits, added, was.keys.filter { it !in left }.mapNotNull(book::get), problems)
    }

    private fun short(s: String) = s.replace('\n', ' ').let { if (it.length > 60) it.take(57) + "…" else it }

    private fun change(c: Contact, changed: Set<String>, before: (String) -> String, row: Map<String, Cell>, who: String, problems: MutableList<String>): Contact {
        fun now(h: String) = row[h]?.text.orEmpty()
        var out = c
        if ("first name" in changed || "family name" in changed) {
            val given = if ("first name" in changed) now("first name") else first(c)
            val family = if ("family name" in changed) now("family name") else c.name.family
            out = out.copy(name = c.name.copy(given = given, family = family), displayName = "")
        }
        /** Finds the old value on the person as they are now, so a list changed on the phone since is not mixed up. */
        fun entries(list: List<Entry>, head: String, type: String?): List<Entry> {
            val result = list.toMutableList(); val gone = ArrayList<Entry>()
            for (i in 1..40) {
                val h = "$head $i"; val t = type?.let { "$it $i" }
                if (h !in changed && (t == null || t !in changed)) continue
                val old = before(h); val value = if (h in changed) now(h) else old; val at = if (old.isEmpty()) -1 else result.indexOfFirst { clean(it.value) == old && it !in gone }
                val label = t?.takeIf { it in changed }?.let { now(it).lowercase() }
                if (at >= 0) { if (value.isEmpty()) gone += result[at] else result[at] = result[at].copy(value = value, label = label ?: result[at].label) }
                else if (value.isNotEmpty() && h in changed) result += Entry(value, label ?: if (type != null) "mobile" else "")
            }
            return result - gone.toSet()
        }
        out = out.copy(phones = entries(out.phones, "number", "type"), emails = entries(out.emails, "email", null))
        if ("company" in changed) out = out.copy(company = now("company"))
        if ("work" in changed) out = out.copy(jobTitle = now("work"))
        if ("birthday" in changed) {
            val rest = out.dates.filter { it.label != "birthday" }
            val day = row["birthday"]?.takeIf { it.text.isNotEmpty() }
            if (day == null) out = out.copy(dates = rest) else date(day)?.let { out = out.copy(dates = listOf(Entry(it, "birthday")) + rest) } ?: run { problems += "$who: \"${day.text}\" isn't a date, so the birthday was left as it is" }
        }
        if ("groups" in changed) out = out.copy(groups = now("groups").split(if (';' in now("groups")) ';' else ',').map { it.trim() }.filter { it.isNotEmpty() })
        if (listOf("street", "city", "state", "pin code", "country").any { it in changed }) {
            val a = out.addresses.firstOrNull() ?: Address(label = "home"); fun part(h: String, old: String) = if (h in changed) now(h) else old
            out = out.copy(addresses = listOf(a.copy(street = part("street", a.street), city = part("city", a.city), region = part("state", a.region), postcode = part("pin code", a.postcode), country = part("country", a.country))) + out.addresses.drop(1))
        }
        if ("website" in changed) out = out.copy(websites = (if (now("website").isEmpty()) emptyList() else listOf((out.websites.firstOrNull() ?: Entry("")).copy(value = now("website")))) + out.websites.drop(1))
        if ("notes" in changed) out = out.copy(notes = listOf(now("notes")).filter { it.isNotEmpty() })
        return out
    }
}
