@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.adabala.parichayalu.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.R
import com.adabala.parichayalu.core.*
import java.time.*
import java.time.format.DateTimeFormatter

private val PlaceLabels = listOf("home", "work", "other")
private val PhoneLabels = listOf("mobile", "home", "work", "main", "other")

@Composable
fun EditScreen(m: AppModel, start: Contact, isNew: Boolean, picture: Uri? = null, base: Contact = start, said: String = "") {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    val oldBirthday = start.dates.firstOrNull { it.label == "birthday" }?.value.orEmpty()
    val nameless = start.name.full.isEmpty()
    var given by remember { mutableStateOf(if (nameless) start.displayName else start.name.given) }
    var family by remember { mutableStateOf(start.name.family) }
    var title by remember { mutableStateOf(start.name.prefix) }
    var middle by remember { mutableStateOf(start.name.middle) }
    var suffix by remember { mutableStateOf(start.name.suffix) }
    /** A name kept apart from its parts, which is shown instead of them. */
    val apart = if (nameless || start.displayName.trim() == start.name.full.trim()) "" else start.displayName
    var shownAs by remember { mutableStateOf(apart) }
    /** Which of the less common parts have a line. Whatever is filled always does, so no part of a name is ever hidden. */
    val parts = remember { mutableStateListOf<String>().apply { if (title.isNotBlank()) add("Title"); if (middle.isNotBlank()) add("Middle name"); if (suffix.isNotBlank()) add("Suffix"); if (shownAs.isNotBlank()) add("Shown as") } }
    val phones = remember { mutableStateListOf<Entry>().apply { addAll(start.phones.ifEmpty { listOf(Entry("", "mobile")) }) } }
    val emails = remember { mutableStateListOf<Entry>().apply { addAll(start.emails.ifEmpty { listOf(Entry("")) }) } }
    var notes by remember { mutableStateOf(start.notes.joinToString("\n\n")) }
    var company by remember { mutableStateOf(start.company) }
    var job by remember { mutableStateOf(start.jobTitle) }
    var birthday by remember { mutableStateOf(oldBirthday) }
    var expires by remember { mutableStateOf(start.expiresOn) }
    var photo by remember { mutableStateOf(start.photo) }
    /** Which date the calendar is open for: null none, -1 the birthday, -2 the anniversary, otherwise a place in [dates]. */
    var picking by remember { mutableStateOf<Int?>(null) }
    val addresses = remember { mutableStateListOf<Address>().apply { addAll(start.addresses) } }
    val websites = remember { mutableStateListOf<Entry>().apply { addAll(start.websites) } }
    val oldWed = start.dates.firstOrNull { it.label.equals(ANNIVERSARY, true) }
    var wed by remember { mutableStateOf(oldWed?.value.orEmpty()) }
    val others = start.dates.filter { it.label != "birthday" && it !== oldWed }
    val dates = remember { mutableStateListOf<Entry>().apply { addAll(others) } }
    var nicknames by remember { mutableStateOf(start.nicknames.joinToString(", ")) }
    var more by remember { mutableStateOf(addresses.isNotEmpty() || websites.isNotEmpty() || dates.isNotEmpty() || nicknames.isNotEmpty()) }
    val groups = remember { mutableStateListOf<String>().apply { addAll(start.groups) } }
    var grouping by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var cropping by remember { mutableStateOf(picture) }
    var again by remember { mutableStateOf<com.adabala.parichayalu.core.Photo?>(null) }
    var sourcing by remember { mutableStateOf(false) }
    // the camera app takes it and writes it here, so this app needs no camera permission
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) cropping = snap(ctx) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        cropping = uri
    }

    val was = remember { start.pastCompanies.joinToString(", ") }
    var past by remember { mutableStateOf(was) }
    var moved by remember { mutableStateOf(true) }
    // a new company usually means a new job, unless it's only spelled differently
    val left = start.company.takeIf { it.isNotBlank() && Telugu.fold(it).let { a -> Telugu.fold(company).let { b -> b.isNotBlank() && a !in b && b !in a } } && it !in past }

    /** One line fills the boxes below. A box the person has changed by hand is left alone. */
    var line by remember { mutableStateOf("") }
    var put by remember { mutableStateOf(Contact()) }
    /** What Medha made of the line, while it stands. */
    var better by remember { mutableStateOf<AppModel.Reading?>(null) }
    var reading by remember { mutableStateOf(false) }
    var declined by remember { mutableStateOf("") }
    fun place(d: Contact) {
        fun box(now: String, before: String, new: String) = if (now == before || now.isBlank()) new else now
        given = box(given, put.name.given, d.name.given); family = box(family, put.name.family, d.name.family); company = box(company, put.company, d.company); job = box(job, put.jobTitle, d.jobTitle); notes = box(notes, put.notes.joinToString(), d.notes.joinToString())
        if (phones.map { it.value }.filter { it.isNotBlank() } == put.phones.map { it.value } && start.phones.isEmpty()) { phones.clear(); phones += d.phones.ifEmpty { listOf(Entry("", "mobile")) } }
        if (emails.map { it.value }.filter { it.isNotBlank() } == put.emails.map { it.value } && start.emails.isEmpty()) { emails.clear(); emails += d.emails.ifEmpty { listOf(Entry("")) } }
        if (addresses.toList() == put.addresses) { addresses.clear(); addresses += d.addresses }
        groups -= put.groups; d.groups.forEach { if (it !in groups) groups += it }
        fun day(p: Contact) = p.dates.firstOrNull { it.label == "birthday" }?.value.orEmpty()
        birthday = box(birthday, day(put), day(d)); wed = box(wed, put.anniversary, d.anniversary); nicknames = box(nicknames, put.nicknames.joinToString(), d.nicknames.joinToString())
        if (websites.toList() == put.websites) { websites.clear(); websites += d.websites }
        if (d.nicknames.isNotEmpty() || d.websites.isNotEmpty()) more = true
        put = d
    }
    fun fill(text: String) { line = text; better = null; place(m.read(text)) }
    LaunchedEffect(Unit) { if (said.isNotEmpty() && line.isEmpty()) fill(said) }
    // the rules fill the boxes at once; Medha looks when the typing stops, and only at what they had to guess
    LaunchedEffect(line, m.medhaState) {
        val mine = line; reading = false
        if (mine.isBlank() || mine == declined || better != null || !m.worthAsking(mine)) return@LaunchedEffect
        kotlinx.coroutines.delay(1200); reading = true
        try { m.readWell(mine)?.let { place(it.who); better = it } } finally { if (line == mine) reading = false }
    }

    val asWas = given == (if (nameless) start.displayName else start.name.given) && family == start.name.family && title == start.name.prefix && middle == start.name.middle && suffix == start.name.suffix
    /** Typing a new name puts an old "shown as" aside, or the new one would never be seen. */
    fun named() { shownAs = "" }

    // Only what this screen shows is changed. Everything else on the contact is carried over.
    fun result() = start.copy(
        name = if (asWas) start.name else Names.settle(Name(title, given, middle, family, suffix).let { n -> Name(n.prefix.trim(), n.given.trim(), n.middle.trim(), n.family.trim(), n.suffix.trim()) }),
        displayName = if (shownAs != apart) shownAs else if (asWas) start.displayName else shownAs,
        phones = phones.filter { it.value.isNotBlank() }, emails = emails.filter { it.value.isNotBlank() },
        notes = if (notes == start.notes.joinToString("\n\n")) start.notes else listOf(notes), company = company, jobTitle = job,
        dates = if (birthday == oldBirthday && wed == oldWed?.value.orEmpty() && dates.toList() == others) start.dates
            else (if (birthday == oldBirthday) start.dates.filter { it.label == "birthday" } else if (birthday.isEmpty()) emptyList() else listOf(Entry(birthday, "birthday"))) + (if (wed.isEmpty()) emptyList() else listOf(Entry(wed, oldWed?.label ?: ANNIVERSARY))) + dates.filter { it.value.isNotEmpty() }.map { it.copy(label = it.label.ifBlank { "other" }) },
        addresses = addresses.toList(), websites = websites.filter { it.value.isNotBlank() },
        nicknames = if (nicknames == start.nicknames.joinToString(", ")) start.nicknames else nicknames.split(','),
        expiresOn = expires, photo = photo, groups = groups.toList(),
    ).let { r -> val add = listOfNotNull(left.takeIf { moved }); if (past == was && add.isEmpty()) r else r.withPast((if (past == was) start.pastCompanies else past.split(',')) + add) }.tidy()
    val now = result()
    val changed = now != base.tidy() || (isNew && start.hasContent)
    // a number passed in by another screen is not something typed
    val typed = now != base.tidy() && now.hasContent
    LaunchedEffect(now, typed) { m.keepDraft(if (typed) com.adabala.parichayalu.data.Draft(base, now, isNew) else null) }
    fun leave() { if (changed) leaving = true else m.back() }
    BackHandler { leave() }

    Scaffold(topBar = {
        TopBar(if (isNew) "Who is it?" else "Edit", ::leave, close = true) { Button({ m.keepDraft(null); if (isNew) m.save(now) { m.back(); m.go(Screen.Person(now.id)); m.offerCouple(now, null) } else m.saveEdit(base, now) { m.back(); m.offerCouple(now, base) } }, Modifier.padding(end = 8.dp), enabled = now.hasContent && changed) { Text("Save") } }
    }) { pad ->
        Column(Modifier.room(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val choose = { sourcing = true }
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(104.dp).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.Button, onClick = choose).semantics { contentDescription = if (photo == null) "Add a photo" else "Change photo" }) {
                    if (now.label.isNotEmpty() || photo != null) Face(now, 96.dp, m.teluguLetters, Modifier.align(Alignment.Center))
                    else Box(Modifier.size(96.dp).align(Alignment.Center).clip(CircleShape).background(c.panel), contentAlignment = Alignment.Center) { Icon(Glyph.PERSON.icon, null, Modifier.size(40.dp), tint = c.soft) }
                    Box(Modifier.size(34.dp).align(Alignment.BottomEnd).clip(CircleShape).background(c.ground), contentAlignment = Alignment.Center) { Box(Modifier.size(28.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) { Icon((if (photo == null) Glyph.ADD else Glyph.EDIT).icon, null, Modifier.size(16.dp), tint = c.scheme.onPrimary) } }
                }
                if (photo != null) Link("Edit photo", { again = photo })
                // exactly what their page and every list will show
                if (now.label.isNotEmpty()) Text(now.label, style = Type.head, color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp).semantics { contentDescription = "Shown as ${now.label}" })
            }
            if (isNew && !start.hasContent || isNew && start.phones.isNotEmpty() && start.label == start.phones[0].value) Panel(Modifier.inView(12.dp, listOf(reading, better, line.isBlank()))) {
                Line(Glyph.EDIT, "All in one line", line, ::fill, caps = KeyboardCapitalization.Words, wraps = true)
                Text(if (line.isBlank()) "Like: Ravi plumber KPHB 98480 00077. You can paste a message or an email signature too." else summary(put).ifEmpty { "Keep going: work, area, company or number" }, style = Type.small, color = if (line.isBlank()) c.soft else c.primary, modifier = Modifier.padding(start = 60.dp, end = 16.dp, bottom = 12.dp))
                if (reading) Row(Modifier.padding(start = 20.dp, end = 16.dp, bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("Medha is reading it", style = Type.label, color = c.ink, modifier = Modifier.padding(start = 20.dp))
                }
                better?.let { b -> Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(16.dp)).background(c.scheme.primaryContainer).padding(start = 12.dp, end = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Glyph.SPARK.icon, null, Modifier.size(20.dp), tint = c.scheme.onPrimaryContainer)
                        Text(if (b.placed.isEmpty()) "Medha has a suggestion" else "Medha placed: ${b.placed.joinToString(", ")}", style = Type.label, color = c.scheme.onPrimaryContainer, modifier = Modifier.weight(1f).padding(start = 20.dp).semantics { liveRegion = LiveRegionMode.Polite })
                        if (b.placed.isNotEmpty()) Link("Undo", { declined = line; better = null; place(m.read(line)) }) else Spacer(Modifier.height(48.dp))
                    }
                    b.group?.takeIf { it !in groups }?.let { g -> SuggestionChip({ groups += g }, { Text("Add to $g?") }, Modifier.padding(start = 40.dp, bottom = 4.dp)) }
                } }
            }
            Panel {
                @Composable fun Part(name: String, value: String, set: (String) -> Unit) { if (name in parts) { Line(null, name, value, { set(it); if (name != "Shown as") named() }, caps = KeyboardCapitalization.Words, clear = { set(""); parts -= name; if (name != "Shown as") named() }) } }
                fun gone(v: String, run: () -> Unit) = if (v.isEmpty()) null else run
                Line(Glyph.PERSON, "Name", given, { given = it; named() }, caps = KeyboardCapitalization.Words, clear = gone(given) { given = ""; named() }); Rule()
                if ("Title" in parts) { Part("Title", title) { title = it }; Rule() }
                if ("Middle name" in parts) { Part("Middle name", middle) { middle = it }; Rule() }
                Line(null, "Family name", family, { family = it; named() }, caps = KeyboardCapitalization.Words, clear = gone(family) { family = ""; named() })
                if ("Suffix" in parts) { Rule(); Part("Suffix", suffix) { suffix = it } }
                if ("Shown as" in parts) { Rule(); Part("Shown as", shownAs) { shownAs = it }; Text("This is shown instead of the name above. Remove it to use the parts.", style = Type.small, color = c.soft, modifier = Modifier.padding(start = 60.dp, end = 16.dp, bottom = 12.dp)) }
                val rest = listOf("Title", "Middle name", "Suffix", "Shown as") - parts.toSet()
                if (rest.isNotEmpty()) { var open by remember { mutableStateOf(false) }
                    Box(Modifier.padding(start = 48.dp)) { Link("More name fields", { open = true }); DropdownMenu(open, { open = false }) { rest.forEach { n -> DropdownMenuItem({ Text(n) }, { parts += n; open = false }) } } } }
            }
            Panel {
                phones.forEachIndexed { i, e -> if (i > 0) Rule(); Line(if (i == 0) Glyph.CALL else null, "Number", e.value, { phones[i] = e.copy(value = it) }, KeyboardType.Phone, clear = if (e.value.isEmpty() && phones.size == 1) null else ({ phones.removeAt(i); if (phones.isEmpty()) phones += Entry("", "mobile") })) { LabelMenu(e.label, PhoneLabels) { phones[i] = e.copy(label = it) } } }
                if (phones.last().value.isNotBlank()) Link("Another number", { phones += Entry("", "mobile") }, Modifier.padding(start = 48.dp))
                Rule()
                emails.forEachIndexed { i, e -> if (i > 0) Rule(); Line(if (i == 0) Glyph.MAIL else null, "Email", e.value, { emails[i] = e.copy(value = it) }, KeyboardType.Email, clear = if (e.value.isEmpty() && emails.size == 1) null else ({ emails.removeAt(i); if (emails.isEmpty()) emails += Entry("") })) }
                if (emails.last().value.isNotBlank()) Link("Another email", { emails += Entry("") }, Modifier.padding(start = 48.dp))
            }
            Panel {
                Line(Glyph.EDIT, "What to remember", notes, { notes = it }, caps = KeyboardCapitalization.Sentences, lines = if (notes.isEmpty()) 1 else 2, wraps = true, clear = if (notes.isEmpty()) null else ({ notes = "" }))
                if (notes.isEmpty()) Text("Where you met, or who introduced you. You can search for it later.", style = Type.small, color = c.soft, modifier = Modifier.padding(start = 60.dp, end = 16.dp, bottom = 12.dp))
            }
            Panel {
                Line(Glyph.WORK, "Work", job, { job = it }, caps = KeyboardCapitalization.Sentences, clear = if (job.isEmpty()) null else ({ job = "" })); Rule()
                Line(null, "Company", company, { company = it }, caps = KeyboardCapitalization.Words, clear = if (company.isEmpty()) null else ({ company = "" }))
                left?.let { l -> FilterChip(moved, { moved = !moved }, { Text("Used to be at $l") }, Modifier.padding(start = 60.dp), leadingIcon = if (moved) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null) }
                Rule()
                Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Glyph.DATE.icon, null, Modifier.padding(start = 20.dp).size(24.dp), tint = c.soft)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) { if (birthday.isEmpty()) Text("Birthday", style = Type.body, color = c.soft) else { Text("Birthday", style = MaterialTheme.typography.bodySmall, color = c.soft); Text(niceDate(birthday), style = Type.body, color = c.ink) } }
                    Link(if (birthday.isEmpty()) "Choose" else "Change", { picking = -1 })
                    if (birthday.isNotEmpty()) IconTap(Glyph.MINUS, "Remove birthday", { birthday = "" }, tint = c.soft)
                }
                Rule()
                Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(start = 60.dp)) { if (wed.isEmpty()) Text("Wedding anniversary", style = Type.body, color = c.soft) else { Text("Wedding anniversary", style = MaterialTheme.typography.bodySmall, color = c.soft); Text(niceDate(wed), style = Type.body, color = c.ink) } }
                    TextButton({ picking = -2 }, Modifier.semantics { contentDescription = if (wed.isEmpty()) "Choose the anniversary" else "Change the anniversary" }) { Text(if (wed.isEmpty()) "Choose" else "Change") }
                    if (wed.isNotEmpty()) IconTap(Glyph.MINUS, "Remove anniversary", { wed = "" }, tint = c.soft)
                }
            }
            Text("Groups", style = Type.label, color = c.soft, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.filterNot(::isArchive).distinct().forEach { g -> InputChip(true, { groups -= g }, { Text(g, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }, trailingIcon = { Icon(Glyph.CLOSE.icon, "Remove from $g", Modifier.size(18.dp)) }) }
                AssistChip({ grouping = true }, { Text("Add to a group") }, leadingIcon = { Icon(Glyph.ADD.icon, null, Modifier.size(18.dp)) })
            }
            if (!more && addresses.isEmpty()) Link("Address, past companies, other dates", { more = true; if (addresses.isEmpty()) addresses += Address(label = "home") }, glyph = Glyph.ADD)
            else {
                addresses.forEachIndexed { i, a ->
                    Panel {
                        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Glyph.PLACE.icon, null, Modifier.padding(start = 20.dp).size(24.dp), tint = c.soft)
                            Text("Address", style = Type.strong, color = c.ink, modifier = Modifier.weight(1f).padding(start = 16.dp)); LabelMenu(a.label, PlaceLabels) { addresses[i] = a.copy(label = it) }; IconTap(Glyph.MINUS, "Remove address", { addresses.removeAt(i) }, tint = c.soft)
                        }
                        Line(null, "House and street", a.street, { addresses[i] = a.copy(street = it) }, caps = KeyboardCapitalization.Words, wraps = true, clear = if (a.street.isEmpty()) null else ({ addresses[i] = a.copy(street = "") })); Rule()
                        Line(null, "Area", a.extended, { addresses[i] = a.copy(extended = it) }, caps = KeyboardCapitalization.Words, clear = if (a.extended.isEmpty()) null else ({ addresses[i] = a.copy(extended = "") })); Rule()
                        Line(null, "City or town", a.city, { addresses[i] = a.copy(city = it) }, caps = KeyboardCapitalization.Words, clear = if (a.city.isEmpty()) null else ({ addresses[i] = a.copy(city = "") })); Rule()
                        Line(null, "State", a.region, { addresses[i] = a.copy(region = it) }, caps = KeyboardCapitalization.Words, clear = if (a.region.isEmpty()) null else ({ addresses[i] = a.copy(region = "") })); Rule()
                        Line(null, "PIN code", a.postcode, { addresses[i] = a.copy(postcode = it) }, clear = if (a.postcode.isEmpty()) null else ({ addresses[i] = a.copy(postcode = "") })); Rule()
                        Line(null, "Country", a.country, { addresses[i] = a.copy(country = it) }, caps = KeyboardCapitalization.Words, clear = if (a.country.isEmpty()) null else ({ addresses[i] = a.copy(country = "") }))
                    }
                }
                if (websites.isNotEmpty()) Panel { websites.forEachIndexed { i, w -> if (i > 0) Rule(); Line(if (i == 0) Glyph.LINK else null, "Website", w.value, { websites[i] = w.copy(value = it) }, KeyboardType.Uri, clear = { websites.removeAt(i) }) } }
                if (dates.isNotEmpty()) Panel { dates.forEachIndexed { i, d -> if (i > 0) Rule()
                    Line(if (i == 0) Glyph.DATE else null, "What day is it?", d.label, { dates[i] = d.copy(label = it) }, caps = KeyboardCapitalization.Sentences) { Link(if (d.value.isEmpty()) "Choose" else niceDate(d.value), { picking = i }); IconTap(Glyph.MINUS, "Remove date", { dates.removeAt(i) }, tint = c.soft) } } }
                Panel { Line(Glyph.TAG, "Also known as", nicknames, { nicknames = it }, caps = KeyboardCapitalization.Words, clear = if (nicknames.isEmpty()) null else ({ nicknames = "" })); Rule(); Line(Glyph.WORK, "Past companies", past, { past = it }, caps = KeyboardCapitalization.Words, clear = if (past.isEmpty()) null else ({ past = "" })) }
                FlowRow { Link("Address", { addresses += Address(label = "home") }, glyph = Glyph.ADD); Link("Website", { websites += Entry("") }, glyph = Glyph.ADD); Link("Date", { dates += Entry("") }, glyph = Glyph.ADD) }
            }
            Text("Keep this person", style = Type.label, color = c.soft, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val today = LocalDate.now()
                val options = listOf("Always" to "", "A week" to today.plusWeeks(1).toString(), "A month" to today.plusMonths(1).toString(), "A year" to today.plusYears(1).toString())
                val shown = if (options.any { it.second == expires }) options else options + ("Until ${niceDate(expires)}" to expires)
                shown.forEach { (label, v) ->
                    FilterChip(v == expires, { expires = v }, { Text(label) }, leadingIcon = if (v == expires) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null)
                }
            }
            if (expires.isNotEmpty()) Text("After that, other apps stop seeing them and you'll be asked whether to delete them.", style = Type.small, color = c.soft)
        }
    }
    picking?.let { which ->
        val old = if (which == -1) birthday else if (which == -2) wed else dates.getOrNull(which)?.value.orEmpty()
        val from = runCatching { LocalDate.parse(if (old.startsWith("--")) "2000-" + old.drop(2) else old) }.getOrDefault(if (which == -1) LocalDate.of(1990, 1, 1) else if (which == -2) LocalDate.of(2010, 1, 1) else LocalDate.now())
        val state = rememberDatePickerState(from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), yearRange = 1900..LocalDate.now().year + 10, initialDisplayMode = DisplayMode.Input)
        DatePickerDialog({ picking = null }, { TextButton({
            state.selectedDateMillis?.let { val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString(); if (which == -1) birthday = d else if (which == -2) wed = d else dates[which] = dates[which].copy(value = d) }; picking = null
        }) { Text("Set") } }, dismissButton = { TextButton({ picking = null }) { Text("Cancel") } }) { DatePicker(state) }
    }
    again?.let { p -> CropDialog({ opened(p) }, false, { again = null; m.notice = Notice("That picture could not be opened") }, { again = null }) { photo = it; again = null } }
    if (sourcing) Sheet(if (photo == null) "Add a photo" else "Change the photo", { sourcing = false }) {
        @Composable fun Way(g: Glyph, name: String, run: () -> Unit) = ListItem({ Text(name) }, Modifier.clickable(role = Role.Button) { sourcing = false; run() }, leadingContent = { Mark(g, Rainbow[g.ordinal * 3 % Rainbow.size].fill) }, colors = Clear)
        Way(Glyph.PICTURE, "Choose from your pictures") { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        Way(Glyph.PHOTO, "Take a photo") { runCatching { shoot.launch(snap(ctx)) }.onFailure { m.notice = Notice("This phone has no camera app") } }
        photo?.let { p -> Way(Glyph.EDIT, "Edit this photo") { again = p }; Way(Glyph.DELETE, "Remove it") { photo = null } }
    }
    cropping?.let { uri -> CropDialog({ load(it, uri) }, true, { cropping = null; m.notice = Notice("That picture could not be opened") }, { cropping = null }) { photo = it; cropping = null } }
    if (grouping) GroupSheet(m, groups.filterNot(::isArchive).distinct(), { grouping = false }) { l -> val aside = groups.filter(::isArchive); groups.clear(); groups += aside + l }
    if (leaving) Ask("Leave without saving?", "Your changes to ${now.label.ifEmpty { "this person" }} will be lost.", "Leave", { leaving = false; m.keepDraft(null); m.back() }) { leaving = false }
}

@Composable
private fun LabelMenu(label: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }, Modifier.heightIn(min = 48.dp)) { Text(label.ifEmpty { "Type" }.replaceFirstChar(Char::uppercase), color = LocalPalette.current.soft); Icon(Glyph.DOWN.icon, null, Modifier.size(20.dp), tint = LocalPalette.current.soft) }
        DropdownMenu(open, { open = false }) { (options + label).filter { it.isNotEmpty() }.distinct().forEach { l -> DropdownMenuItem({ Text(l.replaceFirstChar(Char::uppercase)) }, { onPick(l); open = false }) } }
    }
}

/** Where the camera leaves a picture. One place, so it can still be found if Android closed the app meanwhile. */
private fun snap(c: android.content.Context): android.net.Uri = androidx.core.content.FileProvider.getUriForFile(c, c.packageName + ".files", java.io.File(c.cacheDir, "share").apply { mkdirs() }.resolve("camera.jpg"))
