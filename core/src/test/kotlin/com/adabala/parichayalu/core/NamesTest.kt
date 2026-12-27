package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class NamesTest {
    @Test fun aNameTypedWholeOverItsHiddenParts() {
        val n = Name("Dr", "Dr Arjun Rao Garu", "Arjun", "Varma"); assertEquals("Dr Dr Arjun Rao Garu Arjun Varma", n.full)
        assertEquals(Name("Dr", "Arjun Rao Garu", "", "Varma"), Names.settle(n)); assertEquals("Dr Arjun Rao Garu Varma", Names.settle(n).full)
        assertEquals("a full stop makes no difference", "Dr. Arjun", Names.settle(Name("Dr.", "dr Arjun")).full); assertEquals("Anu Rao", Names.settle(Name(given = "Anu Rao", family = "Rao")).full)
    }
    @Test fun whatIsNotRepeatedStays() {
        listOf(Name("Dr", "Anu", "Kumari", "Rao"), Name(given = "K", middle = "K", family = "Reddy"), Name(given = "Ravi", family = "Ravi"), Name(prefix = "Dr", given = "Dr"), Name()).forEach { assertEquals(it, Names.settle(it)) }
    }
    @Test fun tidyFindsThemAndShowsTheName() {
        fun c(id: String, n: Name, shown: String = "") = Contact(id = id, name = n, displayName = shown)
        val l = listOf(c("a", Name("Dr", "Dr Arjun Rao Garu", "Arjun", "Varma")), c("b", Name(given = "Varma Arjun Arjun")), c("c", Name(given = "Anu"), "Anu Anu Rao"), c("d", Name(given = "K K", family = "Reddy")), c("e", Name("Dr", "Dr Meera"), "Dr Meera"), c("f", Name(given = "రవి రవి")))
        val f = Tidy.find(l).single { it.key == "twice" }
        assertEquals(mapOf("a" to "Dr Arjun Rao Garu Varma", "b" to "Varma Arjun", "c" to "Anu Rao", "f" to "రవి"), f.edits.associate { it.after.id to it.after.label })
        assertNull("nothing left to find", Tidy.find(f.edits.map { it.after }).firstOrNull { it.key == "twice" })
    }
}
