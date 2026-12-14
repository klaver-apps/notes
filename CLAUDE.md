# CLAUDE.md

See also `AGENTS.md` for the project conventions, and **`CLAUDE.local.md`** (not tracked by git, at the root): machine-specific values
and the user's preferences (test device serial numbers `PIXEL7_SERIAL` / `PIXEL9A_SERIAL`, JBR path, language of the conversation,
what an agent may or may not do on the user's machine). Read it first if it exists; never copy its values into a tracked file.

This file only holds what is needed **in every session**: mandatory rules, repository layout, common commands. The detail of each
topic is in `docs/agent/` (written in French): **read the page of a topic before touching it** (table "Where to read what" at the
end of this file), not before.

## Language

Commits, commit messages, code comments and identifiers (variables, functions, classes) are written **in English**, technical terms
included. This also holds for the comments of scripts and of Gradle files. User-facing texts follow the app's translations
(`android/src/main/res/values*/strings.xml`), not this rule.

## Fixing a bug: a failing test first

Every bug fix (Android, desktop or `:shared`) starts with a test that **reproduces the bug and fails** on the current code. Only then
comes the fix, and the same test must pass afterwards.

- Run the test before the fix and see it fail, with the expected message or stack trace. A test that already passes proves nothing:
  redo it until it really reproduces the bug, for example by replaying the real gestures or the real startup order.
- When a fix has several parts, remove each part in turn, for one trial, to check that its test fails without it.
- State in the report or in the commit description that the test failed before the fix and passes after it.
- If the bug affects the display, add a Roborazzi image. If the list logic is involved, fix and test on both sides, Android and
  desktop, since the desktop list editor is a port of the Android one.

## After a change: give the test commands

At the end of any change, the report gives ready-to-copy commands, without being asked:

- **to try it by hand**: the desktop app launched on a fresh trial folder (`export JAVA_HOME=…` included, for example
  `./gradlew :desktop:run --args="--data-dir /tmp/notes-trial-<topic> --trial --sample-data"`), or an installation on the test phone
  (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`), with the command that deletes the trial folder afterwards;
- **to rerun the tests** that were added or touched (`--tests '*TestName*'`, and the Roborazzi verification if there are images).

## Repository

Four Gradle modules: `:android` (Android app, `android/`), `:shared` (Kotlin Multiplatform, Android and JVM targets, code common to
both apps, `shared/`), `:desktop` (Linux app, Compose Desktop, depends on `:shared`, `desktop/`) and `:scan-core` (image processing
of the documents, pure JVM on OpenCV, common to both apps, `scan-core/`). Tasks without a module prefix (`ktfmtCheck`,
`ktfmtFormat`…) apply to all modules; `assembleDebug`, `testDebugUnitTest`, etc. only concern `:android`. The build includes Commons
(`../commons`, composite build). Conventions and repository map: `AGENTS.md`.

- **Linux app and synchronisation**: spec `archive/app-linux-synchro.md`, details of each part (protocol, choices, limits, checklists)
  in `archive/app-linux-synchro/<NN>-*.md`, cited in the pages of `docs/agent/`.
- **Trial scripts**: `scripts/` (`sync-e2e.sh`, `backup-e2e.sh`, `e2e-desktop/`); `scripts/*.sh` is ignored by `.gitignore`, a new
  script is added with `git add -f`.
- **Phones**: trials and instrumented tests run on the **test device only** (`ANDROID_SERIAL=$PIXEL7_SERIAL`; always check
  `adb devices -l` and use `adb -s`). Never a personal device without its owner's consent: `installDebug` without a serial installs
  on every connected phone. Serial numbers, Wi-Fi network names, real IP addresses and figures taken from real data never go into a
  tracked file; they live in `CLAUDE.local.md` and in environment variables (`PIXEL7_SERIAL`, `PIXEL9A_SERIAL`, also read by
  `scripts/*-e2e.sh`).
- **User documentation**: Docusaurus site in `documentation/` (page [documentation-site](docs/agent/documentation-site.md)).
- **New design of the desktop app** (left menu, column, tabbed editor; work closed on 2026-11-17): history in
  `archive/design/app-linux/` (`implementation.md`, one page per sub-step with its notes and choices, `maquette.html`).

## Mandatory rules (always valid)

- **Build**: compile with the JetBrains Runtime of Android Studio (`export JAVA_HOME=<path to Android Studio's jbr>`, the value is in
  `CLAUDE.local.md`): a plain system JDK may have no Java compiler usable by Gradle. No `foss` flavor: `assembleDebug`,
  `installDebug`, etc. (not `assembleFossDebug`).
- **Linux app, trials**: always an isolated and marked data folder (`--data-dir /tmp/notes-trial --trial`), never the user's real
  folder (`~/.local/share/com.klaver.notes`); close the window afterwards. One app per data folder.
- **Never without the user's consent**: `--key-store wallet` (the user's password manager); a port other than 47231/tcp; installing
  the `.deb` package; installing the polkit action (`sudo`, never by an agent); anything in `~/.config/autostart` or
  `~/.local/share/applications` (use a trial `XDG_CONFIG_HOME`).
- **Never in a test or a trial**: the real session password (`pkcheck --allow-user-interaction`), the microphone and speakers, real
  notifications, file or application dialogs, the clipboard or the browser of the session, the session D-Bus bus: use the fakes of
  the tests (see the relevant pages).
- **Captures of the desktop app**: only `:desktop:captureWindow` / `--capture` or the Roborazzi tests, never a system capture tool
  (`spectacle`, `grim`, `import`…).
- **Shared design on desktop**: never copy a token value, an icon (except the app icon, `com.klaver.notes.png`), a string or a font
  into `desktop/`; a text specific to the desktop also
  goes into `android/src/main/res/values*/strings.xml` (keys `desktop_*`). Detail: [desktop-regles](docs/agent/desktop-regles.md).
- **Session preferences on desktop**: the desktop app follows the user's session preferences (dates, 12/24 h times, first day of
  the week, numbers), not the app language, which only provides the words. Every displayed date, time or number goes through
  `integration/SystemFormats` (`dateFormat`, `timeFormat`, `dateTimeFormat`, `percent`, `calendarLocale`), never through
  `DateFormat.get*Instance` / `DateTimeFormatter.ofLocalized*` / `NumberFormat.get*Instance` (`SystemFormatsUsageTest`). A new
  system preference (sorting, units…) is read in the same place. Detail: [desktop-regles](docs/agent/desktop-regles.md).
- **Desktop database and writes**: no SQL outside `NotesWriter`; never answer `UNPAIRED` without having been able to read
  `devices.json`; two notes never share a revision. Detail: [desktop-donnees](docs/agent/desktop-donnees.md),
  [synchronisation](docs/agent/synchronisation.md).
- **Lists**: a behavior change is made on both sides (Android `ListManager`, desktop `editor/list/`), test included.
- **Commits**: in English (see "Language"); a documentation page that becomes wrong after a code change is fixed in the same commit.

## Common commands

```bash
# Android: build, install (test device only: ANDROID_SERIAL=$PIXEL7_SERIAL), tests, formatting
./gradlew assembleDebug
./gradlew installDebug
./gradlew testDebugUnitTest
./gradlew recordRoborazziDebug   # record the Roborazzi references
./gradlew verifyRoborazziDebug   # verify
./gradlew ktfmtFormat            # and ktfmtCheck
./gradlew kspDebugKotlin         # regenerate the Room schemas (after a migration)

# Desktop and common module
./gradlew :desktop:classes :shared:assemble
./gradlew :shared:allTests :scan-core:test :desktop:test   # allTests does not take --tests
./gradlew :desktop:verifyRoborazziJvm           # (recordRoborazziJvm: record)
./gradlew :desktop:launcher && desktop/build/launcher/notes-desktop --help

# README images (Android and desktop, desktop frame included): record, or check (docs/agent/documentation-site.md)
./gradlew updatePublishedScreenshots             # checkPublishedScreenshots: check

# Verify everything (Android, :shared, :scan-core, :desktop), about 13 min. The tests of :shared run after those of the apps
# (shared/build.gradle.kts): TransportReview22Test uses every processor for half a minute
./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :scan-core:test :desktop:test \
  :desktop:verifyRoborazziJvm :desktop:check --continue
```

Pre-commit hook (`.scripts/pre-commit`): formats the staged `.kt` files of the four modules. Running the desktop app with a window,
in headless mode, the captures, the shared design: [desktop-commandes](docs/agent/desktop-commandes.md).

## Where to read what

Pages in `docs/agent/` (written in French, paths relative to the repository root). The titles follow the old sections of this file:
a reference "`CLAUDE.md`, section X" in the documents of `archive/` (or "Où lire quoi" in the pages) is found here.

| If you touch…                                                                                      | Read                                                                                             |
| -------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------ |
| Android instrumented tests (`android/src/androidTest`, `connectedDebugAndroidTest`, test phone)    | [android-tests-instrumentes](docs/agent/android-tests-instrumentes.md)                           |
| Android list editor (`EditListActivity`, list that recycles its rows, drag, probes); scrollbar, also the one of the note lists of the home screen; typed arrows and spell checker of the editors' title | [android-editeur-listes](docs/agent/android-editeur-listes.md) |
| Launching, building, capturing the desktop app; generated design; launch options                   | [desktop-commandes](docs/agent/desktop-commandes.md)                                             |
| Desktop rules and landmarks: trial folder, key, exit codes, log, Wayland, scale, shared design, session formats (dates, times, numbers) | [desktop-regles](docs/agent/desktop-regles.md) |
| Desktop database (`NotesStorage`, `NotesWriter`), files of the data folder, key, schema            | [desktop-donnees](docs/agent/desktop-donnees.md)                                                 |
| Pairing, transport, mDNS, firewall, `SyncDebugReceiver`, network permissions                       | [appairage-transport](docs/agent/appairage-transport.md)                                         |
| Sync engine, `SyncSession`, revisions, merge, forgotten device, known limits, `sync-e2e.sh`        | [synchronisation](docs/agent/synchronisation.md)                                                 |
| Desktop frame: left menu, notes column, cards, shortcuts, live update                              | [desktop-ecran-principal](docs/agent/desktop-ecran-principal.md)                                 |
| Desktop text editor (tabs, toolbar, saving, shortcuts, note sync)                                  | [desktop-editeur](docs/agent/desktop-editeur.md)                                                 |
| Desktop list editor (port of `ListManager`, keyboard, drag)                                        | [desktop-editeur-listes](docs/agent/desktop-editeur-listes.md)                                   |
| Desktop attachments (images, files, audio, `PrivateTemp`)                                          | [desktop-pieces-jointes](docs/agent/desktop-pieces-jointes.md)                                   |
| Hidden notes, app lock, polkit                                                                     | [desktop-notes-masquees-verrouillage](docs/agent/desktop-notes-masquees-verrouillage.md)         |
| Desktop settings (`SettingsStore`, `AppSettings`, sections, theme, language)                       | [desktop-reglages](docs/agent/desktop-reglages.md)                                               |
| Backups, restore, imports, exports (Android format, `backup-e2e.sh`)                               | [desktop-sauvegardes](docs/agent/desktop-sauvegardes.md)                                         |
| Desktop reminders and notifications                                                                | [desktop-rappels](docs/agent/desktop-rappels.md)                                                 |
| System tray, single instance, window, autostart, `.deb` package, D-Bus                             | [desktop-bureau-paquet](docs/agent/desktop-bureau-paquet.md)                                     |
| Documents and scan (work closed on 2026-12-10, history in `archive/document-scanning/`): `DOCUMENT` type, page model (`NotePage`, `DocumentPages`, `PageTexts`), `:scan-core`, build (Compose, FairScan, OCR model and languages, `arm64-v8a`), Android screens (tab, editor, camera, crop, OCR, imports, export, languages), common PDF, sync, backups, desktop (column, import, viewer, export, rework), FairScan credits | [documents-scan](docs/agent/documents-scan.md) |
| Docusaurus site, `README.md`, `Privacy-Policy.md`                                                  | [documentation-site](docs/agent/documentation-site.md)                                           |

A page that becomes wrong after a change of the code is fixed in the same commit. A new page is added to this table.
