package com.adabala.parichayalu.core

/** One person before and after a change, and what differs, in words. */
typealias Edit = SheetEdit

/** Where a word taken out of a name belongs. */
enum class Spot(val title: String) { COMPANY("Their company"), WORK("Their work"), AREA("Their area"), GROUP("A group"), NICKNAME("A nickname"), GONE("Just remove it") }

/** What differs between two versions of someone, a line each. */
fun differences(a: Contact, b: Contact): List<String> = buildList {
    fun line(what: String, x: String, y: String) { if (x != y) add(if (x.isEmpty()) "$what: $y" else if (y.isEmpty()) "$what: $x removed" else "$what: $x → $y") }
    line("Name", a.label, b.label)
    if (a.label == b.label && a.name != b.name) line("Family name", a.name.family, b.name.family)
    line("Company", a.company, b.company); line("Work", a.jobTitle, b.jobTitle); line("Area", a.area, b.area)
    fun many(one: String, x: List<String>, y: List<String>) {
        val gone = x - y.toSet(); val new = y - x.toSet()
        if (gone.size == new.size) gone.zip(new).forEach { (g, n) -> line(one, g, n) } else { gone.forEach { add("$one: $it removed") }; new.forEach { add("$one: $it") } }
        if (gone.isEmpty() && new.isEmpty() && x.size > y.size) add("$one: repeat removed")
    }
    many("Number", a.phones.map { it.value }, b.phones.map { it.value }); many("Email", a.emails.map { it.value }, b.emails.map { it.value })
    many("Nickname", a.nicknames, b.nicknames); many("Note", a.notes, b.notes)
    (b.groups - a.groups.toSet()).forEach { add("Into $it") }; (a.groups - b.groups.toSet()).forEach { add("Out of $it") }
    if (a.callBy != b.callBy) add("Call by: ${b.callBy?.title ?: "automatic"}")
    if (a.privacy != b.privacy) add("What other apps see changes")
    fun born(c: Contact) = c.dates.firstOrNull { it.label == "birthday" }?.value.orEmpty()
    line("Birthday", born(a), born(b))
    if (a.photo != null && b.photo == null) add("Photo removed")
    if (a.websites.isNotEmpty() && b.websites.isEmpty()) add("Website removed")
    if (a.addresses.isNotEmpty() && b.addresses.isEmpty() && a.area == b.area) add("Address removed")
    if (a.pastCompanies != b.pastCompanies) (b.pastCompanies - a.pastCompanies.toSet()).let { n -> if (n.isEmpty()) add("Past companies removed") else add("Past company: ${n.joinToString()}") }
    if (a.followUps != b.followUps) (b.followUps - a.followUps.toSet()).let { n -> if (n.isEmpty()) add("Reminder removed") else n.forEach { add("Reminder: ${it.what}") } }
    if (isEmpty() && a != b) add("Other details change")
}

fun edit(before: Contact, after: Contact): Edit? { val now = after.tidy(); return if (now == before.tidy() || !now.hasContent) null else Edit(before, now, differences(before.tidy(), now)) }

// ---------- words inside names ----------

private val EDGE = charArrayOf('(', ')', '[', ']', '-', ',', '/', '.', '_', '–', '|', ':')
private fun bare(w: String) = w.trim(*EDGE).lowercase()
private fun words(s: String) = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
fun nameWords(c: Contact): List<String> = words(c.displayName.ifBlank { c.name.full }).map(::bare).filter { it.isNotEmpty() }

/** Takes [phrase] out of the name, whichever parts it is spread over. Null when it isn't there, or when nothing would be left. */
fun Contact.withoutWords(phrase: String): Contact? = renamed(phrase, How.HAS, "")

