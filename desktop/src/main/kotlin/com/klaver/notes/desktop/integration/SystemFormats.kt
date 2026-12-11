package com.klaver.notes.desktop.integration

import com.klaver.notes.desktop.AppLog
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.text.DateFormat
import java.text.DateFormatSymbols
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * The formats of the session: everything the app shows of a date, a time or a number follows the
 * preferences of the user's desktop, whatever the language of the app (which gives only the words:
 * names of months and days, AM/PM). Read once at launch by [detect] (never in the tests, nor for a
 * capture); until then, or where the session says nothing, the language of the app decides.
 *
 * **Every date, time or number shown goes through the functions of this object** ([dateFormat],
 * [timeFormat], [dateTimeFormat], [percent], [calendarLocale], [clockIs24Hours]), never
 * `DateFormat.getDateInstance()` and co. directly: `SystemFormatsUsageTest` checks it.
 */
object SystemFormats {
    /** `true`: 24 hours, `false`: 12 hours, `null`: as the patterns of the dates. */
    @Volatile var uses24Hours: Boolean? = null

    /** The first day of the week (`Calendar.SUNDAY`…), `null`: as the locale of the dates. */
    @Volatile var firstDayOfWeek: Int? = null

    /** The locale of the patterns of the dates (`LC_TIME`), `null`: the language of the app. */
    @Volatile var dateLocale: Locale? = null

    /** The locale of the numbers (`LC_NUMERIC`), `null`: the language of the app. */
    @Volatile var numberLocale: Locale? = null

    /** What the session says, `null` where it says nothing. */
    data class SessionFormats(
        val uses24Hours: Boolean?,
        val firstDayOfWeek: Int?,
        val dateLocale: Locale? = null,
        val numberLocale: Locale? = null,
    )

    /** Reads the formats of the session. */
    fun detect() {
        val formats = runCatching {
            read(System.getenv(), ::gnomeClockFormat)
        }
            .onFailure { AppLog.warning("Formats du système illisibles", it) }
            .getOrNull()
        uses24Hours = formats?.uses24Hours
        firstDayOfWeek = formats?.firstDayOfWeek
        dateLocale = formats?.dateLocale
        numberLocale = formats?.numberLocale
        formats?.let {
            AppLog.info(
                "Formats du système : 24 h ${it.uses24Hours}, premier jour ${it.firstDayOfWeek}, " +
                    "dates ${it.dateLocale?.toLanguageTag()}, nombres ${it.numberLocale?.toLanguageTag()}"
            )
        }
    }

    /** Back to the formats of the language of the app (tests). */
    fun reset() {
        uses24Hours = null
        firstDayOfWeek = null
        dateLocale = null
        numberLocale = null
    }

    /** A date alone (`DateFormat.SHORT`, `MEDIUM`, `LONG`, `FULL`). */
    fun dateFormat(style: Int): DateFormat = localized { DateFormat.getDateInstance(style, it) }

    /**
     * A date without its year ("10 déc.", "Dec 10", "10.12"): the medium date of the session, its
     * year and the separator next to it removed, for a place where the year is not needed.
     */
    fun shortDateFormat(): DateFormat {
        val format = dateFormat(DateFormat.MEDIUM)
        if (format !is SimpleDateFormat) return format
        return (format.clone() as SimpleDateFormat).apply {
            applyPattern(withoutYear(format.toPattern()))
        }
    }

    /** A time alone, on the clock of the session. */
    fun timeFormat(style: Int = DateFormat.SHORT): DateFormat = localized {
        DateFormat.getTimeInstance(style, it)
    }

    /** A date and its time, on the clock of the session. */
    fun dateTimeFormat(dateStyle: Int, timeStyle: Int): DateFormat = localized {
        DateFormat.getDateTimeInstance(dateStyle, timeStyle, it)
    }

    /** "40 %": a percentage as the numbers of the session write it. */
    fun percent(percent: Int): String =
        NumberFormat.getPercentInstance(numberLocale ?: Locale.getDefault())
            .format(percent / PERCENT)

