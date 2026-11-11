package com.klaver.notes.utils.security

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import javax.crypto.Cipher

fun showBiometricOrPinPrompt(
    isForDecrypt: Boolean,
    context: FragmentActivity,
    titleResId: Int,
    descriptionResId: Int? = null,
    cipherIv: ByteArray? = null,
    onSuccess: (cipher: Cipher?) -> Unit,
    onFailure: (errorCode: Int?) -> Unit,
) {
    val promptInfo =
        BiometricPrompt.PromptInfo.Builder()
            .apply {
                setTitle(context.getString(titleResId))
                descriptionResId?.let { setDescription(context.getString(descriptionResId)) }
                setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            }
            .build()
    val preferences = NotesPreferences.getInstance(context)
    val cipher =
        if (isForDecrypt) {
            if (preferences.biometricLockEncryptsDb.value && cipherIv != null) {
                getInitializedCipherForDecryption(iv = cipherIv)
            } else {
                null
            }
        } else {
            getInitializedCipherForEncryption()
        }
    val authCallback =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess.invoke(result.cryptoObject?.cipher)
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onFailure.invoke(null)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onFailure.invoke(errorCode)
            }
        }
    val prompt = BiometricPrompt(context, ContextCompat.getMainExecutor(context), authCallback)
    if (cipher != null) {
        prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
    } else {
        prompt.authenticate(promptInfo)
    }
}

/**
 * Prompt of the system that asks for the screen lock of the phone, as the phone itself does:
 * biometrics if the phone has some, else its PIN, pattern or password. No encryption. A finger not
 * recognized lets the user try again, [onCancel] is called once the prompt is closed without
 * success (cancelled, too many attempts).
 */
fun showScreenLockPrompt(
    activity: FragmentActivity,
    titleResId: Int,
    onSuccess: () -> Unit,
    onCancel: () -> Unit,
) {
    val promptInfo =
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(titleResId))
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
    val callback =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onCancel()
            }
        }
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        .authenticate(promptInfo)
}
