package com.evansappstudio.doapp.alarm

import java.util.Locale

/**
 * Tidies a title typed as a sentence ("remind me to turn the pool hose off in one hour").
 * [DateParser] has already cut the date, time and repeat words out; this drops the lead-in
 * and capitalises the first letter. Pure Kotlin, no Android imports.
 */
object TitleTidy {
    /** Lead-ins dropped from the start, longest first so "remind me to" wins over "remind me". */
    private val LEAD_INS: List<String> = listOf(
        "please remind me to",
        "please remind me",
        "remind me to",
        "remind me about",
        "remind me of",
        "remind me",
        "don't forget to",
        "dont forget to",
        "don\u2019t forget to",
        "i need to",
        "i have to",
        "i've got to",
        "need to",
    ).sortedByDescending { it.length }

    /** [title] without a lead-in at the start, or [title] itself when that would leave nothing. */
    fun stripLeadIn(title: String): String {
        val text = title.trim().replace(Regex("\\s+"), " ")
        val lower = text.lowercase(Locale.ROOT)
        for (lead in LEAD_INS) {
            if (!lower.startsWith(lead)) continue
            val rest = text.substring(lead.length)
            if (rest.isNotEmpty() && !rest[0].isWhitespace() && rest[0] != ',') continue
            val tidy = rest.trimStart(' ', ',', ':', '-').trim()
            if (tidy.isNotEmpty()) return tidy
        }
        return text
    }

    /** The title to save after a parse: lead-in dropped, trimmed, first letter capitalised. */
    fun tidy(title: String): String = capitalise(stripLeadIn(title))

    /**
     * The title to save when no date words were found: only a lead-in is dropped (and the
     * first letter capitalised when it was). "Fix this" and "bins out" stay exactly as typed.
     */
    fun tidyPlain(title: String): String {
        val text = title.trim()
        val stripped = stripLeadIn(text)
        return if (stripped == text.replace(Regex("\\s+"), " ")) text else capitalise(stripped)
    }

    private fun capitalise(text: String): String =
        text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
}
