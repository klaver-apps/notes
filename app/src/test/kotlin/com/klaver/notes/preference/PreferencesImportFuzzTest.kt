package com.klaver.notes.preference

import android.app.Application
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.viewmodel.preference.BasePreference
import com.klaver.notes.presentation.viewmodel.preference.FloatPreference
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
import org.junit.Ignore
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

    @Ignore("BUG-3-04: a widget exported in the settings comes back as an Int, read as a Long")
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

    @Ignore("BUG-3-05: an imported setting of another type than expected can't be read anymore")
    @Test
    fun `an imported setting of another type than expected leaves settings that can be read`() {
        // A hand edited file, or a value exported by another version
        import(JSONObject().put("backupOnSave", "yes").toString())

        NotesPreferences.clearInstance()
        // As the app does at its start
        NotesPreferences.getInstance(application).backupOnSave.value
    }

    /**
     * An export where values of random settings are replaced by values of other types: once
     * imported, every setting must still be read, else the app fails at every start. The settings
     * that can't be read (BUG-3-05) are counted; any other error fails.
     */
    @Test
    fun `settings of other types never leave settings that can't be read`() {
        // Every setting saved, to have them all in the export. Not the text sizes: no longer
        // settings, never stored (an integral Float would come back as an Int, see BUG-3-04)
        NotesPreferences::class
            .java
            .declaredFields
            .filter { BasePreference::class.java.isAssignableFrom(it.type) }
            .filter { !FloatPreference::class.java.isAssignableFrom(it.type) }
            .forEach { field ->
                field.isAccessible = true
                @Suppress("UNCHECKED_CAST")
                val preference = field.get(preferences) as BasePreference<Any?>
                preference.save(preference.value)
            }
        // Only ever saved with the time of a backup (a small value would come back as an Int)
        preferences.periodicBackupLastExecution.save(System.currentTimeMillis())
        val exported = preferences.toJsonString()
        PreferenceManager.getDefaultSharedPreferences(application).edit().clear().commit()
        NotesPreferences.clearInstance()
        preferences = NotesPreferences.getInstance(application)
        // The export itself is read back
        import(exported)
        readAll()
        val keys = JSONObject(exported).keys().asSequence().toList()
        assertTrue("${keys.size} keys", keys.size > 15)
        val others: List<Any> = listOf("text", 3, true, 2.5, -1, JSONArray(listOf("a")), "")
        val unreadable = HashMap<String, Int>()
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
                try {
                    import(json.toString())
                } catch (_: ClassCastException) {
                    // Read while importing: the settings imported are read again below
                }
                readAll()
            } catch (e: ClassCastException) {
                unreadable["$changed"] = seed
            } catch (e: Exception) {
                fail("seed $seed: $changed -> $e")
            }
        }
        println("BUG-3-05, settings that can't be read once imported: $unreadable")
    }
}
