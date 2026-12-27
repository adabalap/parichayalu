package com.adabala.parichayalu.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Base64
import com.adabala.parichayalu.core.Backup
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** A folder the person chose. Any app that offers folders works: phone storage, Nextcloud, Syncthing. */
private interface Shelf {
    fun put(name: String, bytes: ByteArray)
    fun names(): List<String>
    fun remove(name: String)
}

private class PlainShelf(private val dir: File) : Shelf {
    override fun put(name: String, bytes: ByteArray) { val f = File(dir, name)
        try { f.writeBytes(bytes); check(f.readBytes().contentEquals(bytes)) { "changed" } } catch (e: Exception) { f.delete(); throw e } // half a backup must never pass for one
    }
    override fun names() = dir.list().orEmpty().toList()
    override fun remove(name: String) { File(dir, name).delete() }
}

private class ChosenShelf(context: Context, private val tree: Uri) : Shelf {
    private val r = context.contentResolver
    private val top = DocumentsContract.getTreeDocumentId(tree)
    private fun all(): Map<String, Uri> {
        val out = HashMap<String, Uri>()
        r.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, top), arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null)!!.use {
            while (it.moveToNext()) out[it.getString(1) ?: continue] = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
        }
        return out
    }
    override fun put(name: String, bytes: ByteArray) {
        val doc = DocumentsContract.createDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, top), "application/octet-stream", name)!!
        try {
            r.openOutputStream(doc, "wt")!!.use { it.write(bytes) }
            check(r.openInputStream(doc)!!.use { it.readBytes() }.contentEquals(bytes)) { "changed" }
        } catch (e: Exception) { runCatching { DocumentsContract.deleteDocument(r, doc) }; throw e } // half a backup must never pass for one
    }
    override fun names() = all().keys.toList()
    override fun remove(name: String) { all()[name]?.let { DocumentsContract.deleteDocument(r, it) } }
}

/** Saves an encrypted copy a while after each round of changes. The passphrase itself is never stored. */
class AutoBackup(private val context: Context) {
    private val prefs = context.getSharedPreferences("auto-backup", Context.MODE_PRIVATE)
    val on: Boolean get() = prefs.contains("folder")
    val last: LocalDate? get() = prefs.getString("last", null)?.let(LocalDate::parse)
    val failing: Boolean get() = on && prefs.getBoolean("failing", false)

    fun turnOn(folder: Uri, key: Backup.Key) {
        if (folder.scheme == "content") context.contentResolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        prefs.edit().clear().putString("folder", folder.toString()).putString("key", Base64.encodeToString(Vault.seal(key.toBytes()), Base64.NO_WRAP)).apply()
    }

    fun turnOff() {
        prefs.getString("folder", null)?.let { f -> runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(f), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
        prefs.edit().clear().apply()
        context.getSystemService(JobScheduler::class.java).cancel(JOB)
    }

    /** Called after changes. Waits a little, so a burst of edits makes one backup. */
    fun changed(changeId: Long) {
        if (!on || changeId == prefs.getLong("change", -1)) return
        val jobs = context.getSystemService(JobScheduler::class.java)
        if (jobs.getPendingJob(JOB) == null) jobs.schedule(JobInfo.Builder(JOB, ComponentName(context, BackupJob::class.java)).setMinimumLatency(WAIT).setOverrideDeadline(DEADLINE).setBackoffCriteria(AGAIN, JobInfo.BACKOFF_POLICY_EXPONENTIAL).setPersisted(true).build())
    }

    /** True if a backup was made and read back. Slow; never call it on the main thread. */
    @Synchronized fun run(): Boolean {
        val folder = Uri.parse(prefs.getString("folder", null) ?: return false)
        return try {
            val vault = Vault.shared(context)
            val change = vault.lastChangeId()
            val people = vault.all()
            if (people.isEmpty()) return false // an empty book must never push out good backups
            val shelf = if (folder.scheme == "file") PlainShelf(File(folder.path!!)) else ChosenShelf(context, folder)
            shelf.put(PREFIX + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) + ".prchbk",
                Backup.create(people, Backup.Key(Vault.unseal(Base64.decode(prefs.getString("key", null), Base64.DEFAULT))), Setup.write(context)))
            // if the book has suddenly shrunk, keep every older copy until the person has noticed
            val most = prefs.getInt("most", 0)
            val shrunk = people.size * 2 < most
            if (!shrunk) runCatching { shelf.names().filter { it.startsWith(PREFIX) && it.endsWith(".prchbk") }.sortedDescending().drop(KEEP).forEach(shelf::remove) }
            prefs.edit().putString("last", LocalDate.now().toString()).putLong("change", change).putInt("most", if (shrunk) most else people.size).putBoolean("failing", false).apply()
            Trail.note("Automatic backup: ${people.size} people" + if (shrunk) ", older copies kept because the book shrank" else "")
            true
        } catch (e: Exception) {
            Trail.fault("backing up by itself", e)
            prefs.edit().putBoolean("failing", true).apply()
            false
        }
    }

    companion object {
        const val KEEP = 7
        const val PREFIX = "Parichayalu-auto-"
        private const val JOB = 1
        private const val WAIT = 15 * 60_000L
        /** After a failure: half an hour, then an hour, two, four, and every five from then on. */
        private const val AGAIN = 30 * 60_000L
        private const val DEADLINE = 6 * 3_600_000L
    }
}

class BackupJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        Thread { val b = AutoBackup(applicationContext); jobFinished(p, !b.run() && b.failing) }.start() // a folder that was away for a while is tried again
        return true
    }
    override fun onStopJob(p: JobParameters) = true
}
