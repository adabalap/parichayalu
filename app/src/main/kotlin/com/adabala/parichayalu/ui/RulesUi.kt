@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.adabala.parichayalu.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.core.*
import com.adabala.parichayalu.data.Medha
import com.adabala.parichayalu.data.MedhaState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Rules the person makes, and Medha.

@Composable
private fun <T> Menu(now: String, options: List<T>, name: (T) -> String, modifier: Modifier = Modifier, dot: Color? = null, onPick: (T) -> Unit) = Box(modifier) {
    var open by remember { mutableStateOf(false) }
    Drop(now, dot = dot) { open = true }
    DropdownMenu(open, { open = false }) { options.forEach { o -> DropdownMenuItem({ Text(name(o)) }, { open = false; onPick(o) }) } }
}

@Composable
fun RulesScreen(m: AppModel) {
    val c = LocalPalette.current
    var words by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    Scaffold(Modifier.glow(), containerColor = Color.Transparent, topBar = { TopBar("Rules", m::back, clear = true) { Button({ m.go(Screen.Rule(Rule(newId(), listOf(Test(Field.NAME, How.STARTS)), listOf(Step(Do.MOVE, spot = Spot.GROUP))))) }, Modifier.padding(end = 8.dp)) { Text("New rule") } } }) { pad ->
        LazyColumn(Modifier.room(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("A rule changes everyone it fits. You see each change before it happens.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 8.dp)) }
            if (m.medhaReady) item { Panel { Column(Modifier.padding(16.dp)) {
                Field("Say it in your own words", words, { words = it }, caps = KeyboardCapitalization.Sentences, lines = 3)
                Text("Like: take Nagaram HC off the names and make it a group", style = Type.small, color = c.soft, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) { if (m.thinking) Thinking(m) else Pill("Let Medha write it", { m.writeRule(words.trim()) }, enabled = words.trim().length > 5) }
            } } }
            if (m.rules.isNotEmpty()) item { Text("Yours", style = Type.strong, color = c.primary, modifier = Modifier.padding(start = 16.dp, top = 8.dp)) }
            items(m.rules, key = { it.id }) { r -> Surface(shape = RoundedCornerShape(24.dp), color = c.scheme.surfaceContainer) { Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row { Mark(glyphOf(r), Rainbow[(r.id.hashCode() and 0xffff) % Rainbow.size].fill, 44.dp); Text(r.title, style = Type.strong, color = c.ink, modifier = Modifier.padding(start = 14.dp)) }
                if (!r.deletes) Row(Modifier.fillMaxWidth().padding(start = 58.dp, top = 8.dp).toggleable(r.auto, role = Role.Switch) { m.keepRule(r.copy(auto = it)) }, verticalAlignment = Alignment.CenterVertically) { Text("Do this for people I add later", style = Type.small, color = c.soft, modifier = Modifier.weight(1f)); Switch(r.auto, null) }
                Row(Modifier.padding(start = 58.dp, top = 4.dp)) { Link("Run", { m.runRule(r) }); Link("Change", { m.go(Screen.Rule(r)) }); Link("Remove", { m.dropRule(r.id) }) }
            } } }
            item { Section("Ready-made") { STARTERS.forEach { (name, r) -> ListItem({ Text(name) }, Modifier.clickable(role = Role.Button) { m.go(Screen.Rule(r.copy(id = newId()))) }, leadingContent = { Mark(glyphOf(r), Rainbow[r.id.drop(1).toInt() % Rainbow.size].fill) }, colors = Clear) } } }
            item { Section("Found for you") { Go("Tidy up", "Things in your book that look out of place", Glyph.SPARK, { m.go(Screen.Tidy) }, m.untidy.size) } }
        }
    }
}
private fun newId() = java.util.UUID.randomUUID().toString()
private fun glyphOf(r: Rule) = when (r.steps.firstOrNull()?.act) { Do.DELETE -> Glyph.DELETE; Do.CLEAR -> Glyph.CLOSE; Do.MOVE, Do.JOIN, Do.LEAVE -> Glyph.TAG; Do.CALL, Do.CODE, Do.FORMAT -> Glyph.CALL; else -> Glyph.EDIT }

/** Makes one rule, with what it would do shown as it's made. */
@Composable
fun RuleScreen(m: AppModel, start: Rule) {
    val c = LocalPalette.current
    var r by remember { mutableStateOf(start) }
    var keep by remember { mutableStateOf(m.rules.any { it.id == start.id }) }
    val missing = r.missing()
    // who it fits, and what would change. Off the main thread, as it looks at everyone on every letter
    val result by produceState<Pair<Int, List<Edit>>?>(null, r, m.people) { value = if (missing != null) null else withContext(Dispatchers.Default) { m.tryRule(r) } }
    fun test(i: Int, t: Test) { r = r.copy(tests = r.tests.toMutableList().also { it[i] = t }) }
    fun step(i: Int, s: Step) { r = r.copy(steps = r.steps.toMutableList().also { it[i] = s }) }
    val n = result?.let { if (r.deletes) it.first else it.second.size } ?: 0
    Scaffold(topBar = { TopBar("Rule", m::back, close = true) { Button({ m.back(); if (keep) m.keepRule(r) else if (m.rules.any { it.id == r.id }) m.dropRule(r.id); if (n > 0) m.runRule(r) else m.notice = Notice("Rule kept. It fits nobody right now") }, Modifier.padding(end = 8.dp), enabled = missing == null && (n > 0 || keep)) { Text(if (n > 0) "Next" else "Keep") } } }) { pad ->
        Column(Modifier.room(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Section(if (r.tests.isEmpty()) "Everyone" else "People whose") {
                r.tests.forEachIndexed { i, t -> Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Menu(t.field.title, Field.entries.filter { it.text }, { it.title }, Modifier.weight(1f, fill = false), c.primary) { test(i, t.copy(field = it)) }; Menu(t.how.title, How.entries.toList(), { it.title }, Modifier.weight(1f, fill = false)) { test(i, t.copy(how = it)) }
                        IconTap(Glyph.CLOSE, "Remove this", { r = r.copy(tests = r.tests - t) }, tint = c.soft)
                    }
                    if (t.how.asks) { Field(if (t.field == Field.NUMBER) "Digits" else "Words", t.text, { test(i, t.copy(text = it)) }, Modifier.padding(top = 10.dp), keyboard = if (t.field == Field.NUMBER) KeyboardType.Phone else KeyboardType.Text)
                        Known(m, t.field, t.text) { test(i, t.copy(text = it)) } }
                } }
                Link(if (r.tests.isEmpty()) "Only some people" else "And also", { r = r.copy(tests = r.tests + Test(if (r.tests.isEmpty()) Field.NAME else Field.GROUP, if (r.tests.isEmpty()) How.STARTS else How.IS)) }, Modifier.padding(start = 4.dp), Glyph.ADD)
            }
            Section("What to do") {
                r.steps.forEachIndexed { i, s -> Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Menu(s.act.title, Do.entries.toList(), { it.title }, Modifier.weight(1f, fill = false), if (s.act == Do.DELETE) c.scheme.error else c.primary) { a -> val new = Step(a, field = when (a) { Do.CLEAR -> Field.COMPANY; Do.SET -> Field.AREA; else -> null }, spot = if (a == Do.MOVE) Spot.GROUP else null, way = if (a == Do.CALL) Way.WHATSAPP else null); if (a == Do.DELETE) r = r.copy(steps = listOf(new)) else step(i, new) }
                        if (r.steps.size > 1) IconTap(Glyph.CLOSE, "Remove this step", { r = r.copy(steps = r.steps - s) }, tint = c.soft)
                    }
                    val gap = Modifier.padding(top = 10.dp)
                    when (s.act) {
                        Do.MOVE -> { Menu(s.spot!!.title, Spot.entries.filter { it != Spot.GONE }, { it.title }, gap) { step(i, s.copy(spot = it)) }
                            if (s.spot == Spot.GROUP) { Field("Group name, if it's different", s.text, { step(i, s.copy(text = it)) }, gap, caps = KeyboardCapitalization.Words) } }
                        Do.REPLACE -> Field("New words", s.text, { step(i, s.copy(text = it)) }, gap)
                        Do.CLEAR -> Menu(s.field!!.title, Field.entries.filter { it.clears }, { it.title }, gap) { step(i, s.copy(field = it)) }
                        Do.SET -> { Menu(s.field!!.title, Rule.SETS, { it.title }, gap) { step(i, s.copy(field = it)) }; Field(s.field!!.title, s.text, { step(i, s.copy(text = it)) }, gap, caps = KeyboardCapitalization.Words); Known(m, s.field!!, s.text) { step(i, s.copy(text = it)) } }
                        Do.JOIN, Do.LEAVE -> { Field("Group", s.text, { step(i, s.copy(text = it)) }, gap, caps = KeyboardCapitalization.Words); Known(m, Field.GROUP, s.text) { step(i, s.copy(text = it)) } }
                        Do.CALL -> Menu(s.way!!.title, Way.entries.toList(), { it.title }, gap) { step(i, s.copy(way = it)) }
                        else -> { }
                    }
                } }
                if (!r.deletes) Link("And then", { r = r.copy(steps = r.steps + Step(Do.JOIN)) }, Modifier.padding(start = 4.dp), Glyph.ADD)
            }
            Surface(Modifier.fillMaxWidth().padding(top = 20.dp), shape = RoundedCornerShape(24.dp), color = c.wash(if (r.deletes && n > 0) c.scheme.error else c.primary).fill) { Column(Modifier.padding(16.dp)) {
                Text(when { missing != null -> missing; result == null -> "Looking…"; r.deletes -> if (n == 1) "1 person would be deleted" else "$n people would be deleted"; n == 0 && result!!.first > 0 -> "It fits ${result!!.first}, but they need no change"; n == 0 -> "It fits nobody"; n == 1 -> "1 person would change"; else -> "$n people would change" }, style = Type.strong, color = c.ink)
                result?.second?.take(3)?.forEach { e -> Text(e.before.label + ": " + e.what.joinToString(", "), style = Type.small, color = c.soft, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)) }
                if (missing == null && n > 0) Text(if (r.deletes) "Next shows who they are. Nothing is deleted yet." else "Next shows every change. Nothing has changed yet.", style = Type.small, color = c.soft, modifier = Modifier.padding(top = 8.dp))
            } }
            Section("Keep it") {
                Toggle("Keep this rule", "So you can run it again", keep) { keep = it; if (!it) r = r.copy(auto = false) }
                if (!r.deletes) Toggle("Do this for people I add later", "By itself, when someone new fits. You can undo it.", r.auto) { r = r.copy(auto = it); if (it) keep = true }
            }
        }
    }
}

