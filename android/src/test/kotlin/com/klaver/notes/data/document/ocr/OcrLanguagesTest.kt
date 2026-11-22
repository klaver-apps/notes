package com.klaver.notes.data.document.ocr

import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The languages of the OCR (sous-étape 12, D12): French and English embedded in the APK, copied
 * once out of it (Tesseract reads files), again when the app is updated; the language of the phone
 * read first.
 */
class OcrLanguagesTest {

    @get:Rule val folder = TemporaryFolder()

    private val opened = ArrayList<String>()
    private var version = "1:100"

    private fun languages() =
        OcrLanguages(
            File(folder.root, "ocr"),
            { code ->
                opened += code
                ByteArrayInputStream("model of $code".toByteArray())
            },
            { version },
        )

    @Test
    fun theEmbeddedLanguagesAreCopiedOnceOutOfTheApk() {
        val languages = languages()

        assertThat(runBlocking { languages.installed() }).containsExactlyInAnyOrder("fra", "eng")
        assertThat(File(languages.tessdataDir, "fra.traineddata").readText())
            .isEqualTo("model of fra")
        assertThat(languages.tessdataDir.parentFile).isEqualTo(languages.dataPath)
        assertThat(opened).containsExactlyInAnyOrder("fra", "eng")

        // Next time, and by another start of the app: nothing is copied again
        runBlocking { languages.installed() }
        runBlocking { languages().installed() }
        assertThat(opened).hasSize(2)
        // Nothing left on the way
        assertThat(languages.tessdataDir.list()!!.filter { it.endsWith(".copy") }).isEmpty()
    }

    @Test
    fun theyAreCopiedAgainWhenTheAppIsUpdatedOrAFileIsMissing() {
        val languages = languages()
        runBlocking { languages.installed() }

        version = "2:200"
        runBlocking { languages.installed() }
        assertThat(opened).hasSize(4)

        File(languages.tessdataDir, "eng.traineddata").delete()
        runBlocking { languages.installed() }
        assertThat(opened).hasSize(6)
        assertThat(File(languages.tessdataDir, "eng.traineddata").isFile).isTrue()
    }

    @Test
    fun theLanguageOfThePhoneIsReadFirst() {
        val languages = languages()
        // A language downloaded (16), in the same folder
        runBlocking { languages.installed() }
        File(languages.tessdataDir, "deu.traineddata").writeText("model of deu")

        assertThat(runBlocking { languages.active(Locale.FRANCE) })
            .containsExactly("fra", "deu", "eng")
        assertThat(runBlocking { languages.active(Locale.UK) }).containsExactly("eng", "deu", "fra")
        assertThat(runBlocking { languages.active(Locale.ITALY) })
            .containsExactly("deu", "eng", "fra")
        assertThat(OcrLanguages.tesseractString(listOf("fra", "eng"))).isEqualTo("fra+eng")
    }

    @Test
    fun theEmbeddedLanguagesAreNeverDeleted() {
        val languages = languages()
        runBlocking { languages.installed() }

        assertThat(runBlocking { languages.delete("fra") }).isFalse()
        assertThat(runBlocking { languages.delete("eng") }).isFalse()
        assertThat(runBlocking { languages.installed() }).containsExactlyInAnyOrder("fra", "eng")
        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        // Not copied again: they were never touched
        assertThat(opened).hasSize(2)
    }

    @Test
    fun aLanguageDownloadedIsReadThenDeleted() {
        val languages = languages()
        runBlocking { languages.installed() }
        val checked = File(folder.root, "deu.part").apply { writeText("model of deu") }

        runBlocking { languages.install("deu", checked) }

        assertThat(checked).doesNotExist()
        assertThat(runBlocking { languages.downloaded() }).containsExactly("deu")
        assertThat(runBlocking { languages.active(Locale.FRANCE) })
            .containsExactly("fra", "deu", "eng")

        assertThat(runBlocking { languages.delete("deu") }).isTrue()
        assertThat(runBlocking { languages.downloaded() }).isEmpty()
        assertThat(runBlocking { languages.active(Locale.FRANCE) }).containsExactly("fra", "eng")
        assertThat(runBlocking { languages.delete("deu") }).isFalse()
    }

    @Test
    fun aFileThatIsNoLanguageOfTheAppIsNeverRead() {
        val languages = languages()
        runBlocking { languages.installed() }
        File(languages.tessdataDir, "xyz.traineddata").writeText("not a language of the app")
        File(languages.tessdataDir, "deu.traineddata.part").writeText("half")

        assertThat(runBlocking { languages.active(Locale.FRANCE) }).containsExactly("fra", "eng")
        assertThat(runBlocking { languages.delete("xyz") }).isFalse()
    }
}
