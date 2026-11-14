# 02 Composants du PC

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Les composants `Ardoise*` dont la maquette a besoin existent sur le PC, construits sur les jetons de 01, montrés dans la galerie
(`ArdoiseGallery`) et couverts par des images Roborazzi en clair et en sombre. Aucun écran ne change encore.

## À lire avant de commencer

1. `CLAUDE.md` (« App Linux (desktop) », « Ardoise sur le PC »), `AGENTS.md` (« Linux app UI »).
2. Ce fichier, `design/app-linux/implementation.md`, `design/app-linux/implementation/correspondance-jetons.md` (écrit par 01).
3. `design/app-linux/maquette.html` (classes `.nav`, `.lblhead`, `.mini`, `.nav.dev`, `.seg`, `.btn.filled`, `.ibtn`, `.ibtn.on`,
   `.ibtn.fmt`, `.tab`, `.x`, `.edbar`, `.vsep`, `.chip`, `.chip.add`, `.tag`, `.pill`, `.cap`, `.search`, `.kbd`).
4. `desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/` (composants existants : `ArdoiseButtons.kt`, `ArdoiseBars.kt`,
   `ArdoiseControls.kt`, `ArdoiseLists.kt`, `ArdoiseFields.kt`, `ArdoiseGallery.kt`) et
   `desktop/src/test/kotlin/com/klaver/notes/desktop/ardoise/ArdoiseGalleryScreenshotTest.kt`.

## Contexte utile

- Réutiliser ou étendre un composant existant avant d'en créer un (bouton plein, bouton icône, champ de recherche, puce existent
  peut-être déjà sous un autre nom).
- Les composants de Commons (`../commons/commons/src/main/kotlin/com/klaver/commons/compose/components/ardoise/`) sont la référence quand
  ils existent ; ceux du PC en sont le portage (`checkArdoiseSources`).
- Onglet : **pas d'état « modifié »** (pas de disquette ni d'italique, décision de l'utilisateur) ; icône du type de note, titre coupé
  avec des points de suspension, bouton de fermeture, états actif / inactif / survol, largeur maximale de la maquette (240 px).
- Accessibilité : rôles et descriptions (`semantics`), focus visible (`ardoiseFocusRing` ou équivalent), cibles assez grandes.

## Tâches

1. Ligne de navigation : icône, texte, compteur à droite, état actif (fond `accentSoft`), survol ; variante « appareil » (petite icône,
   texte secondaire, état à droite).
2. En-tête de section du menu : texte en capitales (`.cap`) avec petits boutons (`.mini` : ajouter, replier).
3. Sélecteur segmenté à deux boutons icônes (grille / liste), état pressé.
4. Bouton plein avec icône (« Nouvelle note ») si l'existant ne le fait pas ; bouton icône « actif » (`.ibtn.on`) et bouton de mise en
   forme (`.ibtn.fmt`), séparateur vertical de barre d'outils.
5. Onglet et barre d'onglets (défilement ou repli quand ils dépassent : à choisir), bouton de fermeture.
6. Puce d'étiquette du document (`.chip`) et puce d'ajout en pointillés (`.chip.add`) ; pastille (`.pill`) et étiquette de carte (`.tag`)
   si elles manquent.
7. Les montrer dans `ArdoiseGallery`, refaire ses images (`./gradlew :desktop:recordRoborazziJvm --tests '*ArdoiseGalleryScreenshotTest*'`).

## Hors périmètre

Leur emploi dans les écrans (04 à 06) ; les textes (les composants reçoivent leurs textes en paramètre).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- Images `ArdoiseGallery_*` nouvelles en clair et en sombre, regardées une à une (rendu fidèle à la maquette).
- Aucune valeur de couleur, de dimension ou d'icône écrite en dur dans `desktop/`.

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (`design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
