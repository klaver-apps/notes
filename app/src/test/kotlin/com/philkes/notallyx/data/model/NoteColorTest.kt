package com.philkes.notallyx.data.model

import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.presentation.extractColor
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35])
class NoteColorTest {

    private val onSurfaceDark = android.graphics.Color.parseColor("#E3E2E9")

    @Test
    fun `every predefined color has its dark variant`() {
        val expected =
            mapOf(
                Color.CORAL to "#5C2B29",
                Color.ORANGE to "#5E4419",
                Color.SAND to "#5A4F2C",
                Color.STORM to "#2A4152",
                Color.FOG to "#2E3C44",
                Color.SAGE to "#244640",
                Color.MINT to "#33452A",
                Color.DUSK to "#41334D",
                Color.FLOWER to "#5A2A44",
                Color.BLOSSOM to "#4A3833",
                Color.CLAY to "#3F3A2F",
            )
        assertThat(LIGHT_TO_DARK_COLORS).hasSize(Color.entries.size - 1)
        expected.forEach { (color, darkHex) ->
            val light = color.toColorString()
            assertThat(LIGHT_TO_DARK_COLORS[light]).isEqualTo(darkHex)
            assertThat(darkVariantOf(light, android.graphics.Color.parseColor(light)))
                .isEqualTo(android.graphics.Color.parseColor(darkHex))
        }
    }

    @Test
    fun `dark variants of predefined colors keep light text readable`() {
        LIGHT_TO_DARK_COLORS.values.forEach { darkHex ->
            val contrast =
                ColorUtils.calculateContrast(
                    onSurfaceDark,
                    android.graphics.Color.parseColor(darkHex),
                )
            // WCAG AA for normal text, the lowest one is SAND (~6.3:1)
            assertThat(contrast).`as`(darkHex).isGreaterThan(6.0)
        }
    }

    @Test
    fun `predefined colors are looked up case insensitively`() {
        val lowercase = Color.CORAL.toColorString().lowercase()
        assertThat(darkVariantOf(lowercase, android.graphics.Color.parseColor(lowercase)))
            .isEqualTo(android.graphics.Color.parseColor("#5C2B29"))
    }

    @Test
    fun `custom light colors are derived to a dark tone of the same hue`() {
        listOf("#FF0000", "#80D8FF", "#FFFF00", "#B388FF", "#FFFFFF", "#7FB77E").forEach { hex ->
            val light = android.graphics.Color.parseColor(hex)
            val dark = darkVariantOf(hex, light)

            val lightHct = FloatArray(3).also { ColorUtils.colorToM3HCT(light, it) }
            val darkHct = FloatArray(3).also { ColorUtils.colorToM3HCT(dark, it) }
            assertThat(android.graphics.Color.alpha(dark)).isEqualTo(255)
            assertThat(darkHct[2]).`as`("tone of $hex").isCloseTo(DARK_VARIANT_TONE, within(1.5f))
            assertThat(darkHct[1])
                .`as`("chroma of $hex")
                .isLessThanOrEqualTo(DARK_VARIANT_MAX_CHROMA + 1f)
            if (lightHct[1] > 8f) {
                // Hue is only meaningful for chromatic colors
                assertThat(hueDistance(lightHct[0], darkHct[0])).`as`("hue of $hex").isLessThan(15f)
            }
            assertThat(ColorUtils.calculateContrast(onSurfaceDark, dark))
                .`as`("contrast of $hex")
                .isGreaterThan(7.0)
        }
    }

    @Test
    fun `custom colors that are already dark are kept`() {
        val hex = "#202530"
        val color = android.graphics.Color.parseColor(hex)
        assertThat(darkVariantOf(hex, color)).isEqualTo(color)
    }

    @Test
    fun `extractColor returns the stored color in light mode and its dark variant in dark mode`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val coral = Color.CORAL.toColorString()
        assertThat(context.extractColor(coral, darkMode = false))
            .isEqualTo(android.graphics.Color.parseColor(coral))
        assertThat(context.extractColor(coral, darkMode = true))
            .isEqualTo(android.graphics.Color.parseColor("#5C2B29"))
        val custom = "#80D8FF"
        assertThat(context.extractColor(custom, darkMode = true))
            .isEqualTo(deriveDarkVariant(android.graphics.Color.parseColor(custom)))
    }

    private fun hueDistance(a: Float, b: Float): Float {
        val diff = Math.abs(a - b) % 360f
        return if (diff > 180f) 360f - diff else diff
    }

    private fun within(offset: Float) = org.assertj.core.data.Offset.offset(offset)
}