    /**
     * [value] as the numbers of the session write it, with [fractionDigits] digits after the
     * separator at most ("2,4" in French): the size of a file (sous-étape 18 of
     * `archive/document-scanning`).
     */
    fun decimal(value: Double, fractionDigits: Int): String =
        NumberFormat.getNumberInstance(numberLocale ?: Locale.getDefault())
            .apply {
                maximumFractionDigits = fractionDigits
                minimumFractionDigits = 0
            }
            .format(value)

    /** Whether the times are written on 24 hours. */
    fun clockIs24Hours(): Boolean =
        !((timeFormat() as? SimpleDateFormat)?.toPattern()?.hasAmPm() ?: false)

    /**
     * The locale of the calendars (date pickers): the one of the app (its words), its weeks
     * starting on the first day of the session (Unicode extension `fw`).
     */
    fun calendarLocale(): Locale {
        val locale = Locale.getDefault()
        val day =
            firstDayOfWeek
                ?: dateLocale
                    ?.takeIf { it.country.isNotEmpty() }
                    ?.let { Calendar.getInstance(it).firstDayOfWeek }
                ?: return locale
        return Locale.Builder()
            .setLocale(locale)
            .setUnicodeLocaleKeyword("fw", FW_DAYS[day - 1])
            .build()
    }

    /**
     * The format [make] gives for the locale of the dates of the session (its order, separators,
     * numeric or short forms), written with the words of the language of the app, its hours on the
     * clock of the session.
     */
    private fun localized(make: (Locale) -> DateFormat): DateFormat {
        val app = Locale.getDefault()
        val source = dateLocale
        val format =
            if (source == null || source == app) make(app)
            else {
                val pattern = (make(source) as? SimpleDateFormat)?.toPattern()
                if (pattern == null) make(app)
                else SimpleDateFormat(pattern, DateFormatSymbols.getInstance(app))
            }
        return withClock(format, uses24Hours)
    }

    /**
     * The formats of the session. On KDE, the ones of its clock (`use24hFormat`, `firstDayOfWeek`
     * of the digital clock) or else of its region (`plasma-localerc`: `LC_TIME`, `LC_NUMERIC`, as
     * Plasma itself); on GNOME and its kin, its clock (`clock-format`) and the locales of the
     * environment; else the locales of the environment (`LC_ALL`, then `LC_TIME` or `LC_NUMERIC`,
     * then `LANG`).
     */
    internal fun read(env: Map<String, String>, gnomeClock: () -> String?): SessionFormats {
        val desktop = env["XDG_CURRENT_DESKTOP"].orEmpty().uppercase().split(':')
        val config =
            env["XDG_CONFIG_HOME"]?.takeIf { it.isNotEmpty() }?.let { Paths.get(it) }
                ?: env["HOME"]?.let { Paths.get(it, ".config") }
        fun envLocale(category: String) =
            sequenceOf("LC_ALL", category, "LANG")
                .firstNotNullOfOrNull { name -> env[name]?.takeIf { it.isNotEmpty() } }
                ?.let(::posixLocale)
        var time = envLocale("LC_TIME")
        var numbers = envLocale("LC_NUMERIC")
        var clock = SessionFormats(null, null)
        if ("KDE" in desktop && config != null) {
            clock = kdeClock(config)
            val region = kdeRegion(config)
            region.locale("LC_TIME")?.let { time = it }
            region.locale("LC_NUMERIC")?.let { numbers = it }
        } else if (desktop.any { it in GNOME_LIKE }) {
            clock =
                SessionFormats(
                    when (gnomeClock()?.trim()?.trim('\'')) {
                        "24h" -> true
                        "12h" -> false
                        else -> null
                    },
                    null,
                )
        }
        return SessionFormats(
            clock.uses24Hours ?: time?.let(::localeUses24Hours),
            clock.firstDayOfWeek ?: time?.let(::localeFirstDayOfWeek),
            time?.takeIf { it != ROOT },
            numbers?.takeIf { it != ROOT },
        )
    }

