---
title: ❓ FAQ
sidebar_position: 9
---

# FAQ - Frequently Asked Questions

This page answers common questions about Notes. Notes is a fork of NotallyX: please report its bugs on the GitHub repository of Notes, not to NotallyX (see [I found a bug](#i-found-a-bug-how-do-i-report-it)).

## General Questions

### What is Notes?

Notes is a minimalistic yet powerful note-taking app for Android and Linux. It is a fork of [NotallyX](https://github.com/Crustack/NotallyX), itself an extended version of the original Notally app, with additional features and improvements. The app focuses on providing a clean, intuitive interface while offering rich functionality.

### Is Notes free?

Yes, Notes is completely free and open-source (GPL 3.0). There are no in-app purchases, subscriptions, or advertisements.

### What devices does Notes support?

Notes supports Android devices running Android 16 (API level 36) and above. A companion app runs on Linux computers (64-bit, Debian-based distributions), see [Install the Linux App](linux-app/installation.mdx).

### Where can I download Notes?

From the **Releases** page of the GitHub repository of Notes:
- **Android**: the `.apk` file, to open on your phone (Android 16 or later)
- **Linux**: the `.deb` package (64-bit, Debian-based distributions), see [Install the Linux App](linux-app/installation.mdx)

Notes is not published on Google Play nor F-Droid. The NotallyX apps found there are a different app, without the Linux app nor the synchronisation.

## Data and Privacy

### Where are my notes stored?

Your notes are stored locally on your device. Notes does not upload your data to any cloud service unless you explicitly use a cloud storage service to back up your notes.
If you pair your phone with the Linux app, your notes are also stored on your computer, encrypted, and travel directly between the two devices on your local network.

### Does Notes collect any data about me?

No, Notes does not collect any personal data or usage statistics. Your notes remain private on your device. The only request Notes makes to the Internet is the download of a text recognition language for scanned documents, when you ask for it in the settings (GitHub then sees your IP address and the language, as for any download): see [Security and Privacy](security-privacy.mdx#text-recognition-languages).
For the privacy policy of this fork, see `Privacy-Policy.md` at the root of its repository (the one of NotallyX doesn't cover the Linux app nor the synchronisation).

### What happens to my notes if I uninstall the app?

If you uninstall Notes, your notes will be deleted unless you've created a backup. We recommend creating a backup before uninstalling the app.

### Can I transfer my notes to a new device?

Yes, you can use the backup and restore feature to transfer your notes to a new device:
1. Create a backup on your old device
2. Transfer the backup file to your new device
3. Install Notes on your new device
4. Use the import backup and settings feature to import your notes

## Features and Usage

### Can I sync my notes across multiple devices?

Yes, between your phone and your Linux computers: Notes synchronises them directly over your local network, without a server, an account or the Internet. See [Pairing and Synchronisation](linux-app/pairing-and-sync.mdx).

There is no synchronisation between two phones, and no synchronisation over the Internet. You can still copy your backup files between devices with a cloud storage service, see [Backups](features/backups.mdx).

### Can I recover deleted notes?

**Move to bin** moves a note to the **Bin** (⋮ in the search bar, then **Bin**), where **Restore** brings it back. If you delete notes from the Bin (**Delete forever** or **Empty bin**), they are permanently removed.
If you've accidentally deleted a note permanently, you can restore it from a backup if you have one. Otherwise, permanently deleted notes cannot be recovered.

### Why are my checked list items moving to the bottom?

By default, Notes automatically sorts checked items to the bottom of lists. You can disable this feature in "Settings" > "Behavior" >  "Sort List items".

### Can I use Notes for password storage?

While you can lock the app itself, I don't recommend using Notes as a password manager. Dedicated password management apps offer more security features specifically designed for storing sensitive credentials.

### How do I create a reminder for a note?

1. Inside a Note, tap the '...' button in the bottom right corner
2. Tap "Reminders"
3. Select a date and time for the reminder
4. Select if the reminder should repeated and if yes in what interval
5. Tap "Save"
6. When the configured point in time is reached, you will get a notification for the note

### Can I change the font in notes?

Currently, Notes uses the system font and doesn't support changing to different fonts. However, you can use change the text size in "Settings" > "Appearance" > "Text Size"

## Troubleshooting

### The app crashed. What should I do?

If Notes crashes, you'll see a crash screen that lets you copy the error, view the logs and export a backup of your notes. Nothing is sent anywhere: the app has no crash reporting.

To report the crash, open an issue on the GitHub repository of Notes with the copied error and the steps that led to it (see [I found a bug](#i-found-a-bug-how-do-i-report-it)).

### My notes disappeared. How can I recover them?

If your notes have disappeared, try the following:
1. Restart the app
2. Check if you're viewing a specific label (check the sidebar)
3. Try searching for your notes
4. Restore from a backup if available

### Why can't I create or edit notes?

This could be due to:
1. Storage permission issues - check that Notes has storage permissions
2. Storage space - ensure your device has available storage
3. App data corruption - try clearing the app cache (not data) in your device settings

### The app is slow. How can I improve performance?

If you're experiencing performance issues:
1. Reduce the number of notes by archiving or deleting unnecessary ones
2. Disable auto-sort for checked items if you have very long lists
3. Ensure your device has sufficient free storage

## Beta Testing and Development

### How can I try new features before they're released?

You can join the beta program:
1. Build the beta variant of this repository (the BETA releases of NotallyX are not this fork)
2. Install the BETA version (it will be installed as a separate app called "Notes BETA")
3. Provide feedback on new features

#### Will the beta version affect my regular Notes data?

No, the beta version uses a separate data store and won't affect your regular Notes app data.

### How can I contribute to Notes?

See our [Contribution Guidelines](contributing.md) for information on how to contribute to the project.

### I found a bug. How do I report it?

Open an issue on the GitHub repository of Notes, with the steps that lead to the bug. The app sends no crash report by itself. Please don't report its bugs to NotallyX, which doesn't have the Linux app nor the synchronisation.

When the app crashes, its crash screen lets you copy the error and view the logs, to keep them with the steps that led to the crash.
