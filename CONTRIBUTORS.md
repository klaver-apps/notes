# Contributors

Notes builds on the work of the people who made [NotallyX](https://github.com/Crustack/NotallyX) by
[Crustack](https://github.com/Crustack) and the original [Notally](https://github.com/OmGodse/Notally) by
[OmGodse](https://github.com/OmGodse), and of everyone who contributed code and translations to them. Thank you!

### Documents and scan

The documents of Notes (scan, crop, enhancement, PDF, text recognition) come from
[FairScan](https://github.com/pynicolas/FairScan) by Pierre-Yves Nicolas and its contributors, licensed under the
GNU GPL v3 like Notes. Its code was copied once from version 2.4.0 (commit `1f0fce5`, 2026-11-18), then adapted: the
image processing (`scan-core/`, package `org.fairscan.imageprocessing`, and the crop in `scan-core/src/crop/`), the
camera, crop and text recognition code of the Android app, the PDF writer and their tests. Each file taken from
FairScan keeps its copyright header ("Copyright 2025-2026 The FairScan authors"). The two photos of reference of the
tests (`scan-core/src/fixtures/scan/fairscan-img01.jpg`, `fairscan-img02.jpg`) are reduced copies of FairScan's.

### Components

The components that Notes took or uses, with their licenses: the code it comes from, the model,
languages, fonts and icons it embeds, and the libraries of both apps. The screens "Credits and
licenses" of both apps (Settings) list the same components, with the full text of each license and
the notices (NOTICE files, copyright lines) they ask for. The license of Notes is the
[GNU GPL v3](LICENSE.md).

<!-- credits:start -->
<!-- Written from shared/src/commonMain/…/credits/Credits.kt by CreditsTest (NOTES_RECORD_FIXTURES=1): change Credits.kt, not this table. -->

| Component | Author | License | Apps |
| --- | --- | --- | --- |
| [NotallyX](https://github.com/Crustack/NotallyX) | Crustack | GNU General Public License v3.0 | Android, Linux |
| [Notally](https://github.com/OmGodse/Notally) | OmGodse | GNU General Public License v3.0 | Android, Linux |
| [Fossify Commons](https://github.com/FossifyOrg/Commons) | Fossify | GNU General Public License v3.0 | Android, Linux |
| [FairScan 2.4.0 (commit 1f0fce5)](https://github.com/pynicolas/FairScan) | Pierre-Yves Nicolas and the FairScan contributors | GNU General Public License v3.0 | Android, Linux |
| [FairScan segmentation model v1.2.0](https://github.com/pynicolas/fairscan-segmentation-model) | Pierre-Yves Nicolas | GNU General Public License v3.0 | Android |
| [tessdata\_fast (languages of the text recognition)](https://github.com/tesseract-ocr/tessdata_fast) | Tesseract OCR | Apache License 2.0 | Android |
| [TesseractGlyphLessFont (text layer of the PDFs)](https://github.com/tesseract-ocr/tesseract) | Tesseract OCR | Apache License 2.0 | Android, Linux |
| [Figtree](https://github.com/erikdkennedy/figtree) | The Figtree Project Authors | SIL Open Font License 1.1 | Android, Linux |
| [Material Symbols](https://github.com/google/material-design-icons) | Google | Apache License 2.0 | Android, Linux |
| [OpenCV 4.12 (Android), 4.9 packaged by OpenPnP (Linux app)](https://opencv.org) | OpenCV team | Apache License 2.0 | Android, Linux |
| [LiteRT](https://github.com/google-ai-edge/LiteRT) | Google | Apache License 2.0 | Android |
| [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) | Adaptech s.r.o., Robert Pösel | Apache License 2.0 | Android |
| [Tesseract OCR 5.5 (in Tesseract4Android)](https://github.com/tesseract-ocr/tesseract) | The Tesseract OCR contributors | Apache License 2.0 | Android |
| [Leptonica 1.85 (in Tesseract4Android)](http://www.leptonica.org) | Dan Bloomberg | BSD 2-Clause License | Android |
| [libpng 1.6 (in Tesseract4Android)](http://www.libpng.org/pub/png/libpng.html) | The PNG Reference Library Authors | PNG Reference Library License v2 | Android |
| [libjpeg 9f (in Tesseract4Android)](https://www.ijg.org) | Independent JPEG Group | Independent JPEG Group License | Android |
| [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) | Tom Roush | Apache License 2.0 | Android |
| [Apache PDFBox and FontBox](https://pdfbox.apache.org) | The Apache Software Foundation | Apache License 2.0 | Linux |
| [Apache Commons Logging](https://commons.apache.org/proper/commons-logging/) | The Apache Software Foundation | Apache License 2.0 | Linux |
| [Reorderable](https://github.com/Calvin-LL/Reorderable) | Calvin Liang | Apache License 2.0 | Android |
| [Zoomable](https://github.com/usuiat/Zoomable) | usuiat | Apache License 2.0 | Android |
| [AndroidX (Jetpack): Room, WorkManager, Navigation, CameraX, Compose, Media3…](https://developer.android.com/jetpack/androidx) | The Android Open Source Project | Apache License 2.0 | Android, Linux |
| [Material Components for Android](https://github.com/material-components/material-components-android) | Google | Apache License 2.0 | Android |
| [Kotlin and kotlinx (coroutines, serialization, collections, datetime, atomicfu)](https://kotlinlang.org) | JetBrains | Apache License 2.0 | Android, Linux |
| [Compose Multiplatform and Skiko](https://github.com/JetBrains/compose-multiplatform) | JetBrains | Apache License 2.0 | Android, Linux |
| [Skia (in Skiko)](https://skia.org) | Google | BSD 3-Clause License | Linux |
| [JetBrains Runtime (OpenJDK)](https://github.com/JetBrains/JetBrainsRuntime) | JetBrains, Oracle and the OpenJDK contributors | GNU General Public License v2.0 with the Classpath Exception | Linux |
| [Koin](https://insert-koin.io) | Kotzilla and the Koin contributors | Apache License 2.0 | Android |
| [Guava, Dagger, Tink, Gson, FlatBuffers, AutoValue, Error Prone and J2ObjC annotations](https://github.com/google) | Google | Apache License 2.0 | Android |
| [JSR 305 annotations](https://code.google.com/archive/p/jsr-305/) | FindBugs | Apache License 2.0 | Android |
| [JSpecify](https://jspecify.dev) | The JSpecify Authors | Apache License 2.0 | Android, Linux |
| [Checker Framework qualifiers](https://checkerframework.org) | The Checker Framework developers | MIT License | Android |
| [Jakarta Dependency Injection and javax.inject](https://github.com/jakartaee/inject) | Eclipse Foundation, the JSR-330 Expert Group | Apache License 2.0 | Android |
| [Stately](https://github.com/touchlab/Stately) | Touchlab | Apache License 2.0 | Android |
| [RxJava and RxAndroid](https://github.com/ReactiveX/RxJava) | The RxJava and RxAndroid contributors | Apache License 2.0 | Android |
| [Reactive Streams](https://www.reactive-streams.org) | The Reactive Streams contributors | Creative Commons Zero v1.0 Universal | Android |
| [SQLCipher for Android](https://www.zetetic.net/sqlcipher/) | Zetetic LLC | BSD 3-Clause License | Android |
| [SQLite JDBC (Willena's build, with SQLite3 Multiple Ciphers)](https://github.com/Willena/sqlite-jdbc-crypt) | Taro L. Saito, Willena and the sqlite-jdbc contributors | Apache License 2.0, BSD 2-Clause License | Linux |
| [SQLite3 Multiple Ciphers (in SQLite JDBC)](https://github.com/utelle/SQLite3MultipleCiphers) | Ulrich Telle | MIT License | Linux |
| [SQLite (in SQLCipher and SQLite JDBC)](https://sqlite.org) | D. Richard Hipp and the SQLite developers | Public domain | Android, Linux |
| [Zip4j](https://github.com/srikanth-lingala/zip4j) | Srikanth Reddy Lingala | Apache License 2.0 | Android, Linux |
| [zstd-jni (Zstandard)](https://github.com/luben/zstd-jni) | Luben Karavelov, Meta Platforms | BSD 2-Clause License, BSD 3-Clause License | Android |
| [jsoup](https://jsoup.org) | Jonathan Hedley | MIT License | Android, Linux |
| [commonmark-java](https://github.com/commonmark/commonmark-java) | Atlassian, Robin Stocker | BSD 2-Clause License | Android, Linux |
| [Simple XML and the StAX API](https://simple.sourceforge.net) | Niall Gallagher, Codehaus | Apache License 2.0 | Android |
| [Jackson Core](https://github.com/FasterXML/jackson-core) | FasterXML | Apache License 2.0 | Android |
| [Apache FreeMarker](https://freemarker.apache.org) | The Apache Software Foundation | Apache License 2.0 | Android |
| [ez-vcard and vinnie](https://github.com/mangstadt/ez-vcard) | Michael Angstadt | BSD 2-Clause License, MIT License, Apache License 2.0 | Android |
| [Joda-Time](https://www.joda.org/joda-time/) | Joda.org | Apache License 2.0 | Android |
| [PrettyTime](https://github.com/ocpsoft/prettytime) | OCPsoft | Apache License 2.0 | Android |
| [Glide](https://github.com/bumptech/glide) | Google, the Glide authors | BSD 2-Clause License, Apache License 2.0, MIT License | Android |
| [Subsampling Scale Image View](https://github.com/davemorrissey/subsampling-scale-image-view) | David Morrissey | Apache License 2.0 | Android |
| [SwipeDrawer](https://github.com/Leaqi/SwipeDrawer) | Leaqi | Apache License 2.0 | Android |
| [AndroidFastScroll](https://github.com/zhanghai/AndroidFastScroll) | Hai Zhang | Apache License 2.0 | Android |
| [RecyclerView-FastScroller](https://github.com/tibbi/RecyclerView-FastScroller) | FutureMind, Tibor Kaputa | Apache License 2.0 | Android |
| [RtlViewPager](https://github.com/naveensingh/rtl-viewpager) | Diego Gómez Olvera, Naveen Singh | Apache License 2.0 | Android |
| [PatternLockView](https://github.com/aritraroy/PatternLockView) | Aritra Roy | Apache License 2.0 | Android |
| [Reprint](https://github.com/tibbi/reprint) | AJ Alt, Tibor Kaputa | Apache License 2.0 | Android |
| [CustomActivityOnCrash](https://github.com/Ereza/CustomActivityOnCrash) | Eduard Ereza Martínez | Apache License 2.0 | Android |
<!-- credits:end -->

### Translations
1. 🇬🇧 English
2. 🇭🇺 Hungarian
3. 🇬🇷 Greek by xamps
4. 🇳🇱 Dutch by [tlmnot](https://github.com/tlmnot)
5. 🇨🇿 Czech by [tomo90](https://github.com/tomo90)
6. 🇯🇵 Japanese by [kato-k](https://github.com/kato-k)
7. 🇦🇩 Catalan by retiolus
8. 🇵🇱 Polish by [ZiomaleQ](https://github.com/ZiomaleQ), [rehork](https://github.com/rehork)
9. 🇸🇰 Slovak by [Juraj Liso](https://github.com/LiJu09)
10. 🇮🇩 Indonesian by [zmni](https://github.com/zmni)
11. 🇮🇹 Italian by Luigi Sforza, [IlmastroStefanuzzo](https://github.com/IlmastroStefanuzzo)
12. 🇪🇸 Spanish by Jose Casas
13. 🇹🇷 Turkish by Helpful User
14. 🇺🇦 Ukrainian by Alex Shpak
15. 🇩🇰 Danish by [shoddysheep](https://github.com/shoddysheep)
16. 🇸🇪 Swedish by Erik Lindström
17. 🇷🇺 Russian by Denis Bondarenko, Lyyako
18. 🇫🇷 French by Arnaud Dieumegard, [Co-7](https://github.com/Co-7)
19. 🇧🇷 Portuguese (Brazil) by [fabianski7](https://github.com/fabianski7)
20. 🇵🇹 Portuguese (Portugal) by [joaopmatos](https://github.com/joaopmatos)
21. 🇳🇴 Norwegian (Bokmål) by Fredrik Magnussen, [Erik Thom](https://github.com/erikthm)
22. 🇳🇴 Norwegian (Nynorsk) by [Erik Thom](https://github.com/erikthm)
23. 🇵🇭 Tagalog by Isaiah Collins Abetong
24. 🇨🇳 Chinese (Simplified) by [Austin Huang](https://github.com/austinhuang0131), [sr093906](https://github.com/sr093906)
25. 🇩🇪 German by Maximilian Braunschmied, [jonas-haeusler](https://github.com/jonas-haeusler),
[samuel141](https://github.com/samuel141), [nautilusx](https://github.com/nautilusx)
26. 🇻🇳 Vietnamese by [mastoduy](https://github.com/mastoduy)