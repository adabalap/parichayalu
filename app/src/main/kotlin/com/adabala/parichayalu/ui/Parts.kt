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
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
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
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import com.adabala.parichayalu.core.away
import com.adabala.parichayalu.core.full
import com.adabala.parichayalu.core.Telugu

/** Material shapes the core icon set doesn't have. */
private fun drawn(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString(path).toNodes(), fill = androidx.compose.ui.graphics.SolidColor(Color.Black)).build()

private val HollowStar = drawn("Star", "M22 9.24l-7.19-.62L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21 12 17.27 18.18 21l-1.63-7.03L22 9.24zM12 15.4l-3.76 2.27 1-4.28-3.32-2.88 4.38-.38L12 6.1l1.71 4.04 4.38.38-3.32 2.88 1 4.28L12 15.4z")
private val Crowd = drawn("People", "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z")
private val Bubble = drawn("Chat", "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H5.17L4 17.17V4h16v12z")
private val Case = drawn("Work", "M20 6h-4V4c0-1.11-.89-2-2-2h-4c-1.11 0-2 .89-2 2v2H4c-1.11 0-1.99.89-1.99 2L2 19c0 1.11.89 2 2 2h16c1.11 0 2-.89 2-2V8c0-1.11-.89-2-2-2zM10 4h4v2h-4V4zm10 15H4V8h16v11z")
private val Tag = drawn("Label", "M17.63 5.84C17.27 5.33 16.67 5 16 5L5 5.01C3.9 5.01 3 5.9 3 7v10c0 1.1.9 1.99 2 1.99L16 19c.67 0 1.27-.33 1.63-.84L22 12l-4.37-6.16zM16 17H5V7h11l3.55 5L16 17z")
private val Chain = drawn("Link", "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z")
private val HangUp = drawn("End", "M12 9c-1.6 0-3.15.25-4.6.72v3.1c0 .39-.23.74-.56.9-.98.49-1.87 1.12-2.66 1.85-.18.18-.43.28-.7.28-.28 0-.53-.11-.71-.29L.29 13.08c-.18-.17-.29-.42-.29-.7 0-.28.11-.53.29-.71C3.34 8.78 7.46 7 12 7s8.66 1.78 11.71 4.67c.18.18.29.43.29.71 0 .28-.11.53-.29.71l-2.48 2.48c-.18.18-.43.29-.71.29-.27 0-.52-.11-.7-.28-.79-.74-1.69-1.36-2.67-1.85-.33-.16-.56-.5-.56-.9v-3.1C15.15 9.25 13.6 9 12 9z")
private val MicOff = drawn("Mute", "M19 11h-1.7c0 .74-.16 1.43-.43 2.05l1.23 1.23c.56-.98.9-2.09.9-3.28zm-4.02.17c0-.06.02-.11.02-.17V5c0-1.66-1.34-3-3-3S9 3.34 9 5v.18l5.98 5.99zM4.27 3L3 4.27l6.01 6.01V11c0 1.66 1.33 3 2.99 3 .22 0 .44-.03.65-.08l1.66 1.66c-.71.33-1.5.52-2.31.52-2.76 0-5.3-2.1-5.3-5.1H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c.91-.13 1.77-.45 2.54-.9L19.73 21 21 19.73 4.27 3z")
private val Dots = drawn("Keypad", "M12 19c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zM6 1c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm12-8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm-6 8c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm6 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0-6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm-6 0c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0-6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z")
private val Loud = drawn("Speaker", "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z")
private val Headset = drawn("Headset", "M12 1c-4.97 0-9 4.03-9 9v7c0 1.66 1.34 3 3 3h3v-8H5v-2c0-3.87 3.13-7 7-7s7 3.13 7 7v2h-4v8h3c1.66 0 3-1.34 3-3v-7c0-4.97-4.03-9-9-9z")
private val Bars = drawn("Hold", "M6 19h4V5H6v14zm8-14v14h4V5h-4z")
private val Fork = drawn("Join", "M17 20.41L18.41 19 15 15.59 13.59 17 17 20.41zM7.5 8H11v5.59L5.59 19 7 20.41l6-6V8h3.5L12 3.5 7.5 8z")
private val Rub = drawn("Backspace", "M22 3H7c-.69 0-1.23.35-1.59.88L0 12l5.41 8.11c.36.53.9.89 1.59.89h15c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 16H7.07L2.4 12l4.66-7H22v14zm-11.59-2L14 13.41 17.59 17 19 15.59 15.41 12 19 8.41 17.59 7 14 10.59 10.41 7 9 8.41 12.59 12 9 15.59z")
private val Turn = drawn("Turn", "M15.55 5.55L11 1v3.07C7.06 4.56 4 7.92 4 12s3.05 7.44 7 7.93v-2.02c-2.84-.48-5-2.94-5-5.91s2.16-5.43 5-5.91V10l4.55-4.45zM19.93 11c-.17-1.39-.72-2.73-1.62-3.89l-1.42 1.42c.54.75.88 1.6 1.02 2.47h2.02zM13 17.9v2.02c1.39-.17 2.74-.71 3.9-1.61l-1.44-1.44c-.75.54-1.59.89-2.46 1.03zm3.89-2.42l1.42 1.41c.9-1.16 1.45-2.5 1.62-3.89h-2.02c-.14.87-.48 1.72-1.02 2.48z")
private val Grid = drawn("Sheet", "M20 2H4c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zM8 20H4v-4h4v4zm0-6H4v-4h4v4zm0-6H4V4h4v4zm6 12h-4v-4h4v4zm0-6h-4v-4h4v4zm0-6h-4V4h4v4zm6 12h-4v-4h4v4zm0-6h-4v-4h4v4zm0-6h-4V4h4v4z")
private val Note = drawn("Song", "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z")
private val Clock = drawn("History", "M13 3c-4.97 0-9 4.03-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42C8.27 19.99 10.51 21 13 21c4.97 0 9-4.03 9-9s-4.03-9-9-9zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z")

