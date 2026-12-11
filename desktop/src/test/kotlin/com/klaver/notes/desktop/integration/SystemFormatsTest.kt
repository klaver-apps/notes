package com.klaver.notes.desktop.integration

import com.klaver.notes.desktop.reminders.formatReminderDate
import com.klaver.notes.desktop.reminders.formatReminderTime
import com.klaver.notes.desktop.reminders.uses24Hours
import java.nio.file.Files
import java.nio.file.Path
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The clock of the session (12 or 24 hours), read from a configuration of test, and the times of
 * the reminders that follow it whatever the language of the app.
 */
class SystemFormatsTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var defaultLocale: Locale
    private lateinit var defaultZone: TimeZone

    @Before
    fun setUp() {
        defaultLocale = Locale.getDefault()
        defaultZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        TimeZone.setDefault(defaultZone)
        SystemFormats.reset()
    }

    private fun config(name: String, text: String): Path =
        folder.root.toPath().also { Files.writeString(it.resolve(name), text) }

    private fun kde(config: Path, vararg env: Pair<String, String>) =
        SystemFormats.read(
            mapOf("XDG_CURRENT_DESKTOP" to "KDE", "XDG_CONFIG_HOME" to config.toString()) + env,
            noGnome,
        )

    private fun kdeClock(config: Path, vararg env: Pair<String, String>) =
        kde(config, *env).uses24Hours

    private fun kdeWeek(config: Path, vararg env: Pair<String, String>) =
        kde(config, *env).firstDayOfWeek

    private val noGnome: () -> String? = { error("not GNOME") }

    @Test
    fun kdeClockForcedTo24HoursWinsOverAnEnglishSession() {
        val config =
            config(
                "plasma-org.kde.plasma.desktop-appletsrc",
                "[Containments][2][Applets][20]\nplugin=org.kde.plasma.digitalclock\n\n" +
                    "[Containments][2][Applets][20][Configuration][Appearance]\nuse24hFormat=2\n",
            )
        assertEquals(true, kdeClock(config, "LC_ALL" to "en_US.UTF-8"))
    }

    @Test
    fun kdeClockForcedTo12Hours() {
        val config = config("plasma-org.kde.plasma.desktop-appletsrc", "use24hFormat=0\n")
        assertEquals(false, kdeClock(config, "LC_ALL" to "fr_FR.UTF-8"))
    }

    @Test
    fun kdeClockOnTheRegionFollowsTheTimesOfTheRegion() {
        config("plasma-org.kde.plasma.desktop-appletsrc", "use24hFormat=1\n")
        val config = config("plasma-localerc", "[Formats]\nLANG=en_US.UTF-8\nLC_TIME=fr_FR.UTF-8\n")
        assertEquals(true, kdeClock(config, "LC_ALL" to "en_US.UTF-8"))
        config("plasma-localerc", "[Formats]\nLANG=en_US.UTF-8\n")
        assertEquals(false, kdeClock(config, "LC_ALL" to "fr_FR.UTF-8"))
    }

    @Test
    fun gnomeClock() {
        val env = mapOf("XDG_CURRENT_DESKTOP" to "ubuntu:GNOME", "LANG" to "en_US.UTF-8")
        assertEquals(true, SystemFormats.read(env) { "'24h'\n" }.uses24Hours)
        assertEquals(
            false,
            SystemFormats.read(env + ("LANG" to "fr_FR.UTF-8")) { "'12h'" }.uses24Hours,
        )
        // gsettings missing: the locale of the times
        assertEquals(false, SystemFormats.read(env) { null }.uses24Hours)
    }

    @Test
    fun otherDesktopsFollowTheLocaleOfTheTimes() {
        val env = mapOf("XDG_CURRENT_DESKTOP" to "XFCE", "LANG" to "en_US.UTF-8")
        assertEquals(false, SystemFormats.read(env, noGnome).uses24Hours)
        assertEquals(
            true,
            SystemFormats.read(env + ("LC_TIME" to "en_GB.UTF-8"), noGnome).uses24Hours,
        )
        assertEquals(false, SystemFormats.read(env + ("LC_ALL" to "en_US"), noGnome).uses24Hours)
        assertEquals(true, SystemFormats.read(mapOf("LANG" to "C.UTF-8"), noGnome).uses24Hours)
        assertNull(SystemFormats.read(emptyMap(), noGnome).uses24Hours)
    }

    @Test
    fun kdeCalendarForcedToMondayWinsOverAnAmericanSession() {
        val config =
            config(
                "plasma-org.kde.plasma.desktop-appletsrc",
                "[Containments][2][Applets][20][Configuration][Appearance]\nfirstDayOfWeek=1\n",
            )
        assertEquals(Calendar.MONDAY, kdeWeek(config, "LC_ALL" to "en_US.UTF-8"))
        config("plasma-org.kde.plasma.desktop-appletsrc", "firstDayOfWeek=0\n")
        assertEquals(Calendar.SUNDAY, kdeWeek(config, "LC_ALL" to "fr_FR.UTF-8"))
    }

    @Test
    fun kdeCalendarOnTheRegionStartsTheWeekAsTheRegion() {
        config("plasma-org.kde.plasma.desktop-appletsrc", "firstDayOfWeek=-1\n")
        val config = config("plasma-localerc", "[Formats]\nLANG=en_US.UTF-8\nLC_TIME=fr_FR.UTF-8\n")
        assertEquals(Calendar.MONDAY, kdeWeek(config, "LC_ALL" to "en_US.UTF-8"))
        config("plasma-localerc", "[Formats]\nLANG=en_US.UTF-8\n")
        assertEquals(Calendar.SUNDAY, kdeWeek(config, "LC_ALL" to "fr_FR.UTF-8"))
    }

    @Test
    fun otherDesktopsStartTheWeekAsTheLocaleOfTheTimes() {
        val env = mapOf("XDG_CURRENT_DESKTOP" to "GNOME", "LANG" to "en_US.UTF-8")
        assertEquals(Calendar.SUNDAY, SystemFormats.read(env) { null }.firstDayOfWeek)
        assertEquals(
            Calendar.MONDAY,
            SystemFormats.read(env + ("LC_TIME" to "fr_FR.UTF-8")) { null }.firstDayOfWeek,
        )
        assertNull(SystemFormats.read(mapOf("LANG" to "C.UTF-8"), noGnome).firstDayOfWeek)
    }

    @Test
    fun kdeRegionGivesTheLocalesOfTheDatesAndOfTheNumbers() {
        val config =
            config(
                "plasma-localerc",
                "[Formats]\nLANG=en_US.UTF-8\nLC_TIME=fr_FR.UTF-8\nLC_NUMERIC=de_DE.UTF-8\n",
            )
        val formats = kde(config, "LC_ALL" to "en_US.UTF-8")
        assertEquals(Locale.FRANCE, formats.dateLocale)
        assertEquals(Locale.GERMANY, formats.numberLocale)
        // A region without LC_NUMERIC: its LANG
        config("plasma-localerc", "[Formats]\nLANG=en_GB.UTF-8\n")
        assertEquals(Locale.UK, kde(config, "LC_ALL" to "fr_FR.UTF-8").numberLocale)
    }

    @Test
    fun otherDesktopsTakeTheLocalesOfTheEnvironment() {
        val env =
            mapOf("LANG" to "en_US.UTF-8", "LC_TIME" to "fr_FR.UTF-8", "LC_NUMERIC" to "de_DE")
        val formats = SystemFormats.read(env, noGnome)
        assertEquals(Locale.FRANCE, formats.dateLocale)
        assertEquals(Locale.GERMANY, formats.numberLocale)
        // LC_ALL wins over the categories; C has no formats of its own
        assertEquals(Locale.US, SystemFormats.read(env + ("LC_ALL" to "en_US"), noGnome).dateLocale)
        assertNull(SystemFormats.read(mapOf("LANG" to "C.UTF-8"), noGnome).dateLocale)
    }

    @Test
    fun theDatesHaveTheOrderOfTheSessionAndTheWordsOfTheApp() {
        Locale.setDefault(Locale.US)
        SystemFormats.dateLocale = Locale.FRANCE
        assertEquals("03/05/2030", SystemFormats.dateFormat(DateFormat.SHORT).format(Date(at1605)))
        assertEquals("3 May 2030", SystemFormats.dateFormat(DateFormat.MEDIUM).format(Date(at1605)))
        assertEquals("3 May 2030 16:05", formatReminderDate(at1605))
        assertEquals("16:05", formatReminderTime(at1605))
        assertTrue(uses24Hours())
        SystemFormats.dateLocale = Locale.GERMANY
        assertEquals("03.05.30", SystemFormats.dateFormat(DateFormat.SHORT).format(Date(at1605)))
        // The clock of the session still wins over the one of the locale of the dates
        SystemFormats.uses24Hours = false
        assertEquals("4:05 PM", formatReminderTime(at1605).replace('\u202F', ' '))
    }

    @Test
    fun theShortDateHasNoYearAndTheOrderOfTheSession() {
        Locale.setDefault(Locale.FRANCE)
        assertEquals("3 mai", SystemFormats.shortDateFormat().format(Date(at1605)))
        Locale.setDefault(Locale.US)
        assertEquals("May 3", SystemFormats.shortDateFormat().format(Date(at1605)))
        // The order of the session, the words of the app
        SystemFormats.dateLocale = Locale.GERMANY
        assertEquals("03.05", SystemFormats.shortDateFormat().format(Date(at1605)))
        SystemFormats.dateLocale = Locale.JAPAN
        assertEquals("05/03", SystemFormats.shortDateFormat().format(Date(at1605)))
        SystemFormats.dateLocale = Locale.FRANCE
        assertEquals("3 May", SystemFormats.shortDateFormat().format(Date(at1605)))
    }

    @Test
    fun theWeeksOfTheCalendarsStartAsTheLocaleOfTheDates() {
        Locale.setDefault(Locale.US)
        SystemFormats.dateLocale = Locale.FRANCE
        assertEquals(
            Calendar.MONDAY,
            Calendar.getInstance(SystemFormats.calendarLocale()).firstDayOfWeek,
        )
        // The first day of the clock wins
        SystemFormats.firstDayOfWeek = Calendar.SATURDAY
        assertEquals(
            Calendar.SATURDAY,
            Calendar.getInstance(SystemFormats.calendarLocale()).firstDayOfWeek,
        )
    }

    @Test
    fun theNumbersFollowTheSession() {
        Locale.setDefault(Locale.US)
        assertEquals("40%", SystemFormats.percent(40))
        SystemFormats.numberLocale = Locale.FRANCE
        assertEquals(
            "40 %",
            SystemFormats.percent(40).replace('\u202F', ' ').replace('\u00A0', ' '),
        )
    }

    private val at1605 =
        Calendar.getInstance().run {
            clear()
            set(2030, Calendar.MAY, 3, 16, 5)
            timeInMillis
        }
    private val at0905 = at1605 - 7 * 3_600_000L

    @Test
    fun englishAppOnA24HoursClock() {
        Locale.setDefault(Locale.US)
        SystemFormats.uses24Hours = true
        assertEquals("16:05", formatReminderTime(at1605))
        assertEquals("09:05", formatReminderTime(at0905))
        assertEquals("May 3, 2030, 16:05", formatReminderDate(at1605))
        assertTrue(uses24Hours())
    }

    @Test
    fun frenchAppOnA12HoursClock() {
        Locale.setDefault(Locale.FRANCE)
        SystemFormats.uses24Hours = false
        assertEquals("4:05 PM", formatReminderTime(at1605).replace(' ', ' '))
        assertEquals("3 mai 2030 4:05 PM", formatReminderDate(at1605).replace(' ', ' '))
        assertFalse(uses24Hours())
    }

    @Test
    fun withoutClockOfTheSessionTheTimesFollowTheLanguage() {
        Locale.setDefault(Locale.US)
        assertEquals("4:05 PM", formatReminderTime(at1605).replace(' ', ' '))
        assertFalse(uses24Hours())
        Locale.setDefault(Locale.FRANCE)
        assertEquals("16:05", formatReminderTime(at1605))
        assertTrue(uses24Hours())
    }
}
