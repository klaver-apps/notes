# 21d Écarts à la maquette (pc)

> Rempli par l'agent de comparaison de [21d](21d-conformite-maquette.md) (`sonnet` / `high`, 2026-12-03). Statuts : ouvert, corrigé (commit),
> vérifié, conforme à une décision, question. Aucun code ni aucune image modifiés.

**Clôture (2026-12-10)** : les cinq `question` (MP16, MP18 à MP21) ont reçu la réponse de l'utilisateur (Q9 à Q13 de la validation du
2026-12-06, voir [21e](21e-corrections-choix.md)) : MP16 corrigé par 21e (C4), les quatre autres « conforme à une décision » (on garde
l'app d'aujourd'hui). Les en-têtes portent leur statut final ; le texte des tours garde l'état de leur date.

**Méthode.** Maquette (`design/maquette.html`) rendue par chromium headless, clair et sombre, fenêtre de 1280 px (1 px de la
maquette = 1 dp de l'app ; la maquette a une barre de titre de 32 px et une fenêtre de 760 px de haut, l'app des images Roborazzi est de
1280 × 680 dp sans barre de titre). Rendus de la maquette : `$SP/mq/<clair|sombre>-p<N>-v<variante>-f<cadre>.png` avec
`SP=<scratchpad>` ; assemblages côte à
côte (maquette à gauche, app à droite) dans `$SP/cmp/`. App : images Roborazzi de `desktop/src/screenshots/` (aucune capture de
l'app lancée n'a été nécessaire), lues avec le code ; couleurs relevées au pixel. « Valeur » ci-dessous = relevé sur le rendu.

## Écarts

Classés par gravité décroissante (visible, puis discret).

### MP1 · P2 É (aussi P6 É) · visible · vérifié (corrigé 4c612bd1) : le menu ⋮ a disparu de la barre du mode édition dans la fenêtre par défaut

- **Maquette** : barre du mode édition = annuler, rétablir | 4 outils + corbeille | « Ajouter des pages… », « Terminé », **⋮** (P2, P6).
- **App** : à 1280 dp avec le menu et la colonne, l'éditeur ne fait que 628 dp ; les boutons (40 dp), les deux séparateurs et
  « Ajouter des pages… » ne tiennent plus et **le ⋮ n'est plus du tout dessiné** (aucun pixel après « Terminé », qui finit à x = 1264).
  Constaté dans les trois images du mode édition ; dans la fenêtre étroite de 780 dp (`narrow_edit`) le ⋮ est là. Conséquence : en
  édition, exporter, archiver, masquer, corbeille restent inaccessibles tant qu'on n'a pas cliqué « Terminé ».
- **Images** : `desktop/src/screenshots/DocumentViewer_edit_tools_light.png`, `…_edit_light.png`, `…_edit_dark.png` ;
  maquette `$SP/mq/light-p2-v1-f0.png` ; assemblage `$SP/cmp/p2e-bar.png`, `$SP/cmp/edit-right.png`.
- **Code** : `DocumentViewer.kt` : `EditBar` / `PageTools` (`ArdoiseToolbar`), tailles ci-dessous (MP12).
- **Correction** : P1 de 21c (`4c612bd1`, `DocumentViewerScreenTest.theMenuIsInTheBarOfTheEditionMode…`). Vérifié par le tour de
  correction 2 de 21c sur `DocumentViewer_edit_tools_light.png` : outils, « Ajouter des pages… », « Terminé », ⋮ entier.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_edit_tools_light` (⋮ à x = 1252, entier) et `_narrow_edit_light` ; `DocumentViewerScreenTest` (9) vert.

### MP2 · P2 É, P3 A · visible · vérifié (corrigé eb43685e) : couleur des boutons texte de la barre (« Ajouter des pages… », « Annuler »)

- **Maquette** : `.dbtn.t` (transparent), texte et icône en **encre** (`--ink` = `#111114` en clair, blanc cassé en sombre) :
  « + Ajouter des pages… » (P2 É, P6 É, P7 PDF) et « Annuler » (P3 A). Seul « Terminé » / « Appliquer » est en accent.
- **App** : variante `Plain` du design commun = **accent** (`#007a55` en clair, menthe en sombre) : « + Ajouter des pages… » vert, « Annuler » vert.
  Avec « Terminé » plein à côté, la barre a trois éléments verts au lieu d'un.
- **Images** : `DocumentViewer_edit_tools_light.png`, `…_edit_dark.png`, `…_rework_light.png` (« Annuler ») ; maquette
  `$SP/mq/light-p2-v1-f0.png`, `…-p3-v0-f0.png` ; `$SP/cmp/p2e-bar.png`.
- **Code** : `DocumentViewer.kt` `EditBar` (`ArdoiseButtonVariant.Plain`), `PageReworkView.kt` (barre « Annuler »).
- **Correction** : A20 de 21b (`eb43685e`, `InkText`, `DocumentButtonColorsTest`), fait après la comparaison. Vérifié par le tour
  de correction 2 de 21c sur `DocumentViewer_edit_tools_light.png` et `DocumentViewer_rework_light.png` : textes en encre.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_edit_tools_light/_dark` et `_rework_light` : « Ajouter des pages… », « Annuler » en encre, seul « Terminé » / « Appliquer » en accent ; `DocumentButtonColorsTest` (2) vert.

### MP3 · P5 B · visible · vérifié (corrigé c4fd0d64) : boutons du dialogue « Exporter en PDF »

- **Maquette** : à gauche « Ouvrir avec l'app par défaut » en bouton texte **encre avec l'icône `open_in_new`** ; à droite « Annuler » texte
  encre, puis **« Exporter… » bouton plein accent** (`#007a55`, texte blanc ; menthe en sombre).
- **App** : les trois sont du texte accent (`#007a55`), sans icône, sans bouton plein (règle de `ArdoiseDialog`, déjà notée « Écarts » de 18).
- **Autres différences du même dialogue** :
  - le nom du fichier est un texte simple sous l'étiquette « NOM DU FICHIER » en capitales, alors que la maquette a un **champ à bord**
    (1 px `line-strong`, rayon 12, étiquette flottante « Nom du fichier ») ;
  - sélecteur de qualité **rempli en gris** (`#e8e8ed`, choisi `#d3f3e6`) au lieu du sélecteur **à bord** de la maquette (fond blanc,
    filets verticaux, choisi `#d3f3e6`) ;
  - largeur 560 dp au lieu de 520, titre 22 sp (maquette 19 px), deux phrases séparées au lieu d'une.
- **Images** : `DocumentViewer_export_light.png`, `…_export_dark.png` ; maquette `$SP/mq/light-p5-v1-f0.png`, `dark-p5-v1-f0.png`.
- **Code** : `DocumentExportDialog.kt` (`ArdoiseDialog`, `ArdoiseSectionCaption`, `Text` du nom, `ArdoiseSegmentedControl`).
- **Correction** (tour de correction 2 de 21c) : « Exporter… » plein, « Annuler » et « Ouvrir avec l'app par défaut » (icône
  `open_in_new`) en encre, petits boutons (`ArdoiseDialog(confirmFilled = true, neutralIcon)`) ; nom du fichier dans un champ à
  bord en lecture seule (`ArdoiseTextField(readOnly = true)`) ; dialogue de 520 dp. Gardé : le libellé au-dessus du champ (règle
  du design commun : jamais flottant), le titre en `title` (celui de tous les dialogues), les deux phrases, le style du sélecteur
  (décision, plus bas). Test : `DocumentMockupTest.theExportDialogHasTheButtonsAndTheFieldOfTheDesign`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_export_light` face à `light-p5-v1-f0` : « Exporter… » plein, « Annuler » et « Ouvrir avec l'app par défaut » (icône) en encre, champ à bord, dialogue de 520 dp ; `DocumentMockupTest` vert. Le libellé « Nom du fichier » au-dessus du champ et le sélecteur rempli gris restent des décisions.

### MP4 · P1 (grille) · visible · vérifié (corrigé 2232b433) : badge du nombre de pages presque transparent en thème clair

- **Maquette** : `.cnt` = noir à 64 % (`#000000a3`), texte blanc, rayon 6 : sur la page, `#5b5b5a`, lisible, dans les deux thèmes.
- **App** : le badge est dessiné avec `ArdoiseTheme.colors.scrim` (le voile des dialogues, opacité 0,32) : en **clair** `#adadad` sur une
  page blanche, avec un chiffre blanc à peine lisible ; en sombre 0,65, `#595959` (conforme). Même cause sur la grille, la recherche et les
  notes masquées.
