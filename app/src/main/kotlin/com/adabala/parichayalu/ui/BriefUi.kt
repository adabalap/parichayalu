@file:OptIn(ExperimentalMaterial3Api::class)

package com.adabala.parichayalu.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.calls.Line
import com.adabala.parichayalu.core.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** One thing worth doing, as Home shows it. [say] is the same thing in words, for the line at the top. */
private class Item(val text: String, val detail: String?, val face: Contact?, val say: String?, val glyph: Glyph, val colour: Color, val action: String, val run: () -> Unit, val done: (() -> Unit)? = null, val aside: (() -> Unit)? = null, val open: (() -> Unit)? = null)

fun timeText(at: String): String = runCatching { LocalTime.parse(at).format(DateTimeFormatter.ofPattern("h:mm a")) }.getOrDefault(at)

private val Green = Color(0xFF1E8E3E)
private val Blue = Color(0xFF1A73E8)
private val Red = Color(0xFFD93025)
private val Amber = Color(0xFFE37400)
private val Violet = Color(0xFF7B3FE4)
private val Pink = Color(0xFFD81B72)

/** Home's first card: what the day holds, and a place to say what to remember. It works without Medha, and reads better with it. */
@Composable
fun BriefPanel(m: AppModel) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    var writing by remember { mutableStateOf<Contact?>(null) }
    var asking by remember { mutableStateOf<Cue?>(null) }
    var all by remember { mutableStateOf(false) }
    val said = remember { mutableStateOf("") }; var lastSaid by remember { mutableStateOf("") }
    fun name(p: Contact) = p.name.given.ifEmpty { p.label }

    val items = buildList {
        m.insights.forEach { i -> val aside = { m.putAside(i) }; when (i) {
            is Insight.Due -> {
                val time = i.what.at.takeIf { it.isNotEmpty() }?.let(::timeText); val over = i.late > 0 || i.late == 0 && time != null && i.what.moment()!!.isBefore(java.time.LocalDateTime.now())
                val whenDue = when { i.late < 0 -> "tomorrow"; i.late == 0 -> "today"; i.late == 1 -> "since yesterday"; else -> "${i.late} days ago" } + (time?.let { if (i.late > 1) "" else " at $it" } ?: "")
                val act = Cue.act(i.what.what).takeIf { i.contact.phones.isNotEmpty() } ?: Deed.OTHER
                add(Item(i.what.what, name(i.contact) + ", " + whenDue, i.contact, "${i.what.what} (${name(i.contact)}), $whenDue", when (act) { Deed.CALL -> Glyph.CALL; Deed.WRITE -> Glyph.CHAT; else -> Glyph.DATE }, if (over) Red else when (act) { Deed.CALL -> Green; Deed.WRITE -> Blue; else -> Amber },
                    act.title, { when (act) { Deed.CALL -> m.call(ctx, i.contact); Deed.WRITE -> writing = i.contact; else -> m.go(Screen.Person(i.contact.id)) } }, done = { m.done(i.contact, i.what) }, open = { m.go(Screen.Person(i.contact.id)) }))
            }
            is Insight.Missed -> { val who = i.contact?.let(::name) ?: m.nameOf(i.number); val n = if (i.times == 1) "Missed call" else "${i.times} missed calls"
                add(Item(who, "$n, ${whenCalled(i.at)}", i.contact, "$n from $who, ${whenCalled(i.at)}", Glyph.MISSED, Red, "Call back", { Line.call(ctx, i.number) }, aside = aside)) }
            is Insight.Quiet -> add(Item("You haven't spoken to ${name(i.contact)} for ${i.days} days", if (i.usually <= 1) "You usually talk every day" else "You usually talk every ${i.usually} days", i.contact, "Hasn't spoken to ${name(i.contact)} for ${i.days} days, usually every ${i.usually}", Glyph.CALL, Green, "Call", { m.call(ctx, i.contact) }, aside = aside))
            is Insight.Unsaved -> add(Item(m.nameOf(i.number), "${i.times} calls this month, not in your book", null, null, Glyph.ADD, Violet, "Save", { m.go(Screen.Edit(m.stranger(i.number), isNew = true)) }, aside = aside))
        } }
        m.upcoming.take(4).forEach { u -> val today = u.inDays == 0; add(if (today) 0 else size, Item(describe(u), null, u.contact, describe(u), Glyph.DATE, Pink, if (today && u.contact.phones.isNotEmpty()) "Wish" else "Open", { if (today && u.contact.phones.isNotEmpty()) writing = u.contact else m.go(Screen.Person(u.contact.id)) }, open = { m.go(Screen.Person(u.contact.id)) })) }
        if (m.briefOn) m.ideas.forEach { i -> m.person(i.id)?.takeIf { !it.archived }?.let { p -> add(Item(i.what, "From your note about ${name(p)}" + if (i.day.isEmpty()) "" else ", ${niceDate(i.day)}", p, null, Glyph.SPARK, Violet, "Remind me", { m.go(Screen.Person(p.id, noting = true, words = i.what + if (i.day.isEmpty()) " tomorrow" else " on " + niceDate(i.day))); m.dropIdea(i) }, aside = { m.dropIdea(i) })) } }
        m.lapsed.take(2).forEach { p -> add(Item("${p.label} was temporary", "Still need them?", p, null, Glyph.HISTORY, Amber, "Decide", { m.go(Screen.Person(p.id)) })) }
        m.draft?.let { d -> add(0, Item("You didn't finish " + if (d.isNew) "adding ${d.now.label}" else "editing ${d.now.label}", "Nothing you typed was lost", d.now, null, Glyph.EDIT, Violet, "Continue", { m.resume(d) }, aside = { m.keepDraft(null) })) }
        // the book itself
        if (m.bellOff && !m.bellAside) { val his = m.people.any { it.followUps.isNotEmpty() }; if (his || m.mornings && m.upcoming.isNotEmpty())
            add(if (his) 0 else size, Item("Reminders can't show", "Notifications are off for this app", null, null, Glyph.DATE, Red, "Turn on", { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }, aside = m::leaveBellOff)) }
        if (m.autoFailing) add(0, Item("Your last automatic backup didn't work", null, null, null, Glyph.HISTORY, Red, "Fix", { m.tab(Screen.Organise) }))
        if (m.arrivals.isNotEmpty()) add(Item(if (m.arrivals.size == 1) "Someone new on your phone" else "${m.arrivals.size} new people on your phone", null, null, null, Glyph.PERSON, Blue, "Look", { m.go(Screen.Arrivals) }))
        if (m.shared.isNotEmpty()) add(Item(if (m.shared.size == 1) "One number is on several people" else "${m.shared.size} numbers are on several people", null, null, null, Glyph.CALL, Amber, "Sort out", { m.go(Screen.Same) }))
        if (m.duplicates.isNotEmpty()) add(Item(if (m.duplicates.size == 1) "One pair may be the same person" else "${m.duplicates.size} pairs may be the same person", null, null, null, Glyph.MERGE, Violet, "Compare", { m.go(Screen.Same) }))
        if (m.untidy.size > m.tidySeen) add(Item(if (m.untidy.size == 1) "One thing to tidy in your contacts" else "${m.untidy.size} things to tidy in your contacts", null, null, null, Glyph.SPARK, Amber, "Tidy up", { m.go(Screen.Tidy) }, aside = m::sawTidy))
        if (m.lastBackup == null && !m.autoOn) add(Item("Your book has no backup yet", null, null, null, Glyph.LOCK, Blue, "Back up", { m.tab(Screen.Organise) }))
    }
    val facts = items.mapNotNull { it.say }
    LaunchedEffect(facts, m.medhaState, m.people.size, m.briefOn) { if (m.briefOn) m.tellMe(facts) }

    val hour = LocalTime.now().hour; val hello = if (hour < 12) "Good morning" else if (hour < 17) "Good afternoon" else "Good evening"
    if (m.briefOn) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).drawBehind {
        drawRect(Brush.linearGradient(listOf(Color(0xFF5B2BD9), Color(0xFF7A35E0), Color(0xFFB02C9E)), Offset.Zero, Offset(size.width, size.height)))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF1C86EE).copy(alpha = 0.55f), Color.Transparent), Offset(size.width, 0f), size.width * 0.75f), size.width * 0.75f, Offset(size.width, 0f))
    }.padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(hello + (m.person(m.me)?.let { ", " + name(it) } ?: ""), style = Type.head, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).clickable(role = Role.Button, onClickLabel = "Medha") { m.go(Screen.Medha) }.semantics { contentDescription = if (m.medhaReady) "Medha is connected" else "Medha is not connected" }, contentAlignment = Alignment.Center) {
                Icon(Glyph.SPARK.icon, null, Modifier.size(20.dp), tint = if (m.medhaReady) Color(0xFFFFE082) else Color.White.copy(alpha = 0.7f)) }
        }
        Text(m.briefing ?: when { facts.isEmpty() -> "Nothing is waiting for you."; facts.size == 1 -> facts[0] + "."; else -> "${facts.size} things to look at. First: ${facts[0]}." }, style = Type.body, color = Color.White.copy(alpha = 0.94f), modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
        if (m.thinking) Thinking(m, Modifier.clip(RoundedCornerShape(20.dp)).background(c.ground).padding(horizontal = 16.dp, vertical = 6.dp)) else Capture(m, said, { lastSaid = it }) { asking = it }
    }

    if (items.isNotEmpty()) Panel(Modifier.padding(top = 12.dp)) {
        (if (all) items else items.take(3)).forEach { r ->
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = r.open ?: r.run).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box { if (r.face != null) Face(r.face, 44.dp, m.teluguLetters) else Mark(r.glyph, r.colour, 44.dp)
                    if (r.face != null) Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(22.dp).clip(CircleShape).background(c.scheme.surfaceContainer).padding(2.dp).clip(CircleShape).background(r.colour), contentAlignment = Alignment.Center) { Icon(r.glyph.icon, null, Modifier.size(12.dp), tint = Color.White) } }
                Column(Modifier.weight(1f).padding(start = 14.dp)) { Text(r.text, style = Type.body, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis); if (r.detail != null) Text(r.detail, style = Type.small, color = if (r.colour == Red && r.done != null) c.scheme.error else c.soft, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                if (r.done != null) { if (r.action != Deed.OTHER.title) IconTap(r.glyph, r.action, r.run, tint = c.wash(r.colour).on); Link("Done", r.done) } else TextButton(r.run) { Text(r.action) }
                r.aside?.let { IconTap(Glyph.CLOSE, "Not now", it, Modifier.size(40.dp), tint = c.soft) }
            }
        }
        if (items.size > 3) Link(if (all) "Show fewer" else "Show ${items.size - 3} more", { all = !all }, Modifier.padding(start = 8.dp))
    }
    writing?.let { MessageDialog(m, it) { writing = null } }
    asking?.let { q -> WhoSheet(m, q) { kept -> if (!kept) said.value = lastSaid; asking = null } }
}

