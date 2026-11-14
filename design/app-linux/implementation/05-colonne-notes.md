# 05 Colonne des notes

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 04. Statut : tableau de la spec.

## Objectif

La colonne centrale suit la maquette : en-tête (titre de la destination, bouton « Nouvelle note » ou « Nouvelle liste », recherche,
grille / liste, tri), sections « Épinglées » et « Autres », cartes du nouveau style, la carte de la note ouverte mise en évidence, et la
sélection multiple.

## À lire avant de commencer

1. `CLAUDE.md` (« Écran principal (desktop) »), `AGENTS.md`.
2. Ce fichier, `design/app-linux/implementation.md`, `implementation/correspondance-jetons.md`, notes de 03 et de 04.
3. `design/app-linux/maquette.html` (`.list`, en-tête de la colonne, `.search`, `.seg`, `.cards.grid`, `.solo .cards.grid`, `.cards.list`,
   `.card`, `.card.sel`, `.thumbs`, `.pill`, `.tags`, `.item`, sections `.cap`).
4. Code : `desktop/…/desktop/main/MainScreen.kt` (`NotesList`, `SearchBar`, `ViewMenu`, `SectionHeader`, `EmptyNotes`), `NoteCard.kt`,
   `NoteSections.kt`, `SelectionBar.kt`, `Thumbnails.kt`.
5. Tests : `desktop/src/test/…/main/MainScreenTest.kt`, `MainScreenScreenshotTest.kt`, `NoteSectionsTest.kt`, `HiddenNotesScreenTest.kt`,
   `reminders/RemindersScreenshotTest.kt`.

## Contexte utile

- Grille : deux colonnes quand le panneau est ouvert, colonnes de 200 px au moins (jusqu'à 4) quand la colonne est seule ; liste : une
  colonne (640 px au plus quand elle est seule). Placement en maçonnerie comme la maquette (`columns`) ou comme aujourd'hui, à juger.
- Cartes : rayon 20, fond de la couleur de la note (couleurs de Notes), survol bordé (`lineStrong`), carte ouverte bordée de l'accent
  (2 px). Contenu actuel gardé (texte mis en forme, éléments de liste avec indentation et « + N éléments cochés », miniatures en haut,
  pastilles : enregistrement avec durée, rappel avec date, fichiers ; étiquettes). `CardOptions` fixes comme aujourd'hui.
- Le bouton de l'en-tête crée une note du type de la destination (« Nouvelle note » sur Notes, « Nouvelle liste » sur Listes ; sur une
  étiquette : note avec l'étiquette, comme Ctrl+N aujourd'hui) et l'ouvre dans un onglet (modèle de 03).
- Les autres destinations (Rappels et ses filtres, Archives, Corbeille avec « Vider la corbeille », Notes masquées et leurs filtres,
  recherche dans un dossier) utilisent la même colonne : leurs boutons propres vont dans l'en-tête.
- Sélection multiple (clic droit, Ctrl+clic, Maj+clic) : la barre de sélection (`SelectionBar`) prend la place de l'en-tête ou s'y
  ajoute ; ses actions ne changent pas.
- Le tri ouvre le menu de tri d'aujourd'hui (`ViewMenu`) ; la grille / liste écrit `DisplayOptions` (réglages, comme aujourd'hui).

## Tâches

1. En-tête de la colonne et de chaque destination.
2. Sections et cartes du nouveau style, grille et liste selon la largeur.
3. Carte de la note de l'onglet actif mise en évidence ; clic sur une carte : ouvre ou active son onglet.
4. Barre de sélection dans la colonne ; état vide (`EmptyNotes`) dans le nouveau cadre.
5. Tests d'écran et images `Main_*`, `Hidden_*`, `Reminders_*`, `Labels_*` refaits (clair, sombre) et regardés.

## Hors périmètre

Panneau de l'éditeur (06), raccourcis (07), mise à jour en direct (08).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.theme=light` (base de capture vide) regardée : colonne fidèle à la
  maquette, en grille et en liste.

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
