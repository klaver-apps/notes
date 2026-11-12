package com.klaver.notes.desktop.reminders

import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.StoredNote
import com.klaver.notes.desktop.integration.DesktopNotification
import com.klaver.notes.desktop.integration.DesktopNotifier
import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteRepetition
import com.klaver.notes.shared.reminder.ReminderTimes
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine

/**
 * A reminder of a note, as the alarms follow it: by its date and its repetition rather than by its
 * number, which a merge can change (sous-étape 04).
 */
data class ReminderKey(val noteId: String, val dateTime: Long, val repetition: NoteRepetition?)

/** Where the alarms keep until when they have looked at the reminders (`reminders.properties`). */
interface ReminderWatch {
    /** Until when (milliseconds) every reminder due was notified; `null` before the first time. */
    val watchedUntil: Long?

    fun save(watchedUntil: Long)

    companion object {
        fun inMemory(initial: Long? = null) =
            object : ReminderWatch {
                override var watchedUntil: Long? = initial
                    private set

                override fun save(watchedUntil: Long) {
                    this.watchedUntil = watchedUntil
                }
            }
    }
}

/**
 * [ReminderWatch] in the file `reminders.properties` of the data folder: one date, nothing of the
 * notes.
 */
class FileReminderWatch(private val file: File) : ReminderWatch {
    override var watchedUntil: Long? = read()
        private set

    private fun read(): Long? {
        if (!file.isFile) return null
        return try {
            val properties = Properties()
            file.reader().use { properties.load(it) }
            properties.getProperty(WATCHED_UNTIL)?.toLongOrNull()
        } catch (e: IOException) {
            AppLog.warning("Suivi des rappels illisible, repris de maintenant", e)
            null
        }
    }

