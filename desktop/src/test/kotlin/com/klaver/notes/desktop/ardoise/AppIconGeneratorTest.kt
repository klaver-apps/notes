package com.klaver.notes.desktop.ardoise

import com.klaver.notes.desktop.ardoise.generator.AppIconGenerator
import com.klaver.notes.desktop.ardoise.generator.GenerationException
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The icon of the app (sous-étape 16), generated from the launcher icon of Notes Android (a copy of
 * its resources is changed, never `android/src/main/res`).
 */
class AppIconGeneratorTest {
    private val notesRes =
        File(File(System.getProperty("user.dir")).parentFile, "android/src/main/res")
    private val temp = Files.createTempDirectory("app-icon-generator").toFile()

    @After fun cleanUp() = temp.deleteRecursively().let {}

    @Test
    fun theLauncherIconOfAndroidInADisc() {
        val svg = AppIconGenerator(notesRes).generate()
        assertTrue(svg, svg.startsWith("<?xml"))
        // The inner 72 dp of the 108 of the adaptive icon, in a disc
        assertTrue(svg, "viewBox=\"18 18 72 72\"" in svg)
        assertTrue(svg, "<circle cx=\"54\" cy=\"54\" r=\"36\"/>" in svg)
        // The colour of the background, the paths of the foreground as Android draws them
        assertTrue(svg, "fill=\"#7184D0\"" in svg)
        assertTrue(svg, "d=\"M32,32L76,32L76,76L32,76L32,32Z\" fill=\"#FFFFFF\"" in svg)
        assertTrue(svg, "<linearGradient id=\"gradient1\" gradientUnits=\"userSpaceOnUse\"" in svg)
        assertTrue(svg, "translate(0.54 0.54)" in svg)
    }

    @Test
    fun aChangeOfTheLauncherIconChangesTheIcon() {
        val copy = File(temp, "res")
        listOf("mipmap-anydpi", "drawable", "values").forEach {
            File(notesRes, it).copyRecursively(File(copy, it))
        }
        val background = File(copy, "values/ic_launcher_background.xml")
        background.writeText(background.readText().replace("#7184D0", "#123456"))
        val svg = AppIconGenerator(copy).generate()
        assertTrue(svg, "fill=\"#123456\"" in svg)
    }

    @Test
    fun whatItCantDrawMakesItFail() {
        val copy = File(temp, "res")
        listOf("mipmap-anydpi", "drawable", "values").forEach {
            File(notesRes, it).copyRecursively(File(copy, it))
        }
        val foreground = File(copy, "drawable/ic_launcher_foreground.xml")
        foreground.writeText(
            foreground.readText().replace("android:type=\"linear\"", "android:type=\"radial\"")
        )
        assertThrows(GenerationException::class.java) { AppIconGenerator(copy).generate() }
    }
}
