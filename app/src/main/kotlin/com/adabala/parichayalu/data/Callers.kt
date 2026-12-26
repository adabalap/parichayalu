package com.adabala.parichayalu.data

import android.content.Context
import android.util.Base64
import com.adabala.parichayalu.core.Caller

/** The names the network gave to numbers that aren't in the book, so the call list can show them later. Kept sealed, on this phone. */
object Callers {
    private const val MOST = 800
    private fun prefs(c: Context) = c.getSharedPreferences("callers", Context.MODE_PRIVATE)

    @Synchronized fun all(c: Context): Map<String, Caller> = read(c).mapValues { Caller.read(it.value) }
    private fun read(c: Context): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val text = prefs(c).getString("said", null)?.let { s -> runCatching { String(Vault.unseal(Base64.decode(s, Base64.NO_WRAP))) }.getOrNull() } ?: return out
        text.lines().forEach { l -> if ('\t' in l) out[l.substringBefore('\t')] = l.substringAfter('\t') }
        return out
    }
    /** [number] in its full form. */
    @Synchronized fun keep(c: Context, number: String, said: String) {
        val all = read(c); val line = said.replace(Regex("[\\t\\n\\r]"), " ").trim(); if (number.isEmpty() || line.isEmpty() || all[number] == line) return
        all.remove(number); all[number] = line
        val text = all.entries.toList().takeLast(MOST).joinToString("\n") { it.key + "\t" + it.value }
        prefs(c).edit().putString("said", Base64.encodeToString(Vault.seal(text.toByteArray()), Base64.NO_WRAP)).apply()
    }
}
