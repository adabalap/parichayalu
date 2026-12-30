@file:Suppress("DEPRECATION") // the older sound and state calls work on every version this app supports

package com.adabala.parichayalu.calls

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.adabala.parichayalu.R
import com.adabala.parichayalu.core.Caller
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.Phones
import com.adabala.parichayalu.data.Trail
import com.adabala.parichayalu.data.Vault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One person in a group call. */
data class Member(val call: Call, val number: String, val name: String, val who: Contact?) {
    private fun can(what: Int) = call.details.can(what)
    val canPart get() = can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)
    val canDrop get() = can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE)
}

/** One call as the screen needs it. Replaced, never changed. */
data class Talk(val call: Call, val state: Int, val number: String, val name: String, val who: Contact?, val since: Long, val can: Int, val group: Boolean, val canJoin: Boolean, val sim: String?, val why: String?, val caller: Caller = Caller("", false), val members: List<Member> = emptyList(), val shared: Boolean = false) {
    val ringing get() = state == Call.STATE_RINGING
    val live get() = state == Call.STATE_ACTIVE
    val held get() = state == Call.STATE_HOLDING
    val over get() = state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING
    fun can(what: Int) = can and what != 0
}

/** What is happening on the line right now. The service writes it and the call screen reads it, both on the main thread. */
object Hub {
    var talks by mutableStateOf<List<Talk>>(emptyList())
    var sound by mutableStateOf<CallAudioState?>(null)
    /** Digits the number still wants to send, waiting for a yes. */
    var waiting by mutableStateOf<Pair<Call, String>?>(null)
    internal var service: CallService? = null
    /** Whether the call screen is showing. While it is, a banner over it would say the same thing twice. */
    internal var seen = false
        set(on) { if (field != on) { field = on; service?.let { Bell.update(it, talks) } } }

    /** The one that matters most: ringing, then being placed, then talking, then on hold. */
    val front: Talk? get() = talks.minByOrNull { when { it.ringing -> 0; it.over -> 5; it.live -> 2; it.held -> 3; else -> 1 } }

    fun answer(t: Talk) = t.call.answer(VideoProfile.STATE_AUDIO_ONLY)
    fun decline(t: Talk, message: String? = null) = t.call.reject(message != null, message)
    fun end(t: Talk) = t.call.disconnect()
    fun mute(on: Boolean) { service?.setMuted(on) }
    fun route(to: Int) { service?.setAudioRoute(to) }
    fun silence(context: Context) { runCatching { context.getSystemService(TelecomManager::class.java).silenceRinger() } }
    fun choose(t: Talk, sim: PhoneAccountHandle) = t.call.phoneAccountSelected(sim, false)
    fun join(t: Talk) {
        val other = t.call.conferenceableCalls.firstOrNull()
        if (other != null) t.call.conference(other) else if (t.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) t.call.mergeConference()
    }

    /** A SIM in its slot, 1 or 2. */
    class Card(val slot: Int, val name: String, val handle: PhoneAccountHandle?)
    /** Tests on a phone with one SIM put two here. */
    internal var pretend: List<Card>? = null
    fun cards(context: Context): List<Card> = pretend ?: runCatching {
        val t = context.getSystemService(TelecomManager::class.java); val radio = context.getSystemService(android.telephony.TelephonyManager::class.java)
        t.callCapablePhoneAccounts.mapNotNull { h -> t.getPhoneAccount(h)?.takeIf { it.hasCapabilities(android.telecom.PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) }?.let { a ->
            val slot = if (android.os.Build.VERSION.SDK_INT >= 30) runCatching { android.telephony.SubscriptionManager.getSlotIndex(radio.getSubscriptionId(h)) }.getOrDefault(-1) else -1
            Triple(slot, a.label?.toString().orEmpty(), h) } }.sortedBy { it.first }.mapIndexed { i, (slot, name, h) -> Card(if (slot >= 0) slot + 1 else i + 1, name, h) }
    }.getOrDefault(emptyList())

    fun sims(context: Context): List<Pair<PhoneAccountHandle, String>> = runCatching {
        val t = context.getSystemService(TelecomManager::class.java)
        t.callCapablePhoneAccounts.map { h -> h to (t.getPhoneAccount(h)?.label?.toString()?.ifBlank { null } ?: "SIM") }
    }.getOrDefault(emptyList())
}

/**
 * Android binds this while there are calls and this is the phone app. If it fails to start, Android uses the dialer that came
 * with the phone, so nothing here may assume the book can be opened: a call without a name is fine, a missed one is not.
 */
