package com.adabala.parichayalu.core

// Rules a person can make, run and keep: "names starting with Nagaram HC: move that to a group".

/** A detail that a rule can look at or change. */
enum class Field(val title: String, val word: String, val text: Boolean, val clears: Boolean = true) {
    NAME("Name", "name", true, false), COMPANY("Company", "company", true), WORK("Work", "work", true), AREA("Area", "area", true), NUMBER("Number", "number", true), EMAIL("Email", "email", true), NOTE("Notes", "note", true), NICKNAME("Nickname", "nickname", true), GROUP("Group", "group", true),
    ADDRESS("Whole address", "address", false), BIRTHDAY("Birthday", "birthday", false), WEBSITE("Website", "website", false), PAST("Past companies", "past", false), REMINDER("Reminders", "reminder", false), PHOTO("Photo", "photo", false);
}
enum class How(val title: String, val word: String, val asks: Boolean = true) { STARTS("starts with", "starts"), ENDS("ends with", "ends"), HAS("contains", "has"), IS("is exactly", "is"), EMPTY("is empty", "empty", false), FILLED("is filled in", "filled", false) }
enum class Do(val title: String, val word: String) {
    MOVE("Move those words to…", "move"), REMOVE("Remove those words", "remove"), REPLACE("Replace those words with…", "replace"), CLEAR("Empty a field", "clear"), SET("Fill in a field", "set"), JOIN("Add to a group", "join"), LEAVE("Take out of a group", "leave"),
    CALL("Call them by…", "call"), CODE("Add the country code", "code"), FORMAT("Write numbers the same way", "format"), CAPITALS("Tidy capitals in the name", "capitals"), PLAIN("Take emoji and symbols out of the name", "plain"), DELETE("Delete these people", "delete");
    /** Changes the words that were matched, so there must be some. */
    val edits get() = this == MOVE || this == REMOVE || this == REPLACE
}

data class Test(val field: Field, val how: How, val text: String = "")
data class Step(val act: Do, val field: Field? = null, val spot: Spot? = null, val way: Way? = null, val text: String = "")

/** [auto] applies it to people added from now on. */
data class Rule(val id: String, val tests: List<Test>, val steps: List<Step>, val auto: Boolean = false) {
    private val words get() = tests.firstOrNull { it.how.asks && it.text.isNotBlank() }
    val deletes get() = steps.any { it.act == Do.DELETE }
    /** What is still missing, in words, or null when it's ready to run. */
    fun missing(): String? = when {
        tests.any { it.how.asks && it.text.isBlank() } -> "Say what to look for"
        steps.isEmpty() -> "Choose what to do"
        tests.isEmpty() && deletes -> "Say who to delete"
        steps.any { it.act.edits } && words == null -> "Say which words to look for"
        steps.any { it.act.edits } && words!!.field == Field.GROUP -> "Words can't be taken out of a group's name here. Rename the group instead"
        steps.any { (it.act == Do.JOIN || it.act == Do.LEAVE || it.act == Do.SET) && it.text.isBlank() } -> "Fill in the last box"
        steps.any { (it.act == Do.CLEAR || it.act == Do.SET) && it.field == null || it.act == Do.CALL && it.way == null || it.act == Do.MOVE && it.spot == null } -> "Choose which"
        else -> null
    }

    fun fits(c: Contact, phones: Phones): Boolean = tests.all { t -> t.fits(c, phones, whole = steps.any { it.act.edits } && t == words) }

    /** One person after the rule, or null when it doesn't fit or changes nothing. */
    fun run(c: Contact, phones: Phones): Edit? {
        if (deletes || !fits(c, phones)) return null
        var out = c
        for (s in steps) out = step(out, s, phones) ?: return null
        return edit(c, out)
    }

    private fun step(c: Contact, s: Step, phones: Phones): Contact? = when (s.act) {
        Do.REMOVE -> words?.let { c.swap(it, "", phones) }
        Do.REPLACE -> words?.let { c.swap(it, s.text, phones) }
        Do.MOVE -> words?.let { w -> (if (w.field == Field.NAME || w.how != How.IS) c.swap(w, "", phones) else c.clear(w.field))?.put(s.spot!!, s.text.ifBlank { w.text.trim() }) }
        Do.CLEAR -> c.clear(s.field!!); Do.SET -> c.set(s.field!!, s.text.trim())
        Do.JOIN -> c.put(Spot.GROUP, s.text.trim()); Do.LEAVE -> c.copy(groups = c.groups.filter { !alike(it, s.text) }); Do.CALL -> c.withCallBy(s.way)
        Do.CODE -> c.coded(phones); Do.FORMAT -> c.copy(phones = c.phones.map { it.copy(value = written(it.value, phones)) }); Do.CAPITALS -> c.properName(); Do.PLAIN -> c.copy(name = with(c.name) { Name(plain(prefix), plain(given), plain(middle), plain(family), plain(suffix)) }, displayName = plain(c.displayName)); Do.DELETE -> null
    }

