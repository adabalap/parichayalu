package com.adabala.parichayalu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.adabala.parichayalu.PETALS
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Insight
import com.adabala.parichayalu.core.Upcoming
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The top-level screens share Material's navigation bar and an add button. */
@Composable
fun Tabs(m: AppModel, here: Screen, top: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) = Scaffold(
    modifier = if (here is Screen.People || here == Screen.Calls) Modifier else Modifier.glow(), containerColor = if (here is Screen.People || here == Screen.Calls) LocalPalette.current.ground else Color.Transparent,
    topBar = top,
    bottomBar = {
        NavigationBar(containerColor = LocalPalette.current.ground) {
            NavigationBarItem(here == Screen.Home, { m.home() }, { Icon(Glyph.HOME.icon, null) }, label = { Text("Home") })
            NavigationBarItem(here is Screen.People, { m.tab(Screen.People()) }, { Icon(Glyph.CROWD.icon, null) }, label = { Text("People") })
            if (m.phoneApp) NavigationBarItem(here == Screen.Calls, { m.tab(Screen.Calls) }, { Icon(Glyph.CALL.icon, null) }, label = { Text("Calls") })
            NavigationBarItem(here == Screen.Organise, { m.tab(Screen.Organise) }, {
                BadgedBox({ val n = m.duplicates.size + m.untidy.size; if (n > 0) Badge { Text("$n") } }) { Icon(Glyph.LIST.icon, null) }
            }, label = { Text("Organise") })
        }
    },
    floatingActionButton = { if (here == Screen.Calls) FloatingActionButton({ m.go(Screen.Keypad()) }) { Icon(Glyph.KEYS.icon, "Keypad") } else if (here is Screen.People) FloatingActionButton({ m.go(Screen.Edit(Contact(), isNew = true)) }) { Icon(Glyph.ADD.icon, "Add someone") } },
    content = content,
)

@Composable
fun HomeScreen(m: AppModel) {
    val c = LocalPalette.current
    var naming by remember { mutableStateOf(false) }
    Tabs(m, Screen.Home, top = {
        Surface({ m.tab(Screen.People(focus = true)) }, Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(56.dp), shape = CircleShape, color = c.panel) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTap(Glyph.MENU, "Menu", LocalMenu.current, tint = c.soft)
                Text("Search పరిచయాలు", style = Type.body, color = c.soft, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                IconTap(Glyph.ADD, "New person", { m.go(Screen.Edit(Contact(), isNew = true)) }, tint = c.primary)
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (m.close.isEmpty()) Panel(Modifier.padding(top = 16.dp)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Who are your people?", style = Type.head, color = c.ink)
                        Text("Keep the people you reach most on this screen, in any order you like.", style = Type.body, color = c.soft)
                        Pill("Choose people", { m.go(Screen.Members(HOME)) })
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Your people", style = Type.head, color = c.ink, modifier = Modifier.weight(1f)); if (m.across == 0) Link("Arrange", { m.go(Screen.Arrange) }) else Link("Choose", { m.go(Screen.Members(HOME)) })
                    }
                    if (m.across == 0) m.close.take(PETALS).let { few -> Flower(few, m, spins = true) { m.go(Screen.Person(few[it].id)) } } else Tiles(m, m.across)
                }
                Today(m)
            }
            if (m.groups.isNotEmpty() || m.close.isNotEmpty()) Groups(m) { naming = true }
        }
    }
    if (naming) NewGroupDialog(m) { naming = false }
}

@Composable
private fun Groups(m: AppModel, onNew: () -> Unit) {
    val c = LocalPalette.current
    Text("Groups", style = Type.strong, color = c.primary, modifier = Modifier.padding(start = 32.dp, top = 20.dp, bottom = 8.dp))
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        m.groups.forEach { g ->
            val inside = remember(m.people, g) { m.people.filter { g in it.groups } }
            val tint = c.wash(c.hue(g))
            Surface({ m.tab(Screen.People(group = g)) }, Modifier.width(148.dp), shape = RoundedCornerShape(24.dp), color = tint.fill) {
                Column(Modifier.background(Brush.linearGradient(listOf(c.hue(g).copy(alpha = if (c.dark) 0.22f else 0.16f), Color.Transparent))).padding(16.dp)) {
                    Row(Modifier.height(36.dp), horizontalArrangement = Arrangement.spacedBy((-10).dp)) { inside.take(4).forEach { p -> Box(Modifier.size(36.dp).clip(CircleShape).background(tint.fill), contentAlignment = Alignment.Center) { Face(p, 32.dp, m.teluguLetters) } } }
                    Text(g, style = Type.strong, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
                    Text(if (inside.size == 1) "1 person" else "${inside.size} people", style = Type.small, color = c.soft)
                }
            }
        }
        Surface(onNew, Modifier.width(120.dp), shape = RoundedCornerShape(24.dp), color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.dp, c.line)) {
            Column(Modifier.padding(16.dp)) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.CenterStart) { Icon(Glyph.ADD.icon, null, tint = c.primary) }
                Text("New group", style = Type.strong, color = c.primary, maxLines = 1, modifier = Modifier.padding(top = 12.dp)); Text("", style = Type.small)
            }
        }
    }
}

