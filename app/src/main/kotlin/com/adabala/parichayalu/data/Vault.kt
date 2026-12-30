package com.adabala.parichayalu.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.adabala.parichayalu.core.Change
import com.adabala.parichayalu.core.Album
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.ContactBook
import com.adabala.parichayalu.core.ContactStore
import com.adabala.parichayalu.core.Gone
import com.adabala.parichayalu.core.Past
import com.adabala.parichayalu.core.Photo
import com.adabala.parichayalu.core.Stamp
import com.adabala.parichayalu.core.VCard
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The book exists but this phone cannot unlock it. Nothing is deleted. */
class VaultLocked(cause: Throwable?) : Exception("The book could not be opened", cause)

/**
 * The encrypted book. The database is SQLCipher (AES-256) with a random key, and that key is itself
 * encrypted by a key held in Android's Keystore, which other apps and a copied file cannot use.
 */
class Vault private constructor(private val db: SQLiteDatabase) : ContactStore {
    private val contacts = LinkedHashMap<String, Contact>()
    private val stamps = HashMap<String, Stamp>()

    init {
        db.execSQL("CREATE TABLE IF NOT EXISTS contact (id TEXT PRIMARY KEY NOT NULL, card TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS change (id INTEGER PRIMARY KEY NOT NULL, at INTEGER NOT NULL, action TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS change_item (change_id INTEGER NOT NULL, contact_id TEXT NOT NULL, before TEXT, after TEXT, PRIMARY KEY (change_id, contact_id))")
        // A photo in the history is kept once, however many changes the person was part of. Without this, one change to everyone doubled the book
        db.execSQL("CREATE TABLE IF NOT EXISTS old_photo (hash TEXT PRIMARY KEY NOT NULL, type TEXT NOT NULL, data TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS change_item_contact ON change_item (contact_id, change_id)") // finding who was deleted, and when
        val was = db.version; db.version = 2
        val had = db.rawQuery("SELECT name FROM pragma_table_info('contact')", null).use { val s = HashSet<String>(); while (it.moveToNext()) s += it.getString(0); s }
        // before 0.26 only the history knew when. What it still remembers is kept; the rest stays unknown
        if ("added" !in had) inOneGo {
            for (k in listOf("added", "edited", "fresh")) db.execSQL("ALTER TABLE contact ADD COLUMN $k INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE contact SET added = COALESCE((SELECT MIN(c.at) FROM change_item i JOIN change c ON c.id = i.change_id WHERE i.contact_id = contact.id AND i.before IS NULL), 0), edited = COALESCE((SELECT MAX(c.at) FROM change_item i JOIN change c ON c.id = i.change_id WHERE i.contact_id = contact.id AND i.before IS NOT NULL AND i.after IS NOT NULL), 0)")
        }
        if (was == 1) runCatching { putPhotosAway() }.onFailure { Trail.fault("putting photos away", it) } // if it fails, they simply stay where they were
        db.rawQuery("SELECT id, added, edited, fresh FROM contact WHERE added > 0 OR edited > 0", null).use { while (it.moveToNext()) stamps[it.getString(0)] = Stamp(it.getLong(1), it.getLong(2), it.getInt(3) != 0) }
        val cards = ArrayList<String>()
        db.rawQuery("SELECT card FROM contact", null).use { while (it.moveToNext()) cards += it.getString(0) }
        // reading a card is the slow part, so every core helps
        cards.parallelStream().map { java.util.Optional.ofNullable(read(it)) }.collect(java.util.stream.Collectors.toList()).forEach { o -> o.ifPresent { c -> contacts[c.id] = c } }
        Album.open = ::photo
    }

    /** Before 0.28 each card carried its photo, so opening the book read every picture into memory. */
    private fun putPhotosAway() = inOneGo {
        val ids = ArrayList<String>(); db.rawQuery("SELECT id FROM contact WHERE instr(card, 'PHOTO;ENCODING') > 0", null).use { while (it.moveToNext()) ids += it.getString(0) }
        ids.forEach { id -> db.rawQuery("SELECT card FROM contact WHERE id = ?", arrayOf(id)).use { if (it.moveToFirst()) read(it.getString(0)) else null }?.let { db.execSQL("UPDATE contact SET card = ? WHERE id = ?", arrayOf<Any>(write(hold(it)), id)) } }
        if (ids.isNotEmpty()) Trail.note("Photos: ${ids.size} put away")
    }

