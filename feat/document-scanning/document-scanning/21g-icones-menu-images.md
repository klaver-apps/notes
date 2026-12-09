# 21g Icônes du menu et images d'une note

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-09 après les tests de 21f.
> Modèle : `opus` / `medium`. Statut : tableau de la spec.

## Objectif

Deux demandes de l'utilisateur, à faire telles quelles (test qui échoue d'abord, images Roborazzi) :

- **G1 · icônes du menu ⋮ de l'accueil (Android)** : « accueil téléphone, dans le menu ⋮ mettre également des icônes à côté des
  boutons pour rendre plus intuitif » → chaque entrée du menu ⋮ de l'écran d'accueil (et des écrans qui partagent ce menu : notes
  masquées, archives, corbeille si c'est le même) a son icône Ardoise à gauche du libellé, en contour comme les autres icônes de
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

## Conditions de succès

Tests rouges puis verts ; images regardées (clair et sombre) ; `ktfmtCheck` ; tests ciblés verts ; doc (`docs/agent/`, site) à jour ;
points de test dans la section « 21g » de `../tests-manuels.md`, au minimum de texte.

## Notes du sous-agent

- **G1** (Android) : les cinq entrées du ⋮ de l'accueil (Modifier les labels, Archives, Corbeille, Notes masquées, Réglages) ont
  l'icône Ardoise en contour de l'entrée du menu de gauche du PC (`label`, `archive`, `delete`, `visibility_off`, `settings`),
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
- Robolectric ne dessine pas les images de Glide dans `NoteImagesIndicatorTest` (zone vide au-dessus des points) : la pastille et
  les points y sont vérifiés, l'image réelle sur le Pixel 7.

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

1. Pastille « 2 / 5 » en haut à droite de l'image (place de l'ancien « 2/5 »), pas en bas à gauche comme sur les cartes de
   documents.
2. Trop d'images pour la largeur : seuls les points qui tiennent, autour de l'image affichée (règle « page controls » d'Ardoise),
   la pastille donnant le total.
3. Points non cliquables (indice seulement) ; sur le PC, flèches au survol et clavier de la visionneuse pour changer d'image.
4. Icônes du ⋮ : celles du menu de gauche du PC (« Modifier les labels » : l'étiquette).
