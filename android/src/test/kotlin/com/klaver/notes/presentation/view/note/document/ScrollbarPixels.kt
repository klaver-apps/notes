package com.klaver.notes.presentation.view.note.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs

/**
 * The pixels of the thumb of a scrollbar ([verticalScrollbar], A30 of 21b) drawn in [bounds] (in
 * the window), within 16 dp of its end: those not of the background of their line (taken at the
 * very end, where the thumb never is). The pages and the lines of a text don't reach there.
 */
internal fun View.scrollbarThumbPixels(bounds: Rect): Int {
    val shown =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
    val density = resources.displayMetrics.density
    val right = bounds.right.toInt().coerceAtMost(shown.width) - 1
    val left = (bounds.right - 16 * density).toInt().coerceAtLeast(0)
    var count = 0
    for (y in
        bounds.top.toInt().coerceAtLeast(0) until
            bounds.bottom.toInt().coerceAtMost(shown.height)) {
        val background = shown.getPixel(right, y)
        for (x in left until right) {
            val pixel = shown.getPixel(x, y)
            val distance =
                abs(Color.red(pixel) - Color.red(background)) +
                    abs(Color.green(pixel) - Color.green(background)) +
                    abs(Color.blue(pixel) - Color.blue(background))
            if (distance > 30) count++
        }
    }
    return count
}
