package com.klaver.notes.test

import android.content.Context
import android.hardware.biometrics.BiometricManager
import androidx.fragment.app.FragmentActivity
import com.klaver.notes.utils.security.BiometricAuthenticator
import javax.crypto.Cipher

open class FakeBiometricAuthenticator : BiometricAuthenticator {
    var cipher: Cipher? = null
    var shouldSucceed: Boolean = true

    override fun authenticate(
        activity: FragmentActivity,
        cipherIv: ByteArray?,
        isForDecrypt: Boolean,
        onSuccess: (Cipher?) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (shouldSucceed) {
            onSuccess(cipher)
        } else {
            onError("Authentication failed")
        }
    }

    override fun authenticateUser(
        activity: FragmentActivity,
        titleResId: Int,
        onSuccess: () -> Unit,
        onCancel: () -> Unit,
    ) {
        if (shouldSucceed) onSuccess() else onCancel()
    }

    override fun canAuthenticateWithBiometrics(context: Context) =
        BiometricManager.BIOMETRIC_SUCCESS
}
