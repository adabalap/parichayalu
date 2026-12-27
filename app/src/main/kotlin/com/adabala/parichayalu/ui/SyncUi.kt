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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.adabala.parichayalu.data.PhoneAccount

/** Keeping this book and the phone's other apps in step, from one place. */
@Composable
fun SyncScreen(m: AppModel) {
    val c = LocalPalette.current; val ctx = LocalContext.current
    val may = m.allowed(Manifest.permission.READ_CONTACTS) && m.allowed(Manifest.permission.WRITE_CONTACTS)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) m.syncNow() else m.notice = Notice("Without contacts access there is nothing to sync with") }
    var chosen by remember { mutableStateOf<PhoneAccount?>(null) }
    LaunchedEffect(may) { m.loadAccounts() }
    val s = m.synced
    Scaffold(Modifier.glow(Rainbow[3].fill), containerColor = Color.Transparent, topBar = { TopBar("Sync", m::back, clear = true) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
            Panel { Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { Mark(Glyph.TURN, Rainbow[3].fill, 48.dp); Column(Modifier.padding(start = 14.dp)) {
                    Text(if (!may) "Not set up" else if (m.waiting.isNotEmpty()) "An account needs a look" else if (s == null) "Not checked yet" else if (s.nothing) "Everything is in step" else "A few things to look at", style = Type.strong, color = c.ink)
                    Text(m.syncedAt?.let { "Last synced ${whenCalled(it)}" } ?: "Swaps people with the apps on this phone", style = Type.small, color = c.soft) } }
                Pill("Sync now", { if (may) m.syncNow() else ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) }, Modifier.fillMaxWidth().padding(top = 14.dp), enabled = m.busy == null)
            } }
            if (s != null && !s.nothing) Section("Found in other apps") {
                if (m.arrivals.isNotEmpty()) Go(if (m.arrivals.size == 1) "1 new person" else "${m.arrivals.size} new people", "Saved by another app since you last looked", Glyph.PERSON, { m.go(Screen.Arrivals) })
                if (s.more.isNotEmpty()) Go("More for ${if (s.more.size == 1) "1 person" else "${s.more.size} people"}", "Numbers or emails that another app has and you don't", Glyph.ADD, { m.go(Screen.Preview("Details from other apps", s.more, offers = true)) })
                if (s.absent > 0) Go(if (s.absent == 1) "1 person isn't in your book" else "${s.absent} people aren't in your book", "Choose who to copy, if anyone", Glyph.CROWD, { m.go(Screen.Pick) })
            }
            if (m.hasWhatsApp || !m.onWhatsApp.isNullOrEmpty()) Section("WhatsApp") {
                val known = m.onWhatsApp; val here = remember(known, m.people) { m.people.filter(m::usesWhatsApp).map { it.id }.toSet() }
                if (known.isNullOrEmpty()) Text(if (known == null) "Tap Sync now to see who uses it." else "WhatsApp hasn't told this phone about anyone. In the phone's Settings, open Apps, WhatsApp, Permissions and allow Contacts. Then open WhatsApp once and sync again.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                else {
                    ListItem({ Text(if (here.size == 1) "1 of your people uses it" else "${here.size} of your people use it") }, Modifier.clickable(role = Role.Button) { m.look("On WhatsApp", here) }, supportingContent = { Text("See who") }, leadingContent = { AppMark(whatsAppIcon(), Glyph.CHAT, Color(0xFF128C7E)) }, colors = Clear)
                    if (m.whatsAppOnly.isNotEmpty()) Go(if (m.whatsAppOnly.size == 1) "Bring in 1 person" else "Bring in ${m.whatsAppOnly.size} people", "On WhatsApp, but not in your book: " + m.whatsAppOnly.take(3).joinToString(", ") { it.name.ifEmpty { "No name" } } + if (m.whatsAppOnly.size > 3) " and others" else "", Glyph.ADD, m::bringFromWhatsApp)
                }
                Text("WhatsApp shares only people whose numbers are saved. Someone you chat with but never saved stays inside WhatsApp until you save them there.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            Section("Keep in step") {
                Toggle("Share your people with other apps", if (m.sharing) "WhatsApp, the car and others follow your changes." else "Off. WhatsApp shows names from other apps only.", m.sharing) { on -> if (may) m.shareNames(on) else ask.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) }
                Toggle("Bring in new people by itself", "When another app saves someone new. You can undo it.", m.bringIn, m::bringInAlways)
            }
            if (m.accounts.isNotEmpty()) Section("Accounts on this phone") {
                Text("Tap one to choose whether people come from it, and whether your names go to it.", style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                m.accounts.forEach { a -> val late = m.waiting[a.key]?.size ?: 0
                    ListItem({ Text(a.title) }, Modifier.clickable(role = Role.Button) { if (late > 0) m.go(Screen.Outgoing(a, m.waiting.getValue(a.key))) else chosen = a }, supportingContent = { Column {
                        if (m.accounts.count { it.title == a.title } > 1 && a.name.isNotBlank()) Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (late > 0) "$late changes to look at first" else listOfNotNull("${a.people} people", if (a.key in m.notFrom) "not used" else null, if (a.key in m.sendTo) "follows your book" else null).joinToString(", "), color = if (late > 0) c.primary else c.soft) } },
                        leadingContent = { AppMark(rememberAppIcon(a.app.takeIf { !a.local }), if (a.local) Glyph.CALL else Glyph.PERSON, Rainbow[a.title.length % Rainbow.size].fill) }, trailingContent = { Icon(Glyph.MORE.icon, null, tint = c.soft) }, colors = Clear) }
            }
            Text("Your book leads. Apps that read this phone's contacts are shown your names, with nothing sent to any account. An account itself changes only if you turn that on, and nobody is ever deleted from one.", style = Type.small, color = c.soft, modifier = Modifier.padding(16.dp))
        }
    }
    chosen?.let { a -> AccountSheet(m, m.accounts.firstOrNull { it.key == a.key } ?: a) { chosen = null } }
}

