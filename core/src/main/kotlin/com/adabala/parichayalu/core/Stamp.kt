package com.adabala.parichayalu.core

/** When someone came into the book and when they were last changed. 0 means nobody wrote it down. [fresh] until they have been looked at. */
data class Stamp(val added: Long = 0, val edited: Long = 0, val fresh: Boolean = false) {
    fun isNew(now: Long) = fresh && added > 0 && now - added < WEEK
    fun justEdited(now: Long) = edited > 0 && now - edited < WEEK
    /** Whoever adds someone sees them straight away, so a look in the first minutes doesn't count. */
    fun seen(now: Long) = fresh && now - added > SOON

    companion object {
        /** Putting someone on Home isn't an edit. */
        fun isEdit(was: Contact, now: Contact) = was.copy(starred = now.starred) != now
        const val WEEK = 7 * 86_400_000L
        const val SOON = 10 * 60_000L
        /** More than this at once is moving house, not meeting someone, so nobody is marked as new. */
        const val FEW = 5

        /**
         * The stamp after a change made at [at] that brought [came] people in. [first] is when the history first saw them, for someone back from the trash.
         */
        fun after(had: Stamp?, was: Contact?, now: Contact, at: Long, came: Int, first: Long?, returned: Boolean): Stamp = when {
            was == null -> Stamp(first ?: had?.added?.takeIf { it > 0 } ?: at, had?.edited ?: 0, !returned && came <= FEW)
            !isEdit(was, now) -> had ?: Stamp()
            else -> (had ?: Stamp()).copy(edited = at)
        }
    }
}