    /** The same rule after the group [old] was given the name [new], so it doesn't quietly stop working or bring the old group back. */
    fun renamed(old: String, new: String): Rule = copy(
        tests = tests.map { if (it.field == Field.GROUP && it.how == How.IS && alike(it.text, old)) it.copy(text = new) else it },
        steps = steps.map { s -> if ((s.act == Do.JOIN || s.act == Do.LEAVE || s.act == Do.MOVE && s.spot == Spot.GROUP || s.act == Do.SET && s.field == Field.GROUP) && s.text.isNotBlank() && alike(s.text, old)) s.copy(text = new) else s })

    /** The rule in one sentence. */
    val title: String get() {
        val who = tests.joinToString(" and ") { t -> t.field.title.lowercase() + " " + t.how.title + if (t.how.asks) " \"${t.text.trim()}\"" else "" }.ifEmpty { "everyone" }
        val what = steps.joinToString(", ") { s -> when (s.act) { Do.MOVE -> "move it to " + if (s.spot == Spot.GROUP) "the group \"${s.text.ifBlank { words?.text?.trim().orEmpty() }}\"" else s.spot?.title?.lowercase()?.replace("their", "the").orEmpty(); Do.REMOVE -> "remove it"; Do.REPLACE -> "replace it with \"${s.text}\""; Do.CLEAR -> "empty the ${s.field?.title?.lowercase()}"; Do.SET -> "set the ${s.field?.title?.lowercase()} to \"${s.text}\""
            Do.JOIN -> "add to \"${s.text}\""; Do.LEAVE -> "take out of \"${s.text}\""; Do.CALL -> "call by ${s.way?.title}"; Do.CODE -> "add the country code"; Do.FORMAT -> "write numbers the same way"; Do.CAPITALS -> "tidy the capitals"; Do.PLAIN -> "take out emoji and symbols"; Do.DELETE -> "delete" } }
        return "If $who: $what".replaceFirst("If everyone:", "Everyone:")
    }

    /** As lines of plain text, which is how rules are kept and how Medha writes them. */
    fun write(): String = (tests.map { "if ${it.field.word} ${it.how.word} ${it.text.trim()}".trim() } + steps.map { s -> listOfNotNull("then", s.act.word, s.field?.word, s.spot?.name?.lowercase(), s.way?.name?.lowercase(), s.text.trim().ifEmpty { null }).joinToString(" ") }).joinToString("\n")

    companion object {
        /** Reads what [write] made. Lines it doesn't understand are left out, and null means nothing usable was there. */
        fun read(text: String, id: String, auto: Boolean = false): Rule? {
            val tests = ArrayList<Test>(); val steps = ArrayList<Step>()
            for (line in text.lines()) {
                val w = line.trim().trim('-', '*', '`', '•').trim().split(Regex("\\s+")); fun rest(n: Int) = w.drop(n).joinToString(" ").trim().trim('"', '\'', '“', '”')
                fun field(s: String?) = s?.lowercase()?.let { x -> Field.entries.firstOrNull { it.word == x || it.word + "s" == x || it.title.lowercase() == x } }
                when (w[0].lowercase().trimEnd(':')) {
                    "if", "and" -> { val f = field(w.getOrNull(1)) ?: return null; val h = How.entries.firstOrNull { it.word == w.getOrNull(2)?.lowercase() } ?: return null; val t = rest(3).let { if (it.startsWith("with ", true)) it.drop(5) else it }; if (!f.text || h.asks && t.isBlank()) return null; tests += Test(f, h, if (h.asks) t else "") }
                    "then" -> { val a = Do.entries.firstOrNull { it.word == w.getOrNull(1)?.lowercase() } ?: return null
                        steps += when (a) {
                            Do.CLEAR -> Step(a, field = field(w.getOrNull(2))?.takeIf { it.clears } ?: return null)
                            Do.SET -> Step(a, field = field(w.getOrNull(2))?.takeIf { it in SETS } ?: return null, text = rest(3))
                            Do.MOVE -> Step(a, spot = Spot.entries.firstOrNull { it.name.equals(w.getOrNull(2), true) && it != Spot.GONE } ?: return null, text = rest(3))
                            Do.CALL -> Step(a, way = Way.entries.firstOrNull { it.name.equals(w.getOrNull(2), true) } ?: return null)
                            Do.REPLACE, Do.JOIN, Do.LEAVE -> Step(a, text = rest(2)); else -> Step(a)
                        } }
                }
            }
            return Rule(id, tests, steps, auto).takeIf { steps.isNotEmpty() }
        }
        /** Fields that can be given one value for many people. */
        val SETS = listOf(Field.COMPANY, Field.WORK, Field.AREA, Field.NOTE)
    }
}

