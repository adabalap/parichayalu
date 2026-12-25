package com.adabala.parichayalu.ui

import android.content.res.Resources
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Where the colours come from. MEDHA is the default; PHONE follows the wallpaper colours on Android 12 and later. */
enum class Look { MEDHA, PHONE, OWN }

enum class Mode { PHONE, LIGHT, DARK }

/** A person's colour, and what is readable on it. */
data class Tint(val fill: Color, val on: Color)

data class Palette(
    val dark: Boolean, val ground: Color, val panel: Color, val ink: Color, val soft: Color, val line: Color,
    val primary: Color, val onPrimary: Color, val spark: Color, val onSpark: Color, val hero: Tint, val people: List<Tint>,
) {
    fun of(id: String) = people[(id.hashCode() and 0x7fffffff) % people.size]
}

fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return if (x > y) x / y else y / x }

/** White or near-black, whichever reads better. */
private fun Color.tint() = Tint(this, if (contrast(this, Color.White) >= 4.5f) Color.White else lerp(this, Color.Black, 0.94f))

private fun hex(v: Long) = Color(v)

// Medha's own colours: indigo, saffron, and the night of its brief.
private val MedhaDay = Palette(false, hex(0xFFFBFAFF), hex(0xFFEFEAFD), hex(0xFF1A1033), hex(0xFF5C5578), hex(0xFFE0D9F3),
    hex(0xFF5B3FA8), Color.White, hex(0xFFF48C2E), hex(0xFF3A1D00), Tint(hex(0xFF5B3FA8), Color.White),
    listOf(0xFF5B3FA8, 0xFFF6A04D, 0xFF3B2E7E, 0xFF8A55C8, 0xFFCFC2F5, 0xFF4A5BD0).map { hex(it).tint() })
private val MedhaNight = Palette(true, hex(0xFF0F1230), hex(0xFF1D2150), hex(0xFFECEBFF), hex(0xFFB3B0DA), hex(0xFF31366C),
    hex(0xFFA598FF), hex(0xFF14103A), hex(0xFFFFB657), hex(0xFF3A1D00), Tint(hex(0xFF3B2E7E), Color.White),
    listOf(0xFF7C62D6, 0xFFFFB657, 0xFF4A4FA8, 0xFFB79CF5, 0xFF5B3FA8, 0xFF8FA2FF).map { hex(it).tint() })

/** A whole palette from one hue, 0 to 360. Everything is checked for contrast rather than trusted. */
fun fromHue(hue: Float, dark: Boolean): Palette {
    fun hsl(h: Float, s: Float, l: Float) = Color.hsl(((h % 360f) + 360f) % 360f, s, l)
    var l = 0.46f
    while (contrast(hsl(hue, 0.55f, l), Color.White) < 5.6f) l -= 0.01f
    val base = hsl(hue, 0.55f, l)
    val spark = hsl(hue + 150f, 0.80f, 0.68f)
    val people = listOf(hsl(hue, 0.52f, l), hsl(hue + 150f, 0.75f, 0.70f), hsl(hue - 25f, 0.45f, 0.30f), hsl(hue + 28f, 0.48f, l + 0.06f), hsl(hue, 0.60f, 0.84f), hsl(hue - 45f, 0.50f, l + 0.04f)).map { it.tint() }
    return if (!dark) Palette(false, hsl(hue, 0.60f, 0.988f), hsl(hue, 0.50f, 0.945f), hsl(hue, 0.45f, 0.12f), hsl(hue, 0.16f, 0.38f), hsl(hue, 0.35f, 0.89f), base, Color.White, spark, lerp(spark, Color.Black, 0.86f), base.tint(), people)
    else {
        var p = 0.74f
        while (contrast(hsl(hue, 0.75f, p), hsl(hue, 0.35f, 0.18f)) < 5f) p += 0.01f
        Palette(true, hsl(hue, 0.35f, 0.085f), hsl(hue, 0.30f, 0.17f), hsl(hue, 0.40f, 0.95f), hsl(hue, 0.22f, 0.76f), hsl(hue, 0.25f, 0.29f), hsl(hue, 0.75f, p), hsl(hue, 0.50f, 0.12f), spark, lerp(spark, Color.Black, 0.86f), hsl(hue, 0.45f, 0.28f).tint(), people)
    }
}

