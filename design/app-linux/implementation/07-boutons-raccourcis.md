# 07 Boutons et raccourcis

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 05, 06. Statut : tableau de la spec.

## Objectif

Chaque bouton du nouveau cadre fait ce qu'il annonce, les raccourcis suivent les onglets, et ce qui ouvre une note depuis l'extérieur de
la fenêtre l'ouvre dans un onglet.

## À lire avant de commencer

1. `CLAUDE.md` : « Écran principal (desktop) » (raccourcis, souris), « Éditeur (desktop) » (raccourcis), « Bureau et paquet » (barre
   système, second lancement, `AppRequest`), « Rappels » (clic sur une notification) ; `AGENTS.md`.
2. Ce fichier, `design/app-linux/implementation.md`, notes de 03 à 06.
3. Code : `desktop/…/desktop/App.kt` (`handleShortcut`), `Main.kt` (`AppRequest`, `--new-note`, `--open-note`), `integration/AppWindows.kt`,
   `integration/DesktopTray.kt`, `reminders/ReminderService.kt`, `main/LabelsScreen.kt` (créer, renommer, supprimer une étiquette),
   `main/MainModel.kt`, `settings/AppSettings.kt`, `LaunchOptions.kt`.
4. Tests : `desktop/src/test/…/main/MainScreenTest.kt`, `editor/NoteEditorScreenTest.kt`, `integration/AppWindowsTest.kt`,
   `integration/DesktopTrayTest.kt`, `main/MainModelSettingsTest.kt`.

## Contexte utile

- Menu : « + » de l'en-tête « Étiquettes » crée une étiquette (dialogue de `LabelsScreen` réutilisé) ; repli des étiquettes gardé dans
  les réglages (clé propre au PC, préfixe `desktop`, ajoutée aux `keys` d'une section si elle doit s'exporter, à juger) ; menu contextuel
  d'une étiquette (clic droit : renommer, supprimer avec confirmation, cacher de la navigation, gérer les étiquettes) ; ligne d'un
  appareil → écran « Appareils ».
- Colonne : « Nouvelle note » / « Nouvelle liste » (Ctrl+N ; Ctrl+Maj+N : l'autre type) ; tri ; grille / liste.
- Raccourcis d'aujourd'hui à garder ou à adapter : Ctrl+F (recherche de la colonne ; dans l'éditeur, recherche dans la note), Ctrl+N,
  Ctrl+A, Suppr, Ctrl+Z (« Annuler » du snackbar ; dans l'éditeur, annuler), Ctrl+1 / Ctrl+2 (Notes / Listes), Échap, Alt+←, Ctrl+Q,
  Ctrl+S. Nouveaux : fermer l'onglet (Ctrl+W), onglet suivant / précédent (Ctrl+Tab, Ctrl+Maj+Tab, Ctrl+Pg.Suiv / Ctrl+Pg.Préc), clic du
  milieu sur un onglet. Échap dans l'éditeur ne ferme plus l'éditeur (ferme la recherche ou le panneau, puis rend le clavier à la colonne :
  à juger) ; Alt+← revient d'un écran secondaire.
- Le focus va où l'on s'attend : nouvelle note → titre (ou premier élément d'une liste) ; onglet activé → son texte.
- Ouvertures externes dans un onglet : « Nouvelle note » de la barre système, second lancement avec `--new-note` ou `--open-note`, clic
  sur la notification d'un rappel (note masquée : mot de passe d'abord), `captureWindow -Pcapture.note`.
- Textes : `stringResource`, chaînes de Notes Android quand elles existent ; sinon clés `desktop_*` dans
  `android/src/main/res/values/strings.xml` et `values-fr/strings.xml` (blocs « app PC »).

## Tâches

1. Brancher les boutons du menu, de la colonne et du panneau qui ne le sont pas encore (liste complète dans les notes).
2. Raccourcis des onglets et adaptation de `handleShortcut` ; raccourcis listés dans l'infobulle ou le texte d'accessibilité des boutons
   (comme « Nouvelle note (Ctrl N) » de la maquette).
3. Ouvertures externes dans un onglet.
4. Tests (souris, clavier, réglage du repli, ouvertures externes).

## Hors périmètre

Mise à jour en direct (08), documentation (09).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- Tableau, dans les notes, de chaque bouton et raccourci avec son test.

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
