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
fun PeopleScreen(m: AppModel, focus: Boolean, start: String? = null) {
    val family = m.family
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var group by remember(start) { mutableStateOf(when (start) { EVERYONE -> null; null -> family.takeIf { !focus && m.people.any { p -> it in p.groups } }; else -> start }) }
    var renaming by remember { mutableStateOf(false) }
    var dropping by remember { mutableStateOf(false) }
    var ringing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(emptySet<String>()) }
    var grouping by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val box = remember { FocusRequester() }
    LaunchedEffect(focus) { if (focus) box.requestFocus() }
    val found = remember(m.people, query, group) { m.find(query).filter { p -> group == null || query.isNotBlank() || group in p.groups } /* a search looks at everyone */ }
    // where we are inside a group that divides itself: Helpers, then Plumber, then KPHB
    var path by remember(group) { mutableStateOf(emptyList<String>()) }
    var dividing by remember { mutableStateOf(false) }
    val by = group?.takeIf { query.isBlank() }?.let(m::splitOf).orEmpty()
    val (inside, parts) = remember(found, by, path) {
        var l = found; path.forEachIndexed { i, t -> by.getOrNull(i)?.let { b -> l = Splits.parts(l, b).firstOrNull { it.title == t }?.people.orEmpty() } }
        l to (by.getOrNull(path.size)?.let { Splits.parts(l, it) }.orEmpty().takeIf { it.size > 1 }.orEmpty())
    }
    BackHandler(path.isNotEmpty() && picked.isEmpty()) { path = path.dropLast(1) }
    val chosen = m.people.filter { it.id in picked }
    BackHandler(picked.isNotEmpty()) { picked = emptySet() }
    fun toggle(id: String) { picked = if (id in picked) picked - id else picked + id }

    Tabs(m, Screen.People(), top = {
        if (chosen.isNotEmpty()) TopBar("${chosen.size} selected", { picked = emptySet() }, close = true) {
            IconTap(Glyph.STAR_ON, "Show on Home", { m.saveAll(chosen.map { it.copy(starred = true) }, "Added to Home"); picked = emptySet() })
            IconTap(Glyph.LIST, "Add to a group", { grouping = true })
            IconTap(Glyph.SHARE, "Share", { m.send(chosen, ctx) })
            IconTap(Glyph.DELETE, "Delete", { deleting = true })
        } else Column(Modifier.statusBarsPadding()) {
            TextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(box), placeholder = { Text("Name, తెలుగు, place, note or number", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, shape = CircleShape,
                leadingIcon = { IconTap(Glyph.MENU, "Menu", LocalMenu.current) }, trailingIcon = { if (query.isNotEmpty()) IconTap(Glyph.CLOSE, "Clear search", { query = "" }) else Icon(Glyph.SEARCH.icon, null) },
                colors = TextFieldDefaults.colors(focusedContainerColor = c.panel, unfocusedContainerColor = c.panel, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(family to family, null to "Everyone") + m.groups.filter { it != family }.map { it to it }).forEach { (k, name) -> FilterChip(group == k, { group = if (group == k) null else k }, { Text(name) }, leadingIcon = if (group == k) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null) }
            }
            if (path.isNotEmpty() || parts.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val look = FilterChipDefaults.filterChipColors(containerColor = c.panel, selectedContainerColor = c.primary, selectedLabelColor = c.scheme.onPrimary, selectedTrailingIconColor = c.scheme.onPrimary)
                path.forEachIndexed { i, t -> FilterChip(true, { path = path.take(i) }, { Text(t.ifEmpty { by.getOrNull(i)?.empty.orEmpty() }) }, trailingIcon = { Icon(Glyph.CLOSE.icon, "Back to all", Modifier.size(18.dp)) }, border = null, colors = look) }
                parts.forEach { p -> FilterChip(false, { path = path + p.title }, { Text("${p.title.ifEmpty { by[path.size].empty }} ${p.people.size}") }, border = null, colors = look) }
            }
        }
    }) { pad ->
        val state = rememberLazyListState()
        val letters = query.isBlank() && parts.isEmpty() && inside.size > 25
        // position of each letter's first person; the count line is item 0
        val starts = remember(inside, letters) { if (!letters) emptyMap() else LinkedHashMap<Char, Int>().apply { inside.forEachIndexed { i, p -> putIfAbsent(Telugu.section(p.label), i + 1) } } }
        val scope = rememberCoroutineScope()
        Box(Modifier.padding(pad).fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().padding(end = if (letters) 20.dp else 0.dp), state, contentPadding = PaddingValues(bottom = 88.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (query.isBlank()) (if (inside.size == 1) "1 person" else "${inside.size} people") else "${found.size} found", style = Type.label, color = c.soft, modifier = Modifier.weight(1f))
                    val g = group
                    if (g != null && query.isBlank()) {
                        Link("Choose people", { m.go(Screen.Members(g)) })
                        Box {
                            var open by remember { mutableStateOf(false) }
                            IconTap(Glyph.MORE, "Group options", { open = true })
                            DropdownMenu(open, { open = false }) { DropdownMenuItem({ Text("Rename group") }, { open = false; renaming = true }); DropdownMenuItem({ Text("Divide by") }, { open = false; dividing = true }); DropdownMenuItem({ Text("Group ringtone") }, { open = false; ringing = true }); DropdownMenuItem({ Text("Remove group") }, { open = false; dropping = true }) }
                        }
                    }
                }
            }
            // someone can be in two parts, such as two companies, but a face can only grow from one place
            val firsts = HashSet<String>()
            (if (parts.isEmpty()) listOf(Part("\u0000", inside)) else parts).forEach { part ->
            if (parts.isNotEmpty()) stickyHeader(key = "part " + part.title) { Row(Modifier.fillMaxWidth().background(c.ground).clickable(role = Role.Button) { path = path + part.title }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(part.title.ifEmpty { by[path.size].empty }, style = Type.strong, color = if (part.title.isEmpty()) c.soft else c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Text("${part.people.size}", style = Type.label, color = c.soft) } }
            val lead = part.people.filter { firsts.add(it.id) }.map { it.id }.toSet()
            items(part.people, key = { part.title + "\n" + it.id }) { p ->
                val on = p.id in picked
                val first = p.phones.firstOrNull()?.value?.takeIf { picked.isEmpty() }
                Swipe(first?.let { n -> { com.adabala.parichayalu.calls.Line.call(ctx, n); Unit } }, first?.let { n -> { ctx.write(n); Unit } }) {
                ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    Modifier.combinedClickable(role = Role.Button, onLongClickLabel = "Select", onLongClick = { toggle(p.id) }) { if (picked.isEmpty()) m.go(Screen.Person(p.id)) else toggle(p.id) }.semantics { if (picked.isNotEmpty()) selected = on },
                    supportingContent = about(p)?.let { t -> { Text(t, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    leadingContent = { if (on) Box(Modifier.size(44.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) { Icon(Glyph.CHECK.icon, null, tint = c.scheme.onPrimary) } else Face(p, 44.dp, m.teluguLetters, if (p.id in lead) Modifier.zoom(p.id) else Modifier) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (p.privacy == Privacy.PRIVATE) Icon(Glyph.LOCK.icon, "Private", Modifier.size(16.dp), tint = c.soft)
                            if (p.starred) Icon(Glyph.STAR_ON.icon, "On Home", Modifier.padding(start = 8.dp).size(18.dp), tint = c.primary)
                        }
                    }, colors = ListItemDefaults.colors(containerColor = if (on) c.scheme.secondaryContainer else Color.Transparent))
                }
            }
            }
            if (found.isEmpty() && query.isBlank() && group != null) item { Text("Nobody is in this group yet. Tap Choose people to add them.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            else if (found.isEmpty()) item { Text("Nobody matches. Try a place, a job or something from your notes.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            if (found.isEmpty() && query.trim().length > 2) item { val new = remember(query) { m.read(query) }; if (new.hasContent) ListItem({ Text("Add ${new.label.ifEmpty { "this number" }}") }, Modifier.clickable(role = Role.Button) { m.go(Screen.Edit(new, isNew = true)) }, supportingContent = summary(new).takeIf { it.isNotEmpty() }?.let { t -> { Text(t) } },
                leadingContent = { Box(Modifier.size(44.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) { Icon(Glyph.ADD.icon, null, tint = c.scheme.onPrimary) } }, colors = Clear) }
        }
        if (letters) LetterRail(starts.keys.toList(), Modifier.align(Alignment.TopEnd).padding(bottom = 88.dp)) { l -> scope.launch { state.scrollToItem(starts.getValue(l)) } }
        }
    }
    if (grouping) GroupDialog(m, { grouping = false }) { g -> m.saveAll(chosen.map { it.copy(groups = it.groups + g) }, "Added to $g"); picked = emptySet() }
    group?.let { g ->
        if (renaming) NameDialog("Rename $g", "Rename", g, { renaming = false }) { name -> group = name; m.renameGroup(g, name) }
        if (dividing) DivideDialog(m, g) { dividing = false; path = emptyList() }
        if (ringing) ToneSheet(m, Whose.Group(g), g) { ringing = false }
        if (dropping) Ask("Remove $g?", "Only the group goes. Everyone in it stays in your book.", "Remove", { dropping = false; group = null; m.dropGroup(g) }) { dropping = false }
    }
    if (deleting) Ask("Delete ${if (chosen.size == 1) chosen[0].label else "${chosen.size} people"}?", "You can bring them back from History.", "Delete", { deleting = false; m.delete(chosen.map { it.id }, "${chosen.size} deleted"); picked = emptySet() }) { deleting = false }
}

/** Slide a finger along the letters to jump through a long list. */
@Composable
private fun LetterRail(letters: List<Char>, modifier: Modifier, onLetter: (Char) -> Unit) {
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
private fun NoteDialog(m: AppModel, p: Contact, close: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var remind by remember { mutableStateOf(true) }
    val today = remember { LocalDate.now() }
    val on = remember(text) { When.find(text, today) }
    val bell = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    AlertDialog(close, title = { Text("About ${p.name.given.ifEmpty { p.label }}") }, dismissButton = { TextButton(close) { Text("Cancel") } }, confirmButton = { TextButton({
        val day = on.takeIf { remind }; m.note(p, text.trim(), day); close()
        if (day != null && android.os.Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) bell.launch(Manifest.permission.POST_NOTIFICATIONS)
    }, enabled = text.isNotBlank()) { Text("Save") } }, text = { Column {
        val box = remember { FocusRequester() }; LaunchedEffect(Unit) { runCatching { box.requestFocus() } }
        Field("What to remember", text, { text = it }, Modifier.focusRequester(box), caps = KeyboardCapitalization.Sentences, lines = 3)
        if (on != null) FilterChip(remind, { remind = !remind }, { Text("Remind me ${dayText(on)}") }, Modifier.padding(top = 8.dp), leadingIcon = { Icon((if (remind) Glyph.CHECK else Glyph.DATE).icon, null, Modifier.size(18.dp)) })
        else Text("Add a day for a reminder, like \"call back Tuesday\".", style = Type.small, color = LocalPalette.current.soft, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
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
        Column(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) {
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

@Composable
fun GroupDialog(m: AppModel, close: () -> Unit, onPick: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = close, title = { Text("Add to a group") }, dismissButton = { TextButton(close) { Text("Cancel") } }, confirmButton = { TextButton({ onPick(name.trim()); close() }, enabled = name.isNotBlank()) { Text("Add") } }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Field("New group", name, { name = it }, caps = KeyboardCapitalization.Words)
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { (m.groups + Ideas.filter { i -> m.groups.none { it.equals(i, true) } }).forEach { g -> SuggestionChip({ onPick(g); close() }, { Text(g) }) } }
        }
    })
}

fun Context.write(number: String) = open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

private fun Context.open(vararg options: Intent): Boolean {
    for (i in options) try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: ActivityNotFoundException) { }
    return false
}

fun niceDate(iso: String): String = runCatching {
    if (iso.startsWith("--")) LocalDate.parse("2000-" + iso.drop(2)).format(DateTimeFormatter.ofPattern("d MMMM"))
    else LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
}.getOrDefault(iso)

@Composable
fun PersonScreen(m: AppModel, p: Contact, note: Boolean = false) {
    var noting by remember { mutableStateOf(note) }
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var linking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var grouping by remember { mutableStateOf(false) }
    fun missing() { m.notice = Notice("No app on this phone can do that") }
    val who = p.name.given.ifEmpty { p.label }
    Scaffold(topBar = {
        TopBar("", m::back) {
            IconTap(if (p.starred) Glyph.STAR_ON else Glyph.STAR, if (p.starred) "Take off Home" else "Show on Home", { m.save(p.copy(starred = !p.starred)) }, tint = if (p.starred) c.primary else c.soft)
            IconTap(Glyph.SHARE, "Share contact card", { m.send(listOf(p), ctx) }); IconTap(Glyph.EDIT, "Edit", { m.go(Screen.Edit(p, false)) })
            Box {
                var open by remember { mutableStateOf(false) }
                val tint = c.of(p.id)
                IconTap(Glyph.MORE, "More", { open = true })
                DropdownMenu(open, { open = false }) {
                    DropdownMenuItem({ Text("Show QR code") }, { open = false; m.go(Screen.Qr(p.id)) })
                    DropdownMenuItem({ Text("Add to home screen") }, { open = false; if (!com.adabala.parichayalu.data.HomeScreen.pin(ctx, p, tint.fill.toArgb(), tint.on.toArgb(), m.teluguLetters)) m.notice = Notice("This phone's home screen doesn't take shortcuts") })
                    DropdownMenuItem({ Text(if (m.me == p.id) "This isn't me" else "This is me") }, { open = false; m.thisIsMe(if (m.me == p.id) null else p.id) })
                }
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Face(p, 116.dp, m.teluguLetters, Modifier.zoom(p.id))
            Text(p.label, style = Type.title, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
            val line = m.upcoming.firstOrNull { it.contact.id == p.id }?.let(::describe) ?: listOf(p.jobTitle, p.company).filter { it.isNotEmpty() }.joinToString(", ")
            if (line.isNotEmpty()) Text(line, style = Type.body, color = c.soft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            if (m.lapsed.any { it.id == p.id }) Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(c.scheme.tertiaryContainer, c.scheme.onTertiaryContainer)) {
                Text("Temporary until ${niceDate(p.expiresOn)}. Still need them?", style = Type.strong, modifier = Modifier.padding(16.dp))
                Row(Modifier.padding(start = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Keep", { m.save(p.copy(expiresOn = ""), "Kept") }); Pill("Delete", { m.back(); m.delete(listOf(p.id), "${p.label} deleted") }, solid = false) }
            }
            val number = (p.phones.firstOrNull { it.primary } ?: p.phones.firstOrNull())?.value
            fun dial(n: String) { if (!com.adabala.parichayalu.calls.Line.call(ctx, n)) missing() }
            fun text(n: String) { if (!ctx.open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", n, null)))) missing() }
            fun mail(a: String) { if (!ctx.open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", a, null)))) missing() }
            if (number != null || p.emails.isNotEmpty()) Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
                if (number != null) { Quick(Glyph.CALL, "Call") { dial(number) }; Quick(Glyph.CHAT, "Message") { text(number) } }
                m.whatsApp(p)?.let { link ->
                    fun wa(pkg: String?) = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(pkg)
                    Quick(Glyph.SEND, "WhatsApp") { if (!ctx.open(wa("com.whatsapp"), wa("com.whatsapp.w4b"), wa(null))) missing() }
                }
                p.emails.firstOrNull()?.let { e -> Quick(Glyph.MAIL, "Email") { mail(e.value) } }
            }
            Section("Remember") {
                p.followUps.sortedBy { it.on }.forEach { f -> val day = runCatching { LocalDate.parse(f.on) }.getOrNull(); val late = day != null && day < LocalDate.now()
                    ListItem({ Text(f.what) }, supportingContent = { Text(niceDate(f.on), color = if (late) c.scheme.error else c.soft) }, leadingContent = { Icon(Glyph.DATE.icon, null, tint = c.soft) }, trailingContent = { Link("Done", { m.done(p, f) }) }, colors = Clear) }
                p.notes.forEach { Text(it, style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
                Link("Note or reminder", { noting = true }, Modifier.padding(start = 4.dp), Glyph.ADD)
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
            val facts = p.phones.map { e -> Fact(Glyph.CALL, e.label.ifEmpty { "Phone" }, e.value) { dial(e.value) } } + p.emails.map { e -> Fact(Glyph.MAIL, e.label.ifEmpty { "Email" }, e.value) { mail(e.value) } } +
                p.addresses.map { a -> listOf(a.poBox, a.extended, a.street, a.city, a.region, a.postcode, a.country).filter { it.isNotEmpty() }.joinToString(", ").let { t -> Fact(Glyph.PLACE, a.label.ifEmpty { if (t == a.extended) "Area" else "Address" }, t) { if (!ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(t))))) missing() } } } +
                p.dates.map { Fact(Glyph.DATE, it.label.ifEmpty { "Date" }, niceDate(it.value)) } + p.websites.map { w -> Fact(Glyph.LINK, "Website", w.value) { if (!ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse(if (w.value.startsWith("http://", true) || w.value.startsWith("https://", true)) w.value else "https://" + w.value)))) missing() } } +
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
                    past.forEach { k -> ListItem({ Text(kindText(k), color = if (k.kind == CallKind.MISSED) c.scheme.error else c.ink) }, supportingContent = { Text(whenCalled(k.at)) }, leadingContent = { Icon(Glyph.HISTORY.icon, null, tint = c.soft) }, colors = Clear) }
                }
            }
            Section("Groups") {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.groups.forEach { g -> InputChip(true, { m.save(p.copy(groups = p.groups - g), "Removed from $g") }, { Text(g) }, trailingIcon = { Icon(Glyph.CLOSE.icon, "Remove", Modifier.size(18.dp)) }) }
                    AssistChip({ grouping = true }, { Text("Add to a group") }, leadingIcon = { Icon(Glyph.ADD.icon, null, Modifier.size(18.dp)) })
                }
            }
            RingtoneRow(m, p)
            Visibility(m, p)
            TextButton({ deleting = true }, Modifier.padding(top = 16.dp).heightIn(min = 48.dp), colors = ButtonDefaults.textButtonColors(contentColor = c.scheme.error)) { Text("Delete ${p.label}") }
        }
    }
    if (noting) NoteDialog(m, p) { noting = false }
    if (linking) LinkDialog(m, p) { linking = false }
    if (grouping) GroupDialog(m, { grouping = false }) { g -> m.save(p.copy(groups = p.groups + g), "Added to $g") }
    if (deleting) Ask("Delete ${p.label}?", "They leave your book" + (if (m.sharing) ", caller ID and WhatsApp" else "") + ". You can bring them back from History.", "Delete", { deleting = false; m.back(); m.delete(listOf(p.id), "${p.label} deleted") }) { deleting = false }
}

/** One line of someone's details, and what tapping it does. */
private class Fact(val glyph: Glyph, val label: String, val value: String, val open: (() -> Unit)? = null)

@Composable
private fun Quick(glyph: Glyph, text: String, onClick: () -> Unit) {
    val s = LocalPalette.current.scheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(onClick, Modifier.size(56.dp).semantics { contentDescription = text }) { Icon(glyph.icon, null) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = s.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics { })
    }
}

@Composable
private fun Visibility(m: AppModel, p: Contact) = Section("What other apps see") {
    val c = LocalPalette.current
    val options = listOf(Privacy.PRIVATE to "Nothing", Privacy.NAME_AND_NUMBER to "Name, number", Privacy.FULL to "All details")
    if (!m.sharing) {
        Text("Nothing at the moment. Sharing is off for your whole book.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Link("Sharing settings", { m.go(Screen.Settings) }, Modifier.padding(start = 4.dp))
    } else Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (v, label) -> SegmentedButton(p.privacy == v, { m.save(p.copy(privacy = v)) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) { Text(label, maxLines = 1) } }
        }
        Text(when (p.privacy) {
            Privacy.PRIVATE -> "Calls will show as a number, and WhatsApp won't know the name."
            Privacy.NAME_AND_NUMBER -> "Caller ID and WhatsApp work. Everything else stays here."
            Privacy.FULL -> "Numbers, emails, addresses and work. Notes and links stay here."
        }, style = Type.small, color = c.soft, modifier = Modifier.padding(top = 10.dp))
    }
}

private val Kinds = listOf("spouse", "parent", "child", "sibling", "relative", "friend", "neighbour", "colleague", "manager", "assistant", "introduced by")

@Composable
private fun LinkDialog(m: AppModel, p: Contact, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var other by remember { mutableStateOf<Contact?>(null) }
    AlertDialog(onDismissRequest = close, title = { Text(other?.let { "${it.label} is ${p.name.given.ifEmpty { p.label }}'s" } ?: "Link who?") }, confirmButton = {}, dismissButton = { TextButton(close) { Text("Cancel") } }, text = {
        if (other == null) Column {
            Field("Find a name", query, { query = it })
            m.find(query).filter { it.id != p.id }.take(5).forEach { o -> ListItem({ Text(o.label) }, Modifier.clickable(role = Role.Button) { other = o }, leadingContent = { Face(o, 40.dp, m.teluguLetters) }, colors = Clear) }
        } else FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Kinds.forEach { k -> SuggestionChip({ m.relate(p.id, other!!.id, k); close() }, { Text(k.replaceFirstChar(Char::uppercase)) }) }
        }
    })
}
