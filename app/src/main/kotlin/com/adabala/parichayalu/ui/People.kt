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
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, caps: KeyboardCapitalization = KeyboardCapitalization.None, lines: Int = 1) {
    val c = LocalPalette.current
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, textStyle = Type.body, singleLine = lines == 1, minLines = lines, shape = RoundedCornerShape(20.dp),
        keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = keyboard),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.rani, unfocusedBorderColor = c.soft, focusedLabelColor = c.rani, cursorColor = c.rani))
}

@Composable
fun PeopleScreen(m: AppModel, focus: Boolean) {
    val c = LocalPalette.current
    var query by remember { mutableStateOf("") }
    val box = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (focus) box.requestFocus() }
    val found = remember(m.search, query) { m.search.find(query) }
    Column(Modifier.fillMaxSize().background(c.ground).safeDrawingPadding()) {
        TopBar(m::back) { Link("Add", { m.go(Screen.Bring) }) }
        Text(if (query.isBlank()) (if (m.people.size == 1) "1 person" else "${m.people.size} people") else "${found.size} found", style = Type.title, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp))
        Field("Name, తెలుగు, place, note or number", query, { query = it }, Modifier.padding(horizontal = 24.dp, vertical = 8.dp).focusRequester(box))
        LazyColumn(Modifier.weight(1f)) {
            items(found, key = { it.id }) { p ->
                PersonRow(p, m.teluguLetters, { m.go(Screen.Person(p.id)) }, Modifier.animateItem()) {
                    if (p.privacy == Privacy.PRIVATE) Text("Private", style = Type.small, color = c.soft)
                    IconTap(if (p.starred) Glyph.STAR_ON else Glyph.STAR, if (p.starred) "Remove ${p.label} from close people" else "Add ${p.label} to close people", { m.save(p.copy(starred = !p.starred)) }, tint = if (p.starred) c.rani else c.soft)
                }
            }
            if (found.isEmpty()) item { Text("Nobody matches. Try a place, a job or something from your notes.", style = Type.body, color = c.ink, modifier = Modifier.padding(24.dp)) }
        }
    }
}

private fun Context.open(vararg options: Intent): Boolean {
    for (i in options) try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: ActivityNotFoundException) { }
    return false
}

fun niceDate(iso: String): String = runCatching {
    if (iso.startsWith("--")) LocalDate.parse("2000-" + iso.drop(2)).format(DateTimeFormatter.ofPattern("d MMMM"))
    else LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMMM yyyy"))
}.getOrDefault(iso)

