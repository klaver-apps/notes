# 22b Corrections de la revue finale

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-09. Source : le rapport
> [22-rapport-revue.md](22-rapport-revue.md) et sa vérification [22-verification.md](22-verification.md) (26 points confirmés avec
> preuve). Décision de l'utilisateur : **16.5 → A** (garder le comportement, corriger le texte) ; **tout le reste est à corriger**.
> Lancement après la session « Crash de l'onglet documents sur Pixel 9 » (qui touche les `*BottomSheet.kt` et les éditeurs).
> Lots L1 (Android) et L2 (PC et commun) en parallèle, puis L3 (documentation) et L4 (essais de bout en bout). Statut : tableau de la spec.

## Règles communes

Lire `CLAUDE.md`, `AGENTS.md`, les « Règles apprises en route » de la spec, ce fichier, puis pour chaque point sa ligne dans
`22-rapport-revue.md` **et** dans `22-verification.md` (la preuve et la vraie cause : elle prime sur le rapport, par exemple pour A3).
Bug : test qui échoue d'abord. Mémoire juste : Gradle avec `--no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx2560m
-XX:+UseParallelGC" -Pkotlin.compiler.execution.strategy=in-process`, commandes longues sous `timeout`, jamais de boucle d'attente
sans borne, jamais `./gradlew --stop`. Le hook pre-commit réindexe les `.kt` entiers : `git show --stat` après chaque commit. Notes
du sous-agent et choix dans ce fichier (préfixés par le lot).

## L1 · Android (`opus` / `high`)

- **A1** : « Detect » du recadrage hors du fil principal (décodage OpenCV, LiteRT) ; mesure avant / après sur le Pixel 7.
- **A3** : sauvegardes concurrentes du même éditeur qui écrivent une version fusionnée que l'éditeur ne montre pas (graine 24 de
  `NoteModelLifecycleFuzzTest`) : cause exacte d'après `22-verification.md`, test déterministe, correction ; le fuzz vert sur
  plusieurs graines et répétitions.
- **A4** : `Migration14EncryptedTest` (Pixel 7) attend une révision périmée. **Décision de l'utilisateur (2026-12-09) : pas besoin de
  supporter les anciennes versions de l'app pour les migrations de base** : simplifier ou retirer ce test de migration ancienne (le
  dire dans le commit) ; la migration de la version installée (15 → 16) reste testée.
  **Minimum à supporter (utilisateur, 2026-12-09)** : la version installée sur le Pixel 9a, Notes 7.11.4 debug (`versionCode`
  71140, installée le 2026-11-21, build du commit `0a8a4f0a`), base **version 15** : la mise à jour 15 → 16 doit garder toutes ses
  données (notes, listes, images, fichiers, labels, notes masquées, rappels, réglages, appairage), base chiffrée comprise.
- **Anciennes bases d'Android (utilisateur, 2026-12-09)** : « on peut retirer le support des anciennes bases avant celle du Pixel 9a ;
  aucun autre téléphone n'a une version plus ancienne » → retirer les migrations Room d'Android **avant la version 15** et leurs
  tests (dont `Migration14EncryptedTest`, qui règle A4), garder 15 → 16 et ses tests (base chiffrée comprise). Une base plus
  ancienne que 15 ne doit **pas** être effacée en silence (pas de `fallbackToDestructiveMigration`) : échec clair. Schémas exportés
  anciens : les garder s'ils servent aux tests restants, sinon les retirer. Le PC n'est pas concerné (ses migrations restent).
- **A6** : les tests instrumentés qui créent « Essai revue » et « Essai OCR » les suppriment à la fin.
- **A7** : garde-fou contre `am instrument` sur une classe `UiTestBase` (le test refuse de tourner hors de
  `connectedDebugAndroidTest`, ou équivalent sûr) ; `docs/agent/android-tests-instrumentes.md` à jour (nombre de tests compris).
- **02.6** : retirer l'écran de démonstration Compose (la condition de retrait de 02 est remplie).

## L2 · PC et commun (`opus` / `high`)

- **A2** : un PDF importé signé dont une page a été retirée n'est plus « signé » : exporté nettoyé comme les autres (signature
  vérifiée valable, pas seulement présente), mêmes octets sur les deux apps.
- **A5** : message des notes masquées vides du PC qui cite les documents (et `hidden-notes.mdx` si L3 ne l'a pas).
- **A8** : PDFBox n'écrit plus `~/.pdfbox.cache` (propriété `pdfbox.fontcache` vers le dossier de cache de l'app, ou dossier d'essai
  pour `--trial`).
