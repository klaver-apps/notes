package com.klaver.notes.shared.transport

import java.io.IOException
import java.net.Socket
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.PublicKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509ExtendedTrustManager

/**
 * TLS between two devices: version 1.3 only, each end shows the certificate of its own key
 * ([DeviceIdentity]) and must prove it holds that key. No authority signs these certificates: which
 * key is trusted is decided here ([expected]) and, on the side that listens, right after the
 * handshake (paired devices only, or a pairing).
 */
internal object TlsChannel {
    private const val PROTOCOL = "TLSv1.3"

    /**
     * Wraps [socket], already connected, and does the handshake.
     *
     * @param expected the key the other end must have (a paired device); `null` when it can't be
     *   known before the handshake: the caller then decides what the key it gets is allowed to do
     * @param server whether this end is the one that listens
     * @return the socket to talk through, and the key the other end proved to hold
     * @throws WrongDeviceException if the other end has another key than [expected]
     */
    fun handshake(
        socket: Socket,
        identity: DeviceIdentity,
        expected: PublicKey?,
        server: Boolean,
    ): Pair<SSLSocket, PublicKey> {
        val trust = PeerKeyTrustManager(expected)
        val context =
            try {
                SSLContext.getInstance(PROTOCOL).apply {
                    init(arrayOf(OwnKeyManager(identity)), arrayOf(trust), null)
                }
            } catch (e: GeneralSecurityException) {
                throw IOException("TLS 1.3 unavailable", e)
            }
        val tls =
            context.socketFactory.createSocket(
                socket,
                socket.inetAddress.hostAddress,
                socket.port,
                true,
            ) as SSLSocket
        tls.useClientMode = !server
        if (server) tls.needClientAuth = true
        tls.enabledProtocols = arrayOf(PROTOCOL)
        try {
            tls.startHandshake()
        } catch (e: SSLException) {
            if (trust.refused) throw WrongDeviceException(e)
            throw e
        }
        val certificate =
            tls.session.peerCertificates.firstOrNull() as? X509Certificate
                ?: throw ProtocolException("No certificate from the other device")
        return tls to certificate.publicKey
    }

    /** Always shows the certificate of this device. */
    private class OwnKeyManager(private val identity: DeviceIdentity) : X509ExtendedKeyManager() {
        override fun getClientAliases(keyType: String?, issuers: Array<out Principal>?) =
            arrayOf(ALIAS)

        override fun chooseClientAlias(
            keyType: Array<out String>?,
            issuers: Array<out Principal>?,
            socket: Socket?,
        ) = ALIAS

        override fun getServerAliases(keyType: String?, issuers: Array<out Principal>?) =
            arrayOf(ALIAS)

        override fun chooseServerAlias(
            keyType: String?,
            issuers: Array<out Principal>?,
            socket: Socket?,
        ) = ALIAS

        override fun chooseEngineClientAlias(
            keyType: Array<out String>?,
            issuers: Array<out Principal>?,
            engine: SSLEngine?,
        ) = ALIAS

        override fun chooseEngineServerAlias(
            keyType: String?,
            issuers: Array<out Principal>?,
            engine: SSLEngine?,
        ) = ALIAS

        override fun getCertificateChain(alias: String?): Array<X509Certificate> =
            arrayOf(identity.certificate)

        override fun getPrivateKey(alias: String?): PrivateKey = identity.privateKey

        private companion object {
            const val ALIAS = "notes-sync"
        }
    }

    /**
     * Accepts the certificate of a device for its key alone: the expected key when there is one,
     * else any key of the right kind (the caller decides). Names, dates and signers of the
     * certificate mean nothing here. That the other end holds the private key is proved by the TLS
     * handshake itself.
     */
    private class PeerKeyTrustManager(private val expected: PublicKey?) :
        X509ExtendedTrustManager() {
        @Volatile
        var refused = false
            private set

        private fun check(chain: Array<out X509Certificate>?) {
            val key =
                chain?.firstOrNull()?.publicKey
                    ?: throw CertificateException("No certificate from the other device")
            if (key.algorithm != SelfSignedCertificate.KEY_ALGORITHM) {
                throw CertificateException("Key of the other device: ${key.algorithm}")
            }
            if (expected != null && !MessageDigest.isEqual(expected.encoded, key.encoded)) {
                refused = true
                throw CertificateException("Not the key of the paired device")
            }
        }

        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
            check(chain)

        override fun checkClientTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?,
        ) = check(chain)

        override fun checkClientTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?,
        ) = check(chain)

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) =
            check(chain)

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            socket: Socket?,
        ) = check(chain)

        override fun checkServerTrusted(
            chain: Array<out X509Certificate>?,
            authType: String?,
            engine: SSLEngine?,
        ) = check(chain)

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }
}

/** The device reached is not the paired one: another device answers at this address. */
class WrongDeviceException(cause: Throwable? = null) :
    IOException("The device reached is not the paired one", cause)

/** The other device closed the channel after its first message, see [refusal]. */
class RefusedException(val refusal: Refusal) : IOException("Refused by the other device: $refusal")
