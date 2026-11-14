# 04 Cadre et menu latéral

> Sous-étape de [implementation](../implementation.md). Modèle : `opus` / `high`. Dépend de : 02, 03. Statut : tableau de la spec.

## Objectif

La fenêtre a les trois zones de la maquette : **menu à gauche**, **colonne des notes**, **panneau de l'éditeur** (seulement quand un
onglet est ouvert ; sinon la colonne prend toute la largeur, classe `.solo`). La navigation passe par le menu : plus d'onglets Notes /
Listes, de puces d'étiquettes ni de menu ⋮ principal. Les écrans secondaires s'ouvrent dans la zone de contenu. L'intérieur de la colonne
(05) et du panneau (06) peut rester provisoire, mais tout doit rester atteignable.

## À lire avant de commencer

1. `CLAUDE.md` : « Écran principal (desktop) » (navigation, puces de l'accueil comme Android, options d'affichage, raccourcis), « Notes
   masquées et verrouillage », « Réglages », « Rappels » ; `AGENTS.md`.
2. Ce fichier, `design/app-linux/implementation.md`, `implementation/correspondance-jetons.md`, notes de 02 et de 03 (interface du modèle
   des onglets).
3. `design/app-linux/maquette.html` (`.side`, `.content`, `.solo`, `.list`, `.pane`, la règle `@media (max-width:900px)`).
4. Code : `desktop/…/desktop/App.kt` (`WindowContent`, `handleShortcut`, `hasTabs`), `main/MainModel.kt` (`Screen`, `backStack`,
   `OverviewSummary`, `overviewType`, `hiddenType`, `DesktopFeatures`), `main/MainScreen.kt` (`NotesScreen`, `mainMenu`, `Filters`,
   `SecondaryBar`, `HiddenNotesBar`, `CollapsingTitle`), `main/LabelsScreen.kt`, `sync/DevicesScreen.kt`, `settings/SettingsScreen.kt`,
   `reminders/ReminderList.kt`, `lock/LockScreen.kt`.
5. Tests : `desktop/src/test/…/main/MainScreenTest.kt`, `MainModelTest.kt`, `MainScreenTesting.kt`, `HiddenNotesScreenTest.kt`,
   `reminders/RemindersScreenTest.kt`, `settings/SettingsScreenTest.kt`, `sync/DevicesScreenTest.kt`.

## Contexte utile

- Menu de la maquette, de haut en bas : Notes, Listes, Rappels (avec compteurs) ; « Étiquettes » (en-tête avec « + » et repli), une ligne
  par étiquette avec son compteur ; en bas : Archives, Corbeille, Notes masquées, Paramètres, séparateur, une ligne par appareil (nom,
  état : « À jour »…), qui ouvre « Appareils ».
- Règles à garder : « Rappels » seulement quand une note du dossier Notes (non masquée) a un rappel, ou que l'écran des rappels est
  affiché (`OverviewSummary.hasReminders`, comme Android) — sauf choix contraire, noté dans « Choix à vérifier » ; étiquettes cachées
  de la navigation (`labelsHiddenInNavigation`, réglage d'Android) absentes du menu ; pas de « Sans libellé ».
- Entrées du menu ⋮ principal d'aujourd'hui : « Modifier les étiquettes » (`edit_labels`), Archives, Corbeille, Notes masquées,
  Paramètres : chacune doit avoir sa place (la gestion des étiquettes : par exemple depuis l'en-tête « Étiquettes » ou le menu
  contextuel d'une étiquette, branché en 07).
- Notes masquées : mot de passe (polkit, `NotesLock`) puis leur liste dans la colonne, avec leurs propres filtres (notes, listes,
  archivées, corbeille) et leur recherche ; reverrouillées en les quittant.
- Défaut validé par l'utilisateur, à confirmer en fin de chantier : Paramètres, Appareils et la gestion des étiquettes s'ouvrent **à la
  place de la colonne et du panneau**, le menu restant visible ; leurs écrans gardent leur contenu (seul leur cadre change : plus de
  « Retour » si le menu suffit, à juger).
- Les compteurs existent en partie (`OverviewSummary.counts`, `labelCounts`) ; il manque au moins celui des rappels. Les afficher ici ;
  leur mise à jour en direct est vérifiée en 08.
- Fenêtre étroite : à choisir ici (menu replié en icônes, panneau à la place de la colonne avec un moyen de revenir…), noté dans « Choix à
  vérifier ».
- `DesktopFeatures` (drapeaux tous à `true`) : à garder ou retirer selon ce qui reste utile.

## Tâches

1. Cadre de la fenêtre en trois zones, avec les largeurs de la maquette (menu 232, colonne 420 quand le panneau est ouvert) en jetons.
2. Menu latéral avec les composants de 02 ; ligne active selon l'écran affiché.
3. Nouvelle navigation dans `MainModel` (destination du menu au lieu de l'onglet et de la puce ; écrans secondaires) ; retirer les
   onglets Notes / Listes, les puces et le menu ⋮ principal de la colonne ; garder la recherche (05 la met dans l'en-tête).
4. Écrans secondaires dans la zone de contenu ; écran de verrouillage sur toute la fenêtre.
5. Fenêtre étroite.
6. Adapter les tests d'écran et les images touchées (`./gradlew :desktop:recordRoborazziJvm`, regarder chaque image changée), ajouter des
   tests du menu (une destination par ligne, Rappels qui apparaît et disparaît, étiquette cachée, notes masquées avec mot de passe).

## Hors périmètre

Contenu de la colonne (05), du panneau (06), actions nouvelles des boutons du menu (« + », repli, menu contextuel : 07), état des appareils
en direct (08).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- Capture de la vraie fenêtre : `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.theme=dark` (base de capture vide :
  `rm -r desktop/build/tmp/capture-data`), regardée : cadre fidèle à la maquette.
- Chaque entrée de l'ancien menu ⋮ et des anciennes puces est atteignable (liste dans les notes du sous-agent).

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
