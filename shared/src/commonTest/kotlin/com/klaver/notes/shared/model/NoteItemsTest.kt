package com.klaver.notes.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NoteItemsTest {

    private val items =
        listOf(
            NoteItem("Kitchen"),
            NoteItem("Sink", isChild = true, checked = true, checkedTimestamp = 50),
            NoteItem("Oven", isChild = true),
            NoteItem("Garden", checked = true, checkedTimestamp = 10),
            NoteItem("Lawn", isChild = true, checked = true, checkedTimestamp = 10),
            NoteItem("Garage"),
            NoteItem("Attic", checked = true, checkedTimestamp = 30),
        )

    @Test
    fun groupsAreTheTasksWithTheirSubtasks() {
        assertEquals(
            listOf(
                "Kitchen" to listOf("Sink", "Oven"),
                "Garden" to listOf("Lawn"),
                "Garage" to emptyList(),
                "Attic" to emptyList(),
            ),
            items.groups().map { group -> group.parent.body to group.children.map { it.body } },
        )
        assertEquals(emptyList(), emptyList<NoteItem>().groups())
    }

    @Test
    fun inProgressIsStartedAndNotChecked() {
        assertEquals(false, NoteItem("Milk").inProgress)
        assertEquals(true, NoteItem("Milk", startedTimestamp = 5).inProgress)
        assertEquals(true, NoteItem("Milk", startedTimestamp = 0).inProgress)
        assertEquals(
            false,
            NoteItem("Milk", checked = true, checkedTimestamp = 9, startedTimestamp = 5).inProgress,
        )
    }

    @Test
    fun inProgressItemsAreStoredAsTheOthers() {
        val started = items.map { if (it.body == "Garage") it.copy(startedTimestamp = 5) else it }
        assertEquals(
            items.storedLayout(checkedLast = true, byCheckedTime = true).map { it.item.body },
            started.storedLayout(checkedLast = true, byCheckedTime = true).map { it.item.body },
        )
    }

    @Test
    fun taskShownInProgressWhileOneOfItsSubtasksIs() {
        val list =
            listOf(
                NoteItem("Kitchen"),
                NoteItem("Sink", isChild = true, startedTimestamp = 50),
                NoteItem("Oven", isChild = true, startedTimestamp = 30),
                NoteItem("Floor", isChild = true, checked = true, startedTimestamp = 10),
                NoteItem("Garden", startedTimestamp = 0),
                NoteItem("Lawn", isChild = true, startedTimestamp = 70),
                NoteItem("Garage", checked = true),
                NoteItem("Car", isChild = true, startedTimestamp = 0),
                NoteItem("Attic"),
                NoteItem("Box", isChild = true),
            )
        assertEquals(
            listOf(30L, 50L, 30L, null, 70L, 70L, null, 0L, null, null),
            list.shownInProgressSince(),
        )
        assertEquals(0L, shownInProgressSince(false, 0, emptyList()))
        assertEquals(null, shownInProgressSince(false, null, emptyList()))
        assertEquals(null, shownInProgressSince(true, 5, listOf(3)))
    }

    @Test
    fun subtaskWithoutTaskBecomesATask() {
        val orphan = listOf(NoteItem("Sink", isChild = true), NoteItem("Oven", isChild = true))
        assertEquals(
            listOf(NoteItem("Sink"), NoteItem("Oven", isChild = true)),
            orphan.normalized(),
        )
        assertEquals(1, orphan.groups().size)
    }

    @Test
    fun storedInTheOrderOfTheList() {
        val stored = items.storedLayout(checkedLast = false)
        assertEquals(items, stored.map { it.item })
        assertEquals((0..6).toList(), stored.map { it.order })
    }

    @Test
    fun storedWithTheCheckedTasksAtTheBottom() {
        val stored = items.storedLayout(checkedLast = true)
        // A checked subtask stays in its task; each item keeps its place in the list as its order
        assertEquals(
            listOf("Kitchen", "Sink", "Oven", "Garage", "Garden", "Lawn", "Attic"),
            stored.map { it.item.body },
        )
        assertEquals(listOf(0, 1, 2, 5, 3, 4, 6), stored.map { it.order })

        val byTime = items.storedLayout(checkedLast = true, byCheckedTime = true)
        assertEquals(
            listOf("Kitchen", "Sink", "Oven", "Garage", "Attic", "Garden", "Lawn"),
            byTime.map { it.item.body },
        )
        assertEquals(listOf(0, 1, 2, 5, 6, 3, 4), byTime.map { it.order })
    }

    @Test
    fun labelsRenamedInANote() {
        val note = Note(labels = listOf("Work", "Home", "Trips"))
        assertEquals(note, note.withLabelsRenamed(emptyMap()))
        assertEquals(note, note.withLabelsRenamed(mapOf("Other" to "Else")))
        assertEquals(
            listOf("Job", "Trips"),
            note.withLabelsRenamed(mapOf("Work" to "Job", "Home" to null)).labels,
        )
        // Renamed to a label the note has already: once
        assertEquals(
            listOf("Home", "Trips"),
            note.withLabelsRenamed(mapOf("Work" to "Home")).labels,
        )
    }

    @Test
    fun predefinedColours() {
        assertEquals(NoteColor.CORAL, NoteColor.of("#faafa9"))
        assertEquals(NoteColor.DEFAULT, NoteColor.of(Note.COLOR_DEFAULT))
        assertNull(NoteColor.of("#123456"))
        assertEquals(12, NoteColor.entries.size)
    }
}
