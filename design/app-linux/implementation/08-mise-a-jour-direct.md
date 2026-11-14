# 08 Mise à jour en direct

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 07. Statut : tableau de la spec.

## Objectif

Tout ce que le nouveau cadre affiche suit la base et la synchro sans action de l'utilisateur : compteurs du menu, liste des étiquettes,
état de chaque appareil, titre, type et couleur des onglets, carte de la note ouverte, ligne des dates du document.

## À lire avant de commencer

1. `CLAUDE.md` : « Données (desktop) » (accès par `Flow`), « Synchronisation » (points sous-étapes 27 et 28), « Appairage et transport »,
   « Écran principal » ; `AGENTS.md`.
2. Ce fichier, `design/app-linux/implementation.md`, notes de 03 à 07.
3. Code : `desktop/…/desktop/main/MainModel.kt` (`OverviewSummary`), `sync/SyncService.kt` et `sync/DevicesScreen.kt` (état des
   appareils, `SyncProgress`), `integration/DesktopTray.kt` (état de la synchro par appareil dans le menu de la barre système : même
   source), le modèle des onglets de 03, `editor/NoteEditorState.kt` (`onStored`).
4. Tests : `desktop/src/test/…/main/MainModelTest.kt`, `sync/SyncSynchronisationTest.kt`, `sync/DevicesScreenTest.kt`, `MainScreenTest.kt`.

## Contexte utile

- Lire par les flux existants (`database.observeNotes`, `observe { … }`, états de `SyncService`) ; aucun accès à la base sur le fil de
  l'interface, aucun SQL hors de `NotesWriter` / couche de données. Si un compte manque (rappels par exemple), le dériver de ce qui est
  déjà observé avant d'ajouter une lecture ; une nouvelle requête reste une lecture simple, dans la couche de données, testée.
- États d'un appareil à montrer en bas du menu (texte court : « À jour », synchronisation en cours avec avancée, hors ligne, refus
  « indisponible »…) : reprendre les textes de l'écran « Appareils » ; aucun appareil appairé : à juger (ligne « Appareils » ou rien).
- Onglets : le titre change quand la note est renommée ailleurs (synchro, autre onglet) ; la couleur et le type suivent ; une note
  supprimée, envoyée à la corbeille, archivée ou masquée ailleurs : ce que décide le modèle de 03 se voit aussitôt.
- Une étiquette créée, renommée ou supprimée sur le téléphone apparaît, change ou disparaît du menu ; si l'étiquette affichée disparaît,
  revenir à Notes.
- Tester avec des écritures d'origine synchro (`writeBlocking(origin)` ou deux bases synchronisées comme `SyncSynchronisationTest`) et une
  horloge de test pour les dates.

## Tâches

1. Compteurs du menu (Notes, Listes, Rappels, chaque étiquette) et liste des étiquettes en direct.
2. État de chaque appareil en bas du menu, en direct.
3. Onglets, carte de la note ouverte et ligne des dates en direct.
4. Tests de chaque point avec des changements venus de la synchro.

## Hors périmètre

Changement du moteur de synchro ou du modèle des onglets (sauf défaut trouvé : le noter, et le corriger avec un test qui échoue d'abord,
règle de `CLAUDE.md`).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- Essai sans téléphone : app lancée sur un dossier d'essai (`--trial --sample-data`), notes changées par
  `--control 'note create …'` / `note update` / `note delete` : menu, onglets et colonne suivent (constaté par les tests ou par
  `captureWindow`, jamais par une capture d'écran du système).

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
