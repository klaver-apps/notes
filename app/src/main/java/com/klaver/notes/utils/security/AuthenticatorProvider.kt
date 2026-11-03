package com.klaver.notes.utils.security

object AuthenticatorProvider {
    var instance: BiometricAuthenticator = SystemBiometricAuthenticator()

    fun reset() {
        instance = SystemBiometricAuthenticator()
    }
}
