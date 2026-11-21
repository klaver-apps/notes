package com.klaver.notes.presentation.activity.main.fragment

import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.klaver.commons.R as CommonsR
import com.klaver.commons.helpers.TabSlider
import com.klaver.notes.R
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesFragmentViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.NotesViewModel
import com.klaver.notes.utils.Probe
import com.klaver.notes.utils.security.HiddenNotes
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import org.koin.androidx.viewmodel.ext.android.viewModel

/**
 * Notes overview: a page per tab of the Notes / Lists selector ([OverviewPageFragment]). Like the
 * tabs of the other apps, the pages slide side by side when a tab is selected ([TabSlider] of
 * Commons), without horizontal swipe. Each page keeps its own list and scroll position.
 *
 * Also the hidden notes ([HiddenNotes.EXTRA_HIDDEN], argument of the screen), with the same tabs.
 */
class NotesOverviewFragment : Fragment(R.layout.fragment_notes_overview) {

    private val model: NotesFragmentViewModel by activityViewModel()
    private val notesViewModel: NotesViewModel by viewModel()

    /** Whether this screen displays the hidden notes (argument of the screen). */
    private val showsHiddenNotes: Boolean
        get() = arguments?.getBoolean(HiddenNotes.EXTRA_HIDDEN, false) ?: false

    private var pager: ViewPager2? = null
    private var tabSlider: TabSlider? = null

    /** Type of the displayed page. */
    internal val currentType: Type
        get() =
            TAB_TYPES[pager?.currentItem ?: TAB_TYPES.indexOf(notesViewModel.selectedType.value)]

    /** Set when a segment has just been checked, to tell it apart from a tap on the checked one */
    private var segmentJustChecked = false

