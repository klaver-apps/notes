package com.klaver.notes.scancore

import java.io.ByteArrayOutputStream

/**
 * [bytes] without what the image says of itself beyond its pixels, for an image that leaves the app
 * (a page in a PDF, the JPEG of a page, "Save the image…"; P8 of 21c, `archive/document-scanning`):
 * the place, the camera and the date of a photo, the application that made it. The files kept by
 * the app are never changed: only what goes out.
 * - **JPEG**: keeps the frame, its tables and its scans, JFIF (`APP0`), the ICC profile (`APP2`
 *   `ICC_PROFILE`: its colours) and Adobe's colour transform (`APP14`); drops EXIF and XMP
 *   (`APP1`), every other application segment (multi-picture `APP2`, Photoshop's IPTC `APP13`…),
 *   the comments, and whatever follows the image (another image, a trailer).
 * - **PNG**: drops the texts (`tEXt`, `zTXt`, `iTXt`, XMP included), `eXIf` and `tIME`.
 * - **WebP** (21c.8 of 21e): keeps the chunks of the image (`VP8X`, `VP8 `, `VP8L`, `ALPH`, `ANIM`,
 *   `ANMF`) and its ICC profile (`ICCP`); drops `EXIF`, `XMP ` and any other chunk, whatever
 *   follows the image, and the flags of `VP8X` that announced EXIF and XMP.
 * - Anything else (another format, a file that can't be read to its end): as it is.
 *
 * An image without any of this is given back as it is (the same array).
 */
fun imageWithoutMetadata(bytes: ByteArray): ByteArray {
    val stripped =
        when {
            isJpeg(bytes) -> jpegWithoutMetadata(bytes)
            isPng(bytes) -> pngWithoutMetadata(bytes)
            isWebp(bytes) -> webpWithoutMetadata(bytes)
            else -> null
        }
    // Nothing removed (only removals happen): the same array, not a copy
    return if (stripped == null || stripped.size == bytes.size) bytes else stripped
}

private fun isWebp(bytes: ByteArray) =
    bytes.size >= 12 &&
        String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF" &&
        String(bytes, 8, 4, Charsets.ISO_8859_1) == "WEBP"

private fun isJpeg(bytes: ByteArray) =
    bytes.size >= 4 && byte(bytes, 0) == 0xFF && byte(bytes, 1) == 0xD8

private val PNG_SIGNATURE = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)

private fun isPng(bytes: ByteArray) =
    bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE)

private fun byte(bytes: ByteArray, at: Int) = bytes[at].toInt() and 0xFF

private const val SOI = 0xD8
private const val EOI = 0xD9
private const val SOS = 0xDA
private const val APP0 = 0xE0
private const val APP2 = 0xE2
private const val APP14 = 0xEE
private const val APP15 = 0xEF
private const val COM = 0xFE
private const val TEM = 0x01
private val RESTARTS = 0xD0..0xD7
private val ICC_PROFILE = "ICC_PROFILE\u0000".toByteArray(Charsets.ISO_8859_1)

/** The JPEG [bytes] without its metadata, `null` if it can't be read to its end. */
private fun jpegWithoutMetadata(bytes: ByteArray): ByteArray? {
    val out = ByteArrayOutputStream(bytes.size)
    out.write(bytes, 0, 2)
    var at = 2
    while (at + 2 <= bytes.size) {
        if (byte(bytes, at) != 0xFF) return null
        val marker = byte(bytes, at + 1)
        when {
            // Fill bytes before a marker
            marker == 0xFF -> {
                at++
                continue
            }
            marker == EOI -> {
                // The end of the image: nothing after it goes out
                out.write(bytes, at, 2)
                return out.toByteArray()
            }
            marker == TEM || marker in RESTARTS || marker == SOI -> {
                out.write(bytes, at, 2)
                at += 2
                continue
            }
        }
        if (at + 4 > bytes.size) return null
        val length = (byte(bytes, at + 2) shl 8) or byte(bytes, at + 3)
        val end = at + 2 + length
        if (length < 2 || end > bytes.size) return null
        if (keeps(marker, bytes, at + 4, end)) out.write(bytes, at, end - at)
        at = end
        if (marker == SOS) {
            // The data of the scan, up to the next marker (stuffed bytes and restarts are data)
            val start = at
            while (at + 1 < bytes.size) {
                if (byte(bytes, at) == 0xFF) {
                    val next = byte(bytes, at + 1)
                    if (next != 0x00 && next !in RESTARTS && next != 0xFF) break
                    // A fill byte before a marker: the marker comes after it
                    if (next == 0xFF) {
                        at++
                        continue
                    }
                }
                at++
            }
            if (at + 1 >= bytes.size) return null
            out.write(bytes, start, at - start)
        }
    }
    return null
}

