package com.adabala.parichayalu.ui

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.view.ContextThemeWrapper
import android.widget.TextView
import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.adabala.parichayalu.R

/** The fonts to choose from. The Google ones are inside the app, so nothing is downloaded. */
enum class Lettering(val title: String, val note: String) {
    PHONE("Your phone's font", "Follows the font set for the whole phone"),
    GOOGLE_SANS("Google Sans Flex", "Clean and modern"),
    NUNITO("Nunito", "Soft and round"),
    LEXEND("Lexend", "Wide letters, made for easy reading"),
    ATKINSON("Atkinson Hyperlegible", "The clearest letters and numbers"),
    ANEK("Anek Telugu", "English and Telugu drawn to match"),
}

/** The font in use. Changing it redraws every screen. */
object Letters {
    var now by mutableStateOf(Lettering.PHONE); private set
    private var phone: Typeface by mutableStateOf(Typeface.DEFAULT)
    private var made: Triple<Lettering, Typeface, Typography>? = null

    fun start(context: Context) { now = Lettering.entries.firstOrNull { it.name == prefs(context).getString("font", null) } ?: Lettering.PHONE; look(context) }
    fun choose(context: Context, l: Lettering) { now = l; prefs(context).edit().putString("font", l.name).apply() }
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Asks for the font the way the phone's own screens get it, so a font chosen in the phone's settings is used here too. */
    fun look(context: Context) {
        val found = runCatching { TextView(ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault)).apply { setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium) }.typeface }.getOrNull() ?: Typeface.DEFAULT
        if (found != phone) phone = found
    }

    val scale: Typography get() {
        val want = now; val base = phone
        made?.let { (l, t, s) -> if (l == want && t == base) return s }
        return typography(family(want)).also { made = Triple(want, base, it) }
    }

    fun family(l: Lettering): FontFamily = when (l) {
        Lettering.PHONE -> FontFamily(listOf(400, 500, 700).map { PhoneFont(phone, FontWeight(it)) })
        Lettering.GOOGLE_SANS -> bending(R.font.google_sans); Lettering.NUNITO -> bending(R.font.nunito); Lettering.LEXEND -> bending(R.font.lexend); Lettering.ATKINSON -> bending(R.font.atkinson)
        Lettering.ANEK -> FontFamily(Font(R.font.anek_400, FontWeight(400)), Font(R.font.anek_500, FontWeight(500)), Font(R.font.anek_700, FontWeight(700)))
    }

    @OptIn(ExperimentalTextApi::class)
    private fun bending(file: Int) = FontFamily(listOf(400, 500, 700).map { Font(file, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

    private fun typography(f: FontFamily) = Typography().run {
        fun TextStyle.f() = copy(fontFamily = f, letterSpacing = 0.sp)
        Typography(displayLarge.f(), displayMedium.f(), displaySmall.f(), headlineLarge.f(), headlineMedium.f(), headlineSmall.f(), titleLarge.f(), titleMedium.f(), titleSmall.f(),
            bodyLarge.f(), bodyMedium.f(), bodySmall.f(), labelLarge.f(), labelMedium.f(), labelSmall.f())
    }
}

private object FromPhone : AndroidFont.TypefaceLoader {
    override fun loadBlocking(context: Context, font: AndroidFont): Typeface = (font as PhoneFont).run { if (Build.VERSION.SDK_INT >= 28) Typeface.create(base, weight.weight, false) else Typeface.create(base, if (weight.weight >= 600) Typeface.BOLD else Typeface.NORMAL) }
    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface = loadBlocking(context, font)
}

private class PhoneFont(val base: Typeface, override val weight: FontWeight) : AndroidFont(FontLoadingStrategy.Blocking, FromPhone, FontVariation.Settings()) {
    override val style = FontStyle.Normal
    override fun equals(other: Any?) = other is PhoneFont && other.base == base && other.weight == weight
    override fun hashCode() = 31 * base.hashCode() + weight.hashCode()
}

object Type {
    val title get() = Letters.scale.headlineMedium
    val head get() = Letters.scale.titleLarge
    val strong get() = Letters.scale.titleMedium
    val body get() = Letters.scale.bodyLarge
    val small get() = Letters.scale.bodyMedium
    val label get() = Letters.scale.labelLarge
}
