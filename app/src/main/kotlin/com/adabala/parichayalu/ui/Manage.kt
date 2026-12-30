@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.adabala.parichayalu.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.core.*
import java.time.*
import java.time.format.DateTimeFormatter

// Looking after a large book: narrowing it down, changing many people at once, joining doubles, and going back.

/** One choice from a list, opened from a row that shows the current one. */
@Composable
fun Pick(title: String, detail: String, now: String, options: List<String>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val c = LocalPalette.current
    ListItem({ Text(title) }, Modifier.clickable(role = Role.Button) { open = true }, supportingContent = { Text(detail) }, trailingContent = {
        Row(verticalAlignment = Alignment.CenterVertically) { Text(now, style = Type.label, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp)); Icon(Glyph.DOWN.icon, null, tint = c.primary) }
    }, colors = Clear)
    if (open) Sheet(title, { open = false }) { options.forEachIndexed { i, o -> Choose(o, o == now) { onPick(i); open = false } } }
}

@Composable
fun Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LocalPalette.current.ground) {
    Text(title, style = Type.head, color = LocalPalette.current.ink, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 24.dp), content = content)
}

@Composable
private fun Choose(name: String, on: Boolean, detail: String? = null, run: () -> Unit) = ListItem({ Text(name) }, Modifier.selectable(on, role = Role.RadioButton, onClick = run), supportingContent = detail?.let { d -> { Text(d) } }, leadingContent = { RadioButton(on, null) }, colors = Clear)

/** A button that says what is chosen and opens the rest. */
@Composable
fun Drop(text: String, modifier: Modifier = Modifier, dot: Color? = null, onClick: () -> Unit) {
    val c = LocalPalette.current
    Surface(onClick, modifier.heightIn(min = 44.dp), shape = CircleShape, color = dot?.let { c.wash(it).fill } ?: c.scheme.secondaryContainer, contentColor = dot?.let { c.wash(it).on } ?: c.scheme.onSecondaryContainer) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)); Icon(Glyph.DOWN.icon, null)
        }
    }
}

