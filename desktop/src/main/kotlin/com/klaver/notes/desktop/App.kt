package com.klaver.notes.desktop

import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.klaver.notes.desktop.ardoise.ArdoiseAccent
import com.klaver.notes.desktop.ardoise.ArdoiseDimens
import com.klaver.notes.desktop.ardoise.ArdoiseSnackbarHost
import com.klaver.notes.desktop.ardoise.ArdoiseTheme
import com.klaver.notes.desktop.ardoise.SNACKBAR_WITH_ACTION_MILLIS
import com.klaver.notes.desktop.ardoise.showMessageSnackbar
import com.klaver.notes.desktop.ardoise.showUndoSnackbar
import com.klaver.notes.desktop.attachments.LocalFileOpener
import com.klaver.notes.desktop.attachments.NoteAttachments
import com.klaver.notes.desktop.attachments.PrivateTemp
import com.klaver.notes.desktop.data.NotesStorage
import com.klaver.notes.desktop.editor.EditorPane
import com.klaver.notes.desktop.editor.EditorTab
import com.klaver.notes.desktop.editor.tabTitle
import com.klaver.notes.desktop.lock.LockProblemDialog
import com.klaver.notes.desktop.lock.LockScreen
import com.klaver.notes.desktop.lock.NotesLock
import com.klaver.notes.desktop.main.COMPACT_MENU_WIDTH
import com.klaver.notes.desktop.main.DocumentDropZones
import com.klaver.notes.desktop.main.Feedback
import com.klaver.notes.desktop.main.FeedbackKind
import com.klaver.notes.desktop.main.LabelsScreen
import com.klaver.notes.desktop.main.MainModel
import com.klaver.notes.desktop.main.NavigationMenu
import com.klaver.notes.desktop.main.NotesListScroll
import com.klaver.notes.desktop.main.NotesScreen
import com.klaver.notes.desktop.main.PendingWrites
import com.klaver.notes.desktop.main.Screen
import com.klaver.notes.desktop.main.Thumbnails
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.archived_selected_notes
import com.klaver.notes.desktop.resources.cant_find_note
import com.klaver.notes.desktop.resources.cant_load_file
import com.klaver.notes.desktop.resources.cant_open_link
import com.klaver.notes.desktop.resources.copied_link
import com.klaver.notes.desktop.resources.deleted_selected_notes
import com.klaver.notes.desktop.resources.desktop_attachment_waiting
import com.klaver.notes.desktop.resources.desktop_file_saved
import com.klaver.notes.desktop.resources.desktop_open_file
import com.klaver.notes.desktop.resources.desktop_pages_added
import com.klaver.notes.desktop.resources.export_settings_failure
import com.klaver.notes.desktop.resources.export_settings_success
import com.klaver.notes.desktop.resources.files_not_for_document
import com.klaver.notes.desktop.resources.files_not_imported
import com.klaver.notes.desktop.resources.hidden_selected_notes
import com.klaver.notes.desktop.resources.import_settings_failure
import com.klaver.notes.desktop.resources.import_settings_success
import com.klaver.notes.desktop.resources.label_exists
import com.klaver.notes.desktop.resources.label_removed_from_note
import com.klaver.notes.desktop.resources.moved_to_bin_selected_notes
import com.klaver.notes.desktop.resources.no_app_found
import com.klaver.notes.desktop.resources.note_text_too_long_truncated
import com.klaver.notes.desktop.resources.reset_settings_success
import com.klaver.notes.desktop.resources.restored_selected_notes
import com.klaver.notes.desktop.resources.shown_selected_notes
import com.klaver.notes.desktop.resources.something_went_wrong
import com.klaver.notes.desktop.scan.DocumentExports
import com.klaver.notes.desktop.scan.DocumentImporter
import com.klaver.notes.desktop.scan.DocumentReworks
import com.klaver.notes.desktop.settings.AppLanguage
import com.klaver.notes.desktop.settings.AppSettings
import com.klaver.notes.desktop.settings.SettingsContext
import com.klaver.notes.desktop.settings.SettingsPageScreen
import com.klaver.notes.desktop.settings.SettingsScreen
import com.klaver.notes.desktop.settings.SettingsStore
import com.klaver.notes.desktop.sync.DevicesScreen
import com.klaver.notes.desktop.sync.SyncService
import com.klaver.notes.shared.model.NoteFolder
import com.klaver.notes.shared.model.NoteType
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** Nom de l'app (titre de la fenêtre) : nom propre, non traduit. */
const val APP_NAME = "Notes"

