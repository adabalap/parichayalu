@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@file:Suppress("DEPRECATION")

package com.adabala.parichayalu.ui

import androidx.compose.foundation.clickable
import com.adabala.parichayalu.calls.Member
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.MainActivity
import com.adabala.parichayalu.calls.CallNotes
import com.adabala.parichayalu.calls.Hub
import com.adabala.parichayalu.calls.Talk
import com.adabala.parichayalu.core.archived
import com.adabala.parichayalu.core.area
import com.adabala.parichayalu.core.clock
import com.adabala.parichayalu.core.followUps
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Answer = Color(0xFF1E8E3E)
private val Hangup = Color(0xFFD93025)

/** [private] says whether the phone is locked or the book is, and so whether notes must stay hidden. */
@Composable
fun CallScreen(telugu: Boolean, look: Look, hue: Float, private: () -> Boolean) {
    var last by remember { mutableStateOf<Talk?>(null) }
    Hub.front?.let { last = it }
    val t = Hub.front ?: last ?: return
    val photo = portrait(t.number, t.who.takeIf { !t.shared })
    val big = photo != null && minOf(photo.width, photo.height) >= 400
    val view = androidx.compose.ui.platform.LocalView.current; val dark = LocalPalette.current.dark || photo != null
    LaunchedEffect(dark) { (view.context as? android.app.Activity)?.window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = !dark } }
    Box(Modifier.fillMaxSize()) {
        if (photo == null) { Caller(t, telugu, null, private); return@Box }
        OverPhoto(look, hue) {
            val c = LocalPalette.current
            Box(Modifier.fillMaxSize().background(c.ground)) {
                if (big) { // sharp enough to fill the top of the screen
                    Image(photo, null, Modifier.fillMaxWidth().fillMaxHeight(0.66f), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -0.3f))
                    Box(Modifier.fillMaxWidth().fillMaxHeight(0.66f).background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.18f to Color.Transparent, 0.38f to Color.Transparent, 0.72f to c.ground.copy(alpha = 0.72f), 1f to c.ground)))
                } else { // a small one stays small and sharp, over a soft copy of itself
                    Image(photo, null, Modifier.fillMaxSize().blur(48.dp), contentScale = ContentScale.Crop); Box(Modifier.fillMaxSize().background(c.ground.copy(alpha = 0.72f)))
                }
                Caller(t, telugu, if (big) null else photo, private, overPhoto = true)
            }
        }
    }
}

/** The caller's photo. If the book only has a small copy, the phone's own contacts may have the original. */
@Composable
private fun portrait(number: String, who: com.adabala.parichayalu.core.Contact?): ImageBitmap? {
    val ctx = LocalContext.current
    val ours = who?.let { rememberPhoto(it) }
    val theirs by produceState<ImageBitmap?>(null, number, ours) {
        if (number.isEmpty() || who == null || ours != null && ours.width >= 400) return@produceState
        value = withContext(Dispatchers.IO) { runCatching {
            ctx.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup.PHOTO_URI), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                ?.let { ctx.contentResolver.openInputStream(Uri.parse(it)) }?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }.getOrNull() }
    }
    return theirs?.takeIf { it.width > (ours?.width ?: 0) } ?: ours
}

