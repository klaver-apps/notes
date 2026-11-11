# 09 Écran principal desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 06, 08. Statut : tableau de la spec.

## Objectif

La fenêtre principale de l'app PC reproduit l'écran principal de Notes Android, adapté à un grand écran, à la souris et au clavier :
navigation entre dossiers et étiquettes, notes en grille ou en liste, épinglées, couleurs, tris, recherche, sélection multiple et actions
groupées, gestion des étiquettes, création de note ou de liste, annulation par snackbar. Elle pose aussi la navigation et la structure que
les sous-étapes suivantes compléteront.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Objectif », « Décisions prises » (fonctions hors PC), « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [06](06-desktop-base-donnees.md) (API de données, jeu de test) et de la
   [08](08-ardoise-compose.md) (thème, composants)
4. Android, sous `android/src/main/java/com/klaver/notes/presentation/` : `activity/main/MainActivity.kt`,
   `activity/main/fragment/` (`NotesFragment`, `NotesOverviewFragment`, `OverviewPageFragment`, `ArchivedFragment`, `DeletedFragment`,
   `DisplayLabelFragment`, `UnlabeledFragment`, `LabelsFragment`, `SearchFragment`), `view/main/BaseNoteVH.kt`, `view/main/sorting/`,
   `viewmodel/main/`

## Contexte utile

- Apparence : proche d'Android, avec Ardoise (08) ; le Pixel 7 sert de référence (captures permises ; créer les notes nécessaires).
  Maquette : `design/redesign/maquette-v2.html`.
- Entrées de navigation réservées : notes masquées (13), réglages (14), rappels (17, à garder cachée jusque-là). Prévoir où elles se
  brancheront sans les réaliser.
- La synchro (07) avance en parallèle : l'écran doit se mettre à jour quand la base change (lectures observables de la 06).
- Logique partageable : si une logique Android pure (tris, filtres, recherche) peut passer dans `:shared` sans changer le comportement
  Android, c'est permis (tests Android verts).

## Tâches

1. Fenêtre principale et navigation (dossiers, étiquettes, sans étiquette, recherche ; emplacements prévus pour 13, 14, 17).
2. Cartes de notes équivalentes à `BaseNoteVH` (titre, aperçu du texte et des listes, étiquettes, couleur, miniatures, date selon le tri),
   grille et liste, section des épinglées.
3. Tris et options d'affichage.
4. Sélection multiple et actions groupées (épingler, couleur, étiquettes, archiver, supprimer, restaurer, supprimer définitivement, vider
   la corbeille), annulation par snackbar.
5. Gestion des étiquettes (créer, renommer, supprimer, ordre).
6. Création d'une note ou d'une liste (ouvre un éditeur provisoire tant que la 10 n'existe pas).
7. Raccourcis clavier usuels, redimensionnement de la fenêtre.
8. Tests d'interface avec images de référence en clair et en sombre, et tests de comportement.

## Hors périmètre

Éditeurs (10, 11), pièces jointes (12), notes masquées et verrouillage (13), réglages (14), sauvegardes (15), barre système (16),
rappels (17).

## Conditions de succès

- Tests de `:desktop` verts (comportement et images de référence) ; `ktfmtCheck` vert ; Android toujours vert si `:shared` a changé
  (`./gradlew assembleDebug testDebugUnitTest verifyRoborazziDebug`).
- Captures de la fenêtre de l'app (mécanisme de la 02) avec le jeu de test, en clair et en sombre, jointes au rapport et comparées aux
  écrans du Pixel 7.

## Actions de l'utilisateur

Aucune pendant la sous-étape. En fin d'étape, préparer une liste numérotée de vérifications visuelles de la fenêtre principale (action et
résultat attendu), à faire par l'utilisateur au moment de la revue.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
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
