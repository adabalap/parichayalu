package com.adabala.parichayalu.data

import android.content.Context

/** What a number that several people share is called, such as "Reddy family". The call screen reads it too. */
object SharedNames {
    private fun prefs(c: Context) = c.getSharedPreferences("shared-names", Context.MODE_PRIVATE)
    /** By number, in full form. */
    fun all(c: Context): Map<String, String> = prefs(c).all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    fun keep(c: Context, number: String, name: String) = prefs(c).edit().putString(number, name).apply()
}
