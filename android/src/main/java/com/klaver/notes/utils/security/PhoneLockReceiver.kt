package com.klaver.notes.utils.security

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.klaver.notes.NotesApplication

class UnlockReceiver(private val application: NotesApplication) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent) {
        if (intent.action == Intent.ACTION_SCREEN_OFF) {
            application.locked.value = true
        }
    }
}
