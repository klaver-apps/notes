package com.klaver.notes.desktop.settings

import com.klaver.notes.desktop.ardoise.ArdoiseAccent
import com.klaver.notes.desktop.ardoise.ArdoiseThemeMode
import com.klaver.notes.desktop.data.NoteSortBy
import com.klaver.notes.desktop.data.SortDirection
import com.klaver.notes.desktop.main.NotesView
import com.klaver.notes.shared.model.NoteType
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The settings of the app PC: kept in `settings.json` of the data folder, defaults of Notes Android
 * (grid on the PC), the keys and the format of Android for export and import.
 */
class SettingsStoreTest {
    private val dir: File = Files.createTempDirectory("notes-settings-test").toFile()

    @After fun cleanUp() = check(dir.deleteRecursively())

    @Test
    fun withoutFileEverySettingHasItsDefault() {
        val settings = SettingsStore.inDataDir(dir)
        assertEquals(ArdoiseThemeMode.System, settings[AppSettings.ThemeMode])
        assertEquals(ArdoiseAccent.Mint, settings[AppSettings.Accent])
        assertEquals("", settings[AppSettings.Language])
        assertEquals(NotesView.GRID, settings[AppSettings.View])
        assertEquals(NoteSortBy.CREATION_DATE, settings[AppSettings.SortBy])
        assertEquals(SortDirection.DESC, settings[AppSettings.SortDirection])
        assertEquals(NoteType.NOTE, settings[AppSettings.OverviewTab])
        assertEquals(emptySet<String>(), settings[AppSettings.LabelsHiddenInNavigation])
        assertFalse(File(dir, SettingsStore.FILE_NAME).exists())
        settings.close()
    }

    @Test
    fun aValueSetIsWrittenAndReadAgain() = runBlocking {
        val settings = SettingsStore.inDataDir(dir)
        settings.set(AppSettings.ThemeMode, ArdoiseThemeMode.Dark)
        settings.edit {
            put(AppSettings.View, NotesView.LIST)
            put(AppSettings.LabelsHiddenInNavigation, setOf("Travail", "Idées"))
        }
        // At once in memory, in the background on the disk
        assertEquals(ArdoiseThemeMode.Dark, settings[AppSettings.ThemeMode])
        settings.flush()
        val json = Json.parseToJsonElement(File(dir, SettingsStore.FILE_NAME).readText()).jsonObject
        assertEquals(JsonPrimitive(1), json["themeMode"])
        assertEquals(JsonPrimitive("list"), json["view"])
        assertEquals(
            JsonArray(listOf(JsonPrimitive("Idées"), JsonPrimitive("Travail"))),
            json["labelsHiddenInNavigation"],
        )
        // Only what was set
        assertNull(json["accentChoice"])
        settings.close()

        val again = SettingsStore.inDataDir(dir)
        assertEquals(ArdoiseThemeMode.Dark, again[AppSettings.ThemeMode])
        assertEquals(NotesView.LIST, again[AppSettings.View])
        assertEquals(setOf("Travail", "Idées"), again[AppSettings.LabelsHiddenInNavigation])
        again.close()
    }

    @Test
    fun aFileThatCantBeReadGivesTheDefaultsAndIsNotDeleted() {
        val file = File(dir, SettingsStore.FILE_NAME)
        file.writeText("{ pas du json")
        val settings = SettingsStore.inDataDir(dir)
        assertEquals(NotesView.GRID, settings[AppSettings.View])
        assertTrue(file.exists())
        settings.close()
        assertEquals("{ pas du json", file.readText())
    }

    @Test
    fun aValueOfTheWrongTypeIsItsDefault() {
        File(dir, SettingsStore.FILE_NAME)
            .writeText(
                """{"themeMode": "dark", "view": 3, "accentChoice": 42, "notesSorting": "autoSortByTitle"}"""
            )
        val settings = SettingsStore.inDataDir(dir)
        assertEquals(ArdoiseThemeMode.System, settings[AppSettings.ThemeMode])
        assertEquals(NotesView.GRID, settings[AppSettings.View])
        assertEquals(ArdoiseAccent.Mint, settings[AppSettings.Accent])
        assertEquals(NoteSortBy.TITLE, settings[AppSettings.SortBy])
        settings.close()
    }

