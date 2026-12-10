package com.klaver.notes.presentation.activity.note

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.widget.TextView
import androidx.core.view.children
import androidx.fragment.app.DialogFragment
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.notes.R
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.sync.NotesBeingEdited
import com.klaver.notes.presentation.view.note.action.ActionBottomSheet
import com.klaver.notes.presentation.view.note.action.AddBottomSheet
import com.klaver.notes.presentation.view.note.action.AddNoteBottomSheet
import com.klaver.notes.presentation.view.note.action.AddPagesBottomSheet
import com.klaver.notes.presentation.view.note.action.ExportBottomSheet
import com.klaver.notes.presentation.view.note.action.MoreListBottomSheet
import com.klaver.notes.presentation.view.note.action.MoreNoteBottomSheet
import com.klaver.notes.presentation.viewmodel.preference.EditAction
import com.klaver.notes.presentation.viewmodel.preference.EditListAction
import com.klaver.notes.test.FakeAndroidKeyStore
import com.klaver.notes.test.context
import com.klaver.notes.test.database
import com.klaver.notes.test.itemsAdapter
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * The sheets of the editors ("More options", "Add", "Export", "Add pages") opened while the system
 * recreates the editor: after a change of configuration (rotation, theme, size of the window) they
 * stay open and act on the new editor; after the death of the app they are closed. The Fragment of
 * a sheet is recreated without arguments: a sheet that needed them made the editor crash (crash of
 * the Pixel 9a, "could not find Fragment constructor" of MoreListBottomSheet).
 */
