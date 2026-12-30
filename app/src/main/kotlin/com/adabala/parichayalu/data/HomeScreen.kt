package com.adabala.parichayalu.data

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.util.Base64
import com.adabala.parichayalu.MainActivity
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.full
import com.adabala.parichayalu.core.Telugu

/** One tap from the phone's home screen to a person. */
object HomeScreen {
    const val OPEN = "com.adabala.parichayalu.PERSON"
    private const val SIDE = 432

    /** False if this phone's home screen doesn't take shortcuts. */
    fun pin(context: Context, c: Contact, fill: Int, ink: Int, telugu: Boolean): Boolean {
        val shortcuts = context.getSystemService(ShortcutManager::class.java)
        if (!shortcuts.isRequestPinShortcutSupported) return false
        val intent = Intent(context, MainActivity::class.java).setAction(OPEN).putExtra("id", c.id)
        return shortcuts.requestPinShortcut(ShortcutInfo.Builder(context, "p-" + c.id).setShortLabel(c.name.given.ifEmpty { c.label }).setLongLabel(c.label)
            .setIcon(Icon.createWithAdaptiveBitmap(picture(c, fill, ink, telugu))).setIntent(intent).build(), null)
    }

    /** Someone who came back, by an undo for example, gets their shortcut back too. */
    fun remember(context: Context, here: (String) -> Boolean) { runCatching { val s = context.getSystemService(ShortcutManager::class.java); val back = s.pinnedShortcuts.filter { !it.isEnabled && here(it.id.removePrefix("p-")) }.map { it.id }; if (back.isNotEmpty()) s.enableShortcuts(back) } }

    fun forget(context: Context, ids: List<String>) { runCatching { context.getSystemService(ShortcutManager::class.java).disableShortcuts(ids.map { "p-$it" }, "This person is no longer in your book") } }

    private fun picture(c: Contact, fill: Int, ink: Int, telugu: Boolean): Bitmap {
        val out = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out).apply { drawColor(fill) }
        val photo = c.full().photo?.base64?.takeIf { it.isNotEmpty() }?.let { runCatching { Base64.decode(it, Base64.DEFAULT).let { b -> BitmapFactory.decodeByteArray(b, 0, b.size) } }.getOrNull() }
        if (photo != null) canvas.drawBitmap(photo, null, Rect(0, 0, SIDE, SIDE), Paint(Paint.FILTER_BITMAP_FLAG))
        else {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = SIDE * 0.3f; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
            canvas.drawText(Telugu.initial(c.label, telugu), SIDE / 2f, SIDE / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        }
        return out
    }
}