    private fun photo(hash: String): Photo? = runCatching { db.rawQuery("SELECT data, type FROM old_photo WHERE hash = ?", arrayOf(hash)).use { if (it.moveToFirst()) Photo(it.getString(0), it.getString(1)) else null } }.getOrNull()

    private fun write(c: Contact) = VCard.write(listOf(c), complete = true, marks = true)
    private fun read(card: String?): Contact? = card?.let { VCard.read(it).contacts.singleOrNull().also { c -> if (c == null) Trail.note("A stored record could not be read") } }

    /** Puts a photo away and leaves its mark. The same picture is stored once, however many versions of a person have it. */
    override fun hold(c: Contact): Contact {
        val p = c.photo; if (p == null || p.base64.isEmpty()) return c
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest((p.type + ":" + p.base64).toByteArray()).joinToString("") { "%02x".format(it) }
        db.execSQL("INSERT OR IGNORE INTO old_photo (hash, type, data) VALUES (?, ?, ?)", arrayOf<Any>(hash, p.type, p.base64))
        return c.copy(photo = Photo(uri = Album.MARK + hash))
    }

    @Synchronized override fun all() = contacts.values.toList()
    @Synchronized override fun get(id: String) = contacts[id]

    @Synchronized override fun apply(save: List<Contact>, delete: List<String>, change: Change?, dropChange: Long?) {
        val came = change?.let { c -> save.count { c.before[it.id] == null } } ?: 0
        db.beginTransaction()
        try {
            val dated = save.associate { x -> x.id to when {
                change != null -> { val known = if (change.before[x.id] == null) first(x.id) else null; Stamp.after(stamps[x.id], change.before[x.id], x, change.at, came, known, known != null) }
                dropChange != null -> Stamp(stamps[x.id]?.added?.takeIf { it > 0 } ?: first(x.id) ?: 0, lastEdit(x.id, dropChange))
                else -> stamps[x.id] ?: Stamp()
            } }
            delete.forEach { db.execSQL("DELETE FROM contact WHERE id = ?", arrayOf<Any>(it)) }
            save.forEach { val s = dated.getValue(it.id); db.execSQL("INSERT OR REPLACE INTO contact (id, card, added, edited, fresh) VALUES (?, ?, ?, ?, ?)", arrayOf<Any>(it.id, write(hold(it)), s.added, s.edited, if (s.fresh) 1 else 0)) }
            change?.let { c ->
                db.execSQL("INSERT INTO change (id, at, action) VALUES (?, ?, ?)", arrayOf<Any>(c.id, c.at, c.action))
                (c.before.keys + c.after.keys).forEach { id ->
                    db.execSQL("INSERT INTO change_item (change_id, contact_id, before, after) VALUES (?, ?, ?, ?)",
                        arrayOf<Any?>(c.id, id, c.before[id]?.let { write(hold(it)) }, c.after[id]?.let { write(hold(it)) }))
                }
            }
            dropChange?.let {
                db.execSQL("DELETE FROM change WHERE id = ?", arrayOf<Any>(it))
                db.execSQL("DELETE FROM change_item WHERE change_id = ?", arrayOf<Any>(it))
            }
            db.setTransactionSuccessful()
            delete.forEach(stamps::remove); stamps += dated
        } finally {
            db.endTransaction()
        }
        delete.forEach(contacts::remove)
        save.forEach { contacts[it.id] = hold(it) }
    }

    private fun first(id: String): Long? = db.rawQuery("SELECT MIN(c.at) FROM change_item i JOIN change c ON c.id = i.change_id WHERE i.contact_id = ? AND i.before IS NULL", arrayOf(id)).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    /** The last edit that still stands once [without] is taken back. */
    private fun lastEdit(id: String, without: Long): Long = db.rawQuery("SELECT i.before, i.after, c.at FROM change_item i JOIN change c ON c.id = i.change_id WHERE i.contact_id = ? AND c.id <> ? AND i.before IS NOT NULL AND i.after IS NOT NULL ORDER BY c.id DESC", arrayOf(id, without.toString())).use {
        while (it.moveToNext()) { val a = read(it.getString(0)) ?: continue; val b = read(it.getString(1)) ?: continue; if (Stamp.isEdit(a, b)) return it.getLong(2) }; 0
    }