/** One petal of [n], from the middle towards [degrees], fading in from the centre. */
fun androidx.compose.ui.graphics.drawscope.DrawScope.petal(n: Int, degrees: Float, far: Float, colour: Color, strength: Float) {
    val mid = center; val a = Math.toRadians(degrees.toDouble()).toFloat()
    val spread = min(Math.PI.toFloat() / n * 1.1f, 0.62f)
    fun at(t: Float, r: Float) = Offset(mid.x + cos(a + t) * r * far, mid.y + sin(a + t) * r * far)
    val tip = at(0f, 1f); val l1 = at(-spread * 0.9f, 0.42f); val l2 = at(-spread * 0.62f, 0.9f); val r1 = at(spread * 0.9f, 0.42f); val r2 = at(spread * 0.62f, 0.9f)
    val shape = Path().apply { moveTo(mid.x, mid.y); cubicTo(l1.x, l1.y, l2.x, l2.y, tip.x, tip.y); cubicTo(r2.x, r2.y, r1.x, r1.y, mid.x, mid.y); close() }
    drawPath(shape, Brush.radialGradient(0.12f to colour.copy(alpha = 0.10f), 1f to colour.copy(alpha = strength), center = mid, radius = far.coerceAtLeast(1f)))
}

/**
 * The closest people as a muggu flower in rainbow order. Turn it with a finger and it settles on a petal.
 * Names always sit outside the petals: above in the top half, below in the bottom half.
 * With [spare] there is one more, empty petal to add someone to.
 */