/** What the book already has for a field, a tap away. */
@Composable
private fun Known(m: AppModel, f: Field, text: String, onPick: (String) -> Unit) {
    val all = remember(f, m.people) { when (f) { Field.GROUP -> m.groups; Field.COMPANY -> m.people.map { it.company }; Field.WORK -> m.people.map { it.jobTitle }; Field.AREA -> m.people.map { it.area }; else -> emptyList() }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }
    val near = all.filter { it != text && (text.isBlank() || Telugu.fold(it).startsWith(Telugu.fold(text))) }.take(6)
    if (near.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { near.forEach { k -> SuggestionChip({ onPick(k) }, { Text(k, maxLines = 1) }) } }
}

/** Empties one field for many people. */
@Composable
fun ClearSheet(m: AppModel, list: List<Contact>, close: () -> Unit, done: () -> Unit) = Sheet("Empty which field?", close) {
    val c = LocalPalette.current
    val counts = remember(list) { Field.entries.filter { it.clears }.map { f -> f to list.count { it.filled(f) } }.filter { it.second > 0 } }
    Text("For ${if (list.size == 1) list[0].label else "${list.size} people"}. You'll see every change first.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
    counts.forEach { (f, n) -> ListItem({ Text(f.title) }, Modifier.clickable(role = Role.Button) { val e = list.mapNotNull { edit(it, it.clear(f)) }; done(); if (e.isEmpty()) m.notice = Notice("That would leave nothing of them. Delete them instead") else m.go(Screen.Preview("Empty: ${f.title}", e)) },
        leadingContent = { Mark(when (f) { Field.GROUP -> Glyph.TAG; Field.NUMBER -> Glyph.CALL; Field.EMAIL -> Glyph.MAIL; Field.AREA, Field.ADDRESS -> Glyph.PLACE; Field.BIRTHDAY, Field.REMINDER -> Glyph.DATE; Field.COMPANY, Field.WORK, Field.PAST -> Glyph.WORK; else -> Glyph.EDIT }, Rainbow[f.ordinal % Rainbow.size].fill) }, trailingContent = { Text("$n", style = Type.label, color = c.soft) }, colors = Clear) }
    if (counts.isEmpty()) Text("There's nothing to empty.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp))
}

// ---------- Medha ----------

@Composable
fun Thinking(m: AppModel, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp); Text("Medha is thinking", style = Type.label, color = LocalPalette.current.soft, modifier = Modifier.padding(start = 12.dp)); Link("Stop", m::stopThinking)
}

internal val ORDERS = setOf("move", "remove", "take", "add", "put", "clear", "empty", "erase", "replace", "change", "set", "delete", "rename", "fix", "make", "strip", "drop", "group", "call")

/** Offers Medha when the words are a question or a request, and shows its answer. */
@Composable
fun AskCard(m: AppModel, b: Browse, nobody: Boolean) {
    val c = LocalPalette.current; val q = b.query.trim(); val w = q.split(' ')
    val a = b.answer?.takeIf { it.first == b.query }?.second
    if (a == null && !m.canAsk(q, nobody)) return
    val order = w[0].lowercase() in ORDERS
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), shape = RoundedCornerShape(24.dp), color = c.wash(Rainbow[6].fill).fill) { Column(Modifier.padding(16.dp)) {
        if (a != null) {
            val n = a.people.size
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Glyph.SPARK.icon, null, tint = c.primary); Text(when { a.missing.isNotEmpty() -> "Your book has no ${a.missing.joinToString(" or ")}"; n == 0 && a.read -> "Nothing in your notes about this"; n == 0 && a.clues.isEmpty() -> "Medha isn't sure what to look for"; n == 0 -> "Nobody fits all of this"; a.read -> a.text.ifEmpty { "Medha found these" }; n == 1 -> "1 person fits"; else -> "$n people fit" }, style = Type.strong, color = c.ink, modifier = Modifier.padding(start = 12.dp)) }
            // how the question was understood, and a cross on each part to put it right
            if (a.clues.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { a.clues.forEach { k -> InputChip(true, { m.loosen(b, k) }, { Text(k.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, trailingIcon = { Icon(Glyph.CLOSE.icon, "Leave out ${k.label}", Modifier.size(18.dp)) }) } }
            val since = m.shortCalls(a)
            Text(when {
                n == 0 && a.clues.isEmpty() -> "Try naming a job, a place or a group, or a word from your notes."
                a.read && n > 0 -> "From your notes. Medha can misread them."
                since != null -> "Your phone's call list only goes back to ${niceDate(java.time.Instant.ofEpochMilli(since).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString())}."
                a.text.isNotEmpty() -> a.text
                n == 0 -> "Tap a part to leave it out, and the book looks again."
                else -> "Medha read the question, and your book found the people. Tap a part to leave it out."
            }, style = Type.small, color = c.soft, modifier = Modifier.padding(top = 6.dp))
        }
        else if (m.thinking) Thinking(m)
        else { Text(if (order) "Shall Medha write this as a rule? You check it before anything changes." else "Medha can work out who you mean.", style = Type.body, color = c.ink); Pill(if (order) "Write the rule" else "Ask Medha", { if (order) m.writeRule(q) else m.askMedha(b) }, Modifier.padding(top = 10.dp)) }
    } }
}

/** A message to someone, written here or by Medha, and sent by WhatsApp or SMS. The other app has the last tap: Android lets no app send as you. */
@Composable
fun MessageDialog(m: AppModel, p: Contact, close: () -> Unit) {
    val ctx = LocalContext.current; val c = LocalPalette.current
    val birthday = m.upcoming.any { it.contact.id == p.id && it.inDays == 0 && it.label == "birthday" }; val who = p.name.given.ifEmpty { p.label }
    val wed = m.upcoming.firstOrNull { it.inDays == 0 && it.label.equals(ANNIVERSARY, true) && (it.contact.id == p.id || it.with?.id == p.id) }; val both = wed?.let { u -> listOfNotNull(u.contact, u.with).joinToString(" and ") { it.name.given.ifEmpty { it.label } } }
    var about by remember { mutableStateOf(if (birthday) "Birthday wishes" else if (both != null) "Wedding anniversary wishes for $both" else "") }
    var text by remember { mutableStateOf(if (birthday) "Happy birthday, $who!" else if (both != null) "Happy anniversary, $both!" else "") }
    val number = (p.phones.firstOrNull { it.primary } ?: p.phones.firstOrNull())?.value; val link = m.whatsApp(p)
    fun shut() { m.stopThinking(); close() }
    fun failed() { m.notice = Notice("No app on this phone can do that") }
    Sheet("Message to $who", ::shut) { Column(Modifier.padding(horizontal = 16.dp).imePadding()) {
        Field("Message", text, { text = it }, caps = KeyboardCapitalization.Sentences, lines = 4)
        if (m.medhaReady && (m.medhaFull || p.privacy != Privacy.PRIVATE)) { Field("Or tell Medha what it's about", about, { about = it }, Modifier.padding(top = 10.dp), caps = KeyboardCapitalization.Sentences)
            if (m.thinking) Thinking(m, Modifier.padding(top = 8.dp)) else Link(if (text.isEmpty()) "Write it for me" else "Write it again", { m.draft(p, about.trim()) { text = it } }, glyph = Glyph.SPARK) }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val ready = if (text.isBlank()) "" else "?text=" + android.net.Uri.encode(text.trim())
            fun wa(pkg: String?): Intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link + ready)).setPackage(pkg)
            fun send(vararg i: Intent) { if (ctx.open(*i)) shut() else failed() }
            if (link != null) Button({ send(wa("com.whatsapp"), wa("com.whatsapp.w4b"), wa(null)) }, Modifier.weight(1f).heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(Color(0xFF128C7E), Color.White)) { val own = whatsAppIcon(); if (own != null) androidx.compose.foundation.Image(own, null, Modifier.padding(end = 8.dp).size(22.dp)) else Icon(Glyph.CHAT.icon, null, Modifier.padding(end = 8.dp).size(18.dp)); Text("WhatsApp") }
            if (number != null) Button({ send(Intent(Intent.ACTION_SENDTO, android.net.Uri.fromParts("smsto", number, null)).putExtra("sms_body", text.trim())) }, Modifier.weight(1f).heightIn(min = 52.dp), colors = ButtonDefaults.buttonColors(Color(0xFF1A73E8), Color.White)) { Icon(Glyph.CHAT.icon, null, Modifier.padding(end = 8.dp).size(18.dp)); Text("SMS") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Text("The chat opens with this ready. Press send there.", style = Type.small, color = c.soft, modifier = Modifier.weight(1f)); Link("Other apps", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)); shut() }) }
    } }
}

