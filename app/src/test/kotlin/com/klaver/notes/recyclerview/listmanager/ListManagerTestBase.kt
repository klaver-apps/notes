package com.klaver.notes.recyclerview.listmanager

import android.view.inputmethod.InputMethodManager
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.presentation.view.note.listitem.ListItemDragCallback
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.adapter.CheckedListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.view.note.listitem.sorting.SortedItemsList
import com.klaver.notes.presentation.viewmodel.preference.EnumPreference
import com.klaver.notes.presentation.viewmodel.preference.ListItemSort
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.callback
import com.klaver.notes.presentation.viewmodel.preference.isAutoSortChecked
import com.klaver.notes.test.assertChildren
import com.klaver.notes.test.createListItem
import com.klaver.notes.test.mockAndroidLog
import com.klaver.notes.utils.changehistory.ChangeHistory
import com.klaver.notes.utils.find
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.mockito.Mockito.any
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.framework
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.kotlin.doAnswer

open class ListManagerTestBase {

    lateinit var recyclerView: RecyclerView
    protected lateinit var adapter: ListItemAdapter
    protected lateinit var adapterChecked: CheckedListItemAdapter
    protected lateinit var inputMethodManager: InputMethodManager
    protected lateinit var changeHistory: ChangeHistory
    protected lateinit var listItemVH: ListItemVH
    protected lateinit var preferences: NotesPreferences
    protected lateinit var listItemDragCallback: ListItemDragCallback
    private lateinit var itemsInternal: MutableList<ListItem>
    protected var itemsChecked: SortedItemsList? = null

    lateinit var listManager: ListManager

    /** Callbacks passed with the submitted lists, called by the adapter once it shows them. */
    protected val commitCallbacks = mutableListOf<Runnable?>()

    @get:Rule val rule = InstantTaskExecutorRule()

    @Before
    fun setUp() {
        commitCallbacks.clear()
        mockAndroidLog()
        recyclerView = mock(RecyclerView::class.java)
        adapter = mock(ListItemAdapter::class.java)
        adapterChecked = mock(CheckedListItemAdapter::class.java)
        inputMethodManager = mock(InputMethodManager::class.java)
        changeHistory = ChangeHistory()
        listItemVH = mock(ListItemVH::class.java)
        preferences = mock(NotesPreferences::class.java)
        listManager =
            ListManager(recyclerView, changeHistory, preferences, inputMethodManager, {}, {}, null)
        // Prepare view holder
        `when`(recyclerView.findViewHolderForAdapterPosition(anyInt())).thenReturn(listItemVH)
    }

    /**
     * Mockito keeps the state of the inline mocks in a static map with weak keys, but a stub keeps
     * the last invocation that used it (`usedAt`) with its arguments: the callbacks passed to
     * `submitList` reference the [ListManager], which references the mocked adapter, the key. The
     * mocks of a test, their lists and all their history then stay in memory until the end of the
     * run (the fuzzing filled the 512 MB of the test JVM).
     */
    @After
    fun clearMocks() {
        framework().clearInlineMocks()
    }

    protected fun setSorting(sorting: ListItemSort) {
        itemsInternal = mutableListOf<ListItem>()
        val listItemSortingPreference = mock(EnumPreference::class.java)
        `when`(listItemSortingPreference.value).thenReturn(sorting)
        `when`(preferences.listItemSorting)
            .thenReturn(listItemSortingPreference as EnumPreference<ListItemSort>)

        if (sorting.isAutoSortChecked) {
            itemsChecked = SortedItemsList(sorting.callback(adapterChecked))
        }
        itemsInternal.addAll(
            listOf(
                    createListItem("A", id = 0, order = 0),
                    createListItem("B", id = 1, order = 1),
                    createListItem("C", id = 2, order = 2),
                    createListItem("D", id = 3, order = 3),
                    createListItem("E", id = 4, order = 4),
                    createListItem("F", id = 5, order = 5),
                )
                .init()
        )
        `when`(adapter.items).thenAnswer { itemsInternal }
        doAnswer { invocation ->
                val listArgument = invocation.getArgument<MutableList<ListItem>>(0)
                itemsInternal = listArgument
            }
            .`when`(adapter)
            .submitList(any())
        doAnswer { invocation ->
                val listArgument = invocation.getArgument<MutableList<ListItem>>(0)
                itemsInternal = listArgument
                commitCallbacks.add(invocation.getArgument(1))
            }
            .`when`(adapter)
            .submitList(any(), any())

        listManager.init(adapter, itemsChecked, adapterChecked)
        adapter.submitList(items)
        listItemDragCallback = ListItemDragCallback(1.0f, listManager)
    }

    protected val items: MutableList<ListItem>
        get() = itemsInternal

    protected operator fun List<ListItem>.get(body: String): ListItem {
        return this.find { it.body == body }!!
    }

    protected fun findItem(function: (item: ListItem) -> Boolean): ListItem? {
        return items.find(function) ?: itemsChecked?.find(function)
    }

    protected fun String.assertChildren(vararg childrenBodies: String) {
        assertIsParent()
        findItem { it.body == this }!!.assertChildren(*childrenBodies)
    }

    protected fun String.assertIsChecked() {
        assertTrue("checked", findItem { it.body == this }!!.checked)
    }

    protected fun String.assertIsNotChecked() {
        assertFalse("checked", findItem { it.body == this }!!.checked)
    }

    protected fun String.assertOrder(expected: Int) {
        assertEquals("order", expected, findItem { it.body == this }!!.order)
    }

    protected fun String.assertPosition(expected: Int) {
        assertEquals("position in items", expected, items.indexOfFirst { it.body == this })
    }

    protected fun String.assertIsParent() {
        assertFalse(findItem { it.body == this }!!.isChild)
    }

    protected fun String.assertIsChild() {
        assertTrue(findItem { it.body == this }!!.isChild)
    }

    protected val String.itemCount: Int
        get() {
            return findItem { it.body == this }!!.itemCount
        }

    protected fun ListManager.addWithChildren(
        position: Int = items.size,
        parentBody: String,
        vararg childrenBodies: String,
    ) {
        val children =
            childrenBodies.map { createListItem(body = it, isChild = true) }.toMutableList()
        this.add(position, createListItem(body = parentBody, children = children))
    }
}
