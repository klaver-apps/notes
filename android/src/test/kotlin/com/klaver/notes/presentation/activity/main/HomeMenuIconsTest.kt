package com.klaver.notes.presentation.activity.main

import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.widget.Toolbar
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.database
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * G1 of 21g (the user: "accueil téléphone, dans le menu ⋮ mettre également des icônes à côté des
 * boutons pour rendre plus intuitif"): every entry of the ⋮ menu of the home screen shows its
 * Ardoise icon left of its words, as the PC's menu on the left.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class HomeMenuIconsTest {

    companion object {
        private const val FOLDER = "HomeMenuIconsTest"

        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun MainActivity.toolbarMenu() = findViewById<Toolbar>(R.id.Toolbar).menu as MenuBuilder

    /** MenuBuilder keeps it for its overflow popup, without a public getter. */
    private fun MenuBuilder.iconsVisible(): Boolean =
        MenuBuilder::class.java.getDeclaredField("mOptionalIconsVisible").let {
            it.isAccessible = true
            it.getBoolean(this)
        }

    @Test
    fun `every entry of the menu shows its icon`() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                val menu = activity.toolbarMenu()
                val overflow = menu.nonActionItems
                assertEquals(
                    listOf("Edit labels", "Archived", "Bin", "Hidden notes", "Settings"),
                    overflow.map { it.title.toString() },
                )
                overflow.forEach { item ->
                    assertTrue("no icon for \"${item.title}\"", item.icon != null)
                }
                assertTrue("the ⋮ menu hides the icons", menu.iconsVisible())
            }
        }
    }

    @Test fun menuLight() = menu("light")

    @Test @Config(qualifiers = "+night") fun menuDark() = menu("dark")

    private fun menu(variant: String) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            ShadowLooper.idleMainLooper()
            scenario.onActivity { activity ->
                activity.findViewById<Toolbar>(R.id.Toolbar).showOverflowMenu()
            }
            ShadowLooper.idleMainLooper()
            captureScreenRoboImage("$FOLDER/home_menu_$variant.png")
        }
    }
}
