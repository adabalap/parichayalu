package com.adabala.parichayalu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Notice
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.core.*
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import android.Manifest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import com.adabala.parichayalu.Export
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun AppUi(m: AppModel) {
    val c = LocalPalette.current
    BackHandler(m.stack.size > 1) { m.back() }
    val view = LocalView.current
    val top = m.stack.last()
    val onColour = !m.locked && (((top == Screen.Bring || (top == Screen.Home && m.people.isEmpty())) && c.hero.on.luminance() > 0.5f) || (top is Screen.Person && c.of(top.id).on.luminance() > 0.5f))
    val bottomOnColour = onColour && top !is Screen.Person
    LaunchedEffect(onColour, bottomOnColour, c.dark, top) {
        (view.context as? android.app.Activity)?.window?.let { w -> WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !onColour && (!c.dark || top is Screen.Person); isAppearanceLightNavigationBars = !bottomOnColour && !c.dark } }
    }
    Box(Modifier.fillMaxSize().background(c.ground)) {
        if (m.locked) LockedScreen(m)
        else if (m.ready) AnimatedContent(m.stack.last(), contentKey = { s -> when (s) { is Screen.Person -> "p" + s.id; is Screen.Compare -> "c" + s.pair.ids; else -> s::class } },
            transitionSpec = { (fadeIn(tween(200)) + slideInHorizontally(tween(260)) { it / 10 }) togetherWith fadeOut(tween(120)) }, label = "screen") { s ->
            when (s) {
                Screen.Home -> if (m.people.isEmpty()) BringScreen(m, first = true) else HomeScreen(m)
                is Screen.People -> PeopleScreen(m, s.focus)
                is Screen.Person -> m.person(s.id)?.let { PersonScreen(m, it) } ?: Gone(m)
                is Screen.Edit -> EditScreen(m, s.contact, s.isNew)
                Screen.Bring -> BringScreen(m, first = false)
                Screen.Pick -> PickScreen(m)
                Screen.Same -> SameScreen(m)
                is Screen.Compare -> CompareScreen(m, s.pair)
                Screen.History -> HistoryScreen(m)
                Screen.Settings -> SettingsScreen(m)
                is Screen.Problems -> ProblemsScreen(m, s.list)
            }
        }
        m.busy?.let { b ->
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp).clip(RoundedCornerShape(27.dp)).background(c.ink).padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), color = c.spark, strokeWidth = 3.dp); Text(b, style = Type.strong, color = c.ground, modifier = Modifier.padding(start = 14.dp))
            }
        }
        m.notice?.takeIf { m.busy == null }?.let { n ->
            LaunchedEffect(n) { kotlinx.coroutines.delay(if (n.action == null) 5000 else 9000); if (m.notice === n) m.notice = null }
            Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.ink).padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 48.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                Text(n.text, style = Type.body.copy(lineHeight = Type.small.lineHeight * 1.1f), color = c.ground, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                if (n.action != null) Link(n.action, { m.notice = null; n.run() }, color = if (c.dark) c.hero.fill else c.spark)
                else IconTap(Glyph.CLOSE, "Dismiss", { m.notice = null }, tint = c.ground)
            }
        }
        m.sealed?.let { PassphraseDialog("Open your backup", "Type the passphrase you chose when you made it.", confirm = false, action = "Restore", { m.restore(it) }) { m.sealed = null } }
    }
}

@Composable
private fun Gone(m: AppModel) { LaunchedEffect(Unit) { if (m.stack.lastOrNull() is Screen.Person) m.back() } }

@Composable
private fun LockedScreen(m: AppModel) {
    val c = LocalPalette.current
    var sure by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text("This phone can't unlock your book", style = Type.title, color = c.ink)
        Text("Nothing has been deleted. This can happen after the phone's security is reset. Try again first. If that fails, start a new book and restore your last backup into it.", style = Type.body, color = c.ink, modifier = Modifier.padding(vertical = 14.dp))
        Pill("Try again", { m.open() }, Modifier.fillMaxWidth()); Link("Start a new book", { sure = true }, Modifier.fillMaxWidth())
    }
    if (sure) Ask("Start a new book?", "The locked book is kept on this phone, but only your backup can bring the people back.", "Start new", { sure = false; m.startNewBook() }) { sure = false }
}

