package com.adabala.parichayalu.core

/** All an outside helper is told about someone. Numbers, emails and addresses are never included. */
data class Brief(val id: String, val name: String, val about: List<String>)

/** People that answer a question, best first, with an optional sentence. */
data class Reply(val people: List<String>, val text: String = "", val by: String)

/** Something a helper proposes. It changes nothing until the person accepts it. */
sealed interface Suggestion {
    val reason: String
    data class Remember(val text: String, override val reason: String) : Suggestion
    data class Group(val name: String, override val reason: String) : Suggestion
    data class Link(val otherId: String, val type: String, override val reason: String) : Suggestion
}

/**
 * The socket for on-device intelligence such as Medha. The app works fully without one.
 *
 * To plug one in, implement this and pass it to [Helpers]. No screen, storage or rule has to change:
 *  - it sees only [Brief]s, and private people only if the person allows it
 *  - it cannot write; it returns [Suggestion]s
 *  - if it is missing, slow to start or fails, the built-in search answers instead
 */
interface Helper {
    val name: String
    fun available(): Boolean
    fun ask(question: String, people: List<Brief>): Reply?
    fun suggest(person: Brief, others: List<Brief>): List<Suggestion> = emptyList()
}

class Helpers(private val plugged: List<Helper> = emptyList(), private val includePrivate: () -> Boolean = { false }) {
    val active: Helper? get() = plugged.firstOrNull { runCatching { it.available() }.getOrDefault(false) }

    fun brief(c: Contact) = Brief(c.id, c.label, c.notes + c.groups + listOf(c.jobTitle, c.company).filter { it.isNotEmpty() } + c.relations.map { "${it.type}: ${it.name}" })

    private fun visible(all: List<Contact>) = all.filter { it.privacy != Privacy.PRIVATE || includePrivate() }

    fun ask(question: String, search: Search): Reply {
        val shown = visible(search.all)
        val known = shown.map { it.id }.toSet()
        val reply = active?.let { h -> runCatching { h.ask(question, shown.map(::brief)) }.getOrNull() }
        // a helper can be wrong about who exists, so only people it was shown are accepted
        val people = reply?.people?.filter { it in known }?.distinct().orEmpty()
        return if (reply != null && people.isNotEmpty()) reply.copy(people = people) else Reply(search.find(question).map { it.id }, by = "")
    }

    fun suggest(person: Contact, all: List<Contact>): List<Suggestion> {
        if (person.privacy == Privacy.PRIVATE && !includePrivate()) return emptyList()
        val others = visible(all).filter { it.id != person.id }
        val ids = others.map { it.id }.toSet()
        return active?.let { h -> runCatching { h.suggest(brief(person), others.map(::brief)) }.getOrNull() }.orEmpty()
            .filter { it !is Suggestion.Link || it.otherId in ids }
    }
}
