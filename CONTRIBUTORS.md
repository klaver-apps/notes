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

Files embedded in the app or downloaded on request:

| Component | Author | License |
| --- | --- | --- |
| [FairScan segmentation model](https://github.com/pynicolas/fairscan-segmentation-model) v1.2.0 (finds the page on the photo) | Pierre-Yves Nicolas | GNU GPL v3 |
| [`tessdata_fast`](https://github.com/tesseract-ocr/tessdata_fast) languages (French and English embedded, the others downloaded on request) | Tesseract OCR | Apache License 2.0 |
| `TesseractGlyphLessFont.ttf` (invisible text layer of the PDF), from Tesseract through FairScan | Tesseract OCR | Apache License 2.0 |

Libraries:

| Library | Used by | License |
| --- | --- | --- |
| [OpenCV](https://opencv.org/) 4.12 (Android) and 4.9 ([packaged by OpenPnP](https://github.com/openpnp/opencv), Linux app) | both apps | Apache License 2.0 |
| [LiteRT](https://github.com/google-ai-edge/LiteRT) | Android | Apache License 2.0 |
| [CameraX](https://developer.android.com/jetpack/androidx/releases/camera) and Jetpack Compose | Android | Apache License 2.0 |
| [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) ([Tesseract](https://github.com/tesseract-ocr/tesseract), with Leptonica, libpng and libjpeg) | Android | Apache License 2.0 (Tesseract4Android, Tesseract); BSD-style licenses (Leptonica, libpng, libjpeg) |
| [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) | Android | Apache License 2.0 |
| [Apache PDFBox](https://pdfbox.apache.org/) | Linux app | Apache License 2.0 |
| [Reorderable](https://github.com/Calvin-LL/Reorderable) | Android | Apache License 2.0 |
| [Zoomable](https://github.com/usuiat/Zoomable) | Android | Apache License 2.0 |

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