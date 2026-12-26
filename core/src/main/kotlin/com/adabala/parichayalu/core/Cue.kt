package com.adabala.parichayalu.core

import java.time.LocalDateTime

/** What someone wants to do about a person, as far as the words say. */
enum class Deed(val title: String) { CALL("Call"), WRITE("Message"), OTHER("Open") }

/** Something to do, said in passing: "call mom in 15 mins", "message Ravi tomorrow at 5". */
data class Cue(val what: String, val people: List<Contact>, val on: String, val at: String, val act: Deed) {
    companion object {
        private val CALLING = Regex("\\b(call|ring|phone|dial|speak|talk)\\b", RegexOption.IGNORE_CASE)
        private val WRITING = Regex("\\b(message|msg|text|whatsapp|write|reply|wish|send|tell|ping)\\b", RegexOption.IGNORE_CASE)
        private val QUESTION = Regex("^(who|whom|whose|which|what|where|when|how|find|show|list|do|does|did|is|are|any)\\b|\\?\\s*$", RegexOption.IGNORE_CASE)
        /** Words that are also names, but not when you're giving yourself an instruction. */
        private val PLAIN = setOf("call", "ring", "text", "message", "will", "may", "mark", "sunday", "today", "tomorrow", "at", "in", "to", "the", "a", "and", "about", "on", "for", "me", "my", "him", "her", "send", "ask", "tell", "wish", "back").map(Telugu::fold).toSet()
        private val KIN = listOf(
            listOf("mother", "mom", "mum", "mummy", "mommy", "amma", "ma", "maa"), listOf("father", "dad", "daddy", "nanna", "naanna", "nana", "appa", "papa"),
            listOf("wife"), listOf("husband"), listOf("brother", "bro", "anna", "annayya", "tammudu"), listOf("sister", "sis", "akka", "chelli"), listOf("son"), listOf("daughter"),
        )

        private val VAGUE = Regex("\\b(after|before|later|soon|once|until|lunch|dinner|breakfast|weekend|end of|early|mid|office hours)\\b", RegexOption.IGNORE_CASE)
        /** Words about time that plain rules can't place, such as "after lunch". */
        fun vague(text: String, cue: Cue) = cue.at.isEmpty() && VAGUE.containsMatchIn(text)
        private val ORDER = Regex("^(move|remove|delete|clear|empty|replace|rename)\\b", RegexOption.IGNORE_CASE)
        private val MANY = Regex("\\b(groups?|contacts?|people|everyone|everybody|all|names?|numbers?|emails?|company|companies|notes?|nicknames?|birthdays?|address(es)?|photos?|prefix|starting|ending|containing)\\b|[\"“]", RegexOption.IGNORE_CASE)
        /** An order to change many people, such as "remove HC from all names". "Remove stitches on Monday" is only something to remember. */
        fun orders(text: String) = ORDER.containsMatchIn(text.trim()) && MANY.containsMatchIn(text)
        fun asks(text: String) = QUESTION.containsMatchIn(text.trim())
        fun act(text: String): Deed { val c = CALLING.find(text)?.range?.first ?: Int.MAX_VALUE; val w = WRITING.find(text)?.range?.first ?: Int.MAX_VALUE; return if (c == Int.MAX_VALUE && w == Int.MAX_VALUE) Deed.OTHER else if (c <= w) Deed.CALL else Deed.WRITE }

        /** Everyone the words could mean, the likeliest first. One person means there is no doubt. */
        fun who(text: String, people: List<Contact>, me: Contact? = null): List<Contact> {
            val raw = Regex("[\\p{L}\\p{M}]+").findAll(text).map { it.value }.toList(); val words = raw.map(Telugu::fold)
            fun has(phrase: List<String>) = phrase.isNotEmpty() && words.windowed(phrase.size).any { it == phrase }
            fun split(s: String) = Regex("[\\p{L}\\p{M}]+").findAll(s).map { Telugu.fold(it.value) }.toList()
            // "mom" is whoever you call that, or whoever you've linked as your mother
            val kin = KIN.filter { l -> raw.any { it.lowercase() in l } }
            for (l in kin) {
                me?.relations?.filter { it.type.lowercase() in l }?.mapNotNull { r -> people.firstOrNull { it.id == r.targetId } }?.let { if (it.isNotEmpty()) return it }
                val same = l.map(Telugu::fold).toSet()
                people.filter { p -> (listOf(p.label, p.name.given) + p.nicknames).any { split(it).singleOrNull() in same } }.let { if (it.isNotEmpty()) return it.sortedByDescending { p -> p.starred } }
            }
            val scored = people.mapNotNull { p ->
                val full = (listOf(p.label, p.name.full) + p.nicknames).map(::split).filter { it.isNotEmpty() && (it.size > 1 || it[0] !in PLAIN) }.distinct()
                val best = full.filter(::has).maxOfOrNull { it.size * 10 }
                val given = (split(p.name.given).take(1) + split(p.name.family).takeLast(1)).filter { it !in PLAIN && it.length > 1 }
                (best ?: given.firstOrNull { it in words }?.let { 5 })?.let { p to it }
            }
            // "the plumber" is anyone whose work that is
            val top = scored.maxOfOrNull { it.second } ?: return people.filter { p -> split(p.jobTitle).let { w -> w.isNotEmpty() && w.any { it.length > 3 && it in words } } }.sortedByDescending { it.starred }
            // "Ravi" could still be any Ravi, even if one of them is saved as just that
            val near = if (top == 10) scored.filter { it.second >= 5 } else scored.filter { it.second == top }
            return near.sortedWith(compareByDescending<Pair<Contact, Int>> { it.second }.thenByDescending { it.first.starred }).map { it.first }
        }

        /** Reads one line. [on] is empty when no day or time was said. */
        fun read(text: String, people: List<Contact>, now: LocalDateTime, me: Contact? = null): Cue {
            val at = When.moment(text, now); val day = at?.toLocalDate() ?: When.find(text, now.toLocalDate())
            return Cue(if (at != null || day != null) When.strip(text) else text.trim(), who(text, people, me), day?.toString().orEmpty(), at?.toLocalTime()?.toString()?.take(5).orEmpty(), act(text))
        }
    }
}