@RunWith(AndroidJUnit4::class)
@Config(
    manifest = Config.NONE,
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class EditorSheetsRecreatedTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    @Before
    fun setUp() {
        NotesBeingEdited.clear()
    }

    @After
    fun tearDown() {
        NotesBeingEdited.clear()
        runBlocking(Dispatchers.IO) { database.clearAllTables() }
    }

    private fun idle() {
        repeat(6) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(30)
        }
    }

    private fun insert(type: Type): Long =
        runBlocking(Dispatchers.IO) {
            database
                .getBaseNoteDao()
                .insert(
                    createBaseNote(
                        type = type,
                        title = "Weekend",
                        body = if (type == Type.NOTE) "Water the plants" else "",
                        items =
                            if (type == Type.LIST)
                                listOf(
                                    ListItem("Market", false, false, 0, mutableListOf()),
                                    ListItem("Bakery", false, false, 1, mutableListOf()),
                                )
                            else listOf(),
                    )
                )
        }

    private fun <T : EditActivity> open(activity: Class<T>, id: Long?): ActivityController<T> {
        val intent = Intent(context, activity)
        if (id != null) intent.putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        return Robolectric.buildActivity(activity, intent).setup().also { idle() }
    }

    /** Opens "More options" with the button of the top bar, as the person does. */
    private fun EditActivity.openMoreOptions() {
        val more = getString(R.string.tap_for_more_options)
        val menu = binding.Toolbar.menu
        val item = (0 until menu.size()).map { menu.getItem(it) }.single { it.title == more }
        menu.performIdentifierAction(item.itemId, 0)
        idle()
    }

    /** Opens "Add" with the first button of the bottom bar, as the person does. */
    private fun EditActivity.openAdd() {
        binding.BottomAppBarLeft.getChildAt(0).performClick()
        idle()
    }

    private fun EditActivity.sheet(tag: String): ActionBottomSheet? =
        supportFragmentManager.findFragmentByTag(tag) as ActionBottomSheet?

    /** The row of [sheet] whose text starts with [label]. */
    private fun row(sheet: ActionBottomSheet, label: String): TextView =
        sheet.layout.children.filterIsInstance<TextView>().first {
            it.text.toString().startsWith(label)
        }

    /** [tag] is open, shown, with its rows, in the editor [controller] holds now. */
    private fun assertShown(controller: ActivityController<out EditActivity>, tag: String) {
        val sheet = controller.get().sheet(tag)
        assertNotNull("$tag is open after the recreation", sheet)
        assertTrue("$tag is shown", (sheet as DialogFragment).dialog?.isShowing == true)
        assertTrue("$tag has its rows", sheet.layout.childCount > 1)
    }

    @Test
    fun `More options of a list stays open after a rotation, and acts on the new editor`() {
        val controller = open(EditListActivity::class.java, insert(Type.LIST))
        controller.get().openMoreOptions()
        assertNotNull(controller.get().sheet(MoreListBottomSheet.TAG))

        controller.recreate()
        idle()

        assertShown(controller, MoreListBottomSheet.TAG)
        val activity = controller.get()
        val items = { activity.binding.MainListView.itemsAdapter.items }
        assertTrue(items().any { !it.checked })
        row(activity.sheet(MoreListBottomSheet.TAG)!!, getString(EditListAction.CHECK_ALL))
            .performClick()
        idle()
        assertTrue("Check all checked the items of the new editor", items().none { !it.checked })
        assertNull(activity.sheet(MoreListBottomSheet.TAG))
    }

    @Test
    fun `Add of a list stays open after a rotation`() {
        val controller = open(EditListActivity::class.java, insert(Type.LIST))
        controller.get().openAdd()
        assertNotNull(controller.get().sheet(AddBottomSheet.TAG))

        controller.recreate()
        idle()

        assertShown(controller, AddBottomSheet.TAG)
    }

    @Test
    fun `More options and Add of a note stay open after a rotation`() {
        val controller = open(EditNoteActivity::class.java, insert(Type.NOTE))
        controller.get().openMoreOptions()
        controller.recreate()
        idle()
        assertShown(controller, MoreNoteBottomSheet.TAG)
        controller.get().sheet(MoreNoteBottomSheet.TAG)!!.dismiss()
        idle()

        controller.get().openAdd()
        assertNotNull(controller.get().sheet(AddNoteBottomSheet.TAG))
        controller.recreate()
        idle()
        assertShown(controller, AddNoteBottomSheet.TAG)
    }

    @Test
    fun `Export stays open after a rotation`() {
        val controller = open(EditNoteActivity::class.java, insert(Type.NOTE))
        val activity = controller.get()
        activity.openMoreOptions()
        row(activity.sheet(MoreNoteBottomSheet.TAG)!!, getString(EditAction.EXPORT)).performClick()
        idle()
        assertNotNull(activity.sheet(ExportBottomSheet.TAG))

        controller.recreate()
        idle()

        assertShown(controller, ExportBottomSheet.TAG)
    }

    @Test
    fun `Add pages of a document stays open after a rotation`() {
        val controller = open(EditDocumentActivity::class.java, null)
        controller.get().openAddBottomSheet()
        idle()
        assertNotNull(controller.get().sheet(AddPagesBottomSheet.TAG))

        controller.recreate()
        idle()

        assertShown(controller, AddPagesBottomSheet.TAG)
    }

    @Test
    fun `the sheets of the editor are closed after the death of the app`() {
        val id = insert(Type.LIST)
        val intent =
            Intent(context, EditListActivity::class.java)
                .putExtra(EditActivity.EXTRA_SELECTED_BASE_NOTE, id)
        val controller = Robolectric.buildActivity(EditListActivity::class.java, intent).setup()
        idle()
        controller.get().openMoreOptions()
        val state = Bundle()
        controller.saveInstanceState(state).pause().stop().destroy()
        idle()

        // A new editor, without the ViewModel of the one before: the process was killed
        val restored = Robolectric.buildActivity(EditListActivity::class.java, intent).setup(state)
        idle()

        assertNull(restored.get().sheet(MoreListBottomSheet.TAG))
        assertEquals("Weekend", restored.get().noteModel.title)
    }

    private fun getString(resId: Int) = context.getString(resId)

    private fun getString(action: EditListAction) = getString(action.textResId)

    private fun getString(action: EditAction) = getString(action.textResId)
}
