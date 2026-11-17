package com.klaver.notes.desktop.reminders

import com.klaver.notes.desktop.integration.SystemFormats
import java.util.Calendar
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The date and time fields of the dialog of a reminder: what they write, what they read. */
class ReminderFieldsTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        SystemFormats.reset()
    }

    private fun day(year: Int, month: Int, day: Int) =
        Calendar.getInstance().run {
            clear()
            set(year, month, day)
            timeInMillis
        }

    @Test
    fun theDateIsTheShortOneOfTheLanguageWithFourDigitsForTheYear() {
        Locale.setDefault(Locale.FRANCE)
        assertEquals("17/11/2026", formatDateField(day(2026, Calendar.NOVEMBER, 17)))
        assertEquals(day(2026, Calendar.NOVEMBER, 17), parseDateField(" 17/11/2026 ")?.timeInMillis)
        Locale.setDefault(Locale.US)
        assertEquals("11/17/2026", formatDateField(day(2026, Calendar.NOVEMBER, 17)))
        assertEquals(day(2026, Calendar.NOVEMBER, 17), parseDateField("11/17/2026")?.timeInMillis)
    }

    @Test
    fun aDateThatIsNotOneIsRefused() {
        Locale.setDefault(Locale.FRANCE)
        listOf("", "31/02/2026", "17/11", "17/11/26", "17-11-2026", "17/11/2026x").forEach {
            assertNull(it, parseDateField(it))
        }
    }

    @Test
    fun theTimeFollowsTheClockOfTheSession() {
        Locale.setDefault(Locale.US)
        SystemFormats.uses24Hours = true
        assertEquals("09:05", formatTimeField(9, 5))
        assertEquals("16:00", formatTimeField(16, 0))
        SystemFormats.uses24Hours = false
        assertEquals("4:00 PM", formatTimeField(16, 0))
        assertEquals("12:30 AM", formatTimeField(0, 30))
    }

    @Test
    fun theTimeIsReadOnBothClocks() {
        Locale.setDefault(Locale.US)
        assertEquals(16 to 0, parseTimeField("16:00"))
        assertEquals(16 to 0, parseTimeField("16"))
        assertEquals(16 to 30, parseTimeField("16h30"))
        assertEquals(9 to 30, parseTimeField("930"))
        assertEquals(16 to 5, parseTimeField("4:05 PM"))
        assertEquals(16 to 0, parseTimeField("4pm"))
        assertEquals(0 to 15, parseTimeField("12:15 a.m."))
        assertEquals(12 to 0, parseTimeField("12 PM"))
        listOf("", "24:00", "16:60", "13 PM", "0 AM", "16:00 xyz", "4:5").forEach {
            assertNull(it, parseTimeField(it))
        }
    }

    @Test
    fun theCalendarStartsTheWeekOnTheFirstDayOfTheSession() {
        Locale.setDefault(Locale.US)
        assertEquals(
            Calendar.SUNDAY,
            Calendar.getInstance(SystemFormats.calendarLocale()).firstDayOfWeek,
        )
        SystemFormats.firstDayOfWeek = Calendar.MONDAY
        assertEquals(
            Calendar.MONDAY,
            Calendar.getInstance(SystemFormats.calendarLocale()).firstDayOfWeek,
        )
        // The language of the app stays the one of its texts
        assertEquals("en", SystemFormats.calendarLocale().language)
        Locale.setDefault(Locale.FRANCE)
        SystemFormats.firstDayOfWeek = Calendar.SUNDAY
        assertEquals(
            Calendar.SUNDAY,
            Calendar.getInstance(SystemFormats.calendarLocale()).firstDayOfWeek,
        )
        SystemFormats.firstDayOfWeek = Calendar.SATURDAY
        assertEquals(
            Calendar.SATURDAY,
            Calendar.getInstance(SystemFormats.calendarLocale()).firstDayOfWeek,
        )
    }
}
