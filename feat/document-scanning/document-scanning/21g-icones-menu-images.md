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

## Conditions de succès

Tests rouges puis verts ; images regardées (clair et sombre) ; `ktfmtCheck` ; tests ciblés verts ; doc (`docs/agent/`, site) à jour ;
points de test dans la section « 21g » de `../tests-manuels.md`, au minimum de texte.

## Notes du sous-agent

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape
