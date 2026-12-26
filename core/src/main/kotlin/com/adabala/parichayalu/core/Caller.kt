package com.adabala.parichayalu.core

/** What the network said about a number nobody has saved. */
data class Caller(val name: String, val spam: Boolean) {
    /** Spam always says so first, with whatever name came along. */
    fun title(number: String) = if (spam) "Spam: " + name.ifEmpty { number.ifEmpty { "hidden number" } } else name.ifEmpty { number }

    companion object {
        private val SPAM = Regex("\\b(spam|scam|fraud|robocall|telemarket\\w*)\\b", RegexOption.IGNORE_CASE)
        /** "Airtel Warning: SPAM", "Suspected Spam -", "[SPAM]" and the like. */
        private val NOISE = Regex("\\b(airtel|jio|vodafone|idea|vi|bsnl|truecaller)\\s+(warning|alert)\\b|\\b(warning|alert|suspected|likely|potential|possible|maybe|reported)\\b(?=[^\\p{L}]*(spam|scam|fraud|robocall|telemarket))|\\b(spam|scam|fraud|robocall|telemarket\\w*)\\b(\\s+(risk|likely|caller|call|warning|alert)\\b)?", RegexOption.IGNORE_CASE)

        fun read(said: String?): Caller {
            val raw = said?.trim().orEmpty()
            if (!SPAM.containsMatchIn(raw)) return Caller(if (raw.any { it.isLetter() } && raw.lowercase() !in NOBODY) raw else "", false)
            val rest = raw.replace(NOISE, " ").replace(Regex("\\s+"), " ").trim { !it.isLetterOrDigit() }
            return Caller(if (rest.any { it.isLetter() }) rest else "", true)
        }
        private val NOBODY = setOf("unknown", "private", "unavailable", "anonymous", "unknown caller", "private number", "no caller id")
    }
}
