package com.klaver.notes.utils

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.getSystemService
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.nextRepetition
import com.klaver.notes.presentation.activity.note.reminders.ReminderReceiver
import com.klaver.notes.presentation.format
import java.util.Date
import java.util.Objects

private const val TAG = "ReminderExtensions"

fun Context.scheduleReminder(noteId: Long, reminder: Reminder, forceRepetition: Boolean = false) {
    val now = Date()
    if (forceRepetition || reminder.dateTime.before(now)) {
        reminder.repetition?.let {
            val nextRepetition = reminder.nextRepetition(now)!!
            Log.d(
                TAG,
                "scheduleReminder: noteId: $noteId reminderId: ${reminder.id} nextRepetition: ${nextRepetition.format()}",
            )
            scheduleReminder(noteId, reminder.id, nextRepetition)
        }
    } else {
        Log.d(
            TAG,
            "scheduleReminder: noteId: $noteId reminderId: ${reminder.id} dateTime: ${reminder.dateTime.format()}",
        )
        scheduleReminder(noteId, reminder.id, reminder.dateTime)
    }
}

fun Context.pinAndScheduleReminders(notes: List<BaseNote>) {
    notes.forEach { note ->
        note.reminders.forEach { reminder -> scheduleReminder(note.id, reminder) }
        if (note.isPinnedToStatus) {
            PinnedNotificationManager.notify(this, note)
        }
    }
}

fun Context.cancelPinAndReminders(noteId: Long, reminders: List<Reminder>) {
    reminders.forEach { reminder -> cancelReminder(noteId, reminder.id) }
    PinnedNotificationManager.cancel(this, noteId)
}

fun Context.cancelPinAndReminders(notes: List<BaseNote>) {
    notes.forEach { note -> cancelPinAndReminders(note.id, note.reminders) }
}

@SuppressLint("ScheduleExactAlarm")
private fun Context.scheduleReminder(noteId: Long, reminderId: Long, dateTime: Date) {
    val pendingIntent = createReminderAlarmIntent(noteId, reminderId)
    val alarmManager = getSystemService<AlarmManager>()
    if (canScheduleAlarms()) {
        alarmManager?.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            dateTime.time,
            pendingIntent,
        )
    }
}

fun Array<StatusBarNotification>.noneExceptFor(noteId: Long, reminderId: Long) = none {
    ReminderReceiver.isReminderNotification(it.tag) &&
        !(it.tag == ReminderReceiver.reminderNotificationTag(noteId) && it.id == reminderId.toInt())
}

fun Context.cancelReminder(noteId: Long, reminderId: Long) {
    Log.d(TAG, "cancelReminder: noteId: $noteId reminderId: $reminderId")
    val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pendingIntent = createReminderAlarmIntent(noteId, reminderId)
    alarmManager.cancel(pendingIntent)
    pendingIntent.cancel()
    cancelLegacyReminderAlarm(noteId, reminderId)
    getSystemService<NotificationManager>()?.let { manager ->
        val notificationTag = ReminderReceiver.reminderNotificationTag(noteId)
        manager.cancel(notificationTag, reminderId.toInt())
        if (manager.activeNotifications.noneExceptFor(noteId, reminderId)) {
            Log.d(TAG, "cancelReminder: cancel reminder summary notification")
            manager.cancel(ReminderReceiver.SUMMARY_ID)
        }
    }
}

/**
 * The alarm of a reminder. Its intent has an identifier of its own, part of what tells two
 * [PendingIntent]s apart: two reminders never share an alarm, whatever their ids. The request code
 * only spreads them.
 */
private fun Context.createReminderAlarmIntent(noteId: Long, reminderId: Long): PendingIntent {
    val intent = reminderAlarmIntent(noteId, reminderId)
    intent.identifier = "reminder/$noteId/$reminderId"
    return PendingIntent.getBroadcast(
        this,
        Objects.hash(noteId, reminderId),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
}

private fun Context.reminderAlarmIntent(noteId: Long, reminderId: Long) =
    Intent(this, ReminderReceiver::class.java).apply {
        putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
        putExtra(ReminderReceiver.EXTRA_NOTE_ID, noteId)
    }

/**
 * Cancels the alarm of a reminder as versions before the identifier scheduled it: no identifier,
 * the ids written one after the other as request code, shared by two reminders when they write the
 * same digits. Called when every alarm is scheduled again (after an update or a restart), and when
 * a reminder is cancelled. Nothing is cancelled when no such alarm exists.
 */
fun Context.cancelLegacyReminderAlarm(noteId: Long, reminderId: Long) {
    val requestCode = (noteId.toString() + reminderId.toString()).toIntOrNull() ?: return
    val pendingIntent =
        PendingIntent.getBroadcast(
            this,
            requestCode,
            reminderAlarmIntent(noteId, reminderId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_MUTABLE,
        ) ?: return
    getSystemService<AlarmManager>()?.cancel(pendingIntent)
    pendingIntent.cancel()
}

fun Context.canScheduleAlarms() = getSystemService<AlarmManager>()?.canScheduleExactAlarms() == true
