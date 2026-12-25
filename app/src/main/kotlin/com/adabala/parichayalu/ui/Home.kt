package com.adabala.parichayalu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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

@Composable
fun HomeScreen(m: AppModel) {
    val c = LocalPalette.current
    val close = remember(m.people) { apart(m.people.filter { it.starred }.take(8)) }
    Column(Modifier.fillMaxSize().background(c.ground).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("పరిచయాలు", style = Type.title.copy(fontSize = Type.head.fontSize * 1.3f), color = c.ink, modifier = Modifier.weight(1f))
            Link("All ${m.people.size}", { m.go(Screen.People()) })
            IconTap(Glyph.GEAR, "Settings", { m.go(Screen.Settings) })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (close.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(24.dp).clip(RoundedCornerShape(28.dp)).background(c.panel).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Who are your people?", style = Type.title, color = c.ink)
                    Text("Star the ones closest to you, and they'll gather here.", style = Type.body, color = c.ink)
                    Pill("Choose people", { m.go(Screen.People()) })
                }
            } else Muggu(close, m)
            Today(m)
        }
        Row(Modifier.padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(30.dp)).background(c.ink)
            .clickable(role = Role.Button) { m.go(Screen.People(focus = true)) }.padding(start = 22.dp, end = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Find anyone, or anything about them", style = Type.body.copy(fontSize = Type.strong.fontSize * 0.96f), color = c.ground, modifier = Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.marigold), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.SEARCH, c.onMarigold) }
        }
    }
}

/** Seats people so that neighbours have different colours where possible. */
private fun apart(people: List<Contact>): List<Contact> {
    val left = people.toMutableList()
    val out = ArrayList<Contact>()
    while (left.isNotEmpty()) {
        val counts = left.groupingBy { powder(it.id) }.eachCount()
        val last = out.lastOrNull()?.let { powder(it.id) }
        val next = left.filter { powder(it.id) != last }.ifEmpty { left }.maxBy { counts.getValue(powder(it.id)) * 2 + (if (left.size == 1 && out.isNotEmpty()) 0 else if (out.isNotEmpty() && powder(it.id) == powder(out[0].id)) 1 else 0) }
        out += next; left -= next
    }
    return out
}

/** The closest people as petals of a muggu, one powder each. It opens once when the screen appears. */
@Composable
private fun Muggu(close: List<Contact>, m: AppModel) {
    val c = LocalPalette.current
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, 400.dp)
        Box(Modifier.size(side)) {
            val n = close.size
            val reach = 0.335f
            fun angle(i: Int) = Math.toRadians(-90.0 + i * 360.0 / n).toFloat()
            Canvas(Modifier.fillMaxSize()) {
                val mid = Offset(size.width / 2, size.height * 0.48f)
                val far = size.width * reach * open.value
                val spread = min(Math.PI.toFloat() / n * 1.25f, 0.62f)
                close.forEachIndexed { i, p ->
                    val a = angle(i)
                    fun at(turn: Float, r: Float) = Offset(mid.x + cos(a + turn) * r, mid.y + sin(a + turn) * r)
                    val tip = at(0f, far); val l = at(-spread, far * 0.78f); val r = at(spread, far * 0.78f)
                    val petal = Path().apply { moveTo(mid.x, mid.y); quadraticTo(l.x, l.y, tip.x, tip.y); quadraticTo(r.x, r.y, mid.x, mid.y); close() }
                    drawPath(petal, powder(p.id).fill, alpha = if (c.dark) 0.85f else 0.9f, blendMode = if (c.dark) BlendMode.Screen else BlendMode.Multiply)
                    val halfway = Math.toRadians(-90.0 + (i + 0.5) * 360.0 / n).toFloat()
                    if (n > 1) drawCircle(c.ink, size.width * 0.007f, Offset(mid.x + cos(halfway) * far * 0.92f, mid.y + sin(halfway) * far * 0.92f))
                }
                drawCircle(c.ground, size.width * 0.045f, mid)
                drawCircle(c.ink, size.width * 0.045f, mid, style = Stroke(size.width * 0.008f))
            }
            close.forEachIndexed { i, p ->
                val a = angle(i)
                val above = sin(a) < -0.9f // at the top the name goes over the circle, clear of the petal
                Column(Modifier.offset(x = side / 2 + side * reach * cos(a) - 46.dp, y = side * 0.48f + side * reach * sin(a) - (if (above) 54.dp else 32.dp)).width(92.dp).clip(RoundedCornerShape(20.dp))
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
    Text(p.name.given.ifEmpty { p.label }, style = Type.small.copy(fontWeight = FontWeight.SemiBold), color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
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

@Composable
private fun Today(m: AppModel) {
    val c = LocalPalette.current
    val rows = buildList<Triple<String, String, () -> Unit>> {
        m.upcoming.take(4).forEach { u -> add(Triple(describe(u), "Open") { m.go(Screen.Person(u.contact.id)) }) }
        m.lapsed.take(2).forEach { p -> add(Triple("${p.label} was temporary", "Decide") { m.go(Screen.Person(p.id)) }) }
        if (m.duplicates.isNotEmpty()) add(Triple(if (m.duplicates.size == 1) "One pair may be the same person" else "${m.duplicates.size} pairs may be the same person", "Compare") { m.go(Screen.Same) })
        if (m.lastBackup == null) add(Triple("Your book has no backup yet", "Back up") { m.go(Screen.Settings) })
    }
    if (rows.isEmpty()) return
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text("Worth a look", style = Type.head, color = c.ink)
        rows.forEachIndexed { i, (text, action, run) ->
            if (i > 0) HorizontalDivider(color = c.line)
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = run).heightIn(min = 54.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text, style = Type.body, color = c.ink, modifier = Modifier.weight(1f)); Text(action, style = Type.strong, color = c.rani)
            }
        }
    }
}
