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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.adabala.parichayalu.core.Photo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Big enough to fill the call screen sharply. */
const val PORTRAIT = 720

/** The square of [from] seen through a window [window] wide, after zooming by [zoom] and moving by [dx], [dy] from the middle. */
fun crop(from: Bitmap, window: Float, zoom: Float, dx: Float, dy: Float): Photo {
    val fit = window / minOf(from.width, from.height) * zoom; val k = PORTRAIT / window
    val out = Bitmap.createBitmap(PORTRAIT, PORTRAIT, Bitmap.Config.ARGB_8888)
    Canvas(out).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(from, Matrix().apply { postTranslate(-from.width / 2f, -from.height / 2f); postScale(fit * k, fit * k); postTranslate(PORTRAIT / 2f + dx * k, PORTRAIT / 2f + dy * k) }, Paint(Paint.FILTER_BITMAP_FLAG)) }
    val bytes = ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 84, it) }.toByteArray()
    return Photo(Base64.encodeToString(bytes, Base64.NO_WRAP), "JPEG")
}

private fun turned(b: Bitmap) = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(90f) }, true)

@Suppress("DEPRECATION")
private fun load(context: android.content.Context, uri: Uri): Bitmap = if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val big = maxOf(info.size.width, info.size.height); if (big > 2400) (2400f / big).let { d.setTargetSize((info.size.width * it).toInt().coerceAtLeast(1), (info.size.height * it).toInt().coerceAtLeast(1)) }
} else MediaStore.Images.Media.getBitmap(context.contentResolver, uri)

/** Pinch to zoom, drag to move. What is inside the square is kept; the circle shows how it looks in lists. */
@Composable
fun CropDialog(uri: Uri, onFail: () -> Unit, onClose: () -> Unit, onDone: (Photo) -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val ctx = LocalContext.current
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) { picture = withContext(Dispatchers.IO) { runCatching { load(ctx, uri) }.getOrNull() }; if (picture == null) onFail() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var move by remember { mutableStateOf(Offset.Zero) }
    var window by remember { mutableFloatStateOf(1f) }
    /** Keeps the square covered, so there are never blank edges. */
    fun held(to: Offset, z: Float, b: Bitmap): Offset { val fit = window / minOf(b.width, b.height) * z; val x = (b.width * fit - window) / 2; val y = (b.height * fit - window) / 2; return Offset(to.x.coerceIn(-x.coerceAtLeast(0f), x.coerceAtLeast(0f)), to.y.coerceIn(-y.coerceAtLeast(0f), y.coerceAtLeast(0f))) }
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Glyph.CLOSE, "Cancel", onClose, tint = Color.White); Text("Move and zoom", style = Type.head, color = Color.White, modifier = Modifier.weight(1f).padding(start = 8.dp))
            IconTap(Glyph.TURN, "Turn the photo", { picture = picture?.let(::turned); move = Offset.Zero }, tint = Color.White)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val b = picture
            Box(Modifier.padding(16.dp).widthIn(max = 520.dp).fillMaxWidth().aspectRatio(1f).onSizeChanged { window = it.width.toFloat() }.clipToBounds().semantics { contentDescription = "Photo. Pinch to zoom, drag to move" }
                .pointerInput(b) { if (b != null) detectTransformGestures { mid, pan, by, _ ->
                    val z = (zoom * by).coerceIn(1f, 6f); val c = mid - Offset(window / 2, window / 2)
                    move = held((move - c) * (z / zoom) + c + pan, z, b); zoom = z // grows around the fingers
                } }) {
                if (b != null) {
                    val image = remember(b) { b.asImageBitmap() }
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                        val fit = size.width / minOf(b.width, b.height) * zoom
                        drawImage(image, dstOffset = androidx.compose.ui.unit.IntOffset(((size.width - b.width * fit) / 2 + move.x).toInt(), ((size.height - b.height * fit) / 2 + move.y).toInt()), dstSize = androidx.compose.ui.unit.IntSize((b.width * fit).toInt(), (b.height * fit).toInt()))
                    }
                    androidx.compose.foundation.Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) { drawRect(Color.Black.copy(alpha = 0.35f)); drawCircle(Color.Black, size.minDimension / 2, blendMode = BlendMode.Clear) }
                }
            }
        }
        Pill("Use photo", { picture?.let { onDone(crop(it, window, zoom, move.x, move.y)) } }, Modifier.padding(24.dp).fillMaxWidth(), enabled = picture != null)
    }
}
