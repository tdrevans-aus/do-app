package com.evansappstudio.doapp.ui

import com.evansappstudio.doapp.alarm.QuickTimes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * AT-1 (Spec 14): Due-derived wording is gone and stays gone. Checks every string in
 * res/values/strings.xml and every string literal in the main Kotlin sources (src/main only:
 * tests, specs and the debug source set, whose log lines the phone runners read, are not
 * user-facing and are not scanned; comments are skipped).
 */
class DueWordingTest {
    @Test
    fun at1NoBannedPhraseInStringsXml() {
        val values = stringValues(projectFile("src/main/res/values/strings.xml").readText())
        assertTrue(values.size > 100)
        assertEquals(emptyList<String>(), offences(values.map { "strings.xml: $it" to it }))
    }

    @Test
    fun at1NoBannedPhraseInKotlinUiSources() {
        val root = projectFile("src/main/java")
        val literals = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { file ->
            kotlinLiterals(file.readLines()).map { "${file.name}: $it" to it }
        }.toList()
        assertTrue(literals.size > 500)
        assertEquals(emptyList<String>(), offences(literals))
    }

    @Test
    fun at1TheOldTwelveTimeLabelsAreNotDosDefaults() {
        val zone = ZoneId.of("Australia/Perth")
        for (hour in listOf(8, 20)) {
            val now = ZonedDateTime.of(2026, 11, 25, hour, 0, 0, 0, zone).toInstant().toEpochMilli()
            for (is24 in listOf(false, true)) {
                val labels = QuickTimes.FACTORY.map { QuickTimes.label(it, is24, Locale.US, now, zone) }
                assertEquals(emptyList<String>(), labels.filter { it in OLD_TWELVE })
            }
        }
    }

    @Test
    fun at1TheCheckCatchesAPlantedPhrase() {
        val planted = kotlinLiterals(listOf("    Text(\"Remind me to...\")", "// \"Quick Times\" in a comment is fine"))
        assertEquals(listOf("Remind me to..."), planted)
        assertEquals(1, offences(planted.map { it to it }).size)
        assertEquals(listOf("Set & Remove"), stringValues("<resources><string name=\"x\">Set &amp; Remove</string></resources>"))
        assertEquals(1, offences(listOf("x" to "Set & Remove")).size)
    }

    private fun offences(texts: List<Pair<String, String>>): List<String> =
        texts.flatMap { (where, text) -> BANNED.filter { text.contains(it) }.map { "$where contains \"$it\"" } }

    private fun stringValues(xml: String): List<String> =
        Regex("<(string|item)[^>]*>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            .map { it.groupValues[2].replace("&amp;", "&").replace("\\'", "'").replace("\\\"", "\"") }
            .toList()

    private fun kotlinLiterals(lines: List<String>): List<String> = lines
        .filterNot { line -> line.trim().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") } }
        .flatMap { line -> Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(line).map { it.groupValues[1] }.toList() }

    private fun projectFile(path: String): File =
        listOf(File(path), File("app/$path")).firstOrNull { it.exists() } ?: error("missing $path")

    companion object {
        /** Spec 3's twelve factory labels, as Due showed them. */
        val OLD_TWELVE = listOf(
            "9:30 am", "12:00 pm", "6:30 pm", "10:00 pm",
            "+10 min.", "+1 hr", "+3 hrs", "+1 day",
            "-10 min.", "-1 hr", "-3 hrs", "-1 day",
            "09:30", "12:00", "18:30", "22:00",
        )

        /**
         * The Due review's list. The generic adjustment labels (+1 hr, +1 day, -1 hr, -1 day) and the
         * 24-hour clock times are left out of the source scan because they are ordinary words used by
         * Spec 2 snooze labels and time formats; the factory check above covers them.
         */
        val BANNED = listOf(
            "Remind me to",
            "Set & Remove",
            "Set to \"",
            "Quick Times",
            "Quick Access",
            "Prominent",
            "Postpone behaviour",
            "Postpone Behavior",
            "Defaults for new reminders",
            "Parse dates",
            "Parse Dates",
            "Interval on time picker",
            "Snooze to",
            "Critical Alert",
            "Standard Alert",
            "Repeat Off",
            "Week starts on",
            "Full-screen alerts",
            "9:30 am",
            "12:00 pm",
            "6:30 pm",
            "10:00 pm",
            "+10 min.",
            "-10 min.",
            "+3 hrs",
            "-3 hrs",
        )
    }
}