@Composable
private fun Caller(t: Talk, telugu: Boolean, small: ImageBitmap?, private: () -> Boolean, overPhoto: Boolean = false) {
    val c = LocalPalette.current
    val gone = Hub.talks.isEmpty() || t.over
    var keys by remember(t.call) { mutableStateOf(false) }
    var replying by remember(t.call) { mutableStateOf(false) }
    val now by produceState(System.currentTimeMillis(), t.live) { while (true) { value = System.currentTimeMillis(); delay(1000 - value % 1000) } }
    // without a photo, the screen takes a breath of the person's own colour
    val quiet = if (overPhoto) c.ink else c.soft // a photo can be bright behind it
    val own = if (t.caller.spam) c.wash(Hangup).fill else c.calm(t.who?.id ?: t.number).fill
    Column(Modifier.fillMaxSize().then(if (overPhoto) Modifier.background(c.ground.copy(alpha = if (keys && !gone) 0.8f else 0f)) else Modifier.background(c.ground).background(Brush.verticalGradient(0f to own, 0.6f to c.ground)).then(if (t.members.size > 1) Modifier.background(Brush.horizontalGradient(t.members.take(4).map { c.wash(c.of(it.who?.id ?: it.number).fill).fill })).background(Brush.verticalGradient(0f to Color.Transparent, 0.6f to c.ground)) else Modifier)).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (keys && !gone) Tones(t, Modifier.weight(1f)) { keys = false }
        else Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            if (small != null) Image(small, null, Modifier.size(208.dp).clip(RoundedCornerShape(56.dp)), contentScale = ContentScale.Crop)
            else if (t.members.isNotEmpty()) Together(t, telugu)
            else if (!overPhoto) Letter(t, telugu, t.ringing && !gone)
            Text(t.name, style = Letters.scale.headlineLarge, color = c.ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 24.dp))
            // who they are, in a line
            if (!gone && !private()) t.who?.takeIf { !t.shared }?.let { p -> listOf(p.jobTitle, p.company, p.area).filter { it.isNotBlank() }.distinct().joinToString(", ").takeIf { it.isNotEmpty() }?.let { Text(it, style = Type.body, color = c.ink, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, start = 24.dp, end = 24.dp)) } }
            Text(when {
                gone -> t.why ?: "Call ended"
                t.ringing -> if (t.caller.spam) "Your network says this is spam" else "Incoming call"
                t.state == Call.STATE_SELECT_PHONE_ACCOUNT -> "Which SIM?"
                t.held -> "On hold"
                t.live -> if (t.since > 0) clock((now - t.since) / 1000) else "Connected"
                else -> "Calling"
            } + (if (t.members.size > 1 && !gone) ", ${t.members.size} people" else "") + (if (t.who?.archived == true && !gone) ", archived" else "") + (t.sim?.let { ", $it" } ?: ""), style = Type.strong, color = if (gone && t.why != null || t.caller.spam && t.ringing) c.scheme.error else quiet, modifier = Modifier.padding(top = 4.dp))
            if (t.name != t.number && t.number.isNotEmpty()) Text(t.number, style = Type.body, color = quiet)
            Hub.talks.filter { it.call != t.call && !it.over }.forEach { o ->
                Panel(Modifier.padding(top = 12.dp)) { Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${o.name}, ${if (o.held) "on hold" else "talking"}", style = Type.body, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (o.held && t.live) Link("Swap", { o.call.unhold() })
                } }
            }
            if (!gone && !private()) t.who?.takeIf { !t.shared }?.let { p -> Remember(p, t) }
            if (t.ringing && Hub.talks.any { it.live }) Text("Answering puts the other call on hold.", style = Type.small, color = c.soft, modifier = Modifier.padding(top = 12.dp))
            if (gone && t.since > 0 && t.number.isNotEmpty() && !t.shared && !private()) {
                // the moment you know who they were, or what to remember
                val ctx = LocalContext.current; val who = t.who
                if (who == null && t.caller.spam) Pill("Block this number", {
                    runCatching { ctx.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, android.content.ContentValues().apply { put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, t.number) }) }.onFailure { com.adabala.parichayalu.data.Trail.fault("blocking a number", it) }
                    (ctx as? android.app.Activity)?.finish()
                }, Modifier.padding(top = 24.dp))
                else Pill(if (who == null) "Save this number" else if (who.archived) "Open from archive" else "Note or reminder", {
                    ctx.startActivity(if (who == null) Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_INSERT).putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, t.number).putExtra(android.provider.ContactsContract.Intents.Insert.NAME, t.caller.name)
                        else Intent(ctx, MainActivity::class.java).setAction(com.adabala.parichayalu.data.HomeScreen.OPEN).putExtra("id", who.id).putExtra("note", !who.archived)); (ctx as? android.app.Activity)?.finish()
                }, Modifier.padding(top = 24.dp))
            }
            Spacer(Modifier.height(if (gone) 96.dp else 20.dp))
        }
        if (!gone) when {
            t.ringing -> Ringing(t, replying) { replying = it }
            t.state == Call.STATE_SELECT_PHONE_ACCOUNT -> Sims(t)
            else -> Talking(t, keys) { keys = it }
        }
    }
    Hub.waiting?.let { (call, rest) -> Ask("Send $rest?", "The number asks to send these digits now.", "Send", { Hub.waiting = null; call.postDialContinue(true) }) { Hub.waiting = null; call.postDialContinue(false) } }
}