/** Ready-made starting points. A blank text is for the person to fill in. */
val STARTERS: List<Pair<String, Rule>> = listOf(
    "Move words out of names into a group" to Rule("s1", listOf(Test(Field.NAME, How.STARTS)), listOf(Step(Do.MOVE, spot = Spot.GROUP))),
    "Find and replace" to Rule("s2", listOf(Test(Field.COMPANY, How.HAS)), listOf(Step(Do.REPLACE))),
    "Empty a field for a group" to Rule("s3", listOf(Test(Field.GROUP, How.IS)), listOf(Step(Do.CLEAR, field = Field.COMPANY))),
    "Fill in a field for a group" to Rule("s4", listOf(Test(Field.GROUP, How.IS)), listOf(Step(Do.SET, field = Field.AREA))),
    "Put everyone from a company in a group" to Rule("s5", listOf(Test(Field.COMPANY, How.IS)), listOf(Step(Do.JOIN))),
    "Delete people by number" to Rule("s6", listOf(Test(Field.NUMBER, How.STARTS)), listOf(Step(Do.DELETE))),
    "Call a group by WhatsApp" to Rule("s7", listOf(Test(Field.GROUP, How.IS)), listOf(Step(Do.CALL, way = Way.WHATSAPP))),
    "Write all numbers the same way" to Rule("s8", emptyList(), listOf(Step(Do.FORMAT))),
    "Take emoji and symbols out of names" to Rule("s9", emptyList(), listOf(Step(Do.PLAIN))),
)

// ---------- matching ----------

/** H.C., HC- and hc are the same to a person, so they are here too. */
private fun solid(ch: Char) = ch.isLetterOrDigit() || Character.getType(ch).toByte().let { it == Character.NON_SPACING_MARK || it == Character.COMBINING_SPACING_MARK }
fun squash(s: String) = buildString { s.forEach { if (solid(it)) append(it.lowercaseChar()) } }
private fun alike(a: String, b: String) = squash(a) == squash(b) || Telugu.fold(a.trim()) == Telugu.fold(b.trim())

/** Where [words] stand in [text], or null. With [whole], only complete words count. */
fun place(text: String, words: String, how: How, whole: Boolean): IntRange? {
    val at = ArrayList<Int>(); val flat = StringBuilder(); text.forEachIndexed { i, ch -> if (solid(ch)) { flat.append(ch.lowercaseChar()); at += i } }
    val w = squash(words); if (w.isEmpty() || w.length > flat.length) return null
    fun ok(i: Int): Boolean {
        val a = at[i]; val b = at[i + w.length - 1]
        return !whole || (a == 0 || !solid(text[a - 1])) && (b == text.lastIndex || !solid(text[b + 1]))
    }
    val i = when (how) {
        How.STARTS -> if (flat.startsWith(w) && ok(0)) 0 else -1
        How.ENDS -> if (flat.endsWith(w) && ok(flat.length - w.length)) flat.length - w.length else -1
        How.IS -> if (flat.toString() == w) 0 else -1
        // even part of a word must begin where a word begins, so "amex" isn't found in "Framex"
        else -> generateSequence(flat.lastIndexOf(w)) { if (it <= 0) -1 else flat.lastIndexOf(w, it - 1) }.takeWhile { it >= 0 }.firstOrNull { if (whole) ok(it) else at[it] == 0 || !solid(text[at[it] - 1]) } ?: -1
    }
    return if (i < 0) null else at[i]..at[i + w.length - 1]
}

private val JOINS = charArrayOf(' ', '-', ',', '.', '/', '|', ':', '_', '–', '—', '~', '*')
private fun cut(text: String, r: IntRange, new: String): String {
    var a = text.substring(0, r.first); var b = text.substring(r.last + 1)
    if (new.isNotEmpty()) return (a + new + b).trim()
    a = a.trimEnd(*JOINS, '(', '['); b = b.trimStart(*JOINS, ')', ']')
    return clean(listOf(a, b).filter { it.isNotBlank() }.joinToString(" "))
}
/** Tidies what is left after words were taken out: no empty or half brackets, no loose marks at the ends. */
private fun clean(t: String): String {
    var s = t.replace(Regex("[(\\[]\\s*[)\\]]"), " ")
    if (s.count { it == '(' } != s.count { it == ')' }) s = s.replace("(", " ").replace(")", " ")
    if (s.count { it == '[' } != s.count { it == ']' }) s = s.replace("[", " ").replace("]", " ")
    s = s.replace(Regex("\\s{2,}"), " ").trim(*JOINS)
    if (s.startsWith('(') && s.endsWith(')') && s.count { it == '(' } == 1) s = s.drop(1).dropLast(1)
    return s.trim(*JOINS)
}

