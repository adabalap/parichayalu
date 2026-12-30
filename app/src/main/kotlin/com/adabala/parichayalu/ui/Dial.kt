@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.adabala.parichayalu.ui

import android.provider.CallLog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Notice
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.calls.Line
import com.adabala.parichayalu.core.*
import java.time.*
import java.time.format.DateTimeFormatter

fun Modifier.clickableRow(onClick: () -> Unit) = clickable(role = Role.Button, onClick = onClick)

/** The twelve keys, for dialling and for tones during a call. */
@Composable
fun Keys(modifier: Modifier = Modifier, onLong: ((Char) -> Unit)? = null, onKey: (Char) -> Unit) {
    val c = LocalPalette.current
    val feel = LocalHapticFeedback.current
    val letters = listOf("", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ", "", "+", "")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        "123456789*0#".chunked(3).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEachIndexed { i, k ->
                    Column(Modifier.size(width = 92.dp, height = 64.dp).clip(CircleShape).combinedClickable(role = Role.Button, onLongClick = onLong?.let { f -> { f(k) } }) { feel.performHapticFeedback(HapticFeedbackType.TextHandleMove); onKey(k) }
                        .semantics { contentDescription = when (k) { '*' -> "Star"; '#' -> "Hash"; else -> "$k" } }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("$k", style = Type.title, color = c.ink, modifier = Modifier.clearAndSetSemantics { })
                        letters[r * 3 + i].let { if (it.isNotEmpty()) Text(it, style = MaterialTheme.typography.labelSmall, color = c.soft, modifier = Modifier.clearAndSetSemantics { }) }
                    }
                }
            }
        }
    }
}

/** With [names] off it is a bare keypad: it works while the book is locked, and shows nobody. */
@Composable
fun KeypadScreen(m: AppModel, start: String, asked: Long = 0, names: Boolean = true, onBack: () -> Unit = m::back) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var typed by remember(start, asked) { mutableStateOf(Keypad.diallable(start)) }
    val pad = remember(m.people, names) { if (names) Keypad(m.people) else null }
    val found = remember(pad, typed) { pad?.find(typed).orEmpty() }
    var sim by remember { mutableStateOf<Int?>(null) }; LaunchedEffect(Unit) { m.readSims() } // for this call only
    fun call(n: String) { if (n.isNotEmpty()) { if (m.dial(ctx, n, sim)) { typed = ""; sim = null } else m.notice = Notice("This device can't make calls") } }
    Scaffold(topBar = { TopBar("", onBack, close = true) { if (names && typed.length > 2 && found.none { phonesSame(it.number, typed) }) Link("Save number", { m.go(Screen.Edit(Contact(phones = listOf(Entry(typed, "mobile"))), isNew = true)) }) } }) { area ->
        Column(Modifier.padding(area).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(found, key = { it.contact.id + it.number }) { h ->
                    ListItem({ Text(h.contact.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickableRow { call(h.number) }, supportingContent = { Text(h.number) }, leadingContent = { Face(h.contact, 40.dp, m.teluguLetters) }, trailingContent = { Icon(Glyph.CALL.icon, "Call", tint = c.primary) }, colors = Clear)
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(48.dp))
                Text(typed, style = if (typed.length > 14) Type.head else Type.title, color = c.ink, maxLines = 1, overflow = TextOverflow.StartEllipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                if (typed.isNotEmpty()) Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(role = Role.Button, onLongClickLabel = "Clear", onLongClick = { typed = "" }) { typed = typed.dropLast(1) }.semantics { contentDescription = "Delete digit" }, contentAlignment = Alignment.Center) { Icon(Glyph.BACKSPACE.icon, null, tint = c.soft) }
                else Spacer(Modifier.width(48.dp))
            }
            if (m.sims.isNotEmpty()) Box {
                var open by remember { mutableStateOf(false) }; val now = sim ?: if (names) m.who(typed)?.sim else null
                AssistChip({ open = true }, { Text(simName(m, now)) }, trailingIcon = { Icon(Glyph.DOWN.icon, null, Modifier.size(18.dp)) }, modifier = Modifier.semantics { contentDescription = "Call from ${simName(m, now)}" })
                DropdownMenu(open, { open = false }) { m.sims.forEach { s -> DropdownMenuItem({ Text(simName(m, s.slot)) }, { sim = s.slot; open = false }) } }
            }
            Keys(Modifier.widthIn(max = 340.dp), onLong = { k ->
                val fast = if (typed.isEmpty()) m.speed[k] else null
                when { k == '0' && typed.isEmpty() -> typed = "+"; fast != null -> call(fast); k in '2'..'9' && typed.isEmpty() && names -> m.go(Screen.Speed(k)); else -> typed += k }
            }) { k -> typed += k }
            FilledIconButton({ if (typed.isEmpty()) typed = m.lastDialled().orEmpty() else call(typed) }, Modifier.padding(vertical = 16.dp).size(72.dp).semantics { contentDescription = "Call" }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF1E8E3E), contentColor = Color.White)) { Icon(Glyph.CALL.icon, null, Modifier.size(30.dp)) }
        }
    }
}

