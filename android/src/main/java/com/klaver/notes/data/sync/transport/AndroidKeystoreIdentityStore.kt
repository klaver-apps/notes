package com.klaver.notes.data.sync.transport

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.klaver.notes.shared.transport.CERTIFICATE_NAME_PREFIX
import com.klaver.notes.shared.transport.DeviceIdentity
import com.klaver.notes.shared.transport.IdentityStore
import com.klaver.notes.shared.transport.SelfSignedCertificate
import java.io.IOException
import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.security.auth.x500.X500Principal

/**
 * The identity of this phone for the synchronisation, kept by the Android Keystore: the private key
 * is created there and can't be read by anyone, not even by the app, which only asks the Keystore
 * to sign with it. It is not part of any backup: restored on another phone, Notes gets a new
 * identity and is paired again.
 */
class AndroidKeystoreIdentityStore : IdentityStore {

    @Synchronized
    override fun loadOrCreate(): DeviceIdentity {
        try {
            val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
            if (!keyStore.containsAlias(ALIAS)) create()
            val key = keyStore.getKey(ALIAS, null) as? PrivateKey
            val certificate = keyStore.getCertificate(ALIAS) as? X509Certificate
            if (key == null || certificate == null) {
                throw IOException("No identity of the device in the Keystore")
            }
            return DeviceIdentity(key, certificate)
        } catch (e: GeneralSecurityException) {
            throw IOException("Identity of the device unusable", e)
        } catch (e: ProviderException) {
            throw IOException("Identity of the device unusable", e)
        }
    }

    /** The Keystore signs the certificate of the key itself. */
    private fun create() {
        val spec =
            KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
                )
                .setAlgorithmParameterSpec(ECGenParameterSpec(SelfSignedCertificate.CURVE))
                // NONE: TLS hands over what it has already hashed
                .setDigests(
                    KeyProperties.DIGEST_NONE,
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384,
                    KeyProperties.DIGEST_SHA512,
                )
                .setCertificateSubject(X500Principal("CN=${CERTIFICATE_NAME_PREFIX}Android"))
                .setCertificateSerialNumber(BigInteger.ONE)
                .setCertificateNotBefore(Date(System.currentTimeMillis() - DAY_MILLIS))
                .setCertificateNotAfter(Date(NO_EXPIRY_MILLIS))
                .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE)
            .apply { initialize(spec) }
            .generateKeyPair()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "notes_sync_device_identity"
        const val DAY_MILLIS = 24 * 3600 * 1000L

        /** 9999-12-31T23:59:59Z, the date that means "no end" in a certificate. */
        const val NO_EXPIRY_MILLIS = 253402300799000L
    }
}
