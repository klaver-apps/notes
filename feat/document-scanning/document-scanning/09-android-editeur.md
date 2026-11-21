# 09 Android : éditeur de document

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 08. Statut : tableau de la spec.

## Objectif

Un éditeur de document sur Android, selon le design. Il a :

- le titre et un texte mis en forme comme dans une note ;
- les pages (vignettes, ouverture d'une page) ;
- les labels, la couleur, les rappels, l'archive, la corbeille et le masquage ;
- un enregistrement qui fusionne comme `NoteModel.write` ;
- les points d'entrée pour ajouter des pages (caméra, galerie, PDF), que 10 à 13 brancheront.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Synchronisation » : règles des éditeurs, « UI Framework & Conventions »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D1, D2, D4, D18, D25, D27, D34, « Règles du chantier ».
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (éditeur, états), `docs/agent/documents-scan.md`
   (modèle, API de 04, points d'ouverture relevés par 05, éléments de 08).
4. `presentation/activity/note/EditActivity.kt`, `EditNoteActivity.kt`, `FormattingActionModeCallback.kt`, `NoteActionHandler.kt`,
   `presentation/viewmodel/NoteModel.kt`, `BaseNoteDao.getForEditing`, `NotesBeingEdited`.
5. Le thème et les composants Compose de Commons (`../commons/commons/src/main/kotlin/com/klaver/commons/compose/`), et l'écran de
   démonstration de 02.

## Contexte utile

- **D18** : les écrans des documents sont en Compose, en Ardoise. Le texte doit avoir la mise en forme de l'éditeur de note, qui est en
  Views (`EditActivity`, spans, `FormattingActionModeCallback`). C'est au sous-agent de choisir comment, selon le design. Par exemple :
  `EditActivity` et `NoteModel` repris pour les documents avec une partie Compose pour les pages (`ComposeView`), ou un écran Compose qui
  embarque l'éditeur en Views. Il note son choix.
- **Règles des éditeurs et de la synchro** (`AGENTS.md`) :
  - l'éditeur déclare la note qu'il tient **avant** de la lire (`NoteModel.prefetch` / `setState`, `BaseNoteDao.getForEditing`) ;
  - il la tient seulement tant qu'il a des changements pas encore enregistrés (`NotesBeingEdited`) ;
  - il montre aussitôt une version reçue (`EditActivity.showStoredChange`) ;
  - l'enregistrement fusionne (`NoteModel.write`) et n'écrase jamais.

  Les changements des pages faits en fond (texte OCR de 12, pages reçues, marque « OCR à refaire ») s'affichent aussi.
- **Points d'ouverture** : la carte (08), une notification de rappel, un résultat de recherche, et ceux relevés par 05. Pas les widgets
  (D28). Aucune conversion (D27).
- Labels, couleur, rappels, archive, corbeille, masquage : reprendre les actions existantes des notes.
- Pages : vignettes des pages traitées. Le rendu des pages de PDF importé vient en 13. Les boutons d'ajout de pages appellent des points
  d'entrée que 10 à 13 brancheront.
- Un composant Compose qui manque se fait dans Commons (D34).
- **Essai (D35)** : `SyncDebugReceiver` (étendu en 06) crée un document d'essai avec des pages et du texte OCR. Toujours `adb devices -l`
  et la série. Pas de capture d'écran.

## Tâches

1. Faire l'éditeur de document selon le design, avec la mise en forme du texte.
2. Brancher les points d'ouverture.
3. Écrire l'enregistrement qui fusionne et l'affichage d'une version reçue, avec des tests du modèle : un enregistrement qui fusionne
   avec une version écrite entre-temps, et une version reçue montrée.
4. Brancher les actions des notes : labels, couleur, rappels, archive, corbeille, masquage.
5. Afficher les pages, et ajouter les points d'entrée pour en ajouter.
6. Ajouter les images Roborazzi de l'éditeur (document vide, avec pages, masqué), en clair et en sombre.
7. Mettre à jour `docs/agent/documents-scan.md`.
8. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

Le scan (10, 11), l'OCR (12), les imports (13), l'export (15).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert.
- Tests verts : enregistrement qui fusionne, version reçue affichée, actions (archive, corbeille, masquage).
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`), avec un document d'essai créé par
  `SyncDebugReceiver`.

## Actions de l'utilisateur

Le sous-agent installe l'app et crée le document d'essai. Il s'arrête ensuite avec une liste numérotée de vérifications sur le Pixel 7,
qui couvre l'onglet et les cartes de 08 : pour chaque point, l'action à faire et le résultat attendu.

Exemples de points :

- segment « Documents » et carte du document d'essai ;
- ouvrir le document ;
- titre et texte mis en forme ;
- labels, couleur, rappel ;
- archive et corbeille ;
- masquer et démasquer ;
- recherche d'un mot du texte OCR ;
- document changé sur le PC pendant que l'éditeur est ouvert.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour installer sur
  le Pixel 7 et relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
