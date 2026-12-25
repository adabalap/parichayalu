package com.adabala.parichayalu.ui

import android.content.res.Resources
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Where the colours come from. MEDHA is the default; PHONE follows the wallpaper colours on Android 12 and later. */
enum class Look { MEDHA, PHONE, OWN }

enum class Mode { PHONE, LIGHT, DARK }

/** A person's colour, and what is readable on it. */
data class Tint(val fill: Color, val on: Color)

fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return if (x > y) x / y else y / x }

/** People are always in full colour, whatever the theme. In rainbow order, so the flower on Home runs round the spectrum. */
val Rainbow = listOf(0xFFEA4335, 0xFFFA7B17, 0xFFFBBC04, 0xFF34A853, 0xFF24C1E0, 0xFF4285F4, 0xFFA142F4, 0xFFF538A0).map { v ->
    Color(v).let { Tint(it, if (contrast(it, Color.White) >= 3f) Color.White else Color(0xFF202124)) }
}

/** Material's colour scheme, plus who sits where on the flower. */
data class Palette(val scheme: ColorScheme, val dark: Boolean, val seats: Map<String, Int> = emptyMap()) {
    val ground get() = scheme.surface
    val panel get() = scheme.surfaceContainerHigh
    val ink get() = scheme.onSurface
    val soft get() = scheme.onSurfaceVariant
    val line get() = scheme.outlineVariant
    val primary get() = scheme.primary

    /** Close people are spread evenly round the rainbow; everyone else keeps a colour of their own. */
    /** The same colour as a pale ground with deep letters, for lists, where eight bright circles would shout. */
    fun calm(id: String): Tint {
        val t = of(id).fill
        val ground = androidx.compose.ui.graphics.lerp(scheme.surface, t, if (dark) 0.26f else 0.16f)
        var ink = t; var step = 0
        while (contrast(ink, ground) < 5f && step++ < 20) ink = androidx.compose.ui.graphics.lerp(ink, if (dark) Color.White else Color.Black, 0.1f)
        return Tint(ground, ink)
    }

    fun of(id: String) = Rainbow[seats[id] ?: ((id.hashCode() and 0x7fffffff) % Rainbow.size)]
}

/** Which colours to use for one to eight petals. Always in rainbow order, favouring the clearest ones. */
private val Seats = listOf(listOf(5), listOf(0, 5), listOf(0, 3, 5), listOf(0, 2, 3, 5), listOf(0, 2, 3, 5, 6), listOf(0, 1, 2, 3, 5, 6), listOf(0, 1, 2, 3, 4, 5, 6), listOf(0, 1, 2, 3, 4, 5, 6, 7))

fun seatsFor(close: List<String>): Map<String, Int> = if (close.isEmpty()) emptyMap() else if (close.size > 8) close.mapIndexed { i, id -> id to i % Rainbow.size }.toMap() else close.zip(Seats[close.size.coerceAtMost(8) - 1]).toMap()

private fun hex(v: Long) = Color(v)