/** Every group in one list, however many there are. */
@Composable
fun GroupSheet(m: AppModel, now: String?, close: () -> Unit, onPick: (String?) -> Unit) {
    val c = LocalPalette.current
    val counts = remember(m.people) { m.people.flatMap { it.groups }.groupingBy { it }.eachCount() }
    var naming by remember { mutableStateOf(false) }
    @Composable fun Item(k: String?, name: String, n: Int, colour: Color) = ListItem({ Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clip(RoundedCornerShape(20.dp)).background(if (now == k) c.wash(colour).fill else Color.Transparent).selectable(now == k, role = Role.RadioButton) { onPick(k); close() },
        leadingContent = { Mark(if (k == null) Glyph.CROWD else Glyph.TAG, colour) }, trailingContent = { Text("$n", style = Type.label, color = c.soft) }, colors = Clear)
    if (naming) NewGroupDialog(m) { naming = false; close() }
    else Sheet("Show", close) {
        Item(m.family, m.family, counts[m.family] ?: 0, c.hue(m.family)); Item(null, "Everyone", m.people.size, c.primary)
        m.groups.filter { it != m.family }.forEach { g -> Item(g, g, counts[g] ?: 0, c.hue(g)) }
        if (m.archive.isNotEmpty()) Item(ARCHIVED, ARCHIVED, m.archive.size, c.soft)
        ListItem({ Text("New group", color = c.primary) }, Modifier.clickable(role = Role.Button) { naming = true }, leadingContent = { Mark(Glyph.ADD, c.primary) }, colors = Clear)
    }
}

/** [here] is who the group holds before anything is picked, so every choice comes from them. [left] is how many fit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(m: AppModel, b: Browse, here: List<Contact>, left: Int, close: () -> Unit) {
    val c = LocalPalette.current
    var all by remember { mutableStateOf<By?>(null) }
    var sorting by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(b.traits.isNotEmpty()) }
    val facets = remember(here) { Facets(here) }
    fun flip(k: Pick) { b.path = emptyList(); b.picks = if (k in b.picks) b.picks - k else b.picks + k }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.ground) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Sort and filter", style = Type.head, color = c.ink, modifier = Modifier.weight(1f))
            if (b.picks.isNotEmpty() || b.traits.isNotEmpty() || b.order != Order.NAME) Link("Clear", { b.picks = emptySet(); b.traits = emptySet(); b.order = Order.NAME })
        }
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Sort by", style = Type.strong, color = c.primary, modifier = Modifier.weight(1f))
                Box { Drop(b.order.title) { sorting = true }
                    DropdownMenu(sorting, { sorting = false }) { Order.entries.filter { m.phoneApp || it !in setOf(Order.LAST, Order.MOST, Order.LONGEST) }.forEach { o -> DropdownMenuItem({ Text(o.title) }, { sorting = false; b.order = o }, trailingIcon = if (o == b.order) ({ Icon(Glyph.CHECK.icon, "Chosen") }) else null) } } }
            }
            Facets.KINDS.filter { by -> facets.worth(by) || b.picks.any { it.by == by } }.forEach { by ->
                val list = facets.choices(by, b.picks); val shown = list.filterIndexed { i, x -> i < FEW || x.pick in b.picks }
                Text(by.title, style = Type.strong, color = c.primary, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    shown.forEach { x -> val on = x.pick in b.picks; FilterChip(on, { flip(x.pick) }, { Text("${x.pick.title}  ${x.count}", maxLines = 1, overflow = TextOverflow.Ellipsis) }, leadingIcon = if (on) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null) }
                    if (list.size > shown.size) AssistChip({ all = by }, { Text("${list.size - shown.size} more") }, Modifier.semantics { contentDescription = "${list.size - shown.size} more under ${by.title}" })
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { more = !more }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Missing details and more", style = Type.strong, color = c.primary, modifier = Modifier.weight(1f)); Icon(Glyph.DOWN.icon, if (more) "Close" else "Open", Modifier.rotate(if (more) 180f else 0f), tint = c.soft)
            }
            if (more) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val counts = remember(here, b.picks) { facets.fit(b.picks).let { l -> Trait.entries.associateWith { t -> l.count { m.fits(it, setOf(t)) } } } }
                Trait.entries.filter { t -> t in b.traits || counts.getValue(t) > 0 && (m.phoneApp || t != Trait.QUIET) }.forEach { t -> val on = t in b.traits; FilterChip(on, { b.traits = if (on) b.traits - t else b.traits + t }, { Text("${t.title}  ${counts[t]}") }, leadingIcon = if (on) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null) }
            }
        }
        Pill(when (left) { 0 -> "Nobody fits"; 1 -> "Show 1 person"; else -> "Show $left people" }, close, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp))
    }
    all?.let { by -> PickSheet(by, facets.choices(by, b.picks), b.picks, ::flip) { all = null } }
}
private const val FEW = 5

/** Every choice of one kind, with a search, since there can be hundreds of companies. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(by: By, list: List<Facets.Choice>, on: Set<Pick>, flip: (Pick) -> Unit, close: () -> Unit) {
    val c = LocalPalette.current
    var text by remember { mutableStateOf("") }
    val shown = remember(list, text) { val w = Telugu.fold(text.trim()); if (w.isEmpty()) list else list.filter { w in Telugu.fold(it.pick.title) || it.pick.title.contains(text.trim(), true) } }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.ground) {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(by.title, style = Type.head, color = c.ink, modifier = Modifier.weight(1f)); Button(close) { Text("Done") } }
        Field("Find", text, { text = it }, Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
            items(shown, key = { it.pick.title }) { x -> val yes = x.pick in on
                ListItem({ Text(x.pick.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.toggleable(yes, role = Role.Checkbox) { flip(x.pick) }, supportingContent = { Text(if (x.count == 1) "1 person" else "${x.count} people") }, trailingContent = { Checkbox(yes, null) }, colors = Clear) }
            if (shown.isEmpty()) item { Text("Nothing by that name here.", style = Type.body, color = c.soft, modifier = Modifier.padding(24.dp)) }
        }
    }
}

/** What was understood from a plain request, and one button that does it. */
@Composable
fun WishCard(m: AppModel, w: Wish, select: () -> Unit) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    var sure by remember { mutableStateOf(false) }
    val n = w.people.size; val one = w.people.singleOrNull(); val who = one?.label ?: "$n people"
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = RoundedCornerShape(24.dp), color = c.wash(c.primary).fill) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Glyph.SPARK.icon, null, tint = c.primary); Text((if (n == 1) "1 person" else "$n people") + (if (w.said.isEmpty()) "" else ": " + w.said.joinToString(", ")), style = Type.strong, color = c.ink, modifier = Modifier.padding(start = 12.dp)) }
            if (w.note.isNotEmpty()) Text(w.note, style = Type.small, color = c.soft, modifier = Modifier.padding(top = 6.dp))
            if (n > 0) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (w.act) {
                    Act.CALL -> if (one?.main != null) Pill("Call $who", { m.call(ctx, one) })
                    Act.MESSAGE -> one?.main?.let { t -> Pill("Message $who", { ctx.write(t) }) }
                    Act.WHATSAPP -> if (one?.main != null) Pill("WhatsApp $who", { m.call(ctx, one, Way.WHATSAPP) })
                    Act.DELETE -> Pill("Delete $who", { sure = true })
                    Act.INTO -> Pill("Add $who to ${w.group}", { m.saveAll(w.people.map { it.copy(groups = it.groups + w.group) }, "$who added to ${w.group}") })
                    Act.OUT_OF -> Pill("Take $who out of ${w.group}", { m.saveAll(w.people.map { it.copy(groups = it.groups - w.group) }, "$who taken out of ${w.group}") })
                    Act.CLEAR -> Pill("Empty ${w.field!!.title.lowercase()} for $who", { m.go(Screen.Preview("Empty: ${w.field!!.title}", w.people.mapNotNull { edit(it, it.clear(w.field!!)) })) })
                    null -> Pill(if (n == 1) "Select" else "Select all $n", select, solid = false)
                }
                if (w.act != null && n > 1) Link("Choose which", select)
            }
        }
    }
    if (sure) Ask("Delete $who?", "You can bring them back from Trash.", "Delete", { sure = false; m.delete(w.people.map { it.id }, "$who deleted") }) { sure = false }
}

