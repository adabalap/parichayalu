package com.adabala.parichayalu.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.Audio.Media
import android.provider.OpenableColumns
import com.adabala.parichayalu.core.Tone
import java.io.File
import java.nio.ByteBuffer

/**
 * Turns an audio file into a ringtone. Android's own ringer plays it, so silent mode, vibration and Do Not Disturb keep working.
 * The clip is saved in the phone's Ringtones folder because Android can't read files kept inside this app.
 */
class Ringer(private val context: Context) {
    private val resolver = context.contentResolver

    /** What a chosen file is. Zero length if it can't be played. */
    data class Song(val title: String, val millis: Long, val canCut: Boolean)

    fun look(uri: Uri): Song {
        val name = runCatching { resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.ifBlank { null } ?: name.substringAfterLast('/').substringBeforeLast('.').ifBlank { "My sound" }
            Song(title.take(60), r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0, sound(uri)?.let { it == MP3 || it == AAC } == true)
        } catch (e: Exception) { Trail.fault("reading a sound", e); Song(name, 0, false) } finally { r.release() }
    }

    private fun MediaExtractor.pick(): MediaFormat? = (0 until trackCount).firstOrNull { getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/") }?.let { selectTrack(it); getTrackFormat(it) }
    private fun sound(uri: Uri): String? = MediaExtractor().run { try { setDataSource(context, uri, null); pick()?.getString(MediaFormat.KEY_MIME) } finally { release() } }

    /** Saves [uri] as a ringtone that begins at [from] milliseconds. Needs Android 10 or later. */
    fun keep(uri: Uri, song: Song, from: Long): Tone {
        check(Build.VERSION.SDK_INT >= 29)
        val work = File(context.cacheDir, "clip")
        val kind = if (song.canCut && (from > 0 || song.millis > LENGTH + 5000)) cut(uri, from, work) else { resolver.openInputStream(uri)!!.use { i -> work.outputStream().use { i.copyTo(it) } }; null }
        val mime = when (kind) { MP3 -> "audio/mpeg"; AAC -> "audio/mp4"; else -> resolver.getType(uri) ?: "audio/mpeg" }
        val saved = resolver.insert(Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
            put(Media.DISPLAY_NAME, song.title.replace(Regex("[^\\p{L}\\p{M}\\p{N} ._-]"), "").trim().ifEmpty { "Ringtone" } + when (mime) { "audio/mpeg" -> ".mp3"; "audio/mp4" -> ".m4a"; else -> "" })
            put(Media.MIME_TYPE, mime); put(Media.TITLE, song.title); put(Media.RELATIVE_PATH, "Ringtones/Parichayalu"); put(Media.IS_RINGTONE, 1); put(Media.IS_MUSIC, 0); put(Media.IS_PENDING, 1)
        })!!
        try {
            resolver.openOutputStream(saved, "w")!!.use { o -> work.inputStream().use { it.copyTo(o) } }
            resolver.update(saved, ContentValues().apply { put(Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { resolver.delete(saved, null, null); throw e } finally { work.delete() }
        return Tone(saved.toString(), song.title)
    }

    /** Copies the compressed sound as it is, without re-encoding, so nothing is lost. Returns the kind of sound. */
    private fun cut(uri: Uri, from: Long, to: File): String {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, uri, null)
            val format = ex.pick()!!; val kind = format.getString(MediaFormat.KEY_MIME)!!
            ex.seekTo(from * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val first = ex.sampleTime; val buffer = ByteBuffer.allocate(256 * 1024)
            fun each(use: (Int, Long) -> Unit) { while (true) { buffer.clear(); val n = ex.readSampleData(buffer, 0); if (n < 0 || ex.sampleTime - first > LENGTH * 1000) break; use(n, ex.sampleTime - first); if (!ex.advance()) break } }
            if (kind == MP3) to.outputStream().use { out -> each { n, _ -> out.write(buffer.array(), 0, n) } }
            else {
                val mux = MediaMuxer(to.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                try {
                    val track = mux.addTrack(format); mux.start(); val info = android.media.MediaCodec.BufferInfo()
                    each { n, at -> info.set(0, n, at, android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME); mux.writeSampleData(track, buffer, info) }
                    mux.stop()
                } finally { mux.release() }
            }
            return kind
        } finally { ex.release() }
    }

    /** Removes a clip this app made. Any other sound is left alone. */
    fun forget(t: Tone) {
        if (Build.VERSION.SDK_INT < 29) return
        runCatching {
            val uri = Uri.parse(t.uri)
            val ours = resolver.query(uri, arrayOf(Media.OWNER_PACKAGE_NAME, Media.RELATIVE_PATH), null, null, null)?.use { it.moveToFirst() && it.getString(0) == context.packageName && it.getString(1).startsWith("Ringtones/Parichayalu") } == true
            if (ours) resolver.delete(uri, null, null)
        }
    }

    companion object {
        const val LENGTH = 40_000L
        private const val MP3 = "audio/mpeg"
        private const val AAC = "audio/mp4a-latm"
    }
}
