package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.activity.main.MainActivity.Companion.EXTRA_FRAGMENT_TO_OPEN
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/** A3 of 21f: the section "Synchronisation" of the settings comes before "Backups". */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class SettingsSectionsOrderTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    /** Position of [view] in the page: the index of its ancestor that is a child of [page]. */
    private fun indexIn(page: ViewGroup, view: View): Int {
        var child = view
        while (child.parent !== page) child = child.parent as View
        return page.indexOfChild(child)
    }

    @Test
    fun `the synchronisation comes before the backups`() {
        val intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                val backups = activity.findViewById<View>(R.id.SectionBackups)
                val devices = activity.findViewById<View>(R.id.DevicesHolder)
                val page = backups.parent as ViewGroup
                val sync = indexIn(page, devices)
                val backup = indexIn(page, backups)
                assertTrue(
                    "Synchronisation (child $sync) is not before Backups (child $backup)",
                    sync < backup,
                )
            }
        }
    }
}