@Composable
fun PassphraseDialog(title: String, text: String, confirm: Boolean, action: String, onDone: (String) -> Unit, onClose: () -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val problem = when { a.isEmpty() || !confirm -> null; a.length < Backup.MIN_PASSPHRASE -> "Use at least ${Backup.MIN_PASSPHRASE} characters. A few random words work well."; b.isNotEmpty() && a != b -> "The two don't match yet"; else -> null }
    val ok = if (confirm) a.length >= Backup.MIN_PASSPHRASE && a == b else a.isNotEmpty()
    val hide = if (show) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation()
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, confirmButton = { TextButton({ onDone(a) }, enabled = ok) { Text(action) } }, dismissButton = { TextButton(onClose) { Text("Cancel") } }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text)
            OutlinedTextField(a, { a = it }, label = { Text("Passphrase") }, visualTransformation = hide, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (confirm) OutlinedTextField(b, { b = it }, label = { Text("Same again") }, visualTransformation = hide, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (problem != null) Text(problem, style = Type.small)
            TextButton({ show = !show }) { Text(if (show) "Hide" else "Show") }
        }
    })
}

@Composable
private fun SameScreen(m: AppModel) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(m::back)
        Text("Same person?", style = Type.title, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(m.duplicates, key = { it.ids.joinToString() }) { d ->
                val people = d.ids.mapNotNull(m::person)
                if (people.size > 1) Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { m.go(Screen.Compare(d)) }.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(76.dp)) { Face(people[1], 48.dp, m.teluguLetters, Modifier.offset(x = 26.dp)); Face(people[0], 48.dp, m.teluguLetters) }
                    Column(Modifier.weight(1f)) {
                        Text(people.map { it.label }.distinct().joinToString(" and "), style = Type.strong, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(if (people.size > 2) "${d.reason}, ${people.size} entries" else d.reason, style = Type.small, color = c.soft)
                    }
                }
            }
            if (m.duplicates.isEmpty()) item { Text("No doubles left.", style = Type.body, color = c.ink, modifier = Modifier.padding(24.dp)) }
        }
    }
}

@Composable
private fun CompareScreen(m: AppModel, d: Duplicate) {
    val c = LocalPalette.current
    val people = remember { d.ids.mapNotNull(m::person) }
    var joining by remember { mutableStateOf(false) }
    val gap by animateDpAsState(if (joining) 0.dp else 58.dp, tween(380), label = "join") { if (joining) { m.merge(d); m.back() } }
    if (people.size < 2) { LaunchedEffect(Unit) { m.back() }; return }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(m::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text("Is this the same person?", style = Type.title, color = c.ink)
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { Face(people[0], 130.dp, m.teluguLetters, Modifier.offset(x = -gap)); Face(people[1], 130.dp, m.teluguLetters, Modifier.offset(x = gap).border(4.dp, c.ground, CircleShape)) }
            people.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(bottom = 14.dp)) {
                    pair.forEach { p -> Column(Modifier.weight(1f)) {
                        Text(p.label, style = Type.head, color = c.ink)
                        (p.phones.map { it.value } + p.emails.map { it.value } + listOf(p.jobTitle, p.company) + p.dates.map { niceDate(it.value) } + p.notes).filter { it.isNotEmpty() }.take(6).forEach { Text(it, style = Type.small, color = c.soft, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    } }
                }
            }
            HorizontalDivider(color = c.line)
            val conflicts = remember { runCatching { m.conflicts(d).conflicts }.getOrDefault(emptyList()) }
            Text("${d.reason}. Joining keeps every detail from both, and you can undo it.", style = Type.body, color = c.ink, modifier = Modifier.padding(vertical = 12.dp))
            conflicts.forEach { Text(it, style = Type.small, color = c.soft, modifier = Modifier.padding(bottom = 4.dp)) }
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
            Pill("Join them", { joining = true }, Modifier.fillMaxWidth(), enabled = !joining)
            Link("They're different people", { m.notSame(d); m.back() }, Modifier.fillMaxWidth(), color = c.ink)
        }
    }
}

