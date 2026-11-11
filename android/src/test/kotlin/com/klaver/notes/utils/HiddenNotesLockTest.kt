package com.klaver.notes.utils

import androidx.fragment.app.FragmentActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.klaver.notes.R
import com.klaver.notes.test.FakeBiometricAuthenticator
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.security.HiddenNotes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/**
 * The lock of the hidden notes: unlocked with the screen lock of the phone, locked again when the
 * app goes to the background, except while the prompt of the system is displayed (asking for the
 * PIN, it can stop the screens of the app).
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE, sdk = [36])
class HiddenNotesLockTest {

    /** Keeps the prompt open until [answer] is called, as the prompt of the system does. */
    private class PendingAuthenticator : FakeBiometricAuthenticator() {
        var answer: ((Boolean) -> Unit)? = null

        override fun authenticateUser(
            activity: FragmentActivity,
            titleResId: Int,
            onSuccess: () -> Unit,
            onCancel: () -> Unit,
        ) {
            answer = { success -> if (success) onSuccess() else onCancel() }
        }
    }

    private val activity
        get() = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()

    @Before
    fun setUp() {
        HiddenNotes.lock()
    }

    @After
    fun tearDown() {
        AuthenticatorProvider.reset()
        HiddenNotes.lock()
    }

    @Test
    fun `unlocked with the screen lock, locked again in the background`() {
        AuthenticatorProvider.instance = FakeBiometricAuthenticator()
        var unlocked = 0
        HiddenNotes.unlock(activity, R.string.unlock_hidden_notes, onUnlocked = { unlocked++ })
        assertFalse(HiddenNotes.locked.value)

        // Already unlocked: not asked again
        HiddenNotes.unlock(activity, R.string.unlock_hidden_notes, onUnlocked = { unlocked++ })
        assertEquals(2, unlocked)

        HiddenNotes.onAppInBackground()
        assertTrue(HiddenNotes.locked.value)
    }

    @Test
    fun `not unlocked without the screen lock`() {
        AuthenticatorProvider.instance =
            FakeBiometricAuthenticator().apply { shouldSucceed = false }
        var cancelled = false
        HiddenNotes.unlock(
            activity,
            R.string.unlock_hidden_notes,
            onUnlocked = { error("unlocked") },
            onCancelled = { cancelled = true },
        )
        assertTrue(cancelled)
        assertTrue(HiddenNotes.locked.value)
    }

    @Test
    fun `the prompt of the system does not lock them again`() {
        val authenticator = PendingAuthenticator()
        AuthenticatorProvider.instance = authenticator
        HiddenNotes.unlock(activity, R.string.unlock_hidden_notes, onUnlocked = {})

        // The screen of the PIN stops the screens of the app
        HiddenNotes.onAppInBackground()
        authenticator.answer!!(true)
        assertFalse(HiddenNotes.locked.value)

        // Then the app really goes to the background
        HiddenNotes.onAppInBackground()
        assertTrue(HiddenNotes.locked.value)
    }
}
