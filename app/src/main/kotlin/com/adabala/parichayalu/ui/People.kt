@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.adabala.parichayalu.ui

import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.R
import com.adabala.parichayalu.core.*
import java.time.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/** Asked for by name, so it isn't replaced by the family tab. */
const val EVERYONE = "\u0000all"
/** The people on Home, chosen the same way as a group's. */
const val HOME = "\u0000home"

@Composable
fun PeopleScreen(m: AppModel) {
    val b = m.browse
    val c = LocalPalette.current
    val ctx = LocalContext.current
    val query = b.query; val group = b.group; val path = b.path; val picked = b.picked
    var renaming by remember { mutableStateOf(false) }
    var dropping by remember { mutableStateOf(false) }
    var ringing by remember { mutableStateOf(false) }
    var grouping by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var dividing by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(false) }
    var filtering by remember { mutableStateOf(false) }
    var emptying by remember { mutableStateOf(false) }
    var parting by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf(false) }
    val box = remember { FocusRequester() }
    LaunchedEffect(b) { if (b.focus) { b.focus = false; box.requestFocus() } }
    val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val old = group == ARCHIVED // a place of its own: nothing here is mixed with the rest of the book
    val wish = remember(query, m.people, m.talks, old) { if (old) null else m.wish(query) }
    val told = b.answer?.takeIf { it.first == query }?.second?.people?.takeIf { it.isNotEmpty() }
    val base = remember(m.everyone, m.talks, query, group, b.only, b.traits, told) {
        val from = if (old) m.findArchived(query) else told?.mapNotNull(m::person) ?: wish?.people ?: m.find(query).filter { p -> query.isNotBlank() || b.only?.let { p.id in it.second } ?: (group == null || group in p.groups) } // a search looks at everyone
        from.filter { m.fits(it, b.traits) }
    }
    val found = remember(base, b.picks, b.order, m.talks, m.stamps, query) { if (query.isNotBlank()) base else arrange(if (b.picks.isEmpty()) base else Facets(base).fit(b.picks), b.order, m.talks, m.stamps) }
    // where we are inside a group that divides itself: Helpers, then Plumber, then KPHB
    val by = group?.takeIf { query.isBlank() && b.only == null && b.order == Order.NAME }?.let(m::splitOf).orEmpty()
    val (inside, parts) = remember(found, by, path) {
        var l = found; path.forEachIndexed { i, t -> by.getOrNull(i)?.let { x -> l = Splits.parts(l, x).firstOrNull { it.title == t }?.people.orEmpty() } }
        l to (by.getOrNull(path.size)?.let { Splits.parts(l, it) }.orEmpty().takeIf { it.size > 1 }.orEmpty())
    }
    fun show(g: String?) { b.group = g; b.path = emptyList(); b.only = null; b.picks = emptySet() }
    BackHandler(query.isNotEmpty() && picked.isEmpty()) { b.query = "" }
    BackHandler(path.isNotEmpty() && picked.isEmpty()) { b.path = path.dropLast(1) }
    val chosen = m.everyone.filter { it.id in picked }
    BackHandler(picked.isNotEmpty()) { b.picked = emptySet() }
    fun toggle(id: String) { b.picked = if (id in picked) picked - id else picked + id }

    Tabs(m, Screen.People(), top = {
        if (chosen.isNotEmpty()) TopBar("${chosen.size} selected", { b.picked = emptySet() }, close = true) {
            if (inside.any { it.id !in picked }) IconTap(Glyph.TICKS, "Select all", { b.picked = picked + inside.map { it.id } })
            if (!old) IconTap(Glyph.TAG, "Add to a group", { grouping = true })
            IconTap(Glyph.DELETE, "Delete", { deleting = true })
            if (old) Button({ m.bringBack(chosen); b.picked = emptySet() }, Modifier.padding(horizontal = 8.dp)) { Text("Restore") } else Button({ changing = true }, Modifier.padding(horizontal = 8.dp)) { Text("Change") }
        } else Column(Modifier.glow(c.hue(group ?: "everyone"), c.primary, reach = 165.dp).statusBarsPadding()) {
            TextField(query, { b.query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(box).testTag("search"), placeholder = { Text("Name, తెలుగు, or \"no group\"", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = CircleShape,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { keys?.hide(); if (!old && !m.thinking && (wish == null || wish.people.isEmpty()) && b.answer?.first != query && query.trim().substringBefore(' ').lowercase() !in ORDERS && m.canAsk(query, found.isEmpty())) m.askMedha(b) }),
                leadingIcon = { Icon(Glyph.SEARCH.icon, null) }, trailingIcon = if (query.isNotEmpty()) ({ IconTap(Glyph.CLOSE, "Clear search", { b.query = "" }) }) else null,
                colors = TextFieldDefaults.colors(focusedContainerColor = c.panel, unfocusedContainerColor = c.panel, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
            if (query.isBlank()) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val only = b.only
                if (only != null) InputChip(true, { b.only = null }, { Text(only.first, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.weight(1f, fill = false), trailingIcon = { Icon(Glyph.CLOSE.icon, "Show everyone", Modifier.size(18.dp)) })
                else {
                    Drop(group ?: "Everyone", Modifier.weight(1f, fill = false), dot = group?.let(c::hue) ?: c.primary) { choosing = true }
                    // the last part chosen; its cross goes up one
                    path.lastOrNull()?.let { t -> InputChip(true, { b.path = path.dropLast(1) }, { Text(t.ifEmpty { by.getOrNull(path.size - 1)?.empty.orEmpty() }, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.weight(1f, fill = false), trailingIcon = { Icon(Glyph.CLOSE.icon, "Back to all", Modifier.size(18.dp)) }) }
                    if (parts.isNotEmpty()) Drop(by[path.size].title, Modifier.weight(1f, fill = false)) { parting = true }
                }
                }
                val n = b.traits.size + b.picks.size + if (b.order == Order.NAME) 0 else 1
                BadgedBox({ if (n > 0) Badge { Text("$n") } }) { IconTap(Glyph.FILTER, "Sort and filter", { filtering = true }, tint = if (n > 0) c.primary else c.soft) }
            }
        }
    }) { pad ->
        val state = b.list
        val letters = query.isBlank() && parts.isEmpty() && inside.size > 25 && b.order == Order.NAME
        // position of each letter's first person; the count line comes first, and sometimes another line or two
        val above = 1 + (if (old) 1 else 0) + if (b.traits.isNotEmpty() || b.picks.isNotEmpty()) 1 else 0
        val starts = remember(inside, letters, above) { if (!letters) emptyMap() else LinkedHashMap<Char, Int>().apply { inside.forEachIndexed { i, p -> putIfAbsent(Telugu.section(p.label), i + above) } } }
        val scope = rememberCoroutineScope()
        KeysAway(state)
        Box(Modifier.room(pad).fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(end = if (letters) 20.dp else 0.dp), state, contentPadding = PaddingValues(bottom = 88.dp)) {
            if (wish != null && told == null) item(key = "wish") { WishCard(m, wish) { b.picked = wish.people.map { it.id }.toSet() } }
            if (old && query.isBlank()) item(key = "about") { Text("Kept for reference. They stay out of every list, search and suggestion. If they call, you still see their name.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
            if (!old && query.isNotBlank() && (wish == null || wish.people.isEmpty())) item(key = "ask") { AskCard(m, b, found.isEmpty()) }
            item {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (query.isBlank()) (if (inside.size == 1) "1 person" else "${inside.size} people") else "${found.size} found", style = Type.label, color = c.soft, modifier = Modifier.weight(1f))
                    val g = group
                    if (b.traits.isNotEmpty() || b.picks.isNotEmpty() || b.only != null) Link("Select all", { b.picked = inside.map { it.id }.toSet() })
                    else if (old && query.isBlank()) Link("Select all", { b.picked = inside.map { it.id }.toSet() })
                    else if (g != null && query.isBlank()) {
                        Link("Choose people", { m.go(Screen.Members(g)) })
                        Box {
                            var open by remember { mutableStateOf(false) }
                            IconTap(Glyph.MORE, "Group options", { open = true })
                            DropdownMenu(open, { open = false }) { DropdownMenuItem({ Text("Select everyone") }, { open = false; b.picked = inside.map { it.id }.toSet() }); DropdownMenuItem({ Text("Empty a field") }, { open = false; emptying = true }); DropdownMenuItem({ Text("Archive everyone") }, { open = false; m.putAway(inside) }); DropdownMenuItem({ Text("Rename group") }, { open = false; renaming = true }); DropdownMenuItem({ Text("Divide by") }, { open = false; dividing = true }); DropdownMenuItem({ Text("Group ringtone") }, { open = false; ringing = true }); DropdownMenuItem({ Text("Remove group") }, { open = false; dropping = true }) }
                        }
                    }
                }
            }
            if (query.isBlank() && (b.traits.isNotEmpty() || b.picks.isNotEmpty())) item(key = "traits") { FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                b.picks.forEach { k -> InputChip(true, { b.picks = b.picks - k }, { Text(k.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, trailingIcon = { Icon(Glyph.CLOSE.icon, "Remove", Modifier.size(18.dp)) }) }
                b.traits.forEach { t -> InputChip(true, { b.traits = b.traits - t }, { Text(t.title) }, trailingIcon = { Icon(Glyph.CLOSE.icon, "Remove", Modifier.size(18.dp)) }) } } }
            // someone can be in two parts, such as two companies, but a face can only grow from one place
            val firsts = HashSet<String>()
            (if (parts.isEmpty()) listOf(Part("\u0000", inside)) else parts).forEach { part ->
            if (parts.isNotEmpty()) stickyHeader(key = "part " + part.title) { Row(Modifier.fillMaxWidth().background(c.ground).clickable(role = Role.Button) { b.path = path + part.title }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(part.title.ifEmpty { by[path.size].empty }, style = Type.strong, color = if (part.title.isEmpty()) c.soft else c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Text("${part.people.size}", style = Type.label, color = c.soft) } }
            val lead = part.people.filter { firsts.add(it.id) }.map { it.id }.toSet()
            items(part.people, key = { part.title + "\n" + it.id }) { p ->
                val on = p.id in picked
                val first = p.main?.takeIf { picked.isEmpty() }
                Swipe(p.label, first?.let { { m.call(ctx, p) } }, first?.let { n -> { ctx.write(n); Unit } }) {
                ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    Modifier.combinedClickable(role = Role.Button, onLongClickLabel = "Select", onLongClick = { toggle(p.id) }) { if (picked.isEmpty()) m.go(Screen.Person(p.id)) else toggle(p.id) }.semantics { if (picked.isNotEmpty()) selected = on },
                    supportingContent = (when (b.order) { Order.COMPANY -> p.company.ifBlank { "No company" }; Order.WORK -> p.jobTitle.ifBlank { "No work" }; Order.AREA -> p.area.ifBlank { "No area" }; Order.LAST, Order.LONGEST -> m.talks.last(p)?.let { "Last call " + whenCalled(it) } ?: "Not in your call list"; Order.ADDED -> m.stamps[p.id]?.added?.takeIf { it > 0 }?.let { "Added " + dayOf(it) } ?: "Added before this was noted"; Order.EDITED -> m.stamps[p.id]?.edited?.takeIf { it > 0 }?.let { "Edited " + dayOf(it) } ?: "No edits noted"; Order.MOST -> m.talks.count(p).let { if (it == 1) "1 call" else "$it calls" }; else -> null }.takeIf { query.isBlank() } ?: about(p))?.let { t -> { Text(t, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    leadingContent = { if (on) Box(Modifier.size(44.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) { Icon(Glyph.CHECK.icon, null, tint = c.scheme.onPrimary) } else Face(p, 44.dp, m.teluguLetters, if (p.id in lead) Modifier.zoom(p.id) else Modifier) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (m.isNew(p.id)) NewMark()
                            if (p.privacy == Privacy.PRIVATE) Icon(Glyph.LOCK.icon, "Private", Modifier.size(16.dp), tint = c.soft)
                            if (p.starred) Icon(Glyph.STAR_ON.icon, "On Home", Modifier.padding(start = 8.dp).size(18.dp), tint = c.primary)
                        }
                    }, colors = ListItemDefaults.colors(containerColor = if (on) c.scheme.secondaryContainer else Color.Transparent))
                }
            }
            }
            // they aren't mixed in, but you are told they exist
            if (!old && query.isNotBlank()) item(key = "old") { val n = remember(query, m.archive) { m.findArchived(query).size }; if (n > 0) ListItem({ Text(if (n == 1) "1 more in your archive" else "$n more in your archive") }, Modifier.clickable(role = Role.Button) { b.only = null; b.traits = emptySet(); b.path = emptyList(); b.group = ARCHIVED }, leadingContent = { Mark(Glyph.HISTORY, c.soft, 44.dp) }, colors = Clear) }
            if (found.isEmpty() && (b.traits.isNotEmpty() || b.picks.isNotEmpty() || b.only != null)) item { Text("Nobody here fits.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            else if (found.isEmpty() && old) item { Text("Nobody here.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            else if (found.isEmpty() && query.isBlank() && group != null) item { Text("Nobody is in this group yet. Tap Choose people to add them.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            else if (found.isEmpty() && wish == null && b.answer?.first != query) item { Text("Nobody matches. Try a place, a job or something from your notes.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            if (!old && found.isEmpty() && wish == null && query.trim().length > 2) item { Column(Modifier.padding(horizontal = 16.dp)) { Text("You can also ask for", style = Type.small, color = c.soft); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Wishes.IDEAS.forEach { i -> SuggestionChip({ b.query = i }, { Text(i) }) } } } }
            if (!old && found.isEmpty() && wish == null && query.trim().length > 2 && b.answer?.first != query && !Cue.asks(query)) item { val new = remember(query) { m.read(query) }; if (new.hasContent) ListItem({ Text("Add ${new.label.ifEmpty { "this number" }}") }, Modifier.clickable(role = Role.Button) { m.go(Screen.Edit(Contact(), isNew = true, line = query.trim())) }, supportingContent = summary(new).takeIf { it.isNotEmpty() }?.let { t -> { Text(t) } },
                leadingContent = { Box(Modifier.size(44.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) { Icon(Glyph.ADD.icon, null, tint = c.scheme.onPrimary) } }, colors = Clear) }
        }
        if (letters) LetterRail(starts.keys.toList(), Modifier.align(Alignment.TopEnd).padding(bottom = 88.dp)) { l -> scope.launch { state.scrollToItem(starts.getValue(l)) } }
        }
    }
    if (grouping) GroupSheet(m, emptyList(), { grouping = false }) { l -> m.saveAll(chosen.map { it.copy(groups = (it.groups + l).distinct()) }, addedTo(l)); b.picked = emptySet() }
    group?.let { g ->
        if (renaming) NameDialog("Rename $g", "Rename", g, { renaming = false }) { name -> if (!isArchive(name)) b.group = name; m.renameGroup(g, name) }
        if (dividing) DivideDialog(m, g) { dividing = false; b.path = emptyList() }
        if (ringing) ToneSheet(m, Whose.Group(g), g) { ringing = false }
        if (dropping) Ask("Remove $g?", "Only the group goes. Everyone in it stays in your book.", "Remove", { dropping = false; show(null); m.dropGroup(g) }) { dropping = false }
    }
    if (deleting) Ask("Delete ${if (chosen.size == 1) chosen[0].label else "${chosen.size} people"}?", "You can bring them back from Trash.", "Delete", { deleting = false; m.delete(chosen.map { it.id }, "${chosen.size} deleted"); b.picked = emptySet() }) { deleting = false }
    if (choosing) GroupSheet(m, group, { choosing = false }, ::show)
    if (emptying) ClearSheet(m, inside, { emptying = false }) { emptying = false }
    if (filtering) FilterSheet(m, b, base, found.size) { filtering = false }
    if (changing) ManySheet(m, chosen, { changing = false }) { changing = false; b.picked = emptySet() }
    if (parting) by.getOrNull(path.size)?.let { x -> Sheet(x.title, { parting = false }) { parts.forEach { p -> ListItem({ Text(p.title.ifEmpty { x.empty }) }, Modifier.clickable(role = Role.Button) { b.path = path + p.title; parting = false }, leadingContent = { Mark(if (x == By.AREA) Glyph.PLACE else if (x == By.WORK) Glyph.WORK else Glyph.CROWD, if (p.title.isEmpty()) c.soft else c.hue(p.title)) }, trailingContent = { Text("${p.people.size}", style = Type.label, color = c.soft) }, colors = Clear) } } }
}

/** Slide a finger along the letters to jump through a long list. */
@Composable
fun LetterRail(letters: List<Char>, modifier: Modifier, onLetter: (Char) -> Unit) {
    val c = LocalPalette.current
    var height by remember { mutableIntStateOf(1) }
    var at by remember { mutableStateOf<Char?>(null) }
    fun pick(y: Float) { val l = letters[(y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)]; if (l != at) { at = l; onLetter(l) } }
    Row(modifier.fillMaxHeight()) {
        at?.let { Box(Modifier.padding(top = 80.dp, end = 20.dp).size(64.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) { Text("$it", style = Type.title, color = c.scheme.onPrimary) } }
        Column(Modifier.width(30.dp).fillMaxHeight().onSizeChanged { height = maxOf(1, it.height) }.pointerInput(letters) {
            awaitEachGesture {
                val down = awaitFirstDown(); pick(down.position.y); down.consume()
                do { val e = awaitPointerEvent(); e.changes.forEach { pick(it.position.y); it.consume() } } while (e.changes.any { it.pressed })
                at = null
            }
        }.clearAndSetSemantics { contentDescription = "Letters" }, horizontalAlignment = Alignment.CenterHorizontally) {
            letters.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text("$it", style = MaterialTheme.typography.labelSmall, color = if (it == at) c.primary else c.soft) } }
        }
    }
}

/** What was understood, in one line. */
fun summary(c: Contact) = (c.phones.map { it.value } + c.emails.map { it.value } + listOf(c.jobTitle, c.company, c.area) + c.groups + c.notes).filter { it.isNotEmpty() }.joinToString(", ")

@Composable
private fun DivideDialog(m: AppModel, group: String, close: () -> Unit) {
    val options = listOf(emptyList<By>() to "Nothing, one plain list", listOf(By.COMPANY) to "Company, past ones too", listOf(By.FAMILY) to "Family name", listOf(By.WORK, By.AREA) to "Work, then area", listOf(By.AREA) to "Area")
    val now = m.splitOf(group)
    AlertDialog(close, title = { Text("Divide $group by") }, confirmButton = {}, dismissButton = { TextButton(close) { Text("Cancel") } }, text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        options.forEach { (by, name) -> ListItem({ Text(name) }, Modifier.selectable(now == by, role = Role.RadioButton) { m.split(group, by); close() }, leadingContent = { RadioButton(now == by, null) }, colors = Clear) }
        Text("It comes from each person's own details, so it keeps itself up to date.", style = Type.small, color = LocalPalette.current.soft, modifier = Modifier.padding(16.dp))
    } })
}

/** Something to remember about someone. A day in the words offers a reminder. */
@Composable
private fun NoteDialog(m: AppModel, p: Contact, words: String, close: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(words) }
    var remind by remember { mutableStateOf(true) }
    val today = remember { LocalDate.now() }
    val at = remember(text) { When.moment(text, java.time.LocalDateTime.now()) }
    val on = at?.toLocalDate() ?: remember(text) { When.find(text, today) }
    val bell = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // what Medha found in the note, all ticked until the person says otherwise
    var found by remember { mutableStateOf<List<Brain.Found>?>(null) }
    var off by remember { mutableStateOf(emptySet<Int>()) }
    AlertDialog({ m.stopThinking(); close() }, title = { Text("About ${p.name.given.ifEmpty { p.label }}") }, dismissButton = { TextButton({ m.stopThinking(); close() }) { Text("Cancel") } }, confirmButton = { TextButton({
        val day = on.takeIf { remind }; val more = found.orEmpty().filterIndexed { i, _ -> i !in off }; m.stopThinking()
        if (more.isEmpty()) day.takeIf { found.isNullOrEmpty() }.let { d -> m.note(p, if (d != null && at != null) When.strip(text) else text.trim(), d, if (d != null && at != null) at.toLocalTime().toString().take(5) else "") } else m.save(more.fold(p.copy(notes = p.notes + text.trim())) { c, f -> f.apply(c) }.tidy(), "Noted, with ${if (more.size == 1) "1 detail" else "${more.size} details"}")
        close()
        if (day != null && android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) bell.launch(Manifest.permission.POST_NOTIFICATIONS)
    }, enabled = text.isNotBlank()) { Text("Save") } }, text = { Column(Modifier.verticalScroll(rememberScrollState())) {
        val box = remember { FocusRequester() }; LaunchedEffect(Unit) { runCatching { box.requestFocus() } }
        Field("What to remember", text, { text = it; found = null; off = emptySet() }, Modifier.focusRequester(box), caps = KeyboardCapitalization.Sentences, lines = 3)
        found?.let { l -> if (l.isEmpty()) Text("Medha found no details to pull out. The note is kept as it is.", style = Type.small, color = LocalPalette.current.soft, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
            else l.forEachIndexed { i, f -> Row(Modifier.fillMaxWidth().toggleable(i !in off, role = Role.Checkbox) { off = if (it) off - i else off + i }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Checkbox(i !in off, null); Text(f.title, style = Type.body, modifier = Modifier.padding(start = 12.dp)) } } }
        if (m.medhaReady && (m.medhaFull || p.privacy != Privacy.PRIVATE) && found == null && text.trim().length > 12) { if (m.thinking) Thinking(m, Modifier.padding(top = 8.dp)) else Link("Pull out the details with Medha", { m.sortNote(p, text.trim()) { found = it } }, glyph = Glyph.SPARK) }
        if (!found.isNullOrEmpty()) { } else if (on != null) FilterChip(remind, { remind = !remind }, { Text("Remind me ${dayText(on)}" + (at?.let { " at " + timeText(it.toLocalTime().toString()) } ?: "")) }, Modifier.padding(top = 8.dp), leadingIcon = { Icon((if (remind) Glyph.CHECK else Glyph.DATE).icon, null, Modifier.size(18.dp)) })
        else Text("Add a day or time for a reminder, like \"call back Tuesday\" or \"in 15 mins\".", style = Type.small, color = LocalPalette.current.soft, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
    } })
}

fun dayText(d: LocalDate): String = when (java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), d)) { 0L -> "today"; 1L -> "tomorrow"; else -> "on " + d.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) }

private val Ideas = listOf("Family", "Relatives", "Colleagues", "High school", "College", "Friends", "Neighbours", "Helpers")

@Composable
private fun NameDialog(title: String, action: String, start: String, close: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    AlertDialog(onDismissRequest = close, title = { Text(title) }, text = { Field("Group name", name, { name = it }, caps = KeyboardCapitalization.Words) },
        confirmButton = { TextButton({ onDone(name.trim()); close() }, enabled = name.isNotBlank() && name.trim() != start) { Text(action) } }, dismissButton = { TextButton(close) { Text("Cancel") } })
}

/** Names a group, then goes straight to choosing who is in it. */
@Composable
fun NewGroupDialog(m: AppModel, close: () -> Unit) {
    var name by remember { mutableStateOf("") }
    fun make(n: String) { close(); val g = m.makeGroup(n); m.tab(Screen.People(group = g)); m.go(Screen.Members(g)) }
    AlertDialog(onDismissRequest = close, title = { Text("New group") }, confirmButton = { TextButton({ make(name) }, enabled = name.isNotBlank()) { Text("Next") } }, dismissButton = { TextButton(close) { Text("Cancel") } }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Field("Group name", name, { name = it }, caps = KeyboardCapitalization.Words)
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Ideas.filter { i -> m.groups.none { it.equals(i, true) } }.forEach { i -> SuggestionChip({ make(i) }, { Text(i) }) } }
        }
    })
}

/** Everyone, with a tick beside those in the group. */
@Composable
fun MembersScreen(m: AppModel, group: String) {
    val c = LocalPalette.current
    val before = remember { if (group == HOME) m.close.map { it.id }.toSet() else m.people.filter { group in it.groups }.map { it.id }.toSet() }
    var ids by remember { mutableStateOf(before) }
    var query by remember { mutableStateOf("") }
    val found = remember(query, m.people) { m.find(query) }
    Scaffold(topBar = { TopBar(if (group == HOME) "People on Home" else group, m::back, close = true) { Button({ if (group == HOME) m.seat(m.close.map { it.id }.filter { it in ids } + m.people.map { it.id }.filter { it in ids && it !in before }) else m.setMembers(group, ids); m.back() }, Modifier.padding(end = 8.dp)) { Text(if (ids.isEmpty()) "Save" else "Save ${ids.size}") } } }) { pad ->
        Column(Modifier.room(pad).fillMaxSize()) {
            Field("Find a name", query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxSize()) {
                items(found, key = { it.id }) { p ->
                    val on = p.id in ids
                    ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.toggleable(on, role = Role.Checkbox) { ids = if (it) ids + p.id else ids - p.id },
                        supportingContent = about(p)?.let { t -> { Text(t, maxLines = 1, overflow = TextOverflow.Ellipsis) } }, leadingContent = { Face(p, 44.dp, m.teluguLetters) }, trailingContent = { Checkbox(on, null) }, colors = Clear)
                }
                if (found.isEmpty()) item { Text("Nobody matches.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            }
        }
    }
}

/**
 * Choosing groups from a list that may be long: search it, tick as many as fit, or type a name that isn't there yet.
 * [on] are ticked to begin with and come first, then the groups with the most people.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupSheet(m: AppModel, on: List<String>, close: () -> Unit, onDone: (List<String>) -> Unit) {
    val c = LocalPalette.current
    var text by remember { mutableStateOf("") }
    var ticked by remember { mutableStateOf(on.toSet()) }
    var made by remember { mutableStateOf(emptyList<String>()) }
    val counts = remember { m.people.flatMap { it.groups }.groupingBy { it }.eachCount() }
    val ideas = remember { if (m.groups.size > 5) emptyList() else Ideas.filter { i -> m.groups.none { it.equals(i, true) } } }
    val all = remember(made) { made + ((m.groups + on).distinct().sortedWith(compareBy({ it !in on }, { -(counts[it] ?: 0) }, { it.lowercase() })) + ideas).filter { it !in made } }
    val word = text.trim(); val shown = if (word.isEmpty()) all else Telugu.fold(word).let { w -> all.filter { w in Telugu.fold(it) || it.contains(word, true) } }
    fun make() { made = listOf(word) + made; ticked = ticked + word; text = "" }
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.scheme.surfaceContainerLow) {
        Row(Modifier.padding(start = 24.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Groups", style = Type.head, color = c.ink, modifier = Modifier.weight(1f))
            Button({ val typed = word.takeIf { it.isNotEmpty() && shown.isEmpty() }; onDone(all.filter { it in ticked } + listOfNotNull(typed)); close() }, enabled = ticked != on.toSet() || word.isNotEmpty() && shown.isEmpty()) { Text("Done") }
        }
        Field("Find a group, or name a new one", text, { text = it }, Modifier.padding(horizontal = 16.dp), caps = KeyboardCapitalization.Words)
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
            if (word.isNotEmpty() && all.none { it.equals(word, true) }) item(key = "\nnew") { ListItem({ Text("Make \u201c$word\u201d") }, Modifier.clickable(role = Role.Button, onClick = ::make), leadingContent = { Mark(Glyph.ADD, c.primary, 34.dp) }, colors = Clear) }
            items(shown, key = { it }) { g -> val yes = g in ticked; val n = counts[g] ?: 0
                ListItem({ Text(g, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.toggleable(yes, role = Role.Checkbox) { ticked = if (it) ticked + g else ticked - g },
                    supportingContent = { Text(if (n == 0) "New" else if (n == 1) "1 person" else "$n people") }, leadingContent = { Mark(Glyph.TAG, c.hue(g), 34.dp) }, trailingContent = { Checkbox(yes, null) }, colors = Clear) }
        }
    }
}
/** "Added to Work", or to however many. */
fun addedTo(l: List<String>) = if (l.size == 1) "Added to ${l[0]}" else "Added to ${l.size} groups"

fun Context.write(number: String) = open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

fun Context.open(vararg options: Intent): Boolean {
    for (i in options) try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: ActivityNotFoundException) { }
    return false
}

/** "today", "yesterday" or the date, in a sentence. */
fun dayOf(at: Long): String { val d = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate(); val now = LocalDate.now()
    return when (d) { now -> "today"; now.minusDays(1) -> "yesterday"; else -> d.format(DateTimeFormatter.ofPattern(if (d.year == now.year) "d MMMM" else "d MMMM yyyy")) } }

/** Beside someone who came in this week and hasn't been looked at yet. */
@Composable
fun NewMark() { val c = LocalPalette.current; Text("New", style = Type.label, color = c.scheme.onPrimaryContainer, modifier = Modifier.clip(CircleShape).background(c.scheme.primaryContainer).padding(horizontal = 10.dp, vertical = 3.dp)) }

fun niceDate(iso: String): String = runCatching {
    if (iso.startsWith("--")) LocalDate.parse("2000-" + iso.drop(2)).format(DateTimeFormatter.ofPattern("d MMMM"))
    else LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
}.getOrDefault(iso)

@Composable
fun PersonScreen(m: AppModel, p: Contact, note: Boolean = false, words: String = "") {
    var noting by remember { mutableStateOf(note) }
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var linking by remember { mutableStateOf(false) }
    var recalled by remember(p.id) { mutableStateOf<String?>(null) }
    var writing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var grouping by remember { mutableStateOf(false) }
    fun missing() { m.notice = Notice("No app on this phone can do that") }
    val who = p.name.given.ifEmpty { p.label }
    var blocking by remember { mutableStateOf(false) }; var blocked by remember(p.id) { mutableStateOf(false) }; LaunchedEffect(p.phones, m.barred, m.phoneApp) { blocked = m.isBlocked(p) }
    val own = c.of(p.id).fill
    Scaffold(Modifier.glow(own, own, c.primary, reach = 300.dp), containerColor = Color.Transparent, topBar = {
        TopAppBar({}, navigationIcon = { IconTap(Glyph.BACK, "Back", m::back) }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent), actions = {
            IconTap(if (p.starred) Glyph.STAR_ON else Glyph.STAR, if (p.starred) "Take off Home" else "Show on Home", { m.save(p.copy(starred = !p.starred)) }, tint = if (p.starred) c.primary else c.soft)
            IconTap(Glyph.SHARE, "Share contact card", { m.send(listOf(p), ctx) }); IconTap(Glyph.EDIT, "Edit", { m.go(Screen.Edit(p, false)) })
            Box {
                var open by remember { mutableStateOf(false) }
                val tint = c.of(p.id)
                IconTap(Glyph.MORE, "More", { open = true })
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem({ Text(if (p.archived) "Restore" else "Archive") }, { open = false; if (p.archived) m.bringBack(listOf(p)) else { m.back(); m.putAway(listOf(p)) } })
                    if (m.phoneApp && p.phones.isNotEmpty()) DropdownMenuItem({ Text(if (blocked) "Unblock" else "Block") }, { open = false; if (blocked) m.unblock(p.phones.map { it.value }, who) else blocking = true })
                    DropdownMenuItem({ Text("Show QR code") }, { open = false; m.go(Screen.Qr(p.id)) })
                    DropdownMenuItem({ Text("Add to home screen") }, { open = false; if (!com.adabala.parichayalu.data.HomeScreen.pin(ctx, p, tint.fill.toArgb(), tint.on.toArgb(), m.teluguLetters)) m.notice = Notice("This phone's home screen doesn't take shortcuts") })
                    DropdownMenuItem({ Text(if (m.me == p.id) "This isn't me" else "This is me") }, { open = false; m.thisIsMe(if (m.me == p.id) null else p.id) })
                }
            }
        })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Face(p, 116.dp, m.teluguLetters, Modifier.zoom(p.id))
            Text(p.label, style = Type.title, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
            val line = m.upcoming.firstOrNull { it.contact.id == p.id }?.let(::describe) ?: listOf(p.jobTitle, p.company).filter { it.isNotEmpty() }.joinToString(", ")
            if (line.isNotEmpty()) Text(line, style = Type.body, color = c.soft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            m.abroad(p)?.let { thereNow(it) }?.let { (t, night) -> Text(if (night) "$t. They may be asleep." else t, style = Type.label, color = if (night) c.scheme.tertiary else c.primary, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp)) }
            if (blocked) Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(c.scheme.errorContainer, c.scheme.onErrorContainer)) { Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("Blocked. Their calls don't reach you.", style = Type.body, modifier = Modifier.weight(1f)); TextButton({ m.unblock(p.phones.map { it.value }, who) }, colors = ButtonDefaults.textButtonColors(contentColor = c.scheme.onErrorContainer)) { Text("Unblock") } } }
            if (p.archived) Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(c.panel, c.ink)) { Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text("Archived. Kept for reference only.", style = Type.body, modifier = Modifier.weight(1f)); Link("Restore", { m.bringBack(listOf(p)) }) } }
            if (m.lapsed.any { it.id == p.id }) Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(c.scheme.tertiaryContainer, c.scheme.onTertiaryContainer)) {
                Text("Temporary until ${niceDate(p.expiresOn)}. Still need them?", style = Type.strong, modifier = Modifier.padding(16.dp))
                Row(Modifier.padding(start = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Keep", { m.save(p.copy(expiresOn = ""), "Kept") }); Pill("Delete", { m.back(); m.delete(listOf(p.id), "${p.label} deleted") }, solid = false) }
            }
            val number = (p.phones.firstOrNull { it.primary } ?: p.phones.firstOrNull())?.value
            fun dial(n: String) { if (!m.dial(ctx, n)) missing() }
            fun mail(a: String) { if (!ctx.open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", a, null)))) missing() }
            if (number != null || p.emails.isNotEmpty()) Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
                if (number != null) { val w = m.wayFor(p); Quick(glyphOf(w), if (w == Way.PHONE) "Call" else w.title, colourOf(w)) { m.call(ctx, p) }; Quick(Glyph.CHAT, "Message", Color(0xFF1A73E8)) { writing = true } }
                m.whatsApp(p)?.let { link ->
                    fun wa(pkg: String?) = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(pkg)
                    Quick(Glyph.CHAT, "WhatsApp", Color(0xFF128C7E), whatsAppIcon()) { if (!ctx.open(wa("com.whatsapp"), wa("com.whatsapp.w4b"), wa(null))) missing() }
                }
                p.emails.firstOrNull()?.let { e -> Quick(Glyph.MAIL, "Email", Color(0xFFC5221F)) { mail(e.value) } }
            }
            Section("Remember") {
                p.followUps.sortedBy { it.on + it.at }.forEach { f -> val day = runCatching { LocalDate.parse(f.on) }.getOrNull(); val late = day != null && day < LocalDate.now()
                    ListItem({ Text(f.what) }, supportingContent = { Text(niceDate(f.on) + (if (f.at.isEmpty()) "" else ", " + timeText(f.at)), color = if (late) c.scheme.error else c.soft) }, leadingContent = { Icon(Glyph.DATE.icon, null, tint = c.soft) }, trailingContent = { Link("Done", { m.done(p, f) }) }, colors = Clear) }
                p.notes.forEach { Text(it, style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                recalled?.let { t -> Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Icon(Glyph.SPARK.icon, "From Medha", Modifier.padding(top = 2.dp).size(18.dp), tint = c.primary); Text(t, style = Type.body, color = c.ink, modifier = Modifier.padding(start = 10.dp)) } }
                Row(Modifier.fillMaxWidth()) {
                    Link("Note or reminder", { noting = true }, Modifier.padding(start = 4.dp), Glyph.ADD)
                    // offered only where there is something to sum up
                    if (m.medhaReady && recalled == null && (m.medhaFull || p.privacy != Privacy.PRIVATE) && p.notes.sumOf { it.length } + p.followUps.sumOf { it.what.length } > 40) { if (m.thinking) Thinking(m) else Link("Catch me up", { m.recall(p) { recalled = it } }, glyph = Glyph.SPARK) }
                }
            }
            Section("$who's people") {
                p.relations.forEachIndexed { i, r ->
                    val other = m.person(r.targetId)
                    ListItem({ Text(other?.label ?: r.name) }, if (other != null) Modifier.clickable(role = Role.Button) { m.go(Screen.Person(other.id)) } else Modifier,
                        supportingContent = if (r.type.isEmpty()) null else ({ Text(r.type.replaceFirstChar(Char::uppercase)) }), leadingContent = other?.let { o -> { Face(o, 40.dp, m.teluguLetters) } },
                        trailingContent = { IconTap(Glyph.CLOSE, "Remove link to ${other?.label ?: r.name}", { m.unrelate(p, i) }) }, colors = Clear)
                }
                Link("Link someone", { linking = true }, Modifier.padding(start = 4.dp), Glyph.ADD)
            }
            if (number != null) Section("Calling") { Calling(m, p) }
            val facts = p.phones.map { e -> Fact(Glyph.CALL, e.label.ifEmpty { "Phone" } + (if (p.phones.size > 1 && e.value == p.main) ", main" else "") + if (m.usesWhatsApp(e.value)) ", on WhatsApp" else "", e.value) { dial(e.value) } } + p.emails.map { e -> Fact(Glyph.MAIL, e.label.ifEmpty { "Email" }, e.value) { mail(e.value) } } +
                p.addresses.map { a -> listOf(a.poBox, a.extended, a.street, a.city, a.region, a.postcode, a.country).filter { it.isNotEmpty() }.joinToString(", ").let { t -> Fact(Glyph.PLACE, a.label.ifEmpty { if (t == a.extended) "Area" else "Address" }, t) { if (!ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(t))))) missing() } } } +
                p.dates.map { Fact(Glyph.DATE, it.label.ifEmpty { "Date" }.replaceFirstChar(Char::uppercase), niceDate(it.value)) } + p.websites.map { w -> Fact(Glyph.LINK, "Website", w.value) { if (!ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse(if (w.value.startsWith("http://", true) || w.value.startsWith("https://", true)) w.value else "https://" + w.value)))) missing() } } +
                p.ims.map { Fact(Glyph.CHAT, it.label.ifEmpty { "Chat" }, it.value) } + p.nicknames.map { Fact(Glyph.PERSON, "Also known as", it) } + p.departments.map { Fact(Glyph.WORK, "Department", it) } + p.pastCompanies.map { Fact(Glyph.WORK, "Was at", it) } +
                (if (p.expiresOn.isNotEmpty()) listOf(Fact(Glyph.HISTORY, "Temporary until", niceDate(p.expiresOn))) else emptyList())
            if (facts.isNotEmpty()) Section("Details") {
                facts.forEachIndexed { i, f ->
                    ListItem({ Text(f.value) }, Modifier.combinedClickable(role = Role.Button, onLongClickLabel = "Copy", onLongClick = {
                        ctx.getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText(f.label, f.value))
                        if (android.os.Build.VERSION.SDK_INT < 33) m.notice = Notice("Copied") // later versions say so themselves
                    }) { f.open?.invoke() },
                        supportingContent = { Text(f.label.replaceFirstChar(Char::uppercase)) }, leadingContent = { Box(Modifier.size(24.dp)) { if (facts.getOrNull(i - 1)?.glyph != f.glyph) Icon(f.glyph.icon, null, tint = c.soft) } }, colors = Clear)
                }
            }
            if (m.phoneApp && p.phones.isNotEmpty()) {
                LaunchedEffect(p.id) { m.loadCalls() }
                val past = remember(m.calls, p) { m.callsWith(p).take(5) }
                if (past.isNotEmpty()) Section("Recent calls") {
                    past.forEach { k -> ListItem({ Text(whenCalled(k.at), color = if (k.kind == CallKind.MISSED) c.scheme.error else c.ink) }, supportingContent = if (k.seconds > 0) ({ Text(com.adabala.parichayalu.core.clock(k.seconds)) }) else null, leadingContent = { Arrow(k.kind, 24.dp) }, colors = Clear) }
                }
            }
            Section("Groups") {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.groups.filterNot(::isArchive).forEach { g -> InputChip(true, { m.save(p.copy(groups = p.groups - g), "Removed from $g") }, { Text(g) }, trailingIcon = { Icon(Glyph.CLOSE.icon, "Remove", Modifier.size(18.dp)) }) }
                    AssistChip({ grouping = true }, { Text("Add to a group") }, leadingIcon = { Icon(Glyph.ADD.icon, null, Modifier.size(18.dp)) })
                }
            }
            RingtoneRow(m, p)
            Visibility(m, p)
            LaunchedEffect(p.id) { m.looked(p.id) }
            m.stamps[p.id]?.let { s -> listOfNotNull(s.added.takeIf { it > 0 }?.let { "Added " + dayOf(it) }, s.edited.takeIf { it > 0 }?.let { "edited " + dayOf(it) }).joinToString(", ").replaceFirstChar(Char::uppercase).takeIf { it.isNotEmpty() } }?.let { Text(it, style = Type.small, color = c.soft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp)) }
            TextButton({ deleting = true }, Modifier.padding(top = 8.dp).heightIn(min = 48.dp), colors = ButtonDefaults.textButtonColors(contentColor = c.scheme.error)) { Text("Delete ${p.label}") }
        }
    }
    if (noting) NoteDialog(m, p, words) { noting = false }
    if (writing) MessageDialog(m, p) { writing = false }
    if (linking) LinkDialog(m, p) { linking = false }
    if (grouping) p.groups.filterNot(::isArchive).let { had -> GroupSheet(m, had, { grouping = false }) { l -> m.save(p.copy(groups = p.groups.filter(::isArchive) + l), (l - had.toSet()).let { new -> if (new.isEmpty() || (had - l.toSet()).isNotEmpty()) "Groups changed" else addedTo(new) }) } }
    if (blocking) Ask("Block $who?", (if (p.phones.size == 1) "Calls and texts from their number" else "Calls and texts from their ${p.phones.size} numbers") + " won't reach you. They aren't told. They stay in your book, and you can unblock them here.", "Block", { blocking = false; m.block(p.phones.map { it.value }, who) }) { blocking = false }
    if (deleting) Ask("Delete ${p.label}?", "They leave your book" + (if (m.sharing) ", caller ID and WhatsApp" else "") + ". You can bring them back from Trash.", "Delete", { deleting = false; m.back(); m.delete(listOf(p.id), "${p.label} deleted") }) { deleting = false }
}

