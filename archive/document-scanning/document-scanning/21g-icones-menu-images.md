# 21g Icônes du menu et images d'une note

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-09 après les tests de 21f.
> Modèle : `opus` / `medium`. Statut : tableau de la spec.

## Objectif

Deux demandes de l'utilisateur, à faire telles quelles (test qui échoue d'abord, images Roborazzi) :

- **G1 · icônes du menu ⋮ de l'accueil (Android)** : « accueil téléphone, dans le menu ⋮ mettre également des icônes à côté des
  boutons pour rendre plus intuitif » → chaque entrée du menu ⋮ de l'écran d'accueil (et des écrans qui partagent ce menu : notes
  masquées, archives, corbeille si c'est le même) a son icône commune à gauche du libellé, en contour comme les autres icônes de
  l'app. Regarder si Commons a déjà un menu avec icônes (autres apps) et le réutiliser.
- **G2 · indice des images d'une note (PC et Android)** : « dans une note avec plusieurs images, quand le curseur n'est pas sur
  l'image on n'a aucune indication sur le fait qu'il y ait plusieurs images » ; choix de l'utilisateur : **points sous l'image** (un
  par image, l'image affichée en couleur d'accent) **et pastille « 2 / 5 »** dans un coin de l'image, toujours visibles ; les flèches
  restent au survol seulement (PC). Sur Android, même indice sur la galerie d'images d'une note. Une seule image : ni points ni
  pastille. Pastille : même style que celle du nombre de pages des documents.

- **G3 · molette sur les images d'une note (PC)** (retour du test de G2, 2026-12-09) : « ajoute aussi la possibilité de scroller avec la
  molette pour faire défiler les images ; une fois sur la dernière image, scroller ne revient _pas_ au début » → la molette (et le
  défilement du pavé tactile) au-dessus de l'image passe à l'image suivante / précédente ; à la dernière (ou à la première), elle ne
  boucle pas. Choisir et noter ce que fait alors la molette (laisser défiler la note, ou rien) ; le défilement de la note reste normal
  hors de l'image.

- **G4 · visionneuse d'une image (PC)** (retour du test de G3, 2026-12-09) : « dans la visionneuse, une fois la photo ouverte, on doit
  pouvoir utiliser la molette et les flèches du clavier pour naviguer, et le bouton save as doit utiliser la même icône que sur
  mobile » → dans la visionneuse plein écran d'une image d'une note (PC), molette (une image par geste, comme G3) et flèches gauche /
  droite passent à l'image précédente / suivante, sans boucle ; « Enregistrer sous… » prend l'icône du même bouton sur Android
  (icône commune, aucune valeur recopiée dans `desktop/`).

## Conditions de succès

Tests rouges puis verts ; images regardées (clair et sombre) ; `ktfmtCheck` ; tests ciblés verts ; doc (`docs/agent/`, site) à jour ;
points de test dans la section « 21g » de `../tests-manuels.md`, au minimum de texte.

## Notes du sous-agent

- **G1** (Android) : les cinq entrées du ⋮ de l'accueil (Modifier les labels, Archives, Corbeille, Notes masquées, Réglages) ont
  l'icône commune en contour de l'entrée du menu de gauche du PC (`label`, `archive`, `delete`, `visibility_off`, `settings`),
  teintée comme les autres (`tintIcons`). AppCompat cache les icônes du débordement : `Menu.showOptionalIcons()` (`UiExtensions.kt`,
  `MenuBuilder.setOptionalIconsVisible`). Commons n'a aucun menu avec icônes à réutiliser (cherché dans `../commons` : rien).
  Les autres écrans (archives, corbeille, notes masquées) n'ont pas de ⋮ : leurs actions sont déjà des icônes de la barre. Test
  `HomeMenuIconsTest` : rouge avant (« no icon for "Edit labels" »), vert après ; images `HomeMenuIconsTest/home_menu_{light,dark}`.