/** Tag du contenu racine, pour les tests d'interface. */
const val APP_ROOT_TAG = "app-root"

/**
 * Ce que la fenêtre reçoit du clavier quand rien dans son contenu n'a le focus (après la fermeture
 * d'un dialogue, par exemple) : les raccourcis de l'app, donnés par [NotesApp].
 */
class AppShortcuts {
    internal var handler: (KeyEvent) -> Boolean = { false }

    fun handle(event: KeyEvent): Boolean = handler(event)
}

/**
 * Contenu de la fenêtre principale, dans le thème Ardoise (sous-étape 08) : l'écran principal des
 * notes (sous-étape 09) et les écrans qu'il ouvre (étiquettes, archives, corbeille, appareils,
 * éditeur, réglages). Les textes suivent la langue choisie dans les réglages, celle de la session
 * par défaut (chaînes générées depuis Notes Android).
 *
 * @param darkTheme le thème forcé (`--theme`, tests) ; `null` : celui des réglages
 * @param storage les données de l'app, ouvertes avant la fenêtre
 * @param sync la synchro de l'app ; `null` quand elle est coupée (`--no-sync`) : pas d'écran des
 *   appareils
 * @param showDevices ouvre directement l'écran des appareils
 * @param showSettings ouvre directement les réglages
 * @param writes les écritures qui finissent après la fermeture de la fenêtre (le dernier
 *   enregistrement de l'éditeur) : l'app les attend avant de fermer ses données
 * @param openNote l'identité d'une note à ouvrir dans l'éditeur au lancement
 */
@Composable
fun NotesApp(
    darkTheme: Boolean?,
    storage: NotesStorage,
    sync: SyncService? = null,
    showDevices: Boolean = false,
    shortcuts: AppShortcuts? = null,
    showSettings: Boolean = false,
    writes: PendingWrites = remember { PendingWrites() },
    openNote: String? = null,
    /** Where the attachments in clear live while they are used (see [PrivateTemp]). */
    temp: PrivateTemp? = null,
    /**
     * The locks of the hidden notes and of the app (sous-étape 13), made by `Main.kt` with the
     * password of the session; none can be unlocked without it (tests).
     */
    lock: NotesLock = remember { NotesLock.unavailable() },
    /**
     * The settings (sous-étape 14), read by `Main.kt` from the data folder; kept in memory if none
     * (tests).
     */
    settings: SettingsStore? = null,
    /**
     * What the system tray and a second launch ask of the window (sous-étape 16: a new note), done
     * on its model.
     */
    actions: Flow<(MainModel) -> Unit>? = null,
) {
    val scope = rememberCoroutineScope()
    val privateTemp =
        remember(storage, temp) { temp ?: PrivateTemp.forThisProcess(storage.dataDir) }
    val model =
        remember(storage) {
            MainModel(
                    storage.database,
                    scope,
                    writes = writes,
                    lock = lock,
                    settings = settings ?: SettingsStore.inMemory(),
                    documentImporter = DocumentImporter(storage),
                    documentExports = DocumentExports(storage, privateTemp),
                    documentReworks = DocumentReworks(storage),
                )
                .also {
                    // L'écran des appareils s'ouvre au-dessus de la vue d'ensemble : « Retour » y
                    // mène
                    if (showDevices && sync != null) it.open(Screen.Devices)
                    if (showSettings) it.open(Screen.Settings)
                }
        }
    LaunchedEffect(model, actions) { actions?.collect { it(model) } }
    // Une note ouverte au lancement (--open-note), au-dessus de la vue d'ensemble
    LaunchedEffect(model, openNote) { if (openNote != null) model.openNote(openNote) }
    val thumbnails = remember(storage) { Thumbnails(storage.attachments, storage.database.changes) }
    val attachments =
        remember(storage) { NoteAttachments(storage.attachments, storage.database, privateTemp) }
    NotesWindow(darkTheme, model, thumbnails, sync, shortcuts, attachments, storage.dataDir)
}

/**
 * Ce qui reçoit la couleur de fond du thème (Main.kt : la fenêtre AWT, qui en remplit ce que
 * Compose n'a pas encore dessiné) ; rien par défaut (tests, captures).
 */