/** Everyone on a group call: their photos, or their letters, close together with a clean edge between them. Tap one to talk alone or let them go. */
@Composable
private fun Together(t: Talk, telugu: Boolean) {
    val c = LocalPalette.current; val list = t.members; val shown = if (list.size > 5) list.take(4) else list
    val side = when (list.size) { 1 -> 176.dp; 2 -> 152.dp; 3 -> 128.dp; else -> 108.dp }
    var open by remember { mutableStateOf<Call?>(null) }
    @Composable fun One(m: Member) = Column(Modifier.width(side + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(side).clip(CircleShape).background(c.ground).clickable(enabled = m.canPart || m.canDrop, role = Role.Button, onClickLabel = "More") { open = m.call }.padding(5.dp).clip(CircleShape), contentAlignment = Alignment.Center) {
            val photo = portrait(m.number, m.who)
            if (photo != null) Image(photo, m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else if (m.who != null) Face(m.who, side, telugu, bright = true)
            else Box(Modifier.fillMaxSize().background(c.panel), contentAlignment = Alignment.Center) { Icon(Glyph.PERSON.icon, null, Modifier.size(side * 0.38f), tint = c.soft) }
            DropdownMenu(open == m.call, { open = null }) {
                if (m.canPart) DropdownMenuItem({ Text("Talk to them alone") }, { open = null; m.call.splitFromConference() })
                if (m.canDrop) DropdownMenuItem({ Text("End their call") }, { open = null; m.call.disconnect() })
            }
        }
        if (list.size > 1) Text(m.who?.name?.given?.ifEmpty { null } ?: m.name, style = Type.label, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
    // two side by side, three as a triangle, more in rows
    val rows = when (shown.size) { 3 -> listOf(shown.take(1), shown.drop(1)); in 0..2 -> listOf(shown); 5 -> listOf(shown.take(2), shown.drop(2)); else -> shown.chunked(2) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) { row.forEach { m -> key(m.call) { One(m) } } } }
        if (list.size > shown.size) Text("and ${list.size - shown.size} more", style = Type.label, color = c.soft)
    }
}

/** Nobody's photo: their letter, with a slow ring around it while the phone rings. */
@Composable
private fun Letter(t: Talk, telugu: Boolean, ringing: Boolean) {
    val c = LocalPalette.current
    val out = if (ringing) rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearOutSlowInEasing)), label = "out").value else 0f
    val tint = if (t.caller.spam) c.wash(Hangup) else c.calm(t.who?.id ?: t.number)
    Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
        if (ringing) Canvas(Modifier.matchParentSize()) { drawCircle(tint.on.copy(alpha = 0.22f * (1 - out)), size.minDimension / 2 * (0.65f + 0.35f * out)) }
        if (t.who != null) Face(t.who, 156.dp, telugu)
        else Box(Modifier.size(156.dp).clip(CircleShape).background(if (t.caller.spam) Hangup else c.panel), contentAlignment = Alignment.Center) { Icon((if (t.group) Glyph.CROWD else if (t.caller.spam) Glyph.BLOCK else Glyph.PERSON).icon, null, Modifier.size(60.dp), tint = if (t.caller.spam) Color.White else c.soft) }
    }
}

@Composable
private fun Big(glyph: Glyph, text: String, fill: Color, onClick: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    FilledIconButton(onClick, Modifier.size(76.dp).semantics { contentDescription = text }, shape = CircleShape, colors = IconButtonDefaults.filledIconButtonColors(containerColor = fill, contentColor = Color.White)) { Icon(glyph.icon, null, Modifier.size(30.dp)) }
    Text(text, style = Type.label, color = LocalPalette.current.ink, modifier = Modifier.padding(top = 8.dp).clearAndSetSemantics { })
}

@Composable
private fun Ringing(t: Talk, replying: Boolean, onReplying: (Boolean) -> Unit) {
    if (replying) Panel(Modifier.padding(bottom = 16.dp)) {
        val ctx = LocalContext.current
        remember { com.adabala.parichayalu.replies(ctx) }.forEach { r -> ListItem({ Text(r) }, Modifier.semantics { role = Role.Button }.then(Modifier.clickableRow { Hub.decline(t, r) }), colors = Clear) }
        Link("Back", { onReplying(false) }, Modifier.padding(start = 4.dp))
    } else {
        if (t.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT)) Link("Decline with a message", { onReplying(true) }, Modifier.padding(bottom = 12.dp), Glyph.CHAT)
        Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), horizontalArrangement = Arrangement.SpaceAround) { Big(Glyph.HANGUP, "Decline", Hangup) { Hub.decline(t) }; Big(Glyph.CALL, "Answer", Answer) { Hub.answer(t) } }
    }
}

