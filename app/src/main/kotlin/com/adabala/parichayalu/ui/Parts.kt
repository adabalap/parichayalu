package com.adabala.parichayalu.ui

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Telugu

/** Material's "star border". The core icon set only has the filled one. */
private val HollowStar = ImageVector.Builder("HollowStar", 24.dp, 24.dp, 24f, 24f).addPath(
    androidx.compose.ui.graphics.vector.PathParser().parsePathString("M22 9.24l-7.19-.62L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21 12 17.27 18.18 21l-1.63-7.03L22 9.24zM12 15.4l-3.76 2.27 1-4.28-3.32-2.88 4.38-.38L12 6.1l1.71 4.04 4.38.38-3.32 2.88 1 4.28L12 15.4z").toNodes(),
    fill = androidx.compose.ui.graphics.SolidColor(Color.Black)).build()

enum class Glyph(val icon: ImageVector) {
    BACK(Icons.AutoMirrored.Outlined.ArrowBack), STAR(HollowStar), STAR_ON(Icons.Filled.Star), SEARCH(Icons.Outlined.Search), GEAR(Icons.Outlined.Settings), CLOSE(Icons.Outlined.Close),
    EDIT(Icons.Outlined.Edit), ADD(Icons.Outlined.Add), CALL(Icons.Outlined.Call), MAIL(Icons.Outlined.Email), SEND(Icons.AutoMirrored.Outlined.Send), SHARE(Icons.Outlined.Share), DELETE(Icons.Outlined.Delete),
    HOME(Icons.Outlined.Home), PERSON(Icons.Outlined.Person), LIST(Icons.AutoMirrored.Outlined.List), CHECK(Icons.Outlined.Check), MORE(Icons.Outlined.MoreVert), LOCK(Icons.Outlined.Lock),
}

/** A person's circle: their photo, or their first letter on their own colour. */
@Composable
fun Face(c: Contact, size: Dp, telugu: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPalette.current.of(c.id)
    val photo = remember(c.photo) {
        c.photo?.base64?.takeIf { it.isNotEmpty() }?.let { b -> runCatching { Base64.decode(b, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size).asImageBitmap() } }.getOrNull() }
    }
    Box(modifier.size(size).clip(CircleShape).background(p.fill).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(Telugu.initial(c.label, telugu), color = p.on, style = Type.strong, fontWeight = FontWeight.Medium, fontSize = (size.value * 0.45f).sp, lineHeight = size.value.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
    }
}

@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, solid: Boolean = true, enabled: Boolean = true) =
    if (solid) Button(onClick, modifier.heightIn(min = 48.dp), enabled) { Text(text) } else OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled) { Text(text) }

@Composable
fun Link(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: Glyph? = null) =
    TextButton(onClick, modifier.heightIn(min = 48.dp)) { if (glyph != null) Icon(glyph.icon, null, Modifier.padding(end = 8.dp).size(18.dp)); Text(text) }

@Composable
fun IconTap(glyph: Glyph, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) = IconButton(onClick, modifier) { Icon(glyph.icon, label, tint = tint) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, close: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) =
    TopAppBar({ Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = { if (onBack != null) IconTap(if (close) Glyph.CLOSE else Glyph.BACK, if (close) "Close" else "Back", onBack) }, actions = actions)

/** The most useful one line about someone. */
fun about(c: Contact): String? = c.notes.firstOrNull()?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
    ?: listOf(c.jobTitle, c.company).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null }
    ?: c.groups.firstOrNull() ?: c.phones.firstOrNull()?.value ?: c.emails.firstOrNull()?.value

/** A titled card, the building block of the longer screens. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
    Text(title, style = Type.label, color = LocalPalette.current.primary, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(LocalPalette.current.scheme.surfaceContainer)) { Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), content = content) }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, caps: KeyboardCapitalization = KeyboardCapitalization.None, lines: Int = 1) =
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = lines == 1, minLines = lines, keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = keyboard))

@Composable
fun Ask(title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(onDismissRequest = onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text(yes) } }, dismissButton = { TextButton(onNo) { Text("Cancel") } })
