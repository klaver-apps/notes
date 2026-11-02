package com.philkes.notallyx.presentation.viewmodel.preference

import org.assertj.core.api.Assertions.assertThat
import org.junit.Test

class NotesSortingTest {

    @Test
    fun `view menu lists dates first, then title and color`() {
        assertThat(NOTES_SORT_BY_MENU_ORDER)
            .containsExactly(
                NotesSortBy.MODIFIED_DATE,
                NotesSortBy.CREATION_DATE,
                NotesSortBy.TITLE,
                NotesSortBy.COLOR,
            )
    }

    @Test
    fun `view menu lists every criterion once`() {
        assertThat(NOTES_SORT_BY_MENU_ORDER)
            .containsExactlyInAnyOrder(*NotesSortBy.entries.toTypedArray())
    }

    @Test
    fun `enum order is unchanged`() {
        // The criteria are persisted by value, their declaration order is kept for compatibility
        assertThat(NotesSortBy.entries)
            .containsExactly(
                NotesSortBy.TITLE,
                NotesSortBy.CREATION_DATE,
                NotesSortBy.MODIFIED_DATE,
                NotesSortBy.COLOR,
            )
    }
}
