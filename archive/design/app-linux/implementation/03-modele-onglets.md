# 03 Onglets d'éditeurs

> Sous-étape de [implementation](../implementation.md). Modèle : `fable` / `high`. Dépend de : — (peut tourner à côté de 01-02 :
> fichiers disjoints). Statut : tableau de la spec.

## Objectif

Le PC sait tenir **plusieurs notes ouvertes à la fois**, une par onglet, sans jamais perdre une modification : l'état de chaque éditeur
vit dans un modèle hors de la composition (il survit au changement d'onglet), avec les règles d'enregistrement, de note tenue, de synchro,
de notes masquées et de verrouillage d'aujourd'hui. L'interface des onglets vient en 06 ; ici, le modèle, ses tests, et l'app qui
continue de marcher avec l'interface actuelle (l'éditeur affiché étant l'onglet actif).

## À lire avant de commencer

1. `CLAUDE.md` : « Éditeur (desktop) », « Éditeur de listes (desktop) », « Synchronisation » (points « Note ouverte dans un éditeur
   (sous-étape 27) » et « Ordre des versions d'une note (sous-étape 28) »), « Notes masquées et verrouillage (desktop) », « Arrêt avec
   fenêtre » ; `AGENTS.md`.
2. Ce fichier, puis `archive/design/app-linux/implementation.md` (décisions de l'utilisateur).
3. `archive/app-linux-synchro/10-desktop-editeur-texte.md`, `27-note-ouverte-actualisee.md`, `28-relecture-note-ouverte.md`.
4. Code : `desktop/…/desktop/editor/NoteEditor.kt` (fonction `NoteEditor` : état créé par `remember(screen)`, fermé par
   `DisposableEffect`, observation de la base), `editor/NoteEditorState.kt`, `editor/EditorStore.kt`, `main/MainModel.kt` (`Screen.Editor`,
   `EditorSession`, `PendingWrites`, pile `backStack`, ouverture des notes, `onEditorEvent`), `App.kt`, `Main.kt` (attente de
   `PendingWrites` à l'arrêt), `lock/NotesLock.kt`, `data/NotesAccess.kt` (`database.editing`).
5. Tests : `desktop/src/test/…/editor/NoteEditorStateTest.kt`, `NoteEditorScreenTest.kt`, `main/MainModelTest.kt`,
   `main/HiddenNotesModelTest.kt`, `sync/SyncSynchronisationTest.kt` (`aNote…`).

## Contexte utile

- Décision de l'utilisateur : enregistrement **1 s après le dernier changement, par Ctrl+S et en quittant un onglet** (autre onglet
  activé, onglet fermé, autre écran ouvert à la place de l'éditeur, fenêtre fermée, app quittée) ; **aucun indicateur « non
  enregistré »** dans l'interface.
- Règles à garder pour chaque éditeur, quel que soit le nombre d'onglets : la note n'est tenue (`database.editing.begin/end`) que pendant
  qu'elle a des changements non enregistrés ; ce que la base reçoit pour une note ouverte (synchro, commande d'essai, action de l'écran
  principal) est fusionné dans son éditeur, **même dans un onglet inactif** ; un enregistrement n'écrase jamais une version écrite depuis
  (`EditorStore.save`) ; une version de la base plus ancienne que celle de l'éditeur est ignorée (`baseRevision`) ; note neuve créée
  seulement une fois non vide, note vidée puis fermée supprimée ; dates par `Note.datedForSave`.
- La dernière écriture d'un éditeur fermé passe par `PendingWrites`, attendu par `Main.kt` avant de fermer les données : vrai aussi pour
  N onglets fermés d'un coup (fenêtre fermée, Ctrl+Q, « Quitter » de la barre système, verrouillage).
- Notes masquées : reverrouillées (sortie de leurs écrans, fenêtre réduite ou fermée, 2 min sans usage, app verrouillée), leurs écrans et
  l'éditeur ouvert depuis eux sont quittés : avec les onglets, **les onglets de notes masquées se ferment** (après enregistrement). Une note
  masquée depuis un onglet (« Masquer ») : à décider (fermer l'onglet, ou le garder tant que les notes masquées sont déverrouillées).
  Leurs images ne restent pas en mémoire (`hiddenImages`).
- App verrouillée : la fenêtre ne montre que `LockScreen` ; ce que deviennent les onglets (gardés, enregistrés, fermés) est à décider,
  sans jamais montrer une note masquée après déverrouillage de l'app seule.
- Note supprimée ou envoyée à la corbeille ailleurs (synchro, sélection de la colonne) : `EditorEvent.NoteGone` ferme aujourd'hui
  l'éditeur.
- Lien vers une note (`note://<identité>/<TYPE>`) : aujourd'hui l'éditeur de la note liée s'empile (« Retour » revient) ; avec les
  onglets, il s'ouvre dans un onglet (ou active le sien).
- Ouvertures externes (barre système « Nouvelle note », `--new-note`, `--open-note`, clic sur une notification de rappel, `AppRequest`) :
  elles passeront par ce modèle (branchées en 07).
- Les commandes d'essai `--control` et `captureWindow -Pcapture.note=<identité>` doivent continuer de marcher.

## Choix techniques

À la charge du sous-agent : la forme du modèle des onglets (classe, place dans `MainModel` ou à côté, `StateFlow` exposés), le cycle de vie
des `NoteEditorState` hors composition (portée de coroutines, observation de la base pour chaque onglet ouvert, fermeture), ce qui
remplace `Screen.Editor` et la pile pour l'éditeur (en gardant une interface utilisable par 04 et 06), l'enregistrement en quittant un
onglet, une note ouverte une seule fois (activer l'onglet existant), une limite éventuelle du nombre d'onglets, le sort des onglets au
verrouillage et au masquage, et ce que devient « Retour » de l'éditeur. Les exposer dans « Notes du sous-agent » (choix retenu, options
écartées et pourquoi, risques) ; les plus structurants vont aussi dans « Choix à vérifier avec l'utilisateur en fin d'étape ».

## Interfaces avec les autres sous-étapes

- 04 (cadre) : savoir s'il y a des onglets ouverts (colonne seule ou colonne + éditeur), fermer ou garder les onglets quand un écran
  secondaire (Paramètres, Appareils) prend la zone de contenu.
- 06 (panneau) : liste des onglets (identité, titre, type, couleur, masquée ou non), onglet actif, `NoteEditorState` de l'onglet actif,
  actions ouvrir / activer / fermer / suivant / précédent.
- 05 et 08 : identité de la note de l'onglet actif (carte mise en évidence).
- 07 : ouvrir une note, une note neuve (type, étiquette de l'écran courant), ouvertures externes.

## Tâches

1. Concevoir et écrire le modèle des onglets et y déplacer la vie des éditeurs (aujourd'hui dans la composition).
2. Enregistrement en quittant un onglet, et toutes les règles ci-dessus pour N éditeurs.
3. Garder l'app utilisable avec l'interface actuelle (un éditeur plein écran montrant l'onglet actif) jusqu'à 06 ; adapter les tests
   existants qui en dépendent sans perdre ce qu'ils vérifient.
4. Tests sans interface (et, au besoin, avec la vraie base `NotesStorage.open` d'un dossier temporaire), au minimum : trois onglets
   modifiés puis app quittée (tout est écrit, `PendingWrites`) ; changement d'onglet qui enregistre ; version reçue de la synchro pour une
   note d'un onglet inactif, avec et sans changements non enregistrés (fusion, rien de perdu) ; note supprimée par la synchro (onglet
   fermé) ; même note ouverte deux fois (un seul onglet) ; note neuve fermée vide (rien créé) ; notes masquées reverrouillées (onglets
   fermés, images oubliées) ; app verrouillée ; lien `note://`. Chaque test lancé d'abord sur une version où la règle manque, pour voir
   qu'il échoue (règle du dépôt), quand c'est possible.

## Hors périmètre

L'interface des onglets et de la barre d'outils (06), le cadre (04), les raccourcis (07).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`) ; `./gradlew :desktop:test --tests '*SyncSynchronisationTest*' --tests '*editor*'
  --tests '*main*' --tests '*lock*'` en particulier.
- L'app se lance (`./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-onglets --trial --sample-data --no-sync"` le temps d'un
  essai rapide, puis fenêtre refermée) et une note s'ouvre, se modifie et s'enregistre comme avant.
- Notes du sous-agent : le modèle et son interface décrits pour 04, 06, 07, 08.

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

- **`EditorTabs`** (`desktop/…/desktop/editor/EditorTabs.kt`, nouveau) : les notes ouvertes, une par onglet (`EditorTab`). Le
  `NoteEditorState` de chaque onglet vit là, **hors de la composition**, dans une portée de coroutines à lui (enfant de celle de la
  fenêtre, annulée à la fermeture de l'onglet) : affiché ou non, il enregistre (1 s après le dernier changement) et suit sa note en base
  (`EditorStore.observe` → `NoteEditorState.onStored`, lancé par `EditorTabs.watch` ; pour une note neuve, dès qu'elle est créée).
- **`MainModel.editors`** : le modèle des onglets de la fenêtre. `Screen.Editor` et `EditorSession` sont **retirés** : l'éditeur n'est
  plus un écran de la pile, les onglets existent quel que soit l'écran. `newNote`, `openNote(StoredNote)`, `openNote(id)` (lien
  `note://`) et `openReminderNote` ouvrent ou activent un onglet ; `closeEditors()` ferme tout (fenêtre fermée, app quittée).
- **`NoteEditorState.saveNow()`** (nouveau) : enregistre tout de suite, sans attendre (onglet quitté, app verrouillée).
- **`NoteEditor(model, tab)`** : le composable ne crée plus l'état (`remember(screen)`), ne le ferme plus (`DisposableEffect`) et
  n'observe plus la base (`LaunchedEffect`) : il affiche `tab.state`. Ses actions « Retour », Échap, déplacer, masquer, supprimer
  définitivement ferment l'onglet (`model.editors.close(tab)`).
- **Interface actuelle gardée** (`App.kt`) : tant qu'un onglet est affiché, l'éditeur couvre l'écran et montre l'onglet actif
  (`key(tab.key)`) ; `NotesWindow` appelle `model.closeEditors()` quand elle quitte la composition (`DisposableEffect`), ce qui remplace
  la fermeture de l'éditeur par la composition ; `handleShortcut` met en attente les raccourcis de l'écran du dessous pendant qu'un
  onglet est affiché (Ctrl+F, Ctrl+A, Ctrl+1 / 2, Échap).
- **Tests** : `EditorTabsTest` (14, modèle sans interface, vraie base, horloge de test : le temps ne passe que si le test le
  demande), `EditorTabsScreenTest` (5, fenêtre hors écran), 3 tests ajoutés à `SyncSynchronisationTest` (vraie synchro, téléphone joué
  par un second dossier), tests existants adaptés (`MainModelTest`, `MainScreenTest`, `HiddenNotesModelTest`,
  `HiddenNotesScreenTest`, `NoteEditorScreenTest`, `RemindersScreenTest`) : ce qu'ils lisaient dans `Screen.Editor` se lit dans
  `model.editors.active`.
- **Documentation** : `docs/agent/desktop-editeur.md` (onglets, enregistrement), `desktop-ecran-principal.md` (navigation),
  `desktop-notes-masquees-verrouillage.md`, `synchronisation.md`, `AGENTS.md` (éditeur du PC).

### Le modèle et son interface (pour 04, 06, 07, 08)

`MainModel.editors : EditorTabs` (fonctions appelées sur le fil de l'interface) :

| Besoin | Interface |
| ------ | --------- |
| Y a-t-il des onglets ? (04 : colonne seule ou colonne + éditeur) | `editors.tabs : StateFlow<List<EditorTab>>`, `editors.active : StateFlow<EditorTab?>` (`null` : aucun) |
| Onglet (06) | `EditorTab.key` (identité stable de l'onglet, clé de `key()` et des listes), `.state` (`NoteEditorState`), `.noteId` (`null` tant qu'une note neuve n'est pas créée), `.note` (titre, `type`, `color`, `hidden`, `folder` : état Compose, un composable qui le lit est recomposé quand la note change, onglet affiché ou non) |
| Carte de la note ouverte (05, 08) | `editors.activeNoteId : StateFlow<String?>` |
| Ouvrir (05, 07) | `model.openNote(stored)`, `model.openNote(id)` (suspend, `false` et message si la note n'existe pas), `model.newNote(type)` (étiquette et « masquée » de l'écran courant), `model.openReminderNote(id)` ; directement : `editors.open(id, note)`, `editors.openNew(draft)` (`null` : note masquée refusée, notes masquées verrouillées) |
| Activer, suivant, précédent (06, 07) | `editors.activate(tab)`, `editors.activateNext()`, `editors.activatePrevious()` (font le tour) |
| Fermer (06, 07) | `editors.close(tab)`, `editors.closeActive()`, `editors.closeAll()` / `model.closeEditors()` |
| Écran secondaire à la place de l'éditeur (04) | `editors.saveAll()` (onglets gardés, enregistrés tout de suite) ou `editors.closeAll()` |
| Onglet d'une note | `editors.tabOf(id)` |

À savoir pour la suite :

- **04** : `MainModel.back()` ferme d'abord l'onglet affiché (l'éditeur couvre l'écran) ; à revoir quand l'éditeur a son panneau
  (`back()` ne devrait plus toucher aux onglets). `App.kt` : `if (tab != null) NoteEditor(...) else écran` et `handleShortcut`
  (`editing`) sont l'interface provisoire à remplacer. `NotesWindow` doit garder `DisposableEffect(model) { onDispose {
  model.closeEditors() } }` : c'est lui qui lance les derniers enregistrements à la fermeture de la fenêtre.
- **06** : ne jamais créer de `NoteEditorState` dans un composable. L'état d'interface de `NoteEditorScreen` (défilement, panneau
  ouvert, dialogues, `AttachmentsController` et ses miniatures) reste dans la composition : il repart de zéro à chaque activation d'un
  onglet (défilement en haut ; un import de pièce jointe en cours est annulé si l'onglet est quitté). Pour les garder d'un onglet à
  l'autre, les monter dans `EditorTab`. `newNote = remember(tab) { state.id == null }` décide du focus à l'affichage.
- **07** : `Main.kt` (`openNewNote`, `openReminderNote`) revient encore à un écran racine avant d'ouvrir : sur un écran secondaire,
  `back()` ferme d'abord les onglets un à un ; sur un écran racine, les onglets restent. À brancher directement sur
  `model.newNote` / `openReminderNote` sans `back()`. Ctrl+N depuis l'éditeur ouvre déjà un nouvel onglet sans fermer le précédent.
- **08** : rien à ajouter au modèle pour que les onglets suivent la base : `tab.note` suit déjà la synchro pour chaque onglet. Ce que
  le modèle décide : note supprimée définitivement ailleurs → onglet fermé ; archivée ou mise à la corbeille ailleurs → onglet gardé,
  il suit (lecture seule dans la corbeille, comme une note ouverte depuis la corbeille) ; masquée ailleurs → onglet fermé si les notes
  masquées sont verrouillées.

### Choix techniques

- **Classe à part, dans `editor/`, tenue par `MainModel`** (`MainModel.editors`), plutôt que des fonctions de plus dans `MainModel`
  (1 200 lignes) : testable seule (`aTabOnANoteHiddenElsewhereWaitsForTheListsBeforeItCloses`), et 06 n'a besoin que d'elle. Écarté :
  un modèle créé par `NotesApp` à côté de `MainModel` (le verrou, les messages et les listes sont dans `MainModel`).
- **`Screen.Editor` retiré** plutôt que gardé comme marqueur dans la pile : pile et onglets auraient dû rester d'accord (source de
  défauts), et 04 l'aurait retiré de toute façon. L'interface provisoire en découle : éditeur affiché ⇔ `editors.active != null`.
- **Portée par onglet** (`SupervisorJob` enfant de la portée de la fenêtre) : fermer l'onglet annule son observation ; son dernier
  enregistrement passe par `PendingWrites` (`NoteEditorState.close`), comme avant. Risque connu et couvert : si la portée de la fenêtre
  est annulée sans `closeEditors()`, la dernière seconde de frappe n'est pas écrite ; `NotesWindow` l'appelle, et
  `EditorTabsScreenTest.theWindowClosedSavesEveryTab` le vérifie.
- **Enregistrement en quittant un onglet** : `activate` appelle `saveNow()` sur l'onglet quitté (fermer un onglet passe par `close`).
  « Autre écran à la place de l'éditeur » n'existe pas encore dans l'interface provisoire : `saveAll()` est prêt pour 04.
- **Une note, un onglet** : `open` active l'onglet existant (`tabOf`). Une note neuve encore vide laisse sa place à la note neuve
  suivante (pas d'onglets vides empilés par Ctrl+N répété).
- **Pas de limite** du nombre d'onglets : chaque onglet coûte une lecture de sa note à chaque changement de la base, négligeable ; la
  barre d'onglets de 06 devra défiler.
- **Onglet fermé → onglet affiché juste avant** (ordre d'usage), pas le voisin : un lien `note://` ouvert puis fermé revient à la note
  d'origine (ce que faisait « Retour » avec la pile).
- **Notes masquées** : verrouillées, aucune ne s'ouvre (`open` renvoie `null`) ; reverrouillées, leurs onglets se ferment après
  enregistrement (`closeHidden`, depuis `MainModel.leaveHiddenNotes`) ; « Masquer » / « Ne plus masquer » depuis un onglet le ferme
  (comme avant, avec « Annuler ») ; note masquée **ailleurs** (téléphone, sélection) pendant qu'elles sont verrouillées : onglet fermé,
  une fois que la liste affichée ne la montre plus (`MainModel.awaitUnlisted`, 2 s au plus). Sans cette attente, l'écran sous
  l'éditeur pourrait être dessiné avec une liste pas encore à jour, et la miniature de la note relue puis gardée en mémoire
  (raisonnement sur l'ordre des deux lectures de la base, pas un défaut observé : précaution).
- **App verrouillée** : tous les onglets sont enregistrés aussitôt (`saveAll`) et **gardés** ; ceux des notes masquées sont fermés
  (le verrouillage de l'app reverrouille les notes masquées). Au déverrouillage, l'onglet actif revient tel quel. Avant, l'éditeur
  était fermé puis recréé depuis la note de l'écran : même effet visible.
- **« Retour »** : ferme l'onglet affiché (provisoire, voir 04).

### Tests : chaque règle retirée fait échouer son test

Chaque règle a été retirée le temps d'un essai (`:desktop:test --tests '*EditorTabs*' --tests '*SyncSynchronisationTest.aNote*'`), puis
remise :

| Règle retirée (le temps de l'essai) | Tests qui échouent alors |
| ----------------------------------- | ------------------------ |
| `closeAll` ne ferme qu'un onglet | `threeTabsChangedThenTheAppIsQuitEverythingIsWritten`, `theWindowClosedSavesEveryTab` |
| pas d'enregistrement en quittant un onglet (`activate`) | `leavingATabSavesItAtOnce`, `aLinkToANoteOpensItInATabAndSavesTheOneLeft`, `aNewNoteIsCreatedOnceItHasContentThenFollowedAsTheOthers` |
| pas d'observation de la base à l'ouverture (`watch`) | 9 tests, dont `aChangeOfTheDatabaseIsMergedIntoATabNotShownAndNothingTypedIsLost`, `aNoteInATabNotShownShowsAChangeOfThePhoneAtOnce`, `aNoteInATabNotShownChangedOnBothSidesLosesNothing`, `aNoteDeletedOnThePhoneClosesItsTab`, `theEditorOfATabGoesOnWhileAnotherTabIsShown` |
| une note déjà ouverte ouvre un second onglet | `aNoteOpenedTwiceHasOneTab`, `aLinkToANoteOpensItInATabAndSavesTheOneLeft` |
| les notes neuves vides s'empilent | `aNewNoteClosedEmptyCreatesNothingAndNewNotesInARowDoNotPileUp` |
| onglets des notes masquées gardés au reverrouillage | `hiddenNotesLockedAgainCloseTheirTabsSaved`, `aNoteHiddenElsewhereWhileTheyAreLockedClosesItsTabAndItsImagesAreForgotten`, `theLockedAppShowsNoTabThenGivesThemBackButThoseOfTheHiddenNotes` |
| note masquée ailleurs : onglet gardé | `aNoteHiddenElsewhereWhileTheyAreLockedClosesItsTabAndItsImagesAreForgotten`, `aNoteHiddenByThePhoneWhileOpenClosesItsTabAndItsImagesAreForgotten`, `aTabOnANoteHiddenElsewhereWaitsForTheListsBeforeItCloses` |
| app verrouillée : pas d'enregistrement (`saveAll`) | `theAppLockedSavesEveryTabAndKeepsThemButThoseOfTheHiddenNotes` |
| `NotesWindow` ne ferme pas les onglets en partant | `theWindowClosedSavesEveryTab` |
| note supprimée définitivement : onglet gardé | `aNoteDeletedForGoodElsewhereClosesItsTabAndANoteMovedKeepsIt`, `aNoteDeletedOnThePhoneClosesItsTab` |
| note neuve créée : pas suivie en base | `aNewNoteIsCreatedOnceItHasContentThenFollowedAsTheOthers` |
| note masquée ouverte alors qu'elles sont verrouillées | `hiddenNotesLockedAgainCloseTheirTabsSaved` |
| fermeture sans attendre les listes (`awaitUnlisted`) | `aTabOnANoteHiddenElsewhereWaitsForTheListsBeforeItCloses` |
| onglet fermé : le dernier de la barre au lieu du précédent | `theTabClosedGivesBackTheOneShownBeforeIt` |

Deux tests ne prouvaient rien à leur premier jet et ont été refaits : celui du verrouillage de l'app passait sans la règle (la note
avait déjà été enregistrée en quittant son onglet : le texte est maintenant tapé après le dernier changement d'onglet), et celui de
l'onglet fermé ne distinguait pas « précédent » de « dernier ». Non couvert par un essai de ce genre : le lien `note://` cliqué dans la
fenêtre (`NoteEditorScreenTest.aLinkToANoteOpensTheNote`, adapté : la note liée s'ouvre dans un second onglet, « Retour » revient au
premier) et `EditorTabsScreenTest.theLockedAppShowsNoTabThenGivesThemBackButThoseOfTheHiddenNotes` pour sa partie « enregistré
aussitôt » : ce test de fenêtre passe aussi sans `saveAll` (constaté ; sans doute parce que l'enregistrement à 1 s y finit par
passer, non vérifié). La règle est prouvée par le test du modèle, où le temps ne passe pas.

### Vérifications

Avec `export JAVA_HOME=~/android-studio/jbr`, le 16/11/2026, sur le code de ce commit :

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck --continue` :
  - `:desktop:test` : **784 tests, 0 échec** (dont `*SyncSynchronisationTest*`, `*editor*`, `*main*`, `*lock*`) ;
  - `:desktop:verifyRoborazziJvm` : vert, aucune image changée (l'interface ne change pas) ;
  - `:desktop:check` (`checkArdoiseSources`) : vert ;
  - `ktfmtCheck` : vert pour les sources et les tests des trois modules ; **un échec qui ne vient pas de cette sous-étape** :
    `:desktop:ktfmtCheckScripts` sur `desktop/build.gradle.kts`, fichier non touché ici (dernier commit qui le modifie : `4d2a2974`,
    avant ce chantier ; la sous-étape 02 l'a constaté aussi). Non corrigé : hors de mes fichiers.
- Mes fichiers Kotlin formatés par `:desktop:ktfmtPrecommit --include-only=…` (pas `ktfmtFormat` sur tout le dépôt : l'autre agent
  travaillait dans `desktop/`).
- **Essai de l'app** (dossier d'essai `/tmp/notes-essai-onglets`, supprimé ensuite ; lanceur `desktop/build/launcher/notes-desktop`,
  fenêtre de capture qui ne prend pas le clavier et se ferme seule) : `--trial --sample-data --no-sync --open-note <note 1> --capture`,
  puis pendant qu'elle était ouverte `--control "window open-note <note 8>"` (second onglet, affiché) et `--control "note update …"`
  sur les deux notes. Constaté : le journal dit deux fois « Note ouverte : version changée en base montrée dans l'éditeur » (l'onglet
  affiché et celui qui ne l'est pas), la capture de la fenêtre (rendu de l'app, jeu d'essai) montre la seconde note avec son nouveau
  titre et son nouveau texte, arrêt propre (code 0, pas d'« Arrêt avant la fin d'un enregistrement »). **Non essayé dans la vraie
  fenêtre** : la frappe au clavier et les clics (je ne pilote pas le bureau) ; ils sont couverts par les tests de fenêtre hors écran
  (`NoteEditorScreenTest`, `EditorTabsScreenTest`, `ListEditorScreenTest`…). `./gradlew :desktop:run` n'a pas été utilisé : sa fenêtre
  prend le clavier et ne se referme pas seule.

### Problèmes et écarts

- Les sections de `CLAUDE.md` citées par ce fichier (« Éditeur (desktop) »…) sont depuis le commit `4d2a2974` dans `docs/agent/` : lues
  là.
- Ce fichier dit que `EditorEvent.NoteGone` ferme l'éditeur pour une note « supprimée ou envoyée à la corbeille » ; dans le code, seule
  la suppression définitive le faisait. Comportement gardé (voir les choix à vérifier).
- Un premier jet du test `aNoteHiddenByThePhoneWhileOpen…` échouait pour une raison sans rapport avec les onglets : le clic au centre
  de la carte « Week-end à la mer » tombait sur le bouton « Nouvelle note ». Le test ouvre la note par le modèle.
- **Défaut possible, ancien, non corrigé ici** (`main/Thumbnails.kt`, hors périmètre ; vu en lisant le code, **pas reproduit par un
  test**) : `load` range son résultat dans le cache après la lecture, sans regarder si `forget` est passé entre-temps. L'image d'une
  note qui vient d'être masquée pourrait donc rester en mémoire jusqu'à ce que d'autres images la poussent dehors (fenêtre de quelques
  millisecondes, par exemple « Masquer » depuis l'éditeur, qui redessine la liste avant l'écriture). À confirmer puis traiter à part,
  avec un test qui échoue d'abord.
- Travail en parallèle : la compilation des tests a échoué deux fois à cause des fichiers en cours de l'autre agent
  (`ardoise/ArdoiseDesktopComponentsTest.kt`), relancée ensuite sans changement de ma part.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Onglet fermé** : l'onglet affiché juste avant revient (ordre d'usage, comme VS Code), pas l'onglet voisin. À changer dans
   `EditorTabs.close` (`recent`).
2. **Nouvel onglet** : placé à la fin de la barre (pas à côté de l'onglet actif). `EditorTabs.add`.
3. **Pas de limite** du nombre d'onglets. Une limite se poserait dans `EditorTabs.add` (fermer le moins récent, enregistré).
4. **App verrouillée** : onglets enregistrés et gardés, retrouvés au déverrouillage ; ceux des notes masquées fermés. Pour tout
   fermer : `editors.closeAll()` à la place de `saveAll()` dans `MainModel` (`init`).
5. **« Masquer » / « Ne plus masquer » depuis un onglet** : l'onglet se ferme, avec « Annuler » (comme aujourd'hui). L'autre option
   (le garder tant que les notes masquées sont déverrouillées) se ferait dans `NoteEditor.kt` (`onHide`).
6. **Note masquée ailleurs** (téléphone, sélection de la colonne) pendant que les notes masquées sont verrouillées : son onglet se
   ferme, enregistré. Déverrouillées : il reste jusqu'au reverrouillage. `EditorTabs.watch`.
7. **Note archivée ou mise à la corbeille ailleurs** : son onglet reste ouvert et la suit (lecture seule dans la corbeille) ; seule la
   suppression définitive le ferme. `EditorTabs.watch` pour fermer aussi à la corbeille.
   **Changé en 11** (décision de l'utilisateur du 16/11) : une note que l'**utilisateur** met lui-même à la corbeille sur le PC (sélection de la
   colonne, menu ⋮ de l'éditeur) ferme son onglet, après enregistrement (`MainModel.move`) ; mise à la corbeille par la synchro, ou archivée,
   elle garde son onglet comme décrit ci-dessus.
8. **Note neuve encore vide** : remplacée par la note neuve suivante (pas d'onglets vides empilés). `EditorTabs.openNew`.
9. **Fenêtre fermée, app restée dans la barre système** : les onglets sont fermés (enregistrés) ; la fenêtre rouverte n'en a aucun
   (« onglets gardés d'un lancement à l'autre » est hors périmètre, mais ce cas-ci se voit sans relancer l'app).
10. **Interface provisoire, jusqu'à 04 et 06** : « Retour », Échap et Alt+← ferment l'onglet affiché ; Ctrl+N depuis l'éditeur ouvre
    un nouvel onglet sans fermer le précédent (avant : l'éditeur ouvert était fermé).
