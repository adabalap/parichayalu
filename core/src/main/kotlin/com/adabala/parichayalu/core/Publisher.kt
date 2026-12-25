package com.adabala.parichayalu.core

import java.security.MessageDigest

/** Exactly what is copied into Android's shared contacts, where the dialer, WhatsApp and other permitted apps can read it. */
data class Published(val id: String, val name: String, val phones: List<Entry>, val emails: List<Entry> = emptyList(),
    val company: String = "", val jobTitle: String = "", val addresses: List<Address> = emptyList(), val ringtone: String = "") {
    /** Stored beside the Android record, so unchanged contacts are not rewritten. */
    val fingerprint: String by lazy {
        MessageDigest.getInstance("SHA-256").digest((if (ringtone.isEmpty()) toString().substringBeforeLast(", ringtone=") + ")" else toString()).toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    }
}

data class PublishPlan(val insert: List<Published>, val update: List<Published>, val delete: List<String>)

object Publisher {
    /** Null means this contact stays inside the app. [today] is an ISO date. */
    fun view(c: Contact, today: String, phones: Phones = Phones()): Published? {
        val expired = c.expiresOn.isNotEmpty() && c.expiresOn < today
        if (c.privacy == Privacy.PRIVATE || expired || c.label.isEmpty()) return null
        val numbers = c.phones.map { it.copy(value = phones.normalize(it.value).ifEmpty { it.value }) }.distinctBy { it.value }
        return when (c.privacy) {
            // with no number there is nothing for caller ID or WhatsApp to use
            Privacy.NAME_AND_NUMBER -> if (numbers.isEmpty()) null else Published(c.id, c.label, numbers)
            else -> Published(c.id, c.label, numbers, c.emails, c.company, c.jobTitle, c.addresses)
        }
    }

    /** [current] maps contact id to the fingerprint already on the phone. */
    fun plan(contacts: List<Contact>, current: Map<String, String>, today: String, phones: Phones = Phones(), ringtone: (Contact) -> String = { "" }): PublishPlan {
        val wanted = contacts.mapNotNull { c -> view(c, today, phones)?.copy(ringtone = ringtone(c)) }
        val ids = wanted.map { it.id }.toSet()
        return PublishPlan(
            insert = wanted.filter { it.id !in current },
            update = wanted.filter { it.id in current && current[it.id] != it.fingerprint },
            delete = current.keys.filter { it !in ids },
        )
    }
}