private val Paint = drawn("Colours", "M12 3c-4.97 0-9 4.03-9 9s4.03 9 9 9c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9c-.83 0-1.5-.67-1.5-1.5S5.67 9 6.5 9 8 9.67 8 10.5 7.33 12 6.5 12zm3-4C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5s1.5.67 1.5 1.5S10.33 8 9.5 8zm5 0c-.83 0-1.5-.67-1.5-1.5S13.67 5 14.5 5s1.5.67 1.5 1.5S15.33 8 14.5 8zm3 4c-.83 0-1.5-.67-1.5-1.5S16.67 9 17.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z")
private val Spark = drawn("Tidy", "M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z")
private val Funnel = drawn("Filter", "M10 18h4v-2h-4v2zM3 6v2h18V6H3zm3 7h12v-2H6v2z")
private val Pennant = drawn("Point", "M14.4 6L14 4H5v17h2v-7h5.6l.4 2h7V6z")
private val Ticks = drawn("All", "M18 7l-1.41-1.41-6.34 6.34 1.41 1.41L18 7zm4.24-1.41L11.66 16.17 7.48 12l-1.41 1.41L11.66 19l12-12-1.42-1.41zM.41 13.41L6 19l1.41-1.41L1.83 12 .41 13.41z")
private val Camera = drawn("Video", "M17 10.5V7c0-.55-.45-1-1-1H4c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h12c.55 0 1-.45 1-1v-3.5l4 4v-11l-4 4z")
private val CameIn = drawn("Incoming", "M20 5.41L18.59 4 7 15.59V9H5v10h10v-2H8.41z")
private val WentOut = drawn("Outgoing", "M9 5v2h6.59L4 18.59 5.41 20 17 8.41V15h2V5z")
private val NotTaken = drawn("Missed", "M19.59 7L12 14.59 6.41 9H11V7H3v8h2v-4.59l7 7 9-9z")
private val Mirror = drawn("Flip", "M15 21h2v-2h-2v2zm4-12h2V7h-2v2zM3 5v14c0 1.1.9 2 2 2h4v-2H5V5h4V3H5c-1.1 0-2 .9-2 2zm16-2v2h2c0-1.1-.9-2-2-2zm-8 20h2V1h-2v22zm8-6h2v-2h-2v2zM15 5h2V3h-2v2zm4 8h2v-2h-2v2zm0 8c1.1 0 2-.9 2-2h-2v2z")
private val Frame = drawn("Whole", "M5 5h5V3H3v7h2V5zm0 9H3v7h7v-2H5v-5zm14 5h-5v2h7v-7h-2v5zm0-14v5h2V3h-7v2h5z")
private val Lens = drawn("Camera", "M12 15.2a3.2 3.2 0 1 0 0-6.4 3.2 3.2 0 0 0 0 6.4zM9 2L7.17 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2h-3.17L15 2H9zm3 15c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5z")
private val Gallery = drawn("Pictures", "M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z")
private val Barred = drawn("Block", "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 3.55.63 4.9 1.69L5.69 16.9C4.63 15.55 4 13.85 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1C19.37 8.45 20 10.15 20 12c0 4.42-3.58 8-8 8z")

