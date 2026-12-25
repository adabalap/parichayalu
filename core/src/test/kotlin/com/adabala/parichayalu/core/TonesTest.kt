package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test

class TonesTest {
    private val a = Tone("content://a", "Veena"); private val b = Tone("content://b", "Bell")
    private fun c(id: String, vararg g: String) = Contact(id = id, displayName = id, phones = listOf(Entry("9848000001")), groups = g.toList()).tidy()

    @Test fun aPersonsOwnToneWinsThenTheirGroups() {
        val t = Tones().group("School", b).group("Relatives", a)
        assertEquals(a to "Relatives", t.of(c("x", "School", "Relatives"))); assertEquals(b to null, t.person("x", b).of(c("x", "Relatives"))); assertNull(t.of(c("x", "Other")))
        assertNull(t.group("School", null).of(c("x", "School")))
    }
    @Test fun renamingAndJoiningKeepTones() {
        assertEquals(a, Tones().group("Old", a).renamed("Old", "New").groups["New"]); assertEquals(b, Tones().group("Old", a).group("New", b).renamed("Old", "New").groups["New"])
        assertEquals(mapOf("m" to a), Tones().person("o", a).joined("m", listOf("o")).people); assertEquals(mapOf("m" to b), Tones().person("m", b).person("o", a).joined("m", listOf("o")).people); assertEquals(Tones(), Tones().joined("m", listOf("o")))
    }
    @Test fun survivesSaving() { val t = Tones().person("x", Tone("content://m/1?title=a%20b", "వీణ\tand\nmore")).group("High school", b); val r = Tones.read(t.write()); assertEquals("వీణ and more", r.people["x"]!!.title); assertEquals(t.groups, r.groups); assertEquals(r, Tones.read(r.write())); assertEquals(Tones(), Tones.read("")) }
    @Test fun aRingtoneAlreadyOnThePhoneComesBack() {
        fun next(want: String, now: String, ours: String = "", before: String = "") = Tones.next(want, now, ours, before)
        assertEquals("nothing to do", null, next("", "")); assertEquals("someone else's is left alone", null, next("", "samsung")); assertEquals("already right", null, next("a", "a", "a", "samsung"))
        assertEquals(Tones.Change("a", "a", "samsung"), next("a", "samsung")); assertEquals("a second change remembers the first owner", Tones.Change("b", "b", "samsung"), next("b", "a", "a", "samsung"))
        assertEquals(Tones.Change("samsung", "", ""), next("", "a", "a", "samsung")); assertEquals("changed elsewhere since, so it stays", Tones.Change("other", "", ""), next("", "other", "a", "samsung"))
    }
}
