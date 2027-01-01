@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package com.adabala.parichayalu.ui

import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import com.adabala.parichayalu.data.AutoBackup
import com.adabala.parichayalu.data.Often
import java.time.*
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun AppUi(m: AppModel) {
    val c = LocalPalette.current
    BackHandler(m.stack.size > 1) { m.back() }
    val view = LocalView.current
    LaunchedEffect(c.dark) { (view.context as? android.app.Activity)?.window?.let { w -> androidx.core.view.WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !c.dark; isAppearanceLightNavigationBars = !c.dark } } }
    val tabbed = m.ready && !m.locked && m.everyone.isNotEmpty() && m.stack.last().let { it == Screen.Home || it is Screen.People || it == Screen.Organise || it == Screen.Calls }
    // the names tests find things by, so a new wording or a moved button doesn't break them
    Box(Modifier.fillMaxSize().background(c.ground).semantics { testTagsAsResourceId = true }) {
        if (m.locked) LockedScreen(m)
        else if (m.ready) androidx.compose.animation.SharedTransitionLayout { val shared = this
        // each screen keeps its place (how far it was scrolled, what was searched) until it is left by Back; the tabs always keep theirs
        fun top(x: Screen) = x == Screen.Home || x is Screen.People || x == Screen.Organise || x == Screen.Calls
        fun name(s: Screen) = when (s) { is Screen.Person -> "p" + s.id; is Screen.Edit -> "e" + s.contact.id + s.line; is Screen.Compare -> "c" + s.pair.ids; else -> s::class.java.name }
        fun spot(depth: Int, s: Screen) = if (top(s)) name(s) else "$depth " + name(s)
        val places = rememberSaveableStateHolder(); val kept = remember { HashSet<String>() }
        val alive = m.stack.mapIndexed { i, s -> spot(i + 1, s) }
        LaunchedEffect(alive) { val gone = kept.filter { it[0].isDigit() && it !in alive }; gone.forEach { places.removeState(it); kept -= it } }
        AnimatedContent(m.stack.size to m.stack.last(), contentKey = { name(it.second) },
            transitionSpec = { val (was, from) = initialState; val (now, to) = targetState
                fun zooms(x: Screen, y: Screen) = (x == Screen.Home || x is Screen.People) && y is Screen.Person
                if (top(from) && top(to)) fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                else if (zooms(from, to) || zooms(to, from)) fadeIn(tween(280)) togetherWith fadeOut(tween(200))
                // Back goes the other way, so it feels like going back
                else if (now < was) (fadeIn(tween(200)) + slideInHorizontally(tween(260)) { -it / 10 }) togetherWith (fadeOut(tween(120)) + slideOutHorizontally(tween(260)) { it / 10 })
                else (fadeIn(tween(200)) + slideInHorizontally(tween(260)) { it / 10 }) togetherWith fadeOut(tween(120)) }, label = "screen") { (depth, s) ->
            val spot = spot(depth, s); SideEffect { kept += spot }
            CompositionLocalProvider(LocalZoom provides (shared to this)) { places.SaveableStateProvider(spot) {
            when (s) {
                Screen.Home -> if (m.everyone.isEmpty()) BringScreen(m, first = true) else HomeScreen(m)
                is Screen.People -> PeopleScreen(m)
                is Screen.Person -> m.person(s.id)?.let { PersonScreen(m, it, s.noting, s.words) } ?: Gone(m)
                is Screen.Edit -> EditScreen(m, s.contact, s.isNew, s.photo, s.base, s.line)
                Screen.Bring -> BringScreen(m, first = false)
                Screen.Pick -> PickScreen(m)
                Screen.Same -> SameScreen(m)
                is Screen.Compare -> CompareScreen(m, s.pair)
                Screen.History -> HistoryScreen(m)
                Screen.Settings -> SettingsScreen(m)
                Screen.Organise -> OrganiseScreen(m)
                Screen.Log -> LogScreen(m)
                Screen.Default -> DefaultScreen(m)
                Screen.Arrivals -> ArrivalsScreen(m)
                is Screen.Qr -> m.person(s.id)?.let { QrScreen(m, it) } ?: LaunchedEffect(Unit) { m.back() }
                is Screen.Problems -> ProblemsScreen(m, s.list)
                is Screen.Preview -> PreviewScreen(m, s)
                Screen.Trash -> TrashScreen(m)
                Screen.Groups -> GroupsScreen(m)
                Screen.About -> AboutScreen(m)
                Screen.Demo -> DemoScreen(m)
                Screen.Tidy -> TidyScreen(m)
                Screen.Rules -> RulesScreen(m)
                is Screen.Rule -> RuleScreen(m, s.rule)
                Screen.Medha -> MedhaScreen(m)
                Screen.Readers -> ReadersScreen(m)
                Screen.Sync -> SyncScreen(m)
                is Screen.Outgoing -> OutgoingScreen(m, s)
                Screen.AddCall -> AddCallScreen(m)
                is Screen.Review -> ReviewScreen(m, s.plan)
                Screen.Fonts -> FontsScreen(m)
                Screen.Calls -> CallsScreen(m)
                is Screen.Speed -> SpeedScreen(m, s.key)
                is Screen.Clip -> ClipScreen(m, s)
                is Screen.Keypad -> KeypadScreen(m, s.number, s.asked)
                is Screen.Members -> MembersScreen(m, s.group)
            }
            } }
        }
        }
        val low = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(start = 12.dp, end = 12.dp, bottom = if (tabbed && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0) 92.dp else 12.dp)
        m.busy?.let { b -> Snackbar(low, action = { CircularProgressIndicator(Modifier.padding(end = 16.dp).size(22.dp), color = c.scheme.inversePrimary, strokeWidth = 3.dp) }) { Text(b) } }
        m.notice?.takeIf { m.busy == null }?.let { n ->
            LaunchedEffect(n) { kotlinx.coroutines.delay(if (n.action == null) 5000 else 9000); if (m.notice === n) m.notice = null }
            Snackbar(low.semantics { liveRegion = LiveRegionMode.Polite }, action = n.action?.let { a -> { TextButton({ m.notice = null; n.run() }, colors = ButtonDefaults.textButtonColors(contentColor = c.scheme.inversePrimary)) { Text(a) } } },
                dismissAction = { IconTap(Glyph.CLOSE, "Dismiss", { m.notice = null }) }) { Text(n.text) }
        }
        m.sealed?.let { PassphraseDialog("Open your backup", "Type the passphrase you chose when you made it.", confirm = false, action = "Restore", onDone = { m.restore(it) }) { m.sealed = null } }
        m.differing?.let { d -> AlertDialog({ m.differing = null }, title = { Text(if (d.count == 1) "1 person is different in this backup" else "${d.count} people are different in this backup") },
            text = { Text(d.names.joinToString(", ") + (if (d.count > d.names.size) " and ${d.count - d.names.size} more" else "") + (if (d.count == 1) " has" else " have") + " changed since it was made. Keep them as they are now, or go back to the backup's version? Anyone missing from your book is added either way.") },
            confirmButton = { TextButton({ d.answer(false) }) { Text("Keep mine") } }, dismissButton = { TextButton({ d.answer(true) }) { Text("Use the backup's") } }) }
        if (m.offered != null && m.differing == null) Ask("Bring back your settings too?", "This backup also remembers who is on Home, your rules, ringtones, speed dial, replies and colours. They replace the ones you have now.", "Bring back", m::takeOffered) { m.offered = null }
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
fun PassphraseDialog(title: String, text: String, confirm: Boolean, action: String, words: () -> List<String> = { emptyList() }, onDone: (String) -> Unit, onClose: () -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var show by remember { mutableStateOf(false) }
    val problem = when { a.isEmpty() || !confirm -> null; Backup.weak(a) != null -> Backup.weak(a); b.isNotEmpty() && a != b -> "The two don't match yet"; else -> null }
    val ok = if (confirm) Backup.weak(a) == null && a == b else a.isNotEmpty()
    val hide = if (show) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation()
    AlertDialog(onDismissRequest = onClose, title = { Text(title) }, confirmButton = { TextButton({ onDone(a) }, enabled = ok) { Text(action) } }, dismissButton = { TextButton(onClose) { Text("Cancel") } }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text)
            OutlinedTextField(a, { a = it }, label = { Text("Passphrase") }, visualTransformation = hide, singleLine = !show, maxLines = 3, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (confirm) OutlinedTextField(b, { b = it }, label = { Text("Same again") }, visualTransformation = hide, singleLine = !show, maxLines = 3, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (problem != null) Text(problem, style = Type.small)
            Row { TextButton({ show = !show }) { Text(if (show) "Hide" else "Show") }; if (confirm) TextButton({ a = Backup.suggest(words()); b = ""; show = true }) { Text("Suggest six words") } }
            if (confirm && show && a.count { it == ' ' } == 5) Text("Write them down now, then type them again above. Nobody can bring them back for you.", style = Type.small)
        }
    })
}

