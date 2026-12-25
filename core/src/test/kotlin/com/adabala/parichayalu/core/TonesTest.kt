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
    @Test fun aToneChangeIsPublishedAndNothingElseMoves() {
        val p = c("x"); val old = Publisher.view(p, "2026-01-01")!!.fingerprint
        assertEquals(emptyList<Published>(), Publisher.plan(listOf(p), mapOf("x" to old), "2026-01-01").update)
        val u = Publisher.plan(listOf(p), mapOf("x" to old), "2026-01-01", ringtone = { "content://a" }).update.single(); assertEquals("content://a", u.ringtone)
        assertEquals("taking it off is a change too", 1, Publisher.plan(listOf(p), mapOf("x" to u.fingerprint), "2026-01-01").update.size)
        assertEquals("private people are never published, tone or not", 0, Publisher.plan(listOf(p.copy(privacy = Privacy.PRIVATE)), emptyMap(), "2026-01-01", ringtone = { "content://a" }).insert.size)
    }
}
