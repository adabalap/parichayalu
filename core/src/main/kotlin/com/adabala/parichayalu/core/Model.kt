package com.adabala.parichayalu.core

import java.util.UUID

/** What other apps on the phone (dialer, WhatsApp, car) may see of a contact. */
enum class Privacy { PRIVATE, NAME_AND_NUMBER, FULL }

data class Name(
    val prefix: String = "",
    val given: String = "",
    val middle: String = "",
    val family: String = "",
    val suffix: String = "",
) {
    val full get() = listOf(prefix, given, middle, family, suffix).filter { it.isNotBlank() }.joinToString(" ")
}

/** A phone, email, website, date or IM. [label] is lower case for known types ("mobile", "home", "work"...). */
data class Entry(val value: String, val label: String = "", val primary: Boolean = false)

data class Address(
    val street: String = "",
    val extended: String = "",
    val poBox: String = "",
    val city: String = "",
    val region: String = "",
    val postcode: String = "",
    val country: String = "",
    val label: String = "",
) {
    val isEmpty get() = listOf(street, extended, poBox, city, region, postcode, country).all { it.isBlank() }
}

/** [targetId] is set when the person is also in the address book. */
data class Relation(val name: String, val type: String, val targetId: String? = null)

/** [base64] image data, or a [uri] if the source only linked to a picture. */
data class Photo(val base64: String = "", val type: String = "JPEG", val uri: String = "")

/** A field we do not model. It is kept as it was read, so an export gives it back. */
data class RawProperty(val name: String, val params: List<Pair<String, String>>, val value: String, val group: String = "")

data class Contact(
    val id: String = UUID.randomUUID().toString(),
    val name: Name = Name(),
    val displayName: String = "",
    val nicknames: List<String> = emptyList(),
    val phones: List<Entry> = emptyList(),
    val emails: List<Entry> = emptyList(),
    val addresses: List<Address> = emptyList(),
    val company: String = "",
    val departments: List<String> = emptyList(),
    val jobTitle: String = "",
    val websites: List<Entry> = emptyList(),
    /** ISO dates, or --MM-DD when the year is unknown. Labels "birthday" and "anniversary" are standard. */
    val dates: List<Entry> = emptyList(),
    val ims: List<Entry> = emptyList(),
    val notes: List<String> = emptyList(),
    val groups: List<String> = emptyList(),
    val relations: List<Relation> = emptyList(),
    val photo: Photo? = null,
    val starred: Boolean = false,
    val ringtone: String = "",
    val privacy: Privacy = Privacy.NAME_AND_NUMBER,
    /** ISO date after which a temporary contact lapses, or empty. */
    val expiresOn: String = "",
    val extras: List<RawProperty> = emptyList(),
) {
    val label: String
        get() = displayName.ifBlank { name.full }
            .ifBlank { nicknames.firstOrNull().orEmpty() }
            .ifBlank { company }
            .ifBlank { phones.firstOrNull()?.value.orEmpty() }
            .ifBlank { emails.firstOrNull()?.value.orEmpty() }

    val hasContent: Boolean
        get() = label.isNotBlank() || addresses.isNotEmpty() || notes.isNotEmpty()
}

private val ISO_DATE = Regex("(\\d{4}-|--)\\d{2}-\\d{2}")

/** Trims fields and drops blank ones. Everything is saved in this form. */
fun Contact.tidy(): Contact {
    fun String.t() = replace("\r\n", "\n").replace("\r", "\n").trim()
    fun List<String>.t() = map { it.t() }.filter { it.isNotEmpty() }
    fun List<Entry>.e() = map { it.copy(value = it.value.t(), label = it.label.t()) }.filter { it.value.isNotEmpty() }
    val (goodDates, badDates) = dates.e().map { if (it.value.startsWith("1604-")) it.copy(value = "-" + it.value.drop(4)) else it }
        .map { it.copy(primary = false, label = it.label.ifEmpty { "other" }) }.partition { ISO_DATE.matches(it.value) }
    return copy(
        name = with(name) { Name(prefix.t(), given.t(), middle.t(), family.t(), suffix.t()) },
        displayName = displayName.t(),
        nicknames = nicknames.t().distinct(),
        phones = phones.e(), emails = emails.e(), websites = websites.e(),
        ims = ims.e().map { it.copy(primary = false) },
        addresses = addresses.map {
            Address(it.street.t(), it.extended.t(), it.poBox.t(), it.city.t(), it.region.t(), it.postcode.t(), it.country.t(), it.label.t())
        }.filter { !it.isEmpty },
        company = company.t(), departments = departments.t(), jobTitle = jobTitle.t(),
        // the first birthday leads; a date we cannot store as a date is kept as a note
        dates = goodDates.sortedBy { if (it.label == "birthday") 0 else 1 },
        notes = notes.t() + badDates.map { "${if (it.label == "other") "date" else it.label}: ${it.value}" },
        groups = groups.t().filter { !it.equals("starred", true) && !it.equals("myContacts", true) }.distinct(),
        relations = relations.map { it.copy(name = it.name.t(), type = it.type.t(), targetId = it.targetId?.ifBlank { null }) }
            .filter { it.name.isNotEmpty() },
        ringtone = ringtone.t(), expiresOn = expiresOn.t(),
    )
}

/** What is safe to hand to someone else: how to reach them, and none of your own notes, links, groups or dates. */
fun Contact.card() = Contact(id = id, name = name, displayName = displayName, phones = phones, emails = emails, addresses = addresses, company = company,
    departments = departments, jobTitle = jobTitle, websites = websites, photo = photo)

/** One record that could not be read, or was read only in part. */
data class ImportProblem(val record: Int, val reason: String, val raw: String, val skipped: Boolean)

data class ImportResult(val contacts: List<Contact>, val problems: List<ImportProblem>)

/** Decodes a contacts file. Handles UTF-8, UTF-16 with a byte order mark, and old Windows exports. */
fun decodeText(bytes: ByteArray): String {
    fun at(i: Int) = if (i < bytes.size) bytes[i].toInt() and 0xFF else -1
    if (at(0) == 0xEF && at(1) == 0xBB && at(2) == 0xBF) return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    if (at(0) == 0xFF && at(1) == 0xFE) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    if (at(0) == 0xFE && at(1) == 0xFF) return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    return try {
        Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    } catch (_: java.nio.charset.CharacterCodingException) {
        String(bytes, charset("windows-1252"))
    }
}
