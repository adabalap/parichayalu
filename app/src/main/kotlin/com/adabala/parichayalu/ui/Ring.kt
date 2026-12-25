@file:OptIn(ExperimentalMaterial3Api::class)

package com.adabala.parichayalu.ui

import android.app.Activity
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Notice
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.Whose
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Privacy
import com.adabala.parichayalu.core.Tone
import com.adabala.parichayalu.core.clock
import com.adabala.parichayalu.data.Ringer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun RingtoneRow(m: AppModel, p: Contact) = Section("Ringtone") {
    val c = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val now = m.tones.of(p)
    ListItem({ Text(now?.first?.title ?: "The phone's usual ringtone", maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickableRow { open = true }, leadingContent = { Icon(Glyph.SPEAKER.icon, null, tint = c.soft) },
        supportingContent = now?.second?.let { g -> { Text("From $g") } }, trailingContent = { Text("Change", style = Type.label, color = c.primary) }, colors = Clear)
    if (now != null && (!m.sharing || p.privacy == Privacy.PRIVATE)) {
        Text(if (!m.sharing) "It won't ring yet. Android plays it only for people you share with other apps." else "It won't ring while other apps see nothing of ${p.name.given.ifEmpty { p.label }}. Android needs the name and number to match the call.", style = Type.small, color = c.scheme.error, modifier = Modifier.padding(horizontal = 16.dp))
        if (!m.sharing) Link("Sharing settings", { m.go(Screen.Settings) }, Modifier.padding(start = 4.dp))
    }
    if (open) ToneSheet(m, Whose.Person(p.id), p.label) { open = false }
}

/** Where a tone can come from. */
@Composable
fun ToneSheet(m: AppModel, whose: Whose, name: String, close: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalPalette.current
    val now = m.toneOf(whose)
    val fromPhone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            val uri = r.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }
            if (uri == null || RingtoneManager.isDefault(uri)) m.setTone(whose, null) else m.setTone(whose, Tone(uri.toString(), runCatching { RingtoneManager.getRingtone(ctx, uri).getTitle(ctx) }.getOrNull()?.ifBlank { null } ?: "A phone sound"))
        }
        close()
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) { close(); m.go(Screen.Clip(it, whose)) } }
    ModalBottomSheet(close, containerColor = c.ground) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Ringtone for $name", style = Type.head, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            if (now != null) ListItem({ Text(now.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, supportingContent = { Text("Now") }, leadingContent = { Icon(Glyph.CHECK.icon, null, tint = c.primary) }, trailingContent = { Player(Uri.parse(now.uri)) }, colors = Clear)
            ListItem({ Text("Phone's sounds") }, Modifier.clickableRow {
                runCatching { fromPhone.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, now?.uri?.let(Uri::parse))) }.onFailure { m.notice = Notice("This phone has no sound picker") }
            }, leadingContent = { Icon(Glyph.SPEAKER.icon, null, tint = c.soft) }, colors = Clear)
            if (Build.VERSION.SDK_INT >= 29) ListItem({ Text("A song or recording") }, Modifier.clickableRow { file.launch(arrayOf("audio/*")) }, supportingContent = { Text("Choose where it starts. You can also share a file here from a music app.") }, leadingContent = { Icon(Glyph.NOTE.icon, null, tint = c.soft) }, colors = Clear)
            if (now != null) ListItem({ Text(if (whose is Whose.Person) "Remove, and use the usual one" else "Remove from this group") }, Modifier.clickableRow { m.setTone(whose, null); close() }, leadingContent = { Icon(Glyph.CLOSE.icon, null, tint = c.soft) }, colors = Clear)
        }
    }
}

/** Plays from [from] while pressed on, and stops when it leaves the screen. */
@Composable
private fun Player(uri: Uri, from: Long = 0) {
    val ctx = LocalContext.current
    var playing by remember(uri) { mutableStateOf(false) }
    if (playing) DisposableEffect(uri, from) {
        val p = MediaPlayer()
        runCatching {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            p.setDataSource(ctx, uri); p.setOnPreparedListener { it.seekTo(from.toInt()); it.start() }; p.setOnCompletionListener { playing = false }; p.setOnErrorListener { _, _, _ -> playing = false; true }; p.prepareAsync()
        }.onFailure { playing = false }
        onDispose { p.release() }
    }
    LaunchedEffect(playing, from) { if (playing) { delay(Ringer.LENGTH); playing = false } }
    IconTap(if (playing) Glyph.PAUSE else Glyph.PLAY, if (playing) "Stop" else "Play", { playing = !playing }, tint = LocalPalette.current.primary)
}

/** Pick the moment a song should start ringing from, then who it rings for. */
@Composable
fun ClipScreen(m: AppModel, s: Screen.Clip) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    val song by produceState<Ringer.Song?>(null, s.uri) { value = withContext(Dispatchers.IO) { Ringer(ctx).look(s.uri) } }
    var from by remember(s.uri) { mutableFloatStateOf(0f) }
    var choosing by remember { mutableStateOf(false) }
    val it = song
    if (choosing && it != null) { WhoseScreen(m, { choosing = false }) { w -> m.clip(s.uri, it, from.toLong(), w) }; return }
    Scaffold(topBar = { TopBar("New ringtone", m::back, close = true) { if (it != null && it.millis > 0) Button({ if (s.whose != null) m.clip(s.uri, it, from.toLong(), s.whose) else choosing = true }, Modifier.padding(end = 8.dp), enabled = m.busy == null) { Text(if (s.whose != null) "Use it" else "Next") } } }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                it == null -> Text("Opening", style = Type.body, color = c.soft)
                it.millis <= 0 -> Text("This file can't be played. Songs from streaming apps are locked, so they can't be used as ringtones. Try an MP3 or M4A file.", style = Type.body, color = c.ink)
                else -> {
                    Panel {
                        Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(it.title, style = Type.strong, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Player(s.uri, from.toLong()) }
                        val room = it.millis - 5000f
                        if (it.canCut && room > 0) Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Slider(from, { v -> from = v }, Modifier.semantics { contentDescription = "Where it starts" }, valueRange = 0f..room)
                            Row { Text("Starts at ${clock(from.toLong() / 1000)}", style = Type.label, color = c.primary, modifier = Modifier.weight(1f)); Text(clock(it.millis / 1000), style = Type.label, color = c.soft) }
                        }
                    }
                    Text(if (it.canCut) "Slide to the part you want, such as the chorus. Up to 40 seconds are kept, and it repeats while the phone rings." else "The whole sound will be used.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun WhoseScreen(m: AppModel, back: () -> Unit, onPick: (Whose) -> Unit) {
    var query by remember { mutableStateOf("") }
    val people = remember(query, m.people) { m.find(query) }
    androidx.activity.compose.BackHandler(onBack = back)
    Scaffold(topBar = { TopBar("Who is it for?", back) }) { pad ->
        Column(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) {
            Field("Find a name or group", query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyColumn {
                items(m.groups.filter { it.contains(query.trim(), true) }, key = { "g$it" }) { g -> ListItem({ Text(g) }, Modifier.clickableRow { onPick(Whose.Group(g)) }, supportingContent = { Text("Everyone in this group") }, leadingContent = { Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Icon(Glyph.TAG.icon, null, tint = LocalPalette.current.soft) } }, colors = Clear) }
                items(people, key = { it.id }) { p -> ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickableRow { onPick(Whose.Person(p.id)) }, leadingContent = { Face(p, 40.dp, m.teluguLetters) }, colors = Clear) }
            }
        }
    }
}