// Medha's indigo and saffron in Material's roles, with the night of its brief for dark.
private val MedhaDay = lightColorScheme(
    primary = hex(0xFF5B3FA8), onPrimary = Color.White, primaryContainer = hex(0xFFE7E0FA), onPrimaryContainer = hex(0xFF241261), inversePrimary = hex(0xFFCDBDFF),
    secondary = hex(0xFF625A7C), onSecondary = Color.White, secondaryContainer = hex(0xFFE4DCF8), onSecondaryContainer = hex(0xFF241261),
    tertiary = hex(0xFF8F4E00), onTertiary = Color.White, tertiaryContainer = hex(0xFFFFDCBE), onTertiaryContainer = hex(0xFF2E1500),
    background = hex(0xFFFCFAFF), onBackground = hex(0xFF1A1033), surface = hex(0xFFFCFAFF), onSurface = hex(0xFF1A1033), surfaceVariant = hex(0xFFE7E1F2), onSurfaceVariant = hex(0xFF4C4663),
    surfaceTint = hex(0xFF5B3FA8), inverseSurface = hex(0xFF2F2942), inverseOnSurface = hex(0xFFF5EFFF), outline = hex(0xFF7B7494), outlineVariant = hex(0xFFD6CFE8),
    surfaceBright = hex(0xFFFCFAFF), surfaceDim = hex(0xFFDDD8EB), surfaceContainerLowest = Color.White, surfaceContainerLow = hex(0xFFF7F3FF), surfaceContainer = hex(0xFFF2EDFC), surfaceContainerHigh = hex(0xFFECE6F8), surfaceContainerHighest = hex(0xFFE6DFF4),
)
private val MedhaNight = darkColorScheme(
    primary = hex(0xFFB5A8FF), onPrimary = hex(0xFF1C1250), primaryContainer = hex(0xFF43358C), onPrimaryContainer = hex(0xFFE7E0FA), inversePrimary = hex(0xFF5B3FA8),
    secondary = hex(0xFFC8C1EA), onSecondary = hex(0xFF2B2650), secondaryContainer = hex(0xFF343570), onSecondaryContainer = hex(0xFFE6E1FF),
    tertiary = hex(0xFFFFB657), onTertiary = hex(0xFF3A1D00), tertiaryContainer = hex(0xFF6A3B00), onTertiaryContainer = hex(0xFFFFDCBE),
    background = hex(0xFF0F1230), onBackground = hex(0xFFECEBFF), surface = hex(0xFF0F1230), onSurface = hex(0xFFECEBFF), surfaceVariant = hex(0xFF34375F), onSurfaceVariant = hex(0xFFC5C3E4),
    surfaceTint = hex(0xFFB5A8FF), inverseSurface = hex(0xFFECEBFF), inverseOnSurface = hex(0xFF23264A), outline = hex(0xFF8F8DB8), outlineVariant = hex(0xFF383C6E),
    surfaceBright = hex(0xFF2F3465), surfaceDim = hex(0xFF0F1230), surfaceContainerLowest = hex(0xFF0A0C24), surfaceContainerLow = hex(0xFF151839), surfaceContainer = hex(0xFF1A1E45), surfaceContainerHigh = hex(0xFF212551), surfaceContainerHighest = hex(0xFF2A2E5E),
)

/** A whole scheme from one hue, 0 to 360. Lightness is adjusted until the contrast is right, because hues differ. */
fun fromHue(hue: Float, dark: Boolean): ColorScheme {
    fun c(s: Float, l: Float, h: Float = hue) = Color.hsl(((h % 360f) + 360f) % 360f, s, l)
    val third = hue + 60f
    fun deep(h: Float, s: Float): Color { var l = 0.46f; while (contrast(c(s, l, h), Color.White) < 6f) l -= 0.01f; return c(s, l, h) }
    fun pale(h: Float, s: Float, against: Color): Color { var l = 0.74f; while (contrast(c(s, l, h), against) < 6f) l += 0.01f; return c(s, l, h) }
    return if (!dark) lightColorScheme(
        primary = deep(hue, 0.55f), onPrimary = Color.White, primaryContainer = c(0.65f, 0.90f), onPrimaryContainer = c(0.60f, 0.14f), inversePrimary = c(0.70f, 0.80f),
        secondary = deep(hue, 0.18f), onSecondary = Color.White, secondaryContainer = c(0.45f, 0.89f), onSecondaryContainer = c(0.50f, 0.13f),
        tertiary = deep(third, 0.45f), onTertiary = Color.White, tertiaryContainer = c(0.60f, 0.89f, third), onTertiaryContainer = c(0.55f, 0.13f, third),
        background = c(0.60f, 0.988f), onBackground = c(0.35f, 0.11f), surface = c(0.60f, 0.988f), onSurface = c(0.35f, 0.11f), surfaceVariant = c(0.25f, 0.91f), onSurfaceVariant = c(0.18f, 0.30f),
        surfaceTint = deep(hue, 0.55f), inverseSurface = c(0.20f, 0.20f), inverseOnSurface = c(0.40f, 0.96f), outline = c(0.12f, 0.48f), outlineVariant = c(0.25f, 0.84f),
        surfaceBright = c(0.60f, 0.988f), surfaceDim = c(0.20f, 0.87f), surfaceContainerLowest = Color.White, surfaceContainerLow = c(0.45f, 0.97f), surfaceContainer = c(0.40f, 0.95f), surfaceContainerHigh = c(0.35f, 0.93f), surfaceContainerHighest = c(0.30f, 0.91f))
    else {
        val top = c(0.22f, 0.22f)
        darkColorScheme(
            primary = pale(hue, 0.70f, top), onPrimary = c(0.60f, 0.13f), primaryContainer = c(0.45f, 0.28f), onPrimaryContainer = c(0.65f, 0.92f), inversePrimary = deep(hue, 0.55f),
            secondary = pale(hue, 0.25f, top), onSecondary = c(0.35f, 0.15f), secondaryContainer = c(0.28f, 0.27f), onSecondaryContainer = c(0.45f, 0.92f),
            tertiary = pale(third, 0.60f, top), onTertiary = c(0.55f, 0.13f, third), tertiaryContainer = c(0.42f, 0.27f, third), onTertiaryContainer = c(0.60f, 0.92f, third),
            background = c(0.30f, 0.07f), onBackground = c(0.25f, 0.93f), surface = c(0.30f, 0.07f), onSurface = c(0.25f, 0.93f), surfaceVariant = c(0.18f, 0.27f), onSurfaceVariant = c(0.18f, 0.80f),
            surfaceTint = pale(hue, 0.70f, top), inverseSurface = c(0.25f, 0.92f), inverseOnSurface = c(0.22f, 0.18f), outline = c(0.12f, 0.60f), outlineVariant = c(0.18f, 0.28f),
            surfaceBright = c(0.22f, 0.24f), surfaceDim = c(0.30f, 0.07f), surfaceContainerLowest = c(0.32f, 0.04f), surfaceContainerLow = c(0.28f, 0.10f), surfaceContainer = c(0.26f, 0.125f), surfaceContainerHigh = c(0.24f, 0.165f), surfaceContainerHighest = top)
    }
}

