package com.klaver.notes.utils.security

import android.content.Context
import androidx.fragment.app.FragmentActivity
import javax.crypto.Cipher

interface BiometricAuthenticator {

    fun authenticate(
        activity: FragmentActivity,
        cipherIv: ByteArray? = null,
        isForDecrypt: Boolean = false,
        onSuccess: (Cipher?) -> Unit,
        onError: (String) -> Unit,
    )

    /**
     * Asks the user to confirm their identity with the screen lock of the phone, without any
     * encryption (hidden notes): biometrics, or the PIN, pattern or password of the phone when it
     * has no biometrics. A failed attempt lets the user try again: [onCancel] is called only once
     * the prompt is closed without success.
     */
    fun authenticateUser(
        activity: FragmentActivity,
        titleResId: Int,
        onSuccess: () -> Unit,
        onCancel: () -> Unit,
    )

    fun canAuthenticateWithBiometrics(context: Context): Int
}