/** What one account gives, and what it is given. */
@Composable
private fun AccountSheet(m: AppModel, a: PhoneAccount, close: () -> Unit) = Sheet(a.title, close) {
    val c = LocalPalette.current; val ctx = LocalContext.current; val back = m.changedIn[a.key] ?: 0
    if (a.name.isNotBlank() && !a.whatsApp && !a.local) Text(a.name, style = Type.small, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp))
    Toggle("Take people from it", if (a.key in m.notFrom) "Off. Nobody is brought in from here, and Sync doesn't look at it." else "New people and missing numbers can come in from here.", a.key !in m.notFrom) { on -> m.takeFrom(a, on) }
    if (a.takesChanges) Toggle("Keep it up to date with your book", (if (a.local) "Your names and numbers replace the old names there. They stay on this phone." else "Your names and numbers replace the old names there. ${a.title} then has them on its servers and your other devices.") + " You'll see the first list before anything changes.", a.key in m.sendTo) { on ->
        if (!on) m.stopSending(a) else if (!m.allowed(Manifest.permission.WRITE_CONTACTS)) m.notice = Notice("Tap Sync now first, and allow contacts") else { close(); m.lookAt(a) } }
    else if (a.whatsApp) { Text("It can't be changed directly. It shows the names in this phone's contacts, and yours come first there. WhatsApp can take a while to notice, and opening its own contact list and choosing Refresh usually helps.", style = Type.small, color = c.soft, modifier = Modifier.padding(16.dp))
        Link("Open WhatsApp", { (ctx.packageManager.getLaunchIntentForPackage("com.whatsapp") ?: ctx.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b"))?.let { ctx.open(it) } }, Modifier.padding(start = 4.dp)) }
    else Text("${a.title} doesn't take changes from other apps. This phone still shows your names, not the ones from there.", style = Type.small, color = c.soft, modifier = Modifier.padding(16.dp))
    if (back > 0) ListItem({ Text("Put the old names back") }, Modifier.clickable(role = Role.Button) { close(); m.putBack(a) }, supportingContent = { Text("Returns the $back cards this app changed, and stops updating it") }, leadingContent = { Mark(Glyph.HISTORY, c.soft) }, colors = Clear)
}

/** Every card that would change in an account, before it does. */
@Composable
fun OutgoingScreen(m: AppModel, s: Screen.Outgoing) {
    val c = LocalPalette.current
    var off by remember { mutableStateOf(emptySet<Long>()) }
    val (no, yes) = s.edits.partition { it.card.raw in off }
    Scaffold(topBar = { TopBar(if (s.account.local) "Update this phone" else "Update ${s.account.title}", m::back, close = true) { Button({ m.back(); m.sendNow(s.account, yes, no) }, Modifier.padding(end = 8.dp), enabled = yes.isNotEmpty() && m.busy == null) { Text("Update ${yes.size}") } } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(if (s.account.local) "These change on this phone" else "These change in ${s.account.title}, on every device that uses it", style = Type.strong, color = c.ink); Text("Untick any to leave alone for good. You can put the old names back later.", style = Type.small, color = c.soft) }
                Link(if (off.isEmpty()) "Untick all" else "Tick all", { off = if (off.isEmpty()) s.edits.map { it.card.raw }.toSet() else emptySet() }) } }
            items(s.edits, key = { it.card.raw }) { e -> val on = e.card.raw !in off
                ListItem({ Text(e.who.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.toggleable(on, role = Role.Checkbox) { off = if (it) off - e.card.raw else off + e.card.raw },
                    supportingContent = { Text(listOfNotNull(e.name?.let { "Was " + e.card.name.ifEmpty { "without a name" } }, e.numbers.takeIf { it.isNotEmpty() }?.let { "Adds " + it.joinToString(", ") }).joinToString("\n"), color = if (on) c.primary else c.soft) }, leadingContent = { Face(e.who, 44.dp, m.teluguLetters) }, trailingContent = { Checkbox(on, null) }, colors = Clear) }
        }
    }
}
