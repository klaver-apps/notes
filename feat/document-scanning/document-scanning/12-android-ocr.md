# 12 Android : OCR

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 06, 11. Statut : tableau de la spec.

## Objectif

Sur le téléphone, Tesseract reconnaît le texte des pages, avec le français et l'anglais embarqués :

- l'OCR se lance après le traitement, hors du fil principal, et s'annule ;
- son résultat est gardé avec la page, positions des mots comprises, comme prévu par 04 ;
- l'OCR est refait en fond pour les pages marquées « OCR à refaire » (venues du PC, D25, ou pages de PDF importé sans texte, D36), sans
  notification ni service de premier plan ;
- le document reste utilisable avant la fin de l'OCR.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Synchronisation » : `SyncManager` et ses règles ; « Legacy NotallyX identifiers » : WorkManager et Koin).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D11, D12, D25, D26, D36, « Règles du chantier ».
3. Ce fichier, puis `docs/agent/documents-scan.md` (API de 04 : écriture conditionnée par l'empreinte, marque ; synchro de la marque
   en 06 ; recalcul d'une page en 11), `feat/document-scanning/design/design.md` et `maquette.html` (états « OCR en cours », « OCR à refaire »).
4. FairScan : `app/…/domain/OcrService.kt`, `data/OcrLanguageRepository.kt`, `data/OcrLanguage.kt` et son test,
   `imageprocessing/…/Ocr.kt`.
5. `docs/agent/android-tests-instrumentes.md` ; `NotesApplication` et `di/AppModule.kt` (`workManagerFactory()`, `workerModule`),
   `WorkerFactoryTest`.

## Contexte utile

- **Langues** : `fra` et `eng` sont embarquées en assets (02). Le sous-agent choisit où les placer pour Tesseract, dans les fichiers de
  l'app. Les langues ne vont pas dans les sauvegardes (07). 16 ajoutera les langues téléchargées et le choix des langues : garder une
  interface de langues que 16 étendra (comme `OcrLanguageRepository`, sans DataStore).
- **Écriture** : par l'API de 04, conditionnée par l'empreinte de la page. Un résultat dont l'empreinte ne correspond plus est jeté et la
  page reste à refaire (D25). On n'écrit jamais par-dessus le changement d'un éditeur (`NotesBeingEdited`, lecture et écriture dans une
  transaction).
- **En fond (D25)** : tâche WorkManager, ou au retour dans l'app, sans notification ni service de premier plan (même règle que
  `SyncManager`). Les workers sont créés par Koin (`workerModule`). Les noms de travaux hérités de NotallyX ne changent pas ; un nouveau
  nom est libre.
- **Pages de PDF importé sans texte (D36)** : rendues (`PdfRenderer`) puis passées à l'OCR, pour la recherche seulement ; le PDF reste
  tel quel. 13 pose la marque à l'import, et la tâche en fond de cette sous-étape traite toutes les pages marquées.
- **Couche de texte** : les positions des mots servent au PDF (14). Les garder comme 04 l'a prévu.
- **Natifs `arm64`** : Tesseract ne se charge pas sous Robolectric. Tests unitaires avec un faux moteur ; reconnaissance réelle par des
  tests instrumentés sur le Pixel 7 (image de référence au texte connu, en français et en anglais), toujours avec la série.

## Tâches

1. Reprendre et adapter `OcrService` et ce qui sert aux langues embarquées.
2. Lancer l'OCR après le traitement et après un changement de page (11), hors du fil principal, annulable (page supprimée, scan
   abandonné), avec l'état « OCR en cours » du design.
3. Enregistrer le texte et les positions par l'API de 04.
4. Faire l'OCR en fond des pages « à refaire », le résultat jeté si l'empreinte a changé.
5. Écrire les tests :
   - unitaires (faux moteur) : écriture conditionnée, annulation, page changée pendant l'OCR, éditeur ouvert pendant l'écriture ;
   - travail en fond (`work-testing`) ;
   - `WorkerFactoryTest` à jour ;
   - instrumentés sur le Pixel 7 (reconnaissance `fra` et `eng`, positions).
6. Mettre à jour `docs/agent/documents-scan.md`.

## Hors périmètre

Téléchargement et choix des langues (16) ; imports (13) ; fabrication du PDF (14).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert, `WorkerFactoryTest` compris.
- Tests instrumentés de l'OCR verts sur le Pixel 7 (`adb devices -l`, puis
  `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest …`).
- Aucune notification ni service de premier plan ajouté (manifeste et code relus).

## Actions de l'utilisateur

Aucune : la vérification de l'OCR sur le téléphone se fait avec celle de 13.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés, instrumentés compris (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
