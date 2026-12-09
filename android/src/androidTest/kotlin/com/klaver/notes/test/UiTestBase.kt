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
import org.junit.BeforeClass
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/**
 * The base of the tests that drive the screens of the app over its own data (database, settings):
 * they encrypt the database, enable the lock, add and delete notes. They only run where the data of
 * the app is cleared before each test, `connectedDebugAndroidTest` (the orchestrator with
 * `clearPackageData`, `android/build.gradle.kts`): run alone by `am instrument`, one of them
 * encrypted the database of the phone and enabled its lock (21). See
 * `docs/agent/android-tests-instrumentes.md`.
 */
abstract class UiTestBase : KoinComponent {

    companion object {
        /**
         * Refuses to run outside of `connectedDebugAndroidTest`: before any rule of the test (an
         * activity launched) and any `@Before`, so that nothing of the app is opened on data that
         * is not cleared. The orchestrator gives the test its own arguments, `clearPackageData`
         * among them, and `orchestratorService` (A7 of the final review).
         */
        @JvmStatic
        @BeforeClass
        fun onlyOnClearedData() {
            val arguments = InstrumentationRegistry.getArguments()
            check(
                arguments.getString("clearPackageData") == "true" &&
                    arguments.getString("orchestratorService") != null
            ) {
                "UiTestBase changes the data of the app: run it with connectedDebugAndroidTest " +
                    "(data cleared before each test), never alone by am instrument"
            }
        }
    }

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
