package com.klaver.notes.presentation.activity

import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.klaver.notes.NotesApplication
import com.klaver.notes.R
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.test.UiTestBase
import com.klaver.notes.test.byId
import com.klaver.notes.test.initFakeBiometric
import com.klaver.notes.test.waitUntilSucceeds
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith

@LargeTest
@RunWith(AndroidJUnit4::class)
@FixMethodOrder
class LockedActivityTest : UiTestBase() {

    @Test
    fun unencryptedLockState_doesNotCrashWithNullIvOnResume() {
        initFakeBiometric()
        preferences.biometricLock.save(BiometricLock.ENABLED)
        preferences.biometricLockEncryptsDb.save(false)
        preferences.iv.save(null)

        val application = context.applicationContext as NotesApplication
        application.locked.value = true

        val scenario = ActivityScenario.launch(MainActivity::class.java)

        waitUntilSucceeds { R.id.MainListView.byId().check(matches(isDisplayed())) }

        scenario.close()
    }
}