val LocalWindowBackground = staticCompositionLocalOf<((Color) -> Unit)?> { null }

/**
 * Ce qui reçoit le titre de la fenêtre (Main.kt : la fenêtre AWT, dont la barre des tâches et
 * Alt+Tab montrent le titre) : la note de l'éditeur affiché, sinon le nom de l'app ; rien par
 * défaut (tests, captures).
 */
val LocalWindowTitle = staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * La fenêtre principale autour d'un [MainModel] donné (tests). Thème, accent et langue : ceux des
 * réglages du modèle ([MainModel.settings]), [darkTheme] forçant le thème.
 *
 * @param dataDir le dossier de données, montré par les réglages
 */
@Composable
fun NotesWindow(
    darkTheme: Boolean?,
    model: MainModel,
    thumbnails: Thumbnails?,
    sync: SyncService? = null,
    shortcuts: AppShortcuts? = null,
    attachments: NoteAttachments? = null,
    dataDir: File? = null,
) {
    val settings = model.settings
    val themeMode by
        settings.flow(AppSettings.ThemeMode).collectAsState(settings[AppSettings.ThemeMode])
    val accent by settings.flow(AppSettings.Accent).collectAsState(settings[AppSettings.Accent])
    val language by
        settings.flow(AppSettings.Language).collectAsState(settings[AppSettings.Language])
    // Les textes et les dates suivent la langue choisie : tout est recomposé quand elle change
    val locale = remember(language) { AppLanguage.apply(language) }
    val dark = darkTheme ?: themeMode.isDark(isSystemInDarkTheme())
    // La fenêtre s'en va (fermée, app quittée) : ses onglets se ferment, chacun enregistre sa note
    // une dernière fois (PendingWrites, attendu par Main.kt avant de fermer les données)
    DisposableEffect(model) { onDispose { model.closeEditors() } }
    key(locale) {
        WindowContent(dark, accent, model, thumbnails, sync, shortcuts, attachments, dataDir)
    }
}

