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
    var picking by remember { mutableStateOf(false) }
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
        dates = if (birthday == oldBirthday) start.dates else (if (birthday.isEmpty()) emptyList() else listOf(Entry(birthday, "birthday"))) + start.dates.filter { it.label != "birthday" },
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
                    var open by remember { mutableStateOf(false) }
                    Box {
                        Link(e.label.ifEmpty { "Type" }.replaceFirstChar(Char::uppercase), { open = true }, Modifier.padding(top = 6.dp))
                        DropdownMenu(open, { open = false }) { PhoneLabels.forEach { l -> DropdownMenuItem({ Text(l.replaceFirstChar(Char::uppercase)) }, { phones[i] = e.copy(label = l); open = false }) } }
                    }
                }
            }
            Link("Another number", { phones += Entry("", "mobile") }, glyph = Glyph.ADD)
            Field("What to remember", notes, { notes = it }, caps = KeyboardCapitalization.Sentences, lines = 3)
            Text("Where you met, what they do, who introduced you. You can search for any of it later.", style = Type.small, color = c.soft)
            emails.forEachIndexed { i, e -> Field("Email", e.value, { emails[i] = e.copy(value = it) }, keyboard = KeyboardType.Email) }
            Field("Work", job, { job = it }, caps = KeyboardCapitalization.Sentences)
            Field("Company", company, { company = it }, caps = KeyboardCapitalization.Words)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Birthday", style = Type.small, color = c.soft); Text(if (birthday.isEmpty()) "Not set" else niceDate(birthday), style = Type.body, color = c.ink) }
                if (birthday.isNotEmpty()) Link("Clear", { birthday = "" })
                Link("Choose", { picking = true })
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
    if (picking) {
        val from = runCatching { LocalDate.parse(if (birthday.startsWith("--")) "2000-" + birthday.drop(2) else birthday) }.getOrDefault(LocalDate.of(1990, 1, 1))
        val state = rememberDatePickerState(from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), yearRange = 1900..LocalDate.now().year, initialDisplayMode = DisplayMode.Input)
        DatePickerDialog({ picking = false }, { TextButton({ state.selectedDateMillis?.let { birthday = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }; picking = false }) { Text("Set") } },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } }) { DatePicker(state) }
    }
    if (leaving) Ask("Leave without saving?", "Your changes to ${now.label.ifEmpty { "this person" }} will be lost.", "Leave", { leaving = false; m.back() }) { leaving = false }
}
