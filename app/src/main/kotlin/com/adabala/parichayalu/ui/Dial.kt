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
    fun call(n: String) { if (n.isNotEmpty()) { if (Line.call(ctx, n)) typed = "" else m.notice = Notice("This device can't make calls") } }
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
            Keys(Modifier.widthIn(max = 340.dp), onLong = { k -> if (k == '0' && typed.isEmpty()) typed = "+" else typed += k }) { k -> typed += k }
            FilledIconButton({ if (typed.isEmpty()) typed = m.lastDialled().orEmpty() else call(typed) }, Modifier.padding(vertical = 16.dp).size(72.dp).semantics { contentDescription = "Call" }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF1E8E3E), contentColor = Color.White)) { Icon(Glyph.CALL.icon, null, Modifier.size(30.dp)) }
        }
    }
}

private val phones = Phones()
private fun phonesSame(a: String, b: String) = phones.same(a, b)

/** Recent calls, with names from the book. */
@Composable
fun CallsScreen(m: AppModel) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var missed by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<CallBundle?>(null) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        m.loadCalls()
        val watch = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) { override fun onChange(self: Boolean) { m.loadCalls() } }
        runCatching { ctx.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, watch) }
        onPauseOrDispose { ctx.contentResolver.unregisterContentObserver(watch) }
    }
    Tabs(m, Screen.Calls, top = {
        Column(Modifier.statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { IconTap(Glyph.MENU, "Menu", LocalMenu.current); Text("Calls", style = Type.head, color = c.ink, modifier = Modifier.padding(start = 8.dp)) }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(false to "All", true to "Missed").forEach { (k, name) -> FilterChip(missed == k, { missed = k }, { Text(name) }, leadingIcon = if (missed == k) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null) } }
        }
    }) { pad ->
        val list = remember(m.calls, missed) { m.calls.orEmpty().filter { !missed || it.kind == CallKind.MISSED }.let { l -> bundle(l, phones) { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() } } }
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp)) {
            items(list, key = { it.latest.id }) { b ->
                val who = m.who(b.number)
                val name = who?.label ?: b.number.ifEmpty { "Hidden number" }
                val bad = b.latest.kind == CallKind.MISSED
                ListItem({ Text(name + if (b.entries.size > 1) " (${b.entries.size})" else "", maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (bad) c.scheme.error else c.ink) },
                    Modifier.combinedClickable(role = Role.Button, onLongClickLabel = "Remove", onLongClick = { removing = b }) { if (who != null) m.go(Screen.Person(who.id)) else if (b.number.isNotEmpty()) m.go(Screen.Edit(Contact(phones = listOf(Entry(b.number, "mobile"))), isNew = true)) },
                    supportingContent = { Text(when (b.latest.kind) { CallKind.MISSED -> "Missed"; CallKind.DECLINED -> "Declined"; CallKind.OUTGOING -> "Outgoing"; CallKind.INCOMING -> "Incoming" } + ", " + whenCalled(b.latest.at) + (if (b.latest.seconds > 0) ", ${clock(b.latest.seconds)}" else "")) },
                    leadingContent = { if (who != null) Face(who, 44.dp, m.teluguLetters) else Surface(Modifier.size(44.dp), CircleShape, c.panel) { Box(contentAlignment = Alignment.Center) { Icon(Glyph.PERSON.icon, null, tint = c.soft) } } },
                    trailingContent = { if (b.number.isNotEmpty()) IconTap(Glyph.CALL, "Call $name", { if (!Line.call(ctx, b.number)) m.notice = Notice("This device can't make calls") }, tint = c.primary) }, colors = Clear)
            }
            if (m.calls != null && list.isEmpty()) item { Text(if (missed) "No missed calls." else "No calls yet.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
        }
    }
    removing?.let { b -> Ask(if (b.entries.size == 1) "Remove this call?" else "Remove these ${b.entries.size} calls?", "They leave the phone's call list for good.", "Remove", { removing = null; m.removeCalls(b.entries.map { it.id }) }) { removing = null } }
}

private fun whenCalled(at: Long): String {
    val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()); val today = LocalDate.now()
    val time = t.format(DateTimeFormatter.ofPattern("h:mm a"))
    return when (t.toLocalDate()) { today -> time; today.minusDays(1) -> "yesterday $time"; else -> t.format(DateTimeFormatter.ofPattern(if (t.year == today.year) "d MMM" else "d MMM yyyy")) + " " + time }
}