@Composable
private fun HistoryScreen(m: AppModel) {
    val c = LocalPalette.current
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { m.loadHistory() }
    val list = m.history
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(m::back) { if (!list.isNullOrEmpty()) Link("Clear", { sure = true }) }
        Text("History", style = Type.title, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(list.orEmpty(), key = { it.id }) { h ->
                val names = (h.after.values + h.before.values.filter { it.id !in h.after }).map { it.label }.distinct()
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${h.action} ${names.take(2).joinToString(" and ")}" + if (names.size > 2) " and ${names.size - 2} more" else "", style = Type.strong, color = c.ink)
                        Text(Instant.ofEpochMilli(h.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a")), style = Type.small, color = c.soft)
                    }
                    Link("Undo", { m.undo(h.id) })
                }
            }
            if (list != null && list.isEmpty()) item { Text("Changes you make will be listed here, so you can undo them.", style = Type.body, color = c.ink, modifier = Modifier.padding(24.dp)) }
        }
    }
    if (sure) Ask("Clear history?", "People you deleted and older versions are removed for good. Your book doesn't change.", "Clear", { sure = false; m.clearHistory() }) { sure = false }
}

@Composable
private fun ProblemsScreen(m: AppModel, list: List<ImportProblem>) {
    val c = LocalPalette.current
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(m::back)
        Text("${list.size} ${if (list.size == 1) "thing" else "things"} to check", style = Type.title, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp))
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(list) { _, p ->
                Column(Modifier.padding(horizontal = 24.dp, vertical = 10.dp)) {
                    Text(p.reason, style = Type.strong, color = c.ink)
                    Text("Record ${p.record}" + if (p.skipped) ", not added" else ", added", style = Type.small, color = c.soft)
                    Text(p.raw.take(160), style = Type.small, color = c.soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(m: AppModel) {
    val c = LocalPalette.current
    var passphrase by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    var explain by remember { mutableStateOf(false) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> val p = passphrase; passphrase = null
        if (uri != null) { if (p != null) m.backUp(uri, p) else m.notice = Notice("The backup was interrupted. Please start it again.") }
    }
    val exports = Export.entries.associateWith { k -> rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(k.mime)) { it?.let { uri -> m.export(uri, k) } } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::openFile) }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) m.shareNames(true) else m.notice = Notice("Sharing needs that permission to add names to the phone") }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar(m::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 40.dp)) {
            Text("Settings", style = Type.title, color = c.ink)
            Section("Colours") { Colours(m) }
            Section("Caller ID and WhatsApp") {
                Switch("Share names with other apps", if (m.sharing) "${m.sharedCount ?: "Your"} people can be seen by the dialer, WhatsApp and any app with contacts access." else "Off. Other apps can't see anyone in this book.", m.sharing) { on -> if (on) explain = true else m.shareNames(false) }
            }
            Section("Backup") {
                Text(m.lastBackup?.let { "Last backup: ${niceDate(it)}" } ?: "No backup yet. If you lose this phone or uninstall the app, the book is gone.", style = Type.body, color = c.ink)
                Text("Backups are encrypted with a passphrase only you know. Nobody can reset it.", style = Type.small, color = c.soft, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Pill("Back up", { asking = true }, Modifier.weight(1f), enabled = m.people.isNotEmpty()); Pill("Restore", { open.launch(arrayOf("*/*")) }, Modifier.weight(1f), solid = false) }
            }
            Section("Take your people elsewhere") {
                Text("These files aren't encrypted, and they include private people. Delete them when you're done.", style = Type.small, color = c.soft)
                Row(Modifier.offset(x = (-8).dp)) { Link("vCard", { exports.getValue(Export.VCARD).launch(Export.VCARD.file) }); Link("Google", { exports.getValue(Export.GOOGLE).launch(Export.GOOGLE.file) }); Link("Outlook", { exports.getValue(Export.OUTLOOK).launch(Export.OUTLOOK.file) }) }
            }
            Section("Your book") {
                Link("History and undo", { m.go(Screen.History) }, Modifier.offset(x = (-8).dp))
                Switch("Telugu letters", "Show అ instead of A for people without a photo.", m.teluguLetters, m::setTelugu)
            }
            Section("About") {
                Text("Parichayalu has no internet permission, so it can't send your people anywhere. Free software under GPL-3.0.", style = Type.small, color = c.soft)
            }
        }
    }
    if (asking) PassphraseDialog("Choose a passphrase", "You'll need it to open this backup. Write it down somewhere safe.", confirm = true, action = "Next", { p -> asking = false; passphrase = p; saveBackup.launch("Parichayalu-${LocalDate.now()}.prchbk") }) { asking = false }
    if (explain) Ask("Share names with other apps?", "Parichayalu will add names and numbers to the phone's own contacts, except for anyone set to Nothing. Any app with contacts access can read them, not only the dialer and WhatsApp. People still saved in Google or Samsung Contacts will appear there too.", "Share", { explain = false
        if (m.allowed(Manifest.permission.WRITE_CONTACTS) && m.allowed(Manifest.permission.READ_CONTACTS)) m.shareNames(true) else allow.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) }) { explain = false }
}

