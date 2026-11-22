package com.klaver.notes.presentation.view.main

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.util.LruCache
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestManager
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.ResourceDecoder
import com.bumptech.glide.load.engine.Resource
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.model.UnitModelLoader
import com.bumptech.glide.load.resource.bitmap.BitmapResource
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.document.imports.AndroidPdfPageRenderer
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.shared.model.textFiles
import java.io.File
import java.lang.ref.WeakReference
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext

/*
 * What the card of a document shows (design M1, card A): the top of its first page, the number of
 * its pages, a "PDF" badge, and the start of the text read from its pages when it has no text of
 * its own.
 */

/** The number of pages of a document: the pages of a PDF count each (never `pages.size`). */
val List<NotePage>.pageCount: Int
    get() = sumOf { it.pageCount.coerceAtLeast(1) }

/** Whether these pages hold an imported PDF. */
val List<NotePage>.hasPdf: Boolean
    get() = any { it.kind == NotePageKind.PDF }

/**
 * The name of the image the card shows for these pages (in the images of the attachments): the
 * first page as it is shown, its processed file or else its original. `null` when the first entry
 * is an imported PDF: the card then shows the first page of the PDF ([cardPdf]).
 */
fun List<NotePage>.cardImage(): String? {
    val first = firstOrNull() ?: return null
    if (first.kind != NotePageKind.IMAGE) return null
    return first.processed ?: first.original?.localName
}

/**
 * The name of the PDF (in the files of the attachments) whose first page the card shows, when the
 * first entry of these pages is an imported PDF (sous-étape 13), else `null`.
 */
fun List<NotePage>.cardPdf(): String? {
    val first = firstOrNull() ?: return null
    if (first.kind != NotePageKind.PDF) return null
    return first.original?.localName
}

/** The page [index] (from 0) of the PDF [file]: what Glide loads for the card of a document. */
data class PdfPageModel(val file: File, val index: Int = 0)

/**
 * Glide that draws the pages of the PDFs ([PdfPageModel]) by the [PdfPageRenderer] of Koin, off the
 * main thread as any image of a card. Registered once on each instance of Glide (the tests tear it
 * down).
 */
object PdfCardImages {

    /** The longer side of a page drawn for a card, at most. */
    private const val MAX_SIDE = 1600
    private const val DEFAULT_SIDE = 800

    private var registeredOn = WeakReference<Glide>(null)

    /** Glide for [context], able to load a [PdfPageModel]. */
    fun with(context: Context): RequestManager {
        val glide = Glide.get(context)
        synchronized(this) {
            if (registeredOn.get() !== glide) {
                glide.registry
                    .append(
                        PdfPageModel::class.java,
                        PdfPageModel::class.java,
                        UnitModelLoader.Factory.getInstance(),
                    )
                    .append(
                        PdfPageModel::class.java,
                        Bitmap::class.java,
                        PdfPageDecoder(glide.bitmapPool),
                    )
                registeredOn = WeakReference(glide)
            }
        }
        return Glide.with(context)
    }

    private class PdfPageDecoder(private val pool: BitmapPool) :
        ResourceDecoder<PdfPageModel, Bitmap> {

        override fun handles(source: PdfPageModel, options: Options) = true

        override fun decode(
            source: PdfPageModel,
            width: Int,
            height: Int,
            options: Options,
        ): Resource<Bitmap>? {
            // A little more than the card: its top is shown, cropped to its width
            val side =
                (maxOf(width, height).takeIf { it > 0 }?.let { it * 3 / 2 } ?: DEFAULT_SIDE)
                    .coerceAtMost(MAX_SIDE)
            val renderer =
                GlobalContext.getOrNull()?.getOrNull<PdfPageRenderer>() ?: AndroidPdfPageRenderer
            return renderer.render(source.file, source.index, side)?.let {
                BitmapResource.obtain(it, pool)
            }
        }
    }
}

/**
 * Glide transformation that fills the view and keeps the top of the image (the top of the page,
 * where its title is), as `centerCrop` does with its middle.
 */
class TopCrop : BitmapTransformation() {

    override fun transform(
        pool: BitmapPool,
        toTransform: Bitmap,
        outWidth: Int,
        outHeight: Int,
    ): Bitmap {
        if (toTransform.width == outWidth && toTransform.height == outHeight) return toTransform
        val scale =
            maxOf(
                outWidth.toFloat() / toTransform.width,
                outHeight.toFloat() / toTransform.height,
            )
        val dx = (outWidth - toTransform.width * scale) / 2f
        val matrix =
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(dx, 0f)
            }
        val result = pool.get(outWidth, outHeight, toTransform.config ?: Bitmap.Config.ARGB_8888)
        result.setHasAlpha(toTransform.hasAlpha())
        Canvas(result).drawBitmap(toTransform, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        return result
    }

    override fun equals(other: Any?) = other is TopCrop

    override fun hashCode() = ID.hashCode()

    override fun updateDiskCacheKey(messageDigest: MessageDigest) {
        messageDigest.update(ID_BYTES)
    }

    private companion object {
        const val ID = "com.klaver.notes.presentation.view.main.TopCrop"
        val ID_BYTES = ID.toByteArray(Charsets.UTF_8)
    }
}

/**
 * The text read from the pages of a document, as its card shows it: read from the index of the
 * search ([com.klaver.notes.data.sync.PageTextIndex]), off the main thread. A file of a text is
 * never changed, so what was read for some files stays true: it is kept for the next binds, except
 * for a hidden document, whose text is never kept in memory.
 */
object DocumentCardTexts {

    /** Characters of the text kept for a card: more than its lines can show. */
    private const val PREVIEW_LENGTH = 400

    private val scope: CoroutineScope = MainScope()
    private val previews = LruCache<String, String>(128)

    /**
     * Gives to [onText], on the main thread, the text the card of [pages] shows: the start of the
     * first text read, or with a [keyword], the whole text of the first page that holds it (the
     * card shows a snippet around it). Not called when there is none. The [Job] is to cancel when
     * the card shows another note.
     */
    fun load(
        context: Context,
        pages: List<NotePage>,
        keyword: String,
        keep: Boolean,
        onText: (String) -> Unit,
    ): Job? {
        val names = pages.textFiles()
        if (names.isEmpty()) return null
        val key = names.joinToString("\n")
        if (keyword.isBlank()) {
            previews[key]?.let {
                onText(it)
                return null
            }
        }
        val application = context.applicationContext as ContextWrapper
        return scope.launch {
            val text = withContext(Dispatchers.IO) { read(application, names, keyword) }
            if (text.isNullOrBlank()) return@launch
            if (keep && keyword.isBlank()) previews.put(key, text)
            onText(text)
        }
    }

    private suspend fun read(
        context: ContextWrapper,
        names: List<String>,
        keyword: String,
    ): String? {
        val dao = NotesDatabase.getDatabase(context).value?.getBaseNoteDao() ?: return null
        if (keyword.isNotBlank()) {
            val texts = dao.getPageTexts(names).groupBy { it.name }
            return names
                .asSequence()
                .flatMap { texts[it].orEmpty() }
                .firstOrNull { it.text.contains(keyword, ignoreCase = true) }
                ?.text
        }
        for (name in names) {
            val text = dao.getPageTexts(listOf(name)).firstOrNull { it.text.isNotBlank() }?.text
            if (text != null) return text.trim().take(PREVIEW_LENGTH)
        }
        return null
    }

    /** Forgets what was kept: for the tests. */
    internal fun clear() {
        previews.evictAll()
    }
}
