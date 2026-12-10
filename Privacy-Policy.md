## Privacy Policy

This privacy policy applies to the Notes app (a fork of NotallyX) for Android devices and to its Linux app (together hereby referred to as "Application"), created as an Open Source service. This service is intended for use "AS IS".

### What information does the Application obtain and how is it used?

The Application does not obtain any information when you download and use it. Registration is not required to use the Application.

### Does the Application use the network?

Only to synchronise your notes between your own devices, on your local network. When you pair your phone with the Linux app, the two devices exchange your notes, labels, attachments and reminders directly, over a connection encrypted with TLS 1.3 that only the paired devices can open. There is no server: nothing is sent to the developer, to a cloud service or to the Internet, and the phone never synchronises over the mobile network. To be found, the Linux app announces itself on the local network (mDNS) with the name of the computer.

Without pairing, the Application exchanges nothing.

One exception, only when you ask for it: the text of scanned documents is recognized on the phone, offline, in French and English, which come with the Application. When you tap the download button of another language (Settings › Documents › Text recognition languages), the phone downloads that one file from GitHub (`raw.githubusercontent.com`, the `tessdata_fast` models of the Tesseract project, at a fixed version), over HTTPS. GitHub then receives what any website receives from a download: the IP address of your phone, the name of the file (that is, the language) and the standard `User-Agent` header that Android adds to every request (`Dalvik/2.1.0 (Linux; U; Android 16; Pixel 7 Build/…)`, which gives the version of Android and the model of your phone). Nothing else is sent: no note, no identifier, no account. The file is checked (SHA-256) before it is used and thrown away if it is not the expected one. This never starts on its own, in the background or when the Application starts. A download under way continues as long as that screen stays open, even if the Application goes to the background; leaving the screen cancels it. The Linux app never downloads anything.

### Where are my notes stored?

On your devices only. On the phone, in the storage of the Application. On a Linux computer, in your home folder, where the database and the attachments are always encrypted, with a key kept by the wallet of your desktop (or in a file only you can read). Backups go only where you choose to write them.

### Does the Application collect precise real time location information of the device?

This Application does not collect precise information about the location of your mobile device.

### Do third parties see and/or have access to information obtained by the Application?

Since the Application does not collect any information, no data is shared with third parties. Your notes only go to the devices you paired yourself. Downloading a text recognition language, on your request, is a plain download from GitHub (see above): GitHub sees your IP address, the language and the `User-Agent` of Android, as for any download.

### Your Consent

By using the Application, you are consenting to this Privacy Policy now and as amended by the developer.

### Contact Us

If you have any questions regarding privacy while using the Application, or have questions about the practices, please open an issue on the [GitHub repository of Notes](https://github.com/klaver-apps/notes).

This privacy policy is effective as of 2024-10-30, updated on 2026-11-17 (synchronisation on the local network and Linux app; contact) on 2026-11-22 (download of a text recognition language, on request) and on 2026-12-10 (the `User-Agent` sent by that download; when it is cancelled)
