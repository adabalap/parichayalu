package com.adabala.parichayalu.ui

import android.media.AudioManager
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.adabala.parichayalu.*
import com.adabala.parichayalu.R
import com.adabala.parichayalu.core.*

/** What the app is, what it does, how to get more out of it, and how it is put together. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(m: AppModel) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    var part by rememberSaveable { mutableIntStateOf(0) }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty() }
    Scaffold(Modifier.glow(), containerColor = Color.Transparent, topBar = { TopBar("About", m::back, clear = true) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ic_back), null, Modifier.fillMaxSize()); Image(painterResource(R.drawable.ic_front), null, Modifier.requiredSize(96.dp)) }
                Column(Modifier.padding(start = 16.dp)) { Text("పరిచయాలు", style = Type.title, color = c.ink); Text("Parichayalu, version $version", style = Type.small, color = c.soft) }
            }
            Text("Your contacts and your phone app in one. The people you know stay in a locked book on this phone, and nobody else sees them unless you say so.", style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))

            Surface({ m.go(Screen.Demo) }, Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(24.dp), color = c.scheme.surfaceContainer) { Box {
                Image(painterResource(R.drawable.demo_cover), null, Modifier.fillMaxWidth().aspectRatio(1.75f), contentScale = ContentScale.Crop)
                Row(Modifier.align(Alignment.BottomStart).padding(12.dp).clip(CircleShape).background(Color(0xFF1F1A33)).padding(start = 10.dp, end = 18.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Glyph.PLAY.icon, null, tint = Color.White); Text("Watch the demo, 1 minute", style = Type.label, color = Color.White, modifier = Modifier.padding(start = 6.dp)) }
            } }

            val parts = listOf("Features", "Tips", "Technical")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 20.dp)) { parts.forEachIndexed { i, name -> SegmentedButton(part == i, { part = i }, SegmentedButtonDefaults.itemShape(i, parts.size), icon = {}) { Snug(name) } } }
            when (part) { 0 -> Does(); 1 -> Tips(m); else -> Built(m) }
        }
    }
}

/** What it does. Each line opens to say how. */
@Composable
private fun Does() = Column {
    val c = LocalPalette.current
    @Composable fun One(g: Glyph, colour: Int, title: String, text: String, vararg more: String) {
        var open by rememberSaveable(title) { mutableStateOf(false) }
        ListItem({ Text(title) }, Modifier.clickable(role = Role.Button, onClickLabel = if (open) "Close" else "More about this") { open = !open }, supportingContent = { Text(text) }, leadingContent = { Mark(g, Rainbow[colour % Rainbow.size].fill) },
            trailingContent = { Icon(Glyph.DOWN.icon, if (open) "Open" else "Closed", Modifier.graphicsLayer { rotationZ = if (open) 180f else 0f }, tint = c.soft) }, colors = Clear)
        if (open) Column(Modifier.padding(start = 72.dp, end = 20.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { more.forEach { Text(it, style = Type.body, color = c.ink) } }
    }
    Section("People") {
        One(Glyph.PERSON, 0, "Remembers people, not only numbers", "Notes, family, dates and photos", "During a call, your notes about someone are one tap away, and a reminder shows with a Done button. Neither shows on a locked phone.", "Link people as family, assistant or neighbour, and step from one to the other.", "Past companies are kept, so an old colleague is still found by the old firm.")
        One(Glyph.EDIT, 1, "One line is enough", "Type or paste, and each part finds its place", "\"Ravi plumber KPHB 98480 00077\" fills in the name, work, area and number.", "It learns areas, companies and family names from your own book. With Medha connected, it works out the harder lines too.")
        One(Glyph.TAG, 2, "Groups that sort themselves", "By company, family name, work or area", "Choose what a group divides by. It comes from each person's own details, so there is nothing to keep up to date.")
        One(Glyph.SEARCH, 3, "Finds anyone", "In Telugu or English spelling, or by a word in a note", "\"laxmi\" finds లక్ష్మి.", "Ask in plain words: \"plumbers near KPHB\", \"not called in 3 months\", \"anniversary this month\".", "With Medha connected, looser questions work too. It turns yours into parts, such as Work: Plumber and Area: Miyapur, and your book finds who fits. Tap a part to leave it out.", "Sort and filter offers only what the people in front of you have, with counts.")
    }
    Section("Calls") {
        One(Glyph.CALL, 4, "Makes and takes calls", "Once you make it your phone app", "Keypad with speed dial, recent calls, group calls, decline messages, and the network's own spam warning.", "With two SIMs, choose one for each person, or for a single call. Block someone from their own page.", "If anything goes wrong, Android's built-in dialer takes over. Emergency calls always go there.")
        One(Glyph.CHAT, 5, "Calls people abroad your way", "WhatsApp, Telegram, Signal or the phone", "Choose once for everyone abroad, or for one person. It also shows the time where they are.")
        One(Glyph.DATE, 6, "Reminds you", "Of birthdays, anniversaries, and calls you said you'd make", "\"Call mom in 15 mins\" rings on time. Days without a time come in one note in the morning.", "A couple who are linked get one line for their anniversary, with the years, and a Wish button on the day.")
    }
    Section("Looking after your book") {
        One(Glyph.SPARK, 7, "Tidies up", "You see each change before it happens", "Joins doubles, moves companies out of names, adds country codes, and sorts out numbers that several people share.", "Rules do the same for people you add later.")
        One(Glyph.HISTORY, 8, "Forgives mistakes", "Undo, go back to a point, or restore from Trash", "One undo takes back a change to hundreds of people. Deleted people stay in Trash for a year.")
        One(Glyph.LOCK, 9, "Keeps a copy", "Encrypted backups, as often as you like", "Send a copy to Dropbox, Drive or any other app. It is encrypted before it leaves this one.", "They carry your people and your settings to a new phone. A page that comes with the app opens them on a computer.")
        One(Glyph.TURN, 10, "Works with your other apps", "WhatsApp, Google, Outlook and the phone", "This book leads. You choose which accounts take part, and see what will change in them.")
        One(Glyph.GRID, 11, "Lets you leave", "vCard, Google, Outlook or Excel files, at any time", "Edit everyone in Excel and bring the file back. You see every change first.")
    }
    Section("What makes it different") {
        @Composable fun Line(title: String, text: String) = ListItem({ Text(title) }, supportingContent = { Text(text) }, leadingContent = { Icon(Glyph.CHECK.icon, null, tint = c.primary) }, colors = Clear)
        Line("It can't send your contacts anywhere", "The only address it can reach is this phone itself, for Medha. No account, no ads, no counting of what you do.")
        Line("The whole book is encrypted", "Not only the backup. A copied file is useless without this phone's key.")
        Line("Every change can be undone", "Even one that touched everyone.")
        Line("The AI is yours", "Medha runs on this phone, and only advises.")
        Line("It is free software", "Under GPL-3.0. Whoever gets the app can also have its code, to read, check and change.")
    }
    Section("Where bigger names are ahead") {
        Text("Google, Samsung and others sync across devices by themselves, know far more spam numbers, and have been tried on many more kinds of phone. Here a second device means a backup or a file, and spam warnings come only from your network.", style = Type.body, color = c.ink, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun Tips(m: AppModel) = Panel(Modifier.padding(top = 16.dp)) {
    val c = LocalPalette.current
    @Composable fun Tip(title: String, text: String, go: String? = null, run: () -> Unit = {}) = Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (go == null) 12.dp else 0.dp)) {
        Text(title, style = Type.strong, color = c.ink); Text(text, style = Type.body, color = c.soft, modifier = Modifier.padding(top = 2.dp))
        if (go != null) TextButton(run, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) { Text(go) }
    }
    Tip("Add someone in one line", "Type \"Ravi plumber KPHB 98480 00077\", or paste a message or an email signature. Each part finds its own place. With Medha connected, it works out the harder ones.", "Add someone") { m.go(Screen.Edit(Contact(), isNew = true)) }
    Tip("Say it on Home", "\"Call mom in 15 mins\" or \"call Ravi tomorrow at 5\" sets a reminder that rings on time.", "Go to Home") { m.home() }
    Tip("Ask a question", "In People, type \"who can fix a leaking tap in Miyapur\". With Medha connected, press the search key on your keyboard.", "Open People") { m.tab(Screen.People(group = EVERYONE)) }
    Tip("Choose what a call shows", "Notes wait behind a small button, because others may see your screen. Settings, Calls, Notes on calls can keep them always open, or away.")
    Tip("Swipe a name", "Right to call, left to write. A call waits two seconds, so you can still cancel.")
    Tip("Hold a name to choose several", "Then change, group or delete them together. One undo takes it all back.", "Open People") { m.tab(Screen.People(group = EVERYONE)) }
    Tip("Keep tradespeople in one group", "Call it Services and put the trade under Work. Then filter by Plumber and an area.", "Open Tidy up") { m.go(Screen.Tidy) }
    Tip("Mark a point before a big clean-up", "The flag in History. If you don't like the result, go straight back to it.", "Open History") { m.go(Screen.History) }
    Tip("Give people their own ringtone", "Use one of the phone's sounds or part of a song. It works for a whole group too.")
    if (m.phoneApp) Tip("Hold a number on the keypad", "It calls the person you gave that number to.", "Open the keypad") { m.go(Screen.Keypad()) }
    Tip("Let backups make themselves", "Choose the folder, how often, and how many to keep. A folder that syncs elsewhere protects you if the phone is lost.", "Open Organise") { m.tab(Screen.Organise) }
    Tip("Keep a copy away from the phone", "Organise can send an encrypted backup to Dropbox or Drive. Let it suggest six random words for the passphrase, and write them down somewhere else.", "Open Organise") { m.tab(Screen.Organise) }
    Tip("Find who came in lately", "Someone new says \"New\" for a week, or until you look at them. Sort and filter in People also has Recently added and Recently edited.", "Open People") { m.tab(Screen.People(group = EVERYONE)) }
    Tip("Arrange Home by touch", "Star someone to give them a tile. Hold a tile and drag it where you want.")
}

// ---------- drawings ----------

/** A box in a drawing. */
@Composable
private fun Block(title: String, text: String?, colour: Color?, modifier: Modifier = Modifier, glyph: Glyph? = null) {
    val c = LocalPalette.current; val w = colour?.let(c::wash)
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(w?.fill ?: c.scheme.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (glyph != null) Icon(glyph.icon, null, Modifier.padding(end = 8.dp).size(18.dp), tint = w?.on ?: c.ink); Text(title, style = Type.label, color = w?.on ?: c.ink) }
        if (text != null) Text(text, style = Type.small, color = w?.on ?: c.soft, modifier = Modifier.padding(top = 2.dp))
    }
}

/** An arrow down, and one back up when things go [both] ways. */
@Composable
private fun Down(modifier: Modifier = Modifier, both: Boolean = false, height: androidx.compose.ui.unit.Dp = 22.dp) {
    val line = LocalPalette.current.soft
    Canvas(modifier.fillMaxWidth().height(height)) {
        val x = size.width / 2; val h = 5.dp.toPx(); val w = 1.5.dp.toPx(); val top = 2.dp.toPx(); val end = size.height - 2.dp.toPx()
        drawLine(line, Offset(x, top), Offset(x, end), w)
        drawLine(line, Offset(x - h, end - h), Offset(x, end), w); drawLine(line, Offset(x + h, end - h), Offset(x, end), w)
        if (both) { drawLine(line, Offset(x - h, top + h), Offset(x, top), w); drawLine(line, Offset(x + h, top + h), Offset(x, top), w) }
    }
}

/** One step of a story, with its number. */
@Composable
private fun Step(n: Int, title: String, text: String, last: Boolean = false) = Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp)) {
    val c = LocalPalette.current; val w = c.wash(Rainbow[(n * 2 + 3) % Rainbow.size].fill)
    Column(Modifier.width(32.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(w.fill), contentAlignment = Alignment.Center) { Text("$n", style = Type.label, color = w.on) }
        if (!last) Box(Modifier.width(2.dp).weight(1f).background(c.line))
    }
    Column(Modifier.padding(start = 12.dp, bottom = if (last) 8.dp else 16.dp)) { Text(title, style = Type.strong, color = c.ink); Text(text, style = Type.small, color = c.soft) }
}