    /** When each person was added and last changed, for those where it is known. */
    @Synchronized fun stamps(): Map<String, Stamp> = HashMap(stamps)
    @Synchronized fun looked(id: String) { val s = stamps[id]?.takeIf { it.fresh } ?: return; db.execSQL("UPDATE contact SET fresh = 0 WHERE id = ?", arrayOf<Any>(id)); stamps[id] = s.copy(fresh = false) }
    /** Dates that came with a backup. They are truer than the moment it was opened. */
    @Synchronized fun takeStamps(from: Map<String, Stamp>) = inOneGo { from.forEach { (id, s) -> if (id in contacts) { db.execSQL("UPDATE contact SET added = ?, edited = ?, fresh = 0 WHERE id = ?", arrayOf<Any>(s.added, s.edited, id)); stamps[id] = s.copy(fresh = false) } } }

    override fun past(): List<Past> {
        val out = ArrayList<Past>()
        db.rawQuery("SELECT id, at, action FROM change WHERE id IN (SELECT id FROM change ORDER BY id DESC LIMIT 100) OR action LIKE 'Point: %' ORDER BY id DESC" /* points stay listed however old they are */, null).use { while (it.moveToNext()) out += Past(it.getLong(0), it.getLong(1), it.getString(2), emptyList(), 0) }
        return out.map { h ->
            val id = arrayOf(h.id.toString()); val names = ArrayList<String>()
            db.rawQuery("SELECT COALESCE(after, before) FROM change_item WHERE change_id = ? ORDER BY after IS NULL LIMIT 2", id).use { while (it.moveToNext()) read(it.getString(0))?.let { c -> names += c.label } }
            h.copy(names = names, count = db.rawQuery("SELECT COUNT(*) FROM change_item WHERE change_id = ?", id).use { it.moveToFirst(); it.getInt(0) })
        }.filter { it.count > 0 || it.action.startsWith(ContactBook.MARK) }
    }

    override fun since(id: Long): List<Change> {
        val ids = ArrayList<Long>()
        db.rawQuery("SELECT id FROM change WHERE id >= ? ORDER BY id DESC", arrayOf(id.toString())).use { while (it.moveToNext()) ids += it.getLong(0) }
        return ids.mapNotNull(::change)
    }

    override fun change(id: Long): Change? {
        val before = LinkedHashMap<String, Contact>()
        val after = LinkedHashMap<String, Contact>()
        db.rawQuery("SELECT contact_id, before, after FROM change_item WHERE change_id = ?", arrayOf(id.toString())).use {
            while (it.moveToNext()) {
                if (!it.isNull(1)) read(it.getString(1))?.let { c -> before[c.id] = c }
                if (!it.isNull(2)) read(it.getString(2))?.let { c -> after[c.id] = c }
            }
        }
        return db.rawQuery("SELECT at, action FROM change WHERE id = ?", arrayOf(id.toString())).use {
            if (it.moveToFirst()) Change(id, it.getLong(0), it.getString(1), before, after) else null
        }
    }

    override fun born(): Map<String, Long> = db.rawQuery("SELECT contact_id, MIN(change_id) FROM change_item WHERE before IS NULL GROUP BY contact_id", null).use { val out = HashMap<String, Long>(); while (it.moveToNext()) out[it.getString(0)] = it.getLong(1); out }

    override fun lastChangeId(): Long = db.rawQuery("SELECT COALESCE(MAX(id), 0) FROM change", null).use { it.moveToFirst(); it.getLong(0) }

    @Synchronized override fun gone(since: Long): List<Gone> {
        val out = ArrayList<Gone>()
        db.rawQuery("SELECT i.before, c.at FROM change_item i JOIN change c ON c.id = i.change_id WHERE i.after IS NULL AND i.before IS NOT NULL AND c.at >= ? AND c.action <> 'Merged' AND i.change_id = (SELECT MAX(change_id) FROM change_item WHERE contact_id = i.contact_id) ORDER BY c.at DESC", arrayOf(since.toString()))
            .use { while (it.moveToNext()) read(it.getString(0))?.takeIf { c -> c.id !in contacts }?.let { c -> out += Gone(c, it.getLong(1)) } }
        return out
    }

    @Synchronized override fun forget(ids: List<String>) = inOneGo {
        ids.filter { it !in contacts }.forEach { db.execSQL("DELETE FROM change_item WHERE contact_id = ?", arrayOf<Any>(it)) }
        db.execSQL("DELETE FROM change WHERE id NOT IN (SELECT change_id FROM change_item) AND action NOT LIKE '${ContactBook.MARK}%' AND id < (SELECT MAX(id) FROM change)") // the newest number is kept, or it would be given out twice
        dropPhotos()
    }

