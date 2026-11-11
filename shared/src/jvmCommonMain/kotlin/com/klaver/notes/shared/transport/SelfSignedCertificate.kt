package com.klaver.notes.shared.transport

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The key pair and the certificate of a device. The certificate is only the envelope TLS needs to
 * carry the public key: it is signed by its own key, nobody else vouches for it, and the devices
 * trust the **key** they saw when they were paired ([PairedDevice.publicKey]), never the name or
 * the dates written in the certificate.
 *
 * Neither the JDK nor Android can write a certificate with their public API, hence the few lines of
 * DER below (X.509 version 3, no extension, ECDSA with SHA-256). The signature itself is made by
 * the platform ([Signature]), and the result is read back by the platform before it is used.
 */
object SelfSignedCertificate {
    /** NIST P-256, the curve every TLS 1.3 stack has (and the Android Keystore too). */
    const val CURVE = "secp256r1"
    const val KEY_ALGORITHM = "EC"
    const val SIGNATURE_ALGORITHM = "SHA256withECDSA"

    fun generateKeyPair(): KeyPair =
        KeyPairGenerator.getInstance(KEY_ALGORITHM)
            .apply { initialize(ECGenParameterSpec(CURVE), SecureRandom()) }
            .generateKeyPair()

    /**
     * A certificate of [keyPair] signed by itself, named [commonName], without an end of validity
     * (the date RFC 5280 gives for it).
     */
    fun generate(
        keyPair: KeyPair,
        commonName: String,
        now: Instant = Instant.now(),
    ): X509Certificate {
        val algorithm = sequence(oid(OID_ECDSA_WITH_SHA256))
        val name =
            sequence(
                set(
                    sequence(
                        oid(OID_COMMON_NAME),
                        tagged(TAG_UTF8_STRING, commonName.toByteArray()),
                    )
                )
            )
        val serial = BigInteger(SERIAL_BITS, SecureRandom()).add(BigInteger.ONE)
        val toBeSigned =
            sequence(
                // [0] EXPLICIT version: 2 is "version 3"
                tagged(TAG_CONTEXT_0, integer(BigInteger.valueOf(VERSION_3))),
                integer(serial),
                algorithm,
                name,
                sequence(time(now.minusSeconds(SECONDS_BEFORE)), time(NO_EXPIRY)),
                name,
                // Already the DER of SubjectPublicKeyInfo
                keyPair.public.encoded,
            )
        val signature =
            Signature.getInstance(SIGNATURE_ALGORITHM).run {
                initSign(keyPair.private)
                update(toBeSigned)
                sign()
            }
        // BIT STRING: a first byte for the count of unused bits
        val certificate =
            sequence(toBeSigned, algorithm, tagged(TAG_BIT_STRING, byteArrayOf(0) + signature))
        return parse(certificate).also { it.verify(keyPair.public) }
    }

    fun parse(der: ByteArray): X509Certificate =
        CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(der))
            as X509Certificate

    private const val SERIAL_BITS = 120
    private const val VERSION_3 = 2L
    private const val FIRST_YEAR_OF_GENERALIZED_TIME = 2050
    private const val SECONDS_BEFORE = 24 * 3600L
    private val NO_EXPIRY: Instant = Instant.parse("9999-12-31T23:59:59Z")

    private const val TAG_INTEGER = 0x02
    private const val TAG_BIT_STRING = 0x03
    private const val TAG_OID = 0x06
    private const val TAG_UTF8_STRING = 0x0C
    private const val TAG_UTC_TIME = 0x17
    private const val TAG_GENERALIZED_TIME = 0x18
    private const val TAG_SEQUENCE = 0x30
    private const val TAG_SET = 0x31
    private const val TAG_CONTEXT_0 = 0xA0

    /** 1.2.840.10045.4.3.2 */
    private val OID_ECDSA_WITH_SHA256 =
        byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 0x04, 0x03, 0x02)

    /** 2.5.4.3 */
    private val OID_COMMON_NAME = byteArrayOf(0x55, 0x04, 0x03)

    private val UTC_TIME = DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'").withZone(ZoneOffset.UTC)
    private val GENERALIZED_TIME =
        DateTimeFormatter.ofPattern("yyyyMMddHHmmss'Z'").withZone(ZoneOffset.UTC)

    private fun tagged(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(content.size + MAX_HEADER)
        out.write(tag)
        val length = content.size
        if (length < SHORT_LENGTH_LIMIT) {
            out.write(length)
        } else {
            val bytes =
                BigInteger.valueOf(length.toLong()).toByteArray().dropWhile { it == 0.toByte() }
            out.write(SHORT_LENGTH_LIMIT or bytes.size)
            out.write(bytes.toByteArray())
        }
        out.write(content)
        return out.toByteArray()
    }

    private const val SHORT_LENGTH_LIMIT = 0x80
    private const val MAX_HEADER = 6

    private fun sequence(vararg parts: ByteArray) = tagged(TAG_SEQUENCE, concat(parts))

    private fun set(vararg parts: ByteArray) = tagged(TAG_SET, concat(parts))

    private fun oid(encoded: ByteArray) = tagged(TAG_OID, encoded)

    /** [BigInteger.toByteArray] is already the two's complement DER wants. */
    private fun integer(value: BigInteger) = tagged(TAG_INTEGER, value.toByteArray())

    /** Dates before 2050 are written with two digits for the year, the others with four. */
    private fun time(instant: Instant): ByteArray =
        if (instant.atZone(ZoneOffset.UTC).year < FIRST_YEAR_OF_GENERALIZED_TIME) {
            tagged(TAG_UTC_TIME, UTC_TIME.format(instant).toByteArray(Charsets.US_ASCII))
        } else {
            tagged(
                TAG_GENERALIZED_TIME,
                GENERALIZED_TIME.format(instant).toByteArray(Charsets.US_ASCII),
            )
        }

    private fun concat(parts: Array<out ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach(out::write)
        return out.toByteArray()
    }
}
