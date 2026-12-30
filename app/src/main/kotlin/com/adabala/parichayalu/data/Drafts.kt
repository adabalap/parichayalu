package com.adabala.parichayalu.data

import android.content.Context
import android.util.AtomicFile
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.VCard
import java.io.File

/** An unfinished edit: how the person was, and how they are on the screen. */
data class Draft(val was: Contact, val now: Contact, val isNew: Boolean)

/** Keeps the last unfinished edit, sealed like the book, so a long one isn't lost if Android closes the app while the camera is open. */
class Drafts(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "draft"))

    fun write(d: Draft?) {
        if (d == null) { file.delete(); return }
        val text = (if (d.isNew) "new" else "old") + "\n" + VCard.write(listOf(d.now) + if (d.was.hasContent) listOf(d.was) else emptyList(), complete = true, marks = true)
        val out = file.startWrite(); try { out.write(Vault.seal(text.toByteArray())); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out); throw e }
    }

    fun read(): Draft? = runCatching {
        if (!file.baseFile.exists()) return null
        val text = String(Vault.unseal(file.readFully())); val l = VCard.read(text.substringAfter('\n')).contacts
        l.firstOrNull()?.let { Draft(l.getOrNull(1) ?: Contact(id = it.id), it, text.startsWith("new")) }
    }.getOrNull()
}
