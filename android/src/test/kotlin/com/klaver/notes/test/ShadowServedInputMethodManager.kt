package com.klaver.notes.test

import android.os.ResultReceiver
import android.view.View
import android.view.inputmethod.InputMethodManager
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowInputMethodManager

/**
 * The keyboard as the phone shows it: only for a view of the window that has the focus. Asked for a
 * view of another window (the activity under a bottom sheet still shown, or closing), the input
 * method ignores the request ("Ignoring showSoftInput() as view is not served" in logcat), where
 * Robolectric would show the keyboard anyway. A window gets the focus back with
 * `ActivityController.windowFocusChanged(true)`.
 */
@Implements(InputMethodManager::class)
class ShadowServedInputMethodManager : ShadowInputMethodManager() {

    @Implementation
    override fun showSoftInput(view: View, flags: Int): Boolean =
        view.hasWindowFocus() && super.showSoftInput(view, flags)

    @Implementation
    override fun showSoftInput(view: View, flags: Int, resultReceiver: ResultReceiver?): Boolean =
        view.hasWindowFocus() && super.showSoftInput(view, flags, resultReceiver)
}