class CallService : InCallService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val phones get() = Phones()
    private val known = HashMap<String, Contact?>()
    /** For a number that several people have: what to call it. */
    private val crowd = HashMap<String, String>()
    private val heard = HashMap<String, String>()
    private var ear: PowerManager.WakeLock? = null

    private val watch = object : Call.Callback() {
        override fun onStateChanged(c: Call, state: Int) = refresh()
        override fun onDetailsChanged(c: Call, d: Call.Details) = refresh()
        override fun onParentChanged(c: Call, parent: Call?) = refresh()
        override fun onChildrenChanged(c: Call, children: MutableList<Call>) = refresh()
        override fun onConferenceableCallsChanged(c: Call, others: MutableList<Call>) = refresh()
        override fun onPostDialWait(c: Call, rest: String) { Hub.waiting = c to rest }
    }

    override fun onCreate() { super.onCreate(); Hub.service = this; Bell.prepare(this) }

    override fun onCallAdded(call: Call) {
        call.registerCallback(watch)
        refresh()
        // A ringing call shows itself through its notification: full screen on a locked phone, a banner on one in use.
        if (call.state != Call.STATE_RINGING || !Bell.canRing(this)) show()
    }

    override fun onCallRemoved(call: Call) { call.unregisterCallback(watch); if (Hub.waiting?.first == call) Hub.waiting = null; refresh() }
    override fun onCallAudioStateChanged(state: CallAudioState) { Hub.sound = state; holdToEar() }
    override fun onBringToForeground(showDialpad: Boolean) = show()

    override fun onDestroy() {
        super.onDestroy()
        Hub.talks = emptyList(); Hub.waiting = null; Hub.service = null; Hub.seen = false
        Bell.clear(this); holdToEar(); scope.cancel()
    }

    private fun show() { runCatching { startActivity(CallActivity.open(this)) }.onFailure { Trail.fault("showing a call", it) } }

    private fun refresh() {
        val sims = Hub.sims(this)
        Hub.talks = calls.filter { it.parent == null }.map { c -> // people inside a conference are shown as one call
            val d = c.details
            val hidden = d.handlePresentation != TelecomManager.PRESENTATION_ALLOWED && d.handlePresentation != 0
            val number = if (hidden) "" else d.handle?.schemeSpecificPart.orEmpty()
            if (number.isNotEmpty() && number !in known) find(number)
            val who = known[number]
            val caller = Caller.read(if (who == null) d.callerDisplayName else null)
            if (who == null && !d.callerDisplayName.isNullOrBlank() && number.isNotEmpty()) remember(number, d.callerDisplayName)
            val group = d.hasProperty(Call.Details.PROPERTY_CONFERENCE)
            val members = if (!group) emptyList() else c.children.map { k ->
                val n = k.details?.handle?.schemeSpecificPart.orEmpty(); if (n.isNotEmpty() && n !in known) find(n)
                val w = known[n]; Member(k, n, crowd[n] ?: w?.label ?: Caller.read(k.details?.callerDisplayName).title(n).ifEmpty { "Hidden number" }, w)
            }
            val name = when { group -> firstNames(members); number in crowd -> crowd.getValue(number); who != null -> who.label; number.isEmpty() && !caller.spam && caller.name.isEmpty() -> "Hidden number"; else -> caller.title(number) }
            Talk(c, c.state, number, name, who, d.connectTimeMillis, d.callCapabilities, group, c.conferenceableCalls.isNotEmpty() || d.can(Call.Details.CAPABILITY_MERGE_CONFERENCE),
                if (sims.size > 1) sims.firstOrNull { it.first == d.accountHandle }?.second else null, d.disconnectCause?.let(::reason), caller, members, number in crowd)
        }
        Bell.update(this, Hub.talks); holdToEar()
    }

    private fun firstNames(l: List<Member>): String { val n = l.map { it.who?.takeIf { _ -> it.number !in crowd }?.name?.given?.ifEmpty { null } ?: it.name }; return when (n.size) { 0 -> "Group call"; 1 -> n[0]; 2 -> "${n[0]} and ${n[1]}"; 3 -> "${n[0]}, ${n[1]} and ${n[2]}"; else -> "${n[0]}, ${n[1]} and ${n.size - 2} others" } }

    private fun reason(c: DisconnectCause): String? = when (c.code) {
        DisconnectCause.BUSY -> "Busy"; DisconnectCause.REJECTED -> "Declined"; DisconnectCause.ERROR, DisconnectCause.RESTRICTED -> c.label?.toString()?.ifBlank { null } ?: "The call couldn't be placed"; else -> null
    }

    /** The name the network gave is kept, so the call list can show it and the number can be saved with it. */
    private fun remember(number: String, said: String) {
        if (heard.put(number, said) == said) return
        scope.launch(Dispatchers.IO) { runCatching { com.adabala.parichayalu.data.Callers.keep(this@CallService, phones.normalize(number), said) }.onFailure { Trail.fault("keeping a caller's name", it) } }
    }

    private fun find(number: String) {
        known[number] = null
        scope.launch {
            val all = withContext(Dispatchers.IO) { runCatching { com.adabala.parichayalu.core.Shared.callers(Vault.shared(this@CallService).all(), number, phones) to com.adabala.parichayalu.data.SharedNames.all(this@CallService)[phones.normalize(number)] }.onFailure { Trail.fault("naming a caller", it) }.getOrNull() }
            // several people with this number: the name chosen for it, or everyone it could be, rather than a guess
            all?.let { (apart, title) -> if (apart.size > 1) crowd[number] = title ?: com.adabala.parichayalu.core.Shared.names(apart, "or"); known[number] = apart.firstOrNull() }
            if (known[number] != null) refresh()
        }
    }

    /** Turns the screen off against the ear, but only while the sound is there. */
    private fun holdToEar() {
        val near = Hub.sound?.route == CallAudioState.ROUTE_EARPIECE && Hub.talks.any { !it.ringing && !it.over && it.state != Call.STATE_SELECT_PHONE_ACCOUNT }
        val power = getSystemService(PowerManager::class.java)
        if (ear == null && power.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) ear = power.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "parichayalu:ear")
        ear?.run { if (near && !isHeld) acquire(4 * 3_600_000L) else if (!near && isHeld) release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY) }
    }
}