    override fun save(watchedUntil: Long) {
        this.watchedUntil = watchedUntil
        try {
            val temporary = File(file.parentFile, "${file.name}.tmp")
            temporary.writeText("$WATCHED_UNTIL=$watchedUntil\n")
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (e: IOException) {
            AppLog.warning("Suivi des rappels non enregistré", e)
        }
    }

    companion object {
        const val FILE_NAME = "reminders.properties"
        private const val WATCHED_UNTIL = "watchedUntil"

        fun inDataDir(dataDir: File) = FileReminderWatch(File(dataDir, FILE_NAME))
    }
}

/** A notification to show: the note, and the occurrence of its reminder that is due. */
data class DueReminder(val key: ReminderKey, val note: Note, val occurrence: Long)

/**
 * The notifications of the reminders on the desktop (sous-étape 17), with or without the window:
 * the computer notifies, as the phone does, each reminder of the notes of the folder Notes when it
 * is due, by the notifications of the desktop.
 *
 * Policy with the phone (both devices hold the same reminders, the synchronisation brings them):
 * - each device notifies its own (the user is at one or the other), which the settings of the PC
 *   can turn off ([ReminderSettings.Notifications]);
 * - the computer notifies an occurrence once, when it becomes due while the app runs; one missed
 *   while the app was not running (stopped, computer asleep) is notified when it starts again, if
 *   it is not older than [CATCH_UP_MILLIS], once a reminder (the last occurrence), saying that it
 *   is late;
 * - a reminder already past when the computer learns of it (received from the phone, restored,
 *   imported, edited) is not notified: the device that had it did, as Android does not notify a
 *   reminder set in the past;
 * - a notification goes away when its reminder is deleted, or its note leaves the folder Notes.
 *
 * Hidden notes notify without anything of them (the text of [texts]), as on Android.
 */
class ReminderAlarms(
    private val notifier: DesktopNotifier,
    private val watch: ReminderWatch,
    private val texts: suspend (DueReminder, late: Boolean) -> DesktopNotification,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> TimeZone = TimeZone::getDefault,
    /** A click on a notification: the note to open (any thread). */
    private val onOpen: (noteId: String) -> Unit = {},
) {
    /** The notifications shown, by reminder (the last occurrence of a repeated one). */
    private val shown = ConcurrentHashMap<ReminderKey, Int>()

    /** The last occurrence notified of each reminder: never twice, even when others are retried. */
    private val notified = HashMap<ReminderKey, Long>()
    private var lastSaved = 0L
    @Volatile private var lastChecked: Long? = null

    init {
        notifier.onAction = { id, _ -> noteOf(id)?.let(onOpen) }
        notifier.onClosed = { id -> shown.values.remove(id) }
    }

    private fun noteOf(id: Int): String? = shown.entries.firstOrNull { it.value == id }?.key?.noteId

    /** The notifications shown now (for the commands of the trials). */
    val shownCount: Int
        get() = shown.size

    /** When the next reminder is due, as of the last look; `null` if none is. */
    @Volatile
    var nextDue: Long? = null
        private set

    /** Takes away every notification the app shows (trials). */
    fun closeAll() {
        shown.keys.toList().forEach { key -> shown.remove(key)?.let(notifier::close) }
    }

    /**
     * Follows the reminders of [notes] (the notes of the folder Notes with reminders,
     * `notesWithAlarms`) until cancelled; notifies only while [enabled].
     */
    suspend fun run(notes: Flow<List<StoredNote>>, enabled: Flow<Boolean>) {
        combine(notes, enabled) { list, on -> list to on }
            .collectLatest { (list, on) ->
                while (true) {
                    val next = check(list, on)
                    val now = clock()
                    val wait = ((next ?: Long.MAX_VALUE) - now).coerceIn(0, MAX_SLEEP_MILLIS)
                    // At most a minute: the clock of the system may jump (sleep, change of time)
                    delay(wait)
                }
            }
    }

    /**
     * Notifies what is due among the reminders of [notes] since the last time (or since the app
     * stopped), takes away the notifications whose reminder is gone, and returns when the next
     * reminder is due (`null`: none).
     */
    suspend fun check(notes: List<StoredNote>, enabled: Boolean): Long? {
        val now = clock()
        val zone = zone()
        val watched = watch.watchedUntil
        var until = now
        if (watched == null) {
            // The first time: nothing before now is the computer's to notify
            save(now, force = true)
        } else {
            val from = maxOf(watched, now - CATCH_UP_MILLIS)
            val due =
                if (enabled && now > from) {
                    dueReminders(notes, from, now, zone).filter {
                        (notified[it.key] ?: Long.MIN_VALUE) < it.occurrence
                    }
                } else emptyList()
            // A notification the desktop could not show (no server, a server that doesn't answer)
            // is tried again at the next look, late, as long as it is within the catch-up
            due.forEach {
                if (!notify(it, late = it.occurrence < now - LATE_MILLIS)) {
                    until = minOf(until, it.occurrence - 1)
                }
            }
            save(until, force = due.isNotEmpty())
        }
        lastChecked = until
        closeGone(notes)
        return notes
            .filter { it.note.folder == NoteFolder.NOTES }
            .mapNotNull { ReminderTimes.nextOf(it.note.reminders, now, zone) }
            .minOrNull()
            .also { nextDue = it }
    }

    /** Shows the notification of [due]; `false` if the desktop could not show it. */
    private suspend fun notify(due: DueReminder, late: Boolean): Boolean {
        val notification = texts(due, late)
        val previous = shown[due.key] ?: 0
        val id = notifier.show(notification, replaces = previous) ?: return false
        shown[due.key] = id
        notified[due.key] = due.occurrence
        AppLog.info("Rappel notifié (notification $id)" + if (late) ", en retard" else "")
        return true
    }

    /** Takes away the notifications of the reminders deleted, and of the notes moved or deleted. */
    private fun closeGone(notes: List<StoredNote>) {
        if (shown.isEmpty()) return
        val present =
            notes
                .filter { it.note.folder == NoteFolder.NOTES }
                .flatMapTo(HashSet()) { stored ->
                    stored.note.reminders.map { ReminderKey(stored.id, it.dateTime, it.repetition) }
                }
        shown.keys
            .filter { it !in present }
            .forEach { key -> shown.remove(key)?.let(notifier::close) }
    }

    private fun save(now: Long, force: Boolean) {
        if (force || now - lastSaved >= SAVE_PERIOD_MILLIS || now < lastSaved) {
            watch.save(now)
            lastSaved = now
        }
    }

    /**
     * Keeps the date until which the reminders were looked at (the app stops): what becomes due
     * after it is notified at the next start.
     */
    fun stop() {
        lastChecked?.let(watch::save)
    }

    companion object {
        /** A reminder missed while the app was not running is notified if not older than this. */
        const val CATCH_UP_MILLIS = 24 * 60 * 60 * 1000L

        /** A notification later than this after its time says it is late. */
        const val LATE_MILLIS = 60 * 1000L

        /** The longest wait between two looks at the reminders. */
        const val MAX_SLEEP_MILLIS = 60 * 1000L

        /** How often the date of the last look is written while nothing is notified. */
        const val SAVE_PERIOD_MILLIS = 10 * 60 * 1000L

        /**
         * The reminders of [notes] (folder Notes) that have an occurrence in ]`from`, `to`]: the
         * last one of each.
         */
        fun dueReminders(
            notes: List<StoredNote>,
            from: Long,
            to: Long,
            zone: TimeZone = TimeZone.getDefault(),
        ): List<DueReminder> =
            notes
                .filter { it.note.folder == NoteFolder.NOTES }
                .flatMap { stored ->
                    stored.note.reminders.mapNotNull { reminder ->
                        // The last occurrence at or before 'to'
                        val occurrence =
                            ReminderTimes.last(reminder, to + 1, zone) ?: return@mapNotNull null
                        if (occurrence <= from) return@mapNotNull null
                        DueReminder(
                            ReminderKey(stored.id, reminder.dateTime, reminder.repetition),
                            stored.note,
                            occurrence,
                        )
                    }
                }
                .sortedBy { it.occurrence }
    }
}