@Composable
private fun Colours(m: AppModel) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Look.MEDHA to "Medha", Look.PHONE to "My phone", Look.OWN to "My colour").filter { it.first != Look.PHONE || phoneHasColours }.forEach { (look, name) ->
            val p = paletteFor(look, m.hue, c.dark)
            val on = m.look == look
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(p.panel).border(if (on) 3.dp else 1.dp, if (on) c.primary else c.line, RoundedCornerShape(24.dp))
                .selectable(on, role = Role.RadioButton) { m.dress(look) }.padding(horizontal = 6.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) { listOf(p.primary, p.spark, p.people[3].fill).forEach { Box(Modifier.size(28.dp).clip(CircleShape).background(it).border(2.dp, p.panel, CircleShape)) } }
                Text(name, style = Type.small.copy(fontWeight = Type.strong.fontWeight), color = p.ink, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    if (m.look == Look.OWN) {
        var hue by remember { mutableFloatStateOf(m.hue) }
        val rainbow = remember { androidx.compose.ui.graphics.Brush.horizontalGradient((0..12).map { Color.hsl((it * 30f).coerceAtMost(359f), 0.6f, 0.55f) }) }
        Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(16.dp).clip(RoundedCornerShape(8.dp)).background(rainbow))
            Slider(hue, { hue = it; m.dress(Look.OWN, it, keep = false) }, Modifier.semantics { contentDescription = "Colour" }, valueRange = 0f..359f, onValueChangeFinished = { m.dress(Look.OWN, hue) },
                colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent))
        }
    }
    Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Mode.PHONE to "Like my phone", Mode.LIGHT to "Light", Mode.DARK to "Dark").forEach { (v, name) ->
            val on = m.mode == v
            Box(Modifier.clip(RoundedCornerShape(24.dp)).background(if (on) c.primary else c.panel).selectable(on, role = Role.RadioButton) { m.light(v) }.heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                Text(name, style = Type.small.copy(fontWeight = Type.strong.fontWeight), color = if (on) c.onPrimary else c.ink)
            }
        }
    }
}

@Composable
private fun Switch(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) { Text(title, style = Type.strong, color = c.ink); Text(detail, style = Type.small, color = c.soft) }
        androidx.compose.material3.Switch(on, null)
    }
}
