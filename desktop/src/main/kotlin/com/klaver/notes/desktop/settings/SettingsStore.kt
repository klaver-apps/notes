package com.klaver.notes.desktop.settings

import com.klaver.notes.desktop.AppLog
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

/**
 * A setting of the app: its name in the file (the key of Notes Android when the setting is the
 * same, so that the settings exported by one app are imported by the other), its default value, and
 * how it is written in JSON.
 *
 * The settings of the app are declared in [AppSettings]; a sous-étape that needs its own (backups,
 * start with the session) declares them in its own file, with the functions below, and lists them
 * in its [SettingsSection.keys] (export, import, reset).
 */
class SettingKey<T>(
    val name: String,
    val default: T,
    private val decode: (JsonElement) -> T?,
    private val encode: (T) -> JsonElement,
) {
    /** The value written in [json], or [default] when it is missing or can't be read. */
    fun read(json: JsonObject): T = json[name]?.let(::decodeOrNull) ?: default

    /** [element] read as a value of this setting, `null` if it is not one. */
    fun decodeOrNull(element: JsonElement): T? =
        try {
            decode(element)
        } catch (_: IllegalArgumentException) {
            null
        }

    fun toJson(value: T): JsonElement = encode(value)

    override fun toString() = "SettingKey($name)"
}

fun booleanSetting(name: String, default: Boolean) =
    SettingKey(
        name,
        default,
        { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.booleanOrNull },
        ::JsonPrimitive,
    )

fun intSetting(name: String, default: Int, range: IntRange = Int.MIN_VALUE..Int.MAX_VALUE) =
    SettingKey(
        name,
        default,
        {
            (it as? JsonPrimitive)
                ?.takeIf { p -> !p.isString }
                ?.intOrNull
                ?.takeIf { v -> v in range }
        },
        ::JsonPrimitive,
    )

fun longSetting(name: String, default: Long) =
    SettingKey(
        name,
        default,
        { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.longOrNull },
        ::JsonPrimitive,
    )

fun stringSetting(name: String, default: String) =
    SettingKey(
        name,
        default,
        { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull },
        ::JsonPrimitive,
    )