@Composable
fun Flower(close: List<Contact>, m: AppModel, spins: Boolean, spare: Boolean = false, onTap: (Int) -> Unit) {
    val c = LocalPalette.current
    val scope = rememberCoroutineScope()
    val n = close.size + if (spare) 1 else 0
    val play = spins && !m.bloomed
    val bloom = remember { Animatable(if (play) 0.15f else 1f) }
    val turn = remember { Animatable(if (play) -100f else 0f) }
    LaunchedEffect(Unit) { if (play) { m.bloomed = true; launch { bloom.animateTo(1f, spring(0.7f, 90f)) }; turn.animateTo(0f, spring(0.8f, 60f)) } }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val reach = minOf(maxWidth / 2 - 42.dp, 150.dp)
        fun rad(i: Int) = Math.toRadians(-90.0 + turn.value + i * 360.0 / n).toFloat()
        Box(Modifier.fillMaxWidth().height((reach + 58.dp) * 2).pointerInput(n, spins) {
            if (!spins) return@pointerInput
            val mid = Offset(size.width / 2f, size.height / 2f)
            fun bearing(p: Offset) = Math.toDegrees(atan2(p.y - mid.y, p.x - mid.x).toDouble()).toFloat()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { ch, _ -> ch.consume() } ?: return@awaitEachGesture // up and down still scrolls the page
                var last = bearing(start.position); var at = start.uptimeMillis; var angle = turn.value; var speed = 0f
                drag(start.id) { ch ->
                    val now = bearing(ch.position); val d = ((now - last + 540f) % 360f) - 180f; val ms = (ch.uptimeMillis - at).coerceAtLeast(1)
                    angle += d; speed = 0.6f * speed + 0.4f * (d / ms * 1000f); last = now; at = ch.uptimeMillis; ch.consume()
                    val to = angle; scope.launch { turn.snapTo(to) }
                }
                if (android.os.SystemClock.uptimeMillis() - at > 100) speed = 0f // held still before letting go
                val v = speed.coerceIn(-1400f, 1400f); val step = 360f / n
                val end = ((angle + v * 0.45f) / step).roundToInt() * step
                scope.launch { turn.animateTo(end, spring(0.85f, 45f), v) }
            }
        }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                for (i in 0 until n) petal(n, -90f + turn.value + i * 360f / n, reach.toPx() * bloom.value, close.getOrNull(i)?.let { c.of(it.id).fill } ?: c.soft, if (i >= close.size) 0.18f else if (c.dark) 0.75f else 0.62f)
            }
            fun spot(i: Int, down: Float, d: androidx.compose.ui.unit.Density) = with(d) { val a = rad(i); val r = reach.toPx() * bloom.value; IntOffset((cos(a) * r).roundToInt(), (sin(a) * r + down.dp.toPx()).roundToInt()) }
            for (i in 0 until n) {
                val p = close.getOrNull(i)
                val touch = remember { MutableInteractionSource() }
                val pressed by touch.collectIsPressedAsState()
                val grow by animateFloatAsState(if (pressed) 1.14f else 1f, spring(0.5f, 500f), label = "press")
                fun side() = if (sin(rad(i)) < -0.12f) -1f else 1f
                Box(Modifier.offset { spot(i, 0f, this) }.graphicsLayer { scaleX = grow * bloom.value; scaleY = grow * bloom.value }.size(60.dp).clip(CircleShape).background(c.ground)
                    .clickable(touch, null, role = Role.Button) { onTap(i) }.semantics { contentDescription = p?.label ?: "Add someone" }, contentAlignment = Alignment.Center) {
                    if (p != null) Face(p, 54.dp, m.teluguLetters, if (spins) Modifier.zoom(p.id) else Modifier, bright = true)
                    else Box(Modifier.size(54.dp).clip(CircleShape).background(c.panel), contentAlignment = Alignment.Center) { Icon(Glyph.ADD.icon, null, tint = c.primary) }
                }
                // a name fades while it crosses from above its circle to below
                Text(p?.let { it.name.given.ifEmpty { it.label } } ?: "Add", style = Type.label, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.offset { spot(i, side() * 42f, this) }.graphicsLayer { alpha = (abs(sin(rad(i)) + 0.12f) * 9f).coerceAtMost(1f) * bloom.value.coerceIn(0f, 1f) }.width(84.dp).clearAndSetSemantics { })
            }
            val me = m.person(m.me)
            Box(Modifier.size(54.dp).clip(CircleShape).background(c.ground), contentAlignment = Alignment.Center) {
                if (me != null && spins) Box(Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Show my card") { m.go(Screen.Qr(me.id)) }) { Face(me, 46.dp, m.teluguLetters) }
                else Box(Modifier.size(46.dp).clip(CircleShape).background(c.panel), contentAlignment = Alignment.Center) { Icon(Glyph.CROWD.icon, null, Modifier.size(20.dp), tint = c.soft) }
            }
        }
    }
}

/** Choose who sits on each petal. */
@Composable
fun ArrangeScreen(m: AppModel) {
    val c = LocalPalette.current
    var petal by remember { mutableStateOf<Int?>(null) }
    Scaffold(topBar = { TopBar("Arrange your flower", m::back) { Link("Done", m::back) } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Tap a petal to choose who sits there. Choosing someone already on the flower swaps the two.", style = Type.body, color = c.soft, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
            Flower(m.close.take(PETALS), m, spins = false, spare = m.close.size < PETALS) { petal = it }
            if (m.arranged) Link("Go back to starred people, A to Z", { m.seat(null) }, Modifier.padding(top = 8.dp))
        }
    }
    petal?.let { at -> PetalSheet(m, at) { petal = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PetalSheet(m: AppModel, at: Int, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val now = m.close.getOrNull(at)
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = LocalPalette.current.ground) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.8f).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (now == null) "Who joins the flower?" else "Who sits here instead of ${now.name.given.ifEmpty { now.label }}?", style = Type.head, modifier = Modifier.weight(1f))
                if (now != null) Link("Take off", { m.seat(m.close.map { it.id } - now.id); close() })
            }
            Field("Find a name", query, { query = it }, Modifier.padding(vertical = 8.dp))
            val found = remember(query, m.people) { m.find(query).filter { it.id != now?.id } }
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth()) {
                items(found.size, key = { found[it].id }) { i ->
                    val p = found[i]
                    ListItem({ Text(p.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.clickable(role = Role.Button) { m.seat(seated(m.close.map { it.id }, at, p.id)); close() },
                        leadingContent = { Face(p, 40.dp, m.teluguLetters) }, trailingContent = if (m.close.any { it.id == p.id }) ({ Text("On the flower") }) else null, colors = Clear)
                }
            }
        }
    }
}

