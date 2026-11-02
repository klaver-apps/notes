package com.philkes.notallyx.presentation.view.misc

import android.app.Application
import android.text.Spanned
import androidx.test.core.app.ApplicationProvider
import com.philkes.notallyx.data.ShadowContextImplMedia
import org.assertj.core.api.Assertions.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [35], shadows = [ShadowContextImplMedia::class])
class InlineIconSpanTest {

    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `text arrow is replaced by an icon`() {
        val text = "A → Z".withArrowIcons(context)

        assertThat(text.toString()).isEqualTo("A → Z")
        val spans = (text as Spanned).getSpans(0, text.length, InlineIconSpan::class.java)
        assertThat(spans).hasSize(1)
        assertThat(text.getSpanStart(spans[0])).isEqualTo(2)
        assertThat(text.getSpanEnd(spans[0])).isEqualTo(3)
    }

    @Test
    fun `every text arrow is replaced`() {
        val text = "A → B → C".withArrowIcons(context) as Spanned

        assertThat(text.getSpans(0, text.length, InlineIconSpan::class.java)).hasSize(2)
    }

    @Test
    fun `text without arrow is unchanged`() {
        val text = "Newest first"

        assertThat(text.withArrowIcons(context)).isSameAs(text)
    }
}