private val Minus = drawn("Minus", "M7 11v2h10v-2H7zM12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z")

private val Code = drawn("QR code", "M3 11h8V3H3v8zm2-6h4v4H5V5zM3 21h8v-8H3v8zm2-6h4v4H5v-4zM13 3v8h8V3h-8zm6 6h-4V5h4v4zM19 19h2v2h-2zM13 13h2v2h-2zM15 15h2v2h-2zM13 17h2v2h-2zM15 19h2v2h-2zM17 17h2v2h-2zM17 13h2v2h-2zM19 15h2v2h-2z")
private val Bell = drawn("Reminder", "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.9 2 2 2zm6-6v-5c0-3.07-1.63-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.64 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2zm-2 1H8v-6c0-2.48 1.51-4.5 4-4.5s4 2.02 4 4.5v6z")
private val Hush = drawn("Muted", "M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z")

enum class Glyph(val icon: ImageVector) {
    BACK(Icons.AutoMirrored.Outlined.ArrowBack), STAR(HollowStar), STAR_ON(Icons.Filled.Star), SEARCH(Icons.Outlined.Search), GEAR(Icons.Outlined.Settings), CLOSE(Icons.Outlined.Close),
    EDIT(Icons.Outlined.Edit), ADD(Icons.Outlined.Add), CALL(Icons.Outlined.Call), MAIL(Icons.Outlined.Email), SEND(Icons.AutoMirrored.Outlined.Send), SHARE(Icons.Outlined.Share), DELETE(Icons.Outlined.Delete),
    HOME(Icons.Outlined.Home), PERSON(Icons.Outlined.Person), LIST(Icons.AutoMirrored.Outlined.List), CHECK(Icons.Outlined.Check), MORE(Icons.Outlined.MoreVert), LOCK(Icons.Outlined.Lock),
    MENU(Icons.Outlined.Menu), DATE(Icons.Outlined.DateRange), PLACE(Icons.Outlined.Place), DOWN(Icons.Outlined.ArrowDropDown), CROWD(Crowd), CHAT(Bubble), WORK(Case), TAG(Tag), LINK(Chain), HISTORY(Clock),
    HANGUP(HangUp), MIC_OFF(MicOff), KEYS(Dots), SPEAKER(Loud), HEADSET(Headset), PAUSE(Bars), MERGE(Fork), BACKSPACE(Rub), NOTE(Note), TURN(Turn), GRID(Grid), PLAY(Icons.Outlined.PlayArrow), PAINT(Paint), SPARK(Spark), FILTER(Funnel), FLAG(Pennant), TICKS(Ticks), VIDEO(Camera), IN(CameIn), OUT(WentOut), MISSED(NotTaken), BLOCK(Barred), FLIP(Mirror), WHOLE(Frame), PHOTO(Lens), PICTURE(Gallery), MINUS(Minus), INFO(Icons.Outlined.Info), QR(Code), MUTED(Hush), BELL(Bell)
}

private val Photos = object : android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>((Runtime.getRuntime().maxMemory() / 8).coerceIn(16L shl 20, 64L shl 20).toInt()) { override fun sizeOf(key: String, value: androidx.compose.ui.graphics.ImageBitmap) = value.width * value.height * 4 }

/**
 * Their photo, or null while it is being read. It is read from the book the first time it shows, and kept at about the size it is
 * drawn at, so a long list scrolls without a hitch and without holding every picture. [px] is that size; 0 is the whole picture.
 */
@Composable
fun rememberPhoto(c: Contact, px: Int = 0): androidx.compose.ui.graphics.ImageBitmap? {
    val photo = c.photo?.takeIf { it.base64.isNotEmpty() || it.away } ?: return null
    val near = when { px == 0 -> 0; px <= 160 -> 160; px <= 360 -> 360; else -> 0 } // a few sizes, so the same picture isn't kept many times over
    val key = photo.uri + photo.base64 + "@" + near
    val shown = androidx.compose.runtime.produceState(Photos.get(key), key) { value = Photos.get(key) ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { picture(photo, near) }?.also { Photos.put(key, it) } }
    return shown.value
}

private fun picture(p: com.adabala.parichayalu.core.Photo, px: Int): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val bytes = Base64.decode(p.full()!!.base64, Base64.DEFAULT); val how = BitmapFactory.Options()
    if (px > 0) { how.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, how); how.inJustDecodeBounds = false; var n = 1; while (minOf(how.outWidth, how.outHeight) / (n * 2) >= px) n *= 2; how.inSampleSize = n }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, how).asImageBitmap()
}.getOrNull()

