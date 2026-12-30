package com.adabala.parichayalu.core

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** A country's dialling code, how long its own numbers are, and its clocks from west to east. */
data class Country(val name: String, val iso: String, val code: String, val length: Int, val zones: List<String>, val words: List<String> = emptyList())

object Countries {
    val all = listOf(
        Country("India", "in", "91", 10, listOf("Asia/Kolkata")),
        Country("US or Canada", "us", "1", 10, listOf("America/Los_Angeles", "America/New_York"), listOf("us", "usa", "u.s.", "america", "united states", "states", "canada")),
        Country("United Kingdom", "gb", "44", 10, listOf("Europe/London"), listOf("uk", "england", "britain", "london", "scotland")),
        Country("United Arab Emirates", "ae", "971", 9, listOf("Asia/Dubai"), listOf("uae", "dubai", "emirates", "abu dhabi")),
        Country("Australia", "au", "61", 9, listOf("Australia/Perth", "Australia/Sydney")),
        Country("Singapore", "sg", "65", 8, listOf("Asia/Singapore")),
        Country("Saudi Arabia", "sa", "966", 9, listOf("Asia/Riyadh"), listOf("saudi")),
        Country("Qatar", "qa", "974", 8, listOf("Asia/Qatar")),
        Country("Kuwait", "kw", "965", 8, listOf("Asia/Kuwait")),
        Country("Oman", "om", "968", 8, listOf("Asia/Muscat")),
        Country("Bahrain", "bh", "973", 8, listOf("Asia/Bahrain")),
        Country("Germany", "de", "49", 11, listOf("Europe/Berlin")),
        Country("France", "fr", "33", 9, listOf("Europe/Paris")),
        Country("Netherlands", "nl", "31", 9, listOf("Europe/Amsterdam"), listOf("holland")),
        Country("Ireland", "ie", "353", 9, listOf("Europe/Dublin")),
        Country("Sweden", "se", "46", 9, listOf("Europe/Stockholm")),
        Country("Switzerland", "ch", "41", 9, listOf("Europe/Zurich")),
        Country("Italy", "it", "39", 10, listOf("Europe/Rome")),
        Country("Spain", "es", "34", 9, listOf("Europe/Madrid")),
        Country("New Zealand", "nz", "64", 9, listOf("Pacific/Auckland")),
        Country("Malaysia", "my", "60", 9, listOf("Asia/Kuala_Lumpur")),
        Country("Hong Kong", "hk", "852", 8, listOf("Asia/Hong_Kong")),
        Country("Japan", "jp", "81", 10, listOf("Asia/Tokyo")),
        Country("South Africa", "za", "27", 9, listOf("Africa/Johannesburg")),
        Country("Sri Lanka", "lk", "94", 9, listOf("Asia/Colombo")),
        Country("Bangladesh", "bd", "880", 10, listOf("Asia/Dhaka")),
        Country("Nepal", "np", "977", 10, listOf("Asia/Kathmandu")),
        Country("Philippines", "ph", "63", 10, listOf("Asia/Manila")),
    )
    /** Where the person lives. Numbers written without a country code belong here. */
    @Volatile var home: Country = all[0]

    fun byIso(iso: String?): Country? = all.firstOrNull { it.iso == iso?.lowercase() || iso.equals("ca", true) && it.iso == "us" }
    /** The country of an international number, or null when it isn't listed here. */
    fun of(international: String): Country? = if (!international.startsWith("+")) null else all.filter { international.startsWith("+" + it.code) }.maxByOrNull { it.code.length }

    /** The time there now. Two times when the country is wide and the number doesn't say where. */
    fun clocks(c: Country, now: Instant): List<LocalTime> = c.zones.map { now.atZone(ZoneId.of(it)).toLocalTime() }
    /** True when it's late or early everywhere in the country. */
    fun asleep(c: Country, now: Instant) = clocks(c, now).all { it.hour >= 22 || it.hour < 7 }
}

/** How someone likes to be called. */
enum class Way(val title: String) { PHONE("Phone call"), WHATSAPP("WhatsApp call"), WHATSAPP_VIDEO("WhatsApp video"), TELEGRAM("Telegram"), SIGNAL("Signal"), MEET("Google Meet") }

private const val BY = "X-CALL-BY"
/** Null when nobody chose, so the rule for their country decides. */
val Contact.callBy: Way? get() = extras.firstOrNull { it.name == BY }?.let { e -> Way.entries.firstOrNull { it.name == e.value } }
fun Contact.withCallBy(w: Way?) = copy(extras = extras.filter { it.name != BY } + listOfNotNull(w?.let { RawProperty(BY, emptyList(), it.name) }))
private const val SIM = "X-CALL-SIM"
/** The SIM slot to call them from, 1 or 2. Null leaves it to the phone. */
val Contact.sim: Int? get() = extras.firstOrNull { it.name == SIM }?.value?.toIntOrNull()
fun Contact.withSim(n: Int?) = copy(extras = extras.filter { it.name != SIM } + listOfNotNull(n?.let { RawProperty(SIM, emptyList(), "$it") }))
/** Makes [number] the one to use first. */
fun Contact.withMain(number: String) = copy(phones = phones.map { it.copy(primary = it.value == number) })
/** The number to use first. */
val Contact.main: String? get() = (phones.firstOrNull { it.primary } ?: phones.firstOrNull())?.value

/** The country of their main number, when it isn't home. */
fun abroad(c: Contact, phones: Phones): Country? = c.main?.let { phones.normalize(it) }?.takeIf { it.startsWith("+") && !it.startsWith("+" + Countries.home.code) }?.let { Countries.of(it) ?: Country("Another country", "", "", 0, emptyList()) }
fun wayFor(c: Contact, whenAbroad: Way, phones: Phones): Way = c.callBy ?: if (abroad(c, phones) != null) whenAbroad else Way.PHONE
