package com.klaver.notes.presentation.view.misc

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.view.View
import android.view.ViewGroup
import androidx.transition.TransitionValues
import androidx.transition.Visibility

/**
 * Slides a view in from its own bottom edge (by its own height), and out the same way. In a parent
 * clipping its bottom padding, the view seems to emerge from what is right below it: run together
 * with a `ChangeBounds`, it moves with the views it pushes.
 */
class SlideFromBottomEdge : Visibility() {

    override fun onAppear(
        sceneRoot: ViewGroup,
        view: View,
        startValues: TransitionValues?,
        endValues: TransitionValues?,
    ): Animator = slide(view, from = view.height.toFloat(), to = 0f)

    override fun onDisappear(
        sceneRoot: ViewGroup,
        view: View,
        startValues: TransitionValues?,
        endValues: TransitionValues?,
    ): Animator = slide(view, from = 0f, to = view.height.toFloat())

    private fun slide(view: View, from: Float, to: Float): Animator =
        ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, from, to).apply {
            addListener(
                object : AnimatorListenerAdapter() {
                    // Also when interrupted, e.g. toggled again during the animation
                    override fun onAnimationEnd(animation: Animator) {
                        view.translationY = 0f
                    }
                }
            )
        }
}
