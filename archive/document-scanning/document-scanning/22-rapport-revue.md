# 22 Rapport de la revue finale : Documents et scan

> Rapport de la sous-étape [22 Revue finale](22-revue-finale.md) de [Documents et scan](../document-scanning.md).

## En-tête

- **Commit vérifié** : Notes `740c89b6` (main, arbre propre ; dernier correctif `cdc5b93b`) ; Commons `d5c30fab8` (klaver, arbre
  propre). Chantier relu de `ce47a77e` (la spec) à `740c89b6` : 207 commits, 918 fichiers. Commons : 28 commits depuis le
  2026-11-21, dont ceux du chantier (`a3a5936c2`, `caa440b5e`, `2045624f6`, `331cfeb31`, `23665064f`, `98c060e79`, `d5c30fab8`).
- **Date** : 2026-12-09.
- **Méthode** :
  - relecture de `CLAUDE.md`, `AGENTS.md`, de la spec et de la consigne de 22 par le relecteur ;
  - relecture en lecture seule, par huit relecteurs sans contexte, de toutes les sous-étapes de 01 à 21g, de
    `tests-manuels.md`, de `choix-a-valider.md`, de `design.md`, de `docs/agent/` et du site. Chacun avait un lot (01–04, 05–07,
    08–12, 13–16, 17–19, 20/20b et doc, 21 côté Android, 21 côté PC avec les choix) et devait prouver chaque point par
    `fichier:ligne`, test ou commit ;
  - contrôle par le relecteur des anomalies les plus lourdes dans le code (« Détecter », PDF signé, politique, cache de PDFBox) ;
  - relance des vérifications listées ci-dessous, une commande Gradle à la fois (`--no-daemon --max-workers=1`).
- **Hors de la revue** : `sync-e2e.sh` et `backup-e2e.sh` n'ont pas été relancés. Ces scripts appairent puis oublient un PC
  d'essai sur le Pixel 7, et la consigne de 22 interdisait de toucher à l'appairage. Pas non plus de `connectedDebugAndroidTest` :
  il efface les données de l'app (`clearPackageData`), donc l'appairage. Aucune capture, aucun dump d'interface.

## Synthèse

**Le chantier tient l'essentiel de ses critères d'acceptation. Il n'y a aucune anomalie bloquante.** Aucune perte de données n'a
été trouvée, même en cherchant expressément :

- migration Room 16 et schéma 4 du PC : purement additifs et testés, base chiffrée comprise (`Migration16EncryptedTest` vert sur
  le Pixel 7) ;
- restauration qui ajoute, des deux côtés ;
- fusion des pages indépendante de l'ordre ;
- `SyncSessionSimulationTest` non affaibli : aucune assertion retirée, un seul `@Ignore`, sur un test nouveau ;
- jamais `INSERT OR REPLACE` d'une note, pas de SQL hors de `NotesWriter`, tables de synchro par `SyncDao`.

Les décisions D1 à D37 sont toutes tenues dans le code, en comptant les décisions prises ensuite par l'utilisateur (P8, P9 et C3
pour D4, C1 pour D24, D20 du 2026-11-28). Les règles transverses sont respectées :

- règle réseau : HTTPS, URL épinglée, pas de redirection, SHA-256, téléchargement au toucher seulement ;
- aucune dépendance qui téléphone, aucun test sur le vrai réseau ;
- `PrivateTemp` seul lieu du clair, OpenCV hors de `/tmp` (vérifié dans le `.deb`) ;
- notes masquées : jamais listées ailleurs, `keep = false` ;
- en-têtes de FairScan gardés (comparés à FairScan `1f0fce5`) ;
- crédits complets : toute dépendance ajoutée est créditée.

Ce qui reste :

1. **Trois défauts réels du code, peu fréquents** (`à corriger`) : « Détecter » du recadrage Android tourne sur le fil principal
   (A1) ; un PDF signé dont on a retiré une page est exporté tel quel, signature cassée et métadonnées comprises (A2) ; un écart
   entre le dossier affiché et le dossier enregistré dans l'éditeur Android, attrapé une fois sur quatre par le fuzz (A3).
2. **Des tests rouges ou fragiles hors de « Tout vérifier »** : `Migration14EncryptedTest` est toujours rouge (assertion périmée,
   relancé sur le Pixel 7), des tests instrumentés laissent des notes, et rien ne protège `UiTestBase` d'`am instrument`.
3. **Des textes oubliés** : le texte vide des notes masquées du PC et trois pages du site oublient les documents ou disent faux
   (P9).
4. **Une documentation en retard sur les décisions de 21c à 21g** : spec (D4, D18, D24, `VERSION = 4`, statuts du tableau), `design.md`,
   fichiers 21d, `choix-a-valider.md`, `AGENTS.md`.
5. **Critère « `sync-e2e.sh` et `backup-e2e.sh` passent avec des documents »** : tenu au 2026-11-22 (148/148, « Tout passe »).
   Depuis, seuls des scénarios ciblés ont tourné (`appairage documents` 24/24, `corbeille` 12/12 en 21f). La suite complète est
   **à relancer** après le format 4, la fusion C1 et la restauration par écriture dans la corbeille (B3 de 21f).

