package com.klaver.notes.presentation.activity.note.reminders

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.Editable
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.RadioButton
import android.widget.TimePicker
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.toCalendar
import com.klaver.notes.data.model.toText
import com.klaver.notes.databinding.ActivityRemindersBinding
import com.klaver.notes.databinding.DialogReminderCustomRepetitionBinding
import com.klaver.notes.databinding.DialogReminderRepetitionBinding
import com.klaver.notes.presentation.activity.LockedActivity
import com.klaver.notes.presentation.add
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.checkAlarmPermission
import com.klaver.notes.presentation.checkNotificationPermission
import com.klaver.notes.presentation.format
import com.klaver.notes.presentation.getQuantityStringPlain
import com.klaver.notes.presentation.initListView
import com.klaver.notes.presentation.removeBackgroundInsets
import com.klaver.notes.presentation.repeatOnLifecycleScope
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.showAndFocus
import com.klaver.notes.presentation.tintIcons
import com.klaver.notes.presentation.view.main.reminder.ReminderAdapter
import com.klaver.notes.presentation.view.main.reminder.ReminderListener
import com.klaver.notes.presentation.viewmodel.edit.NoteModel
import com.klaver.notes.presentation.viewmodel.preference.DateFormat
import com.klaver.notes.presentation.viewmodel.preference.systemTimeFormat
import com.klaver.notes.utils.canScheduleAlarms
import com.klaver.notes.utils.now
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class RemindersActivity : LockedActivity<ActivityRemindersBinding>(), ReminderListener {

    private lateinit var alarmPermissionActivityResultLauncher: ActivityResultLauncher<Intent>
    private val model: NoteModel by viewModel()
    private lateinit var reminderAdapter: ReminderAdapter
    private var selectedReminder: Reminder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRemindersBinding.inflate(layoutInflater)
        setContentView(binding.root)
        configureEdgeToEdgeInsets()
        setupToolbar()
        setupRecyclerView()

        alarmPermissionActivityResultLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                if (canScheduleAlarms()) {
                    showDatePickerDialog(selectedReminder)
                }
            }
        val noteId = intent.getLongExtra(NOTE_ID, 0L)
        lifecycleScope.launch {
            model.setState(noteId)
            if (model.reminders.value.isEmpty()) {
                showDatePickerDialog()
            } else if (!canScheduleAlarms()) {
                checkNotificationPermission(
                    REQUEST_NOTIFICATION_PERMISSION_REQUEST_CODE,
                    alsoCheckAlarmPermission = true,
                ) {}
            }
        }
    }

    /**
     * Configures the activity for edge-to-edge display, handling status bar and navigation bar
     * colors, and applying appropriate insets to layout elements.
     */
    private fun configureEdgeToEdgeInsets() {
        // 1. Enable edge-to-edge display for the activity window.
        // This makes the content draw behind the system bars (status bar and navigation bar).

        // 4. Apply window insets to specific views to prevent content from being obscured.

        // Set an OnApplyWindowInsetsListener on the root layout.
        // This listener will be called whenever the system insets change (e.g., status bar, nav
        // bar, keyboard).
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            // Get the system bars insets (status bar and navigation bar).
            val systemBarsInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // Get the IME (Input Method Editor - keyboard) insets.
            val imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime())

            // Adjust the top margin of the Toolbar to account for the status bar.
            // This pushes the toolbar down so it's not hidden behind the status bar.
            binding.Toolbar.apply {
                (layoutParams as ViewGroup.MarginLayoutParams).topMargin = systemBarsInsets.top
                requestLayout() // Request a layout pass to apply the new margin
            }
            // Apply padding to the RecyclerView and EmptyState TextView to account for
            // the navigation bar and the software keyboard.
            // This ensures that the content within these views is not obscured at the bottom.
            // We use padding here because these views are below the toolbar and extend to
            // match_parent height.
            binding.MainListView.apply {
                setPadding(
                    paddingLeft,
                    paddingTop,
                    paddingRight,
                    systemBarsInsets.bottom + imeInsets.bottom,
                )
            }
            binding.EmptyState.apply {
                setPadding(
                    paddingLeft,
                    paddingTop,
                    paddingRight,
                    systemBarsInsets.bottom + imeInsets.bottom,
                )
            }

            // Return the insets to allow them to be dispatched to child views if necessary.
            insets
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQUEST_NOTIFICATION_PERMISSION_ON_OPEN_REQUEST_CODE -> {
                if (
                    grantResults.isNotEmpty() &&
                        grantResults[0] == PackageManager.PERMISSION_GRANTED
                ) {
                    checkAlarmPermission(alarmPermissionActivityResultLauncher) {
                        showDatePickerDialog(selectedReminder)
                    }
                }
            }
        }
    }

    private fun setupToolbar() {
        binding.Toolbar.apply {
            setNavigationOnClickListener { finish() }
            menu.add(R.string.add_reminder, R.drawable.add) { showDatePickerDialog() }
            menu.tintIcons(context)
        }
    }

    private fun setupRecyclerView() {
        reminderAdapter =
            ReminderAdapter(
                DateFormat.MEDIUM,
                systemTimeFormat(),
                this,
            )
        binding.MainListView.apply {
            initListView(this@RemindersActivity)
            adapter = reminderAdapter
        }
        repeatOnLifecycleScope {
            launch {
                model.reminders.collect { reminders ->
                    reminderAdapter.submitList(reminders)
                    if (reminders.isEmpty()) {
                        binding.EmptyState.visibility = View.VISIBLE
                    } else binding.EmptyState.visibility = View.INVISIBLE
                }
            }
        }
    }

    private fun showDatePickerDialog(reminder: Reminder? = null, calendar: Calendar? = null) {
        selectedReminder = reminder
        checkNotificationPermission(
            REQUEST_NOTIFICATION_PERMISSION_ON_OPEN_REQUEST_CODE,
            alsoCheckAlarmPermission = true,
            alarmPermissionResultLauncher = alarmPermissionActivityResultLauncher,
        ) {
            DatePickerFragment(calendar?.time ?: reminder?.dateTime) { year, month, day ->
                    val usedCalendar = calendar ?: reminder?.dateTime?.toCalendar() ?: now()
                    usedCalendar.set(year, month, day)
                    showTimePickerDialog(reminder, usedCalendar)
                }
                .show(supportFragmentManager, "reminderDatePicker")
        }
    }

    private fun showTimePickerDialog(reminder: Reminder? = null, calendar: Calendar) {
        TimePickerFragment(
                calendar,
                object : TimePickerListener {
                    override fun onBack() {
                        showDatePickerDialog(reminder, calendar)
                    }

                    override fun onTimeSet(view: TimePicker?, hourOfDay: Int, minute: Int) {
                        calendar.set(Calendar.HOUR_OF_DAY, hourOfDay)
                        calendar.set(Calendar.MINUTE, minute)
                        showRepetitionDialog(reminder, calendar) { updatedRepetition ->
                            val updatedReminder =
                                Reminder(
                                    reminder?.id ?: NEW_REMINDER_ID,
                                    calendar.time,
                                    updatedRepetition,
                                )
                            if (reminder != null) {
                                lifecycleScope.launch { model.updateReminder(updatedReminder) }
                            } else {
                                lifecycleScope.launch { model.addReminder(updatedReminder) }
                            }
                        }
                    }
                },
            )
            .show(supportFragmentManager, "reminderTimePicker")
    }

    private fun showRepetitionDialog(
        reminder: Reminder? = null,
        calendar: Calendar,
        fromCustomRepetitionDialog: Boolean = false,
        onRepetitionSelected: (Repetition?) -> Unit,
    ) {
        val dialogView =
            DialogReminderRepetitionBinding.inflate(layoutInflater).apply {
                if (reminder == null && fromCustomRepetitionDialog) {
                    None.isChecked = true
                } else {
                    reminder?.repetition.apply {
                        when {
                            this == null -> None.isChecked = true
                            value == 1 && unit == RepetitionTimeUnit.DAYS -> Daily.isChecked = true

                            value == 1 && unit == RepetitionTimeUnit.WEEKS ->
                                Weekly.isChecked = true

                            value == 1 && unit == RepetitionTimeUnit.MONTHS && occurrence == null ->
                                Monthly.isChecked = true

                            value == 1 &&
                                unit == RepetitionTimeUnit.MONTHS &&
                                occurrence != null -> {
                                MonthlyAdvanced.apply {
                                    visibility = View.VISIBLE
                                    text = toText(this@RemindersActivity)
                                    isChecked = true
                                }
                            }

                            value == 1 && unit == RepetitionTimeUnit.YEARS ->
                                Yearly.isChecked = true

                            fromCustomRepetitionDialog -> Custom.isChecked = true
                            else -> {
                                showCustomRepetitionDialog(reminder, calendar, onRepetitionSelected)
                                return
                            }
                        }
                    }
                }
            }

        val dialog =
            this.alertDialogBuilder()
                .setTitle(R.string.repetition)
                .setView(dialogView.root)
                .setPositiveButton(CommonsR.string.save) { _, _ ->
                    val repetition =
                        when (dialogView.RepetitionOptions.checkedRadioButtonId) {
                            R.id.None -> null
                            R.id.Daily -> Repetition(1, RepetitionTimeUnit.DAYS)
                            R.id.Weekly -> Repetition(1, RepetitionTimeUnit.WEEKS)
                            R.id.Monthly -> Repetition(1, RepetitionTimeUnit.MONTHS)
                            R.id.Yearly -> Repetition(1, RepetitionTimeUnit.YEARS)
                            R.id.MonthlyAdvanced -> reminder?.repetition?.copy()
                            R.id.Custom -> reminder?.repetition?.copy()
                            else -> null
                        }
                    onRepetitionSelected(repetition)
                }
                .setNegativeButton(CommonsR.string.back) { _, _ ->
                    showTimePickerDialog(reminder, calendar)
                }
                .show()
        val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        dialogView.apply {
            Custom.setOnClickListener {
                dialog.dismiss()
                showCustomRepetitionDialog(reminder, calendar, onRepetitionSelected)
            }
            None.setOnCheckedEnableButton(positiveButton)
            Daily.setOnCheckedEnableButton(positiveButton)
            Weekly.setOnCheckedEnableButton(positiveButton)
            Monthly.setOnClickListener {
                dialog.dismiss()
                showMonthlyAdvancedRepetitionDialog(reminder, calendar, onRepetitionSelected)
            }
            MonthlyAdvanced.setOnClickListener {
                dialog.dismiss()
                showMonthlyAdvancedRepetitionDialog(reminder, calendar, onRepetitionSelected)
            }
            Yearly.setOnCheckedEnableButton(positiveButton)
        }
    }

    private fun showMonthlyAdvancedRepetitionDialog(
        reminder: Reminder? = null,
        calendar: Calendar,
        onRepetitionSelected: (Repetition?) -> Unit,
    ) {
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val dayOfWeekStr = SimpleDateFormat("EEEE", Locale.getDefault()).format(calendar.time)
        val dayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
        val isLastDayOfMonth = dayOfMonth == calendar.getActualMaximum(Calendar.DAY_OF_MONTH)

        val monthlyOptionText =
            if (isLastDayOfMonth) {
                getString(
                    R.string.of_the_month_last,
                    getQuantityStringPlain(R.plurals.days_unit, 1),
                )
            } else {
                "$dayOfMonth. ${getString(R.string.of_the_month, getQuantityStringPlain(R.plurals.days_unit, 1))}"
            }

        val options =
            arrayOf(
                monthlyOptionText,
                "1. ${getString(R.string.of_the_month, dayOfWeekStr)}",
                "2. ${getString(R.string.of_the_month, dayOfWeekStr)}",
                "3. ${getString(R.string.of_the_month, dayOfWeekStr)}",
                "4. ${getString(R.string.of_the_month, dayOfWeekStr)}",
                getString(R.string.of_the_month_last, dayOfWeekStr),
            )

        var selectedIndex = 0
        reminder?.repetition?.let {
            if (it.unit == RepetitionTimeUnit.MONTHS && it.value == 1) {
                selectedIndex =
                    when (it.occurrence) {
                        null -> 0
                        1 -> 1
                        2 -> 2
                        3 -> 3
                        4 -> 4
                        -1 -> 5
                        else -> 0
                    }
            }
        }

        this.alertDialogBuilder()
            .setTitle(R.string.monthly)
            .setSingleChoiceItems(options, selectedIndex) { dialog, which ->
                val repetition =
                    when (which) {
                        0 -> Repetition(1, RepetitionTimeUnit.MONTHS)
                        1 -> Repetition(1, RepetitionTimeUnit.MONTHS, 1, dayOfWeek)
                        2 -> Repetition(1, RepetitionTimeUnit.MONTHS, 2, dayOfWeek)
                        3 -> Repetition(1, RepetitionTimeUnit.MONTHS, 3, dayOfWeek)
                        4 -> Repetition(1, RepetitionTimeUnit.MONTHS, 4, dayOfWeek)
                        5 -> Repetition(1, RepetitionTimeUnit.MONTHS, -1, dayOfWeek)
                        else -> Repetition(1, RepetitionTimeUnit.MONTHS)
                    }
                onRepetitionSelected(repetition)
                dialog.dismiss()
            }
            .setNegativeButton(CommonsR.string.back) { dialog, _ ->
                dialog.dismiss()
                showRepetitionDialog(
                    reminder,
                    calendar,
                    onRepetitionSelected = onRepetitionSelected,
                )
            }
            .show()
    }

    private fun showCustomRepetitionDialog(
        reminder: Reminder? = null,
        calendar: Calendar,
        onRepetitionSelected: (Repetition?) -> Unit,
    ) {
        val dialogView =
            DialogReminderCustomRepetitionBinding.inflate(layoutInflater).apply {
                reminder?.repetition?.let {
                    when (it.unit) {
                        RepetitionTimeUnit.MINUTES -> Minutes
                        RepetitionTimeUnit.HOURS -> Hours
                        RepetitionTimeUnit.DAYS -> Days
                        RepetitionTimeUnit.WEEKS -> Weeks
                        RepetitionTimeUnit.MONTHS -> Months
                        RepetitionTimeUnit.YEARS -> Years
                    }.isChecked = true
                    Value.setText(it.value.toString())
                }
            }

        val dialog =
            this.alertDialogBuilder()
                .setTitle(R.string.repetition_custom)
                .setView(dialogView.root)
                .setPositiveButton(CommonsR.string.save) { _, _ ->
                    // The button is disabled for a value that is not a number above 0: a
                    // repetition of 0 never moves to a next occurrence
                    val value =
                        dialogView.Value.text.toRepetitionValue() ?: return@setPositiveButton
                    val selectedTimeUnit =
                        when (dialogView.TimeUnitGroup.checkedRadioButtonId) {
                            R.id.Minutes -> RepetitionTimeUnit.MINUTES
                            R.id.Hours -> RepetitionTimeUnit.HOURS
                            R.id.Days -> RepetitionTimeUnit.DAYS
                            R.id.Weeks -> RepetitionTimeUnit.WEEKS
                            R.id.Months -> RepetitionTimeUnit.MONTHS
                            R.id.Years -> RepetitionTimeUnit.YEARS
                            else -> null
                        }
                    onRepetitionSelected(
                        selectedTimeUnit?.let {
                            if (it == RepetitionTimeUnit.MONTHS && value == 1) {
                                showMonthlyAdvancedRepetitionDialog(
                                    reminder,
                                    calendar,
                                    onRepetitionSelected,
                                )
                                return@setPositiveButton
                            }
                            Repetition(value, it)
                        }
                    )
                }
                .removeBackgroundInsets()
                .setNegativeButton(CommonsR.string.back) { dialog, _ ->
                    dialog.dismiss()
                    showRepetitionDialog(
                        reminder,
                        calendar,
                        fromCustomRepetitionDialog = true,
                        onRepetitionSelected,
                    )
                }
                .showAndFocus(dialogView.Value, allowFullSize = true)
        val positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        fun validate(text: Editable?) {
            val valid = text.toRepetitionValue() != null
            positiveButton.isEnabled = valid
            dialogView.ValueLayout.error =
                if (valid || text.isNullOrEmpty()) null
                else getString(R.string.repetition_value_invalid)
        }
        dialogView.Value.doAfterTextChanged { validate(it) }
        validate(dialogView.Value.text)
    }

    private fun RadioButton.setOnCheckedEnableButton(button: Button) {
        setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                button.isEnabled = true
            }
        }
    }

    private fun confirmDeletion(reminder: Reminder) {
        this.alertDialogBuilder()
            .setTitle(R.string.delete_reminder_question)
            .setMessage(
                "${reminder.dateTime.format(
                    DateFormat.MEDIUM,
                    systemTimeFormat(),
                    ensureFullFormat = true,)}\n${reminder.repetition?.toText(this) ?: getString(R.string.reminder_no_repetition)}"
            )
            .setPositiveButton(CommonsR.string.delete) { _, _ ->
                lifecycleScope.launch { model.removeReminder(reminder) }
            }
            .setCancelButton()
            .show()
    }

    override fun delete(reminder: Reminder) {
        confirmDeletion(reminder)
    }

    override fun edit(reminder: Reminder) {
        showDatePickerDialog(reminder)
    }

    companion object {
        /**
         * The value typed in the custom repetition dialog, null if it is not a number above 0 (a
         * repetition of 0 never moves to a next occurrence).
         */
        fun CharSequence?.toRepetitionValue(): Int? =
            this?.toString()?.trim()?.toIntOrNull()?.takeIf { it > 0 }

        private const val REQUEST_NOTIFICATION_PERMISSION_ON_OPEN_REQUEST_CODE = 101
        private const val REQUEST_NOTIFICATION_PERMISSION_REQUEST_CODE = 102
        const val NOTE_ID = "NOTE_ID"
        const val NEW_REMINDER_ID = -1L
    }
}