    /** The settings exported by Notes Android (`NotesPreferences.toJsonString`). */
    @Test
    fun theSettingsExportedByAndroidAreImported() {
        val android =
            """
            {
                "themeMode": 1,
                "accentChoice": 3,
                "view": "list",
                "notesSorting": "autoSortByModifiedDate",
                "notesSortingDirection": "ASC",
                "overviewTab": "LIST",
                "hiddenOverviewTab": "LIST",
                "labelsHiddenInNavigation": ["Maison/Jardin"],
                "autoBackup": "content://com.android.externalstorage.documents/tree/primary%3ABackups",
                "backupOnSave": true,
                "preferencesSchemaId": 4,
                "widget:12": 5
            }
            """
        val settings = SettingsStore.inMemory()
        assertTrue(settings.import(android, AppSettings.all))
        assertEquals(ArdoiseThemeMode.Dark, settings[AppSettings.ThemeMode])
        assertEquals(ArdoiseAccent.Lavender, settings[AppSettings.Accent])
        assertEquals(NotesView.LIST, settings[AppSettings.View])
        assertEquals(NoteSortBy.MODIFIED_DATE, settings[AppSettings.SortBy])
        assertEquals(SortDirection.ASC, settings[AppSettings.SortDirection])
        assertEquals(NoteType.LIST, settings[AppSettings.OverviewTab])
        assertEquals(NoteType.LIST, settings[AppSettings.HiddenOverviewTab])
        assertEquals(setOf("Maison/Jardin"), settings[AppSettings.LabelsHiddenInNavigation])
        // What the PC doesn't know is not kept (the folder of the backups of the phone…)
        assertEquals(
            AppSettings.all.map { it.name }.toSet() - "desktopLanguage",
            settings.values.value.keys,
        )
    }

    @Test
    fun theAccentOfTheWallpaperIsTheDefaultAccentOfThePc() {
        val settings = SettingsStore.inMemory(AppSettings.Accent to ArdoiseAccent.Coral)
        assertTrue(settings.import("""{"accentChoice": 0}""", AppSettings.all))
        assertEquals(ArdoiseAccent.Mint, settings[AppSettings.Accent])
    }

    @Test
    fun anImportThatIsNotSettingsChangesNothing() {
        val settings = SettingsStore.inMemory(AppSettings.View to NotesView.LIST)
        listOf("", "pas du json", "[1, 2]", """{"autre": 1}""", """{"view": "mosaic"}""").forEach {
            assertFalse(it, settings.import(it, AppSettings.all))
        }
        assertEquals(NotesView.LIST, settings[AppSettings.View])
        // A value that can't be read is left out, the others are imported
        assertTrue(settings.import("""{"view": "mosaic", "themeMode": 2}""", AppSettings.all))
        assertEquals(NotesView.LIST, settings[AppSettings.View])
        assertEquals(ArdoiseThemeMode.Light, settings[AppSettings.ThemeMode])
    }

    @Test
    fun theExportIsReadByAndroidAndByThePc() {
        val settings =
            SettingsStore.inMemory(
                AppSettings.ThemeMode to ArdoiseThemeMode.Light,
                AppSettings.SortBy to NoteSortBy.COLOR,
                AppSettings.Language to "fr",
            )
        val text = settings.export(AppSettings.all)
        val json = Json.parseToJsonElement(text).jsonObject
        // Every value, the defaults included, under the keys and in the format of Android
        assertEquals(JsonPrimitive(2), json["themeMode"])
        assertEquals(JsonPrimitive(1), json["accentChoice"])
        assertEquals(JsonPrimitive("grid"), json["view"])
        assertEquals(JsonPrimitive("autoSortByColor"), json["notesSorting"])
        assertEquals(JsonPrimitive("DESC"), json["notesSortingDirection"])
        assertEquals(JsonPrimitive("NOTE"), json["overviewTab"])
        assertEquals(JsonArray(emptyList()), json["labelsHiddenInNavigation"])
        assertEquals(JsonPrimitive("fr"), json["desktopLanguage"])

        val other = SettingsStore.inMemory()
        assertTrue(other.import(text, AppSettings.all))
        AppSettings.all.forEach { key -> assertEquals(key.name, settings[key], other[key]) }
    }

    @Test
    fun resetPutsBackTheDefaultsOfTheKeysGiven() {
        val other = stringSetting("desktopOther", "a")
        val settings =
            SettingsStore.inMemory(
                AppSettings.View to NotesView.LIST,
                AppSettings.Language to "de",
                other to "b",
            )
        settings.reset(AppSettings.all)
        assertEquals(NotesView.GRID, settings[AppSettings.View])
        assertEquals("", settings[AppSettings.Language])
        assertEquals("b", settings[other])
    }

    @Test
    fun theFlowOfASettingFollowsItsChanges() = runBlocking {
        val settings = SettingsStore.inMemory()
        val seen =
            async(start = CoroutineStart.UNDISPATCHED) {
                settings.flow(AppSettings.View).take(2).toList()
            }
        // Another setting: nothing for this one
        settings.set(AppSettings.Language, "fr")
        settings.set(AppSettings.View, NotesView.LIST)
        assertEquals(listOf(NotesView.GRID, NotesView.LIST), seen.await())
    }
}