/** The name with [words] taken out or changed, whichever parts of it they are spread over. Null when they aren't there, or nothing would be left. */
internal fun Contact.renamed(words: String, how: How, new: String): Contact? {
    val parts = listOf(name.prefix, name.given, name.middle, name.family, name.suffix)
    val shown = if (displayName.isBlank()) null else cut(displayName, com.adabala.parichayalu.core.place(displayName, words, how, true) ?: return null, new)
    var now: Name? = null
    if (name.full.isNotBlank()) {
        val owner = ArrayList<Int>(); val all = StringBuilder()
        parts.forEachIndexed { i, p -> if (p.isNotBlank()) { if (all.isNotEmpty()) { all.append(' '); owner += -1 }; p.trim().forEach { all.append(it); owner += i } } }
        com.adabala.parichayalu.core.place(all.toString(), words, how, true)?.let { r ->
            val put = owner[r.first]; val whole = cut(all.toString(), r, new)
            val left = parts.indices.map { i -> val own = all.indices.filter { owner[it] == i && it !in r }; val text = own.joinToString("") { all[it].toString() }
                (if (i == put && new.isNotEmpty()) { val before = own.filter { it < r.first }.joinToString("") { all[it].toString() }; before + new + text.drop(before.length) } else text).let { if (new.isEmpty()) clean(it) else it.trim() } }
            now = if (whole.isEmpty()) Name() else Name(left[0], left[1], left[2], left[3], left[4]).let { if (it.given.isEmpty() && it.family.isNotEmpty()) it.copy(given = it.family, family = "") else it }
        }
        if (now == null && shown == null) return null
    }
    if (shown?.isEmpty() == true || shown == null && now?.full.isNullOrBlank()) return null
    return copy(name = now ?: name, displayName = shown.orEmpty())
}

private fun digits(s: String) = s.filter { it.isDigit() }
private fun numberFits(raw: String, t: Test, phones: Phones): Boolean {
    val want = digits(t.text); if (want.isEmpty()) return false
    val full = phones.normalize(raw); val forms = if (t.text.trim().startsWith("+")) listOf(digits(full)) else listOf(digits(raw), digits(full).removePrefix(Countries.home.code).takeIf { full.startsWith("+" + Countries.home.code) }, digits(full)).filterNotNull()
    return when (t.how) { How.STARTS -> forms.any { it.startsWith(want) }; How.ENDS -> forms.any { it.endsWith(want) }; How.IS -> phones.normalize(t.text) == full; else -> forms.any { want in it } }
}
private fun mailFits(v: String, t: Test): Boolean { val a = v.trim().lowercase(); val b = t.text.trim().lowercase(); return b.isNotEmpty() && when (t.how) { How.STARTS -> a.startsWith(b); How.ENDS -> a.endsWith(b); How.IS -> a == b; else -> b in a } }

private fun Contact.values(f: Field): List<String> = when (f) {
    Field.NAME -> listOf(displayName.ifBlank { name.full }); Field.COMPANY -> listOf(company); Field.WORK -> listOf(jobTitle); Field.AREA -> listOf(area); Field.NUMBER -> phones.map { it.value }; Field.EMAIL -> emails.map { it.value }
    Field.NOTE -> notes; Field.NICKNAME -> nicknames; Field.GROUP -> groups; else -> emptyList()
}.filter { it.isNotBlank() }

internal fun Test.fits(c: Contact, phones: Phones, whole: Boolean): Boolean {
    val all = c.values(field)
    return when {
        how == How.EMPTY -> all.isEmpty(); how == How.FILLED -> all.isNotEmpty()
        field == Field.NUMBER -> all.any { numberFits(it, this, phones) }; field == Field.EMAIL -> all.any { mailFits(it, this) }
        else -> all.any { v -> place(v, text, how, whole) != null || how == How.IS && alike(v, text) }
    }
}

