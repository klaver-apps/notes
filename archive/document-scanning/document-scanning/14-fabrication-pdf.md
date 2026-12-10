# 14 Fabrication du PDF

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 03, 04 (et 12 pour les positions de
> l'OCR). Statut : tableau de la spec.

## Objectif

Une seule fabrication du PDF d'un document, qui donne le même résultat sur Android et sur le PC :

- les pages scannées à la qualité choisie (Basse, Équilibrée, Haute) ;
- une couche de texte OCR cherchable et bien placée ;
- les pages des PDF importés reprises à l'identique, texte et liens compris ;
- tout dans l'ordre du document.

L'export Android (15) et le PC (18) n'auront qu'à l'appeler.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Shared Code » : où va le code commun).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D3, D4, D11, D25, D29, D31, D36, « Règles du chantier » (comportement
   des deux côtés, PC : `PrivateTemp`), « Contexte technique » (couche de texte).
3. Ce fichier, puis `docs/agent/documents-scan.md` (modèle des pages, OCR et positions de 04 et 12, module de 03).
4. FairScan :
   - `app/…/platform/AndroidPdfWriter.kt` : `OcrDocument`, couche de texte inspirée de `pdfrenderer.cpp` de Tesseract, CCITT G4 pour
     le noir et blanc, `constrainToMaxFormat` ;
   - `app/…/domain/ExportQuality.kt`, `ExportPreparation.kt` et le test `AndroidPdfWriterTest` ;
   - `imageprocessing/…/BitonalPacking.kt`, `Ocr.kt`.
5. L'export PDF actuel des notes sur Android (`ExportMimeType.PDF`, tests `PdfExport*Test`), qu'il ne faut pas casser.

## Contexte utile

- **Même résultat des deux côtés** (P9) : du code commun si possible, sinon des tests qui comparent. Android a `pdfbox-android`
  (`com.tom_roush.pdfbox`, ajouté en 02) ; le PC prendra Apache PDFBox (`org.apache.pdfbox`, nommé par la spec), à ajouter à
  `:desktop`. Les deux API se ressemblent, mais leurs packages diffèrent. Le sous-agent choisit où mettre le code et comment le partager :
  `:shared/jvmCommonMain`, le module de 03, ou une interface et deux implémentations. Il respecte les règles du code commun (pas d'Android
  ni de PC dans `:shared`).
- **D4** : un PDF importé reste tel quel. Le PDF exporté fusionne les pages importées et les pages scannées dans l'ordre du document,
  sans couche de texte ajoutée aux pages importées (D36 : leur OCR sert seulement à la recherche).
- **D25** : une page retravaillée sur le PC garde son ancien texte, dont les positions ne correspondent plus. Décider ce que fait sa
  couche de texte (omise, ou texte gardé avec un autre placement), selon ce que 04 a prévu, et le noter.
- **D31** : la page traitée est gardée en haute qualité. La qualité de l'export (Basse, Équilibrée, Haute, comme `ExportQuality`) est un
  paramètre de l'API ; la valeur par défaut dans les réglages vient en 15 et en 18.
- **Fichiers** : travail lourd hors du fil principal, en flux. Sur Android, fichiers temporaires dans le cache, effacés après usage ; sur
  le PC, un PDF en clair seulement dans `PrivateTemp`.
- L'export PDF des notes existant ne change pas pour les notes et les listes.

## Tâches

1. Concevoir et écrire la fabrication du PDF d'un document : pages scannées (qualité, noir et blanc compact), couche de texte OCR, pages
   de PDF importés reprises, ordre.
