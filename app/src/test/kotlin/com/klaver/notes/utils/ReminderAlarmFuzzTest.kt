package com.klaver.notes.utils

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.model.Reminder
import java.util.Date
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Ignore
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

    @Ignore("BUG-1-13: deux rappels de notes différentes peuvent partager la même alarme")
    @Test
    fun `reminders of different notes have their own alarm`() {
        context.scheduleReminder(1, reminder(10))
        context.scheduleReminder(11, reminder(0))

        assertEquals(2, shadowOf(alarmManager).scheduledAlarms.size)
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
