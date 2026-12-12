# 10 Android : caméra

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 03, 09. Statut : tableau de la spec.

## Objectif

Depuis un document, on scanne des pages avec la caméra, selon le design :

- aperçu CameraX ;
- détection par segmentation (LiteRT, modèle embarqué en 02), quadrilatère stabilisé ;
- déclenchement et compteur de pages ;
- traitement (perspective, amélioration) par le module de 03.

Les pages sont gardées en haute qualité fixe dans les pièces jointes du document. Le recadrage et la revue viennent en 11.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D3, D16, D18, D19, D26, D31, D34, « Règles du chantier » (code repris,
   rien qui contourne Notes, permissions, Pixel 7), « Risques » (natifs `arm64`).
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (caméra, états), `docs/agent/documents-scan.md` (module
   de 03, API des pages de 04, éditeur de 09).
4. FairScan (`~/projects/android-apps/not-our-apps/FairScan/app/src/main/java/org/fairscan/app/`) :
   - écran : `ui/screens/camera/` (`CameraScreen`, `CameraViewModel`, `CameraPreview`, `CameraUiState`, `QuadStabilizer`),
     `ui/components/CameraPermission.kt` ;
   - traitement et stockage : `domain/ImageSegmentation.kt`, `platform/ImageProcessor.kt`, `platform/AndroidImageLoader.kt`,
     `data/ImageRepository.kt` et son test, `data/FileManager.kt`, `data/PageStore.kt`, `domain/CapturedPage.kt`, `domain/Image.kt` ;
   - flux : `MainViewModel.kt`, `SessionViewModel.kt`, `ui/Navigation.kt`, `app/src/androidTest/` (`TorchLifecycleTest`).
5. `docs/agent/android-tests-instrumentes.md`, `utils/IOExtensions.kt` (pièces jointes).

## Contexte utile

- **Code de FairScan** : repris et adapté, pas réécrit sans raison, en-têtes gardés (D19, D20).
- **Rien qui contourne Notes** :
  - pas de DataStore (préférences par `NotesPreferences`) ;
  - pas de dossier de fichiers à part : les pages sont des pièces jointes de Notes (D16, `IOExtensions.kt`) ;
  - écritures par l'API de 04.

  Le sous-agent choisit où vit un scan en cours, avant que ses pages entrent dans le document, et comment il est nettoyé, sans sortir
  des pièces jointes de Notes.
- **D31** : la page traitée est gardée en `HIGH` de FairScan, l'original dans le JPEG d'origine de la caméra.
- **Permissions** : `CAMERA` est demandée au premier scan seulement. Refus : l'état d'erreur du design.
- **Natifs `arm64`** (LiteRT, OpenCV, D26) : ils ne se chargent pas sous Robolectric. La logique se teste avec des faux ; la segmentation
  et la caméra, par des tests instrumentés sur le Pixel 7 (toujours avec la série, un seul agent à la fois). Roborazzi de l'écran de la
  caméra avec un faux aperçu.
- Travail lourd (segmentation, traitement, écriture des fichiers) hors du fil principal.
- **Suite** : 11 fait le recadrage avec loupe et la revue. Ici, laisser un passage défini de la capture vers 11 (pages capturées avec leur
  quadrilatère détecté), et le documenter.
- Un composant Compose qui manque se fait dans Commons (D34).

## Tâches

1. Reprendre et adapter l'écran de la caméra, la segmentation, la stabilisation et la capture, selon le design.
2. Brancher le traitement des pages (module de 03) et leur enregistrement en pièces jointes du document par l'API de 04, en haute
   qualité.
