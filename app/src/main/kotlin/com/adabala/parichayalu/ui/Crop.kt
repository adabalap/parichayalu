package com.adabala.parichayalu.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adabala.parichayalu.core.Photo
import com.adabala.parichayalu.core.full
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import java.io.ByteArrayOutputStream

/** Big enough to fill the call screen sharply. */
const val PORTRAIT = 720

/** How a photo has been adjusted. [tilt] is in degrees; [light], [colour] and [warmth] run from -1 to 1, and 0 leaves them alone. */
data class Touch(val tilt: Float = 0f, val flip: Boolean = false, val whole: Boolean = false, val light: Float = 0f, val colour: Float = 0f, val warmth: Float = 0f) {
    val tones get() = light != 0f || colour != 0f || warmth != 0f
    fun filter(): android.graphics.ColorMatrixColorFilter? = if (!tones) null else android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply {
        setSaturation(if (colour < 0) 1 + colour else 1 + colour * 0.8f)
        val gain = 1 + light * 0.22f; val lift = light * 34f; val w = warmth * 24f
        postConcat(android.graphics.ColorMatrix(floatArrayOf(gain, 0f, 0f, 0f, lift + w, 0f, gain, 0f, 0f, lift + w * 0.25f, 0f, 0f, gain, 0f, lift - w, 0f, 0f, 0f, 1f, 0f)))
    })
}

/** How much bigger the photo must be for the square to stay covered while it is tilted. */
private fun cover(tilt: Float): Float { val a = Math.toRadians(tilt.toDouble()); return (abs(cos(a)) + abs(sin(a))).toFloat() }
private fun fit(w: Int, h: Int, window: Float, zoom: Float, t: Touch) = if (t.whole) window / maxOf(w, h) * zoom else window / minOf(w, h) * cover(t.tilt) * zoom

/** Draws the photo into a square [side] wide. The screen and the saved photo both use this, so they cannot differ. */
private fun paint(on: Canvas, from: Bitmap, soft: Bitmap?, side: Float, window: Float, zoom: Float, dx: Float, dy: Float, t: Touch) {
    val k = side / window; val f = fit(from.width, from.height, window, zoom, t) * k; val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = t.filter() }
    on.drawColor(android.graphics.Color.WHITE)
    // a photo shown whole leaves gaps, filled with a soft copy of itself
    if (t.whole && soft != null) { val b = side / minOf(soft.width, soft.height) * 1.1f; on.drawBitmap(soft, Matrix().apply { postTranslate(-soft.width / 2f, -soft.height / 2f); postScale(b, b); postTranslate(side / 2, side / 2) }, p); on.drawColor(0x40000000) }
    on.drawBitmap(from, Matrix().apply { postTranslate(-from.width / 2f, -from.height / 2f); postScale(if (t.flip) -f else f, f); postRotate(t.tilt); postTranslate(side / 2 + dx * k, side / 2 + dy * k) }, p)
}
/** A tiny copy, which turns to a blur when it is drawn large. */
private fun softened(b: Bitmap): Bitmap { val s = 9f / minOf(b.width, b.height); val tiny = Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceIn(1, 60), (b.height * s).toInt().coerceIn(1, 60), true); return Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(tiny, tiny.width * 4, tiny.height * 4, true), tiny.width * 16, tiny.height * 16, true) }

/** The square of [from] seen through a window [window] wide, after zooming by [zoom] and moving by [dx], [dy] from the middle. */
fun crop(from: Bitmap, window: Float, zoom: Float, dx: Float, dy: Float, touch: Touch = Touch()): Photo {
    val out = Bitmap.createBitmap(PORTRAIT, PORTRAIT, Bitmap.Config.ARGB_8888)
    paint(Canvas(out), from, if (touch.whole) softened(from) else null, PORTRAIT.toFloat(), window, zoom, dx, dy, touch)
    val bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 86, it) }.toByteArray()
    return Photo(Base64.encodeToString(bytes, Base64.NO_WRAP), "JPEG")
}

