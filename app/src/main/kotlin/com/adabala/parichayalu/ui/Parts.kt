package com.adabala.parichayalu.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Telugu

/** A person's circle: their photo, or their first letter on their own powder. */
@Composable
fun Face(c: Contact, size: Dp, telugu: Boolean, modifier: Modifier = Modifier) {
    val p = powder(c.id)
    val photo = remember(c.photo) {
        c.photo?.base64?.takeIf { it.isNotEmpty() }?.let { b -> runCatching { Base64.decode(b, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size).asImageBitmap() } }.getOrNull() }
    }
    Box(modifier.size(size).clip(CircleShape).background(p.fill).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(Telugu.initial(c.label, telugu), color = p.on, fontFamily = Anek, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.46f).sp, lineHeight = size.value.sp,
            maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.offset(y = size * 0.05f))
    }
}

@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, solid: Boolean = true, enabled: Boolean = true, fill: Color? = null, on: Color? = null) {
    val c = LocalPalette.current
    val back = fill ?: if (solid) c.rani else Color.Transparent
    val front = on ?: if (solid) c.onRani else c.ink
    Box(modifier.heightIn(min = 54.dp).clip(RoundedCornerShape(27.dp)).background(if (enabled) back else c.line)
        .then(if (solid) Modifier else Modifier.border(2.dp, c.ink, RoundedCornerShape(27.dp)))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, style = Type.strong, color = if (enabled) front else c.soft, textAlign = TextAlign.Center)
    }
}

/** A quiet text button. */
@Composable
fun Link(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalPalette.current.rani) {
    Box(modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, style = Type.strong, color = color, textAlign = TextAlign.Center)
    }
}

enum class Glyph { BACK, STAR, STAR_ON, SEARCH, GEAR, CLOSE, EDIT }

@Composable
fun IconTap(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LocalPalette.current.ink) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { GlyphIcon(glyph, tint) }
}

@Composable
fun GlyphIcon(glyph: Glyph, tint: Color, modifier: Modifier = Modifier) = Box(modifier.size(26.dp).drawBehind { drawGlyph(glyph, tint) })

private fun DrawScope.drawGlyph(g: Glyph, tint: Color) {
    val u = size.width / 24f
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(tint, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), 2.2f * u, StrokeCap.Round)
    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(2.2f * u, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    when (g) {
        Glyph.BACK -> { line(20f, 12f, 4f, 12f); line(10f, 6f, 4f, 12f); line(10f, 18f, 4f, 12f) }
        Glyph.CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
        Glyph.SEARCH -> { drawCircle(tint, 6.5f * u, Offset(10.5f * u, 10.5f * u), style = stroke); line(15.5f, 15.5f, 20f, 20f) }
        Glyph.EDIT -> { line(5f, 19f, 6.5f, 14f); line(6.5f, 14f, 16f, 4.5f); line(16f, 4.5f, 19.5f, 8f); line(19.5f, 8f, 10f, 17.5f); line(10f, 17.5f, 5f, 19f) }
        Glyph.GEAR -> { listOf(7f to 15f, 12f to 8f, 17f to 14f).forEachIndexed { i, (y, x) -> line(4f, y, 20f, y); drawCircle(tint, 3f * u, Offset(x * u, y * u)) } }
        Glyph.STAR, Glyph.STAR_ON -> {
            val path = androidx.compose.ui.graphics.Path()
            for (i in 0 until 10) {
                val r = if (i % 2 == 0) 9.5f else 4.2f; val a = Math.toRadians(-90.0 + i * 36)
                val x = (12 + r * Math.cos(a)).toFloat() * u; val y = (12.6 + r * Math.sin(a)).toFloat() * u
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            if (g == Glyph.STAR_ON) drawPath(path, tint)
            drawPath(path, tint, style = stroke)
        }
    }
}

@Composable
fun TopBar(onBack: () -> Unit, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 10.dp, end = 14.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconTap(Glyph.BACK, "Back", onBack)
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
fun PersonRow(c: Contact, telugu: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    Row(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 24.dp, vertical = 9.dp).heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Face(c, 48.dp, telugu)
        Column(Modifier.weight(1f)) {
            Text(c.label, style = Type.strong.copy(lineHeight = 28.sp), color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            about(c)?.let { Text(it, style = Type.small, color = p.soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        trailing()
    }
}

/** The most useful one line about someone. */
fun about(c: Contact): String? = c.notes.firstOrNull()?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
    ?: listOf(c.jobTitle, c.company).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null }
    ?: c.groups.firstOrNull() ?: c.phones.firstOrNull()?.value ?: c.emails.firstOrNull()?.value

@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Column(modifier.padding(top = 24.dp)) {
    Text(title, style = Type.head, color = LocalPalette.current.ink, modifier = Modifier.padding(bottom = 6.dp)); content()
}

val Edge = PaddingValues(horizontal = 24.dp)