@Composable
private fun WindowContent(
    darkTheme: Boolean,
    accent: ArdoiseAccent,
    model: MainModel,
    thumbnails: Thumbnails?,
    sync: SyncService?,
    shortcuts: AppShortcuts?,
    attachments: NoteAttachments?,
    dataDir: File?,
) {
    ArdoiseTheme(darkTheme = darkTheme, accent = accent) {
        // Le fond de la fenêtre AWT suit le thème, dès la première composition (avant l'affichage)
        val setWindowBackground = LocalWindowBackground.current
        val background = ArdoiseTheme.colors.bg
        DisposableEffect(setWindowBackground, background) {
            setWindowBackground?.invoke(background)
            onDispose {}
        }
        val screen by model.screen.collectAsState()
        // L'onglet affiché à côté de la liste, ou à sa place dans une fenêtre étroite
        val tab by model.editors.active.collectAsState()
        val listInFront by model.listInFront.collectAsState()
        val lock = model.lock
        val appLocked by lock.appLocked.collectAsState()
        WatchUse(lock)
        val snackbar = remember { SnackbarHostState() }
        val rootFocus = remember { FocusRequester() }
        val searchFocus = remember { FocusRequester() }
        var searchRequest by remember { mutableIntStateOf(0) }
        // Whether the list is on screen (not in a narrow window where the editor takes its place):
        // the frame decides, from the room it has
        var listShown by remember { mutableStateOf(true) }
        // Whether the editor is on screen (a tab open, and in a narrow window not hidden behind the
        // list): the shortcuts of the tab shown (Ctrl+W) leave a tab that is not seen alone
        var editorShown by remember { mutableStateOf(false) }
        // Where the list is scrolled, kept while the editor takes its place (narrow window)
        val listScroll = remember { NotesListScroll() }
        WindowTitle(tab?.takeIf { editorShown && !appLocked })
        FeedbackSnackbars(model, snackbar)
        // Une note masquée depuis (ici, dans l'éditeur ou par la synchro) : ses miniatures, lues
        // quand elle était parmi les autres, ne restent pas en mémoire
        LaunchedEffect(model, thumbnails) {
            if (thumbnails != null) model.hiddenImages.collect { thumbnails.forget(it) }
        }

        val handler: (KeyEvent) -> Boolean = { event ->
            // Locked: nothing of the app answers the keyboard
            !lock.appLocked.value &&
                handleShortcut(
                    event,
                    model,
                    snackbar,
                    listShown = { listShown },
                    editorShown = { editorShown },
                    onSearch = { searchRequest++ },
                )
        }
        DisposableEffect(shortcuts) {
            shortcuts?.handler = handler
            onDispose { shortcuts?.handler = { false } }
        }
        // Le contenu reçoit le clavier sans clic préalable ; chaque écran peut ensuite le prendre
        LaunchedEffect(screen, tab?.key) {
            try {
                rootFocus.requestFocus()
            } catch (_: IllegalStateException) {
                // Pas encore posé
            }
        }
        LaunchedEffect(searchRequest) {
            if (searchRequest == 0) return@LaunchedEffect
            withFrameNanos {}
            try {
                searchFocus.requestFocus()
            } catch (_: IllegalStateException) {
                // Pas de barre de recherche sur cet écran
            }
        }

        Surface(
            modifier =
                Modifier.fillMaxSize()
                    .testTag(APP_ROOT_TAG)
                    // A key or a move of the mouse: the app is used (its lock waits)
                    .onPreviewKeyEvent {
                        lock.onActivity()
                        false
                    }
                    .pointerInput(lock) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                                lock.onActivity()
                            }
                        }
                    }
                    .focusRequester(rootFocus)
                    .onKeyEvent(handler)
                    .focusable(),
            color = ArdoiseTheme.colors.bg,
            contentColor = ArdoiseTheme.colors.ink,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Verrouillée : rien des notes, seulement l'écran de verrouillage, sur toute la
                // fenêtre (sous-étape 13)
                if (appLocked) {
                    LockScreen(lock)
                } else {
                    val syncState = sync?.state?.collectAsState()?.value
                    val devices = syncState?.devices
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val frame = FrameLayout.of(maxWidth)
                        val shown = tab
                        val notesShown = screen.hasNoteList
                        val withEditor =
                            notesShown && shown != null && (frame.sideBySide || !listInFront)
                        val withList = !withEditor || frame.sideBySide
                        SideEffect {
                            listShown = notesShown && withList
                            editorShown = withEditor
                        }
                        Row(modifier = Modifier.fillMaxSize()) {
                            NavigationMenu(
                                model,
                                devices,
                                compact = frame.compactMenu,
                                // The list and the editor in turn: a row of the menu for the tabs
                                tabsRow = !frame.sideBySide,
                                editorInFront = withEditor && !frame.sideBySide,
                                devicesUnreadable = syncState?.devicesUnreadable == true,
                            )
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                if (notesShown) {
                                    NotesAndEditor(
                                        model,
                                        screen,
                                        shown?.takeIf { withEditor },
                                        listShown = withList,
                                        thumbnails,
                                        attachments,
                                        searchFocus,
                                        listScroll,
                                        onSearch = { searchRequest++ },
                                    )
                                } else {
                                    key(screen) { OtherScreen(screen, model, sync, dataDir) }
                                }
                            }
                        }
                    }
                }
                ArdoiseSnackbarHost(
                    snackbar,
                    modifier =
                        Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = ArdoiseDimens.space4),
                )
            }
        }
    }
}

/**
 * How the window shares its width (nouveau design, sous-étape 04): the menu, the list of the notes
 * and the editor of the tab shown. The menu folds to its icons when the window can't hold it with a
 * list and an editor of the width of the list each; the list and the editor stay side by side while
 * each has that width, else the editor takes the place of the list.
 */
internal data class FrameLayout(val compactMenu: Boolean, val sideBySide: Boolean) {
    companion object {
        /** The narrowest the list and the editor can be, side by side. */
        private val PANE_MIN_WIDTH = ArdoiseDimens.listPaneWidth

        fun of(windowWidth: Dp): FrameLayout {
            val compact = windowWidth < ArdoiseDimens.sideWidth + PANE_MIN_WIDTH * 2
            val menu = if (compact) COMPACT_MENU_WIDTH else ArdoiseDimens.sideWidth
            return FrameLayout(compact, windowWidth - menu >= PANE_MIN_WIDTH * 2)
        }
    }
}

/**
 * The list of the notes of [screen] and, when a tab is [shown], its editor: beside the list (the
 * list of the width of the maquette), or in its place ([listShown] `false`).
 */
