package com.klaver.notes.data.sync

import android.content.Context
import com.klaver.notes.R
import com.klaver.notes.presentation.showToast

/**
 * Tells the user, on whatever screen of the app is shown, that paired devices have forgotten this
 * phone ([SyncManager.forgottenBy]): once each. The screen "Devices" is not the only one to say it:
 * the pairing is most often removed while another screen is shown, or by a job while Notes is
 * closed (sous-étape 25).
 */
fun Context.tellForgottenBy(manager: SyncManager) {
    val names = manager.forgottenBy.value
    if (names.isEmpty()) return
    for (name in names) showToast(getString(R.string.sync_forgotten_by_device, name))
    manager.forgottenTold(names)
}
