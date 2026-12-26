@file:OptIn(ExperimentalMaterial3Api::class)

package com.adabala.parichayalu.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.data.Keeper
import com.adabala.parichayalu.data.Readers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Keeping this book and the phone's other apps in step, from one place. */
@Composable
fun SyncScreen(m: AppModel) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    val may = m.allowed(Manifest.permission.READ_CONTACTS) && m.allowed(Manifest.permission.WRITE_CONTACTS)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) m.syncNow() else m.notice = Notice("Without contacts access there is nothing to sync with") }
    val keepers by produceState<List<Keeper>>(emptyList(), m.synced, may) { if (may) value = withContext(Dispatchers.IO) { runCatching { Readers(ctx.applicationContext).keepers() }.getOrDefault(emptyList()) } }
    val s = m.synced
    Scaffold(Modifier.glow(Rainbow[3].fill), containerColor = Color.Transparent, topBar = { TopBar("Sync", m::back, clear = true) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Panel { Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Mark(Glyph.TURN, Rainbow[3].fill, 48.dp); Column(Modifier.padding(start = 14.dp)) {
                    Text(if (!may) "Not set up" else if (s == null) "Not checked yet" else if (s.nothing) "Everything is in step" else "A few things to look at", style = Type.strong, color = c.ink)
                    Text(m.syncedAt?.let { "Last synced ${whenCalled(it)}" } ?: "Swaps people with the apps on this phone", style = Type.small, color = c.soft) } }
                Pill("Sync now", { if (may) m.syncNow() else ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) }, Modifier.fillMaxWidth().padding(top = 14.dp), enabled = m.busy == null)
            } }
            if (s != null && !s.nothing) Section("Found in other apps") {
                if (m.arrivals.isNotEmpty()) Go(if (m.arrivals.size == 1) "1 new person" else "${m.arrivals.size} new people", "Saved by another app since you last looked", Glyph.PERSON, { m.go(Screen.Arrivals) })
                if (s.more.isNotEmpty()) Go("More for ${if (s.more.size == 1) "1 person" else "${s.more.size} people"}", "Numbers or emails that another app has and you don't", Glyph.ADD, { m.go(Screen.Preview("Details from other apps", s.more)) })
                if (s.absent > 0) Go(if (s.absent == 1) "1 person isn't in your book" else "${s.absent} people aren't in your book", "Choose who to copy, if anyone", Glyph.CROWD, { m.go(Screen.Pick) })
            }
            if (m.hasWhatsApp || !m.onWhatsApp.isNullOrEmpty()) Section("WhatsApp") {
                val known = m.onWhatsApp; val here = remember(known, m.people) { m.people.filter(m::usesWhatsApp).map { it.id }.toSet() }
                if (known.isNullOrEmpty()) Text(if (known == null) "Tap Sync now to see who uses it." else "WhatsApp hasn't told this phone about anyone. In the phone's Settings, open Apps, WhatsApp, Permissions and allow Contacts. Then open WhatsApp once and sync again.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                else {
                    Go(if (here.size == 1) "1 of your people uses it" else "${here.size} of your people use it", "See who", Glyph.CHAT, { m.look("On WhatsApp", here) })
                    if (m.whatsAppOnly.isNotEmpty()) Go(if (m.whatsAppOnly.size == 1) "Bring in 1 person" else "Bring in ${m.whatsAppOnly.size} people", "On WhatsApp, but not in your book: " + m.whatsAppOnly.take(3).joinToString(", ") { it.name.ifEmpty { "No name" } } + if (m.whatsAppOnly.size > 3) " and others" else "", Glyph.ADD, m::bringFromWhatsApp)
                }
                Text("WhatsApp shares only people whose numbers are saved. Someone you chat with but never saved stays inside WhatsApp until you save them there.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            Section("Keep in step") {
                Toggle("Share your people with other apps", if (m.sharing) "WhatsApp, the car and others follow your changes." else "Off. WhatsApp shows names from other apps only.", m.sharing) { on -> if (may) m.shareNames(on) else ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) }
                Toggle("Bring in new people by itself", "When another app saves someone new. You can undo it.", m.bringIn, m::bringInAlways)
            }
            if (keepers.isNotEmpty()) Section("On this phone now") { keepers.forEach { k -> ListItem({ Text(k.name) }, trailingContent = { Text("${k.people}", style = Type.label, color = c.soft) }, colors = Clear) } }
            Text("Nothing is written into your Google, Outlook or Samsung accounts, because they would send it to their servers. To put your people there yourself, export a file from Organise.", style = Type.small, color = c.soft, modifier = Modifier.padding(16.dp))
        }
    }
}
