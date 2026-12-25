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
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun AppUi(m: AppModel) {
    val c = LocalPalette.current
    BackHandler(m.stack.size > 1) { m.back() }
    val view = LocalView.current
    LaunchedEffect(c.dark) { (view.context as? android.app.Activity)?.window?.let { w -> androidx.core.view.WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !c.dark; isAppearanceLightNavigationBars = !c.dark } } }
    val tabbed = m.ready && !m.locked && m.people.isNotEmpty() && m.stack.last().let { it == Screen.Home || it is Screen.People || it == Screen.Organise || it == Screen.Calls }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val open = drawer.currentValue == DrawerValue.Open || drawer.targetValue == DrawerValue.Open
    fun shutMenu() { scope.launch { drawer.close() } }
    BackHandler(open) { shutMenu() }
    ModalNavigationDrawer({ SideMenu(m, if (open) Modifier else Modifier.clearAndSetSemantics { }, ::shutMenu) }, drawerState = drawer, gesturesEnabled = tabbed || open) {
    CompositionLocalProvider(LocalMenu provides { scope.launch { drawer.open() } }) {
    Box(Modifier.fillMaxSize().background(c.ground)) {
        if (m.locked) LockedScreen(m)
        else if (m.ready) androidx.compose.animation.SharedTransitionLayout { val shared = this
        AnimatedContent(m.stack.last(), contentKey = { s -> when (s) { is Screen.Person -> "p" + s.id; is Screen.Compare -> "c" + s.pair.ids; else -> s::class } },
            transitionSpec = { fun top(x: Screen) = x == Screen.Home || x is Screen.People || x == Screen.Organise || x == Screen.Calls
                fun zooms(x: Screen, y: Screen) = (x == Screen.Home || x is Screen.People) && y is Screen.Person
                if (top(initialState) && top(targetState)) fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                else if (zooms(initialState, targetState) || zooms(targetState, initialState)) fadeIn(tween(280)) togetherWith fadeOut(tween(200))
                else (fadeIn(tween(200)) + slideInHorizontally(tween(260)) { it / 10 }) togetherWith fadeOut(tween(120)) }, label = "screen") { s ->
            CompositionLocalProvider(LocalZoom provides (shared to this)) {
            when (s) {
                Screen.Home -> if (m.people.isEmpty()) BringScreen(m, first = true) else HomeScreen(m)
                is Screen.People -> PeopleScreen(m, s.focus, s.group)
                is Screen.Person -> m.person(s.id)?.let { PersonScreen(m, it, s.noting) } ?: Gone(m)
                is Screen.Edit -> EditScreen(m, s.contact, s.isNew, s.photo)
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
                Screen.Arrange -> ArrangeScreen(m)
                is Screen.Review -> ReviewScreen(m, s.plan)
                Screen.Fonts -> FontsScreen(m)
                Screen.Calls -> CallsScreen(m)
                is Screen.Speed -> SpeedScreen(m, s.key)
                is Screen.Clip -> ClipScreen(m, s)
                is Screen.Keypad -> KeypadScreen(m, s.number, s.asked)
                is Screen.Members -> MembersScreen(m, s.group)
            }
            }
        }
        }
        val low = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(start = 12.dp, end = 12.dp, bottom = if (tabbed) 92.dp else 12.dp)
        m.busy?.let { b -> Snackbar(low, action = { CircularProgressIndicator(Modifier.padding(end = 16.dp).size(22.dp), color = c.scheme.inversePrimary, strokeWidth = 3.dp) }) { Text(b) } }
        m.notice?.takeIf { m.busy == null }?.let { n ->
            LaunchedEffect(n) { kotlinx.coroutines.delay(if (n.action == null) 5000 else 9000); if (m.notice === n) m.notice = null }
            Snackbar(low.semantics { liveRegion = LiveRegionMode.Polite }, action = n.action?.let { a -> { TextButton({ m.notice = null; n.run() }, colors = ButtonDefaults.textButtonColors(contentColor = c.scheme.inversePrimary)) { Text(a) } } },
                dismissAction = { IconTap(Glyph.CLOSE, "Dismiss", { m.notice = null }) }) { Text(n.text) }
        }
        m.sealed?.let { PassphraseDialog("Open your backup", "Type the passphrase you chose when you made it.", confirm = false, action = "Restore", { m.restore(it) }) { m.sealed = null } }
    }
    }
    }
}

