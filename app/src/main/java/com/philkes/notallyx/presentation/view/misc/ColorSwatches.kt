package com.philkes.notallyx.presentation.view.misc

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.annotation.ColorInt
import androidx.appcompat.widget.TooltipCompat
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.ColorString
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.extractColor
import com.philkes.notallyx.presentation.getContrastFontColor
import com.philkes.notallyx.presentation.withAlpha

const val COLOR_SWATCH_SIZE = 36

/**
 * Fills this row with round swatches of the predefined note colors, the [selectedColor] if it is a
 * custom one, and a last dashed "Other colors…" swatch that calls [onOtherColors].
 *
 * @param ringColor color of the outline of the swatches, contrasting with the background they are
 *   displayed on.
 */
fun LinearLayout.bindColorSwatches(
    selectedColor: ColorString?,
    @ColorInt ringColor: Int,
    onColorSelected: (ColorString) -> Unit,
    onOtherColors: () -> Unit,
) {
    removeAllViews()
    val predefinedColors = Color.entries.map { it.toColorString() }
    val colors =
        if (selectedColor == null || selectedColor in predefinedColors) predefinedColors
        else predefinedColors + selectedColor
    colors.forEach { colorString ->
        val color = Color.entries.find { it.toColorString() == colorString }
        val swatchColor = context.extractColor(colorString)
        val selected = selectedColor == colorString
        addView(
            ImageView(context).apply {
                layoutParams = swatchLayoutParams()
                background =
                    GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(swatchColor)
                        if (selected) setStroke(2.dp, ringColor)
                        else setStroke(1.dp, ringColor.withAlpha(0.25f))
                    }
                scaleType = ImageView.ScaleType.CENTER
                val iconResId =
                    when {
                        selected -> R.drawable.check
                        color == Color.DEFAULT -> R.drawable.format_color_reset
                        else -> null
                    }
                iconResId?.let {
                    setImageResource(it)
                    imageTintList =
                        ColorStateList.valueOf(context.getContrastFontColor(swatchColor))
                }
                contentDescription =
                    when (color) {
                        Color.DEFAULT -> context.getString(R.string.default_color)
                        null -> colorString
                        else -> color.name.lowercase().replaceFirstChar { it.uppercase() }
                    }
                TooltipCompat.setTooltipText(this, contentDescription)
                isSelected = selected
                setOnClickListener { onColorSelected(colorString) }
            }
        )
    }
    addView(
        ImageView(context).apply {
            layoutParams = swatchLayoutParams()
            setBackgroundResource(R.drawable.color_swatch_other)
            backgroundTintList = ColorStateList.valueOf(ringColor.withAlpha(0.45f))
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(R.drawable.add)
            imageTintList = ColorStateList.valueOf(ringColor)
            contentDescription = context.getString(R.string.other_colors)
            TooltipCompat.setTooltipText(this, contentDescription)
            setOnClickListener { onOtherColors() }
        }
    )
}

private fun swatchLayoutParams() =
    LinearLayout.LayoutParams(COLOR_SWATCH_SIZE.dp, COLOR_SWATCH_SIZE.dp).apply {
        setMargins(6.dp, 0, 6.dp, 0)
    }
