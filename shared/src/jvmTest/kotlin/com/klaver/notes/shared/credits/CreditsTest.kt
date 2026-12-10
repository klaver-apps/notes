package com.klaver.notes.shared.credits

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The credits ([Credits]) are the one source of the screens "Credits and licenses" of both apps and
 * of the section "Components" of `CONTRIBUTORS.md`: that section is what [markdown] makes of them
 * (rewritten with `NOTES_RECORD_FIXTURES=1`), and every text they name is in `shared/credits/`.
 */
class CreditsTest {

    private val root: File =
        generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .first { File(it, "CONTRIBUTORS.md").isFile && File(it, "shared").isDirectory }

    private val texts = File(root, "shared/credits")

    @Test
    fun theSourceCodeHasAPublicAddressThatContributorsAndTheReadmeCanName() {
        assertEquals("https://github.com/klaver-apps/notes", Credits.SOURCE_URL)
        assertTrue(Credits.SOURCE_URL.startsWith("https://"))
    }

    @Test
    fun contributorsListsTheComponentsOfTheCredits() {
        val file = File(root, "CONTRIBUTORS.md")
        val content = file.readText()
        val start = content.indexOf(START)
        val end = content.indexOf(END)
        if (start < 0 || end < start) fail("CONTRIBUTORS.md has no block $START … $END")
        val expected = START + "\n" + markdown() + END
        val actual = content.substring(start, end + END.length)
        if (System.getenv("NOTES_RECORD_FIXTURES") == "1" && actual != expected) {
            file.writeText(content.replace(actual, expected))
            return
        }
        assertEquals(
            expected,
            actual,
            "CONTRIBUTORS.md does not say what Credits says: run the test with " +
                "NOTES_RECORD_FIXTURES=1 to write it again",
        )
    }

    @Test
    fun eachComponentHasAnIdentityOfItsOwnAndALicense() {
        val ids = Credits.components.map { it.id }
        assertEquals(ids.distinct(), ids)
        Credits.components.forEach { component ->
            assertTrue(component.licenses.isNotEmpty(), "${component.id} has no license")
            assertTrue(component.apps.isNotEmpty(), "${component.id} is in no app")
            assertTrue(component.url.startsWith("http"), "${component.id}: ${component.url}")
            assertTrue(Regex("[a-z0-9-]+").matches(component.id), component.id)
        }
    }

    @Test
    fun everyTextNamedIsThereAndEveryTextThereIsNamed() {
        // The text of the GPL v3 is LICENSE.md, copied by the builds of both apps
        assertTrue(File(root, "LICENSE.md").readText().contains("Version 3, 29 June 2007"))
        val licenses =
            CreditLicense.entries.filter { it.hasText && it != CreditLicense.GPL_3_0 }.map { it.id }
        assertEquals(
            licenses.sorted(),
            File(texts, "licenses").list()!!.map { it.removeSuffix(".txt") }.sorted(),
        )
        val notices = Credits.components.filter { it.hasNotice }.map { it.id }
        assertEquals(
            notices.sorted(),
            File(texts, "notices").list()!!.map { it.removeSuffix(".txt") }.sorted(),
        )
        (licenses.map { "licenses/$it.txt" } + notices.map { "notices/$it.txt" }).forEach {
            assertTrue(File(texts, it).readText().isNotBlank(), "$it is empty")
        }
    }

    @Test
    fun theLicensesOfTheAppsAreUsed() {
        // A license nobody has is a text embedded for nothing
        val used = Credits.components.flatMap { it.licenses }.toSet() + Credits.license
        assertEquals(CreditLicense.entries.toSet(), used)
    }

    @Test
    fun aModuleNotCoveredAndAPrefixLeftAreTold() {
        val modules = listOf("org.jsoup:jsoup", "com.example:new-library")
        assertEquals(
            listOf("com.example:new-library"),
            Credits.uncovered(CreditApp.DESKTOP, modules),
        )
        // jsoup is in the list, PDFBox (of the PC only) is not: its prefix is left
        val unused = Credits.unused(CreditApp.DESKTOP, modules)
        assertTrue("org.apache.pdfbox:" in unused, unused.toString())
        assertTrue("org.jsoup:" !in unused, unused.toString())
        // A component of both apps whose other prefix is in the build is not told (OpenCV)
        assertTrue(
            "org.opencv:" !in Credits.unused(CreditApp.DESKTOP, listOf("org.openpnp:opencv"))
        )
    }

    companion object {
        const val START = "<!-- credits:start -->"
        const val END = "<!-- credits:end -->"

        /** The section "Components" of `CONTRIBUTORS.md`, a table made from [Credits]. */
        fun markdown(): String = buildString {
            appendLine(
                "<!-- Written from shared/src/commonMain/…/credits/Credits.kt by CreditsTest " +
                    "(NOTES_RECORD_FIXTURES=1): change Credits.kt, not this table. -->"
            )
            appendLine()
            appendLine("| Component | Author | License | Apps |")
            appendLine("| --- | --- | --- | --- |")
            Credits.components.forEach { component ->
                val apps =
                    when (component.apps) {
                        CreditApp.entries.toSet() -> "Android, Linux"
                        setOf(CreditApp.ANDROID) -> "Android"
                        else -> "Linux"
                    }
                val licenses = component.licenses.joinToString(", ") { it.title }
                appendLine(
                    "| [${component.name.escaped()}](${component.url}) | " +
                        "${component.author.escaped()} | $licenses | $apps |"
                )
            }
        }

        private fun String.escaped() = replace("|", "\\|").replace("_", "\\_")
    }
}