    /**
     * The digital clock of Plasma: `use24hFormat` (0 forces 12 hours, 2 forces 24 hours) and
     * `firstDayOfWeek` (0 Sunday, 1 Monday…; -1 follows the region).
     */
    private fun kdeClock(config: Path): SessionFormats {
        val file = config.resolve("plasma-org.kde.plasma.desktop-appletsrc")
        if (!Files.isRegularFile(file)) return SessionFormats(null, null)
        var clock: Boolean? = null
        var firstDay: Int? = null
        Files.readAllLines(file).forEach { raw ->
            val line = raw.trim()
            when {
                clock == null && line == "use24hFormat=0" -> clock = false
                clock == null && line == "use24hFormat=2" -> clock = true
                firstDay == null && line.startsWith("firstDayOfWeek=") ->
                    firstDay =
                        line
                            .substringAfter('=')
                            .trim()
                            .toIntOrNull()
                            ?.takeIf { it in 0..6 }
                            ?.plus(1)
            }
        }
        return SessionFormats(clock, firstDay)
    }

    /** The `[Formats]` of the region of Plasma (`LANG`, `LC_TIME`, `LC_NUMERIC`…). */
    private fun kdeRegion(config: Path): Map<String, String> {
        val file = config.resolve("plasma-localerc")
        if (!Files.isRegularFile(file)) return emptyMap()
        val formats = mutableMapOf<String, String>()
        var inFormats = false
        Files.readAllLines(file).forEach { raw ->
            val line = raw.trim()
            if (line.startsWith("[")) inFormats = line == "[Formats]"
            else if (inFormats && '=' in line) {
                formats[line.substringBefore('=').trim()] = line.substringAfter('=').trim()
            }
        }
        return formats
    }

    /** The locale of the [category] of a region of Plasma, else of its `LANG`. */
    private fun Map<String, String>.locale(category: String): Locale? =
        (this[category]?.takeIf { it.isNotEmpty() } ?: this["LANG"]?.takeIf { it.isNotEmpty() })
            ?.let(::posixLocale)

    /**
     * The POSIX locale [name] (`fr_FR.UTF-8`, `en_US`) as a Java locale; [ROOT] for `C` and `POSIX`
     * (24 hours, no first day of its own); `null` when it is not one.
     */
    private fun posixLocale(name: String): Locale? {
        val base = name.substringBefore('.').substringBefore('@')
        if (base == "C" || base == "POSIX") return ROOT
        val locale = Locale.forLanguageTag(base.replace('_', '-'))
        return locale.takeIf { it.language.isNotEmpty() }
    }

    /** Whether the POSIX locale [name] writes its times on 24 hours. */
    internal fun posixLocaleUses24Hours(name: String): Boolean? =
        posixLocale(name)?.let(::localeUses24Hours)

    private fun localeUses24Hours(locale: Locale): Boolean =
        locale == ROOT ||
            !timePatternOf(DateFormat.getTimeInstance(DateFormat.SHORT, locale)).hasAmPm()

    /**
     * The first day of the week of [locale]; `null` for [ROOT], or a language without a country.
     */
    private fun localeFirstDayOfWeek(locale: Locale): Int? =
        if (locale == ROOT || locale.country.isEmpty()) null
        else Calendar.getInstance(locale).firstDayOfWeek

    /** The locale of `C` and `POSIX`. */
    private val ROOT: Locale = Locale.ROOT

    private fun gnomeClockFormat(): String? {
        val process =
            ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "clock-format")
                .redirectErrorStream(true)
                .start()
        if (!process.waitFor(GSETTINGS_TIMEOUT_S, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return null
        }
        return process.inputStream.bufferedReader().readText().takeIf { process.exitValue() == 0 }
    }

    private val GNOME_LIKE = setOf("GNOME", "UNITY", "CINNAMON", "BUDGIE", "PANTHEON", "MATE")
    private const val GSETTINGS_TIMEOUT_S = 2L
}

/**
 * [format] with its hours on 24 hours ([uses24Hours] true) or 12 hours, the rest of its pattern
 * (order, separators, date) kept; [format] itself when it already writes them so, or when the
 * session did not say ([uses24Hours] null).
 */
internal fun withClock(format: DateFormat, uses24Hours: Boolean?): DateFormat {
    if (uses24Hours == null || format !is SimpleDateFormat) return format
    val pattern = format.toPattern()
    if (pattern.hasAmPm() != uses24Hours) return format
    return (format.clone() as SimpleDateFormat).apply {
        applyPattern(if (uses24Hours) to24Hours(pattern) else to12Hours(pattern))
    }
}

