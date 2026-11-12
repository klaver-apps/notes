package com.klaver.notes.desktop.lock

import com.klaver.notes.desktop.AppLog
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How long the app stays open without being used before it locks. */
enum class LockDelay(val millis: Long) {
    /** As soon as the window is left (another window, minimised). */
    IMMEDIATELY(0),
    MINUTE_1(60_000),
    MINUTES_5(5 * 60_000),
    MINUTES_15(15 * 60_000),
    HOUR_1(60 * 60_000),
}

/**
 * The options of the lock of the app (Android: "Lock app with device biometric or PIN"), in the
 * section "Security" of the settings ([LockSettingsSection]).
 *
 * @property appLock the app opens and locks with the password of the session
 * @property delay how long it stays open without being used (the window left, or no key nor click)
 */
data class LockSettings(val appLock: Boolean = false, val delay: LockDelay = LockDelay.MINUTES_5)

/**
 * Where the options of the lock are kept: a small file of the data folder (`lock.properties`), read
 * at start, written off the thread of the interface. Kept apart from the other settings
 * (`settings.json`, sous-étape 14): not exported, imported nor reset with them, as Android keeps
 * its lock out of its exported settings.
 */
interface LockSettingsStore {
    val settings: StateFlow<LockSettings>

    suspend fun update(transform: (LockSettings) -> LockSettings)

    companion object {
        /** Kept in memory only (tests, captures). */
        fun inMemory(initial: LockSettings = LockSettings()): LockSettingsStore =
            object : LockSettingsStore {
                private val state = MutableStateFlow(initial)
                override val settings = state.asStateFlow()

                override suspend fun update(transform: (LockSettings) -> LockSettings) {
                    state.value = transform(state.value)
                }
            }
    }
}

/** The options of the lock in `<data folder>/lock.properties`. */
class FileLockSettingsStore(private val file: File) : LockSettingsStore {
    private val state = MutableStateFlow(read(file))
    private val mutex = Mutex()

    override val settings: StateFlow<LockSettings> = state.asStateFlow()

    override suspend fun update(transform: (LockSettings) -> LockSettings) = mutex.withLock {
        val updated = transform(state.value)
        if (updated == state.value) return@withLock
        state.value = updated
        withContext(Dispatchers.IO) {
            try {
                write(file, updated)
            } catch (e: IOException) {
                AppLog.error("Options du verrouillage non enregistrées", e)
            }
        }
    }

    companion object {
        const val FILE_NAME = "lock.properties"
        private const val APP_LOCK = "appLock"
        private const val DELAY = "delay"

        fun inDataDir(dataDir: File) = FileLockSettingsStore(File(dataDir, FILE_NAME))

        /** The options of [file]; the defaults for what is missing or can't be read. */
        fun read(file: File): LockSettings {
            if (!file.isFile) return LockSettings()
            val properties = Properties()
            try {
                file.reader().use { properties.load(it) }
            } catch (e: IOException) {
                AppLog.warning("Options du verrouillage illisibles, valeurs par défaut", e)
                return LockSettings()
            }
            val defaults = LockSettings()
            return LockSettings(
                appLock = properties.getProperty(APP_LOCK)?.toBooleanStrictOrNull() ?: false,
                delay =
                    LockDelay.entries.firstOrNull { it.name == properties.getProperty(DELAY) }
                        ?: defaults.delay,
            )
        }

        private fun write(file: File, settings: LockSettings) {
            val properties = Properties()
            properties.setProperty(APP_LOCK, settings.appLock.toString())
            properties.setProperty(DELAY, settings.delay.name)
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writer().use { properties.store(it, null) }
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