2. La rendre utilisable sur Android et sur le PC : code commun, ou deux implémentations comparées par les tests.
3. Écrire les tests des deux côtés :
   - nombre de pages et ordre ;
   - texte cherchable (extraire le texte du PDF produit et y retrouver les mots de l'OCR) ;
   - pages importées identiques (texte et liens) ;
   - taille selon la qualité ;
   - page retravaillée sur le PC ;
   - même résultat Android et PC sur les mêmes entrées.
4. Mettre à jour `docs/agent/documents-scan.md` (API, choix de partage, cas D25). Si une dépendance est ajoutée au PC, mettre à jour
   `AGENTS.md`.

## Hors périmètre

Les écrans et flux d'export (15, 18) ; les exports de notes TXT, Markdown, HTML et JSON (05, et le PDF à côté en 15 et 18).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test` : vert, tests `PdfExport*Test` existants compris.
- Les nouveaux tests passent des deux côtés, y compris la comparaison Android / PC.

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

**Statut** : `done`. Commit : « feat: documents, fabrication du PDF commune aux deux apps (sous-étape 14) » (Notes seulement,
rien dans Commons). Détail : `docs/agent/documents-scan.md`, « Fabrication du PDF (sous-étape 14) ».

**Choix de partage** : un seul code pour les deux apps, sans deux implémentations à tenir d'accord.

- Règles pures dans `:shared` (`model/DocumentPdfPlan.kt` : `pdfPlan`, `colorModeOfPage`) : quel fichier pour chaque page, quelle
  rotation, noir et blanc ou non, texte placé ou non, PDF importé seul.
- Ce qui ne dépend pas de PDFBox dans `:scan-core` (`com.klaver.notes.scancore.pdf`) : `PdfImages` (qualité, réduction par
  OpenCV, noir et blanc compacté, lecteur PNG gris pur), `PdfPageSize.kt` (taille physique, A4, `constrainToMaxFormat`),
  `PdfTextLayer` et `GlyphLessFont` (police sans glyphe de Tesseract en ressource).
- L'écrivain (`scan-core/src/pdfbox/…/documentpdf/DocumentPdfWriter.kt`, repris d'`AndroidPdfWriter` de FairScan) est **un
  dossier de sources compilé par `:android` sur pdfbox-android et par `:desktop` sur Apache PDFBox 2.0.37** (ajouté au PC,
  `libs.pdfbox`) ; il nomme les classes de PDFBox sans import, chaque app les donne par des alias de type
  (`documentpdf/PdfBoxLibrary.kt`). Ses tests aussi (`scan-core/src/pdfboxTest/`, `DocumentPdfWriterContract`, fixtures dans
  `assets/documentpdf/`), lancés par les tests JVM des deux apps et sur le Pixel 7.
- Résultat : les PDF faits par les tests JVM d'Android et du PC sont **identiques à l'octet près** (6 PDF comparés par `cmp`) ;
  le relevé `document-pdf.digest` (pages, tailles, contenus, images, polices, liens, texte) est retrouvé tel quel par Android
  (Robolectric), le PC et le Pixel 7.

