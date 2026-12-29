package com.adabala.parichayalu.ui

import com.adabala.parichayalu.core.ANNIVERSARY
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.adabala.parichayalu.core.main
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Upcoming

/** The top-level screens share Material's navigation bar and an add button. */
@Composable
fun Tabs(m: AppModel, here: Screen, top: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) = Scaffold(
    modifier = if (here is Screen.People) Modifier else Modifier.glow(), containerColor = if (here is Screen.People) LocalPalette.current.ground else Color.Transparent,
    topBar = top,
    bottomBar = {
        val c = LocalPalette.current; val up = rememberCoroutineScope()
        @Composable fun RowScope.Tab(on: Boolean, glyph: Glyph, name: String, colour: Color, count: Int = 0, quiet: Boolean = false, go: () -> Unit) { val t = c.wash(colour)
            NavigationBarItem(on, go, modifier = Modifier.testTag("tab-" + name.lowercase()), icon = { BadgedBox({ if (count > 0) { if (quiet) Badge(containerColor = c.scheme.tertiary) else Badge { Text("$count") } } }) { Icon(glyph.icon, null) } }, label = { Text(name) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = t.on, selectedTextColor = t.on, indicatorColor = t.fill)) }
        NavigationBar(containerColor = c.scheme.surfaceContainerLow) {
            Tab(here == Screen.Home, Glyph.HOME, "Home", c.primary) { if (here == Screen.Home) up.launch { m.homeList.animateScrollToItem(0) } else m.home() }
            Tab(here is Screen.People, Glyph.CROWD, "People", Rainbow[5].fill) { m.openPeople(again = here is Screen.People) }
            if (m.phoneApp) Tab(here == Screen.Calls, Glyph.CALL, "Calls", Rainbow[3].fill, m.missedNew) { m.tab(Screen.Calls) }
            Tab(here == Screen.Organise, Glyph.LIST, "Organise", Rainbow[1].fill, m.doubles + m.untidy.size, quiet = true) { m.tab(Screen.Organise) }
        }
    },
    floatingActionButton = { if (here == Screen.Calls) FloatingActionButton({ m.go(Screen.Keypad()) }) { Icon(Glyph.KEYS.icon, "Keypad") } else if (here is Screen.People) FloatingActionButton({ m.go(Screen.Edit(Contact(), isNew = true)) }) { Icon(Glyph.ADD.icon, "Add someone") } },
    content = content,
)

@Composable
fun HomeScreen(m: AppModel) {
    val c = LocalPalette.current; val ctx = androidx.compose.ui.platform.LocalContext.current
    Tabs(m, Screen.Home, top = {
        Surface({ m.tab(Screen.People(focus = true)) }, Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(56.dp), shape = CircleShape, color = c.panel) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.SEARCH.icon, null, Modifier.padding(start = 12.dp, end = 4.dp), tint = c.soft)
                Text("Search పరిచయాలు", style = Type.body, color = c.soft, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                IconTap(Glyph.ADD, "New person", { m.go(Screen.Edit(Contact(), isNew = true)) }, tint = c.primary)
                IconTap(Glyph.GEAR, "Settings", { m.go(Screen.Settings) }, tint = c.soft)
            }
        }
    }) { pad ->
        val letters = m.people.size > 25; val scope = rememberCoroutineScope(); val state = m.homeList
        val starts = remember(m.people, letters) { if (!letters) emptyMap() else LinkedHashMap<Char, Int>().apply { m.people.forEachIndexed { i, p -> putIfAbsent(com.adabala.parichayalu.core.Telugu.section(p.label), i + 3) } } }
        val low by remember { androidx.compose.runtime.derivedStateOf { state.firstVisibleItemIndex >= 2 } }
        Box(Modifier.room(pad).fillMaxSize()) {
        // one long list, so a book of thousands costs no more than what is on the screen
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "yours") { Column(Modifier.padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Your people", style = Type.head, color = c.ink, modifier = Modifier.weight(1f)); Link("Choose", { m.go(Screen.Members(HOME)) })
                }
                if (m.close.isEmpty()) Text("Star someone to see them here.", style = Type.body, color = c.soft, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)) else Tiles(m, m.across)
            } }
            item(key = "brief") { Column(Modifier.padding(horizontal = 16.dp).padding(top = 12.dp)) { BriefPanel(m) } }
            item(key = "all") { Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text("All contacts", style = Type.head, color = c.ink); Text("${m.people.size}", style = Type.label, color = c.soft, modifier = Modifier.padding(start = 10.dp).weight(1f)); 
                val new = remember(m.people, m.stamps) { m.people.filter { m.isNew(it.id) }.map { it.id }.toSet() }
                if (new.isNotEmpty()) Link(if (new.size == 1) "1 new" else "${new.size} new", { m.look("New", new) })
                IconTap(Glyph.FILTER, "Sort and filter", { m.tab(Screen.People(group = EVERYONE)) }, tint = c.primary) } }
            items(m.people, key = { it.id }, contentType = { "person" }) { p ->
                val n = p.main
                Swipe(p.label, n?.let { { m.call(ctx, p) } }, n?.let { x -> { ctx.write(x); Unit } }) {
                    ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button) { m.go(Screen.Person(p.id)) }, supportingContent = about(p)?.let { t -> { Text(t, maxLines = 1, overflow = TextOverflow.Ellipsis) } }, leadingContent = { Face(p, 44.dp, m.teluguLetters) }, trailingContent = if (m.isNew(p.id)) ({ NewMark() }) else null, colors = Clear)
                }
            }
        }
        if (letters && low) LetterRail(starts.keys.toList(), Modifier.align(Alignment.TopEnd)) { l -> scope.launch { state.scrollToItem(starts.getValue(l)) } }
        }
    }
}

fun whenText(days: Int) = when (days) { 0 -> "today"; 1 -> "tomorrow"; else -> "in $days days" }

fun describe(u: Upcoming): String {
    val who = u.contact.name.given.ifEmpty { u.contact.label }
    if (u.label.equals(ANNIVERSARY, true)) return (u.with?.let { "$who and ${it.name.given.ifEmpty { it.label }}" } ?: who) + "'s anniversary ${whenText(u.inDays)}" + (u.years?.let { if (it == 1) ", 1 year" else ", $it years" } ?: "")
    return when {
        u.label == "birthday" && u.years != null -> "$who turns ${u.years} ${whenText(u.inDays)}"
        u.years != null -> "$who: ${u.label} ${whenText(u.inDays)}, ${u.years} years"
        else -> "$who: ${u.label} ${whenText(u.inDays)}"
    }
}

val Clear @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)
