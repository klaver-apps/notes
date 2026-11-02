package com.philkes.notallyx.data.model

import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils

enum class Color {
    DEFAULT,
    CORAL,
    ORANGE,
    SAND,
    STORM,
    FOG,
    SAGE,
    MINT,
    DUSK,
    FLOWER,
    BLOSSOM,
    CLAY;

    companion object {
        fun allColorStrings() = entries.map { it.toColorString() }.toList()

        fun valueOfOrDefault(value: String) =
            try {
                Color.valueOf(value)
            } catch (e: Exception) {
                DEFAULT
            }
    }
}

fun Color.toColorString() =
    when (this) {
        Color.DEFAULT -> BaseNote.COLOR_DEFAULT
        Color.CORAL -> "#FAAFA9"
        Color.ORANGE -> "#FFCC80"
        Color.SAND -> "#FFF8B9"
        Color.STORM -> "#AFCCDC"
        Color.FOG -> "#D3E4EC"
        Color.SAGE -> "#B4DED4"
        Color.MINT -> "#E2F6D3"
        Color.DUSK -> "#D3BFDB"
        Color.FLOWER -> "#F8BBD0"
        Color.BLOSSOM -> "#F5E2DC"
        Color.CLAY -> "#E9E3D3"
    }

/**
 * Dark-theme variant of each predefined note color (same hue, low luminance).
 *
 * Note colors are always stored as their light hex value: the dark variant is only chosen at render
 * time, so no data migration is needed.
 */
fun Color.toDarkColorString() =
    when (this) {
        Color.DEFAULT -> BaseNote.COLOR_DEFAULT
        Color.CORAL -> "#5C2B29"
        Color.ORANGE -> "#5E4419"
        Color.SAND -> "#5A4F2C"
        Color.STORM -> "#2A4152"
        Color.FOG -> "#2E3C44"
        Color.SAGE -> "#244640"
        Color.MINT -> "#33452A"
        Color.DUSK -> "#41334D"
        Color.FLOWER -> "#5A2A44"
        Color.BLOSSOM -> "#4A3833"
        Color.CLAY -> "#3F3A2F"
    }

/** Maps the stored (light) hex value of every predefined color to its dark variant. */
val LIGHT_TO_DARK_COLORS: Map<String, String> =
    Color.entries
        .filter { it != Color.DEFAULT }
        .associate { it.toColorString().uppercase() to it.toDarkColorString() }

/** Tone (HCT) used to derive the dark variant of custom colors. */
const val DARK_VARIANT_TONE = 28f
/** Maximum chroma of derived dark variants, avoids neon-looking dark cards. */
const val DARK_VARIANT_MAX_CHROMA = 24f

/**
 * Returns the dark-theme variant of a light note color.
 *
 * Predefined colors use the [LIGHT_TO_DARK_COLORS] table, custom colors are derived by keeping
 * their hue and lowering their tone to [DARK_VARIANT_TONE] (HCT color space), so that light text
 * stays readable on top of them.
 */
@ColorInt
fun darkVariantOf(colorString: String, @ColorInt lightColor: Int): Int {
    LIGHT_TO_DARK_COLORS[colorString.uppercase()]?.let {
        return android.graphics.Color.parseColor(it)
    }
    return deriveDarkVariant(lightColor)
}

@ColorInt
fun deriveDarkVariant(@ColorInt color: Int): Int {
    val hct = FloatArray(3)
    ColorUtils.colorToM3HCT(color, hct)
    val (hue, chroma, tone) = hct
    if (tone <= DARK_VARIANT_TONE) {
        // Already dark enough, keep as is (opaque)
        return ColorUtils.setAlphaComponent(color, 255)
    }
    return ColorUtils.M3HCTToColor(
        hue,
        chroma.coerceAtMost(DARK_VARIANT_MAX_CHROMA),
        DARK_VARIANT_TONE,
    )
}

fun String.parseToColorString() =
    try {
        android.graphics.Color.parseColor(this)
        this
    } catch (_: Exception) {
        try {
            val colorEnum = Color.valueOf(this)
            colorEnum.toColorString()
        } catch (e: Exception) {
            BaseNote.COLOR_DEFAULT
        }
    }
