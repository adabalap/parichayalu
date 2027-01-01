package com.adabala.parichayalu.core

/** One saved action. Absent before = created; absent after = deleted. */
data class Change(val id: Long, val at: Long, val action: String, val before: Map<String, Contact>, val after: Map<String, Contact>)

/** A line in the history: enough to show it, without reading everyone it touched. [names] holds the first few of [count]. */
data class Past(val id: Long, val at: Long, val action: String, val names: List<String>, val count: Int)

/** Someone deleted, as they were, and when. */
data class Gone(val who: Contact, val at: Long)

/** Where contacts and history live. The app implements this with its encrypted database; [apply] must be one transaction. */
interface ContactStore {
    fun all(): List<Contact>
    fun get(id: String): Contact?
    fun apply(save: List<Contact>, delete: List<String>, change: Change?, dropChange: Long? = null)
    /** For showing: the latest hundred, and every marked point, newest first. */
    fun past(): List<Past>
    /** Every change from [id] on, newest first, however many there are. */
    fun since(id: Long): List<Change>
    fun change(id: Long): Change?
    /** The first change each person appears in. Whoever came before the history began has none. */
    fun born(): Map<String, Long>
    /** Everyone deleted since [since] and not here now, latest first. Someone joined into another person isn't gone. */
    fun gone(since: Long): List<Gone>
    /** Takes people who aren't in the book out of the history too. There is no way back from this. */
    fun forget(ids: List<String>)
    /** Lets go of changes older than [before], but never of anything after a marked point, or going back to it would stop working. */
    fun prune(before: Long): Int
    fun lastChangeId(): Long
    /** [c] as this store would keep it, so it can be compared with what is here. A photo may be put away and leave its mark. */
    fun hold(c: Contact): Contact = c
}

class MemoryStore : ContactStore {
    private val contacts = LinkedHashMap<String, Contact>()
    private val log = ArrayList<Change>()
    override fun all() = contacts.values.toList()
    override fun get(id: String) = contacts[id]
    override fun past() = log.takeLast(100).reversed().map { h -> val who = (h.after.values + h.before.values.filter { it.id !in h.after }).map { it.label }; Past(h.id, h.at, h.action, who.take(2), who.size) }
    override fun born() = HashMap<String, Long>().also { m -> log.forEach { h -> (h.after.keys - h.before.keys).forEach { m.putIfAbsent(it, h.id) } } }
    override fun gone(since: Long): List<Gone> {
        val last = LinkedHashMap<String, Change>(); log.forEach { h -> (h.before.keys + h.after.keys).forEach { last[it] = h } }
        return last.filter { (id, h) -> id !in contacts && id !in h.after && h.at >= since && h.action != "Merged" }.mapNotNull { (id, h) -> h.before[id]?.let { Gone(it, h.at) } }.sortedByDescending { it.at }
    }
    override fun forget(ids: List<String>) {
        val out = ids.filter { it !in contacts }.toSet(); val left = log.map { it.copy(before = it.before - out, after = it.after - out) }.filter { it.before.isNotEmpty() || it.after.isNotEmpty() || it.action.startsWith(ContactBook.MARK) }
        log.clear(); log += left
    }
    override fun prune(before: Long): Int { val from = minOf(before, log.filter { it.action.startsWith(ContactBook.MARK) }.minOfOrNull { it.at } ?: before); val n = log.size; log.removeAll { it.at < from }; return n - log.size }
    override fun lastChangeId() = log.maxOfOrNull { it.id } ?: 0
    override fun since(id: Long) = log.filter { it.id >= id }.sortedByDescending { it.id }
    override fun change(id: Long) = log.firstOrNull { it.id == id }
    override fun apply(save: List<Contact>, delete: List<String>, change: Change?, dropChange: Long?) {
        delete.forEach(contacts::remove); save.forEach { contacts[it.id] = it }
        change?.let(log::add); dropChange?.let { d -> log.removeAll { it.id == d } }
    }
}

sealed interface UndoResult {
    data object Done : UndoResult
    /** These contacts were edited after the change, so undoing it would lose the newer edits. */
    data class Blocked(val newerEdits: List<String>) : UndoResult
}