private fun fromPhone(s: ColorScheme, dark: Boolean) = Palette(dark, s.surface, s.surfaceContainerHigh, s.onSurface, s.onSurfaceVariant, s.outlineVariant, s.primary, s.onPrimary, s.tertiaryContainer, s.onTertiaryContainer,
    if (dark) Tint(s.primaryContainer, s.onPrimaryContainer) else Tint(s.primary, s.onPrimary),
    listOf(Tint(s.primary, s.onPrimary), Tint(s.tertiaryContainer, s.onTertiaryContainer), Tint(s.secondary, s.onSecondary), Tint(s.primaryContainer, s.onPrimaryContainer), Tint(s.tertiary, s.onTertiary), Tint(s.secondaryContainer, s.onSecondaryContainer)))

val phoneHasColours = Build.VERSION.SDK_INT >= 31

@Composable
fun paletteFor(look: Look, hue: Float, dark: Boolean): Palette {
    val context = LocalContext.current
    val config = LocalConfiguration.current // changes when the wallpaper colours do
    return remember(look, hue, dark, config) {
        when {
            look == Look.PHONE && Build.VERSION.SDK_INT >= 31 -> fromPhone(if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context), dark)
            look == Look.OWN -> fromHue(hue, dark)
            else -> if (dark) MedhaNight else MedhaDay
        }
    }
}

val LocalPalette = staticCompositionLocalOf { MedhaDay }

/** The font the phone's own screens use. Makers name it in this setting; without it, Android's default is used. */
private val PhoneFont: FontFamily = runCatching {
    val r = Resources.getSystem()
    val name = r.getString(r.getIdentifier("config_bodyFontFamily", "string", "android"))
    if (name.isBlank()) FontFamily.Default
    else FontFamily(listOf(400, 500, 600, 700).map { Font(DeviceFontFamilyName(name), FontWeight(it)) })
}.getOrDefault(FontFamily.Default)

private fun style(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = PhoneFont, fontSize = size, lineHeight = line, fontWeight = weight, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

object Type {
    val hero = style(44.sp, 52.sp, FontWeight.SemiBold)
    val title = style(29.sp, 37.sp, FontWeight.SemiBold)
    val head = style(19.sp, 26.sp, FontWeight.SemiBold)
    val strong = style(17.sp, 24.sp, FontWeight.SemiBold)
    val body = style(17.sp, 25.sp)
    val small = style(14.5.sp, 20.sp)
}

@Composable
fun ParichayaluTheme(look: Look, hue: Float, mode: Mode, content: @Composable () -> Unit) {
    val dark = when (mode) { Mode.PHONE -> isSystemInDarkTheme(); Mode.LIGHT -> false; Mode.DARK -> true }
    val p = paletteFor(look, hue, dark)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = p.primary, onPrimary = p.onPrimary, secondary = p.primary, background = p.ground, onBackground = p.ink, surface = p.ground, onSurface = p.ink,
        onSurfaceVariant = p.soft, surfaceVariant = p.panel, outline = p.soft, outlineVariant = p.line, surfaceContainer = p.panel, surfaceContainerHigh = p.panel,
        surfaceContainerHighest = p.panel, surfaceContainerLow = p.panel, primaryContainer = p.panel, onPrimaryContainer = p.ink, secondaryContainer = p.panel, onSecondaryContainer = p.ink,
    )
    val type = Typography(
        headlineSmall = Type.title.copy(fontSize = 23.sp, lineHeight = 30.sp), headlineLarge = Type.title, titleLarge = Type.head, titleMedium = Type.strong, titleSmall = Type.strong,
        bodyLarge = Type.body, bodyMedium = Type.body.copy(fontSize = 16.sp, lineHeight = 24.sp), bodySmall = Type.small, labelLarge = Type.strong.copy(fontSize = 16.sp), labelMedium = Type.small, labelSmall = Type.small,
    )
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colors, Shapes(extraLarge = RoundedCornerShape(28.dp)), type, content) }
}
