# 21d Écarts à la maquette (android)

> Rempli par l'agent de comparaison de [21d](21d-conformite-maquette.md) (`sonnet` / `high`, 2026-12-03). Statuts : ouvert, corrigé (commit),
> vérifié, conforme à une décision, question, déjà en correction (A17…A20).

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
  Ardoise (boutons 40, zones tactiles 48…) sont comparées en valeur, le reste en proportion. Les textes en anglais viennent de la
  locale des tests.
- Les décisions des sous-étapes 08 à 16 (« Choix à vérifier »), les réponses Q1 à Q6, R1 à R3 et A1 à A20 ne sont pas des écarts :
  notées « conforme à une décision » quand l'app s'en écarte de la maquette.

## Écarts

### Boutons, icônes et couleurs

**MA1 · M3 B, M4 A, M5 D, M9 PDF · outils d'une page en couleur d'accent · visible · déjà en correction (A20)**
- Maquette : icône des outils (Pivoter, Détecter, Image entière, Gauche, Droite, Recadrer, Couleur, Supprimer) en `ink` (blanc en
  sombre, noir en clair), libellé en `ink-2` (`.tool .ic{color:var(--ink)}`, `.tool{color:var(--ink-2)}`).
- App (images du dépôt) : icône et libellé en couleur d'accent (bleu/indigo) ; sur la page d'un PDF, « Supprimer » seul en accent.
- Images : `CropScreenScreenshotTest/00_crop_light.png`, `ScanReviewScreenshotTest/00_review_light.png`,
  `DocumentEditorScreenshotTest/06_page_open_light.png`, `DocumentImportScreenshotTest/03_pdf_opened_dark.png`.