- **Images** : `Documents_grid_light.png` (badges « 4 » et « 2 »), `Documents_search_light.png`, `Documents_hidden_light.png` ; comparer
  `Documents_grid_dark.png` ; maquette `$SP/mq/light-p1-v0-f0.png`.
- **Code** : `NoteCard.kt` `PageCountBadge` (`scrim`).
- **Correction** : le `scrim` du thème sombre dans les deux thèmes (`ardoisePalette(dark = true)`), `#595959` sur une page
  blanche. Test : `DocumentCardsMockupTest.theNumberOfPagesIsOnADarkBadge`. Android garde le voile léger (MA23, décision de 08
  à reposer à l'utilisateur) : les deux apps diffèrent tant qu'il n'a pas répondu.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `Documents_grid_light` et `grid_dark`, fenêtre réelle `grid-light` : badge sombre `#595959` sur la page, chiffre blanc lisible dans les deux thèmes ; `DocumentCardsMockupTest` (4) vert.

### MP5 · P1 (grille), P2 É (bande) · visible · vérifié (corrigé 2232b433, c4fd0d64) : badge « PDF » en thème sombre

- **Maquette** : fond rouge `#b3261e` et texte blanc, **dans les deux thèmes** (`.pdfb`, `.ptag`).
- **App** : `danger` / `onDanger` : clair `#c0261d` + blanc (écart négligeable) ; **sombre `#ff8a80` (saumon) + texte sombre**, sur la
  carte, sur les lignes de la liste et sur les miniatures de la bande.
- **Images** : `Documents_grid_dark.png`, `Documents_list_dark.png`, `DocumentViewer_edit_dark.png` ; maquette `$SP/mq/dark-p1-v0-f0.png`.
- **Code** : `NoteCard.kt` `PdfBadge` ; étiquette de `StripPage` dans `DocumentViewer.kt`.
- **Correction** : `danger` / `onDanger` du thème clair dans les deux thèmes (`ardoisePalette(dark = false)`), la page étant
  toujours claire : carte (`2232b433`) et bande (`c4fd0d64`). Tests : `DocumentCardsMockupTest.thePdfBadgeOfTheCardIsRedInTheDarkTheme`,
  `DocumentMockupTest.thePdfTagOfTheStripIsRedInTheDarkTheme`. Android a le même saumon en sombre (`pdf_badge`, `colorError`),
  non relevé par la comparaison d'Android.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : « PDF » rouge sur la carte (`Documents_grid_dark`), la ligne (grise, MP6) et la bande (`DocumentViewer_edit_dark`) ; fenêtre réelle `contrat-dark`.

### MP6 · P1 (liste C) · visible · vérifié (corrigé 2232b433) : « PDF » de la ligne est un badge rouge plein

- **Maquette** : à droite de la ligne, « 12 pages » puis une **puce grise** (`.pill`/`--hover`, texte `ink-2`) « PDF » ; le rouge n'est que
  sur la carte de la grille.
- **App** : la ligne réutilise le badge rouge de la carte (`#c0261d`, texte blanc gras ; saumon en sombre). La ligne a aussi le titre à
  15 sp (maquette 14,5 px), le texte à 14 sp en encre (maquette 12,5 px en `ink-2`) : plus lourde que la maquette.
- **Images** : `Documents_list_light.png`, `…_list_dark.png` ; maquette `$SP/mq/light-p1-v0-f1.png` ; `$SP/cmp/p1-list-right.png`,
  `$SP/cmp/p1-list-left.png`.
- **Code** : `NoteCard.kt` (ligne C : `if (note.hasPdf) PdfBadge()`).
- **Correction** : « PDF » en étiquette grise (`ArdoiseTag`, comme les étiquettes de la ligne), titre en `label` (15 sp), texte à la
  taille des cartes moins 4 (12 sp) en encre à 72 %. Test : `DocumentCardsMockupTest.theRowSaysPdfInAGreyTagUnderASmallText`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `Documents_list_light/dark` et fenêtre réelle `list-light/dark` : « PDF » en étiquette grise à droite sous « 4 pages », titre et texte plus petits que la carte.

### MP7 · P2 L · visible · vérifié (corrigé c4fd0d64) : pas de numéro de page sous chaque page en lecture

- **Maquette** : chaque page de la visionneuse porte son numéro (« 1 », « 2 »…) centré en bas, dans la page (`.pn`).
- **App** : aucun numéro (le numéro n'est qu'une description d'accessibilité) ; seule la bande du mode édition a des numéros.
- **Images** : `DocumentViewer_read_light.png`, `DocumentViewer_narrow_light.png` ; maquette `$SP/mq/light-p2-v0-f0.png`, `light-p6-v0-f0.png`.
- **Code** : `DocumentViewer.kt` `Reader` / `PageImage`.
- **Correction** : le numéro en bas de chaque page du lecteur, centré, gris sur le papier (`inkTertiary` du thème clair), à 7 % de
  la largeur de la page (`.pg .pn`). Test : `DocumentMockupTest.eachPageShowsItsNumberAtItsBottom`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_read_light/dark`, fenêtre réelle `bail-light` et `contrat-dark` : numéro centré en bas de chaque page, gris du papier (relevé `#8a8a94` contre `#838386` dans la maquette).
- **Retiré** à la demande de l'utilisateur (P14 de 21c, 2026-12-05 : « ne pas mettre le numéro de page sur la page, il est déjà
  affiché ») : plus de numéro sur les pages ; test `DocumentMockupTest.noNumberIsDrawnOnThePages` à la place.

### MP8 · P2 L, P6 L, P7 · visible · vérifié (corrigé c4fd0d64) : « Texte reconnu des pages » n'est pas collé en bas du panneau

- **Maquette** : la ligne est **au pied du panneau** (`margin-top:auto`), sous un filet, quelle que soit la longueur du texte.
- **App** : la ligne suit immédiatement le texte du document (y = 312 sur un texte vide) ; le panneau reste vide dessous.
- **Images** : `DocumentViewer_read_light.png`, `…_empty_light.png`, `…_narrow_light.png` ; maquette `$SP/mq/light-p2-v0-f0.png` (ligne à y = 735).
- **Code** : `DocumentViewer.kt` `NotePanel` (`Column` + `RecognizedText`, pas de `weight(1f)` avant).
- **Correction** : la colonne du panneau est au moins aussi haute que lui, un espace extensible avant le filet. Test :
  `DocumentMockupTest.theRecognizedTextIsAtTheFootOfThePanel`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : fenêtre réelle `bail-light` : « Texte reconnu des pages » au pied du panneau sous un filet, texte du document vide ou non.

### MP9 · P2 É · visible · vérifié (corrigé c4fd0d64) : ligne « N pages · modifié… » à droite au lieu de suivre les étiquettes

- **Maquette** : sous le titre, une ligne : puces (« Maison », « + Étiquette ») **puis, juste après, « 4 pages · modifié aujourd'hui à
  09:12 »** (12,5 px, `ink-2`), à gauche.
- **App** : la phrase est **calée à droite** de la fenêtre (x = 1259), loin des étiquettes ; « Modifié » prend une majuscule après la
  puce (« 4 pages · Modifié le 2 nov. 2026 »).
- **Images** : `DocumentViewer_edit_tools_light.png` ; maquette `$SP/mq/light-p2-v1-f0.png` ; `$SP/cmp/p2e-bar.png`.
- **Code** : `DocumentViewer.kt` `EditBody` (le `Row` des étiquettes : le `Box` de `DocumentLabels` prend toute la largeur) ; `datesAndPages`.
- **Correction** : la ligne suit les étiquettes, sur leur ligne (`LabelTags(trailing)`), « modifié » en minuscule après le point
  (aussi dans le panneau de lecture). Test : `DocumentMockupTest.theDatesFollowTheLabelsInTheEditionMode`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_edit_tools_light` : « 2 pages · modifié à 07:00 » à droite de « + Libellé », en minuscule.

### MP10 · P2 É · visible · vérifié (corrigé c4fd0d64) : zone de texte du bas trop haute, sans chevron de repli, soulignement des onglets coupé

- **Maquette** : zone d'environ **84 px** (onglets « Texte du document » / « Texte reconnu · page N », 2 lignes de texte) ; **chevron
  `keyboard_arrow_down` à droite** de la ligne des onglets ; soulignement **droit de 2 px** sous l'onglet choisi.
- **App** : hauteur **fixe de 168 dp** (`TEXT_ZONE_HEIGHT`), : la scène de la page n'a que 333 dp de haut (maquette 468 px, dans une fenêtre
  plus haute de 48 px) ; **pas de chevron** (la zone ne se replie pas) ; le soulignement accent est dessiné derrière un
  `clip(small)` : ses bouts sont **arrondis et rognés** (visible en zoomant sur les deux onglets).
- **Images** : `DocumentViewer_edit_tools_light.png`, `…_edit_recognized_light.png` ; maquette `$SP/mq/light-p2-v1-f0.png` ; `$SP/cmp/p2e-text.png`.
- **Code** : `DocumentViewer.kt` `TextZone` (`TEXT_ZONE_HEIGHT`), `TextTab` (`.clip(...)` avant `.drawBehind`).
- **Correction** : zone de 92 dp (onglets et deux lignes en `subtext`), chevron à droite des onglets qui la replie (« Masquer le
  texte ») et la déplie (« Afficher le texte », ou un onglet touché), soulignement dessiné hors du clip arrondi. Test :
  `DocumentMockupTest.theZoneOfTextIsLowFoldsAndItsTabIsUnderlinedStraight`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_edit_tools_light`, `_edit_dark`, `_narrow_edit_light` : zone basse de 92 dp, chevron à droite, soulignement droit sous l'onglet choisi.

### MP11 · P7 (document vide) · visible · vérifié (corrigé c4fd0d64) : le document vide a la disposition de la lecture

- **Maquette** : document vide = **sans panneau de droite** : sous la barre, titre « Titre » en grisé, ligne « + Étiquette · 0 page », puis
  la zone en pointillés (316 × 214 px, icône `upload`, « Aucune page », « Glissez ici des images ou des PDF, ou », bouton plein
  « Importer… ») **centrée dans tout l'onglet**, la phrase sur la synchro dessous. Barre : annuler, rétablir | épingler, rappel, couleur |
  ouvrir avec, ⋮.
- **App** : la zone (244 × 254, texte coupé en deux lignes) est calée dans le lecteur de gauche (306 px de large) et **le panneau de la
  note (320 px) reste à droite** avec le titre, « + Libellé », « Texte » et « Texte reconnu des pages ». Pas d'icône « ouvrir avec »
  (sensé sans page, mais c'est un écart).
- **Images** : `DocumentViewer_empty_light.png` ; maquette `$SP/mq/light-p7-v0-f0.png`.
- **Code** : `DocumentViewer.kt` `ReadBody` / `EmptyPages`.
- **Correction** : sans page, pas de panneau ; sous la barre, titre, étiquettes et « 0 page », puis la zone au milieu de tout
  l'onglet, la phrase sur la synchro centrée. Le texte du document n'est montré que s'il en a un (jamais caché). Pas d'icône
  « ouvrir avec » sans page (rien à ouvrir) : gardé. Test : `DocumentMockupTest.anEmptyDocumentHasNoPanelAndItsZoneInTheMiddleOfTheTab`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_empty_light` et fenêtre réelle `vide-dark` : pas de panneau, titre, « + Libellé · 0 pages », zone en pointillés au milieu de l'onglet, phrase de synchro dessous, pas d'icône « ouvrir avec ».

### MP12 · P2 É, P3 A · discret · vérifié (corrigé c4fd0d64) : icônes de pivotement et tailles des contrôles de la barre

- **Icônes** : la maquette utilise `rotate_ccw` / `rotate_cw` (carré tourné avec flèche, 90°) pour la barre, le menu du clic droit et les
  boutons « Gauche » / « Droite » de P3 ; l'app a `RotateLeft` / `RotateRight` (flèche circulaire).
- **Tailles** : boutons d'icône 34 px dans la maquette, **40 dp** dans l'app ; « Terminé » et « Ajouter des pages… » 32 px (13 px de
  texte) contre **40 dp** (14 sp) ; un **second séparateur** après la corbeille dans l'app, absent de la maquette (`vsep` une seule fois,
  après annuler / rétablir). « Importer… » de la colonne : 36 px contre 40 dp. Zoom : 32 px contre 36 dp, avec de vraies icônes `−` `+` épaisses
  au lieu des signes fins de la maquette.
- **Images** : `DocumentViewer_edit_tools_light.png`, `…_read_light.png`, `…_rework_light.png` ; `$SP/cmp/p2e-bar.png`, `$SP/cmp/p2-fab.png`.
- **Code** : `NotesIcons.RotateLeft/RotateRight` (`PageTools`, `StripMenu`, `PageReworkView`), `ArdoiseButton(compact = true)`,
  `ZoomControl`, `ArdoiseToolbarSeparator()` final de `PageTools`.
- **Correction** (tour de correction 2 de 21c) : zoom de 32 dp de haut (boutons de 28, `.zoom .dib`), test
  `DocumentMockupTest.theZoomIsAsLowAsTheDesign`. Le reste : les icônes de pivotement suivent les alias d'Android
  (`rotate_left` / `rotate_right` → `rotate_90_degrees_ccw` / `cw`), changés pour MA8 par le tour de correction d'Android (alias pas encore committé à la fin de ce tour ; icônes de Commons `d5c30fab8`) ; les images du mode édition et du retravail de `c4fd0d64` les montrent déjà :
  `NotesIcons.RotateLeft/RotateRight` du PC les prennent par le générateur, sans code du PC ; les boutons d'icône font
  `controlSm` (32 dp, le jeton du design commun ; la maquette dit 34, la comparaison lisait 40) ; « Terminé », « Ajouter des pages… » et
  le second séparateur : P1 de 21c (`4c612bd1`) ; « Importer… » de la colonne (40 dp) est le bouton de colonne de tous les
  écrans (« Nouvelle note »), hors des documents : gardé ; `−` et `+` du zoom sont les icônes du design commun : gardés.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_edit_tools_light` et `_rework_light` : icônes de pivotement en carré tourné (alias d'Android pas encore committé : les images le montrent déjà, `verifyRoborazziJvm` vert), zoom de 32 dp ; boutons de la barre en 32 dp. Reste un seul écart de taille, nouveau : MP23 (barre du retravail).

### MP13 · P3 A · visible · vérifié (corrigé c4fd0d64) : panneau « Retravailler la page » (étiquettes, boutons, fond)

- **Maquette** : titres de section **en capitales** (`.cap`, 11,5 px, gras, espacés : « CADRE », « ROTATION », « COULEUR », « RÉSULTAT ») ;
  « Détecter » et « Image entière » **côte à côte**, boutons **à bord** de 32 px (transparents, texte encre) ; « Gauche » et « Droite » de même ;
  scène de la photo `#1d1d21`.
- **App** : titres « Cadre », « Rotation »… en casse normale, 12 sp, gris ; boutons **pleins gris** (`#e8e8ed`) de 40 dp qui passent
  **l'un sous l'autre** (« Détecter » puis « Image entière ») ; scène `#111113`. Poignées (cercle blanc à anneau menthe) conformes.
  Les poignées du milieu des bords sont une décision (19, choix 1).
- **Images** : `DocumentViewer_rework_light.png`, `…_rework_dark.png`, `…_rework_loupe_light.png` ; maquette `$SP/mq/light-p3-v0-f0.png`
  ; `$SP/cmp/p3-panel.png`, `$SP/cmp/p3-handle.png`.
- **Code** : `PageReworkView.kt` (panneau : sections, boutons `ArdoiseButton` tonaux ; fond de la scène).
- **Correction** : titres en légendes de section en capitales (`ArdoiseSectionCaption`), petits boutons de 32 dp
  (`ArdoiseButtonSize.Small`), « Détecter » et « Image entière » côte à côte, scène sur la `surface` du thème sombre
  (`#1b1b1f`). Les boutons restent pleins gris (`secondary`) : le contour est Q5 de 21b (MA2), pas fait ici. Test :
  `DocumentMockupTest.theReworkPanelHasCapitalsSmallButtonsSideBySideAndItsStage`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_rework_light/dark` : légendes en capitales, « Détecter » / « Image entière » et « Gauche » / « Droite » côte à côte, scène sombre. Les boutons restent pleins gris (contour : question MA2 d'Android, pas du PC). Barre du haut : voir MP23.

### MP14 · P2 L, P2 É · discret · vérifié (corrigé c4fd0d64) : coins et ombre des pages, miniatures de la bande

- **Maquette** : pages et miniatures à **coins carrés** (rayon 1 px), filet de 1 px ; miniatures de **76 px** (bande de 104 px, marges de
  14) ; sélection : contour accent de 2,5 px **décalé de 3 px** de la page ; en-tête de groupe « PDF » / « SCANNÉES » en capitales grasses
  10,5 px, icône 13 px.
- **App** : pages en lecture, scène et miniatures à **coins arrondis (~10 px) avec ombre** (`ArdoiseShapes.extraSmall`, élévation 2 dp) ;
  miniatures de **64 dp** (`THUMB_WIDTH`) ; contour de sélection de 2 dp collé à la miniature, arrondi ; en-tête « PDF » en texte normal
  (pas en capitales grasses) avec une icône plus grande.
- **Images** : `DocumentViewer_read_light.png`, `…_edit_tools_light.png`, `…_edit_recognized_light.png` ; `$SP/cmp/p2e-strip.png`,
  `$SP/cmp/p2-pagecorner.png`.
- **Code** : `DocumentViewer.kt` `PageImage`, `StripPage`, `StripGroupHeader`, `THUMB_WIDTH`.
- **Correction** : pages à coins carrés (lecteur, scène, miniatures ; ombre gardée), miniatures de 76 dp, la choisie entourée d'un
  trait d'accent de 2,5 dp à 3 dp d'elle, en-têtes « PDF » / « SCANNÉES » en légendes de section (icône de 16 dp, le jeton
  `iconXs`). Tests : `DocumentMockupTest.thePagesHaveSquareCorners`, `theThumbnailsAre76WideUnderCapitalCaptions`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_edit_tools_light` et `_edit_dark` : pages à coins carrés, miniatures de 76 dp, choisie entourée d'un trait d'accent décalé, en-tête « PDF » et étiquettes rouges de la bande.

### MP15 · P7 PDF · discret · vérifié (corrigé c4fd0d64) : ligne de détail d'un document contenant un PDF

- **Maquette** : « 13 pages · contrat-assurance.pdf (12 pages) et 1 page scannée » sous le titre, en mode édition.
- **App** : « 4 pages · Modifié le 2 nov. 2026 » : le nom du PDF et la répartition n'apparaissent nulle part dans la visionneuse.
- **Images** : `DocumentViewer_edit_light.png` ; maquette `$SP/mq/light-p7-v1-f0.png`.
- **Code** : `DocumentViewer.kt` `datesAndPages`.
- **Correction** : en mode édition, un document qui contient un PDF a « 4 pages · contrat-assurance.pdf (3 pages) et 1 page
  scannée » (`pagesLine`, chaînes `desktop_pdf_pages`, `desktop_scanned_pages_count`, `desktop_and`) ; sans PDF, « N pages ·
  modifié … ». Test : `DocumentMockupTest.theLineOfADocumentWithAPdfNamesItAndCountsTheScannedPages`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `DocumentViewer_edit_dark` : « 4 pages · contrat-assurance.pdf (3 pages) et 1 page scannée ».

### MP16 · P7 appareils · visible · corrigé (Q9 : bandeau et état « À mettre à jour », C4 de 21e) : refus « mettez à jour » (écran Appareils et menu)

- **Maquette** : sur la carte de l'appareil, « Synchronisation arrêtée » en `warning` ; un **bandeau `warning-soft`** avec icône d'alerte,
  « **Mettez à jour Notes sur le Pixel 7** » en gras, puis « Le téléphone utilise une version plus ancienne… Rien n'est perdu : la
  synchronisation reprendra après la mise à jour. » ; dans le menu, l'état de l'appareil devient « **À mettre à jour** » (en `warning`).
- **App** (code ; pas d'image Roborazzi de cet état) : une seule ligne d'état « Mets Notes à jour sur l'autre appareil pour synchroniser » (ou
  « …sur cet appareil… »), pas de bandeau, pas de « Synchronisation arrêtée » ; dans le menu l'état est **« À vérifier »**, sans la couleur
  `warning`. Les messages existants ont été repris tels quels en 06 (choix 6), le bandeau et l'état du menu de la maquette n'ont pas été faits.
- **Images** : aucune de l'app ; maquette `$SP/mq/light-p7-v4-f0.png`.
- **Code** : `desktop/…/sync/DevicesScreen.kt` (`deviceStatusParts`, `SyncProblem.UPDATE_*`), `NavigationMenu.kt` (`desktop_sync_status_check`).

### MP17 · P2 L · discret · conforme à une décision : libellé de la recherche de la colonne

- **Maquette / design.md** : « Rechercher dans les documents ». **App** : « Rechercher dans vos documents » (chaîne `search_documents` d'Android,
  reprise ; 17 n'en parle pas).
- **Images** : `Documents_grid_light.png` ; maquette `$SP/mq/light-p1-v0-f0.png`. **Code** : `search_documents` (`values-fr/strings.xml`).
- **Décision** (tour de correction 2 de 21c) : le PC prend la chaîne d'Android, et Android l'a choisie en 08 (choix 4, « comme
  … vos listes », noté MA24 « conforme à une décision »). Une chaîne propre au PC ferait différer les deux apps.

### MP18 · P2 (épinglé), P2 L · discret · conforme à une décision (Q10 : icône « Désépingler » gardée) : état « épinglé » du bouton de la barre

- **Maquette** : document épinglé = icône `keep_fill` (épingle pleine) dans une **pastille `accent-soft`**. **App** : bascule vers l'icône
  `Unpin` (comme l'éditeur des notes du PC), pas de pastille. Question : la convention de l'éditeur des notes prime-t-elle ? Non
  visible sur les images (aucun document épinglé).
- **Code** : `DocumentViewer.kt` `ReadBar` (`NotesIcons.Unpin / Pin`) ; `NoteEditor.kt:1232`.

### MP19 · P6 · discret · conforme à une décision (Q11 : menu replié actuel gardé) : menu replié (60 px) quand un onglet est ouvert

- **Maquette** : menu replié avec **l'entrée Documents surlignée** (accent-soft) et le pied « Pixel 7 », sans étiquettes ni bouton de colonne.
- **App** (menu replié préexistant, partagé avec les notes) : un **premier bouton « colonne » surligné avec le badge « 1 »**, **aucune entrée
  surlignée** quand l'éditeur est montré, les icônes des étiquettes et le crayon d'édition des étiquettes listés. P6 B (colonne seule en
  fenêtre étroite, sans onglet) : pas d'image, non vu.
- **Images** : `DocumentViewer_narrow_light.png`, `…_narrow_edit_light.png`, `Main_narrow_tabs_light.png` ; maquette
  `$SP/mq/light-p6-v0-f0.png`, `light-p6-v1-f0.png`.
- **Code** : `NavigationMenu.kt` (mode replié), `MainScreen.kt`.

### MP20 · P7 masqué · discret · conforme à une décision (Q12 : onglets Notes / Listes / Documents gardés) : écran « Notes masquées » : segments et bouton de l'en-tête

- **Maquette** : « Notes masquées », bouton **« Verrouiller »** (à bord, icône cadenas), **pas** de segments Notes | Listes | Documents :
  le document est mêlé aux notes masquées avec la carte A.
- **App** : bouton plein « **Importer…** » (« Nouvelle note » sur l'onglet Notes) ; **segments Notes | Listes | Documents** (17 : « trois onglets »),
  le document n'est visible que sur l'onglet Documents ; pas de bouton « Verrouiller » (les autres images de l'écran n'en ont pas non plus :
  écart préexistant avec la maquette des notes masquées). Q6 (« mêlés aux notes et listes », « pas de filtre par type ») est-elle à tenir
  aussi ici ?
- **Images** : `Documents_hidden_light.png`, `…_hidden_dark.png`, `DocumentViewer_hidden_dark.png`, `Hidden_notes_light.png` ; maquette
  `$SP/mq/light-p7-v3-f0.png`.
- **Code** : `ColumnHeader.kt` (`ScreenButton`), `MainScreen.kt`.

### MP21 · P1 · discret · conforme à une décision (Q13 : liste centrée à 640 dp gardée) : liste en colonne centrée de 640 dp

- **Maquette** : sans onglet ouvert, le mode liste **remplit la largeur** (1020 px) ; **app** : la liste est centrée à 640 dp (comme
  l'écran Notes, `maxContentWidth` `LIST` = `readingMaxWidth`). La grille remplit la largeur dans les deux (cartes de 245 px, conforme).
- **Images** : `Documents_list_light.png`, `…_list_dark.png` ; maquette `$SP/mq/light-p1-v0-f1.png`.
- **Code** : `ColumnHeader.kt` `maxContentWidth`.

### MP22 · P5 C · visible · vérifié (corrigé 2232b433) : disposition de la section « Documents » des paramètres

- **Maquette** : « Qualité d'export par défaut » : le titre, le sous-titre (« Pour « Exporter en PDF » et « Ouvrir avec l'app par défaut » ») à
  gauche et **le sélecteur à segments à droite, sur la même ligne** (≈ 216 px, à bord) ; l'interrupteur « Demander la qualité à chaque export » à droite
  de sa ligne ; groupes à 20 px de rayon dans l'ordre Apparence, Documents, Sauvegardes.
- **App** : titre et sous-titre en haut, puis le sélecteur **pleine largeur dessous** (≈ 576 dp, rempli en gris, 40 dp), puis un filet et la
  seconde ligne ; interrupteur actif (décision). Le reste des réglages (sections par icône, « Appareils », etc.) est l'écran réel de l'app,
  que la maquette ne représente qu'en esquisse : non compté.
- **Images** : `Settings_light.png`, `Settings_dark.png` ; maquette `$SP/mq/light-p5-v2-f0.png`. **Code** : `DocumentSettingsSection`
  (`DocumentSettings.kt`, section `SettingsSlot.DOCUMENTS`).
- **Correction** : le sélecteur à droite du titre, sur sa ligne (`ArdoiseRowTrailing.Content`), large de ses mots (355 dp contre
  216 dans la maquette : segments du design commun de 40 dp, texte `labelLarge`). Son style (rempli gris) reste celui de l'app
  (décision, plus haut). Test : `DocumentCardsMockupTest.theDefaultQualityIsAtTheRightOfItsTitle`.
- **Vérifié** (tour d'essai 2 de 21c, 2026-12-04) : `Settings_light` et fenêtre réelle `settings-light/dark` : sélecteur Basse | Équilibrée | Haute à droite du titre, sur sa ligne (sous-titre sur deux lignes) ; `DocumentCardsMockupTest` vert.

### MP23 · P3 A · discret · vérifié (corrigé 69115255) : « Annuler » et « Appliquer » de la barre du retravail sont de grands boutons

- **Maquette** : `reworkBar` : « Annuler » (`.dbtn.t.s`, texte encre) et « Appliquer » (`.dbtn.f.s`, plein accent, icône ✓) sont de
  **petits boutons de 32 px** (13 px de texte), comme « Ajouter des pages… » et « Terminé » de la barre du mode édition.
- **App** : `ReworkBar` (`PageReworkView.kt`) donne `compact = true` mais pas `size = ArdoiseButtonSize.Small` : les deux boutons font
  **40 dp** (texte 14 sp) ; « Appliquer » est plus haut et plus large que « Terminé » de la barre précédente (32 dp, `4c612bd1`).
  Les boutons du panneau de droite du même écran ont, eux, la petite taille (MP13).
- **Images** : `DocumentViewer_rework_light.png`, `…_rework_dark.png` (« Appliquer » de y = 47 à 87) ; maquette
  `$SP/mq/light-p3-v0-f0.png` (de y = 83 à 117 avec l'ombre).
- **Code** : `PageReworkView.kt` `ReworkBar` (lignes `ArdoiseButton(... Plain, compact = true)` et `ArdoiseButton(... Check ...)`).
- **Correction** : à faire par un tour de correction de 21c (`size = ArdoiseButtonSize.Small` sur les deux, test dans
  `DocumentMockupTest` qui mesure la hauteur, images du retravail réenregistrées).
- **Corrigé** (tour de correction 3 de 21c, `69115255`, P3 de 21c) : « Annuler » et « Appliquer » en `ArdoiseButtonSize.Small`
  (32 dp). Test rouge avant (40 dp), vert après : `DocumentMockupTest.theButtonsOfTheReworkBarAreSmall`. Images
  `DocumentViewer_rework_light`, `_rework_dark`, `_rework_loupe_light` réenregistrées.
- **Vérifié** (tour d'essai 3 de 21c, 2026-12-04) : `DocumentViewer_rework_light/dark` relues et mesurées au pixel : « Appliquer » de y = 51 à 82 (32 px), comme « Terminé » de `DocumentViewer_edit_tools_light` (même mesure) ; `DocumentMockupTest.theButtonsOfTheReworkBarAreSmall` vert dans la série des 173 tests des documents.

### MP24 · composant (barre linéaire) · discret · vérifié (corrigé c2346c53) : barre de progression avec l'écart et le point d'arrêt de Material

- **Relevé** par l'orchestrateur après MA19 de [`21d-ecarts-android.md`](21d-ecarts-android.md) (même composant, corrigé dans Commons
  `d5c30fab8` : « la barre du PC a le même défaut, à reporter par l'agent du PC »).
- **Maquette / design commun** : `.prog` de la maquette et `.ar-progress-linear` du design commun (`../design/design-system/components/bundle.css`) :
  4 px, rayon plein, l'accent posé sur la piste `surface-high`, **sans écart ni point** au bout de la piste.
- **App** : `ArdoiseProgressIndicator(linear = true)` du PC (`desktop/…/ardoise/ArdoiseFeedback.kt`) passe à `LinearProgressIndicator`
  de Material 3 ses valeurs par défaut : un écart de 4 dp entre la barre et la piste et un point d'accent (« stop indicator ») au bout de
  la piste. Aucun écran des documents du PC ne montre cette barre aujourd'hui (la lecture du texte des pages est sur Android) : seule la
  galerie (`ArdoiseGallery_Feedback_light/dark`) la dessine, mais tout écran qui la prendrait aurait l'écart.
- **Corrigé** (tour de correction 4 de 21c, c2346c53, P5 de 21c) : `gapSize = 0.dp` et `drawStopIndicator = {}` sur la barre
  déterminée, `gapSize = 0.dp` sur l'indéterminée, comme Commons ; couleurs inchangées (`accent`, `surfaceHigh` du design du PC).
  Test rouge avant (« pixels of the accent after the track (a stop point), light theme expected:<0> but was:<2> »), vert après :
  `ArdoiseProgressIndicatorTest.theLinearBarIsTheAccentOnItsTrackAlone` (milieu de la barre à 45 %, clair et sombre). Chaque partie
  retirée à son tour : sans `drawStopIndicator`, 2 pixels d'accent après la piste ; sans `gapSize`, 4 pixels ni barre ni piste.
  Images réenregistrées : `ArdoiseGallery_Feedback_light`, `_dark` (seules à changer dans `verifyRoborazziJvm`).
- **Vérifié** (tour d'essai 4 de 21c, 2026-12-04) : `ArdoiseGallery_Feedback_light/dark` lues et mesurées au pixel sur la ligne de la barre
  (clair : accent 267 px puis piste 173 px ; sombre de même), ni écart ni point d'accent entre les deux ni au bout ;
  `ArdoiseProgressIndicatorTest` et `ArdoiseGalleryScreenshotTest` verts.

## Conforme à une décision

Rien de ce qui suit n'est compté comme écart :

- **Image de la carte 80 dp** au lieu des 96 px, page de la ligne C large de 46 dp, texte reconnu en gris par l'encre à 50 %, « Libellé » /
  « Libellés » / « Réglages » / « Archivées » du vocabulaire de l'app (17 choix 5 et 6, Commons) ; pas de libellé sur les documents d'exemple
  (17 choix 10).
- **Zoom ajusté à la largeur à l'ouverture** (45 % dans une fenêtre de 1280, 35 % en édition) au lieu de 100 % (18 choix 1) ; fond de
  lecteur `surfaceHigh` (`#e8e8ed`) au lieu de `--well` (`#f2f2f5`), pages sur `surfaceRaised` (18 choix 10).
- **Panneau 340 dp, 320 dp sous 760 dp de panneau** : à 1280 dp avec la colonne il fait 320, la maquette en montre 340 (18 choix 9) ; titre
  24 sp / 650 au lieu de 22 px / 700 ; ligne « N pages · Modifié… » placée avant le titre (même ordre dans les deux modes).
- **« Demander la qualité à chaque export » activé par défaut** (la maquette le montre coupé) (18 choix 2) ; menu ⋮ limité à ce que liste le
  design, menu du clic droit limité en 18 puis complété en 19 (18 choix 7 et 8 ; vérifié par le code, le menu ne figure sur aucune image).
- **Taille du dialogue d'export** en unités de 1000 (« 101 Ko »), mesurée (18 choix 12).
- **Poignées du milieu des bords** sur le PC, loupe en haut à droite du pointeur, flèches, aperçus (19 choix 1, 4, 5, 10) ; **menu Couleur**
  de la barre sans aperçu, dialogue de suppression d'une page, « Appliquer » qui referme tout de suite (19 choix 2, 3, 9).
- **Pas de badge « N fichiers »** quand le bureau ne donne pas la liste avant le dépôt (17 choix 11) : absent de `Documents_drop_*`, présent
  dans la maquette P4.
- **Pas d'indicateur « texte à refaire »** sur une page retravaillée (D25) : conforme aussi à la maquette P7.
- **Sélecteur de qualité** « Basse | Équilibrée | Haute » de P5 C et du dialogue dans le style du sélecteur de la colonne (design.md P5) :
  le style de ce sélecteur est celui de l'app (fond gris), seule la maquette le dessine à bord (voir MP3).

## Écrans comparés

Clair et sombre quand l'image sombre existe ; « sans image » = comparé par le code seulement.

| Écran | Maquette | Images de l'app | Comparé |
| ----- | -------- | --------------- | ------- |
| P1 · colonne, grille | `light/dark-p1-v0-f0` | `Documents_grid_light/dark`, `Documents_search_light` | oui (MP4, MP5, MP17) |
| P1 · colonne, liste | `light/dark-p1-v0-f1` | `Documents_list_light/dark` | oui (MP6, MP21) |
| P2 · lecture | `light/dark-p2-v0-f0` | `DocumentViewer_read_light/dark`, `…_edit_button_light`, `…_recognized_light` | oui (MP7, MP8, MP12, MP14, MP18) |
| P2 · édition (+ menu du clic droit) | `light/dark-p2-v1-f0` | `DocumentViewer_edit_light/dark`, `…_edit_tools_light`, `…_edit_recognized_light`, `…_delete_pdf_light` | oui ; menu du clic droit : code seulement |
| P3 · retravail A | `light/dark-p3-v0-f0` | `DocumentViewer_rework_light/dark`, `…_rework_loupe_light` | oui (MP2, MP13) |
| P4 · glisser-déposer A | `light/dark-p4-v0-f0` | `Documents_drop_light/dark` | oui (conforme, sauf badge : décision) |
| P5 · dialogue « Exporter en PDF » B | `light/dark-p5-v1-f0` | `DocumentViewer_export_light/dark` | oui (MP3) |
| P5 · paramètres C | `light/dark-p5-v2-f0` | `Settings_light/dark`, `Settings_appearance_*` | oui (MP22) |
| P5 · A (menu de qualité, écartée) | `…-p5-v0-f0` | — | hors périmètre |
| P6 · lecture et édition en fenêtre étroite | `light/dark-p6-v0-f0`, `-f1` | `DocumentViewer_narrow_light`, `…_narrow_edit_light` | oui (MP19) |
| P6 · colonne seule (B) | `light/dark-p6-v1-f0` | aucune | **non vu** |
| P7 · document vide | `light-p7-v0-f0` | `DocumentViewer_empty_light` | oui (MP11) |
| P7 · PDF importé, mode édition | `light-p7-v1-f0` | `DocumentViewer_edit_light/dark`, `…_edit_recognized_light` | oui (MP14, MP15) |
| P7 · page « texte à refaire » | `light-p7-v2-f0` | aucune (aucun indicateur) | code seulement, conforme |
| P7 · document masqué | `light-p7-v3-f0` | `Documents_hidden_light/dark`, `DocumentViewer_hidden_dark`, `Hidden_notes_light` | oui (MP20) |
| P7 · appareils, refus | `light-p7-v4-f0` | aucune | code seulement (MP16) |

## Notes du sous-agent

- État après le tour de correction 3 de 21c : **23 écarts** ; 17 `vérifié` (MP1 à MP15, MP22, MP23, ce dernier au tour d'essai 3 de 21c), 1 `conforme à une décision` (MP17), 5 `question` (MP16, MP18 à MP21).
- État après le tour de correction 4 de 21c : **24 écarts** ; MP24 (barre linéaire du design du PC, relevée depuis MA19 d'Android)
  `corrigé`, **vérifié** au tour d'essai 4 de 21c (`ArdoiseGallery_Feedback_light/dark`, `ArdoiseProgressIndicatorTest`) : 18 `vérifié`, 1 `conforme à une décision`, 5 `question`.
- Comptes d'origine : **22 écarts** (MP1 à MP22) : 14 visibles, 4 discrets ouverts (MP12, MP14, MP15, MP17), 4 questions (MP18 à MP21). Le plus important pour l'utilisateur : MP1 (⋮ absent en édition à la taille par défaut), MP2 / MP3 (boutons verts au lieu
  d'encre, pas de bouton plein dans le dialogue), MP4 / MP5 (badges), MP9 / MP10 / MP11 (mise en page du mode édition et du document vide),
  MP16 (refus « mettez à jour »).
- **Rien n'a été lancé** : ni app, ni `captureWindow`, ni dossier d'essai ; aucun outil de capture du système. Toutes les comparaisons
  viennent des images Roborazzi du dépôt (1280 × 680 dp, densité 1) et du code. Si un tour de correction change l'un de ces écrans, ses images
  Roborazzi sont à réenregistrer : relire ces écarts sur les nouvelles images.
- Les images Roborazzi montrent les données d'essai de l'app (« Contrat d'assurance », « Bail de l'appartement »), pas le contenu
  inventé de la maquette : seules les mises en page, couleurs, tailles et libellés comptent.
- Les écarts « généraux » de l'app par rapport à la maquette qui ne tiennent pas aux documents (menu de gauche : « Libellés » au lieu
  d'« Étiquettes », pied « Appareils » à la place de « Pixel 7 · À jour », section « Réglages » plus riche, barre de titre de la maquette)
  ne sont pas listés.
- Mesures : la maquette est en CSS px à `zoom = 1` (1280 px), l'app en dp à densité 1 : valeurs directement comparables ; couleurs relevées
  au pixel (par exemple `#adadad` du badge en clair, `#007a55` de « Ajouter des pages… », `#ff8a80` du badge « PDF » en sombre).

## Tour d'essai 2 de 21c (2026-12-04, `sonnet` / `high`)

- **Vérifiés** sur les nouvelles images Roborazzi (lues une à une face aux rendus de la maquette `$SP/mq/`), sur la fenêtre réelle
  (`--capture`, clair et sombre : colonne en grille et en liste, onglet en lecture, document vide, réglages) et par les tests
  (`DocumentMockupTest`, `DocumentCardsMockupTest`, `DocumentGesturesTest`, `DocumentViewerScreenTest`, `DocumentsModelTest`,
  `DocumentTabTest`, `DocumentButtonColorsTest` : 60 tests verts) : MP1 à MP15 et MP22 passent à `vérifié`.
- **Nouvel écart** : MP23 (taille des boutons de la barre du retravail). Rien d'autre de rouvert.
- **Toujours en question** : MP16, MP18 à MP21 (voir « Questions pour l'utilisateur »).
- **Remarques sans écart** : (1) les pages d'un PDF sont blanches et le papier d'une carte aussi : sur le thème clair, la miniature
  d'un PDF dans la ligne de la liste n'a pas de bord (voir P4 de 21c) ; (2) le sous-titre de « Qualité d'export par défaut » passe
  sur deux lignes à 1280 dp (une dans la maquette), conséquence du sélecteur large de ses mots (MP22, noté) ; (3) le numéro de page
  a le gris de la maquette (relevé à 7 niveaux près), sa graisse (`600` dans la maquette) n'a pas été mesurée.
- `verifyRoborazziJvm` : vert, sauf `MainScreenScreenshotTest.selectionLight` tombé une fois dans la suite complète
  (« libpng error: PNG input buffer is incomplete », fichier lu pendant qu'un autre processus écrivait), vert quand on le relance seul
  avec les classes des documents et des réglages. Les icônes de pivotement des alias d'Android non encore committés (MA8) ne font
  échouer aucune image.

## Tour de correction 2 de 21c (2026-12-04)

- Corrigés, chacun avec son test rouge d'abord (`DocumentMockupTest`, `main.DocumentCardsMockupTest`) : MP3 à MP15 et MP22
  (`2232b433`, `c4fd0d64`). Vérifiés sur les images : MP1 (`4c612bd1`), MP2 (`eb43685e`). MP17 : conforme à une décision.
  Restent : MP16 (question 5, même sujet que MA21 d'Android), MP18 à MP21 (questions 1 à 4).
- Images Roborazzi réenregistrées : `DocumentViewer_*`, `Documents_*`, `Settings_light/dark`, `Settings_language_light`,
  `Lock_settings_light/dark`. Un tour d'essai suivant relit ces écarts sur les nouvelles images (passer à `vérifié`).
- **Pour les deux apps** (pas des questions du PC) : le badge du nombre de pages est sombre sur le PC (MP4) et léger sur Android
  (MA23, à reposer à l'utilisateur) ; « PDF » d'Android est saumon en sombre (`colorError`), rouge sur le PC (MP5).

## Questions pour l'utilisateur

1. **MP18** : l'état « épinglé » d'un document doit-il suivre la maquette (épingle pleine sur pastille accent) ou la convention de
   l'éditeur des notes du PC (icône « Désépingler » sans pastille) ?
2. **MP19** : faut-il aligner le menu replié sur P6 (entrée Documents surlignée, pas d'étiquettes) ou garder le menu replié des notes ?
3. **MP20** : l'écran des notes masquées du PC doit-il mêler les documents aux notes (maquette P7, Q6) au lieu des segments
   Notes | Listes | Documents ? et le bouton « Verrouiller » de la maquette existe-t-il dans l'app (non vu) ?
4. **MP21** : la liste des documents sans onglet ouvert doit-elle remplir la largeur comme dans la maquette (ou rester centrée à 640 dp
   comme l'écran Notes) ?
5. **MP16** : le bandeau « Mettez à jour Notes sur … » et l'état « À mettre à jour » du menu (maquette P7) sont-ils à faire sur le PC, ou
   les messages existants de 06 (choix 6) suffisent-ils ?