/** Takes the matched words out of their field, or puts [new] in their place. For numbers and emails, removing takes the whole entry. */
private fun Contact.swap(t: Test, new: String, phones: Phones): Contact? {
    fun one(v: String) = place(v, t.text, t.how, true)?.let { cut(v, it, new.trim()) } ?: v
    return when (t.field) {
        Field.NAME -> renamed(t.text, t.how, new.trim()); Field.COMPANY -> copy(company = one(company)); Field.WORK -> copy(jobTitle = one(jobTitle)); Field.AREA -> set(Field.AREA, one(area)); Field.NOTE -> copy(notes = notes.map(::one).filter { it.isNotBlank() }); Field.NICKNAME -> copy(nicknames = nicknames.map(::one).filter { it.isNotBlank() })
        Field.NUMBER -> copy(phones = this.phones.mapNotNull { e -> if (!numberFits(e.value, t, phones)) e else if (new.isBlank()) null else { val d = digits(e.value); val w = digits(t.text); when { t.how == How.IS -> e.copy(value = new.trim()); t.how == How.ENDS && d.endsWith(w) -> e.copy(value = d.dropLast(w.length) + new.trim()); t.how == How.STARTS && d.startsWith(w) -> e.copy(value = new.trim() + d.drop(w.length)); else -> e } } })
        Field.EMAIL -> copy(emails = emails.mapNotNull { e -> if (!mailFits(e.value, t)) e else if (new.isBlank()) null else e.copy(value = e.value.replace(t.text.trim(), new.trim(), true)) })
        else -> null
    }
}

fun Contact.clear(f: Field): Contact = when (f) {
    Field.COMPANY -> copy(company = "", departments = emptyList()); Field.WORK -> copy(jobTitle = ""); Field.AREA -> set(Field.AREA, ""); Field.NUMBER -> copy(phones = emptyList()); Field.EMAIL -> copy(emails = emptyList()); Field.NOTE -> copy(notes = emptyList()); Field.NICKNAME -> copy(nicknames = emptyList()); Field.GROUP -> copy(groups = emptyList())
    Field.ADDRESS -> copy(addresses = emptyList()); Field.BIRTHDAY -> copy(dates = dates.filter { it.label != "birthday" }); Field.WEBSITE -> copy(websites = emptyList()); Field.PAST -> withPast(emptyList()); Field.REMINDER -> withFollowUps(emptyList()); Field.PHOTO -> copy(photo = null); Field.NAME -> this
}
fun Contact.filled(f: Field) = clear(f) != this
fun Contact.set(f: Field, v: String): Contact = when (f) {
    Field.COMPANY -> copy(company = v).let { n -> if (company.isNotBlank() && v.isNotBlank() && !alike(company, v)) n.withPast(pastCompanies + company) else n }; Field.WORK -> copy(jobTitle = v); Field.NOTE -> if (notes.any { it == v }) this else copy(notes = notes + v)
    // the area is one line of the address; the rest stays
    Field.AREA -> addresses.firstOrNull().let { a -> if (a == null) (if (v.isEmpty()) this else copy(addresses = listOf(Address(extended = v)))) else copy(addresses = listOf(if (a.extended.isBlank() && v.isEmpty()) a.copy(city = "") else a.copy(extended = v)) + addresses.drop(1)) }
    else -> this
}

/** One way of writing a number: +91 98480 00077, +1 415 555 0132. Short codes and extensions stay as they are. */
fun written(raw: String, phones: Phones): String {
    if (raw.any { it in ",;*#" || it.isLetter() }) return raw
    val full = phones.normalize(raw); if (!full.startsWith("+")) return raw
    val c = Countries.of(full) ?: return full
    val own = full.drop(1 + c.code.length); if (!raw.trim().startsWith("+") && c == Countries.home && service(own)) return raw; if (own.length !in 7..12) return full
    val cuts = when { c.code == "91" && own.length == 10 -> listOf(5, 5); own.length == 10 -> listOf(3, 3, 4); own.length == 9 -> listOf(3, 3, 3); own.length == 8 -> listOf(4, 4); else -> listOf(own.length - 4, 4) }
    var i = 0; return "+${c.code} " + cuts.joinToString(" ") { n -> own.substring(i, i + n).also { i += n } }
}
private fun plain(s: String) = buildString { var i = 0; while (i < s.length) { val cp = s.codePointAt(i); val t = Character.getType(cp).toByte(); if (!(t == Character.OTHER_SYMBOL || t == Character.SURROGATE || t == Character.MATH_SYMBOL || t == Character.MODIFIER_SYMBOL || t == Character.PRIVATE_USE || cp in 0xFE00..0xFE0F || cp == 0x20E3 || cp in 0x1F000..0x1FAFF)) appendCodePoint(cp); i += Character.charCount(cp) } }.replace(Regex("\\s{2,}"), " ").trim().trim('‍', ' ').ifBlank { s }
