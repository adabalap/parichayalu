package com.adabala.parichayalu.core

import java.text.Normalizer

/** Lets a name typed in English find one saved in Telugu, and the other way round. */
object Telugu {
    private val VOWELS = mapOf('అ' to "a", 'ఆ' to "a", 'ఇ' to "i", 'ఈ' to "i", 'ఉ' to "u", 'ఊ' to "u", 'ఋ' to "ru", 'ఎ' to "e", 'ఏ' to "e",
        'ఐ' to "ai", 'ఒ' to "o", 'ఓ' to "o", 'ఔ' to "au")
    private val SIGNS = mapOf('ా' to "a", 'ి' to "i", 'ీ' to "i", 'ు' to "u", 'ూ' to "u", 'ృ' to "ru", 'ె' to "e", 'ే' to "e", 'ై' to "ai",
        'ొ' to "o", 'ో' to "o", 'ౌ' to "au", '్' to "")
    private val CONSONANTS = mapOf('క' to "k", 'ఖ' to "kh", 'గ' to "g", 'ఘ' to "gh", 'ఙ' to "n", 'చ' to "ch", 'ఛ' to "ch", 'జ' to "j", 'ఝ' to "jh",
        'ఞ' to "n", 'ట' to "t", 'ఠ' to "th", 'డ' to "d", 'ఢ' to "dh", 'ణ' to "n", 'త' to "t", 'థ' to "th", 'ద' to "d", 'ధ' to "dh", 'న' to "n",
        'ప' to "p", 'ఫ' to "ph", 'బ' to "b", 'భ' to "bh", 'మ' to "m", 'య' to "y", 'ర' to "r", 'ఱ' to "r", 'ల' to "l", 'ళ' to "l", 'వ' to "v",
        'శ' to "sh", 'ష' to "sh", 'స' to "s", 'హ' to "h")
    private val LABIAL = setOf('ప', 'ఫ', 'బ', 'భ', 'మ')

    fun toEnglish(s: String): String = buildString {
        s.forEachIndexed { i, c ->
            val next = s.getOrNull(i + 1)
            when (c) {
                in CONSONANTS -> { append(CONSONANTS[c]); if (next !in SIGNS) append('a') }
                in VOWELS -> append(VOWELS[c])
                in SIGNS -> append(SIGNS[c])
                'ం' -> append(if (next in LABIAL) 'm' else 'n')
                'ః' -> append('h')
                '\u200c', '\u200d' -> Unit
                else -> append(c)
            }
        }
    }

    // made once: this runs for every word in the book
    private val MARKS = Regex("(?<=[a-zA-Z])\\p{M}+"); private val BREATH = Regex("([kgcjtdbs])h"); private val DOUBLES = Regex("(\\p{L})\\1+")
    private val LAST_Y = Regex("(?<=[bcdfghjklmnprstv])y"); private val LONG_I = Regex("i[iy]")

    /** Folds spelling differences: Laxmi/Lakshmi, Sita/Seetha, Surya/Soorya, Vijay/Wijay. */
    fun fold(s: String): String {
        val plain = Normalizer.normalize(toEnglish(s), Normalizer.Form.NFD).replace(MARKS, "").lowercase()
        return plain.replace("x", "ks").replace("ee", "i").replace("oo", "u").replace("w", "v").replace("ph", "f").replace("z", "j").replace("q", "k")
            .replace(BREATH, "$1").replace(DOUBLES, "$1")
            .replace(LAST_Y, "i").replace(LONG_I, "i") // Reddy and రెడ్డి, Surya and Suriya
    }

    /** Puts names in both scripts into one A to Z order: లక్ష్మి sits between Kiran and Meera. */
    fun sortKey(name: String): String = toEnglish(name).trim().lowercase()

    /** The heading a name is listed under: A to Z, or # for numbers and other scripts. */
    fun section(name: String): Char = Normalizer.normalize(sortKey(name), Normalizer.Form.NFD).firstOrNull()?.uppercaseChar()?.takeIf { it in 'A'..'Z' } ?: '#'

    // ---------- the letter shown in a person's circle ----------

