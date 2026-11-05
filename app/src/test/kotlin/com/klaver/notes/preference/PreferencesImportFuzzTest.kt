package com.klaver.notes.preference

import android.app.Application
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.BasePreference
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.test.FakeAndroidKeyStore
import java.io.File
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Settings exported (Réglages › Exporter) then imported: every value comes back with its type, and
 * a file with values of another type than expected (hand edited, older version) never leaves the
 * app with settings it can't read.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36], shadows = [ShadowContextImplMedia::class])
class PreferencesImportFuzzTest {

    private lateinit var application: Application
    private lateinit var preferences: NotesPreferences

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        PreferenceManager.getDefaultSharedPreferences(application).edit().clear().commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
    }

    @After
    fun tearDown() {
        NotesPreferences.clearInstance()
    }

    private fun import(json: String): Boolean {
        val file = File(application.cacheDir, "preferences.json").apply { writeText(json) }
        return preferences.import(application, file.toUri())
    }

    /** Every setting of a new instance, read as the app reads them at its start. */
    private fun readAll(): Map<String, Any?> {
        NotesPreferences.clearInstance()
        val fresh = NotesPreferences.getInstance(application)
        return NotesPreferences::class
            .java
            .declaredFields
            .filter { BasePreference::class.java.isAssignableFrom(it.type) }
            .associate { field ->
                field.isAccessible = true
                field.name to (field.get(fresh) as BasePreference<*>).getFreshValue()
            }
    }

    // BUG-3-04

    @Test
    fun `the note of a widget comes back after an export and an import of the settings`() {
        preferences.updateWidget(12, 5L, Type.LIST)
        val exported = preferences.toJsonString()

        import(exported)

        NotesPreferences.clearInstance()
        val imported = NotesPreferences.getInstance(application)
        // As WidgetProvider.onUpdate when the launcher updates the widget
        assertEquals(5L, imported.getWidgetData(12))
        assertEquals(listOf(12 to 5L), imported.getUpdatableWidgets())
    }

    @Test
    fun `settings exported then imported come back`() {
        preferences.backupOnSave.save(true)
        preferences.maxLabels.save(7)
        preferences.backupPassword.save("secret")
        val before = readAll()
        val exported = preferences.toJsonString()
        PreferenceManager.getDefaultSharedPreferences(application).edit().clear().commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)

        assertTrue(import(exported))

        val after = readAll()
        // Not exported: the keys, the lock and the storage stay those of the device
        val notExported =
            setOf(
                "biometricLock",
                "biometricLockEncryptsDb",
                "iv",
                "databaseEncryptionKey",
                "dataInPublicFolder",
                "fallbackDatabaseEncryptionKey",
                "backupPassword",
            )
        before
            .filterKeys { it !in notExported }
            .forEach { (name, value) -> assertEquals(name, value, after[name]) }
    }

    // BUG-3-05

    @Test
    fun `an imported setting of another type than expected leaves settings that can be read`() {
        // A hand edited file, or a value exported by another version
        import(JSONObject().put("backupOnSave", "yes").toString())

        NotesPreferences.clearInstance()
        // As the app does at its start
        NotesPreferences.getInstance(application).backupOnSave.value
    }

    /** A setting stored with another type by an older version: read as its default value. */
    @Test
    fun `a setting already stored with another type is read as its default value`() {
        PreferenceManager.getDefaultSharedPreferences(application)
            .edit()
            .putString("backupOnSave", "yes")
            .putString("maxLabelsInNavigation", "7")
            .putInt("autoBackup", 3)
            .putBoolean("autoBackupPeriodDays", true)
            .putString("preferencesSchemaId", "4")
            .putInt("widget:3", 9)
            .putInt("widgetNoteType:3", 1)
            .commit()
        NotesPreferences.clearInstance()

        val read = NotesPreferences.getInstance(application)

        assertEquals(false, read.backupOnSave.value)
        assertEquals(5, read.maxLabels.value)
        assertEquals(read.backupsFolder.defaultValue, read.backupsFolder.value)
        assertEquals(1, read.periodicBackups.value.periodInDays)
        assertEquals(9L, read.getWidgetData(3))
        assertEquals(null, read.getWidgetNoteType(3))
        readAll()
    }

    @Test
    fun `values of the JSON are converted to the type of their setting`() {
        import(
            JSONObject()
                .put("preferencesSchemaId", 4)
                .put("textSizeNoteEditor", 18)
                .put("periodicBackupLastExecution", 12)
                .put("maxLabelsInNavigation", 9.0)
                .put("autoBackupPeriodDays", 2.5)
                .put("labelsHiddenInNavigation", JSONArray(listOf("a", "b")))
                .put("backupOnSave", "true")
                .toString()
        )

        val all = PreferenceManager.getDefaultSharedPreferences(application).all
        assertEquals(18f, all["textSizeNoteEditor"])
        assertEquals(12L, all["periodicBackupLastExecution"])
        assertEquals(9, all["maxLabelsInNavigation"])
        assertEquals(null, all["autoBackupPeriodDays"])
        assertEquals(setOf("a", "b"), all["labelsHiddenInNavigation"])
        assertEquals(null, all["backupOnSave"])
    }

    /** The import knows the type of every setting stored by the app. */
    @Test
    fun `every preference has its stored type`() {
        val fields =
            NotesPreferences::class
                .java
                .declaredFields
                .filter { BasePreference::class.java.isAssignableFrom(it.type) }
                .map { field ->
                    field.isAccessible = true
                    field.get(preferences) as BasePreference<*>
                }
        assertTrue(fields.size > 20)
        assertEquals(fields.toSet(), preferences.allPreferences.toSet())
    }

    /**
     * An export where values of random settings are replaced by values of other types: once
     * imported, every setting must still be read, else the app fails at every start (BUG-3-05). Any
     * error fails.
     */
    @Test
    fun `settings of other types never leave settings that can't be read`() {
        // Every setting saved, to have them all in the export
        NotesPreferences::class
            .java
            .declaredFields
            .filter { BasePreference::class.java.isAssignableFrom(it.type) }
            .forEach { field ->
                field.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                val preference = field.get(preferences) as BasePreference<Any?>
                preference.save(preference.value)
            }
        // A small Long and an integral Float come back with their type (BUG-3-04)
        preferences.periodicBackupLastExecution.save(12L)
        preferences.textSizeOverview.save(16f)
        preferences.updateWidget(4, 2L, Type.NOTE)
        val before = PreferenceManager.getDefaultSharedPreferences(application).all
        val exported = preferences.toJsonString()
        PreferenceManager.getDefaultSharedPreferences(application).edit().clear().commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        // The export itself is read back, every value with its type
        import(exported)
        readAll()
        val after = PreferenceManager.getDefaultSharedPreferences(application).all
        listOf("periodicBackupLastExecution", "textSizeOverview", "widget:4").forEach {
            assertEquals(it, before[it], after[it])
        }
        val keys = JSONObject(exported).keys().asSequence().toList()
        assertTrue("${keys.size} keys", keys.size > 15)
        val others: List<Any> = listOf("text", 3, true, 2.5, -1, JSONArray(listOf("a")), "")
        for (seed in 0 until 60) {
            val random = Random(seed)
            val json = JSONObject(exported)
            val changed =
                keys.shuffled(random).take(1 + random.nextInt(3)).associateWith {
                    others.random(random)
                }
            changed.forEach { (key, value) -> json.put(key, value) }
            PreferenceManager.getDefaultSharedPreferences(application).edit().clear().commit()
            NotesPreferences.clearInstance()
            preferences = NotesPreferences.getInstance(application)
            try {
                import(json.toString())
                readAll()
                NotesPreferences.clearInstance()
                NotesPreferences.getInstance(application).getUpdatableWidgets()
            } catch (e: Exception) {
                fail("seed $seed: $changed -> $e")
            }
        }
    }
}
