package com.adabala.parichayalu.ui

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.adabala.parichayalu.AppModel
import com.adabala.parichayalu.Screen

/** Shows nothing of the book until the phone's own fingerprint, face or PIN check has passed. */
@Composable
fun LockGate(m: AppModel, content: @Composable () -> Unit) {
    val activity = LocalContext.current as Activity
    LaunchedEffect(m.lockOn) { activity.window.run { if (m.lockOn) addFlags(WindowManager.LayoutParams.FLAG_SECURE) else clearFlags(WindowManager.LayoutParams.FLAG_SECURE) } }
    // A half-written edit stays alive underneath, so locking never loses it. Everything else is taken down.
    if (!m.shut) content()
    else if (m.stack.last() is Screen.Edit) Box(Modifier.fillMaxSize().clearAndSetSemantics { }) { content() }
    if (!m.shut) return

    var bare by remember { mutableStateOf(false) }
    val asked = m.stack.last() as? Screen.Keypad // another app wants to dial a number
    if (m.phoneApp && (bare || asked != null)) { androidx.activity.compose.BackHandler { bare = false; if (asked != null) m.back() }; KeypadScreen(m, asked?.number.orEmpty(), asked?.asked ?: 0, names = false) { bare = false; if (asked != null) m.back() }; return }

    val pin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) m.unlocked() }
    fun ask() {
        val guard = activity.getSystemService(KeyguardManager::class.java)
        if (!guard.isDeviceSecure) { m.unlocked(); return } // the phone no longer has a lock to check against
        if (Build.VERSION.SDK_INT >= 30) BiometricPrompt.Builder(activity).setTitle("Open Parichayalu").setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL).build()
            .authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = m.unlocked() })
        else @Suppress("DEPRECATION") guard.createConfirmDeviceCredentialIntent("Open Parichayalu", null)?.let(pin::launch)
    }
    LaunchedEffect(Unit) { ask() }
    Surface(Modifier.fillMaxSize().pointerInput(Unit) { }, color = LocalPalette.current.ground) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(Glyph.LOCK.icon, null, Modifier.size(48.dp), tint = LocalPalette.current.primary)
            Text("Your book is locked", style = Type.title, color = LocalPalette.current.ink)
            Pill("Unlock", ::ask)
            if (m.phoneApp) Link("Keypad", { bare = true }, glyph = Glyph.KEYS)
        }
    }
}
