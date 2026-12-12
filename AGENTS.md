# AGENTS.md - Notes Development Guidelines for AI Agents

## Project Overview & Purpose

**Notes** (a fork of [NotallyX](https://github.com/Crustack/NotallyX)) is an open-source, minimalistic, yet feature-rich note-taking Android application built with Kotlin. It provides users with a distraction-free experience for creating text notes, task lists, scanned documents (camera, imported images and PDFs, text recognised on the phone, PDF export; see "Documents"), rich-text formatting, media attachments (images, audio, files), labels, reminders, and encrypted backups.

The repository also holds a **Linux app** (`desktop/`, Compose Desktop) with the same features and look, and a **Kotlin Multiplatform module** (`shared/`) with the code both apps must share. The phone and the computer synchronise directly on the local network, without a server (pairing, TLS, three-way merge). The plan, the choices and the notes of each part of this work are in `archive/app-linux-synchro.md` and `archive/app-linux-synchro/`.

- **Target Platform**: Android (Min SDK: 36, Compile/Target SDK: 36, JVM Target: 17). SDK levels come from the Commons version catalog (`commonsLibs`). Linux app: same JVM target, runs on the JetBrains Runtime 21 (embedded in its package, a `.deb` for amd64), Linux only (KDE Plasma first).
- **Gradle modules**: `:android` (the Android app), `:shared` (Kotlin Multiplatform, targets Android and JVM), `:desktop` (the Linux app, depends on `:shared`), `:scan-core` (image processing of the documents, pure JVM on OpenCV, shared by `:android` and `:desktop`). Tasks without a module prefix (`ktfmtCheck`, `ktfmtFormat`) run on all of them; `assembleDebug`, `testDebugUnitTest`… only concern `:android`.
- **Core Architecture**: MVVM (Model-View-ViewModel) architecture backed by Android Jetpack components (Room, Kotlin Coroutines Flow/StateFlow, ViewModel, Navigation Component, WorkManager), Koin Dependency Injection, with ViewBinding and DataBinding.
- **Key Tenets**: User privacy, offline-first reliability, non-destructive data handling, robust backup/restore mechanisms, and clean Kotlin idioms.

---

## Tech Stack & Conventions

### Language & Tooling
- **Language**: Kotlin 2.4.20 (Standard Kotlin Idioms, Coroutines, Serialization).
- **Build System**: Gradle Kotlin DSL (`build.gradle.kts`), Android Gradle Plugin 9.4.1, KSP (`com.google.devtools.ksp`) for Room compiler.
- **Dependency Injection**: Koin 4.x (`io.insert-koin`) with Koin Compiler Plugin (`io.insert-koin.compiler.plugin`).
- **Code Formatter**: `ktfmt` with Kotlin standard style (`kotlinLangStyle`), on the four modules (pre-commit hook `.scripts/pre-commit`; it also formats the source folders of `scan-core/src/` that `ktfmtCheck` doesn't see, `pdfbox/`, `crop/`…: run `:scan-core:ktfmtPrecommit` or commit through the hook).
- **Linux app**: Compose Multiplatform 1.12.2 (Compose Desktop, Material 3 under the theme of Commons), SQLite with whole-file encryption (`io.github.willena:sqlite-jdbc`), zip4j for backups, Apache PDFBox 2.0 for the PDF of a document (the same writer as Android over pdfbox-android, see "Documents"), no other UI or D-Bus library.

### UI Framework & Conventions
- **UI System**: Android Views (XML layouts) on the local Commons library (`../commons`, branch `klaver`, composite build) and its shared design: `NotesApplication` extends `FossifyApp`, activities extend `BaseSimpleActivity` (through `LockedActivity`), `AppTheme` extends `AppTheme.Base`. Use Commons styles (`Widget.Ardoise.*`, `TextAppearance.Ardoise.*`, `SettingsHolder*`), tokens (`@dimen/ardoise_*`, `@color/ardoise_*`, theme attributes), dialogs (`ConfirmationDialog`, `Context.alertDialogBuilder()`), snackbars (`showUndoSnackbar`) and icons (`ardoise_ic_*`, aliases in `values/ardoise_icon_aliases.xml`, white symbols tinted where used). Never copy a token value, a Commons resource or a Commons screen into Notes, and never mask a Commons resource with a Notes resource of the same name: change Commons instead (separate commit on `klaver`).
- **View Binding**: ViewBinding and DataBinding enabled (`buildFeatures { viewBinding = true; dataBinding = true }`).
- **Navigation**: Jetpack Navigation Component with NavHostFragment and XML navigation graphs (`navigation.xml`).
- **Lists**: `RecyclerView` using custom ViewHolders (`*VH`), ListAdapters / custom Adapters (`*Adapter`), and `ItemTouchHelper` for drag-and-drop / swipe interactions.
- **Linux app UI**: Compose Desktop on the shared design, generated from `../commons` at each build (`:desktop:generateArdoise`, into `desktop/build/generated/ardoise`): theme `ArdoiseTheme`, components `Ardoise*` (`desktop/…/desktop/ardoise/`), tokens and icons (`ArdoiseColors`, `ArdoiseDimens`, `ArdoiseTextStyles`, `ArdoiseIcons`, `NotesIcons`), texts with `stringResource(Res.string.x)` taken from the strings of Notes Android (and of Commons). Never copy a token, an icon, a string or a font into `desktop/`; a text only the computer uses goes into `android/src/main/res/values*/strings.xml` too (commented blocks "app PC", keys `desktop_*`, unused on the phone). Each screen has a model holding its state (`MainModel`, `NoteEditorState`, `ListEditorState`) tested without UI; composables only read its `StateFlow`s and call it. Details: `archive/app-linux-synchro/08-design-compose.md`.

### State Management & Concurrency
- **State Holders**: `AndroidViewModel` / `ViewModel` subclasses handling business logic and exposing observable state (injected via Koin `viewModelOf` / `viewModel`).
- **Observables**: Kotlin Coroutines `StateFlow` and `MutableStateFlow` (`asStateFlow()`).
- **Async & Concurrency**: Kotlin Coroutines (`viewModelScope`, `CoroutineScope`).
- **Dispatchers**:
  - `Dispatchers.Main`: UI interactions and StateFlow emissions.
  - `Dispatchers.IO`: Database operations, disk I/O, file exports/imports, compression, encryption.
  - Always handle coroutine exceptions using `CoroutineExceptionHandler` or try-catch blocks around suspend calls.

### Database & Storage Patterns
- **Database**: Room Database (`NotesDatabase`, versioned with KSP schema exports in `android/schemas/`). The oldest database the app updates is the version 15 (the migrations of before and their schemas are gone, 22b of `archive/document-scanning`): an older one fails to open and is kept, never a destructive migration.
- **Encryption**: Optional SQLCipher database encryption (`net.zetetic:sqlcipher-android`) and AndroidX Security EncryptedSharedPreferences for sensitive settings.
- **Storage Strategy**:
  - Internal storage for private app data and default SQLite database.
  - Optional external storage mode (`dataInPublicFolder`).
  - Strict WAL checkpointing (`pragma WAL_CHECKPOINT(FULL)`) before any database export, backup, or replacement.
- **Sync tracking (database version 14, 15 for the paired devices, 16 for their marks)**: SQLite triggers (`data/sync/SyncTracking.kt`, installed each time the database is opened) keep, next to the notes and the labels, a global identity and a revision for each one (`NoteSync`, `LabelSync`), a trace of each one deleted for good (`DeletedNote`, `DeletedLabel`), a counter of changes (`SyncState`) and the SHA-256 of the attachments (`AttachmentHash`), for the synchronisation between devices. `BaseNote` and `Label` are unchanged. Read and write these tables through `SyncDao` only; changes received from another device are applied in `NotesDatabase.applyRemoteChanges`. Never save a note with `INSERT OR REPLACE` (`BaseNoteDao.insert` updates the note if it exists). Each note has a revision of its own: never give one revision to several notes (the synchronisation sends the notes by revision and goes on "after the revision of the last note sent"; `SyncTracking.heal`, run when the triggers were missing and before each session, gives a revision of its own to each note that shares one, sous-étape 26). Details: `archive/app-linux-synchro/03-android-preparation-synchro.md`.
- **Documents (database version 16, schema 4 of the Linux app)**: a document is a note of type `DOCUMENT` (`Type` on Android, `NoteType` in `:shared`): a title and a text as a note, plus `pages`, a list of `NotePage` of `:shared` (the same class on both apps: `BaseNote.pages`, a JSON column written with `SyncFormat.json`; `Note.pages` on the computer). An entry is an image page (original, processed file, settings) or a whole imported PDF (one entry of `pageCount` pages: the number of pages of a document is `Note.pageCount`, never `pages.size`). Everything heavy is a file, an attachment like the others (`Images/`, `Files/`), written once and never changed: working a page again writes a new processed file. The text read from a page (OCR, or the text of a PDF) is a file too (`PageTextFile`, JSON, with the place of each word), named by the page (`PageTextRef`); the search reads a local index derived from these files (table `PageTextIndex` on both apps, kept by `PageTexts`), never exchanged. "OCR to do again" is computed, not stored (`NotePage.needsText`: the text was not read from the file now shown, `NotePage.fingerprint`). Rules: the files a note names are told by `Note.attachmentKeys()` only (pages included; a file left out of a list of the files of the notes is taken for a file without note and deleted); write the pages through `DocumentPages` (Android `data/document/`, Linux app `data/`), one transaction that reads then writes, a writer in the background (the OCR) never writing into a note an editor holds (`PageTextWrite.HELD`) nor a text read from a page that changed since (`PageTextWrite.CHANGED`); a document is never converted (no "Convert" in its menus) and never shown by a widget; its TXT, Markdown, HTML and JSON exports hold the text of its pages (`DocumentExportText` of `:shared`, read from the files of the texts, the same on both apps), the JSON import makes it a note holding that text (`importedFromJson`), the check for duplicates compares its pages (`PageDuplicates`). A document is synchronised as a note is, with its pages and their files (exchange format 3, see "Synchronisation"), and goes whole into the backups of both apps and back (sous-étape 07): the files of its pages are in the folders of the attachments of the archive (`Images/`, `Files/`), a restore adds a document as it adds a note (under its identity and the names of its files when the device doesn't know it, else as another document with files of its own; never over a document the device has), the files of the pages of a restored note are renamed by `withFilesRenamed` of `:shared` only (a text stays the text of its page; a page keeps what is left of its files and goes only when nothing of it is left to show), and the text of the pages restored is indexed at once. A document is never split when its text is too long (cut at the limit of the app at a restore). An app of before the documents restores a document of a backup as a note (title and text), the backup itself is unchanged. On Android, the overview and the hidden notes have a third tab, Documents, with the card of a document (top of its first page, number of pages, "PDF", text read from its pages; `BaseNoteVH`, `DocumentCards.kt`), and its button "New document" opens a sheet whose rows all go through `MainActivity.startNewDocument` (sous-étape 08). A document opens in its own editor on Android (`EditDocumentActivity`, sous-étape 09; every point that opens a note goes through `Type.editor`): the editor of the notes (title, formatted text, labels, colour, reminders, archive, bin, hiding, the rules of the synchronisation) with its pages in Compose around the text (`presentation/view/note/document/`); the pages are written at once by `DocumentPages` and shown by `showStoredChange`, the save of the text merges with them, and an editor keeps the type of the note it read (never a conversion). The pages come in through `EditDocumentActivity.addPages` (scan 10–11, imports 13). Imports (sous-étape 13, `data/document/imports/`, `DocumentScanner.import`): images of the gallery by the photo picker of the system and PDFs by its selector of documents (no permission of the storage), and the images and PDFs shared to the app (`SEND`, `SEND_MULTIPLE`: a target "Notes document" of its own, `EditDocumentActivity` exported, next to that of a note) make a new document; an image is kept as it is (JPEG, PNG, WebP; another format written as a JPEG) and processed as a photo of the camera (its EXIF orientation as its rotation), then the review opens; a PDF is copied byte for byte as one entry, its text taken out by pdfbox-android (`PdfBoxReader`) and written at once (pages without text `origin = NONE`, `partial`: left to the OCR), said "processing" meanwhile; its pages are drawn by `PdfRenderer` (`PdfPageRenderer` from Koin, a fake in the tests) in the editor and on the card (`PdfCardImages`, Glide). The camera (sous-étape 10) is shown over the editor of the document: each photo is a page at once, its JPEG kept as the camera gave it, then processed in the background (`DocumentScanner`, `processCapture` of `:scan-core`, high quality); a page that waits for its processing has `settings` and no `processed` file (`awaitsProcessing`; an image imported too), an image kept as it is, never processed, has no `settings`; the rotation of a page is counted from the pixels of its original, never from its EXIF (`decodeOriginal`). "Finish" of the camera opens the review of the pages (sous-étape 11, `EditDocumentActivity.finishScan`); a page is worked again (rotation, crop with its loupe, colour mode, the same tools in the review and on a page opened) from its original only, never from its processed file (`DocumentScanner.rework`, `reworkPage` of `:scan-core`, the same rule as the PC), one at a time, written only if the page did not change meanwhile (`DocumentPages.reworkProcessed`); its text stays and is to read again (`needsText`). The text of the pages is read on the phone by Tesseract (sous-étape 12, `data/document/ocr/`, `PageTextReader` from Koin, started by `NotesApplication`; French and English embedded, copied out of the APK into `noBackupFilesDir/ocr/`; other languages downloaded on demand, sous-étape 16: Settings › Documents › "Text recognition languages", `OcrLanguagesFragment` in Compose, `OcrLanguageCatalog` (the languages of FairScan with the size and SHA-256 of each file at the pinned commit, made by `scripts/ocr-languages-table.sh`), `OcrLanguageDownloader` (the only request of the app beyond the local network: HTTPS, no redirection, file checked before it is put in place, a download belongs to its screen and is cancelled when it is left), put beside the embedded ones, out of the backups and the synchronisation; every language there is read, none to choose (design M7 A)): every page of a document out of the bin whose `needsText` is true and whose file is here, never a photo that waits for its processing nor a page the scan works on, in the background of the app and, when it is not on screen, by a WorkManager job without notification (`PageTextWorker`, unique work `com.klaver.notes.PageText`); its text and the place of each word are written by `DocumentPages.writeReadText`, only on the page as it was read (same fingerprint, same text), on behalf of the editor of the document when it is open, else never into a note an editor holds. The PDF of a document (sous-étape 14) is never kept (D3): it is made at the export or at the opening by one writer for both apps, `DocumentPdfWriter` (`scan-core/src/pdfbox/`, package `com.klaver.notes.documentpdf`), a source compiled by `:android` over pdfbox-android and by `:desktop` over Apache PDFBox 2.0, the classes of PDFBox named by type aliases of each app (`documentpdf/PdfBoxLibrary.kt`: never import a class of PDFBox in that source, add its alias to both files); its rules are in `:shared` (`pdfPlan`), its images, sizes and text layer in `:scan-core` (`com.klaver.notes.scancore.pdf`), and its tests are one source too (`scan-core/src/pdfboxTest/`, run by both apps and on the Pixel 7, `document-pdf.digest` recorded with `NOTES_RECORD_FIXTURES=1`): the same document gives the same PDF on both apps. The PDF and the images that leave the app say nothing of themselves (P8 of 21c): no properties (`/Info`) nor XMP in the PDF, nothing of an imported PDF (a document that is one imported PDF is that PDF merged alone, in clear; but a **signed** one, `/Sig` with a `/ByteRange`, which is exported byte for byte, its signature valid: C3 of 21e) nor of a photo (`imageWithoutMetadata` of `:scan-core`: no EXIF, XMP, comments; for the JPEG of the pages and "Save the image…" too); the files kept by the app are never changed. Entry points: `DocumentPdfs` (Android `data/document/pdf/`, PC `desktop/…/scan/`). On Android (sous-étape 15), the icon "share" of the editor of a document (and "Share" of a list) opens its screen "Export" (`DocumentExportScreen`, a layer of the editor): its PDF or the JPEG of its pages (`DocumentExports`, `data/document/export/`), in a quality chosen (Low, Balanced, High; by default the setting `documentExportQuality` of `NotesPreferences`, which the PC reads too), shared (`SEND`), saved by the selector of the system or opened with another app (`VIEW`), the copies for another app in `cache/exported/documents/` (FileProvider) deleted when the screen closes; the TXT, Markdown, HTML and JSON exports of a document put its PDF beside its file, in the folder chosen (D29: a document alone asks for a folder, `ExportMimeType.needsFolder`), and its export "PDF" is the PDF of its pages, never its text printed. On the PC (sous-étape 17) the menu has "Documents" after "Lists" (with its count, Ctrl+3) and its column "Import…" (the file dialog of the system, `PickKind.DOCUMENTS`) instead of "New note"; the card of a document (`NoteCard`: top of its first page, number of pages, "PDF", text read in grey; a row in the list view; the first page of a PDF drawn by PDFBox in `Thumbnails`, never kept for a hidden one) is mixed with the notes elsewhere, the hidden notes have a tab Documents; files dropped on the window show two zones (`DocumentDropZones`: "New document" on the column of the documents, "Add to" on the tab of a document; a `DragAndDropTarget` of Compose is made once, `remember`ed, never again by a recomposition: Compose only gives the drag to the targets that took it when it started, a new one made the window refuse the files, P6 of 21c); the imports (`desktop/…/scan/DocumentImports.kt`, `DocumentImporter`) follow those of Android: an image kept as it is, processed by `processCapture` on the whole image (no model on the PC), its text left to the phone; a PDF kept byte for byte, its text taken out by `PdfDocumentText` (`scan-core/src/pdfbox/`, the same source as Android) and written by `pdfImportText` of `:shared`. On the PC (sous-étape 18) a document opens in a tab of the editor, always to read (`desktop/…/editor/document/`: `DocumentViewer`, `DocumentViewerState` kept in `EditorTab.viewer`, out of the composition): its pages as in a reader of PDF (pages of imported PDFs drawn by PDFBox, `DocumentPageImages`, never kept for a hidden document), the zoom, "Edit pages" (the edition mode: strip of the pages, page in big, text in two tabs; the tools of a page come in 19), the panel of the note (its title, labels and text are those of the `NoteEditorState` of the tab, with every rule of the editor; the recognized text read-only and copiable); its menu exports the PDF (`DocumentExports` in `desktop/…/scan/`, the quality asked in a dialog or not, default in Settings › Documents under the key of Android `documentExportQuality`), the JPEG of its pages, and opens the PDF with the default app (a file of `PrivateTemp` only, then `LocalFileOpener`); the TXT, Markdown, HTML and JSON exports of the PC put the PDF of a document beside its file (D29). On the PC (sous-étape 19) the pages are worked again in the edition mode of that tab (`DocumentReworks` in `desktop/…/scan/`, `PageReworkState` and `PageReworkView` in `editor/document/`): the tools of a page (rotate, colour mode, "Rework the page…": the photo with its frame, handles and a loupe, "Detect" by classical OpenCV, `findPageOnPhoto` of `:scan-core`, no model on the PC (D10); delete; on an imported PDF only its page, on both apps: the PDF written again without it as a new file by `PdfPageRemoval` of `scan-core/src/pdfbox/`, its text without that page, written only if the entry did not change meanwhile, `withPdfPageRemoved` of `:shared`, P9 of 21c), the order by dragging in the strip; a page is always made again from its photo by the same code as the phone (`reworkPhoto`; what the crop does without its screen is shared by both apps in `scan-core/src/crop/`, compiled by each over its Compose, as `src/pdfbox/`), written only if the page did not change meanwhile (`DocumentPages.reworkProcessed` of the PC), its text kept and to read again by the phone (D25); the same settings give the same page on both apps (`PageReworkContract`, pages of reference in `scan-core/src/fixtures/`, compared on the Pixel 7 by `PageReworkDeviceTest`). Details: `docs/agent/documents-scan.md`.
- **Type Converters**: `Converters.kt` converts complex models (spans, attachments, folders, reminders, labels) to/from JSON strings.
- **Legacy NotallyX identifiers (never rename)**: the app was renamed from NotallyX (package `com.philkes.notallyx`) to Notes (`com.klaver.notes`) while already installed with real data. These values are persisted on devices, in backups or by the system and must keep their old spelling: `NotesDatabase.DATABASE_NAME` (`NotallyDatabase`), backup file names `NotallyX_AutoBackup*` / `NotallyX_Backup_*`, the Keystore alias `notallyx_database_encryption_key`, the log file `notallyx-logs`, the WorkManager unique work names `com.philkes.notallyx.AutoBackupWork` / `com.philkes.notallyx.AutoRemoveDeletedNotes`, the preference value `START_VIEW_UNLABELED`, intent actions/extras (`com.philkes.notallyx.ACTION_*`, `notallyx.intent.extra.*`) and notification tags/groups (`notallyx.notifications.*`). `workerModule` (`di/AppModule.kt`) maps the old worker class names still stored by WorkManager to the current workers. WorkManager is set up by Koin (`workManagerFactory()` in `NotesApplication`), its androidx.startup initializer is removed in the manifest: with it, the default factory created the workers and could create neither these old names nor a worker whose constructor takes more than `(Context, WorkerParameters)` (`WorkerFactoryTest`, sous-étape 16b).

### Shared Code, Synchronisation & Linux App

Rules for the code shared by both apps:
- **Where it goes**: `shared/src/commonMain` is pure Kotlin (no JVM, no Android): the note as the devices exchange it, the exchange format, the merge, the session of the synchronisation. `shared/src/jvmCommonMain` holds what needs the JVM but serves both apps (transport and TLS, the runner of the synchronisation, the reading of HTML and Markdown, the dates of the reminders). Never put Android or desktop code in `:shared`. The image processing of the documents (OpenCV) is the separate module `:scan-core` (pure JVM, same rules): see below.
- **Behaviour that exists on both sides is changed on both sides, with its tests**: the lists (`ListManager` ported to `desktop/…/editor/list/`), the dates of the reminders (`ReminderTimes` / `ModelExtensions.kt`, compared by `SharedReminderTimesTest`), the backup format (`AndroidDatabase` follows the Room schema), the dates of a save (`Note.datedForSave`).
- **Exchange format**: a property the devices must share goes into `Note` and both conversions, following the versioning rules of `SyncFormat`; old versions must still be read. Any change of `SyncSession` keeps `SyncSessionSimulationTest` green.
- **Tests**: `./gradlew :shared:allTests` (JVM and Android targets), `./gradlew :desktop:test`, `./gradlew :desktop:verifyRoborazziJvm` (screenshots of the Linux app, light and dark, in `desktop/src/screenshots`). Tests of the Linux app never touch the session of the user: no real D-Bus bus, wallet, notification, microphone, speakers, file dialog, browser or clipboard (fakes or a private `dbus-daemon`), always a temporary data folder.
- **Trials**: the Linux app runs on an isolated data folder (`--data-dir`) marked as a folder of a trial (`--trial` at its first launch; only there are the trial commands of `--control` and `--sample-data` taken, `NotesStorage.isTrialDirectory`), never on `~/.local/share/com.klaver.notes`; it is driven by `--control` commands (`ControlSocket`), the phone by the debug receiver `SyncDebugReceiver` (`android/src/debug`, debug builds only). End-to-end trials: `scripts/sync-e2e.sh`, `scripts/backup-e2e.sh`.

The parts, from the shared code to the Linux app:
- **Shared models and merge (`shared/`, module `:shared`)**: pure Kotlin (Kotlin Multiplatform) that Android and the Linux app must understand alike: the note as the devices exchange it (`Note`, converted from and to `BaseNote` by `data/sync/SharedModels.kt`), the versioned exchange format (`SyncFormat`, `SyncMessage`) and the three-way merge (`mergeNote`, `mergeLabels`). `BaseNote` and the Room database stay those of the Android app. A property added to `BaseNote` that the devices must share is also added to `Note` and to both conversions, following the versioning rules of `SyncFormat`. The pages of a document are the exception that needs no conversion: `BaseNote.pages` and `Note.pages` hold the same `NotePage` (see "Documents" above). Details: `archive/app-linux-synchro/04-shared-modeles-fusion.md`.
- **Transport and pairing between devices (`shared/src/jvmCommonMain`, package `shared.transport`)**: how the phone and the Linux app find each other on the local network, get paired and talk: TCP port 47231, TLS 1.3 where each device shows a certificate of its own key, pairing by comparing a six-digit code on both screens, then channels opened to paired devices only (and one made to tell a device that it is forgotten, `ChannelPurpose.FORGET`) (`SyncClient` on the phone, `SyncServer` on the computer, `SyncConnection` for frames of text and bytes, `PairedDeviceStore`). On Android: `data/sync/transport/` (`SyncDevices` from Koin, identity in the Android Keystore, discovery with `NsdManager`, `NetworkPermissions`) and the screen "Devices" (`DevicesFragment`, `DevicesViewModel`, opened from the settings). The app never listens on the network and has no foreground service; it only reaches paired devices of the local network, and, only when the user asks for it on the screen of the languages of the OCR, GitHub to download one language (`OcrLanguageDownloader`: HTTPS, a fixed URL at a pinned commit of `tessdata_fast`, SHA-256 checked; never by itself, in the background nor at the start; see "Documents"). Never log what the devices exchange. Details: `archive/app-linux-synchro/05-transport-appairage.md`.
- **Synchronisation (`shared/…/sync/engine`, `android/…/data/sync`, `desktop/…/sync`)**: the same session runs on both devices (`SyncSession`, pure Kotlin: hello, labels, notes by revision, acknowledgements, files by fingerprint, "settled"), driven on a channel by `SyncRunner`, over a `SyncStore` (`AndroidSyncStore` on Room, `DesktopSyncStore` on the desktop database, `MemorySyncStore` as reference and in tests). On Android, `SyncManager` decides when: a channel kept open while the app is on screen, a short flush when it is left, `SyncWorker` jobs (expedited once, periodic 15 min on Wi-Fi) otherwise; never a foreground service nor a notification. Database version 15 adds what is kept per paired device (`SyncDevice`, `SyncNoteBase`, `PendingAttachment`). Rules: an editor holds its note (`NotesBeingEdited` on Android, `NotesDatabase.editing` on the desktop) only while it has changes not saved yet (and while it opens, on Android), so that what is received for it then waits; otherwise what is received is written at once and the open editor merges it into what it shows (`EditActivity.showStoredChange`, `NoteEditorState.onStored`; sous-étape 27), and a save of an editor merges with a version written since it read the note, never writes over it (`NoteModel.write`, `EditorStore.save`); any change of `SyncSession` must keep `SyncSessionSimulationTest` green (two devices, any order, cuts); an editor gives its note back on another thread than the session, at any moment: the versions received for a note are still merged in the order they were sent, one waits as long as an older one of the same note waits (`SyncSession.processReceived`, `SyncReleaseOrderTest`, sous-étape 28; merged out of order, a device lost its own change silently); a known limit: versions of one note that cross on the channel can double lines that both versions already held (never a loss; `SyncOnceSimulationTest`, ignored, is its measure; `archive/app-linux-synchro/28-relecture.md`); never write a note received with a DAO outside of `AndroidSyncStore`; an editor declares the note it holds **before** it reads it (`NoteModel.prefetch` / `setState`, `BaseNoteDao.getForEditing`) and `applyIncoming` refuses, in its own transaction, a note that is held; never run two sessions with the same device at the same time (`sessionLocks` in `SyncManager` and `SyncService`); a `SyncStore` gives each note a revision of its own, and the session never cuts a message of notes between two notes of the same revision (`SyncSession.wholeRevisions`, `SyncSharedRevisionTest`; `archive/app-linux-synchro/26-depannage-synchro-partielle.md`); what reads a note then writes it whole without an editor does both in one transaction (`WidgetProvider.checkItem`); never answer "not paired" (`Refusal.UNPAIRED`) while the list of the paired devices can't be read (`PairedDeviceStore.canBeRead`, `Refusal.UNAVAILABLE`). A device forgotten keeps what the other one knew of it (state, bases, traces of deletion) for three months (`FORGOTTEN_DEVICE_KEPT_MILLIS`, the date is kept by `PairedDeviceStore.forgotten`): paired again within that time, it picks up where it stood and nothing deleted meanwhile comes back; after it, what was kept is erased and everything is compared again; traces are purged up to the lowest acknowledgement of the devices paired or kept. An older copy of a database put back (a backup of the system, the file of the database of the phone replaced) is told from what each device keeps of the other (`SyncPeerState.sentRevision` and `seenRevision`, kept by the Linux app since its schema 3 and by the phone since its database 16: `SyncDevice.sentRevision`, `seenRevision`, written by `AndroidSyncStore.sent` and `applyIncoming`; `SyncHello.sent`, `seen`, `acknowledged`, exchange format 2): both devices then compare everything again, nothing is written over. The two limits known until the database 16 (the database of the phone replaced by an older copy and written past its revisions of before; the computer put back while the phone held a message applied in part) are closed: `SyncKnownLimitsTest` (`:shared`) and `SyncPhoneMarksTest` (Android, over the real database) are their tests of non-regression, never to "fix" by weakening them or `SyncSessionSimulationTest`. A row of `SyncDevice` migrated from the database 15 has no mark until the next synchronisation: nothing is told from a mark that is `null`. Documents are exchanged since the exchange format 3 (sous-étape 06 of `archive/document-scanning`); the format is now 4 and readable since 3 (`SyncFormat.VERSION = 4`, `READABLE_SINCE = 3`: the 4 only adds what is left to exchange, for the progress, and an app of the format 3 ignores it): an app of before would read a document as a note and send it back without its pages, so the two apps refuse the session and each screen "Devices" says which app is to update ("Synchronisation stopped" and a banner `warning` under the device, `ArdoiseBanner`; "To update" in the menu of the computer: C4 of 21e; `SyncFailure.UPDATE_THIS_APP` / `UPDATE_OTHER_APP`; a session that fails on the versions still sends its hello, `SyncSession.partingHello`, so that both devices know; the message stays shown while the phone tries again, `SyncProblem.isVersion`). A change of the notes an older app would lose raises `READABLE_SINCE` the same way; older formats are still read (`OLDEST_READ`). The files of the pages (original, processed page, PDF, file of the text) go by fingerprint like any attachment, nothing of the protocol is theirs. The pages are merged by `mergePages` (`shared/…/merge/PagesMerge.kt`): entries named by their id, added and removed as a set (a page removed on one device and worked again on the other stays; a text read in the background doesn't keep a page removed), their order by `mergeOrder`, the image of a page (`processed` with its `settings`) and its text apart; a page worked again on both devices keeps the most recent image only, the one of the version changed last (C1 of 21e, the choice of the user; the same image whatever the order of arrival), and without a base (devices paired again) both, as two entries; "OCR to do again" is never exchanged, it is computed from the merged page. Any change of the merge of the pages keeps `PagesMergeTest` and `SyncSessionSimulationTest` (which holds documents) green. On Android the files of the pages a version received names no more are deleted (`AndroidSyncStore.dropPageFiles`). A note deleted for good on one device while versions sent by the other one were not read there yet is not deleted on the device that sent them, when one of these versions is not the note both held (`SyncSession.plan`, `SyncDeletionCrossedTest`: the note ended on one device only; versions sent again unchanged don't keep it, the two devices would answer each other for ever). A limit found then, older than the documents: when every message crosses another one, round after round, a few scenarios never come to rest (`SyncSessionSimulationTest.changesInAnyOrderWhenEveryMessageCrosses`, ignored, is its measure). A channel is lost when no byte moves for 45 s in either direction (`TransportTimings.idleMillis`; a long frame that keeps moving on a slow network is not), then opened again and the file on its way is taken up where it stopped; the screens "Devices" show how far the whole exchange is, notes and files in both directions (`SyncProgress.amount`, `SyncAmount`; `filePercent` only remains for the tests of the engine). When a synchronisation is slow or hangs, measure the network first (`archive/app-linux-synchro/07b-depannage-synchro-lente.md`). Details: `archive/app-linux-synchro/07-synchro-bidirectionnelle.md`.
- **Image processing of the documents (`scan-core/`, module `:scan-core`)**: the `imageprocessing` module of FairScan v2.4.0 (commit `1f0fce5`) copied once (package `org.fairscan.imageprocessing`, FairScan copyright headers kept in each file; never put that header on a file of Notes; credits of the code taken in `CONTRIBUTORS.md`, "Documents and scan"; every component and its license in `Credits` of `:shared`, see "Credits and licenses" below), with its tests: detection of the document, perspective, filters and colour modes, bitonal packing, help to the OCR. Pure JVM over the Java API of OpenCV, never Android nor desktop code. OpenCV: the jar of openpnp 4.9.0 for the module and the Linux app, excluded by `:android`, which takes OpenCV Android 4.12.0 (`OpenCVLoader.initLocal()`, natives `arm64-v8a`, not under Robolectric). The Linux app loads the native library from a file only (`desktop/…/desktop/scan/OpenCvNative`, property `notes.opencv.library`: `build/native/` from Gradle, `native/` of the package), never with `nu.pattern.OpenCV.loadLocally()`, which extracts it in `/tmp`. Details: `docs/agent/documents-scan.md`.
- **Database of the Linux app (`desktop/…/desktop/data/`)**: the desktop app has its own storage, not Room: one SQLite file encrypted as a whole (SQLCipher 4 format, JDBC driver `io.github.willena:sqlite-jdbc`), attachment files encrypted on disk (`AttachmentStore`), and one master key kept by KDE Wallet for the user's data folder or by a `rw-------` file otherwise (`KeyVault`; a key of the user's folder put in a file for want of a wallet moves to it once it answers; trials and tests always use the file, never the user's wallet); the data folder is `rwx------`. A note is the shared `Note` stored as JSON under its global identity (`StoredNote`). The tracking of the changes has the same meaning as on Android but is done in Kotlin: write notes and labels through `NotesWriter` only (`NotesDatabase.write { }` / `writeBlocking(origin) { }`), never with SQL elsewhere. The interface reads with the `observe…` flows and the `suspend` functions, never with the blocking ones. A change of the tables is a new entry of `Schema.MIGRATIONS` and a new `desktop/schemas/<version>.sql` (version 4 now); never delete a database or a key that can't be read. The app only changes the rights of the folders that are its own (`prepareDataDirectory`): never those of an existing folder given by `--data-dir`. Details: `archive/app-linux-synchro/06-desktop-base-donnees.md`.
- **Main screen of the Linux app (`desktop/…/desktop/main/`)**: `MainModel` holds the state and the actions of the main window (screens, search, selection, "Undo", the tabs of the editor), as the view models of the main screen of Android; the composables only read its `StateFlow`s and call it. The window has three zones (nouveau design): the menu on the left (`NavigationMenu`: notes, lists, reminders, labels, archived, bin, hidden notes, settings, devices, with their counts), the column of the notes and the editor of the tab shown beside it; settings, devices and labels take the place of both; a narrow window folds the menu to its icons, then shows the editor in place of the column (`FrameLayout` in `App.kt`). Same rules as Android (sections, sort, what a move does to `modifiedTimestamp`, hidden notes never listed, "Reminders" only once a note has one, labels hidden from home left out). Nothing of the frame is refreshed by hand: counts, labels, the state of the devices and the open card follow the database and `SyncService.state` (a label renamed or deleted by the phone is followed by the screen that shows it; the dates of the document are read again each minute then at midnight); a new piece of data is read by a flow, never once. Details: `archive/app-linux-synchro/09-desktop-ecran-principal.md`.
- **Editor of the Linux app (`desktop/…/desktop/editor/`)**: `NoteEditorState` holds the note of the editor (title, text and its formatting as `StyleRun`s that follow the text as the spans of Android do, undo history) and saves it with the dates of the Android editor (`Note.datedForSave` in `:shared`); `NoteEditor` is its screen. The editor holds its note (`database.editing`) only while it has changes not saved yet, merges what changes the note in the database meanwhile (a version received from the phone included: shown at once), and saves through `EditorStore` only (a save merges, never writes over a change of the database). Several notes stay open at once, one a tab (`EditorTabs` in `MainModel.editors`): the `NoteEditorState` of each tab lives there, out of the composition (never `remember` one in a composable), so that a tab that is not shown still saves and follows its note; a tab is saved when it is left and when it closes (the window closed: `MainModel.closeEditors`, last saves in `PendingWrites`), a note is open once, the tabs of the hidden notes close when these are locked again. Details: `archive/app-linux-synchro/10-desktop-editeur-texte.md`, `archive/design/app-linux/implementation/03-modele-onglets.md`.
- **List editor of the Linux app (`desktop/…/desktop/editor/list/`)**: the rules of the lists are a port of the `ListManager` of Android (`ListManager.kt`, same functions, positions and orders, without the views), tested by the tests of Android ported (`ListManager*Test`); a change of the behaviour of the lists is made on both sides, with its test. `ListEditorState` is what the screen shows and asks, `ListEditor.kt` the screen (drag and drop, keyboard). `Note.items` stays in the order of the list: `openList` / `toNoteItems` convert as `toBaseNote` / `toNote` do. An item without text is not an item of the note on either side (never saved nor sent, but an empty task that has subtasks; `ListEditorState.noteItems`, `NoteModel.getBaseNote`), and the empty item being written stays on screen with the cursor when a version of the other device is shown (`load` of both sides, sous-étape 28). Details: `archive/app-linux-synchro/11-desktop-editeur-listes.md`.
- **Attachments of the Linux app (`desktop/…/desktop/attachments/`, `editor/AttachmentsController.kt`)**: images, files and recordings of the editor, as Android: the formats Android takes (PNG, JPEG, WebP images; recordings in AAC/MPEG-4 `.m4a`, encoded and decoded by the system `ffmpeg`, WAV without it). The files stay encrypted in `AttachmentStore`; a copy in clear only ever goes to `PrivateTemp` (memory of the session, else `/dev/shm`, user only, emptied at stop). Tests and trials never use the microphone, the speakers, a file dialog or another application: `LocalAudioDevices`, `LocalFilePicker` and `LocalFileOpener` are replaced by fakes (synthetic sound, silent output). Details: `archive/app-linux-synchro/12-desktop-pieces-jointes.md`.
- **Hidden notes and lock of the Linux app (`desktop/…/desktop/lock/`)**: the hidden notes and the lock of the app open with the password of the Linux session, asked by polkit (`pkcheck`; the agent of the desktop shows the dialog, the app never sees the password; actions in `desktop/polkit/com.klaver.notes.policy`, installed by the user or the package, never by an agent). `NotesLock` holds both locks (hidden notes locked again when their screens are left, the window minimised, after 2 minutes without use; app lock off by default, with its delay). The hidden notes are only read once unlocked (`NoteQuery(hidden = true)` in `MainModel.hiddenNotesOf` only), and their images are never kept in memory (`Thumbnails`: `keep = false`, `mayKeep`, `forget`). Tests use `FakeAuthenticator`, never the real password. Details: `archive/app-linux-synchro/13-desktop-notes-masquees-verrouillage.md`.
- **Settings of the Linux app (`desktop/…/desktop/settings/`)**: the screen of the settings as Android's (appearance, language, devices, security of the 13, data folder, export / import / reset), kept in `<data folder>/settings.json` by `SettingsStore` under the keys and in the format of `NotesPreferences` (`AppSettings`: a file exported by one app is imported by the other). A new section is a `SettingsSection` in its own file, listed in `SettingsSections.all`, with its own `SettingKey`s (backups, desktop and reminders are made so). The view, the sort and the tabs of the main screen are kept there. Details: `archive/app-linux-synchro/14-desktop-reglages.md`.
- **Desktop integration of the Linux app (`desktop/…/desktop/integration/`)**: the app lives in the system tray (`StatusNotifierItem` and its `com.canonical.dbusmenu` menu, over a small D-Bus implementation of its own in `integration/dbus/`, no library), keeps running and synchronising when its window is closed, runs once a data folder (a second launch hands over through `control.sock`), starts with the session from its settings (`--background`, XDG Autostart entry copied only when the user turns it on), and is packaged as a `.deb` by `:desktop:packageDebian` (jlink runtime, jpackage launcher, `.desktop` entry, icon generated from the Android launcher icon, polkit action). Tests use a private `dbus-daemon`, never the session bus; trials never write to `~/.config/autostart` nor install the package. Details: `archive/app-linux-synchro/16-desktop-integration-paquet.md`.
- **Backups, imports and exports of the Linux app (`desktop/…/desktop/backup/`)**: the backups of the PC have the format of Notes Android in both directions (`BackupArchive`: a ZIP of zip4j, AES with a password, holding the Room database `NotallyDatabase` written and read by `AndroidDatabase`, `appearance.json` and the attachment files under `Images/`, `Files/`, `Audios/`). A restore (`NotesRestore`) only adds: a note keeps the identity of the backup when the computer doesn't know it, else it is another note (decided in the transaction that writes: a note received meanwhile is never written over); never write over or delete a note there. The copy of the database in a backup of Android (`copyDatabaseForBackup`) leaves out what is kept for the paired devices (`SyncDevice`, `SyncNoteBase`, `PendingAttachment`). `BackupService` runs the automatic backups with or without a window (`NotallyX_Backup_<date>.zip`, `NotallyX_AutoBackup.zip`: names never renamed). Nothing of the notes goes in clear to the disk on the way (database of a backup in `PrivateTemp`, attachments as streams); the password of the backups is never in `settings.json`. A new version of the Android database is also a change of `AndroidDatabase` (`AndroidDatabaseTest` tells) and of the two reference backups (`DesktopBackupCompatibilityTest` on Android, `AndroidBackupFixtureTest` on the PC, recorded with `NOTES_RECORD_FIXTURES=1`; their dataset holds a document, with its pages, their files and their text). The documents are in the backups as the notes are (`DocumentBackupTest` on both apps, the same cases): see "Documents" above. The reading of HTML and the reading and writing of Markdown are shared code (`shared/src/jvmCommonMain/…/shared/text`): change them there, the Android functions (`HtmlUtils.kt`, `MarkdownUtils.kt`) only convert the spans. Details: `archive/app-linux-synchro/15-desktop-sauvegarde-import.md`.
- **Reminders of the Linux app (`desktop/…/desktop/reminders/`, `integration/DesktopNotifications.kt`)**: the dates of the reminders are computed by `ReminderTimes` of `:shared` (`shared/src/jvmCommonMain/…/shared/reminder`), a port of the functions of Android (`ModelExtensions.kt`, which Android keeps; `SharedReminderTimesTest` on Android checks that both give the same dates): change both together. `ReminderAlarms` notifies the reminders of the folder Notes by the notifications of the desktop (`org.freedesktop.Notifications` through `integration/dbus`), with or without the window; each device notifies its own (setting `desktopReminderNotifications`), an occurrence is notified once, one missed while the app was stopped is notified at its start if less than a day old, a reminder already past when the PC learns of it is never notified; `reminders.properties` of the data folder keeps until when it looked. A hidden note notifies without anything of it. Writing reminders never dates a note (`MainModel.setReminders`, as `updateReminders` on Android). Tests use a fake notifier or a private `dbus-daemon` with a fake server, never a real notification. Details: `archive/app-linux-synchro/17-rappels.md`.

### Credits and licenses
Both apps have a screen "Credits and licenses", opened by a row at the end of their settings (sous-étape 20b of `archive/document-scanning`): Android the `CreditsActivity` of Commons (filled by `NotesApplication`, a `CreditsProvider`), the Linux app `CreditsSettingsSection`. Their content has one source, `Credits` of `:shared` (components, licenses, `SOURCE_URL`, the address of the public repository: the "Source code" row of both screens; an empty one would hide it), with the texts of `shared/credits/` and `LICENSE.md` copied by the builds under `credits/` (assets, resources); the table "Components" of `CONTRIBUTORS.md` is written from it and checked by `CreditsTest`.

### App Documentation
- **Docusaurus Website**: App user and developer documentation is located in `@documentation` (`/documentation`). It is a Docusaurus website containing feature guides, setup instructions, FAQs, settings, security & privacy details, and contribution docs. The Linux app has its own pages in `documentation/docs/linux-app/` (installation, pairing and synchronisation, use, hidden notes, backups, reminders, troubleshooting); the documents have theirs, `documentation/docs/features/documents.mdx` (with the credits of FairScan). Check it with `NO_UPDATE_NOTIFIER=1 npm run build` in `documentation/` (node of nvm; broken links fail the build).

---

## Repository Directory Map

```
Notes/
├── android/                                           # Module :android, the Android app
│   ├── schemas/                                       # Room schema exports
│   ├── src/
│   │   ├── debug/                                     # Debug build only: SyncDebugReceiver (trials driven by adb)
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml                    # Manifest, permissions, activities
│   │   │   ├── java/com/klaver/notes/
│   │   │   │   ├── NotesApplication.kt                # Application entry point & Koin initialization
│   │   │   │   ├── data/                              # Data layer: Room DB, DAOs, entities, importers
│   │   │   │   │   ├── dao/                           # Room DAOs (BaseNoteDao, LabelDao, CommonDao)
│   │   │   │   │   ├── document/                      # Pages of the documents (DocumentPages), index of their text (PageTexts); scan/, ocr/, imports/ (images, PDFs, shares)
│   │   │   │   │   ├── imports/                       # Importers (Google Keep, Evernote, Quillpad, JSON, TXT)
│   │   │   │   │   ├── model/                         # Entities & data models (BaseNote, Label, Attachment)
│   │   │   │   │   └── sync/                          # Sync tracking, AndroidSyncStore, SyncManager, SyncWorker
│   │   │   │   │       └── transport/                 # Devices, identity (Keystore), discovery (NsdManager)
│   │   │   │   ├── di/                                # Dependency Injection: Koin modules (AppModule.kt)
│   │   │   │   ├── presentation/                      # Presentation layer: UI & ViewModels
│   │   │   │   │   ├── activity/                      # Activities & Fragments (MainActivity, EditNoteActivity)
│   │   │   │   │   ├── view/                          # ViewHolders, Adapters, custom UI components
│   │   │   │   │   └── viewmodel/                     # ViewModels (BaseNoteModel, NoteModel)
│   │   │   │   └── utils/                             # Utilities: Backup, security, formatting, media
│   │   │   └── res/                                   # Resources (layouts, drawables, navigation, values)
│   │   ├── test/                                      # Unit & Robolectric test suite and resources
│   │   ├── screenshots/                               # Roborazzi reference images
│   │   └── androidTest/                               # Instrumented & UI tests (Pixel 7 of test only)
│   └── build.gradle.kts                               # App-level build configurations & dependencies
├── shared/                                            # Module :shared, Kotlin Multiplatform (Android + JVM)
│   └── src/
│       ├── commonMain/kotlin/com/klaver/notes/shared/
│       │   ├── model/                                 # Note as the devices exchange it (Note, items, colors, NoteEdits), pages of the documents (NotePages)
│       │   ├── merge/                                 # Three-way merge of notes and labels (mergeNote, mergeLabels)
│       │   └── sync/                                  # SyncFormat, SyncMessage; engine/ (SyncSession, SyncStore)
│       ├── jvmCommonMain/kotlin/com/klaver/notes/shared/
│       │   ├── transport/                             # Discovery, pairing, TLS channels (SyncClient, SyncServer)
│       │   ├── sync/engine/                           # SyncRunner (a session on a channel)
│       │   ├── text/                                  # HTML and Markdown reading/writing (imports, exports)
│       │   └── reminder/                              # ReminderTimes (dates of the reminders)
│       ├── commonTest/, jvmCommonTest/                # Tests, run on the JVM and Android targets
│       └── androidMain/, jvmMain/                     # Platform bits (Platform)
├── desktop/                                           # Module :desktop, the Linux app (Compose Desktop)
│   ├── src/main/kotlin/com/klaver/notes/desktop/
│   │   ├── Main.kt, App.kt, LaunchOptions.kt          # Start, window(s), options (notes-desktop --help)
│   │   ├── ardoise/                                   # Theme and components of the shared design in Compose
│   │   ├── data/                                      # Encrypted database, attachments, key (KeyVault), NotesWriter, DocumentPages, PageTexts
│   │   ├── main/                                      # Frame and column (MainModel, NavigationMenu, ColumnHeader, cards, labels)
│   │   ├── editor/                                    # Note editor (EditorTabs, EditorPane, NoteEditorState, RichText), list/ (ListManager port)
│   │   ├── attachments/                               # Import, PrivateTemp, file dialogs, audio (ffmpeg)
│   │   ├── lock/                                      # Hidden notes and app lock (NotesLock, polkit)
│   │   ├── settings/                                  # Settings screen and store (SettingsStore, AppSettings)
│   │   ├── backup/                                    # Backups in the Android format, restore, imports, exports
│   │   ├── reminders/                                 # Reminders screen, dialogs, alarms (ReminderAlarms)
│   │   ├── sync/                                      # SyncService, DesktopSyncStore, mDNS, Devices screen, ControlSocket
│   │   ├── scan/                                      # Documents: OpenCV (OpenCvNative), PDF (DocumentPdfs), imports (DocumentImporter)
│   │   └── integration/                               # System tray, D-Bus (dbus/), notifications, autostart, windows
│   ├── src/ardoiseGenerator/                          # Generator of the shared design, the icon and the strings (generateArdoise)
│   ├── src/test/                                      # Unit, Compose (offscreen) and Roborazzi tests
│   ├── src/screenshots/                               # Roborazzi reference images (light and dark)
│   ├── schemas/                                       # Schema of the desktop database (<version>.sql)
│   ├── polkit/                                        # polkit actions (hidden notes, app lock)
│   └── build.gradle.kts                               # run, launcher, captureWindow, packageDebian…
├── scan-core/                                         # Module :scan-core, image processing of the documents (FairScan, OpenCV, pure JVM)
│   ├── src/main/kotlin/org/fairscan/imageprocessing/  # Copied from FairScan v2.4.0 (headers kept)
│   ├── src/main/kotlin/com/klaver/notes/scancore/     # Notes: pages of a photo (PageCapture, PageRework), pdf/ (images, sizes, text layer of the PDF)
│   ├── src/pdfbox/, src/pdfboxTest/                   # The PDF writer of a document and its tests: compiled by :android and :desktop, not by :scan-core
│   ├── src/crop/, src/cropTest/                       # The crop of a page without its screen (frame, handles, rotation, reworkPhoto), the same on both apps: compiled by :android and :desktop
│   ├── src/fixtures/, src/reworkContract/             # Photos of reference and the pages the PC makes of them, compared on the Pixel 7 (the same page on both apps)
│   └── src/test/                                      # Tests of FairScan; OpenCV native from build/opencv-native
├── scripts/                                           # End-to-end trials Pixel 7 ↔ PC (sync-e2e.sh, backup-e2e.sh)
├── archive/app-linux-synchro.md, archive/app-linux-synchro/           # Plan and notes of the Linux app and the synchronisation
├── documentation/                                     # Docusaurus website for app documentation (@documentation)
├── .scripts/pre-commit                                # Git hook: ktfmt on the staged Kotlin files of the four modules
├── build.gradle.kts                                   # Root build configuration
└── settings.gradle.kts                                # Project & repository settings (modules, ../commons composite build)
```

---

## Agent Guidelines & Constraints

### Do's
- **Preserve Data Integrity**: Always safeguard user notes. Never drop tables destructively without valid migration paths.
- **Run Checkpoints Before DB Copy**: When exporting, backing up, or copying SQLite files, call `database.checkpoint()` to ensure the WAL is flushed.
- **Use ViewBinding**: Inflate views using generated ViewBinding bindings (e.g., `ActivityEditBinding.inflate(layoutInflater)`).
- **Offload Heavy Work**: Perform file I/O, parsing (JSON/Markdown/HTML), and database queries on `Dispatchers.IO`.
- **Format with ktfmt**: Ensure Kotlin files comply with `ktfmt` by running `./gradlew ktfmtFormat`.
- **Follow Existing Patterns**: Match existing naming conventions (`*Activity`, `*Fragment`, `*Model`, `*VH`, `*Adapter`, `*Dao`).
- **Write Unit, Robolectric & Roborazzi Tests**: Add unit tests under `android/src/test/` and Roborazzi screenshot tests whenever introducing business logic, migration steps, parser utilities, or UI changes. On the Linux app, tests go under `desktop/src/test/` (models tested without UI, Compose tests offscreen, Roborazzi images in light and dark), shared code is tested in `shared/src/commonTest` or `jvmCommonTest`.
- **Fix a bug with a test first**: a test that reproduces the bug and fails on the current code, then the fix (see `CLAUDE.md`).

### Don'ts
- **NO Blocking Main Thread**: Never invoke synchronous database queries, heavy regex, or file operations on the main thread.
- **NO Fragment With Constructor Arguments**: the system recreates a Fragment left open (a sheet, a dialog) with its constructor without arguments, after a rotation, a change of theme or of the size of the window, or the death of the app: one that needs arguments makes the activity crash. A sheet of an editor extends `EditorActionBottomSheet` and reads what it shows from its editor (`EditorSheetsRecreatedTest`); a sheet whose callbacks can't be found again closes itself when recreated (`ColorBottomSheet`).
- **NO Raw SQL Injections**: Use Room DAO annotations (`@Query`, `@Insert`, `@Update`, `@Delete`) or properly parameterised `SupportSQLiteQuery`.
- **NO Hardcoded Strings**: Use string resources (`R.string.*`; `Res.string.*` on the Linux app, generated from the same resources) for all UI-visible text to preserve localization support across 30+ languages.
- **NO User Data in Trials**: Never run the Linux app on the real data folder, the user's wallet, session bus or autostart folder during tests or trials, and never install its package or polkit action: the user does it. A trial uses a new folder marked with `--trial`; never mark a folder that holds real notes.
- **NO Unapproved Third-Party Libraries**: Avoid adding heavy external dependencies unless explicitly requested.
- **NO Dependency Without Its Credits**: every component the apps take or use (a library of Android, of the Linux app or of Commons, a model, a font, icons) is an entry of `Credits.components` (`shared/src/commonMain/…/shared/credits/Credits.kt`) with its license, its Maven modules and its notice file (`shared/credits/notices/`, taken from the project, never typed by hand), then the table of `CONTRIBUTORS.md` is written again (`NOTES_RECORD_FIXTURES=1 ./gradlew :shared:jvmTest --tests '*CreditsTest*'`). `CreditsModulesTest` of both apps fails on a Maven module no component covers. Details: `docs/agent/documents-scan.md`, "Crédits et licences".

---

## Common Tasks & Workflows

### 1. Adding a New Screen / Feature
1. **Layout**: Create an XML layout in `android/src/main/res/layout/` with ViewBinding support.
2. **ViewModel**: Expose `StateFlow` state in an existing or new `ViewModel` (`AndroidViewModel` / base view models).
3. **Activity/Fragment**:
   - Create the Activity in `presentation/activity/` or Fragment in `presentation/activity/main/fragment/`.
   - Bind views using `ViewBinding`.
   - Collect ViewModel `StateFlow` states in `onCreate()` / `onViewCreated()` using lifecycle-aware collection (`viewLifecycleOwner.lifecycleScope.launch`).
4. **Navigation**: If part of the main navigation, declare the fragment/destination in `android/src/main/res/navigation/navigation.xml` and register menu actions in `MainActivity`.
5. **Manifest**: Register new Activities in `android/src/main/AndroidManifest.xml`.

#### Example ViewModel Pattern with StateFlow:
```kotlin
class FeatureViewModel(application: Application) : AndroidViewModel(application) {
    val uiState: StateFlow<FeatureUiState>
        field = MutableStateFlow<FeatureUiState>(FeatureUiState.Loading)

    fun loadData() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val data = fetchData()
                uiState.value = FeatureUiState.Success(data)
            } catch (e: Exception) {
                uiState.value = FeatureUiState.Error(e.message ?: "Unknown error")
            }
        }
    }
}
```

#### Example Fragment StateFlow Collection Pattern:
```kotlin
class FeatureFragment : Fragment(R.layout.fragment_feature) {
    private var binding: FragmentFeatureBinding? = null
    private val viewModel: FeatureViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding = FragmentFeatureBinding.bind(view)

        observeViewModel()
        viewModel.loadData()
    }

    private fun observeViewModel() {
        viewLifecycleOwner.repeatOnLifecycleScope {
            viewModel.uiState.collect { state ->
                when (state) {
                    is FeatureUiState.Loading -> binding.progressBar.visibility = View.VISIBLE
                    is FeatureUiState.Success -> {
                        binding.progressBar.visibility = View.GONE
                        binding.textViewContent.text = state.data
                    }
                    is FeatureUiState.Error -> {
                        binding.progressBar.visibility = View.GONE
                        showToast(state.message)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        binding = null
    }
}
```

---

### 2. Creating a Database Migration
When modifying Room entities (`BaseNote`, `Label`, etc.):
1. Update entity classes in `com.klaver.notes.data.model`.
2. Increment the `version` number in `@Database(entities = [...], version = NEW_VERSION)` in `NotesDatabase.kt`.
3. Define the `Migration` object in `NotesDatabase.kt`:
   ```kotlin
   val MIGRATION_11_12 = object : Migration(11, 12) {
       override fun migrate(db: SupportSQLiteDatabase) {
           db.execSQL("ALTER TABLE notes ADD COLUMN new_feature_column TEXT DEFAULT NULL")
       }
   }
   ```
4. Add the migration object to `addMigrations` of `NotesDatabase.builder`.
5. Run `./gradlew kspDebugKotlin` to regenerate the Room schema JSON in `android/schemas/`.
6. Write migration verification tests in `android/src/test/kotlin/com/klaver/notes/data/`.

---

### 3. Writing and Running Tests & Roborazzi Screenshot Tests

The test suite contains unit tests, Robolectric tests (`testOptions.unitTests.isIncludeAndroidResources = true`), and Roborazzi screenshot tests.

#### Running Tests via CLI:
```bash
# Run all unit tests
./gradlew test

# Run debug unit tests specifically
./gradlew testDebugUnitTest

# Record Roborazzi reference screenshots
./gradlew recordRoborazziDebug

# Verify Roborazzi screenshot tests against reference images
./gradlew verifyRoborazziDebug

# Reformat code with ktfmt
./gradlew ktfmtFormat

# Check code formatting without applying
./gradlew ktfmtCheck

# Shared module (JVM and Android targets) and Linux app
./gradlew :shared:allTests
./gradlew :scan-core:test               # image processing of the documents (FairScan)
./gradlew :desktop:test
./gradlew :desktop:recordRoborazziJvm
./gradlew :desktop:verifyRoborazziJvm
./gradlew :desktop:check                 # tests and checkArdoiseSources
```

More commands (launching the Linux app, trials, package, end-to-end scripts): `CLAUDE.md`, which points to one detail page per topic in `docs/agent/` (in French).

#### Example Unit / Robolectric Test Pattern:
```kotlin
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoteHelperTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @Test
    fun testNoteTransformation() {
        val note = BaseNote(
            id = 1L,
            title = "Test Title",
            body = "Test Body",
            type = Type.NOTE,
            folder = Folder.NOTES
        )

        val result = note.toSearchResult()
        assertThat(result.title).isEqualTo("Test Title")
    }
}
```

---

## Code Style & Quality Rules

1. **Formatting**: All Kotlin source code must follow `ktfmt` Kotlin style (4-space indent, strict import ordering). Run `./gradlew ktfmtFormat` before committing.
2. **Naming Conventions**:
   - Entities & Models: PascalCase data classes (`BaseNote`, `Label`, `Attachment`).
   - DAOs: Interface suffix `*Dao` (`BaseNoteDao`, `LabelDao`).
   - ViewModels: `*Model` or `*ViewModel` (`BaseNoteModel`, `NoteModel`).
   - Activities & Fragments: `*Activity`, `*Fragment` (`EditNoteActivity`, `NotesFragment`).
   - Adapters & ViewHolders: `*Adapter`, `*VH` (`BaseNoteAdapter`, `BaseNoteVH`).
   - Preferences: Wrapper properties in `NotesPreferences`.
3. **Error Handling**:
   - Catch specific exceptions rather than swallowing generic `Throwable`.
   - Provide user feedback using `showToast`, `showSnackbar`, or error dialogs.
   - For background jobs, update progress observers (`Progress.ProgressUpdate`, `MigrationProgress`, etc.).
