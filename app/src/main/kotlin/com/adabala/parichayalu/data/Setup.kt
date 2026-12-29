package com.adabala.parichayalu.data

import android.content.Context
import android.content.SharedPreferences
import android.media.RingtoneManager
import android.net.Uri
import com.adabala.parichayalu.core.Stamp
import com.adabala.parichayalu.core.Tone
import com.adabala.parichayalu.core.Tones
import org.json.JSONArray
import org.json.JSONObject

/**
 * How the app is arranged, for a backup: who is on Home, rules, ringtones, speed dial, replies, groups, looks.
 * Only what is named here goes in. What belongs to one phone stays out: the lock, sharing, accounts, Medha's key and the backup's own key.
 */
object Setup {
    private val KEYS = setOf("seats", "rules", "tones", "speed", "replies", "splits", "groups", "me", "look", "hue", "mode", "across", "telugu", "font", "abroad", "country",
        "callNotes", "mornings", "brief", "bringIn", "fine", "notSame", "sharedFine", "refused", "joined")
    private const val NAMES = "shared-names"
    private const val DATES = "dates"
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun write(c: Context): String {
        fun JSONObject.fill(p: SharedPreferences, keys: (String) -> Boolean) = apply { p.all.filterKeys(keys).toSortedMap().forEach { (k, v) -> when (v) {
            is Set<*> -> put(k, JSONArray(v.map { it.toString() }.sorted())); is Float -> put(k, JSONObject().put("f", v.toString())); is String, is Boolean, is Int -> put(k, v) } } }
        return JSONObject().put("version", 1).put("settings", JSONObject().fill(prefs(c)) { it in KEYS }).put(NAMES, JSONObject().fill(c.getSharedPreferences(NAMES, Context.MODE_PRIVATE)) { true })
            .put(DATES, JSONObject().apply { Vault.shared(c).stamps().toSortedMap().forEach { (id, s) -> put(id, JSONArray(listOf(s.added, s.edited))) } }).toString()
    }

    /** When each person was added and last changed, as a backup remembers it. */
    fun dates(text: String): Map<String, Stamp> = if (text.isEmpty()) emptyMap() else runCatching {
        val o = JSONObject(text).getJSONObject(DATES); val out = HashMap<String, Stamp>(); for (k in o.keys()) { val a = o.getJSONArray(k); out[k] = Stamp(a.getLong(0), a.getLong(1)) }; out
    }.getOrDefault(HashMap())

    /** Whether two hold the same settings. The dates are about people, so they don't count. */
    fun same(a: String, b: String): Boolean = runCatching { listOf(a, b).map { JSONObject(it).apply { remove(DATES) }.toString() }.let { it[0] == it[1] } }.getOrDefault(false)

    /** Puts [text] in place. Lists of things already settled are added to, not replaced. Returns how many ringtones this phone doesn't have. */
    fun read(c: Context, text: String): Int {
        val o = JSONObject(text); val from = o.getJSONObject("settings"); val p = prefs(c); val e = p.edit(); var lost = 0
        for (k in from.keys()) {
            if (k !in KEYS) continue
            when (val v = from.get(k)) {
                is JSONArray -> e.putStringSet(k, p.getStringSet(k, null).orEmpty() + (0 until v.length()).map(v::getString))
                is JSONObject -> v.optString("f").toFloatOrNull()?.let { e.putFloat(k, it) }
                is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v)
                is String -> if (k == "tones") { val (t, n) = here(c, Tones.read(v)); lost = n; e.putString(k, t.write()) } else e.putString(k, v)
            }
        }
        e.apply()
        o.optJSONObject(NAMES)?.let { n -> n.keys().forEach { SharedNames.keep(c, it, n.getString(it)) } }
        return lost
    }

    /** A sound's address means nothing on another phone, so the sound with the same title is used there. */
    private fun here(c: Context, t: Tones): Pair<Tones, Int> {
        if (t.people.isEmpty() && t.groups.isEmpty()) return t to 0
        val titles = runCatching { RingtoneManager(c).run { setType(RingtoneManager.TYPE_ALL); cursor.let { r -> val m = HashMap<String, String>(); while (r.moveToNext()) m.putIfAbsent(r.getString(RingtoneManager.TITLE_COLUMN_INDEX).orEmpty(), getRingtoneUri(r.position).toString()); m } } }.getOrDefault(emptyMap())
        fun same(x: Tone) = runCatching { val u = Uri.parse(x.uri); c.contentResolver.openAssetFileDescriptor(u, "r")!!.close(); RingtoneManager.getRingtone(c, u).getTitle(c) == x.title }.getOrDefault(false)
        val found = (t.people.values + t.groups.values).distinct().associateWith { x -> if (same(x)) x else titles[x.title]?.let { Tone(it, x.title) } }
        fun Map<String, Tone>.move() = mapNotNull { (k, x) -> found[x]?.let { k to it } }.toMap()
        return Tones(t.people.move(), t.groups.move()) to found.values.count { it == null }
    }
}
