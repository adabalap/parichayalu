package com.adabala.parichayalu.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Screen
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Telugu
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** [list] with one item taken from [from] and put at [to]; the ones between move up or down. */
fun <T> moved(list: List<T>, from: Int, to: Int): List<T> = list.toMutableList().apply { add(to, removeAt(from)) }

/** The people on Home. Hold a tile and drag it anywhere; the others make room. */
@Composable
fun Tiles(m: AppModel, across: Int) {
    val c = LocalPalette.current
    val feel = LocalHapticFeedback.current
    val people = m.close
    val byId = remember(people) { people.associateBy { it.id } }
    var order by remember(people.map { it.id }) { mutableStateOf(people.map { it.id }) }
    var held by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 10.dp
        val side = (maxWidth - gap * (across - 1)) / across
        val step = with(LocalDensity.current) { (side + gap).toPx() }
        val rows = (order.size + across) / across // one more place, for adding
        fun place(i: Int) = Offset(i % across * step, i / across * step)
        fun slot(p: Offset) = (p.y / step).toInt().coerceAtLeast(0) * across + (p.x / step).toInt().coerceIn(0, across - 1)
        Box(Modifier.fillMaxWidth().height((side + gap) * rows - gap).pointerInput(across, step) {
            detectDragGesturesAfterLongPress(
                onDragStart = { p -> val i = slot(p); order.getOrNull(i)?.let { held = it; finger = place(i); feel.performHapticFeedback(HapticFeedbackType.LongPress) } },
                onDragEnd = { if (held != null) { held = null; if (order != m.close.map { it.id }) m.seat(order) } },
                onDragCancel = { held = null; order = m.close.map { it.id } }) { ch, d ->
                val id = held ?: return@detectDragGesturesAfterLongPress
                ch.consume(); finger += d
                val from = order.indexOf(id); val to = slot(finger + Offset(step / 2, step / 2)).coerceIn(0, order.lastIndex)
                if (from != to) { order = moved(order, from, to); feel.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            }
        }) {
            order.forEachIndexed { i, id ->
                val p = byId[id] ?: return@forEachIndexed
                key(id) {
                    val at by animateIntOffsetAsState(place(i).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) }, spring(0.8f, 500f), label = "tile")
                    val up = held == id
                    val lift by animateFloatAsState(if (up) 1.07f else 1f, label = "lift")
                    Tile(p, m.teluguLetters, across, Modifier.zIndex(if (up) 1f else 0f).offset { if (held == id) IntOffset(finger.x.roundToInt(), finger.y.roundToInt()) else at }.graphicsLayer { scaleX = lift; scaleY = lift }
                        .size(side).zoom(p.id).shadow(if (up) 10.dp else 0.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) { m.go(Screen.Person(p.id)) }
                        .semantics {
                            contentDescription = p.label
                            customActions = listOfNotNull(if (i > 0) CustomAccessibilityAction("Move earlier") { m.seat(moved(order, i, i - 1)); true } else null, if (i < order.lastIndex) CustomAccessibilityAction("Move later") { m.seat(moved(order, i, i + 1)); true } else null)
                        })
                }
            }
            Surface({ m.go(Screen.Members(HOME)) }, Modifier.offset { place(order.size).let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }.size(side).semantics { contentDescription = "Choose people for Home" }, shape = RoundedCornerShape(24.dp), color = Color.Transparent, border = BorderStroke(1.dp, c.line)) {
                Box(contentAlignment = Alignment.Center) { Icon(Glyph.ADD.icon, null, tint = c.primary) }
            }
        }
    }
}

@Composable
private fun Tile(p: Contact, telugu: Boolean, across: Int, modifier: Modifier) {
    val palette = LocalPalette.current
    val tint = remember(p.id, palette) { palette.calm(p.id) }
    val photo = rememberPhoto(p)
    Box(modifier.background(tint.fill)) {
        if (photo != null) {
            Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.65f)))) // so the name stays readable
        } else Text(Telugu.initial(p.label, telugu), color = tint.on, fontSize = if (across == 3) 40.sp else 28.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.align(Alignment.Center).offset(y = (-10).dp).clearAndSetSemantics { })
        Text(p.name.given.ifEmpty { p.label }, style = Type.label, color = if (photo != null) Color.White else palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 9.dp).clearAndSetSemantics { })
    }
}

/** Swipe right to call, left to write, as on most phones. A call waits two seconds, so a slip of the thumb can be taken back. */
@Composable
fun Swipe(who: String, onCall: (() -> Unit)?, onWrite: (() -> Unit)?, content: @Composable () -> Unit) {
    if (onCall == null && onWrite == null) { content(); return }
    val c = LocalPalette.current
    var x by remember { mutableFloatStateOf(0f) } // moved directly, so where the finger let go is always known
    val far = with(LocalDensity.current) { 96.dp.toPx() }
    var calling by remember { mutableStateOf(false) }
    val call by rememberUpdatedState(onCall)
    if (calling) LaunchedEffect(Unit) { kotlinx.coroutines.delay(2000); calling = false; call?.invoke() }
    Box(Modifier.semantics { customActions = listOfNotNull(onCall?.let { CustomAccessibilityAction("Call") { it(); true } }, onWrite?.let { CustomAccessibilityAction("Message") { it(); true } }) }) {
        val v = x
        if (v != 0f) Row(Modifier.matchParentSize().background(if (v > 0) Color(0xFF1E8E3E) else Color(0xFF1A73E8)).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (v > 0) Arrangement.Start else Arrangement.End) {
            Icon((if (v > 0) Glyph.CALL else Glyph.CHAT).icon, null, tint = Color.White.copy(alpha = (abs(v) / far).coerceIn(0.3f, 1f)))
        }
        Box(Modifier.offset { IntOffset(x.roundToInt(), 0) }.background(if (v == 0f) Color.Transparent else c.ground).draggable(rememberDraggableState { d -> x = (x + d).coerceIn(if (onWrite == null) 0f else -far * 1.3f, if (onCall == null) 0f else far * 1.3f) }, Orientation.Horizontal, onDragStopped = {
            val end = x
            if (end >= far && onCall != null) calling = true else if (end <= -far) onWrite?.invoke()
            androidx.compose.animation.core.animate(end, 0f, animationSpec = spring(0.9f, 700f)) { now, _ -> x = now }
        })) { content() }
        if (calling) Row(Modifier.matchParentSize().background(Color(0xFF1E8E3E)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { }.padding(start = 24.dp, end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Glyph.CALL.icon, null, tint = Color.White)
            Text("Calling $who", style = Type.strong, color = Color.White, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
            androidx.compose.material3.TextButton({ calling = false }) { Text("Cancel", color = Color.White, style = Type.strong) }
        }
    }
}
