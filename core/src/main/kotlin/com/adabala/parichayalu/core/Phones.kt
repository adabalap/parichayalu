package com.adabala.parichayalu.core

/** Compares and formats phone numbers. A number without a country code belongs to [Countries.home]. */
class Phones(private val countryCode: String = Countries.home.code, private val nationalLength: Int = Countries.home.length) {

    /** International form for matching (+919876543210). Short codes and unrecognised numbers keep their digits only. */
    fun normalize(raw: String): String {
        val main = raw.substringBefore(',').substringBefore(';').substringBefore("ext", raw.substringBefore(',').substringBefore(';'))
        val digits = buildString {
            for (c in main) {
                val d = Character.digit(c, 10) // also reads Telugu and other Indian digits
                if (d >= 0) append(d) else if ((c == '+' || c == '＋') && isEmpty()) append('+')
            }
        }
        val plain = digits.removePrefix("+")
        return when {
            digits.startsWith("+0") -> digits
            // "+91 (0) 98765 43210"
            digits.startsWith("+${countryCode}0") && plain.length == countryCode.length + 1 + nationalLength ->
                "+$countryCode" + plain.drop(countryCode.length + 1)
            digits.startsWith("+") -> digits
            plain.startsWith("00") && plain.length > nationalLength -> "+" + plain.drop(2)
            plain.length == nationalLength && !plain.startsWith("0") -> "+$countryCode$plain"
            plain.length == nationalLength + 1 && plain.startsWith("0") -> "+$countryCode" + plain.drop(1)
            plain.length == nationalLength + countryCode.length && plain.startsWith(countryCode) -> "+$plain"
            else -> plain
        }
    }

    fun same(a: String, b: String): Boolean = normalize(a).let { it.isNotEmpty() && it == normalize(b) }

    /** Opens a WhatsApp chat without the number being in the phone's contacts. Null for short codes. */
    fun whatsAppLink(raw: String): String? =
        normalize(raw).takeIf { it.startsWith("+") && it.length in 9..16 }?.let { "https://wa.me/" + it.drop(1) }
}
