package com.philkes.notallyx.presentation.view.main

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.findLastNotificationDate
import com.philkes.notallyx.data.model.findNextNotificationDate
import com.philkes.notallyx.data.model.toRepetitionText
import com.philkes.notallyx.databinding.RecyclerReminderRowBinding
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.extractColor
import com.philkes.notallyx.presentation.getColorFromAttr
import com.philkes.notallyx.presentation.view.main.sorting.ReminderPeriod
import com.philkes.notallyx.presentation.view.misc.ItemListener
import com.philkes.notallyx.presentation.withAlpha

/**
 * Row of the reminders screen: the time of the reminder first (its day below when it is not today),
 * then the color of the note, its title and the repetition.
 */
class ReminderRowVH(
    private val binding: RecyclerReminderRowBinding,
    private val listener: ItemListener,
) : RecyclerView.ViewHolder(binding.root) {

    init {
        (binding.root.layoutParams as? StaggeredGridLayoutManager.LayoutParams)?.isFullSpan = true
        binding.root.setOnClickListener { listener.onClick(absoluteAdapterPosition) }
        binding.root.setOnLongClickListener {
            listener.onLongClick(absoluteAdapterPosition)
            true
        }
    }

    fun bind(baseNote: BaseNote, isSelected: Boolean) {
        val context = binding.root.context
        val date =
            baseNote.reminders.findNextNotificationDate()
                ?: baseNote.reminders.findLastNotificationDate()
        binding.Time.text = date?.let { DateFormat.getTimeFormat(context).format(it) } ?: ""
        binding.Day.text = date?.let {
            val period = ReminderPeriod.of(it)
            when {
                period == ReminderPeriod.TODAY && DateUtils.isToday(it.time) -> null
                period == ReminderPeriod.THIS_WEEK || period == ReminderPeriod.TOMORROW ->
                    DateUtils.formatDateTime(
                        context,
                        it.time,
                        DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY,
                    )
                else ->
                    DateUtils.formatDateTime(
                        context,
                        it.time,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
                    )
            }
        }
        binding.Title.text =
            baseNote.title.ifBlank { baseNote.body.toString().lineSequence().firstOrNull() ?: "" }

        val noteColor = context.extractColor(baseNote.color)
        val onSurface = context.getColorFromAttr(com.google.android.material.R.attr.colorOnSurface)
        binding.ColorDot.background =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(noteColor)
                setStroke(1.dp, onSurface.withAlpha(0.25f))
            }

        // The repetition when the reminder repeats, otherwise the labels of the note
        val repeating = baseNote.reminders.firstOrNull { it.repetition != null }
        binding.Subtitle.apply {
            text = repeating?.toRepetitionText(context) ?: baseNote.labels.joinToString(", ")
            setCompoundDrawablesRelativeWithIntrinsicBounds(
                if (repeating != null) R.drawable.repeat else 0,
                0,
                0,
                0,
            )
            TextViewCompat.setCompoundDrawableTintList(
                this,
                ColorStateList.valueOf(currentTextColor),
            )
            visibility =
                if (text.isNullOrEmpty()) android.view.View.GONE else android.view.View.VISIBLE
        }

        binding.root.setBackgroundColor(
            if (isSelected)
                context.getColorFromAttr(com.google.android.material.R.attr.colorSecondaryContainer)
            else 0
        )
        binding.root.isSelected = isSelected
    }
}