- **G2** : sur les deux apps, dès deux images, pastille « 2 / 5 » (chaîne `count` existante) en haut à droite de l'image, au style de
  celle du nombre de pages des documents (voile sombre dans les deux thèmes, mots et icône image blancs ; PC : `DarkBadge`, partagé
  avec `PageCountBadge`), et un point par image sous l'image (6 dp, 6 dp d'écart), celui de l'image affichée en accent, les autres
  à l'encre de la note à 30 %. Une seule image : ni l'un ni l'autre. Android : `ImageDotsView` et un `TextView` à la place de
  l'ancienne `Chip` (que `setColor` teintait aux couleurs de la note, peu lisible sur l'image), repeinte après `setColor`
  (`paintImageBadges`) ; la position suit le glissement (`onScrolled`, plus seulement à l'arrêt). PC : `ImageDots` sous le
  `HorizontalPager`, flèches toujours au survol seulement. Tests rouges avant, verts après : Android `NoteImagesIndicatorTest`
  (« expected 0 but was 8 » : points absents), PC `EditorAttachmentsScreenTest.severalImagesShowADotEachAndTheirPlaceWithoutThePointer`
  (« 1 / 3 » introuvable) et `aSingleImageShowsNeitherDotsNorItsPlace` (déjà vert avant : rien n'était montré pour une image) ;
  `imagesChosenJoinTheNote` et la visionneuse adaptés au nouveau texte.
- **G3** (PC) : `ImageWheel` dans `ImagePager` (`EditorAttachments.kt`), en passe `Initial` sur la zone de l'image. Une image par
  geste : un geste = évènements à moins de 200 ms les uns des autres (`GESTURE_GAP_MILLIS`) ; les petits pas (Wayland) se cumulent
  jusqu'à un cran, puis le reste du geste est pris sans effet (sous X11, le pavé tactile donne des crans entiers, plusieurs par
  geste). Molette verticale, de côté, et boutons AWT 4 et 5 (glissement de côté sous X11, constantes `X11_SCROLL_*` d'`ArdoiseTabs`
  rendues `internal`). Test `EditorImageWheelTest` : 7 tests rouges avant (« expected 2 / 3 but was 1 / 3 »), `besideTheImages…`
  vert avant comme après ; 8 verts après. Retirer le verrou du geste fait échouer `aGestureOfTheTouchpad…` et
  `theTouchpadSideways…` (« 3 / 3 »), retirer la garde du défilement de la note `aScrollOfTheNoteGoesOn…` (« 1 / 3 »). Les pas
  d'un geste sont envoyés image par image (`frameStep`) : tous dans la même rafale, le pager n'a pas encore bougé et le test passe
  sans verrou. Affichage inchangé (pas de nouvelle image Roborazzi).
- **G4** (PC) : la visionneuse (`ImageViewer`) prend la molette et le pavé tactile sur l'image par `Modifier.imageWheel`, tiré de
  `ImagePager` et partagé avec lui (même `ImageWheel`, une image par geste, pas de boucle) ; « Enregistrer sous… » passe de
  `NotesIcons.SaveAs` à `NotesIcons.Save`, l'icône `R.drawable.save` du même bouton de `ViewImageActivity` (alias généré, rien
  recopié). Les flèches ← → marchaient déjà (`onPreviewKeyEvent` de la visionneuse) : `EditorImageViewerTest` les vérifie avec de
  vrais évènements de clavier d'AWT envoyés à la fenêtre (ouverture par un clic, après un clic sur « Suivant », le texte de la note
  ayant eu le focus, après « Supprimer » et sa question) : verts avant comme après, je n'ai pas trouvé de cas où elles ne marchent
  pas. Les deux tests de la molette (crans d'AWT, geste de 12 crans du pavé tactile) : rouges avant (« expected 2 / 3 but was
  1 / 3 »), verts après ; `EditorImageWheelTest` (8) et `EditorAttachmentsScreenTest` (15) toujours verts. Images
  `Attachments_viewer_dark` (refaite : disquette) et `Attachments_viewer_light` (nouvelle), regardées.
- Robolectric ne dessine pas les images de Glide dans `NoteImagesIndicatorTest` (zone vide au-dessus des points) : la pastille et
  les points y sont vérifiés, l'image réelle sur le Pixel 7.

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

1. Pastille « 2 / 5 » en haut à droite de l'image (place de l'ancien « 2/5 »), pas en bas à gauche comme sur les cartes de
   documents.
2. Trop d'images pour la largeur : seuls les points qui tiennent, autour de l'image affichée (règle « page controls » du design commun),
   la pastille donnant le total.
3. Points non cliquables (indice seulement) ; sur le PC, flèches au survol et clavier de la visionneuse pour changer d'image.
4. Icônes du ⋮ : celles du menu de gauche du PC (« Modifier les labels » : l'étiquette).
5. G3 : à la dernière image (ou à la première), la molette rend la main à la note, qui défile (pas « rien ») ; à la première image,
   la molette vers le haut sur une note en haut ne fait donc rien de visible.
6. G3 : une image par geste ; un geste finit après 200 ms sans défilement. Une molette tournée vite (plusieurs crans en moins de
   200 ms) ne passe qu'une image ; un cran à la fois, une image par cran.
7. G3 : un défilement de la note qui amène l'image sous le pointeur continue de faire défiler la note (pas de changement d'image en
   route) ; il faut une pause (200 ms) pour que la molette passe aux images.
8. G3 : le glissement de côté du pavé tactile (et Maj + molette) change aussi d'image.
9. G4 : dans la visionneuse, au bout (première ou dernière image), la molette ne fait rien (il n'y a rien derrière à faire défiler).
10. G4 : seule la visionneuse des images prend la disquette ; la visionneuse des PDF et les menus des pièces jointes (fichier,
    enregistrement) gardent l'icône « save_as » (sur Android, le lecteur audio a aussi la disquette : à aligner si souhaité).
11. G4 : les flèches ← → marchaient déjà dans les tests ; si elles ne marchent pas chez l'utilisateur, il faut le cas exact
    (comment la visionneuse a été ouverte, ce qui a été cliqué avant).
