package com.klaver.notes.desktop.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.klaver.notes.desktop.AppLog
import com.klaver.notes.desktop.data.AttachmentStore
import com.klaver.notes.shared.sync.AttachmentKind
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * The images of the cards: the first image of a note, decrypted ([AttachmentStore]) and made small
 * off the thread of the interface, kept for the next times (the last [CAPACITY] ones).
 */
class Thumbnails(private val attachments: AttachmentStore) {
    /** What is known of an image: its thumbnail, or [Missing] if it can't be read. */
    sealed interface Result {
        data class Loaded(val image: ImageBitmap) : Result

        data object Missing : Result
    }

    private val cache =
        object : LinkedHashMap<String, Result>(CAPACITY, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Result>?) =
                size > CAPACITY
        }

    /** The thumbnail of [name] if it is known already. */
    fun peek(name: String): Result? = synchronized(cache) { cache[name] }

    /** The thumbnail of the image [name], read once. */
    suspend fun load(name: String): Result {
        peek(name)?.let {
            return it
        }
        val result = withContext(Dispatchers.IO) { read(name) }
        synchronized(cache) { cache[name] = result }
        return result
    }

    private fun read(name: String): Result =
        try {
            if (!attachments.exists(AttachmentKind.IMAGE, name)) Result.Missing
            else
                scaled(attachments.readBytes(AttachmentKind.IMAGE, name))?.let(Result::Loaded)
                    ?: Result.Missing
        } catch (e: IOException) {
            // Never the content, only that the image could not be read
            AppLog.warning("Image d'une carte illisible : ${e.javaClass.simpleName}")
            Result.Missing
        } catch (_: IllegalArgumentException) {
            Result.Missing
        }

    private fun scaled(bytes: ByteArray): ImageBitmap? {
        val image =
            try {
                Image.makeFromEncoded(bytes)
            } catch (_: IllegalArgumentException) {
                return null
            }
        if (image.width <= MAX_WIDTH) return image.toComposeImageBitmap()
        val width = MAX_WIDTH
        val height = (image.height.toLong() * MAX_WIDTH / image.width).toInt().coerceAtLeast(1)
        val surface = Surface.makeRasterN32Premul(width, height)
        surface.canvas.drawImageRect(image, Rect.makeWH(width.toFloat(), height.toFloat()))
        return surface.makeImageSnapshot().toComposeImageBitmap()
    }

    private companion object {
        const val CAPACITY = 96
        const val LOAD_FACTOR = 0.75f
        /** Wide enough for a card of the widest window. */
        const val MAX_WIDTH = 720
    }
}

/** The thumbnail of [name], `null` while it is read. */
@Composable
fun rememberThumbnail(thumbnails: Thumbnails, name: String): Thumbnails.Result? {
    var result by remember(name) { mutableStateOf(thumbnails.peek(name)) }
    LaunchedEffect(name) { if (result == null) result = thumbnails.load(name) }
    return result
}
