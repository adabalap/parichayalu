package com.adabala.parichayalu.ui

import android.media.AudioManager
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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

            val parts = listOf("What it does", "Tips", "How it's built")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 20.dp)) { parts.forEachIndexed { i, name -> SegmentedButton(part == i, { part = i }, SegmentedButtonDefaults.itemShape(i, parts.size), icon = {}) { Snug(name) } } }
            when (part) { 0 -> Does(); 1 -> Tips(m); else -> Built() }
        }
    }
}

@Composable
private fun Does() = Panel(Modifier.padding(top = 16.dp)) {
    @Composable fun One(g: Glyph, colour: Int, title: String, text: String) = ListItem({ Text(title) }, supportingContent = { Text(text) }, leadingContent = { Mark(g, Rainbow[colour % Rainbow.size].fill) }, colors = Clear)
    One(Glyph.PERSON, 0, "Remembers people, not only numbers", "Notes, family, dates and photos. Your note about someone shows while you talk to them.")
    One(Glyph.CALL, 1, "Makes and takes calls", "Keypad, call screen, recent calls, group calls and spam names, once you make it your phone app.")
    One(Glyph.TAG, 2, "Groups that sort themselves", "Colleagues by company, relatives by family name, services by work and area.")
    One(Glyph.SEARCH, 3, "Finds anyone", "In Telugu or English spelling, by a word in a note, or by asking for \"not called in 3 months\".")
    One(Glyph.DATE, 4, "Reminds you", "Of birthdays, and of calls you said you'd make.")
    One(Glyph.SPARK, 5, "Tidies up", "Joins doubles, moves companies out of names and adds country codes. You see each change first.")
    One(Glyph.TURN, 6, "Works with your other apps", "WhatsApp, Google, Outlook and the phone's own contacts. This book leads, and you choose who takes part.")
    One(Glyph.HISTORY, 7, "Forgives mistakes", "Undo a change, go back to a point you marked, or bring someone back from Trash.")
    One(Glyph.LOCK, 8, "Keeps a copy", "Encrypted backups that carry your people and your settings to a new phone.")
    One(Glyph.GRID, 9, "Lets you leave", "Save everyone as vCard, Google, Outlook or Excel files at any time.")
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
    Tip("Swipe a name", "Right to call, left to write. A call waits two seconds, so you can still cancel.")
    Tip("Hold a name to choose several", "Then change, group or delete them together. One undo takes it all back.", "Open People") { m.tab(Screen.People(group = EVERYONE)) }
    Tip("Keep tradespeople in one group", "Call it Services and put the trade under Work. Then filter by Plumber and an area.", "Open Tidy up") { m.go(Screen.Tidy) }
    Tip("Mark a point before a big clean-up", "The flag in History. If you don't like the result, go straight back to it.", "Open History") { m.go(Screen.History) }
    Tip("Give people their own ringtone", "Use one of the phone's sounds or part of a song. It works for a whole group too.")
    if (m.phoneApp) Tip("Hold a number on the keypad", "It calls the person you gave that number to.", "Open the keypad") { m.go(Screen.Keypad()) }
    Tip("Let backups make themselves", "Choose a folder once. A folder that syncs elsewhere protects you if the phone is lost.", "Open Organise") { m.tab(Screen.Organise) }
    Tip("Arrange Home by touch", "Hold a tile and drag it where you want. Choose decides who is there.")
}

@Composable
private fun Built() = Column {
    val c = LocalPalette.current
    @Composable fun Layer(title: String, text: String, colour: Color) { val w = c.wash(colour); Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(w.fill).padding(horizontal = 16.dp, vertical = 12.dp)) { Text(title, style = Type.strong, color = w.on); Text(text, style = Type.small, color = w.on) } }
    @Composable fun Join() = Box(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.Center) { Box(Modifier.width(3.dp).fillMaxHeight().background(c.line)) }
    Column(Modifier.padding(top = 16.dp)) {
        Layer("Screens", "What you see and touch. Drawn with Jetpack Compose and Material 3.", Rainbow[5].fill); Join()
        Layer("Engine", "Search, tidying, rules, joining, undo and file formats. Plain Kotlin that knows nothing about Android, so it can be tested on its own.", Rainbow[3].fill); Join()
        Layer("Your book", "One encrypted database. Its key is kept by this phone's secure storage and never leaves it.", Rainbow[0].fill); Join()
        Text("It meets the outside in three places only", style = Type.label, color = c.soft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun RowScope.Door(title: String, text: String) = Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(c.scheme.surfaceContainer).padding(12.dp)) { Text(title, style = Type.label, color = c.ink); Text(text, style = Type.small, color = c.soft, modifier = Modifier.padding(top = 4.dp)) }
            Door("Phone contacts", "Whom you share, and how much"); Door("Files", "Backups and exports you make"); Door("Medha", "AI on this phone, if you connect it")
        }
    }
    Section("What that gives you") {
        @Composable fun Line(title: String, text: String) = ListItem({ Text(title) }, supportingContent = { Text(text) }, leadingContent = { Icon(Glyph.CHECK.icon, null, tint = c.primary) }, colors = Clear)
        Line("Nothing goes online", "The app can only reach this phone itself, for Medha. Every other address is refused. Sharing with an account such as Google goes through that account's own app.")
        Line("No lock-in", "Each person is stored as a vCard, the contact card every phone and mail app understands.")
        Line("Every change can be undone", "Changes are kept for a year, and longer after a point you mark.")
        Line("Tried before it reaches you", "Each version is used from start to end on a test phone: adding, calling, restoring and deleting.")
        Line("AI only advises", "Medha can fill boxes and suggest. Nothing is kept until you save it, and it may only use words you gave it.")
    }
    Text("Free software under GPL-3.0. Built with Kotlin, Jetpack Compose, SQLCipher and ZXing.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp))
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