/** A person's circle: their photo, or their first letter on their own colour. */
@Composable
fun Face(c: Contact, size: Dp, telugu: Boolean, modifier: Modifier = Modifier, bright: Boolean = false) {
    val palette = LocalPalette.current
    val p = remember(c.id, palette, bright) { if (bright) palette.of(c.id) else palette.calm(c.id) }
    val photo = rememberPhoto(c, with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() })
    Box(modifier.size(size).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(p.fill, Color.White, if (palette.dark) 0.06f else 0.22f), p.fill))).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(Telugu.initial(c.label, telugu), color = p.on, style = Type.strong, fontWeight = FontWeight.Medium, fontSize = (size.value * 0.4f).sp, lineHeight = size.value.sp, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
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
fun TopBar(title: String, onBack: (() -> Unit)?, close: Boolean = false, clear: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) =
    TopAppBar({ Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, navigationIcon = { if (onBack != null) IconTap(if (close) Glyph.CLOSE else Glyph.BACK, if (close) "Close" else "Back", onBack) }, actions = actions,
        colors = if (clear) androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent) else androidx.compose.material3.TopAppBarDefaults.topAppBarColors())

/** The most useful one line about someone. */
fun about(c: Contact): String? = c.notes.firstOrNull()?.lineSequence()?.firstOrNull()?.takeIf { it.isNotBlank() }
    ?: listOf(c.jobTitle, c.company).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { null }
    ?: c.groups.firstOrNull() ?: c.phones.firstOrNull()?.value ?: c.emails.firstOrNull()?.value

private val Soft = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)

/** A rounded panel that holds related rows. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier.fillMaxWidth(), shape = Soft, colors = CardDefaults.cardColors(LocalPalette.current.scheme.surfaceContainer)) { Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), content = content) }

/** A titled panel, the building block of the longer screens. */
@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().padding(top = 20.dp)) {
    Text(title, style = Type.strong, color = LocalPalette.current.primary, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
    Panel(content = content)
}

/** The room a screen has: between its bars, and above the keyboard while that is open. */
fun Modifier.room(pad: androidx.compose.foundation.layout.PaddingValues): Modifier = padding(pad).consumeWindowInsets(pad).imePadding()

/**
 * Keeps what is being typed in above the keyboard, with [below] of what follows it, so the next box or an answer can be seen too.
 * It looks again when the keyboard changes height, and when [again] changes.
 */
@Composable
fun Modifier.inView(below: Dp = 72.dp, again: Any? = null): Modifier {
    val ask = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var on by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val keys = WindowInsets.ime; val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(on, again) {
        if (on) snapshotFlow { keys.getBottom(density) }.collectLatest { h ->
            kotlinx.coroutines.delay(60) // the keyboard slides; the last height is the one that counts
            if (h > 0) ask.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, size.width.toFloat(), size.height + with(density) { below.toPx() }))
        }
    }
    return bringIntoViewRequester(ask).onSizeChanged { size = it }.onFocusChanged { on = it.hasFocus }
}

/** Dragging a list means looking, not typing, so the keyboard makes room. */
@Composable
fun KeysAway(list: androidx.compose.foundation.lazy.LazyListState) {
    val keys = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) keys?.hide() }
}

/** Text fields without boxes or underlines: the panel they sit on is the shape. */
@Composable
private fun bare(ground: Color) = androidx.compose.material3.TextFieldDefaults.colors(focusedContainerColor = ground, unfocusedContainerColor = ground, disabledContainerColor = ground,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent)

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, caps: KeyboardCapitalization = KeyboardCapitalization.None, lines: Int = 1) =
    androidx.compose.material3.TextField(value, onChange, modifier.inView().fillMaxWidth(), label = { Text(label) }, singleLine = lines == 1, minLines = lines, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = bare(LocalPalette.current.panel), keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = keyboard))

/** One line of a form: an icon for the first of its kind, the words, and whatever belongs at the end. [clear] empties it, or takes the line away, by its minus. */
@Composable
fun Line(glyph: Glyph?, label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, caps: KeyboardCapitalization = KeyboardCapitalization.None, lines: Int = 1, wraps: Boolean = false, clear: (() -> Unit)? = null, end: @Composable RowScope.() -> Unit = {}) =
    androidx.compose.foundation.layout.Row(Modifier.inView(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.padding(start = 20.dp).size(24.dp)) { if (glyph != null) Icon(glyph.icon, null, tint = LocalPalette.current.soft) }
        androidx.compose.material3.TextField(value, onChange, Modifier.weight(1f), label = { Text(label) }, singleLine = !wraps, minLines = lines, colors = bare(Color.Transparent),
            keyboardOptions = KeyboardOptions(capitalization = caps, keyboardType = keyboard, imeAction = if (wraps) androidx.compose.ui.text.input.ImeAction.Default else androidx.compose.ui.text.input.ImeAction.Next))
        end()
        if (clear != null) IconTap(Glyph.MINUS, "Remove ${label.lowercase()}", clear, tint = LocalPalette.current.soft)
    }

