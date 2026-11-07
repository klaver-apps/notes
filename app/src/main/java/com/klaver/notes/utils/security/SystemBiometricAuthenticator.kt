package com.klaver.notes.utils.security

import android.content.Context
import androidx.fragment.app.FragmentActivity
import com.klaver.notes.R
import javax.crypto.Cipher

class SystemBiometricAuthenticator(
    private val titleResId: Int = R.string.unlock_biometric,
    private val descriptionResId: Int? = null,
) : BiometricAuthenticator {

    override fun authenticate(
        activity: FragmentActivity,
        cipherIv: ByteArray?,
        isForDecrypt: Boolean,
        onSuccess: (Cipher?) -> Unit,
        onError: (String) -> Unit,
    ) {
        showBiometricOrPinPrompt(
            isForDecrypt = isForDecrypt,
            context = activity,
            titleResId = titleResId,
            descriptionResId = descriptionResId,
            cipherIv = cipherIv,
            onSuccess = onSuccess,
            onFailure = { errorCode -> onError(errorCode?.toString() ?: "Authentication failed") },
        )
    }

    override fun authenticateUser(
        activity: FragmentActivity,
        titleResId: Int,
        onSuccess: () -> Unit,
        onCancel: () -> Unit,
    ) {
        showScreenLockPrompt(activity, titleResId, onSuccess, onCancel)
    }

    override fun canAuthenticateWithBiometrics(context: Context): Int {
        val biometricManager = androidx.biometric.BiometricManager.from(context)
        val authenticators =
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        return biometricManager.canAuthenticate(authenticators)
    }
}
