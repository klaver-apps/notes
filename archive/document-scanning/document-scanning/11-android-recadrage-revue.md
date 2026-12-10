# 11 Android : recadrage et revue

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 10. Statut : tableau de la spec.

## Objectif

Les dernières étapes du flux de scan Android, selon le design :

- recadrage d'une page avec loupe ;
- revue des pages : ordre par glisser-déposer, rotation, mode de couleur, suppression, ajout ;
- reprise d'un scan interrompu, si le design la garde.

Une page changée est retraitée depuis son original et enregistrée par l'API de 04.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D3, D18, D19, D25, D31, D34, « Règles du chantier ».
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (recadrage, revue, reprise d'un scan),
   `docs/agent/documents-scan.md` (passage depuis 10, API de 04), les « Notes du sous-agent » de [10](10-android-camera.md).
4. FairScan (`app/src/main/java/org/fairscan/app/`) :
   - recadrage : `ui/screens/crop/` (`CropScreen`, `CropScreenState`, `QuadOverlay`, `MagnifyingGlass`, `QuadEditingHandler`,
     `QuadCoordinateUtils`) ;
   - revue : `ui/screens/document/` (`DocumentScreen`, `DocumentUiState`), `ui/components/PageList.kt`, `ui/screens/ResumeScanScreen.kt`,
     `domain/Page.kt` ;
   - tests : `app/src/test/…/ui/screens/crop/`, `domain/RotationTest.kt`.

## Contexte utile

- **Code de FairScan** : repris et adapté, en-têtes gardés. Ses tests sont repris avec lui (`EditPageScreenStateTest`,
  `QuadEditingHandlerTest`, `MagnifyingGlassTest`, `QuadCoordinateUtilsTest`, `RotationTest`).
- **Ordre des pages** : glisser-déposer avec `reorderable` (ajouté en 02).
- **Recalcul d'une page** : un recadrage, une rotation ou un mode de couleur changé recalcule la page traitée depuis l'original (module de
  03), en haute qualité (D31), et la remplace par l'API de 04.
- **OCR** : après un changement, l'OCR de la page est à refaire. 12 fait l'OCR ; ici, laisser l'appel prévu par 04 et 12 (ou une marque),
  documenté.
- **Où se fait la revue** (fin du scan, éditeur, ou les deux) et **reprise d'un scan** (`ResumeScanScreen`) : selon `design.md`.
- Glisser, gestes de la loupe : à tester par des tests du modèle (état du recadrage, coordonnées) et par Roborazzi. Les gestes réels se
  vérifient sur le téléphone.
- Un composant Compose qui manque se fait dans Commons (D34).

## Tâches

1. Reprendre et adapter le recadrage avec loupe.
2. Faire la revue des pages selon le design : ordre, rotation, mode de couleur, suppression, ajout (retour à la caméra de 10).
3. Recalculer et remplacer une page changée.
4. Faire la reprise d'un scan interrompu, si le design la garde.
5. Écrire les tests : modèle du recadrage et de la revue, tests repris de FairScan, Roborazzi (recadrage, revue, états du design) en clair
   et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`.
7. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

OCR (12) ; imports (13) ; export (15).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert, tests repris de FairScan compris.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`).

## Actions de l'utilisateur

Le sous-agent installe l'app, puis s'arrête avec une liste numérotée de vérifications sur le Pixel 7, qui couvre aussi la caméra de 10 :
pour chaque point, l'action à faire et le résultat attendu.

Exemples de points :

- depuis un document, scanner un vrai papier de plusieurs pages ;
- le cadre détecté suit la page, puis capture et compteur de pages ;
- refus puis accord de la permission caméra ;
- recadrer une page avec la loupe ;
- changer l'ordre, tourner une page, changer le mode de couleur ;
- supprimer une page, en ajouter une ;
- interrompre un scan et le reprendre (si gardé) ;
- les pages dans l'éditeur, nettes en pleine page.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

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

**Fait** (détail : `docs/agent/documents-scan.md`, « Recadrage et revue sur Android (sous-étape 11) ») :

