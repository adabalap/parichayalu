package com.adabala.parichayalu.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.offset
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Notice
import com.adabala.parichayalu.R
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.core.Contact

/** The first thing anyone sees, and later the way to add more people. [first] is true while the book is empty. */
@Composable
fun BringScreen(m: AppModel, first: Boolean) {
    val c = LocalPalette.current
    val ground = Color(0xFFD80E5A)
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::openFile) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) m.go(Screen.Pick) else m.notice = Notice("Without that permission, use a file instead: export one from your current contacts app")
    }
    Column(Modifier.fillMaxSize().background(ground).safeDrawingPadding(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (!first) Row(Modifier.padding(start = 10.dp, top = 6.dp)) { IconTap(Glyph.BACK, "Back", m::back, tint = Color.White) }
            Column(Modifier.padding(horizontal = 24.dp)) {
                if (first) Image(painterResource(R.drawable.ic_front), null, Modifier.size(210.dp).offset(x = (-50).dp))
                Text(if (first) "Your book is empty. Who goes in it?" else "Who else goes in?", style = Type.title.copy(fontSize = Type.hero.fontSize * 0.8f, lineHeight = Type.hero.lineHeight * 0.82f), color = Color.White)
                Text(if (first) "Parichayalu hasn't looked at your phone's contacts. Nothing comes in until you choose." else "Anyone already in your book is left as they are.",
                    style = Type.body, color = Color.White, modifier = Modifier.padding(top = 12.dp, bottom = 20.dp))
            }
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice("Copy from this phone", "Pick everyone, or only some people", c.marigold, c.onMarigold) { if (m.allowed(Manifest.permission.READ_CONTACTS)) m.go(Screen.Pick) else ask.launch(Manifest.permission.READ_CONTACTS) }
            Choice("Open a file", "Google, Outlook, Samsung or a backup", Color.White, Color(0xFF2A1230)) { pickFile.launch(arrayOf("*/*")) }
            Choice("Add one person", "Type in a name and number", Color.Transparent, Color.White) { m.go(Screen.Edit(Contact(), isNew = true)) }
        }
    }
}

@Composable
private fun Choice(title: String, detail: String, fill: Color, on: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(fill).then(if (fill == Color.Transparent) Modifier.border(2.dp, on, shape) else Modifier)
        .clickable(role = Role.Button, onClick = onClick).heightIn(min = 76.dp).padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
        Text(title, style = Type.head, color = on); Text(detail, style = Type.small, color = on)
    }
}

@Composable
fun PickScreen(m: AppModel) {
    val c = LocalPalette.current
    LaunchedEffect(Unit) { m.loadPhone() }
    val all = m.phonePeople
    val here = remember(m.people) { m.people.map { it.id }.toSet() }
    var off by remember { mutableStateOf(emptySet<String>()) }
    var query by remember { mutableStateOf("") }
    val fresh = remember(all, here) { all.orEmpty().filter { it.bookId !in here } }
    val chosen = fresh.filter { it.key !in off }
    val shown = remember(fresh, query) { if (query.isBlank()) fresh else fresh.filter { it.name.contains(query.trim(), true) } }
    Column(Modifier.fillMaxSize().background(c.ground).safeDrawingPadding()) {
        TopBar(m::back) { if (fresh.isNotEmpty()) Link(if (chosen.isEmpty()) "Select all" else "Select none", { off = if (chosen.isEmpty()) emptySet() else fresh.map { it.key }.toSet() }) }
        Text("Copy from this phone", style = Type.title, color = c.ink, modifier = Modifier.padding(horizontal = 24.dp))
        Text(when {
            all == null -> "Reading names"
            fresh.isEmpty() && all.isEmpty() -> "This phone has no contacts to copy."
            fresh.isEmpty() -> "Everyone on this phone is already in your book."
            else -> "The originals stay where they are." + (if (fresh.size < all.size) " ${all.size - fresh.size} are already in your book." else "")
        }, style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        if (fresh.size > 8) Field("Find a name", query, { query = it }, Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(shown, key = { it.key }) { p ->
                val on = p.key !in off
                Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { off = if (it) off - p.key else off + p.key }.heightIn(min = 54.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, style = Type.body, color = c.ink, modifier = Modifier.weight(1f)); Checkbox(on, null)
                }
            }
        }
        Box(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
            if (fresh.isNotEmpty()) Pill(if (chosen.size == 1) "Copy 1 person" else "Copy ${chosen.size} people", { m.copyFromPhone(chosen) }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty() && m.busy == null)
        }
    }
}
