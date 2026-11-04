package com.klaver.notes.presentation.view.misc

import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.RecyclerView

/**
 * [DefaultItemAnimator] whose animations are skipped while [animationsEnabled] returns false: the
 * items are then displayed directly at their new place, with their new content.
 *
 * [animationsEnabled] is checked when the RecyclerView lays out its items, not when the adapter is
 * notified. A list updated while its screen is hidden (e.g. a note edited in another activity) is
 * only laid out when the screen is displayed again, which would otherwise animate the change (the
 * card blinks) in front of the user.
 */
class SkippableItemAnimator(private val animationsEnabled: () -> Boolean) : DefaultItemAnimator() {

    override fun canReuseUpdatedViewHolder(
        viewHolder: RecyclerView.ViewHolder,
        payloads: MutableList<Any>,
    ): Boolean = !animationsEnabled() || super.canReuseUpdatedViewHolder(viewHolder, payloads)

    override fun animateAppearance(
        viewHolder: RecyclerView.ViewHolder,
        preLayoutInfo: ItemHolderInfo?,
        postLayoutInfo: ItemHolderInfo,
    ): Boolean =
        if (animationsEnabled()) super.animateAppearance(viewHolder, preLayoutInfo, postLayoutInfo)
        else skip(viewHolder)

    override fun animateDisappearance(
        viewHolder: RecyclerView.ViewHolder,
        preLayoutInfo: ItemHolderInfo,
        postLayoutInfo: ItemHolderInfo?,
    ): Boolean =
        if (animationsEnabled()) {
            super.animateDisappearance(viewHolder, preLayoutInfo, postLayoutInfo)
        } else skip(viewHolder)

    override fun animatePersistence(
        viewHolder: RecyclerView.ViewHolder,
        preLayoutInfo: ItemHolderInfo,
        postLayoutInfo: ItemHolderInfo,
    ): Boolean =
        if (animationsEnabled()) super.animatePersistence(viewHolder, preLayoutInfo, postLayoutInfo)
        else skip(viewHolder)

    override fun animateChange(
        oldHolder: RecyclerView.ViewHolder,
        newHolder: RecyclerView.ViewHolder,
        preLayoutInfo: ItemHolderInfo,
        postLayoutInfo: ItemHolderInfo,
    ): Boolean {
        if (animationsEnabled()) {
            return super.animateChange(oldHolder, newHolder, preLayoutInfo, postLayoutInfo)
        }
        skip(oldHolder)
        if (newHolder !== oldHolder) skip(newHolder)
        return false
    }

    private fun skip(viewHolder: RecyclerView.ViewHolder): Boolean {
        dispatchAnimationFinished(viewHolder)
        return false
    }
}
