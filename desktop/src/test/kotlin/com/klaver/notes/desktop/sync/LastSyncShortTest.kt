package com.klaver.notes.desktop.sync

import com.klaver.notes.desktop.integration.SystemFormats
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * What the row of a device in the menu says of its last synchronisation: the time alone when it was
 * today, else a short date, on the clock and in the order of the session.
 */
class LastSyncShortTest {
    private lateinit var defaultLocale: Locale
    private val zone = ZoneId.of("Europe/Paris")
    private val today = LocalDate.of(2026, 12, 11)

    private fun at(day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        SystemFormats.reset()
    }

    @Test
    fun aSynchronisationOfTodayIsTheTimeAlone() {
        assertEquals("14:32", formatLastSyncShort(at(11, 14, 32), today, zone))
        assertEquals("00:00", formatLastSyncShort(at(11, 0, 0), today, zone))
    }

    @Test
    fun aSynchronisationOfAnotherDayIsTheShortDateWithoutTheYear() {
        assertEquals("10 déc.", formatLastSyncShort(at(10, 23, 50), today, zone))
        assertEquals("1 déc.", formatLastSyncShort(at(1, 8, 0), today, zone))
    }

    @Test
    fun theDayIsTheOneOfTheZoneNotOfUtc() {
        // 23:50 in Paris is 22:50 in UTC, but 00:30 of the 11th in Paris is 23:30 of the 10th in
        // UTC
        assertEquals("00:30", formatLastSyncShort(at(11, 0, 30), today, zone))
    }

    @Test
    fun theTimeFollowsTheClockOfTheSession() {
        SystemFormats.uses24Hours = false
        assertEquals("2:32 PM", formatLastSyncShort(at(11, 14, 32), today, zone).replace(' ', ' '))
    }

    @Test
    fun theDateFollowsTheLanguageOfTheApp() {
        Locale.setDefault(Locale.US)
        assertEquals("Dec 10", formatLastSyncShort(at(10, 9, 0), today, zone))
    }
}
