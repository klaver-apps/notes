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
   en 06 ; recalcul d'une page en 11), `archive/document-scanning/design/design.md` et `maquette.html` (états « OCR en cours », « OCR à refaire »).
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

**Statut** : `done`. Commit : « feat: documents, OCR des pages sur Android (sous-étape 12) » (Notes seulement, rien dans
Commons).

**Fait** (détail : `docs/agent/documents-scan.md`, « OCR sur Android (sous-étape 12) ») :

- **Tesseract** : `data/document/ocr/TesseractTextRecognizer.kt` (repris d'`OcrService` de FairScan, en-tête gardé) derrière
  l'interface `TextRecognizer` (`OcrImage.Picture` / `OcrImage.PdfPage`) : un fil à lui, une `TessBaseAPI` gardée entre deux
  pages et libérée quand tout est lu ; reconnaissance par `getHOCRText(0)` pour que `stop()` l'arrête à l'annulation ;
  image à 4,2 Mpx au plus ; page de PDF rendue par `PdfRenderer` à 300 ppp ; texte = `getUTF8Text()`, mots de la couche de
  texte = confiance > 50 (FairScan) avec la boîte de leur ligne.
- **Langues** : `OcrLanguages` (repris d'`OcrLanguageRepository`, sans DataStore) : `fra` et `eng` copiés des assets vers
  `noBackupFilesDir/ocr/tessdata/` (de nouveau à chaque mise à jour de l'app), langue du téléphone d'abord. 16 y ajoute
  les langues téléchargées et le choix (`active`).
- **Lecteur** : `PageTextReader` (Koin `scanModule`, démarré par `NotesApplication`) lit, une à la fois, toute page
  `needsText` des documents hors corbeille dont le fichier est là, jamais une photo qui attend son traitement ni une page
  dans `DocumentScanner.processing` ; regarde de nouveau à chaque changement des notes, à chaque fichier mis en place
  (`SyncDao.observeAttachmentCount`) et quand le scan rend une page. Pages de PDF sans texte (`origin = NONE`) lues, texte
  du PDF gardé (D36). Arrêt d'une lecture quand la page est enlevée ou changée, le document supprimé, ou par « Annuler ».
- **Écriture** : nouvelle `DocumentPages.writeReadText(noteId, from, …)` : écrit seulement si la page a encore l'empreinte
  **et le texte** de départ (un texte écrit entre-temps, synchro ou import, n'est jamais écrasé). Éditeur du document ouvert :
  écrit pour lui (`byEditor`, il fusionne) ; sinon `HELD` respecté, résultat gardé et réécrit quand la note est rendue.
- **En fond (D25)** : lecture dans la portée de l'app ; quand l'app n'est pas à l'écran et qu'il reste à lire,
  `PageTextWorker` (WorkManager ordinaire, `com.klaver.notes.PageText`, `KEEP`, batterie pas faible, `workerOf` dans
  `workerModule`), 9 min au plus puis `retry`. Aucune notification, aucun service, manifeste inchangé (relu).
- **Éditeur (M10 B)** : `pageWork` calculé (`PROCESSING` du scanner, `READING` du lecteur) ; sous la bande « Texte : 1 page
  sur 3 », « Annuler », barre (`TextReadingLine` dans `DocumentPagesHeader`). `setPageWork` retiré (plus d'appelant).
  « texte à refaire » sans message en plus.
- Requêtes ajoutées : `BaseNoteDao.getDocumentPages` (`NoteIdPages`), `SyncDao.observeAttachmentCount`. `work-testing` en
  `testImplementation`.

**Tests** :

- JVM : `PageTextReaderTest` (20 : écriture et positions, page retravaillée pendant la lecture, page enlevée, document
  supprimé, « Annuler », note tenue puis rendue, éditeur du document, ordre, photo qui attend et page occupée, après le
  scan de bout en bout, fichier arrivé après la note, corbeille, PDF partiel, texte écrit entre-temps, page illisible, sans
  langue, progression, travail en fond, `work-testing` succès et `retry`) ; `OcrLanguagesTest` (3) ; `WorkerFactoryTest`
  (`PageTextWorker`) ; `DocumentEditorTest` (+1 : lecture éditeur ouvert, texte tapé gardé, « Annuler ») ;
  `TextReadingScreenshotTest` (2 images, clair et sombre).
- Vérifié que les tests mordent : sans la condition sur le texte dans `writeReadText`, `aTextWrittenMeanwhile…` échoue ;
  sans l'arrêt de la lecture en cours, `aPageRemoved…` et `aDocumentDeleted…` échouent (puis code remis).
- Pixel 7 : `PageTextInstrumentedTest` (6, vert) : langues embarquées, page française (accents lus) et anglaise avec la place
  des mots comparée au dessin, page de PDF, lecture annulée, page lue par l'app d'elle-même et trouvée par l'index.
  `WorkersCreatedByWorkManagerTest` (avec `PageTextWorker`) et `DocumentReworkInstrumentedTest` toujours verts.
- **Défaut trouvé par le test instrumenté** (rouge avant, vert après) : `TesseractTextRecognizer` appelé sans passer par
  `OcrLanguages.active()` échouait (« Data path does not exist ») car les langues n'étaient pas encore copiées ;
  `recognize` copie maintenant les langues embarquées lui-même.
- Essai par le récepteur de debug (`document … pages 3 paper true`, sans `text`), app pas à l'écran : `PageTextWorker`
  planifié puis « SUCCESS », trois pages lues et écrites (`logcat` filtré `NotesOcr`, `WM-`), document d'essai supprimé ensuite.

**Mesures (Pixel 7)** : page A4 dessinée à 150 ppp (1240 × 1754), 3 lignes : 0,7 à 0,9 s (`fra+eng`, modèles chargés) ;
page dense de 40 lignes : 5,5 s ; annulée à 1,1 s, la page suivante lue 0,24 s après (Tesseract arrêté) ; première page lue
par l'app 4 s après la création (copie des langues et chargement compris).

**Écarts** : la ligne « Texte : N page(s) sur M » compte les pages lues depuis le début de la lecture du document, pas les
pages du document (la maquette ne tranche pas). Les pages « inventées » du récepteur de debug (octets au hasard) ne se
décodent pas : leur lecture échoue une fois (journalisée par `context.log`) ; les scénarios de `sync-e2e.sh` et
`backup-e2e.sh` n'en dépendent pas (ils n'utilisent pas `paper`), non relancés.

**Ce que la suite doit savoir** :

- **13 (imports)** : une image importée telle quelle (sans `settings`) est lue toute seule. Pour un PDF, écrire le texte
  extrait avec une `PageTextContent(origin = NONE)` vide pour chaque page sans texte et `partial = true` : le lecteur ne lit
  que celles-là et garde le reste. Écrire ce texte juste après l'ajout du PDF : une page de PDF sans texte du tout
  (`text == null`) est lue en entier par l'OCR ; si le texte extrait arrive pendant cette lecture, le résultat de l'OCR est
  jeté (`writeReadText`) : rien ne se perd, mais du travail pour rien.
- **14 (PDF)** : `PageTextContent.width`/`height` sont ceux de l'image lue (réduite à 4,2 Mpx au plus, PDF rendu à 300 ppp
  réduit pareil), pas forcément ceux du fichier : convertir avec eux (`OcrCoordinateConverter`).
- **16 (langues)** : `OcrLanguages.active()` est le point d'entrée du choix ; `tessdataDir` le dossier des langues
  téléchargées ; un changement de langues recharge Tesseract tout seul (la chaîne de langues est comparée à chaque page).
  Changer les langues ne relit pas les pages déjà lues.
- **21 (essai final)** : la liste ci-dessous.

### Points pour l'essai final (21)

1. Scanner deux pages d'un vrai papier imprimé (caméra, puis « Terminé ») : sous chaque page, « N · traitement… » puis
   « N · lecture du texte » ; sous la bande, « Texte : 1 page sur 2 », « Annuler » et une barre ; à la fin, plus rien
   sous les pages.
2. Déplier « Texte reconnu des pages » : le texte du papier, langues « Français, Anglais » (ou l'inverse selon la langue
   du téléphone).
3. Dans la recherche de l'app, taper un mot qui n'est que sur le papier : le document est trouvé, avec l'extrait.
4. Ouvrir une page, « Droite » : « N · texte à refaire » ne reste pas, la page est relue (roue), puis le texte est celui de
   la page tournée.
5. Scanner cinq pages puis « Annuler » pendant la lecture : la ligne disparaît ; les pages non lues ne disent rien et ne
   sont plus lues tant que l'app n'est pas relancée (forcer l'arrêt puis rouvrir : elles sont lues).
6. Taper du texte dans le document pendant la lecture : rien de ce qui est tapé ne se perd, le texte lu apparaît.
7. Sur le PC, retravailler une page d'un document (19) et synchroniser, le téléphone verrouillé : quelques minutes plus
   tard, le texte de la page est relu sur le téléphone (sans notification) et revient sur le PC (recherche du PC).
8. Importer un PDF scanné sans texte (13) : ses pages sont lues pour la recherche ; le PDF exporté est le même fichier.
9. Supprimer une page pendant sa lecture : la lecture passe à la suivante, rien ne reste de la page supprimée.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Lecture automatique de toute page « à lire »**, sans bouton : dès qu'une page est prête (caméra, retravail, synchro,
   import), comme D25 le demande pour le PC. Où : `PageTextReader`.
2. **« Annuler » vaut jusqu'au prochain démarrage de l'app** (les pages ne sont pas relues avant, sauf une page dont l'image
   change) ; une page illisible est traitée pareil. Sinon « Annuler » serait aussitôt défait par la relecture
   automatique. Où : `PageTextReader.cancel`, `skipped`.
3. **Documents de la corbeille non lus** (économie) ; restaurés, ils le sont. Où : `BaseNoteDao.getDocumentPages`.
4. **Langue du téléphone en premier** dans la chaîne de Tesseract (`fra+eng` en français, `eng+fra` sinon). Où :
   `OcrLanguages.active`.
5. **Texte = tout ce que Tesseract lit** (`getUTF8Text`), mots de la couche de texte = confiance > 50 (FairScan) : le texte
   copié et cherché peut contenir des mots dont Tesseract doute. Où : `TesseractTextRecognizer.read`.
6. **Travail en fond ordinaire** (non « expedited »), contrainte « batterie pas faible », 9 min au plus puis nouvel essai.
   La lecture continue aussi dans le processus de l'app tant qu'il vit. Où : `PageTextWorker`.
7. **Le texte est écrit pour l'éditeur du document quand il est ouvert**, même s'il a du texte non enregistré (son
   enregistrement fusionne), comme les pages qu'il ajoute ; dans les autres cas une note tenue n'est jamais écrite. Où :
   `PageTextReader.attach`, `DocumentPages.writeReadText(byEditor)`.
8. **« Texte : N page(s) sur M »** compte depuis le début de la lecture du document (remis à zéro quand plus rien n'est à
   lire) ; « Annuler » en bouton simple (`Plain`) à droite, comme « Ajouter des pages ». Où : `TextReadingLine`.
9. **Image donnée à Tesseract : 4,2 Mpx au plus**, PDF rendu à 300 ppp puis réduit pareil. Où :
   `TesseractTextRecognizer.MAX_PIXELS`, `PDF_DPI`.
10. **Langues dans `noBackupFilesDir/ocr/`**, recopiées à chaque mise à jour de l'app (environ 5 Mo). Où : `OcrLanguages`.
