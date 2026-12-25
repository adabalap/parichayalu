package com.adabala.parichayalu.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adabala.parichayalu.R

/** Colours come from muggu powders: rani pink leads, marigold accents, and every person has a powder of their own. */
data class Palette(
    val dark: Boolean, val ground: Color, val panel: Color, val ink: Color, val soft: Color, val line: Color,
    val rani: Color, val onRani: Color, val marigold: Color = Color(0xFFFFB000), val onMarigold: Color = Color(0xFF2A1230),
)

private val Day = Palette(false, Color(0xFFFFFBFC), Color(0xFFFBEAF1), Color(0xFF2A1230), Color(0xFF6B5570), Color(0xFFEBDAE4), Color(0xFFD80E5A), Color.White)
private val Night = Palette(true, Color(0xFF1A0D1F), Color(0xFF2E1A36), Color(0xFFFCEFF6), Color(0xFFCDB5CF), Color(0xFF47334E), Color(0xFFFF6FA1), Color(0xFF2A0616))

val LocalPalette = staticCompositionLocalOf { Day }

data class Powder(val fill: Color, val on: Color)

private val Powders = listOf(
    Powder(Color(0xFFD80E5A), Color.White), Powder(Color(0xFFFFB000), Color(0xFF2A1230)), Powder(Color(0xFF00805F), Color.White),
    Powder(Color(0xFF1B62D6), Color.White), Powder(Color(0xFF6A2FE0), Color.White), Powder(Color(0xFFCB3A12), Color.White),
)

fun powder(id: String) = Powders[(id.hashCode() and 0x7fffffff) % Powders.size]

@OptIn(ExperimentalTextApi::class)
private fun face(weight: Int) = Font(R.font.anek, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
val Anek = FontFamily(face(400), face(500), face(600), face(700))

private fun style(size: TextUnit, line: TextUnit, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Anek, fontSize = size, lineHeight = line, fontWeight = weight)

object Type {
    val hero = style(50.sp, 54.sp, FontWeight.SemiBold)
    val title = style(33.sp, 39.sp, FontWeight.SemiBold)
    val head = style(20.sp, 27.sp, FontWeight.SemiBold)
    val strong = style(18.sp, 25.sp, FontWeight.SemiBold)
    val body = style(18.sp, 26.sp)
    val small = style(15.5.sp, 21.sp)
}

@Composable
fun ParichayaluTheme(content: @Composable () -> Unit) {
    val p = if (isSystemInDarkTheme()) Night else Day
    val base = if (p.dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = p.rani, onPrimary = p.onRani, secondary = p.rani, background = p.ground, onBackground = p.ink, surface = p.ground, onSurface = p.ink,
        onSurfaceVariant = p.soft, surfaceVariant = p.panel, outline = p.soft, outlineVariant = p.line, surfaceContainer = p.panel, surfaceContainerHigh = p.panel,
        surfaceContainerHighest = p.panel, surfaceContainerLow = p.panel, primaryContainer = p.panel, onPrimaryContainer = p.ink, secondaryContainer = p.panel, onSecondaryContainer = p.ink,
    )
    val m = Typography()
    val type = Typography(
        headlineSmall = Type.title.copy(fontSize = 25.sp, lineHeight = 31.sp), titleLarge = Type.head, titleMedium = Type.strong, titleSmall = Type.strong,
        bodyLarge = Type.body, bodyMedium = Type.body.copy(fontSize = 17.sp, lineHeight = 25.sp), bodySmall = Type.small,
        labelLarge = Type.strong.copy(fontSize = 17.sp), labelMedium = Type.small, labelSmall = Type.small, headlineLarge = m.headlineLarge.copy(fontFamily = Anek),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colors, Shapes(extraLarge = RoundedCornerShape(28.dp)), type, content)
    }
}
