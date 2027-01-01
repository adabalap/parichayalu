package com.adabala.parichayalu

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.adabala.parichayalu.calls.Ways
import com.adabala.parichayalu.core.Backup
import com.adabala.parichayalu.core.Countries
import com.adabala.parichayalu.core.Country
import com.adabala.parichayalu.core.Edit
import com.adabala.parichayalu.core.Finding
import com.adabala.parichayalu.core.Lessons
import com.adabala.parichayalu.core.Talks
import com.adabala.parichayalu.core.Tidy
import com.adabala.parichayalu.core.Trait
import com.adabala.parichayalu.core.Way
import com.adabala.parichayalu.core.anniversary
import com.adabala.parichayalu.core.partner
import com.adabala.parichayalu.core.sim
import com.adabala.parichayalu.core.Wish
import com.adabala.parichayalu.core.Wishes
import com.adabala.parichayalu.core.has
import com.adabala.parichayalu.core.main
import com.adabala.parichayalu.core.By
import com.adabala.parichayalu.core.FollowUp
import com.adabala.parichayalu.core.Insight
import com.adabala.parichayalu.core.Insights
import com.adabala.parichayalu.core.Splits
import com.adabala.parichayalu.core.followUps
import com.adabala.parichayalu.core.withFollowUps
import com.adabala.parichayalu.core.BackupException
import com.adabala.parichayalu.core.Calendar
import com.adabala.parichayalu.core.Past
import com.adabala.parichayalu.core.Contact
import com.adabala.parichayalu.core.ContactBook
import com.adabala.parichayalu.core.ContactsCsv
import com.adabala.parichayalu.core.Duplicate
import com.adabala.parichayalu.core.Entry
import com.adabala.parichayalu.core.Brain
import com.adabala.parichayalu.core.Caller
import com.adabala.parichayalu.core.Cue
import com.adabala.parichayalu.data.Callers
import com.adabala.parichayalu.data.SharedNames
import com.adabala.parichayalu.core.Elsewhere
import com.adabala.parichayalu.core.ARCHIVED
import com.adabala.parichayalu.core.archive
import com.adabala.parichayalu.core.archived
import com.adabala.parichayalu.core.isArchive
import com.adabala.parichayalu.core.restore
import com.adabala.parichayalu.core.Rule
import com.adabala.parichayalu.core.Shared
import com.adabala.parichayalu.data.Medha
import com.adabala.parichayalu.data.MedhaException
import com.adabala.parichayalu.data.MedhaState
import com.adabala.parichayalu.core.ImportProblem
import com.adabala.parichayalu.core.ImportResult
import com.adabala.parichayalu.core.Name
import com.adabala.parichayalu.core.Phones
import com.adabala.parichayalu.core.Merger
import com.adabala.parichayalu.core.Search
import kotlinx.coroutines.Job
import com.adabala.parichayalu.calls.CallHistory
import com.adabala.parichayalu.calls.Line
import com.adabala.parichayalu.core.CallEntry
import com.adabala.parichayalu.core.CallKind
import com.adabala.parichayalu.core.Telugu
import com.adabala.parichayalu.core.Tone
import com.adabala.parichayalu.core.Tones
import com.adabala.parichayalu.core.tidy
import com.adabala.parichayalu.data.Ringer
import com.adabala.parichayalu.core.UndoResult
import com.adabala.parichayalu.core.Upcoming
import com.adabala.parichayalu.core.VCard
import com.adabala.parichayalu.core.card
import com.adabala.parichayalu.data.AutoBackup
import com.adabala.parichayalu.data.HomeScreen
import com.adabala.parichayalu.data.PhoneContacts
import com.adabala.parichayalu.data.PhonePerson
import com.adabala.parichayalu.data.PhoneSync
import com.adabala.parichayalu.data.Trail
import com.adabala.parichayalu.data.Vault
import com.adabala.parichayalu.ui.Look
import com.adabala.parichayalu.ui.Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.Executors

sealed interface Screen {
    data object Home : Screen
    data class People(val focus: Boolean = false, val group: String? = null) : Screen
    /** [noting] opens straight on writing a note. */
    data class Person(val id: String, val noting: Boolean = false, val words: String = "") : Screen
    /** [photo] is a picture to crop for them straight away. [base] is how they were, when [contact] is an edit picked up again. */
    data class Edit(val contact: Contact, val isNew: Boolean, val photo: Uri? = null, val base: Contact = contact, /** Something already typed about them, to read into the boxes. */ val line: String = "") : Screen
    data object Bring : Screen
    data object Pick : Screen
    data object Same : Screen
    data class Compare(val pair: Duplicate) : Screen
    data object History : Screen
    data object Trash : Screen
    data object Groups : Screen
    data object About : Screen
    data object Demo : Screen
    data object Settings : Screen
    data object Organise : Screen
    data object Log : Screen
    data object Default : Screen
    data object Arrivals : Screen
    data class Qr(val id: String) : Screen
    /** Changes to many people, each one shown before it happens. */
    /** [offers] come from other apps, so whatever is unticked isn't offered again. */
    data class Preview(val title: String, val edits: List<com.adabala.parichayalu.core.Edit>, val offers: Boolean = false, val retire: List<String> = emptyList()) : Screen
    data object Tidy : Screen
    data object Rules : Screen
    data class Rule(val rule: com.adabala.parichayalu.core.Rule) : Screen
    data object Medha : Screen
    data object Readers : Screen
    data object Sync : Screen
    /** What would change in one account, before the first time. */
    data class Outgoing(val account: com.adabala.parichayalu.data.PhoneAccount, val edits: List<com.adabala.parichayalu.core.CardEdit>) : Screen
    data object AddCall : Screen
    data class Review(val plan: com.adabala.parichayalu.core.SheetPlan) : Screen
    data object Fonts : Screen
    data object Calls : Screen
    /** [key] opens straight on choosing someone for that key. */
    data class Speed(val key: Char? = null) : Screen
    /** A song on its way to becoming a ringtone. [whose] is null when another app shared it. */
    data class Clip(val uri: Uri, val whose: Whose?) : Screen
    /** [asked] tells two requests for the same number apart, so the second one fills the keypad again. */
    data class Keypad(val number: String = "", val asked: Long = System.nanoTime()) : Screen
    data class Members(val group: String) : Screen
    data class Problems(val list: List<ImportProblem>) : Screen
}

enum class Export(val file: String, val mime: String) {
    VCARD("Parichayalu.vcf", "text/x-vcard"), GOOGLE("Parichayalu-Google.csv", "text/csv"), OUTLOOK("Parichayalu-Outlook.csv", "text/csv"), EXCEL("Parichayalu.xlsx", com.adabala.parichayalu.core.Sheet.MIME),
    /** Not people: the page that opens a backup on a computer. */
    OPENER("Open Parichayalu backup.html", "text/html")
}

/** A short message at the bottom of the screen, with an optional action. */
data class Notice(val text: String, val action: String? = null, val run: () -> Unit = {})

/** Whose ringtone it is. */
sealed interface Whose {
    data class Person(val id: String) : Whose
    data class Group(val name: String) : Whose
}


/** Tiles have no real limit. This one only keeps Home quick. */
const val SEATS = 120

/** Sent by the call screen: choose someone to bring into the call. */
const val ADD_CALL = "com.adabala.parichayalu.ADD_CALL"

class AppModel(app: Application) : AndroidViewModel(app) {
    private val context: Context get() = getApplication()
    private val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher() // one writer, always
    private val outside = Executors.newSingleThreadExecutor().asCoroutineDispatcher() // the phone's own contacts are slow, so the book never waits for them
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val phone = PhoneContacts(app)
    private val sync = PhoneSync(app)
    private val accountBook = com.adabala.parichayalu.data.PhoneAccounts(app)
    private var vault: Vault? = null
    private var book: ContactBook? = null
    private var phones = Phones()

    val stack = mutableStateListOf<Screen>(Screen.Home)
    var ready by mutableStateOf(false); private set
    var locked by mutableStateOf(false); private set
    /** Everyone in the book, archived people too. For caller ID, looking someone up, backups and exports. */
    var everyone by mutableStateOf<List<Contact>>(emptyList()); private set
    /** The people in use. Every list, group, search, suggestion and tidy-up works from this, so archived people can't slip into one. */
    var people by mutableStateOf<List<Contact>>(emptyList()); private set
    var archive by mutableStateOf<List<Contact>>(emptyList()); private set
    private var oldSearch by mutableStateOf(Search(emptyList()))
    fun findArchived(query: String): List<Contact> = if (query.isBlank()) archive else oldSearch.find(query).filter { it.id !in inUse && person(it.id) != null }
    fun putAway(list: List<Contact>) { val l = list.filter { !it.archived }; if (l.isNotEmpty()) saveAll(l.map { it.archive() }, if (l.size == 1) "${l[0].label} archived" else "${l.size} people archived") }
    fun bringBack(list: List<Contact>) { val l = list.filter { it.archived }; if (l.isNotEmpty()) saveAll(l.map { it.restore() }, if (l.size == 1) "${l[0].label} is back" else "${l.size} people are back") }
    /** The starred few on Home, up to eight. */
    var close by mutableStateOf<List<Contact>>(emptyList()); private set
    var groups by mutableStateOf<List<String>>(emptyList()); private set
    private var search by mutableStateOf(Search(emptyList()))

    /** The index catches up a moment after a change, so anyone archived or deleted meanwhile is left out here. */
    fun find(query: String): List<Contact> = if (query.isBlank()) people else search.find(query).filter { it.id in inUse }
    private var inUse: Set<String> = emptySet()
    var duplicates by mutableStateOf<List<Duplicate>>(emptyList()); private set
    var upcoming by mutableStateOf<List<Upcoming>>(emptyList()); private set
    var lapsed by mutableStateOf<List<Contact>>(emptyList()); private set
    var history by mutableStateOf<List<Past>?>(null); private set
    var phonePeople by mutableStateOf<List<PhonePerson>?>(null); private set
    /** What the app is busy with, or null. */
    var busy by mutableStateOf<String?>(null); private set
    var notice by mutableStateOf<Notice?>(null)
    /** A backup waiting for its passphrase. */
    var sealed by mutableStateOf<java.io.File?>(null)
    var teluguLetters by mutableStateOf(prefs.getBoolean("telugu", true)); private set
    var sharing by mutableStateOf(prefs.getBoolean("sharing", false)); private set
    var sharedCount by mutableStateOf<Int?>(null); private set
    var lastBackup by mutableStateOf(prefs.getString("backup", null)); private set
    private val notSame = prefs.getStringSet("notSame", emptySet())!!.toMutableSet()


    fun open() = viewModelScope.launch {
        locked = false
        try {
            val began = android.os.SystemClock.elapsedRealtime()
            withContext(io) { vault = Vault.shared(context).also { book = ContactBook(it) } }
            refresh()
            Trail.note("Opened ${people.size} people in ${android.os.SystemClock.elapsedRealtime() - began} ms")
        } catch (e: Exception) {
            Trail.fault("opening the book", e.cause ?: e)
            locked = true
        }
        draft = withContext(Dispatchers.IO) { drafts.read() }
        ready = true; loadIdeas(); finish(); if (com.adabala.parichayalu.data.Alarm.onDone == null) com.adabala.parichayalu.data.Alarm.onDone = atDone
    }
    private val atDone: () -> Unit = { viewModelScope.launch { finish() } }
    override fun onCleared() { if (com.adabala.parichayalu.data.Alarm.onDone === atDone) com.adabala.parichayalu.data.Alarm.onDone = null; io.close(); outside.close() }

    // ---------- an edit that was cut short ----------
    private val drafts = com.adabala.parichayalu.data.Drafts(app)
    /** An edit that was neither saved nor given up: another app or a notice came in between, or Android closed this one. */
    var draft by mutableStateOf<com.adabala.parichayalu.data.Draft?>(null); private set
    private var drafting: Job? = null
    /** Called as someone types. Null when it's saved or given up. */
    fun keepDraft(d: com.adabala.parichayalu.data.Draft?) {
        if (d == null && draft == null) return
        draft = d; drafting?.cancel()
        drafting = viewModelScope.launch { if (d != null) kotlinx.coroutines.delay(600); withContext(io) { runCatching { drafts.write(d) }.onFailure { Trail.fault("keeping an unfinished edit", it) } } }
    }
    fun resume(d: com.adabala.parichayalu.data.Draft) = go(Screen.Edit(d.now, d.isNew, base = if (d.isNew) d.was else person(d.was.id) ?: d.was))

    fun startNewBook() = viewModelScope.launch { withContext(io) { Vault.setAside(context) }; open() }