- **Revue M4 A** (`ScanReview.kt`) : « Terminer · N » de la caméra → `finishScan(pageIds)` ouvre la revue sur la première
  page prise, par-dessus l'éditeur dans sa fenêtre (thème de l'app) : « 2 / 3 », page en grand (zoom, glisser),
  « N · traitement… » et une roue pendant un traitement, outils Gauche / Droite / Recadrer / Couleur / Supprimer, bande de
  toutes les pages (choisir ; appui long puis glisser pour l'ordre ; « + » → feuille « Ajouter des pages »), « Scanner
  encore » (caméra par-dessus la revue) et « Terminé » (= × = Retour). Pas de reprise de scan (Q1).
- **Recadrage M3 B** (`crop/`, repris de FairScan) : toujours sombre, photo d'origine (2048 px, sans EXIF) tournée comme la
  page, poignées aux coins **et au milieu des bords** (bord tiré en entier, perpendiculairement), **loupe fixe dans le coin
  diagonalement opposé au doigt** (réticule), Pivoter ×2, Détecter (LiteRT + `detectPage`), Image entière, Annuler,
  Appliquer. État du cadre et de la rotation : `PageCrop`.
- **Couleur** : choix en ligne Auto | Couleur | Gris | N&B (`ArdoiseSegmentedControl` de Commons) sous les outils.
- **Q3** : les mêmes outils (`PageTools`) sur la page ouverte de l'éditeur (M5 D), branchés (plus de « Arrive dans une
  prochaine version » pour pivoter, recadrer, couleur ; il reste pour Galerie et PDF jusqu'à 13). `PageViewerActions` :
  `changeColor(page)` devient `setColorMode(page, mode)`.
- **Recalcul** : `reworkPage` et `detectPage` dans `:scan-core` (`PageRework.kt`, à côté de `processCapture`, en-tête de
  FairScan : adapté de `processedImage`) ; Android `PageReworker` / `OpenCvPageReworker`, `DocumentScanner.rework`
  (depuis l'original toujours, une à la fois dans l'ordre, après le premier traitement d'une photo, dans la portée du
  scanner) et `DocumentPages.reworkProcessed` (écrit seulement si la page n'a pas changé depuis sa lecture, sinon
  recommence depuis la page reçue, 3 fois au plus). `Rotation` repris de FairScan.
- **OCR (12)** : rien à appeler ; le texte reste, la page est « à refaire » par le calcul (`needsText`, empreinte =
  `processed` changé). Documenté.
- **Commons** : rien de neuf (icônes et segmenté déjà là).

**Tests** :

- `:scan-core` : `PageReworkTest` (7 : mêmes réglages = même page que la caméra, quart de tour, cadre, N&B en PNG et gris,
  sans cadre ni couleur = mêmes octets que `processCapture` sans cadre, couleur sur la photo entière, « Détecter ») ;
  `PageCaptureTest` partage maintenant sa photo d'essai (`SheetPhoto.kt`).
- JVM : `DocumentScannerTest` (+9 : refaite depuis la photo avec ancien fichier supprimé et texte « à refaire », deux
  quarts de tour = demi-tour, photo traitée d'abord puis changée, page changée entre-temps par un autre appareil refaite
  depuis son nouvel état, réglages identiques, page partie / PDF / photo absente, image gardée telle quelle, échec,
  « Détecter ») ; `DocumentReviewTest` (2, un éditeur : scan → revue → Droite, Gris, recadrage annulé par Retour,
  Détecter, Image entière, Scanner encore, Terminé, outils de la page ouverte ; « Terminer » sans photo) ; repris de
  FairScan : `EditPageScreenStateTest` (23), `QuadEditingHandlerTest` (15, dont 7 pour les milieux des bords),
  `QuadCoordinateUtilsTest` (4), `MagnifyingGlassTest` (5, placement dans le coin), `RotationTest` (3) ; `PageCropTest`
  (6).
- Roborazzi : `ScanReviewScreenshotTest` (4 : revue, choix de couleur, clair et sombre), `CropScreenScreenshotTest` (4 :
  recadrage, coin tenu avec la loupe ; toujours sombre).
- Pixel 7 : `DocumentReworkInstrumentedTest` **vert** (2 : OpenCV et LiteRT réels sur une photo de référence, page refaite
  en 146 ms, « Détecter » en 222 ms ; revue et recadrage dans l'éditeur sans caméra). App installée, document d'essai
  « Essai 11 » créé par le récepteur (`paper=true`, 3 pages, texte), ouvert par `open` : `logcat` filtré sans erreur de
  Notes.

**Liste de vérifications pour l'essai final (Pixel 7, accès à l'appareil photo rétabli ; après celle de 10)** :

1. Documents › « Nouveau document » › Scanner, prendre 3 photos d'un vrai papier, « Terminer · 3 » : la revue s'ouvre sur
   la page 1 : titre (ou « Nouveau document »), « 1 / 3 », la page en grand, Gauche / Droite / Recadrer / Couleur /
   Supprimer, la bande des 3 pages et « + », « Scanner encore », « Terminé ».
2. Glisser la grande page vers la gauche : page 2, « 2 / 3 », la page 2 entourée dans la bande ; toucher la page 3 de la
   bande : elle s'affiche.
3. « Droite » : roue un instant, puis la page tournée d'un quart vers la droite ; « Gauche » deux fois : tournée de
   l'autre côté.
4. « Couleur » : la ligne Auto | Couleur | Gris | N&B apparaît, Auto choisi ; Gris : la page en gris ; N&B : noir et
   blanc ; Auto : comme avant ; toucher « Couleur » de nouveau : la ligne disparaît.
5. « Recadrer » : écran sombre « Recadrer la page N », la photo d'origine (avec la table), le cadre sur la feuille, des
   ronds aux coins et des carrés au milieu des bords.
6. Tirer un coin : il grossit, la loupe apparaît dans le coin opposé de l'écran, avec la croix sur le coin tenu ; elle
   disparaît une seconde après le lâcher. Le cadre ne peut pas devenir croisé.
7. Tirer le carré du milieu d'un bord : le bord entier se déplace, parallèle à lui-même.
8. « Pivoter » (les deux) : la photo et le cadre tournent ensemble.
9. « Image entière » : le cadre fait toute la photo ; « Détecter » : une roue, puis le cadre revient sur la feuille.
   Sur une photo sans feuille : « Aucune page trouvée sur la photo ».
10. « Annuler » (ou Retour) : rien ne change ; recadrer puis « Appliquer » : roue, la page recadrée et redressée.
11. Appui long sur une page de la bande puis glisser : l'ordre change ; « Terminé » puis rouvrir le document : l'ordre
    est gardé.
12. « Supprimer » : confirmation, la page part, le compteur suit.
13. « + » : la feuille « Ajouter des pages » ; « Scanner encore » : la caméra par-dessus la revue ; une photo puis
    « Terminer · 1 » : la revue revient sur la nouvelle page (« 4 / 4 »).
14. Retour depuis la caméra : la revue ; depuis la revue : le document, avec les pages telles que retravaillées, dans
    l'ordre, nettes en pleine page.
15. Dans l'éditeur, toucher une page : « Page 2 sur 4 », les mêmes outils marchent (Gauche, Droite, Recadrer, Couleur).
16. Document d'essai du récepteur avec du texte (`--es text 'Bail de location'`) : tourner une page : « N · texte à
    refaire » sous elle dans la bande ; la recherche trouve toujours le document par ce texte.
17. Tourner une page puis quitter l'éditeur aussitôt, rouvrir : la page est tournée.
18. Thème sombre du téléphone : la revue est sombre ; le recadrage est sombre dans les deux thèmes.
19. Document masqué : revue et recadrage marchent, l'app n'apparaît pas dans l'aperçu des récents.
20. `adb -s $PIXEL7_SERIAL logcat --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'` pendant ces
    essais : aucune erreur de Notes.

**Vérification finale** (`export JAVA_HOME=~/android-studio/jbr`, démons Gradle arrêtés d'abord) :
`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :scan-core:test assembleDebugAndroidTest
--continue` **vert** en 16 min 57 (Android 1107 tests, aucun échec ; `:scan-core` 44). Pixel 7 :
`DocumentReworkInstrumentedTest` vert ; app réinstallée (`installDebug`), document « Essai 11 » ouvert, `logcat` sans
erreur de Notes. La caméra n'a pas été essayée (accès coupé, choix de l'utilisateur) : la liste ci-dessus est pour 21.

**Statut** : `done`. Commit : « feat: documents, recadrage et revue des pages sur Android (sous-étape 11) ».

**Trouvailles** :

- La revue et le recadrage n'ont pas d'état sauvegardé : une rotation de l'écran ou un thème changé pendant qu'ils sont
  ouverts les ferme (l'éditeur, lui, est recréé normalement). Comme la page ouverte de 09.
- `rememberPageBitmap` décode tout de suite en mode inspection (`LocalInspectionMode`), pour que les images des écrans
  composés seuls aient leurs pages.

**Ce que la suite doit savoir** :

- **12** : après un retravail, rien à faire de plus que relire les pages dont `needsText` est vrai ; le travail en cours
  sur une page est dans `DocumentScanner.processing` (retravail compris) : attendre qu'elle en sorte avant l'OCR.
- **13** : une image importée telle quelle (sans `settings`) peut être tournée, recadrée, colorée : `rework` part de
  `PageSettings()` et lui donne des réglages. Le bouton « + » de la revue ouvre la feuille « Ajouter des pages ».
- **19 (PC)** : `reworkPage(original, quad, rotation, colorMode, autoColorMode, HIGH, optics)` et `detectPage(mask, w, h)`
  de `:scan-core` (le PC n'a pas LiteRT : son « Détecter » donnera le cadre par OpenCV seul, D10) ; même règle pour
  `quad = null` ; reprendre `QuadEditingHandler` (poignées des bords), `PageCrop.toShown` / `toOriginal`, et
  `DocumentPages.reworkProcessed` (le pendant PC est à écrire).

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **La bande de la revue montre toutes les pages du document**, pas seulement celles du scan, et la revue s'ouvre sur la
   première page prise : l'ordre se change dans tout le document. Où : `ScanReview`, `finishScan`.
2. **« + » de la bande ouvre la feuille « Ajouter des pages »** (Scanner, Images, PDF) ; « Scanner encore » ouvre la
   caméra directement. Où : `EditDocumentActivity.Review`.
3. **Couleur : un choix à segments Auto | Couleur | Gris | N&B sous les outils, sans aperçu de chaque mode** (le PC en a
   en P3 ; sur le téléphone, quatre traitements à chaque ouverture). Il reste ouvert pour comparer. Où : `PageTools`.
4. **Une page qui attend son premier traitement ne s'ouvre pas au recadrage** (« Cette page est encore en traitement ») :
   son cadre n'est pas encore trouvé. Pivoter et Couleur, eux, attendent la fin du traitement. Où :
   `EditDocumentActivity.crop`.
5. **« Image entière » écrit un cadre sur toute la photo**, et la page passe alors par l'amélioration de son mode
   (Auto). Une page où la caméra n'a pas trouvé de feuille reste la photo telle quelle tant qu'on ne choisit ni cadre ni
   couleur (comme la caméra la donne). Où : `reworkPage`, `PageCrop.change`.
6. **Loupe dans le coin diagonalement opposé au doigt**, une seconde de plus après le lâcher (FairScan), en dehors de la
   photo si besoin (par-dessus le fond). Où : `loupeCenterInCorner`.
7. **Recadrage : deux outils « Pivoter »** (maquette), décrits « Pivoter à gauche » et « Pivoter à droite » pour les
   lecteurs d'écran. Où : `PageCropScreen`.
8. **Annuler et Retour du recadrage ne demandent rien**, même si le cadre a bougé. Où : `closeCrop`.
9. **Un retravail continue quand l'éditeur se ferme** (portée du scanner, comme le traitement de 10). Où :
   `DocumentScanner.rework`.
10. **La revue suit le thème** (la maquette M4 n'est pas sombre) ; **le recadrage est toujours sombre** (M3). Pas de menu ⋮
    dans la revue (rien à y mettre) ; × et « Terminé » font la même chose.
11. **Retour ferme dans l'ordre** : caméra, recadrage, revue, page ouverte, puis l'éditeur.
12. **Photo du recadrage réduite à 2048 px** sur son grand côté (la loupe grossit ×3 cette image, pas la photo pleine).
    Où : `EditDocumentActivity.CROP_PHOTO_SIDE`.
