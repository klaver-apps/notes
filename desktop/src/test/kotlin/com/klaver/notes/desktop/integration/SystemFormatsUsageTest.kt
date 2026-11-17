package com.klaver.notes.desktop.integration

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The dates, times and numbers shown by the app follow the preferences of the session: they are
 * formatted by [SystemFormats] only, never by the formats of the language of the app alone
 * (`DateFormat.getDateInstance()`, `DateTimeFormatter.ofLocalizedDate()`,
 * `NumberFormat.getPercentInstance()`…). A fixed format (`SimpleDateFormat("yyyy-MM-dd")` of a file
 * name, of the log) is not shown as a date of the session and stays allowed.
 */
class SystemFormatsUsageTest {
    @Test
    fun onlySystemFormatsFormatsDatesTimesAndNumbers() {
        val sources = File("src/main/kotlin")
        val offenders =
            sources
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" && it.name != "SystemFormats.kt" }
                .flatMap { file ->
                    file.readLines().mapIndexedNotNull { index, line ->
                        if (FORBIDDEN.containsMatchIn(line)) {
                            "${file.relativeTo(sources)}:${index + 1}: ${line.trim()}"
                        } else null
                    }
                }
                .toList()
        assertEquals(
            "Use SystemFormats (integration/SystemFormats.kt) to format what is shown",
            emptyList<String>(),
            offenders,
        )
    }

    private companion object {
        val FORBIDDEN =
            Regex(
                """DateFormat\.get\w*Instance|DateTimeFormatter\.ofLocalized|""" +
                    """NumberFormat\.get\w*Instance"""
            )
    }
}
