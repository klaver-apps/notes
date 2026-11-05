package com.klaver.notes.presentation.activity.note

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.databinding.ActivityRecordAudioBinding
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.collectIn
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.showToast
import com.klaver.notes.utils.audio.AudioRecordService
import com.klaver.notes.utils.audio.LocalBinder
import com.klaver.notes.utils.audio.Status
import com.klaver.notes.utils.getTempAudioFile

class RecordAudioActivity : LockedActivity<ActivityRecordAudioBinding>() {

    private var service: AudioRecordService? = null
    private lateinit var connection: ServiceConnection
    private lateinit var cancelRecordCallback: OnBackPressedCallback

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRecordAudioBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configureEdgeToEdgeInsets()

        val intent = Intent(this, AudioRecordService::class.java)
        startService(intent)

        connection =
            object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                    service = (binder as LocalBinder<AudioRecordService>).getService()
                    service?.status?.collectIn(this@RecordAudioActivity) { status ->
                        updateUI(binding, service!!)
                        // Once stopped, nothing left to save or discard (BUG-10-01)
                        cancelRecordCallback.isEnabled =
                            status == Status.RECORDING || status == Status.PAUSED
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {}
            }

        bindService(intent, connection, BIND_AUTO_CREATE)

        binding.Main.setOnClickListener {
            val service = this.service
            if (service != null) {
                when (service.status.value) {
                    Status.PAUSED -> service.resume()
                    Status.READY -> service.start()
                    Status.RECORDING -> service.pause()
                    Status.STOPPED -> {}
                }
            }
        }

        binding.Stop.setOnClickListener {
            val service = this.service
            // A second tap, before the screen is gone: the recording is already ended (BUG-10-01)
            if (service != null && !isFinishing) {
                stopRecording(service)
            }
        }

        binding.Toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }

        cancelRecordCallback =
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    this@RecordAudioActivity.alertDialogBuilder()
                        .setMessage(R.string.save_recording)
                        .setPositiveButton(CommonsR.string.save) { _, _ ->
                            if (!isFinishing) stopRecording(service!!)
                        }
                        .setNegativeButton(CommonsR.string.discard) { _, _ ->
                            // Never once the recording is given to the editor (BUG-10-01)
                            if (!isFinishing) discard(service!!)
                        }
                        .show()
                }
            }
        onBackPressedDispatcher.addCallback(cancelRecordCallback)
    }

    private fun configureEdgeToEdgeInsets() {
        // 1. Enable edge-to-edge display for the activity window.

        // 3. Apply window insets to specific views to prevent content from being obscured.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())

            binding.Toolbar.apply {
                (layoutParams as ViewGroup.MarginLayoutParams).topMargin = systemBarsInsets.top
                requestLayout() // Request a layout pass to apply the new margin
            }
            // Original bottom margin for ButtonBar from XML
            val originalButtonBarBottomMargin = 32.dp

            // Adjust the bottom margin of the ButtonBar to account for the navigation bar and
            // keyboard.
            binding.ButtonBar.apply {
                (layoutParams as ViewGroup.MarginLayoutParams).bottomMargin =
                    originalButtonBarBottomMargin + systemBarsInsets.bottom + imeInsets.bottom
                requestLayout() // Request a layout pass to apply the new margin
            }
            // The Chronometer's height will automatically adjust due to layout_above and
            // layout_below,
            // as its boundary elements (Toolbar and ButtonBar) are now correctly inset-aware.
            // No explicit padding for Chronometer needed unless it contains scrollable content.

            insets
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        service?.let {
            unbindService(connection)
            service = null
        }
        if (isFinishing) {
            val intent = Intent(this, AudioRecordService::class.java)
            stopService(intent)
        }
    }

    private fun discard(service: AudioRecordService) {
        service.stop()
        getTempAudioFile().delete()
        finish()
    }

    private fun stopRecording(service: AudioRecordService) {
        if (service.stop()) {
            setResult(RESULT_OK)
        } else {
            // Stopped right after the start: nothing recorded (BUG-9-09)
            showToast(R.string.something_went_wrong)
        }
        finish()
    }

    private fun updateUI(binding: ActivityRecordAudioBinding, service: AudioRecordService) {
        binding.Timer.base = service.getBase()
        when (service.status.value) {
            Status.READY -> {
                binding.Stop.isEnabled = false
                binding.Main.setText(R.string.start)
            }
            Status.RECORDING -> {
                binding.Timer.start()
                binding.Stop.isEnabled = true
                binding.Main.setText(R.string.pause)
            }
            Status.PAUSED -> {
                binding.Timer.stop()
                binding.Stop.isEnabled = true
                binding.Main.setText(R.string.resume)
            }
            Status.STOPPED -> {
                // Ended, the screen is going: no second stop (BUG-10-01)
                binding.Timer.stop()
                binding.Stop.isEnabled = false
                binding.Main.isEnabled = false
            }
        }
    }
}