@Composable
fun MedhaScreen(m: AppModel) {
    val c = LocalPalette.current
    var key by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("${m.medhaPort}") }
    val invitation = remember { m.medhaInvitation() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> m.medhaAnswered(r.data) }
    LaunchedEffect(Unit) { m.checkMedha() }
    val on = m.medhaState == MedhaState.READY
    Scaffold(Modifier.glow(Rainbow[6].fill), containerColor = Color.Transparent, topBar = { TopBar("Medha", m::back, clear = true) }) { pad ->
        Column(Modifier.room(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Panel { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Mark(Glyph.SPARK, if (on) Rainbow[3].fill else c.soft, 48.dp); Column(Modifier.padding(start = 14.dp).weight(1f)) { Text(m.medhaState.text, style = Type.strong, color = c.ink); Text("Medha runs on this phone, at ${Medha.HOST}:${m.medhaPort}", style = Type.small, color = c.soft) } }
                if (m.medhaState != MedhaState.OFF) Row(Modifier.padding(start = 4.dp, bottom = 4.dp)) { Link("Check again", m::checkMedha); Link("Disconnect", { m.forgetMedha() }) } }
            if (!on && invitation != null) Pill("Connect", { ask.launch(invitation) }, Modifier.fillMaxWidth().padding(top = 16.dp))
            if (!on) Section(if (invitation != null) "Or use a key" else "Connect with a key") { Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("In Medha, add a client that may generate, then paste its key here.", style = Type.small, color = c.soft)
                Field("API key", key, { key = it }, Modifier.padding(top = 10.dp), keyboard = KeyboardType.Password)
                Field("Port", port, { port = it.filter(Char::isDigit).take(5) }, Modifier.padding(top = 10.dp), keyboard = KeyboardType.Number)
                Pill("Save and check", { m.connectMedha(port.toIntOrNull() ?: Medha.PORT, key); key = "" }, Modifier.padding(top = 12.dp), enabled = (key.isNotBlank() || m.medhaState != MedhaState.OFF) && port.toIntOrNull() in 1024..65535)
            } }
            Section("How much it does") { Toggle("Brief on Home", "Sums up what is waiting. Your reminders show either way.", m.briefOn, m::showBrief) }
            Section("What it helps with") {
                @Composable fun Row(g: Glyph, a: String, b: String) = ListItem({ Text(a) }, supportingContent = { Text(b) }, leadingContent = { Mark(g, Rainbow[g.ordinal * 3 % Rainbow.size].fill) }, colors = Clear)
                Row(Glyph.HOME, "Your day, on Home", "Sums up what is waiting, and finds things to do in your notes")
                Row(Glyph.SEARCH, "Loose questions", "In People, ask \"who fixed our terrace leak?\"")
                Row(Glyph.EDIT, "Messy notes", "Pulls the company, area and reminders out of a note")
                Row(Glyph.TAG, "Rules in your own words", "\"Take Nagaram HC off the names and make it a group\"")
                Row(Glyph.PERSON, "Catch me up", "On someone's page: who they are, and what is open with them")
                Row(Glyph.CHAT, "Messages", "Drafts one from what you know about someone")
            }
            Section("What it sees") { Toggle("Everything in your book", "Numbers, emails, addresses and private people too", m.medhaFull, m::letMedhaSee)
                Text(if (m.medhaFull) "Medha can read the whole book, so it can answer anything about it. It can't change anything: you accept each suggestion." else "Names, notes, reminders, work, area, groups and family links only. Long numbers, emails and links inside a note are hidden, and private people are left out. It can't change anything: you accept each suggestion.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                Text("Android needs the internet permission even for this. This app is locked to ${Medha.HOST}, which is this phone, and is refused everywhere else. Medha is a separate app with its own permissions.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        }
    }
}
