@file:OptIn(ExperimentalMaterial3Api::class)

package com.adabala.parichayalu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.*
import com.adabala.parichayalu.calls.Hub
import com.adabala.parichayalu.calls.Line
import com.adabala.parichayalu.core.*

/** Someone to bring into the call that is going on: found by name, from the people you reach most, or by typing a number. */
@Composable
fun AddCallScreen(m: AppModel) {
    val c = LocalPalette.current; val ctx = LocalContext.current; val phones = remember { Phones() }
    var query by remember { mutableStateOf("") }
    var which by remember { mutableStateOf<Contact?>(null) }
    val on = Hub.talks.filter { !it.over }.flatMap { t -> (if (t.members.isEmpty()) listOf(t.number) else t.members.map { it.number }) }.map(phones::normalize).toSet()
    /** Back to the call, which is where they came from. */
    fun leave() { m.back(); if (on.isNotEmpty()) ctx.startActivity(android.content.Intent(ctx, com.adabala.parichayalu.calls.CallActivity::class.java)) }
    androidx.activity.compose.BackHandler { leave() }
    fun dial(n: String) { m.back(); if (!Line.call(ctx, n)) m.notice = Notice("This device can't make calls") }
    fun pick(p: Contact) { if (p.phones.size == 1) dial(p.phones[0].value) else which = p }
    val typed = query.trim().takeIf { q -> q.count { it.isDigit() } >= 3 && q.all { it.isDigit() || it in "+ -()#*" } }
    val list = remember(query, m.people, m.calls, on) {
        val some = if (query.isNotBlank()) m.find(query) else (m.close + m.calls.orEmpty().take(60).mapNotNull { m.who(it.number) }.filter { !it.archived } + m.people).distinctBy { it.id }
        some.filter { p -> p.phones.isNotEmpty() && p.phones.none { phones.normalize(it.value) in on } }
    }
    Scaffold(topBar = { TopBar("Add to call", ::leave, close = true) { IconTap(Glyph.KEYS, "Keypad", { m.back(); m.go(Screen.Keypad("")) }) } }) { pad ->
        Column(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) {
            TextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), placeholder = { Text("Name or number") }, singleLine = true, shape = CircleShape, leadingIcon = { Icon(Glyph.SEARCH.icon, null) },
                trailingIcon = { if (query.isNotEmpty()) IconTap(Glyph.CLOSE, "Clear search", { query = "" }) }, colors = TextFieldDefaults.colors(focusedContainerColor = c.panel, unfocusedContainerColor = c.panel, focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (typed != null) item(key = "typed") { ListItem({ Text("Call $typed") }, Modifier.clickable(role = Role.Button) { dial(typed) }, leadingContent = { Mark(Glyph.CALL, Rainbow[3].fill, 44.dp) }, colors = Clear) }
                items(list, key = { it.id }) { p -> ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button, onClickLabel = "Call") { pick(p) },
                    supportingContent = { Text(if (p.phones.size == 1) p.phones[0].value else "${p.phones.size} numbers", maxLines = 1) }, leadingContent = { Face(p, 44.dp, m.teluguLetters) }, trailingContent = { Icon(Glyph.CALL.icon, null, tint = c.primary) }, colors = Clear) }
                if (list.isEmpty() && typed == null) item { Text("Nobody matches.", style = Type.body, color = c.soft, modifier = Modifier.padding(16.dp)) }
            }
        }
    }
    which?.let { p -> Sheet("Which number?", { which = null }) { p.phones.forEach { e -> ListItem({ Text(e.value) }, Modifier.clickable(role = Role.Button) { which = null; dial(e.value) }, supportingContent = e.label.takeIf { it.isNotEmpty() }?.let { l -> { Text(l.replaceFirstChar(Char::uppercase)) } }, leadingContent = { Icon(Glyph.CALL.icon, null, tint = c.primary) }, colors = Clear) } } }
}
