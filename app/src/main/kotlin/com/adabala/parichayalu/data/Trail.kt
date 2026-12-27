package com.adabala.parichayalu.data

import android.content.Context
import android.os.Build
import java.io.File
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * A short log for finding faults. It stays on the phone until the person shares it.
 * It holds counts, types and code locations. Never names, numbers, notes or file names, and never an error's own message,
 * because Android sometimes puts personal details in those.
 */
object Trail {
    private const val LIMIT = 120_000L
    private var file: File? = null

    fun start(context: Context) {
        file = File(context.filesDir, "trail.txt")
        val v = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        note("Started $v on ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT})")
    }

    /** The last thing a crash does is leave a line here, so it can be found later. Android still closes the app as usual. */
    fun catchCrashes() {
        val usual = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> runCatching { note("CRASH: " + fault(e) + (generateSequence(e.cause) { it.cause }.take(5).lastOrNull()?.let { "; at the root, " + fault(it) } ?: "")) }; usual?.uncaughtException(t, e) }
    }

    @Synchronized fun note(what: String) {
        android.util.Log.i("Parichayalu", what)
        val f = file ?: return
        runCatching {
            if (f.length() > LIMIT) f.writeText(f.readText().takeLast((LIMIT / 2).toInt()).substringAfter('\n'))
            f.appendText("${LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)}  $what\n")
        }
    }

    /** What went wrong and where in the code, without the message. */
    fun fault(e: Throwable): String {
        val here = e.stackTrace.filter { "parichayalu" in it.className }.ifEmpty { e.stackTrace.toList() }.take(4).joinToString(" < ") { "${it.fileName}:${it.lineNumber}" }
        return e.javaClass.simpleName + (e.cause?.let { " from ${it.javaClass.simpleName}" } ?: "") + " at " + here
    }

    fun fault(doing: String, e: Throwable) = note("FAULT while $doing: ${fault(e)}")

    @Synchronized fun read(): String = runCatching { file!!.readText() }.getOrDefault("")
    @Synchronized fun clear() { file?.delete() }
}