    private val pageChangeCallback =
        object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val type = TAB_TYPES[position]
                if (!ownsTabs()) return
                // Only a change of tab ends the selection. On the first page (Notes), ViewPager2
                // also calls this at its first layout, e.g. after a rotation: the page displayed
                // is the same, the selection stays
                if (type != notesViewModel.selectedType.value && model.actionMode.isEnabled()) {
                    model.actionMode.close(true)
                }
                selectTab(type)
                notesViewModel.selectType(type)
                // The header (large title, selector) follows the scroll of the new page
                pageOf(type)?.binding?.MainListView?.let { list ->
                    (activity as? MainActivity)?.onNotesScrolled(
                        0,
                        atTop = !list.canScrollVertically(-1),
                    )
                }
            }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val probeName = if (showsHiddenNotes) "hidden overview" else "overview"
        Probe.log("$probeName: view created")
        // The screen appears once the notes of its page are known, instead of fading in empty
        // and then filling up (the previous screen stays visible meanwhile)
        postponeEnterTransition(ENTER_POSTPONE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        model.setFolder(Folder.NOTES, showsHiddenNotes)

        val pager = view.findViewById<ViewPager2>(R.id.OverviewPager)
        this.pager = pager
        tabSlider = TabSlider(view as FrameLayout)
        // Ardoise: a tab is changed by touching it, the horizontal drag is left to the system back
        pager.isUserInputEnabled = false
        pager.adapter = PagesAdapter()
        // The other page is ready before it slides in
        pager.offscreenPageLimit = 1
        pager.setCurrentItem(TAB_TYPES.indexOf(notesViewModel.selectedType.value), false)
        pager.registerOnPageChangeCallback(pageChangeCallback)
        setupTabs()

        viewLifecycleOwner.lifecycleScope.launch {
            notesViewModel.notes.getValue(currentType).filterNotNull().first()
            Probe.log("$probeName: notes known, enter transition started")
            startPostponedEnterTransition()
        }
    }

    override fun onDestroyView() {
        Probe.log("${if (showsHiddenNotes) "hidden overview" else "overview"}: view destroyed")
        // the selector belongs to the activity (app bar), it outlives this view. The overview of
        // the hidden notes uses it too: the screen that comes is set up before the one that leaves
        // is destroyed, the selector is then left to it
        if (ownsTabs()) {
            tabs?.root?.clearOnButtonCheckedListeners()
            tabs?.OverviewTabNotes?.setOnClickListener(null)
            tabs?.OverviewTabLists?.setOnClickListener(null)
            tabs?.root?.tag = null
        }
        pager?.unregisterOnPageChangeCallback(pageChangeCallback)
        pager = null
        tabSlider = null
        super.onDestroyView()
    }

    /**
     * Notes / Lists selector, in the app bar of the activity so that it is folded with the large
     * title when the list scrolls (its visibility follows the destination, see MainActivity).
     */
    private val tabs
        get() = (activity as? MainActivity)?.binding?.OverviewTabs

    /** Whether the selector of the app bar is set up by this screen, see [onDestroyView]. */
    private fun ownsTabs() = tabs?.root?.tag === this

    private fun setupTabs() {
        val tabs = tabs?.root ?: return
        tabs.tag = this
        tabs.clearOnButtonCheckedListeners()
        selectTab(currentType)
        tabs.addOnButtonCheckedListener { _, checkedId, isChecked ->
            updateCheckedIcon(checkedId, isChecked)
            val pager = pager ?: return@addOnButtonCheckedListener
            val position = TAB_TYPES.indexOf(typeOf(checkedId))
            // Already displayed when the segment follows the displayed page
            if (!isChecked || position == pager.currentItem) return@addOnButtonCheckedListener
            segmentJustChecked = true
            val forward = position > pager.currentItem
            tabSlider?.slide(forward) { pager.setCurrentItem(position, false) }
                ?: pager.setCurrentItem(position, false)
        }
        TAB_TYPES.forEach { type ->
            segmentOf(type)?.setOnClickListener {
                // Tapping the already selected segment scrolls back to the top
                if (!segmentJustChecked) pageOf(currentType)?.scrollToTop()
                segmentJustChecked = false
            }
        }
        viewLifecycleOwner.repeatOnLifecycleScope {
            notesViewModel.counts.collect { counts ->
                if (!ownsTabs()) return@collect
                TAB_TYPES.forEach { type ->
                    segmentOf(type)?.text = type.tabText(counts[type] ?: 0)
                }
            }
        }
    }

    /** Page of [type], `null` while it is not created. Tag given by [FragmentStateAdapter]. */
    private fun pageOf(type: Type) =
        childFragmentManager.findFragmentByTag("f${TAB_TYPES.indexOf(type)}")
            as? OverviewPageFragment

    private fun segmentOf(type: Type): MaterialButton? =
        when (type) {
            Type.NOTE -> tabs?.OverviewTabNotes
            Type.LIST -> tabs?.OverviewTabLists
            // (no tab of the documents yet)
            Type.DOCUMENT -> null
        }

    private fun typeOf(segmentId: Int) =
        if (segmentId == R.id.OverviewTabLists) Type.LIST else Type.NOTE

    /** The checked segment displays a check mark, like Material 3 segmented buttons. */
    private fun updateCheckedIcon(segmentId: Int, isChecked: Boolean) {
        tabs?.root?.findViewById<MaterialButton>(segmentId)?.icon =
            if (isChecked) ContextCompat.getDrawable(requireContext(), R.drawable.check) else null
    }

    private fun selectTab(type: Type) {
        val segment = segmentOf(type) ?: return
        if (!segment.isChecked) {
            tabs?.root?.check(segment.id)
        } else {
            updateCheckedIcon(segment.id, true)
        }
    }

    /** Tab title followed by a discreet count of its notes. */
    private fun Type.tabText(count: Int): CharSequence {
        val title = getString(tabTitle())
        if (count == 0) return title
        return SpannableStringBuilder(title).apply {
            append("  ")
            val start = length
            append(count.toString())
            setSpan(RelativeSizeSpan(0.88f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(
                StyleSpan(Typeface.NORMAL),
                start,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    private fun Type.tabTitle() =
        when (this) {
            Type.NOTE,
            Type.DOCUMENT -> CommonsR.string.notes
            Type.LIST -> R.string.lists
        }

    /** One page per tab. Tied to the view: the pages are restored with it (back navigation). */
    private inner class PagesAdapter :
        FragmentStateAdapter(childFragmentManager, viewLifecycleOwner.lifecycle) {
        override fun getItemCount() = TAB_TYPES.size

        override fun createFragment(position: Int) =
            OverviewPageFragment.newInstance(TAB_TYPES[position], showsHiddenNotes)
    }

    companion object {
        /** Tabs of the selector, in the order of the pages. */
        private val TAB_TYPES = listOf(Type.NOTE, Type.LIST)
        private const val ENTER_POSTPONE_TIMEOUT_MS = 300L
    }
}