/** A set of texts (Android: `StringSetPreference`), a JSON array. */
fun stringSetSetting(name: String, default: Set<String> = emptySet()) =
    SettingKey(
        name,
        default,
        { element ->
            (element as? JsonArray)
                ?.map {
                    (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content
                        ?: throw IllegalArgumentException("Pas un texte : $it")
                }
                ?.toSet()
        },
        { value -> JsonArray(value.sorted().map(::JsonPrimitive)) },
    )

/** A list of texts in their order, a JSON array (proper to the PC). */
fun stringListSetting(name: String, default: List<String> = emptyList()) =
    SettingKey(
        name,
        default,
        { element ->
            (element as? JsonArray)?.map {
                (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content
                    ?: throw IllegalArgumentException("Pas un texte : $it")
            }
        },
        { value -> JsonArray(value.map(::JsonPrimitive)) },
    )

/** A choice among [values], written as the text each one is given (the one of Android). */
fun <T> choiceSetting(name: String, default: T, values: Map<T, String>) =
    SettingKey(
        name,
        default,
        { element ->
            val text = (element as? JsonPrimitive)?.takeIf { it.isString }?.content
            values.entries.firstOrNull { it.value == text }?.key
        },
        { value -> JsonPrimitive(values.getValue(value)) },
    )

/** A choice among [values], written as the number each one is given (the one of Android). */
fun <T> numberChoiceSetting(name: String, default: T, values: Map<T, Int>) =
    SettingKey(
        name,
        default,
        { element ->
            val number = (element as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            values.entries.firstOrNull { it.value == number }?.key
        },
        { value -> JsonPrimitive(values.getValue(value)) },
    )

/**
 * The settings of the app, kept in `<data folder>/settings.json` (a JSON object, keys of
 * [SettingKey.name]): read once when the app starts, changed at once in memory ([set], from the
 * thread of the interface) and written to the file off it, the last state each time. Observable:
 * [values], [flow], [state].
 *
 * Only the values set are written: a setting never changed follows its default. The options of the
 * lock (sous-étape 13) are not here (`lock.properties`), as Android keeps its lock out of the
 * exported settings.
 */
class SettingsStore private constructor(private val file: File?, initial: JsonObject) {
    private val state = MutableStateFlow(initial)
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    @Volatile private var written: JsonObject = initial

    /** Every value set, by name. */
    val values: StateFlow<JsonObject> = state.asStateFlow()

    operator fun <T> get(key: SettingKey<T>): T = key.read(state.value)

    fun <T> flow(key: SettingKey<T>): Flow<T> = state.map { key.read(it) }.distinctUntilChanged()

    /** The value of [key], kept up to date in [scope]. */
    fun <T> state(key: SettingKey<T>, scope: CoroutineScope): StateFlow<T> =
        flow(key).stateIn(scope, SharingStarted.Eagerly, get(key))

    /** Sets [key] to [value]; the file is written in the background. */
    fun <T> set(key: SettingKey<T>, value: T) = edit { put(key, value) }

    /** Several values at once (one write). */
    fun edit(block: Editor.() -> Unit) {
        state.update { current -> Editor(current.toMutableMap()).apply(block).build() }
        scheduleWrite()
    }

    /** Back to the defaults for [keys] (Android: "Reset settings"). */
    fun reset(keys: Collection<SettingKey<*>>) = edit { keys.forEach { remove(it) } }

    /**
     * The settings of [keys] as a JSON text for "Export settings…": every value, the defaults
     * included, under the keys of Android (the file can be imported on the phone too).
     */
    fun export(keys: Collection<SettingKey<*>>): String {
        val current = state.value
        val json = JsonObject(keys.associate { it.name to it.currentJson(current) })
        return PRETTY_JSON.encodeToString(JsonObject.serializer(), json)
    }

    private fun <T> SettingKey<T>.currentJson(json: JsonObject): JsonElement = toJson(read(json))

    /**
     * Imports the settings of [text] (exported by this app or by Notes Android) for [keys]: those
     * it has and that can be read; the others keep their value. `false` if [text] is not a JSON
     * object with at least one of them: nothing changes then.
     */
    fun import(text: String, keys: Collection<SettingKey<*>>): Boolean {
        val json =
            try {
                Json.parseToJsonElement(text) as? JsonObject
            } catch (_: SerializationException) {
                null
            } ?: return false
        val known = keys.filter { key -> json[key.name]?.let(key::decodeOrNull) != null }
        if (known.isEmpty()) return false
        edit { known.forEach { putJson(it, json.getValue(it.name)) } }
        return true
    }

    /** Waits until the last change is written to the file (tests, end of the app). */
    suspend fun flush() {
        writeScope.launch { writeLatest() }.join()
    }

    /** Writes what is left, then stops (end of the app). */
    fun close() {
        runBlocking { withTimeoutOrNull(CLOSE_TIMEOUT_MILLIS) { flush() } }
        writeScope.cancel()
    }

    private fun scheduleWrite() {
        if (file == null) return
        writeScope.launch { writeLatest() }
    }

    private suspend fun writeLatest() = writeLock.withLock {
        val file = file ?: return@withLock
        val snapshot = state.value
        if (snapshot == written) return@withLock
        try {
            write(file, snapshot)
            written = snapshot
        } catch (e: IOException) {
            AppLog.error("Réglages non enregistrés", e)
        }
    }

    /** Changes the values of a [SettingsStore] ([edit]). */
    class Editor internal constructor(private val values: MutableMap<String, JsonElement>) {
        fun <T> put(key: SettingKey<T>, value: T) {
            values[key.name] = key.toJson(value)
        }

        fun remove(key: SettingKey<*>) {
            values.remove(key.name)
        }

        internal fun putJson(key: SettingKey<*>, element: JsonElement) {
            values[key.name] = element
        }

        internal fun build() = JsonObject(values)
    }

    companion object {
        const val FILE_NAME = "settings.json"
        private const val CLOSE_TIMEOUT_MILLIS = 5_000L
        private val PRETTY_JSON = Json { prettyPrint = true }

        /** The settings of the data folder [dataDir], read now. */
        fun inDataDir(dataDir: File): SettingsStore {
            val file = File(dataDir, FILE_NAME)
            return SettingsStore(file, read(file))
        }

        /** Kept in memory only (tests, captures). */
        fun inMemory(initial: JsonObject = JsonObject(emptyMap())) = SettingsStore(null, initial)

        /** Kept in memory with [values] set (tests). */
        fun inMemory(vararg values: Pair<SettingKey<*>, Any?>): SettingsStore =
            inMemory().apply {
                @Suppress("UNCHECKED_CAST")
                edit { values.forEach { (key, value) -> put(key as SettingKey<Any?>, value) } }
            }

        /** The values of [file]; none (the defaults) if it is missing or can't be read. */
        fun read(file: File): JsonObject {
            if (!file.isFile) return JsonObject(emptyMap())
            return try {
                Json.parseToJsonElement(file.readText()).jsonObject
            } catch (e: IOException) {
                AppLog.warning("Réglages illisibles, valeurs par défaut", e)
                JsonObject(emptyMap())
            } catch (e: SerializationException) {
                AppLog.warning("Réglages illisibles, valeurs par défaut", e)
                JsonObject(emptyMap())
            } catch (e: IllegalArgumentException) {
                AppLog.warning("Réglages illisibles, valeurs par défaut", e)
                JsonObject(emptyMap())
            }
        }

        private fun write(file: File, values: JsonObject) {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(PRETTY_JSON.encodeToString(JsonObject.serializer(), values) + "\n")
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