/** Whether the segment [marker] (its payload from [from] to [to]) goes out. */
private fun keeps(marker: Int, bytes: ByteArray, from: Int, to: Int): Boolean =
    when (marker) {
        APP0,
        APP14 -> true
        APP2 ->
            to - from >= ICC_PROFILE.size &&
                bytes.copyOfRange(from, from + ICC_PROFILE.size).contentEquals(ICC_PROFILE)
        in APP0..APP15,
        COM -> false
        else -> true
    }

/** The chunks of a PNG that say something of the image beyond its pixels. */
private val PNG_METADATA = setOf("tEXt", "zTXt", "iTXt", "eXIf", "tIME")

/** The PNG [bytes] without its metadata, `null` if it can't be read to its end. */
private fun pngWithoutMetadata(bytes: ByteArray): ByteArray? {
    val out = ByteArrayOutputStream(bytes.size)
    out.write(bytes, 0, PNG_SIGNATURE.size)
    var at = PNG_SIGNATURE.size
    while (at + 12 <= bytes.size) {
        val length =
            (byte(bytes, at) shl 24) or
                (byte(bytes, at + 1) shl 16) or
                (byte(bytes, at + 2) shl 8) or
                byte(bytes, at + 3)
        val end = at.toLong() + 12 + length
        if (length < 0 || end > bytes.size) return null
        val type = String(bytes, at + 4, 4, Charsets.ISO_8859_1)
        if (type !in PNG_METADATA) out.write(bytes, at, end.toInt() - at)
        at = end.toInt()
        if (type == "IEND") return out.toByteArray()
    }
    return null
}

/** The chunks of a WebP that make its image (its pixels, its alpha, its frames, its colours). */
private val WEBP_IMAGE = setOf("VP8X", "VP8 ", "VP8L", "ALPH", "ANIM", "ANMF", "ICCP")

/** The flags of `VP8X` that say an `EXIF` or `XMP ` chunk follows. */
private const val WEBP_EXIF_FLAG = 0x08
private const val WEBP_XMP_FLAG = 0x04

private fun littleEndian(bytes: ByteArray, at: Int): Long =
    (byte(bytes, at).toLong()) or
        (byte(bytes, at + 1).toLong() shl 8) or
        (byte(bytes, at + 2).toLong() shl 16) or
        (byte(bytes, at + 3).toLong() shl 24)

/** The WebP [bytes] without its metadata, `null` if it can't be read to its end. */
private fun webpWithoutMetadata(bytes: ByteArray): ByteArray? {
    val end = 8 + littleEndian(bytes, 4)
    if (end > bytes.size) return null
    val out = ByteArrayOutputStream(bytes.size)
    out.write(bytes, 0, 12)
    var flagsAt = -1
    var at = 12L
    while (at < end) {
        if (at + 8 > end) return null
        val type = String(bytes, at.toInt(), 4, Charsets.ISO_8859_1)
        val length = littleEndian(bytes, at.toInt() + 4)
        val payloadEnd = at + 8 + length
        if (payloadEnd > end) return null
        // A chunk of an odd length is followed by a padding byte (some writers leave out the last)
        val chunkEnd = minOf(payloadEnd + (length and 1), end)
        if (type in WEBP_IMAGE) {
            if (type == "VP8X" && length >= 1) flagsAt = out.size() + 8
            out.write(bytes, at.toInt(), (chunkEnd - at).toInt())
        }
        at = chunkEnd
    }
    val webp = out.toByteArray()
    // No EXIF nor XMP any more: the flags that announced them go too
    if (flagsAt >= 0) {
        webp[flagsAt] = (webp[flagsAt].toInt() and (WEBP_EXIF_FLAG or WEBP_XMP_FLAG).inv()).toByte()
    }
    // The length of the RIFF container, little endian
    val length = webp.size - 8
    for (i in 0 until 4) webp[4 + i] = (length shr (8 * i)).toByte()
    return webp
}