@Composable
fun PersonScreen(m: AppModel, p: Contact) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    val hue = powder(p.id)
    var linking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    fun missing() { m.notice = Notice("No app on this phone can do that") }
    Column(Modifier.fillMaxSize().background(c.ground).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).background(hue.fill)) {
            if (p.photo?.base64.isNullOrEmpty()) Text(Telugu.initial(p.label, m.teluguLetters), style = Type.hero.copy(fontSize = Type.hero.fontSize * 4.6f, lineHeight = Type.hero.fontSize * 4.8f), color = hue.on.copy(alpha = 0.2f),
                maxLines = 1, softWrap = false, modifier = Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 4.dp).height(268.dp))
            Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 6.dp)) {
                IconTap(Glyph.BACK, "Back", m::back, tint = hue.on); Spacer(Modifier.weight(1f))
                IconTap(if (p.starred) Glyph.STAR_ON else Glyph.STAR, if (p.starred) "Remove from close people" else "Add to close people", { m.save(p.copy(starred = !p.starred)) }, tint = hue.on)
                IconTap(Glyph.EDIT, "Edit", { m.go(Screen.Edit(p, false)) }, tint = hue.on)
            }
            Column(Modifier.align(Alignment.BottomStart).statusBarsPadding().padding(top = 62.dp, bottom = 22.dp)) {
                if (!p.photo?.base64.isNullOrEmpty()) Face(p, 112.dp, m.teluguLetters, Modifier.padding(horizontal = 24.dp).border(3.dp, hue.on, CircleShape))
                Text(p.label, style = if (p.label.length > 14) Type.title else Type.hero, color = hue.on, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp))
                val line = m.upcoming.firstOrNull { it.contact.id == p.id }?.let(::describe) ?: listOf(p.jobTitle, p.company).filter { it.isNotEmpty() }.joinToString(", ")
                if (line.isNotEmpty()) Text(line, style = Type.body, color = hue.on, modifier = Modifier.padding(horizontal = 24.dp))
            }
        }
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 24.dp)) {
            if (m.lapsed.any { it.id == p.id }) Column(Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.marigold).padding(18.dp)) {
                Text("Temporary until ${niceDate(p.expiresOn)}. Still need them?", style = Type.strong, color = c.onMarigold)
                Row { Link("Keep", { m.save(p.copy(expiresOn = ""), "Kept") }, color = c.onMarigold); Link("Delete", { m.back(); m.delete(listOf(p.id), "${p.label} deleted") }, color = c.onMarigold) }
            }
            if (p.phones.isNotEmpty()) Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val number = (p.phones.firstOrNull { it.primary } ?: p.phones.first()).value
                Pill("Call", { if (!ctx.open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))) missing() }, Modifier.weight(1f))
                m.whatsApp(p)?.let { link ->
                    fun wa(pkg: String?) = Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(pkg)
                    Pill("WhatsApp", { if (!ctx.open(wa("com.whatsapp"), wa("com.whatsapp.w4b"), wa(null))) missing() }, Modifier.weight(1.25f), solid = false)
                }
                Pill("SMS", { if (!ctx.open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))) missing() }, Modifier.weight(0.85f), solid = false)
            }
            if (p.notes.isNotEmpty()) Section("Remember") { p.notes.forEach { Text(it, style = Type.body, color = c.ink, modifier = Modifier.padding(bottom = 6.dp)) } }
            Section("${p.name.given.ifEmpty { p.label }}'s people") {
                p.relations.forEachIndexed { i, r ->
                    val other = m.person(r.targetId)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (other != null) Modifier.clickable(role = Role.Button) { m.go(Screen.Person(other.id)) } else Modifier).heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (other != null) { Face(other, 44.dp, m.teluguLetters); Spacer(Modifier.width(14.dp)) }
                        Column(Modifier.weight(1f)) { Text(other?.label ?: r.name, style = Type.strong, color = c.ink); if (r.type.isNotEmpty()) Text(r.type.replaceFirstChar(Char::uppercase), style = Type.small, color = c.soft) }
                        IconTap(Glyph.CLOSE, "Remove link to ${other?.label ?: r.name}", { m.unrelate(p, i) }, tint = c.soft)
                    }
                }
                Link("Link someone", { linking = true }, Modifier.offset(x = (-8).dp))
            }
            val details = p.phones.map { it.label.ifEmpty { "Phone" } to it.value } + p.emails.map { it.label.ifEmpty { "Email" } to it.value } +
                p.addresses.map { a -> a.label.ifEmpty { "Address" } to listOf(a.poBox, a.extended, a.street, a.city, a.region, a.postcode, a.country).filter { it.isNotEmpty() }.joinToString(", ") } +
                p.dates.map { it.label.ifEmpty { "Date" } to niceDate(it.value) } + p.websites.map { "Website" to it.value } + p.ims.map { it.label.ifEmpty { "Chat" } to it.value } +
                p.nicknames.map { "Also known as" to it } + p.departments.map { "Department" to it } + p.groups.map { "Group" to it } +
                (if (p.expiresOn.isNotEmpty()) listOf("Temporary until" to niceDate(p.expiresOn)) else emptyList())
            if (details.isNotEmpty()) Section("Details") {
                details.forEachIndexed { i, (label, value) ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    Column(Modifier.padding(vertical = 9.dp)) { Text(label.replaceFirstChar(Char::uppercase), style = Type.small, color = c.soft); androidx.compose.foundation.text.selection.SelectionContainer { Text(value, style = Type.body, color = c.ink) } }
                }
            }
            Visibility(m, p)
            Link("Delete ${p.label}", { deleting = true }, Modifier.padding(top = 18.dp).offset(x = (-8).dp))
        }
    }
    // keeps the clock readable when the page scrolls under it
    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(hue.fill))
    if (linking) LinkDialog(m, p) { linking = false }
    if (deleting) Ask("Delete ${p.label}?", "They leave your book" + (if (m.sharing) ", caller ID and WhatsApp" else "") + ". You can bring them back from History.", "Delete", { deleting = false; m.back(); m.delete(listOf(p.id), "${p.label} deleted") }) { deleting = false }
}

