package com.adabala.parichayalu.calls

import android.content.SharedPreferences

/** How notes show during a call. Closed is the default, because whoever is beside you can see the screen too. */
enum class CallNotes(val title: String) {
    TAP("Tap to see"), ALWAYS("Always show"), NEVER("Never");

    companion object { fun of(p: SharedPreferences) = entries.firstOrNull { it.name == p.getString("callNotes", null) } ?: TAP }
}