/** Every change goes through here, so every change can be undone. */
class ContactBook(private val store: ContactStore, private val merger: Merger = Merger(), private val now: () -> Long = System::currentTimeMillis) {
    fun all() = store.all()
    fun get(id: String) = store.get(id)
    fun history(): List<Past> = store.past()

    private fun commit(action: String, save: List<Contact>, delete: List<String> = emptyList()): Long? {
        val tidy = save.map { store.hold(it.tidy()) }.filter { it.hasContent && store.get(it.id) != it }
        val ids = tidy.map { it.id } + delete
        val before = ids.mapNotNull { store.get(it) }.associateBy { it.id }
        if (tidy.isEmpty() && delete.none { it in before }) return null
        val change = Change(store.lastChangeId() + 1, now(), action, before, tidy.associateBy { it.id })
        store.apply(tidy, delete, change)
        return change.id
    }

    fun save(contact: Contact) = commit(if (store.get(contact.id) == null) "Added" else "Edited", listOf(contact))

    /** Changes several people as one step, so one undo takes it all back. */
    fun saveAll(contacts: List<Contact>, action: String = "Edited") = commit(action, contacts)

    fun delete(ids: List<String>) = commit("Deleted", emptyList(), ids)

    /** What the trash holds. */
    fun gone(): List<Gone> = store.gone(now() - YEAR)
    /** Brings people back from the trash as they were. */
    fun restore(ids: List<String>): Long? { val want = ids.toSet(); return commit("Restored", store.gone(0).map { it.who }.filter { it.id in want && store.get(it.id) == null }) }
    fun forget(ids: List<String>) = store.forget(ids)
    fun prune(): Int = store.prune(now() - YEAR)

    /** Everything an edited spreadsheet changed, as one step. */
    fun fromSheet(save: List<Contact>, delete: List<String>) = commit("Edited in Excel", save, delete)

    /** Adds contacts from a file as one change. A contact that is already here is never overwritten. */
    fun import(contacts: List<Contact>): Long? = import(contacts, null)

    /** Those of [contacts] who are in the book but not the same there. */
    fun differing(contacts: List<Contact>): List<Contact> = contacts.filter { c -> store.get(c.id)?.let { it.tidy() != store.hold(c.tidy()) } == true }

    /**
     * Brings a backup in as one change. People are known by their id, so nobody comes twice: whoever is missing is added, and whoever
     * is different stays as they are, or goes back to the backup's version when [theirs] is true.
     */
    fun restoreFrom(contacts: List<Contact>, theirs: Boolean): Long? = import(contacts, theirs)

    private fun import(contacts: List<Contact>, theirs: Boolean?): Long? {
        val seen = HashSet<String>()
        val renamed = HashMap<String, String>()
        val fresh = contacts.mapNotNull { c ->
            when {
                store.get(c.id) == store.hold(c.tidy()) -> null
                theirs != null && store.get(c.id) != null -> if (theirs && seen.add(c.id)) c else null
                store.get(c.id) != null || !seen.add(c.id) -> c.copy(id = Contact().id).also { n -> if (seen.add(c.id)) renamed[c.id] = n.id }
                else -> c
            }
        }
        // links inside the file must follow the people in the file, not whoever already had that id
        return commit("Imported", fresh.map { c -> c.copy(relations = c.relations.map { r -> r.copy(targetId = renamed[r.targetId] ?: r.targetId) }) })
    }

    fun findDuplicates() = merger.findDuplicates(store.all())

    fun previewMerge(mainId: String, otherIds: List<String>) =
        merger.preview(requireNotNull(store.get(mainId)), otherIds.filter { it != mainId }.distinct().map { requireNotNull(store.get(it)) })

    fun merge(mainId: String, otherIds: List<String>): Long? = merge(previewMerge(mainId, otherIds), mainId)

    /** Joins people the way the person chose. */
    fun merge(mainId: String, otherIds: List<String>, picks: Merger.Picks): Long? {
        val others = otherIds.filter { it != mainId }.distinct()
        return merge(MergePreview(merger.combine((listOf(mainId) + others).map { requireNotNull(store.get(it)) }, picks), others, emptyList()), mainId)
    }

