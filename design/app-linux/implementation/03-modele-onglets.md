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
2. Ce fichier, puis `design/app-linux/implementation.md` (décisions de l'utilisateur).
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
