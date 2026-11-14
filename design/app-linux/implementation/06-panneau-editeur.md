# 06 Panneau de l'éditeur

> Sous-étape de [implementation](../implementation.md). Modèle : `opus` / `high`. Dépend de : 03, 04. Statut : tableau de la spec.

## Objectif

Le panneau de droite suit la maquette : **barre d'onglets** (une note par onglet, du modèle de 03), **barre d'outils en haut** à la place
de la barre du bas de l'éditeur, et **document** centré (ligne des dates, titre, étiquettes, texte ou liste, pièces jointes). Toutes les
fonctions de l'éditeur actuel restent atteignables.

## À lire avant de commencer

1. `CLAUDE.md` : « Éditeur (desktop) », « Éditeur de listes (desktop) », « Pièces jointes (desktop) », « Rappels (desktop) » ;
   `AGENTS.md`.
2. Ce fichier, `design/app-linux/implementation.md`, `implementation/correspondance-jetons.md`, notes de 02, 03 et 04.
3. `design/app-linux/maquette.html` (`.pane`, `.tabs`, `.tab`, `.edbar`, `.doc`, `.chip`, `.edbody`).
4. Code : `desktop/…/desktop/editor/NoteEditor.kt` (`NoteEditorScreen`, `editorMenu`, `EditorTopBar`, `EditorBottomBar`, `EditorPanel`
   `FORMATTING` et `COLORS`, `EditorSearchBar`, `TitleField`), `EditorContent.kt`, `EditorPanels.kt`, `EditorDialogs.kt`,
   `EditorAttachments.kt`, `ImageViewer.kt`, `RecordAudioDialog.kt`, `list/ListEditor.kt`, `RichText.kt`, `App.kt` (place du snackbar
   au-dessus de la barre du bas).
5. Tests : `desktop/src/test/…/editor/NoteEditorScreenTest.kt`, `EditorScreenshotTest.kt`, `EditorAttachmentsScreenTest.kt`,
   `AttachmentsScreenshotTest.kt`, `list/` (écran et images `List_*`), `EditorTesting.kt`.

## Contexte utile

- Décisions de l'utilisateur : **fond du panneau à la couleur de la note** (comme aujourd'hui : `noteColor`, `noteInk`, couleurs du thème
  lisibles sur la couleur), contrairement à la maquette ; **aucun indicateur « non enregistré »** dans les onglets (ni disquette ni
  italique) : icône du type de note.
- Barre d'outils de la maquette : annuler, rétablir | gras, italique, barré, chasse fixe, lien | (à droite) épingler (actif quand
  épinglée), rappel…, couleur…, joindre…, plus d'options (⋮). Les boutons de mise en forme agissent comme les raccourcis (Ctrl+B, Ctrl+I,
  Ctrl+Maj+X, Ctrl+E, Ctrl+K) ; pour une liste, ils n'ont pas de sens (cachés ou inactifs, à juger).
- Ce que contient aujourd'hui le panneau « Aa » (`FORMATTING`) et la barre du bas (couleurs, « + » : images, fichier, enregistrement,
  « Lier une note ») doit avoir une place : barre d'outils, menu de « Joindre… », panneau des couleurs, ou ⋮. « Effacer la mise en forme »
  (Ctrl+M) aussi.
- Document : ligne des dates (« Modifiée … · créée … », aujourd'hui dans le menu ⋮ ; formats de date de l'app, textes de Notes), titre,
  puces des étiquettes (clic : dialogue des étiquettes) et puce « Étiquette » en pointillés (même dialogue), pastille du rappel, texte ou
  liste, images au-dessus du titre, fichiers sous le titre, enregistrements à la fin (placements d'aujourd'hui, à garder sauf raison).
- Plus de barre du haut avec « Retour » et titre compact : fermer = fermer l'onglet. La recherche dans la note (Ctrl+F) et la bulle des
  liens gardent leur comportement.
- Le snackbar ne se place plus au-dessus d'une barre du bas (`EDITOR_BOTTOM_BAR_HEIGHT`).
- Les tests ne touchent ni au presse-papiers, ni au navigateur, ni aux dialogues de fichiers, ni au micro (faux de `EditorTesting.kt`,
  `AttachmentTesting.kt`, `TestAudioDevices`).

## Tâches

1. Barre d'onglets (composants de 02) branchée sur le modèle de 03 : onglet actif, activer, fermer (bouton « × »).
2. Barre d'outils du haut ; retrait de la barre du bas et du panneau « Aa », chaque fonction replacée (liste dans les notes).
3. Document centré (640 px au plus) : dates, titre, étiquettes, texte ou liste, pièces jointes ; couleur de la note sur tout le panneau.
4. Éditeur de listes, recherche dans la note, visionneuse d'images, dialogues (rappel, étiquettes, export, suppression) dans le panneau.
5. Tests d'écran adaptés (souris, clavier), images `Editor_*`, `List_*`, `Attachments_*` refaites (clair, sombre) et regardées.

## Hors périmètre

Raccourcis des onglets et ouvertures externes (07), mise à jour en direct des onglets et des dates (08), règles du modèle des onglets (03).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`) ; en particulier `./gradlew :desktop:test --tests '*editor*'`.
- `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.note=5a3b1e00000000000000000000000001 -Pcapture.theme=dark` (base de
  capture vide) regardée : panneau fidèle à la maquette, à la couleur de la note.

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
