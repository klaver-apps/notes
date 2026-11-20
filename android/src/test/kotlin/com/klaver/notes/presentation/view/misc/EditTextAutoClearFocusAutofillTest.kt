package com.klaver.notes.presentation.view.misc

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.R
import com.klaver.notes.test.context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * The views of an item of a list are not filled by an autofill service (a password manager): with
 * one enabled, each layout of a long list told it about every field and every check box again (the
 * rows are detached and attached again), a second or more per action on a long list.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36])
class EditTextAutoClearFocusAutofillTest {

    @Test
    fun `the field of an item is not autofillable`() {
        val field = EditTextAutoClearFocus(context, Robolectric.buildAttributeSet().build())

        assertEquals(View.AUTOFILL_TYPE_NONE, field.autofillType)
    }

    @Test
    fun `no view of the row of an item is autofillable`() {
        val themed = android.view.ContextThemeWrapper(context, R.style.AppTheme)
        val row =
            LayoutInflater.from(themed)
                .inflate(R.layout.recycler_list_item, FrameLayout(themed), false)

        fun View.all(): List<View> =
            listOf(this) +
                if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() }
                else emptyList()
        val autofillable =
            row.all()
                .filter { it.autofillType != View.AUTOFILL_TYPE_NONE }
                .map { "${it.javaClass.simpleName}#${it.resources.getResourceEntryName(it.id)}" }
        assertEquals(emptyList<String>(), autofillable)
    }
}
