package com.adabala.parichayalu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Upcoming
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The three top-level screens share Material's navigation bar and an add button. */
@Composable
fun Tabs(m: AppModel, here: Screen, top: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) = Scaffold(
    topBar = top,
    bottomBar = {
        NavigationBar {
            NavigationBarItem(here == Screen.Home, { m.home() }, { Icon(Glyph.HOME.icon, null) }, label = { Text("Home") })
            NavigationBarItem(here is Screen.People, { m.tab(Screen.People()) }, { Icon(Glyph.PERSON.icon, null) }, label = { Text("People") })
            NavigationBarItem(here == Screen.Organise, { m.tab(Screen.Organise) }, {
                BadgedBox({ if (m.duplicates.isNotEmpty()) Badge { Text("${m.duplicates.size}") } }) { Icon(Glyph.LIST.icon, null) }
            }, label = { Text("Organise") })
        }
    },
    floatingActionButton = { if (here != Screen.Organise) FloatingActionButton({ m.go(Screen.Edit(Contact(), isNew = true)) }) { Icon(Glyph.ADD.icon, "Add someone") } },
    content = content,
)

@Composable
fun HomeScreen(m: AppModel) {
    val c = LocalPalette.current
    Tabs(m, Screen.Home, top = {
        Surface({ m.tab(Screen.People(focus = true)) }, Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(56.dp), shape = CircleShape, color = c.panel) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.SEARCH.icon, null, tint = c.soft)
                Text("Search పరిచయాలు", style = Type.body, color = c.soft, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
                m.person(m.me)?.let { me -> Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Show my card") { m.go(Screen.Qr(me.id)) }, contentAlignment = Alignment.Center) { Face(me, 34.dp, m.teluguLetters) } }
                IconTap(Glyph.GEAR, "Settings", { m.go(Screen.Settings) }, tint = c.soft)
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 88.dp)) {
            if (m.close.isEmpty()) Card(Modifier.fillMaxWidth().padding(top = 16.dp), colors = CardDefaults.cardColors(c.scheme.primaryContainer, c.scheme.onPrimaryContainer)) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Who are your people?", style = Type.title)
                    Text("Star the ones closest to you, and they'll gather here.", style = Type.body)
                    Pill("Choose people", { m.tab(Screen.People()) })
                }
            } else Muggu(m.close, m)
            Today(m)
        }
    }
}

/** The closest people as a muggu flower in rainbow order. It opens once when the screen appears. */
@Composable
private fun Muggu(close: List<Contact>, m: AppModel) {
    val c = LocalPalette.current
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, 400.dp)
        Box(Modifier.size(side)) {
            val n = close.size
            val reach = 0.335f
            fun angle(i: Int) = Math.toRadians(-90.0 + i * 360.0 / n).toFloat()
            Canvas(Modifier.fillMaxSize()) {
                val mid = Offset(size.width / 2, size.height * 0.5f)
                val far = size.width * reach * open.value
                val spread = min(Math.PI.toFloat() / n * 1.45f, 0.66f)
                close.forEachIndexed { i, p ->
                    val a = angle(i)
                    fun at(turn: Float, r: Float) = Offset(mid.x + cos(a + turn) * r, mid.y + sin(a + turn) * r)
                    val tip = at(0f, far); val l = at(-spread, far * 0.8f); val r = at(spread, far * 0.8f)
                    val petal = Path().apply { moveTo(mid.x, mid.y); quadraticTo(l.x, l.y, tip.x, tip.y); quadraticTo(r.x, r.y, mid.x, mid.y); close() }
                    drawPath(petal, c.of(p.id).fill, alpha = if (c.dark) 0.85f else 0.88f, blendMode = if (c.dark) BlendMode.SrcOver else BlendMode.Multiply)
                }
                drawCircle(c.ground, size.width * 0.05f, mid)
                drawCircle(Color(0xFFFBBC04), size.width * 0.032f, mid)
            }
            close.forEachIndexed { i, p ->
                val a = angle(i)
                val above = sin(a) < -0.9f // at the top the name goes over the circle, clear of the petal
                Column(Modifier.offset(x = side / 2 + side * reach * cos(a) - 46.dp, y = side * 0.5f + side * reach * sin(a) - (if (above) 52.dp else 32.dp)).width(92.dp).clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) { m.go(Screen.Person(p.id)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (above) PetalName(p)
                    Box(Modifier.size(64.dp).clip(CircleShape).background(c.ground), contentAlignment = Alignment.Center) { Face(p, 58.dp, m.teluguLetters) }
                    if (!above) PetalName(p)
                }
            }
        }
    }
}

@Composable
private fun PetalName(p: Contact) {
    val c = LocalPalette.current
    Text(p.name.given.ifEmpty { p.label }, style = Type.label, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.ground).padding(horizontal = 6.dp))
}

fun whenText(days: Int) = when (days) { 0 -> "today"; 1 -> "tomorrow"; else -> "in $days days" }

fun describe(u: Upcoming): String {
    val who = u.contact.name.given.ifEmpty { u.contact.label }
    return when {
        u.label == "birthday" && u.years != null -> "$who turns ${u.years} ${whenText(u.inDays)}"
        u.years != null -> "$who: ${u.label} ${whenText(u.inDays)}, ${u.years} years"
        else -> "$who: ${u.label} ${whenText(u.inDays)}"
    }
}

val Clear @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
private fun Today(m: AppModel) {
    data class Row(val text: String, val action: String, val face: Contact?, val run: () -> Unit)
    val rows = buildList {
        m.upcoming.take(4).forEach { u -> add(Row(describe(u), "Open", u.contact) { m.go(Screen.Person(u.contact.id)) }) }
        m.lapsed.take(2).forEach { p -> add(Row("${p.label} was temporary", "Decide", p) { m.go(Screen.Person(p.id)) }) }
        if (m.duplicates.isNotEmpty()) add(Row(if (m.duplicates.size == 1) "One pair may be the same person" else "${m.duplicates.size} pairs may be the same person", "Compare", null) { m.go(Screen.Same) })
        if (m.arrivals.isNotEmpty()) add(0, Row(if (m.arrivals.size == 1) "Someone new on your phone" else "${m.arrivals.size} new people on your phone", "Look", null) { m.go(Screen.Arrivals) })
        if (m.autoFailing) add(0, Row("Your last automatic backup didn't work", "Fix", null) { m.tab(Screen.Organise) })
        if (m.lastBackup == null && !m.autoOn) add(Row("Your book has no backup yet", "Back up", null) { m.tab(Screen.Organise) })
    }
    if (rows.isNotEmpty()) Section("Worth a look") {
        rows.forEach { r ->
            ListItem({ Text(r.text) }, Modifier.clickable(role = Role.Button, onClick = r.run), leadingContent = r.face?.let { f -> { Face(f, 40.dp, m.teluguLetters) } },
                trailingContent = { Text(r.action, style = Type.label, color = LocalPalette.current.primary) }, colors = Clear)
        }
    }
}