/** Puts [value] where it belongs. A place already taken by something else is left alone, and the word becomes a note, so nothing is lost. */
fun Contact.put(spot: Spot, value: String): Contact {
    fun same(x: String) = Telugu.fold(x) == Telugu.fold(value)
    fun keep() = if (notes.any { same(it) }) this else copy(notes = notes + value)
    return when (spot) {
        Spot.COMPANY -> if (company.isBlank()) copy(company = value) else if (same(company) || pastCompanies.any(::same)) this else keep()
        Spot.WORK -> if (jobTitle.isBlank()) copy(jobTitle = value) else if (same(jobTitle)) this else keep()
        Spot.AREA -> if (addresses.isEmpty()) copy(addresses = listOf(Address(extended = value))) else if (addresses[0].extended.isBlank()) copy(addresses = listOf(addresses[0].copy(extended = value)) + addresses.drop(1)) else if (same(addresses[0].extended)) this else keep()
        Spot.GROUP -> if (groups.any(::same)) this else copy(groups = groups + value)
        Spot.NICKNAME -> if (nicknames.any(::same)) this else copy(nicknames = nicknames + value)
        Spot.GONE -> this
    }
}

private fun shouting(s: String) = s.any { it.isLetter() } && words(s).any { w -> w.count { it.isLetter() } >= 4 } && s.none { it.isLowerCase() } && s.any { it.isUpperCase() }
private fun whispering(s: String) = s.any { it.isLowerCase() } && s.none { it.isUpperCase() }
/** RAVI KUMAR and ravi kumar become Ravi Kumar. Initials and short forms without a vowel (KTR) stay. */
fun properCase(s: String) = Regex("\\p{L}[\\p{L}\\p{M}']*").replace(s) { m -> val w = m.value; if (w.length <= 3 && w == w.uppercase() && w.none { it in "AEIOUY" }) w else w.take(1).uppercase() + w.drop(1).lowercase() }
internal fun Contact.properName(): Contact = copy(name = with(name) { Name(properCase(prefix), properCase(given), properCase(middle), properCase(family), suffix) }, displayName = properCase(displayName))

/** 1800 and 1860 numbers belong to businesses and never take a country code. */
internal fun service(own: String) = Countries.home.code == "91" && own.startsWith("1")

/** 98480 00077 as +91 98480 00077. Null when it already has a code or isn't a home number. */
fun withCode(raw: String, phones: Phones): String? {
    if (raw.trim().firstOrNull()?.let { it == '+' || it == '＋' } != false || raw.any { it in ",;*#" }) return null
    val full = phones.normalize(raw); val home = "+" + Countries.home.code
    if (!full.startsWith(home) || full.length != home.length + Countries.home.length) return null
    val own = full.removePrefix(home); if (service(own)) return null
    val half = own.length / 2
    return "$home ${own.take(half)} ${own.drop(half)}"
}
internal fun Contact.coded(phones: Phones) = copy(phones = this.phones.map { e -> withCode(e.value, phones)?.let { e.copy(value = it) } ?: e })

// ---------- learning from one edit ----------

/** The same change, ready for everyone else it fits. */
data class Lesson(val title: String, val edits: List<Edit>)

object Lessons {
    private val FREE = setOf("gmail.com", "yahoo.com", "yahoo.co.in", "outlook.com", "hotmail.com", "live.com", "icloud.com", "me.com", "rediffmail.com", "proton.me", "protonmail.com", "aol.com", "msn.com")
    internal fun domains(c: Contact) = c.emails.map { it.value.substringAfter('@', "").lowercase() }.filter { it.isNotEmpty() && it !in FREE }.toSet()

