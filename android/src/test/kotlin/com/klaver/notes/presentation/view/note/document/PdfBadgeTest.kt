package com.klaver.notes.presentation.view.note.document

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.klaver.commons.compose.theme.AppTheme
import com.klaver.notes.data.ShadowContextImplMedia
import com.klaver.notes.shared.model.NoteFile
import com.klaver.notes.shared.model.NotePage
import com.klaver.notes.shared.model.NotePageKind
import com.klaver.notes.test.FakeAndroidKeyStore
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import org.robolectric.shadows.ShadowLooper

/**
 * The badge "PDF" of the tile of an imported PDF (21b, A13): small, on one line, in the corner of
 * the tile, in the band of the editor (120 dp) as in the much narrower band of the review (46 dp).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [36],
    shadows = [ShadowContextImplMedia::class],
    qualifiers = RobolectricDeviceQualifiers.Pixel5,
)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class PdfBadgeTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun beforeClass() {
            FakeAndroidKeyStore.setup
        }
    }

    private val pdf =
        NotePage(
            id = "pdf".padEnd(32, '0'),
            kind = NotePageKind.PDF,
            original = NoteFile("a.pdf", "a.pdf", "application/pdf"),
            pageCount = 2,
        )

    private fun descendants(view: View): Sequence<View> =
        sequenceOf(view) +
            if (view is ViewGroup) view.children.flatMap { descendants(it) } else emptySequence()

    private fun SemanticsNode.all(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.all() }

    @Test
    fun theBadgeOfAPdfIsOnOneLineInTheCornerOfANarrowTile() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent {
            AppTheme(systemBars = false) {
                Row {
                    for (width in listOf(120, 46)) {
                        PageSheet(
                            page = pdf,
                            image = null,
                            maxSide = 160,
                            ink = documentInk(null),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.width(width.dp).aspectRatio(210f / 297f),
                        )
                    }
                }
            }
        }
        ShadowLooper.idleMainLooper()
        val root =
            descendants(activity.window.decorView).filterIsInstance<ViewRootForTest>().first()
        val density = activity.resources.displayMetrics.density
        val badges: List<Rect> =
            root.semanticsOwner.unmergedRootSemanticsNode
                .all()
                .filter { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "PDF" } ==
                        true
                }
                .map { it.boundsInRoot }
                .sortedBy { it.left }
        assertTrue("two badges: $badges", badges.size == 2)
        val (wide, narrow) = badges
        val tileLeft = 120 * density
        assertTrue(
            "the badge of the narrow tile is on one line: $narrow, $wide",
            narrow.height <= wide.height,
        )
        assertTrue(
            "the badge takes less than two thirds of the narrow tile: ${narrow.width / density} dp",
            narrow.right - tileLeft <= 46 * density * 2 / 3,
        )
        assertTrue("in the corner: $narrow", narrow.top <= 8 * density)
    }
}