/** The middle of the biggest face and how wide it is, as parts of the photo's size. Android finds it on the phone itself; null if it sees none. */
fun faceIn(b: Bitmap): Triple<Float, Float, Float>? = runCatching {
    val s = minOf(1f, 640f / maxOf(b.width, b.height)); val w = (b.width * s).toInt() and 1.inv(); val h = (b.height * s).toInt()
    val small = Bitmap.createScaledBitmap(b, w, h, true).copy(Bitmap.Config.RGB_565, false)
    val found = arrayOfNulls<android.media.FaceDetector.Face>(4); val n = android.media.FaceDetector(w, h, 4).findFaces(small, found)
    found.take(n).filterNotNull().filter { it.confidence() > 0.45f }.maxByOrNull { it.eyesDistance() }?.let { f -> val at = android.graphics.PointF(); f.getMidPoint(at); Triple(at.x / w, (at.y + f.eyesDistance() * 0.45f) / h, f.eyesDistance() * 2.4f / w) }
}.getOrNull()

private fun turned(b: Bitmap) = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(90f) }, true)

/** A photo already on someone, for another go at it. */
fun opened(p: Photo): Bitmap? = runCatching { Base64.decode(p.full()!!.base64, Base64.DEFAULT).let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull()

@Suppress("DEPRECATION")
fun load(context: android.content.Context, uri: Uri): Bitmap = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val big = maxOf(info.size.width, info.size.height); if (big > 2400) (2400f / big).let { d.setTargetSize((info.size.width * it).toInt().coerceAtLeast(1), (info.size.height * it).toInt().coerceAtLeast(1)) }
} else MediaStore.Images.Media.getBitmap(context.contentResolver, uri)

private enum class Tool(val title: String) { STRAIGHTEN("Straighten"), LIGHT("Light"), COLOUR("Colour"), WARMTH("Warmth") }

