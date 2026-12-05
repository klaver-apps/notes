package com.klaver.notes.presentation.view.note.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsNode
import com.klaver.notes.data.document.imports.PdfPageRenderer
import com.klaver.notes.shared.model.NotePage
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The pages of a PDF drawn red, each once at once (A29 of 21b): asked again, the system is slow
 * (held until [release]), as on the Pixel 7 where the page stays grey a moment. [asked]: how many
 * times each page (from 0) was asked for.
 */
class RedPdfPages : PdfPageRenderer {
    val asked = ConcurrentHashMap<Int, Int>()
    private val held = CountDownLatch(1)

    override fun render(file: File, index: Int, maxSide: Int): Bitmap? {
        val times = asked.merge(index, 1, Int::plus)!!
        if (times > 1) held.await(30, TimeUnit.SECONDS)
        return Bitmap.createBitmap(100, 141, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
    }

    fun release() = held.countDown()

    companion object {
        /** Whether [node] (a page) is drawn red in [view] (its root), not its grey place. */
        fun isRed(view: View, node: SemanticsNode): Boolean {
            val shown =
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also {
                    view.draw(Canvas(it))
                }
            val bounds = node.boundsInWindow
            // Away from the middle, where the place of a page not drawn has its icon
            val x = (bounds.left + bounds.width * 0.25f).toInt().coerceIn(0, shown.width - 1)
            val y = (bounds.top + bounds.height * 0.25f).toInt().coerceIn(0, shown.height - 1)
            val pixel = shown.getPixel(x, y)
            return Color.red(pixel) > 200 && Color.green(pixel) < 60 && Color.blue(pixel) < 60
        }
    }
}

/**
 * [images], telling for each page (from 0) asked as drawn at once ([PageImages.shownPdfPage]),
 * whether it was there: [shown], in the order asked.
 */
class ShownPdfPages(private val images: PageImages) : PageImages by images {
    val shown: MutableList<Pair<Int, Boolean>> = java.util.Collections.synchronizedList(ArrayList())

    override fun shownPdfPage(page: NotePage, index: Int, maxSide: Int): ImageBitmap? =
        images.shownPdfPage(page, index, maxSide).also { shown += index to (it != null) }
}
