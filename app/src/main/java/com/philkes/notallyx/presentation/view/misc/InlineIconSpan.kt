package com.philkes.notallyx.presentation.view.misc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.philkes.notallyx.R
import kotlin.math.roundToInt

/**
 * Draws [drawable] instead of the spanned text, vertically centered on the line and tinted with the
 * color of the text, at [sizeRatio] of the text size.
 */
class InlineIconSpan(private val drawable: Drawable, private val sizeRatio: Float = 1f) :
    ReplacementSpan() {

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        val size = iconSize(paint)
        return size + 2 * horizontalPadding(paint)
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val size = iconSize(paint)
        val metrics = paint.fontMetricsInt
        // Centered on the middle of the glyphs (between ascent and descent around the baseline)
        val centerY = y + (metrics.ascent + metrics.descent) / 2
        val left = (x + horizontalPadding(paint)).roundToInt()
        val iconTop = centerY - size / 2
        drawable.setBounds(left, iconTop, left + size, iconTop + size)
        DrawableCompat.setTint(drawable, paint.color)
        drawable.draw(canvas)
    }

    private fun iconSize(paint: Paint) = (paint.textSize * sizeRatio).roundToInt()

    private fun horizontalPadding(paint: Paint) = (paint.textSize * 0.15f).roundToInt()
}

/**
 * Replaces the text arrows ("A → Z") by an arrow icon, which is nicer than the arrow character of
 * most fonts.
 */
fun CharSequence.withArrowIcons(context: Context): CharSequence {
    if (!contains(TEXT_ARROW)) return this
    return SpannableString(this).apply {
        var index = indexOf(TEXT_ARROW)
        while (index >= 0) {
            ContextCompat.getDrawable(context, R.drawable.arrow_forward)?.mutate()?.let { arrow ->
                setSpan(
                    InlineIconSpan(arrow, sizeRatio = 1.05f),
                    index,
                    index + 1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            index = indexOf(TEXT_ARROW, index + 1)
        }
    }
}

private const val TEXT_ARROW = '→'