/** Pinch to zoom, drag to move, and a slider for the rest. What is inside the square is kept; the circle shows how it looks in lists. */
@Composable
fun CropDialog(open: (android.content.Context) -> Bitmap?, seekFace: Boolean, onFail: () -> Unit, onClose: () -> Unit, onDone: (Photo) -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var soft by remember { mutableStateOf<Bitmap?>(null) }
    var face by remember { mutableStateOf<Triple<Float, Float, Float>?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var move by remember { mutableStateOf(Offset.Zero) }
    var window by remember { mutableFloatStateOf(0f) }
    var touch by remember { mutableStateOf(Touch()) }
    var tool by remember { mutableStateOf(Tool.STRAIGHTEN) }
    var saving by remember { mutableStateOf(false) }
    /** Keeps the square covered, so there are never blank edges. The limits turn with the photo. */
    fun held(to: Offset, z: Float, b: Bitmap, t: Touch = touch): Offset {
        val f = fit(b.width, b.height, window, z, t); val a = Math.toRadians(-t.tilt.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat(); val need = if (t.whole) window else window * cover(t.tilt)
        val x = (abs(b.width * f - need) / 2); val y = (abs(b.height * f - need) / 2)
        val px = (to.x * c - to.y * s).coerceIn(-x, x); val py = (to.x * s + to.y * c).coerceIn(-y, y)
        return Offset(px * c + py * s, -px * s + py * c)
    }
    fun toFace(b: Bitmap) { val (x, y, wide) = face ?: return; touch = touch.copy(tilt = 0f, flip = false, whole = false); val z = (window * 0.5f / (wide * b.width * window / minOf(b.width, b.height))).coerceIn(1f, 4f); val f = fit(b.width, b.height, window, z, touch); zoom = z; move = held(Offset((0.5f - x) * b.width * f, (0.5f - y) * b.height * f), z, b) }
    LaunchedEffect(Unit) {
        val b = withContext(Dispatchers.IO) { runCatching { open(ctx) }.getOrNull() }; if (b == null) { onFail(); return@LaunchedEffect }
        picture = b; val (f, s) = withContext(Dispatchers.Default) { faceIn(b) to softened(b) }; soft = s; face = f
        // starts on the face, unless they have begun moving it themselves
        if (seekFace && f != null && window > 0 && zoom == 1f && move == Offset.Zero) toFace(b)
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF101014)).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Glyph.CLOSE, "Cancel", onClose, tint = Color.White); Text("Edit photo", style = Type.head, color = Color.White, modifier = Modifier.weight(1f).padding(start = 8.dp))
            if (touch != Touch() || zoom != 1f || move != Offset.Zero) androidx.compose.material3.TextButton({ touch = Touch(); zoom = 1f; move = Offset.Zero }) { Text("Start again", color = Color.White) }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val b = picture
            Box(Modifier.padding(horizontal = 16.dp).widthIn(max = 520.dp).fillMaxWidth().aspectRatio(1f).onSizeChanged { window = it.width.toFloat() }.clipToBounds().semantics { contentDescription = "Photo. Pinch to zoom, drag to move" }
                .pointerInput(b) { if (b != null) detectTransformGestures { mid, pan, by, _ ->
                    val z = (zoom * by).coerceIn(1f, 6f); val c = mid - Offset(window / 2, window / 2)
                    move = held((move - c) * (z / zoom) + c + pan, z, b); zoom = z // grows around the fingers
                } }) {
                if (b != null && window > 0) {
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) { drawIntoCanvas { paint(it.nativeCanvas, b, soft, size.width, window, zoom, move.x, move.y, touch) } }
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                        drawRect(Color.Black.copy(alpha = 0.35f)); drawCircle(Color.Black, size.minDimension / 2, blendMode = BlendMode.Clear)
                        if (tool == Tool.STRAIGHTEN && touch.tilt != 0f) for (i in 1..2) { val at = size.width * i / 3; drawLine(Color.White.copy(alpha = 0.5f), Offset(at, 0f), Offset(at, size.height), 1.dp.toPx()); drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, at), Offset(size.width, at), 1.dp.toPx()) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            @Composable fun Do(g: Glyph, name: String, on: Boolean = false, run: () -> Unit) = Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.FilledIconButton(run, enabled = picture != null, colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = if (on) Color.White else Color.White.copy(alpha = 0.16f), contentColor = if (on) Color.Black else Color.White)) { androidx.compose.material3.Icon(g.icon, name) }
                Text(name, style = Type.label, color = Color.White.copy(alpha = 0.85f), maxLines = 1) }
            Do(Glyph.TURN, "Turn") { picture = picture?.let(::turned); soft = soft?.let(::turned); face = null; move = Offset.Zero }
            Do(Glyph.FLIP, "Flip", touch.flip) { touch = touch.copy(flip = !touch.flip); move = Offset(-move.x, move.y).let { m -> picture?.let { held(m, zoom, it) } ?: m } }
            Do(Glyph.WHOLE, "Whole", touch.whole) { touch = touch.copy(whole = !touch.whole); zoom = 1f; move = Offset.Zero }
            if (face != null) Do(Glyph.PERSON, "Face") { picture?.let(::toFace) }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Tool.entries.forEach { k -> FilterChip(tool == k, { tool = k }, { Text(k.title) }, colors = FilterChipDefaults.filterChipColors(labelColor = Color.White, selectedContainerColor = Color.White, selectedLabelColor = Color.Black)) }
        }
        val far = if (tool == Tool.STRAIGHTEN) 30f else 1f
        Slider(when (tool) { Tool.STRAIGHTEN -> touch.tilt; Tool.LIGHT -> touch.light; Tool.COLOUR -> touch.colour; Tool.WARMTH -> touch.warmth }, { v0 ->
            val v = if (abs(v0) < far * 0.04f) 0f else v0 // it catches in the middle, so it's easy to put back
            touch = when (tool) { Tool.STRAIGHTEN -> touch.copy(tilt = v); Tool.LIGHT -> touch.copy(light = v); Tool.COLOUR -> touch.copy(colour = v); Tool.WARMTH -> touch.copy(warmth = v) }
            if (tool == Tool.STRAIGHTEN) picture?.let { move = held(move, zoom, it) }
        }, Modifier.padding(horizontal = 32.dp).semantics { contentDescription = tool.title }, valueRange = -far..far, enabled = picture != null, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)))
        Pill("Use photo", { picture?.let { b -> saving = true; scope.launch { val p = withContext(Dispatchers.Default) { crop(b, window, zoom, move.x, move.y, touch) }; onDone(p) } } }, Modifier.padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth(), enabled = picture != null && !saving)
    }
}
