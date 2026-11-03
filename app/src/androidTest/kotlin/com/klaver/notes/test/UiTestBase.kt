package com.klaver.notes.test

import android.Manifest
import android.content.ContextWrapper
import android.os.Build
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.EMPTY_PATH
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup
import org.hamcrest.Matchers.allOf
import org.junit.Before
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

abstract class UiTestBase : KoinComponent {

    val context
        get() = ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext)

    val database: NotesDatabase
        get() = NotesDatabase.getDatabase(context).value!!

    val preferences: NotesPreferences
        get() = get()

    val toolbarBackButton: ViewInteraction
        get() =
            onDisplayView(
                childAtPosition(
                    allOf(
                        withId(R.id.Toolbar),
                        childAtPosition(withId(R.id.main_content_layout), 0),
                    ),
                    0,
                )
            )

    @Before
    fun setup() {
        val packageName = context.packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
            uiAutomation.grantRuntimePermission(
                packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            // Allows your app to set exact alarms without forcing the user to Settings
            device.executeShellCommand("appops set $packageName SCHEDULE_EXACT_ALARM allow")
        }
        preferences.backupsFolder.save(EMPTY_PATH)
        preferences.periodicBackups.save(PeriodicBackup(0, 0))
        preferences.backupOnSave.save(false)
    }
}