@Composable
private fun NotesAndEditor(
    model: MainModel,
    screen: Screen,
    shown: EditorTab?,
    listShown: Boolean,
    thumbnails: Thumbnails?,
    attachments: NoteAttachments?,
    searchFocus: FocusRequester,
    listScroll: NotesListScroll,
    onSearch: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxSize()) {
        if (listShown) {
            Box(
                modifier =
                    if (shown != null) {
                        Modifier.width(ArdoiseDimens.listPaneWidth).fillMaxHeight()
                    } else Modifier.weight(1f).fillMaxHeight()
            ) {
                key(screen) {
                    NotesScreen(
                        model = model,
                        thumbnails = thumbnails,
                        searchFocus = searchFocus,
                        onSearch = onSearch,
                        beside = shown != null,
                        scroll = listScroll,
                    )
                }
            }
        }
        if (shown != null) {
            if (listShown) {
                VerticalDivider(
                    thickness = ArdoiseDimens.lineWidth,
                    color = ArdoiseTheme.colors.line,
                )
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                EditorPane(model, shown, attachments)
            }
        }
    }
    // Files dragged from the desktop: the zones where they can be dropped (design P4 A)
    DocumentDropZones(model, listShown = listShown, editorShown = shown != null)
}

/** A screen in place of the list and of the editor: the settings, the devices, the labels. */
@Composable
private fun OtherScreen(screen: Screen, model: MainModel, sync: SyncService?, dataDir: File?) {
    when (screen) {
        Screen.Labels -> LabelsScreen(model)
        Screen.Devices -> if (sync != null) DevicesOf(sync, onBack = { model.back() })
        // Opened from the menu: no "Back", the menu leads elsewhere
        Screen.Settings ->
            SettingsScreen(SettingsContext(model.settings, model, sync, dataDir), onBack = null)
        is Screen.SettingsPage ->
            SettingsPageScreen(
                screen.id,
                SettingsContext(model.settings, model, sync, dataDir),
                onBack = { model.back() },
            )
        else -> Unit
    }
}

/**
 * Ce que la fenêtre dit au verrou (sous-étape 13) : quand elle prend ou perd le focus, et chaque
 * seconde, pour qu'il verrouille ce qui est resté sans usage. Hors de l'horloge des tests : un fil
 * à part, au temps réel.
 */
/**
 * Gives the window ([LocalWindowTitle]) the name of the note of the editor [shown] (the name of its
 * tab, then the app's: "Courses — Notes"), the name of the app alone without one. A hidden note is
 * not named: the task bar and Alt+Tab are seen by everyone.
 */
@Composable
private fun WindowTitle(shown: EditorTab?) {
    val setTitle = LocalWindowTitle.current ?: return
    val note = shown?.note?.takeIf { !it.hidden }
    val title =
        if (note != null) "${tabTitle(note, isNew = shown.noteId == null)} — $APP_NAME"
        else APP_NAME
    LaunchedEffect(setTitle, title) { setTitle(title) }
}

@Composable
private fun WatchUse(lock: NotesLock) {
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(lock, focused) { lock.onWindowFocus(focused) }
    LaunchedEffect(lock) {
        withContext(Dispatchers.Default) {
            while (true) {
                delay(NotesLock.CHECK_PERIOD_MILLIS)
                lock.check()
            }
        }
    }
    LockProblemDialog(lock)
}

/**
 * Les messages des actions (« 2 notes archivées · Annuler »), le dernier remplaçant le précédent.
 */
@Composable
private fun FeedbackSnackbars(model: MainModel, snackbar: SnackbarHostState) {
    val opener = LocalFileOpener.current
    LaunchedEffect(model) {
        var shown: Job? = null
        model.feedback.collect { feedback ->
            shown?.cancel()
            shown = launch {
                val message = feedback.message()
                val undo = feedback.undo
                val file = feedback.file
                when {
                    undo != null ->
                        snackbar.showUndoSnackbar(message, onUndo = { model.launch { undo() } })
                    // An export done: "Open" opens what it wrote with the default app (B1 of 21f)
                    file != null ->
                        if (snackbar.showOpenSnackbar(message)) {
                            model.launch {
                                if (!opener.open(file)) model.showMessage(FeedbackKind.NO_APP_FOUND)
                            }
                        }
                    else -> snackbar.showMessageSnackbar(message)
                }
            }
        }
    }
}

