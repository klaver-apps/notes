package com.klaver.notes.desktop.ardoise

import com.klaver.notes.desktop.ardoise.generator.ArdoiseGenerator
import com.klaver.notes.desktop.ardoise.generator.GenerationException
import com.klaver.notes.desktop.ardoise.generator.StringsGenerator
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Le générateur d'Ardoise, sur une copie des vraies ressources de Commons et de Notes (dans un
 * dossier temporaire : `../commons` n'est jamais modifié par les tests).
 */
class ArdoiseGeneratorTest {
    private val root = File(System.getProperty("user.dir")).parentFile
    private val commonsRes = File(root, "../commons/commons/src/main/res").canonicalFile
    private val notesRes = File(root, "android/src/main/res")
    private val temp = Files.createTempDirectory("ardoise-generator").toFile()

    @After fun cleanUp() = temp.deleteRecursively().let {}

    /**
     * Copie les ressources de Commons utiles au générateur (sans les langues : seulement `values`).
     */
    private fun copyCommons(): File {
        val target = File(temp, "commons-res")
        commonsRes.listFiles().orEmpty().forEach { dir ->
            if (dir.name in setOf("values", "values-night", "values-fr", "font", "interpolator")) {
                dir.copyRecursively(File(target, dir.name))
            } else if (dir.name == "drawable") {
                dir.listFiles { file -> file.name.startsWith("ardoise_ic_") }
                    .orEmpty()
                    .forEach { it.copyTo(File(target, "drawable/${it.name}")) }
            }
        }
        return target
    }

    private fun generate(commons: File, out: String): File {
        val output = File(temp, out)
        ArdoiseGenerator(
                ArdoiseGenerator.Options(
                    commonsRes = commons,
                    notesRes = notesRes,
                    scanDirs =
                        listOf(
                            File(root, "android/src/main/java"),
                            notesRes,
                            File(root, "desktop/src/main/kotlin"),
                        ),
                    kotlinOut = File(output, "kotlin"),
                    resourcesOut = File(output, "resources"),
                    packageName = "com.klaver.notes.desktop.ardoise",
                    resPackage = "com.klaver.notes.desktop.resources",
                )
            )
            .run()
        return output
    }

    private fun File.generated(name: String) =
        File(this, "kotlin/com/klaver/notes/desktop/ardoise/$name").readText()

    @Test
    fun aTokenChangedInCommonsChangesTheOutput() {
        val commons = copyCommons()
        val before = generate(commons, "before")
        val colors = File(commons, "values/ardoise_colors.xml")
        colors.writeText(
            colors
                .readText()
                .replace(
                    "<color name=\"ardoise_bg\">#F2F2F5</color>",
                    "<color name=\"ardoise_bg\">#123456</color>",
                )
        )
        val dimens = File(commons, "values/ardoise_dimens.xml")
        dimens.writeText(
            dimens
                .readText()
                .replace(
                    "<dimen name=\"ardoise_space_4\">16dp</dimen>",
                    "<dimen name=\"ardoise_space_4\">18dp</dimen>",
                )
        )
        val after = generate(commons, "after")
        assertTrue(before.generated("ArdoiseColorTokens.kt").contains("bg = Color(0xFFF2F2F5)"))
        assertTrue(after.generated("ArdoiseColorTokens.kt").contains("bg = Color(0xFF123456)"))
        assertTrue(after.generated("ArdoiseDimens.kt").contains("val space4: Dp = 18.dp"))
        assertEquals(before.generated("ArdoiseIcons.kt"), after.generated("ArdoiseIcons.kt"))
    }

    @Test
    fun anUnknownResourceFailsTheGeneration() {
        val commons = copyCommons()
        val dimens = File(commons, "values/ardoise_dimens.xml")
        dimens.writeText(
            dimens
                .readText()
                .replace(
                    "</resources>",
                    "<fraction name=\"ardoise_new\">50%</fraction></resources>",
                )
        )
        val error = assertThrows(GenerationException::class.java) { generate(commons, "out") }
        assertTrue(error.message, error.message!!.contains("ardoise_new"))
    }

    @Test
    fun anUnsupportedUnitFailsTheGeneration() {
        val commons = copyCommons()
        val dimens = File(commons, "values/ardoise_dimens.xml")
        dimens.writeText(
            dimens
                .readText()
                .replace("</resources>", "<dimen name=\"ardoise_hairline\">1px</dimen></resources>")
        )
        assertThrows(GenerationException::class.java) { generate(commons, "out") }
    }

    @Test
    fun anUnknownQualifierFailsTheGeneration() {
        val commons = copyCommons()
        File(commons, "values-sw600dp").mkdirs()
        File(commons, "values/ardoise_dimens.xml")
            .copyTo(File(commons, "values-sw600dp/ardoise_dimens.xml"))
        assertThrows(GenerationException::class.java) { generate(commons, "out") }
    }

    @Test
    fun anIconWithAnUnknownElementFailsTheGeneration() {
        val commons = copyCommons()
        val icon = File(commons, "drawable/ardoise_ic_check.xml")
        icon.writeText(
            icon.readText().replace("<group", "<clip-path android:pathData=\"M0,0\" /><group")
        )
        assertThrows(GenerationException::class.java) { generate(commons, "out") }
    }

    @Test
    fun theGeneratedOutputIsStable() {
        val commons = copyCommons()
        val first = generate(commons, "first")
        val second = generate(commons, "second")
        listOf(
                "ArdoiseColorTokens.kt",
                "ArdoiseDimens.kt",
                "ArdoiseTypeTokens.kt",
                "ArdoiseIcons.kt",
            )
            .forEach { assertEquals(first.generated(it), second.generated(it)) }
        assertNotEquals("", File(first, "resources/values-fr/strings.xml").readText())
    }

    @Test
    fun androidTextFollowsAapt() {
        assertEquals("L'app", StringsGenerator.androidText("L\\'app"))
        assertEquals("a b", StringsGenerator.androidText("a   \n  b"))
        assertEquals("  a  ", StringsGenerator.androidText("\"  a  \""))
        assertEquals("ligne\nsuite", StringsGenerator.androidText("ligne\\nsuite"))
        assertEquals("é", StringsGenerator.androidText("\\u00e9"))
        assertEquals("\"cité\"", StringsGenerator.androidText("\\\"cité\\\""))
        assertEquals("@nom", StringsGenerator.androidText("\\@nom"))
    }

    @Test
    fun unnumberedFormatsAreNumbered() {
        assertEquals("%1\$s (facultatif)", StringsGenerator.numberFormats("%s (facultatif)"))
        assertEquals("%1\$s et %2\$d", StringsGenerator.numberFormats("%s et %d"))
        assertEquals("%1\$s", StringsGenerator.numberFormats("%1\$s"))
        assertEquals("100 %", StringsGenerator.numberFormats("100 %"))
    }

    @Test
    fun encodeEscapesForComposeResources() {
        assertEquals("a &amp; b\\nc", StringsGenerator.encode("a & b\nc"))
        assertThrows(GenerationException::class.java) { StringsGenerator.encode("a\\b") }
    }
}
