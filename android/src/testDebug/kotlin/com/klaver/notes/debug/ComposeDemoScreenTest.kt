package com.klaver.notes.debug

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.test.FakeAndroidKeyStore
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode

/**
 * Compose on the Ardoise theme of Commons in `:android` (feat/document-scanning, sous-étape 02):
 * the demo screen of the debug builds, light and dark.
 *
 * Same environment as the screenshot tests of the app (media folder, keystore): the application
 * this test starts is the first of the JVM when the tests run in alphabetical order, and what it
 * keeps (the default backups folder of the preferences) is seen by the tests that follow.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ComposeDemoScreenTest {

    private fun capture(name: String) =
        captureRoboImage("$FOLDER/$name.png") { ComposeDemoScreen() }

    @Test fun light() = capture("00_light")

    @Test @Config(qualifiers = "+night") fun dark() = capture("01_dark")

    companion object {
        private const val FOLDER = "ComposeDemoScreenTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }
}