@Composable
private fun ProblemsScreen(m: AppModel, list: List<ImportProblem>) = Scaffold(topBar = { TopBar("${list.size} ${if (list.size == 1) "thing" else "things"} to check", m::back) { Link("Log", { m.go(Screen.Log) }) } }) { pad ->
    LazyColumn(Modifier.padding(pad).fillMaxSize()) {
        itemsIndexed(list) { _, p -> ListItem({ Text(if (p.raw.length < 60) p.raw else p.reason) }, overlineContent = { Text(if (p.skipped) "Not added" else "Added") }, supportingContent = { Text(if (p.raw.length < 60) p.reason else p.raw.take(160), maxLines = 3, overflow = TextOverflow.Ellipsis) }) }
    }
}

@Composable
fun Go(title: String, detail: String, glyph: Glyph, onClick: () -> Unit, badge: Int = 0) = ListItem({ Text(title) }, Modifier.clickable(role = Role.Button, onClick = onClick), supportingContent = { Text(detail) }, leadingContent = { Mark(glyph, Rainbow[glyph.ordinal * 3 % Rainbow.size].fill) },
    trailingContent = if (badge > 0) ({ Badge { Text("$badge") } }) else null, colors = Clear)

/** Everything about the book as a whole: tidying, safety, and moving people in and out. */
@Composable
private fun OrganiseScreen(m: AppModel) {
    val c = LocalPalette.current
    var passphrase by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    var autoAsking by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val p = m.folderPass; m.folderPass = null
        if (uri != null) { if (p != null) m.autoBackUp(uri, p) else m.notice = Notice("Android closed the app while you were choosing. Please try again.") }
    }
    val another = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(m::moveBackups) }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> val p = passphrase; passphrase = null
        if (uri != null) { if (p != null) m.backUp(uri, p) else m.notice = Notice("The backup was interrupted. Please start it again.") }
    }
    val exports = Export.entries.associateWith { k -> rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(k.mime)) { it?.let { uri -> m.export(uri, k) } } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::openFile) }
    Tabs(m, Screen.Organise, top = { TopBar("Organise", null, clear = true) { IconTap(Glyph.GEAR, "Settings", { m.go(Screen.Settings) }) } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Section("You") {
                val me = m.person(m.me)
                Go("My card", if (me == null) "Open yourself in People, then choose \"This is me\" from the menu" else "Show a QR code others can scan", Glyph.PERSON, { if (me == null) m.tab(Screen.People()) else m.go(Screen.Qr(me.id)) })
            }
            Section("People") {
                Go("Groups", if (m.groups.isEmpty()) "Family, colleagues, neighbours, or any you like" else if (m.groups.size == 1) m.groups[0] else "${m.groups.size}, such as ${m.groups[0]} and ${m.groups[1]}", Glyph.TAG, { m.go(Screen.Groups) })
                if (m.archive.isNotEmpty()) Go("Archived", if (m.archive.size == 1) "1 person kept for reference" else "${m.archive.size} people kept for reference", Glyph.HISTORY, { m.tab(Screen.People(group = ARCHIVED)) })
            }
            Section("Tidy up") {
                Go("Tidy my contacts", if (m.untidy.isEmpty()) "Nothing to put right" else "Fix many at once, and see each change first", Glyph.SPARK, { m.go(Screen.Tidy) }, m.untidy.size)
                Go("Rules", "Move, replace, empty or fill in for everyone who fits", Glyph.FILTER, { m.go(Screen.Rules) })
                Go("Doubles and shared numbers", if (m.doubles == 0) "None found" else "Join doubles, and sort out numbers that several people have", Glyph.CROWD, { m.go(Screen.Same) }, m.doubles)
                Go("History and undo", "Undo one change, or go back to any point", Glyph.HISTORY, { m.go(Screen.History) })
                Go("Trash", "People you deleted, for a year", Glyph.DELETE, { m.go(Screen.Trash) })
            }
            Section("Other apps") { Go("Sync", m.syncedAt?.let { "Last synced ${whenCalled(it)}" } ?: "Swap people with WhatsApp, Google, Outlook and others", Glyph.TURN, { m.go(Screen.Sync) }) }
            Section("Backup") {
                Text(m.lastBackup?.let { "Last backup: ${niceDate(it)}" } ?: "No backup yet. If you lose this phone or uninstall the app, the book is gone.", style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Text("People, groups, rules and settings go into it. Only your passphrase opens it, and nobody can reset it.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp))
                HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = c.line)
                Toggle("Back up by itself", when {
                    m.autoFailing -> "The last one didn't work. It tries again every few hours. If the folder is gone, choose another below."
                    m.autoOn -> m.autoLast?.let { "Last one: ${niceDate(it.toString())}." } ?: "The first one is on its way."
                    else -> "Saves an encrypted copy to a folder you choose. You also choose how often, and how many to keep."
                }, m.autoOn) { on -> if (on) autoAsking = true else m.stopAutoBackUp() }
                if (m.autoOn) {
                    LaunchedEffect(Unit) { m.findPlace() }
                    Go("Folder", m.autoPlace?.first ?: "The folder you chose", Glyph.PLACE, { another.launch(null) })
                    Pick("How often", if (m.autoOften == Often.CHANGES) "About 15 minutes after you change something" else "Only if something has changed", m.autoOften.title, Often.entries.map { it.title }) { m.backUpEvery(Often.entries[it]) }
                    Pick("Copies to keep", "Older ones go when the next backup is made", "${m.autoKeep}", AutoBackup.CHOICES.map { "$it" }) { m.keepBackups(AutoBackup.CHOICES[it]) }
                    if (m.autoPlace?.second == true) Text("This folder is on the phone itself, so a lost phone takes the backups with it. Choose a folder that syncs elsewhere, or copy a backup off the phone now and then.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Back up now", { asking = true }, Modifier.weight(1.3f), enabled = m.people.isNotEmpty()); Pill("Restore", { open.launch(arrayOf("*/*")) }, Modifier.weight(1f), solid = false) }
                if (m.people.isNotEmpty()) { val at = LocalContext.current; Go("Send a copy to the cloud", if (m.autoOn) "Dropbox, Drive or any other app. It's encrypted with your automatic backup passphrase." else "Dropbox, Drive or any other app. It's encrypted first.", Glyph.OUT, { if (m.autoOn) m.sendBackup(at, null) else sending = true }) }
            }
            Section("Edit in Excel") {
                Go("Save an Excel file", "Everyone, one row each. Edit it on a computer or here.", Glyph.GRID, { exports.getValue(Export.EXCEL).launch(Export.EXCEL.file) })
                Go("Bring back an edited Excel file", "You'll see every change before it happens", Glyph.CHECK, { open.launch(arrayOf(Export.EXCEL.mime, "application/octet-stream", "application/zip")) })
                Go("Open a backup on a computer", "Saves a page that opens your encrypted backup in a browser", Glyph.LOCK, { exports.getValue(Export.OPENER).launch(Export.OPENER.file) })
                Text("The Excel file isn't encrypted. Delete it when you're done.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            Section("Move people") {
                Go("Bring people in", "From this phone, Google, Outlook or Samsung", Glyph.ADD, { m.go(Screen.Bring) })
                Text("Save everyone to a file", style = Type.body, color = c.ink, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
                Text("These files aren't encrypted, and they include private people and notes. Delete them when you're done.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp))
                Text("Names, numbers, addresses, work, groups and notes carry over to other apps. Reminders, past companies, ringtones and who you call by WhatsApp only mean something here.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(Export.VCARD to "vCard", Export.GOOGLE to "Google", Export.OUTLOOK to "Outlook").forEach { (k, name) -> AssistChip({ exports.getValue(k).launch(k.file) }, { Text(name) }) } }
            }
        }
    }
    val ctx = LocalContext.current
    if (sending) PassphraseDialog("Choose a passphrase", "You'll need it to open this copy. Write it down somewhere other than where the copy goes.", confirm = true, action = "Next", { m.words }, { p -> sending = false; m.sendBackup(ctx, p) }) { sending = false }
    if (autoAsking) PassphraseDialog("Choose a passphrase", "It opens every automatic backup. Write it down somewhere safe, away from this phone. Next, choose a folder. One that syncs elsewhere protects you if the phone is lost.", confirm = true, action = "Next", { m.words }, { p -> autoAsking = false; m.folderPass = p; folder.launch(android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")) }) { autoAsking = false }
    if (asking) PassphraseDialog("Choose a passphrase", "You'll need it to open this backup. Write it down somewhere safe.", confirm = true, action = "Next", { m.words }, { p -> asking = false; passphrase = p; saveBackup.launch("Parichayalu-${LocalDate.now()}.prchbk") }) { asking = false }
}

@Composable
private fun SettingsScreen(m: AppModel) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var explain by remember { mutableStateOf(false) }
    var replying by remember { mutableStateOf(false) }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) m.shareNames(true) else m.notice = Notice("Sharing needs that permission to add names to the phone") }
    Scaffold(topBar = { TopBar("Settings", m::back) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Section("Look") {
                Go("Colours and font", "Now in ${Letters.now.title}", Glyph.PAINT, { m.go(Screen.Fonts) })
                Go("People on Home", "Choose who has a tile. Hold a tile on Home to move it.", Glyph.STAR, { m.go(Screen.Members(HOME)) })
                val looks = listOf(3 to "Big tiles", 4 to "Small tiles")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { looks.forEachIndexed { i, (n, name) -> SegmentedButton(m.across == n, { m.layOut(n) }, SegmentedButtonDefaults.itemShape(i, looks.size), icon = {}) { Snug(name) } } }
                Toggle("Telugu letters", "Show అ instead of A for people without a photo.", m.teluguLetters, m::setTelugu)
            }
            Section("Calls") {
                Go("My contacts and phone app", "Use Parichayalu for contacts, calls or both", Glyph.CHECK, { m.go(Screen.Default) })
                if (m.phoneApp) {
                Go("Speed dial", "Hold a key to call someone", Glyph.KEYS, { m.go(Screen.Speed()) })
                Go("Decline messages", m.replies.first(), Glyph.CHAT, { replying = true })
                Go("SIMs, forwarding and waiting", "Android's own call settings", Glyph.GEAR, { runCatching { ctx.startActivity(Intent(android.telecom.TelecomManager.ACTION_SHOW_CALL_SETTINGS)) }.onFailure { m.notice = Notice("This phone keeps those in its own dialer") } })
                }
                if (m.phoneApp) Pick("Notes on calls", "Others may see your screen. On a locked phone they never show.", m.callNotes.title, com.adabala.parichayalu.calls.CallNotes.entries.map { it.title }) { m.showNotes(com.adabala.parichayalu.calls.CallNotes.entries[it]) }
                Pick("Where you live", "Numbers without a country code belong here", m.home.name, Countries.all.map { it.name }) { i -> m.liveIn(Countries.all[i]) }
                val ways = Way.entries.filter { m.hasApp(it) }
                Pick("Call people abroad by", if (ways.size == 1) "WhatsApp, Telegram, Signal and Meet appear here when they're on this phone" else "For numbers from other countries. You can choose for each person too.", (m.whenAbroad.takeIf { it in ways } ?: Way.PHONE).title, ways.map { it.title }) { i -> m.callAbroad(ways[i]) }
            }
            Section("Help from Medha") { Go("Medha", m.medhaState.text, Glyph.SPARK, { m.go(Screen.Medha) }); Toggle("In the morning", "At about 9, only on days with a birthday or something you asked to be reminded of.", m.mornings, m::remindInMornings) }
            Section("Privacy and other apps") {
                Toggle("Lock with fingerprint or PIN", "Asks when you open the app, or come back after a minute. Also hides it from the recent apps view.", m.lockOn) { on ->
                    if (!on) m.setLock(false) else if (ctx.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure) m.setLock(true) else m.notice = Notice("Set a screen lock on this phone first")
                }
                Toggle("Share names with other apps", if (m.sharing) "${m.sharedCount ?: "Your"} people can be seen by the dialer, WhatsApp and any app with contacts access." else "Off. Other apps can't see anyone in this book.", m.sharing) { on -> if (on) explain = true else m.shareNames(false) }
                Go("Who can see contacts", "The apps on this phone that may read them", Glyph.PERSON, { m.go(Screen.Readers) })
            }
            Section("Help") {
                Go("About and tips", "What the app does, how it's built, and a short demo", Glyph.INFO, { m.go(Screen.About) })
                Go("Problem log", "Read or send it if something goes wrong", Glyph.LIST, { m.go(Screen.Log) })
            }
            Text("Parichayalu can only connect to this phone itself, for Medha. Every other address is refused. If you choose to update an account in Sync, such as Google, that account's own app sends the change on. Free software under GPL-3.0.", style = Type.small, color = c.soft, modifier = Modifier.padding(16.dp))
        }
    }
    if (replying) {
        val lines = remember { mutableStateListOf<String>().apply { addAll(m.replies); while (size < 4) add("") } }
        AlertDialog({ replying = false }, title = { Text("Decline messages") }, confirmButton = { TextButton({ m.keepReplies(lines); replying = false }) { Text("Save") } }, dismissButton = { TextButton({ replying = false }) { Text("Cancel") } },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { lines.forEachIndexed { i, t -> Field("Message ${i + 1}", t, { lines[i] = it }, caps = KeyboardCapitalization.Sentences) } } })
    }
    if (explain) Ask("Share names with other apps?", "Parichayalu will add names and numbers to the phone's own contacts, except for anyone set to Nothing. Where Google or another app also knows someone, the name from this book is shown. Any app with contacts access can read them, not only the dialer and WhatsApp. People still saved in Google or Samsung Contacts will appear there too.", "Share", { explain = false
        if (m.allowed(Manifest.permission.WRITE_CONTACTS) && m.allowed(Manifest.permission.READ_CONTACTS)) m.shareNames(true) else allow.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) }) { explain = false }
}

@Composable
private fun DefaultScreen(m: AppModel) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var look by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { look++; onPauseOrDispose { } } // check again after a visit to Settings
    Scaffold(topBar = { TopBar("Contacts and phone app", m::back) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Text("Android has no single switch for this, so each job is set on its own.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp))
            Section("Names on calls and in WhatsApp") {
                ListItem({ Text(if (m.sharing) "On" else "Off") }, supportingContent = { Text(if (m.sharing) "The dialer, WhatsApp and the car can show the people you share." else "Calls show only the people in the phone's own contacts.") },
                    trailingContent = { if (m.sharing) Icon(Glyph.CHECK.icon, "Done", tint = c.primary) else Pill("Turn on", { m.go(Screen.Settings) }) }, colors = Clear)
            }
            PhoneApp(m)
            key(look) {
                AppModel.Task.entries.forEach { job ->
                    val now = remember(look) { m.handler(job) }
                    Section(job.title) {
                        ListItem({ Text(when (now) { ctx.packageName -> "Parichayalu"; null -> "Android asks each time"; else -> m.appName(now) }) }, supportingContent = { Text(job.detail) },
                            trailingContent = if (now == ctx.packageName) ({ Icon(Glyph.CHECK.icon, "Done", tint = c.primary) }) else null, colors = Clear)
                        if (now == null) {
                            Text("Tap Choose, pick Parichayalu, then Always.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp))
                            Pill("Choose", { runCatching { ctx.startActivity(m.intentFor(job)) }.onFailure { m.notice = Notice("No app on this phone can do that") } }, Modifier.padding(16.dp))
                        } else if (now != ctx.packageName) {
                            Text("Open its settings and look for \"Set as default\", then \"Clear defaults\". Then come back here. Some phones don't allow this for their own app.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp))
                            Pill("Open ${m.appName(now)} settings", { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", now, null))) } }, Modifier.padding(16.dp), solid = false)
                        }
                    }
                }
            }
            if (!m.phoneApp) Section("The dialer") { Text("The Contacts tab inside your phone's own dialer can't be replaced. It does show everyone you share from here.", style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        }
    }
}

/** Turning the phone app part on, and off again. */
@Composable
private fun PhoneApp(m: AppModel) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    if (!remember { com.adabala.parichayalu.calls.Line.possible(ctx) }) return
    var refused by remember { mutableStateOf(false) }
    val bell = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        m.checkPhoneApp(); refused = !m.phoneApp
        if (m.phoneApp && android.os.Build.VERSION.SDK_INT >= 33 && !m.allowed(Manifest.permission.POST_NOTIFICATIONS)) bell.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    fun visit(i: Intent) { runCatching { ctx.startActivity(i) } }
    Section("Phone calls") {
        if (m.phoneApp) {
            ListItem({ Text("Parichayalu is your phone app") }, supportingContent = { Text("It rings, shows who is calling and keeps your recent calls. Emergency calls still use the dialer that came with the phone.") }, trailingContent = { Icon(Glyph.CHECK.icon, "Done", tint = c.primary) }, colors = Clear)
            val fix = com.adabala.parichayalu.calls.Line.fullScreenFix(ctx)
            if (fix != null) Go("Show calls on the lock screen", "Android needs your permission for this. Tap to allow it.", Glyph.LOCK, { visit(fix) })
            Go("Blocked numbers", "Android's own list", Glyph.CLOSE, { runCatching { visit(ctx.getSystemService(android.telecom.TelecomManager::class.java).createManageBlockedNumbersIntent()) } })
            Go("Go back to the phone's own dialer", "Opens default apps. Choose the other one under Phone app.", Glyph.BACK, { visit(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) })
        } else {
            Text("Parichayalu can be your phone app too, with its own keypad, call screen and recent calls. You can switch back at any time.", style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Pill("Make it my phone app", { runCatching { ask.launch(com.adabala.parichayalu.calls.Line.request(ctx)) }.onFailure { refused = true } }, Modifier.padding(16.dp))
            // Android stops apps installed from a file at first, and only the person can allow it
            if (refused || android.os.Build.VERSION.SDK_INT >= 35) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.line)
                Text("If Android says \"App was denied access\"", style = Type.strong, color = if (refused) c.scheme.error else c.ink, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
                listOf("Close that message, then tap Open App info below.", "Tap the three dots at the top, then \"Allow restricted settings\". On some Samsung phones it's a line at the bottom of the page.", "Come back here and tap Make it my phone app again.").forEachIndexed { i, t ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { Text("${i + 1}", style = Type.strong, color = c.primary, modifier = Modifier.width(24.dp)); Text(t, style = Type.body, color = c.soft) }
                }
                Text("The line appears only after Android has blocked it once.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Pill("Open App info", { visit(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) }, Modifier.padding(16.dp), solid = false)
            }
        }
    }
}

/** What an edited Excel file would do, before it does it. */
@Composable
private fun ReviewScreen(m: AppModel, plan: SheetPlan) {
    val c = LocalPalette.current
    var remove by remember { mutableStateOf(false) }
    val any = plan.edits.isNotEmpty() || plan.added.isNotEmpty() || remove
    Scaffold(topBar = { TopBar("Changes from Excel", m::back, close = true) { Button({ m.apply(plan, remove) }, Modifier.padding(end = 8.dp), enabled = any) { Text("Apply") } } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { Text(listOf("${plan.edits.size} changed", "${plan.added.size} new").joinToString(", ") + ". You can undo it all in one step.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            if (plan.missing.isNotEmpty()) item { Panel(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Toggle(if (plan.missing.size == 1) "Also delete ${plan.missing[0].label}" else "Also delete ${plan.missing.size} people", "Their rows aren't in the file any more: " + plan.missing.take(4).joinToString(", ") { it.label } + (if (plan.missing.size > 4) " and others" else ""), remove) { remove = it } } }
            items(plan.problems) { p -> ListItem({ Text(p) }, overlineContent = { Text("Left out") }, colors = Clear) }
            items(plan.added) { p -> ListItem({ Text(p.label) }, overlineContent = { Text("New") }, supportingContent = { Text((p.phones.map { it.value } + p.company + p.jobTitle).filter { it.isNotEmpty() }.joinToString(", ")) }, leadingContent = { Face(p, 44.dp, m.teluguLetters) }, colors = Clear) }
            items(plan.edits) { e -> ListItem({ Text(e.after.label) }, supportingContent = { Text(e.what.joinToString("\n")) }, leadingContent = { Face(e.after, 44.dp, m.teluguLetters) }, colors = Clear) }
        }
    }
}

@Composable
private fun FontsScreen(m: AppModel) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    Scaffold(topBar = { TopBar("Colours and font", m::back) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Section("Colours") { Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Colours(m) } }
            Text("Font", style = Type.strong, color = c.primary, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
            Lettering.entries.forEach { l ->
                val on = Letters.now == l; val f = remember(l) { Letters.family(l) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(if (on) c.scheme.secondaryContainer else c.scheme.surfaceContainer).selectable(on, role = Role.RadioButton) { Letters.choose(ctx, l) }.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(l.title, style = Type.head.copy(fontFamily = f), color = c.ink, modifier = Modifier.weight(1f)); if (on) Icon(Glyph.CHECK.icon, "In use", tint = c.primary) }
                    Text("Meera Nair, లక్ష్మి, 98480 00005", style = Type.body.copy(fontFamily = f), color = c.ink, modifier = Modifier.padding(top = 6.dp))
                    Text(l.note, style = Type.small.copy(fontFamily = f), color = c.soft, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Text("The Google fonts are part of the app, so nothing is downloaded. They are free under the SIL Open Font License.", style = Type.small, color = c.soft, modifier = Modifier.padding(8.dp))
        }
    }
}

@Composable
private fun ArrivalsScreen(m: AppModel) = Scaffold(topBar = { TopBar("New on your phone", m::back) { if (m.arrivals.size > 1) Link("Add all", { m.settle(m.arrivals, bringIn = true) }) } }) { pad ->
    LazyColumn(Modifier.padding(pad).fillMaxSize()) {
        item { Text("Other apps saved these to the phone's own contacts. They stay there either way.", style = Type.body, color = LocalPalette.current.soft, modifier = Modifier.padding(16.dp)) }
        items(m.arrivals, key = { it.bookId }) { p -> ListItem({ Text(p.name.ifEmpty { "No name" }) }, trailingContent = { Row { Link("Skip", { m.settle(listOf(p), bringIn = false) }); Pill("Add", { m.settle(listOf(p), bringIn = true) }, enabled = m.busy == null) } }) }
        if (m.arrivals.isEmpty()) item { Text("Nobody new.", style = Type.body, modifier = Modifier.padding(16.dp)) }
    }
}

/** A contact card as a QR code. Any phone's camera can read it. Null if the details don't fit. */
fun qrFor(p: Contact): com.google.zxing.common.BitMatrix? {
    val card = p.card().copy(photo = null)
    for (c in listOf(card, card.copy(addresses = emptyList(), websites = emptyList(), departments = emptyList()), Contact(name = p.name, displayName = p.displayName, phones = p.phones.take(3)))) {
        val text = VCard.write(listOf(c)).replace("\r\n ", "")
        if (text.toByteArray().size > 900) continue
        return com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, mapOf(com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8", com.google.zxing.EncodeHintType.MARGIN to 0,
            com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M))
    }
    return null
}

@Composable
private fun QrScreen(m: AppModel, p: Contact) = Scaffold(topBar = { TopBar(if (m.me == p.id) "My card" else p.label, m::back) }) { pad ->
    val c = LocalPalette.current
    val code = remember(p) { runCatching { qrFor(p) }.getOrNull() }
    Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Face(p, 72.dp, m.teluguLetters); Text(p.label, style = Type.title, color = c.ink, textAlign = TextAlign.Center)
        if (code == null) Text("There is too much here for a QR code. Use Share instead.", style = Type.body, color = c.soft)
        else Canvas(Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.extraLarge).background(Color.White).padding(24.dp).semantics { contentDescription = "QR code for ${p.label}" }) {
            val step = size.width / code.width
            for (y in 0 until code.height) for (x in 0 until code.width) if (code[x, y]) drawRect(Color.Black, androidx.compose.ui.geometry.Offset(x * step, y * step), androidx.compose.ui.geometry.Size(step + 0.6f, step + 0.6f))
        }
        Text("Scan with any phone's camera to save this contact. It holds only ways to reach them. Your notes, links and groups are not in it.", style = Type.small, color = c.soft, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LogScreen(m: AppModel) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(com.adabala.parichayalu.data.Trail.read()) }
    Scaffold(topBar = { TopBar("Problem log", m::back) {
        IconTap(Glyph.SHARE, "Send the log", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.takeLast(60_000)), null)) })
        IconTap(Glyph.DELETE, "Clear the log", { com.adabala.parichayalu.data.Trail.clear(); text = "" })
    } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState(), reverseScrolling = true).padding(16.dp)) {
            Text("It never holds names, numbers or notes. It does name this phone's model, and the kinds of account your contacts came from.", style = Type.small, color = c.soft)
            androidx.compose.foundation.text.selection.SelectionContainer { Text(text.ifEmpty { "Nothing logged yet." }, style = Type.small, color = c.ink, modifier = Modifier.padding(top = 12.dp)) }
        }
    }
}

@Composable
fun Toggle(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) =
    ListItem({ Text(title) }, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange), supportingContent = { Text(detail) }, trailingContent = { Switch(on, null) }, colors = Clear)

@Composable
private fun Colours(m: AppModel) {
    val c = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Look.MEDHA to "Medha", Look.PHONE to "My phone", Look.OWN to "My colour").filter { it.first != Look.PHONE || phoneHasColours }.forEach { (look, name) ->
            val p = schemeFor(look, m.hue, c.dark)
            val on = m.look == look
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.large).background(p.surface).border(if (on) 3.dp else 1.dp, if (on) c.primary else c.line, MaterialTheme.shapes.large)
                .selectable(on, role = Role.RadioButton) { m.dress(look) }.padding(horizontal = 4.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) { listOf(p.primary, p.inversePrimary, p.tertiaryContainer).forEach { Box(Modifier.size(28.dp).clip(CircleShape).background(it).border(2.dp, p.surface, CircleShape)) } }
                Text(name, style = Type.label, color = p.onSurface, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    if (m.look == Look.OWN) {
        var hue by remember { mutableFloatStateOf(m.hue) }
        val rainbow = remember { androidx.compose.ui.graphics.Brush.horizontalGradient((0..12).map { Color.hsl((it * 30f).coerceAtMost(359f), 0.6f, 0.55f) }) }
        Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(16.dp).clip(CircleShape).background(rainbow))
            Slider(hue, { hue = it; m.dress(Look.OWN, it, keep = false) }, Modifier.semantics { contentDescription = "Colour" }, valueRange = 0f..359f, onValueChangeFinished = { m.dress(Look.OWN, hue) },
                colors = SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent))
        }
    }
    val modes = listOf(Mode.PHONE to "Automatic", Mode.LIGHT to "Light", Mode.DARK to "Dark")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 16.dp)) { modes.forEachIndexed { i, (v, name) -> SegmentedButton(m.mode == v, { m.light(v) }, SegmentedButtonDefaults.itemShape(i, modes.size), icon = {}) { Snug(name) } } }
}

/** Every group, how many are in it, and a way to make one. Renaming and the rest are inside each group. */
@Composable
private fun GroupsScreen(m: AppModel) {
    val c = LocalPalette.current; var naming by remember { mutableStateOf(false) }
    val counts = remember(m.people) { m.people.flatMap { it.groups }.groupingBy { it }.eachCount() }
    Scaffold(topBar = { TopBar("Groups", m::back) { IconTap(Glyph.ADD, "New group", { naming = true }, tint = c.primary) } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (m.groups.isEmpty()) item { Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { Text("Groups keep people together: Family, a team, a street. Someone can be in several.", style = Type.body, color = c.soft); Pill("New group", { naming = true }) } }
            items(m.groups, key = { it }) { g -> val n = counts[g] ?: 0
                ListItem({ Text(g, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button) { m.tab(Screen.People(group = g)) }, supportingContent = { Text(if (n == 1) "1 person" else "$n people") }, leadingContent = { Mark(Glyph.TAG, c.hue(g), 44.dp) }, colors = Clear)
            }
        }
    }
    if (naming) NewGroupDialog(m) { naming = false }
}
