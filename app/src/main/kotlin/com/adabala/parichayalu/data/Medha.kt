package com.adabala.parichayalu.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Base64
import com.adabala.parichayalu.core.Mind
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL

/** [text] is what to tell the person. */
enum class MedhaState(val text: String) {
    OFF("Not connected"), CHECKING("Checking…"), READY("Connected"), NO_MODEL("Medha is running, but no model is loaded"), BAD_KEY("Medha didn't accept the key"), AWAY("Medha isn't running. Open it and start it")
}
class MedhaException(val state: MedhaState?, message: String) : IOException(message)

/**
 * Medha, on this phone, over 127.0.0.1. This is the only file in the app that opens a connection, and res/xml/network.xml
 * refuses every address but this one. The key is kept encrypted by the phone's Keystore, like the book's own.
 */
class Medha(private val context: Context) : Mind {
    private val prefs = context.getSharedPreferences("medha", Context.MODE_PRIVATE)
    val port: Int get() = prefs.getInt("port", PORT)
    /** Whether it may see numbers, emails, addresses and private people too. It runs on this phone, so it may, until told otherwise. */
    var full: Boolean
        get() = prefs.getBoolean("full", true)
        set(on) = prefs.edit().putBoolean("full", on).apply()
    val hasKey get() = prefs.contains("key")
    private fun key(): String? = prefs.getString("key", null)?.let { k -> runCatching { String(Vault.unseal(Base64.decode(k, Base64.NO_WRAP))) }.getOrNull() }

    fun keep(port: Int, key: String?) { prefs.edit().putInt("port", port).apply { if (!key.isNullOrBlank()) putString("key", Base64.encodeToString(Vault.seal(key.trim().removePrefix("Bearer ").trim().toByteArray()), Base64.NO_WRAP)) }.apply() }
    /** What it may see is remembered, so connecting again never lets it see more than the person allowed. */
    fun forget() = prefs.edit().remove("key").remove("port").apply()

    /** Medha's own permission screen, when it is installed. Android tells it which app is asking, so there is no key to copy. */
    fun invitation(): Intent? {
        val i = Intent("$APP.action.REQUEST_ACCESS")
        val a = context.packageManager.queryIntentActivities(i, 0).firstOrNull { it.activityInfo.packageName.startsWith(APP) }?.activityInfo ?: return null
        return i.setComponent(ComponentName(a.packageName, a.name)).putExtra("$APP.extra.CAPABILITIES", arrayOf("generate")).putExtra("$APP.extra.REASON", "To answer questions about your contacts, sort your notes and brief you each day")
    }
    /** What that screen answered. The address is only read for its port. */
    fun accept(data: Intent?): Boolean {
        val token = data?.getStringExtra("$APP.extra.TOKEN") ?: return false
        keep(data.getStringExtra("$APP.extra.BASE_URL")?.substringAfterLast(':')?.trimEnd('/')?.toIntOrNull() ?: PORT, token); return true
    }

    /** Slow, so not on the main thread. */
    fun state(): MedhaState {
        if (!hasKey) return MedhaState.OFF
        return try {
            val (code, body) = call("/health", null, 3000)
            if (code != 200) return MedhaState.AWAY
            val (known, _) = call("/v1/models", null, 5000)
            when { known == 401 || known == 403 -> MedhaState.BAD_KEY; !JSONObject(body).optBoolean("modelLoaded", true) -> MedhaState.NO_MODEL; else -> MedhaState.READY }
        } catch (e: Exception) { MedhaState.AWAY }
    }

    override fun say(system: String, user: String, tokens: Int): String {
        val ask = JSONObject().put("messages", JSONArray().put(JSONObject().put("role", "system").put("content", system)).put(JSONObject().put("role", "user").put("content", user))).put("max_tokens", tokens).put("temperature", 0).put("stream", false)
        val (code, body) = try { call("/v1/chat/completions", ask.toString(), 180_000) } catch (e: MedhaException) { throw e } catch (e: IOException) { throw MedhaException(MedhaState.AWAY, MedhaState.AWAY.text) }
        when (code) {
            200 -> { }
            401, 403 -> throw MedhaException(MedhaState.BAD_KEY, MedhaState.BAD_KEY.text)
            413 -> throw MedhaException(null, TOO_LONG)
            503 -> throw MedhaException(MedhaState.NO_MODEL, "Medha isn't ready. Load a model in it, or try again in a moment")
            else -> { Trail.note("Medha answered $code"); throw MedhaException(null, "Medha couldn't do that just now") }
        }
        val text = JSONObject(body).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        return text.replace(Regex("(?s)<think>.*?(</think>|$)"), "").trim()
    }

    private fun call(path: String, body: String?, wait: Int): Pair<Int, String> {
        val c = URL("http", HOST, port, path).openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {
            c.connectTimeout = 2500; c.readTimeout = wait; c.instanceFollowRedirects = false; c.useCaches = false
            // the health page is open to all, so the key stays home until something answers there
            if (path != "/health") key()?.let { c.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) { c.requestMethod = "POST"; c.doOutput = true; c.setRequestProperty("Content-Type", "application/json; charset=utf-8"); val b = body.toByteArray(); c.setFixedLengthStreamingMode(b.size); c.outputStream.use { it.write(b) } }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.use { s -> val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192); while (out.size() < LIMIT) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n) }; out.toString("UTF-8") }.orEmpty()
            return code to text
        } finally { c.disconnect() }
    }

    companion object {
        const val HOST = "127.0.0.1"
        const val PORT = 8001
        const val TOO_LONG = "That was too long for Medha"
        private const val APP = "com.adabala.medha"
        private const val LIMIT = 1 shl 20
    }
}
