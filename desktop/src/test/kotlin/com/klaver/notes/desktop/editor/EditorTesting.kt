package com.klaver.notes.desktop.editor

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import com.klaver.notes.desktop.NotesWindow
import com.klaver.notes.desktop.attachments.AudioDevices
import com.klaver.notes.desktop.attachments.LocalAudioDevices
import com.klaver.notes.desktop.attachments.LocalFileOpener
import com.klaver.notes.desktop.attachments.LocalFilePicker
import com.klaver.notes.desktop.attachments.NoteAttachments
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.MainTestData
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.main.TIMEOUT
import com.klaver.notes.desktop.scan.DocumentImporter
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable

/**
 * A clipboard of the test: the editor copies and pastes there, never in the clipboard of the
 * session of the user.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal class FakeClipboard : Clipboard {
    private var entry: ClipEntry? = null

    override suspend fun getClipEntry(): ClipEntry? = entry

    override suspend fun setClipEntry(clipEntry: ClipEntry?) {
        entry = clipEntry
    }

    var text: String?
        get() =
            (entry?.nativeClipEntry as? Transferable)?.getTransferData(DataFlavor.stringFlavor)
                as? String
        set(value) {
            entry = value?.let { ClipEntry(StringSelection(it)) }
        }
}

/** Opens nothing: the links asked to be opened. */
internal class FakeLinkOpener(private val opens: Boolean = true) : LinkOpener {
    val opened = mutableListOf<String>()

    override suspend fun open(url: String): Boolean {
        opened += url
        return opens
    }
}

/**
 * Shows the main window on [data] (rendered off screen), with a clipboard and a browser of the
 * test, then [setUp] the model (opens a note); returns the model once the notes are read.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showEditorWindow(
    data: MainTestData,
    darkTheme: Boolean = false,
    clipboard: FakeClipboard = FakeClipboard(),
    links: LinkOpener = FakeLinkOpener(),
    writes: PendingWrites = PendingWrites(),
    picker: FakeFilePicker = FakeFilePicker(),
    opener: FakeFileOpener = FakeFileOpener(),
    devices: AudioDevices = TestAudioDevices(),
    attachments: NoteAttachments? = testAttachments(data.storage),
    /** The imports into the documents (a drop on the column): none by default. */
    documentImporter: DocumentImporter? = null,
    setUp: (MainModel) -> Unit = {},
): MainModel {
    lateinit var model: MainModel
    setContent {
        val scope = rememberCoroutineScope()
        model = remember {
            MainModel(
                data.database,
                scope,
                clock = { data.now },
                writes = writes,
                documentImporter = documentImporter,
            )
        }
        CompositionLocalProvider(
            LocalClipboard provides clipboard,
            LocalLinkOpener provides links,
            LocalFilePicker provides picker,
            LocalFileOpener provides opener,
            LocalAudioDevices provides devices,
        ) {
            NotesWindow(darkTheme, model, thumbnails = null, attachments = attachments)
        }
    }
    waitUntil(timeoutMillis = TIMEOUT) { model.notes.value != null }
    runOnIdle { setUp(model) }
    waitForIdle()
    return model
}

/** Waits until a node tagged [tag] is shown. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitTag(tag: String) =
    waitUntil(timeoutMillis = TIMEOUT) {
        onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

/** The "×" of the tab shown: it closes the tab (and so the editor of its note). */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.closeShownTab() {
    onNode(
            hasAnyAncestor(hasTestTag(EDITOR_ACTIVE_TAB_TAG)) and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        )
        .performClick()
}
