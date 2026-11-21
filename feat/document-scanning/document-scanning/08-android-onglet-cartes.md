# 08 Android : onglet et cartes

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 01, 04 (et 05). Statut : tableau de
> la spec.

## Objectif

Dans la vue d'ensemble Android, un troisième segment « Documents » montre la grille des documents, avec leurs cartes selon le design.
La recherche trouve les documents par leur texte, OCR compris, et l'écran des notes masquées montre aussi les documents masqués.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« UI Framework & Conventions »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D1, D5, D18, D36, « Règles du chantier » (notes masquées, design).
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (sélecteur, carte, états), `docs/agent/documents-scan.md`
   (modèle, API, requêtes de 04, notes de 05).
4. `android/src/main/res/layout/overview_tabs.xml`, `presentation/activity/main/MainActivity.kt` et les fragments de la vue d'ensemble,
   `BaseNoteVH`, `BaseNoteAdapter` et leurs layouts, `NotesPreferences` (`overviewTab`, `hiddenOverviewTab`), les tests Roborazzi de la
   vue d'ensemble.

## Contexte utile

- **D5** : troisième segment « Documents », à droite de « Notes » et « Listes », dans le `MaterialButtonToggleGroup` de
  `overview_tabs.xml`. Les préférences `overviewTab` et `hiddenOverviewTab` prennent la nouvelle valeur, et les anciennes valeurs se
  lisent toujours. Il n'y a pas de menu latéral sur Android.
- **D18** : la vue d'ensemble et ses cartes restent en Views (`BaseNoteVH`), aux styles et tokens d'Ardoise de Commons, sans copier de
  valeur ni de ressource de Commons.
- La carte (vignette de la première page traitée, nombre de pages, labels…) suit le design. Les vignettes se chargent hors du fil
  principal, comme les images des notes.
- Les autres listes (labels, archive, corbeille, rappels, résultats de recherche) montrent les documents comme le décide `design.md`.
- **Notes masquées** : un document masqué n'est jamais listé hors de son écran.
- L'ouverture d'un document (clic sur la carte, bouton d'ajout) se branche sur l'éditeur en 09 : ici, un point d'entrée unique, sans
  écran.
- Pas de texte en dur : chaînes dans `android/src/main/res/values*/strings.xml`, avec les traductions comme le fait le dépôt.

## Tâches

1. Ajouter le segment « Documents » et étendre les préférences, avec la lecture des anciennes valeurs.
2. Faire la grille des documents et la carte d'un document selon le design.
3. Brancher la recherche (texte OCR et texte des PDF importés, requêtes de 04) et l'écran des notes masquées.
4. Montrer les documents dans les autres listes, selon `design.md`.
5. Écrire les tests : préférences, recherche par le texte d'une page, document masqué jamais listé hors de son écran. Ajouter les images
   Roborazzi de la grille et des cartes, en clair et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`.

## Hors périmètre

L'éditeur de document (09) ; le scan et les imports (10–13).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert, nouvelles images enregistrées
  (`recordRoborazziDebug`) puis vérifiées.
- Tests verts : préférences (anciennes et nouvelles valeurs), recherche par le texte OCR, document masqué.

## Actions de l'utilisateur

Aucune : la vérification sur le téléphone de l'onglet et des cartes se fait avec celle de 09.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés et les images Roborazzi (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
