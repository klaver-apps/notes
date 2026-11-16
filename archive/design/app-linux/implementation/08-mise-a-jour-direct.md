# 08 Mise à jour en direct

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 07. Statut : tableau de la spec.

## Objectif

Tout ce que le nouveau cadre affiche suit la base et la synchro sans action de l'utilisateur : compteurs du menu, liste des étiquettes,
état de chaque appareil, titre, type et couleur des onglets, carte de la note ouverte, ligne des dates du document.

## À lire avant de commencer

1. `CLAUDE.md` : « Données (desktop) » (accès par `Flow`), « Synchronisation » (points sous-étapes 27 et 28), « Appairage et transport »,
   « Écran principal » ; `AGENTS.md`.
2. Ce fichier, `archive/design/app-linux/implementation.md`, notes de 03 à 07.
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

- Mettre à jour : sa ligne du tableau de la spec (`archive/design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Ce qui a été fait

Le cadre suivait déjà la base presque partout (flux `observe…`) ; la sous-étape a **vérifié chaque point par des tests** et corrigé trois défauts.

- **Compteurs et étiquettes** (`MainModel.overview`, `labels`) : suivent déjà les écritures d'origine synchro. Rien à changer, tests ajoutés
  (`LiveUpdateModelTest`, `LiveUpdateScreenTest`, et par une vraie synchro `SyncSynchronisationTest.theMenuFollowsWhatThePhoneDoesThroughARealSynchronisation`).
  Le compte des rappels vient de `OverviewSummary.reminderCount` (déjà dérivé des notes observées, aucune nouvelle lecture).
- **Défaut 1, étiquette affichée renommée ou supprimée par le téléphone** (`MainModel.followLabelsOfTheDatabase`, `followLabels`) :
  l'écran `Screen.LabelNotes(ancien texte)` restait affiché sur une étiquette qui n'existait plus (liste vide, titre qui nomme rien),
  et le réglage « masquée de l'accueil » gardait l'ancien texte. Maintenant l'écran suit le **nouveau texte** (les étiquettes se
  reconnaissent par leur identité, qui ne change pas au renommage), ou revient à Notes si l'étiquette est supprimée ; le réglage suit
  de même. Branché dans le flux qui alimente `labels` (`onEach`), donc toute liste vue par l'interface a déjà été suivie. Test rouge
  avant : `theLabelShownFollowsItsRenaming…` et `aLabelHiddenFromHomeFollows…` (délai dépassé, l'écran ne bougeait pas), vert après ; chaque
  partie retirée une à une (écran, réglage) fait échouer son test (`LiveUpdateModelTest`, `LiveUpdateScreenTest`, test de synchro).
- **Défaut 2, ligne des dates qui reste à « Modifié à l'instant »** (note de 06) : `rememberNow` / `millisBeforeDatesChange`
  (`editor/EditorContent.kt`) relisent l'heure après une minute puis à chaque minuit (« à l'instant » → l'heure → « hier » → la date).
  Test rouge avant (`theDatesOfTheOpenNoteDoNotStayAtJustNow`, horloge de test + `mainClock.advanceTimeBy`), vert après ;
  `theLineOfTheDatesIsReadAgainAfterAMinuteThenAtEachMidnight` pour le calcul.
- **Défaut 3 (manque), état des appareils** : `shortStatus` (« À jour » / « Synchronisation… » / « Non connecté ») ne disait ni
  l'avancée du fichier ni un problème, et « Appareils » ne disait rien quand la liste des appareils ne se lit pas. Remplacé par
  `deviceShortStatus` (`NavigationMenu.kt`) : « À jour », « Synchronisation… », le pourcentage du fichier en cours, « Non connecté »,
  « À vérifier » (mise à jour à faire ou synchro coupée, détaillé par l'écran des appareils), et « Indisponible » sur la ligne
  « Appareils » quand `SyncState.devicesUnreadable` (nouveau paramètre `devicesUnreadable` de `NavigationMenu`, passé par `App.kt`).
  Deux chaînes ajoutées dans `strings.xml` (`desktop_sync_status_check`, `desktop_sync_status_unavailable`, en et fr).
  Test : `theDeviceRowsOfTheMenuFollowTheStateOfTheSynchronisation` (écrit après le code : c'est un ajout, pas une régression).
- **Onglets et carte de la note ouverte** : rien à changer (`tab.note`, `editors.activeNoteId`). Tests : titre, couleur, type, dossier
  (archivée : l'onglet reste), suppression (onglet fermé, carte disparue) venus du téléphone.
- **Documentation** : `docs/agent/desktop-ecran-principal.md` (paragraphe « Mise à jour en direct »), `docs/agent/desktop-editeur.md` (dates).

### Vérifications

Avec `export JAVA_HOME=~/android-studio/jbr`, le 16/11/2026 :

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck --continue` : **vert** (BUILD SUCCESSFUL ; 844 tests,
  aucune image changée).
- **Essai** : `--data-dir /tmp/notes-essai-08 --trial --sample-data --no-sync --capture … --capture-delay 15000`, puis pendant que la
  fenêtre était ouverte `--control 'note create {…"labels":["Voyage"]}'` : la capture du rendu de l'app montre Notes 10 (9 avant) et
  Voyage 3 (2 avant) sans autre action. Dossier d'essai supprimé. (Écriture locale, pas d'origine synchro : la synchro est couverte par
  `SyncSynchronisationTest` et les tests d'origine « téléphone ».)

### Problèmes et écarts

- Un premier jet suivait les étiquettes dans une coroutine à part : en charge (suite complète), elle pouvait lire sa première liste après
  le renommage et le manquer (test `theLabelShown…` en échec dans la suite complète, pas seul). Corrigé en le plaçant dans le flux de
  `labels` (voir ci-dessus).
- `android/translations.xlsx` modifié par l'outil de build : non commité.


## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Étiquette affichée renommée par le téléphone** : l'écran suit le nouveau nom (au lieu de revenir à Notes). Supprimée : retour à Notes. À changer dans `MainModel.followLabels`.
2. **Réglage « masquée de l'accueil »** : suit aussi le renommage et la suppression faits par le téléphone (comme le fait déjà un renommage local).
3. **Texte court d'un appareil** : « À jour » / « Synchronisation… » / pourcentage seul du fichier en cours (« 40 % ») / « Non connecté » / « À vérifier » pour toute synchro cassée (mise à jour à faire ou coupure ; le détail est sur l'écran Appareils, la ligne est trop étroite pour la phrase). Fonction `deviceShortStatus` dans `NavigationMenu.kt`.
4. **Aucun appareil appairé** : la ligne « Appareils » reste (comme avant, pour appairer), avec « Indisponible » seulement si le fichier des appareils ne se lit pas.
5. **Dates du document** : relues une fois par minute au début (« à l'instant » dure une minute), puis à chaque minuit ; pas de rafraîchissement chaque minute ensuite (le texte ne change pas). `millisBeforeDatesChange`.
6. **Note archivée ou envoyée à la corbeille par le téléphone** pendant qu'elle est ouverte : onglet gardé (décision de 03, vérifiée par un test), pas changé ici.

