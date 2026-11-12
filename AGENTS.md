# AGENTS.md - Notes Development Guidelines for AI Agents

## Project Overview & Purpose

**Notes** (a fork of [NotallyX](https://github.com/Crustack/NotallyX)) is an open-source, minimalistic, yet feature-rich note-taking Android application built with Kotlin. It provides users with a distraction-free experience for creating text notes, task lists, rich-text formatting, media attachments (images, audio, files), labels, reminders, and encrypted backups.

- **Target Platform**: Android (Min SDK: 36, Compile/Target SDK: 36, JVM Target: 17). SDK levels come from the Commons version catalog (`commonsLibs`).
- **Core Architecture**: MVVM (Model-View-ViewModel) architecture backed by Android Jetpack components (Room, Kotlin Coroutines Flow/StateFlow, ViewModel, Navigation Component, WorkManager), Koin Dependency Injection, with ViewBinding and DataBinding.
- **Key Tenets**: User privacy, offline-first reliability, non-destructive data handling, robust backup/restore mechanisms, and clean Kotlin idioms.

---

## Tech Stack & Conventions

### Language & Tooling
- **Language**: Kotlin 2.4.20 (Standard Kotlin Idioms, Coroutines, Serialization).
- **Build System**: Gradle Kotlin DSL (`build.gradle.kts`), Android Gradle Plugin 9.4.1, KSP (`com.google.devtools.ksp`) for Room compiler.
- **Dependency Injection**: Koin 4.x (`io.insert-koin`) with Koin Compiler Plugin (`io.insert-koin.compiler.plugin`).
- **Code Formatter**: `ktfmt` with Kotlin standard style (`kotlinLangStyle`).

### UI Framework & Conventions
- **UI System**: Android Views (XML layouts) on the local Commons library (`../commons`, branch `klaver`, composite build) and its Ardoise design system: `NotesApplication` extends `FossifyApp`, activities extend `BaseSimpleActivity` (through `LockedActivity`), `AppTheme` extends `AppTheme.Base`. Use Commons styles (`Widget.Ardoise.*`, `TextAppearance.Ardoise.*`, `SettingsHolder*`), tokens (`@dimen/ardoise_*`, `@color/ardoise_*`, theme attributes), dialogs (`ConfirmationDialog`, `Context.alertDialogBuilder()`), snackbars (`showUndoSnackbar`) and icons (`ardoise_ic_*`, aliases in `values/ardoise_icon_aliases.xml`, white symbols tinted where used). Never copy a token value, a Commons resource or a Commons screen into Notes, and never mask a Commons resource with a Notes resource of the same name: change Commons instead (separate commit on `klaver`).
- **View Binding**: ViewBinding and DataBinding enabled (`buildFeatures { viewBinding = true; dataBinding = true }`).
- **Navigation**: Jetpack Navigation Component with NavHostFragment and XML navigation graphs (`navigation.xml`).
- **Lists**: `RecyclerView` using custom ViewHolders (`*VH`), ListAdapters / custom Adapters (`*Adapter`), and `ItemTouchHelper` for drag-and-drop / swipe interactions.

### State Management & Concurrency
- **State Holders**: `AndroidViewModel` / `ViewModel` subclasses handling business logic and exposing observable state (injected via Koin `viewModelOf` / `viewModel`).
- **Observables**: Kotlin Coroutines `StateFlow` and `MutableStateFlow` (`asStateFlow()`).
- **Async & Concurrency**: Kotlin Coroutines (`viewModelScope`, `CoroutineScope`).
- **Dispatchers**:
  - `Dispatchers.Main`: UI interactions and StateFlow emissions.
  - `Dispatchers.IO`: Database operations, disk I/O, file exports/imports, compression, encryption.
  - Always handle coroutine exceptions using `CoroutineExceptionHandler` or try-catch blocks around suspend calls.

### Database & Storage Patterns
- **Database**: Room Database (`NotesDatabase`, versioned with KSP schema exports in `android/schemas/`).
- **Encryption**: Optional SQLCipher database encryption (`net.zetetic:sqlcipher-android`) and AndroidX Security EncryptedSharedPreferences for sensitive settings.
- **Storage Strategy**:
  - Internal storage for private app data and default SQLite database.
  - Optional external storage mode (`dataInPublicFolder`).
  - Strict WAL checkpointing (`pragma WAL_CHECKPOINT(FULL)`) before any database export, backup, or replacement.
- **Sync tracking (database version 14, 15 for the paired devices)**: SQLite triggers (`data/sync/SyncTracking.kt`, installed each time the database is opened) keep, next to the notes and the labels, a global identity and a revision for each one (`NoteSync`, `LabelSync`), a trace of each one deleted for good (`DeletedNote`, `DeletedLabel`), a counter of changes (`SyncState`) and the SHA-256 of the attachments (`AttachmentHash`), for the synchronisation between devices. `BaseNote` and `Label` are unchanged. Read and write these tables through `SyncDao` only; changes received from another device are applied in `NotesDatabase.applyRemoteChanges`. Never save a note with `INSERT OR REPLACE` (`BaseNoteDao.insert` updates the note if it exists). Details: `app-linux-synchro/03-android-preparation-synchro.md`.
- **Shared models and merge (`shared/`, module `:shared`)**: pure Kotlin (Kotlin Multiplatform) that Android and the Linux app must understand alike: the note as the devices exchange it (`Note`, converted from and to `BaseNote` by `data/sync/SharedModels.kt`), the versioned exchange format (`SyncFormat`, `SyncMessage`) and the three-way merge (`mergeNote`, `mergeLabels`). `BaseNote` and the Room database stay those of the Android app. A property added to `BaseNote` that the devices must share is also added to `Note` and to both conversions, following the versioning rules of `SyncFormat`. Details: `app-linux-synchro/04-shared-modeles-fusion.md`.
- **Transport and pairing between devices (`shared/src/jvmCommonMain`, package `shared.transport`)**: how the phone and the Linux app find each other on the local network, get paired and talk: TCP port 47231, TLS 1.3 where each device shows a certificate of its own key, pairing by comparing a six-digit code on both screens, then channels opened to paired devices only (`SyncClient` on the phone, `SyncServer` on the computer, `SyncConnection` for frames of text and bytes, `PairedDeviceStore`). On Android: `data/sync/transport/` (`SyncDevices` from Koin, identity in the Android Keystore, discovery with `NsdManager`, `NetworkPermissions`) and the screen "Devices" (`DevicesFragment`, `DevicesViewModel`, opened from the settings). The app never listens on the network and has no foreground service; it only reaches paired devices of the local network. Never log what the devices exchange. Details: `app-linux-synchro/05-transport-appairage.md`.
- **Synchronisation (`shared/…/sync/engine`, `android/…/data/sync`, `desktop/…/sync`)**: the same session runs on both devices (`SyncSession`, pure Kotlin: hello, labels, notes by revision, acknowledgements, files by fingerprint, "settled"), driven on a channel by `SyncRunner`, over a `SyncStore` (`AndroidSyncStore` on Room, `DesktopSyncStore` on the desktop database, `MemorySyncStore` as reference and in tests). On Android, `SyncManager` decides when: a channel kept open while the app is on screen, a short flush when it is left, `SyncWorker` jobs (expedited once, periodic 15 min on Wi-Fi) otherwise; never a foreground service nor a notification. Database version 15 adds what is kept per paired device (`SyncDevice`, `SyncNoteBase`, `PendingAttachment`). Rules: an editor that holds a note registers it (`NotesBeingEdited` on Android, `NotesDatabase.editing` on the desktop) so that what is received for it waits; any change of `SyncSession` must keep `SyncSessionSimulationTest` green (two devices, any order, cuts); never write a note received with a DAO outside of `AndroidSyncStore`. A channel is lost when no byte moves for 45 s in either direction (`TransportTimings.idleMillis`; a long frame that keeps moving on a slow network is not), then opened again and the file on its way is taken up where it stopped; the screens "Devices" show how far that file is (`SyncProgress.filePercent`). When a synchronisation is slow or hangs, measure the network first (`app-linux-synchro/07b-depannage-synchro-lente.md`). Details: `app-linux-synchro/07-synchro-bidirectionnelle.md`.
- **Database of the Linux app (`desktop/…/desktop/data/`)**: the desktop app has its own storage, not Room: one SQLite file encrypted as a whole (SQLCipher 4 format, JDBC driver `io.github.willena:sqlite-jdbc`), attachment files encrypted on disk (`AttachmentStore`), and one master key kept by KDE Wallet for the user's data folder or by a `rw-------` file otherwise (`KeyVault`; trials and tests always use the file, never the user's wallet). A note is the shared `Note` stored as JSON under its global identity (`StoredNote`). The tracking of the changes has the same meaning as on Android but is done in Kotlin: write notes and labels through `NotesWriter` only (`NotesDatabase.write { }` / `writeBlocking(origin) { }`), never with SQL elsewhere. The interface reads with the `observe…` flows and the `suspend` functions, never with the blocking ones. A change of the tables is a new entry of `Schema.MIGRATIONS` and a new `desktop/schemas/<version>.sql`; never delete a database or a key that can't be read. Details: `app-linux-synchro/06-desktop-base-donnees.md`.
- **Main screen of the Linux app (`desktop/…/desktop/main/`)**: `MainModel` holds the state and the actions of the main window (screens, tabs, search, selection, "Undo"), as the view models of the main screen of Android; the composables only read its `StateFlow`s and call it. Same rules as Android (sections, sort, what a move does to `modifiedTimestamp`, hidden notes never listed). Places kept for the next sous-étapes: `DesktopFeatures`, `Screen.HiddenNotes` / `Settings` / `Reminders`. Details: `app-linux-synchro/09-desktop-ecran-principal.md`.
- **Editor of the Linux app (`desktop/…/desktop/editor/`)**: `NoteEditorState` holds the note of the editor (title, text and its formatting as `StyleRun`s that follow the text as the spans of Android do, undo history) and saves it with the dates of the Android editor (`Note.datedForSave` in `:shared`); `NoteEditor` is its screen. The editor holds its note (`database.editing`) while it is open, merges what changes the note in the database meanwhile, and saves through `EditorStore` only (a save merges, never writes over a change of the database). Details: `app-linux-synchro/10-desktop-editeur-texte.md`.
- **List editor of the Linux app (`desktop/…/desktop/editor/list/`)**: the rules of the lists are a port of the `ListManager` of Android (`ListManager.kt`, same functions, positions and orders, without the views), tested by the tests of Android ported (`ListManager*Test`); a change of the behaviour of the lists is made on both sides, with its test. `ListEditorState` is what the screen shows and asks, `ListEditor.kt` the screen (drag and drop, keyboard). `Note.items` stays in the order of the list: `openList` / `toNoteItems` convert as `toBaseNote` / `toNote` do. Details: `app-linux-synchro/11-desktop-editeur-listes.md`.
- **Attachments of the Linux app (`desktop/…/desktop/attachments/`, `editor/AttachmentsController.kt`)**: images, files and recordings of the editor, as Android: the formats Android takes (PNG, JPEG, WebP images; recordings in AAC/MPEG-4 `.m4a`, encoded and decoded by the system `ffmpeg`, WAV without it). The files stay encrypted in `AttachmentStore`; a copy in clear only ever goes to `PrivateTemp` (memory of the session, user only, emptied at stop). Tests and trials never use the microphone, the speakers, a file dialog or another application: `LocalAudioDevices`, `LocalFilePicker` and `LocalFileOpener` are replaced by fakes (synthetic sound, silent output). Details: `app-linux-synchro/12-desktop-pieces-jointes.md`.
- **Hidden notes and lock of the Linux app (`desktop/…/desktop/lock/`)**: the hidden notes and the lock of the app open with the password of the Linux session, asked by polkit (`pkcheck`; the agent of the desktop shows the dialog, the app never sees the password; actions in `desktop/polkit/com.klaver.notes.policy`, installed by the user or the package, never by an agent). `NotesLock` holds both locks (hidden notes locked again when their screens are left, the window minimised, after 2 minutes without use; app lock off by default, with its delay). The hidden notes are only read once unlocked (`NoteQuery(hidden = true)` in `MainModel.hiddenNotesOf` only). Tests use `FakeAuthenticator`, never the real password. Details: `app-linux-synchro/13-desktop-notes-masquees-verrouillage.md`.
- **Settings of the Linux app (`desktop/…/desktop/settings/`)**: the screen of the settings as Android's (appearance, language, devices, security of the 13, data folder, export / import / reset), kept in `<data folder>/settings.json` by `SettingsStore` under the keys and in the format of `NotesPreferences` (`AppSettings`: a file exported by one app is imported by the other). A later sous-étape adds its section as a `SettingsSection` in its own file (places kept for 15 and 16), with its own `SettingKey`s. The view, the sort and the tabs of the main screen are kept there. Details: `app-linux-synchro/14-desktop-reglages.md`.
- **Desktop integration of the Linux app (`desktop/…/desktop/integration/`)**: the app lives in the system tray (`StatusNotifierItem` and its `com.canonical.dbusmenu` menu, over a small D-Bus implementation of its own in `integration/dbus/`, no library), keeps running and synchronising when its window is closed, runs once a data folder (a second launch hands over through `control.sock`), starts with the session from its settings (`--background`, XDG Autostart entry copied only when the user turns it on), and is packaged as a `.deb` by `:desktop:packageDebian` (jlink runtime, jpackage launcher, `.desktop` entry, icon generated from the Android launcher icon, polkit action). Tests use a private `dbus-daemon`, never the session bus; trials never write to `~/.config/autostart` nor install the package. Details: `app-linux-synchro/16-desktop-integration-paquet.md`.
- **Backups, imports and exports of the Linux app (`desktop/…/desktop/backup/`)**: the backups of the PC have the format of Notes Android in both directions (`BackupArchive`: a ZIP of zip4j, AES with a password, holding the Room database `NotallyDatabase` written and read by `AndroidDatabase`, `appearance.json` and the attachment files under `Images/`, `Files/`, `Audios/`). A restore (`NotesRestore`) only adds: a note keeps the identity of the backup when the computer doesn't know it, else it is another note; never write over or delete a note there. `BackupService` runs the automatic backups with or without a window (`NotallyX_Backup_<date>.zip`, `NotallyX_AutoBackup.zip`: names never renamed). Nothing of the notes goes in clear to the disk on the way (database of a backup in `PrivateTemp`, attachments as streams); the password of the backups is never in `settings.json`. A new version of the Android database is also a change of `AndroidDatabase` (`AndroidDatabaseTest` tells) and of the two reference backups (`DesktopBackupCompatibilityTest` on Android, `AndroidBackupFixtureTest` on the PC, recorded with `NOTES_RECORD_FIXTURES=1`). The reading of HTML and the reading and writing of Markdown are shared code (`shared/src/jvmCommonMain/…/shared/text`): change them there, the Android functions (`HtmlUtils.kt`, `MarkdownUtils.kt`) only convert the spans. Details: `app-linux-synchro/15-desktop-sauvegarde-import.md`.
- **Reminders of the Linux app (`desktop/…/desktop/reminders/`, `integration/DesktopNotifications.kt`)**: the dates of the reminders are computed by `ReminderTimes` of `:shared` (`shared/src/jvmCommonMain/…/shared/reminder`), a port of the functions of Android (`ModelExtensions.kt`, which Android keeps; `SharedReminderTimesTest` on Android checks that both give the same dates): change both together. `ReminderAlarms` notifies the reminders of the folder Notes by the notifications of the desktop (`org.freedesktop.Notifications` through `integration/dbus`), with or without the window; each device notifies its own (setting `desktopReminderNotifications`), an occurrence is notified once, one missed while the app was stopped is notified at its start if less than a day old, a reminder already past when the PC learns of it is never notified; `reminders.properties` of the data folder keeps until when it looked. A hidden note notifies without anything of it. Writing reminders never dates a note (`MainModel.setReminders`, as `updateReminders` on Android). Tests use a fake notifier or a private `dbus-daemon` with a fake server, never a real notification. Details: `app-linux-synchro/17-rappels.md`.
- **Type Converters**: `Converters.kt` converts complex models (spans, attachments, folders, reminders, labels) to/from JSON strings.
- **Legacy NotallyX identifiers (never rename)**: the app was renamed from NotallyX (package `com.philkes.notallyx`) to Notes (`com.klaver.notes`) while already installed with real data. These values are persisted on devices, in backups or by the system and must keep their old spelling: `NotesDatabase.DATABASE_NAME` (`NotallyDatabase`), backup file names `NotallyX_AutoBackup*` / `NotallyX_Backup_*`, the Keystore alias `notallyx_database_encryption_key`, the log file `notallyx-logs`, the WorkManager unique work names `com.philkes.notallyx.AutoBackupWork` / `com.philkes.notallyx.AutoRemoveDeletedNotes`, the preference value `START_VIEW_UNLABELED`, intent actions/extras (`com.philkes.notallyx.ACTION_*`, `notallyx.intent.extra.*`) and notification tags/groups (`notallyx.notifications.*`). `workerModule` (`di/AppModule.kt`) maps the old worker class names still stored by WorkManager to the current workers. WorkManager is set up by Koin (`workManagerFactory()` in `NotesApplication`), its androidx.startup initializer is removed in the manifest: with it, the default factory created the workers and could create neither these old names nor a worker whose constructor takes more than `(Context, WorkerParameters)` (`WorkerFactoryTest`, sous-étape 16b).

### App Documentation
- **Docusaurus Website**: App user and developer documentation is located in `@documentation` (`/documentation`). It is a Docusaurus website containing feature guides, setup instructions, FAQs, settings, security & privacy details, and contribution docs.

---

## Repository Directory Map

```
Notes/
├── android/
│   ├── schemas/                                       # Room schema exports
│   ├── src/
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml                    # Manifest, permissions, activities
│   │   │   ├── java/com/klaver/notes/
│   │   │   │   ├── NotesApplication.kt                # Application entry point & Koin initialization
│   │   │   │   ├── data/                              # Data layer: Room DB, DAOs, entities, importers
│   │   │   │   │   ├── dao/                           # Room DAOs (BaseNoteDao, LabelDao, CommonDao)
│   │   │   │   │   ├── imports/                       # Importers (Google Keep, Evernote, Quillpad, JSON, TXT)
│   │   │   │   │   └── model/                         # Entities & data models (BaseNote, Label, Attachment)
│   │   │   │   ├── di/                                # Dependency Injection: Koin modules (AppModule.kt)
│   │   │   │   ├── presentation/                      # Presentation layer: UI & ViewModels
│   │   │   │   │   ├── activity/                      # Activities & Fragments (MainActivity, EditNoteActivity)
│   │   │   │   │   ├── view/                          # ViewHolders, Adapters, custom UI components
│   │   │   │   │   └── viewmodel/                     # ViewModels (BaseNoteModel, NoteModel)
│   │   │   │   └── utils/                             # Utilities: Backup, security, formatting, media
│   │   │   └── res/                                   # Resources (layouts, drawables, navigation, values)
│   │   ├── test/                                      # Unit & Robolectric test suite and resources
│   │   └── androidTest/                               # Instrumented & UI tests
│   └── build.gradle.kts                               # App-level build configurations & dependencies
├── documentation/                                     # Docusaurus website for app documentation (@documentation)
├── build.gradle.kts                                   # Root build configuration
└── settings.gradle.kts                                # Project & repository settings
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
- **Write Unit, Robolectric & Roborazzi Tests**: Add unit tests under `android/src/test/` and Roborazzi screenshot tests whenever introducing business logic, migration steps, parser utilities, or UI changes.

### Don'ts
- **NO Blocking Main Thread**: Never invoke synchronous database queries, heavy regex, or file operations on the main thread.
- **NO Raw SQL Injections**: Use Room DAO annotations (`@Query`, `@Insert`, `@Update`, `@Delete`) or properly parameterised `SupportSQLiteQuery`.
- **NO Hardcoded Strings**: Use string resources (`R.string.*`) for all UI-visible text to preserve localization support across 30+ languages.
- **NO Unapproved Third-Party Libraries**: Avoid adding heavy external dependencies unless explicitly requested.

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
4. Add the migration object to `MIGRATIONS` array in `NotesDatabase.kt`.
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
```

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
