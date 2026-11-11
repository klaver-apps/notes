package com.klaver.notes.presentation.activity.note

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.view.MenuItem
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.fakes.RoboMenu

/**
 * "Scan" of the text action menu: added in the bar when the scanner app is installed, at its rank
 * with and without a selection, and the overflow item of the system for the same app hidden.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36])
class ScanTextMenuItemTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val scanner =
        ComponentName("com.klaver.lensocr.demo", "com.klaver.lensocr.demo.ProcessTextActivity")
    private val translator =
        ComponentName("com.example.translator", "com.example.translator.Translate")

    private fun install(component: ComponentName) {
        val pm = shadowOf(context.packageManager)
        pm.addActivityIfNotPresent(component).exported = true
        pm.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_PROCESS_TEXT).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataType("text/plain")
            },
        )
    }

    /** Item added by the system for a text processing app, in the overflow menu. */
    private fun RoboMenu.addSystemItem(component: ComponentName, order: Int): MenuItem =
        add(0, 0, order, component.packageName)
            .setIntent(
                Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setComponent(component)
            )

    @Test
    fun noScannerInstalled_nothingAdded() {
        install(translator)
        val menu = RoboMenu(context)

        assertNull(ScanTextMenuItem.addTo(menu, context, hasSelection = true))
        assertEquals(0, menu.size())
    }

    @Test
    fun scannerInstalled_addedInTheBarWithItsIntent() {
        install(translator)
        install(scanner)
        val menu = RoboMenu(context)

        val item = ScanTextMenuItem.addTo(menu, context, hasSelection = true)

        assertNotNull(item)
        assertEquals(R.id.scan_text, item!!.itemId)
        assertEquals(context.getString(R.string.scan_text), item.title.toString())
        assertEquals(ScanTextMenuItem.ORDER_WITH_SELECTION, item.order)
        assertEquals(Intent.ACTION_PROCESS_TEXT, item.intent!!.action)
        assertEquals(scanner, item.intent!!.component)
    }

    @Test
    fun withoutSelection_afterPaste() {
        install(scanner)
        val menu = RoboMenu(context)

        val item = ScanTextMenuItem.addTo(menu, context, hasSelection = false)

        assertEquals(ScanTextMenuItem.ORDER_WITHOUT_SELECTION, item!!.order)
    }

    @Test
    fun overflowItemOfTheScanner_hidden_othersKept() {
        install(scanner)
        install(translator)
        val menu = RoboMenu(context)
        val scan = ScanTextMenuItem.addTo(menu, context, hasSelection = true)!!
        val systemScanner = menu.addSystemItem(scanner, 100)
        val systemTranslator = menu.addSystemItem(translator, 101)

        assertEquals(1, ScanTextMenuItem.hideDuplicates(menu))

        assertTrue(scan.isVisible)
        assertFalse(systemScanner.isVisible)
        assertTrue(systemTranslator.isVisible)
        // Called again on each invalidation of the menu: nothing more to hide.
        assertEquals(0, ScanTextMenuItem.hideDuplicates(menu))
    }
}