/** One line of someone's details, and what tapping it does. */
private class Fact(val glyph: Glyph, val label: String, val value: String, val open: (() -> Unit)? = null)

@Composable
private fun Quick(glyph: Glyph, text: String, colour: Color, icon: androidx.compose.ui.graphics.ImageBitmap? = null, onClick: () -> Unit) {
    val s = LocalPalette.current.scheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) Image(icon, text, Modifier.size(58.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick))
        else FilledIconButton(onClick, Modifier.size(58.dp).semantics { contentDescription = text }, colors = IconButtonDefaults.filledIconButtonColors(colour, Color.White)) { Icon(glyph.icon, null) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = s.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics { })
    }
}

@Composable
private fun Visibility(m: AppModel, p: Contact) = Section("What other apps see") {
    val c = LocalPalette.current
    val options = listOf(Privacy.PRIVATE to "Nothing", Privacy.NAME_AND_NUMBER to "Basics", Privacy.FULL to "Everything")
    if (!m.sharing) {
        Text("Nothing at the moment. Sharing is off for your whole book.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Link("Sharing settings", { m.go(Screen.Settings) }, Modifier.padding(start = 4.dp))
    } else Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (v, label) -> SegmentedButton(p.privacy == v, { m.save(p.copy(privacy = v)) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) { Snug(label) } }
        }
        Text(when (p.privacy) {
            Privacy.PRIVATE -> "Calls will show as a number, and WhatsApp won't know the name."
            Privacy.NAME_AND_NUMBER -> "Name and numbers only, so caller ID and WhatsApp work. The rest stays here."
            Privacy.FULL -> "Name, numbers, emails, addresses and work. Notes and links stay here."
        }, style = Type.small, color = c.soft, modifier = Modifier.padding(top = 10.dp))
    }
}

private val Kinds = listOf("spouse", "parent", "child", "sibling", "relative", "friend", "neighbour", "colleague", "manager", "assistant", "introduced by")

@Composable
private fun LinkDialog(m: AppModel, p: Contact, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var other by remember { mutableStateOf<Contact?>(null) }
    AlertDialog(onDismissRequest = close, title = { Text(other?.let { "${it.label} is ${p.name.given.ifEmpty { p.label }}'s" } ?: "Link who?") }, confirmButton = {}, dismissButton = { TextButton(close) { Text("Cancel") } }, text = {
        if (other == null) Column(Modifier.verticalScroll(rememberScrollState())) {
            Field("Find a name", query, { query = it })
            m.find(query).filter { it.id != p.id }.take(5).forEach { o -> ListItem({ Text(o.label) }, Modifier.clickable(role = Role.Button) { other = o }, leadingContent = { Face(o, 40.dp, m.teluguLetters) }, colors = Clear) }
        } else FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kinds.forEach { k -> SuggestionChip({ m.relate(p.id, other!!.id, k); close() }, { Text(k.replaceFirstChar(Char::uppercase)) }) }
        }
    })
}