/** The notifications: one that rings, one while talking. Android itself plays the ringtone. */
object Bell {
    private const val RING = "ring"
    private const val TALK = "talk"
    const val DECLINE = "com.adabala.parichayalu.DECLINE"
    const val END = "com.adabala.parichayalu.END"

    fun prepare(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel(RING, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false); lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC },
        NotificationChannel(TALK, "Calls in progress", NotificationManager.IMPORTANCE_LOW)))

    /** False if a ringing notification would not be seen, so the call screen must be opened directly. */
    fun canRing(c: Context): Boolean = c.getSystemService(NotificationManager::class.java).run { areNotificationsEnabled() && getNotificationChannel(RING)?.importance != NotificationManager.IMPORTANCE_NONE && (Build.VERSION.SDK_INT < 34 || canUseFullScreenIntent()) }

    private fun press(c: Context, action: String) = PendingIntent.getBroadcast(c, 0, Intent(c, CallButtons::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    fun update(c: Context, talks: List<Talk>) {
        val n = c.getSystemService(NotificationManager::class.java)
        val open = PendingIntent.getActivity(c, 0, CallActivity.open(c), PendingIntent.FLAG_IMMUTABLE)
        fun base(channel: String, t: Talk) = NotificationCompat.Builder(c, channel).setSmallIcon(R.drawable.ic_call).setContentTitle(t.name).setCategory(NotificationCompat.CATEGORY_CALL).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
        try {
            val ring = talks.firstOrNull { it.ringing }
            if (ring == null || Hub.seen) n.cancel(1)
            if (ring == null || !Hub.seen) n.cancel(3)
            if (ring != null && Hub.seen) n.notify(3, base(TALK, ring).setContentText("Incoming call").setShowWhen(false).build())
            else if (ring != null) {
                val answer = PendingIntent.getActivity(c, 1, CallActivity.open(c).setAction(CallActivity.ANSWER), PendingIntent.FLAG_IMMUTABLE)
                n.notify(1, base(RING, ring).setContentText("Incoming call" + (ring.sim?.let { ", $it" } ?: "")).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setFullScreenIntent(open, true)
                    .setStyle(NotificationCompat.CallStyle.forIncomingCall(Person.Builder().setName(ring.name).setImportant(true).build(), press(c, DECLINE), answer)).build())
            }
            val talk = talks.firstOrNull { !it.ringing && !it.over }
            if (talk == null) n.cancel(2) else n.notify(2, base(TALK, talk).setContentText(if (talk.held) "On hold" else if (talk.live) "In a call" else "Calling").addAction(0, "End call", press(c, END))
                .apply { if (talk.live && talk.since > 0) setUsesChronometer(true).setWhen(talk.since) else setShowWhen(false) }.build())
        } catch (e: Exception) { Trail.fault("showing a call notification", e); runCatching { c.startActivity(CallActivity.open(c)) } }
    }

    fun clear(c: Context) = c.getSystemService(NotificationManager::class.java).run { cancel(1); cancel(2); cancel(3) }
}

/** Decline and End, pressed on a notification. */
class CallButtons : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Bell.DECLINE -> Hub.talks.firstOrNull { it.ringing }?.let { Hub.decline(it) }
            Bell.END -> Hub.talks.filter { !it.ringing && !it.over }.minByOrNull { if (it.held) 1 else 0 }?.let(Hub::end)
        }
    }
}
