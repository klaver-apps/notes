package com.klaver.notes.utils

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.presentation.activity.note.reminders.ReminderReceiver
import java.util.Date
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/** The alarms of the reminders: one per reminder of each note, whatever their ids. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class ReminderAlarmFuzzTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alarmManager
        get() = context.getSystemService(AlarmManager::class.java)

    @Before
    fun setUp() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    private fun reminder(id: Long) =
        Reminder(id, Date(System.currentTimeMillis() + 3_600_000), null)

    @Test
    fun `reminders of different notes have their own alarm`() {
        context.scheduleReminder(1, reminder(10))
        context.scheduleReminder(11, reminder(0))

        assertEquals(2, shadowOf(alarmManager).scheduledAlarms.size)
    }

    @Test
    fun `reminders of notes with long ids have their own alarm`() {
        context.scheduleReminder(12_345_678_901, reminder(0))
        context.scheduleReminder(12_345_678_901, reminder(1))

        assertEquals(2, shadowOf(alarmManager).scheduledAlarms.size)
        context.cancelReminder(12_345_678_901, 0)
        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)
    }

    @Test
    fun `an alarm scheduled by a previous version is cancelled`() {
        // As versions before the identifier scheduled it
        val legacy =
            PendingIntent.getBroadcast(
                context,
                110,
                Intent(context, ReminderReceiver::class.java)
                    .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, 10L)
                    .putExtra(ReminderReceiver.EXTRA_NOTE_ID, 1L),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 3_600_000,
            legacy,
        )
        context.scheduleReminder(1, reminder(10))
        assertEquals(2, shadowOf(alarmManager).scheduledAlarms.size)

        context.cancelLegacyReminderAlarm(1, 10)

        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)
        assertEquals(
            "reminder/1/10",
            shadowOf(shadowOf(alarmManager).scheduledAlarms.single().operation)
                .savedIntent
                .identifier,
        )
    }

    @Test
    fun `every reminder of small notes has its own alarm`() {
        // Below 10 reminders per note and 10 notes: the ids written one after the other differ
        val random = Random(3)
        val reminders =
            (1L..9L).flatMap { noteId -> (0L until random.nextLong(1, 10)).map { noteId to it } }
        reminders.forEach { (noteId, id) -> context.scheduleReminder(noteId, reminder(id)) }

        assertEquals(reminders.size, shadowOf(alarmManager).scheduledAlarms.size)
    }
}
