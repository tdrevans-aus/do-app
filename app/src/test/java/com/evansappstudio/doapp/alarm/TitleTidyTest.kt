package com.evansappstudio.doapp.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** What the form saves for a sentence typed as a request: the parser's leftover, tidied. */
class TitleTidyTest {
    private val zone: ZoneId = ZoneId.of("Australia/Perth")
    private val now: Long = at(2026, 12, 5, 9, 24)
    private val draft: Long = now + 5 * 60_000L

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone).toInstant().toEpochMilli()

    /** The saved title and due time after the form applies the parse. */
    private fun saved(text: String): Pair<String, Long?> {
        val match = DateParser.parse(text, now, draft, zone)
        return if (match == null) TitleTidy.tidyPlain(text) to null else TitleTidy.tidy(match.title) to match.dueAt
    }

    @Test
    fun poolHoseSentenceSavesAsTheJobAtOneHourLater() {
        val (title, due) = saved("remind me to turn the pool hose off in one hour")
        assertEquals("Turn the pool hose off", title)
        assertEquals(now + 60 * 60_000L, due)
    }

    @Test
    fun anHourAndOneHourAreTheSameAsOneHour() {
        for (phrase in listOf("in an hour", "in 1 hour", "in one hour")) {
            val (title, due) = saved("remind me to turn the pool hose off $phrase")
            assertEquals(phrase, "Turn the pool hose off", title)
            assertEquals(phrase, now + 60 * 60_000L, due)
        }
        assertEquals(now + 2 * 60 * 60_000L, saved("call mum in two hours").second)
    }

    @Test
    fun numberWordsOnlyCountStraightAfterIn() {
        assertEquals(null, DateParser.parse("buy one day pass", now, draft, zone))
        assertEquals(null, DateParser.parse("walk the dog once a day", now, draft, zone))
        assertEquals(null, DateParser.parse("a day at the beach", now, draft, zone))
    }

    @Test
    fun dateFirstThenLeadIn() {
        val (title, due) = saved("tomorrow at 9 remind me to call mum")
        assertEquals("Call mum", title)
        assertEquals(at(2026, 12, 6, 9, 0), due)
    }

    @Test
    fun leadInsAreDroppedAtTheStartOnly() {
        assertEquals("Call mum", TitleTidy.tidy("remind me to call mum"))
        assertEquals("Call mum", TitleTidy.tidy("Remind me to call mum"))
        assertEquals("Book the dentist", TitleTidy.tidy("remind me book the dentist"))
        assertEquals("Water the ferns", TitleTidy.tidy("don't forget to water the ferns"))
        assertEquals("Water the ferns", TitleTidy.tidy("dont forget to water the ferns"))
        assertEquals("Pay rent", TitleTidy.tidy("I need to pay rent"))
        assertEquals("Pay rent", TitleTidy.tidy("i have to pay rent"))
        assertEquals("Pay rent", TitleTidy.tidy("need to pay rent"))
        // Mid-sentence words are the user's.
        assertEquals("Ask dad to remind me to ring", TitleTidy.tidy("ask dad to remind me to ring"))
        // A word that merely starts the same is not a lead-in.
        assertEquals("Needle and thread", TitleTidy.tidy("needle and thread"))
        // Nothing left after the lead-in: keep what was typed.
        assertEquals("Remind me", TitleTidy.tidy("remind me"))
    }

    @Test
    fun titlesWithoutALeadInStayExactlyAsTyped() {
        assertEquals("Fix this", TitleTidy.tidyPlain("Fix this"))
        assertEquals("fix this", TitleTidy.tidyPlain("fix this"))
        assertEquals("Fix this", saved("Fix this").first)
        assertEquals("bins out", TitleTidy.tidyPlain("bins out"))
        assertEquals("Call mum", TitleTidy.tidyPlain("remind me to call mum"))
    }

    @Test
    fun aParsedTitleIsCapitalised() {
        assertEquals("Call mum", saved("call mum in 1 hour").first)
        assertNotNull(saved("call mum in 1 hour").second)
    }

    @Test
    fun shareAndFormShareTheSameTidy() {
        val draft = com.evansappstudio.doapp.capture.CaptureDrafts.fromText(
            "remind me to turn the pool hose off in one hour", now, zone,
        )!!
        assertEquals("Turn the pool hose off", draft.title)
        assertEquals(now + 60 * 60_000L, draft.dueAt)
    }
}
