package com.adabala.parichayalu

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.adabala.parichayalu.ui.AppUi
import com.adabala.parichayalu.ui.LockGate
import com.adabala.parichayalu.ui.ParichayaluTheme

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    // registered here and not on a screen, so an answer is still heard when Android closed the app while the person was choosing
    private val sound = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) model.soundChosen(r.data?.let { IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java) }?.takeUnless(RingtoneManager::isDefault)) else model.choosingFor = null
    }
    private val song = registerForActivityResult(ActivityResultContracts.OpenDocument()) { model.songChosen(it) }
    /** Opens the phone's list of sounds with [now] marked. False if it has none. */
    fun chooseSound(now: Uri?) = runCatching { sound.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, now)) }.isSuccess
    fun chooseSong() = runCatching { song.launch(arrayOf("audio/*")) }.isSuccess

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
