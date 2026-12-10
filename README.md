<div align="center">
  <img src="documentation/static/img/logo.png" alt="Notes icon" width="96"/>
  <h1>Notes</h1>
  <p><b>Simple, private notes and lists, on your phone and your computer.</b></p>
  <p>
    <a href="../../releases/latest"><b>⬇️ Download the latest release</b></a>
  </p>
</div>

Notes is a clean, distraction-free app for writing notes and keeping checklists. It works on your
Android phone and on your Linux computer, and keeps both in sync directly over your home network:
no account, no cloud, no ads.

## On your phone

<table>
  <tr>
    <td><img src="android/src/screenshots/ReadmeScreenshotTests/home_notes_dark.png" alt="Your notes on Android, dark theme"/></td>
    <td><img src="android/src/screenshots/ReadmeScreenshotTests/home_lists_light.png" alt="Your lists on Android"/></td>
    <td><img src="android/src/screenshots/ReadmeScreenshotTests/editor_note_dark.png" alt="Editing a note on Android, dark theme"/></td>
    <td><img src="android/src/screenshots/ReadmeScreenshotTests/editor_list_dark.png" alt="Editing a checklist on Android, dark theme"/></td>
  </tr>
</table>

## On your computer

<img src="docs/readme/desktop_note.png" alt="A note open next to your notes on Linux, dark theme"/>

<img src="docs/readme/desktop_list.png" alt="Editing a checklist on Linux, dark theme"/>

<img src="docs/readme/desktop_documents.png" alt="Your documents on Linux, a scanned lease open, dark theme"/>

## Features

- **Notes and checklists**: write rich text (bold, italic, strikethrough, links) or tick off items,
  with subtasks and checked items tucked away at the bottom.
- **Documents**: scan papers with the camera, or import images and PDFs; their text is recognised
  on the phone, offline, so that the search finds them, and they export as searchable PDFs.
- **Stay organised**: pin, colour and label your notes, sort them, and find anything with search.
- **Reminders**: get notified at the right time, once or on a repeating schedule.
- **Attachments**: add pictures, files and voice recordings to your notes.
- **Private notes**: hide notes and lock the app behind your fingerprint, PIN or session password.
- **Phone and computer in sync**: pair your phone with your computer once by comparing a code on
  both screens; from then on your notes, labels and attachments follow you, over your local network
  only.
- **Backups**: automatic backups, export and restore, and import from Google Keep, Evernote and
  other apps.
- **Light and dark themes**, a home screen widget on Android, and the system tray on Linux.
- **Available in many languages**, thanks to the translators of the project.

## Download

Notes is available for:

| Platform | What to download                             |
| -------- | -------------------------------------------- |
| Android  | The `.apk` file (Android 16 or later)        |
| Linux    | The `.deb` package (64-bit, Debian / Ubuntu) |

Both are on the [**Releases page**](../../releases/latest) of this repository. Notes is not
published on Google Play nor F-Droid.

- **Android**: open the downloaded `.apk` on your phone and allow the installation when asked.
- **Linux**: install the package with `sudo apt install ./notes-desktop_<version>_amd64.deb`, then
  open **Notes** from your application menu. See
  [Install the Linux app](documentation/docs/linux-app/installation.mdx) for details.

To sync, open **Settings › Synchronisation › Devices** in both apps and follow the steps:
[Pairing and synchronisation](documentation/docs/linux-app/pairing-and-sync.mdx).

## Privacy

Notes collects nothing and has no server. Your notes stay on your devices, and only travel,
encrypted, between the devices you paired yourself. See the [Privacy Policy](Privacy-Policy.md).

## Feedback and contributions

Found a bug or have an idea? Please [open an issue](../../issues). Translations and code
contributions are welcome: see [TRANSLATIONS](TRANSLATIONS.md) and the
[contributing guide](documentation/docs/contributing.md).

## Credits and license

Notes is a fork of [NotallyX](https://github.com/Crustack/NotallyX) by
[Crustack](https://github.com/Crustack), itself based on [Notally](https://github.com/OmGodse/Notally)
by [OmGodse](https://github.com/OmGodse). It uses a modified version of
[Fossify Commons](https://github.com/FossifyOrg/Commons). The scan of documents comes from
[FairScan](https://github.com/pynicolas/FairScan) by Pierre-Yves Nicolas, and the text is read by
[Tesseract](https://github.com/tesseract-ocr/tesseract). Thanks to them and to all the
[contributors and translators](CONTRIBUTORS.md), where the other components are listed. The source code
is at <https://github.com/klaver-apps/notes>.

Notes is free software, released under the [GNU General Public License v3.0](LICENSE.md), like the
projects it comes from. Please don't report bugs of Notes to NotallyX: the Linux app, the
synchronisation and the other changes of this fork are not part of it.
