package com.klaver.notes.presentation.activity.note

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import com.klaver.notes.R

/**
 * "Scan" in the text action menu of the note body: opens a text scanner app (Lens OCR), whose
 * recognized text replaces the selection, or is inserted at the cursor when nothing is selected.
 *
 * The scanner is an app that handles `ACTION_PROCESS_TEXT`. Android only lists those apps when text
 * is selected, always in the overflow menu: this item is added by Notes instead, in the main bar,
 * with and without a selection (long press in an empty note). Its intent is a `PROCESS_TEXT` one,
 * so the `Editor` of the system launches it and inserts the returned text (`performReceiveContent`)
 * as for its own items. The overflow item added by the system for the same app is hidden.
 *
 * Logs: `adb logcat -s ScanText` (never the text itself).
 */
object ScanTextMenuItem {
    const val TAG = "ScanText"

    /** Apps offered as "Scan", first found first. */
    val SCANNER_PACKAGES = listOf("com.klaver.lensocr.demo")

    /**
     * Rank in the menu, among the items of the system always shown in the bar (`Editor`: cut 4,
     * copy 5, paste 6). With a selection, after "Copy": the bar has room for about four items after
     * the "Translate" of the text classifier, so "Paste" goes to the overflow menu. Without a
     * selection, after "Paste".
     */
    const val ORDER_WITH_SELECTION = 5
    const val ORDER_WITHOUT_SELECTION = 6

    /** Activity of the first installed scanner, visible through the `<queries>` of the manifest. */
    fun findScanner(packageManager: PackageManager): ComponentName? {
        val intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        val all =
            try {
                packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } catch (exception: RuntimeException) {
                Log.w(TAG, "Text processing apps could not be queried", exception)
                return null
            }
        val scanner = SCANNER_PACKAGES.firstNotNullOfOrNull { pkg ->
            all.firstOrNull { it.activityInfo.packageName == pkg && it.activityInfo.exported }
        }
        Log.d(
            TAG,
            "Text processing apps visible: ${all.size} " +
                "(${all.joinToString { it.activityInfo.packageName }}), " +
                "scanner: ${scanner?.activityInfo?.let { "${it.packageName}/${it.name}" } ?: "none"}",
        )
        return scanner?.activityInfo?.let { ComponentName(it.packageName, it.name) }
    }

    /** Adds "Scan" to [menu] if a scanner is installed; returns the item, `null` otherwise. */
    fun addTo(menu: Menu, context: Context, hasSelection: Boolean): MenuItem? {
        val scanner = findScanner(context.packageManager) ?: return null
        val order = if (hasSelection) ORDER_WITH_SELECTION else ORDER_WITHOUT_SELECTION
        val item =
            menu
                .add(Menu.NONE, R.id.scan_text, order, R.string.scan_text)
                .setIntent(
                    Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setComponent(scanner)
                )
                .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_ALWAYS)
        // Only logs: returning false lets the Editor of the system launch the intent.
        item.setOnMenuItemClickListener {
            Log.i(
                TAG,
                "Scan clicked (${mode(hasSelection)}), opening ${scanner.flattenToShortString()}",
            )
            false
        }
        Log.d(TAG, "Scan added (${mode(hasSelection)}, order $order)")
        return item
    }

    /**
     * Hides the overflow items that the system added for the scanner (same app as "Scan"). Called
     * from `onPrepareActionMode`, after the system added them. Returns how many were hidden.
     */
    fun hideDuplicates(menu: Menu): Int {
        var hidden = 0
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i)
            val pkg = item.intent?.component?.packageName ?: continue
            if (item.itemId != R.id.scan_text && pkg in SCANNER_PACKAGES && item.isVisible) {
                item.isVisible = false
                hidden++
            }
        }
        return hidden
    }

    /**
     * Visible items of [menu] with their order, for the logs. The bar shows the "Translate" of the
     * text classifier (`textAssist`) first, then the items always shown, in this order, while they
     * fit; the rest goes to the overflow menu.
     */
    fun describe(menu: Menu): String =
        (0 until menu.size())
            .map { menu.getItem(it) }
            .filter { it.isVisible }
            .joinToString { item ->
                val assist = if (item.itemId == android.R.id.textAssist) ", assist" else ""
                "${item.title} [${item.order}$assist]"
            }

    private fun mode(hasSelection: Boolean) = if (hasSelection) "selection" else "cursor"
}