/** "Call mom in 15 mins", or a question. */
@Composable
private fun Capture(m: AppModel, said: MutableState<String>, sent: (String) -> Unit, unsure: (Cue) -> Unit) {
    val ctx = LocalContext.current; val keys = LocalFocusManager.current
    var text by said
    val bell = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun send() {
        val t = text.trim(); if (t.isEmpty()) return
        keys.clearFocus(); text = ""; sent(t)
        val q = m.hear(t) ?: return
        m.reconsider(t, q) { r -> if (r.people.size == 1) m.keep(r, r.people[0]) else unsure(r) }
        if (q.on.isNotEmpty() && android.os.Build.VERSION.SDK_INT >= 33 && !m.allowed(Manifest.permission.POST_NOTIFICATIONS)) bell.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    TextField(text, { text = it }, Modifier.inView(28.dp).fillMaxWidth().semantics { contentDescription = "Tell or ask" }, placeholder = { Text("Call mom in 15 mins", maxLines = 1) }, singleLine = true, shape = RoundedCornerShape(20.dp),
        trailingIcon = { IconTap(Glyph.SEND, "Remember this", ::send, tint = if (text.isBlank()) Color.White.copy(alpha = 0.6f) else Color.White) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send() }),
        colors = TextFieldDefaults.colors(focusedContainerColor = Color.White.copy(alpha = 0.24f), unfocusedContainerColor = Color.White.copy(alpha = 0.18f), focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White, focusedPlaceholderColor = Color.White.copy(alpha = 0.8f), unfocusedPlaceholderColor = Color.White.copy(alpha = 0.8f)))
}

/** Asked only when the words could mean several people, or nobody. */
@Composable
private fun WhoSheet(m: AppModel, q: Cue, close: (Boolean) -> Unit) = Sheet("Who is this about?", { close(false) }) {
    var query by remember { mutableStateOf("") }
    val list = remember(query, m.people) { if (query.isBlank() && q.people.isNotEmpty()) q.people else if (query.isBlank()) m.close.ifEmpty { m.people } else m.find(query) }
    Text(q.what, style = Type.body, color = LocalPalette.current.soft, modifier = Modifier.padding(horizontal = 16.dp))
    Field("Find a name", query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    list.take(30).forEach { p -> ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button) { m.keep(q, p); close(true) }, supportingContent = about(p)?.let { t -> { Text(t, maxLines = 1, overflow = TextOverflow.Ellipsis) } }, leadingContent = { Face(p, 40.dp, m.teluguLetters) }, colors = Clear) }
}