    /** Looks at what changed in one person and finds others who need the same. Null when the change was only about them. */
    fun learn(before: Contact, after: Contact, people: List<Contact>, phones: Phones = Phones()): Lesson? {
        val others = people.filter { it.id != after.id }
        fun lesson(title: (Int) -> String, change: (Contact) -> Contact?): Lesson? = others.mapNotNull { o -> change(o)?.let { edit(o, it) } }.takeIf { it.isNotEmpty() }?.let { Lesson(title(it.size), it) }
        fun more(n: Int, one: String, many: String) = if (n == 1) "1 more $one" else "$n more $many"

        val was = nameWords(before); val now = nameWords(after)
        if (now.isNotEmpty() && was.size > now.size) {
            // the words that left, if they stood together
            val n = was.size - now.size
            val i = (0..now.size).firstOrNull { was.take(it) + was.drop(it + n) == now }
            if (i != null) {
                val phrase = was.drop(i).take(n).joinToString(" "); val f = Telugu.fold(phrase)
                fun gained(a: String, b: String) = b.isNotBlank() && b != a && Telugu.fold(b).let { it == f || f in it }
                val (spot, value) = when {
                    gained(before.company, after.company) -> Spot.COMPANY to after.company
                    gained(before.jobTitle, after.jobTitle) -> Spot.WORK to after.jobTitle
                    gained(before.area, after.area) -> Spot.AREA to after.area
                    else -> (after.groups - before.groups.toSet()).firstOrNull { gained("", it) }?.let { Spot.GROUP to it } ?: (after.nicknames - before.nicknames.toSet()).firstOrNull { gained("", it) }?.let { Spot.NICKNAME to it } ?: (Spot.GONE to phrase)
                }
                lesson({ more(it, "name has \"${value}\" in it", "names have \"${value}\" in them") }) { o -> o.withoutWords(phrase)?.put(spot, value) }?.let { return it }
            }
        }
        if (before.label != after.label && before.label.equals(after.label, true) && (shouting(before.label) || whispering(before.label))) {
            val loud = shouting(before.label)
            lesson({ more(it, "name is", "names are") + if (loud) " all in capitals" else " all in small letters" }) { o -> val s = o.displayName.ifBlank { o.name.full }; if (if (loud) shouting(s) else whispering(s)) o.properName() else null }?.let { return it }
        }
        fun swap(a: String, b: String, what: String, read: (Contact) -> String, write: (Contact, String) -> Contact): Lesson? =
            if (a.isBlank() || b.isBlank() || a == b) null else lesson({ if (it == 1) "1 more person has $what \"$a\"" else "$it more people have $what \"$a\"" }) { o -> if (read(o).trim() == a) write(o, b) else null }
        if (after.pastCompanies.none { it == before.company }) swap(before.company, after.company, "the company", { it.company }) { c, v -> c.copy(company = v) }?.let { return it } // otherwise they only changed jobs
        swap(before.jobTitle, after.jobTitle, "the work", { it.jobTitle }) { c, v -> c.copy(jobTitle = v) }?.takeIf { Telugu.fold(before.jobTitle).let { a -> Telugu.fold(after.jobTitle).let { b -> a in b || b in a } } }?.let { return it }
        if (before.phones.zip(after.phones).any { (a, b) -> a.value != b.value && b.value.trim().startsWith("+") && !a.value.trim().startsWith("+") && phones.same(a.value, b.value) })
            lesson({ if (it == 1) "1 more person has a number without a country code" else "$it more people have numbers without a country code" }) { o -> o.coded(phones).takeIf { it != o } }?.let { return it }
        if (before.company.isBlank() && after.company.isNotBlank()) { val d = domains(after); if (d.isNotEmpty()) lesson({ if (it == 1) "1 more person has the same work email" else "$it more people have the same work email" }) { o -> if (o.company.isBlank() && domains(o).any { it in d }) o.copy(company = after.company) else null }?.let { return it } }
        (after.groups - before.groups.toSet()).singleOrNull()?.let { g -> if (after.company.isNotBlank()) lesson({ if (it == 1) "1 more person is at ${after.company}" else "$it more people are at ${after.company}" }) { o -> if (g !in o.groups && Telugu.fold(o.company) == Telugu.fold(after.company)) o.copy(groups = o.groups + g) else null }?.let { return it } }
        return null
    }
}

// ---------- finding what needs tidying ----------

private val STRAY = Regex("^[~*._,\\-#|/\\s]+|[~*_,\\-#|/\\s]+\$")
private fun neat(s: String) = s.replace(STRAY, "").replace(Regex("\\s{2,}"), " ").ifBlank { s }

private val LEGAL = Regex("[,\\s]+(pvt|private|ltd|limited|inc|llc|llp|plc|corp|corporation|co)\\b\\.?", RegexOption.IGNORE_CASE)
/** The words of a name, with H.C. and HC the same, and "HC-Kiran" two words. */
private fun tokens(c: Contact) = c.displayName.ifBlank { c.name.full }.split(Regex("[\\s\\-_/|,()\\[\\]:]+")).map(::squash).filter { it.isNotEmpty() }

