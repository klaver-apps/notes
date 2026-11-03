package com.klaver.notes.presentation.view.main.reminder

import androidx.recyclerview.widget.RecyclerView
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.toRepetitionText
import com.klaver.notes.databinding.RecyclerReminderBinding
import com.klaver.notes.presentation.format
import com.klaver.notes.presentation.viewmodel.preference.DateFormat
import com.klaver.notes.presentation.viewmodel.preference.TimeFormat

class ReminderVH(
    private val binding: RecyclerReminderBinding,
    private val dateFormat: DateFormat,
    private val timeFormat: TimeFormat,
    private val listener: ReminderListener,
) : RecyclerView.ViewHolder(binding.root) {

    fun bind(value: Reminder) {
        binding.apply {
            DateTime.text = value.dateTime.format(dateFormat, timeFormat, ensureFullFormat = true)
            Repetition.text = value.toRepetitionText(itemView.context)
            EditButton.setOnClickListener { listener.edit(value) }
            DeleteButton.setOnClickListener { listener.delete(value) }
        }
    }
}
