package com.klaver.notes.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.klaver.notes.data.sync.transport.SyncDevices
import com.klaver.notes.shared.transport.Frame
import java.io.IOException
import kotlin.concurrent.thread
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Debug builds only: lets a script try the channel with the paired devices, from adb.
 *
 * ```
 * adb shell am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver \
 *     -a com.klaver.notes.debug.SYNC_SEND --es text "hello"
 * adb logcat -s NotesSyncDebug
 * ```
 *
 * Opens a channel to each paired device (where it was last reached), sends the text as a frame of
 * text, waits for one frame in answer and writes it to the log, then closes.
 */
class SyncDebugReceiver : BroadcastReceiver(), KoinComponent {
    private val sync: SyncDevices by inject()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SEND) return
        val text = intent.getStringExtra(EXTRA_TEXT) ?: "ping"
        val pending = goAsync()
        thread(name = "notes-sync-debug") {
            try {
                val devices = sync.paired.all()
                if (devices.isEmpty()) Log.i(TAG, "no paired device")
                for (device in devices) {
                    try {
                        sync.client.connect(device).use { connection ->
                            connection.sendText(text)
                            val answer =
                                when (val frame = connection.receive(ANSWER_TIMEOUT_MILLIS)) {
                                    is Frame.Text -> "text \"${frame.text}\""
                                    is Frame.Binary -> "${frame.bytes.size} bytes"
                                    null -> "channel closed"
                                }
                            Log.i(TAG, "sent \"$text\" to ${device.name}, answer: $answer")
                        }
                    } catch (e: IOException) {
                        Log.i(
                            TAG,
                            "failed with ${device.name}: ${e.javaClass.simpleName}: ${e.message}",
                        )
                    }
                }
            } catch (e: IOException) {
                Log.i(TAG, "failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "NotesSyncDebug"
        const val ACTION_SEND = "com.klaver.notes.debug.SYNC_SEND"
        const val EXTRA_TEXT = "text"
        const val ANSWER_TIMEOUT_MILLIS = 8_000L
    }
}