3. Demander `CAMERA` au premier scan et gérer le refus.
4. Écrire les tests : unitaires avec des faux (capture, stockage, nettoyage d'un scan abandonné), instrumentés sur le Pixel 7
   (segmentation sur une image de référence, cycle de vie de la caméra), Roborazzi de la caméra en clair et en sombre.
5. Brancher le bouton de scan de l'éditeur (09).
6. Mettre à jour `docs/agent/documents-scan.md` (flux, stockage du scan en cours, passage vers 11).

## Hors périmètre

Recadrage, revue des pages et reprise d'un scan (11) ; OCR (12) ; imports (13).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert.
- Tests instrumentés de la caméra et de la segmentation verts sur le Pixel 7 (`adb devices -l`, puis
  `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest …`).
- App installée sur le Pixel 7 ; un scan lancé depuis l'éditeur ne laisse ni crash ni erreur dans `logcat` filtré sur l'app.

## Actions de l'utilisateur

Aucune : la vérification de la caméra sur le téléphone se fait avec celle de 11.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour installer sur
  le Pixel 7 et relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

**Fait** (détail : `docs/agent/documents-scan.md`, « Caméra sur Android (sous-étape 10) ») :

- **Caméra (M2 C, M11)** sur l'éditeur de document, dans sa fenêtre (`ComposeView` au-dessus de la page ouverte), toujours
  sombre (`AppTheme(dark = true)`, paramètre ajouté dans Commons) : fermer, titre du document, torche ; aperçu CameraX 4:3
  avec le cadre de la page (segmentation LiteRT + `detectDocumentQuad`, `QuadStabilizer` de FairScan) et « Page détectée » ;
  déclencheur (aperçu figé pendant la photo) ; bande des pages prises (roue sur celle en traitement) ; import en icône et
  « Terminer · N ». Mise au point au toucher. Retour ferme la caméra, pas l'éditeur.
- **Q1** : chaque photo est une page du document dès qu'elle est prise (`DocumentScanner.addCapture`) : JPEG de la caméra tel
  quel dans `Images/` (D31), page sans fichier traité, réglages de prise de vue (rotation, taille, mesures optiques).
  Traitement en fond, une page à la fois, dans une portée de l'app (continue caméra et éditeur fermés) :
  `processCapture` de `:scan-core` (nouveau, `com.klaver.notes.scancore.PageCapture.kt`, commun aux deux apps : cadre,
  perspective, amélioration automatique, rotation, `ScanQuality.HIGH`), posé par `DocumentPages.finishProcessing` (nouveau :
  seulement si la page est là sans fichier traité). « N · traitement… » dans l'éditeur (`pageWork`).
- **Scan en cours et nettoyage** : pas de session ; une page qui attend son traitement (`awaitsProcessing` : `settings` sans
  `processed`) est retraitée à l'ouverture de son document (`resume`). Fichiers écrits avant d'être nommés inscrits dans
  `ScanJournal` (`noBackupFilesDir/scan-journal.txt`), supprimés par `cleanUp` à la première photo de chaque lancement.
- **Orientation** : la rotation se compte depuis les pixels du fichier d'origine ; `decodeOriginal` ignore l'EXIF
  (`IMREAD_IGNORE_ORIENTATION`), sinon une photo serait tournée deux fois (test rouge-vert dans `PageCaptureTest`, qui montre
  que `decodeJpegOrPng` de FairScan l'applique).
- **Permission** : `CAMERA` au manifeste (+ `uses-feature camera.any` non requise), demandée à l'ouverture de la caméra
  seulement ; refus / refus définitif selon M11 (« Ouvrir les réglages »).
- **Brancher** : `addPages(SCAN)` ouvre la caméra (feuille « Ajouter des pages », zone « Aucune page », « Nouveau document »
  → Scanner). Passage vers 11 : `EditDocumentActivity.finishScan(pageIds)`.
- **Commons** (`klaver`, commit à part) : `AppTheme(dark = …)` (couleurs lues dans un contexte de nuit) et l'icône
  `ardoise_ic_flash_on`.
- **Indicateur de travail** : `WorkIndicator` (roue de « traitement… » et de la bande) reste immobile quand les animations du
  téléphone sont coupées ; sous Robolectric, une roue qui tourne empêchait le looper de se vider (test bloqué à l'infini) : les
  tests de la caméra coupent les animations (`ANIMATOR_DURATION_SCALE = 0`).

**Tests** :

- `:scan-core` : `PageCaptureTest` (4 : page trouvée, redressée et tournée ; photo entière sans cadre ; 4 Mpx au plus ;
  EXIF ignoré).
- JVM (`testDebugUnitTest`) : `DocumentScannerTest` (8 : page tout de suite puis traitée, ordre, document disparu, page
  retirée pendant le traitement, reprise, échec sans nouvel essai, nettoyage d'un scan interrompu, nettoyage à la première
  photo), `CameraModelTest` (5), `QuadStabilizerTest` (4), `CameraPermissionTest` (3), `DocumentCameraTest` (3, dont 1 image :
  un scan de bout en bout dans un seul éditeur (caméra ouverte par « Scanner » seulement, Retour, photo → page puis traitée
  avec « traitement… », « Terminer »), nouveau document par Scanner, caméra sur l'éditeur), `CameraScreenScreenshotTest` (8 images : page détectée, première photo torche allumée, refus, refus définitif, en
  clair et en sombre : toujours sombre).
- Instrumentés (Pixel 7) : `DocumentScanInstrumentedTest` : `theSegmentationFindsThePageOnPhotosOfReference` **vert**
  (LiteRT + OpenCV réels sur deux photos de FairScan, 676 ms puis 404 ms par photo de 1050 × 1400 avec le chargement du
  modèle), `theLiveAnalysisFindsThePageOnAFrameTurned` **vert** ; `theCameraOfADocument` **bloqué** : la caméra s'ouvre
  (état `OPEN`, torche allumée), mais **l'accès à l'appareil photo est coupé dans les réglages de confidentialité du
  Pixel 7** (`dumpsys sensor_privacy` : capteur 2 activé) ; le système affiche alors son dialogue « Débloquer l'appareil
  photo ? » (`SensorUseStartedActivity`) par-dessus l'éditeur, qui reste en pause : le test attend un geste. Je ne l'ai pas
  levé moi-même (réglage de confidentialité du téléphone). Voir « Questions pour l'utilisateur ».

**Liste de vérifications pour l'essai final (Pixel 7, accès à l'appareil photo rétabli ; à faire avec celle de 11)** :

1. Documents › « Nouveau document » › Scanner : l'éditeur s'ouvre sur la caméra, sombre, et Android demande l'accès à
   l'appareil photo (la première fois seulement).
2. Refuser : « Pas d'accès à l'appareil photo », « Autoriser l'accès », « Importer des images à la place » ; « Autoriser
   l'accès » redemande. Refuser une deuxième fois, fermer et rouvrir la caméra : le bouton devient « Ouvrir les réglages » et
   ouvre la page de Notes dans les réglages ; y accorder la caméra puis revenir : l'aperçu s'affiche.
3. En haut : fermer, le titre du document (« Nouveau document » sans titre), la torche ; la torche s'allume et s'éteint.
4. Viser une feuille : un cadre de couleur l'entoure, « Page détectée » apparaît au-dessus du déclencheur ; bouger la
   feuille : le cadre suit, disparaît quand il n'y a plus de feuille.
5. Toucher l'aperçu : un carré de mise au point apparaît une seconde.
6. Déclencheur : l'aperçu se fige un instant ; la page apparaît dans la bande avec une roue, « Terminer · 1 » ; reprendre
   aussitôt une deuxième puis une troisième photo.
7. La roue disparaît (page traitée : la feuille redressée et recadrée dans la bande).
8. « Terminer · 3 » : la caméra se ferme ; les trois pages sont dans la bande de l'éditeur, dans l'ordre, redressées et à
   l'endroit (photo prise en portrait et en paysage).
9. Rouvrir Scanner, prendre une photo et fermer aussitôt (×) : la page est dans le document, « 4 · traitement… » sous elle
   le temps du traitement.
10. Pendant que la caméra est ouverte : Accueil puis retour à Notes : l'aperçu reprend ; Retour : la caméra se ferme,
    l'éditeur reste.
11. Photo d'une surface sans feuille : une page est ajoutée (la photo entière).
12. Bouton d'import de la caméra : « Arrive dans une prochaine version » (13), la caméra reste ouverte.
13. Document masqué : Scanner fonctionne et la caméra n'apparaît pas dans l'aperçu des applications récentes.
14. `adb -s $PIXEL7_SERIAL logcat --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'` pendant ces essais :
    aucune erreur de Notes.

**Trouvailles** :

- **Mémoire de la suite JVM (à relire en 22)** : chaque éditeur ouvert sous Robolectric reste en mémoire jusqu'à la fin de la
  JVM des tests (environ 9 Mo par ouverture, 12 `EditDocumentActivity` et leurs `EditActivityViewModel` vivants après 12
  ouvertures ; mesuré aussi sur l'éditeur de 09, avant mes changements : ce n'est pas la caméra). Avec un premier
  `DocumentCameraTest` de 7 ouvertures, la suite complète tombait en `OutOfMemoryError` (tas de 512 Mo par défaut) vers le
  576e test, dans des tests de fuzz qui n'ont rien à voir ; sans lui elle passait, et regroupé en 3 ouvertures elle tombait
  encore : la suite était au bord de son tas. **Tas des tests JVM d'Android porté à 1 Go** (`android/build.gradle.kts`,
  `unitTests.all { maxHeapSize }`). La racine qui retient les éditeurs n'est pas trouvée (aucun écouteur statique évident) :
  soit Robolectric, soit une vraie fuite de l'éditeur, à chercher en 22 (vidage du tas).

- Robolectric répond « accordée » à toute vérification de `CAMERA` ici (même après `denyPermissions`) : la demande et le refus
  sont testés par `CameraPermissionTest` et les images, pas par l'activité.
- `ActivityScenario.moveToState(CREATED)` et le bouton Accueil restaient sur `PAUSED` : c'était le dialogue du système
  ci-dessus, pas l'app.

**Vérification finale** (`export JAVA_HOME=~/android-studio/jbr`) : `./gradlew assembleDebug testDebugUnitTest
ktfmtCheck verifyRoborazziDebug :scan-core:test assembleDebugAndroidTest --continue` **vert** en 16 min 38 (Android 1032
tests, aucun échec ; `:scan-core` 37). App réinstallée sur le Pixel 7 (`installDebug`), document d'essai « Essai 10 » ouvert
par le récepteur de debug : `logcat` filtré sur l'app sans erreur de Notes. Le scan lui-même n'a pas pu être lancé sur le
téléphone (permission à accorder d'un geste, accès à l'appareil photo coupé).

**Statut** : `ongoing` jusqu'au test instrumenté de la caméra (question 1 ci-dessous) ; tout le reste est fait. Commits :
Notes « feat: documents, caméra du scan sur Android (sous-étape 10) » ; Commons `caa440b5e` (`klaver`).

**Ce que la suite doit savoir** :

- **11** : la revue part de `finishScan(pageIds)` ; chaque page a son `quad` (ou `null`), `rotation`, `autoColorMode`,
  mesures optiques dans `settings` ; conversions dans `data/document/scan/PageSettingsConversions.kt`. Le recalcul d'une page
  se met dans `:scan-core` à côté de `processCapture` (même `decodeOriginal`, même `encodePage`, `ScanQuality.HIGH`) pour que
  19 fasse la même page. Une page de `pageIds` peut être encore en traitement (`DocumentScanner.processing`). « Scanner
  encore » : `openCamera()`.
- **12** : `pageWork` mêle déjà `PROCESSING` (suivi de `DocumentScanner.processing`) ; mettre `READING` par `setPageWork`
  sans écraser `PROCESSING`. L'OCR d'une page attend son fichier traité (empreinte = `processed`).
- **13** : une image gardée telle quelle n'a **pas** de `settings` (sinon elle serait prise pour une page à traiter) ; le
  bouton d'import de la caméra et « Importer des images à la place » appellent `addPages(GALLERY)`.
- **19 (PC)** : ne jamais décoder un original avec `decodeJpegOrPng` (EXIF appliqué) : `decodeOriginal`.
- Tailles mesurées : à faire en 14 (pages réelles du Pixel 7 en `HIGH`).


## Questions pour l'utilisateur

1. **Bloquant pour le seul test instrumenté de la caméra** : sur le Pixel 7, l'accès à l'appareil photo est coupé (réglages
   rapides › « Accès à l'appareil photo », ou Réglages › Sécurité et confidentialité › Confidentialité). Pouvez-vous le
   rétablir (et laisser le téléphone déverrouillé) ? Ensuite :
   `adb devices -l && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.klaver.notes.scan.DocumentScanInstrumentedTest`
   (le test prend une photo de ce qu'il y a devant le téléphone ; elle reste dans l'app, n'est jamais regardée, et les données
   de l'app sont effacées après le test). Puis `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`.

   **Réponse de l'utilisateur (2026-11-22)** : reporter à la fin. Le test instrumenté de la caméra se lance avec l'essai final
   (21), une fois l'accès à l'appareil photo rétabli ; 10 passe à `done` sans lui (orchestrateur).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **La caméra est par-dessus l'éditeur, dans sa fenêtre**, pas une activité à part : verrou de l'app et notes masquées
   (hors des captures) gardés sans rien refaire. Où : `EditDocumentActivity.addDocumentParts` / `Camera()`.
2. **Pas d'aperçu de la page traitée après la photo** (FairScan la montre 1,5 s) : la page arrive dans la bande avec une roue
   et on peut prendre la suivante tout de suite. Où : `CameraModel.onPhotoTaken`.
3. **« Terminer » reste actif sans page** et ferme alors la caméra (règle du design commun : pas de bouton grisé sans aide qui dit
   pourquoi). Où : `CameraScreen.BottomBar`.
4. **Pas de message quand aucune page n'est détectée** (la maquette C n'en montre pas) ; « Page détectée » apparaît seulement
   quand le cadre est stable.
5. **Torche** : une seule icône `flash_on`, fond clair quand elle est allumée (comme `.cib.on` de la maquette) ; éteinte en
   fermant la caméra.
6. **Titre vide** : « Nouveau document » en haut de la caméra.
7. **Permission redemandée à chaque ouverture de la caméra** tant qu'elle n'est pas accordée (le système répond seul « non »
   après un refus définitif, l'écran propose alors « Ouvrir les réglages »).
8. **Import depuis la caméra** : « Arrive dans une prochaine version » jusqu'à 13, la caméra restant ouverte.
9. **Photo sans page détectée** : la page est la photo entière, réduite et tournée, sans amélioration (comme FairScan) ;
   `quad = null`.
10. **Une page dont le traitement échoue** garde sa photo et n'est retentée qu'au prochain lancement de l'app.
11. **Journal des fichiers** du scan dans `noBackupFilesDir/scan-journal.txt` (des noms seulement, hors des sauvegardes).
12. **Roue immobile quand les animations du téléphone sont coupées** (« Supprimer les animations ») : `WorkIndicator`.
13. **Photos de référence du test instrumenté** : deux photos de FairScan réduites (470 Ko en tout) dans
    `android/src/androidTest/assets/scan/` (à créditer en 20 avec le reste de FairScan).
14. **Volume pour déclencher, mode debug de FairScan (masque, temps d'inférence)** : non repris.
15. **Tas des tests JVM d'Android à 1 Go** (au lieu des 512 Mo par défaut), voir « Trouvailles ». Où :
    `android/build.gradle.kts`, `testOptions.unitTests.all`.
