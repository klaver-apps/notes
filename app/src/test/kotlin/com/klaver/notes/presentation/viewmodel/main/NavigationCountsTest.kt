package com.klaver.notes.presentation.viewmodel.main

import com.klaver.notes.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.klaver.notes.data.model.Type
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class NavigationCountsTest {

    @Test
    fun `labels are grouped by the type of their notes`() {
        val notes =
            listOf(
                createBaseNote(type = Type.NOTE, labels = listOf("Work", "Home")),
                createBaseNote(type = Type.NOTE, labels = listOf("Work")),
                createBaseNote(type = Type.LIST, labels = listOf("Groceries", "Home")),
                createBaseNote(type = Type.LIST),
            )

        val counts = notes.toNavigationCounts(notesWithReminders = emptyList())

        assertThat(counts.labelsByType[Type.NOTE]).containsExactlyInAnyOrder("Work", "Home")
        assertThat(counts.labelsByType[Type.LIST]).containsExactlyInAnyOrder("Groceries", "Home")
        assertThat(counts.labels).containsEntry("Work", 2).containsEntry("Home", 2)
        assertThat(counts.unlabeled).isEqualTo(1)
    }

    @Test
    fun `a type without labelled notes has no labels`() {
        val notes = listOf(createBaseNote(type = Type.NOTE, labels = listOf("Work")))

        val counts = notes.toNavigationCounts(notesWithReminders = emptyList())

        assertThat(counts.labelsByType[Type.LIST]).isNull()
    }
}
