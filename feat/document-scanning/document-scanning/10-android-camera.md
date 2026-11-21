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
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (caméra, états), `docs/agent/documents-scan.md` (module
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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
