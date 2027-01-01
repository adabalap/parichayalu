package com.adabala.parichayalu

import android.content.ContentProviderOperation
import android.graphics.Bitmap
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.RawContacts
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.adabala.parichayalu.core.*
import com.adabala.parichayalu.data.Vault
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** One person's first day with the app, on a freshly installed copy. Every name is invented. */
@RunWith(AndroidJUnit4::class)
class JourneyTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val app get() = ins.targetContext
    private val m by lazy { ViewModelProvider(rule.activity)[AppModel::class.java] }

    private fun shot(name: String) {
        rule.waitForIdle(); Thread.sleep(900)
        val dir = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }
        ins.uiAutomation.takeScreenshot()?.let { b -> File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    private fun until(what: String, ok: () -> Boolean) { try { rule.waitUntil(60_000) { ok() } } catch (e: Throwable) { shot("failed"); throw AssertionError("Waited for: $what. Notice: ${m.notice?.text}. Stack: ${m.stack.map { it::class.java.simpleName }}. Busy: ${m.busy}. History: ${m.history?.size}. Log: ${com.adabala.parichayalu.data.Trail.read().lines().takeLast(4)}", e) } }
    private fun tap(text: String) { until("\"$text\"") { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        if (m.notice != null && m.notice?.action != text) ui { m.notice = null } // a message at the foot of the screen would catch the tap
        rule.onAllNodesWithText(text)[0].apply { runCatching { performScrollTo() } }.performClick() }
    private fun sees(text: String) = until("\"$text\"") { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** Presses a button on one of Android's own screens. */
    private fun outside(text: String) {
        repeat(60) {
            fun find(n: android.view.accessibility.AccessibilityNodeInfo?): android.view.accessibility.AccessibilityNodeInfo? { if (n == null) return null; if (n.text?.toString().equals(text, true) && n.isEnabled) return n; for (i in 0 until n.childCount) find(n.getChild(i))?.let { return it }; return null }
            var n = find(ins.uiAutomation.rootInActiveWindow); while (n != null && !n.isClickable) n = n.parent
            if (n != null) { n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(1000); return }
            Thread.sleep(500)
        }
        shot("failed"); throw AssertionError("Android never offered: $text")
    }
    private fun ui(block: () -> Unit) { rule.runOnUiThread(block); rule.waitForIdle() }

    private fun addToPhone(name: String, number: String) = app.contentResolver.applyBatch(ContactsContract.AUTHORITY, arrayListOf(
        ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build(),
        ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0).withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, name).build(),
        ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0).withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, number).withValue(Phone.TYPE, Phone.TYPE_MOBILE).build()))

    private fun callerId(number: String): String? = app.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null }

    /** A big, messy phone: several accounts per person, no names, other apps' private rows, broken dates. */
    private fun crowd(count: Int) {
        val ops = ArrayList<ContentProviderOperation>()
        fun raw(type: String?, vararg rows: Pair<String, Map<String, Any?>>) {
            val at = ops.size
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_TYPE, type).withValue(RawContacts.ACCOUNT_NAME, type?.let { "test" }).build()
            rows.forEach { (mime, v) -> ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, at).withValue(Data.MIMETYPE, mime).apply { v.forEach { (k, x) -> withValue(k, x) } }.build() }
            if (ops.size > 200) { app.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops); ops.clear() }
        }
        val name = StructuredName.CONTENT_ITEM_TYPE; val tel = Phone.CONTENT_ITEM_TYPE
        for (i in 0 until count) {
            val n = "+9170000%05d".format(i)
            when (i % 8) {
                0 -> { raw(null, name to mapOf("data1" to "Crowd $i"), tel to mapOf("data1" to n, "data2" to 2)); raw(null, name to mapOf("data1" to "Crowd $i"), tel to mapOf("data1" to n, "data2" to 7), "vnd.android.cursor.item/vnd.com.whatsapp.profile" to mapOf("data1" to "x")) }
                1 -> raw(null, tel to mapOf("data1" to n)) // no name
                2 -> raw(null, name to mapOf("data1" to "Crowd $i")) // no number
                3 -> raw(null, "vnd.android.cursor.item/email_v2" to mapOf("data1" to "crowd$i@example.com")) // only an email
                4 -> raw(null, name to mapOf("data1" to "క్రౌడ్ $i; \"x\" %2F"), tel to mapOf("data1" to n, "data2" to 0, "data3" to "పొలం"), "vnd.android.cursor.item/contact_event" to mapOf("data1" to "not a date", "data2" to 3))
                5 -> raw(null, "vnd.android.cursor.item/organization" to mapOf("data1" to "Company $i"), tel to mapOf("data1" to n, "data2" to 3))
                6 -> raw(null, name to mapOf("data1" to "BEGIN:VCARD $i"), "vnd.android.cursor.item/note" to mapOf("data1" to "END:VCARD\nnext"), tel to mapOf("data1" to "*12${i}#", "data2" to 99))
                else -> raw(null, name to mapOf("data1" to "Crowd $i"), tel to mapOf("data1" to n, "data2" to 2), "vnd.android.cursor.item/postal-address_v2" to mapOf("data1" to "Somewhere, Hyderabad"))
            }
        }
        if (ops.isNotEmpty()) app.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    private val wrong = ArrayList<String>()
    /** One part of the day. If it goes wrong, that is written down, the book is put back as it was, and the day goes on, so one fault can't hide the next. */
    private fun part(name: String, must: Boolean = false, block: () -> Unit) {
        val log = File(File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }, "parts.txt"); val was = m.everyone; val began = System.currentTimeMillis()
        try { block(); log.appendText("ok    $name (${(System.currentTimeMillis() - began) / 1000}s)\n") } catch (e: Throwable) {
            val line = e.stackTrace.firstOrNull { it.fileName == "JourneyTest.kt" && it.methodName.startsWith("firstDay") }?.lineNumber
            wrong += "$name, line $line: ${e.message?.take(600)}"; log.appendText("FAIL  ${wrong.last()}\n"); shot("failed-" + name.substringBefore('.').filter { it.isLetterOrDigit() }.take(20)); if (must) throw e
            runCatching { ui { m.stopAutoBackUp(); m.offered = null; m.home(); m.notice = null; val here = was.map { it.id }.toSet(); m.delete(m.everyone.map { it.id }.filter { it !in here }, "x"); m.saveAll(was.filter { m.person(it.id) != it }, "x"); m.notice = null }; Thread.sleep(2000) }
        }
    }

    private fun ring(number: String): String? = app.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup.CUSTOM_RINGTONE), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    private fun length(uri: String) = android.media.MediaMetadataRetriever().run { setDataSource(app, Uri.parse(uri)); extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong().also { release() } }
    private fun song(name: String) = Uri.fromFile(File(app.cacheDir, name).apply { ins.context.assets.open(name).use { i -> outputStream().use { i.copyTo(it) } } })

    @Test fun firstDay() {
        ui { m.liveIn(Countries.all[0]) } // the emulator's SIM is American, and the people here are not
        part("1. Nothing is read from the phone before the person chooses", must = true) {
        // 1. Nothing is read from the phone before the person chooses
        sees("Your book is empty"); assertFalse(m.allowed(android.Manifest.permission.READ_CONTACTS)); shot("01-first-open"); Thread.sleep(4000); shot("01b-first-open")
        }

        part("2. Add one person by hand", must = true) {
        // 2. Add one person by hand
        tap("Add one person"); sees("Who is it?")
        rule.onNodeWithText("Name").performTextInput("Yadagiri"); rule.onNodeWithText("Number").performTextInput("98480 00077")
        rule.onNodeWithText("What to remember").performScrollTo().performTextInput("Plumber, fixed the terrace line at the Kompally flat")
        shot("02-add"); tap("Save"); sees("Remember"); sees("terrace line"); shot("03-person")
        }

        part("3. Copy from the phone", must = true) {
        // 3. Copy from the phone
        ins.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.READ_CONTACTS); ins.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.WRITE_CONTACTS)
        listOf("లక్ష్మి" to "9848000001", "Ravi Teja" to "9848000002", "Suresh" to "09848000012", "Dr. Prasad" to "04023450000", "Meera Nair" to "9848000005", "Not this one" to "9848000099").forEach { (n, p) -> addToPhone(n, p) }
        ui { m.home(); m.go(Screen.Bring) }; shot("04-bring"); tap("Copy from this phone"); tap("Not this one"); shot("05-pick"); tap("Copy 5 people")
        until("6 people") { m.people.size == 6 && m.busy == null }; assertNull(m.people.firstOrNull { it.label == "Not this one" })
        val suresh = m.people.first { it.label == "Suresh" }; assertEquals("mobile", suresh.phones.single().label)
        ui { m.go(Screen.Pick) }; sees("5 are already in your book"); ui { m.home() }
        }

        part("4. Fill in some lives, as edits would", must = true) {
        // 4. Fill in some lives, as edits would
        val today = LocalDate.now()
        ui {
            fun p(n: String) = m.people.first { it.label == n }
            m.save(p("లక్ష్మి").copy(starred = true, notes = listOf("Mother")))
            m.save(p("Ravi Teja").copy(starred = true, notes = listOf("Neighbour, second floor")))
            m.save(p("Dr. Prasad").copy(starred = true, notes = listOf("Family doctor")))
            m.save(p("Meera Nair").copy(starred = true, notes = listOf("College friend, Chennai")))
            m.save(Contact(id = "anu", name = Name(given = "Anu"), starred = true, phones = listOf(Entry("9848000006", "mobile")), dates = listOf(Entry(today.minusYears(40).toString(), "birthday")), notes = listOf("Allergic to cashews. Moved to Pune in June.")))
            m.save(Contact(id = "s2", name = Name(given = "Suresh", family = "K"), starred = true, phones = listOf(Entry("+91 98480 00012", "mobile")), company = "Acme"))
            m.relate("anu", p("లక్ష్మి").id, "parent")
        }
        until("the edits") { m.people.size == 8 && m.person("anu")?.relations?.size == 1 && m.duplicates.isNotEmpty() }
        ui { m.notice = null }; sees("Anu turns 40 today"); shot("06-home")
        }

        part("5. Find across scripts, and by what you remember") {
        // 5. Find across scripts, and by what you remember
        ui { m.go(Screen.People()) }; shot("07-people")
        rule.onNode(hasSetTextAction()).performTextInput("laxmi"); sees("2 found") // herself, then Anu, who is linked to her
        assertEquals("లక్ష్మి", m.find("laxmi").first().label)
        rule.onNode(hasSetTextAction()).performTextReplacement("plumber kompally"); sees("Yadagiri"); shot("08-search")
        rule.onNode(hasSetTextAction()).performTextReplacement(""); rule.onNodeWithText("Yadagiri").performTouchInput { longClick() }; tap("Dr. Prasad"); sees("2 selected"); shot("08b-select")
        rule.onNodeWithContentDescription("Add to a group").performClick(); rule.onNodeWithText("Find a group, or name a new one").performTextInput("Useful"); tap("Make \u201cUseful\u201d"); shot("150-groups"); tap("Done"); until("a group of two") { m.groups == listOf("Useful") && m.people.count { "Useful" in it.groups } == 2 }
        ui { m.notice = null }; tap("Everyone"); sees("New group"); shot("08d-groups"); tap("Useful"); sees("2 people"); shot("08c-group"); tap("Useful"); tap("Everyone")
        }

        part("5a. A wedding anniversary, for both of them") {
        val day = LocalDate.now(); ui { m.saveAll(listOf(Contact(id = "ram", name = Name(given = "Ram"), phones = listOf(Entry("9848000161", "mobile"))), Contact(id = "sita", name = Name(given = "Sita"), phones = listOf(Entry("9848000162", "mobile")))), "x"); m.relate("ram", "sita", "spouse") }; until("linked") { m.person("ram")?.relations?.size == 1 }
        ui { m.notice = null; m.home(); m.go(Screen.Edit(m.person("ram")!!, false)) }; rule.onNodeWithContentDescription("Choose the anniversary").performScrollTo(); sees("Wedding anniversary"); shot("164-anniversary"); ui { m.keepDraft(null); m.home() }
        val ram = m.person("ram")!!; val wed = ram.copy(dates = listOf(Entry(day.minusYears(10).toString(), "anniversary"))); ui { m.saveEdit(ram, wed) { m.offerCouple(wed, ram) } }; tap("Add for Sita"); until("both have it") { m.person("sita")!!.dates.singleOrNull()?.value == day.minusYears(10).toString() }
        ui { m.notice = null; m.home() }; sees("Ram and Sita's anniversary today, 10 years"); assertEquals("one line for two", 1, m.upcoming.count { it.contact.id in setOf("ram", "sita") }); shot("165-couple")
        assertEquals(setOf("Ram", "Sita"), m.wish("anniversary this month")!!.people.map { it.label }.toSet())
        ui { m.delete(listOf("ram", "sita"), "x"); m.notice = null; m.home() }; until("eight again") { m.people.size == 8 }
        }

        part("5b. No side menu, a group from start to finish, and the tiles") {
        // 5b. No side menu, a group from start to finish, and the tiles
        ui { m.home() }; rule.onAllNodesWithContentDescription("Menu").assertCountEquals(0); rule.onNodeWithContentDescription("Settings").performClick(); until("Settings") { m.stack.last() == Screen.Settings }; ui { m.tab(Screen.Organise) }; shot("40-organise"); tap("Groups"); sees("2 people"); shot("40a-groups"); rule.onNodeWithContentDescription("New group").performClick(); sees("Group name"); shot("40b-new-group"); tap("High school")
        tap("Ravi Teja"); tap("Meera Nair"); shot("41-members"); tap("Save 2"); until("two in the group") { m.people.count { "High school" in it.groups } == 2 }; assertEquals(Screen.People(group = "High school"), m.stack.last())
        ui { m.notice = null }; sees("2 people"); shot("41b-group"); rule.onNodeWithContentDescription("Group options").performClick(); tap("Rename group"); rule.onNodeWithText("Group name").performTextReplacement("School"); tap("Rename"); until("the new name") { m.people.count { "School" in it.groups } == 2 && m.groups == listOf("School", "Useful") }
        sees("2 people"); ui { m.notice = null }; rule.onNodeWithContentDescription("Group options").performClick(); tap("Remove group"); tap("Remove"); until("the group gone") { m.groups == listOf("Useful") }; assertEquals("only the group goes", 8, m.people.size); tap("Undo"); until("the group back") { m.people.count { "School" in it.groups } == 2 }
        // tiles: hold one, drag it two places on, and it stays there
        ui { m.notice = null; m.layOut(3); m.home() }; shot("42c-tiles"); val were = m.close.map { it.id }; val lead = m.close[0].label
        rule.onNodeWithContentDescription(lead).performScrollTo().performTouchInput { down(center); advanceEventTime(900); repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(width * 2.2f / 12, 0f)) }; up() }; until("the tile moved") { m.close[2].id == were[0] }
        assertEquals("the others keep their order", were.drop(1), m.close.map { it.id }.filter { it != were[0] }); assertEquals("a drag is not a tap", listOf<Screen>(Screen.Home), m.stack.toList()); shot("42d-moved")
        rule.onAllNodesWithContentDescription("Choose people for Home").assertCountEquals(0); tap("Choose"); sees("People on Home"); shot("42e-choose"); tap("Yadagiri"); tap("Save 7"); until("seven tiles") { m.close.size == 7 && m.close.last().label == "Yadagiri" }; rule.onNodeWithContentDescription(lead).performScrollTo().performClick(); until("a tap opens them") { m.stack.last() is Screen.Person }
        ui { m.home(); m.layOut(4) }; shot("42f-small"); ui { m.save(m.people.first { it.label == "Yadagiri" }.copy(starred = false)); m.seat(null); m.layOut(3); m.notice = null }; until("six again") { m.close.size == 6 }
        }

        part("val first m close map it id ui m seat listOf first") {
        val first = m.close.map { it.id }; ui { m.seat(listOf(first[2]) + (first - first[2])) }; until("the order given") { m.close.map { it.id } == listOf(first[2]) + (first - first[2]) }
        ui { m.save(m.person(first[1])!!.copy(starred = false)) }; until("their tile is free") { m.close.none { it.id == first[1] } }; ui { m.save(m.person(first[1])!!.copy(starred = true)) }; until("and theirs again") { m.close.last().id == first[1] }
        ui { m.seat(null) }; assertEquals(m.people.filter { it.starred }.map { it.id }, m.close.map { it.id })
        // a phone that had the flower shows tiles now
        app.getSharedPreferences("settings", 0).edit().putInt("across", 0).commit(); assertEquals(3, m.across); ui { m.layOut(3) }
        ui { m.home(); m.go(Screen.Person("anu")) }; sees("Parent"); shot("09-person")
        }

        part("5c. Family is the first tab, and a search still looks at everyone") {
        // 5c. Family is the first tab, and a search still looks at everyone
        ui { m.setMembers("Family", setOf("anu")); m.notice = null; m.home(); m.go(Screen.People()) }; sees("1 person"); shot("44-family"); rule.onNode(hasSetTextAction()).performTextInput("ravi"); sees("Ravi Teja"); ui { m.home() }
        }

        part("5d. Crop: the middle of a wide picture, then its left edge") {
        // 5d. Crop: the middle of a wide picture, then its left edge
        val wide = Bitmap.createBitmap(1600, 800, Bitmap.Config.ARGB_8888).apply { android.graphics.Canvas(this).run { drawColor(android.graphics.Color.rgb(40, 90, 160)); drawRect(0f, 0f, 400f, 800f, android.graphics.Paint().apply { color = android.graphics.Color.rgb(200, 60, 60) }); drawCircle(800f, 330f, 170f, android.graphics.Paint().apply { color = android.graphics.Color.rgb(240, 200, 170) }); drawOval(560f, 520f, 1040f, 1100f, android.graphics.Paint().apply { color = android.graphics.Color.rgb(250, 190, 60) }) } }
        fun at(p: Photo, x: Int, y: Int) = android.util.Base64.decode(p.full()!!.base64, 0).let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }.let { assertEquals(720, it.width); it.getPixel(x, y) }
        assertTrue(android.graphics.Color.blue(at(com.adabala.parichayalu.ui.crop(wide, 1000f, 1f, 0f, 0f), 20, 20)) > 120); assertTrue(android.graphics.Color.red(at(com.adabala.parichayalu.ui.crop(wide, 1000f, 1f, 500f, 0f), 20, 20)) > 150)
        // straightened, it still covers the square; whole, both ends are there; and no colour is no colour
        fun px(t: com.adabala.parichayalu.ui.Touch, x: Int, y: Int): Int = at(com.adabala.parichayalu.ui.crop(wide, 1000f, 1f, 0f, 0f, t), x, y)
        val T = com.adabala.parichayalu.ui.Touch()
        for (x in listOf(3, 716)) for (y in listOf(3, 716)) assertTrue("no blank corner", px(T.copy(tilt = 20f), x, y).let { android.graphics.Color.red(it) < 250 || android.graphics.Color.blue(it) < 200 })
        assertTrue("the left end shows", android.graphics.Color.red(px(T.copy(whole = true), 20, 360)) > 150); assertTrue("and flipped, on the right", android.graphics.Color.red(px(T.copy(whole = true, flip = true), 700, 360)) > 150)
        px(T.copy(colour = -1f), 20, 20).let { assertTrue("grey", kotlin.math.abs(android.graphics.Color.red(it) - android.graphics.Color.blue(it)) < 12) }; assertTrue("lighter", android.graphics.Color.green(px(T.copy(light = 1f), 20, 20)) > android.graphics.Color.green(px(T, 20, 20)) + 20)
        val picture = File(app.cacheDir, "wide.png").also { f -> f.outputStream().use { wide.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        var cropped: Photo? = null; val old = m.person("anu")!!
        ui { m.save(old.copy(photo = com.adabala.parichayalu.ui.crop(wide, 1000f, 1f, 0f, 0f).also { cropped = it })) }; until("a photo") { com.adabala.parichayalu.data.Vault.shared(app).get("anu")?.photo?.full() == cropped }
        ui { m.home(); m.go(Screen.Edit(m.people.first { it.label == "Meera Nair" }, false, Uri.fromFile(picture))) }; until("the crop screen") { rule.onAllNodesWithText("Use photo").fetchSemanticsNodes().isNotEmpty() }; Thread.sleep(1500)
        rule.onNodeWithContentDescription("Photo. Pinch to zoom, drag to move").performTouchInput { pinch(center.copy(x = center.x - 80f), center.copy(x = center.x - 200f), center.copy(x = center.x + 80f), center.copy(x = center.x + 200f)); swipeRight(centerX, centerX + 400f) }; shot("47-crop"); rule.onNodeWithText("Light").performClick(); rule.onNodeWithContentDescription("Light").performTouchInput { swipe(center, center.copy(x = center.x + 160f), 200) }; shot("47b-light"); rule.onNodeWithText("Start again").performClick(); rule.onNodeWithContentDescription("Whole").performClick(); shot("47c-whole"); rule.onNodeWithContentDescription("Whole").performClick(); rule.onNodeWithContentDescription("Flip").performClick(); rule.onNodeWithContentDescription("Flip").performClick(); rule.onNodeWithContentDescription("Photo. Pinch to zoom, drag to move").performTouchInput { pinch(center.copy(x = center.x - 80f), center.copy(x = center.x - 200f), center.copy(x = center.x + 80f), center.copy(x = center.x + 200f)); swipeRight(centerX, centerX + 400f) }; tap("Use photo"); shot("48-cropped"); tap("Save")
        until("Meera's photo") { m.people.first { it.label == "Meera Nair" }.photo != null }; at(m.people.first { it.label == "Meera Nair" }.photo!!, 1, 1); ui { m.save(m.people.first { it.label == "Meera Nair" }.copy(photo = null)) }
        }

        part("5e. Excel: a changed cell comes back after a look, and one undo takes it away") {
        // 5e. Excel: a changed cell comes back after a look, and one undo takes it away
        val sheet = File(app.cacheDir, "s.xlsx"); ui { m.export(Uri.fromFile(sheet), Export.EXCEL) }; until("an Excel file") { sheet.length() > 1000 && m.busy == null }; ui { m.notice = null; m.openFile(Uri.fromFile(sheet)) }; until("nothing changed") { m.notice?.text == "Nothing was changed in that file" }
        val edited = File(app.cacheDir, "e.xlsx"); java.util.zip.ZipFile(sheet).use { z -> java.util.zip.ZipOutputStream(edited.outputStream()).use { o -> z.entries().toList().forEach { e -> o.putNextEntry(java.util.zip.ZipEntry(e.name)); val b = z.getInputStream(e).readBytes(); o.write(if (e.name.endsWith("sheet1.xml")) String(b).replace("98480 00077", "98480 11177").toByteArray() else b); o.closeEntry() } } }
        ui { m.notice = null; m.openFile(Uri.fromFile(edited)) }; sees("Changes from Excel"); sees("98480 11177"); shot("45-excel"); tap("Apply"); until("the new number") { m.people.any { p -> p.phones.any { it.value == "98480 11177" } } }; tap("Undo"); until("the old number") { m.people.any { p -> p.phones.any { it.value == "98480 00077" } } }
        val page = File(app.cacheDir, "o.html"); ui { m.export(Uri.fromFile(page), Export.OPENER) }; until("the page for computers") { page.exists() && page.length() > 5000 && m.busy == null }; ui { m.notice = null }
        }

        part("5f. Fonts") {
        // 5f. Fonts
        ui { m.home(); m.go(Screen.Fonts) }; shot("46-fonts"); for (l in com.adabala.parichayalu.ui.Lettering.entries.drop(1)) { ui { com.adabala.parichayalu.ui.Letters.choose(app, l); m.home() }; if (l.name in setOf("ANEK", "LEXEND")) shot("46-${l.name.lowercase()}") }; ui { com.adabala.parichayalu.ui.Letters.choose(app, com.adabala.parichayalu.ui.Lettering.PHONE) }
        }

        part("5g. One line becomes a person, and a group divides itself") {
        // 5g. One line becomes a person, and a group divides itself
        ins.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS); val earlier = m.people.toList(); ui { m.home(); m.go(Screen.Edit(Contact(), true)) }; rule.onNodeWithText("All in one line").performTextInput("Kiran electrician Miyapur 98480 00088"); sees("98480 00088, Electrician, Miyapur"); shot("60-one-line"); tap("Save")
        until("Kiran") { m.people.any { it.label == "Kiran" && it.jobTitle == "Electrician" && it.area == "Miyapur" && it.groups.isEmpty() } }; shot("61-kiran")
        // a note with a day in it
        tap("Note or reminder"); rule.onNodeWithText("What to remember").performTextInput("Pay for the fan tomorrow"); sees("Remind me tomorrow"); shot("62-note"); tap("Save"); until("the reminder") { m.people.first { it.label == "Kiran" }.followUps.singleOrNull()?.on == LocalDate.now().plusDays(1).toString() }
        until("the morning note is set") { app.getSystemService(android.app.job.JobScheduler::class.java).getPendingJob(2) != null }
        ui { val k = m.people.first { it.label == "Kiran" }; m.save(k.withFollowUps(listOf(FollowUp(LocalDate.now().toString(), "Pay for the fan")))) }; until("due today") { m.insights.any { it is Insight.Due } }; com.adabala.parichayalu.data.Reminder.ring(app); ui { m.home() }; sees("Pay for the fan"); shot("63-insights")
        assertTrue("the morning note shows", app.getSystemService(android.app.NotificationManager::class.java).run { !areNotificationsEnabled() || activeNotifications.any { it.id == 20 } })
        ui { m.saveAll(listOf("Ravi" to "Plumber" to "KPHB", "Yadagiri" to "Plumber" to "Kompally", "Kiran" to "Electrician" to "Miyapur").map { (a, area) -> val p = m.people.first { it.label.startsWith(a.first) }; p.copy(jobTitle = a.second, addresses = listOf(Address(extended = area)), groups = p.groups + "Helpers") }, "x"); m.notice = null }
        ui { m.tab(Screen.People(group = "Helpers")) }; sees("Electrician"); shot("64-helpers"); tap("Work"); shot("64b-work"); rule.onAllNodesWithText("Plumber").onLast().performClick(); sees("Kompally"); shot("65-plumbers"); ui { m.home() }; ui { m.delete(m.people.filter { p -> earlier.none { it.id == p.id } }.map { it.id }, "x"); m.saveAll(earlier, "x"); }
        until("as before") { m.people.size == earlier.size && "Helpers" !in m.groups }; ui { m.notice = null }
        }

        part("6. Join a double, then undo it") {
        // 6. Join a double, then undo it
        ui { m.home(); m.go(Screen.Same) }; tap("Suresh K and Suresh".takeIf { t -> rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty() } ?: "Suresh and Suresh K")
        sees("They're different people"); shot("10-compare"); tap("Join"); until("one fewer") { m.people.size == 7 }
        val one = m.people.single { it.label.startsWith("Suresh") }; assertEquals(1, one.phones.size); assertEquals("Acme", one.company)
        tap("Undo"); until("both back") { m.people.size == 8 }
        }

        part("6b. A messy pile, put right a screen at a time") {
        // 6b. A messy pile, put right a screen at a time
        ui { m.notice = null; m.mark("Before tidying") }; until("the mark") { m.history?.firstOrNull()?.action == "Point: Before tidying" }; val calm = m.people.toList()
        ui { m.saveAll((1..4).map { Contact(id = "x$it", name = Name(given = listOf("Kiran", "Latha", "Vamsi", "Sneha")[it - 1], family = "Infotech"), phones = listOf(Entry("984801110$it", "mobile"))) } + Contact(id = "loud", name = Name(given = "BHASKAR", family = "RAO"), phones = listOf(Entry("+91 98480 22200", "mobile"))) +
            Contact(id = "us", name = Name(given = "Priya", family = "Menon"), phones = listOf(Entry("+1 415 555 0132", "mobile")), notes = listOf("Cousin in San Jose")) + Contact(id = "none", name = Name(given = "Old entry")), "x"); m.notice = null }
        until("the findings") { m.untidy.any { it.word == "Infotech" } && m.untidy.any { it.key == "capitals" } }; ui { m.home() }; sees("to tidy in your contacts"); ui { m.go(Screen.Tidy) }; sees("\"Infotech\" is in 4 names"); shot("90-tidy")
        rule.onAllNodesWithText("Choose")[0].performClick(); sees("What is \"Infotech\"?"); shot("91-word"); tap("Their company"); sees("Check the changes"); tap("Sneha Infotech"); sees("Change 3"); shot("92-preview"); tap("Change 3")
        until("three moved") { m.people.count { it.company == "Infotech" && it.name.family.isEmpty() } == 3 }; tap("Undo"); until("moved back") { m.people.none { it.company == "Infotech" } }
        // the same thing, taught by one edit
        ui { val k = m.person("x1")!!; m.saveEdit(k, k.copy(name = Name(given = "Kiran"), company = "Infotech")) { } }; sees("3 more names have \"Infotech\" in them"); shot("93-lesson"); tap("Fix too"); tap("Change 3"); until("all four") { m.people.count { it.company == "Infotech" } == 4 }; ui { m.notice = null }
        // asked for in plain words
        ui { m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)) }; until("the ears") { m.wish("from other countries")?.people?.size == 1 }
        rule.onNode(hasSetTextAction()).performTextInput("from other countries"); sees("1 person: other countries"); shot("94-wish"); rule.onNode(hasSetTextAction()).performTextReplacement("add everyone at infotech to colleagues"); tap("Add 4 people to Colleagues"); until("the group") { m.people.count { "Colleagues" in it.groups } == 4 }; ui { m.notice = null }
        ui { m.go(Screen.Person("us")) }; sees("there now, US or Canada"); shot("95-abroad"); ui { m.save(m.person("us")!!.withCallBy(Way.SIGNAL)) }; assertEquals("no such app here, so an ordinary call", Way.PHONE, m.wayFor(m.person("us")!!))
        // sort, filter, select everyone who is left, and change them together
        ui { m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)) }; rule.onNodeWithContentDescription("Sort and filter").performClick(); tap("Name"); rule.onNode(hasText("Company") and hasClickAction()).performClick(); tap("Missing details and more"); rule.onNodeWithText("No number", substring = true).performScrollTo().performClick(); sees("Show 1 person"); shot("96-filter"); tap("Show 1 person"); sees("1 person"); shot("97-filtered"); tap("Select all"); sees("1 selected"); tap("Change"); shot("98-change"); tap("Set their area"); rule.onNode(hasSetTextAction() and hasText("Area")).performTextInput("Miyapur"); tap("Next"); sees("Area: Miyapur"); tap("Change 1"); until("the area") { m.person("none")!!.area == "Miyapur" }
        // several into one, choosing what stays
        ui { m.home(); m.notice = null; m.go(Screen.Compare(Duplicate(listOf("x1", "x2"), Match.LIKELY, "You chose them"))) }; sees("Join into one"); shot("99-choose"); tap("Latha"); tap("98480 11101".replace(" ", "")); tap("Join"); until("one") { listOf("x1", "x2").mapNotNull(m::person).singleOrNull()?.label == "Latha" }
        m.people.single { it.label == "Latha" }.let { assertEquals("9848011102", it.phones.single().value); assertEquals(listOf("Kiran"), it.nicknames) }
        // rules: a prefix becomes a group, a field is emptied, and a kept rule meets someone new
        ui { m.notice = null; m.saveAll(listOf("Nagaram HC Mohan", "NAGARAM H.C. Farah", "Nagaram HC-Joel").mapIndexed { i, n -> Contact(id = "n$i", name = Name(given = n), phones = listOf(Entry("+91 98480 3330$i", "mobile")), notes = listOf("Block $i")) }, "x"); m.notice = null; m.home(); m.go(Screen.Rules) }; sees("Ready-made"); shot("100-rules")
        tap("Move words out of names into a group"); rule.onNode(hasSetTextAction() and hasText("Words")).performTextInput("nagaram hc"); sees("3 people would change"); rule.onNode(hasSetTextAction() and hasText("Group name, if it's different")).performTextInput("Nagaram HC"); shot("101-rule")
        ui { m.keepRule(com.adabala.parichayalu.core.Rule.read("if name starts Nagaram HC\nthen move group Nagaram HC", "kept", true)!!) }; tap("Next"); sees("Check the changes"); shot("102-rule-preview"); tap("Change 3"); until("the homes") { m.people.count { "Nagaram HC" in it.groups } == 3 && m.person("n1")!!.label == "Farah" }
        ui { m.notice = null; m.save(Contact(id = "n9", name = Name(given = "Nagaram HC Lina"), phones = listOf(Entry("+91 98480 33309", "mobile")))) }; until("the kept rule") { m.person("n9")?.let { it.label == "Lina" && it.groups == listOf("Nagaram HC") } == true }
        ui { m.notice = null; m.tab(Screen.People(group = "Nagaram HC")) }; rule.onNodeWithContentDescription("Group options").performClick(); tap("Empty a field"); sees("Empty which field?"); shot("103-empty"); rule.onAllNodesWithText("Notes").onLast().performClick(); tap("Change 3"); until("no notes") { m.people.filter { "Nagaram HC" in it.groups }.all { it.notes.isEmpty() } }
        ui { m.runRule(com.adabala.parichayalu.core.Rule.read("if number ends 33309\nthen delete", "d")!!) }; sees("1 selected"); assertNotNull("nothing goes until it's tapped", m.person("n9")); ui { m.dropRule("kept"); m.notice = null; m.home() }

        ui { m.go(Screen.Readers) }; sees("Who can see contacts"); sees("Can read and change them"); shot("120-readers"); ui { m.home() }

        // one number on four colleagues: one question, one answer, and a way back to the desk
        ui { m.notice = null; m.saveAll(listOf("Kulasekar", "Munazeera", "Saravanan", "Satyajit").mapIndexed { i, n -> Contact(id = "q$i", name = Name(given = n), company = "Acme", phones = listOf(Entry("040 2777 0000", "work")) + if (i == 1) listOf(Entry("+91 98480 66601", "mobile")) else emptyList()) }, "x"); m.notice = null; m.go(Screen.Same) }
        sees("4 people have this number"); assertTrue("no pairs for it", m.duplicates.none { d -> d.ids.any { it.startsWith("q") } }); shot("130-shared"); tap("Whose is it?"); sees("An office or reception"); shot("131-whose"); tap("An office or reception"); sees("3 of them have no other number"); shot("132-desk"); tap("Make it one contact")
        until("one desk") { m.people.count { p -> p.phones.any { it.value == "040 2777 0000" } } == 1 && m.people.any { it.label == "Acme reception" } && m.person("q0")!!.relations.singleOrNull()?.type == "office" && m.shared.none { it.value.endsWith("4027770000") } }; tap("Undo"); until("all four again") { m.shared.any { it.people.size == 4 } }
        val four = m.shared.first { it.people.size == 4 }; ui { m.notice = null; m.keepShared(four, "Acme desk") }; until("settled") { m.shared.none { it.people.size == 4 } && m.nameOf("04027770000") == "Acme desk" }; ui { m.notice = null; m.home() }; shot("133-home"); ui { m.delete(m.people.filter { it.id.startsWith("q") }.map { it.id }, "x"); m.notice = null }
        ui { m.go(Screen.Sync) }; sees("Sync now"); ui { m.syncNow() }; until("a sync") { m.synced != null && m.busy == null }; ui { m.notice = null }; shot("134-sync"); ui { m.home() }

        // archived: out of every list, still there to look up, still named, still backed up, and back exactly as they were
        ui { m.notice = null; m.saveAll(listOf("Vasudha" to "z1", "Varun" to "z2").map { (n, id) -> Contact(id = id, name = Name(given = n), company = "Oldco", groups = listOf("Old team"), phones = listOf(Entry(if (id == "z1") "+91 98480 77701" else "+91 98480 77702", "mobile"))) }, "x"); m.notice = null; m.home(); m.go(Screen.Person("z1")) }
        rule.onNodeWithContentDescription("More").performClick(); tap("Archive"); until("archived") { m.archive.map { it.id } == listOf("z1") && m.people.none { it.id == "z1" } }; ui { m.notice = null }
        assertTrue("others stay", "Old team" in m.groups); assertFalse("no such group in the lists", m.groups.any { it == "Archived" }); assertTrue(m.find("Vasudha").isEmpty()); until("still named") { m.who("+919848077701")?.id == "z1" }
        ui { m.tab(Screen.People(group = "Old team")) }; sees("Varun"); rule.onAllNodesWithText("Vasudha").assertCountEquals(0); rule.onNode(hasSetTextAction()).performTextInput("Vasudha"); sees("1 more in your archive"); shot("140-search"); tap("1 more in your archive"); sees("Vasudha"); shot("141-archive")
        ui { m.browse.query = "" }; tap("Vasudha"); sees("Archived. Kept for reference only."); shot("142-archived-person"); rule.onAllNodesWithText("Restore").onFirst().performClick(); until("back where she was") { m.people.any { it.id == "z1" && it.groups == listOf("Old team") } && m.archive.isEmpty() }
        // someone already in a group called Archived needs nothing done
        ui { m.notice = null; m.save(m.person("z2")!!.let { it.copy(groups = it.groups + "archive") }, "x") }; until("archived by group") { m.archive.map { it.id } == listOf("z2") }; ui { m.delete(listOf("z1", "z2"), "x"); m.notice = null; m.home() }

        // WhatsApp's own marks: who uses it, and who it knows that we don't
        ins.uiAutomation.adoptShellPermissionIdentity(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.WRITE_CONTACTS)
        val rc = android.provider.ContactsContract.RawContacts.CONTENT_URI; val dc = android.provider.ContactsContract.Data.CONTENT_URI
        val raws = listOf("Wa Friend" to "919848099001", "Meera Wa" to "919848000005").map { (n, d) -> val id = android.content.ContentUris.parseId(app.contentResolver.insert(rc, android.content.ContentValues().apply { put("account_name", "WhatsApp"); put("account_type", "com.whatsapp") })!!)
            fun row(type: String, a: String) = app.contentResolver.insert(dc, android.content.ContentValues().apply { put("raw_contact_id", id); put("mimetype", type); put("data1", a) })
            row("vnd.android.cursor.item/name", n); row("vnd.android.cursor.item/phone_v2", "+$d"); row("vnd.android.cursor.item/vnd.com.whatsapp.profile", "$d@s.whatsapp.net"); id }
        ins.uiAutomation.dropShellPermissionIdentity()
        ui { m.syncNow() }; until("read") { m.onWhatsApp?.contains("+919848099001") == true && m.busy == null }; ui { m.settle(m.arrivals, false); m.syncNow() }; until("someone to bring") { m.whatsAppOnly.any { it.name == "Wa Friend" } && m.busy == null }
        ui { m.notice = null; m.go(Screen.Sync) }; sees("On WhatsApp, but not in your book: Wa Friend"); shot("143-whatsapp"); ui { m.home() }
        ins.uiAutomation.adoptShellPermissionIdentity(android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.WRITE_CONTACTS); raws.forEach { app.contentResolver.delete(android.content.ContentUris.withAppendedId(rc, it).buildUpon().appendQueryParameter("caller_is_syncadapter", "true").build(), null, null) }; ins.uiAutomation.dropShellPermissionIdentity()

        // Home: something said in passing becomes a reminder that rings
        ui { m.notice = null; m.saveAll(listOf(Contact(id = "mom", name = Name(given = "Amma"), phones = listOf(Entry("+91 98480 44401", "mobile"))), Contact(id = "rv", name = Name(given = "Mahesh", family = "Rao"), phones = listOf(Entry("+91 98480 44402", "mobile")))), "x"); m.notice = null; m.home() }; until("Amma") { m.person("mom") != null }
        fun say(words: String) { rule.onNodeWithContentDescription("Tell or ask").performScrollTo().performTextInput(words); rule.onNodeWithContentDescription("Remember this").performClick() }
        say("call mom in 15 mins"); until("a reminder for Amma") { m.person("mom")!!.followUps.singleOrNull()?.let { it.what == "call mom" && it.moment()!!.isAfter(java.time.LocalDateTime.now().plusMinutes(13)) } == true }; sees("Amma, today at"); ui { m.notice = null }
        say("call Mahesh tomorrow"); sees("Mahesh, tomorrow"); ui { m.notice = null }; shot("121-brief")
        val soon = java.time.LocalDateTime.now().plusMinutes(1).withSecond(0).withNano(0); ui { val a = m.person("mom")!!; m.save(a.withFollowUps(listOf(FollowUp(soon.toLocalDate().toString(), "Call mom", soon.toLocalTime().toString().take(5))))) }
        val bells = app.getSystemService(android.app.NotificationManager::class.java); if (bells.areNotificationsEnabled()) { val till = System.currentTimeMillis() + 100_000; while (bells.activeNotifications.none { it.id == 6 } && System.currentTimeMillis() < till) Thread.sleep(1000)
            val bell = bells.activeNotifications.firstOrNull { it.id == 6 }; assertNotNull("the reminder rang", bell); assertEquals("Call mom", bell!!.notification.extras.getString("android.title")); shot("122-rings"); bell.notification.actions.first { it.title == "Done" }.actionIntent.send(); until("done from the notice") { m.person("mom")!!.followUps.isEmpty() } }
        // a message, and callers the network named
        ui { m.notice = null; m.go(Screen.Person("rv")) }; rule.onNodeWithContentDescription("Message").performClick(); sees("Message to Mahesh"); rule.onNode(hasSetTextAction() and hasText("Message")).performTextInput("Coming at 7"); sees("SMS"); shot("123-message"); repeat(2) { ins.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); Thread.sleep(900) }; ui { m.home() }
        com.adabala.parichayalu.data.Callers.keep(app, "+918067337200", "Airtel Warning: SPAM Rahul Loans"); com.adabala.parichayalu.data.Callers.keep(app, "+914027001122", "SAI ELECTRICALS"); assertFalse("callers are sealed", app.getSharedPreferences("callers", 0).all.values.any { "Rahul" in it.toString() })
        fun ago(minutes: Int, number: String, type: Int, secs: Int) = app.contentResolver.insert(android.provider.CallLog.Calls.CONTENT_URI, android.content.ContentValues().apply { put("number", number); put("date", System.currentTimeMillis() - minutes * 60_000L); put("type", type); put("duration", secs); put("new", if (type == 3) 1 else 0) })
        ins.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.READ_CALL_LOG); ins.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.WRITE_CALL_LOG)
        ago(4, "+918067337200", 3, 0); ago(9, "+914027001122", 1, 64); ago(15, "+919848044402", 2, 200); ago(30, "+919848044401", 3, 0); ago(40, "+919848044402", 5, 0)
        ui { m.tab(Screen.Calls) }; sees("Spam: Rahul Loans"); sees("SAI ELECTRICALS"); shot("124-calls"); rule.onAllNodesWithText("SAI ELECTRICALS")[0].performClick(); until("a name to save") { (m.stack.last() as? Screen.Edit)?.contact?.name?.given == "SAI ELECTRICALS" }; ui { m.home() }
        com.adabala.parichayalu.calls.Missed.show(app); if (bells.areNotificationsEnabled()) { val by = System.currentTimeMillis() + 10_000; while (bells.activeNotifications.none { it.id == 7 } && System.currentTimeMillis() < by) Thread.sleep(200); val b = bells.activeNotifications.firstOrNull { it.id == 7 }; assertNotNull("missed calls are shown", b); assertEquals("the number on the icon", 2, b!!.notification.number); bells.cancel(7) }
        app.contentResolver.delete(android.provider.CallLog.Calls.CONTENT_URI, "number in ('+918067337200','+914027001122','+919848044402','+919848044401')", null); ui { m.loadCalls() }

        // Medha, played by a small server on this phone's own address
        val heard = java.util.Collections.synchronizedList(ArrayList<String>()); val server = java.net.ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"))
        Thread { while (!server.isClosed) try { server.accept().use { s ->
            val input = s.getInputStream(); val head = StringBuilder(); while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
            val size = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0; val raw = ByteArray(size); var at = 0; while (at < size) at += input.read(raw, at, size - at); val body = String(raw)
            val path = head.split(' ')[1]; val allowed = "Bearer right-key" in head; if (path == "/health" && "Bearer" in head) heard += "KEY LEAKED"
            val (code, out) = when {
                path == "/health" -> 200 to "{\"status\":\"ok\",\"modelLoaded\":true}"; !allowed -> 401 to "{\"error\":\"no\"}"; path == "/v1/models" -> 200 to "{\"data\":[]}"
                else -> { heard += body; val msgs = org.json.JSONObject(body).getJSONArray("messages"); val sys = msgs.getJSONObject(0).getString("content"); val user = msgs.getJSONObject(1).getString("content")
                    val say = when { "turn a question about an address book" in sys -> if ("leaking tap" in user) "WORK: Plumber\nAREA: Kompally\nCOMPANY: Nasa" else if ("Pluto" in user) "WORK: Plumber\nAREA: Pluto" else "NOTES: repair, leak, roof, terrace, drill"; "pasted about one person" in sys && "Not placed yet" in user -> "AREA: Jubilee Hills"; "pasted about one person" in sys -> "NAME: Kavitha Rao\nWORK: cardiologist\nCOMPANY: Apollo\nBIRTHDAY: 5 Jan\nGROUP: Useful\nNOTE: very rich"; "search a personal" in sys -> "PEOPLE: " + (Regex("(\\d+)\\. Yadagiri").find(user)?.groupValues?.get(1) ?: "none") + "\nANSWER: Yadagiri fixed the terrace line."; "write one rule" in sys -> "if group is Useful\nthen clear note"; "read a note" in sys -> "COMPANY: Amex\nAREA: Paris\nTODO: Send the caterer's number"; "what kind of word" in sys -> "GROUP"; "You turn one spoken line" in sys -> "WHO: Mahesh\nWHAT: ring Mahesh\nWHEN: tomorrow at 2 pm"; "Before a call" in sys -> "Mahesh lent you money, and you still have his drill."; "You are Medha" in sys -> "Mahesh is waiting for a call tomorrow."; "You read notes from" in sys -> (Regex("(\\d+)\\. Mahesh").find(user)?.groupValues?.get(1)?.let { "$it: return his drill" } ?: "none"); else -> "Happy birthday! Hope the day is lovely." }
                    Thread.sleep(700); 200 to org.json.JSONObject().put("choices", org.json.JSONArray().put(org.json.JSONObject().put("message", org.json.JSONObject().put("role", "assistant").put("content", "<think>hm</think>" + say)))).toString() } }
            val b = out.toByteArray(); s.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
        } } catch (_: Exception) { } }.start()
        ui { m.save(m.person("rv")!!.let { it.copy(notes = listOf("Lent me money. Return his drill")) }); m.letMedhaSee(false); m.go(Screen.Medha) }; sees("Not connected"); shot("110-medha"); ui { m.connectMedha(server.localPort, "wrong") }; sees("Medha didn't accept the key"); ui { m.connectMedha(server.localPort, "right-key") }; sees("Connected"); shot("111-connected")
        assertFalse("the key is not kept in the open", app.getSharedPreferences("medha", 0).all.values.any { "right-key" in it.toString() })
        ui { m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)) }; rule.onNode(hasSetTextAction()).performTextInput("who repaired that leak on our roof"); tap("Ask Medha"); sees("Yadagiri fixed the terrace line."); sees("From your notes"); sees("Yadagiri"); shot("112-answer"); assertFalse("numbers stay home", heard.any { "98480" in it })
        // a question becomes parts, shown so that any of them can be left out. Medha gets the words and the lists, not the people
        val calm0 = heard.size; rule.onNode(hasSetTextAction()).performTextReplacement("somebody who can stop a leaking tap in Kompally"); tap("Ask Medha"); sees("Work: Plumber"); sees("Area: Kompally"); rule.onAllNodesWithText("Nasa", substring = true).assertCountEquals(0); sees("Yadagiri"); shot("166-parts"); assertEquals("one look is enough", 1, heard.size - calm0); assertFalse("no names go out", heard.last().contains("Yadagiri"))
        rule.onNode(hasSetTextAction()).performTextReplacement("somebody who can mend pipes out on Pluto"); rule.onNode(hasSetTextAction()).performImeAction(); sees("Your book has no Pluto"); shot("167-unknown"); rule.onNodeWithContentDescription("Leave out Area: Pluto").performClick(); until("Pluto left out") { m.browse.answer?.second?.missing?.isEmpty() == true }; sees("Yadagiri"); assertEquals("the book does that alone", 2, heard.size - calm0)
        rule.onNode(hasSetTextAction()).performTextReplacement("who repaired that leak on our roof")
        ui { m.letMedhaSee(true); m.home() }; sees("Mahesh is waiting for a call tomorrow."); until("something found in a note") { m.ideas.any { it.id == "rv" && it.what == "Return his drill" } }; shot("125-medha-brief"); say("ring Mahesh once lunch is over"); until("a time for after lunch") { m.person("rv")!!.followUps.any { it.what == "ring Mahesh" && it.at == "14:00" } }; ui { m.notice = null; m.go(Screen.Person("rv")) }; tap("Catch me up"); sees("you still have his drill"); shot("126-recall"); ui { m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)); m.browse.query = "whose number has 44402 in it now"; m.askMedha(m.browse) }; until("the whole book is there to read") { heard.any { "98480 44402" in it } }; until("an end to thinking") { !m.thinking }; ui { m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)) }
        rule.onNode(hasSetTextAction()).performTextReplacement("empty the notes of all the Useful ones please"); tap("Write the rule"); sees("People whose"); sees("Notes"); shot("113-written"); ui { m.home() }
        ui { m.go(Screen.Person("us", noting = true)) }; rule.onNodeWithText("What to remember").performTextInput("She moved to Amex. Send the caterer's number on Tuesday"); tap("Pull out the details with Medha"); sees("Company: Amex"); assertTrue(rule.onAllNodesWithText("Send the caterer's number", substring = true).fetchSemanticsNodes().size > 1); rule.onAllNodesWithText("Area: Paris").assertCountEquals(0); shot("114-note"); tap("Save"); until("the details") { m.person("us")!!.let { it.company == "Amex" && it.followUps.size == 1 && it.notes.last().startsWith("She moved") } }
        // one line about someone new: the rules at once, then Medha for what they had to guess
        val hard = "Kavitha Rao cardiologist Apollo Jubilee Hills birthday 5 Jan 98480 00123"; ui { m.notice = null; m.home(); m.go(Screen.Edit(Contact(), true)) }; val asked = heard.size
        rule.onNodeWithText("All in one line").performTextInput(hard); sees("Medha is reading it"); shot("116-reading"); sees("Medha placed: Name, Work, Company, Area"); shot("117-placed"); assertEquals("a second look for what was left", 2, heard.size - asked); assertTrue("digits stay with the rules", heard.drop(asked).none { "00123" in it }); rule.onAllNodesWithText("very rich", substring = true).assertCountEquals(0)
        tap("Undo"); rule.onAllNodesWithText("Apollo").assertCountEquals(0); Thread.sleep(500); ui { m.keepDraft(null); m.home(); m.go(Screen.Edit(Contact(), true, line = hard)) }; sees("Medha placed"); tap("Add to Useful?"); shot("118-suggested"); tap("Save")
        until("Kavitha, all in place") { m.people.any { p -> p.name.family == "Rao" && p.name.given == "Kavitha" && p.jobTitle == "cardiologist" && p.company == "Apollo" && p.area == "Jubilee Hills" && p.dates.any { it.value == "--01-05" } && p.phones.single().value == "98480 00123" && "Useful" in p.groups } }
        ui { assertFalse("nothing to guess, so Medha rests", m.worthAsking("Ravi Kumar 98480 00124")); assertTrue(m.worthAsking(hard)) }; shot("119-saved")
        ui { m.home(); m.notice = null }; server.close(); ui { m.checkMedha() }; until("away") { m.medhaState == com.adabala.parichayalu.data.MedhaState.AWAY }; assertFalse("the key only goes where it should", "KEY LEAKED" in heard); ui { m.forgetMedha() }
        // and nowhere but this phone
        for (far in listOf("http://10.0.2.2/", "http://example.com/", "https://example.com/", "https://www.google.com/")) assertThrows(far, java.io.IOException::class.java) { (java.net.URL(far).openConnection() as java.net.HttpURLConnection).run { connectTimeout = 5000; readTimeout = 5000; responseCode } }

        // and the whole book back to where it was
        ui { m.home(); m.notice = null; m.go(Screen.History) }; until("the history") { m.history?.any { it.action == "Point: Before tidying" } == true }; rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Before tidying")); sees("Before tidying"); shot("99b-history"); val mark = m.history!!.first { it.action == "Point: Before tidying" }.id
        ui { m.goBack(mark) }; until("as it was") { m.people.map { it.id }.toSet() == calm.map { it.id }.toSet() && calm.all { m.person(it.id) == it } }; ui { m.dropGroup("Colleagues"); m.dropGroup("Nagaram HC"); m.notice = null; m.home() }
        // faults found in review stay fixed. A photo in the history comes back whole
        val face = com.adabala.parichayalu.core.Photo(android.util.Base64.encodeToString(ByteArray(30_000) { (it * 7).toByte() }, android.util.Base64.NO_WRAP)); val pic = Contact(id = "pic", name = Name(given = "Zed"), phones = listOf(Entry("9848055001", "mobile")), photo = face)
        ui { m.save(pic); m.save(pic.copy(notes = listOf("One"))); m.delete(listOf("pic"), "Zed deleted") }; until("nobody") { m.person("pic") == null && m.notice?.action == "Undo" }; ui { m.notice!!.run() }; until("the photo back") { m.person("pic")?.photo?.full() == face && m.person("pic")!!.notes == listOf("One") }
        ui { m.loadHistory() }; until("a light history") { m.history!!.first().let { it.action == "Edited" && it.names == listOf("Zed") && it.count == 1 } }
        // a rule follows its group's new name, and a group can't be given the archive's name
        ui { m.saveAll(listOf(m.person("pic")!!.copy(groups = listOf("Zoo"))), "x"); m.keepRule(com.adabala.parichayalu.core.Rule("zr", listOf(com.adabala.parichayalu.core.Test(com.adabala.parichayalu.core.Field.GROUP, com.adabala.parichayalu.core.How.IS, "Zoo")), listOf(com.adabala.parichayalu.core.Step(com.adabala.parichayalu.core.Do.CAPITALS)))); m.renameGroup("Zoo", "Archived"); m.renameGroup("Zoo", "Park") }
        assertEquals("Park", m.rules.first { it.id == "zr" }.tests[0].text); assertEquals(listOf("Park"), m.person("pic")!!.groups); ui { m.dropRule("zr") }
        // Done, pressed while the app is closed, reaches the book itself
        val plan = com.adabala.parichayalu.core.FollowUp(java.time.LocalDate.now().toString(), "Water the plants", "23:59"); ui { m.save(m.person("pic")!!.withFollowUps(listOf(plan)), "kept") }; until("kept") { m.notice?.text == "kept" }
        val alarm = com.adabala.parichayalu.data.Alarm; val live = alarm.onDone; alarm.onDone = null; alarm.done(app, alarm.key(m.person("pic")!!, plan)); alarm.onDone = live
        assertTrue("taken off the book", com.adabala.parichayalu.data.Vault.shared(app).get("pic")!!.followUps.isEmpty()); assertTrue(alarm.finished(app).isEmpty())
        // someone joined into another is still found from their old shortcut, and another app can't make a call through it
        ui { m.save(Contact(id = "pic2", name = Name(given = "Zed"), phones = listOf(Entry("9848055001", "mobile")), company = "Acme")) }; until("a double") { m.duplicates.any { it.ids.toSet() == setOf("pic", "pic2") } }
        ui { m.mergeCertain() }; until("one Zed") { m.everyone.count { it.name.given == "Zed" } == 1 }; val stays = m.everyone.single { it.name.given == "Zed" }.id
        ui { m.handle(android.content.Intent(com.adabala.parichayalu.data.HomeScreen.OPEN).putExtra("id", if (stays == "pic") "pic2" else "pic").putExtra("call", "a guess")) }; until("their page") { (m.stack.last() as? Screen.Person)?.id == stays }; assertTrue(com.adabala.parichayalu.calls.Hub.talks.isEmpty())
        // an edit cut short by something else waits on Home, and is on the phone in case Android closes the app
        val before = m.person(stays)!!; ui { m.home(); m.notice = null; m.go(Screen.Edit(before, isNew = false)) }; sees("What to remember"); rule.onNodeWithText("Family name").performTextReplacement("Zimmer"); until("the edit is kept") { m.draft?.now?.name?.family == "Zimmer" }
        Thread.sleep(1500); val kept = com.adabala.parichayalu.data.Drafts(app).read()!!; assertEquals(before, kept.was); assertEquals("Zimmer", kept.now.name.family); assertFalse(kept.isNew); ui { m.home() }
        sees("You didn't finish editing Zed Zimmer"); shot("134-unfinished"); tap("Continue"); sees("Zimmer"); tap("Save"); until("saved") { m.person(stays)!!.name.family == "Zimmer" }; until("no draft") { m.draft == null && com.adabala.parichayalu.data.Drafts(app).read() == null }
        ui { m.home(); m.goBack(mark) }; until("as it was again") { m.people.map { it.id }.toSet() == calm.map { it.id }.toSet() }; ui { m.notice = null }
        // someone WhatsApp knows: the row it leaves is what starts the call
        val known = app.contentResolver.applyBatch(ContactsContract.AUTHORITY, arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0).withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, "+919848000777").withValue(Phone.TYPE, Phone.TYPE_MOBILE).build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0).withValue(Data.MIMETYPE, "vnd.android.cursor.item/vnd.com.whatsapp.voip.call").withValue(Data.DATA1, "919848000777@s.whatsapp.net").withValue(Data.DATA3, "Voice call +91 98480 00777").build()))
        com.adabala.parichayalu.calls.Ways.direct(app, Way.WHATSAPP, "+919848000777")!!.let { assertEquals("com.whatsapp", it.`package`); assertEquals("vnd.android.cursor.item/vnd.com.whatsapp.voip.call", it.type) }; assertNull(com.adabala.parichayalu.calls.Ways.direct(app, Way.WHATSAPP, "+919848000001")); app.contentResolver.delete(known[0].uri!!, null, null)
        }

        part("7. Caller ID: off, on, private, off again") {
        // 7. Caller ID: off, on, private, off again
        assertNull(callerId("+919848000006")); ui { m.home(); m.go(Screen.Settings) }; tap("Share names with other apps"); tap("Share")
        until("caller ID") { callerId("+919848000006") == "Anu" }; assertEquals("Yadagiri", callerId("+91 98480 00077")); ui { m.notice = null }; shot("11-settings")
        }

        part("7b. Ringtones: a cut song for one person, a whole one for a group, and back to t") {
        // 7b. Ringtones: a cut song for one person, a whole one for a group, and back to the usual one
        val yad = m.people.first { it.label == "Yadagiri" }; assertNull(ring("+919848000077"))
        for (f in listOf("tone.mp3", "tone.m4a")) {
            ui { m.home(); m.go(Screen.Person(yad.id)); m.go(Screen.Clip(song(f), Whose.Person(yad.id))) }; sees("Starts at 0:00"); if (f == "tone.mp3") shot("70-clip")
            val before = ring("+919848000077"); val s = com.adabala.parichayalu.data.Ringer(app).look(song(f)); assertTrue(f, s.canCut); ui { m.clip(song(f), s, 15_000, Whose.Person(yad.id)) }
            until("$f rings for Yadagiri") { m.busy == null && ring("+919848000077").let { it != null && it != before } }; val got = length(ring("+919848000077")!!); assertTrue("$f is $got long", got in 38_000..42_000); assertEquals(Screen.Person(yad.id), m.stack.last())
        }
        ui { m.notice = null }; rule.onNodeWithText("Change").performScrollTo(); shot("71-person-tone"); rule.onNodeWithText("Change").performClick(); sees("A song or recording"); shot("72-tone-sheet"); tap("Remove, and use the usual one"); until("the usual one") { ring("+919848000077") == null }
        val whole = com.adabala.parichayalu.data.Ringer(app).look(song("tone.m4a")); ui { m.home(); m.clip(song("tone.m4a"), whole, 0, Whose.Group("Useful")) }; until("a group tone") { m.busy == null && ring("+919848000077") != null && ring("+914023450000") != null }; assertNull("nobody outside the group", ring("9848000005"))
        ui { m.renameGroup("Useful", "Helpful") }; until("the new name") { m.groups.contains("Helpful") }; assertEquals("the tone follows the name", "tone", m.tones.of(m.person(yad.id)!!)?.first?.title); ui { m.renameGroup("Helpful", "Useful") }; until("the old name") { m.groups.contains("Useful") }
        // Ravi already has a ringtone set in the phone's own contacts app
        val his = app.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, "9848000002"), arrayOf(PhoneLookup.CONTACT_ID), null, null, null)!!.use { it.moveToFirst(); it.getLong(0) }
        fun his(uri: String?) = app.contentResolver.update(android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, his), android.content.ContentValues().apply { put(ContactsContract.Contacts.CUSTOM_RINGTONE, uri) }, null, null)
        his("content://settings/system/ringtone"); val r = m.people.first { it.label == "Ravi Teja" }; ui { m.setTone(Whose.Person(r.id), m.tones.groups["Useful"]) }; until("ours on Ravi") { ring("9848000002") == m.tones.groups["Useful"]!!.uri }
        ui { m.shareNames(false) }; until("sharing off puts his own back") { ring("9848000002") == "content://settings/system/ringtone" }; his(null); ui { m.setTone(Whose.Person(r.id), null); m.shareNames(true) }; until("sharing again") { callerId("+919848000006") == "Anu" && ring("+919848000077") != null && m.busy == null }
        ui { m.setTone(Whose.Group("Useful"), null) }; until("silence again") { ring("+919848000077") == null && ring("+914023450000") == null }; ui { m.notice = null }
        }

        part("7c. A ringtone that would not be heard says so, and one chosen twice finds later cards") {
        // 7c. A ringtone that would not be heard says so, and one chosen twice finds later cards
        val t = com.adabala.parichayalu.core.Tone("content://settings/system/ringtone", "Bell")
        fun one(id: String, name: String, n: String) = Contact(id = id, name = Name(given = name), phones = listOf(Entry(n, "mobile")))
        ui { m.save(one("t1", "Twinone", "9848066001")); m.save(one("t2", "Othertwo", "9848066001")); m.save(one("t3", "Latecomer", "9848066003")) }; until("on the phone") { callerId("+919848066001") != null && callerId("+919848066003") == "Latecomer" && m.busy == null }
        // another app adds the same number under its own name after we have shared ours
        addToPhone("Aaa Late Card", "9848066003"); ui { m.setTone(Whose.Person("t3"), t) }; until("set for Latecomer") { m.notice?.text?.startsWith("Bell is set") == true }
        assertEquals("the late card is joined", "Bell is set", m.notice!!.text); assertEquals(t.uri, ring("+919848066003")); assertNull(m.unheard(m.person("t3")!!, t)); ui { m.notice = null }
        // two people with one number: Android finds only one of them
        val silent = listOf("t1", "t2").filter { id -> ui { m.setTone(Whose.Person(id), t) }; until("set for $id") { m.notice?.text?.startsWith("Bell is set") == true }; val said = m.notice!!.text; ui { m.notice = null }
            val rings = ring("+919848066001") == t.uri; assertEquals("$id: $said", rings, said == "Bell is set"); ui { m.setTone(Whose.Person(id), null) }; until("off again") { ring("+919848066001").isNullOrEmpty() }; !rings }
        assertEquals("one of the two", 1, silent.size); ui { m.setTone(Whose.Person(silent[0]), t); m.go(Screen.Person(silent[0])) }; until("set") { m.notice != null }; ui { m.notice = null }
        val reason = "It won't ring. ${m.unheard(m.person(silent[0])!!, t)}"; until("the page says why") { rule.onAllNodesWithContentDescription(reason).fetchSemanticsNodes().isNotEmpty() }; rule.onNodeWithContentDescription(reason).performScrollTo(); shot("160-wont-ring")
        assertTrue(reason, "has the same number" in reason)
        // the phone's own list of sounds, answered as it answers, and by a tap that changes nothing
        fun picks(code: Int, uri: Uri?) = ins.addMonitor(android.content.IntentFilter(android.media.RingtoneManager.ACTION_RINGTONE_PICKER), android.app.Instrumentation.ActivityResult(code, android.content.Intent().putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI, uri)), true)
        val other = Uri.parse("content://media/internal/audio/media/7?title=Bells&canonical=1"); ui { m.home(); m.go(Screen.Person("t3")) }
        for ((code, uri) in listOf(android.app.Activity.RESULT_OK to other, android.app.Activity.RESULT_CANCELED to null)) {
            val asked = picks(code, uri); rule.onNodeWithText("Change").performScrollTo().performClick(); tap("Phone's sounds"); until("the phone's list was asked") { asked.hits == 1 }; ins.removeMonitor(asked)
            until("the sound chosen rings") { ring("+919848066003") == other.toString() && m.choosingFor == null && m.busy == null }; ui { m.notice = null }
        }
        // the answer of another app still counts when this one was closed meanwhile
        ui { m.choosingFor = Whose.Person("t3"); m.soundChosen(null) }; until("the usual one") { ring("+919848066003").isNullOrEmpty() && m.toneOf(Whose.Person("t3")) == null }; assertNull(m.choosingFor)
        ui { m.choosingFor = Whose.Group("Useful"); m.songChosen(song("tone.mp3")) }; until("the clip") { m.stack.last() is Screen.Clip }; assertEquals(Whose.Group("Useful"), (m.stack.last() as Screen.Clip).whose)
        app.contentResolver.delete(ContactsContract.RawContacts.CONTENT_URI, "display_name = 'Aaa Late Card'", null); ui { m.home(); m.setTone(Whose.Person(silent[0]), null); m.delete(listOf("t1", "t2", "t3"), "gone") }; until("they left") { callerId("+919848066001") == null && callerId("+919848066003") == null && m.busy == null }; ui { m.notice = null }
        }

        part("no part of a name is hidden in Edit, and every filled field has a minus") {
        // no part of a name is hidden in Edit, and every filled field has a minus
        val doctor = Contact(id = "doc", name = Name("Dr", "Dr Arjun Rao Garu", "Arjun", "Varma"), phones = listOf(Entry("9848066001", "mobile"), Entry("9848066002", "work")), company = "Acme"); ui { m.save(doctor, "saved") }; until("saved twice over") { m.person("doc")?.label == "Dr Dr Arjun Rao Garu Arjun Varma" && m.notice?.text == "saved" }
        fun minus(name: String) { rule.onAllNodesWithContentDescription("Remove $name").onFirst().performScrollTo().performClick(); rule.waitForIdle() }
        ui { m.notice = null; m.go(Screen.Edit(m.person("doc")!!, isNew = false)) }; sees("Middle name"); sees("Title"); shot("150-name-parts"); minus("title"); minus("middle name"); until("as it will look") { rule.onAllNodesWithText("Dr Arjun Rao Garu Varma").fetchSemanticsNodes().isNotEmpty() }; shot("151-name-clean")
        minus("number"); minus("company"); shot("152-minus"); tap("Save"); until("only what was left") { m.person("doc")!!.let { it.label == "Dr Arjun Rao Garu Varma" && it.name == Name(given = "Dr Arjun Rao Garu", family = "Varma") && it.company.isEmpty() && it.phones.map { p -> p.value } == listOf("9848066002") } }
        ui { m.save(doctor.copy(company = ""), "again") }; until("found by Tidy") { m.untidy.any { it.key == "twice" } }; ui { m.home(); m.delete(listOf("doc"), "gone") }; until("gone") { m.person("doc") == null && m.notice?.text == "gone" }; ui { m.notice = null }
        }

        part("the book leads. Another app has him under an old name, on cards of its own") {
        // the book leads. Another app has him under an old name, on cards of its own
        addToPhone("Acme: Arjun", "+919848077001"); addToPhone("Acme: Arjun (2)", "98480 77001"); assertTrue(callerId("+919848077001")!!.startsWith("Acme"))
        ui { m.save(Contact(id = "arj", name = Name(given = "Arjun", family = "Varma"), phones = listOf(Entry("9848077001", "mobile"), Entry("9848077002", "mobile"))), "saved") }
        until("our name is the one the phone shows") { callerId("+919848077001") == "Arjun Varma" && m.busy == null }
        fun cards() = app.contentResolver.query(ContactsContract.RawContacts.CONTENT_URI, arrayOf("display_name", "contact_id"), "deleted = 0 AND (display_name LIKE '%Arjun%')", null, null)!!.use { val l = ArrayList<Pair<String, Long>>(); while (it.moveToNext()) l += it.getString(0) to it.getLong(1); l }
        assertEquals("one person on the phone, and the other cards untouched", 1, cards().map { it.second }.distinct().size); assertEquals(2, cards().count { it.first.startsWith("Acme") })
        ui { m.go(Screen.Sync); m.syncNow() }; until("synced") { m.busy == null && m.accounts.isNotEmpty() }; ui { m.notice = null }; val here = m.accounts.single { it.title == "This phone" }; assertTrue(here.takesChanges)
        rule.onNodeWithText("This phone").performScrollTo(); shot("140-accounts"); tap("This phone"); sees("Keep it up to date with your book"); shot("141-account"); tap("Keep it up to date with your book"); sees("Was Acme: Arjun"); shot("142-outgoing")
        val list = (m.stack.last() as Screen.Outgoing).edits; val two = list.filter { it.who.id == "arj" }; assertEquals(2, two.size); ui { m.back(); m.sendNow(here, two, list - two.toSet()) }
        until("sent") { m.busy == null && m.changedIn[here.key] == 2 }; assertEquals("no part of the old name stays", listOf("Arjun Varma", "Arjun Varma", "Arjun Varma"), cards().map { it.first })
        until("both cards follow the book") { cards().size == 3 && cards().all { it.first == "Arjun Varma" } && m.busy == null && m.changedIn[here.key] == 2 }
        assertEquals("and the number they lacked", "Arjun Varma", callerId("+919848077002")); ui { m.putBack(here) }; until("as they were") { cards().count { it.first.startsWith("Acme") } == 2 && m.busy == null && m.changedIn.isEmpty() && here.key !in m.sendTo }
        ui { m.takeFrom(here, false) }; assertTrue(m.arrivals.isEmpty()); ui { m.loadPhone() }; until("nobody from an account that isn't wanted") { m.phonePeople?.isEmpty() == true && m.busy == null }; ui { m.takeFrom(here, true) }; until("ticked again") { m.busy == null && here.key !in m.notFrom }
        app.contentResolver.delete(ContactsContract.RawContacts.CONTENT_URI, "display_name LIKE 'Acme%'", null); ui { m.home(); m.delete(listOf("arj"), "gone"); m.notice = null }; until("he left") { callerId("+919848077001") == null && m.notice?.text == "gone" }; ui { m.notice = null }
        }

        part("ui m go Screen Person anu tap Nothing until Anu hi") {
        ui { m.go(Screen.Person("anu")) }; tap("Nothing"); until("Anu hidden") { callerId("+919848000006") == null }; rule.onNodeWithText("Nothing").performScrollTo(); shot("12-visibility")
        assertEquals("a name the app shared must not be offered for copying", 6, com.adabala.parichayalu.data.PhoneContacts(app).list().size)
        ui { m.shareNames(false) }; until("withdrawn") { callerId("+919848000077") == null }
        assertEquals("the phone's own contacts are untouched", "Ravi Teja", callerId("9848000002"))
        }

        part("8. Backup, wrong passphrase, restore, export. The settings travel with the peopl") {
        // 8. Backup, wrong passphrase, restore, export. The settings travel with the people
        ui { m.setSpeed('7', "+919848000001"); m.layOut(4) }; val home = m.close.map { it.id }
        val file = Uri.fromFile(File(app.cacheDir, "b.prchbk")); ui { m.backUp(file, "correct horse battery") }; until("backup") { m.lastBackup != null }
        ui { m.openFile(file) }; until("passphrase request") { m.sealed != null }; shot("13-restore"); ui { m.restore("wrong passphrase") }; until("refusal") { m.notice?.text?.startsWith("Wrong passphrase") == true }
        val all = m.people; val dates = m.stamps; assertTrue(all.all { (dates[it.id]?.added ?: 0) > 0 }); ui { m.delete(all.map { it.id }, "All deleted") }; until("empty") { m.people.isEmpty() }; ui { m.setSpeed('7', null); m.layOut(3) }
        ui { m.restore("correct horse battery") }; until("restored") { m.people.size == all.size && m.busy == null }; assertEquals(all.toSet(), m.people.toSet()); until("their dates came too") { all.all { m.stamps[it.id]?.added == dates[it.id]?.added && m.stamps[it.id]?.edited == dates[it.id]?.edited } }; assertTrue("nobody is new after a restore", all.none { m.isNew(it.id) })
        assertEquals("+919848000001", m.speed['7']); assertEquals(4, m.across); assertEquals(home, m.close.map { it.id }); ui { m.layOut(3) }
        val csv = File(app.cacheDir, "g.csv"); ui { m.export(Uri.fromFile(csv), Export.GOOGLE) }; until("export") { csv.exists() && csv.length() > 100 && m.busy == null }
        ui { m.tab(Screen.Organise) }; shot("15-organise"); tap("History and undo"); sees("Deleted"); shot("14-history")
        ui { m.openFile(file) }; until("passphrase request") { m.sealed != null }; ui { m.restore("correct horse battery"); m.home(); m.go(Screen.People()) } // moving on while it works
        until("second restore") { m.busy == null && m.sealed == null }; assertEquals(Screen.People(), m.stack.last()); assertEquals(all.size, m.people.size)
        sees("Bring back your settings too?"); shot("153-settings-back"); tap("Bring back"); until("tiles again") { m.across == 4 && m.offered == null }; ui { m.layOut(3); m.setSpeed('7', null); m.notice = null }
        // someone changed since the backup: asked, never doubled
        val him = all.first { it.label == "Ravi Teja" }; ui { m.save(him.copy(jobTitle = "Changed since")) }; until("changed") { m.person(him.id)?.jobTitle == "Changed since" && m.busy == null }
        ui { m.openFile(file) }; until("passphrase request") { m.sealed != null }; ui { m.restore("correct horse battery") }; until("asked") { m.differing != null }; sees("1 person is different in this backup"); shot("161-differs"); assertEquals(1, m.differing!!.count)
        tap("Keep mine"); until("kept") { m.busy == null && m.notice != null }; assertEquals("Changed since", m.person(him.id)!!.jobTitle); assertEquals(all.size, m.people.size); ui { m.offered = null; m.notice = null; m.openFile(file) }; until("passphrase request") { m.sealed != null }
        ui { m.restore("correct horse battery") }; until("asked") { m.differing != null }; tap("Use the backup's"); until("put back") { m.person(him.id)?.jobTitle == him.jobTitle && m.busy == null }; assertEquals(all.size, m.people.size); ui { m.offered = null; m.notice = null }
        // what was shared a moment ago is still there when something else is shared
        val box = File(app.cacheDir, "share"); val first = File(box, "sending").apply { mkdirs() }.resolve("backup.prchbk").apply { writeText("still going") }; val old = File(box, "old").apply { mkdirs(); setLastModified(System.currentTimeMillis() - 2 * 86_400_000L) }
        ui { m.sendBackup(app.applicationContext.let { c -> object : android.content.ContextWrapper(c) { override fun startActivity(i: android.content.Intent) {} } }, "correct horse battery staple") }; until("sent") { box.listFiles()!!.any { d -> d.list().orEmpty().any { it.startsWith("Parichayalu-") } } && m.busy == null }
        assertTrue(first.exists()); assertFalse(old.exists()); first.delete()
        }

        part("8b. Copying hundreds of awkward entries loses nobody") {
        // 8b. Copying hundreds of awkward entries loses nobody
        val had = m.people.size; crowd(400)
        val source = com.adabala.parichayalu.data.PhoneContacts(app); val fresh = source.list().filter { p -> m.people.none { it.id == p.bookId } && p.name != "Not this one" }
        assertTrue("${fresh.size}", fresh.size >= 390)
        val oldWay = fresh.groupingBy { p -> runCatching { app.contentResolver.openAssetFileDescriptor(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, Uri.encode(p.key)), "r")!!.createInputStream().use { it.readBytes() }.let { VCard.read(it).contacts.size.toString() } }.getOrElse { it.javaClass.simpleName } }.eachCount()
        android.util.Log.i("Parichayalu", "OLD WAY would have read (cards per person -> people): $oldWay")
        ui { m.home(); m.go(Screen.Bring); m.copyFromPhone(fresh) }; until("the crowd") { m.busy == null && m.people.size > had }
        assertEquals(m.stack.toString().take(600), had + fresh.size, m.people.size)
        // with 400 people, a change shows before it is stored
        ui { m.home(); val t = System.nanoTime(); m.save(Contact(id = "quick", name = Name(given = "Quick")), "Saved"); android.util.Log.i("Parichayalu", "SAVE shown after ${(System.nanoTime() - t) / 1_000_000} ms"); assertEquals("Quick", m.person("quick")?.label) }
        until("stored") { com.adabala.parichayalu.data.Vault.shared(app).get("quick") != null }; ui { m.delete(listOf("quick"), "gone"); assertNull(m.person("quick")) }; until("really gone") { com.adabala.parichayalu.data.Vault.shared(app).get("quick") == null }; ui { m.notice = null }
        val log = com.adabala.parichayalu.data.Trail.read(); assertTrue(log, "missed 0" in log); listOf("Crowd", "70000", "Yadagiri", "98480", "example.com").forEach { assertFalse(it, it in log) }
        }

        part("8c. Letters, arrivals, automatic backup, QR, fuller editing, lock") {
        // 8c. Letters, arrivals, automatic backup, QR, fuller editing, lock
        ui { m.notice = null; m.tab(Screen.People()) }; shot("18-letters")
        ui { m.home(); m.checkPhone() }; until("a starting point") { app.getSharedPreferences("settings", 0).contains("seen") }; assertTrue(m.arrivals.isEmpty())
        addToPhone("New Electrician", "9848000123"); addToPhone("Ravi again", "+91 98480 00002"); ui { m.checkPhone() }
        until("one arrival, as the other number is known") { m.arrivals.map { it.name } == listOf("New Electrician") }; sees("Someone new on your phone"); tap("Look"); shot("19-arrivals"); tap("Add"); until("the electrician") { m.people.any { it.label == "New Electrician" } && m.busy == null }
        }

        part("val shelf File app cacheDir shelf apply deleteRecu") {
        val shelf = File(app.cacheDir, "shelf").apply { deleteRecursively(); mkdirs() }; repeat(9) { File(shelf, "Parichayalu-auto-2020-01-0$it-000000.prchbk").writeText("old") }; File(shelf, "mine.prchbk").writeText("not ours to delete")
        ui { m.autoBackUp(Uri.fromFile(shelf), "correct horse battery") }; until("automatic backup") { m.busy == null && m.autoLast != null }; assertFalse(m.autoFailing)
        assertEquals("three are kept unless you say otherwise", 3, shelf.list()!!.count { it.startsWith("Parichayalu-auto-") }); assertTrue(File(shelf, "mine.prchbk").exists())
        val newest = shelf.listFiles()!!.filter { it.name.startsWith("Parichayalu-auto-") }.maxBy { it.name }; assertEquals(m.people.map { it.full() }.toSet(), Backup.open(newest.readBytes(), "correct horse battery".toCharArray()).toSet())
        ui { m.notice = null; m.tab(Screen.Organise) }; rule.onNodeWithText("Copies to keep").performScrollTo(); sees("This folder is on the phone itself"); shot("15b-organise"); tap("Copies to keep"); tap("7"); until("seven") { m.autoKeep == 7 }; tap("How often"); tap("Once a week"); until("weekly") { m.autoOften == com.adabala.parichayalu.data.Often.WEEKLY }; shot("15c-backup-choices")
        // weekly means a week from the last one, and only when something changed
        ui { m.save(m.person("anu")!!.copy(nicknames = listOf("Anu akka"))) }; until("the next one is planned") { app.getSystemService(android.app.job.JobScheduler::class.java).getPendingJob(1)?.let { it.minLatencyMillis > 6 * 86_400_000L } == true }; ui { m.backUpEvery(com.adabala.parichayalu.data.Often.CHANGES); m.save(m.person("anu")!!.copy(nicknames = emptyList())); m.notice = null }; until("soon again") { app.getSystemService(android.app.job.JobScheduler::class.java).getPendingJob(1)?.let { it.minLatencyMillis <= 15 * 60_000L } == true }
        // another folder, with the same passphrase
        val second = File(app.cacheDir, "shelf2").apply { deleteRecursively(); mkdirs() }; ui { m.moveBackups(Uri.fromFile(second)) }; until("a backup there") { m.busy == null && second.list()!!.size == 1 }; assertEquals(m.people.map { it.full() }.toSet(), Backup.open(second.listFiles()!!.single().readBytes(), "correct horse battery".toCharArray()).toSet()); assertEquals(3, shelf.list()!!.count { it.startsWith("Parichayalu-auto-") }); ui { m.moveBackups(Uri.fromFile(shelf)); m.notice = null }; until("back in the first") { m.busy == null && m.autoPlace?.first == "shelf" }
        File(shelf.path).deleteRecursively(); assertFalse(com.adabala.parichayalu.data.AutoBackup(app).run()); assertTrue(com.adabala.parichayalu.data.AutoBackup(app).failing); ui { m.stopAutoBackUp() }
        }

        part("the same through Android's own folder picker, the way a person does it") {
        // the same through Android's own folder picker, the way a person does it
        ui { m.notice = null; m.tab(Screen.Organise) }; tap("Back up by itself"); sees("Same again")
        rule.onNodeWithText("Passphrase").performTextInput("correct horse battery"); rule.onNodeWithText("Same again").performTextInput("correct horse battery"); tap("Next")
        outside("Use this folder"); outside("Allow"); until("backup in the chosen folder") { m.busy == null && m.autoLast != null }; assertFalse(m.autoFailing)
        repeat(8) { Thread.sleep(1100); assertTrue(com.adabala.parichayalu.data.AutoBackup(app).run()) }
        val tree = Uri.parse(app.getSharedPreferences("auto-backup", 0).getString("folder", null)); val files = ArrayList<Pair<String, String>>()
        app.contentResolver.query(android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree)), arrayOf("document_id", "_display_name"), null, null, null)!!.use { while (it.moveToNext()) files += it.getString(1) to it.getString(0) }
        val made = files.filter { it.first.startsWith("Parichayalu-auto-") && it.first.endsWith(".prchbk") }; assertEquals("files: ${files.map { it.first }}", 7, made.size)
        assertEquals(m.people.map { it.full() }.toSet(), Backup.open(app.contentResolver.openInputStream(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, made.maxBy { it.first }.second))!!.use { it.readBytes() }, "correct horse battery".toCharArray()).toSet())
        shot("27-auto"); ui { m.stopAutoBackUp() }
        }

        part("val full m person anu copy name Name given అన fami") {
        val full = m.person("anu")!!.copy(name = Name(given = "అను", family = "Rao"), addresses = listOf(Address(street = "12 Lake Road", city = "Pune", postcode = "411001")))
        val code = com.adabala.parichayalu.ui.qrFor(full)!!; val scale = 4; val side = (code.width + 8) * scale
        val pixels = IntArray(side * side) { i -> val x = i % side / scale - 4; val y = i / side / scale - 4; if (x in 0 until code.width && y in 0 until code.height && code[x, y]) -0x1000000 else -1 }
        val scanned = com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(com.google.zxing.RGBLuminanceSource(side, side, pixels)))).text
        VCard.read(scanned).contacts.single().let { assertEquals("అను Rao", it.label); assertEquals("9848000006", it.phones.single().value); assertEquals("Pune", it.addresses.single().city) }; assertFalse("cashews" in scanned)
        ui { m.thisIsMe("anu"); m.home(); m.go(Screen.Qr("anu")) }; sees("My card"); shot("24-qr")
        }

        part("ui m home m go Screen Edit m person anu false rule") {
        ui { m.home(); m.go(Screen.Edit(m.person("anu")!!, false)) }; rule.onNodeWithText("Address, past companies, other dates").performScrollTo(); shot("24b-edit-notice"); ui { m.notice = null }; tap("Address, past companies, other dates"); sees("City or town"); rule.onNodeWithText("City or town").performScrollTo().performTextInput("Pune"); shot("25-edit"); tap("Date"); shot("26-edit-more"); tap("Save")
        until("the city") { m.person("anu")!!.addresses.singleOrNull()?.city == "Pune" }; assertEquals("nothing else changes", listOf("birthday"), m.person("anu")!!.dates.map { it.label }); assertEquals(1, m.person("anu")!!.relations.size)
        ui { m.setLock(true) }; assertFalse("turning it on must not lock you out at once", m.shut); ui { m.setLock(false) }
        }

        part("ui m home m go Screen Log shot 16 log ui m home m ") {
        ui { m.home(); m.go(Screen.Log) }; shot("16-log"); ui { m.home(); m.go(Screen.Default) }; shot("17-default"); ui { m.home() }
        }

        part("9. The file on disk is unreadable without the key, and opens again with it") {
        // 9. The file on disk is unreadable without the key, and opens again with it
        val raw = app.getDatabasePath("book.db").readBytes(); val text = String(raw, Charsets.ISO_8859_1)
        assertFalse(text.startsWith("SQLite format")); assertFalse("Yadagiri" in text); assertFalse("CREATE TABLE" in text)
        assertEquals(m.people.toSet(), Vault.open(app).all().toSet())
        }

        part("10. Colours: every look, light and dark, stays readable") {
        // 10. Colours: every look, light and dark, stays readable
        val looks = listOf(com.adabala.parichayalu.ui.Look.PHONE to "phone", com.adabala.parichayalu.ui.Look.OWN to "own", com.adabala.parichayalu.ui.Look.MEDHA to "medha")
        for ((look, name) in looks) for (mode in listOf(com.adabala.parichayalu.ui.Mode.LIGHT, com.adabala.parichayalu.ui.Mode.DARK)) {
            ui { m.notice = null; m.home(); m.dress(look, 165f); m.light(mode) }; shot("30-$name-${mode.name.lowercase()}-home")
        }
        ui { m.light(com.adabala.parichayalu.ui.Mode.LIGHT); m.go(Screen.Person("anu")) }; shot("31-person")
        ui { m.home(); m.dress(com.adabala.parichayalu.ui.Look.OWN, 165f); m.go(Screen.Settings) }; shot("32-colours")
        for (h in 0 until 360 step 5) for (dark in listOf(false, true)) com.adabala.parichayalu.ui.fromHue(h.toFloat(), dark).run {
            listOf(onSurface to surface, onSurfaceVariant to surface, onSurfaceVariant to surfaceContainerHigh, primary to surface, primary to surfaceContainerHigh, onPrimary to primary, onPrimaryContainer to primaryContainer,
                onSecondaryContainer to secondaryContainer, onTertiaryContainer to tertiaryContainer, inverseOnSurface to inverseSurface, inversePrimary to inverseSurface).forEachIndexed { i, (a, b) ->
                assertTrue("hue $h dark $dark pair $i ${com.adabala.parichayalu.ui.contrast(a, b)}", com.adabala.parichayalu.ui.contrast(a, b) >= 4.5f) }
        }
        com.adabala.parichayalu.ui.Rainbow.forEach { assertTrue(com.adabala.parichayalu.ui.contrast(it.on, it.fill) >= 3f) }
        }

        part("10b. The trash: back again, or gone for good") {
        // 10b. The trash: back again, or gone for good
        ui { m.home(); m.save(Contact(id = "bin1", name = Name(given = "Zoya", family = "Test"), phones = listOf(Entry("9848055501", "mobile")), notes = listOf("Tailor"), groups = listOf("Useful"))); m.save(Contact(id = "bin2", name = Name(given = "Zubin", family = "Test"), phones = listOf(Entry("9848055502", "mobile")))) }
        until("both") { m.person("bin1") != null && m.person("bin2") != null }; val zoya = m.person("bin1"); ui { m.delete(listOf("bin1", "bin2"), "2 deleted") }; until("deleted") { m.notice?.text == "2 deleted" }
        ui { m.notice = null; m.go(Screen.Trash) }; sees("Zoya Test"); shot("151-trash"); tap("Zoya Test"); sees("1 selected"); shot("151b-trash-picked"); tap("Restore"); until("Zoya is back") { m.person("bin1") == zoya && m.trash?.none { it.who.id == "bin1" } == true && m.trash!!.any { it.who.id == "bin2" } }
        tap("Zubin Test"); sees("1 selected"); rule.onNodeWithContentDescription("Delete for good").performClick(); sees("for good?"); shot("151c-trash-sure"); tap("Delete for good"); until("Zubin is gone") { m.trash!!.none { it.who.id == "bin2" } }; assertTrue(Vault.shared(app).since(0).none { "bin2" in it.before || "bin2" in it.after }); assertTrue("others stay", Vault.shared(app).gone(0).isNotEmpty())
        // changes older than the limit go, with their photos, and the newest number is never given out twice
        val top = Vault.shared(app).lastChangeId(); ui { m.notice = null }

        // 10c. Many groups: Edit shows only their own, and the rest are one tap away
        ui { listOf("Badminton", "Book club", "Carpool", "Choir", "Clients", "Doctors", "Gym", "Landlords", "School parents", "Suppliers", "Temple", "Trekking").forEach { m.makeGroup(it) }; m.home(); m.go(Screen.Edit(m.person("bin1")!!, false)) }
        rule.onNodeWithText("Add to a group").performScrollTo(); assertTrue(rule.onAllNodesWithText("Trekking").fetchSemanticsNodes().isEmpty()); shot("152-edit-groups"); tap("Add to a group"); sees("Badminton"); shot("152b-pick"); rule.onNodeWithText("Find a group, or name a new one").performTextInput("tre"); tap("Trekking"); shot("152c-pick-found"); tap("Done"); sees("Trekking"); shot("152d-edit-groups"); tap("Save"); until("two groups") { m.person("bin1")!!.groups.toSet() == setOf("Useful", "Trekking") }

        // 10d. A swipe waits before it calls, and an app that ignores a call is noticed
        ui { m.notice = null; m.tab(Screen.People(group = "Trekking")) }; sees("Zoya Test"); rule.onNodeWithText("Zoya Test").performTouchInput { swipe(centerLeft, centerLeft.copy(x = centerLeft.x + 700f), 300) }; sees("Calling Zoya Test"); shot("154-swipe"); tap("Cancel"); Thread.sleep(2500); assertNull(m.notice); assertTrue(rule.onAllNodesWithText("Calling Zoya Test").fetchSemanticsNodes().isEmpty())
        until("the window in front") { m.inFront }; var talked = 0; kotlinx.coroutines.MainScope().launch { m.handOver(Way.WHATSAPP, zoya!!, { true }, { talked += 10; true }, { talked++; false }, { talked += 100 }, { }) }; until("said so") { m.notice?.text == "WhatsApp didn't start the call to Zoya Test" }; assertEquals("each way was tried once, in turn", 111, talked); shot("155-no-call")
        assertTrue("WhatsApp call: did nothing with its own entry" in com.adabala.parichayalu.data.Trail.read()); ui { m.notice = null; m.delete(listOf("bin1"), "gone") }; until("gone") { m.notice?.text == "gone" }
        ui { m.notice = null; listOf("Badminton", "Book club", "Carpool", "Choir", "Clients", "Doctors", "Gym", "Landlords", "School parents", "Suppliers", "Temple", "Trekking").forEach { m.dropGroup(it) }; m.notice = null; m.home() }
        Vault.shared(app).let { v -> val kept = v.all().toSet(); assertTrue(top > 0 && v.lastChangeId() > top); val n = v.prune(System.currentTimeMillis() + 1000); assertEquals("a marked point keeps what came after it, or else only the newest is left", kept, v.all().toSet()); assertTrue("$n", n > 0); assertTrue(v.past().isNotEmpty()) }
        }

        part("10e. Small trade groups become Services, which can then be filtered by what its ") {
        // 10e. Small trade groups become Services, which can then be filtered by what its people have
        ui { listOf("Plumber" to "KPHB", "Plumber" to "Miyapur", "Electrician" to "KPHB", "Tailor" to "Miyapur", "Carpenter" to "KPHB", "Painter" to "KPHB", "Pest control" to "Nizampet").forEachIndexed { i, (g, a) -> m.save(Contact(id = "tr$i", name = Name(given = listOf("Balu", "Chandu", "Dasu", "Eswar", "Fazal", "Giri", "Hanuma")[i], family = "Naidu"), phones = listOf(Entry("984807000$i", "mobile")), addresses = listOf(com.adabala.parichayalu.core.Address(extended = a)), groups = listOf(g))) } }
        until("the finding") { m.untidy.any { it.key == "trades" && it.edits.size == 7 } }; ui { m.notice = null; m.go(Screen.Tidy) }; val at = m.untidy.single { it.key == "trades" }
        rule.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText(at.title, substring = true)); shot("156-trades"); ui { m.go(Screen.Preview(at.title, at.edits, retire = at.retire)) }; sees("Balu Naidu"); shot("157-trades-look"); tap("Change 7"); until("Services") { m.people.count { "Services" in it.groups } == 7 && "Plumber" !in m.groups }
        ui { m.notice = null; m.tab(Screen.People(group = "Services")) }; sees("7 people"); shot("158-services"); rule.onNodeWithContentDescription("Sort and filter").performClick(); sees("Show 7 people"); shot("159-filter")
        tap("1 more"); rule.onNode(hasSetTextAction() and hasText("Find")).performTextInput("tail"); sees("Tailor"); shot("161-filter-more"); tap("Done"); tap("Plumber  2"); sees("Show 2 people"); tap("KPHB  1"); sees("Show 1 person"); shot("160-filter-two"); tap("Show 1 person"); sees("Balu Naidu"); assertTrue(rule.onAllNodesWithText("Chandu Naidu").fetchSemanticsNodes().isEmpty()); shot("162-filtered")
        val gone = m.people.filter { it.id.startsWith("tr") }.map { it.id }; ui { m.notice = null; m.delete(gone, "trades gone") }; until("trades gone") { m.notice?.text == "trades gone" }; ui { m.dropGroup("Services"); m.notice = null; m.home() }
        }

        part("10f. About, its three parts, and the demo, which really plays") {
        // 10f. About, its three parts, and the demo, which really plays
        ui { m.dress(com.adabala.parichayalu.ui.Look.MEDHA); m.home(); m.go(Screen.About) }; sees("Watch the demo"); shot("170-about"); tap("Finds anyone"); sees("finds లక్ష్మి"); shot("170b-about-open"); rule.onNodeWithText("Where bigger names are ahead").performScrollTo(); shot("171-about-does")
        rule.onNodeWithText("Tips").performScrollTo().performClick(); sees("Add someone in one line"); shot("172-tips"); rule.onNodeWithText("Arrange Home by touch").performScrollTo(); shot("173-tips-end")
        rule.onNodeWithText("Technical").performScrollTo().performClick(); sees("Engine"); rule.onNodeWithText("No door to the internet").performScrollTo(); shot("174-built"); rule.onNodeWithText("The rest follows by itself").performScrollTo(); shot("174b-steps"); rule.onNodeWithText("The backup file").performScrollTo(); shot("174c-keys"); rule.onNodeWithText("Licence").performScrollTo(); shot("175-built-end")
        rule.onNodeWithText("Watch the demo, 1 minute").performScrollTo().performClick(); sees("Demo"); rule.onNodeWithContentDescription("Turn the music off").performClick(); rule.onNodeWithContentDescription("Turn the music on").performClick(); Thread.sleep(7000); shot("176-demo"); assertNull("it played", m.notice); ui { m.back() }; until("About again") { m.stack.last() == Screen.About }; ui { m.home() }
        }

        part("10g. Coming back finds the screen as it was left, and People keeps its list") {
        // 10g. Coming back finds the screen as it was left, and People keeps its list
        ui { m.notice = null; m.go(Screen.Settings) }; rule.onNodeWithText("Problem log").performScrollTo().performClick(); until("the log") { m.stack.last() == Screen.Log }; rule.waitForIdle(); ui { m.back() }; rule.waitForIdle()
        rule.onNodeWithText("Problem log").assertIsDisplayed(); shot("178-same-place"); ui { m.back() }; ui { m.go(Screen.Settings) }; rule.onNodeWithText("Colours and font").assertIsDisplayed()
        ui { m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)); m.browse.traits = setOf(com.adabala.parichayalu.core.Trait.entries.first()); m.home() }; val asLeft = m.browse; ui { m.openPeople() }; assertSame(asLeft, m.browse); assertEquals(1, m.browse.traits.size)
        ui { m.look("A few", setOf("anu")); m.home(); m.openPeople() }; assertSame(asLeft, m.browse); ui { m.openPeople(again = true) }; assertTrue(m.browse.traits.isEmpty()); ui { m.home() }
        }

        part("10h. Who is new, who was edited, and what doesn't count as either") {
        // 10h. Who is new, who was edited, and what doesn't count as either
        val began = System.currentTimeMillis(); val people = m.people.size
        ui { m.notice = null; m.home(); m.save(Contact(id = "nw", name = Name(given = "Navya", family = "Test"), phones = listOf(Entry("9848055601", "mobile")))) }; until("she is new") { m.isNew("nw") }; assertTrue(m.stamps.getValue("nw").let { it.added >= began && it.edited == 0L })
        ui { m.homeList.requestScrollToItem(2) }; val n = m.people.count { m.isNew(it.id) }; sees("$n new"); shot("190-home-new"); tap("$n new"); sees(if (n == 1) "1 person" else "$n people"); sees("Navya Test"); sees("New"); shot("191-only-new")
        ui { m.go(Screen.Person("nw")) }; sees("Added today"); assertTrue("a look straight after adding doesn't count", m.isNew("nw"))
        ui { m.save(m.person("nw")!!.copy(starred = true)) }; until("on Home") { m.person("nw")!!.starred }; ui { m.save(m.person("nw")!!.copy(starred = false)); m.notice = null }; Thread.sleep(1500); assertEquals("a star is not an edit", 0L, m.stamps.getValue("nw").edited)
        ui { m.save(m.person("nw")!!.copy(company = "Acme"), "Changed") }; until("edited") { m.stamps.getValue("nw").edited >= began }; rule.onNodeWithText("Added today, edited today").performScrollTo(); shot("192-person-dates")
        ui { m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)); m.browse.order = com.adabala.parichayalu.core.Order.ADDED }; sees("Added today"); shot("193-recently-added"); ui { m.browse.order = com.adabala.parichayalu.core.Order.EDITED }; sees("Edited today")
        // the edit is taken back, and so is its date; then she goes and comes back as someone already known
        ui { m.browse.order = com.adabala.parichayalu.core.Order.NAME; m.undo(Vault.shared(app).past().first().id) }; until("not edited any more") { m.person("nw")!!.company.isEmpty() && m.stamps.getValue("nw").edited == 0L }
        val added = m.stamps.getValue("nw").added; ui { m.delete(listOf("nw"), "gone") }; until("gone") { m.person("nw") == null }; ui { m.notice?.run?.invoke(); m.notice = null }; until("back, with her date") { m.person("nw") != null && m.stamps["nw"]?.added == added }; assertFalse(m.isNew("nw"))
        // many at once is moving house, not meeting people
        ui { m.saveAll((1..8).map { Contact(id = "mv$it", name = Name(given = "Mover$it")) }, "x") }; until("eight more") { (1..8).all { (m.stamps["mv$it"]?.added ?: 0) > 0 } }; assertTrue((1..8).none { m.isNew("mv$it") })
        ui { m.delete((1..8).map { "mv$it" } + "nw", "x"); m.notice = null; m.home() }; until("as before") { m.people.size == people }
        }

        part("10i. The main number, and which SIM") {
        ui { m.save(Contact(id = "two", name = Name(given = "Tara"), phones = listOf(Entry("9848055701", "mobile"), Entry("9848055702", "work")))) }; until("Tara") { m.person("two") != null }
        val hub = com.adabala.parichayalu.calls.Hub; hub.pretend = listOf(com.adabala.parichayalu.calls.Hub.Card(1, "Airtel", null), com.adabala.parichayalu.calls.Hub.Card(2, "Jio", null)); ui { m.readSims(); m.notice = null; m.home(); m.go(Screen.Person("two")) }
        rule.onNodeWithText("Main number").performScrollTo(); shot("180-calling"); tap("Main number"); shot("181-main"); rule.onAllNodesWithText("9848055702").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); until("the work number first") { m.person("two")!!.main == "9848055702" }
        ui { m.notice = null }; tap("Call from"); sees("SIM 1, Airtel"); shot("182-sims"); tap("SIM 2, Jio"); until("SIM 2 for Tara") { m.person("two")!!.sim == 2 }; sees("Whenever you phone them")
        ui { m.notice = null; m.go(Screen.Keypad("9848055701")) }; sees("SIM 2, Jio"); shot("183-keypad-sim"); tap("SIM 2, Jio"); tap("SIM 1, Airtel"); sees("SIM 1, Airtel"); ui { m.go(Screen.Keypad("9848000002")) }
        hub.pretend = null; ui { m.readSims(); m.home() }; assertTrue(m.sims.isEmpty()); ui { m.go(Screen.Person("two")) }; sees("Main number"); assertTrue("one SIM, no question", rule.onAllNodesWithText("Call from").fetchSemanticsNodes().isEmpty())
        ui { m.home(); m.delete(listOf("two"), "x"); m.notice = null }; until("gone") { m.person("two") == null }
        }

        part("10j. A backup for the cloud asks for a passphrase worth having") {
        ui { m.notice = null; m.tab(Screen.Organise) }; rule.onNodeWithText("Send a copy to the cloud").performScrollTo(); shot("184-cloud"); tap("Send a copy to the cloud"); rule.onNodeWithText("Passphrase").performTextInput("hyderabad1"); sees("at least 16 characters"); shot("185-weak")
        tap("Suggest six words"); sees("Write them down now"); shot("186-words"); rule.onNodeWithText("Next").assertIsNotEnabled(); tap("Cancel"); assertEquals(2048, m.words.size); assertEquals(6, Backup.suggest(m.words).split(' ').size)
        }

        part("10k. A thousand photos: light to hold, quick to open, and all in the backup") {
        val had = m.everyone.map { it.id }.toSet(); val rnd = java.util.Random(7); val paint = android.graphics.Paint()
        val looks = List(12) { Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).run { val k = android.graphics.Canvas(this); for (x in 0 until 128) for (y in 0 until 128) { paint.color = android.graphics.Color.rgb(rnd.nextInt(90) + 120, rnd.nextInt(90) + 90, rnd.nextInt(90) + 60); k.drawRect(x * 4f, y * 4f, x * 4f + 4, y * 4f + 4, paint) }; java.io.ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray() } }
        fun used(): Long { repeat(3) { System.gc(); System.runFinalization(); Thread.sleep(150) }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } shr 20 }
        val empty = used(); val vault = Vault.shared(app)
        // each one is different, as real ones are
        for (b in 0 until 20) { val some = (0 until 50).map { i -> val n = b * 50 + i; Contact(id = "ph$n", name = Name(given = "Photo", family = "%04d".format(n)), phones = listOf(Entry("97%08d".format(n), "mobile")), photo = Photo(android.util.Base64.encodeToString(looks[n % 12] + byteArrayOf((n shr 8).toByte(), n.toByte()), android.util.Base64.NO_WRAP))) }; ui { m.saveAll(some, "Imported") }; until("batch $b") { vault.get("ph${b * 50 + 49}") != null } }
        until("all of them") { m.people.count { it.id.startsWith("ph") } == 1000 }; until("only marks are held") { m.people.filter { it.id.startsWith("ph") }.all { it.photo!!.away } }; ui { m.clearHistory() }; until("a clean history") { m.busy == null }; ui { m.notice = null }
        assertNotNull("the pictures outlive the history", m.person("ph999")!!.photo!!.full()); val full = used(); val size = looks[0].size / 1024
        val began = System.nanoTime(); val again = Vault.open(app); val took = (System.nanoTime() - began) / 1_000_000; assertEquals(vault.all().toSet(), again.all().toSet())
        val report = File(app.getExternalFilesDir(null), "shots/photos.txt"); report.appendText("1000 of $size KB: ${full - empty} MB more held, opened in $took ms, heap limit ${Runtime.getRuntime().maxMemory() shr 20} MB\n"); assertTrue("${full - empty} MB for $size KB each", full - empty < 60)
        ui { m.home(); m.tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE)) }; rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Photo 0020")); Thread.sleep(1500); shot("187-photos"); rule.onNode(hasScrollToNodeAction()).performTouchInput { repeat(4) { swipeUp(durationMillis = 120) } }; Thread.sleep(1500); shot("188-photos-scrolled")
        val t = System.nanoTime(); val file = File(app.cacheDir, "big.prchbk"); ui { m.backUp(Uri.fromFile(file), "correct horse battery") }; until("a big backup") { m.busy == null && m.notice != null }; assertTrue(m.notice!!.text, m.notice!!.text.startsWith("Backup saved and checked")); report.appendText("backup ${file.length() shr 20} MB in ${(System.nanoTime() - t) / 1_000_000} ms\n")
        val t2 = System.nanoTime(); val back = Backup.openAll(file, "correct horse battery".toCharArray(), vault::hold).contacts; report.appendText("read back in ${(System.nanoTime() - t2) / 1_000_000} ms\n"); assertEquals(vault.all().toSet(), back.toSet())
        val card = File(app.cacheDir, "big.vcf"); ui { m.notice = null; m.export(Uri.fromFile(card), Export.VCARD) }; until("a big card file") { m.busy == null && m.notice != null }; assertTrue(m.notice!!.text, m.notice!!.text.startsWith("Saved ")); assertTrue(card.length() > 60 shl 20); card.delete()
        val face7 = m.person("ph7")!!.photo!!.full(); ui { m.home(); m.delete(m.everyone.map { it.id }.filter { it !in had }, "x"); m.notice = null }; until("as before") { m.everyone.size == had.size }
        // and all of them come back the way a person would do it
        ui { m.openFile(Uri.fromFile(file)) }; until("passphrase request") { m.sealed != null }; ui { m.restore("correct horse battery") }; until("a big restore") { m.busy == null && m.people.count { it.id.startsWith("ph") } == 1000 }; assertEquals(face7, m.person("ph7")!!.photo!!.full()); file.delete()
        ui { m.offered = null; m.home(); m.delete(m.everyone.map { it.id }.filter { it !in had }, "x"); m.clearHistory(); m.notice = null }; until("as before") { m.everyone.size == had.size && m.busy == null }
        // a book from before 0.28 carries its pictures inside the cards. They are put away on the first opening
        ui { m.save(Contact(id = "oldpic", name = Name(given = "Oldie"), photo = Photo(android.util.Base64.encodeToString(looks[3], android.util.Base64.NO_WRAP)))) }; until("Oldie") { vault.get("oldpic") != null }; val oldie = vault.get("oldpic")!!
        val db = Vault::class.java.getDeclaredField("db").run { isAccessible = true; get(vault) as net.zetetic.database.sqlcipher.SQLiteDatabase }; db.execSQL("UPDATE contact SET card = ? WHERE id = 'oldpic'", arrayOf<Any>(VCard.write(listOf(oldie), complete = true))); db.version = 1
        fun card(): String { db.rawQuery("SELECT card FROM contact WHERE id = 'oldpic'", null).use { r -> r.moveToFirst(); return r.getString(0) } }
        assertTrue("ENCODING" in card()); assertEquals(oldie, Vault.open(app).get("oldpic")); assertFalse("ENCODING" in card()); assertEquals(2, db.version)
        ui { m.delete(listOf("oldpic"), "x"); m.notice = null }; until("done") { m.person("oldpic") == null }
        }

        part("11. A shared card reaches the other app without the notes") {
        // 11. A shared card reaches the other app without the notes
        ui { m.dress(com.adabala.parichayalu.ui.Look.MEDHA); m.light(com.adabala.parichayalu.ui.Mode.PHONE); m.home(); m.send(listOf(m.person("anu")!!), rule.activity) }
        val ravi = m.people.first { it.label == "Ravi Teja" }; ui { m.shareNames(true) }; until("sharing") { callerId("+919848000077") == "Yadagiri" && m.busy == null }; ui { m.clip(song("tone.mp3"), com.adabala.parichayalu.data.Ringer.Song("ravi-song", 60_000, true), 5_000, Whose.Person(ravi.id)) }; until("a tone for the call test") { ring("9848000002") != null }
        fun card() = File(app.cacheDir, "share").walk().firstOrNull { it.name == "Anu.vcf" }
        val end = System.currentTimeMillis() + 15_000; while (card() == null && System.currentTimeMillis() < end) Thread.sleep(200)
        Thread.sleep(1500); assertTrue("9848000006" in card()!!.readText()); assertFalse("cashews" in card()!!.readText())
        // for the call test that follows
        ui { m.save(m.person("anu")!!.withFollowUps(listOf(FollowUp(LocalDate.now().plusDays(3).toString(), "Return her umbrella")))) }; until("a reminder for the call") { com.adabala.parichayalu.data.Vault.shared(app).get("anu")!!.followUps.size == 1 }
        }

        assertTrue(wrong.joinToString("\n", "${wrong.size} parts went wrong:\n"), wrong.isEmpty())
    }
}
