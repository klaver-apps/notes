<h2 align="center">
    <img src="fastlane/metadata/android/en-US/images/icon.png" alt="icon" width="90"/>
    <br />
    <b>Notes | Minimalistic note taking app</b>
    <p>Personal fork of <a href="https://github.com/Crustack/NotallyX">NotallyX</a> by Crustack (application ID <code>com.klaver.notes</code>). The store badges below link to the original NotallyX app.</p>| Minimalistic note taking app</a></b>
    <p>
        <center>
            <a href="https://ko-fi.com/crustack"><img alt='Donate' height='30' src='documentation/static/img/kofi_donate.svg' /></a>
        </center>
    </p>
    <p>
        <center>
            <a href='https://play.google.com/store/apps/details?id=com.philkes.notallyx&pcampaignid=pcampaignidMKT-Other-global-all-co-prtnr-py-PartBadge-Mar2515-1'><img alt='Get it on Google Play' src='https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png' height='80'/></a>
            <a href="https://f-droid.org/en/packages/com.philkes.notallyx"><img alt='IzzyOnDroid' height='80' src='https://fdroid.gitlab.io/artwork/badge/get-it-on.png' /></a>
            <a href="https://apt.izzysoft.de/fdroid/index/apk/com.philkes.notallyx"><img alt='F-Droid' height='80' src='https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png' /></a>
        </center>
    </p>
</h2>

<div style="display: flex; justify-content: space-between; width: 100%;">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Image 6" style="width: 32%;"/>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Image 2" style="width: 32%;"/>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Image 3" style="width: 32%;"/>
</div>

<div style="display: flex; justify-content: space-between; width: 100%;">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Image 4" style="width: 32%;"/>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" alt="Image 5" style="width: 32%;"/>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" alt="Image 7" style="width: 32%;"/>
</div>


### Features
[Notally](https://github.com/OmGodse/Notally), but eXtended

<h4><a href="https://crustack.github.io/NotallyX/">See Documentation</a></h4>

* Create **rich text** notes with support for bold, italics, mono space and strike-through
* Create **task lists** and order them with subtasks (+ auto-sort checked items to the end)
* Set **reminders** with notifications for important notes
* Complement your notes with any type of file such as **pictures**, PDFs, etc.
* **Sort notes** by title, last modified date, creation date
* **Color, pin and label** your notes for quick organisation
* Add **clickable links** to notes with support for phone numbers, email addresses and web urls
* **Undo/Redo actions**
* Use **Home Screen Widget** to access important notes fast
* **Lock your notes via Biometric/PIN**
* Configurable **auto-backups**
* **Import from other apps** such as [Evernote](https://evernote.com/), [Google Keep](https://keep.google.com/), [Quillpad](https://quillpad.github.io/)
* Create quick audio notes
* Display the notes either in a **List or Grid**
* Quickly share notes by text
* Extensive preferences to adjust views to your liking
* Actions to quickly remove checked tasks
* Adaptive android app icon
* Android 16 and up
* **Linux app** with the same notes, **synchronised with your phone over your local network**, without a server or an account (see below)

### Linux app and synchronisation

Notes also runs on Linux computers (Compose Desktop, Debian package for amd64). The Linux app has the features of the Android app (rich text, lists with subtasks, labels, attachments and audio recordings, hidden notes, reminders, backups in the same format) and the same look, and lives in the system tray.

The phone and the computer synchronise **directly on the local network**, the way KDE Connect does: pairing by comparing a six-digit code on both screens, then a TLS 1.3 connection between paired devices only (port 47231/tcp, discovery by mDNS). There is no server and no account, and the phone needs no permanent notification: changes go live while Notes is open, when you leave it, and every 15 minutes on Wi-Fi otherwise.

```bash
./gradlew :desktop:packageDebian                                   # needs a JDK with jlink and jpackage
sudo apt install ./desktop/build/package/notes-desktop_<version>_amd64.deb
```

Documentation: [Install the Linux app](documentation/docs/linux-app/installation.mdx), [Pairing and synchronisation](documentation/docs/linux-app/pairing-and-sync.mdx), [Troubleshooting](documentation/docs/linux-app/troubleshooting.mdx) (firewall, discovery).

---

### Bug Reports / Feature-Requests

This fork has no public repository nor issue tracker. Please **don't report its bugs to NotallyX**: the upstream project
doesn't have the Linux app, the synchronisation nor the other changes of this fork.

When the app crashes, its crash screen lets you copy the error, view the logs and export a backup of your notes. Nothing is
sent anywhere: the app has no crash reporting.

Beta builds (`Notes BETA`, another `applicationId` with its own data) and release builds are built from this repository;
the beta releases and the APK signing certificate of NotallyX don't apply to this fork.

### Translations

All translations are crowd sourced.
For details on how to contribute translations and what languages are available, see [TRANSLATIONS](./TRANSLATIONS.md)

### Contributing

If you would like to contribute code yourself, just grab any open issue (that has no other developer assigned yet), leave a comment that you want to work on it and start developing by forking this repo.

The project is written in Kotlin, I highly recommend using Android Studio for development. It has three Gradle modules: `android/` (the Android app), `shared/` (Kotlin Multiplatform code used by both apps: notes as the devices exchange them, merge, synchronisation, transport) and `desktop/` (the Linux app). It builds with the Commons library checked out next to it (`../commons`). Also be sure to test your changes with an Android device/emulator that uses the same Android SDK Version as defined in the `build.gradle` `targetSdk`.

Before submitting your proposed changes as a Pull-Request, make sure all tests are still working (`./gradlew test`, `./gradlew :shared:allTests :desktop:test`), and run `./gradlew ktfmtFormat` for common formatting (also executed automatically as pre-commit hook). See also the [contributing guide](documentation/docs/contributing.md).

### Attribution
Notes is a fork of [NotallyX](https://github.com/Crustack/NotallyX), developed by [Crustack](https://github.com/Crustack).

The original Notally project was developed by [OmGodse](https://github.com/OmGodse) under the [GPL 3.0 License](https://github.com/OmGodse/Notally/blob/master/LICENSE.md).

In accordance to GPL 3.0, this project is licensed under the same [GPL 3.0 License](https://github.com/Crustack/NotallyX/blob/main/LICENSE.md).