/** Something untidy in the book. Either [edits] put it right, or [word] needs a place, or [people] need a look. */
data class Finding(val key: String, val title: String, val detail: String, val edits: List<Edit> = emptyList(), val word: String? = null, val people: List<Contact> = emptyList(), /** Groups to let go of once they are empty. */ val retire: List<String> = emptyList())

object Tidy {
    /** Common family names and name endings, which are where they belong. Anything else that ends several names is asked about once. */
    private val SURNAMES = ("Reddy Rao Kumar Sharma Naidu Chowdary Chowdhury Choudhary Raju Varma Verma Gupta Singh Patel Shah Nair Menon Iyer Iyengar Pillai Das Dey Sen Bose Ghosh Banerjee Mukherjee Chatterjee Roy Dutta Mishra Pandey Tiwari Dubey Trivedi Joshi Desai Mehta Jain Agarwal Aggarwal Bansal Goyal Mittal " +
        "Khan Ahmed Ahmad Ali Syed Shaik Sheikh Mohammed Mohammad Hussain Begum Fatima Ansari Qureshi Prasad Murthy Murty Sastry Shastri Sarma Goud Gowda Shetty Hegde Kamath Pai Bhat Kulkarni Deshpande Patil Pawar Jadhav Chavan Shinde More Yadav Chauhan Rathore Thakur Malik Kapoor Khanna Malhotra Arora Mehra Chopra Sethi Bhatia Gill Sandhu Kaur Dhillon " +
        "Lakshmi Devi Kumari Rani Priya Sri Sree Babu Krishna Ram Sai Teja Chandra Mohan Venkat Narayana Swamy Swami Gandhi Nath Lal Raj Dev Anand Srinivas Ramesh Suresh Rajesh Mahesh Ganesh Naresh Kiran Ravi Vijay Anil Sunil Smith Jones Brown Williams Johnson Miller Davis Garcia Wilson Thomas George John Joseph Mathew Mathews Philip Jacob Fernandes DSouza Pinto " +
        "Venkata Siva Naga Durga Anjali Anitha Sunitha Kavitha Swathi Divya Pooja Sandeep Praveen Naveen Ajay Sanjay Ashok Manoj Santosh Rahul Rohit Amit Arun Karthik Hari Gopal Satya Surya Bhaskar Madhu Padma Radha Sita Uma Dr Mr Mrs Ms Prof Garu Uncle Aunty Auntie Anna Akka Amma Nanna Bhai Didi Sir Madam Bava Mama Pinni Babai Attha Thatha Tata Jr Sr II III").split(' ').map(Telugu::fold).toSet()

    /** Moves [word] out of every name that has it. */
    fun place(word: String, spot: Spot, people: List<Contact>, value: String = word): List<Edit> = people.mapNotNull { c -> c.withoutWords(word)?.put(spot, value)?.let { edit(c, it) } }