/** "SIM 1, Airtel". Without a choice, Android's own setting decides. */
fun simName(m: AppModel, slot: Int?): String = m.sims.firstOrNull { it.slot == slot }?.let { "SIM ${it.slot}" + if (it.name.isBlank()) "" else ", ${it.name}" } ?: "Phone's usual SIM"

private val phones get() = Phones() // home can change
private fun phonesSame(a: String, b: String) = phones.same(a, b)

/** Recent calls, with names from the book. */
@Composable
fun CallsScreen(m: AppModel) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var missed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var removing by remember { mutableStateOf<CallBundle?>(null) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        m.loadCalls()
        val watch = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) { override fun onChange(self: Boolean) { m.loadCalls() } }
        runCatching { ctx.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, watch) }
        onPauseOrDispose { ctx.contentResolver.unregisterContentObserver(watch) }
    }
    Tabs(m, Screen.Calls, top = {
        Column(Modifier.statusBarsPadding()) {
            TextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), placeholder = { Text("Search calls") }, singleLine = true, shape = CircleShape, leadingIcon = { Icon(Glyph.SEARCH.icon, null) },
                trailingIcon = if (query.isNotEmpty()) ({ IconTap(Glyph.CLOSE, "Clear search", { query = "" }) }) else null, colors = TextFieldDefaults.colors(focusedContainerColor = c.panel, unfocusedContainerColor = c.panel, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent))
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(false to "All", true to "Missed").forEach { (k, name) -> FilterChip(missed == k, { missed = k }, { Text(name) }, leadingIcon = if (missed == k) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null) } }
        }
    }) { pad ->
        val list = remember(m.calls, missed, query, m.people) { val q = query.trim(); val named = if (q.isEmpty()) emptySet() else (m.find(q) + m.findArchived(q)).map { it.id }.toSet()
            m.calls.orEmpty().filter { e -> (!missed || e.kind == CallKind.MISSED) && (q.isEmpty() || m.who(e.number)?.id?.let { it in named } == true || (q.any { it.isDigit() } && Keypad.diallable(q) in e.number)) }.let { l -> bundle(l, phones) { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } } }
        val state = androidx.compose.foundation.lazy.rememberLazyListState(); KeysAway(state)
        LazyColumn(Modifier.room(pad).fillMaxSize(), state, contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
            items(list, key = { it.latest.id }) { b ->
                val who = m.who(b.number)
                val said = if (who == null) m.callerOf(b.number) else null; val spam = said?.spam == true
                val name = who?.label ?: m.nameOf(b.number)
                val bad = b.latest.kind == CallKind.MISSED
                val number = b.number.ifEmpty { null }
                Swipe(name, number?.let { n -> { m.dial(ctx, n); Unit } }, number?.let { n -> { ctx.write(n); Unit } }) {
                ListItem({ Text(name + if (b.entries.size > 1) " (${b.entries.size})" else "", maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (bad || spam) c.scheme.error else c.ink) },
                    Modifier.combinedClickable(role = Role.Button, onLongClickLabel = "Remove", onLongClick = { removing = b }) { if (who != null) m.go(Screen.Person(who.id)) else if (spam || b.number.isEmpty()) removing = b else m.go(Screen.Edit(m.stranger(b.number), isNew = true)) },
                    supportingContent = { Row(verticalAlignment = Alignment.CenterVertically) { Arrow(b.latest.kind); Text(listOfNotNull(whenCalled(b.latest.at), if (who?.archived == true) "archived" else null, b.latest.seconds.takeIf { it > 0 }?.let(::clock), if (said != null && !spam && said.name.isNotEmpty()) "tap to save" else null).joinToString(", "), Modifier.padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    leadingContent = { if (who != null) Face(who, 44.dp, m.teluguLetters) else Surface(Modifier.size(44.dp), CircleShape, if (spam) Color(0xFFD93025) else c.panel) { Box(contentAlignment = Alignment.Center) { Icon((if (spam) Glyph.BLOCK else Glyph.PERSON).icon, null, tint = if (spam) Color.White else c.soft) } } },
                    trailingContent = { if (b.number.isNotEmpty()) IconTap(Glyph.CALL, "Call $name", { if (!m.dial(ctx, b.number)) m.notice = Notice("This device can't make calls") }, tint = c.primary) }, colors = Clear)
                }
            }
            if (m.calls != null && list.isEmpty()) item { Text(if (query.isNotBlank()) "No calls match." else if (missed) "No missed calls." else "No calls yet.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
        }
    }
    removing?.let { b ->
        ModalBottomSheet({ removing = null }, containerColor = c.ground) {
            Column(Modifier.padding(bottom = 24.dp)) {
                Text(m.nameOf(b.number), style = Type.head, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                if (b.number.isNotEmpty() && m.who(b.number) == null) ListItem({ Text("Save to your people") }, Modifier.clickableRow { removing = null; m.go(Screen.Edit(m.stranger(b.number), isNew = true)) }, leadingContent = { Icon(Glyph.ADD.icon, null, tint = c.soft) }, colors = Clear)
                ListItem({ Text(if (b.entries.size == 1) "Remove this call" else "Remove these ${b.entries.size} calls") }, Modifier.clickableRow { removing = null; m.removeCalls(b.entries.map { it.id }) }, supportingContent = { Text("They leave the phone's call list for good.") }, leadingContent = { Icon(Glyph.DELETE.icon, null, tint = c.soft) }, colors = Clear)
                if (b.number.isNotEmpty()) ListItem({ Text("Block this number") }, Modifier.clickableRow { removing = null; m.block(b.number) }, supportingContent = { Text("Undo it under Blocked numbers, in Settings.") }, leadingContent = { Icon(Glyph.BLOCK.icon, null, tint = c.scheme.error) }, colors = Clear)
            }
        }
    }
}

/** Which way a call went, by shape and colour. The word is there for anyone who listens to the screen. */
@Composable
fun Arrow(k: CallKind, size: androidx.compose.ui.unit.Dp = 18.dp) {
    val c = LocalPalette.current
    val (g, colour, name) = when (k) { CallKind.INCOMING -> Triple(Glyph.IN, Color(0xFF1E8E3E), "Incoming"); CallKind.OUTGOING -> Triple(Glyph.OUT, Color(0xFF1A73E8), "Outgoing"); CallKind.MISSED -> Triple(Glyph.MISSED, Color(0xFFD93025), "Missed"); CallKind.DECLINED -> Triple(Glyph.BLOCK, Color(0xFFE37400), "Declined") }
    Icon(g.icon, name, Modifier.size(size), tint = if (c.dark) androidx.compose.ui.graphics.lerp(colour, Color.White, 0.45f) else colour)
}

fun kindText(e: CallEntry) = when (e.kind) { CallKind.MISSED -> "Missed"; CallKind.DECLINED -> "Declined"; CallKind.OUTGOING -> "Outgoing"; CallKind.INCOMING -> "Incoming" } + if (e.seconds > 0) ", ${clock(e.seconds)}" else ""

fun whenCalled(at: Long): String {
    val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()); val today = LocalDate.now()
    val time = t.format(DateTimeFormatter.ofPattern("h:mm a"))
    return when (t.toLocalDate()) { today -> time; today.minusDays(1) -> "yesterday $time"; else -> t.format(DateTimeFormatter.ofPattern(if (t.year == today.year) "d MMM" else "d MMM yyyy")) + " " + time }
}

/** Hold a key on the keypad to call someone. */
@Composable
fun SpeedScreen(m: AppModel, start: Char?) {
    val c = LocalPalette.current
    var key by remember { mutableStateOf(start) }
    Scaffold(topBar = { TopBar("Speed dial", m::back) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item { Text("Hold a key on the empty keypad to call at once.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            items(('2'..'9').toList()) { k ->
                val number = m.speed[k]; val who = number?.let(m::who)
                ListItem({ Text(who?.label ?: number ?: "Nobody yet") }, Modifier.clickableRow { key = k }, supportingContent = if (who != null) ({ Text(number) }) else null,
                    leadingContent = { Surface(Modifier.size(44.dp), CircleShape, c.panel) { Box(contentAlignment = Alignment.Center) { Text("$k", style = Type.strong, color = c.primary) } } },
                    trailingContent = { if (number != null) IconTap(Glyph.CLOSE, "Clear key $k", { m.setSpeed(k, null) }, tint = c.soft) }, colors = Clear)
            }
        }
    }
    key?.let { k ->
        var query by remember { mutableStateOf("") }
        val found = remember(query, m.people) { m.find(query).flatMap { p -> p.phones.map { p to it.value } } }
        ModalBottomSheet({ key = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.ground) {
            Column(Modifier.fillMaxHeight(0.8f).padding(horizontal = 16.dp)) {
                Text("Who is on key $k?", style = Type.head, color = c.ink); Field("Find a name", query, { query = it }, Modifier.padding(vertical = 8.dp))
                LazyColumn { items(found.size) { i -> val (p, n) = found[i]; ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickableRow { m.setSpeed(k, n); key = null }, supportingContent = { Text(n) }, leadingContent = { Face(p, 40.dp, m.teluguLetters) }, colors = Clear) } }
            }
        }
    }
}