@Composable
fun Rule() = androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 60.dp), color = LocalPalette.current.line.copy(alpha = 0.6f))

/** Set while one screen gives way to another, so a face can grow from a list or a tile into its page. */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
val LocalZoom = androidx.compose.runtime.compositionLocalOf<Pair<androidx.compose.animation.SharedTransitionScope, androidx.compose.animation.AnimatedVisibilityScope>?> { null }

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.zoom(id: String): Modifier {
    val (shared, seen) = LocalZoom.current ?: return this
    return with(shared) { this@zoom.sharedBounds(rememberSharedContentState("face-$id"), seen) }
}

@Composable
fun Ask(title: String, text: String, yes: String, onYes: () -> Unit, onNo: () -> Unit) = AlertDialog(onDismissRequest = onNo, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onYes) { Text(yes) } }, dismissButton = { TextButton(onNo) { Text("Cancel") } })

/** An icon on its own bright colour, so a long page can be read by colour as well as words. */
@Composable
fun Mark(glyph: Glyph, colour: Color, size: Dp = 40.dp) {
    val top = androidx.compose.ui.graphics.lerp(colour, Color.White, 0.18f); val low = androidx.compose.ui.graphics.lerp(colour, Color.Black, 0.14f)
    val ink = if (contrast(low, Color.White) >= 2.6f) Color.White else Color(0xFF3A2A00)
    Box(Modifier.size(size).clip(androidx.compose.foundation.shape.RoundedCornerShape(size * 0.34f)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(top, low))).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { Icon(glyph.icon, null, Modifier.size(size * 0.55f), tint = ink) }
}

/** Words in a narrow button. They get smaller to fit, so nothing is cut off with a wide font or large text. */
@Composable
fun Snug(text: String) = androidx.compose.foundation.text.BasicText(text, style = LocalTextStyle.current.copy(color = LocalContentColor.current), maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = LocalTextStyle.current.fontSize.takeIf { it.isSp } ?: 14.sp, stepSize = 0.5.sp))

private val AppIcons = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()
/** The app's own icon, as this phone has it, or null when it isn't here. */
@Composable
fun rememberAppIcon(vararg packages: String?): androidx.compose.ui.graphics.ImageBitmap? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(*packages) { packages.filterNotNull().firstNotNullOfOrNull { p -> AppIcons.getOrPut(p) { runCatching {
        val d = ctx.packageManager.getApplicationIcon(p); val b = android.graphics.Bitmap.createBitmap(168, 168, android.graphics.Bitmap.Config.ARGB_8888); d.setBounds(0, 0, 168, 168); d.draw(android.graphics.Canvas(b)); b.asImageBitmap() }.getOrNull() } } }
}
/** An app's own icon where there is one, and otherwise ours. */
@Composable
fun AppMark(icon: androidx.compose.ui.graphics.ImageBitmap?, glyph: Glyph, colour: Color, size: Dp = 40.dp) = if (icon != null) Image(icon, null, Modifier.size(size)) else Mark(glyph, colour, size)
@Composable
fun whatsAppIcon() = rememberAppIcon("com.whatsapp", "com.whatsapp.w4b")

/** Soft light from the top corners, in the theme's own colours. It sits behind everything and fades before the content begins. */
@Composable
fun Modifier.glow(first: Color = LocalPalette.current.primary, second: Color = Rainbow[4].fill, third: Color = Rainbow[7].fill, reach: Dp = 340.dp): Modifier {
    val c = LocalPalette.current; val s = if (c.dark) 0.36f else 0.32f
    return background(c.ground).drawBehind {
        val far = reach.toPx()
        fun light(at: androidx.compose.ui.geometry.Offset, colour: Color, a: Float) = drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(colour.copy(alpha = a), Color.Transparent), at, far), far, at)
        light(androidx.compose.ui.geometry.Offset(0f, 0f), first, s); light(androidx.compose.ui.geometry.Offset(size.width, 0f), second, s * 0.9f); light(androidx.compose.ui.geometry.Offset(size.width * 0.55f, -far * 0.35f), third, s * 0.7f)
    }
}