    fun find(people: List<Contact>, phones: Phones = Phones()): List<Finding> = buildList {
        fun some(l: List<Contact>) = l.take(3).joinToString(", ") { it.label } + if (l.size > 3) " and ${l.size - 3} more" else ""
        fun fix(key: String, title: String, change: (Contact) -> Contact?) { val e = people.mapNotNull { c -> change(c)?.let { edit(c, it) } }; if (e.isNotEmpty()) add(Finding(key, title, some(e.map { it.before }), e)) }

        // names that begin or end the same way usually hold a group, a company, a trade or a place
        val shared = LinkedHashMap<Pair<Boolean, String>, MutableList<Contact>>()
        people.forEach { c -> val w = tokens(c); if (w.size >= 2) { for (n in 1..minOf(2, w.size - 1)) shared.getOrPut(false to w.takeLast(n).joinToString(" ")) { ArrayList() } += c; for (n in 1..minOf(3, w.size - 1)) shared.getOrPut(true to w.take(n).joinToString(" ")) { ArrayList() } += c } }
        val companies = people.map { Telugu.fold(it.company) }.filter { it.isNotBlank() }.toSet(); val trades = OneLine.TRADES.map(Telugu::fold).toSet() + people.map { Telugu.fold(it.jobTitle) }.filter { it.isNotBlank() }
        val areas = people.map { Telugu.fold(it.area) }.filter { it.isNotBlank() }.toSet(); val groups = people.flatMap { it.groups }.map(Telugu::fold).toSet()
        val taken = HashSet<String>()
        fun known(f: String) = f in companies || f in trades || f in areas || f in groups
        /** First words are often just first names, so they need more proof than last words. */
        fun odd(first: Boolean, w: String, n: Int): Boolean { val f = Telugu.fold(w); if (w.none { it.isLetter() } || w.length < 2) return false; if (known(f)) return !first || n >= 2 || ' ' in w || f !in SURNAMES
            val all = w.split(' ').map(Telugu::fold); return if (first) (if (all.size > 1) n >= 3 && all.any { it !in SURNAMES } else n >= 6 && f !in SURNAMES) else n >= 3 && f !in SURNAMES }
        shared.entries.filter { (k, l) -> odd(k.first, k.second, l.size) }
            // the longest wording that nearly everyone shares: "Nagaram HC", not "Nagaram"
            .sortedWith(compareByDescending<Map.Entry<Pair<Boolean, String>, List<Contact>>> { known(Telugu.fold(it.key.second)) }.thenByDescending { it.value.size * (1 + it.key.second.split(' ').size) }).forEach { (k, l) ->
                val (first, w) = k; val part = w.split(' '); val key = "$first " + if (first) part.first() else part.last()
                if (key in taken || size >= 8) return@forEach
                taken += key
                val shown = l.map { c -> val t = c.displayName.ifBlank { c.name.full }; place(t, w, if (first) How.STARTS else How.ENDS, true)?.let { t.substring(it) }.orEmpty() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return@forEach
                add(Finding("word $w ${l.size}", if (l.size == 1) "\"$shown\" is part of a name" else "\"$shown\" is in ${l.size} names", some(l) + ". Is it a group, a company, their work or a place?", word = shown, people = l))
            }
        // numbers people typed into the name
        fix("inname", "Numbers and emails typed into names") { c -> val t = c.displayName.ifBlank { c.name.full }; val m = Regex("[+]?\\d[\\d ()-]{8,16}\\d").find(t)?.value?.trim(); val e = Regex("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+").find(t)?.value; val x = m ?: e
            if (x == null) null else c.withoutWords(x)?.let { n -> if (m != null) (if (n.phones.any { phones.same(it.value, m) }) n else n.copy(phones = n.phones + Entry(m, "mobile"))) else n.copy(emails = n.emails + Entry(e!!)) } }
        fix("commas", "Family name first, with a comma") { c -> val t = c.displayName.ifBlank { c.name.full }.trim(); val p = t.split(',').map { it.trim() }; if (p.size == 2 && p.all { it.isNotEmpty() && ' ' !in it && it.all(Char::isLetter) } && Telugu.fold(p[1]) !in trades && !known(Telugu.fold(p[1]))) c.copy(displayName = "", name = Name(given = p[1], family = p[0])) else null }
        fix("codes", "Numbers without a country code") { it.coded(phones).takeIf { n -> n != it } }
        fix("capitals", "Names all in capitals or small letters") { c -> val s = c.displayName.ifBlank { c.name.full }; if (shouting(s) || whispering(s)) c.properName() else null }
        fix("repeats", "The same number or email twice") { c -> val p = c.phones.distinctBy { phones.normalize(it.value).ifEmpty { it.value } }; val e = c.emails.distinctBy { it.value.lowercase() }; if (p.size < c.phones.size || e.size < c.emails.size) c.copy(phones = p, emails = e) else null }
        fix("twice", "Words repeated in names") { Names.once(it) }
        fix("marks", "Stray marks in names") { c -> c.copy(name = Name(neat(c.name.prefix), neat(c.name.given), neat(c.name.middle), neat(c.name.family), neat(c.name.suffix)), displayName = neat(c.displayName)).takeIf { it != c } }
        // one spelling for each company, work, area and group
        fun one(list: List<String>): Map<String, String> = list.filter { it.isNotBlank() }.groupBy { squash(Telugu.fold(it.replace(LEGAL, ""))) }.values.filter { it.toSet().size > 1 }.flatMap { l -> val best = l.groupingBy { it }.eachCount().entries.maxWith(compareBy({ it.value }, { it.key.any(Char::isLowerCase) && it.key.first().isUpperCase() })).key; l.toSet().filter { it != best }.map { it to best } }.toMap()
        val co = one(people.map { it.company }); val jo = one(people.map { it.jobTitle }); val gr = one(people.flatMap { it.groups })
        fix("spellings", "One thing spelled two ways") { c -> c.copy(company = co[c.company] ?: c.company, jobTitle = jo[c.jobTitle] ?: c.jobTitle, groups = c.groups.map { gr[it] ?: it }.distinct()).takeIf { it != c } }
        // what the rest of the book already knows
        val mail = people.filter { it.company.isNotBlank() }.flatMap { c -> Lessons.domains(c).map { it to c.company } }.groupBy({ it.first }, { it.second }).mapNotNull { (d, l) -> l.groupingBy { it }.eachCount().maxBy { it.value }.takeIf { it.value >= 2 && it.value * 10 >= l.size * 8 }?.let { d to it.key } }.toMap()
        fix("mail", "Company known from their work email") { c -> if (c.company.isNotBlank()) null else Lessons.domains(c).firstNotNullOfOrNull { mail[it] }?.let { c.copy(company = it) } }
        val teams = people.filter { it.company.isNotBlank() }.groupBy { Telugu.fold(it.company) }.filterValues { it.size >= 4 }.mapNotNull { (k, l) -> l.flatMap { it.groups }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.takeIf { it.value >= 3 && it.value * 10 >= l.size * 7 && it.value < l.size }?.let { k to it.key } }.toMap()
        fix("teams", "Left out of a group their colleagues are in") { c -> teams[Telugu.fold(c.company)]?.takeIf { c.company.isNotBlank() && it !in c.groups }?.let { c.copy(groups = c.groups + it) } }
        fix("echo", "The same thing said twice") { c -> val nick = c.nicknames.filter { Nicks.worth(c, it) }; val past = c.pastCompanies.filter { Telugu.fold(it) != Telugu.fold(c.company) }; val notes = c.notes.filter { n -> listOf(c.label, c.company, c.jobTitle).none { it.isNotBlank() && it.equals(n.trim(), true) } }
            if (nick.size < c.nicknames.size && c.name.full.isNotBlank() || past.size < c.pastCompanies.size || notes.size < c.notes.size) c.copy(nicknames = if (c.name.full.isNotBlank()) nick else c.nicknames, notes = notes).withPast(past) else null }
        // many small groups named after a trade are easier to use as one, with the trade in each person's work
        val trade = Trades.groups(people.flatMap { it.groups }.distinct()); val home = Trades.home(people)
        if (trade.size > 1 || trade.isNotEmpty() && people.any { home in it.groups }) people.mapNotNull { c -> Trades.move(c, trade, home)?.let { edit(c, it) } }.takeIf { it.isNotEmpty() }?.let { e ->
            val used = trade.keys.filter { g -> e.any { g in it.before.groups } }
            add(Finding("trades", "People in groups named after a trade", used.joinToString(", ") + ". They can share one group, $home, with the trade as their work.", e, retire = used)) }
        fun look(key: String, title: String, test: (Contact) -> Boolean) { val l = people.filter(test); if (l.isNotEmpty()) add(Finding(key, title, some(l), people = l)) }
        look("noway", "No number and no email") { it.phones.isEmpty() && it.emails.isEmpty() }
        look("noname", "Numbers with no name") { it.name.full.isBlank() && it.displayName.isBlank() && it.nicknames.isEmpty() && it.company.isBlank() }
        look("mails", "Emails that can't be right") { c -> c.emails.any { !Regex("[^\\s@,;]+@[^\\s@,;]+\\.[^\\s@,;.]{2,}").matches(it.value.trim()) } }
        look("born", "Birthdays that can't be right") { c -> c.dates.any { d -> d.label == "birthday" && runCatching { !d.value.startsWith("--") && java.time.LocalDate.parse(d.value).let { it > java.time.LocalDate.now() || it.year < 1905 } }.getOrDefault(false) } }
        look("short", "Numbers that look incomplete") { c -> c.phones.any { p -> phones.normalize(p.value).let { n -> !n.startsWith("+") && n.count(Char::isDigit) in 6..9 && !n.startsWith("1800") } } }
    }
}

// ---------- filters and order ----------

enum class Trait(val title: String) {
    NO_GROUP("No group"), NO_COMPANY("No company"), NO_AREA("No area"), NO_PHOTO("No photo"), NO_NUMBER("No number"), NO_NAME("No name"), NO_EMAIL("No email"), NO_BIRTHDAY("No birthday"),
    WITH_PHOTO("With a photo"), WITH_EMAIL("With an email"), WITH_NOTE("With a note"), ABROAD("Other countries"), WHATSAPP("Call by WhatsApp"), QUIET("Not in your call list"), PRIVATE("Private"), TEMPORARY("Temporary"), NEW("New"), EDITED("Edited this week");
}

/** What the call list says about people, worked out once. */
class Talks(people: List<Contact>, calls: List<CallEntry>, private val phones: Phones) {
    private val who = people.asReversed().flatMap { p -> p.phones.map { phones.normalize(it.value) to p.id } }.toMap()
    private val by = calls.filter { it.number.isNotEmpty() }.groupBy { who[phones.normalize(it.number)] }
    val oldest: Long? = calls.minOfOrNull { it.at }
    fun last(c: Contact): Long? = by[c.id]?.maxOf { it.at }
    fun count(c: Contact): Int = by[c.id]?.count { it.seconds > 0 } ?: 0
    fun any(c: Contact) = c.id in by
}

fun Contact.has(t: Trait, phones: Phones, talks: Talks): Boolean = when (t) {
    Trait.NO_GROUP -> groups.isEmpty(); Trait.NO_COMPANY -> company.isBlank(); Trait.NO_AREA -> area.isBlank(); Trait.NO_PHOTO -> photo == null; Trait.NO_NUMBER -> this.phones.isEmpty()
    Trait.NO_NAME -> name.full.isBlank() && displayName.isBlank() && nicknames.isEmpty() && company.isBlank(); Trait.NO_EMAIL -> emails.isEmpty(); Trait.NO_BIRTHDAY -> dates.none { it.label == "birthday" }
    Trait.WITH_PHOTO -> photo != null; Trait.WITH_EMAIL -> emails.isNotEmpty(); Trait.WITH_NOTE -> notes.isNotEmpty(); Trait.ABROAD -> abroad(this, phones) != null
    Trait.WHATSAPP -> callBy == Way.WHATSAPP || callBy == Way.WHATSAPP_VIDEO; Trait.QUIET -> !talks.any(this); Trait.PRIVATE -> privacy == Privacy.PRIVATE; Trait.TEMPORARY -> expiresOn.isNotEmpty()
    Trait.NEW, Trait.EDITED -> false // the app keeps those dates beside the book, not on the person
}

enum class Order(val title: String) { NAME("Name"), ADDED("Recently added"), EDITED("Recently edited"), FAMILY("Family name"), WORK("Work"), COMPANY("Company"), AREA("Area"), LAST("Spoken to lately"), MOST("Spoken to most"), LONGEST("Not spoken to for longest") }

/** [people] arrive A to Z and stay so among equals. Blank details go last. */
fun arrange(people: List<Contact>, by: Order, talks: Talks, stamps: Map<String, Stamp> = emptyMap()): List<Contact> {
    fun text(f: (Contact) -> String) = people.map { it to Telugu.sortKey(f(it)) }.sortedWith(compareBy({ it.second.isEmpty() }, { it.second })).map { it.first }
    return when (by) {
        Order.NAME -> people; Order.ADDED -> people.sortedByDescending { stamps[it.id]?.added ?: 0 }; Order.EDITED -> people.sortedByDescending { stamps[it.id]?.edited ?: 0 }; Order.FAMILY -> text { it.name.family }; Order.WORK -> text { it.jobTitle }; Order.COMPANY -> text { it.company }; Order.AREA -> text { it.area }
        Order.LAST -> people.sortedByDescending { talks.last(it) ?: 0 }; Order.MOST -> people.sortedByDescending { talks.count(it) }; Order.LONGEST -> people.sortedBy { talks.last(it) ?: 0 }
    }
}