/** How it is put together: the drawing first, then what happens inside, then the plain facts. */
@Composable
private fun Built(m: AppModel) = Column {
    val c = LocalPalette.current
    @Composable fun Note(text: String) = Text(text, style = Type.body, color = c.ink, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    Section("How it's put together") {
        Column(Modifier.padding(12.dp)) {
            // everything inside the line is on the phone
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).border(1.5.dp, c.primary, RoundedCornerShape(24.dp)).padding(12.dp)) {
                Text("Parichayalu, on your phone", style = Type.label, color = c.primary, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                Block("Screens", "Home, People, Calls, Organise. They only show and ask.", Rainbow[5].fill, Modifier.fillMaxWidth(), Glyph.HOME); Down(both = true)
                Block("Coordinator", "Keeps what is shown, and does slow work in the background so nothing waits.", Rainbow[7].fill, Modifier.fillMaxWidth(), Glyph.PERSON); Down(both = true)
                val e = c.wash(Rainbow[3].fill)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(e.fill).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Glyph.GEAR.icon, null, Modifier.padding(end = 8.dp).size(18.dp), tint = e.on); Text("Engine", style = Type.label, color = e.on) }
                    Text("Every rule of the app. It knows nothing about Android, so each part is tested on its own.", style = Type.small, color = e.on, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                    listOf(listOf("Search", "Tidy", "Rules"), listOf("Join", "Undo", "Files")).forEach { r -> Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { r.forEach { t -> Text(t, style = Type.small, color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.ground).padding(vertical = 7.dp)) } } }
                }
                Down(both = true); Block("Your book", "People and every past version, encrypted. The key is held by the phone's secure hardware or system.", Rainbow[0].fill, Modifier.fillMaxWidth(), Glyph.LOCK)
            }
            Down(both = true, height = 26.dp)
            Text("Three doors, and you hold the handles", style = Type.label, color = c.soft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Block("Phone contacts", "Caller ID, WhatsApp, Google", null, Modifier.weight(1f).fillMaxHeight()); Block("Files", "Backups, vCard, Excel", null, Modifier.weight(1f).fillMaxHeight()); Block("Medha", "AI on this phone", null, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) { Icon(Glyph.BLOCK.icon, null, Modifier.size(18.dp), tint = c.scheme.error); Text("No door to the internet", style = Type.label, color = c.scheme.error, modifier = Modifier.padding(start = 6.dp)) }
        }
    }
    Section("When you add someone in one line") {
        Column(Modifier.padding(top = 12.dp)) {
            Step(1, "Rules read it at once", "Numbers, emails and dates first, then words your book already knows.")
            Step(2, "Medha helps only if the rules had to guess", "It gets the words without numbers or emails, and may only use words you typed.")
            Step(3, "You check and save", "Nothing is kept before that.")
            Step(4, "The book stores the new card and the old one", "That is why undo always works.")
            Step(5, "The rest follows by itself", "Caller ID, search, reminders, doubles and the next backup.", last = true)
        }
    }
    Section("When someone calls") {
        Column(Modifier.padding(top = 12.dp)) {
            Step(1, "Android hands over the call", "The number shows straight away. Nothing waits for the book.")
            Step(2, "The book is asked who it is", "Name, photo, and your note if the phone is unlocked.")
            Step(3, "Afterwards, you can add a note", "Or save the number, if it was a stranger.", last = true)
        }
    }
    Section("How your book is protected") {
        Column(Modifier.padding(12.dp)) {
            Block("Android Keystore", "Makes a key that never leaves it", Rainbow[7].fill, Modifier.fillMaxWidth(), Glyph.LOCK); Down()
            Block("The book's own key", "Random, 256 bits, stored only in locked form", Rainbow[2].fill, Modifier.fillMaxWidth()); Down()
            Block("The database", "Every page encrypted with AES-256", Rainbow[0].fill, Modifier.fillMaxWidth())
            HorizontalDivider(Modifier.padding(vertical = 14.dp), color = c.line)
            Block("Your passphrase", "Known only to you, never stored", Rainbow[5].fill, Modifier.fillMaxWidth(), Glyph.PERSON); Down()
            Block("A backup's key", "Worked out from it in 600,000 rounds, to make guessing slow", Rainbow[2].fill, Modifier.fillMaxWidth()); Down()
            Block("The backup file", "Opens on any phone, or in a browser, with the passphrase", Rainbow[3].fill, Modifier.fillMaxWidth())
        }
    }
    Section("Technical details") {
        @Composable fun Fact(name: String, text: String) = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Text(name, style = Type.label, color = c.primary); Text(text, style = Type.body, color = c.ink) }
        Fact("Runs on", "Android 8 and later")
        Fact("Written in", "Kotlin, with Jetpack Compose and Material 3")
        Fact("Storage", "SQLite with SQLCipher, AES-256. Each person is one vCard.")
        Fact("Backup file", "AES-256-GCM. The key comes from PBKDF2 with SHA-256. Every backup is opened again before the app says it worked.")
        Fact("File formats", "vCard 3.0, with 2.1 and 4.0 read too. Google and Outlook CSV. Excel (xlsx).")
        Fact("Medha", "An AI server on this phone, reached at 127.0.0.1, port ${m.medhaPort}, with a key you paste in.")
        Fact("Network", "Every address except 127.0.0.1 is refused. Each build is checked for this.")
        Fact("Permissions", "Contacts, to copy and share people. Phone and call log, to make calls and show recent ones. Notifications and alarms, for calls and reminders. Fingerprint, for the lock. Internet, only to reach Medha: Android asks for it even inside the phone.")
        Fact("Tested by", "Checks of the engine on every build, and an emulator that adds, calls, restores and deletes like a person would.")
        Fact("Licence", "GPL-3.0. Uses SQLCipher, ZXing and Android's own libraries.")
    }
    Note("No system is perfect. If someone can unlock your phone, they can open your book too, unless you turn on the app's lock in Settings.")
}