    // ---------- moving around ----------
    fun go(s: Screen) { if (s is Screen.People) browse = Browse(if (s.group == com.adabala.parichayalu.ui.EVERYONE) null else s.group ?: family.takeIf { f -> !s.focus && people.any { f in it.groups } }, s.focus); stack += s }
    /** What People is showing. */
    var browse by mutableStateOf(Browse(null)); private set
    /** Opens People on a particular few. */
    fun look(title: String, ids: Set<String>, pick: Boolean = false) { tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE), stay = false); browse = Browse(null, only = title to ids).also { if (pick) it.picked = ids } }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Top-level screens sit directly on Home, so Back always leads there. */
    fun tab(s: Screen, stay: Boolean = true) { home(); if (s != Screen.Home) go(s); if (s is Screen.People && stay && !s.focus) lately = browse }
    /** The list last chosen in People, as it was left. A search from Home or a passing few don't replace it. */
    private var lately: Browse? = null
    /** The People tab: back to where they were. [again] is a tap while already there, which starts afresh. */
    fun openPeople(again: Boolean = false) {
        val b = lately?.takeIf { !again && it.only == null && (it.group == null || it.group in groups) } ?: return tab(Screen.People())
        home(); b.query = ""; b.answer = null; b.picked = emptySet(); browse = b; stack += Screen.People()
    }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Goes home when work started on [from] ends, unless the person has moved on in the meantime. */
    private fun homeFrom(from: Screen) { if (stack.last() == from) home() }
    fun person(id: String?) = everyone.firstOrNull { it.id == id }
    /** Whoever [id] was joined into, if they were. */
    private fun current(id: String): Contact? { var at = id; val into = prefs.getStringSet("joined", null).orEmpty().associate { it.substringBefore(' ') to it.substringAfter(' ') }; repeat(20) { person(at)?.let { return it }; at = into[at] ?: return null }; return null }

    // ---------- one line about someone ----------
    private var reader = com.adabala.parichayalu.core.OneLine(emptyList())
    /** "Ravi plumber KPHB 98480 00077" as a person. Nothing is saved. */
    fun read(line: String): Contact = person(reader.read(line))
    private fun person(d: com.adabala.parichayalu.core.OneLine.Draft) = Contact(name = Name(given = d.given, family = d.family), phones = d.phones.map { Entry(it, "mobile") }, emails = listOf(d.email).filter { it.isNotEmpty() }.map { Entry(it) },
        jobTitle = d.work, company = d.company, addresses = if (d.area.isEmpty()) emptyList() else listOf(com.adabala.parichayalu.core.Address(extended = d.area)), groups = d.groups, notes = listOf(d.note).filter { it.isNotEmpty() },
        websites = listOf(d.web).filter { it.isNotEmpty() }.map { Entry(it) }, nicknames = listOf(d.nickname).filter { it.isNotEmpty() }, dates = listOf(Entry(d.birthday, "birthday"), Entry(d.anniversary, com.adabala.parichayalu.core.ANNIVERSARY)).filter { it.value.isNotEmpty() })

    /** [who] is what Medha made of a line, [placed] the boxes it filled better than the rules, and [group] one it only suggests. */
    class Reading(val who: Contact, val placed: List<String>, val group: String?)
    private val readings = kotlinx.coroutines.sync.Mutex()
    /** Medha is slow and uses battery, so it's asked only when the rules had to guess. */
    fun worthAsking(line: String) = medhaReady && line.length in 8..700 && !reader.read(line).sure
    /** One line at a time. Null when Medha has nothing to add, or can't be reached: the rules' reading then stands. */
    suspend fun readWell(line: String): Reading? = readings.withLock {
        val rules = reader; val list = groups; val brain = Brain(medhaFull, medha)
        try { withContext(Dispatchers.IO) { brain.fill(line, rules.read(line), list, LocalDate.now(), rules::split) }?.let { Reading(person(it.draft), it.placed, it.group) } }
        catch (e: MedhaException) { e.state?.let { medhaState = it }; null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Trail.fault("Medha reading a line", e); null }
    }

    // ---------- rules ----------
    var rules by mutableStateOf(readRules()); private set
    private fun readRules() = prefs.getString("rules", "")!!.split('\u001e').mapNotNull { r -> r.lines().takeIf { it.size > 2 }?.let { l -> Rule.read(l.drop(2).joinToString("\n"), l[0], l[1] == "auto") } }
    private fun keepRules(l: List<Rule>) { rules = l; prefs.edit().putString("rules", l.joinToString("\u001e") { it.id + "\n" + (if (it.auto) "auto" else "") + "\n" + it.write() }).apply() }
    fun keepRule(r: Rule) {
        // "from now on" starts now: everyone already here has met the rule
        if (r.auto && rules.none { it.id == r.id && it.auto }) prefs.edit().putStringSet("met", everyone.map { it.id }.toSet()).apply()
        keepRules(if (rules.any { it.id == r.id }) rules.map { if (it.id == r.id) r else it } else rules + r)
    }
    fun dropRule(id: String) { val old = rules; keepRules(rules.filter { it.id != id }); notice = Notice("Rule removed", "Undo") { keepRules(old) } }
    /** How many it fits, and what would change. */
    fun tryRule(r: Rule): Pair<Int, List<Edit>> { val l = people; return l.count { r.fits(it, phones) } to l.mapNotNull { r.run(it, phones) } }
    fun runRule(r: Rule) {
        work(null) {
            val (_, edits) = withContext(Dispatchers.Default) { tryRule(r) }
            if (r.deletes) { val ids = people.filter { r.fits(it, phones) }.map { it.id }.toSet(); if (ids.isEmpty()) notice = Notice("It fits nobody") else { look(r.title, ids, pick = true); notice = Notice("Check who is selected, then tap Delete at the top") } }
            else if (edits.isEmpty()) notice = Notice("Nobody needs this right now") else go(Screen.Preview(r.title, edits))
        }
    }
    /** Kept rules meet people added since. Each person is met once, so an undo is respected. */
    private suspend fun newcomers(list: List<Contact>) {
        val autos = rules.filter { it.auto }; if (autos.isEmpty()) return
        val met = prefs.getStringSet("met", null).orEmpty(); val fresh = list.filter { it.id !in met }; if (fresh.isEmpty()) return
        prefs.edit().putStringSet("met", list.map { it.id }.toSet()).apply()
        val edits = withContext(Dispatchers.Default) { fresh.filter { !it.archived }.mapNotNull { c -> var x = c; autos.forEach { r -> r.run(x, phones)?.let { x = it.after } }; com.adabala.parichayalu.core.edit(c, x) } }
        change(edits, if (edits.size == 1) "Your rule tidied ${edits[0].after.label}" else "Your rules tidied ${edits.size} new people")
    }

    // ---------- Medha, on this phone ----------
    private val medha = Medha(app)
    var medhaState by mutableStateOf(if (medha.hasKey) MedhaState.CHECKING else MedhaState.OFF); private set
    val medhaReady get() = medhaState == MedhaState.READY
    var medhaPort by mutableStateOf(medha.port); private set
    var thinking by mutableStateOf(false); private set
    private var thought: kotlinx.coroutines.Job? = null
    fun checkMedha() { viewModelScope.launch { if (medha.hasKey && medhaState != MedhaState.READY) medhaState = MedhaState.CHECKING; medhaState = withContext(Dispatchers.IO) { medha.state() } } }
    fun connectMedha(port: Int, key: String) { viewModelScope.launch { withContext(Dispatchers.IO) { medha.keep(port, key) }; medhaPort = port; checkMedha() } }
    fun medhaInvitation() = medha.invitation()
    fun medhaAnswered(data: android.content.Intent?) { viewModelScope.launch { if (withContext(Dispatchers.IO) { medha.accept(data) }) { medhaPort = medha.port; checkMedha() } else notice = Notice("Medha wasn't connected") } }
    fun forgetMedha() { medha.forget(); medhaPort = medha.port; medhaState = MedhaState.OFF }
    var medhaFull by mutableStateOf(medha.full); private set
    fun letMedhaSee(all: Boolean) { medhaFull = all; medha.full = all }

    // ---------- the brief on Home ----------
    /** Medha's words for the day, or null when it has none and the app should use its own. */
    var briefing by mutableStateOf<String?>(null); private set
    /** Things Medha found in notes that seem still to be done. */
    var ideas by mutableStateOf<List<Brain.Idea>>(emptyList()); private set
    private var told = ""
    private var telling: kotlinx.coroutines.Job? = null
    /** Runs quietly when Home is showing and something has changed. Each note is read once, so it costs little battery. */
    fun tellMe(facts: List<String>) {
        if (!medhaReady) { if (medhaState != MedhaState.CHECKING) { briefing = null; told = "" }; return }
        val hour = java.time.LocalTime.now().hour; val now = facts.joinToString("\n") + hour / 6
        if (now == told && telling?.isActive != false) return
        if (now != told) briefing = null
        telling?.cancel()
        telling = viewModelScope.launch {
            kotlinx.coroutines.delay(900)
            try {
                val brain = Brain(medhaFull, medha)
                if (facts.isNotEmpty() && now != told) { val name = person(me)?.name?.given.orEmpty(); val part = if (hour < 12) "this morning" else if (hour < 17) "this afternoon" else "this evening"
                    val said = withContext(Dispatchers.IO) { brain.brief(facts.take(8), part, name) }; briefing = said.ifBlank { null } }
                told = now; readNotes(brain)
            } catch (e: MedhaException) { e.state?.let { medhaState = it } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Trail.fault("the brief", e) }
        }
    }
    private suspend fun readNotes(brain: Brain) {
        while (true) {
            val read = prefs.getStringSet("notesRead", null).orEmpty()
            fun mark(c: Contact) = c.id.take(8) + c.notes.hashCode()
            val some = people.filter { c -> c.notes.any { it.length > 8 } && (medhaFull || c.privacy != com.adabala.parichayalu.core.Privacy.PRIVATE) && mark(c) !in read }.take(10); if (some.isEmpty()) return
            val found = withContext(Dispatchers.IO) { brain.ideas(some, LocalDate.now()) }
            prefs.edit().putStringSet("notesRead", read + some.map(::mark)).apply()
            if (found.isNotEmpty()) keepIdeas(ideas + found)
        }
    }
    /** They come from notes, so they are sealed like the book. */
    private fun keepIdeas(l: List<Brain.Idea>) { ideas = l.takeLast(30); val text = ideas.joinToString("\n") { it.id + "\t" + it.day + "\t" + it.what }; viewModelScope.launch(Dispatchers.IO) { runCatching { prefs.edit().putString("ideas", android.util.Base64.encodeToString(Vault.seal(text.toByteArray()), android.util.Base64.NO_WRAP)).apply() } } }
    private suspend fun loadIdeas() { val s = prefs.getString("ideas", null) ?: return; ideas = withContext(Dispatchers.IO) { runCatching { String(Vault.unseal(android.util.Base64.decode(s, android.util.Base64.NO_WRAP))) }.getOrDefault("") }.lines().mapNotNull { l -> l.split('\t', limit = 3).takeIf { it.size == 3 }?.let { Brain.Idea(it[0], it[2], it[1]) } } }
    fun dropIdea(i: Brain.Idea) = keepIdeas(ideas - i)

    var briefOn by mutableStateOf(prefs.getBoolean("brief", true)); private set
    fun showBrief(on: Boolean) { briefOn = on; prefs.edit().putBoolean("brief", on).apply() }
    /** Lets Medha place a line the plain rules couldn't, such as "ring the plumber after lunch". Falls back to [q]. */
    fun reconsider(text: String, q: Cue, done: (Cue) -> Unit) {
        if (!medhaReady || q.people.size == 1 && !Cue.vague(text, q)) { done(q); return }
        val list = people; val self = person(me)
        thinking = true
        viewModelScope.launch {
            val better = withContext(Dispatchers.IO) { runCatching { Brain(medhaFull, medha).understand(text, list, java.time.LocalDateTime.now(), self) }.getOrNull() }
            thinking = false; done(better ?: q)
        }
    }
    fun recall(c: Contact, done: (String) -> Unit) {
        val last = callsWith(c).firstOrNull()?.let { "last call: ${when (it.kind) { CallKind.OUTGOING -> "you called them"; CallKind.MISSED -> "you missed theirs"; CallKind.DECLINED -> "you declined theirs"; else -> "they called you" }}, ${com.adabala.parichayalu.ui.whenCalled(it.at)}" }.orEmpty()
        ponder({ it.recall(c, last, LocalDate.now()) }) { done(it.ifEmpty { "There isn't enough written down yet." }) }
    }

    /** What to do with a line said to Home: a question is asked, an order to change many people becomes a rule, and anything else is returned to be kept. */
    fun hear(text: String): Cue? {
        if (Cue.asks(text) || wish(text)?.let { it.act == null && it.people.isNotEmpty() } == true && Cue.who(text, people, person(me)).size != 1) { tab(Screen.People(group = com.adabala.parichayalu.ui.EVERYONE), stay = false); browse.query = text.trimEnd('?', ' '); if (medhaReady && wish(browse.query)?.people.isNullOrEmpty()) askMedha(browse); return null }
        if (Cue.orders(text)) { if (medhaReady) writeRule(text) else go(Screen.Rules); return null }
        return Cue.read(text, people, java.time.LocalDateTime.now(), person(me))
    }
    /** "Call mom" with no day means today. Words with no day and nothing to do are a note. */
    fun keep(q: Cue, p: Contact) = note(p, q.what, q.on.ifEmpty { if (q.act == com.adabala.parichayalu.core.Deed.OTHER) null else LocalDate.now().toString() }?.let(LocalDate::parse), q.at)
    private fun finish() {
        val keys = com.adabala.parichayalu.data.Alarm.finished(context); if (keys.isEmpty() || !ready) return
        val list = com.adabala.parichayalu.data.Alarm.without(everyone, keys)
        if (list.isNotEmpty()) saveAll(list, "Done"); com.adabala.parichayalu.data.Alarm.forget(context, keys)
    }

    fun stopThinking() { thought?.cancel(); thinking = false }

    /** One thought at a time, never on the main thread, and nothing it returns is applied here. */
    private fun <T> ponder(ask: (Brain) -> T, done: (T) -> Unit) {
        thought?.cancel(); thinking = true
        thought = viewModelScope.launch {
            val me = coroutineContext[kotlinx.coroutines.Job]
            try { done(withContext(Dispatchers.IO) { ask(Brain(medhaFull, medha)) }) }
            catch (e: MedhaException) { e.state?.let { medhaState = it }; notice = Notice(e.message!!) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { Trail.fault("asking Medha", e); notice = Notice("Medha couldn't do that just now") }
            finally { if (thought === me) thinking = false }
        }
    }
    /** Whether Medha is worth offering for these words. Three are enough for a question. */
    fun canAsk(words: String, nobody: Boolean) = medhaReady && words.trim().split(' ').size >= if (nobody) 2 else if (Cue.asks(words)) 3 else 4
    fun askMedha(b: Browse) {
        val q = b.query; val f = wishes?.finder ?: return; val began = System.currentTimeMillis()
        ponder({ brain -> try { brain.seek(q, f) } catch (e: MedhaException) { if (e.message == Medha.TOO_LONG) brain.seek(q, f, 2500) else throw e } }) { a ->
            b.answer = q to a
            // how it went, and nothing of what was asked
            Trail.note("Medha search: ${a.clues.joinToString("+") { it.kind.name.lowercase() }.ifEmpty { "no clues" }}${if (a.read) ", read notes" else ""}, ${a.people.size} found, ${(System.currentTimeMillis() - began) / 100 / 10.0} s")
        }
    }
    /** The same question without one of its parts. The book answers this by itself. */
    fun loosen(b: Browse, clue: com.adabala.parichayalu.core.Clue) {
        val was = b.answer ?: return; val q = was.first; val a = was.second; val f = wishes?.finder ?: return; val left = a.clues - clue
        if (left.isEmpty()) { b.answer = null; b.query = "" } else b.answer = q to com.adabala.parichayalu.core.Brain.Answer(f.find(left).map { it.id }, "", left, a.missing.filter { m -> left.any { it.text == m } })
    }
    /** How far back the call list goes, when that isn't far enough for the answer. */
    fun shortCalls(a: com.adabala.parichayalu.core.Brain.Answer): Long? = wishes?.finder?.short(a.clues)
    /** Offers a couple's anniversary to the other half, who usually has none written down. */
    fun offerCouple(p: Contact, before: Contact?) {
        val day = p.anniversary; if (day.isEmpty() || day == before?.anniversary) return
        val half = p.partner(people)?.takeIf { it.anniversary.isEmpty() } ?: return; val name = half.name.given.ifEmpty { half.label }
        notice = Notice("It's $name's anniversary too.", "Add for $name") { person(half.id)?.let { h -> save(h.copy(dates = h.dates + Entry(day, com.adabala.parichayalu.core.ANNIVERSARY)), "Added for $name") } }
    }
    /** What the call screen shows of someone's notes. */
    var callNotes by mutableStateOf(com.adabala.parichayalu.calls.CallNotes.of(prefs)); private set
    fun showNotes(n: com.adabala.parichayalu.calls.CallNotes) { callNotes = n; prefs.edit().putString("callNotes", n.name).apply() }
    fun writeRule(words: String) { val g = groups; ponder({ it.rule(words, g, java.util.UUID.randomUUID().toString()) }) { r -> if (r == null) notice = Notice("Medha couldn't turn that into a rule. Try other words, or make it yourself.", "Rules") { go(Screen.Rules) } else go(Screen.Rule(r)) } }
    fun sortNote(p: Contact, text: String, done: (List<Brain.Found>) -> Unit) = ponder({ it.sort(text, p, LocalDate.now(), java.time.LocalDateTime.now()) }, done)
    fun guess(word: String, names: List<String>, done: (com.adabala.parichayalu.core.Spot?) -> Unit) = ponder({ it.guess(word, names) }, done)
    fun draft(p: Contact, about: String, done: (String) -> Unit) { val from = person(me)?.let { it.name.given.ifEmpty { it.label } }.orEmpty(); ponder({ it.message(p, about, from) }, done) }

    // ---------- keeping a large book tidy ----------
    /** What could be put right, most useful first. */
    var untidy by mutableStateOf<List<Finding>>(emptyList()); private set
    /** Things the person said are fine as they are. */
    private var fine: Set<String>
        get() = prefs.getStringSet("fine", null).orEmpty()
        set(v) { prefs.edit().putStringSet("fine", v).apply() }
    fun fine(f: Finding) { fine = fine + f.key.substringBeforeLast(' ', f.key); untidy = untidy - f }
    var tidySeen by mutableStateOf(prefs.getInt("tidySeen", 0)); private set
    /** Home mentions tidying only when there is more to do than last time. */
    fun sawTidy() { tidySeen = untidy.size; prefs.edit().putInt("tidySeen", tidySeen).apply() }

    /** Where Home is scrolled to, kept while someone is open. */
    val homeList = androidx.compose.foundation.lazy.LazyListState()
    var talks by mutableStateOf(Talks(emptyList(), emptyList(), phones)); private set
    private var wishes: Wishes? = null
    private suspend fun listen() {
        val list = people; val log = calls.orEmpty(); val s = search
        talks = withContext(Dispatchers.Default) { Talks(list, log, phones) }; wishes = Wishes(s, log, phones, System.currentTimeMillis(), java.time.ZoneId.systemDefault())
    }
    /** A plain request such as "not called in 6 months", or null when the words are just a search. */
    fun wish(text: String): Wish? = wishes?.read(text)
    fun fits(c: Contact, traits: Set<Trait>) = traits.all { when (it) { Trait.NEW -> isNew(c.id); Trait.EDITED -> stamps[c.id]?.justEdited(System.currentTimeMillis()) == true; else -> c.has(it, phones, talks) } }

    /** When people were added and last changed. */
    var stamps by mutableStateOf<Map<String, com.adabala.parichayalu.core.Stamp>>(emptyMap()); private set
    fun isNew(id: String) = stamps[id]?.isNew(System.currentTimeMillis()) == true
    private suspend fun readStamps() { val v = vault ?: return; val now = withContext(io) { v.stamps() }; if (now != stamps) stamps = now }
    /** Someone's page was opened, so they are no longer news. */
    fun looked(id: String) { if (stamps[id]?.seen(System.currentTimeMillis()) == true) work(null) { withContext(io) { vault!!.looked(id) }; readStamps() } }

    /** Makes a change to many people at once. One undo takes it all back. */
    fun change(edits: List<Edit>, done: String, retire: List<String> = emptyList()) {
        edits.forEach { removed(it.before, it.after) }
        // a group whose people have all moved on isn't kept just because it was made by hand
        if (retire.isNotEmpty()) { val now = edits.associate { it.after.id to it.after }; val used = everyone.flatMap { (now[it.id] ?: it).groups }.toSet(); made = made - retire.filter { it !in used }.toSet() }
        if (edits.isNotEmpty()) saveAll(edits.map { it.after }, done)
    }
    fun coded(list: List<Contact>): List<Edit> = list.mapNotNull { c -> com.adabala.parichayalu.core.edit(c, c.copy(phones = c.phones.map { e -> com.adabala.parichayalu.core.withCode(e.value, phones)?.let { e.copy(value = it) } ?: e })) }

    /** Saves an edit, then offers the same change for everyone else it fits. */
    /** Numbers and emails the person has taken out here, or said no to. Other apps' copies of them are never offered again. */
    private var refused: Set<String>
        get() = prefs.getStringSet("refused", null).orEmpty()
        set(v) { prefs.edit().putStringSet("refused", v).apply() }
    private fun removed(before: Contact, now: Contact) { val no = Elsewhere.refused(before, now, phones); if (no.isNotEmpty()) refused = refused + no }
    /** Turns down what [edits] would have added. */
    fun refuse(edits: List<Edit>) { edits.forEach { removed(it.after, it.before) }; synced = synced?.let { s -> val ids = edits.map { it.before.id }.toSet(); s.copy(more = s.more.filter { it.before.id !in ids }) } }

    fun saveEdit(before: Contact, now: Contact, then: () -> Unit) {
        removed(before, now)
        val others = people
        save(now) { then() }
        viewModelScope.launch {
            val l = withContext(Dispatchers.Default) { runCatching { Lessons.learn(before, now, others, phones) }.getOrNull() } ?: return@launch
            notice = Notice(l.title, "Fix too") { go(Screen.Preview(l.title, l.edits)) }
        }
    }

    // ---------- where people are, and how they like to be called ----------
    var home by mutableStateOf(Countries.home); private set
    fun liveIn(c: Country) { Countries.home = c; home = c; phones = Phones(); prefs.edit().putString("country", c.iso).apply(); work(null) { withContext(io) { vault?.let { book = ContactBook(it) } } }; settle() }
    /** How to call people whose number is from another country, unless they have a way of their own. */
    var whenAbroad by mutableStateOf(Way.entries.firstOrNull { it.name == prefs.getString("abroad", null) } ?: Way.WHATSAPP); private set
    fun callAbroad(w: Way) { whenAbroad = w; prefs.edit().putString("abroad", w.name).apply() }
    fun abroad(c: Contact): Country? = com.adabala.parichayalu.core.abroad(c, phones)
    fun hasApp(w: Way) = Ways.installed(context, w)
    /** An app that isn't on this phone can't be anyone's way. */
    fun wayFor(c: Contact): Way = com.adabala.parichayalu.core.wayFor(c, whenAbroad, phones).takeIf(::hasApp) ?: Way.PHONE

    /** The SIMs in this phone, when there is a choice. */
    var sims by mutableStateOf<List<com.adabala.parichayalu.calls.Hub.Card>>(emptyList()); private set
    fun readSims() { sims = com.adabala.parichayalu.calls.Hub.cards(context).takeIf { it.size > 1 }.orEmpty() }
    /** Dials from [sim], or from the one chosen for whoever has this number. */
    fun dial(from: Context, number: String, sim: Int? = null): Boolean = Line.call(from, number, sim ?: who(number)?.sim)
    /** Calls someone their own way. */
    fun call(from: Context, c: Contact, way: Way = wayFor(c), number: String? = c.main) {
        if (number == null) return
        if (way == Way.PHONE) { if (!dial(from, number, c.sim)) notice = Notice("This device can't make calls"); return }
        work(null) {
            val full = phones.normalize(number)
            val i = withContext(Dispatchers.IO) { runCatching { Ways.direct(context, way, full) }.onFailure { Trail.fault("looking for ${way.title}", it) }.getOrNull() }
            fun open(l: List<android.content.Intent>) = l.any { Ways.start(from, it) }
            // an app that ignored its own entry once will go on doing so, until it is updated
            val app = i?.`package`?.let { Ways.version(context, it) }; val key = "ignores " + way.name; val ignores = app != null && prefs.getString(key, null) == app
            if (ignores) Trail.note("${way.title}: this version ignores calls from other apps")
            if (i == null) Trail.note("${way.title}: no entry for this number on the phone")
            handOver(way, c, if (i == null || ignores) null else ({ Ways.start(from, i) }), { Ways.link(context, way, full).any { l -> Ways.start(from, l).also { if (it) Trail.note("${way.title}: link ${l.data?.scheme}://${l.data?.host}") } } }, { full.startsWith("+") && open(Ways.chat(context, way, full)) }, { prefs.edit().putString(key, app).apply() }) { dial(from, number, c.sim) }
        }
    }

    /** True while this app's own window is the one being used. */
    var inFront = false
    /** Runs [start] and says whether another app really took over. Some only flash past, so it looks twice. */
    private suspend fun tookOver(start: () -> Boolean): Boolean {
        if (!start()) return false
        for (n in 1..30) { if (!inFront) { kotlinx.coroutines.delay(700); return !inFront }; kotlinx.coroutines.delay(100) }
        return false
    }
    /**
     * Starts a call in another app and makes sure something came of it. Android reports success even when the other app quietly ignores
     * the request, as WhatsApp 2.26 does. So this goes from best to worst: [direct] rings at once, [link] asks first, [chat] leaves the
     * tap to the person, and then there is the [phone]. [ignored] is told when the app took [direct] and did nothing.
     */
    suspend fun handOver(way: Way, c: Contact, direct: (() -> Boolean)?, link: () -> Boolean, chat: () -> Boolean, ignored: () -> Unit, phone: () -> Unit) {
        val app = way.title.substringBefore(' ')
        if (direct != null) {
            val opening = Notice("Opening ${way.title}"); notice = opening; val ok = tookOver(direct); if (notice === opening) notice = null
            if (ok) { Trail.note("${way.title}: opened"); return }
            Trail.note("${way.title}: did nothing with its own entry"); ignored()
        }
        if (tookOver(link)) { Trail.note("${way.title}: opened by its link"); return }
        if (chat()) { Trail.note("${way.title}: opened the chat"); android.widget.Toast.makeText(context, if (way == Way.WHATSAPP_VIDEO) "Tap the video icon at the top to call" else "Tap the call icon at the top to call", android.widget.Toast.LENGTH_LONG).show(); return }
        Trail.note("${way.title}: nothing worked"); notice = Notice("$app didn't start the call to ${c.label}", "Phone call", phone)
    }

    // ---------- running work ----------
    private val running = ArrayList<String>()

    /** Two pieces of work can overlap, so finishing one must not hide the other. */
    private fun showBusy() { busy = running.lastOrNull() }

    private fun work(label: String?, block: suspend () -> Unit) = viewModelScope.launch {
        if (label != null) { running += label; showBusy() }
        try { block() } catch (e: BackupException) {
            notice = Notice(e.message!!)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
            Trail.fault(label ?: "saving", e)
            notice = Notice("That didn't work. Nothing was changed.", "Details") { go(Screen.Log) }
        } finally { if (label != null) { running -= label; showBusy() } }
    }

    private val order = java.util.concurrent.ConcurrentHashMap<String, Pair<Boolean, String>>()
    /** People without a name go last. Working out a name's place is slow, so it is remembered. */
    private fun place(c: Contact) = order.getOrPut(c.label) { (Telugu.section(c.label) == '#') to Telugu.sortKey(c.label) }
    private val byName = Comparator<Contact> { a, b -> compareValuesBy(place(a), place(b), { it.first }, { it.second }) }

    /** Reads the book again. Quick, because everything slow happens afterwards in [settle]. */
    private suspend fun refresh() {
        val b = book ?: return
        val all = withContext(io) { b.all() }
        put(withContext(Dispatchers.Default) { all.parallelStream().forEach { place(it) }; all.sortedWith(byName) })
    }

    /** Shows [list] at once. */
    private fun put(list: List<Contact>) {
        val live = list.filter { !it.archived }
        reseat(people, live); everyone = list; people = live; inUse = live.mapTo(HashSet(live.size * 2)) { it.id }; archive = list.filter { it.archived }; gather(); regroup(); settle()
    }

    /** Shows a change before it is stored, so the person never waits for it. */
    private fun show(changed: List<Contact>, gone: Set<String> = emptySet()) {
        val out = gone + changed.map { it.id }
        put((everyone.filter { it.id !in out } + changed).sortedWith(byName))
    }

    private var settling: Job? = null
    private var settled = false
    private var settledOn: LocalDate? = null

    /** The slower work after a change: search, doubles, dates, backup and names for other apps. A newer change starts it over. */
    private fun settle() {
        settling?.cancel()
        settling = viewModelScope.launch { try { settleNow() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Trail.fault("getting ready", e) } }
    }
    /** One odd contact must not close the app at every opening, so [settle] notes a fault and goes on without what comes after it. */
    private suspend fun settleNow() {
            if (settled) kotlinx.coroutines.delay(200)
            val list = people; val b = book ?: return
            readStamps()
            val index = withContext(Dispatchers.Default) { Search(list, search) }
            val gone = archive; oldSearch = withContext(Dispatchers.Default) { Search(gone, oldSearch) }
            // someone in use wins over someone archived with the same number
            val calling = withContext(Dispatchers.Default) { (list + gone).asReversed().flatMap { p -> p.phones.map { phones.normalize(it.value) to p } }.filter { it.first.isNotEmpty() }.toMap() }
            search = index; numbers = calling; listen(); newcomers(everyone)
            reader = withContext(Dispatchers.Default) { com.adabala.parichayalu.core.OneLine(list) }; think()
            listenForBell(); withContext(Dispatchers.Default) { com.adabala.parichayalu.data.Reminder.plan(context, list) }
            val today = LocalDate.now()
            val soon = withContext(Dispatchers.Default) { Calendar.upcoming(list, today) to Calendar.lapsed(list, today) }
            born = withContext(io) { vault!!.born() }
            val pairs = withContext(Dispatchers.Default) { Merger(phones).findDuplicates(list).filter { d -> d.ids.size > 2 || d.ids.sorted().joinToString("|") !in notSame } }
            val crowded = withContext(Dispatchers.Default) { Shared.find(list, phones, settledShared) }
            // a number shared by different people is one question, not a pair for each two of them
            upcoming = soon.first; lapsed = soon.second; duplicates = pairs.filterNot { it.match == com.adabala.parichayalu.core.Match.POSSIBLE && it.reason.startsWith("Same ") && it.reason != "Same name" }; shared = crowded
            untidy = withContext(Dispatchers.Default) { Tidy.find(list, phones) }.filter { it.key.substringBeforeLast(' ', it.key) !in fine }
            if (settled) kotlinx.coroutines.delay(600)
            settled = true; settledOn = today
            if (prefs.getString("pruned", null) != today.toString()) { val n = withContext(io) { b.prune() }; prefs.edit().putString("pruned", today.toString()).apply(); if (n > 0) Trail.note("History: $n changes older than a year let go") }
            try { auto.changed(withContext(io) { vault!!.lastChangeId() }); if (sharing) share() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Trail.fault("sharing names", e) }
    }

    // ---------- the tiles on Home ----------
    /** Who has a tile, in order. Null until the person arranges it: then it's their starred people. */
    private var seats: List<String>? = readSeats()
    private fun readSeats() = prefs.getString("seats", null)?.split('\n')?.filter { it.isNotEmpty() }
    var arranged by mutableStateOf(seats != null); private set

    private fun gather() { val at = people.associateBy { it.id }; close = seats?.mapNotNull(at::get) ?: people.filter { it.starred }.take(SEATS) }
    private fun keepSeats(ids: List<String>?) { seats = ids?.distinct()?.take(SEATS); arranged = seats != null; prefs.edit().putString("seats", seats?.joinToString("\n")).apply() }

    /** A newly starred person takes the next tile, and someone who loses their star leaves theirs. */
    private fun reseat(before: List<Contact>, now: List<Contact>) {
        val s = seats ?: return
        if (before.isEmpty()) return
        val had = before.filter { it.starred }.map { it.id }.toSet()
        val gone = now.filter { !it.starred && it.id in had }.map { it.id }.toSet()
        val next = s - gone + now.filter { it.starred && it.id !in had }.map { it.id }
        if (next.distinct() != s) keepSeats(next)
    }

    /** Puts [ids] on the tiles in this order. Null goes back to the starred people, A to Z. */
    fun seat(ids: List<String>?) {
        val had = close; keepSeats(ids); gather()
        val off = if (ids == null) emptyList() else had.filter { p -> p.starred && close.none { it.id == p.id } }.map { it.copy(starred = false) }
        val fresh = close.filter { !it.starred }.map { it.copy(starred = true) } + off
        if (fresh.isNotEmpty()) { val now = fresh.map { it.tidy() }; show(now); work(null) { withContext(io) { book!!.saveAll(now) }; refresh() } }
    }

    // ---------- groups ----------
    /** Groups the person made, kept here too so an empty one doesn't vanish. */
    private var made: Set<String>
        get() = prefs.getStringSet("groups", null).orEmpty()
        set(v) { prefs.edit().putStringSet("groups", v).apply() }
    private fun regroup() { groups = (people.flatMap { it.groups } + made).filterNot(::isArchive).distinct().sorted() }

    /** The name to use: an existing group's, if only the capitals differ. */
    /** The first tab in People. An existing group is used, however it is spelled. */
    val family: String get() = groups.firstOrNull { it.trim().lowercase() in setOf("family", "my family", "కుటుంబం") } ?: "Family"

    fun makeGroup(name: String): String { if (isArchive(name)) return ARCHIVED; val n = groups.firstOrNull { it.equals(name.trim(), true) } ?: name.trim(); if (n !in groups) keepTones(tones.group(n, null)); made = made + n; regroup(); return n }

    fun renameGroup(old: String, to: String) {
        val name = to.trim(); if (isArchive(name)) { notice = Notice("\"$name\" is where archived people go. To put this group's people there, select them and tap Change"); return }
        if (rules.any { it.renamed(old, name) != it }) keepRules(rules.map { it.renamed(old, name) })
        made = made - old + name; keepTones(tones.renamed(old, name)); splits[old]?.let { keepSplits(splits - old + (name to it)) }
        val list = everyone.filter { old in it.groups }.map { p -> p.copy(groups = p.groups.map { if (it == old) name else it }.distinct()) }
        if (list.isEmpty()) regroup() else saveAll(list, "Renamed to $name")
    }

    /** The people stay. Only the group goes. */
    fun dropGroup(name: String) {
        made = made - name; keepSplits(splits - name)
        val list = everyone.filter { name in it.groups }.map { it.copy(groups = it.groups - name) }
        if (list.isEmpty()) regroup() else saveAll(list, "$name removed")
    }

    fun setMembers(group: String, ids: Set<String>) {
        made = made + group
        val list = people.filter { (group in it.groups) != (it.id in ids) }.map { it.copy(groups = if (it.id in ids) it.groups + group else it.groups - group) }
        if (list.isEmpty()) regroup() else saveAll(list, "$group updated")
    }

    /** How each group divides itself, where the person chose. Otherwise it follows from the group's name. */
    private var splits by mutableStateOf(readSplits())
    private fun readSplits() = prefs.getString("splits", "")!!.lines().filter { '\t' in it }.associate { l -> l.substringAfter('\t') to l.substringBefore('\t').split(',').mapNotNull { n -> By.entries.firstOrNull { it.name == n } } }
    private fun keepSplits(s: Map<String, List<By>>) { splits = s; prefs.edit().putString("splits", s.entries.joinToString("\n") { (g, by) -> by.joinToString(",") + "\t" + g }).apply() }
    fun splitOf(group: String): List<By> = (splits[group] ?: Splits.usual(group)).filter { it != By.NONE }
    fun split(group: String, by: List<By>) = keepSplits(splits + (group to by.ifEmpty { listOf(By.NONE) }))

    // ---------- things to do about someone ----------
    /** Keeps [text] as a note, or as a reminder when there is a day. */
    fun note(c: Contact, text: String, on: LocalDate?, at: String = "") {
        if (on == null) save(c.copy(notes = c.notes + text), "Noted") else save(c.withFollowUps(c.followUps + FollowUp(on.toString(), text, at)), "I'll remind you " + com.adabala.parichayalu.ui.dayText(on) + (if (at.isEmpty()) "" else " at " + com.adabala.parichayalu.ui.timeText(at)))
    }
    fun done(c: Contact, f: FollowUp) = com.adabala.parichayalu.data.Alarm.clear(context, com.adabala.parichayalu.data.Alarm.key(c, f)).also { finishedNow(c, f) }
    private fun finishedNow(c: Contact, f: FollowUp) = save(c.withFollowUps(c.followUps - f), "Done")

    /** What the call list and reminders say is worth doing now. */
    var insights by mutableStateOf<List<Insight>>(emptyList()); private set
    private suspend fun think() {
        val list = people; val log = calls.orEmpty(); val home = close.map { it.id }.toSet(); val aside = prefs.getStringSet("aside", null).orEmpty()
        insights = withContext(Dispatchers.Default) { Insights.find(list, home, log, System.currentTimeMillis(), java.time.ZoneId.systemDefault(), phones, limit = 40, ahead = 1, spam = callers.filterValues { it.spam }.keys, archived = archive).filter { it.key !in aside }.take(10) }
    }
    fun putAside(i: Insight) { insights = insights - i; prefs.edit().putStringSet("aside", (prefs.getStringSet("aside", null).orEmpty().toList().takeLast(200) + i.key).toSet()).apply() }
    private fun glance() = work(null) { if (phoneApp && allowed(Manifest.permission.READ_CALL_LOG)) { val (l, n, s) = withContext(Dispatchers.IO) { Triple(log.read(), log.unseen().size, Callers.all(context)) }; calls = l; missedNew = n; callers = s; if (ready) listen() }; if (ready) think() }

    var mornings by mutableStateOf(prefs.getBoolean("mornings", true)); private set
    fun remindInMornings(on: Boolean) { mornings = on; prefs.edit().putBoolean("mornings", on).apply(); com.adabala.parichayalu.data.Reminder.plan(context, people) }

    // ---------- ringtones ----------
    var tones by mutableStateOf(Tones.read(prefs.getString("tones", "")!!)); private set
    private val ringer = Ringer(app)
    private fun keepTones(t: Tones) { if (t != tones) { tones = t; prefs.edit().putString("tones", t.write()).apply() } }
    fun toneOf(w: Whose): Tone? = when (w) { is Whose.Person -> tones.people[w.id]; is Whose.Group -> tones.groups[w.name] }

    fun setTone(w: Whose, t: Tone?) = work(null) {
        while (!ready) kotlinx.coroutines.delay(50) // Android may have closed the app while a sound was being chosen
        val old = toneOf(w)
        keepTones(when (w) { is Whose.Person -> tones.person(w.id, t); is Whose.Group -> tones.group(w.name, t) })
        if (sharing) { led = null; share() }
        if (old != null && (tones.people.values + tones.groups.values).none { it.uri == old.uri }) withContext(Dispatchers.IO) { ringer.forget(old) }
        if (t != null) notice = if (sharing) Notice("${t.title} is set" + withContext(outside) { doubt(w, t) }) else Notice("${t.title} is set, but it rings only for people you share", "Settings") { go(Screen.Settings) }
    }

    /** What to add to "is set" when it will not ring for everyone it is meant for. */
    private fun doubt(w: Whose, t: Tone): String = when (w) {
        is Whose.Person -> person(w.id)?.let { unheard(it, t) }?.let { Trail.note("Ringtone: set, but the phone goes by another entry"); ", but it won't ring. $it" }.orEmpty()
        is Whose.Group -> { val all = everyone.filter { w.name in it.groups && it.phones.isNotEmpty() && tones.of(it)?.first == t }; val not = all.take(300).filter { unheard(it, t) != null }
            if (not.isEmpty()) "" else { Trail.note("Ringtone: set for a group, but not for ${not.size} of ${all.size}"); ", but it won't ring for ${not.take(2).joinToString(" and ") { it.label }}" + (if (not.size > 2) " and ${not.size - 2} more" else "") + ". Their pages say why" } }
    }

    /** Goes up each time the phone has been brought up to date, so a page knows to look again. */
    var published by mutableStateOf(0); private set
    /**
     * Why [t] won't be heard when [c] calls, or null when it will. It looks the number up just as Android does when a call comes in,
     * because a tone that was written down is not always the one Android finds. Slow, so not on the main thread.
     */
    fun unheard(c: Contact, t: Tone): String? {
        if (!sharing) return "Android plays it only for people you share with other apps."
        if (c.privacy == com.adabala.parichayalu.core.Privacy.PRIVATE) return "Other apps see nothing of them, and Android needs the name and number to match the call."
        val seen = com.adabala.parichayalu.core.Publisher.view(c, LocalDate.now().toString(), phones) ?: return if (c.phones.isEmpty()) "There is no number to match." else "They were temporary, and their time is over."
        // only a clip this app made can be looked at for sure. Android may not let it see the others
        if (t.uri.startsWith("content://media/external_primary/") && runCatching { context.contentResolver.openAssetFileDescriptor(Uri.parse(t.uri), "r")!!.close() }.isFailure) return "The sound is no longer on this phone. Choose it again."
        for (n in seen.phones) {
            val h = sync.heard(n.value); if (h?.first == t.uri) continue
            if (h == null) return "Android doesn't know ${n.value} yet."
            val twin = everyone.firstOrNull { o -> o.id != c.id && o.phones.any { phones.normalize(it.value) == phones.normalize(n.value) } }
            return if (twin != null) "${twin.label} has the same number, and Android goes by only one of them." else "Another app has ${n.value} as \"${h.second}\", and Android goes by that."
        }
        return null
    }

    /** Whose sound is being chosen in another app. Kept on the phone, because Android may close this app meanwhile. */
    var choosingFor: Whose?
        get() = prefs.getString("choosing", null)?.let { if (it.startsWith("p")) Whose.Person(it.drop(1)) else Whose.Group(it.drop(1)) }
        set(w) { prefs.edit().apply { if (w == null) remove("choosing") else putString("choosing", if (w is Whose.Person) "p" + w.id else "g" + (w as Whose.Group).name) }.apply() }
    /** One of the phone's own sounds was chosen. Null is the usual one. */
    fun soundChosen(uri: Uri?) { val w = choosingFor ?: return; choosingFor = null; work(null) {
        val title = if (uri == null) "" else withContext(Dispatchers.IO) { runCatching { android.media.RingtoneManager.getRingtone(context, uri).getTitle(context) }.getOrNull()?.ifBlank { null } ?: "A phone sound" }
        setTone(w, uri?.let { Tone(it.toString(), title) }) } }
    fun songChosen(uri: Uri?) { val w = choosingFor ?: return; choosingFor = null; if (uri != null) viewModelScope.launch { while (!ready) kotlinx.coroutines.delay(50); go(Screen.Clip(uri, w)) } }

    fun clip(uri: Uri, song: Ringer.Song, from: Long, w: Whose) = work("Making the ringtone") {
        val t = withContext(Dispatchers.IO) { ringer.keep(uri, song, from) }
        if (stack.last() is Screen.Clip) back()
        setTone(w, t).join()
    }

    private suspend fun share() {
        if (!allowed(Manifest.permission.WRITE_CONTACTS) || !allowed(Manifest.permission.READ_CONTACTS)) {
            Trail.note("Sharing went off: Android no longer allows contacts"); shareNames(false)
            notice = Notice("Android took away the Contacts permission, so caller names and ringtones are off", "Settings") { go(Screen.Settings) }; return
        }
        sharedCount = withContext(outside + kotlinx.coroutines.NonCancellable) { sync.publish(book!!.all()) { c -> tones.of(c)?.first?.uri.orEmpty() } }
        withContext(outside) { runCatching { if (lead()) sync.tones(book!!.all()) { c -> tones.of(c)?.first?.uri.orEmpty() } }.onFailure { Trail.fault("linking names", it) } } // a joined card brings its own tone
        published++
    }
    /** Makes the phone show our name for everyone we share, whichever other apps also know them. True when it joined any cards. */
    private fun lead(): Boolean {
        val ours = accountBook.ours(); if (ours.isEmpty()) return false
        val mark = ours.values.sumOf { it.raw * 31 + it.name.hashCode() } to everyone.size; if (mark == led) return false // nothing of ours has changed
        val cards = accountBook.cards(); val pairs = com.adabala.parichayalu.core.Accounts.apart(ours, com.adabala.parichayalu.core.Accounts.owners(everyone, cards, phones), cards)
        accountBook.link(pairs); val (shown, not) = accountBook.insist(); led = mark
        if (pairs.isNotEmpty() || not > 0) Trail.note("Names: linked ${pairs.size} cards, $shown show ours, $not don't")
        return pairs.isNotEmpty()
    }
    @Volatile private var led: Pair<Long, Int>? = null

    fun allowed(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun undoable(text: String, change: Long?) {
        notice = if (change == null) Notice(text) else Notice(text, "Undo") { undo(change) }
    }

    // ---------- the book ----------
    fun save(c: Contact, done: String? = null, then: () -> Unit = {}) {
        val now = c.tidy()
        if (now.hasContent) show(listOf(now))
        then()
        store { book!!.save(now) }.let { if (done != null) undoableLater(done, it) }
    }

    fun saveAll(list: List<Contact>, done: String) { val now = list.map { it.tidy() }.filter { it.hasContent }; show(now); undoableLater(done, store { book!!.saveAll(now) }) }

    /** Stores what is already on screen. If that fails, the screen goes back to what is really in the book. */
    private fun store(change: () -> Long?): kotlinx.coroutines.Deferred<Long?> {
        val done = kotlinx.coroutines.CompletableDeferred<Long?>()
        work(null) { try { done.complete(withContext(kotlinx.coroutines.NonCancellable + io) { change() }) } catch (e: Exception) { done.completeExceptionally(e); refresh(); throw e }; refresh() }
        return done
    }
    private fun undoableLater(text: String, id: kotlinx.coroutines.Deferred<Long?>) { viewModelScope.launch { val change = try { id.await() } catch (e: Exception) { return@launch }; undoable(text, change) } } // a failure has already said so

    /** A new folder for a file another app will read. That app may still be sending the last one, so only folders from before yesterday go. */
    private fun outbox(): java.io.File {
        val all = java.io.File(context.cacheDir, "share").apply { mkdirs() }; val now = System.currentTimeMillis()
        all.listFiles()?.forEach { if (now - it.lastModified() > 24 * 3600_000L) it.deleteRecursively() }
        return java.io.File(all, now.toString(36)).apply { mkdirs() }
    }

    /** Hands over contact cards only: no notes, links, groups or dates. */
    fun send(list: List<Contact>, from: Context) = work(null) {
        val uri = withContext(Dispatchers.IO) {
            val dir = outbox()
            val name = (if (list.size == 1) list[0].label else "${list.size} people").replace(Regex("[^\\p{L}\\p{M}\\p{N} ._-]"), "").trim().take(60).ifEmpty { "Contact" }
            val file = java.io.File(dir, "$name.vcf").apply { writeText(VCard.write(list.map { it.card() })) }
            androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
        }
        from.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    /** Sends the demo to someone. It holds only made-up people. */
    fun sendDemo(from: Context) = work(null) {
        val uri = withContext(Dispatchers.IO) {
            val dir = outbox()
            val file = java.io.File(dir, "Parichayalu demo.mp4"); context.resources.openRawResource(R.raw.demo).use { i -> file.outputStream().use { i.copyTo(it) } }
            androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
        }
        from.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }

    fun delete(ids: List<String>, text: String) {
        show(emptyList(), ids.toSet())
        undoableLater(text, store { book!!.delete(ids) })
        HomeScreen.forget(context, ids)
    }

    fun relate(id: String, other: String, type: String) = work(null) { withContext(io) { book!!.relate(id, other, type) }; refresh() }

    fun unrelate(c: Contact, index: Int) = save(c.copy(relations = c.relations.filterIndexed { i, _ -> i != index }), "Link removed")

    /** Joins the doubles that share a number or email and a name. */
    val certain get() = duplicates.filter { it.match == com.adabala.parichayalu.core.Match.LIKELY && it.ids.size <= 4 }
    fun mergeCertain() = work("Joining") {
        val sets = certain.map { d -> val main = lead(d.ids); listOf(main) + (d.ids - main) }
        val id = withContext(io) { book!!.mergeAll(sets) }
        sets.forEach { s -> moved(s[0], s) }
        refresh(); undoable("${sets.size} doubles joined", id)
    }
    private var born: Map<String, Long> = emptyMap()
    private fun lead(ids: List<String>) = ids.mapNotNull(::person).ifEmpty { null }?.let { Merger(phones).lead(it, born).id } ?: ids.first()
    /** Ringtones and places on Home follow the one who stays. */
    private fun moved(main: String, ids: List<String>) {
        keepTones(tones.joined(main, ids - main))
        if (me != main && me in ids) thisIsMe(main)
        // a shortcut on the phone's home screen, or a reminder already showing, still leads to them
        prefs.edit().putStringSet("joined", prefs.getStringSet("joined", null).orEmpty() + (ids - main).map { "$it $main" }).apply()
        seats?.takeIf { s -> s.any { it in ids } }?.let { s -> keepSeats(s.map { if (it in ids) main else it }) }
    }
    /** The one whose details lead, first. */
    fun toMerge(d: Duplicate): List<Contact> = lead(d.ids).let { main -> (listOf(main) + (d.ids - main)).mapNotNull(::person) }
    fun choices(list: List<Contact>) = Merger(phones).choices(list)

    fun merge(d: Duplicate, picks: Merger.Picks) = work(null) {
        // whoever was here first leads, so a name that was cleaned up stays
        val main = lead(d.ids)
        val id = withContext(io) { book!!.merge(main, d.ids - main, picks) }
        moved(main, d.ids)
        refresh(); undoable("Now one ${person(main)?.label}", id)
    }

    fun notSame(d: Duplicate) {
        notSame += d.ids.sorted().joinToString("|")
        prefs.edit().putStringSet("notSame", notSame.toSet()).apply()
        duplicates = duplicates - d
    }

    // ---------- numbers that several people have ----------
    var shared by mutableStateOf<List<Shared>>(emptyList()); private set
    private var settledShared: Set<String>
        get() = prefs.getStringSet("sharedFine", null).orEmpty()
        set(v) { prefs.edit().putStringSet("sharedFine", v).apply() }
    /** What to look at in the book: doubles, and numbers that several people have. */
    val doubles get() = duplicates.size + shared.size
    fun toDesk(s: Shared, name: String) { shared = shared - s; saveAll(s.toDesk(name), "$name added, and ${s.people.size} people tidied") }
    fun toOwner(s: Shared, p: Contact) { shared = shared - s; saveAll(s.toOwner(p.id), "Now only on ${p.label}") }
    fun keepShared(s: Shared, name: String) {
        shared = shared - s; settledShared = settledShared + s.key
        if (!s.email) { SharedNames.keep(context, s.value, name); sharedNames = SharedNames.all(context) }
        notice = Notice("Kept on everyone")
    }
    private var sharedNames by mutableStateOf(SharedNames.all(app))
    /** The name chosen for a number that several people really share. */
    fun sharedName(number: String): String? = if (sharedNames.isEmpty()) null else sharedNames[phones.normalize(number)]

    fun undo(change: Long) = work(null) {
        val r = withContext(io) { book!!.undo(change) }
        refresh(); HomeScreen.remember(context) { person(it) != null }; if (history != null) loadHistory(); if (trash != null) loadTrash()
        notice = Notice(if (r is UndoResult.Done) "Undone" else "Someone in this change was edited later. Undo the later change first.")
    }

    /** Marks this moment in the history. */
    fun mark(name: String) = work(null) { withContext(io) { book!!.mark(name) }; loadHistory(); notice = Notice("Marked. You can come back here from History.") }
    /** Who would change, and who would go, by going back to before [change]. */
    suspend fun before(change: Long) = withContext(io) { book!!.before(change) }
    fun goBack(change: Long) = work("Going back") {
        val id = withContext(io) { book!!.goBack(change) }
        refresh(); HomeScreen.remember(context) { person(it) != null }; loadHistory(); undoable(if (id == null) "Your book is already as it was then" else "Your book is as it was then", id)
    }

    // ---------- the trash ----------
    /** Deleted people who can still come back, latest first. Null until read. */
    var trash by mutableStateOf<List<com.adabala.parichayalu.core.Gone>?>(null); private set
    fun loadTrash() = viewModelScope.launch { trash = withContext(io) { book!!.gone() } }
    fun untrash(list: List<Contact>) = work(null) {
        val id = withContext(io) { book!!.restore(list.map { it.id }) }
        refresh(); loadTrash(); undoable(if (list.size == 1) "${list[0].label} is back" else "${list.size} people are back", id)
    }
    /** For good. Nothing can bring them back except a backup. */
    fun destroy(list: List<Contact>) = work(null) { withContext(io) { book!!.forget(list.map { it.id }) }; loadTrash(); if (history != null) loadHistory(); notice = Notice(if (list.size == 1) "${list[0].label} is gone for good" else "${list.size} people are gone for good") }

    fun loadHistory() = viewModelScope.launch { history = withContext(io) { book!!.history() } }
    fun clearHistory() = work("Clearing history") { withContext(io) { vault!!.clearHistory() }; loadHistory(); notice = Notice("History cleared") }

    // ---------- bringing people in ----------
    fun loadPhone() = work("Reading names") { val l = withContext(Dispatchers.IO) { phone.list() }; phoneHere = already(l); phonePeople = l }
    /** Those of [phonePeople] who are in the book, though the phone now knows them by another id. */
    var phoneHere by mutableStateOf<Set<String>>(emptySet()); private set
    private suspend fun already(l: List<PhonePerson>): Set<String> { val mine = everyone; return withContext(Dispatchers.IO) { val here = Elsewhere.here(mine, phone.outline(l), phones); l.filterIndexed { i, _ -> here[i] }.map { it.key }.toSet() } }

    fun copyFromPhone(chosen: List<PhonePerson>) = work("Copying ${chosen.size} people") {
        val from = stack.last()
        val (contacts, missed) = withContext(Dispatchers.IO) {
            phone.copy(chosen) { n -> if (n % 10 == 0 && n < chosen.size) viewModelScope.launch { if (running.isNotEmpty()) busy = "Copied $n of ${chosen.size}" } }
        }
        busy = "Saving"
        val id = withContext(io) { book!!.import(contacts) }
        refresh(); homeFrom(from)
        Trail.note("Copy saved: book now has ${people.size}")
        if (missed.isNotEmpty()) go(Screen.Problems(missed.mapIndexed { i, (name, why) -> ImportProblem(i + 1, why, name, skipped = true) }))
        undoable("Copied ${contacts.size} of ${chosen.size} people", id)
    }

    fun openFile(uri: Uri) = work("Opening the file") {
        val from = stack.last()
        // a backup may be too big to hold, so it is copied, still encrypted, and read from there
        // some apps hand a file over a few bytes at a time, so the start is read until there is enough of it
        val start = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)!!.use { i -> val b = ByteArray(4096); var n = 0; while (n < b.size) { val r = i.read(b, n, b.size - n); if (r < 0) break; n += r }; b.copyOf(n) } }
        val backup = withContext(Dispatchers.IO) { (if (Backup.isOne(start)) java.io.File(context.cacheDir, "opening.prchbk") else null)?.also { f -> context.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } } } }
        if (backup != null) { sealed = backup; return@work }
        if (com.adabala.parichayalu.core.decodeText(start).contains("BEGIN:VCARD", true)) {
            // one person at a time, each photo put away as it comes, so the size of the file doesn't matter
            val r = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)!!.use { i -> VCard.read(i) { c -> vault!!.hold(c.copy(photo = c.photo?.let(PhoneContacts::shrink))) } } }
            Trail.note("File: read ${r.contacts.size}, problems ${r.problems.size}"); addAll(r, from); return@work
        }
        val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
        if (com.adabala.parichayalu.core.Sheet.isSheet(bytes)) {
            val now = withContext(io) { book!!.all() }
            val plan = try { withContext(Dispatchers.Default) { com.adabala.parichayalu.core.Sheet.plan(bytes, now) } } catch (e: com.adabala.parichayalu.core.SheetException) { notice = Notice(e.message!!); return@work }
            Trail.note("Excel: ${plan.edits.size} changed, ${plan.added.size} new, ${plan.missing.size} missing, ${plan.problems.size} problems")
            if (plan.edits.isEmpty() && plan.added.isEmpty() && plan.missing.isEmpty() && plan.problems.isEmpty()) notice = Notice("Nothing was changed in that file") else go(Screen.Review(plan))
            return@work
        }
        val result = withContext(Dispatchers.Default) {
            val r = ContactsCsv.read(bytes)
            Trail.note("File: read ${r.contacts.size}, problems ${r.problems.size}")
            ImportResult(r.contacts.map { it.copy(photo = it.photo?.let(PhoneContacts::shrink)) }, r.problems)
        }
        addAll(result, from)
    }

    fun apply(plan: com.adabala.parichayalu.core.SheetPlan, removeMissing: Boolean) {
        val gone = if (removeMissing) plan.missing.map { it.id } else emptyList()
        val now = plan.edits.map { it.after } + plan.added
        back(); show(now, gone.toSet())
        undoableLater("Your Excel changes are in", store { book!!.fromSheet(now, gone) })
    }

    /** [theirs] is for a backup: whether its version of someone replaces the one here. Null for any other file. */
    private suspend fun addAll(r: ImportResult, from: Screen, more: String = "", theirs: Boolean? = null) {
        if (r.contacts.isEmpty()) { notice = Notice(r.problems.firstOrNull()?.reason ?: "There is nobody in this file"); return }
        val before = everyone.size; val put = if (theirs == true) withContext(io) { book!!.differing(r.contacts).size } else 0
        val id = withContext(io) { if (theirs == null) book!!.import(r.contacts) else book!!.restoreFrom(r.contacts, theirs) }
        refresh()
        val added = everyone.size - before
        homeFrom(from)
        if (r.problems.isNotEmpty()) go(Screen.Problems(r.problems))
        "${if (put == 1) "1 person is" else "$put people are"} as in the backup".let { back ->
            undoable(if (added == 0 && put > 0) back else if (added == 0) "Everyone in this file is already in your book" else "Added ${if (added == 1) "1 person" else "$added people"}$more" + if (put > 0) ". $back" else "", id) }
    }

    fun restore(passphrase: String) = work("Unlocking the backup") {
        val file = sealed ?: return@work
        val from = stack.last()
        val b = withContext(Dispatchers.Default) { Backup.openAll(file, passphrase.toCharArray(), vault!!::hold) }
        sealed = null; file.delete()
        // people changed here since the backup: whose version stays is for the person to say, and nothing happens until they do
        val other = withContext(io) { book!!.differing(b.contacts) }
        if (other.isEmpty()) bringBack(b, from, false)
        else differing = Differing(other.size, other.take(3).map { it.label }) { theirs -> differing = null; work("Restoring") { bringBack(b, stack.last(), theirs) } }
    }

    /** People in a backup who are not the same in the book, waiting for [answer]: true takes the backup's version. */
    class Differing(val count: Int, val names: List<String>, val answer: (Boolean) -> Unit)
    var differing by mutableStateOf<Differing?>(null)

    private suspend fun bringBack(b: Backup.Opened, from: Screen, theirs: Boolean) {
        val fresh = everyone.isEmpty() && b.setup.isNotEmpty()
        val lost = if (fresh) arrange(b.setup, b.contacts.map { it.id }) else 0
        val here = everyone.mapTo(HashSet()) { it.id }
        addAll(ImportResult(b.contacts, emptyList()), from, if (!fresh) "" else " and your settings" + missing(lost), theirs)
        com.adabala.parichayalu.data.Setup.dates(b.setup).filterKeys { it !in here }.takeIf { it.isNotEmpty() }?.let { d -> withContext(io) { vault!!.takeStamps(d) }; readStamps() }
        // a book already in use keeps its own settings unless asked
        if (!fresh && b.setup.isNotEmpty() && !com.adabala.parichayalu.data.Setup.same(b.setup, com.adabala.parichayalu.data.Setup.write(context))) offered = b.setup
    }
    private fun missing(tones: Int) = if (tones == 0) "" else if (tones == 1) ". 1 ringtone isn't on this phone" else ". $tones ringtones aren't on this phone"

    /** Settings from a backup, waiting for a yes. */
    var offered by mutableStateOf<String?>(null)
    fun takeOffered() { val s = offered ?: return; offered = null; work(null) { val lost = arrange(s, everyone.map { it.id }); gather(); regroup(); settle(); notice = Notice("Your settings are back" + missing(lost)) } }

    /** Puts a backup's settings in place and reads them again. [ids] have met the rules already, so none runs on them now. */
    private suspend fun arrange(setup: String, ids: List<String>): Int {
        val lost = withContext(Dispatchers.IO) { try { com.adabala.parichayalu.data.Setup.read(context, setup) } catch (e: Exception) { Trail.fault("reading a backup's settings", e); 0 } }
        prefs.edit().putStringSet("met", ids.toSet()).apply()
        home = com.adabala.parichayalu.home(context); Countries.home = home; phones = Phones(); withContext(io) { vault?.let { book = ContactBook(it) } }
        seats = readSeats(); arranged = seats != null; rules = readRules(); splits = readSplits(); speed = readSpeed(); replies = replies(context); tones = Tones.read(prefs.getString("tones", "")!!); me = prefs.getString("me", null)
        look = Look.entries.firstOrNull { it.name == prefs.getString("look", null) } ?: Look.MEDHA; hue = prefs.getFloat("hue", 200f); mode = Mode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: Mode.PHONE
        across = readAcross(); teluguLetters = prefs.getBoolean("telugu", true); whenAbroad = Way.entries.firstOrNull { it.name == prefs.getString("abroad", null) } ?: Way.WHATSAPP
        mornings = prefs.getBoolean("mornings", true); briefOn = prefs.getBoolean("brief", true); bringIn = prefs.getBoolean("bringIn", false)
        notSame.clear(); notSame += prefs.getStringSet("notSame", null).orEmpty(); sharedNames = SharedNames.all(context); com.adabala.parichayalu.ui.Letters.start(context)
        return lost
    }

    // ---------- people other apps saved on the phone ----------
    /** New on the phone since we last looked, and not in the book under any number. */
    var arrivals by mutableStateOf<List<PhonePerson>>(emptyList()); private set
    private var seen: Set<String>
        get() = prefs.getStringSet("seen", null).orEmpty()
        set(v) { prefs.edit().putStringSet("seen", v).apply() }

    /** The phone's contacts and this book as they were at the last look. */
    private var looked: Pair<String, List<Contact>>? = null
    /** [soft] does nothing when neither has changed since the last look. */
    fun checkPhone(soft: Boolean = false) = work(null) {
        while (!ready) kotlinx.coroutines.delay(50)
        if (locked || !allowed(Manifest.permission.READ_CONTACTS)) return@work
        val mark = withContext(Dispatchers.IO) { phone.mark() }; looked.let { l -> if (soft && l != null && l.first == mark && l.second === everyone) return@work }
        askWhatsApp(); looked = mark to everyone
        val now = withContext(Dispatchers.IO) { phone.list() }
        if (!prefs.contains("seen")) { seen = now.map { it.bookId }.toSet(); return@work } // the first look only sets the starting point
        val here = everyone.map { it.id }.toSet()
        val fresh = now.filter { it.bookId !in here && it.bookId !in seen }
        if (fresh.isEmpty()) { arrivals = emptyList(); return@work }
        val known = everyone.flatMap { p -> p.phones.map { phones.normalize(it.value) } }.toSet()
        val numbers = withContext(Dispatchers.IO) { phone.numbers(fresh.map { it.id }) }; val same = already(fresh)
        arrivals = fresh.filter { p -> p.key !in same && numbers[p.id].orEmpty().none { phones.normalize(it) in known } }
        if (bringIn && arrivals.size in 1..50) bringQuietly()
    }

    // ---------- sync ----------
    /** What the last look at the phone's other apps found. [absent] people were there all along and never copied. */
    data class Synced(val more: List<Edit>, val absent: Int, val arrivals: Int) { val nothing get() = more.isEmpty() && absent == 0 && arrivals == 0 }
    private val whatsApp = com.adabala.parichayalu.data.WhatsApp(app)
    /** Numbers WhatsApp has told the phone about, in full form. Null until read. */
    var onWhatsApp by mutableStateOf<Set<String>?>(null); private set
    /** People WhatsApp knows from another app's contacts, who aren't in this book. */
    var whatsAppOnly by mutableStateOf<List<PhonePerson>>(emptyList()); private set
    val hasWhatsApp get() = whatsApp.installed()
    fun usesWhatsApp(c: Contact): Boolean { val w = onWhatsApp ?: return false; return c.phones.any { phones.normalize(it.value) in w } }
    fun usesWhatsApp(number: String): Boolean = onWhatsApp?.contains(phones.normalize(number)) == true
    private suspend fun askWhatsApp() { if (allowed(Manifest.permission.READ_CONTACTS)) onWhatsApp = withContext(Dispatchers.IO) { runCatching { whatsApp.numbers() }.onFailure { Trail.fault("reading WhatsApp's people", it) }.getOrNull() } }
    fun bringFromWhatsApp() { val l = whatsAppOnly; whatsAppOnly = emptyList(); seen = seen + l.map { it.bookId }; copyFromPhone(l) }
    var synced by mutableStateOf<Synced?>(null); private set
    var syncedAt by mutableStateOf(prefs.getLong("syncedAt", 0).takeIf { it > 0 }); private set
    var bringIn by mutableStateOf(prefs.getBoolean("bringIn", false)); private set
    // ---------- the accounts on this phone ----------
    var accounts by mutableStateOf<List<com.adabala.parichayalu.data.PhoneAccount>>(emptyList()); private set
    /** Accounts people aren't taken from, and accounts this book keeps up to date. */
    var notFrom by mutableStateOf(prefs.getStringSet("notFrom", null).orEmpty().toSet()); private set
    var sendTo by mutableStateOf(prefs.getStringSet("sendTo", null).orEmpty().toSet()); private set
    /** Changes too many to make without being asked. */
    var waiting by mutableStateOf<Map<String, List<com.adabala.parichayalu.core.CardEdit>>>(emptyMap()); private set
    /** How many cards were changed in each account and can be put back. */
    var changedIn by mutableStateOf<Map<String, Int>>(emptyMap()); private set
    private var leaveAlone: Set<String>
        get() = prefs.getStringSet("leaveAlone", null).orEmpty()
        set(v) { prefs.edit().putStringSet("leaveAlone", v).apply() }
    fun loadAccounts() = work(null) { if (allowed(Manifest.permission.READ_CONTACTS)) { val (l, c) = withContext(Dispatchers.IO) { accountBook.list() to accountBook.changed() }; accounts = l; changedIn = c } }
    fun takeFrom(a: com.adabala.parichayalu.data.PhoneAccount, on: Boolean) {
        notFrom = if (on) notFrom - a.key else notFrom + a.key; prefs.edit().putStringSet("notFrom", notFrom).apply(); phone.skip = notFrom; synced = null; whatsAppOnly = emptyList(); arrivals = emptyList(); phonePeople = null
        // people already there when an account is ticked again aren't new
        if (on) work(null) { val l = withContext(Dispatchers.IO) { phone.list() }; seen = seen + l.map { it.bookId } }
    }
    private suspend fun outgoing(a: com.adabala.parichayalu.data.PhoneAccount) = withContext(Dispatchers.IO) { accountBook.fresh(com.adabala.parichayalu.core.Accounts.plan(everyone, accountBook.cards().filter { it.account == a.key }, LocalDate.now().toString(), phones)).filter { it.card.raw.toString() !in leaveAlone } }
    /** Nothing is changed in an account until its first list of changes has been looked at. */
    fun lookAt(a: com.adabala.parichayalu.data.PhoneAccount) = work("Comparing names") { val l = outgoing(a); if (l.isEmpty()) { keepUp(a); notice = Notice("${a.title} already matches your book") } else go(Screen.Outgoing(a, l)) }
    private fun keepUp(a: com.adabala.parichayalu.data.PhoneAccount) { sendTo = sendTo + a.key; prefs.edit().putStringSet("sendTo", sendTo).apply() }
    fun stopSending(a: com.adabala.parichayalu.data.PhoneAccount) { sendTo = sendTo - a.key; waiting = waiting - a.key; prefs.edit().putStringSet("sendTo", sendTo).apply() }
    fun sendNow(a: com.adabala.parichayalu.data.PhoneAccount, yes: List<com.adabala.parichayalu.core.CardEdit>, no: List<com.adabala.parichayalu.core.CardEdit>) = work("Updating ${a.title}") {
        if (!allowed(Manifest.permission.WRITE_CONTACTS)) { notice = Notice("Parichayalu needs contacts access for this"); return@work }
        leaveAlone = leaveAlone + no.map { it.card.raw.toString() }; keepUp(a); waiting = waiting - a.key
        val n = withContext(outside + kotlinx.coroutines.NonCancellable) { accountBook.send(yes) }; Trail.note("Sent to ${a.type}: $n cards"); loadAccounts()
        notice = Notice(if (n == 1) "1 card updated in ${a.title}" else "$n cards updated in ${a.title}", "Undo") { putBack(a) }
    }
    fun putBack(a: com.adabala.parichayalu.data.PhoneAccount) = work("Putting ${a.title} back") { stopSending(a); val n = withContext(outside + kotlinx.coroutines.NonCancellable) { accountBook.putBack(a.key) }; loadAccounts(); notice = Notice("$n cards in ${a.title} are as they were") }

    fun bringInAlways(on: Boolean) { bringIn = on; prefs.edit().putBoolean("bringIn", on).apply(); if (on) checkPhone() }
    private suspend fun bringQuietly() {
        val list = arrivals; seen = seen + list.map { it.bookId }; arrivals = emptyList()
        val got = withContext(Dispatchers.IO) { phone.copy(list) { } }.contacts; if (got.isEmpty()) return
        val id = withContext(io) { book!!.import(got) }; refresh(); undoable(if (got.size == 1) "${got[0].label} came in from another app" else "${got.size} people came in from other apps", id)
    }
    fun syncNow() = work("Syncing") {
        while (!ready) kotlinx.coroutines.delay(50)
        if (!allowed(Manifest.permission.READ_CONTACTS)) return@work
        checkPhone().join()
        val list = withContext(Dispatchers.IO) { phone.list() }; val others = withContext(Dispatchers.IO) { phone.outline(list) }; val mine = everyone
        val more = withContext(Dispatchers.Default) { Elsewhere.additions(mine, others, phones, refused).filter { !it.before.archived } }
        val ids = mine.map { it.id }.toSet(); val numbers = mine.flatMap { p -> p.phones.map { phones.normalize(it.value) } }.toSet(); val mails = mine.flatMap { p -> p.emails.map { it.value.trim().lowercase() } }.toSet(); val new = arrivals.map { it.bookId }.toSet()
        val absentees = withContext(Dispatchers.Default) { list.indices.filter { i -> val p = list[i]; val o = others[i]; p.bookId !in ids && p.bookId !in new && (o.phones.isNotEmpty() || o.emails.isNotEmpty()) && o.phones.none { phones.normalize(it) in numbers } && o.emails.none { it.trim().lowercase() in mails } } }
        askWhatsApp(); val wa = onWhatsApp.orEmpty()
        whatsAppOnly = absentees.filter { i -> others[i].phones.any { phones.normalize(it) in wa } }.map { list[it] }; val absent = absentees.size - whatsAppOnly.size
        if (sharing) { led = null; share() }
        // the accounts that follow this book. A long list is shown first, in case something went wrong here
        accounts = withContext(Dispatchers.IO) { accountBook.list() }; var sent = 0; val later = HashMap<String, List<com.adabala.parichayalu.core.CardEdit>>()
        if (allowed(Manifest.permission.WRITE_CONTACTS)) for (a in accounts.filter { it.key in sendTo && it.takesChanges }) { val l = outgoing(a); if (l.size > 100) later[a.key] = l else if (l.isNotEmpty()) sent += withContext(outside + kotlinx.coroutines.NonCancellable) { accountBook.send(l) } }
        waiting = later; changedIn = withContext(Dispatchers.IO) { accountBook.changed() }; if (sent > 0) Trail.note("Sent to chosen accounts: $sent cards")
        // WhatsApp looks at contacts when it likes; this asks it to look now. It is free to ignore it.
        withContext(Dispatchers.IO) { for ((n, t) in listOf("WhatsApp" to "com.whatsapp", "WhatsApp Business" to "com.whatsapp.w4b")) runCatching { android.content.ContentResolver.requestSync(android.accounts.Account(n, t), ContactsContract.AUTHORITY, android.os.Bundle().apply { putBoolean(android.content.ContentResolver.SYNC_EXTRAS_MANUAL, true); putBoolean(android.content.ContentResolver.SYNC_EXTRAS_EXPEDITED, true) }) } }
        synced = Synced(more, absent, arrivals.size); syncedAt = System.currentTimeMillis(); prefs.edit().putLong("syncedAt", syncedAt!!).apply()
        Trail.note("WhatsApp: ${wa.size} numbers, ${people.count(::usesWhatsApp)} here, ${whatsAppOnly.size} not here")
        Trail.note("Synced: ${more.size} with more elsewhere, $absent not here, ${arrivals.size} new")
        notice = Notice(if (sent > 0) "Synced. $sent cards updated in your other accounts" else if (synced!!.nothing && whatsAppOnly.isEmpty() && later.isEmpty()) "Everything is in step" else "Synced")
    }

    fun settle(list: List<PhonePerson>, bringIn: Boolean) {
        seen = seen + list.map { it.bookId }
        arrivals = arrivals - list.toSet()
        if (bringIn) copyFromPhone(list)
    }

    // ---------- taking people out ----------
    private val auto = AutoBackup(app)
    var autoOn by mutableStateOf(auto.on); private set
    var autoLast by mutableStateOf(auto.last); private set
    var autoFailing by mutableStateOf(auto.failing); private set
    var autoPlace by mutableStateOf<Pair<String, Boolean>?>(null); private set
    var autoKeep by mutableStateOf(auto.keep); private set
    var autoOften by mutableStateOf(auto.often); private set
    private fun readAuto() { autoOn = auto.on; autoLast = auto.last; autoFailing = auto.failing; autoKeep = auto.keep; autoOften = auto.often; findPlace() }
    /** Another app may have to be asked what the folder is called, so this waits its turn. */
    fun findPlace() = viewModelScope.launch { autoPlace = if (auto.on) withContext(Dispatchers.IO) { auto.place() } else null }
    fun keepBackups(n: Int) { auto.keep = n; readAuto() }
    fun backUpEvery(o: com.adabala.parichayalu.data.Often) { auto.often = o; readAuto(); settle() }
    fun moveBackups(folder: Uri) = work("Saving a backup there") {
        withContext(Dispatchers.IO) { auto.move(folder) }; val ok = withContext(Dispatchers.IO) { auto.run() }; readAuto(); findPlace().join()
        notice = if (ok) Notice("Backups go to ${autoPlace?.first ?: "the new folder"} from now on. The older ones stay where they are.") else Notice("The first backup there didn't work. Try another folder.", "Details") { go(Screen.Log) }
    }

    /** Held only while the folder picker is open. */
    var folderPass: String? = null

    fun autoBackUp(folder: Uri, passphrase: String) = work("Setting up backups") {
        withContext(Dispatchers.Default) { auto.turnOn(folder, Backup.keyFor(passphrase.toCharArray())) }
        val ok = withContext(Dispatchers.IO) { auto.run() }
        readAuto()
        notice = if (ok) Notice("First backup saved and checked. The rest happen by themselves.") else Notice("The first backup didn't work. Try another folder.", "Details") { go(Screen.Log) }
    }
    fun stopAutoBackUp() { auto.turnOff(); readAuto() }

    fun backUp(to: Uri, passphrase: String) = work("Making the backup") {
        val file = java.io.File(context.cacheDir, "making.prchbk")
        try { withContext(Dispatchers.Default) { Backup.create(everyone, Backup.keyFor(passphrase.toCharArray()), com.adabala.parichayalu.data.Setup.write(context), file) }; writeChecked(to) { out -> file.inputStream().use { it.copyTo(out) } } } finally { file.delete() }
        lastBackup = LocalDate.now().toString()
        prefs.edit().putString("backup", lastBackup).apply()
        notice = Notice("Backup saved and checked: ${everyone.size} people")
    }

    /** Hands an encrypted copy to another app, such as Dropbox. Nothing here can tell whether it arrived. */
    fun sendBackup(from: Context, passphrase: String?) = work("Making the backup") {
        val uri = withContext(Dispatchers.IO) {
            val dir = outbox()
            androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", java.io.File(dir, "Parichayalu-${LocalDate.now()}.prchbk").also { f -> if (passphrase == null) auto.seal(f) else Backup.create(everyone, Backup.keyFor(passphrase.toCharArray()), com.adabala.parichayalu.data.Setup.write(context), f) })
        }
        Trail.note("Backup handed to another app")
        from.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }
    val words: List<String> by lazy { context.assets.open("words.txt").bufferedReader().readLines().filter { it.isNotBlank() } }

    fun export(to: Uri, kind: Export) = work("Saving the file") {
        if (kind == Export.VCARD) writeChecked(to) { out -> everyone.forEach { p -> out.write(VCard.write(listOf(p), edited = { stamps[it]?.edited ?: 0 }).toByteArray()) } } // with photos, all at once could be too much
        else {
            val bytes = withContext(Dispatchers.Default) { when (kind) { Export.VCARD -> ByteArray(0); Export.GOOGLE -> ContactsCsv.writeGoogle(everyone).toByteArray(); Export.OUTLOOK -> ("\uFEFF" + ContactsCsv.writeOutlook(everyone)).toByteArray()
                Export.EXCEL -> com.adabala.parichayalu.core.Sheet.write(everyone); Export.OPENER -> context.assets.open("open-backup.html").use { it.readBytes() } } }
            writeChecked(to) { it.write(bytes) }
        }
        notice = Notice(if (kind == Export.OPENER) "Saved. Copy it to your computer with a backup, and open it in a browser." else "Saved ${everyone.size} people")
    }

    /** Writes a file a piece at a time, then reads it back to be sure. */
    private suspend fun writeChecked(to: Uri, write: (java.io.OutputStream) -> Unit) = withContext(Dispatchers.IO) {
        val sent = java.security.MessageDigest.getInstance("SHA-256"); val back = java.security.MessageDigest.getInstance("SHA-256")
        java.security.DigestOutputStream(context.contentResolver.openOutputStream(to, "wt")!!, sent).buffered().use(write)
        java.security.DigestInputStream(context.contentResolver.openInputStream(to)!!, back).use { i -> val b = ByteArray(1 shl 16); while (i.read(b) >= 0) Unit }
        if (!sent.digest().contentEquals(back.digest())) throw BackupException("The file did not save correctly. Try another place.")
    }

    // ---------- settings ----------
    var look by mutableStateOf(Look.entries.firstOrNull { it.name == prefs.getString("look", null) } ?: Look.MEDHA); private set
    var hue by mutableStateOf(prefs.getFloat("hue", 200f)); private set
    var mode by mutableStateOf(Mode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: Mode.PHONE); private set

    /** [keep] is false while a slider is still moving. */
    fun dress(to: Look, colour: Float = hue, keep: Boolean = true) { look = to; hue = colour; if (keep) prefs.edit().putString("look", to.name).putFloat("hue", colour).apply() }
    fun light(to: Mode) { mode = to; prefs.edit().putString("mode", to.name).apply() }

    fun setTelugu(on: Boolean) { teluguLetters = on; prefs.edit().putBoolean("telugu", on).apply() }

    fun shareNames(on: Boolean) {
        if (on == sharing) return
        sharing = on; prefs.edit().putBoolean("sharing", on).apply()
        work(if (on) "Sharing names" else null) { if (on) share() else { sharedCount = null; if (allowed(Manifest.permission.WRITE_CONTACTS)) withContext(outside) { sync.withdraw() } } }
    }

    // ---------- lock ----------
    var lockOn by mutableStateOf(prefs.getBoolean("lock", false)); private set
    /** True while the person has to unlock before seeing anything. */
    var shut by mutableStateOf(lockOn); private set
    private var leftAt = 0L

    fun setLock(on: Boolean) { lockOn = on; prefs.edit().putBoolean("lock", on).apply() }
    fun unlocked() { shut = false }
    fun left() { leftAt = android.os.SystemClock.elapsedRealtime() }
    fun returned() {
        if (lockOn && leftAt > 0 && android.os.SystemClock.elapsedRealtime() - leftAt > 60_000) shut = true
        if (settledOn != null && settledOn != LocalDate.now()) settle() // a new day: birthdays and reminders have moved
        readAuto(); checkPhone(soft = true); checkPhoneApp(); listenForBell(); glance(); finish(); if (medha.hasKey) checkMedha()
    }

    /** True when Android would swallow reminders because notifications are off. */
    var bellOff by mutableStateOf(!com.adabala.parichayalu.data.Alarm.canShow(app)); private set
    var bellAside by mutableStateOf(prefs.getBoolean("bellAside", false)); private set
    fun leaveBellOff() { bellAside = true; prefs.edit().putBoolean("bellAside", true).apply() }
    /** Also asked when the window comes back from a permission question, which doesn't count as leaving the app. */
    fun listenForBell() {
        val off = !com.adabala.parichayalu.data.Alarm.canShow(context); if (off == bellOff) return
        bellOff = off; if (!off) { bellAside = false; prefs.edit().remove("bellAside").apply(); if (ready) settle() } // whatever was waiting rings now
    }

    // ---------- how Home looks ----------
    /** Tiles across: 3 or 4. */
    var across by mutableStateOf(readAcross()); private set
    private fun readAcross() = if (prefs.getInt("across", 3) == 4) 4 else 3 // it was 0 for the flower, which is gone
    fun layOut(n: Int) { across = n; prefs.edit().putInt("across", n).apply() }

    // ---------- calls ----------
    /** Speed dial: hold 2 to 9 on the keypad. */
    var speed by mutableStateOf(readSpeed()); private set
    private fun readSpeed() = prefs.getString("speed", "")!!.lines().filter { it.length > 2 }.associate { it[0] to it.drop(2) }
    fun setSpeed(key: Char, number: String?) { speed = if (number == null) speed - key else speed + (key to number); prefs.edit().putString("speed", speed.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply() }

    var replies by mutableStateOf(replies(app)); private set
    fun keepReplies(list: List<String>) { prefs.edit().putString("replies", list.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")).apply(); replies = replies(context) }

    fun block(number: String) = block(listOf(number), number)
    /** [who] can't call or text from any of [numbers]. Android keeps the list, so it holds in other apps too. */
    fun block(numbers: List<String>, who: String) = work(null) {
        withContext(Dispatchers.IO) { numbers.forEach { n -> context.contentResolver.insert(android.provider.BlockedNumberContract.BlockedNumbers.CONTENT_URI, android.content.ContentValues().apply { put(android.provider.BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, n) }) } }
        barred++; notice = Notice("$who can't call you now", "Undo") { unblock(numbers, who) }
    }
    fun unblock(numbers: List<String>, who: String) = work(null) { withContext(Dispatchers.IO) { numbers.forEach { android.provider.BlockedNumberContract.unblock(context, it) } }; barred++; notice = Notice("$who can call you again") }
    /** Goes up when someone is blocked or let back, so the screen looks again. */
    var barred by mutableStateOf(0); private set
    /** Only the phone app may ask Android this. */
    suspend fun isBlocked(c: Contact): Boolean = phoneApp && withContext(Dispatchers.IO) { runCatching { c.phones.any { android.provider.BlockedNumberContract.isBlocked(context, it.value) } }.getOrDefault(false) }
    fun callsWith(c: Contact): List<CallEntry> { val his = c.phones.map { phones.normalize(it.value) }.toSet(); return calls.orEmpty().filter { phones.normalize(it.number) in his } }

    /** True while this is the phone's phone app. */
    var phoneApp by mutableStateOf(Line.holds(app)); private set
    var calls by mutableStateOf<List<CallEntry>?>(null); private set
    private val log = CallHistory(app)
    fun checkPhoneApp() { val now = Line.holds(context); if (now != phoneApp) Trail.note(if (now) "Now the phone app" else "No longer the phone app"); phoneApp = now; readSims(); if (!now && stack.last() == Screen.Calls) home() }
    fun loadCalls() = work(null) { if (allowed(Manifest.permission.READ_CALL_LOG)) { val (l, s) = withContext(Dispatchers.IO) { if (phoneApp) runCatching { log.seen() }; log.read() to Callers.all(context) }; calls = l; callers = s; if (phoneApp) missedNew = 0 }; if (ready) think() }
    /** Missed calls not looked at yet. */
    var missedNew by mutableStateOf(0); private set
    /** What the network said about numbers that aren't in the book. */
    private var callers by mutableStateOf<Map<String, Caller>>(emptyMap())
    fun callerOf(number: String): Caller? = callers[phones.normalize(number)]
    fun nameOf(number: String): String = sharedName(number) ?: who(number)?.label ?: callerOf(number)?.title(number) ?: number.ifEmpty { "Hidden number" }
    /** Someone new to save, with the name their call came with. */
    fun stranger(number: String) = Contact(name = Name(given = callerOf(number)?.takeIf { !it.spam }?.name.orEmpty()), phones = listOf(Entry(number, "mobile")))
    fun removeCalls(ids: List<Long>) = work(null) { withContext(Dispatchers.IO) { log.remove(ids) }; loadCalls() }
    fun lastDialled(): String? = calls?.firstOrNull { it.kind == CallKind.OUTGOING }?.number
    private var numbers: Map<String, Contact> = emptyMap()
    /** The map is made in the background, so the person it names is looked up afresh. */
    fun who(number: String): Contact? = numbers[phones.normalize(number)]?.let { person(it.id) }

    // ---------- you ----------
    var me by mutableStateOf(prefs.getString("me", null)); private set
    fun thisIsMe(id: String?) { me = id; prefs.edit().putString("me", id).apply() }

    // ---------- being the contacts app ----------
    enum class Task(val title: String, val detail: String) {
        ADD("Saving a new number", "When an app says \"Add to contacts\""),
        OPEN("Opening a contact", "When you tap a person in another app"),
        PICK("Choosing a contact", "When an app asks you to pick someone"),
    }

    fun intentFor(job: Task): Intent = when (job) {
        Task.ADD -> Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE)
        Task.OPEN -> Intent(Intent.ACTION_VIEW).setDataAndType(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, "1"), ContactsContract.Contacts.CONTENT_ITEM_TYPE)
        Task.PICK -> Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)
    }

    /** The app that does [job] now: our own package, another one, or null when Android will ask. */
    fun handler(job: Task): String? = context.packageManager.resolveActivity(intentFor(job), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it != "android" && !it.endsWith("resolver") }
    fun appName(pkg: String): String = runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault("Another app")

    /** The address of a shared person or detail, for an app that asked for one. */
    suspend fun addressFor(id: String, value: String?): Uri? = withContext(outside) { runCatching { sync.address(id, value) }.onFailure { Trail.fault("answering a pick", it) }.getOrNull() }

    fun whatsApp(c: Contact): String? = c.phones.firstNotNullOfOrNull { phones.whatsAppLink(it.value) }

    // ---------- requests from other apps ----------
    fun handle(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_INSERT, Intent.ACTION_INSERT_OR_EDIT -> {
                fun extra(k: String) = intent.getCharSequenceExtra(k)?.toString().orEmpty()
                go(Screen.Edit(Contact(name = Name(given = extra(ContactsContract.Intents.Insert.NAME)),
                    phones = listOf(extra(ContactsContract.Intents.Insert.PHONE)).filter { it.isNotEmpty() }.map { Entry(it, "mobile") },
                    emails = listOf(extra(ContactsContract.Intents.Insert.EMAIL)).filter { it.isNotEmpty() }.map { Entry(it) },
                    company = extra(ContactsContract.Intents.Insert.COMPANY)), isNew = true))
            }
            Intent.ACTION_DIAL -> { home(); if (phoneApp) go(Screen.Calls); go(Screen.Keypad(intent.data?.schemeSpecificPart.orEmpty())) }
            ADD_CALL -> { fun open() { home(); go(Screen.AddCall); loadCalls() }; if (ready) open() else work(null) { while (!ready) kotlinx.coroutines.delay(50); open() } }
            HomeScreen.OPEN -> intent.getStringExtra("id")?.let { id -> work(null) { while (!ready) kotlinx.coroutines.delay(50); home(); val who = current(id); if (who != null) { go(Screen.Person(who.id, intent.getBooleanExtra("note", false))); if (intent.getStringExtra("call") == com.adabala.parichayalu.data.Alarm.pass(context)) call(context, who) } else notice = Notice("This person is no longer in your book") } }
            Intent.ACTION_SEND -> if (intent.type?.startsWith("audio/") == true) IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let { u -> work(null) { while (!ready) kotlinx.coroutines.delay(50); home(); go(Screen.Clip(u, null)) } }
            else IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(::whenOpen)
            Intent.ACTION_VIEW -> if (intent.type == android.provider.CallLog.Calls.CONTENT_TYPE) { if (phoneApp) tab(Screen.Calls) } else intent.data?.let { uri -> if (uri.authority == ContactsContract.AUTHORITY) show(uri) else whenOpen(uri) }
        }
    }

    private fun whenOpen(uri: Uri) = viewModelScope.launch { while (!ready) kotlinx.coroutines.delay(50); openFile(uri) }

    private fun show(uri: Uri) = work(null) {
        while (!ready) kotlinx.coroutines.delay(50)
        if (!allowed(Manifest.permission.READ_CONTACTS)) { notice = Notice("To open people from other apps, turn on sharing in Settings"); return@work }
        val (id, numbers) = withContext(Dispatchers.IO) { phone.resolve(uri) }
        val c = person(id) ?: people.firstOrNull { p -> p.phones.any { a -> numbers.any { b -> phones.same(a.value, b) } } }
        if (c != null) go(Screen.Person(c.id)) else notice = Notice("This person is not in your book", "Add people") { go(Screen.Bring) }
    }

    init { phone.skip = notFrom; open() } // last, so everything above is ready
}

/** Short answers for a call you can't take. */
fun replies(context: Context): List<String> = context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("replies", null)?.lines()?.filter { it.isNotBlank() }?.ifEmpty { null }
    ?: listOf("I'll call you back.", "Can't talk now. What's up?", "On my way.")
