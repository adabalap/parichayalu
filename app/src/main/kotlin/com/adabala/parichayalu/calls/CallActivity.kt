package com.adabala.parichayalu.calls

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.adabala.parichayalu.ui.CallScreen
import com.adabala.parichayalu.ui.Look
import com.adabala.parichayalu.ui.Mode
import com.adabala.parichayalu.ui.ParichayaluTheme
import kotlinx.coroutines.delay

/** The call screen. It can appear over the lock screen, so it shows a name and nothing more until the phone is unlocked. */
class CallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        enableEdgeToEdge()
        if (savedInstanceState == null) act(intent)
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val look = Look.entries.firstOrNull { it.name == prefs.getString("look", null) } ?: Look.MEDHA
        val mode = Mode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: Mode.PHONE
        setContent {
            ParichayaluTheme(look, prefs.getFloat("hue", 200f), mode, emptyList()) {
                val none = Hub.talks.isEmpty()
                var spoke by remember { mutableStateOf(false) }; val live = Hub.talks.any { it.live && it.since > 0 }
                LaunchedEffect(live) { if (live) spoke = true }
                // after a real call there is time to save the number or note something down
                LaunchedEffect(none) { if (none) { delay(if (spoke && !getSystemService(KeyguardManager::class.java).isDeviceLocked && !prefs.getBoolean("lock", false)) 8000 else 1400); finish() } }
                CallScreen(prefs.getBoolean("telugu", true), look, prefs.getFloat("hue", 200f), private = { getSystemService(KeyguardManager::class.java).isDeviceLocked || prefs.getBoolean("lock", false) })
            }
        }
    }

    override fun onStart() { super.onStart(); Hub.seen = true }
    /** Gone to another app: the banner comes back. If the screen was only turned off, it stays quiet, or it would light up again. */
    override fun onStop() {
        super.onStop()
        val away = getSystemService(android.os.PowerManager::class.java).isInteractive && !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (away || isFinishing || Hub.talks.none { it.ringing }) Hub.seen = false
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); act(intent) }
    private fun act(i: Intent) { if (i.action == ANSWER) { Hub.talks.firstOrNull { it.ringing }?.let(Hub::answer); i.action = null } }

    /** A volume key quietens the ringing without declining. */
    override fun onKeyDown(code: Int, event: KeyEvent): Boolean {
        if ((code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP) && Hub.talks.any { it.ringing }) { Hub.silence(this); return true }
        return super.onKeyDown(code, event)
    }

    companion object {
        const val ANSWER = "com.adabala.parichayalu.ANSWER"
        fun open(c: Context): Intent = Intent(c, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
