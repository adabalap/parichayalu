package com.adabala.parichayalu

import android.app.Application

class ParichayaluApp : Application() {
    override fun onCreate() {
        super.onCreate()
        System.loadLibrary("sqlcipher")
        com.adabala.parichayalu.data.Trail.start(this)
        com.adabala.parichayalu.ui.Letters.start(this)
    }
}
