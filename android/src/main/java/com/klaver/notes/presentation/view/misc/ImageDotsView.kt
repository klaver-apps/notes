package com.klaver.notes.presentation.view.misc

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.annotation.ColorInt
import com.klaver.commons.helpers.getAccentRoles
import kotlin.math.max
import kotlin.math.min

/**
 * The dots under the images of a note (G2 of 21g), one per image, the one shown in the accent
 * color: a note with several images says so even when nothing moves. Equidistant; when they don't
 * fit, the ones around the image shown (the "page controls" rule of the shared design: clipped if
 * too many).
 */
class ImageDotsView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    View(context, attrs, defStyleAttr) {

    /** The number of images. */
    var count: Int = 0
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
            invalidate()
        }

    /** The image shown, from 0. */
    var current: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    @ColorInt
    var activeColor: Int = context.getAccentRoles().accent
        set(value) {
            field = value
            invalidate()
        }

    @ColorInt
    var inactiveColor: Int = 0x4D000000
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val dot = DOT_DP * density
    private val step = (DOT_DP + GAP_DP) * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = (dot + paddingTop + paddingBottom).toInt()
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val available = width - paddingLeft - paddingRight
        val capacity = max(1, ((available + GAP_DP * density) / step).toInt())
        val shown = visibleDots(count, current, capacity)
        if (shown.isEmpty()) return
        val total = shown.count() * step - GAP_DP * density
        var x = paddingLeft + (available - total) / 2f + dot / 2f
        val y = paddingTop + dot / 2f
        for (index in shown) {
            paint.color = if (index == current) activeColor else inactiveColor
            canvas.drawCircle(x, y, dot / 2f, paint)
            x += step
        }
    }

    companion object {
        private const val DOT_DP = 6f
        private const val GAP_DP = 6f

        /** The dots drawn: all of them, or the [capacity] around [current] when they don't fit. */
        fun visibleDots(count: Int, current: Int, capacity: Int): IntRange {
            if (count <= 0) return IntRange.EMPTY
            if (count <= capacity) return 0 until count
            val start = min(max(0, current - capacity / 2), count - capacity)
            return start until start + capacity
        }
    }
}
