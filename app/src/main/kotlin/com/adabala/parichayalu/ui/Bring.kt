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

/** The first thing anyone sees, and later the way to add more people. [first] is true while the book is empty. */
@Composable
fun BringScreen(m: AppModel, first: Boolean) {
    val c = LocalPalette.current
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(m::openFile) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) m.go(Screen.Pick) else m.notice = Notice("Without that permission, use a file instead: export one from your current contacts app")
    }
    Scaffold(topBar = { if (!first) TopBar("Add people", m::back) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (first) {
                Box(Modifier.padding(top = 24.dp).size(112.dp).clip(RoundedCornerShape(32.dp))) {
                    Image(painterResource(R.drawable.ic_back), null, Modifier.fillMaxSize()); Image(painterResource(R.drawable.ic_front), null, Modifier.requiredSize(160.dp))
                }
                Text("Your book is empty. Who goes in it?", style = MaterialTheme.typography.displaySmall, color = c.ink, modifier = Modifier.padding(top = 12.dp))
            }
            Text(if (first) "Parichayalu hasn't looked at your phone's contacts. Nothing comes in until you choose." else "Anyone already in your book is left as they are.", style = Type.body, color = c.soft, modifier = Modifier.padding(bottom = 16.dp))
            Choice(Glyph.PERSON, "Copy from this phone", "Pick everyone, or only some people", true) { if (m.allowed(Manifest.permission.READ_CONTACTS)) m.go(Screen.Pick) else ask.launch(Manifest.permission.READ_CONTACTS) }
            Choice(Glyph.LIST, "Open a file", "Google, Outlook, Samsung or a backup", false) { pickFile.launch(arrayOf("*/*")) }
            Choice(Glyph.ADD, "Add one person", "Type in a name and number", false) { m.go(Screen.Edit(Contact(), isNew = true)) }
        }
    }
}

@Composable
private fun Choice(glyph: Glyph, title: String, detail: String, lead: Boolean, onClick: () -> Unit) {
    val s = LocalPalette.current.scheme
    val back = if (lead) s.primary else s.secondaryContainer
    val on = if (lead) s.onPrimary else s.onSecondaryContainer
    Card(onClick, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(back, on)) {
        ListItem({ Text(title, style = Type.strong) }, Modifier.padding(vertical = 6.dp, horizontal = 4.dp), supportingContent = { Text(detail) }, leadingContent = { Icon(glyph.icon, null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent, headlineColor = on, supportingColor = on, leadingIconColor = on))
    }
}

@Composable
fun PickScreen(m: AppModel) {
    val c = LocalPalette.current
    LaunchedEffect(Unit) { m.loadPhone() }
    val all = m.phonePeople
    val here = remember(m.everyone) { m.everyone.map { it.id }.toSet() }
    var off by remember { mutableStateOf(emptySet<String>()) }
    var query by remember { mutableStateOf("") }
    val fresh = remember(all, here, m.phoneHere) { all.orEmpty().filter { it.bookId !in here && it.key !in m.phoneHere } }
    val chosen = fresh.filter { it.key !in off }
    val shown = remember(fresh, query) { if (query.isBlank()) fresh else fresh.filter { it.name.contains(query.trim(), true) } }
    Scaffold(topBar = { TopBar("Copy from this phone", m::back) { if (fresh.isNotEmpty()) Link(if (chosen.isEmpty()) "Select all" else "Select none", { off = if (chosen.isEmpty()) emptySet() else fresh.map { it.key }.toSet() }) } },
        bottomBar = { if (fresh.isNotEmpty()) BottomAppBar { Pill(if (chosen.size == 1) "Copy 1 person" else "Copy ${chosen.size} people", { m.copyFromPhone(chosen) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), enabled = chosen.isNotEmpty() && m.busy == null) } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize()) {
            item {
                Text(when {
                    all == null -> "Reading names"
                    fresh.isEmpty() && all.isEmpty() -> "This phone has no contacts to copy."
                    fresh.isEmpty() -> "Everyone on this phone is already in your book."
                    else -> "The originals stay where they are." + (if (fresh.size < all.size) " ${all.size - fresh.size} are already in your book." else "")
                }, style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                if (fresh.size > 8) Field("Find a name", query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            items(shown, key = { it.key }) { p ->
                val on = p.key !in off
                ListItem({ Text(p.name.ifEmpty { "No name" }) }, Modifier.toggleable(on, role = Role.Checkbox) { off = if (it) off - p.key else off + p.key }, trailingContent = { Checkbox(on, null) })
            }
        }
    }
}
