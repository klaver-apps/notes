package com.klaver.notes.utils

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.dao.moveBaseNotes
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.NoteViewMode
import com.klaver.notes.data.model.Reminder
import com.klaver.notes.data.model.Repetition
import com.klaver.notes.data.model.RepetitionTimeUnit
import com.klaver.notes.data.model.Type
import com.klaver.notes.data.model.nextRepetition
import com.klaver.notes.presentation.activity.note.reminders.ReminderReceiver
import com.klaver.notes.presentation.activity.note.reminders.RemindersActivity
import com.klaver.notes.presentation.viewmodel.edit.NoteModel
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.util.Date
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Fuzzing of the alarms of the reminders: random reminders (past or future, repeated or not) added,
 * changed and removed as the editor does, notes moved to the bin and back, alarms of a previous
 * version, and restarts of the phone or updates of the app ([ReminderReceiver] scheduling every
 * alarm again, possibly twice). Every active reminder has exactly one alarm, at its next time, no
 * removed reminder has one, and no alarm of a previous version is left after a restart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class ReminderRescheduleFuzzTest {

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences
    private lateinit var database: NotesDatabase

    private val alarmManager
        get() = application.getSystemService(AlarmManager::class.java)

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        application = ApplicationProvider.getApplicationContext()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        NotesDatabase.clearInstance()
        database =
            Room.inMemoryDatabaseBuilder(application, NotesDatabase::class.java)
                .allowMainThreadQueries()
                .build()
                .also { NotesDatabase.postInstance(it) }
    }

    @After
    fun tearDown() {
        NotesDatabase.clearInstance()
        NotesPreferences.clearInstance()
    }

    private val dao
        get() = database.getBaseNoteDao()

    private fun note() =
        BaseNote(
            0,
            Type.NOTE,
            Folder.NOTES,
            BaseNote.COLOR_DEFAULT,
            "Title",
            false,
            1L,
            1L,
            listOf(),
            "Body",
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            listOf(),
            NoteViewMode.EDIT,
            false,
        )

    /** A restart of the phone: ReminderReceiver schedules every alarm again. */
    private fun restart() {
        val method =
            ReminderReceiver::class
                .java
                .getDeclaredMethod(
                    "rescheduleAlarms",
                    Context::class.java,
                    Continuation::class.java,
                )
                .apply { isAccessible = true }
        runBlocking {
            suspendCoroutine<Any?> { continuation ->
                val result = method.invoke(ReminderReceiver(), application, continuation)
                if (result !== COROUTINE_SUSPENDED) continuation.resume(result)
            }
        }
    }

    /** An alarm of a version before the identifiers, as it scheduled it. */
    private fun scheduleLegacyAlarm(noteId: Long, reminderId: Long) {
        val requestCode = (noteId.toString() + reminderId.toString()).toIntOrNull() ?: return
        val legacy =
            PendingIntent.getBroadcast(
                application,
                requestCode,
                Intent(application, ReminderReceiver::class.java)
                    .putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
                    .putExtra(ReminderReceiver.EXTRA_NOTE_ID, noteId),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 3_600_000,
            legacy,
        )
    }

    private fun randomReminder(random: Random): Reminder {
        val now = System.currentTimeMillis()
        val hour = 3_600_000L
        val dateTime =
            if (random.nextBoolean()) now + random.nextLong(hour, 60 * 24 * hour)
            else now - random.nextLong(hour, 400 * 24 * hour)
        val repetition =
            when (random.nextInt(3)) {
                0 -> null
                1 -> Repetition(1 + random.nextInt(3), RepetitionTimeUnit.DAYS)
                else ->
                    Repetition(
                        1 + random.nextInt(4),
                        listOf(RepetitionTimeUnit.HOURS, RepetitionTimeUnit.WEEKS).random(random),
                    )
            }
        return Reminder(RemindersActivity.NEW_REMINDER_ID, Date(dateTime), repetition)
    }

    private suspend fun modelOf(id: Long) =
        NoteModel(application, preferences).apply { setState(id) }

    private data class Alarm(val identifier: String?, val triggerAt: Long)

    private fun alarms() =
        shadowOf(alarmManager).scheduledAlarms.map {
            Alarm(shadowOf(it.operation).savedIntent.identifier, it.triggerAtMs)
        }

    /** The expected time of the alarm of [reminder], null if it has none. */
    private fun expectedTrigger(reminder: Reminder): Long? {
        val now = Date()
        return when {
            reminder.dateTime.after(now) -> reminder.dateTime.time
            reminder.repetition != null -> reminder.nextRepetition(now)!!.time
            else -> null
        }
    }

    private fun check(context: String, afterRestart: Boolean) {
        val alarms = alarms()
        val notes = runBlocking { dao.getAll() }
        val reminders = notes.flatMap { note ->
            note.reminders.map { "reminder/${note.id}/${it.id}" to it }
        }
        val known = reminders.map { it.first }.toSet()
        val failures = buildList {
            if (afterRestart) {
                alarms
                    .filter { it.identifier == null }
                    .takeIf { it.isNotEmpty() }
                    ?.let { add("alarms of a previous version left: ${it.size}") }
            }
            alarms
                .filter { it.identifier != null && it.identifier !in known }
                .forEach { add("alarm of a removed reminder: ${it.identifier}") }
            alarms
                .groupBy { it.identifier }
                .filter { it.key != null && it.value.size > 1 }
                .forEach { add("${it.value.size} alarms for ${it.key}") }
            notes
                .filter { it.folder == Folder.NOTES }
                .forEach { note ->
                    note.reminders.forEach { reminder ->
                        val identifier = "reminder/${note.id}/${reminder.id}"
                        val expected = expectedTrigger(reminder)
                        val actual = alarms.filter { it.identifier == identifier }
                        if (expected == null) return@forEach
                        if (actual.isEmpty()) add("no alarm for $identifier")
                        else if (
                            // Repeated: the next time, computed a few ms apart
                            Math.abs(actual.first().triggerAt - expected) > 60_000
                        ) {
                            add(
                                "alarm of $identifier at ${Date(actual.first().triggerAt)} instead of ${Date(expected)}"
                            )
                        }
                    }
                }
        }
        if (failures.isNotEmpty()) fail("$context\n${failures.joinToString("\n")}")
    }

    @Test
    fun `every active reminder has one alarm at its time, before and after restarts`() {
        var operations = 0
        var restarts = 0
        for (seed in 0 until 40) {
            val random = Random(seed)
            database.clearAllTables()
            shadowOf(alarmManager).scheduledAlarms.toList().forEach {
                it.operation?.let { operation -> alarmManager.cancel(operation) }
            }
            val ids = List(1 + random.nextInt(4)) { runBlocking { dao.insert(note()) } }
            val history = mutableListOf<String>()
            repeat(25) {
                val id = ids.random(random)
                val note = runBlocking { dao.get(id)!! }
                var afterRestart = false
                when (random.nextInt(9)) {
                    0,
                    1,
                    2 -> {
                        val reminder = randomReminder(random)
                        history += "add $reminder to $id"
                        runBlocking { modelOf(id).addReminder(reminder) }
                    }
                    3 ->
                        note.reminders.randomOrNull(random)?.let { reminder ->
                            history += "remove ${reminder.id} of $id"
                            runBlocking { modelOf(id).removeReminder(reminder) }
                        }
                    4 ->
                        note.reminders.randomOrNull(random)?.let { reminder ->
                            val updated = randomReminder(random).copy(id = reminder.id)
                            history += "update ${reminder.id} of $id to $updated"
                            runBlocking { modelOf(id).updateReminder(updated) }
                        }
                    5 -> {
                        val folder =
                            if (note.folder == Folder.NOTES) Folder.DELETED else Folder.NOTES
                        history += "move $id to $folder"
                        runBlocking { application.moveBaseNotes(dao, longArrayOf(id), folder) }
                    }
                    6 ->
                        note.reminders.randomOrNull(random)?.let { reminder ->
                            history += "legacy alarm of ${reminder.id} of $id"
                            scheduleLegacyAlarm(id, reminder.id)
                        }
                    else -> {
                        history += "restart"
                        restart()
                        if (random.nextBoolean()) restart()
                        afterRestart = true
                        restarts++
                    }
                }
                operations++
                check("seed $seed: ${history.joinToString(", ")}", afterRestart)
            }
        }
        println("Reminders: $operations operations, $restarts restarts")
        assertTrue(restarts > 100)
    }

    @Test
    fun `restarting twice keeps one alarm per reminder`() {
        val random = Random(42)
        val ids = List(20) { runBlocking { dao.insert(note()) } }
        ids.forEach { id ->
            repeat(1 + random.nextInt(12)) {
                runBlocking { modelOf(id).addReminder(randomReminder(random)) }
            }
        }
        val count = alarms().size
        assertTrue(count > 20)

        repeat(3) { restart() }

        assertEquals(count, alarms().size)
        check("restarted three times", afterRestart = true)
    }
}