@Composable
private fun Sims(t: Talk) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hub.sims(ctx).forEach { (sim, name) -> Pill(name, { Hub.choose(t, sim) }, Modifier.fillMaxWidth()) }
        Link("Cancel", { Hub.end(t) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Talking(t: Talk, keys: Boolean, onKeys: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val sound = Hub.sound
    var routes by remember { mutableStateOf(false) }
    val headset = sound != null && sound.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH != 0
    val held = Hub.talks.count { it.held }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Choice(Glyph.MIC_OFF, "Mute", sound?.isMuted == true) { Hub.mute(sound?.isMuted != true) }
            Choice(Glyph.KEYS, "Keypad", keys) { onKeys(!keys) }
            Box {
                val route = sound?.route
                Choice(if (route == CallAudioState.ROUTE_BLUETOOTH) Glyph.HEADSET else Glyph.SPEAKER, if (headset) "Sound" else "Speaker", route == CallAudioState.ROUTE_SPEAKER || route == CallAudioState.ROUTE_BLUETOOTH) {
                    if (headset) routes = true else Hub.route(if (route == CallAudioState.ROUTE_SPEAKER) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                }
                DropdownMenu(routes, { routes = false }) { listOf(CallAudioState.ROUTE_BLUETOOTH to "Bluetooth", CallAudioState.ROUTE_WIRED_OR_EARPIECE to "Phone", CallAudioState.ROUTE_SPEAKER to "Speaker").forEach { (r, name) -> DropdownMenuItem({ Text(name) }, { routes = false; Hub.route(r) }) } }
            }
        }
        if (!keys) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Choice(Glyph.PAUSE, if (t.held) "Resume" else "Hold", t.held, t.can(Call.Details.CAPABILITY_HOLD) && held < 2) { if (t.held) t.call.unhold() else t.call.hold() }
            Choice(Glyph.ADD, "Add call", false, t.live && Hub.talks.size < 2) { ctx.startActivity(Intent(ctx, MainActivity::class.java).setAction(com.adabala.parichayalu.ADD_CALL)) }
            Choice(Glyph.MERGE, "Join calls", false, t.canJoin) { Hub.join(t) }
        }
        Box(Modifier.padding(top = 8.dp, bottom = 16.dp)) { Big(Glyph.HANGUP, "End call", Hangup) { Hub.end(t) } }
    }
}

@Composable
private fun Choice(glyph: Glyph, text: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) = Column(Modifier.width(88.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val c = LocalPalette.current
    FilledTonalIconToggleButton(on, { onClick() }, Modifier.size(60.dp).semantics { contentDescription = text }, enabled, colors = IconButtonDefaults.filledTonalIconToggleButtonColors(containerColor = c.panel, contentColor = c.ink, checkedContainerColor = c.primary, checkedContentColor = c.scheme.onPrimary)) { Icon(glyph.icon, null) }
    Text(text, style = MaterialTheme.typography.labelMedium, color = if (enabled) c.soft else c.soft.copy(alpha = 0.5f), modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics { })
}

/** Tones for "press 1 for…". */
@Composable
private fun Tones(t: Talk, modifier: Modifier, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        Text(typed.takeLast(18).ifEmpty { t.name }, style = Type.title, color = LocalPalette.current.ink, maxLines = 1, modifier = Modifier.padding(bottom = 16.dp))
        Keys(Modifier.widthIn(max = 320.dp).padding(bottom = 16.dp)) { k -> typed += k; scope.launch { t.call.playDtmfTone(k); delay(160); t.call.stopDtmfTone() } }
    }
    androidx.activity.compose.BackHandler(onBack = close)
}

/** What you meant to do about them, and your notes: closed until you ask, since others may see the screen. */
@Composable
private fun Remember(p: com.adabala.parichayalu.core.Contact, t: Talk) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    val mode = remember { CallNotes.of(ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)) }; if (mode == CallNotes.NEVER) return
    var done by remember(t.call) { mutableStateOf(emptySet<String>()) }; var open by remember(t.call) { mutableStateOf(mode == CallNotes.ALWAYS) }
    val todo = p.followUps.sortedBy { it.on + it.at }; val notes = p.notes.filter { it.isNotBlank() }
    todo.firstOrNull { com.adabala.parichayalu.data.Alarm.key(p, it) !in done }?.let { f ->
        Panel(Modifier.padding(top = 16.dp)) { Row(Modifier.padding(start = 16.dp, end = 8.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Glyph.BELL.icon, null, Modifier.size(20.dp), tint = c.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) { Text(f.what, style = Type.body, color = c.ink, maxLines = 3, overflow = TextOverflow.Ellipsis); Text(niceDate(f.on) + if (f.at.isEmpty()) "" else ", " + timeText(f.at), style = Type.small, color = c.soft) }
            Link("Done", { val key = com.adabala.parichayalu.data.Alarm.key(p, f); done = done + key; val app = ctx.applicationContext
                Thread { runCatching { com.adabala.parichayalu.data.Alarm.done(app, key) }.onFailure { com.adabala.parichayalu.data.Trail.fault("ticking off a reminder", it) } }.start() })
        } }
    }
    if (notes.isNotEmpty()) {
        AssistChip({ open = !open }, { Text(if (open) "Hide notes" else if (notes.size == 1) "1 note" else "${notes.size} notes") }, Modifier.padding(top = 12.dp), leadingIcon = { Icon(Glyph.EDIT.icon, null, Modifier.size(18.dp)) }, colors = AssistChipDefaults.assistChipColors(containerColor = c.scheme.surfaceContainer))
        if (open) Panel(Modifier.padding(top = 4.dp)) { Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { notes.forEach { Text(it, style = Type.body, color = c.ink) } } }
    }
}