**Fait** : pages dans l'ordre du document ; qualités Basse, Équilibrée, Haute (`ScanQuality`) : Haute prend la page gardée telle
quelle sans codec ni OpenCV, les autres la refont par OpenCV ; noir et blanc à un bit par pixel (CCITT G4) ; couche de texte
invisible mot à mot (mots de confiance > 50 de 12, ramenés de l'image lue à la page) ; page retravaillée (D25) : texte sans
places, ligne après ligne ; pages des PDF importés par `PDFMergerUtility` (contenu, texte, liens externes et internes, signets),
sans couche ajoutée ; document fait d'un seul PDF importé : ce PDF à l'octet près ; photo qui attend son traitement : son
original tourné ; taille des pages indépendante de la qualité ; fichiers manquants dits avant d'écrire ; `/ID` tiré du contenu
(même document, mêmes octets) ; mémoire bornée à 64 Mo, le reste dans le cache (Android) ou `PrivateTemp` (PC), vidé après.
Points d'entrée : `DocumentPdfs` (Android `data/document/pdf/`, `suspend`, annulable ; PC `desktop/…/scan/`, bloquant).

**Tests** (tous verts) : `DocumentPdfPlanTest` (`:shared`, 8, JVM et cible Android) ; `:scan-core` `PdfImagesTest` (8),
`PdfPageSizeTest` (10, dont les 7 de FairScan), `PdfTextLayerTest` (4) ; `DocumentPdfWriterContract` (11) par
`DocumentPdfWriterTest` sur Android (Robolectric) et sur le PC ; `DocumentPdfsTest` sur Android (3 : pièces jointes, fichier
manquant, nom hors des pièces jointes, annulation) et sur le PC (2 : magasin chiffré, trois qualités, `PrivateTemp` vide) ;
Pixel 7 : `DocumentPdfWriterDeviceTest` (les 11 du contrat sur le téléphone, relevé compris) et `DocumentPdfInstrumentedTest`
(trois qualités par OpenCV Android), 12 sur 12 verts.

- PDF vérifiés en ligne de commande (`desktop/build/test-pdf/`) : `pdfinfo` (6 pages, titre « Bail », Creator « Notes », tailles),
  `pdftotext` (texte dans l'ordre), `pdftotext -bbox` (mots aux boîtes de l'OCR : « Facture » à x = 57,6, comme
  `left × échelle`), `mutool info` (DCT RGB et gris, CCITT 1 bit, police `GlyphLessFont` Type0 Identity-H), `mutool draw` (noir et
  blanc rendu noir sur blanc, la seule image regardée : un PDF de test), Ghostscript sans erreur ; qualités : 399 Ko, 833 Ko,
  1,76 Mo pour le même document. `qpdf` n'est pas installé.
- Rouge d'abord : pas de bug corrigé (nouvelle fonction). Les tests mordent : le test du fichier illisible a échoué tant que
  `PdfImages` chargeait OpenCV avant de refuser ce qui n'est pas une image ; `theTextLayer…` vérifie les positions relues ; le
  relevé a été enregistré sur le PC puis retrouvé par Android sans enregistrement.

**Mesures sur le Pixel 7** (`DocumentPdfInstrumentedTest`, 3 pages : 4 Mpx couleur, noir et blanc 8 Mpx, photo tournée) :
Basse 0,9 s (395 Ko), Équilibrée 1,6 s (830 Ko), Haute 2,0 s (1,75 Mo ; 3,1 s avant d'avoir accéléré la lecture du PNG). Une page noir et blanc de 16 Mpx en Haute : lecture
PNG pure et compactage 2,1 s (4,2 s avant d'avoir sorti le filtre des boucles), contre 1,0 s par OpenCV ; codage CCITT G4 de
pdfbox-android 1,9 s (le même que FairScan). Voir le choix 11.

**Essais sur le Pixel 7 sans effacer l'app** : les tests instrumentés passent d'habitude par l'orchestrateur, qui efface les
données de l'app et la désinstalle ; les documents d'essai de 13 (« Essai13-image », « Essai13-mixte ») sont gardés pour 21.
Lancés donc par `installDebug installDebugAndroidTest` puis `adb -s $PIXEL7_SERIAL shell am instrument -w -e class …`
(commande dans `docs/agent/documents-scan.md`) : rien de l'app touché, tout dans le cache du test, effacé.

**Formatage** : les dossiers de sources ajoutés hors des modules (`scan-core/src/pdfbox/`, `src/pdfboxTest/`,
`android/src/pdfboxTest/`) sont formatés par le hook de commit (`ktfmtPrecommit`, qui prend tout le dossier du module), mais
`ktfmtCheck` ne les vérifie pas (il ne prend que les dossiers par défaut des jeux de sources) : vu au commit, un fichier
d'alias reformaté par le hook alors que `ktfmtCheck` était vert. À garder en tête en 22.

**Écarts** : aucun sur le fond. Le PC a une dépendance de plus (Apache PDFBox 2.0.37, avec fontbox et commons-logging : environ
4,5 Mo dans le `.deb`, paquet non reconstruit ici), notée dans `AGENTS.md`. Les tests JVM d'Android ne couvrent que la qualité
Haute (OpenCV ne se charge pas sous Robolectric) : les autres sont couvertes par le PC et le Pixel 7.

**Ce que la suite doit savoir** :

- **API** : `DocumentPdfs.write(pages, title, quality, output, onPage)` (Android : `DocumentPdfs(context)`, `suspend`, sur
  `Dispatchers.IO`, annulée entre deux pages ; PC : `DocumentPdfs(storage, temp)`, bloquant). Le flux n'est pas fermé. Exceptions
  : `MissingPageFilesException(files)` (fichiers pas encore reçus, rien d'écrit), `UnreadablePageException(pageId)`,
  `IllegalArgumentException` (document sans page : ne pas proposer l'export). `onPage(n)` : pages écrites (un PDF importé compte
  toutes ses pages, total `pages.pdfPlan().pageCount`). Qualité : `ScanQuality` de `:scan-core` (valeur par défaut : réglage de
  15 et 18).
- **15 (Android)** : partager / ouvrir avec : écrire dans un fichier du cache exposé par le FileProvider puis l'effacer ;
  SAF : écrire dans le flux du document choisi ; PDF à côté : `exportDocumentPdfBeside` ; rouvrir le PDF pour un document dans
  `ExportMimeType.offeredFor` ; JPEG des pages : `PdfImages.image(…)` donne déjà l'image à la qualité choisie
  (`PdfImage.Jpeg.bytes`, ou un PNG à refaire pour le noir et blanc).
- **18 (PC)** : « Ouvrir avec l'app par défaut » : fichier de `PrivateTemp` (jamais `/tmp`) puis `xdg-open` ; exporter ;
  PDF à côté (`NoteExport.exportToFolder(besideDocument = …)`). Hors du fil de l'interface.
- **Changer ce que contient le PDF** : changer `DocumentPdfWriter` (les deux apps le prennent), puis réenregistrer le relevé
  (`NOTES_RECORD_FIXTURES=1 ./gradlew :desktop:test --tests '*documentpdf.DocumentPdfWriterTest*'`) et le vérifier sur Android et
  sur le Pixel 7. Une classe de PDFBox de plus : un alias dans les deux `PdfBoxLibrary.kt`.
- **20 (crédits)** : code repris de FairScan (`AndroidPdfWriter`, `ExportPreparation`, `Image.packBitonal`,
  `AndroidPdfWriterTest`) ; police `TesseractGlyphLessFont.ttf` (Tesseract, Apache-2.0, via FairScan) ; Apache PDFBox
  (Apache-2.0) dans l'app PC.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Un seul écrivain compilé par les deux apps** (alias de type des classes de PDFBox), plutôt que deux implémentations
   comparées par des tests : elles ne peuvent pas diverger. Prix : un dossier de sources de `scan-core/` que `:scan-core` ne
   compile pas (`src/pdfbox/`, `src/pdfboxTest/`), dit dans son `build.gradle.kts`, `AGENTS.md` et la page de doc.
2. **Apache PDFBox 2.0.37 sur le PC** (pas la 3.0) : la même API que pdfbox-android 2.0.27 (la 3.0 change le chargement des
   documents). À revoir si la branche 2.0 n'est plus suivie (`gradle/libs.versions.toml`).
3. **Qualité Haute = la page gardée telle quelle** (JPEG 80 à 4 Mpx, PNG noir et blanc), sans recompression ; Basse et
   Équilibrée refont toujours l'image (même plus petite que leur limite), à la qualité JPEG de FairScan (60, 75).
   `PdfImages.image` (`:scan-core`).
4. **Document qui n'est qu'un PDF importé : ce PDF à l'octet près**, quelle que soit la qualité, protections comprises (D4, et le
   point 8 de la liste de 12). Fusionné avec d'autres pages, un PDF protégé par un mot de passe de propriétaire perd ses
   restrictions (impression, copie) dans le PDF exporté.
5. **Texte d'une page retravaillée (D25)** : sans places, ligne après ligne depuis le haut (marge 5 %, lignes de 14 points au
   plus, étirées sur la largeur), invisible : cherchable, sélection approximative. Autre choix possible : l'omettre.
   `PdfTextLayer.unplaced`.
6. **Photo qui attend encore son traitement** : exportée telle que l'app la montre (l'original tourné, sans recadrage ni
   amélioration), plutôt que d'attendre la fin du traitement ou de refuser l'export. `pdfPlan`.
7. **Propriétés du PDF** : titre du document, Creator « Notes », date ; celles d'un PDF importé ne passent pas. `/ID` tiré du
   contenu : le même document donne le même fichier. `DocumentPdfWriter.Assembly.write`.
8. **Fichier d'une page absent (pas encore reçu)** : tout l'export est refusé (`MissingPageFilesException`, à dire par 15 et 18)
   plutôt qu'un PDF sans cette page ; un fichier de texte absent donne seulement une page sans couche de texte.
9. **Taille des pages** : physique quand la photo la donne (focale, capteur, distance), sinon A4 sur le plus grand côté, dans
   A4 et Letter (FairScan) ; la même à toutes les qualités.
10. **Couche de texte** : le texte de la page tel que le fichier de texte le donne (mots de confiance > 50, règle de FairScan
    gardée en 12) ; les mots moins sûrs ne sont pas cherchables dans le PDF (ils le sont dans l'app).
11. **Lecteur PNG pur pour le noir et blanc en Haute** : mêmes pixels qu'OpenCV (testé), et la qualité Haute marche sans OpenCV
    (tests JVM d'Android). Plus lent sur le téléphone (2,1 s contre 1,0 s pour une page de 16 Mpx, plus 1,9 s de CCITT dans les
    deux cas). Si c'est trop lent à l'usage : passer par OpenCV quand l'app le donne (`PdfImages.image`).
12. **Essais instrumentés sans orchestrateur** (`am instrument`), pour ne pas effacer les documents d'essai de 13 gardés pour 21.