/** Everything that can be done to the people who are selected. */
@Composable
fun ManySheet(m: AppModel, list: List<Contact>, close: () -> Unit, done: () -> Unit) {
    val ctx = LocalContext.current; val c = LocalPalette.current
    var ask by remember { mutableStateOf<Spot?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var calling by remember { mutableStateOf(false) }
    var seeing by remember { mutableStateOf(false) }
    var emptying by remember { mutableStateOf(false) }
    val n = if (list.size == 1) "1 person" else "${list.size} people"
    fun apply(text: String, f: (Contact) -> Contact) { m.change(list.mapNotNull { edit(it, f(it)) }, text); done() }
    when {
        emptying -> ClearSheet(m, list, { emptying = false }, done)
        calling -> Sheet("Call $n by", { calling = false }) { Choose("Automatic", false, "By where their number is from") { apply("Calls are automatic again") { it.withCallBy(null) } }; Way.entries.filter { m.hasApp(it) }.forEach { w -> Choose(w.title, false) { apply("Calls go by ${w.title}") { it.withCallBy(w) } } } }
        seeing -> Sheet("What other apps see", { seeing = false }) { listOf(Privacy.PRIVATE to "Nothing", Privacy.NAME_AND_NUMBER to "Basics: name and numbers", Privacy.FULL to "Everything but notes").forEach { (p, t) -> Choose(t, list.all { it.privacy == p }) { apply("Changed for $n") { it.copy(privacy = p) } } } }
        leaving -> Sheet("Take out of", { leaving = false }) { list.flatMap { it.groups }.distinct().sorted().forEach { g -> ListItem({ Text(g) }, Modifier.clickable(role = Role.Button) { apply("Taken out of $g") { it.copy(groups = it.groups - g) } }, leadingContent = { Mark(Glyph.TAG, c.hue(g)) }, colors = Clear) } }
        ask != null -> SetDialog(m, ask!!, list, { ask = null }) { edits, text -> done(); m.go(Screen.Preview(text, edits)) }
        else -> Sheet("Change $n", close) {
            @Composable fun Do(glyph: Glyph, text: String, detail: String? = null, run: () -> Unit) = ListItem({ Text(text) }, Modifier.clickable(role = Role.Button, onClick = run), supportingContent = detail?.let { d -> { Text(d) } }, leadingContent = { Mark(glyph, Rainbow[glyph.ordinal * 3 % Rainbow.size].fill) }, colors = Clear)
            if (list.size in 2..6) Do(Glyph.MERGE, "Join into one", "Choose what to keep from each") { done(); m.go(Screen.Compare(Duplicate(list.map { it.id }, Match.LIKELY, "You chose them"))) }
            if (list.any { it.groups.isNotEmpty() }) Do(Glyph.TAG, "Take out of a group") { leaving = true }
            Do(Glyph.WORK, "Set their company") { ask = Spot.COMPANY }; Do(Glyph.EDIT, "Set their work") { ask = Spot.WORK }; Do(Glyph.PLACE, "Set their area") { ask = Spot.AREA }
            Do(Glyph.HISTORY, "Archive", "Out of every list, until you restore them. Calls still show their name.") { m.putAway(list); done() }
            Do(Glyph.CLOSE, "Empty a field", "Notes, birthday, email and others") { emptying = true }
            Do(Glyph.CALL, "How to call them", "Phone, WhatsApp and others") { calling = true }
            val coded = remember(list) { m.coded(list) }
            if (coded.isNotEmpty()) Do(Glyph.KEYS, "Add country codes", "+${m.home.code} on ${coded.size} of them") { done(); m.go(Screen.Preview("Add country codes", coded)) }
            if (list.any { !it.starred }) Do(Glyph.STAR, "Show on Home") { apply("Added to Home") { it.copy(starred = true) } }
            if (list.any { it.starred }) Do(Glyph.HOME, "Take off Home") { apply("Taken off Home") { it.copy(starred = false) } }
            if (m.sharing) Do(Glyph.LOCK, "What other apps see") { seeing = true }
            Do(Glyph.SHARE, "Share their cards") { m.send(list, ctx); done() }
        }
    }
}

/** One value for many people, with what the book already knows a tap away. */
@Composable
private fun SetDialog(m: AppModel, spot: Spot, list: List<Contact>, close: () -> Unit, onDone: (List<Edit>, String) -> Unit) {
    var text by remember { mutableStateOf("") }
    val what = when (spot) { Spot.COMPANY -> "Company"; Spot.WORK -> "Work"; else -> "Area" }
    val known = remember { m.people.map { when (spot) { Spot.COMPANY -> it.company; Spot.WORK -> it.jobTitle; else -> it.area } }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val near = known.filter { text.isBlank() || Telugu.fold(it).startsWith(Telugu.fold(text)) }.take(8)
    fun go(v: String) {
        val edits = list.mapNotNull { c -> edit(c, when (spot) { Spot.COMPANY -> c.copy(company = v).let { n -> if (c.company.isNotBlank() && Telugu.fold(c.company) != Telugu.fold(v)) n.withPast(c.pastCompanies + c.company) else n }; Spot.WORK -> c.copy(jobTitle = v)
            else -> c.copy(addresses = listOf((c.addresses.firstOrNull() ?: Address()).copy(extended = v)) + c.addresses.drop(1)) }) }
        if (edits.isEmpty()) { m.notice = Notice("They already have that"); close() } else onDone(edits, "$what: $v")
    }
    AlertDialog(close, title = { Text("$what for ${if (list.size == 1) list[0].label else "${list.size} people"}") }, dismissButton = { TextButton(close) { Text("Cancel") } }, confirmButton = { TextButton({ go(text.trim()) }, enabled = text.isNotBlank()) { Text("Next") } }, text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        Field(what, text, { text = it }, caps = KeyboardCapitalization.Words)
        FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { near.forEach { k -> SuggestionChip({ go(k) }, { Text(k) }) } }
        if (spot == Spot.COMPANY) Text("A company someone already has becomes a past company.", style = Type.small, color = LocalPalette.current.soft, modifier = Modifier.padding(top = 8.dp))
    } })
}

