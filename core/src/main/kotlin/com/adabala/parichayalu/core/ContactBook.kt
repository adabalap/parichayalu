package com.adabala.parichayalu.core

/** One saved action. Absent before = created; absent after = deleted. */
data class Change(val id: Long, val at: Long, val action: String, val before: Map<String, Contact>, val after: Map<String, Contact>)

/** Where contacts and history live. The app implements this with its encrypted database; [apply] must be one transaction. */
interface ContactStore {
    fun all(): List<Contact>
    fun get(id: String): Contact?
    fun apply(save: List<Contact>, delete: List<String>, change: Change?, dropChange: Long? = null)
    fun changes(): List<Change>
    fun change(id: Long): Change? = changes().firstOrNull { it.id == id }
    fun lastChangeId(): Long = changes().maxOfOrNull { it.id } ?: 0
}

class MemoryStore : ContactStore {
    private val contacts = LinkedHashMap<String, Contact>()
    private val log = ArrayList<Change>()
    override fun all() = contacts.values.toList()
    override fun get(id: String) = contacts[id]
    override fun changes() = log.toList()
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
    fun history(contactId: String? = null) = store.changes().filter { contactId == null || contactId in it.before || contactId in it.after }

    private fun commit(action: String, save: List<Contact>, delete: List<String> = emptyList()): Long? {
        val tidy = save.map { it.tidy() }.filter { it.hasContent && store.get(it.id) != it }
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

    /** The only way a helper's idea reaches the book: the person accepted it. */
    fun accept(id: String, s: Suggestion): Long? {
        val c = requireNotNull(store.get(id))
        return when (s) {
            is Suggestion.Remember -> commit("Edited", listOf(c.copy(notes = c.notes + s.text)))
            is Suggestion.Group -> commit("Edited", listOf(c.copy(groups = c.groups + s.name)))
            is Suggestion.Link -> relate(id, s.otherId, s.type)
        }
    }

    fun delete(ids: List<String>) = commit("Deleted", emptyList(), ids)

    /** Everything an edited spreadsheet changed, as one step. */
    fun fromSheet(save: List<Contact>, delete: List<String>) = commit("Edited in Excel", save, delete)

    /** Adds contacts from a file as one change. A contact that is already here is never overwritten. */
    fun import(contacts: List<Contact>): Long? {
        val seen = HashSet<String>()
        val renamed = HashMap<String, String>()
        val fresh = contacts.mapNotNull { c ->
            when {
                store.get(c.id) == c.tidy() -> null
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

    fun merge(mainId: String, otherIds: List<String>): Long? {
        val p = previewMerge(mainId, otherIds)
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

    private companion object {
        val INVERSE = mapOf("parent" to "child", "father" to "child", "mother" to "child", "child" to "parent",
            "manager" to "team member", "team member" to "manager", "assistant" to "manager", "referred by" to "referred")
    }
}
