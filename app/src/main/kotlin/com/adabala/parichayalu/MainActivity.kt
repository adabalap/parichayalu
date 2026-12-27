package com.adabala.parichayalu

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.adabala.parichayalu.ui.AppUi
import com.adabala.parichayalu.ui.LockGate
import com.adabala.parichayalu.ui.ParichayaluTheme

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) model.handle(intent)
        setContent { ParichayaluTheme(model.look, model.hue, model.mode, model.close.map { it.id }) { LockGate(model) { AppUi(model) } } }
    }

    override fun onStart() { super.onStart(); com.adabala.parichayalu.ui.Letters.look(this); model.returned() }
    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); model.inFront = has; if (has) model.listenForBell() }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) model.left() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        model.handle(intent)
    }
}