/** The demo, played from inside the app. It starts with its music, which one tap turns off. */
@Composable
fun DemoScreen(m: AppModel) {
    val ctx = LocalContext.current
    var view by remember { mutableStateOf<VideoView?>(null) }
    var playing by remember { mutableStateOf(true) }
    var at by remember { mutableFloatStateOf(0f) }
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var quiet by rememberSaveable { mutableStateOf(false) }
    fun hush() = player?.let { p -> val v = if (quiet) 0f else 1f; runCatching { p.setVolume(v, v) } }
    LaunchedEffect(view) { while (true) { view?.let { if (it.duration > 0) at = it.currentPosition / it.duration.toFloat() }; kotlinx.coroutines.delay(200) } }
    fun flip() { view?.let { if (it.isPlaying) it.pause() else it.start(); playing = it.isPlaying } }
    Scaffold(topBar = { TopBar("Demo", m::back, close = true) { IconTap(if (quiet) Glyph.MUTED else Glyph.SPEAKER, if (quiet) "Turn the music on" else "Turn the music off", { quiet = !quiet; hush() }); IconTap(Glyph.SHARE, "Send the video", { m.sendDemo(ctx) }) } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).aspectRatio(9f / 16f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = if (playing) "Pause" else "Play", onClick = ::flip), contentAlignment = Alignment.Center) {
                AndroidView({ x -> VideoView(x).apply {
                    setAudioFocusRequest(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT); keepScreenOn = true
                    setOnPreparedListener { p -> player = p; hush(); start(); playing = true }; setOnCompletionListener { playing = false }; setOnErrorListener { _, _, _ -> m.notice = Notice("This phone couldn't play the video"); true }
                    setVideoURI(Uri.parse("android.resource://${x.packageName}/${R.raw.demo}")); view = this
                } }, Modifier.fillMaxSize(), onRelease = { player = null; it.stopPlayback(); view = null })
                if (!playing) Box(Modifier.size(80.dp).clip(CircleShape).background(Color(0xCC1F1A33)), contentAlignment = Alignment.Center) { Icon(Glyph.PLAY.icon, "Play", Modifier.size(44.dp), tint = Color.White) }
            }
            LinearProgressIndicator({ at }, Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 12.dp))
        }
    }
}
