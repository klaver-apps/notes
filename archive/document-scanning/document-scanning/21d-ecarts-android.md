# 21d Écarts à la maquette (android)

> Rempli par l'agent de comparaison de [21d](21d-conformite-maquette.md) (`sonnet` / `high`, 2026-12-03). Statuts : ouvert, corrigé (commit),
> vérifié, conforme à une décision, question, déjà en correction (A17…A20).

## Clôture (2026-12-10)

Tous les écarts sont tranchés : les huit `question` et `ouvert` (MA2, MA6, MA15 à MA18, MA21, MA22) et MA23 ont reçu la réponse de
l'utilisateur à la validation du 2026-12-06 (Q1 à Q9 de `choix-a-valider.md`, réponses dans [21e](21e-corrections-choix.md)) : ou
bien corrigés par 21e (A1 à A3, C4), ou bien « conforme à une décision » (on garde l'app d'aujourd'hui). Les en-têtes ci-dessous
portent leur statut final ; le texte des tours d'essai garde l'état de leur date.

## Tour d'essai 5 (2026-12-04, commit `867dcddb`)

Les 15 écarts `corrigé` (MA1, MA3, MA4, MA5, MA7 à MA14, MA19, MA20, MA32) sont revérifiés contre la maquette rendue par chromium, sur le
Pixel 7 (sombre et clair) et sur les images Roborazzi (clair et sombre) : tous `vérifié`. Réserve sur MA5 (image de référence de la
caméra sans cadre : anomalie A21 de 21b). Écarts laissés `ouvert`, `question` ou `conforme à une décision` : inchangés (MA21 reste `ouvert`,
en attente de MP16 ; MA2, MA6, MA15 à MA18, MA22 : questions). Rien de nouveau trouvé par la comparaison.

## Méthode et limites

- **Maquette** : `design/maquette.html` rendue par chromium headless (clair et sombre, un écran à la fois), plus son CSS et son script
  pour les valeurs exactes (`.btn`, `.tool`, `.stage`, `cropSvg`, `.cambar`…). Images dans le scratchpad de l'agent
  (`…/scratchpad/and/m1c.png` à `m11c.png`).
- **App** : images Roborazzi de `android/src/screenshots/` (1080 × 2340, anglais, accent indigo des tests), et le code des écrans.
  **Pas de téléphone** (Pixel 7 occupé par l'agent de A17 à A20). L'arbre de travail contient déjà des corrections non commitées de
  `CameraScreen.kt` (étiquette de test) et `DocumentPageViewer.kt` (couleur des outils A20, texte reconnu A18) : les images du dépôt
  datent d'avant, elles montrent donc encore les outils en couleur d'accent.
- **L'accent n'est pas un écart** : la maquette est en menthe (`#007a55` / `#5ce0b0`), l'app suit l'accent de l'utilisateur
  (`design.md`, « Tokens »). Les pixels `ink` / `ink-2` / `well` / `raised` / `accent-soft` sont en revanche comparables.
- **Tailles** : la maquette est un téléphone de 320 px de large (306 px utiles) contre 411 dp ; seules les tailles de composants
  communs (boutons 40, zones tactiles 48…) sont comparées en valeur, le reste en proportion. Les textes en anglais viennent de la
  locale des tests.
- Les décisions des sous-étapes 08 à 16 (« Choix à vérifier »), les réponses Q1 à Q6, R1 à R3 et A1 à A20 ne sont pas des écarts :
  notées « conforme à une décision » quand l'app s'en écarte de la maquette.

## Écarts

### Boutons, icônes et couleurs

**MA1 · M3 B, M4 A, M5 D, M9 PDF · outils d'une page en couleur d'accent · visible · vérifié (tour d'essai 5, `867dcddb`) (A20 : `0cb32729`, `cda58a8a`)**
- Maquette : icône des outils (Pivoter, Détecter, Image entière, Gauche, Droite, Recadrer, Couleur, Supprimer) en `ink` (blanc en
  sombre, noir en clair), libellé en `ink-2` (`.tool .ic{color:var(--ink)}`, `.tool{color:var(--ink-2)}`).
- App (images du dépôt) : icône et libellé en couleur d'accent (bleu/indigo) ; sur la page d'un PDF, « Supprimer » seul en accent.
- Images : `CropScreenScreenshotTest/00_crop_light.png`, `ScanReviewScreenshotTest/00_review_light.png`,
  `DocumentEditorScreenshotTest/06_page_open_light.png`, `DocumentImportScreenshotTest/03_pdf_opened_dark.png`.
- Code : `DocumentPageViewer.kt` (`PageTool`, déjà modifié dans l'arbre de travail : `ink` et `inkSecondary`), `CropScreen.kt`.
- À revérifier après le commit de A20 : l'état « Couleur ouvert » (`accentSoft` + `onAccentSoft`) n'existe pas dans la maquette ; il est
  gardé par l'agent d'A20.
- Tour de correction 6 de 21b : vérifié sur les images réenregistrées par A20 (revue, recadrage, page ouverte, page d'un PDF : icônes
  `ink`, libellés `ink-2`, « Supprimer » du PDF compris) et sur le Pixel 7 ; test `DocumentPageViewerTest.theToolsOfAPageAreWhite`.
- Tour d'essai 5 : outils de la page ouverte, de la revue, du recadrage (et de la page d'un PDF) en `ink` / `ink-2`, vus sur le Pixel 7 en sombre et en clair et sur les images Roborazzi.

**MA2 · M3 B, M4 A, M6 B2, M9 1, M11 3 · bouton secondaire plein gris au lieu du contour de la maquette · visible · conforme à une décision (Q1 de la validation du 2026-12-06 : garder le bouton plein gris du design commun ; B6 de 21e)**
- Maquette : `.btn.o`, un **contour** de 1 px `line-strong` sur fond transparent, texte `ink` : « Annuler » (M3), « Scanner encore »
  (M4), « Enregistrer » (M6), « Importer » (M9), « Réessayer » (M11 3, petit, 34 px). Le bouton plein (`.btn.f`) est l'accent.
- App : `ArdoiseButtonVariant.Secondary` = fond plein `surfaceHigh`, texte `ink`, sans contour (gris moyen en clair, gris foncé en
  sombre). Commons n'a pas de variante à contour (`Filled, Tonal, Secondary, Plain, Danger, DangerPlain`).
- Images : `CropScreenScreenshotTest/00_crop_light.png`, `ScanReviewScreenshotTest/00_review_light.png`,
  `DocumentExportScreenTest/00_export_light.png`, `DocumentEditorScreenshotTest/00_empty_light.png`,
  `OcrLanguagesScreenTest/02_failed_light.png`.
- Code : `CropScreen.kt`, `ScanReview.kt`, `DocumentExportScreen.kt`, `DocumentPagesUi.kt` (zone vide), `OcrLanguagesScreen.kt` ;
  `commons/…/ArdoiseButton.kt` pour une éventuelle variante `Outlined`.
- Question pour l'utilisateur : garder `Secondary` du design commun (cohérent avec les autres apps) ou ajouter une variante à contour dans
  Commons pour suivre la maquette ?

**MA3 · M2 C · roue de la vignette en traitement en couleur d'accent, blanche dans la maquette · discret · vérifié (tour d'essai 5, `867dcddb`) (roue : A20 `0cb32729` ; voile : `b735511f`)**
- Maquette : `.ov` (voile `#0000008c`) avec `.spin` blanc (`border-top-color:#fff`) sur la vignette de la bande.
- App : voile noir à 45 %, roue `WorkIndicator` en accent (lavande/bleu). Le commentaire de `WorkIndicator` dit « blanche sur la bande
  de la caméra, design M2 C » mais `BandPage` ne passe pas `color`.
- Images : `CameraScreenScreenshotTest/00_detected_light.png`, `DocumentCameraTest/00_camera.png`.
- Code : `CameraScreen.kt` (`BandPage`, `WorkIndicator(Modifier.size(16.dp))` → `color = Color.White`) ; voile 0,45 contre 0,55
  (`#0000008c`).
- Correction : roue blanche par A20 ; voile passé à 55 % (`PROCESSING_SHADE`). Test `CameraScreenTest.theShadeOfAPageProcessedInTheBandIsThatOfTheDesign`
  (page blanche sous le voile : 140 au lieu de 114 avant, rouge ; vert après).
- Tour d'essai 5 : roue blanche sur la vignette en traitement et voile plus sombre, vus sur les images Roborazzi (clair, sombre) ; la roue d'une vraie vignette n'a pas pu être attrapée sur le téléphone (traitement trop rapide).

**MA4 · M2 C · icône « Page détectée » en accent, blanche dans la maquette · discret · vérifié (tour d'essai 5, `867dcddb`) (A20 : `0cb32729`)**
- Maquette : `.camhint` : texte et icône `check_circle` blancs sur `#000000a6`. App : l'icône est `colors.accent` (`Hint`).
- Code : `CameraScreen.kt` (`Hint`, `tint = ArdoiseTheme.colors.accent`).
- Corrigé par A20 (icône `ink`, blanche sur la caméra toujours sombre) ; test `CameraScreenTest.theIconOfPageDetectedIsWhite`.
- Tour d'essai 5 : icône de « Page detected » blanche sur les images Roborazzi ; pas de feuille à viser sur le téléphone.

**MA5 · M2 C · cadre de détection sans l'ombre autour de la page · discret · vérifié (tour d'essai 5, `867dcddb`) (`b735511f`)**
- Maquette : `.sheet.det::after` : contour 3 px menthe, remplissage 8 % et **voile `0 0 0 2000px #0000002e` autour** (la page ressort).
- App : contour 3 dp + remplissage 8 %, pas de voile autour (`AnalysisOverlay`).
- Images : `CameraScreenScreenshotTest/00_detected_light.png`.
- Correction : `AnalysisOverlay` dessine un voile noir de 18 % (`AROUND_PAGE_SHADE`) sur tout l'aperçu sauf la page (chemin pair-impair),
  sous le cadre. Test `CameraScreenTest.aPageDetectedStandsOutOfAShade` : rouge avant (aperçu autour de la page à 233 au lieu de 190), vert après.
- Tour d'essai 5 : le rendu actuel du test (`android/build/outputs/screenshots_comparison/00_detected_light_actual.png`) montre le cadre d'accent de 3 dp, son remplissage et le voile autour de la page, comme la maquette. Réserve : l'image de référence committée `00_detected_*` ne montre pas le cadre et `verifyRoborazziDebug` la refuse (anomalie A21 de 21b) ; pas de feuille à viser sur le téléphone.

**MA6 · M2 C · icône de la torche en contour, pleine dans la maquette · discret · conforme à une décision (Q2 : torche en contour gardée)**
- Maquette : `flash_on` plein (`M7,2v11h3v9l7,-12h-4l4,-8z`). App : `ardoise_ic_flash_on` = Material Symbols Outlined FILL 0.
  Tous les autres glyphes de la maquette sont des Symbols outlined ; seule la torche est pleine. Probablement un défaut du dessin
  de la maquette ; à trancher.
- Code : `res/values/ardoise_icon_aliases.xml` (`flash_on`).

**MA7 · M2 C · bouton « Terminer · N » plus haut · discret · vérifié (tour d'essai 5, `867dcddb`) (Commons `d5c30fab8`, `b735511f`)**
- Maquette : `.btn.f.s`, 34 px de haut, texte 13 px. App : `ArdoiseButton` Medium (40 dp visibles, ~42 sur l'image). La barre du bas
  est donc un peu plus haute que celle de la maquette.
- Code : `CameraScreen.kt` (`BottomBar`) ; Commons n'a pas de taille « petite ».
- Correction : `ArdoiseButtonSize.Small` ajoutée à Commons, mêmes valeurs que celle du PC (control-sm 32 dp visibles, 48 touchables, texte
  subtext en graisse de label, marges space-2 / space-3) ; la maquette dit 34 px, le design commun n'a que 32. Test `CameraScreenTest.finishIsASmallButton` :
  rouge avant (40 dp), vert après (32).
- Tour d'essai 5 : « Finish · N » petit (environ 32 dp de haut) sur le Pixel 7 et sur les images, comme la maquette.

**MA8 · M3 B, M4 A · glyphes de rotation différents · discret · vérifié (tour d'essai 5, `867dcddb`) (Commons `d5c30fab8`, `a40dc71e`)**
- Maquette : `rotate_ccw` / `rotate_cw` = « rotate_90_degrees_ccw/cw » (un losange et une flèche courbe). App : `rotate_left` /
  `rotate_right` (une flèche en cercle ouvert).
- Images : `CropScreenScreenshotTest/00_crop_light.png`, `ScanReviewScreenshotTest/00_review_light.png`.
- Code : `res/values/ardoise_icon_aliases.xml`, `PageTool` (`R.drawable.rotate_left`).
- Correction : Material Symbols Outlined `rotate_90_degrees_ccw` / `_cw` ajoutées à Commons (`ardoise_ic_*`), alias `rotate_left` /
  `rotate_right` de Notes vers elles (revue, page ouverte, recadrage). Test `DocumentDesignTest.theRotationsAreTheGlyphsOfTheDesign` :
  rouge avant (`ardoise_ic_rotate_left`), vert après. Le PC garde ses icônes (à son agent).
- Tour d'essai 5 : icônes de rotation « rotate_90_degrees » (losange et flèche courbe) dans la revue, le recadrage et la page ouverte, vues sur le Pixel 7 et sur les images.

### Mise en page

**MA9 · M2 C · l'aperçu 4:3 ne couvre pas l'écran, fermer / torche / déclencheur ne sont pas dessus · visible · vérifié (tour d'essai 5, `867dcddb`) (A19 : `0cb32729`, `6d2041ca`)**
- Maquette : l'aperçu remplit toute la zone entre le haut et la bande des pages ; les trois boutons sont dessus
  (`.camtop`, `.shutter` à `bottom:16px`, hint à `bottom:104px`).
- App : aperçu 4:3 centré avec une bande noire au-dessus et en dessous ; fermer et torche sont sur la bande noire (leur voile
  `Black 35 %` ne se voit pas), le déclencheur est sous l'aperçu (le « Page détectée » est sur l'aperçu).
- Images : `CameraScreenScreenshotTest/00_detected_light.png`.
- Code : `CameraScreen.kt` (`PreviewArea`, `TopControls`).
- Corrigé par A19 : fermer, titre, torche, « Page détectée » et déclencheur dans la boîte de l'aperçu 4:3, posé sur la bande (noir au-dessus
  sur un écran plus haut : choix d'A19). Tests `CameraScreenTest.closeTheTorchAndTheShutterAreOnThePreview` ; image réenregistrée.
- Tour d'essai 5 : fermer, titre, torche et déclencheur dans l'aperçu 4:3 sur le Pixel 7 (torche allumée : disque blanc), bande et « Finish » dessous, noir au-dessus.

**MA10 · M4 A, M5 D · fond de la scène de la page : `surface` au lieu de `well` · visible · vérifié (tour d'essai 5, `867dcddb`) (`a40dc71e`)**
- Maquette : `.stage{background:var(--well)}` : `#f2f2f5` en clair, `#111113` en sombre (comme le fond de l'écran). La page blanche se
  détache du fond.
- App : `background(colors.surface)` : blanc pur en clair (mesuré `255,255,255`), `#1b1b1f` en sombre. La barre et la rangée d'outils
  sont à `bg` (`242,242,245` / `17,17,19`) : la scène forme un bandeau plus clair, qui n'existe pas dans la maquette.
- Images : `ScanReviewScreenshotTest/00_review_light.png`, `01_review_dark.png`, `DocumentEditorScreenshotTest/06_page_open_light.png`.
- Code : `ScanReview.kt` (`Column(…background(colors.surface))`), `DocumentPageViewer.kt` (`HorizontalPager … background(colors.surface)`) ;
  la couleur de `ink.well` existe déjà (`documentInk`).
- Correction : la scène n'a plus de fond, la page est sur le `bg` de l'écran (le `well` de la maquette vaut `bg` en clair et en sombre ;
  `ink.well` est `surfaceHigh`, pas la même valeur). Tests `DocumentDesignTest.theStageOfTheReviewIsTheBackgroundOfTheScreen` et
  `theStageOfAPageOpenedIsTheBackgroundOfTheScreen` : rouges avant (`#ffffff`), verts après.
- Tour d'essai 5 : page posée sur le fond de l'écran, sans bandeau plus clair, en sombre (Pixel 7) et en clair (Pixel 7 et image).

**MA11 · M4 A · « 2 / 3 » sans la pastille sombre · discret · vérifié (tour d'essai 5, `867dcddb`) (`a40dc71e`)**
- Maquette : `.cntp` : pastille `#000000a6`, texte blanc 12 px 600, arrondie, posée sur le haut de la page (`top:10px`).
- App : le texte « 2 / 3 » est sur le fond, au-dessus de la page, en `inkSecondary`.
- Code : `ScanReview.kt` (`Text(R.string.page_position…)`).
- Correction : pastille noire à 65 %, texte blanc caption semi-gras, posée en haut au centre de la scène, sur le haut de la page ;
  « N · traitement… » dans la même pastille. Test `DocumentDesignTest.theCounterOfTheReviewIsADarkPillOnThePage` : rouge avant, vert après.
- Tour d'essai 5 : pastille sombre « 4 / 5 » en haut de la page, texte blanc, en sombre et en clair sur le Pixel 7.

**MA12 · M4 A · tuile « + » pleine au lieu de pointillée · discret · vérifié (tour d'essai 5, `867dcddb`) (`a40dc71e`)**
- Maquette : `.addt` : 46 px de large, contour **pointillé** 1,5 px `line-strong`, fond transparent, icône `ink-2`, alignée avec les
  vignettes.
- App : `AddTile` : fond plein `ink.well`, contour plein de 1 dp.
- Images : `ScanReviewScreenshotTest/00_review_light.png`, `01_review_dark.png`.
- Code : `ScanReview.kt` (`AddTile`).
- Correction : sans fond, contour pointillé de 1,5 dp `lineStrong`, coins de 4 dp, icône `ink-2`, alignée sur les pages. Test
  `DocumentDesignTest.theTileToAddPagesIsDashed` : rouge avant (`#e8e8ed` dedans), vert après.
- Tour d'essai 5 : tuile « + » en pointillés, alignée sur les pages, en sombre et en clair sur le Pixel 7.

**MA13 · M4 A · vignette choisie et bande : contour collé, pas de filet · discret · vérifié (tour d'essai 5, `867dcddb`) (`a40dc71e`)**
- Maquette : `.thstrip .t.sel .pg{outline:2.5px solid accent;outline-offset:2px}` (un jour entre la vignette et le contour) et un
  filet `border-top:1px solid line` au-dessus de la bande.
- App : bordure de 2 dp collée à la vignette (`Modifier.border`), pas de filet.
- Code : `ScanReview.kt` (`BandPage`, `ReviewBand`).
- Correction : contour d'accent de 2 dp à 2 dp de la page (les valeurs de l'anneau de focus du design commun, pas les 2,5 px de la maquette),
  place gardée autour de chaque page pour que rien ne bouge, 10 dp entre deux pages ; filet `line` au-dessus de la bande. Test
  `DocumentDesignTest.theChosenPageOfTheBandIsOutlinedAwayFromItUnderALine` : rouge avant (pas de contour hors de la page), vert après.
- Tour d'essai 5 : filet au-dessus de la bande, page choisie entourée d'accent à l'écart, sans bouger la bande, en sombre et en clair sur le Pixel 7.

**MA14 · M5 B · pages de la bande : coins arrondis et contour, ombre absente · discret · vérifié (tour d'essai 5, `867dcddb`) (`a40dc71e`)**
- Maquette : `.pg` : rayon 1 px, ombre `0 0 0 1px #0000001a, 0 1px 3px #0000001f`, pages de 210 px, écart 10 px.
- App : feuille aux coins de `radius.sm` avec un contour clair ; plus grande. Choix de rendu plus que défaut ; à garder si l'utilisateur
  préfère.
- Images : `DocumentEditorScreenshotTest/02_pages_light.png`.
- Mesure du tour de correction 6 : la page de l'app était **plus petite** que celle de la maquette (56 % de la largeur contre 210/306 = 69 %).
- Correction : `Modifier.paper()` (coins de 1 dp, filet noir à 10 %, ombre de 1 dp) pour toute page (`PageSheet` : bandes de l'éditeur et
  de la revue, page ouverte, aperçu de l'export ; pages d'un PDF ouvert) ; pages de la bande de l'éditeur à 210/306 de la largeur (au plus
  280 dp). Test `DocumentDesignTest.thePagesOfTheEditorAreSheetsOfPaper` : rouge avant (coin de la couleur du fond), vert après.
- Tour d'essai 5 : pages de la bande de l'éditeur à 735 px sur 1080 (68 %, la maquette 69 %), coins carrés, filet et ombre ; pages d'un PDF importé de même, en sombre et en clair.

**MA15 · M5 B, M9 · titre, étiquettes et barre du bas de l'éditeur de note · discret · corrigé (Q3, titre en gras : A1 de 21e)**
- Maquette : titre `.edt` 24 px **700** (gras) ; indication « Titre » en `ink-3` gras ; une seule étiquette « Maison » (pas de
  « + Label ») ; barre du bas : ajouter, **couleur** | annuler, rétablir.
- App : titre en graisse normale, puce « + Label » en pointillés, et un bouton **« Tт » (mise en forme du texte)** entre « ajouter » et
  « couleur » ; ce sont ceux de l'éditeur d'une note (`editNote` : même rendu). La maquette ne les montre pas non plus pour les notes.
- Images : `DocumentEditorScreenshotTest/02_pages_light.png`, `00_empty_light.png`, `ScreenshotTests/editNote/01_title_and_body.png`.
- Question : la mise en forme du texte (Tт) a-t-elle sa place dans un document (ce que la maquette ne montre pas), et le titre doit-il
  être gras comme dans la maquette ? (À régler pour les trois types ou seulement pour les documents.)

**MA16 · M5 E · feuille « Ajouter des pages » de la couleur de l'écran, pas `raised` · visible · conforme à une décision (Q4 : feuille de la couleur de l'éditeur gardée)**
- Maquette : `.sheetm{background:var(--raised)}` : blanc (`#fff`) en clair, `#242429` en sombre, poignée, titre 17 px 600.
- App : la feuille de l'éditeur a la couleur de fond de l'éditeur (mesuré : `242,242,245` en clair, `17,17,19` en sombre), donc
  se fond avec la page assombrie en sombre. La feuille « Nouveau document » de l'onglet (M1) est, elle, blanche / `36,36,41` : les deux
  feuilles se ressemblent pas.
- Images : `DocumentEditorScreenshotTest/08_add_pages_light.png`, `09_add_pages_dark.png` contre `DocumentsTabTest/06_new_document_light.png`,
  `07_new_document_dark.png`.
- Code : `presentation/view/note/action/AddPagesBottomSheet.kt` (`ActionBottomSheet(actions, color)` : la couleur de la note). C'est la
  convention des feuilles de l'éditeur d'une note ; à trancher.

**MA17 · M6 B2, M1 · sélecteurs à segments : piste pleine au lieu d'un contour à séparateurs · discret · conforme à une décision (Q5 : piste pleine gardée ; B6 de 21e)**
- Maquette : `.seg3` / `.segm` : contour 1 px `line-strong`, séparateurs verticaux, segment choisi en `accent-soft` ; sans compteurs.
- App : `ArdoiseSegmentedControl` / sélecteur de la vue d'ensemble : piste pleine `surfaceHigh` sans contour, segment choisi en
  `accent-soft`, compteurs (« Notes 1 », « Documents 4 »). Le sélecteur Notes | Listes | Documents est celui d'avant le chantier
  (`overview_tabs.xml`) ; sa mise en forme n'a pas été changée.
- Images : `DocumentExportScreenTest/00_export_light.png`, `DocumentsTabTest/00_documents_light.png`.
- Code : `commons/…/ArdoiseSegmentedControl`, `overview_tabs.xml`.

**MA18 · M7 A · groupes en cartes arrondies, pas en lignes à plat · discret · conforme à une décision (Q6 : cartes arrondies gardées)**
- Maquette : les lignes de langue sont à plat sur le fond, séparées par rien (`.row`), titres de groupe en capitales ; icônes
  (téléchargement, ⋮) en `ink-2`.
- App : chaque groupe est dans une carte arrondie (`surface`) avec filets entre les lignes ; icônes de téléchargement, ⋮ et croix en
  `ink` (noir). La maquette rend aussi les coches en gris (le `color:var(--accent)` du script est écrasé par `.row .ic`), l'app en
  accent : intention de la maquette respectée.
- Images : `OcrLanguagesScreenTest/00_languages_light.png`, `05_screen_in_the_app.png`.
- Code : `OcrLanguagesScreen.kt`. Même forme de carte que l'écran « Appareils » : parti pris du design commun, à confirmer.

**MA19 · M7 A, M10 B · barre de progression avec le point d'arrêt de Material · discret · vérifié (tour d'essai 5, `867dcddb`) (Commons `d5c30fab8`)**
- Maquette : `.prog` : 4 px, rayon, accent sur `high`, sans point.
- App : `LinearProgressIndicator` de Material 3 avec son « stop indicator » (un point à l'extrémité de la piste), en M7 (« 2,5 Mo sur
  5,5 Mo ») et en M10 (« Texte : 1 page sur 3 »).
- Images : `OcrLanguagesScreenTest/00_languages_light.png`, `TextReadingScreenshotTest/00_reading_light.png`.
- Code : `ArdoiseProgressIndicator` de Commons, utilisé par `OcrLanguagesScreen.kt` et `DocumentPagesUi.kt` (`TextReadingLine`).
- Correction dans Commons (`gapSize = 0.dp`, `drawStopIndicator = {}`), comme `.ar-progress-linear` du design commun : vaut pour toutes les apps.
  Test `OcrLanguagesColorsTest.theBarOfADownloadIsTheAccentOnItsTrackAlone` : rouge avant (13 pixels d'écart entre la barre et la piste),
  vert après. La barre du PC (`desktop/…/ArdoiseFeedback.kt`) a le même défaut : à reporter par l'agent du PC.
- Tour d'essai 5 : barres de progression sans point d'arrêt ni écart sur les images Roborazzi des langues et de la lecture du texte (clair, sombre) ; le téléchargement réel finit en moins d'une seconde sur ce Wi-Fi : pas vu sur le téléphone.

**MA20 · M11 3 · le message en bas porte une croix de fermeture · discret · vérifié (tour d'essai 5, `867dcddb`) (`a40dc71e`)**
- Maquette : `.snack` : message à gauche, « Réessayer » en accent (`--cam`) à droite, sans croix. App : `ArdoiseSnackbarHost` avec
  « Try again » puis une croix « fermer ».
- Images : `OcrLanguagesScreenTest/02_failed_light.png`, `03_failed_dark.png`.
- Code : `OcrLanguagesFragment.kt` (`withDismissAction = true`).
- Correction : le message passe par `showDownloadFailed` (commun au fragment et aux images), sans croix ; il s'en va seul après son délai
  (10 s au moins) ou par « Réessayer ». Test `OcrLanguagesScreenTest.aLanguageNotDownloadedSaysItWithoutACross` : rouge avant, vert après.
- Tour d'essai 5 : en mode avion sur le Pixel 7, une langue : « Download failed… » et en bas « Afrikaans could not be downloaded · Try again », sans croix ; image Roborazzi de même.

**MA21 · M11 4 et 5 · refus de synchronisation « mettez à jour » : une ligne de texte au lieu de la carte et du bandeau `warning` · visible · corrigé (Q9 : bandeau « Mettez à jour Notes sur … », C4 de 21e)**
- Maquette : la carte de l'appareil montre « Synchronisation arrêtée » en couleur `warning` ; dessous, un **bandeau `warning`**
  (`warning-soft` / `on-warning-soft`, icône `warning`, titre en gras) « Mettez à jour Notes sur ce téléphone » ou « … sur le PC », la
  phrase sur la version, et « Rien n'est perdu : la synchronisation reprendra après la mise à jour. ».
- App : la ligne de l'appareil appairé affiche seulement `statusText` : « Update Notes on this device to synchronise » /
  « … on the other device… », en texte secondaire, sans couleur `warning`, sans bandeau, sans « Rien n'est perdu ». Il n'y a pas
  de bandeau dans `fragment_devices.xml` ni d'image de cet état.
- Images : aucune (`DevicesScreenTest` ne couvre pas l'état de refus) ; code : `DevicesFragment.kt` (`statusText`, `renderPaired`),
  `DevicesViewModel.kt` (`Refusal.VERSION`), chaînes `sync_update_this_device`, `sync_update_other_device`.
- Vérifier avec le PC (`21d-ecarts-pc.md`) : même état, même bandeau.

**MA22 · M11 1 · notes masquées : pas de cadenas dans la barre du haut · discret · corrigé (Q7 : cadenas, A2 de 21e)**
- Maquette : barre « Notes masquées » : retour, **recherche**, **cadenas** (verrouiller). App (image des tests) : retour et recherche ;
  le cadenas manque sur l'image (peut-être absent seulement parce que le verrou de l'app n'est pas actif dans le test). Le segment
  Documents, la carte et le bouton « Nouveau document » sont conformes.
- Images : `DocumentsTabTest/02_hidden_light.png`, `ScreenshotTests/hiddenNotes/00_notes.png`.
- À vérifier sur le téléphone avec le verrou de l'app activé.

**MA32 · M1, M5 B, M4 A, M9 · badge « PDF » saumon aux mots sombres en thème sombre · visible en sombre · vérifié (tour d'essai 5, `867dcddb`) (`a40dc71e`)**
- Ajouté au tour de correction 6 de 21b, à la demande de l'orchestrateur (relevé sur le PC, MP5 ; la comparaison Android ne l'avait pas vu).
- Maquette : `.pdfb` (carte) et `.ptag` (pages) : `#b3261e`, mots blancs, dans les deux thèmes (la page dessous est toujours claire).
- App : `danger` / `onDanger` du thème courant : `#ff8a80` et `#2d0605` en sombre (carte : `?attr/colorError`).
- Correction : `pdfBadgeColors()` (`DocumentPagesUi.kt`) donne le `danger` et le `on-danger` du thème clair du design commun (lus dans les ressources
  claires, aucune valeur recopiée), pour la carte (`BaseNoteVH`) et les pages (`PageSheet`), comme le PC. Tests
  `DocumentDesignTest.theBadgePdfIsRedWithWhiteWordsInTheDarkTheme` (1 691 pixels saumon avant) et `DocumentsTabTest` « the badge PDF of a
  card is red with white words in the dark theme » (`#ff8a80` avant) : rouges avant, verts après.
- Tour d'essai 5 : badge « PDF » rouge aux mots blancs sur la carte de la liste, dans la bande de l'éditeur et dans la revue, en sombre et en clair (Pixel 7 et images).

### Conforme à une décision (notés, non à corriger)

**MA23 · M1 · pastille du nombre de pages plus légère que la maquette · visible en clair · corrigé (Q8, pastille sombre à 64 % : A3 de 21e) ; conforme à une décision (08, choix 3) jusque-là**
- Maquette : `.cnt` `#000000a3` (64 %). App : voile commun `#52000000` (32 %), peu lisible sur une page blanche en clair
  (`DocumentsTabTest/00_documents_light.png`). Gardé pour rester comme le badge des images des notes. Le sous-agent de 08 l'a décidé
  seul : à reposer à l'utilisateur (voir question 2).

**MA24 · M1 · indication « Rechercher dans vos documents » · conforme à une décision (08, choix 4)**. Maquette : « Rechercher dans les notes ».

**MA25 · M4 A, M5 D · pas de menu ⋮ · conforme à une décision (09, choix 5 ; 11, choix 10)**. Maquette : ⋮ dans la barre.

**MA26 · M4 A · choix de mode de couleur à segments sous les outils, sans aperçu · conforme à une décision (11, choix 3)**.

**MA27 · M5 B, M9 · PDF importé : une seule place dans la bande, nom au-dessus, « Texte du PDF » · conforme à une décision (09, choix 3 et 6 ; 13, choix 6)**.

**MA28 · M6 B2 · nom du fichier sans extension, libellé « File name » au-dessus du champ, nom écrit dessous · conforme à une décision (15, choix 10)**.
Maquette : libellé dans le contour, « Bail de l'appartement.pdf » dans le champ.

**MA29 · M6 B2 · poids par page 200 / 400 / 800 Ko · conforme à une décision (15, choix 8)**. Maquette : 150 Ko, 600 Ko, 2 Mo.

**MA30 · M2 C · torche, « Terminer » sans page, pas de capture automatique, titre « Nouveau document » · conforme à une décision (10, choix 3, 5, 6)**.

**MA31 · M3 B · recadrage toujours sombre, revue qui suit le thème · conforme à une décision (11, choix 10 ; `design.md`)**.

## Écrans comparés

Maquette (clair et sombre) contre les images de `android/src/screenshots/` et le code :

- **M1** Accueil, onglet Documents, feuille « Nouveau document » : `DocumentsTabTest/00` à `07`.
- **M2** Caméra : `CameraScreenScreenshotTest/00` à `03`, `DocumentCameraTest/00_camera.png`.
- **M3** Recadrage avec loupe : `CropScreenScreenshotTest/00` à `03`.
- **M4** Revue des pages : `ScanReviewScreenshotTest/00` à `05` (dont la couleur, un PDF).
- **M5** Éditeur : B (pages d'abord, `DocumentEditorScreenshotTest/02`, `03`), D (page ouverte, `06`, `07`, `DocumentImportScreenshotTest/02`,
  `03`), E (ajouter des pages, `08`, `09`), recherche dans les pages (`10`, `11`), page en paysage (`12`).
- **M6** Export, menu fermé : `DocumentExportScreenTest/00`, `01`.
- **M7** Langues de reconnaissance : `OcrLanguagesScreenTest/00` à `05`.
- **M9** États de l'éditeur : document vide (`DocumentEditorScreenshotTest/00`, `01`), PDF importé (`DocumentImportScreenshotTest/00`, `01`).
- **M10** Indicateurs sur les pages : `TextReadingScreenshotTest/00`, `01`, ligne « texte à refaire » de `DocumentEditorScreenshotTest/02`.
- **M11** Document masqué (`DocumentsTabTest/02`, `03`, `ScreenshotTests/hiddenNotes/00`), caméra refusée
  (`CameraScreenScreenshotTest/04` à `07`), langue non téléchargée (`OcrLanguagesScreenTest/02`, `03`), appareils (`DevicesScreenTest`,
  refus de synchro absent).

## Écrans ou états que je n'ai pas pu voir

- **M8** Réglages : la section « Documents » et le dialogue de qualité par défaut : aucune image dans le dépôt (réglages en Views et
  `AlertDialog` à choix unique, `DocumentExportQualityDialog.kt`) ; code lu seulement. À regarder sur le téléphone : ligne « Qualité
  d'export par défaut » / « Langues de reconnaissance du texte », dialogue (rayon, boutons « Annuler » et « OK » en texte, deux
  lignes par choix).
- **M6** Menu de la qualité **ouvert** : pas d'image (15, choix 11), à voir sur le téléphone.
- **M11 4 et 5** : l'état « refus de synchronisation » n'a pas d'image (voir MA21).
- **M10** : l'overlay de la roue sur la photo en cours de traitement dans la bande de l'éditeur, et le rendu animé (« roue immobile »,
  A18) : pas de capture.
- **M2** : le rendu réel de l'aperçu de la caméra (aperçu 4:3 réel, torche allumée réelle) : seulement les images du test avec une
  photo fixe ; les corrections A17 à A19 sont en cours.
- Tout ce qui demande le téléphone : poignées au doigt, loupe qui suit le doigt, glisser des pages (M5 B, R2), thème de l'app réel avec
  l'accent de l'utilisateur (images en accent indigo).
- Les écrans M5 B, M10 et M9 avec des pages **scannées** (non PDF) en clair et en sombre : les images du dépôt montrent surtout le
  document PDF d'essai (« contrat-assurance.pdf ») ; la bande de pages scannées n'a pas d'image propre.

## Questions pour l'utilisateur

1. **Boutons secondaires (MA2)** : garder la variante `Secondary` du design commun (pleine, grise) ou ajouter une variante à contour dans
   Commons pour suivre la maquette (Annuler, Scanner encore, Enregistrer, Importer, Réessayer) ?
2. **Pastille du nombre de pages (MA23)** : plus sombre (`#000000a3`, comme la maquette) ou la garder légère comme les images de notes ?
3. **Éditeur (MA15)** : le titre en gras et sans « + Label », et la barre du bas sans « Tт », comme la maquette, ou garder l'éditeur
   des notes tel quel pour les documents ?
4. **Feuille « Ajouter des pages » (MA16)** et **sélecteurs à segments (MA17)** : suivre la maquette (feuille `raised`, segments à contour)
   ou garder les composants du design commun tels quels ?
5. **Torche (MA6)** : icône pleine (comme la maquette) ou contour comme les autres icônes ?