/**
 * [pattern] without its year and the separator next to it: `d MMM y` is `d MMM`, `MMM d, y` is `MMM
 * d`, `y/MM/dd` is `MM/dd`, `y. M. d.` is `M. d.`. A pattern without a year, or with nothing else
 * than the year, is kept.
 */
internal fun withoutYear(pattern: String): String {
    // Fields (runs of one letter) and literals (separators, quoted texts), in order
    val tokens = mutableListOf<Pair<Boolean, String>>()
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        val start = i
        when {
            c == '\'' -> {
                i++
                while (i < pattern.length && pattern[i] != '\'') i++
                i++
                tokens += false to pattern.substring(start, minOf(i, pattern.length))
            }
            c.isLetter() -> {
                while (i < pattern.length && pattern[i] == c) i++
                tokens += true to pattern.substring(start, i)
            }
            else -> {
                while (i < pattern.length && !pattern[i].isLetter() && pattern[i] != '\'') i++
                tokens += false to pattern.substring(start, i)
            }
        }
    }
    val year = tokens.indexOfFirst { (field, text) -> field && text[0] in YEAR_LETTERS }
    if (year < 0 || tokens.count { it.first } < 2) return pattern
    val fieldBefore = tokens.take(year).any { it.first }
    // The separator before the year when a field comes before it, else the one after it
    val separator =
        (if (fieldBefore) year - 1 else year + 1).takeIf { tokens.getOrNull(it)?.first == false }
    return tokens
        .filterIndexed { index, _ -> index != year && index != separator }
        .joinToString("") { it.second }
}

private const val YEAR_LETTERS = "yYu"

private fun timePatternOf(format: DateFormat) = (format as? SimpleDateFormat)?.toPattern().orEmpty()

/** Whether the letters of [this] pattern (out of its quoted texts) have the mark AM/PM. */
private fun String.hasAmPm() = unquotedIndices().any { this[it] == 'a' || this[it] == 'b' }

/** The indices of the characters of a pattern that are letters of the pattern, not quoted text. */
private fun String.unquotedIndices(): List<Int> {
    val indices = mutableListOf<Int>()
    var quoted = false
    forEachIndexed { i, c -> if (c == '\'') quoted = !quoted else if (!quoted) indices += i }
    return indices
}

/** `h:mm a` → `HH:mm`: the mark AM/PM and its spaces removed, the hours on 24 hours. */
private fun to24Hours(pattern: String): String {
    val unquoted = pattern.unquotedIndices().toSet()
    val out = StringBuilder()
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        if (i in unquoted && (c == 'a' || c == 'b' || c == 'B')) {
            // The spaces between the hour and the mark (one of them stays between the parts)
            while (out.isNotEmpty() && out.last().isPatternSpace()) out.setLength(out.length - 1)
            while (i < pattern.length && pattern[i] == c) i++
            if (out.isEmpty()) while (i < pattern.length && pattern[i].isPatternSpace()) i++
            continue
        }
        if (i in unquoted && (c == 'h' || c == 'K')) {
            while (i < pattern.length && pattern[i] == c) i++
            out.append("HH")
            continue
        }
        out.append(c)
        i++
    }
    return out.toString()
}

/** `HH:mm` → `h:mm a`: the hours on 12 hours, the mark AM/PM after the minutes (or seconds). */
private fun to12Hours(pattern: String): String {
    val unquoted = pattern.unquotedIndices().toSet()
    val out = StringBuilder()
    var lastTimeLetter = -1
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        if (i in unquoted && (c == 'H' || c == 'k')) {
            while (i < pattern.length && pattern[i] == c) i++
            out.append('h')
            lastTimeLetter = out.length - 1
            continue
        }
        if (i in unquoted && (c == 'm' || c == 's')) lastTimeLetter = out.length
        out.append(c)
        i++
    }
    if (lastTimeLetter < 0) return out.toString()
    return out.insert(lastTimeLetter + 1, " a").toString()
}

private fun Char.isPatternSpace() = this == ' ' || this == ' ' || this == ' '

/** The days of the extension `fw`, Sunday first as `Calendar`. */
private val FW_DAYS = listOf("sun", "mon", "tue", "wed", "thu", "fri", "sat")

private const val PERCENT = 100.0