/** The new order after [id] takes petal [at]. Someone already seated swaps places. */
fun seated(now: List<String>, at: Int, id: String): List<String> {
    val list = now.toMutableList(); val old = list.indexOf(id)
    when {
        old >= 0 && at < list.size -> { list[old] = list[at]; list[at] = id }
        old >= 0 -> { list.removeAt(old); list += id }
        at < list.size -> list[at] = id
        else -> list += id
    }
    return list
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
    data class Row(val text: String, val action: String, val face: Contact?, val detail: String? = null, val aside: (() -> Unit)? = null, val run: () -> Unit)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun name(p: Contact) = p.name.given.ifEmpty { p.label }
    val rows = buildList {
        m.insights.forEach { i -> val aside = { m.putAside(i) }; when (i) {
            is Insight.Due -> add(Row(i.what.what, "Done", i.contact, name(i.contact) + when (i.late) { 0 -> ", today"; 1 -> ", since yesterday"; else -> ", ${i.late} days ago" }) { m.done(i.contact, i.what) })
            is Insight.Missed -> add(Row(i.contact?.let(::name) ?: i.number, "Call back", i.contact, (if (i.times == 1) "Missed call" else "${i.times} missed calls") + ", " + whenCalled(i.at), aside) { com.adabala.parichayalu.calls.Line.call(ctx, i.number) })
            is Insight.Quiet -> add(Row("You haven't spoken to ${name(i.contact)} for ${i.days} days", "Call", i.contact, if (i.usually <= 1) "You usually talk every day" else "You usually talk every ${i.usually} days", aside) { m.call(ctx, i.contact) })
            is Insight.Unsaved -> add(Row(i.number, "Save", null, "${i.times} calls this month, not in your book", aside) { m.go(Screen.Edit(Contact(phones = listOf(com.adabala.parichayalu.core.Entry(i.number, "mobile"))), isNew = true)) })
        } }
        m.upcoming.take(4).forEach { u -> add(Row(describe(u), "Open", u.contact) { m.go(Screen.Person(u.contact.id)) }) }
        m.lapsed.take(2).forEach { p -> add(Row("${p.label} was temporary", "Decide", p) { m.go(Screen.Person(p.id)) }) }
        if (m.duplicates.isNotEmpty()) add(Row(if (m.duplicates.size == 1) "One pair may be the same person" else "${m.duplicates.size} pairs may be the same person", "Compare", null) { m.go(Screen.Same) })
        if (m.untidy.size > m.tidySeen) add(Row(if (m.untidy.size == 1) "One thing to tidy in your contacts" else "${m.untidy.size} things to tidy in your contacts", "Tidy up", null, aside = m::sawTidy) { m.go(Screen.Tidy) })
        if (m.arrivals.isNotEmpty()) add(0, Row(if (m.arrivals.size == 1) "Someone new on your phone" else "${m.arrivals.size} new people on your phone", "Look", null) { m.go(Screen.Arrivals) })
        if (m.autoFailing) add(0, Row("Your last automatic backup didn't work", "Fix", null) { m.tab(Screen.Organise) })
        if (m.lastBackup == null && !m.autoOn) add(Row("Your book has no backup yet", "Back up", null) { m.tab(Screen.Organise) })
    }
    if (rows.isNotEmpty()) Section("Worth a look") {
        rows.forEach { r ->
            ListItem({ Text(r.text) }, if (r.action == "Done") Modifier.clickable(role = Role.Button) { m.go(Screen.Person(r.face!!.id)) } else Modifier.clickable(role = Role.Button, onClick = r.run), supportingContent = r.detail?.let { d -> { Text(d) } }, leadingContent = r.face?.let { f -> { Face(f, 40.dp, m.teluguLetters) } },
                trailingContent = { androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) { if (r.action == "Done") Link("Done", r.run) else Text(r.action, style = Type.label, color = LocalPalette.current.primary); r.aside?.let { IconTap(Glyph.CLOSE, "Not now", it, tint = LocalPalette.current.soft) } } }, colors = Clear)
        }
    }
}