@Composable
private fun Visibility(m: AppModel, p: Contact) {
    val c = LocalPalette.current
    val options = listOf(Privacy.PRIVATE to "Nothing", Privacy.NAME_AND_NUMBER to "Name and number", Privacy.FULL to "All details")
    Column(Modifier.padding(top = 26.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.panel).padding(18.dp)) {
        Text("What other apps see", style = Type.head, color = c.ink)
        if (!m.sharing) {
            Text("Nothing at the moment. Sharing is off for your whole book.", style = Type.small, color = c.soft, modifier = Modifier.padding(top = 4.dp))
            Link("Sharing settings", { m.go(Screen.Settings) }, Modifier.offset(x = (-8).dp))
        } else {
            Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (v, label) ->
                    val on = p.privacy == v
                    val back by animateColorAsState(if (on) c.marigold else c.ground, label = "choice")
                    Box(Modifier.weight(1f).heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp)).background(back).clickable(role = Role.RadioButton) { m.save(p.copy(privacy = v)) }.padding(6.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = Type.small.copy(fontWeight = Type.strong.fontWeight), color = if (on) c.onMarigold else c.ink, textAlign = TextAlign.Center)
                    }
                }
            }
            Text(when (p.privacy) {
                Privacy.PRIVATE -> "Calls will show as a number, and WhatsApp won't know the name."
                Privacy.NAME_AND_NUMBER -> "Caller ID and WhatsApp work. Everything else stays here."
                Privacy.FULL -> "Numbers, emails, addresses and work. Notes and links stay here."
            }, style = Type.small, color = c.soft, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
fun Ask(title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(onDismissRequest = onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text(yes) } }, dismissButton = { TextButton(onNo) { Text("Cancel") } })

private val Kinds = listOf("spouse", "parent", "child", "sibling", "relative", "friend", "neighbour", "colleague", "manager", "assistant", "introduced by")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkDialog(m: AppModel, p: Contact, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var other by remember { mutableStateOf<Contact?>(null) }
    val c = LocalPalette.current
    AlertDialog(onDismissRequest = close, title = { Text(other?.let { "${it.label} is ${p.name.given.ifEmpty { p.label }}'s" } ?: "Link who?") }, confirmButton = {}, dismissButton = { TextButton(close) { Text("Cancel") } }, text = {
        if (other == null) Column {
            Field("Find a name", query, { query = it })
            m.search.find(query).filter { it.id != p.id }.take(5).forEach { o ->
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { other = o }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) { Face(o, 40.dp, m.teluguLetters); Text(o.label, style = Type.body, color = c.ink, modifier = Modifier.padding(start = 12.dp)) }
            }
        } else FlowRow(Modifier.verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Kinds.forEach { k -> Box(Modifier.clip(RoundedCornerShape(24.dp)).background(c.ground).clickable(role = Role.Button) { m.relate(p.id, other!!.id, k); close() }.heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 11.dp)) { Text(k.replaceFirstChar(Char::uppercase), style = Type.strong, color = c.ink) } }
        }
    })
}