    /** Joins several sets of people as one step. The first id of each set stays. */
    fun mergeAll(sets: List<List<String>>): Long? {
        val into = HashMap<String, String>(); val out = LinkedHashMap<String, Contact>()
        sets.forEach { ids -> if (ids.none { it in into || it in out }) { val p = previewMerge(ids.first(), ids.drop(1)); out[ids.first()] = p.result; p.mergedIds.forEach { into[it] = ids.first() } } }
        if (into.isEmpty()) return null
        fun Contact.repoint() = if (relations.none { it.targetId in into }) this else copy(relations = relations.map { r -> into[r.targetId]?.let { r.copy(targetId = it) } ?: r }.filter { it.targetId != id }.distinctBy { it.targetId ?: it.name to it.type })
        val rest = store.all().filter { it.id !in into && it.id !in out }.mapNotNull { c -> c.repoint().takeIf { it != c } }
        return commit("Merged", out.values.map { it.repoint() } + rest, into.keys.toList())
    }

    /** What going back to just before [changeId] would do: who changes, and who goes. */
    fun before(changeId: Long): Pair<List<Contact>, List<String>> {
        val was = LinkedHashMap<String, Contact?>()
        store.since(changeId).forEach { c -> (c.before.keys + c.after.keys).forEach { was[it] = c.before[it] } }
        return was.values.filterNotNull().filter { store.get(it.id) != it } to was.filter { (id, c) -> c == null && store.get(id) != null }.keys.toList()
    }
    /** Takes the book back to just before [changeId]. This is a change like any other, so it can be undone too. */
    fun goBack(changeId: Long): Long? = before(changeId).let { (save, delete) -> commit("Went back", save, delete) }

    /** Marks this moment, so it's easy to find again. */
    fun mark(name: String): Long { val c = Change(store.lastChangeId() + 1, now(), MARK + name, emptyMap(), emptyMap()); store.apply(emptyList(), emptyList(), c); return c.id }

    private fun merge(p: MergePreview, mainId: String): Long? {
        if (p.mergedIds.isEmpty()) return null
        // people related to a merged contact now point at the one that stays
        val repointed = store.all().filter { it.id != mainId && it.id !in p.mergedIds && it.relations.any { r -> r.targetId in p.mergedIds } }
            .map { c -> c.copy(relations = c.relations.map { if (it.targetId in p.mergedIds) it.copy(targetId = mainId) else it }.distinctBy { it.targetId ?: it.name to it.type }) }
        return commit("Merged", listOf(p.result) + repointed, p.mergedIds)
    }

    /** Links two people, both ways. [type] is what [relatedId] is to [id]: relate(ravi, sita, "spouse"). */
    fun relate(id: String, relatedId: String, type: String): Long? {
        require(id != relatedId)
        val a = requireNotNull(store.get(id)); val b = requireNotNull(store.get(relatedId))
        fun Contact.link(to: Contact, t: String) = copy(relations = relations.filterNot { it.targetId == to.id } + Relation(to.label, t, to.id))
        return commit("Linked", listOf(a.link(b, type), b.link(a, INVERSE[type] ?: type)))
    }

    fun undo(changeId: Long): UndoResult {
        val change = requireNotNull(store.change(changeId))
        val moved = (change.before.keys + change.after.keys).filter { store.get(it) != change.after[it] }
        if (moved.isNotEmpty()) return UndoResult.Blocked(moved)
        store.apply(change.before.values.toList(), change.after.keys.filter { it !in change.before }, null, changeId)
        return UndoResult.Done
    }

    companion object {
        const val MARK = "Point: "
        /** How long deleted people and old changes are kept. */
        const val YEAR = 365L * 24 * 3_600_000
        private val INVERSE = mapOf("parent" to "child", "father" to "child", "mother" to "child", "child" to "parent",
            "manager" to "team member", "team member" to "manager", "assistant" to "manager", "referred by" to "referred")
    }
}