/** Shows « [message] · Ouvrir » as long as a message with an action; whether "Open" was chosen. */
private suspend fun SnackbarHostState.showOpenSnackbar(message: String): Boolean {
    val result =
        withTimeoutOrNull(SNACKBAR_WITH_ACTION_MILLIS) {
            showSnackbar(
                message = message,
                actionLabel = getString(Res.string.desktop_open_file),
                withDismissAction = true,
                duration = SnackbarDuration.Indefinite,
            )
        }
    if (result == null) currentSnackbarData?.dismiss()
    return result == SnackbarResult.ActionPerformed
}

private suspend fun Feedback.message(): String =
    then?.let { "${own()}$FEEDBACK_SEPARATOR${it.message()}" } ?: own()

/** Between the parts of a message said at once (21c P2), as « 2 pages · Modifié… ». */
private const val FEEDBACK_SEPARATOR = " · "

private suspend fun Feedback.own(): String =
    when (kind) {
        FeedbackKind.ARCHIVED -> getPluralString(Res.plurals.archived_selected_notes, count, count)
        FeedbackKind.MOVED_TO_BIN ->
            getPluralString(Res.plurals.moved_to_bin_selected_notes, count, count)
        FeedbackKind.DELETED_FOREVER ->
            getPluralString(Res.plurals.deleted_selected_notes, count, count)
        FeedbackKind.RESTORED -> getPluralString(Res.plurals.restored_selected_notes, count, count)
        FeedbackKind.HIDDEN -> getPluralString(Res.plurals.hidden_selected_notes, count, count)
        FeedbackKind.SHOWN -> getPluralString(Res.plurals.shown_selected_notes, count, count)
        FeedbackKind.LABEL_EXISTS -> getString(Res.string.label_exists)
        FeedbackKind.LABEL_REMOVED_FROM_NOTE ->
            getString(Res.string.label_removed_from_note, argument)
        FeedbackKind.TEXT_TRUNCATED -> getString(Res.string.note_text_too_long_truncated, count)
        FeedbackKind.LINK_COPIED -> getString(Res.string.copied_link)
        FeedbackKind.CANT_OPEN_LINK -> getString(Res.string.cant_open_link)
        FeedbackKind.CANT_FIND_NOTE -> getString(Res.string.cant_find_note)
        FeedbackKind.FILE_SAVED -> getString(Res.string.desktop_file_saved, argument)
        FeedbackKind.NO_APP_FOUND -> getString(Res.string.no_app_found)
        FeedbackKind.ATTACHMENT_WAITING -> getString(Res.string.desktop_attachment_waiting)
        FeedbackKind.CANT_LOAD_FILE -> getString(Res.string.cant_load_file)
        FeedbackKind.SOMETHING_WENT_WRONG -> getString(Res.string.something_went_wrong)
        FeedbackKind.SETTINGS_EXPORTED -> getString(Res.string.export_settings_success)
        FeedbackKind.SETTINGS_EXPORT_FAILED -> getString(Res.string.export_settings_failure)
        FeedbackKind.SETTINGS_IMPORTED -> getString(Res.string.import_settings_success)
        FeedbackKind.SETTINGS_IMPORT_FAILED -> getString(Res.string.import_settings_failure)
        FeedbackKind.SETTINGS_RESET -> getString(Res.string.reset_settings_success)
        FeedbackKind.TEXT -> argument
        FeedbackKind.FILES_NOT_IMPORTED ->
            getPluralString(Res.plurals.files_not_imported, count, count)
        FeedbackKind.FILES_LEFT_OUT ->
            getPluralString(Res.plurals.files_not_for_document, count, count)
        FeedbackKind.PAGES_ADDED ->
            getPluralString(Res.plurals.desktop_pages_added, count, count, argument)
    }

