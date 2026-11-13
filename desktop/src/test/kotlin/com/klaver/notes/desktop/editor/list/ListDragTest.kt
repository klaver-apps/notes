package com.klaver.notes.desktop.editor.list

import androidx.compose.ui.geometry.Offset
import com.klaver.notes.shared.model.NoteItem
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ListDrag] without the screen: the pointer events as the screen gives them, the heights of the
 * items as it lays them out. The screen calls [ListDrag.update] again when the items slid aside
 * change its layout under the pointer; here, the drop follows the move at once.
 */
class ListDragTest {
    private var time = 100L

    private fun state(items: List<String>) =
        ListEditorState(items.map { NoteItem(it) }, clock = { ++time }, onStep = {})

    private fun ListEditorState.shown() = rows.map { (if (it.isChild) ">" else "") + it.body }

    @Test
    fun aTallTaskDroppedAsSoonAsItPassedAShorterOneDriftingRightLandsAsATask() {
        val items = listOf("Marché", "Banque", "Assurance (sur quatre lignes)", "Poste")
        val state = state(items)
        val drag = ListDrag()
        drag.indentPx = 32f
        // The long task over four lines, the others on one
        listOf(40, 40, 160, 40).forEachIndexed { index, height ->
            drag.heights[state.rows[index].id] = height
        }
        val tall = state.rows[2]
        drag.start(state, tall, Offset(5f, 100f))

        // Down past "Poste" (more than half its height, less than half its own), drifting right
        // by an indent, in a single move of the pointer, then let go
        drag.pointerX = 5f + 32f
        drag.pointerY = 100f + 30f
        drag.update(state)
        drag.drop(state)

        assertEquals(listOf("Marché", "Banque", "Poste", items[2]), state.shown())
    }
}