- Code : `DocumentPageViewer.kt` (`PageTool`, déjà modifié dans l'arbre de travail : `ink` et `inkSecondary`), `CropScreen.kt`.
- À revérifier après le commit de A20 : l'état « Couleur ouvert » (`accentSoft` + `onAccentSoft`) n'existe pas dans la maquette ; il est
  gardé par l'agent d'A20.

**MA2 · M3 B, M4 A, M6 B2, M9 1, M11 3 · bouton secondaire plein gris au lieu du contour de la maquette · visible · question**
- Maquette : `.btn.o`, un **contour** de 1 px `line-strong` sur fond transparent, texte `ink` : « Annuler » (M3), « Scanner encore »
  (M4), « Enregistrer » (M6), « Importer » (M9), « Réessayer » (M11 3, petit, 34 px). Le bouton plein (`.btn.f`) est l'accent.
- App : `ArdoiseButtonVariant.Secondary` = fond plein `surfaceHigh`, texte `ink`, sans contour (gris moyen en clair, gris foncé en
  sombre). Commons n'a pas de variante à contour (`Filled, Tonal, Secondary, Plain, Danger, DangerPlain`).
- Images : `CropScreenScreenshotTest/00_crop_light.png`, `ScanReviewScreenshotTest/00_review_light.png`,
  `DocumentExportScreenTest/00_export_light.png`, `DocumentEditorScreenshotTest/00_empty_light.png`,
  `OcrLanguagesScreenTest/02_failed_light.png`.
- Code : `CropScreen.kt`, `ScanReview.kt`, `DocumentExportScreen.kt`, `DocumentPagesUi.kt` (zone vide), `OcrLanguagesScreen.kt` ;
  `commons/…/ArdoiseButton.kt` pour une éventuelle variante `Outlined`.
- Question pour l'utilisateur : garder `Secondary` d'Ardoise (cohérent avec les autres apps) ou ajouter une variante à contour dans
  Commons pour suivre la maquette ?

**MA3 · M2 C · roue de la vignette en traitement en couleur d'accent, blanche dans la maquette · discret · ouvert**
- Maquette : `.ov` (voile `#0000008c`) avec `.spin` blanc (`border-top-color:#fff`) sur la vignette de la bande.
- App : voile noir à 45 %, roue `WorkIndicator` en accent (lavande/bleu). Le commentaire de `WorkIndicator` dit « blanche sur la bande
  de la caméra, design M2 C » mais `BandPage` ne passe pas `color`.
- Images : `CameraScreenScreenshotTest/00_detected_light.png`, `DocumentCameraTest/00_camera.png`.
- Code : `CameraScreen.kt` (`BandPage`, `WorkIndicator(Modifier.size(16.dp))` → `color = Color.White`) ; voile 0,45 contre 0,55
  (`#0000008c`).

**MA4 · M2 C · icône « Page détectée » en accent, blanche dans la maquette · discret · ouvert**
- Maquette : `.camhint` : texte et icône `check_circle` blancs sur `#000000a6`. App : l'icône est `colors.accent` (`Hint`).
- Code : `CameraScreen.kt` (`Hint`, `tint = ArdoiseTheme.colors.accent`).

**MA5 · M2 C · cadre de détection sans l'ombre autour de la page · discret · ouvert**
- Maquette : `.sheet.det::after` : contour 3 px menthe, remplissage 8 % et **voile `0 0 0 2000px #0000002e` autour** (la page ressort).
- App : contour 3 dp + remplissage 8 %, pas de voile autour (`AnalysisOverlay`).
- Images : `CameraScreenScreenshotTest/00_detected_light.png`.

**MA6 · M2 C · icône de la torche en contour, pleine dans la maquette · discret · question**
- Maquette : `flash_on` plein (`M7,2v11h3v9l7,-12h-4l4,-8z`). App : `ardoise_ic_flash_on` = Material Symbols Outlined FILL 0.
  Tous les autres glyphes de la maquette sont des Symbols outlined ; seule la torche est pleine. Probablement un défaut du dessin
  de la maquette ; à trancher.
- Code : `res/values/ardoise_icon_aliases.xml` (`flash_on`).

**MA7 · M2 C · bouton « Terminer · N » plus haut · discret · ouvert**
- Maquette : `.btn.f.s`, 34 px de haut, texte 13 px. App : `ArdoiseButton` Medium (40 dp visibles, ~42 sur l'image). La barre du bas
  est donc un peu plus haute que celle de la maquette.
- Code : `CameraScreen.kt` (`BottomBar`) ; Commons n'a pas de taille « petite ».

**MA8 · M3 B, M4 A · glyphes de rotation différents · discret · ouvert**
- Maquette : `rotate_ccw` / `rotate_cw` = « rotate_90_degrees_ccw/cw » (un losange et une flèche courbe). App : `rotate_left` /
  `rotate_right` (une flèche en cercle ouvert).
- Images : `CropScreenScreenshotTest/00_crop_light.png`, `ScanReviewScreenshotTest/00_review_light.png`.
- Code : `res/values/ardoise_icon_aliases.xml`, `PageTool` (`R.drawable.rotate_left`).

### Mise en page

**MA9 · M2 C · l'aperçu 4:3 ne couvre pas l'écran, fermer / torche / déclencheur ne sont pas dessus · visible · déjà en correction (A19)**
- Maquette : l'aperçu remplit toute la zone entre le haut et la bande des pages ; les trois boutons sont dessus
  (`.camtop`, `.shutter` à `bottom:16px`, hint à `bottom:104px`).
- App : aperçu 4:3 centré avec une bande noire au-dessus et en dessous ; fermer et torche sont sur la bande noire (leur voile
  `Black 35 %` ne se voit pas), le déclencheur est sous l'aperçu (le « Page détectée » est sur l'aperçu).
- Images : `CameraScreenScreenshotTest/00_detected_light.png`.
- Code : `CameraScreen.kt` (`PreviewArea`, `TopControls`).

**MA10 · M4 A, M5 D · fond de la scène de la page : `surface` au lieu de `well` · visible · ouvert**
- Maquette : `.stage{background:var(--well)}` : `#f2f2f5` en clair, `#111113` en sombre (comme le fond de l'écran). La page blanche se
  détache du fond.
- App : `background(colors.surface)` : blanc pur en clair (mesuré `255,255,255`), `#1b1b1f` en sombre. La barre et la rangée d'outils
  sont à `bg` (`242,242,245` / `17,17,19`) : la scène forme un bandeau plus clair, qui n'existe pas dans la maquette.
- Images : `ScanReviewScreenshotTest/00_review_light.png`, `01_review_dark.png`, `DocumentEditorScreenshotTest/06_page_open_light.png`.
- Code : `ScanReview.kt` (`Column(…background(colors.surface))`), `DocumentPageViewer.kt` (`HorizontalPager … background(colors.surface)`) ;
  la couleur de `ink.well` existe déjà (`documentInk`).

**MA11 · M4 A · « 2 / 3 » sans la pastille sombre · discret · ouvert**
- Maquette : `.cntp` : pastille `#000000a6`, texte blanc 12 px 600, arrondie, posée sur le haut de la page (`top:10px`).
- App : le texte « 2 / 3 » est sur le fond, au-dessus de la page, en `inkSecondary`.
- Code : `ScanReview.kt` (`Text(R.string.page_position…)`).

**MA12 · M4 A · tuile « + » pleine au lieu de pointillée · discret · ouvert**
- Maquette : `.addt` : 46 px de large, contour **pointillé** 1,5 px `line-strong`, fond transparent, icône `ink-2`, alignée avec les
  vignettes.
- App : `AddTile` : fond plein `ink.well`, contour plein de 1 dp.
- Images : `ScanReviewScreenshotTest/00_review_light.png`, `01_review_dark.png`.
- Code : `ScanReview.kt` (`AddTile`).

**MA13 · M4 A · vignette choisie et bande : contour collé, pas de filet · discret · ouvert**
- Maquette : `.thstrip .t.sel .pg{outline:2.5px solid accent;outline-offset:2px}` (un jour entre la vignette et le contour) et un
  filet `border-top:1px solid line` au-dessus de la bande.
- App : bordure de 2 dp collée à la vignette (`Modifier.border`), pas de filet.
- Code : `ScanReview.kt` (`BandPage`, `ReviewBand`).

**MA14 · M5 B · pages de la bande : coins arrondis et contour, ombre absente · discret · ouvert**
- Maquette : `.pg` : rayon 1 px, ombre `0 0 0 1px #0000001a, 0 1px 3px #0000001f`, pages de 210 px, écart 10 px.
- App : feuille aux coins de `radius.sm` avec un contour clair ; plus grande. Choix de rendu plus que défaut ; à garder si l'utilisateur
  préfère.
- Images : `DocumentEditorScreenshotTest/02_pages_light.png`.

**MA15 · M5 B, M9 · titre, étiquettes et barre du bas de l'éditeur de note · discret · question**
- Maquette : titre `.edt` 24 px **700** (gras) ; indication « Titre » en `ink-3` gras ; une seule étiquette « Maison » (pas de
  « + Label ») ; barre du bas : ajouter, **couleur** | annuler, rétablir.
- App : titre en graisse normale, puce « + Label » en pointillés, et un bouton **« Tт » (mise en forme du texte)** entre « ajouter » et
  « couleur » ; ce sont ceux de l'éditeur d'une note (`editNote` : même rendu). La maquette ne les montre pas non plus pour les notes.
- Images : `DocumentEditorScreenshotTest/02_pages_light.png`, `00_empty_light.png`, `ScreenshotTests/editNote/01_title_and_body.png`.
- Question : la mise en forme du texte (Tт) a-t-elle sa place dans un document (ce que la maquette ne montre pas), et le titre doit-il
  être gras comme dans la maquette ? (À régler pour les trois types ou seulement pour les documents.)

**MA16 · M5 E · feuille « Ajouter des pages » de la couleur de l'écran, pas `raised` · visible · question**
- Maquette : `.sheetm{background:var(--raised)}` : blanc (`#fff`) en clair, `#242429` en sombre, poignée, titre 17 px 600.
- App : la feuille de l'éditeur a la couleur de fond de l'éditeur (mesuré : `242,242,245` en clair, `17,17,19` en sombre), donc
  se fond avec la page assombrie en sombre. La feuille « Nouveau document » de l'onglet (M1) est, elle, blanche / `36,36,41` : les deux
  feuilles se ressemblent pas.
- Images : `DocumentEditorScreenshotTest/08_add_pages_light.png`, `09_add_pages_dark.png` contre `DocumentsTabTest/06_new_document_light.png`,
  `07_new_document_dark.png`.
- Code : `presentation/view/note/action/AddPagesBottomSheet.kt` (`ActionBottomSheet(actions, color)` : la couleur de la note). C'est la
  convention des feuilles de l'éditeur d'une note ; à trancher.

**MA17 · M6 B2, M1 · sélecteurs à segments : piste pleine au lieu d'un contour à séparateurs · discret · question**
- Maquette : `.seg3` / `.segm` : contour 1 px `line-strong`, séparateurs verticaux, segment choisi en `accent-soft` ; sans compteurs.
- App : `ArdoiseSegmentedControl` / sélecteur de la vue d'ensemble : piste pleine `surfaceHigh` sans contour, segment choisi en
  `accent-soft`, compteurs (« Notes 1 », « Documents 4 »). Le sélecteur Notes | Listes | Documents est celui d'avant le chantier
  (`overview_tabs.xml`) ; sa mise en forme n'a pas été changée.
- Images : `DocumentExportScreenTest/00_export_light.png`, `DocumentsTabTest/00_documents_light.png`.
- Code : `commons/…/ArdoiseSegmentedControl`, `overview_tabs.xml`.

**MA18 · M7 A · groupes en cartes arrondies, pas en lignes à plat · discret · question**
- Maquette : les lignes de langue sont à plat sur le fond, séparées par rien (`.row`), titres de groupe en capitales ; icônes
  (téléchargement, ⋮) en `ink-2`.
- App : chaque groupe est dans une carte arrondie (`surface`) avec filets entre les lignes ; icônes de téléchargement, ⋮ et croix en
  `ink` (noir). La maquette rend aussi les coches en gris (le `color:var(--accent)` du script est écrasé par `.row .ic`), l'app en
  accent : intention de la maquette respectée.
- Images : `OcrLanguagesScreenTest/00_languages_light.png`, `05_screen_in_the_app.png`.
- Code : `OcrLanguagesScreen.kt`. Même forme de carte que l'écran « Appareils » : parti pris d'Ardoise, à confirmer.

**MA19 · M7 A, M10 B · barre de progression avec le point d'arrêt de Material · discret · ouvert**
- Maquette : `.prog` : 4 px, rayon, accent sur `high`, sans point.
- App : `LinearProgressIndicator` de Material 3 avec son « stop indicator » (un point à l'extrémité de la piste), en M7 (« 2,5 Mo sur
  5,5 Mo ») et en M10 (« Texte : 1 page sur 3 »).
- Images : `OcrLanguagesScreenTest/00_languages_light.png`, `TextReadingScreenshotTest/00_reading_light.png`.
- Code : `ArdoiseProgressIndicator` de Commons, utilisé par `OcrLanguagesScreen.kt` et `DocumentPagesUi.kt` (`TextReadingLine`).

**MA20 · M11 3 · le message en bas porte une croix de fermeture · discret · ouvert**
- Maquette : `.snack` : message à gauche, « Réessayer » en accent (`--cam`) à droite, sans croix. App : `ArdoiseSnackbarHost` avec
  « Try again » puis une croix « fermer ».
- Images : `OcrLanguagesScreenTest/02_failed_light.png`, `03_failed_dark.png`.
- Code : `OcrLanguagesFragment.kt` (`withDismissAction = true`).

**MA21 · M11 4 et 5 · refus de synchronisation « mettez à jour » : une ligne de texte au lieu de la carte et du bandeau `warning` · visible · ouvert**
- Maquette : la carte de l'appareil montre « Synchronisation arrêtée » en couleur `warning` ; dessous, un **bandeau `warning`**
  (`warning-soft` / `on-warning-soft`, icône `warning`, titre en gras) « Mettez à jour Notes sur ce téléphone » ou « … sur le PC », la
  phrase sur la version, et « Rien n'est perdu : la synchronisation reprendra après la mise à jour. ».
- App : la ligne de l'appareil appairé affiche seulement `statusText` : « Update Notes on this device to synchronise » /
  « … on the other device… », en texte secondaire, sans couleur `warning`, sans bandeau, sans « Rien n'est perdu ». Il n'y a pas
  de bandeau dans `fragment_devices.xml` ni d'image de cet état.
- Images : aucune (`DevicesScreenTest` ne couvre pas l'état de refus) ; code : `DevicesFragment.kt` (`statusText`, `renderPaired`),
  `DevicesViewModel.kt` (`Refusal.VERSION`), chaînes `sync_update_this_device`, `sync_update_other_device`.
- Vérifier avec le PC (`21d-ecarts-pc.md`) : même état, même bandeau.

**MA22 · M11 1 · notes masquées : pas de cadenas dans la barre du haut · discret · question**
- Maquette : barre « Notes masquées » : retour, **recherche**, **cadenas** (verrouiller). App (image des tests) : retour et recherche ;
  le cadenas manque sur l'image (peut-être absent seulement parce que le verrou de l'app n'est pas actif dans le test). Le segment
  Documents, la carte et le bouton « Nouveau document » sont conformes.
- Images : `DocumentsTabTest/02_hidden_light.png`, `ScreenshotTests/hiddenNotes/00_notes.png`.
- À vérifier sur le téléphone avec le verrou de l'app activé.

### Conforme à une décision (notés, non à corriger)

**MA23 · M1 · pastille du nombre de pages plus légère que la maquette · visible en clair · conforme à une décision (08, choix 3)**
- Maquette : `.cnt` `#000000a3` (64 %). App : voile Ardoise `#52000000` (32 %), peu lisible sur une page blanche en clair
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

1. **Boutons secondaires (MA2)** : garder la variante `Secondary` d'Ardoise (pleine, grise) ou ajouter une variante à contour dans
   Commons pour suivre la maquette (Annuler, Scanner encore, Enregistrer, Importer, Réessayer) ?
2. **Pastille du nombre de pages (MA23)** : plus sombre (`#000000a3`, comme la maquette) ou la garder légère comme les images de notes ?
3. **Éditeur (MA15)** : le titre en gras et sans « + Label », et la barre du bas sans « Tт », comme la maquette, ou garder l'éditeur
   des notes tel quel pour les documents ?
4. **Feuille « Ajouter des pages » (MA16)** et **sélecteurs à segments (MA17)** : suivre la maquette (feuille `raised`, segments à contour)
   ou garder les composants d'Ardoise tels quels ?
5. **Torche (MA6)** : icône pleine (comme la maquette) ou contour comme les autres icônes ?
