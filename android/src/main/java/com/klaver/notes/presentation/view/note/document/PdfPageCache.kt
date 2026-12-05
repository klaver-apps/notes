package com.klaver.notes.presentation.view.note.document

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * The pages of PDFs drawn on a screen, kept while it is open (A29 of 21b: a page drawn before
 * stayed grey a moment when shown again, "Go to page" or scrolled back to, the time the system drew
 * it again). The last ones as drawn ([bitmapBytes] at most: [shown] gives them at once), the others
 * compressed in JPEG ([compressedBytes] at most: [kept] draws them again in a few milliseconds,
 * instead of the system). In memory only, never on the disk; [clear] when the screen closes or the
 * app leaves the screen (the pages of a hidden note leave nothing behind them).
 */
class PdfPageCache(
    bitmapBytes: Int = defaultBytes(),
    compressedBytes: Int = defaultBytes(),
) {
    private data class Key(val path: String, val index: Int, val maxSide: Int)

    private val bitmaps =
        object : LruCache<Key, Bitmap>(bitmapBytes.coerceAtLeast(1)) {
            override fun sizeOf(key: Key, value: Bitmap) = value.allocationByteCount
        }

    private val compressed =
        object : LruCache<Key, ByteArray>(compressedBytes.coerceAtLeast(1)) {
            override fun sizeOf(key: Key, value: ByteArray) = value.size
        }

    /**
     * The page [index] of [file] drawn with [maxSide] pixels, when it is kept as drawn: at once.
     */
    fun shown(file: File, index: Int, maxSide: Int): Bitmap? =
        bitmaps.get(Key(file.path, index, maxSide))

    /**
     * The page [index] of [file] drawn with [maxSide] pixels when it is kept, drawn again from its
     * compressed copy when needed. Never on the main thread.
     */
    fun kept(file: File, index: Int, maxSide: Int): Bitmap? {
        val key = Key(file.path, index, maxSide)
        bitmaps.get(key)?.let {
            return it
        }
        val bytes = compressed.get(key) ?: return null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        bitmaps.put(key, bitmap)
        return bitmap
    }

    /** The page [index] of [file] kept, else drawn by [draw] and kept. Never on the main thread. */
    fun get(file: File, index: Int, maxSide: Int, draw: () -> Bitmap?): Bitmap? =
        kept(file, index, maxSide)
            ?: draw()?.also { bitmap ->
                val key = Key(file.path, index, maxSide)
                bitmaps.put(key, bitmap)
                val bytes = ByteArrayOutputStream()
                if (bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bytes)) {
                    compressed.put(key, bytes.toByteArray())
                }
            }

    /** Forgets every page. */
    fun clear() {
        bitmaps.evictAll()
        compressed.evictAll()
    }

    private companion object {
        // A page of a PDF is drawn on white: no transparency lost
        const val JPEG_QUALITY = 90

        /** An eighth of the memory of the app for each: about 2 pages drawn, 60 compressed. */
        fun defaultBytes(): Int =
            (Runtime.getRuntime().maxMemory() / 8).coerceAtMost(64L shl 20).toInt()
    }
}
