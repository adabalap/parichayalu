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
import java.time.format.DateTimeFormatter

private val PlaceLabels = listOf("home", "work", "other")
private val PhoneLabels = listOf("mobile", "home", "work", "main", "other")

@Composable
fun EditScreen(m: AppModel, start: Contact, isNew: Boolean) {
    val c = LocalPalette.current
    val ctx = LocalContext.current
    val oldBirthday = start.dates.firstOrNull { it.label == "birthday" }?.value.orEmpty()
    val nameless = start.name.full.isEmpty()
    var given by remember { mutableStateOf(if (nameless) start.displayName else start.name.given) }
    var family by remember { mutableStateOf(start.name.family) }
    val phones = remember { mutableStateListOf<Entry>().apply { addAll(start.phones.ifEmpty { listOf(Entry("", "mobile")) }) } }
    val emails = remember { mutableStateListOf<Entry>().apply { addAll(start.emails.ifEmpty { listOf(Entry("")) }) } }
    var notes by remember { mutableStateOf(start.notes.joinToString("\n\n")) }
    var company by remember { mutableStateOf(start.company) }
    var job by remember { mutableStateOf(start.jobTitle) }
    var birthday by remember { mutableStateOf(oldBirthday) }
    var expires by remember { mutableStateOf(start.expiresOn) }
    var photo by remember { mutableStateOf(start.photo) }
    /** Which date the calendar is open for: null none, -1 the birthday, otherwise a place in [dates]. */
    var picking by remember { mutableStateOf<Int?>(null) }
    val addresses = remember { mutableStateListOf<Address>().apply { addAll(start.addresses) } }
    val websites = remember { mutableStateListOf<Entry>().apply { addAll(start.websites) } }
    val others = start.dates.filter { it.label != "birthday" }
    val dates = remember { mutableStateListOf<Entry>().apply { addAll(others) } }
    var nicknames by remember { mutableStateOf(start.nicknames.joinToString(", ")) }
    var more by remember { mutableStateOf(addresses.isNotEmpty() || websites.isNotEmpty() || dates.isNotEmpty() || nicknames.isNotEmpty()) }
    var leaving by remember { mutableStateOf(false) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photo = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull()?.let { com.adabala.parichayalu.data.PhoneContacts.shrink(it) } ?: photo.also { m.notice = Notice("That picture could not be opened") }
    }

    // Only what this screen shows is changed. Everything else on the contact is carried over.
    fun result() = start.copy(
        name = if (nameless && given == start.displayName && family.isEmpty()) start.name else start.name.copy(given = given, family = family),
        displayName = if (given == (if (nameless) start.displayName else start.name.given) && family == start.name.family) start.displayName else "",
        phones = phones.filter { it.value.isNotBlank() }, emails = emails.filter { it.value.isNotBlank() },
        notes = if (notes == start.notes.joinToString("\n\n")) start.notes else listOf(notes), company = company, jobTitle = job,
        dates = if (birthday == oldBirthday && dates.toList() == others) start.dates
            else (if (birthday == oldBirthday) start.dates.filter { it.label == "birthday" } else if (birthday.isEmpty()) emptyList() else listOf(Entry(birthday, "birthday"))) + dates.filter { it.value.isNotEmpty() }.map { it.copy(label = it.label.ifBlank { "other" }) },
        addresses = addresses.toList(), websites = websites.filter { it.value.isNotBlank() },
        nicknames = if (nicknames == start.nicknames.joinToString(", ")) start.nicknames else nicknames.split(','),
        expiresOn = expires, photo = photo,
    ).tidy()
    val now = result()
    val changed = now != start.tidy() || (isNew && start.hasContent)
    fun leave() { if (changed) leaving = true else m.back() }
    BackHandler { leave() }

    Scaffold(topBar = {
        TopBar(if (isNew) "Who is it?" else "Edit", ::leave, close = true) { Button({ m.save(now) { m.back(); if (isNew) m.go(Screen.Person(now.id)) } }, Modifier.padding(end = 8.dp), enabled = now.hasContent && changed) { Text("Save") } }
    }) { pad ->
        Column(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (now.label.isNotEmpty() || photo != null) Face(now, 72.dp, m.teluguLetters)
                Link(if (photo == null) "Add a photo" else "Change photo", { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                if (photo != null) Link("Remove", { photo = null })
            }
            Field("Name", given, { given = it }, caps = KeyboardCapitalization.Words)
            Field("Family name", family, { family = it }, caps = KeyboardCapitalization.Words)
            phones.forEachIndexed { i, e ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Field("Number", e.value, { phones[i] = e.copy(value = it) }, Modifier.weight(1f), KeyboardType.Phone)
                    LabelMenu(e.label, PhoneLabels) { phones[i] = e.copy(label = it) }
                }
            }
            Link("Another number", { phones += Entry("", "mobile") }, glyph = Glyph.ADD)
            Field("What to remember", notes, { notes = it }, caps = KeyboardCapitalization.Sentences, lines = 3)
            Text("Where you met, what they do, who introduced you. You can search for any of it later.", style = Type.small, color = c.soft)
            emails.forEachIndexed { i, e -> Field("Email", e.value, { emails[i] = e.copy(value = it) }, keyboard = KeyboardType.Email) }
            if (emails.last().value.isNotBlank()) Link("Another email", { emails += Entry("") }, glyph = Glyph.ADD)
            Field("Work", job, { job = it }, caps = KeyboardCapitalization.Sentences)
            Field("Company", company, { company = it }, caps = KeyboardCapitalization.Words)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Birthday", style = Type.small, color = c.soft); Text(if (birthday.isEmpty()) "Not set" else niceDate(birthday), style = Type.body, color = c.ink) }
                if (birthday.isNotEmpty()) Link("Clear", { birthday = "" })
                Link("Choose", { picking = -1 })
            }
            if (!more) Link("Address, website, other dates", { more = true; if (addresses.isEmpty()) addresses += Address(label = "home") }, glyph = Glyph.ADD)
            else {
                addresses.forEachIndexed { i, a ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(c.scheme.surfaceContainer)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text("Address", style = Type.strong, color = c.ink, modifier = Modifier.weight(1f)); LabelMenu(a.label, PlaceLabels) { addresses[i] = a.copy(label = it) }; IconTap(Glyph.CLOSE, "Remove address", { addresses.removeAt(i) }) }
                            Field("House and street", a.street, { addresses[i] = a.copy(street = it) }, caps = KeyboardCapitalization.Words, lines = 2)
                            Field("City or town", a.city, { addresses[i] = a.copy(city = it) }, caps = KeyboardCapitalization.Words)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field("State", a.region, { addresses[i] = a.copy(region = it) }, Modifier.weight(1.3f), caps = KeyboardCapitalization.Words); Field("PIN code", a.postcode, { addresses[i] = a.copy(postcode = it) }, Modifier.weight(1f)) }
                            Field("Country", a.country, { addresses[i] = a.copy(country = it) }, caps = KeyboardCapitalization.Words)
                        }
                    }
                }
                websites.forEachIndexed { i, w -> Row(verticalAlignment = Alignment.CenterVertically) { Field("Website", w.value, { websites[i] = w.copy(value = it) }, Modifier.weight(1f), KeyboardType.Uri); IconTap(Glyph.CLOSE, "Remove website", { websites.removeAt(i) }) } }
                dates.forEachIndexed { i, d ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Field("What day is it?", d.label, { dates[i] = d.copy(label = it) }, Modifier.weight(1f), caps = KeyboardCapitalization.Sentences)
                        Link(if (d.value.isEmpty()) "Choose" else niceDate(d.value), { picking = i }); IconTap(Glyph.CLOSE, "Remove date", { dates.removeAt(i) })
                    }
                }
                Field("Also known as", nicknames, { nicknames = it }, caps = KeyboardCapitalization.Words)
                FlowRow { Link("Address", { addresses += Address(label = "home") }, glyph = Glyph.ADD); Link("Website", { websites += Entry("") }, glyph = Glyph.ADD); Link("Date", { dates += Entry("", "anniversary") }, glyph = Glyph.ADD) }
            }
            Text("Keep them", style = Type.strong, color = c.ink, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val today = LocalDate.now()
                val options = listOf("Always" to "", "A week" to today.plusWeeks(1).toString(), "A month" to today.plusMonths(1).toString(), "A year" to today.plusYears(1).toString())
                val shown = if (options.any { it.second == expires }) options else options + ("Until ${niceDate(expires)}" to expires)
                shown.forEach { (label, v) ->
                    FilterChip(v == expires, { expires = v }, { Text(label) }, leadingIcon = if (v == expires) ({ Icon(Glyph.CHECK.icon, null, Modifier.size(18.dp)) }) else null)
                }
            }
            if (expires.isNotEmpty()) Text("After that, other apps stop seeing them and you'll be asked whether to delete them.", style = Type.small, color = c.soft)
        }
    }
    picking?.let { which ->
        val old = if (which < 0) birthday else dates.getOrNull(which)?.value.orEmpty()
        val from = runCatching { LocalDate.parse(if (old.startsWith("--")) "2000-" + old.drop(2) else old) }.getOrDefault(if (which < 0) LocalDate.of(1990, 1, 1) else LocalDate.now())
        val state = rememberDatePickerState(from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), yearRange = 1900..LocalDate.now().year + 10, initialDisplayMode = DisplayMode.Input)
        DatePickerDialog({ picking = null }, { TextButton({
            state.selectedDateMillis?.let { val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString(); if (which < 0) birthday = d else dates[which] = dates[which].copy(value = d) }; picking = null
        }) { Text("Set") } }, dismissButton = { TextButton({ picking = null }) { Text("Cancel") } }) { DatePicker(state) }
    }
    if (leaving) Ask("Leave without saving?", "Your changes to ${now.label.ifEmpty { "this person" }} will be lost.", "Leave", { leaving = false; m.back() }) { leaving = false }
}

@Composable
private fun LabelMenu(label: String, options: List<String>, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Link(label.ifEmpty { "Type" }.replaceFirstChar(Char::uppercase), { open = true })
        DropdownMenu(open, { open = false }) { (options + label).filter { it.isNotEmpty() }.distinct().forEach { l -> DropdownMenuItem({ Text(l.replaceFirstChar(Char::uppercase)) }, { onPick(l); open = false }) } }
    }
}
