package com.klaver.notes.desktop.settings

import com.klaver.notes.desktop.ardoise.NotesLanguages
import java.util.Locale

/**
 * The language of the app (setting [AppSettings.Language]): the one of the session, or one of the
 * translations of Notes. The texts (Compose resources) and the dates follow the default locale of
 * the JVM: choosing a language changes it, choosing the one of the session again puts back the
 * locale the app had before (the one of the session).
 */
object AppLanguage {
    /** The locale before the app chose one, `null` while it follows the session. */
    private var sessionLocale: Locale? = null

    /** The languages offered, as BCP 47 tags (`fr`, `pt-BR`), English (the default texts) first. */
    val tags: List<String>
        get() = NotesLanguages.tags

    /**
     * Applies the language [tag] (empty: the one of the session) and returns the locale now in use.
     * A tag that is not one of [tags] is the one of the session.
     */
    @Synchronized
    fun apply(tag: String): Locale {
        if (tag.isEmpty() || tag !in tags) {
            sessionLocale?.let {
                Locale.setDefault(it)
                sessionLocale = null
            }
        } else {
            if (sessionLocale == null) sessionLocale = Locale.getDefault()
            val locale = Locale.forLanguageTag(tag)
            if (Locale.getDefault() != locale) Locale.setDefault(locale)
        }
        return Locale.getDefault()
    }

    /**
     * The name of the language [tag] in that language, as a language list shows it ("Français").
     */
    fun displayName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }
}