/**
 * Les raccourcis de la fenêtre (patterns Ardoise du clavier physique) : Ctrl+F rechercher, Ctrl+N
 * nouvelle note (Ctrl+Maj+N l'autre type), Ctrl+W fermer l'onglet affiché (sans effet tant que
 * l'éditeur n'est pas à l'écran), Ctrl+Tab / Ctrl+Maj+Tab (ou Ctrl+Pg.Suiv / Ctrl+Pg.Préc) onglet
 * suivant / précédent, Ctrl+A tout sélectionner, Suppr supprimer la sélection, Ctrl+Z annuler la
 * dernière action, Ctrl+1 / Ctrl+2 / Ctrl+3 Notes / Listes / Documents, Échap fermer la sélection,
 * vider la recherche ou revenir (il ne ferme jamais un onglet), Alt+← revenir. Ils viennent ici
 * quand l'élément qui a le focus ne les a pas pris : l'éditeur et un champ de texte gardent les
 * touches qu'ils utilisent (Échap, Ctrl+F dans l'éditeur).
 *
 * @param listShown whether the list of the notes is on screen (not in a narrow window where the
 *   editor takes its place)
 * @param editorShown whether the editor is on screen (not in a narrow window where the list is in
 *   front of it): Ctrl+W then does nothing, rather than close a tab that is not seen
 */
private fun handleShortcut(
    event: KeyEvent,
    model: MainModel,
    snackbar: SnackbarHostState,
    listShown: () -> Boolean,
    editorShown: () -> Boolean,
    onSearch: () -> Unit,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val screen = model.screen.value
    val notesScreen = screen.hasNoteList
    val hasSelection = model.selection.value.isNotEmpty()
    val hasTab = model.editors.active.value != null
    return when {
        event.isCtrlPressed && event.key == Key.F -> {
            model.startSearch(
                when (screen) {
                    Screen.Archived -> NoteFolder.ARCHIVED
                    Screen.Deleted -> NoteFolder.DELETED
                    else -> NoteFolder.NOTES
                }
            )
            onSearch()
            true
        }
        event.isCtrlPressed && event.key == Key.N && notesScreen -> {
            model.newNoteFromShortcut(other = event.isShiftPressed)
            true
        }
        // The tabs of the editor (as a browser or an editor of code): close, next, previous
        event.isCtrlPressed && event.key == Key.W && notesScreen && hasTab && editorShown() -> {
            model.editors.closeActive()
            true
        }
        event.isCtrlPressed &&
            (event.key == Key.Tab && !event.isShiftPressed || event.key == Key.PageDown) &&
            notesScreen &&
            hasTab -> {
            model.showTab(1)
            true
        }
        event.isCtrlPressed &&
            (event.key == Key.Tab && event.isShiftPressed || event.key == Key.PageUp) &&
            notesScreen &&
            hasTab -> {
            model.showTab(-1)
            true
        }
        event.isCtrlPressed && event.key == Key.A && listShown() -> {
            model.selectAll()
            true
        }
        event.isCtrlPressed && event.key == Key.Z -> {
            val current = snackbar.currentSnackbarData
            if (current?.visuals?.actionLabel != null) {
                current.performAction()
                true
            } else false
        }
        event.isCtrlPressed &&
            (event.key == Key.One || event.key == Key.Two || event.key == Key.Three) -> {
            val type =
                when (event.key) {
                    Key.One -> NoteType.NOTE
                    Key.Two -> NoteType.LIST
                    else -> NoteType.DOCUMENT
                }
            // The hidden notes have their own Notes / Lists; elsewhere, the entries of the menu
            if (screen == Screen.HiddenNotes()) model.selectType(type) else model.showType(type)
            true
        }
        (event.key == Key.Delete || event.key == Key.Backspace && event.isCtrlPressed) &&
            hasSelection -> {
            model.askDelete()
            true
        }
        event.key == Key.Escape -> {
            when {
                hasSelection -> model.clearSelection()
                screen.hasSearch && model.keyword.value.isNotEmpty() -> model.setKeyword("")
                else -> return model.back()
            }
            true
        }
        event.isAltPressed && event.key == Key.DirectionLeft -> model.back()
        else -> false
    }
}

@Composable
private fun DevicesOf(sync: SyncService, onBack: () -> Unit) {
    val state by sync.state.collectAsState()
    // Les demandes d'appairage ne sont acceptées que tant que cet écran est ouvert
    DisposableEffect(sync) {
        sync.setPairingOpen(true)
        onDispose { sync.setPairingOpen(false) }
    }
    DevicesScreen(
        state = state,
        onAcceptPairing = { sync.acceptPairing() },
        onRejectPairing = { sync.rejectPairing() },
        onForget = { sync.forget(it) },
        onBack = onBack,
    )
}