/** Everyone, each group, and the rest of the app, one swipe from the left. */
@Composable
private fun SideMenu(m: AppModel, modifier: Modifier, close: () -> Unit) {
    val c = LocalPalette.current
    var naming by remember { mutableStateOf(false) }
    val counts = remember(m.people) { m.people.flatMap { it.groups }.groupingBy { it }.eachCount() }
    val here = m.stack.last()
    @Composable fun Item(glyph: Glyph, text: String, on: Boolean = false, badge: Int? = null, run: () -> Unit) =
        NavigationDrawerItem({ Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) }, on, { close(); run() }, Modifier.padding(horizontal = 12.dp).height(52.dp), { Icon(glyph.icon, null) }, badge?.let { b -> { Text("$b") } }, colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent))
    ModalDrawerSheet(modifier.widthIn(max = 320.dp), drawerContainerColor = c.scheme.surfaceContainerLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Row(Modifier.padding(start = 24.dp, top = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ic_back), null, Modifier.fillMaxSize()); Image(painterResource(R.drawable.ic_front), null, Modifier.requiredSize(66.dp)) }
                Column(Modifier.padding(start = 14.dp)) { Text("పరిచయాలు", style = Type.head, color = c.ink); Text(if (m.people.size == 1) "1 person" else "${m.people.size} people", style = Type.small, color = c.soft) }
            }
            Item(Glyph.CROWD, "Everyone", here == Screen.People(group = EVERYONE)) { m.tab(Screen.People(group = EVERYONE)) }
            Item(Glyph.STAR, "People on Home") { m.home(); m.go(if (m.across == 0) Screen.Arrange else Screen.Members(HOME)) }
            Text("Groups", style = Type.label, color = c.soft, modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 4.dp))
            m.groups.forEach { g -> Item(Glyph.TAG, g, (here as? Screen.People)?.group == g, counts[g] ?: 0) { m.tab(Screen.People(group = g)) } }
            NavigationDrawerItem({ Text("New group") }, false, { naming = true }, Modifier.padding(horizontal = 12.dp).height(52.dp), { Icon(Glyph.ADD.icon, null) }, colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent))
            HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 12.dp), color = c.line)
            m.person(m.me)?.let { me -> Item(Glyph.PERSON, "My card") { m.go(Screen.Qr(me.id)) } }
            Item(Glyph.HISTORY, "History and undo") { m.go(Screen.History) }
            Item(Glyph.CHECK, "My contacts and phone app") { m.go(Screen.Default) }
            Item(Glyph.GEAR, "Settings") { m.go(Screen.Settings) }
        }
    }
    if (naming) NewGroupDialog(m) { naming = false; close() }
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
private fun SameScreen(m: AppModel) = Scaffold(topBar = { TopBar("Same person?", m::back) }) { pad ->
    LazyColumn(Modifier.padding(pad).fillMaxSize()) {
        items(m.duplicates, key = { it.ids.joinToString() }) { d ->
            val people = d.ids.mapNotNull(m::person)
            if (people.size > 1) ListItem({ Text(people.map { it.label }.distinct().joinToString(" and "), maxLines = 2, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button) { m.go(Screen.Compare(d)) },
                supportingContent = { Text(if (people.size > 2) "${d.reason}, ${people.size} entries" else d.reason) },
                leadingContent = { Box(Modifier.width(68.dp)) { Face(people[1], 44.dp, m.teluguLetters, Modifier.offset(x = 24.dp)); Face(people[0], 44.dp, m.teluguLetters) } })
        }
        if (m.duplicates.isEmpty()) item { Text("No doubles left.", style = Type.body, modifier = Modifier.padding(16.dp)) }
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
        TopBar("Is this the same person?", m::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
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
            Link("They're different people", { m.notSame(d); m.back() }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun HistoryScreen(m: AppModel) {
    val c = LocalPalette.current
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { m.loadHistory() }
    val list = m.history
    Scaffold(topBar = { TopBar("History", m::back) { if (!list.isNullOrEmpty()) Link("Clear", { sure = true }) } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            items(list.orEmpty(), key = { it.id }) { h ->
                val names = (h.after.values + h.before.values.filter { it.id !in h.after }).map { it.label }.distinct()
                ListItem({ Text("${h.action} ${names.take(2).joinToString(" and ")}" + if (names.size > 2) " and ${names.size - 2} more" else "") },
                    supportingContent = { Text(Instant.ofEpochMilli(h.at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, h:mm a"))) }, trailingContent = { Link("Undo", { m.undo(h.id) }) })
            }
            if (list != null && list.isEmpty()) item { Text("Changes you make will be listed here, so you can undo them.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
        }
    }
    if (sure) Ask("Clear history?", "People you deleted and older versions are removed for good. Your book doesn't change.", "Clear", { sure = false; m.clearHistory() }) { sure = false }
}

@Composable
private fun ProblemsScreen(m: AppModel, list: List<ImportProblem>) = Scaffold(topBar = { TopBar("${list.size} ${if (list.size == 1) "thing" else "things"} to check", m::back) { Link("Log", { m.go(Screen.Log) }) } }) { pad ->
    LazyColumn(Modifier.padding(pad).fillMaxSize()) {
        itemsIndexed(list) { _, p -> ListItem({ Text(if (p.raw.length < 60) p.raw else p.reason) }, overlineContent = { Text(if (p.skipped) "Not added" else "Added") }, supportingContent = { Text(if (p.raw.length < 60) p.reason else p.raw.take(160), maxLines = 3, overflow = TextOverflow.Ellipsis) }) }
    }
}

@Composable
private fun Go(title: String, detail: String, glyph: Glyph, onClick: () -> Unit, badge: Int = 0) = ListItem({ Text(title) }, Modifier.clickable(role = Role.Button, onClick = onClick), supportingContent = { Text(detail) }, leadingContent = { Icon(glyph.icon, null) },
    trailingContent = if (badge > 0) ({ Badge { Text("$badge") } }) else null, colors = Clear)

/** Everything about the book as a whole: tidying, safety, and moving people in and out. */
@Composable
private fun OrganiseScreen(m: AppModel) {
    val c = LocalPalette.current
    var passphrase by remember { mutableStateOf<String?>(null) }
    var asking by remember { mutableStateOf(false) }
    var autoAsking by remember { mutableStateOf(false) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val p = m.folderPass; m.folderPass = null
        if (uri != null) { if (p != null) m.autoBackUp(uri, p) else m.notice = Notice("Android closed the app while you were choosing. Please try again.") }
    }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> val p = passphrase; passphrase = null
        if (uri != null) { if (p != null) m.backUp(uri, p) else m.notice = Notice("The backup was interrupted. Please start it again.") }
    }
    val exports = Export.entries.associateWith { k -> rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(k.mime)) { it?.let { uri -> m.export(uri, k) } } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::openFile) }
    Tabs(m, Screen.Organise, top = { TopBar("Organise", null) { IconTap(Glyph.GEAR, "Settings", { m.go(Screen.Settings) }) } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Section("You") {
                val me = m.person(m.me)
                Go("My card", if (me == null) "Open yourself in People, then choose \"This is me\" from the menu" else "Show a QR code others can scan", Glyph.PERSON, { if (me == null) m.tab(Screen.People()) else m.go(Screen.Qr(me.id)) })
            }
            Section("Tidy up") {
                Go("Same person?", if (m.duplicates.isEmpty()) "No doubles found" else "Compare and join doubles", Glyph.CROWD, { m.go(Screen.Same) }, m.duplicates.size)
                Go("History and undo", "Every change you've made", Glyph.HISTORY, { m.go(Screen.History) })
            }
            Section("Backup") {
                Text(m.lastBackup?.let { "Last backup: ${niceDate(it)}" } ?: "No backup yet. If you lose this phone or uninstall the app, the book is gone.", style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                Text("Backups are encrypted with a passphrase only you know. Nobody can reset it.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp))
                HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = c.line)
                Toggle("Back up by itself", when {
                    m.autoFailing -> "The last one didn't work. Turn this off and on again to choose another folder."
                    m.autoOn -> "Soon after you make changes. " + (m.autoLast?.let { "Last one: ${niceDate(it.toString())}. " } ?: "") + "The newest 7 are kept."
                    else -> "Saves an encrypted copy to a folder you choose, soon after you make changes."
                }, m.autoOn) { on -> if (on) autoAsking = true else m.stopAutoBackUp() }
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Back up now", { asking = true }, Modifier.weight(1.3f), enabled = m.people.isNotEmpty()); Pill("Restore", { open.launch(arrayOf("*/*")) }, Modifier.weight(1f), solid = false) }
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
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(Export.VCARD to "vCard", Export.GOOGLE to "Google", Export.OUTLOOK to "Outlook").forEach { (k, name) -> AssistChip({ exports.getValue(k).launch(k.file) }, { Text(name) }) } }
            }
        }
    }
    if (autoAsking) PassphraseDialog("Choose a passphrase", "It opens every automatic backup. Write it down somewhere safe, away from this phone. Next, choose a folder. One that syncs elsewhere protects you if the phone is lost.", confirm = true, action = "Next", { p -> autoAsking = false; m.folderPass = p; folder.launch(android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")) }) { autoAsking = false }
    if (asking) PassphraseDialog("Choose a passphrase", "You'll need it to open this backup. Write it down somewhere safe.", confirm = true, action = "Next", { p -> asking = false; passphrase = p; saveBackup.launch("Parichayalu-${LocalDate.now()}.prchbk") }) { asking = false }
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
            Section("Colours") { Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Colours(m) } }
            Section("Font") { Go(Letters.now.title, Letters.now.note, Glyph.EDIT, { m.go(Screen.Fonts) }) }
            Section("Home screen") {
                val looks = listOf(3 to "Big tiles", 4 to "Small tiles", 0 to "Flower")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { looks.forEachIndexed { i, (n, name) -> SegmentedButton(m.across == n, { m.layOut(n) }, SegmentedButtonDefaults.itemShape(i, looks.size), icon = {}) { Text(name, maxLines = 1) } } }
                Text(if (m.across == 0) "The flower holds $PETALS people." else "Hold a tile and drag it to move it.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            if (m.phoneApp) Section("Calls") {
                Go("Speed dial", "Hold a key to call someone", Glyph.KEYS, { m.go(Screen.Speed()) })
                Go("Decline messages", m.replies.first(), Glyph.CHAT, { replying = true })
                Go("SIMs, forwarding and waiting", "Android's own call settings", Glyph.GEAR, { runCatching { ctx.startActivity(Intent(android.telecom.TelecomManager.ACTION_SHOW_CALL_SETTINGS)) }.onFailure { m.notice = Notice("This phone keeps those in its own dialer") } })
            }
            Section("Caller ID and WhatsApp") {
                Toggle("Share names with other apps", if (m.sharing) "${m.sharedCount ?: "Your"} people can be seen by the dialer, WhatsApp and any app with contacts access." else "Off. Other apps can't see anyone in this book.", m.sharing) { on -> if (on) explain = true else m.shareNames(false) }
            }
            Section("Reminders") { Toggle("In the morning", "At about 9, only on days with a birthday or something you asked to be reminded of.", m.mornings, m::remindInMornings) }
            Section("Privacy") {
                Toggle("Lock with fingerprint or PIN", "Asks when you open the app, or come back after a minute. Also hides it from the recent apps view.", m.lockOn) { on ->
                    if (!on) m.setLock(false) else if (ctx.getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure) m.setLock(true) else m.notice = Notice("Set a screen lock on this phone first")
                }
            }
            Section("On this phone") {
                Go("My contacts and phone app", "Use Parichayalu for contacts, calls or both", Glyph.CHECK, { m.go(Screen.Default) })
                Go("Problem log", "Read or send it if something goes wrong", Glyph.LIST, { m.go(Screen.Log) })
            }
            Section("Letters") { Toggle("Telugu letters", "Show అ instead of A for people without a photo.", m.teluguLetters, m::setTelugu) }
            Text("Parichayalu has no internet permission, so it can't send your people anywhere. Free software under GPL-3.0.", style = Type.small, color = c.soft, modifier = Modifier.padding(16.dp))
        }
    }
    if (replying) {
        val lines = remember { mutableStateListOf<String>().apply { addAll(m.replies); while (size < 4) add("") } }
        AlertDialog({ replying = false }, title = { Text("Decline messages") }, confirmButton = { TextButton({ m.keepReplies(lines); replying = false }) { Text("Save") } }, dismissButton = { TextButton({ replying = false }) { Text("Cancel") } },
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { lines.forEachIndexed { i, t -> Field("Message ${i + 1}", t, { lines[i] = it }, caps = KeyboardCapitalization.Sentences) } } })
    }
    if (explain) Ask("Share names with other apps?", "Parichayalu will add names and numbers to the phone's own contacts, except for anyone set to Nothing. Any app with contacts access can read them, not only the dialer and WhatsApp. People still saved in Google or Samsung Contacts will appear there too.", "Share", { explain = false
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
    Scaffold(topBar = { TopBar("Font", m::back) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
private fun Toggle(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) =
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
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 16.dp)) { modes.forEachIndexed { i, (v, name) -> SegmentedButton(m.mode == v, { m.light(v) }, SegmentedButtonDefaults.itemShape(i, modes.size), icon = {}) { Text(name) } } }
}
