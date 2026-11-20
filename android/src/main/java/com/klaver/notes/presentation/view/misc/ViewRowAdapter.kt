package com.klaver.notes.presentation.view.misc

import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import androidx.recyclerview.widget.RecyclerView

/**
 * Shows [view], always the same, as the only row of this adapter: a part of a note around the items
 * of a list (its header, "Add item"...), in the list that scrolls them all (see
 * `EditListActivity`). The view keeps its state when its row leaves the screen: the list keeps the
 * row aside and shows it again as it is, or, when it can't keep it (the view was animated), a new
 * row shows the same view.
 *
 * Never [onFailedToRecycleView] true: the ConcatAdapter forgets the row then, which the list still
 * keeps aside, and crashes when it shows it again ("Cannot find wrapper").
 */
class ViewRowAdapter(private val view: View) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        // Taken out of the layout it was inflated in, or of a row the list let go
        (view.parent as? ViewGroup)?.removeView(view)
        view.layoutParams = RecyclerView.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        return object : RecyclerView.ViewHolder(view) {}
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}
}