« Tout vérifier » était vert groupe par groupe juste avant la revue. Les seuls rouges relancés ici sont `Migration14EncryptedTest`
(hors de « Tout vérifier ») et un passage sur quatre de `NoteModelLifecycleFuzzTest`.

## Vérifications relancées

| Commande | Résultat |
| --- | --- |
| « Tout vérifier » groupe par groupe (`tout-verifier.sh` de l'orchestrateur, journaux du 2026-12-09 20 h 56 – 21 h 54, avant la revue) | vert : `assembleDebug`, `ktfmtCheck`, `verifyRoborazziDebug`, `:shared:allTests`, `:scan-core:test`, `:desktop:test`, `:desktop:verifyRoborazziJvm` ; `:desktop:check` rouge (`MainScreenScreenshotTest.selectionLight`), puis vert après `cdc5b93b` (`checkArdoiseSources` compris). Non relancé en entier, comme demandé |
| `NO_UPDATE_NOTIFIER=1 npm run build` (`documentation/`, node 24.11.1) | vert, aucun lien cassé signalé |
| `./gradlew :desktop:packageDebian` | vert, `notes-desktop_7.11.4_amd64.deb` de 85 Mo |
| `dpkg-deb -c` / `-I` et `.cfg` du lanceur | 267 entrées. `native/libopencv_java490.so` est dans le paquet et le jar d'openpnp est allégé (aucun natif dedans). Le chargement passe par `-Dnotes.opencv.library=$APPDIR/native/…`, jamais par `/tmp`. SQLite natif comme avant. `pdfbox-2.0.37.jar` et `scan-core.jar` présents. Dépendances Debian inchangées |
| `./gradlew assembleDebug assembleDebugAndroidTest` | vert ; APK debug de 164 Mo (dex non réduits), `arm64-v8a` seulement (aucun `lib/x86*` ni `armeabi`) |
| Pixel 7 : `adb -s $PIXEL7_SERIAL install -r` de l'app et de l'APK de test (données gardées), puis `am instrument -e class …` sur les seules classes sans `UiTestBase` et sans écriture dans la vraie base | `Migration16EncryptedTest` OK (1) ; `OpenCvLoadTest` OK (1) ; `PageReworkDeviceTest` OK (2) ; `DocumentPdfInstrumentedTest` OK (1) ; `DocumentExportInstrumentedTest` OK (3) ; **`Migration14EncryptedTest` FAILED** (`Migration14EncryptedTest.kt:149`, voir A4) |
| `:desktop:test --tests '*MainModelSettingsTest*' --tests '*DocumentTabTest*' --tests '*MainScreenScreenshotTest*' --rerun`, trois fois | 3 × vert (4 + 18 + 5 tests) |
| `:android:testDebugUnitTest --tests '*DocumentImportTest*' '*NoteModelLifecycleFuzzTest*' '*SyncPhoneMarksTest*' '*Migration16Test*' '*NotesDatabaseMigrationFuzzTest*' --rerun` | 26 sur 27 : **`NoteModelLifecycleFuzzTest` rouge** (graine 24, voir A3) ; `DocumentImportTest` 16/16, migrations et repères verts |
| `:android:testDebugUnitTest --tests '*NoteModelLifecycleFuzzTest*' --rerun`, trois fois de plus | 3 × vert : instable, 1 échec sur 4 |
| Autres apps sur Commons | non relancé : fait en 21e C5 le 2026-12-07, après le dernier commit de Commons (`d5c30fab8`). Les 8 apps compilent. Seul `utilities/separators-lab`, qui utilise `ArdoiseMenuItem` et `ArdoiseListRow`, n'a pas été compilé (ajouts compatibles, remarque) |
| `sync-e2e.sh`, `backup-e2e.sh`, `DocumentScanInstrumentedTest`, `DocumentReworkInstrumentedTest`, `PageTextInstrumentedTest`, `connectedDebugAndroidTest` | **non relancés** (appairage, vraie base, effacement des données : voir l'en-tête). À relancer par une sous-étape de corrections |

## Anomalies

Gravités : `bloquant` (perte de données, plantage, règle impérative violée, critère non tenu) ; `à corriger` ; `remarque`.
**Bilan : 0 bloquant, 20 à corriger (11 dans le code ou les tests, 9 dans la documentation), 31 remarques.**

### À corriger : code et tests

| # | Où | Constat | Règle | Correctif proposé |
| --- | --- | --- | --- | --- |
| A1 | `android/…/activity/note/EditDocumentActivity.kt:1033-1035`, `data/document/scan/DocumentScanner.kt:582-596`, `ScanEngine.kt:186-195` | « Détecter » du recadrage passe par `lifecycleScope.launch` (fil principal), puis `scanner.detect`, puis `OpenCvPageReworker.detect`, sans changer de dispatcher. Sur le fil principal tournent donc `ScanNatives.load()`, le décodage OpenCV de la photo (jusqu'à 12 Mpx), la réduction, le chargement de LiteRT et l'inférence (222 ms mesurés en 11). Seul `originalOf` passe en IO. Vérifié par le relecteur | AGENTS.md : pas de travail lourd sur le fil principal | `withContext(Dispatchers.Default)` autour de `reworker.detect(bytes)` (ou `scope.async` comme `rework`) ; test avec un faux `PageReworker` qui note `Looper.myLooper()` |
| A2 | `scan-core/src/pdfbox/…/PdfPageRemoval.kt:31-43`, `DocumentPdfWriter.kt:147-151,161-184` | Retirer une page d'un PDF signé (P9) le réécrit en entier et garde l'AcroForm, donc le `/Sig` et son ancienne `/ByteRange`. Si ce PDF est seul dans son document, `isSigned` répond vrai : l'export le copie à l'octet (C3), avec une signature désormais invalide, son `/Info` et son XMP (contre P8). Code vérifié par le relecteur ; aucun test sur ce cas ; même défaut sur les deux apps | décisions P8 et C3 de l'utilisateur ; comportement des deux côtés | dans `isSigned`, exiger que la dernière `/ByteRange` couvre le fichier jusqu'au bout (`br[2] + br[3] == taille`), ou retirer les `/V` de signature dans `PdfPageRemoval` ; test du contrat : `signed.pdf` moins une page, puis vérifier que l'export n'est ni copié à l'octet ni porteur de métadonnées |
| A3 | `android/src/test/…/viewmodel/edit/NoteModelLifecycleFuzzTest.kt` (graine 24) ; probablement `NoteModel.kt:600-605` (`leaveTheBinIfWritten`) et `saveNote` | Rouge 1 fois sur 4 ici, après la graine 29 en 20b. Suite de gestes : `… move to DELETED, convert to LIST, delete file, edit, auto-save ×3, back`. Résultat : en base `folder=NOTES`, à l'écran `folder=DELETED`. L'éditeur montre donc une note à la corbeille alors qu'elle en est sortie (règle B3 de 21f). Rien n'est perdu, le contenu est le même, mais l'invariant « enregistré = affiché » est violé selon le minutage. `leaveTheBinIfWritten` change `folder` depuis `saveNote`, qui peut tourner hors du fil principal (« save off main ») | test vert exigé ; un bug, d'abord un test rouge | rejouer la graine 24 jusqu'au rouge, puis ne changer `folder` que sur le fil de l'éditeur et après une écriture réussie. Retirer les délais réels du test |
| A4 | `android/src/androidTest/…/data/Migration14EncryptedTest.kt:149` (et 156-162) | **Rouge sur le Pixel 7** (relancé). Le test attend la révision 1 pour chaque note migrée, mais `SyncTracking.spread` (`0a1bbf9c`, 2026-11-14) les étale de 2 à n+1, comme le dit `Migration14Test.kt:361-369`. Relevé en 04 et jamais corrigé : la suite du test, le suivi et le déchiffrement d'une base 13 → 16 chiffrée, ne tourne plus. Ce n'est pas un défaut de l'app | critère « migrations testées, base chiffrée comprise » | reprendre les attentes de `Migration14Test` (révisions 2..5, `getRevision() == 5`, puis 6, 7, 8), et le voir vert sur le Pixel 7 |
| A5 | `android/src/main/res/values/strings.xml:902` et `values-fr/strings.xml:902` (`desktop_empty_hidden_notes_message`) | « Notes and lists you hide… », y compris dans l'onglet Documents vide (`MainScreen.kt:663-667`) ; le texte d'Android (`empty_hidden_notes_message:730`) cite les documents. Relevé en 21 pour 22, toujours ouvert | texte juste, notes masquées des deux côtés | « Notes, lists and documents… » / « Les notes, listes et documents… », puis réenregistrer les images qui le montrent |
| A6 | `android/src/androidTest/…/scan/DocumentReworkInstrumentedTest.kt:117`, `PageTextInstrumentedTest.kt:281` | Les documents « Essai revue » et « Essai OCR » ne sont jamais supprimés : il n'y a ni `finally` ni `@After`. `DocumentScanInstrumentedTest:236-242` le fait. Relevé en 21, ouvert | points relevés de 21 (« à faire ranger ») | `try/finally` avec `documents.remove` puis `BaseNoteDao.delete` |
| A7 | `android/src/androidTest/…/test/UiTestBase.kt:43` ; `docs/agent/android-tests-instrumentes.md` | Rien n'empêche de lancer une classe `UiTestBase` par `am instrument`, sans `clearPackageData`. En 21, `DataSchemaMigrationsTest` a ainsi chiffré la vraie base et activé le verrou. La règle n'est écrite que dans la spec ; la page de doc n'en dit rien, ni des classes sûres. La page annonce aussi « 44 » tests, alors qu'il y a 65 `@Test` | règles apprises en 21 ; une page fausse se corrige | `assumeTrue(arguments["clearPackageData"] == "true")` dans `setup()` ; un paragraphe dans la page (classes sûres : `scan.*` sans base, `Migration1xEncryptedTest`) |
| A8 | `scan-core/…`, côté PC (PDFBox 2.0.37) ; `~/.pdfbox.cache` créé le 2026-11-22 à 14 h 51 | Apache PDFBox écrit son cache des polices du système dans le dossier personnel, car `pdfbox.fontcache` n'est fixé nulle part (grep vide dans `desktop/` et `scan-core/`). Il le fait même en essai `--trial` et pendant les tests. Le fichier ne contient que des chemins de polices, aucune note | dossier d'essai isolé (CLAUDE.md) ; rien hors du dossier de données | `System.setProperty("pdfbox.fontcache", <cache de l'app ou PrivateTemp>)` au démarrage du PC et dans les tests |
| A9 | `android/…/OcrLanguageDownloader.kt:114-120` ; `Privacy-Policy.md:15`, `documentation/docs/security-privacy.mdx:124` | Le `User-Agent` n'est pas fixé, donc Android envoie `Dalvik/2.1.0 (Linux; U; Android NN; Pixel 7 Build/…)` : modèle et version d'Android. La politique dit « the IP address … and the name of the file. Nothing else is sent ». Comportement connu d'Android, non mesuré sur le téléphone ; le test JVM ne peut pas le voir | règle réseau, texte de la politique | `setRequestProperty("User-Agent", "Notes")` et un test de l'en-tête, ou le dire dans la politique |
| A10 | `desktop/…/editor/EditorAttachments.kt:1010-1019` | La barre « Ajout des fichiers » est un `LinearProgressIndicator` de Material 3 avec son écart et son point d'arrêt, sans la hauteur du design commun. Son texte `" · $done/$total"` est collé à la main. Code d'avant le chantier, relevé en 21c et dans la reprise du 2026-12-04 « à reprendre en 22 » | Design commun (`desktop-regles.md:63`) ; textes en ressources | `ArdoiseProgressIndicator(linear = true)` (ou les réglages de `NoteCard.kt:929`) et une chaîne `desktop_adding_files_progress` |
| A11 | `scripts/sync-e2e.sh`, `scripts/backup-e2e.sh` | Pas relancés en entier depuis le format 4 (21f C1), la fusion « plus récente » (21e C1) et la restauration par écriture dans la corbeille (21f B3). Non relancés en 22, à cause de l'appairage | critère d'acceptation (scripts verts avec des documents) | `NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb` puis `scripts/backup-e2e.sh`, Pixel 7 libre, PC d'essai seulement |

### À corriger : documentation

| # | Où | Constat | Correctif |
| --- | --- | --- | --- |
| D1 | `documentation/docs/linux-app/hidden-notes.mdx:31` ; `documentation/docs/security-privacy.mdx:34,37` | « their own Notes and Lists tabs », « hide notes and lists » : oublient les documents, sur le PC comme sur le téléphone (relevé en 21) | citer l'onglet Documents |
| D2 | `documentation/docs/linux-app/using-the-app.mdx:115` (et `:15`, remarque) | « The pages of an imported PDF … are only deleted as a whole » : faux depuis P9, et contraire à `features/documents.mdx`. Ligne 15 : il manque l'état « To update » (C4 de 21e) et la progression globale (21f C) | décrire la suppression d'une page (PDF réécrit) ; ajouter l'état |
| D3 | `AGENTS.md:65` ; `archive/document-scanning/document-scanning.md:242` ; `docs/agent/documents-scan.md:1604` | « `SyncFormat.VERSION = 3` » et l'écran qui montre `SyncProgress.filePercent`. Or `VERSION = 4` (`SyncFormat.kt:46`, 21f), `READABLE_SINCE = 3`, `SyncAmount` | « format 4 (3 pour les documents), lisible depuis 3 », comme `synchronisation.md:85` |
| D4 | spec `document-scanning.md:166` (D4), `:206` (D36), `:194` (D24), `:25` (ligne 06), `:180` (D18) ; `docs/agent/documents-scan.md:30,44,1016` | La spec ne reflète pas les décisions de l'utilisateur. D4 : P8 (PDF seul sans métadonnées), P9 (page retirée, PDF réécrit), C3 (PDF signé à l'octet), et « Le PDF lui-même ne change jamais » (l. 1016). D24 et la ligne 06 : C1 (l'image la plus récente seule gardée). D18 : Compose sert aussi à `ViewPdfActivity` (A26) et au bandeau de `DevicesFragment` (C4 de 21e) | une « Mise à jour » sous D4, D18 et D24, comme pour D20 ; corriger les trois lignes de `documents-scan.md` |
| D5 | spec, tableau de suivi l. 39, 41-45 ; « Points relevés en route » ; « Reprise de l'orchestration » | 21, 21b, 21c et 21e sont encore `ongoing`, avec des commentaires dépassés (« rouverte pour A22, A23 », « Tout vérifier à relancer ») ; 21b va en réalité jusqu'à A34. La ligne 20 dit encore « Q1 … réponse attendue ». Des points sont réglés sans être marqués : `checkArdoiseSources` (`022c741c`), `MainModelSettingsTest` (`cdc5b93b`), caméra lancée en 21, tas des tests à 1,5 Go et non 1 Go. Aucune reprise après 21e–21g. P11 ne cite pas 20b | statuts `done` avec un commentaire bref, une ligne « réglé par … » sous chaque point, une reprise finale |
| D6 | `archive/document-scanning/design/design.md` (inchangé depuis `64380d18`) | En retard sur les décisions de 21b à 21e : « Exporter en PDF… (Ctrl E) » est devenu Ctrl+Maj+E (B2) ; un PDF importé qu'on « ne supprime » qu'en entier, faux depuis P9 ; des documents masqués mêlés aux notes, alors que Q12 garde l'onglet ; page ouverte avec ses outils et « Copier » toujours visible, changé par A23, A25, A30 et A32 ; page en grand et « Terminer » grisé (21e A4–A5, 21f A2) ; pastille sombre (Q8) | une section « Écarts décidés après la validation » qui renvoie à 21b, 21d-écarts-*, 21e et 21f |
| D7 | `21d-ecarts-android.md:231` et suivants ; `21d-ecarts-pc.md` ; `21-essais-bout-en-bout.md:150-157` ; `21b` et `21c` | Statuts périmés : MA21 est « ouvert » alors qu'il est fait (C4) ; MA2, MA6, MA15–MA18, MA22 et MP18–MP21 sont en « question » alors qu'ils sont tranchés (Q1–Q13) ; MP16 est fait (`dd02898f`). 21 n'a pas de note de clôture (tâche 5). A22–A34 et P6–P18 sont restés « corrigée », alors que l'utilisateur les a validées. Q5 de 21b n'a pas sa réponse | mettre les statuts et une note de clôture |
| D8 | `docs/agent/documents-scan.md:1689-1701` ; spec l. 25 et 398-399 | La mesure Wi-Fi des 20 pages est dite « à refaire ». Elle a été faite le 2026-12-06 : 68,0 s du téléphone vers le PC, 36,6 s du PC vers le téléphone (`tests-manuels.md`, 21c l. 688) | écrire la mesure |
| D9 | `archive/document-scanning/choix-a-valider.md` | Aucune case cochée ; les réponses ne sont résumées que dans 21e (« 181 validés d'office, 31 par l'utilisateur »), sans correspondance choix par choix. Lignes déjà fausses à la présentation : 14.7 (`/Info` retiré par P8), 18.8 (menu complété en 19), 18.1 (zoom plafonné par P15), 20b.7 (« Klaver ») | un en-tête « réponses : voir 21e », ou le marquer archivé |

### Remarques

Code :

1. `desktop/…/MainModel.kt:821-1046` et `Main.kt:328-345` : **point demandé, `deleteLabel` lancé sans être attendu**. Ce n'est
   pas un cas à part : épingle, couleur, déplacement, suppression définitive, vider la corbeille, masquer et ordre des étiquettes
   passent tous par le `rememberCoroutineScope()` de la fenêtre (`App.kt:191`). `RunningApp.close` n'attend que `PendingWrites`.
   À l'arrêt, la composition est jetée et la portée annulée avant `storage.close()` :
   - (a) une écriture pas encore partie est annulée sans bruit ;
   - (b) une écriture en cours finit, car `NotesDatabase.close` prend le même verrou et la transaction est atomique ;
   - (c) dans une fenêtre très étroite, « Database closed » est seulement journalisé.

   Ni base abîmée ni plantage : au pire, un geste fait quelques millisecondes avant de quitter est perdu. Le défaut est antérieur
   au chantier, et `cdc5b93b` ne corrige que les tests. **Gravité : remarque.** Correctif : passer ces écritures, l'import et le
   retravail par `writes.launch` (`PendingWrites`, attendu à l'arrêt), avec un test `deleteLabel`, `scope.cancel()`,
   `writes.awaitAll`, étiquette supprimée.
2. Composants faits dans Notes au lieu de Commons (D34) : `presentation/view/note/document/Scrollbars.kt` (A30),
   `presentation/view/misc/ImageDotsView.kt` (G2), `WorkIndicator` (`CircularProgressIndicator` de Material, pas
   `ArdoiseProgressIndicator`), `CircleIconButton` (`CameraScreen.kt:454`). Ce ne sont pas des copies de Commons.
3. Journaux de debug laissés : `CameraLog` (48 appels, documenté, à garder), `utils/HomeScrollLog.kt` (378 lignes, `cf44ee04`,
   documenté nulle part) et `android/src/debug/…/CameraReferenceActivity.kt` (enquête close, à retirer). A33 demandait de juger en
   22.
4. `ktfmtCheck` et les dossiers de sources hors des modules. C'est un doute : à la lecture du plugin 0.27, `:desktop:ktfmtCheck`
   verrait `../scan-core/src/{pdfbox,crop,…}`, mais `android/src/pdfboxTest` échapperait. À mesurer (un espace en trop, `ktfmtCheck`,
   puis `git checkout`), puis corriger `AGENTS.md:22`.
5. `android/…/data/dao/BaseNoteDao.kt:258` : `OnConflictStrategy.REPLACE` sur l'index dérivé `PageTextIndex`. Ce n'est pas une note
   et rien ne se perd, mais c'est à justifier dans le KDoc ou à passer en `IGNORE` après un `DELETE`, comme sur le PC.
6. `android/src/debug/…/ComposeDemoScreen.kt`, son test et ses images : l'écran devait partir quand les vrais écrans auraient leurs
   images (02.6).
7. `android/build.gradle.kts:309` : `openStream()` sans délai d'attente au premier build. Et `gradle/libs.versions.toml:82` :
   `zoomable` 2.12.0 sans son commentaire (« 2.13+ exige compileSdk 37 »).
8. `OcrLanguageDownloader.kt:84` et `OcrLanguages.kt:73` : un `.part` laissé par un processus tué n'est jamais effacé. Il n'est
   jamais lu.
9. `EditDocumentActivity.kt:506,834` et `DocumentExports.deleteShared` : l'effacement vide tout `exported/documents/`, y compris les
   copies d'un autre éditeur ouvert, et il se fait sur le fil principal.
10. `EditDocumentActivity.handleSharedNote:573` : un `SEND` avec une URI `file://` est accepté ; c'est déjà le cas de l'éditeur des
    notes. Le refuser dans `sharedFiles`.
11. `DocumentScanner.kt:357-385` (`addPdf`) : une `OutOfMemoryError` levée par `pageCount` n'est pas attrapée (doute).
    `writeImage:276-279` : le format dépend du type MIME déclaré.
12. `utils/Probe.kt:212` (d'avant le chantier) : un `HandlerThread` et un écouteur de trames à chaque `Probe.install`, jamais
    arrêtés. Piste de la fuite mémoire des éditeurs sous Robolectric, qui reste ouverte, tas à 1,5 Go. Piste la plus probable :
    le `Recomposer` de chaque fenêtre, gardé dans `Recomposer._runningRecomposers`, parce que son annulation postée est perdue
    entre deux tests. À trancher par un vidage du tas.
13. `desktop/…/DocumentTabTest.kt:121-135` (`aVersionReceivedIsShownAtOnce`) : retombé en 21c malgré l'attente de 30 s, donc une
    course et non une lenteur (hypothèse : `derivedStateOf` lu depuis le fil du test). Vert 3 fois sur 3 ici, peut-être réglé par
    le `tearDown` de `cdc5b93b`.
14. PC, code du retravail :
    - `PageDetection.kt:216` : `mask.clone()` jamais libéré ;
    - `PageReworks.kt:65` : `detectPageClassically` n'est appelé nulle part ;
    - `DocumentImports.kt:358-369` : les orientations EXIF en miroir (4, 5, 7) sont traitées comme des rotations ;
    - `DocumentPageImages.kt:226-235` : `close()` lit `openPdf` hors du dispatcher de dessin (doute) ;
    - `PageReworkView.kt:382-435` : `Color.White` en dur.
15. Android : alphas noirs en dur (`CameraScreen.kt:425,467,486`, `MagnifyingGlass.kt:263`, `DocumentPagesUi.kt:627`) au lieu du
    `scrim` du design commun.
16. `shared/src/commonTest/…/SyncSessionSimulationTest.kt:440-451` : l'exemption de C1 ne vérifie que l'image remplacée juste avant.
    Le test ignoré `changesInAnyOrderWhenEveryMessageCrosses` (l. 543) reste une limite antérieure au chantier, mesurée. Et la
    branche `crossedAcknowledged` de `SyncSession.kt:1014` n'est ni dans `synchronisation.md` ni visée par un test nommé.
17. `android/…/data/dao/CommonDao.kt:206-215` : un corps trop long est coupé avec un simple `Log.w` (cas que les éditeurs ne
    produisent pas).
18. Corrections sans test rouge noté :
    - `73819119` (`ControlSocket.TRIAL_COMMANDS`) ;
    - `14c4c65c` (`deleted_chip` non traduit dans 29 langues) ;
    - `bb02c724` (`DocumentCardTexts.of` à la fermeture de la base, en 17) ;
    - `cdc5b93b` (test seulement, reproduit par un test jetable, ce qui est acceptable).
19. Images Roborazzi : `022c741c` réenregistre 34 images sans le dire dans son message (21e le dit). Les autres réenregistrements
    de 21c à 21g sont expliqués.
20. Commons : `utilities/separators-lab` utilise `ArdoiseMenuItem` et `ArdoiseListRow` et n'a pas été compilé par 21e C5 (ajouts
    compatibles).
21. Avant de publier : `Credits.SOURCE_URL` est vide (Q17, voulu) ; `documentation/docusaurus.config.ts:45` a encore un `editUrl` du
    modèle de Facebook (d'avant le chantier).
22. `PdfBadgeTest` et `CreditsScreenTest` (Android) n'appellent pas `unstickComposeUiDispatchers()`, à l'inverse de la règle de 21.
    C'est un doute : seulement utile s'ils ont un `LaunchedEffect` ou un `produceState`.

Documentation :

23. `docs/agent/documents-scan.md` :
    - le tableau « État » s'arrête à 20b ;
    - l. 497 dit « 64 % » alors que c'est le `scrim` à 65 % (A3 de 21e) ;
    - l. 2337 : `scan/CameraLog.kt` n'est pas repris de FairScan ;
    - l. 203-257 : les commandes de 04 à 21c sont rangées sous le titre de 03.
24. KDoc de `android/…/pdf/DocumentPdfs.kt:47` et `desktop/…/scan/DocumentPdfs.kt:38`, et § 14 de `documents-scan.md` (« pdfinfo …
    titre ») : le titre n'est plus dans les propriétés du PDF depuis P8.
25. `21c-essais-app-pc.md:190,830` et `21d-ecarts-pc.md:416` attribuent « libpng error: PNG input buffer is incomplete » à un
    fichier lu pendant qu'on l'écrit. C'est plus probablement le PNG coupé à 20 octets de `DocumentImportTest:263-266`, décodé par
    OpenCV (`PageCapture.kt:80`). Le message est inoffensif.
26. `AGENTS.md`, carte du dépôt : il manque `shared/credits/` et `desktop/…/editor/document/`.
27. `scripts/ocr-languages-table.sh:28` : un fichier déjà là est repris sans vérification, et la comparaison à l'arbre Git est faite
    à la main. Le commit de `tessdata_fast` est écrit en trois endroits.
28. `10-android-camera.md` dit « Statut : `ongoing` » dans ses notes, alors que la sous-étape est `done`.
29. `docs/agent/android-tests-instrumentes.md` : voir A7.
30. Taille : l'APK debug fait 164 Mo (dex non réduits). La taille de la release n'a pas été mesurée depuis le chantier (D26, risque
    de la spec).
31. 08 : le test des préférences de l'onglet couvre `DOCUMENT`, `NOTE` et une valeur inconnue, mais pas l'ancienne valeur `LIST`
    (même code).

## Vérification par sous-étape et par décision

### Sous-étapes

| Sous-étape | Tâches et conditions | Écarts |
| --- | --- | --- |
| 01 Design | tenues : validations citées v1–v5, `design.md`, `maquette.html`, commit `64380d18` avant toute interface | `design.md` en retard (D6) |
| 02 Build | tenues : Compose, catalogue, `DownloadVerifiedFilesTask` (HTTPS, SHA-256, cache, hors ligne), `abiFilters` vérifié dans l'APK, doc D26 | remarques 6, 7 |
| 03 `:scan-core` | tenues : 11 fichiers de FairScan `1f0fce5`, en-têtes identiques, seul `BlackAndWhiteTest` adapté ; OpenCV du PC hors de `/tmp` (code et `.deb`) ; `:scan-core:test` vert | — |
| 04 Modèle et bases | tenues : `Type.DOCUMENT` et `NoteType.DOCUMENT`, `NotePage`, `Migration16` additive, `16.json`, schéma 4 du PC, `Migration16Test` et `Migration16EncryptedTest` verts | A4 |
| 05 Comportements | tenues : D27, D28, D29, import JSON, doublons, rappels | A5, D1 |
| 06 Synchronisation | tenues : format (aujourd'hui 4, lisible depuis 3), refus des deux côtés, fichiers par empreinte, fusion symétrique, « OCR à refaire », suppression croisée relue et juste, simulation non affaiblie | A11, D3, D4, remarque 16 |
| 07 Sauvegardes | tenues : documents entiers, restauration qui ajoute (`adoptNoteSyncId`, `NotesRestore`), index refait, `importRawDatabase` juste (base supprimée avant), point 107 voulu et documenté | A11, remarque 17 |
| 08 Onglet et cartes | tenues : D5 (clés inchangées), carte A, recherche, onglet des notes masquées, correctif avec test rouge (`4213bcb0`) | remarque 31 |
| 09 Éditeur | tenues : éditeur fusionnant, suppression définitive avec les fichiers (test rouge, `7442f2ec`), une seule sauvegarde par sortie | — |
| 10 Caméra | tenues : CameraX, LiteRT, JPEG d'origine, HIGH, pas d'EXIF ; `theCameraOfADocument` vert en 21 (un échec isolé non gardé), caméra beaucoup changée depuis : à relancer | A6, remarque 15 |
| 11 Recadrage et revue | tenues, sauf le fil de « Détecter » | **A1** |
| 12 OCR | tenues : `PageTextWorker` sans notification ni service de premier plan, résultat jeté si l'empreinte change, `writeReadText` | A6 |
| 13 Imports et partage | tenues : sélecteur de photos, PDF à l'octet, `SEND`/`SEND_MULTIPLE`, aucune permission de stockage | remarques 10, 11 |
| 14 PDF | tenues : un seul écrivain, alias identiques, contrat de 13 cas, PDF verts sur le Pixel 7 | **A2**, A8, remarque 24 |
| 15 Export | tenues : partager, SAF, ouvrir avec, JPEG, qualité par défaut, copies effacées, export vert sur le Pixel 7 | remarque 9 |
| 16 Langues OCR | tenues : 118 langues, SHA-256, HTTPS, pas de redirection, téléchargement au toucher seulement, tests sur `127.0.0.1` | A9, remarques 8, 27 |
| 17 PC colonne et import | tenues : D6, carte et ligne, recherche, onglet des notes masquées, import (image entière, PDF), glisser | A5, D1 |
| 18 PC visionneuse et export | tenues : onglet, rendu PDFBox en IO, `PrivateTemp` et `LocalFileOpener`, PDF à côté | remarque 13 |
| 19 PC retravail | tenues : outils, recadrage commun, Détecter OpenCV classique, texte gardé « à refaire », `.deb` | remarque 14 |
| 20 Crédits et doc | tenues : 47 en-têtes de FairScan, `README.md`, `CONTRIBUTORS.md`, page Documents, site construit | D1, D2 |
| 20b Crédits dans les apps | tenues : source unique `Credits`, deux écrans, `CreditsModulesTest`, copyright « Klaver », toute dépendance du chantier créditée | remarque 21 |
| 21 Essais | tenues sur le fond (148/148, D15 essayé, `decode` relu et juste) | A11, D7, D8 |
| 21b, 21c, 21d | A1–A34, P1–P18, MA* et MP* corrigés dans le code, tests présents | D5, D7 |
| 21e, 21f, 21g | tenues, chaque point rouge puis vert (exceptions : remarque 18) | A3, A10 |

### Décisions

| Décisions | État | Preuve principale |
| --- | --- | --- |
| D1, D2, D3 | tenues | `NoteType.DOCUMENT`, `NotePage` (`NotePages.kt`), `BaseNote.pages` |
| D4 (avec P8, P9, C3) | tenue dans le code | `DocumentPdfWriter.kt:143-151`, `PdfPageRemoval` ; spec non amendée (D4) ; cas limite A2 |
| D5, D6 | tenues | `overview_tabs.xml`, `NotesPreferences.kt:60,62` ; `NavigationMenu.kt:199-213` |
| D7, D8 | tenues | manifeste l. 165-177, `EditDocumentActivity.exportAction` |
| D9, D10, D13 | tenues | `DocumentExports.kt:170-196`, `findPageOnPhoto`, aucun LiteRT ni Tesseract dans `desktop/` |
| D11, D12 | tenues | Tesseract sur Android seulement, `fra`/`eng` dans l'APK, `OcrLanguageDownloader` |
| D14, D15 | tenues | `attachmentKeys()` ; `SyncFormat.kt:46-49,113-121` |
| D16, D17 | tenues | pièces jointes ; `AttachmentStore` ; sauvegardes de référence |
| D18 | tenue pour les documents | Compose aussi ailleurs, par décision de l'utilisateur, à écrire (D4) |
| D19, D20 | tenues | `Credits.kt:133`, `CONTRIBUTORS.md`, ligne des réglages des deux apps |
| D21, D22, D37 | tenues | design `64380d18`, avant la fusion de `0af3be59` |
| D23 | tenue | aucun SANE |
| D24 (avec C1) | tenue | `PagesMerge`, `PagesMergeTest` (26 tests) ; spec non amendée |
| D25, D36 | tenues | `withText` / `writeTextIf` (`CHANGED`), `pdfImportText` commun |
| D26 | tenue | APK vérifiée (`arm64-v8a` seulement) |
| D27, D28, D29 | tenues | `canConvert`, `WidgetProvider.canShow`, `exportDocumentPdfBeside` |
| D30 | tenue | `git ls-files` sans `.tflite`, `.traineddata`, `.so` ; SHA-256 au build |
| D31 | tenue | `ScanQuality.HIGH`, `documentExportQuality` |
| D32 | tenue | Commons reste en compileSdk et targetSdk 36 |
| D33 | tenue | Room 16, `SyncKnownLimitsTest`, `SyncPhoneMarksTest` verts |
| D34 | en partie | composants faits dans Notes (remarque 2) |
| D35 | tenue | Pixel 7 seulement, `adb -s` |

## Avis sur les choix à vérifier

Les choix qui ne sont pas cités ci-dessous correspondent au code actuel, ou à la décision de l'utilisateur qui les a remplacés
(21b, 21e, 21f, `tests-manuels.md`). Avis : **garder**. C'est le cas de tous ceux de 01, 03, 04, 05, 06 (06.1 changé par C1,
conforme), 07, 08 (08.3 changé par Q8, conforme), 09 (09.5 changé par A23 et A25), 10 (10.2 et 10.3 changés par 21e et 21f), 11,
12, 13, 14 (14.4 changé par P8 et C3), 15, 17 (17.2 changé par B1), 18 (18.1, 18.4, 18.8 et 18.9 changés), 20, 20b, 21b, 21d et
Q1–Q17.

Choix qui posent problème :

| Choix | Avis | Raison |
| --- | --- | --- |
| 02.6 écran de démonstration Compose gardé | **changer** | sa condition de retrait est remplie (remarque 6) |
| 03.3 bibliothèque OpenCV d'Android non allégée | à discuter | 7 Mo à gagner sur l'APK |
| 14.7 et 18.8 (texte des choix) | changer le texte | périmés par P8 et 19 (D9) ; le code est juste |
| 16.5 un téléchargement continue quand on passe à une autre app sans quitter l'écran | **à discuter** | la politique dit « leaving the screen cancels » ; aligner le texte ou annuler à `onStop` |
| 18.6 PDF ouvert gardé dans `PrivateTemp` jusqu'à l'arrêt | **à discuter** | pour un document masqué, le PDF en clair reste dans le tmpfs après le verrouillage ; on pourrait l'effacer au verrouillage |
| 19 seuils de `findPageOnPhoto` | **à discuter** | `MIN_EDGE_SUPPORT = 0.55` et `MIN_AREA = 0.08` sont raisonnables ; mais le choix par paliers puis par la plus grande aire peut préférer un rectangle englobant (livre, classeur), et seules trois photos sont testées |
| P9 PDF réécrit sans la page | garder, **à discuter** | à cause du PDF signé (A2) |
| A30 et G2 barres de défilement et points des pages dans Notes | à discuter | D34 voulait ces composants dans Commons (remarque 2) |
| 21e `EditorNewNotes` | garder, à discuter | un éditeur ouvert par un partage dans une autre tâche, et pas encore recréé, perd sa note vide et affiche « Can't find note » (rare) |
| 21g.10 icône disquette | à discuter | seulement dans la visionneuse d'images du PC ; la visionneuse des PDF, les menus des pièces jointes et le lecteur audio d'Android gardent `save_as` |
| 21f C barre de progression peu visible dans le menu | à discuter | piste `surfaceHigh` sur le fond du menu |
| Choix de 21f et 21g | à présenter | aucune trace qu'ils aient été présentés un par un (seuls les tests de l'utilisateur sont « OK ») |
| A33 journaux de debug | voir la remarque 3 | garder `CameraLog` ; retirer `CameraReferenceActivity` ; documenter ou retirer `HomeScrollLog` |