    @Synchronized override fun prune(before: Long): Int {
        fun one(sql: String, vararg a: String) = db.rawQuery(sql, a).use { it.moveToFirst(); it.getLong(0) }
        val from = minOf(before, one("SELECT COALESCE(MIN(at), ${Long.MAX_VALUE}) FROM change WHERE action LIKE '${ContactBook.MARK}%'"))
        val n = one("SELECT COUNT(*) FROM change WHERE at < ? AND id < (SELECT MAX(id) FROM change)", from.toString()).toInt(); if (n == 0) return 0
        inOneGo {
            db.execSQL("DELETE FROM change_item WHERE change_id IN (SELECT id FROM change WHERE at < ? AND id < (SELECT MAX(id) FROM change))", arrayOf<Any>(from)); db.execSQL("DELETE FROM change WHERE at < ? AND id < (SELECT MAX(id) FROM change)", arrayOf<Any>(from))
            dropPhotos()
        }
        return n
    }

    private fun inOneGo(block: () -> Unit) { db.beginTransaction(); try { block(); db.setTransactionSuccessful() } finally { db.endTransaction() } }

    /** Photos no version points at any more. A card folds long lines, so they are joined up before looking. */
    private fun dropPhotos() {
        val all = HashSet<String>(); db.rawQuery("SELECT hash FROM old_photo", null).use { while (it.moveToNext()) all += it.getString(0) }; if (all.isEmpty()) return
        val mark = Regex(Regex.escape(Album.MARK) + "([0-9a-f]{64})"); val used = HashSet<String>()
        db.rawQuery("SELECT before, after FROM change_item", null).use { while (it.moveToNext()) for (i in 0..1) if (!it.isNull(i)) mark.find(it.getString(i).replace("\r\n ", "").replace("\r\n\t", ""))?.let { m -> used += m.groupValues[1] } }
        db.rawQuery("SELECT card FROM contact", null).use { while (it.moveToNext()) mark.find(it.getString(0).replace("\r\n ", "").replace("\r\n\t", ""))?.let { m -> used += m.groupValues[1] } } // the pictures people have now
        (all - used).forEach { db.execSQL("DELETE FROM old_photo WHERE hash = ?", arrayOf<Any>(it)) }
    }

    /** Deleted people and old versions live on in the history until it is cleared. */
    fun clearHistory() {
        inOneGo { db.execSQL("DELETE FROM change_item"); db.execSQL("DELETE FROM change"); dropPhotos() }; db.execSQL("VACUUM")
    }

    companion object {
        private const val ALIAS = "parichayalu-book"
        private const val DB = "book.db"

        @Volatile private var live: Vault? = null

        /** Everything in the app shares one open book. */
        @Synchronized fun shared(context: Context): Vault = live ?: open(context.applicationContext).also { live = it }

        fun open(context: Context): Vault {
            val dbFile = context.getDatabasePath(DB).apply { parentFile?.mkdirs() }
            val keyFile = AtomicFile(File(context.noBackupFilesDir, "book.key"))
            try {
                val key = if (keyFile.baseFile.exists()) unseal(keyFile.readFully())
                else {
                    check(!dbFile.exists()) { "The key is missing" }
                    ByteArray(32).also(SecureRandom()::nextBytes).also { fresh ->
                        val out = keyFile.startWrite(); out.write(seal(fresh)); keyFile.finishWrite(out)
                    }
                }
                val pass = "x'" + key.joinToString("") { "%02x".format(it) } + "'"
                // The default handler deletes a database it cannot read. Ours never deletes anything.
                val db = SQLiteDatabase.openOrCreateDatabase(dbFile.path, pass.toByteArray(), null, { _, _ -> }, null)
                return Vault(db)
            } catch (e: Exception) {
                throw VaultLocked(e)
            }
        }

        /** Starts a new book and keeps the locked one beside it, in case it can be recovered. */
        @Synchronized fun setAside(context: Context) {
            live = null
            val stamp = System.currentTimeMillis()
            context.getDatabasePath(DB).let { if (it.exists()) it.renameTo(File(it.path + ".locked-$stamp")) }
            File(context.noBackupFilesDir, "book.key").let { if (it.exists()) it.renameTo(File(it.path + ".locked-$stamp")) }
        }

        private fun keystoreKey(): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            }.generateKey()
        }

        fun seal(key: ByteArray): ByteArray {
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keystoreKey()) }
            return c.iv + c.doFinal(key)
        }

        fun unseal(data: ByteArray): ByteArray =
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, data, 0, 12)) }
                .doFinal(data, 12, data.size - 12)
    }
}
