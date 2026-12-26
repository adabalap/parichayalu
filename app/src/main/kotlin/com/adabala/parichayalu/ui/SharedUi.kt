@file:OptIn(ExperimentalMaterial3Api::class)

package com.adabala.parichayalu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.core.Duplicate
import com.adabala.parichayalu.core.Match
import com.adabala.parichayalu.core.Shared

/** Several faces, overlapping, for a line about more than one person. */
@Composable
fun Faces(list: List<com.adabala.parichayalu.core.Contact>, m: AppModel) = Row(horizontalArrangement = Arrangement.spacedBy((-16).dp)) { list.take(3).forEach { Face(it, 40.dp, m.teluguLetters) } }

@Composable
fun SharedCard(m: AppModel, s: Shared) {
    val c = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { Column(Modifier.clickable(role = Role.Button) { open = true }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Faces(s.people, m); Column(Modifier.padding(start = 14.dp)) { Text(s.shown, style = Type.strong, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("${s.people.size} people have this " + if (s.email) "email" else "number", style = Type.small, color = c.soft) } }
        Text(s.people.joinToString(", ") { it.label }, style = Type.small, color = c.soft, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        FilledTonalButton({ open = true }, Modifier.padding(top = 10.dp)) { Text("Whose is it?") }
    } }
    if (open) SharedSheet(m, s) { open = false }
}

/** One answer settles the number for everyone who has it. */
@Composable
private fun SharedSheet(m: AppModel, s: Shared, close: () -> Unit) {
    val c = LocalPalette.current
    var step by remember { mutableStateOf("") }
    val what = if (s.email) "email" else "number"
    Sheet(when (step) { "desk" -> "What should it be called?"; "owner" -> "Who does it belong to?"; "shared" -> "What should calls show?"; else -> "Whose is ${s.shown}?" }, close) {
        @Composable fun Pick(g: Glyph, a: String, b: String, run: () -> Unit) = ListItem({ Text(a) }, Modifier.clickable(role = Role.Button, onClick = run), supportingContent = { Text(b) }, leadingContent = { Mark(g, Rainbow[g.ordinal * 3 % Rainbow.size].fill) }, colors = Clear)
        when (step) {
            "" -> {
                val desk: @Composable () -> Unit = { Pick(Glyph.WORK, "An office or reception", "One contact for it, and off everyone else") { step = "desk" } }
                val shared: @Composable () -> Unit = { Pick(Glyph.HOME, "Really shared, like a family phone", "Stays on everyone, and this isn't asked again") { step = "shared" } }
                if (s.desk) desk() else shared()
                Pick(Glyph.PERSON, "One person's", "Stays on them, and comes off the rest") { step = "owner" }
                if (s.desk) shared() else desk()
                if (s.people.size <= 4) Pick(Glyph.MERGE, "These are the same person", "Join them into one") { close(); m.go(Screen.Compare(Duplicate(s.people.map { it.id }, Match.POSSIBLE, "Same $what, different names"))) }
            }
            "desk" -> Column(Modifier.padding(horizontal = 16.dp)) {
                var name by remember { mutableStateOf(s.deskName()) }
                Field("Name", name, { name = it }, caps = KeyboardCapitalization.Words)
                val n = s.stranded.size
                Text("${s.shown} comes off ${s.people.size} people. Each keeps a link to this contact, so you can still reach them through it." + if (n == 0) "" else if (n == 1) " One of them has no other number or email." else " $n of them have no other number or email.", style = Type.body, color = c.soft, modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp))
                Pill("Make it one contact", { close(); m.toDesk(s, name.trim()) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
            }
            "owner" -> s.people.forEach { p -> ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button) { close(); m.toOwner(s, p) }, supportingContent = listOf(p.jobTitle, p.company).filter { it.isNotEmpty() }.joinToString(", ").takeIf { it.isNotEmpty() }?.let { t -> { Text(t) } }, leadingContent = { Face(p, 40.dp, m.teluguLetters) }, colors = Clear) }
            else -> Column(Modifier.padding(horizontal = 16.dp)) {
                var name by remember { mutableStateOf(s.groupName()) }
                if (!s.email) Field("Name on calls", name, { name = it }, caps = KeyboardCapitalization.Words)
                Text("Nobody changes." + if (s.email) "" else " When this number calls, you'll see this name instead of one person's.", style = Type.body, color = c.soft, modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp))
                Pill("Keep it shared", { close(); m.keepShared(s, name.trim()) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank())
            }
        }
    }
}
