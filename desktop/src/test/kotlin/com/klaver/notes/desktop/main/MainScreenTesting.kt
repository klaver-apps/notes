package com.klaver.notes.desktop.main

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import com.klaver.notes.desktop.AppShortcuts
import com.klaver.notes.desktop.NotesWindow
import com.klaver.notes.desktop.lock.NotesLock

/**
 * Shows the main window on [data] (rendered off screen) and returns its model, once the notes of
 * the first screen are displayed.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showMainWindow(
    data: MainTestData,
    darkTheme: Boolean = false,
    shortcuts: AppShortcuts? = null,
    lock: NotesLock = NotesLock.unavailable(),
    setUp: (MainModel) -> Unit = {},
): MainModel {
    lateinit var model: MainModel
    val thumbnails = data.thumbnails()
    setContent {
        val scope = rememberCoroutineScope()
        model = remember {
            MainModel(data.database, scope, clock = { data.now }, lock = lock).also(setUp)
        }
        NotesWindow(darkTheme, model, thumbnails, shortcuts = shortcuts)
    }
    waitUntil(timeoutMillis = TIMEOUT) { model.notes.value != null }
    waitForIdle()
    return model
}

/** Waits until a card of the note [id] is displayed. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitCard(id: String) =
    waitUntil(timeoutMillis = TIMEOUT) {
        onAllNodesWithTag(NOTE_CARD_TAG + id).fetchSemanticsNodes().isNotEmpty()
    }

/** Waits until no card of the note [id] is displayed. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitNoCard(id: String) =
    waitUntil(timeoutMillis = TIMEOUT) {
        onAllNodesWithTag(NOTE_CARD_TAG + id).fetchSemanticsNodes().isEmpty()
    }

@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.awaitText(text: String, substring: Boolean = false) =
    waitUntil(timeoutMillis = TIMEOUT) {
        onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    }

internal const val TIMEOUT = 10_000L

/** The size of the window of the app when it opens. */
internal const val WINDOW_WIDTH = 960
internal const val WINDOW_HEIGHT = 680
