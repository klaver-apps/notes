package com.klaver.notes.data.document.ocr

import java.util.Locale
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

/**
 * The table of the languages offered for download (sous-étape 16): those of FairScan but the
 * embedded ones, each with its size and SHA-256 at the pinned commit, and a name.
 */
class OcrLanguageCatalogTest {

    private val languages = OcrLanguageCatalog.DOWNLOADABLE

    @Test
    fun eachLanguageHasItsSizeAndFingerprint() {
        assertThat(languages).hasSize(118)
        assertThat(languages.map { it.code }).doesNotHaveDuplicates()
        assertThat(languages.map { it.code }).doesNotContainAnyElementsOf(OcrLanguages.EMBEDDED)
        assertThat(languages).allSatisfy {
            assertThat(it.sha256).matches("[0-9a-f]{64}")
            assertThat(it.bytes).isBetween(300_000L, 20_000_000L)
            assertThat(it.code).matches("[a-z]+(_[a-z]+)*")
        }
        assertThat(languages.map { it.sha256 }).doesNotHaveDuplicates()
        // The one of the trials on the phone, as `scripts/ocr-languages-table.sh` measured it
        assertThat(OcrLanguageCatalog.of("deu"))
            .isEqualTo(
                OcrLanguage(
                    "deu",
                    1_525_436,
                    "19d219bbb6672c869d20a9636c6816a81eb9a71796cb93ebe0cb1530e2cdb22d",
                )
            )
        assertThat(OcrLanguageCatalog.of("fra")).isNull()
    }

    @Test
    fun specificDisplayNames() {
        assertThat(OcrLanguage.displayName("eng", Locale.ENGLISH)).isEqualTo("English")
        // "anglais" on the phone (ICU), "Anglais" on the JVM
        assertThat(OcrLanguage.displayName("eng", Locale.FRENCH)).isEqualToIgnoringCase("anglais")
        assertThat(OcrLanguage.displayName("fra", Locale.ENGLISH)).isEqualTo("French")
        assertThat(OcrLanguage.displayName("deu", Locale.FRENCH)).isEqualToIgnoringCase("allemand")
        assertThat(OcrLanguage.displayName("aze_cyrl", Locale.ENGLISH))
            .isEqualTo("Azerbaijani (Cyrillic)")
    }

    @Test
    fun eachLanguageHasANameOfItsOwn() {
        val names = languages.map { it.displayName(Locale.ENGLISH) }
        assertThat(languages.filter { it.displayName(Locale.ENGLISH) == it.code }).isEmpty()
        assertThat(names).doesNotHaveDuplicates()
    }
}