- **A10** : barre « Ajout des fichiers » du PC avec le design commun, texte dans les chaînes (`desktop_*`).
- **deleteLabel** : les écritures ponctuelles du modèle du PC passent par `PendingWrites` (ou équivalent) et sont attendues à l'arrêt.
- **A30/G2** : `Scrollbars.kt` (Compose) déplacé dans Commons (D34), les autres apps compilent ; `ImageDotsView` : le dire dans les
  choix si laissé dans Notes.

## L3 · Documentation (`sonnet` / `high`, après L1 et L2)

- **A9** : politique de confidentialité et site : le téléchargement d'une langue envoie l'en-tête `User-Agent` standard d'Android.
- **16.5 → A** : le texte dit que le téléchargement continue tant que l'écran des langues est ouvert, même si l'app passe en fond, et
  s'arrête en quittant l'écran.
- **D1 à D9, 14.7, 18.8** : tels que décrits dans `22-rapport-revue.md` et confirmés dans `22-verification.md` (site, `AGENTS.md`,
  `VERSION = 4`, spec à jour des décisions D4 / D18 / D24 modifiées, statuts du tableau et des fichiers 21 à 21d, `design.md`,
  mesure Wi-Fi faite, `choix-a-valider.md` avec les réponses).

## L4 · Essais de bout en bout (`opus` / `high`, après L1 et L2)

- **A11** : `scripts/sync-e2e.sh` complet et `scripts/backup-e2e.sh --reset-phone` sur le Pixel 7 (autorisés par l'utilisateur ; le
  script oublie son PC d'essai), Wi-Fi puis câble si le réseau perd des paquets ; tout `ok`, ou anomalie écrite.

- **Mise à jour réelle depuis la version du Pixel 9a** : sur le **Pixel 7** (jamais le 9a, qui a les vraies notes), installer le build
  de `0a8a4f0a` (worktree à côté du dépôt, `installDebug`), y créer un jeu de données varié (notes, listes avec sous-tâches, images,
  fichiers, enregistrement audio, labels, couleurs, rappels, notes masquées, archive, corbeille, réglages, base chiffrée si l'option
  existe), puis installer `HEAD` par-dessus (`installDebug`, sans désinstaller) et vérifier que tout est là et que l'app s'ouvre sans
  erreur. Pour repartir de zéro et remettre ensuite le Pixel 7 dans son état, passer par le même chemin que `backup-e2e.sh
  --reset-phone` (autorisé par l'utilisateur), données du Pixel 7 sauvegardées avant et restaurées après.

- **Relevé par L1** : `DocumentReworkInstrumentedTest.theReviewAndTheCropOfAPageScanned` rouge sur le Pixel 7 (« Timed out waiting
  for photo of the crop »), déjà rouge avant 22b : cause et correction (test ou app), test vert sur le Pixel 7.

## Fin

« Tout vérifier » vert (orchestrateur, groupe par groupe), puis archivage de `archive/document-scanning` et URL de publication (Q17).

## Notes du sous-agent

### L1 · Android (2026-12-10)

- **A1** : `DocumentScanner.detect` fait `reworker.detect` sous `withContext(Dispatchers.Default)` (décodage OpenCV, réduction,
  LiteRT hors du fil principal). Test rouge d'abord : `DocumentScannerTest.detectLooksForThePageOffTheMainThread` (le faux
  `PageReworker` note son `Looper` : avant, celui du fil principal ; après, aucun). Mesure sur le Pixel 7 par le nouveau test
  instrumenté `PageReworkDeviceTest.detectNeverFreezesTheMainThread` (« Détecter » demandé depuis le fil principal, battement
  toutes les 5 ms, photo `fairscan-img02.jpg`) : **avant, fil principal bloqué 350 et 327 ms** (rouge) ; **après, 8 ms au plus**
  (3 essais, vert), pour une détection de 355 à 370 ms.
- **A3** : vraie cause (rejouée avec des traces) : une sauvegarde prend la note affichée et sa base, puis attend le verrou ; un
  changement des pièces jointes fait par l'éditeur lui-même (`changeInDatabase` : fichier supprimé ou ajouté, rappel) passe avant
  et écrit la base de données ; la sauvegarde compare alors la base avec une version qui a « changé » et fusionne. Le fichier
  retiré compte comme une réécriture faite ailleurs : une note mise à la corbeille par cette sauvegarde en ressort en base
  (« à la corbeille d'un côté, réécrite de l'autre », B3), l'éditeur la montre encore à la corbeille ; la fusion des listes
  peut aussi réordonner les cochés. Correction (`NoteModel.writeNote`) : la version dont part la sauvegarde prend les pièces
  jointes et les rappels avec lesquels la note est enregistrée (ceux de l'éditeur, lus sous le verrou) ; un changement d'un autre
  appareil que l'éditeur ne montre pas est toujours fusionné. Test déterministe rouge puis vert :
  `NoteModelLifecycleFuzzTest.a file deleted while a save waits leaves the note as shown` (le test tient le verrou, comme une
  sauvegarde en cours : `expected:<DELETED> but was:<NOTES>` avant). Fuzz vert : les 120 graines du test, puis 400 graines et
  la graine 24 rejouée 150 fois (test jetable, non commité : 550 vies d'éditeur, aucun écart ; avant, la graine 24 seule
  rougissait 2 fois sur 80 d'après `22-verification.md`). Le test vide `NotesBeingEdited` à la fin : ses éditeurs
  gardaient leurs notes (ids 1, 2…) pour les tests suivants de la JVM (`AndroidSyncStoreTest` rouge à 12 tests quand il passait
  après).
- **Migrations d'Android avant la version 15 retirées (règle A4)** : `NotesDatabase` n'a plus que `Migration16`
  (`addMigrations(Migration16)`), schémas `1.json` à `14.json` retirés (15 sert à `Migration16Test`, 16 à `AndroidDatabaseTest`
  du PC), `SyncTracking.TABLES` et `DEVICE_TABLES` retirés (ne servaient qu'aux migrations 14 et 15). Tests retirés :
  `Migration14EncryptedTest` (A4), `Migration15Test`, `Migration12FuzzTest`, `NotesDatabaseMigrationFuzzTest`,
  `UpgradeFromBeforeFuzzingTest`. Gardés en partant d'une base faite par l'app : `Migration14Test` devient
  `SyncTrackingOpenTest` (suivi des changements, triggers gardés à la réouverture, base sans triggers réparée, nouvelle base ;
  les trois tests propres à la migration 13 → 14 retirés) ; `SyncOfMigratedNotesTest` garde la réparation d'une base laissée à
  une seule révision (sous-étape 26) et perd le test de la base 13. 15 → 16 reste testée (`Migration16Test`,
  `Migration16EncryptedTest` vert sur le Pixel 7). **Base plus ancienne que 15** : pas de `fallbackToDestructiveMigration`,
  l'ouverture échoue (`IllegalStateException` de Room « A migration from 14 to 16 was required but not found ») et la base reste
  telle quelle : nouveau test `Migration16Test.a database older than the version 15 fails to open and is kept` (rouge tant que
  les migrations étaient là, vert après).
- **A6** : `DocumentReworkInstrumentedTest` et `PageTextInstrumentedTest` suppriment leur document en `finally` (pages puis
  note), comme `DocumentScanInstrumentedTest`. Vérifié sur le Pixel 7 : 48 notes avant et après, aucune « Essai … », même quand
  `DocumentReworkInstrumentedTest` échoue (voir plus bas).
- **A7** : `UiTestBase` a un `@BeforeClass` (`onlyOnClearedData`) qui échoue hors de l'orchestrateur avec `clearPackageData`
  (arguments `clearPackageData=true` et `orchestratorService`, que l'orchestrateur 1.6.1 transmet à chaque test : vérifié dans son
  code, `TestRunnable.getTargetInstrumentationArguments`). `@BeforeClass` passe avant toute règle (activité lancée) et tout
  `@Before`. Pas essayé par `am instrument` (interdit sur une classe `UiTestBase`) ni par `connectedDebugAndroidTest` (efface et
  désinstalle l'app, donc l'appairage du Pixel 7). `docs/agent/android-tests-instrumentes.md` : 65 tests, paragraphe
  « Une classe seule sans effacer l'app » (classes sûres, commandes).
- **02.6** : `ComposeDemoScreen.kt`, `ComposeDemoScreenTest.kt` et `android/src/screenshots/ComposeDemoScreenTest/` retirés ;
  `documents-scan.md` à jour.
- Docs à jour dans les commits : `AGENTS.md` (base 15 au moins, `heal`), `synchronisation.md`, `documents-scan.md`,
  `android-tests-instrumentes.md`. Aucun `*BottomSheet.kt` touché.
- **Relevé, hors L1** : `DocumentReworkInstrumentedTest.theReviewAndTheCropOfAPageScanned` est rouge sur le Pixel 7 (« Timed out
  waiting for photo of the crop », premier recadrage après la rotation), **aussi sans les changements de L1** (APK construit
  avec `NoteModel.kt` et `DocumentScanner.kt` de `HEAD`) : défaut antérieur, à voir (probablement `crop()` appelé sur la page
  affichée avant que l'éditeur ait pris la page retravaillée : toast « en cours de traitement » et retour). L'autre test de la
  classe et les autres classes sûres sont verts.

### L2 · PC et commun

- **A2** (`0eca9ad8`) : `isSigned` (`scan-core/src/pdfbox/…/DocumentPdfWriter.kt`, même source pour les deux apps) ne se
  contente plus d'un `/Sig` avec `/ByteRange` : la signature doit encore couvrir le fichier (`/ByteRange` bien formé, son trou
  est exactement son `/Contents` en hexadécimal `<…>`, la fin de ce qu'elle signe tombe sur le `%%EOF` d'une révision). Un
  PDF signé réécrit sans une page (P9) n'est donc plus « signé » : fusionné seul, sans `/Info` ni XMP. Test du contrat (deux
  apps) `aSignedPdfThatLostAPageIsMergedAsAnyOther` : rouge avant (« signed: copied byte for byte »), vert après ; le PDF signé
  intact reste copié à l'octet (`aDocumentThatIsOneSignedImportedPdfIsThatPdfByteForByte`).
- **A5** (`8ace6f91`) : `desktop_empty_hidden_notes_message` cite les documents (EN, FR), `hidden-notes.mdx` nomme l'onglet
  **Documents**. Test `HiddenNotesScreenTest.theEmptyHiddenNotesSayThatDocumentsCanBeHiddenToo` rouge avant (texte introuvable),
  vert après. Aucune image Roborazzi ne montrait ce message (`verifyRoborazziJvm` vert).
- **A8** (`c5a44f60`) : `usePdfBoxFontCache(resolveCacheDirectory(dataDir))` au démarrage (`Main.kt`) : `pdfbox.fontcache`
  vers `$XDG_CACHE_HOME/com.klaver.notes` (`~/.cache/com.klaver.notes`) pour le dossier par défaut, `<dossier de
  données>/cache` pour tout autre (essais compris) ; les tests du PC vers `desktop/build/tmp/test-cache/pdfbox`
  (`desktop/build.gradle.kts`). `PdfBoxFontCacheTest` rouge avant (propriété absente), vert après. L'ancien
  `~/.pdfbox.cache` (475 Ko, 2026-11-22, chemins de polices seulement) est laissé : l'utilisateur peut le supprimer.
- **A10** (`8ace6f91`) : la barre « Ajout des fichiers » est `ArdoiseProgressIndicator(linear = true)`, texte
  `desktop_adding_files_progress` (`%1$s · %2$d/%3$d`, le mot `adding_files` de chaque langue gardé). `ImportProgressTest`
  rouge avant (pas de barre du design commun), vert après ; images `ImportProgress_light/dark`.
- **Écritures du modèle du PC** (`ffd938ad`) : épingle, couleur, étiquettes de la sélection, déplacement, suppression
  définitive, corbeille vidée, masquer / afficher, suppression et ordre des étiquettes passent par `PendingWrites.launch` ; ce
  que la fenêtre attend (rappels, « Annuler », import d'un document, pages retravaillées de `DocumentViewerState`) par
  `PendingWrites.await` (la fenêtre annulée cesse d'attendre, l'écriture continue et est attendue à l'arrêt).
  `WindowWritesTest` rouge avant (« pinned » : rien d'écrit quand la fenêtre s'en va avant que la coroutine parte), vert après.
  `desktop-donnees.md` donne la règle.
- **A30/G2** : `Scrollbars.kt` déplacé dans Commons (`ArdoiseScrollbar.kt`, commit Commons de la barre de défilement verticale
  discrète), mêmes noms (`Modifier.verticalScrollbar`, public) ; côté Android, seuls la suppression du fichier et deux imports
  (`DocumentPageViewer.kt`, `PdfAttachmentViewer.kt`). `:desktop:updateArdoiseSources` (empreinte du nouveau fichier) : le PC a
  déjà sa barre (`ArdoiseVerticalScrollbar`, tenue à la souris), rien à porter. Les huit autres apps qui incluent `../commons`
  (Calendar, Clock, Contacts, Files, Launcher, Messages, Phone, Voice-Recorder) compilent (`compileFossDebugKotlin`, une à la
  fois ; Clock avec les changements non commités d'une autre session, non touchés).
- Vérifié : `:desktop:test` complet (1297 tests, 0 échec) et `:desktop:verifyRoborazziJvm` verts avant les commits ;
  `:desktop:checkArdoiseSources` vert.
- Reste, hors du lot : l'ajout de pièces jointes à une note (`AttachmentsController`, portée de l'éditeur) n'est pas passé par
  `PendingWrites` (fichiers copiés puis ajoutés à l'état de l'éditeur, enregistrés par l'onglet). La règle `ModifierComposed`
  de detekt (Compose) pourrait signaler le `composed {}` de la barre dans Commons (detekt de Commons non lancé).

### L3 · Documentation (2026-12-10)

- **A9 et 16.5 → A** : `Privacy-Policy.md` et `security-privacy.mdx` disent que le téléchargement d'une langue envoie l'adresse IP,
  le nom du fichier et le `User-Agent` standard d'Android (`Dalvik/2.1.0 (Linux; U; Android NN; modèle Build/…)`, version d'Android et
  modèle du téléphone ; mesuré sur le Pixel 7 par la vérification), et qu'un téléchargement continue tant que l'écran des langues est
  ouvert, même si l'app passe en fond, et s'arrête en quittant l'écran. La date de mise à jour de la politique passe au 2026-12-10.
  Aussi : choix 16.5 de `16-android-langues-ocr.md` (« Mise à jour du 2026-12-10 »), « Règle réseau » et ligne 16 de
  `docs/agent/documents-scan.md` (en-têtes envoyés). Le code n'est pas touché : le `User-Agent` reste celui d'Android (décision :
  le dire, pas le fixer).
- **D1** : `security-privacy.mdx` (notes, listes et documents masqués ; onglet Documents) ; `hidden-notes.mdx` et le message du PC
  étaient déjà faits par L2 (A5). **D2** : `using-the-app.mdx` (état « To update » du menu, progression globale, une page d'un PDF
  importé se supprime seule : P9).
- **D3** : `SyncFormat.VERSION = 4`, `READABLE_SINCE = 3` dans `AGENTS.md`, la spec (contexte technique) et `documents-scan.md` ;
  les écrans « Devices » lisent `SyncProgress.amount`, plus `filePercent` (laissé pour les tests du moteur).
- **D4** : « Mise à jour du 2026-12-10 » à côté de D4 (P8, P9, C3, A2), D12 (A9, 16.5), D15 (format 4, bandeau), D18 (Compose pour
  `ViewPdfActivity` et le bandeau des appareils), D24 (C1, C2) et D33 (migrations avant 15 retirées, minimum = base 15 du Pixel
  9a) ; ligne 06 du tableau (la plus récente seule) ; `documents-scan.md` (lignes 14 et Compose, « La lecture du texte ne change
  jamais le PDF »). L'histoire n'est pas réécrite : les anciens textes restent, la mise à jour suit.
- **D5** : tableau de la spec : 21, 21b, 21c, 21d, **21e** à `done` (22b reste `ongoing`) ; ligne 20 (Q1 tranchée) ; « Points relevés
  en route » : bloc « Réglés depuis » (`checkArdoiseSources`, `MainModelSettingsTest`, tas à 1,5 Go, `Migration14EncryptedTest`…) ; P11
  cite 20b ; nouvelle « Reprise de l'orchestration (2026-12-10, la plus récente) ». Clôtures en tête des fichiers 21, 21b, 21c, 21d.
- **D6** : `design/design.md`, section « Écarts décidés après la validation » (Android, PC, les deux), `maquette.html` inchangée ;
  les deux « Ctrl E » renvoient à Ctrl Maj E.
- **D7** : 21b : A22 à A32 et A34 « validée par l'utilisateur après correction », A21 « vérifiée par `verifyRoborazziDebug` », Q5
  répondue (garder `secondary`, Q1 de la validation) ; 21c : P6 à P11, P13 à P15, P17, P18 « validée » ; 21d : MA2, MA6, MA15 à
  MA18, MA21, MA22, MA23 et MP16, MP18 à MP21 reçoivent leur statut final (corrigé par 21e, ou conforme à une décision) ; 21 : Q2
  répondue (l'utilisateur a lancé `--reset-phone`).
- **D8** : mesure Wi-Fi des 20 pages écrite (68,0 s et 36,6 s, 2026-12-06) dans `documents-scan.md` (tableau et phrase « reste à
  faire ») et dans la spec (ligne 06, ancienne reprise). `tests-manuels.md` n'est pas touché (il la donnait déjà).
- **D9, 14.7, 18.8** : `choix-a-valider.md` : en-tête qui dit que le fichier est de travail et renvoie à 21e, section « Réponses de
  l'utilisateur » (Q1 à Q17 et les choix de 21e reportés par numéro), lignes 02.6, 06.1, 14.4, 14.7, 16.5, 18.1, 18.4, 18.8, 20b.7
  avec « Mis à jour le 2026-12-10 ».
- **Vérifié** : `NO_UPDATE_NOTIFIER=1 npm run build` dans `documentation/` : vert, aucun avertissement de lien ou d'ancre
  (seulement celui de `onBrokenMarkdownLinks`, connu). Aucun build Gradle (L4 s'en sert).
- **Reste** : rien de L3. Q17 (adresse du code source) reste à donner avant de publier.

### L4 · Essais de bout en bout (2026-12-10)

- **`DocumentReworkInstrumentedTest.theReviewAndTheCropOfAPageScanned`** (`f07a41a1`) : défaut du test, pas de l'app. Vu par
  une trace dans le test : quand la page tournée est en base, `DocumentScanner` la tient encore « en cours de traitement »
  (`reworkInOrder` la rend après l'écriture), et `EditDocumentActivity.crop` refuse à raison une page en cours (toast) : le
  recadrage ne s'ouvrait jamais. Le test attend maintenant la page montrée par l'éditeur, égale à celle de la base et plus en
  cours, avant chaque recadrage. Rouge avant, vert après : la classe 3 fois de suite par `am instrument` sur le Pixel 7 (OK,
  2 tests ; c'est une classe `AndroidJUnit4` simple, pas `UiTestBase`) ; le document « Essai revue » supprimé à chaque fois.
- **Mise à jour réelle 7.11.4 → `HEAD`** (Pixel 7 seulement) : données du Pixel 7 sauvegardées d'abord (dump, 48 notes, et
  sauvegarde de l'app par le récepteur de debug, 60 Mo), `pm clear`, build de `0a8a4f0a` dans `../Notes-7114` (worktree
  détaché ; il a fallu `-x :android:installLocalGitHooks`, le `.git` d'un worktree étant un fichier ; Commons actuel
  `ca3bcad9e` compile tel quel, base version 15), installé par `adb install -r` (même `versionCode` 71140 : rien d'autre à
  faire, ni `-d` ni désinstallation). Jeu de données fait dans cette app (récepteur de debug de l'époque, couleurs et réglages
  par l'écran) : note épinglée avec étiquette, image et couleur Corail ; liste de 7 éléments avec sous-tâches, cochés, « en
  cours » et couleur Sauge ; note avec fichier texte et enregistrement de 3 s ; rappel dans trois jours (alarme posée) ; note
  et liste masquées (image) ; note archivée ; note à la corbeille ; trois étiquettes dont une vide ; réglages (5 sauvegardes
  gardées, accent Océan) ; **appairage** avec une app PC d'essai (refusé alors « mettez à jour cette app », comme prévu). Puis
  `installDebug` de `HEAD` par-dessus, sans désinstaller (même `versionCode`, aucun souci). Résultat : les 8 notes identiques
  champ par champ (dump avant / après), étiquettes, fichiers et empreintes, enregistrement lu par `MediaPlayer` (3 065 ms),
  alarmes, préférences (sauf le compteur de lancements) ; l'app s'ouvre sans erreur (`logcat` filtré sur son processus :
  seulement des messages du système) ; liste, fichier et enregistrement ouverts dans leurs éditeurs ; onglet Documents
  présent ; **l'appairage est gardé et la synchro repart seule** : 8 notes, 3 étiquettes, 4 fichiers sur le PC d'essai, les
  deux « à jour ». **Base chiffrée non essayée** : l'option demande un code de verrouillage du téléphone, le Pixel 7 de test
  n'en a pas (balayage) ; couverte par `Migration16EncryptedTest` (vert sur le Pixel 7 en L1). Le worktree est supprimé.
- **Défaut trouvé en remettant le Pixel 7** (`decc45c7`) : ses notes revenaient toutes, mais ses **étiquettes dans un autre
  ordre**. `readBaseNotes` lisait la table `Label` de la sauvegarde dans l'ordre de ses lignes, et la restauration les
  renumérote dans l'ordre lu : l'ordre était perdu. Lues maintenant de l'ordre le plus bas au plus haut. Le PC triait déjà
  (`BackupArchive`). `RestoreKeepsLabelOrderTest` rouge avant (`expected [Travail, Idées, Courses] but was [Idées, Travail,
  Courses]`), vert après ; tests des sauvegardes d'Android verts.
- **`sync-e2e.sh` complet** : Wi-Fi d'abord (`ping` 0 % au repos), **139 ok, 3 échecs** ; puis par le câble
  (`NOTES_E2E_PORT=47231 --usb`) **155 ok, 2 échecs**. Deux défauts **du script**, pas de l'app (`1c589a0a`) :
  - « alarme posée sur le téléphone pour ce rappel » échouait des deux façons alors que l'alarme était là (`logcat` :
    `scheduleReminder`, `dumpsys alarm` : son `origWhen`) : `phone_alarm` envoyait `dumpsys` dans `grep -q`, et avec
    `pipefail` l'arrêt de `grep -q` au premier résultat faisait échouer la commande (141, reproduit dans un script) ;
    « alarme retirée » ne pouvait donc jamais échouer. La sortie est lue entière avant d'y chercher (comme `phone_front`).
  - les vérifications PC → téléphone de 5 s (création, modification, étiquette renommée) échouaient de temps en temps :
    chacune lisait un `dump` entier du téléphone, **6 s** sur le Pixel 7 de test (48 notes, 26 documents). Nouvelle commande
    `note` du récepteur de debug (`id` : la note seule, comme `dump` la donne, `null` si inconnue ; 0,3 s), dont se sert
    `phone_note` ; `synchronisation.md` la cite.
  Après : **Wi-Fi complet 143 ok, 0 échec** (gros fichiers sautés sans `--big-files`) ; câble `appairage etiquettes rappels
  app-tuee coupure document-20-pages` **26 ok, 0 échec** (20 pages : téléphone → PC 33,3 s création comprise, PC →
  téléphone 9,9 s). Le premier passage par le câble avait aussi fait tous les autres scénarios sans autre échec.
- **`backup-e2e.sh --reset-phone`** : **tout passe** (39 vérifications, « Tout passe. »), le téléphone retrouve ses notes du
  début.
- **État du Pixel 7 à la fin** : remis à zéro (`pm clear`) puis rendu par sa propre sauvegarde du début, avec l'app corrigée :
  **48 notes identiques** (mêmes identités, même contenu) et **étiquettes dans leur ordre d'avant** ; app `HEAD` installée
  (debug), Wi-Fi connecté, mode avion coupé, plus aucun appareil appairé. **L'appairage avec le PC « laptop » de
  l'utilisateur est perdu** (par `pm clear`, dès l'essai de mise à jour) : à refaire par l'utilisateur. Réglages du Pixel 7
  revenus à leurs valeurs par défaut, comme ils l'étaient (rien d'autre que le schéma et l'onglet de l'accueil).

### Fin (2026-12-10)

- **`DocumentsTabTest > hiddenDocumentsLight` instable** (seul échec du « Tout vérifier », relevé en 21e) : `pagesShown` comptait toute
  image d'id `ImageView` avec un dessin, dont l'icône (vecteur) de l'écran vide d'un onglet (`fragment_notes.xml`) ; `settle` s'arrêtait
  donc dès les textes affichés, avant que Glide donne la page du document masqué (sans cache mémoire, plus lent dans la suite complète),
  d'où une carte sans page. Reproduit à coup sûr (fichier de la page effacé : même image grise) ; `pagesShown` ne compte plus que les
  pages (bitmap ou fondu de Glide vers un bitmap), et le même essai donne alors « not settled ». Correction du test seul, image inchangée.

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

- **L1.1** : A7, le garde-fou de `UiTestBase` **échoue** (message « run it with connectedDebugAndroidTest ») plutôt que de
  sauter les tests (`assumeTrue`) : un « OK (0 tests) » se lirait comme un succès.
- **L1.2** : A3, seules les pièces jointes et les rappels (pris sous le verrou à l'écriture) sont alignés dans la version de
  départ de la sauvegarde ; le texte, les pages et le dossier gardent la base vue au début de la sauvegarde (une base plus
  récente, prise d'une fusion avec la synchro, ferait perdre ce que la note affichée n'avait pas encore).
- **L1.3** : migrations, `Migration14Test` gardé sous le nom `SyncTrackingOpenTest` (ses quatre tests qui ne dépendent pas de la
  base 13) ; `SyncOfMigratedNotesTest` garde son nom ; `UpgradeFromBeforeFuzzingTest` retiré en entier (les nettoyages du
  démarrage ont leurs propres tests : `TemporaryFilesCleanupTest`, `CacheLeftoversCleanupTest`, `DraftCleanupFuzzTest`).
- **L1.4** : base plus ancienne que 15 : l'échec est celui de Room (exception au premier accès, l'app s'arrête), sans écran
  dédié ; aucun téléphone n'a une telle base (utilisateur).
- **L1.5** : A1, la mesure est un test instrumenté gardé (`PageReworkDeviceTest.detectNeverFreezesTheMainThread`, seuil 150 ms),
  sûr par `am instrument` (photo d'essai dans le dossier des images, supprimée à la fin, aucune note).
- **L2 · A2** : « signature valable » = vérification de structure (la signature couvre encore ce fichier), pas vérification
  cryptographique (pdfbox-android est sans BouncyCastle). Un PDF signé puis complété par une mise à jour incrémentale reste
  « signé » (sa signature couvre une révision) et est copié à l'octet.
- **L2 · A8** : cache des polices dans `~/.cache/com.klaver.notes` pour le vrai dossier, dans `<dossier>/cache` pour tout autre
  dossier de données (pas seulement `--trial`).
- **L2 · A10** : barre aux couleurs du design commun (accent sur `surfaceHigh`) et non plus à l'encre de la couleur de la note ; texte
  `%1$s · %2$d/%3$d` sans mot propre, pour garder « Ajout des fichiers » traduit dans toutes les langues d'Android.
- **L2 · écritures** : les écritures de la fenêtre tournent sur `Dispatchers.IO` (`PendingWrites`) et non plus en file sur le fil
  de l'interface : deux gestes à quelques millisecondes d'écart peuvent s'écrire dans un autre ordre (chaque écriture reste une
  transaction). Enregistrer les onglets avant une mise à la corbeille et demander si le mot de passe peut être demandé avant de
  masquer restent dans la portée de la fenêtre.
- **L2 · G2** : `ImageDotsView` reste dans Notes : c'est une `View`, D34 ne vise que les composants Compose et les ressources.
  Les samples de Commons n'ont pas de galerie des composants Compose du design commun : rien à y ajouter pour la barre.
- **L3.1** : 21e passe aussi à `done` (hors de la liste « 21 à 21d » de la consigne) : ses conditions (lots A, B, C faits, « Tout
  vérifier » vert, tests de l'utilisateur OK le 2026-12-08) sont remplies d'après son « Résultat » et 21f ; 21f et 21g étaient déjà
  `done`.
- **L3.2** : 21b A21 (image de référence de la caméra) n'est pas passée par l'utilisateur : « vérifiée » par `verifyRoborazziDebug` vert
  dans « Tout vérifier » (21e, 21f), pas « validée par l'utilisateur ». Les autres A22 à A34 le sont (« tout le reste est validé »,
  neuf passages).
- **L3.3** : `choix-a-valider.md` : les réponses sont reportées **par numéro, d'après 21e** (la page de validation n'a pas gardé
  de trace choix par choix) ; les 181 choix validés d'office ne sont pas listés un par un. Les lettres A/B de Q1 à Q16 sont déduites
  du lot de 21e qui les applique.
- **L3.4** : le `User-Agent` n'est pas fixé dans le code (on le dit, A9 → option « le dire dans la politique ») ; si l'utilisateur
  préfère ne rien envoyer, c'est `setRequestProperty("User-Agent", "Notes")` dans `OcrLanguageDownloader` et un test de l'en-tête.
- **L4.1** : le test du recadrage attend que la page soit rendue par le scanner, plutôt que de changer l'app : un recadrage
  demandé pendant le retravail d'une page reste refusé (toast « en cours de traitement »), comme avant.
- **L4.2** : restauration d'Android, les étiquettes de la sauvegarde gardent leur ordre entre elles et passent avant celles du
  téléphone (comme avant : elles sont numérotées après la plus haute du téléphone).