val phoneHasColours = Build.VERSION.SDK_INT >= 31

@Composable
fun schemeFor(look: Look, hue: Float, dark: Boolean): ColorScheme {
    val context = LocalContext.current
    val config = LocalConfiguration.current // changes when the wallpaper colours do
    return remember(look, hue, dark, config) {
        when {
            look == Look.PHONE && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            look == Look.OWN -> fromHue(hue, dark)
            else -> if (dark) MedhaNight else MedhaDay
        }
    }
}

val LocalPalette = staticCompositionLocalOf { Palette(MedhaDay, false) }

/** The font the phone's own screens use. Makers name it in this setting; without it, Android's default is used. */
private val PhoneFont: FontFamily = runCatching {
    val r = Resources.getSystem()
    val name = r.getString(r.getIdentifier("config_bodyFontFamily", "string", "android"))
    if (name.isBlank()) FontFamily.Default
    else FontFamily(listOf(400, 500, 700).map { Font(DeviceFontFamilyName(name), FontWeight(it)) })
}.getOrDefault(FontFamily.Default)

/** Material's type scale, in the phone's font. */
private val Scale = Typography().run {
    fun TextStyle.f() = copy(fontFamily = PhoneFont, letterSpacing = 0.sp)
    Typography(displayLarge.f(), displayMedium.f(), displaySmall.f(), headlineLarge.f(), headlineMedium.f(), headlineSmall.f(), titleLarge.f(), titleMedium.f(), titleSmall.f(),
        bodyLarge.f(), bodyMedium.f(), bodySmall.f(), labelLarge.f(), labelMedium.f(), labelSmall.f())
}

object Type {
    val title = Scale.headlineMedium
    val head = Scale.titleLarge
    val strong = Scale.titleMedium
    val body = Scale.bodyLarge
    val small = Scale.bodyMedium
    val label = Scale.labelLarge
}

@Composable
fun ParichayaluTheme(look: Look, hue: Float, mode: Mode, close: List<String>, content: @Composable () -> Unit) {
    val dark = when (mode) { Mode.PHONE -> isSystemInDarkTheme(); Mode.LIGHT -> false; Mode.DARK -> true }
    val scheme = schemeFor(look, hue, dark)
    val palette = remember(scheme, dark, close) { Palette(scheme, dark, seatsFor(close)) }
    CompositionLocalProvider(LocalPalette provides palette) { MaterialTheme(colorScheme = scheme, typography = Scale, content = content) }
}