    private val LATIN_CONSONANTS = listOf("ksh" to "క్ష", "chh" to "ఛ", "ch" to "చ", "sh" to "శ", "th" to "త", "dh" to "ధ", "bh" to "భ", "ph" to "ఫ",
        "kh" to "ఖ", "gh" to "ఘ", "jh" to "ఝ", "gn" to "జ్ఞ", "k" to "క", "c" to "క", "q" to "క", "g" to "గ", "j" to "జ", "z" to "జ", "t" to "ట", "d" to "ద",
        "n" to "న", "p" to "ప", "f" to "ఫ", "b" to "బ", "m" to "మ", "y" to "య", "r" to "ర", "l" to "ల", "v" to "వ", "w" to "వ", "s" to "స", "h" to "హ", "x" to "జ")
    private val LATIN_VOWELS = listOf("aa" to ("ఆ" to "ా"), "ai" to ("ఐ" to "ై"), "au" to ("ఔ" to "ౌ"), "ee" to ("ఈ" to "ీ"), "ea" to ("ఈ" to "ీ"), "oo" to ("ఊ" to "ూ"),
        "ou" to ("ఔ" to "ౌ"), "a" to ("అ" to ""), "i" to ("ఇ" to "ి"), "u" to ("ఉ" to "ు"), "e" to ("ఎ" to "ె"), "o" to ("ఓ" to "ో"))
    private val TITLES = setOf("dr", "mr", "mrs", "ms", "prof", "sri", "smt", "shri")

    /** First letter for [name], in Telugu script when [telugu] is on. Falls back to the name's own first letter. */
    fun initial(name: String, telugu: Boolean = true): String {
        val words = name.trim().split(Regex("[\\s.]+")).filter { it.isNotEmpty() }
        val word = words.firstOrNull { it.lowercase() !in TITLES && it[0].isLetter() } ?: words.firstOrNull() ?: return "?"
        if (word[0] in 'ఀ'..'౿') return firstCluster(word)
        if (!word[0].isLetter()) return "#"
        val w = word.lowercase()
        if (!telugu || w[0] !in 'a'..'z') return word.substring(0, word.offsetByCodePoints(0, 1)).uppercase()
        LATIN_VOWELS.firstOrNull { w.startsWith(it.first) }?.let { return it.second.first }
        val (latin, letter) = LATIN_CONSONANTS.first { w.startsWith(it.first) }
        val rest = w.drop(latin.length)
        if (rest.startsWith("ri") && latin == "k") return "కృ"
        LATIN_VOWELS.firstOrNull { rest.startsWith(it.first) }?.let { return letter + it.second.second }
        if (rest.startsWith("r")) return letter + "్ర"
        return letter
    }

    private fun firstCluster(w: String): String {
        var i = 1
        while (i < w.length) {
            val c = w[i]
            if (c == '్' && i + 1 < w.length && w[i + 1] in CONSONANTS) i += 2
            else if (c in SIGNS && c != '్' || c == 'ం') i++ else break
        }
        return w.substring(0, i)
    }
}

/** Finds people by name in either script, number, place, job, group or anything in the notes. */
class Search(val all: List<Contact>, before: Search? = null) {
    private class Row(val contact: Contact, val names: List<String>, val rest: List<String>, val digits: List<String>)
    private val split = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    private fun words(s: String) = s.split(split).filter { it.isNotEmpty() }.map(Telugu::fold)
    private val byContact: java.util.IdentityHashMap<Contact, Row> = java.util.IdentityHashMap<Contact, Row>().apply {
        all.forEach { c -> put(c, before?.byContact?.get(c) ?: row(c)) } // most people are the same object as last time
    }
    private val rows = all.map { byContact.getValue(it) }
    private fun row(c: Contact) =
        Row(c, words((listOf(c.label, c.name.full) + c.nicknames).joinToString(" ")),
            words((c.notes + c.groups + c.departments + c.pastCompanies + c.followUps.map { it.what } + c.company + c.jobTitle + c.addresses.map { "${it.street} ${it.extended} ${it.city} ${it.region} ${it.country}" } +
                c.relations.flatMap { listOf(it.name, it.type) } + c.emails.map { it.value }).joinToString(" ")),
            c.phones.map { p -> p.value.mapNotNull { Character.digit(it, 10).takeIf { d -> d >= 0 } }.joinToString("") })

    /** Names that start with the words come first, then matches elsewhere. */
    fun find(query: String): List<Contact> {
        val digits = query.filter { it.isDigit() }.map { Character.digit(it, 10) }.joinToString("")
        if (digits.length >= 3 && query.none { it.isLetter() }) return rows.filter { r -> r.digits.any { digits in it } }.map { it.contact }
        val q = words(query)
        if (q.isEmpty()) return rows.map { it.contact }
        val byName = rows.filter { r -> q.all { w -> r.names.any { it.startsWith(w) } } }
        val taken = byName.map { it.contact.id }.toSet()
        return (byName + rows.filter { r -> r.contact.id !in taken && q.all { w -> (r.names + r.rest).any { it.startsWith(w) } } }).map { it.contact }
    }
}
