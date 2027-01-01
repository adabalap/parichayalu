package com.adabala.parichayalu.core

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class ImportExportTest {
    private fun card(vararg lines: String) = "BEGIN:VCARD\r\n" + lines.joinToString("\r\n") + "\r\nEND:VCARD\r\n"

    @Test fun samsungVcard21WithTeluguQuotedPrintable() {
        val c = VCard.read(card("VERSION:2.1",
            "N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:;=E0=B0=B0=E0=B0=B5=E0=B0=BF;;;",
            "FN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=E0=B0=B0=E0=B0=B5=\r\n=E0=B0=BF",
            "TEL;CELL;PREF:098765 43210", "TEL;WORK;FAX:04023456789",
            "X-ANDROID-CUSTOM:vnd.android.cursor.item/relation;Sita;14;;;;;;;;;;;;;",
            "X-ANDROID-CUSTOM:vnd.android.cursor.item/contact_event;2015-02-11;1;;;;;;;;;;;;;",
            "X-SAMSUNG-THING;FOO=1:keep me")).contacts.single()
        assertEquals("రవి", c.name.given); assertEquals("", c.displayName)
        assertEquals(listOf(Entry("098765 43210", "mobile", true), Entry("04023456789", "work fax")), c.phones)
        assertEquals(Relation("Sita", "spouse"), c.relations.single())
        assertEquals(Entry("2015-02-11", "anniversary"), c.dates.single())
        assertTrue(VCard.write(listOf(c)).contains("X-SAMSUNG-THING;FOO=1:keep me"))
    }

    @Test fun googleVcard30WithCustomLabelsAndFolding() {
        val c = VCard.read(card("VERSION:3.0", "FN:Dr. Anil Kumar", "N:Kumar;Anil;;Dr.;", "item1.TEL:+91 98765 43210", "item1.X-ABLabel:Clinic",
            "item2.X-ABDATE:2001-05-06", "item2.X-ABLabel:_\$!<Anniversary>!\$_", "ORG:City Hospital;Cardiology;Ward 3",
            "NOTE:Line one\\nLine two\\, with comma and a very long tail that goes on ", " past the fold", "NOTE:Second note",
            "BDAY:--0412", "CATEGORIES:myContacts,starred,Doctors", "URL;TYPE=WORK:https://example.com/a?b=c")).contacts.single()
        assertEquals(Entry("+91 98765 43210", "Clinic"), c.phones.single())
        assertEquals(listOf(Entry("2001-05-06", "anniversary"), Entry("--04-12", "birthday")), c.dates)
        assertEquals("City Hospital", c.company); assertEquals(listOf("Cardiology", "Ward 3"), c.departments)
        assertEquals("Line one\nLine two, with comma and a very long tail that goes on past the fold", c.notes[0]); assertEquals(2, c.notes.size)
        assertTrue(c.starred); assertEquals(listOf("Doctors"), c.groups)
        assertEquals("https://example.com/a?b=c", c.websites.single().value)
    }

    @Test fun vcard40() {
        val c = VCard.read(card("VERSION:4.0", "FN:Meera", "TEL;VALUE=uri;TYPE=\"cell,voice\":tel:+919800000001", "BDAY:19850412", "ANNIVERSARY:2010-01-02",
            "PHOTO:data:image/png;base64,aGk=", "RELATED;TYPE=spouse;VALUE=text:Kiran")).contacts.single()
        assertEquals(Entry("+919800000001", "mobile"), c.phones.single()); assertEquals("1985-04-12", c.dates[0].value)
        assertEquals(Photo("aGk=", "PNG"), c.photo); assertEquals("spouse", c.relations.single().type)
    }

    @Test fun oneBadRecordDoesNotStopTheRest() {
        val text = card("VERSION:3.0", "FN:One") + "BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Cut off\r\n" + card("VERSION:3.0") +
            card("VERSION:3.0", "FN:Odd", "garbage without a colon", "BDAY:someday", "PHOTO;ENCODING=b:@@@") + card("VERSION:3.0", "FN:Last")
        val r = VCard.read(text)
        assertEquals(listOf("One", "Cut off", "Odd", "Last"), r.contacts.map { it.label })
        assertEquals(1, r.problems.count { it.skipped })
        assertEquals(3, r.problems.count { it.record == 4 })
        assertEquals("someday", r.contacts[2].extras.single().value)
    }

    @Test fun linesNeverExceed75Bytes() {
        val text = VCard.write(listOf(Contact(displayName = "పరిచయాలు ".repeat(20), notes = listOf("😀".repeat(60)))))
        assertTrue(text.split("\r\n").all { it.toByteArray().size <= 75 }); assertFalse('\uFFFD' in String(text.toByteArray()))
    }

    @Test fun newGoogleCsv() {
        val csv = "\uFEFFFirst Name,Last Name,Labels,Phone 1 - Label,Phone 1 - Value,E-mail 1 - Label,E-mail 1 - Value,Birthday,Event 1 - Label,Event 1 - Value,Relation 1 - Label,Relation 1 - Value,Custom Field 1 - Label,Custom Field 1 - Value,Notes\r\n" +
            "సీత,Rao,* myContacts ::: Family ::: * starred,Mobile,+91 98765 43210 ::: +91 98765 43211,* Home,s@example.com, --04-12,Anniversary,2010-01-02,Spouse,Ram,Blood group,O+,\"two\nlines, \"\"quoted\"\"\"\r\n"
        val r = ContactsCsv.read(csv.toByteArray()); val c = r.contacts.single()
        assertTrue(r.problems.toString(), r.problems.isEmpty())
        assertEquals("సీత Rao", c.label); assertEquals(2, c.phones.size); assertTrue(c.starred); assertEquals(listOf("Family"), c.groups)
        assertEquals("two\nlines, \"quoted\"", c.notes.single()); assertEquals("--04-12", c.dates[0].value)
        assertEquals(Relation("Ram", "spouse"), c.relations.single()); assertEquals(2, c.extras.size) // custom field label and value
    }

    @Test fun oldGoogleCsv() {
        val c = ContactsCsv.read("Name,Given Name,Family Name,Group Membership,Phone 1 - Type,Phone 1 - Value,Organization 1 - Name\nRavi K,Ravi,K,* myContacts,Work,040 2345,Acme\n").contacts.single()
        assertEquals("Ravi K", c.label); assertEquals("", c.displayName); assertEquals("work", c.phones.single().label); assertEquals("Acme", c.company)
    }

    @Test fun outlookCsvWorksOutDateOrder() {
        val head = "Title,First Name,Last Name,Mobile Phone,E-mail Address,Birthday,Spouse,Private\n"
        val r = ContactsCsv.read(head + "Mr,Ravi,K,98765,r@x.in,05/04/1980,Sita,False\n,Anu,,1,,25/12/1990,,True\n")
        assertEquals("1980-04-05", r.contacts[0].dates.single().value); assertTrue(r.problems.isEmpty())
        assertEquals(Privacy.PRIVATE, r.contacts[1].privacy)
        val unsure = ContactsCsv.read(head + "Mr,Ravi,K,98765,r@x.in,05/04/1980,Sita,False\n")
        assertEquals("1980-05-04", unsure.contacts[0].dates.single().value); assertEquals(1, unsure.problems.size)
    }

    @Test fun outlookExportKeepsWhatDoesNotFit() {
        val c = Contact(name = Name(given = "Ravi"), phones = (1..6).map { Entry("98765 0000$it", "mobile") } + Entry("111", "Farm"),
            emails = (1..4).map { Entry("a$it@x.in") }, ims = listOf(Entry("ravi", "telegram")), dates = listOf(Entry("--04-12", "birthday")),
            addresses = (1..3).map { Address(street = "S$it", city = "Hyderabad", label = "home") })
        val csv = ContactsCsv.writeOutlook(listOf(c))
        (c.phones + c.emails + c.ims + c.dates).forEach { assertTrue(it.value, it.value in csv) }; listOf("S1", "S2", "S3").forEach { assertTrue(it in csv) }
    }

    @Test fun unrelatedCsvIsRefused() = assertTrue(ContactsCsv.read("a,b\n1,2\n").let { it.contacts.isEmpty() && it.problems.single().skipped })

    // ---------- round trips with awkward random data ----------

    private val rnd = Random(42)
    private val bits = listOf("రవి", "O'Neil", "a;b", "c,d", "e\\f", "\\n", "g\nh", "😀", "\"q\"", "x=y", "TEL:1", ":", "日本", " ", "Zoë", "=41", "BEGIN:VCARD", "item1.")
    private fun s() = (0..rnd.nextInt(5)).joinToString("") { bits[rnd.nextInt(bits.size)] }
    private fun <T> many(f: () -> T) = List(rnd.nextInt(4)) { f() }
    private fun label() = listOf("mobile", "home", "work", "", "work fax", "home fax", "main", "Farm; house", "work mobile", "other").let { it[rnd.nextInt(it.size)] }
    private fun date() = if (rnd.nextBoolean()) "19%02d-0%d-1%d".format(rnd.nextInt(100), 1 + rnd.nextInt(9), rnd.nextInt(10)) else "--0%d-1%d".format(1 + rnd.nextInt(9), rnd.nextInt(10))
    private fun random() = Contact(
        name = Name(s(), s(), s(), s(), s()), displayName = if (rnd.nextBoolean()) s() else "", nicknames = many(::s), phones = many { Entry(s(), label(), rnd.nextBoolean()) },
        emails = many { Entry(s(), label()) }, addresses = many { Address(s(), s(), s(), s(), s(), s(), s(), label()) }, company = s(), departments = many(::s), jobTitle = s(),
        websites = many { Entry(s(), label()) }, dates = many { Entry(date(), listOf("birthday", "anniversary", "Shop; opening", "")[rnd.nextInt(4)]) }, ims = many { Entry(s(), label()) },
        notes = many(::s), groups = many(::s), relations = many { Relation(s(), label(), if (rnd.nextBoolean()) "id-1" else null) }, photo = if (rnd.nextBoolean()) Photo("aGVsbG8=") else null,
        starred = rnd.nextBoolean(), ringtone = s(), privacy = Privacy.values()[rnd.nextInt(3)], expiresOn = if (rnd.nextBoolean()) "2027-01-01" else "",
        extras = many { RawProperty("X-OTHER", listOf("A" to "b:c"), "raw\\;value", if (rnd.nextBoolean()) "item1" else "") },
    ).tidy()

    @Test fun completeVcardRoundTripIsExact() = repeat(3000) {
        val c = random()
        if (c.hasContent) assertEquals(listOf(c), VCard.read(VCard.write(listOf(c), complete = true)).contacts)
    }

    @Test fun googleCsvRoundTripKeepsTheDetails() = repeat(1000) {
        val c = random().let { it.copy(notes = it.notes.take(1), departments = it.departments.take(1), nicknames = it.nicknames.take(1), groups = emptyList()) }
        if (!c.hasContent) return@repeat
        val back = ContactsCsv.read(ContactsCsv.writeGoogle(listOf(c))).contacts.single()
        assertEquals(c.name, back.name); assertEquals(c.phones.map { it.value }, back.phones.map { it.value }); assertEquals(c.emails.map { it.value }, back.emails.map { it.value })
        assertEquals(c.addresses.map { it.copy(label = "") }, back.addresses.map { it.copy(label = "") }); assertEquals(c.notes, back.notes); assertEquals(c.starred, back.starred)
        assertEquals(c.dates.map { it.value }, back.dates.map { it.value })
    }

    @Test fun outlookCsvRoundTripKeepsTheDetails() = repeat(1000) {
        val c = random(); val csv = ContactsCsv.writeOutlook(listOf(c)); val all = Csv.parse(csv)[1].joinToString("\n")
        (c.phones + c.emails + c.websites + c.ims + c.dates).forEach { assertTrue("$it", it.value in all) }
        c.addresses.forEach { a -> listOf(a.street, a.extended, a.city, a.country, a.poBox).forEach { assertTrue(it in all) } }
    }

    @Test fun randomBytesNeverCrashTheReaders() = repeat(3000) {
        val b = ByteArray(rnd.nextInt(200)).also(rnd::nextBytes)
        VCard.read("BEGIN:VCARD\nFN:x\n".toByteArray() + b); ContactsCsv.read("Given Name,Birthday\n".toByteArray() + b)
    }

    @Test fun aBookFullOfPhotosOpensQuickly() {
        val photo = java.util.Base64.getEncoder().encodeToString(ByteArray(60_000) { (it * 31 % 251).toByte() })
        val card = VCard.write(listOf(Contact(id = "p", displayName = "Photo", photo = Photo(photo))), complete = true)
        repeat(20) { VCard.read(card) }
        val t = System.nanoTime(); repeat(500) { assertEquals(photo, VCard.read(card).contacts.single().photo!!.base64) }; val ms = (System.nanoTime() - t) / 1_000_000
        println("500 people with photos read in $ms ms"); assertTrue("$ms ms", ms < 6000)
    }
}