/** Every change, before it happens. Untick the ones that are wrong. */
@Composable
fun PreviewScreen(m: AppModel, s: Screen.Preview) {
    val c = LocalPalette.current
    var off by remember { mutableStateOf(emptySet<String>()) }
    val on = s.edits.filter { it.before.id !in off }
    Scaffold(topBar = { TopBar("Check the changes", m::back, close = true) { Button({ m.back(); if (s.offers) m.refuse(s.edits); if (on.isNotEmpty()) m.change(on, if (on.size == 1) "1 person changed" else "${on.size} people changed", s.retire) }, Modifier.padding(end = 8.dp), enabled = on.isNotEmpty() || s.offers) { Text(if (on.isEmpty() && s.offers) "Don't offer again" else "Change ${on.size}") } } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(s.title, style = Type.strong, color = c.ink); Text("Untick anyone this is wrong for.${if (s.offers) " They won't be offered again." else ""} One undo takes it all back.", style = Type.small, color = c.soft) }
                Link(if (off.isEmpty()) "Untick all" else "Tick all", { off = if (off.isEmpty()) s.edits.map { it.before.id }.toSet() else emptySet() }) } }
            items(s.edits, key = { it.before.id }) { e -> val yes = e.before.id !in off
                ListItem({ Text(e.before.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.toggleable(yes, role = Role.Checkbox) { off = if (it) off - e.before.id else off + e.before.id },
                    supportingContent = { Text(e.what.joinToString("\n"), color = if (yes) c.primary else c.soft) }, leadingContent = { Face(e.after, 44.dp, m.teluguLetters) }, trailingContent = { Checkbox(yes, null) }, colors = Clear) }
        }
    }
}

/** What the app found that could be put right. */
@Composable
fun TidyScreen(m: AppModel) {
    val c = LocalPalette.current
    var word by remember { mutableStateOf<Finding?>(null) }
    var marking by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { m.sawTidy() } }
    Scaffold(Modifier.glow(), containerColor = Color.Transparent, topBar = { TopAppBar({ Text("Tidy up") }, navigationIcon = { IconTap(Glyph.BACK, "Back", m::back) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (m.untidy.isEmpty() && m.doubles == 0) item { Panel { Column(Modifier.padding(20.dp)) { Text("All tidy", style = Type.head, color = c.ink); Text("Nothing looks out of place. This page checks again after every change.", style = Type.body, color = c.soft, modifier = Modifier.padding(top = 6.dp)) } } }
            else item { Text("You'll see every change before it happens, and you can undo it.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 8.dp)) }
            if (m.shared.isNotEmpty()) item { Task(Glyph.CALL, Rainbow[1].fill, if (m.shared.size == 1) "One number is on several people" else "${m.shared.size} numbers are on several people", "A reception, a family phone, or someone's old number") { Pill("Sort out", { m.go(Screen.Same) }) } }
            if (m.duplicates.isNotEmpty()) item { Task(Glyph.CROWD, Rainbow[0].fill, if (m.duplicates.size == 1) "One pair may be the same person" else "${m.duplicates.size} pairs may be the same person", "Join doubles, choosing what to keep from each") { Pill("Compare", { m.go(Screen.Same) }) } }
            items(m.untidy, key = { it.key }) { f ->
                val i = m.untidy.indexOf(f) + 1
                Task(when { f.word != null -> Glyph.TAG; f.key == "codes" || f.key == "short" || f.key == "noname" -> Glyph.CALL; f.key == "noway" -> Glyph.PERSON; else -> Glyph.EDIT }, Rainbow[i % Rainbow.size].fill, f.title + if (f.word == null) ": ${maxOf(f.edits.size, f.people.size)}" else "", f.detail) {
                    when { f.word != null -> Pill("Choose", { word = f }); f.edits.isNotEmpty() -> Pill("Look and fix", { m.go(Screen.Preview(f.title, f.edits, retire = f.retire)) }); else -> Pill("Show them", { m.look(f.title, f.people.map { it.id }.toSet()) }) }
                    Link("Leave as is", { m.fine(f) })
                }
            }
            item { Panel {
                Go("Rules", "Make your own, and keep them for people you add later", Glyph.FILTER, { m.go(Screen.Rules) })
                Go("Mark this point", "Before a big clean-up, so you can come straight back", Glyph.FLAG, { marking = true })
                Go("History and undo", "Undo one change, or go back to any point", Glyph.HISTORY, { m.go(Screen.History) })
            } }
        }
    }
    word?.let { f -> val w = f.word!!
        var guess by remember(w) { mutableStateOf<Spot?>(null) }
        LaunchedEffect(w) { if (m.medhaReady) m.guess(w, f.people.filter { it.privacy != Privacy.PRIVATE }.map { it.label }) { guess = it } }
        Sheet("What is \"$w\"?", { word = null }) {
            Text("It moves out of ${if (f.people.size == 1) "this name" else "these ${f.people.size} names"}.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Spot.entries.forEach { s -> ListItem({ Text(s.title) }, supportingContent = if (guess == s) ({ Text("Medha's guess", color = c.primary) }) else null, modifier = Modifier.clickable(role = Role.Button) { word = null; m.go(Screen.Preview("\"$w\" " + when (s) { Spot.GONE -> "leaves the name"; else -> "moves out of the name" }, Tidy.place(w, s, f.people))) },
                leadingContent = { Mark(when (s) { Spot.COMPANY -> Glyph.CROWD; Spot.WORK -> Glyph.WORK; Spot.AREA -> Glyph.PLACE; Spot.GROUP -> Glyph.TAG; Spot.NICKNAME -> Glyph.PERSON; Spot.GONE -> Glyph.DELETE }, Rainbow[s.ordinal].fill) }, colors = Clear) }
            ListItem({ Text("It's part of the name") }, Modifier.clickable(role = Role.Button) { word = null; m.fine(f) }, supportingContent = { Text("I won't ask about it again") }, leadingContent = { Mark(Glyph.CHECK, c.soft) }, colors = Clear)
        }
    }
    if (marking) MarkDialog(m) { marking = false }
}

@Composable
private fun Task(glyph: Glyph, colour: Color, title: String, detail: String, actions: @Composable RowScope.() -> Unit) {
    val c = LocalPalette.current
    Surface(shape = RoundedCornerShape(24.dp), color = c.scheme.surfaceContainer) { Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row { Mark(glyph, colour, 44.dp); Column(Modifier.padding(start = 14.dp)) { Text(title, style = Type.strong, color = c.ink); Text(detail, style = Type.small, color = c.soft, modifier = Modifier.padding(top = 2.dp)) } }
        Row(Modifier.padding(start = 58.dp, top = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), content = actions)
    } }
}

@Composable
private fun MarkDialog(m: AppModel, close: () -> Unit) {
    var name by remember { mutableStateOf("Before tidying") }
    AlertDialog(close, title = { Text("Mark this point") }, text = { Field("Name", name, { name = it }, caps = KeyboardCapitalization.Sentences) }, confirmButton = { TextButton({ m.mark(name.trim()); close() }, enabled = name.isNotBlank()) { Text("Mark") } }, dismissButton = { TextButton(close) { Text("Cancel") } })
}

@Composable
fun SameScreen(m: AppModel) {
    var sure by remember { mutableStateOf(false) }
    val certain = m.certain
    Scaffold(topBar = { TopBar(if (m.shared.isEmpty()) "Same person?" else "Doubles and shared numbers", m::back) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            if (certain.size > 1) item { Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Column(Modifier.padding(16.dp)) {
                Text("${certain.size} of these share a number or email, and the names agree.", style = Type.body, color = LocalPalette.current.ink); Pill("Join these ${certain.size} now", { sure = true }, Modifier.padding(top = 12.dp)) } } }
            if (m.shared.isNotEmpty()) { item { Text(if (m.shared.size == 1) "One answer clears this for everyone who has it." else "${m.shared.size} numbers or emails are on several people. One answer clears each.", style = Type.body, color = LocalPalette.current.soft, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
                items(m.shared, key = { "shared " + it.key }) { s -> SharedCard(m, s) }
                if (m.duplicates.isNotEmpty()) item { Text("Same person?", style = Type.strong, color = LocalPalette.current.primary, modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp)) } }
            items(m.duplicates, key = { it.ids.joinToString() }) { d ->
                val people = d.ids.mapNotNull(m::person)
                if (people.size > 1) ListItem({ Text(people.map { it.label }.distinct().joinToString(" and "), maxLines = 2, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button) { m.go(Screen.Compare(d)) },
                    supportingContent = { Text(if (people.size > 2) "${d.reason}, ${people.size} entries" else d.reason) },
                    leadingContent = { Box(Modifier.width(68.dp)) { Face(people[1], 44.dp, m.teluguLetters, Modifier.offset(x = 24.dp)); Face(people[0], 44.dp, m.teluguLetters) } })
            }
            if (m.doubles == 0) item { Text("No doubles left.", style = Type.body, modifier = Modifier.padding(16.dp)) }
        }
    }
    if (sure) Ask("Join ${certain.size} doubles?", "Every number, email and note is kept. The name already in your book stays, and a truly different one is kept as \"Also known as\". One undo takes them all apart again.", "Join", { sure = false; m.mergeCertain() }) { sure = false }
}

/** Two or more entries side by side, and what to keep from each. */
@Composable
fun CompareScreen(m: AppModel, d: Duplicate) {
    val c = LocalPalette.current
    val people = remember { m.toMerge(d) }
    if (people.size < 2) { LaunchedEffect(Unit) { m.back() }; return }
    val all = remember { m.choices(people) }
    var name by remember { mutableStateOf(all.names.firstOrNull()?.id) }
    var photo by remember { mutableStateOf(all.photos.firstOrNull()?.id) }
    var single by remember { mutableStateOf(emptyMap<String, String>()) }
    var dropped by remember { mutableStateOf(emptyMap<String, Set<String>>()) }
    var others by remember { mutableStateOf(true) }
    val mine = d.reason == "You chose them"
    fun nice(field: String, v: String) = if (field == "Birthday") niceDate(v) else v
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(if (mine) "Join into one" else "Same person?", m::back, close = true) { Button({ m.merge(d, Merger.Picks(name, photo, single, dropped, others)); m.back() }, Modifier.padding(end = 8.dp)) { Text("Join") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy((-14).dp, Alignment.CenterHorizontally)) { people.take(5).forEach { p -> Box(Modifier.clip(CircleShape).background(c.ground).padding(3.dp)) { Face(p, 88.dp, m.teluguLetters) } } }
            Text((if (mine) "" else "${d.reason}. ") + "Choose what to keep. You can undo this.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp))
            if (!mine) Pill("They're different people", { m.notSame(d); m.back() }, Modifier.padding(start = 16.dp, top = 12.dp), solid = false)
            Section("Name") {
                all.names.forEach { p -> Choose(p.label, name == p.id) { name = p.id } }
                if (all.names.size > 1) Tick("Keep the other under Also known as", others) { others = it }
            }
            if (all.photos.size > 1) Section("Photo") { Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { all.photos.forEachIndexed { i, p -> val on = photo == p.id
                Box(Modifier.clip(CircleShape).background(if (on) c.primary else Color.Transparent).selectable(on, role = Role.RadioButton) { photo = p.id }.semantics { contentDescription = "Photo ${i + 1}" }.padding(4.dp)) { Face(p, 72.dp, m.teluguLetters) } } } }
            all.singles.forEach { s -> Section(s.field) { s.options.forEach { v -> Choose(nice(s.field, v), (single[s.field] ?: s.options.first()) == v) { single = single + (s.field to v) } } } }
            all.many.forEach { s -> val out = dropped[s.field].orEmpty(); Section(s.field) { s.options.forEach { v -> Tick(v, v !in out) { on -> dropped = dropped + (s.field to if (on) out - v else out + v) } } } }
        }
    }
}

@Composable
private fun Tick(text: String, on: Boolean, onChange: (Boolean) -> Unit) = ListItem({ Text(text, maxLines = 3, overflow = TextOverflow.Ellipsis) }, Modifier.toggleable(on, role = Role.Checkbox, onValueChange = onChange), leadingContent = { Checkbox(on, null) }, colors = Clear)

@Composable
fun HistoryScreen(m: AppModel) {
    val c = LocalPalette.current
    var sure by remember { mutableStateOf(false) }
    var marking by remember { mutableStateOf(false) }
    var back by remember { mutableStateOf<Past?>(null) }
    LaunchedEffect(Unit) { m.loadHistory() }
    val list = m.history
    Scaffold(topBar = { TopBar("History", m::back) { IconTap(Glyph.FLAG, "Mark this point", { marking = true }); if (!list.isNullOrEmpty()) Link("Clear", { sure = true }) } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { Text("Undo takes back one change. Go back returns your whole book to how it was just before it.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            itemsIndexed(list.orEmpty(), key = { _, h -> h.id }) { i, h ->
                val point = h.action.startsWith(ContactBook.MARK)
                ListItem({ Text(if (point) h.action.removePrefix(ContactBook.MARK) else "${h.action} ${h.names.joinToString(" and ")}" + if (h.count > 2) " and ${h.count - 2} more" else "") },
                    leadingContent = { if (point) Mark(Glyph.FLAG, Rainbow[1].fill) else Mark(when (h.action) { "Deleted" -> Glyph.DELETE; "Merged" -> Glyph.MERGE; "Added", "Imported" -> Glyph.ADD; "Went back" -> Glyph.HISTORY; else -> Glyph.EDIT }, Rainbow[when (h.action) { "Deleted" -> 0; "Merged" -> 6; "Added", "Imported" -> 3; "Went back" -> 1; else -> 5 }].fill) },
                    supportingContent = { Text(Instant.ofEpochMilli(h.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))) },
                    trailingContent = { Row { if (!point) Link("Undo", { m.undo(h.id) }); if (point || i > 0) Link("Go back", { back = h }) } }, colors = Clear)
            }
            if (list != null && list.isEmpty()) item { Text("Changes you make will be listed here, so you can undo them.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
        }
    }
    back?.let { h ->
        val what by produceState<Pair<List<Contact>, List<String>>?>(null, h) { value = m.before(h.id) }
        what?.let { (change, go) -> Ask("Go back to ${Instant.ofEpochMilli(h.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))}?",
            if (change.isEmpty() && go.isEmpty()) "Your book is already as it was then." else listOfNotNull(change.size.takeIf { it > 0 }?.let { if (it == 1) "1 person returns to how they were" else "$it people return to how they were" }, go.size.takeIf { it > 0 }?.let { if (it == 1) "1 person you added since then goes" else "$it people you added since then go" }).joinToString(", and ") + ". You can undo this too.", "Go back", { back = null; m.goBack(h.id) }) { back = null } }
    }
    if (marking) MarkDialog(m) { marking = false }
    if (sure) Ask("Clear history?", "People you deleted and older versions are removed for good. Your book doesn't change.", "Clear", { sure = false; m.clearHistory() }) { sure = false }
}

/** People who were deleted, until a year has passed or they are deleted for good. */
@Composable
fun TrashScreen(m: AppModel) {
    val c = LocalPalette.current
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { m.loadTrash() }
    val list = m.trash.orEmpty(); val chosen = list.filter { it.who.id in picked }
    androidx.activity.compose.BackHandler(picked.isNotEmpty()) { picked = emptySet() }
    Scaffold(topBar = {
        if (chosen.isEmpty()) TopBar("Trash", m::back) { if (list.isNotEmpty()) Link("Empty", { sure = true }) }
        else TopBar("${chosen.size} selected", { picked = emptySet() }, close = true) { IconTap(Glyph.DELETE, "Delete for good", { sure = true }); Button({ m.untrash(chosen.map { it.who }); picked = emptySet() }, Modifier.padding(end = 8.dp)) { Text("Restore") } }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            if (list.isNotEmpty()) item { Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text("People you delete stay here for a year, as they were.", style = Type.small, color = c.soft, modifier = Modifier.weight(1f)); if (list.size > 1) Link(if (chosen.size == list.size) "Untick all" else "Select all", { picked = if (chosen.size == list.size) emptySet() else list.map { it.who.id }.toSet() }) } }
            items(list, key = { it.who.id }) { g -> val on = g.who.id in picked
                ListItem({ Text(g.who.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.toggleable(on, role = Role.Checkbox) { picked = if (it) picked + g.who.id else picked - g.who.id },
                    supportingContent = { Text("Deleted " + Instant.ofEpochMilli(g.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a")) + (g.who.main?.let { "\n$it" } ?: "")) },
                    leadingContent = { if (on) Box(Modifier.size(44.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) { Icon(Glyph.CHECK.icon, null, tint = c.scheme.onPrimary) } else Face(g.who, 44.dp, m.teluguLetters) },
                    trailingContent = { if (picked.isEmpty()) Link("Restore", { m.untrash(listOf(g.who)) }) }, colors = Clear) }
            if (m.trash?.isEmpty() == true) item { Text("The trash is empty. People you delete will wait here for a year, in case you want them back.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
        }
    }
    if (sure) { val go = chosen.ifEmpty { list }.map { it.who }
        Ask(if (chosen.isEmpty()) "Empty the trash?" else if (go.size == 1) "Delete ${go[0].label} for good?" else "Delete ${go.size} people for good?", (if (go.size == 1) "They leave" else "All ${go.size} leave") + " the history too. After this, only a backup can bring them back.", "Delete for good", { sure = false; picked = emptySet(); m.destroy(go) }) { sure = false } }
}

/** How calls to one person go, and what time it is where they are. */
@Composable
fun Calling(m: AppModel, p: Contact) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val away = m.abroad(p); val now = m.wayFor(p)
    ListItem({ Text("Calls go by") }, Modifier.clickable(role = Role.Button) { open = true }, supportingContent = { Text(if (p.callBy != null) "You chose this for them" else if (away != null && now == Way.PHONE && m.whenAbroad != Way.PHONE) "${m.whenAbroad.title.substringBefore(' ')} isn't on this phone" else if (away != null) "Because their number is from ${if (away.iso.isEmpty()) "another country" else away.name}" else "The usual way") },
        leadingContent = { AppMark(wayIcon(now), glyphOf(now), colourOf(now)) }, trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) { Text(now.title, style = Type.label, color = c.primary); Icon(Glyph.DOWN.icon, null, tint = c.primary) } }, colors = Clear)
    if (p.phones.size > 1) Pick("Main number", "Used first for calls and messages", p.main.orEmpty(), p.phones.map { it.value }) { m.save(p.withMain(p.phones[it].value), "Main number changed") }
    if (m.sims.isNotEmpty()) Pick("Call from", if (p.sim == null) "Android's own setting decides" else "Whenever you phone them", simName(m, p.sim), listOf(simName(m, null)) + m.sims.map { simName(m, it.slot) }) { i -> m.save(p.withSim(if (i == 0) null else m.sims[i - 1].slot), "Saved") }
    if (open) Sheet("Call ${p.name.given.ifEmpty { p.label }} by", { open = false }) {
        Choose("Automatic", p.callBy == null, "By where their number is from") { m.save(p.withCallBy(null)); open = false }
        Way.entries.filter { m.hasApp(it) }.forEach { w -> ListItem({ Text(w.title) }, Modifier.selectable(p.callBy == w, role = Role.RadioButton) { m.save(p.withCallBy(w)); open = false }, leadingContent = { RadioButton(p.callBy == w, null) }, trailingContent = { Link("Call now", { open = false; m.call(ctx, p, w) }) }, colors = Clear) }
        if (Way.entries.count { m.hasApp(it) } == 1) Text("WhatsApp, Telegram, Signal and Google Meet appear here when they're on this phone.", style = Type.small, color = c.soft, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun wayIcon(w: Way) = if (w == Way.PHONE) null else rememberAppIcon(*com.adabala.parichayalu.calls.Ways.apps(w).toTypedArray())
fun glyphOf(w: Way) = when (w) { Way.PHONE -> Glyph.CALL; Way.WHATSAPP_VIDEO, Way.MEET -> Glyph.VIDEO; else -> Glyph.CALL }
fun colourOf(w: Way) = when (w) { Way.PHONE -> Color(0xFF1E8E3E); Way.WHATSAPP, Way.WHATSAPP_VIDEO -> Color(0xFF128C7E); Way.TELEGRAM -> Color(0xFF1C84C6); Way.SIGNAL -> Color(0xFF3A5BD9); Way.MEET -> Color(0xFF00796B) }

/** "10:40 PM to 1:40 AM there now", and whether that is night. */
fun thereNow(c: Country, now: Instant = Instant.now()): Pair<String, Boolean>? {
    if (c.zones.isEmpty()) return null
    val f = DateTimeFormatter.ofPattern("h:mm a"); val t = Countries.clocks(c, now).map { it.format(f) }.distinct()
    return (if (t.size == 1) "${t[0]} there now" else "${t[0]} to ${t[1]} there now") + ", ${c.name}" to Countries.asleep(c, now)
}
