package com.klaver.notes.desktop.settings

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The language of the app: one of the translations of Notes, or the one of the session. */
class AppLanguageTest {
    private lateinit var defaultLocale: Locale

    @Before
    fun setLocale() {
        defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
    }

    @After
    fun restoreLocale() {
        AppLanguage.apply("")
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun theLanguagesAreTheTranslationsOfNotes() {
        val tags = AppLanguage.tags
        assertEquals("en", tags.first())
        assertTrue(tags.containsAll(listOf("fr", "de", "pt-BR", "pt-PT", "zh-CN", "zh-TW", "uk")))
        assertEquals(tags.size, tags.toSet().size)
        assertEquals("Français", AppLanguage.displayName("fr"))
        assertEquals("English", AppLanguage.displayName("en"))
        assertTrue(AppLanguage.displayName("pt-BR").startsWith("Português"))
    }

    @Test
    fun aLanguageChosenThenTheOneOfTheSessionAgain() {
        assertEquals(Locale.FRENCH, AppLanguage.apply("fr"))
        assertEquals(Locale.FRENCH, Locale.getDefault())
        assertEquals(Locale.forLanguageTag("pt-BR"), AppLanguage.apply("pt-BR"))
        // Back to the locale of the session, as it was before the first choice
        assertEquals(Locale.GERMANY, AppLanguage.apply(""))
        assertEquals(Locale.GERMANY, Locale.getDefault())
        // Following the session does not touch the locale
        Locale.setDefault(Locale.ITALY)
        assertEquals(Locale.ITALY, AppLanguage.apply(""))
        // A language that Notes doesn't have is the one of the session
        assertEquals(Locale.ITALY, AppLanguage.apply("xx"))
    }
}
