package com.adabala.parichayalu.calls

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import com.adabala.parichayalu.data.Trail

/** Whether this is the phone app, and placing calls. */
object Line {
    private fun telecom(c: Context) = c.getSystemService(TelecomManager::class.java)
    private fun roles(c: Context) = if (Build.VERSION.SDK_INT >= 29) c.getSystemService(RoleManager::class.java) else null

    fun possible(c: Context) = c.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) && (Build.VERSION.SDK_INT < 29 || roles(c)!!.isRoleAvailable(RoleManager.ROLE_DIALER))

    fun holds(c: Context): Boolean = runCatching { if (Build.VERSION.SDK_INT >= 29) roles(c)!!.isRoleHeld(RoleManager.ROLE_DIALER) else telecom(c).defaultDialerPackage == c.packageName }.getOrDefault(false)

    @Suppress("DEPRECATION")
    fun request(c: Context): Intent = if (Build.VERSION.SDK_INT >= 29) roles(c)!!.createRequestRoleIntent(RoleManager.ROLE_DIALER)
        else Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, c.packageName)

    /**
     * Calls at once when this is the phone app. Otherwise opens the phone's own dialer with the number filled in.
     * [sim] is a slot, 1 or 2; without it Android uses its own setting, or asks.
     * Emergency numbers go through placeCall like any other: Android always hands those to the dialer that came with the phone.
     */
    fun call(c: Context, number: String, sim: Int? = null): Boolean {
        val card = sim?.let { n -> Hub.cards(c).takeIf { it.size > 1 }?.firstOrNull { it.slot == n }?.handle } // a SIM that has been taken out can't be used
        val to = Uri.fromParts("tel", number, null)
        if (holds(c) && c.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED && number != "*#06#") {
            // short codes that never become a call, such as *123# on some networks
            if (number.endsWith("#") && runCatching { if (card != null) telecom(c).handleMmi(number, card) else telecom(c).handleMmi(number) }.getOrDefault(false)) return true
            try { telecom(c).placeCall(to, Bundle().apply { if (card != null) putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, card) }); return true } catch (e: Exception) { Trail.fault("placing a call", e) }
        }
        val dial = Intent(Intent.ACTION_DIAL, to).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val other = runCatching { if (!holds(c)) telecom(c).defaultDialerPackage else if (Build.VERSION.SDK_INT >= 29) telecom(c).systemDialerPackage else null }.getOrNull()
        return runCatching { c.startActivity(Intent(dial).setPackage(other)) }.isSuccess || runCatching { c.startActivity(dial) }.isSuccess
    }

    /** Null when incoming calls can fill the screen, otherwise where to allow it. */
    fun fullScreenFix(c: Context): Intent? = if (Build.VERSION.SDK_INT >= 34 && !c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent())
        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.fromParts("package", c.packageName, null)) else null
}
