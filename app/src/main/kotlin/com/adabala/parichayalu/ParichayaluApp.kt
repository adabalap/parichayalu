package com.adabala.parichayalu

import android.app.Application

/** Where numbers without a country code belong: what the person chose, or the country of their SIM. */
fun home(c: android.content.Context): com.adabala.parichayalu.core.Country {
    val all = com.adabala.parichayalu.core.Countries
    val phone = c.getSystemService(android.telephony.TelephonyManager::class.java)
    return all.byIso(c.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE).getString("country", null)) ?: all.byIso(phone?.simCountryIso?.ifEmpty { null }) ?: all.byIso(java.util.Locale.getDefault().country.ifEmpty { null }) ?: all.all[0]
}

class ParichayaluApp : Application() {
    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("sqlcipher")
        com.adabala.parichayalu.data.Trail.start(this); com.adabala.parichayalu.data.Trail.catchCrashes()
        com.adabala.parichayalu.ui.Letters.start(this)
        com.adabala.parichayalu.core.Countries.home = home(this)
    }
}
