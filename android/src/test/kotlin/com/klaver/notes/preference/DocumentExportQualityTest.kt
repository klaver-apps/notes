package com.klaver.notes.preference

import android.app.Application
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.klaver.notes.presentation.activity.main.fragment.settings.qualityChoice
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.test.FakeAndroidKeyStore
import org.assertj.core.api.Assertions.assertThat
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The quality of the export of a document by default (sous-étape 15, D31, design M8 A): Balanced,
 * kept under the key the PC reads too, exported with the settings, told with its use and the weight
 * of a page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [36])
class DocumentExportQualityTest {

    private lateinit var application: Application
    private lateinit var sharedPreferences: SharedPreferences

    @Before
    fun setUp() {
        FakeAndroidKeyStore.setup
        application = ApplicationProvider.getApplicationContext()
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(application)
        sharedPreferences.edit(commit = true) { clear() }
        NotesPreferences.clearInstance()
    }

    @After
    fun tearDown() {
        sharedPreferences.edit(commit = true) { clear() }
        NotesPreferences.clearInstance()
    }

    @Test
    fun balancedByDefault() {
        val quality = NotesPreferences.getInstance(application).documentExportQuality
        assertThat(quality.value).isEqualTo(DocumentExportQuality.BALANCED)
        assertThat(quality.value.scanQuality).isEqualTo(ScanQuality.BALANCED)
    }

    @Test
    fun keptUnderTheKeyThePcReadsAndExportedWithTheSettings() {
        val preferences = NotesPreferences.getInstance(application)
        preferences.documentExportQuality.save(DocumentExportQuality.HIGH)

        assertThat(sharedPreferences.getString("documentExportQuality", null)).isEqualTo("high")
        assertThat(JSONObject(preferences.toJsonString()).getString("documentExportQuality"))
            .isEqualTo("high")
        NotesPreferences.clearInstance()
        assertThat(NotesPreferences.getInstance(application).documentExportQuality.value)
            .isEqualTo(DocumentExportQuality.HIGH)

        // A value the app doesn't know (a setting of a later version): the default
        sharedPreferences.edit(commit = true) { putString("documentExportQuality", "ultra") }
        NotesPreferences.clearInstance()
        assertThat(NotesPreferences.getInstance(application).documentExportQuality.value)
            .isEqualTo(DocumentExportQuality.BALANCED)
    }

    @Test
    fun eachChoiceTellsItsUseAndTheWeightOfAPage() {
        assertThat(DocumentExportQuality.entries.map { it.scanQuality })
            .containsExactly(ScanQuality.LOW, ScanQuality.BALANCED, ScanQuality.HIGH)
        assertThat(DocumentExportQuality.entries.map { it.bytesPerPage }).isSorted()
        val choice = qualityChoice(application, DocumentExportQuality.LOW).toString()
        assertThat(choice).startsWith("Low\nLight, for e-mail · ≈ ").endsWith(" a page")
    }
}
