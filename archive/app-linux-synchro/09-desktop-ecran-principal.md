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
   [08](08-design-compose.md) (thème, composants)
4. Android, sous `android/src/main/java/com/klaver/notes/presentation/` : `activity/main/MainActivity.kt`,
   `activity/main/fragment/` (`NotesFragment`, `NotesOverviewFragment`, `OverviewPageFragment`, `ArchivedFragment`, `DeletedFragment`,
   `DisplayLabelFragment`, `UnlabeledFragment`, `LabelsFragment`, `SearchFragment`), `view/main/BaseNoteVH.kt`, `view/main/sorting/`,
   `viewmodel/main/`

## Contexte utile

- Apparence : proche d'Android, avec le design commun (08) ; le Pixel 7 sert de référence (captures permises ; créer les notes nécessaires).
  Maquette : `archive/design/redesign/maquette-v2.html`.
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

### Ce qui a été fait (2026-11-12)

La fenêtre de l'app PC affiche maintenant les notes, comme l'écran principal de Notes Android (design commun, structure d'un écran
racine) adapté à une fenêtre de bureau : grand titre « Notes » qui se replie quand les cartes défilent (molette comprise), barre
de recherche en pilule (« Affichage et tri », menu ⋮), sélecteur Notes / Listes avec leurs nombres, puces des étiquettes de
l'onglet, sections « Épinglé », « Autres · par date de création », « Éléments archivés », cartes en grille (autant de colonnes
que la fenêtre en permet, 240dp au moins) ou en une colonne de lecture, « Nouvelle note » / « Nouvelle liste » en bas à droite.
`Main.kt` passe le `NotesStorage` à `NotesApp` ; tout est lu par les `Flow` de la base (06), donc une note reçue par la synchro
(07) apparaît aussitôt (testé en écrivant dans la base sans passer par l'écran).

Fichiers (`desktop/src/main/kotlin/com/klaver/notes/desktop/`) :

| Fichier | Contenu |
| --- | --- |
| `main/MainModel.kt` | `MainModel` : pile d'écrans (`Screen`), onglet, recherche (mot, dossier), `DisplayOptions` / `CardOptions`, sélection, actions groupées avec « Annuler » (`Feedback`), confirmations (`Confirmation`), étiquettes, création et enregistrement des notes ; `DesktopFeatures` (13, 14, 17) |
| `main/MainScreen.kt` | Écrans de notes : grand titre repliable, barre de recherche, menu « Affichage et tri », menu ⋮, barre des archives et de la corbeille, liste (grille décalée `LazyVerticalStaggeredGrid`), puces, en-têtes de sections, écrans vides, dialogues de confirmation |
| `main/NoteCard.kt` | Carte d'une note (équivalent de `BaseNoteVH`) : image (16:9, nombre d'images), titre, texte mis en forme (gras, italique, chasse fixe, barré, liens), éléments de liste (cases, sous-tâches, « +N éléments », progression), étiquettes (2 puis « +N »), fichiers joints, date du tri (option), extrait autour du mot cherché surligné, sélection |
| `main/NoteSections.kt` | Règles pures : sections (`sectioned`), extrait de recherche (`searchSnippet`, ±100 caractères comme Android), ordre des éléments d'une carte (cochés en bas, `storedLayout`), couleurs des notes (variante sombre de la palette, variante calculée d'une couleur perso), encre lisible sur une couleur |
| `main/SelectionBar.kt` | Barre de sélection (Fermer, nombre, actions du dossier, menu), dialogue des couleurs, dialogue des étiquettes (cochées, « − » si une partie des notes, filtre, « Créer « … » ») |
| `main/LabelsScreen.kt` | Gestion des étiquettes : nombre de notes, clic = renommer, menu (Renommer, Monter, Descendre, Supprimer), poignée à glisser, « Nouveau libellé », dialogues |
| `main/Thumbnails.kt` | Images des cartes : déchiffrées, réduites à 720 px de large hors du fil de l'interface, gardées (96 dernières) |
| `editor/DraftEditor.kt` | **Éditeur provisoire** (remplacé par la 10) : titre, texte (mise en forme gardée et déplacée avec le texte, `follow`), ou éléments d'une liste (case, texte, retirer, ajouter) ; enregistre 0,4 s après chaque changement et en quittant ; une note neuve n'est créée qu'une fois non vide |
| `App.kt` | `NotesApp(darkTheme, storage, sync, showDevices, shortcuts)`, `NotesWindow` (tests), écrans, snackbars, raccourcis clavier (`AppShortcuts`, aussi branchés sur la fenêtre pour quand rien n'a le focus) |
| `Main.kt`, `LaunchOptions.kt` | `storage` passé à la fenêtre, option `--theme system|light|dark`, taille minimale 400×360 |
| `ardoise/` (08, étendus) | `ArdoiseCard(contentPadding, contentColor)` (image d'un bord à l'autre), `ArdoiseMenuItem(checked, header)` (menu à cocher, titre de groupe), `ArdoiseDialog` (dialogue à contenu libre dans le cadre du dialogue de confirmation) |

Ailleurs : `desktop/build.gradle.kts` (`-Pcapture.sampleData`, `-Pcapture.theme`), `android/src/main/res/values{,-fr}/strings.xml`
(2 chaînes PC `desktop_move_up`, `desktop_move_down`, bloc commenté « app PC »), `CLAUDE.md` (« Écran principal (desktop) »),
`AGENTS.md` (une ligne).

### Fonctions, comme Android

- **Navigation** : pas de tiroir (design commun, appli à un seul but). Écrans racine : vue d'ensemble (onglets Notes / Listes, chacun ses
  puces : les étiquettes de ses notes), une étiquette (notes et listes, puis ses archives ; puce cochée, la retoucher ramène à
  tout), sans étiquette. Menu ⋮ : Modifier les libellés, Éléments archivés, Éléments supprimés, Appareils (si la synchro tourne),
  puis Notes masquées et Réglages quand 13 et 14 les activent (`DesktopFeatures`). Écrans secondaires avec « Retour » ; la
  corbeille a « Vider la corbeille… » dans son menu et une loupe (recherche de la corbeille).
- **Recherche** : en tapant dans la barre (pas d'écran à part) : les deux types, puces Notes / Archivées / Corbeille ; dans une
  étiquette, ses notes seulement ; titre, texte, éléments et étiquettes, sans tenir compte de la casse (requête de la 06) ;
  extrait autour du mot, surligné. Échap vide la recherche.
- **Tris** (« Affichage et tri », même ordre et mêmes mots qu'Android) : liste ou grille ; date de modification, de création,
  titre, couleur ; sens selon le critère (« Plus récentes d'abord », « A → Z », « Ordre de la palette »…) ; épinglées toujours
  en tête ; « Autres · par … » rappelle le tri.
- **Sélection** : clic droit ou Ctrl+clic (l'appui long d'Android), puis un clic sélectionne aussi ; Maj+clic une plage ; Ctrl+A
  tout. Cartes non sélectionnées atténuées, contour d'accent et coche. Actions : Notes → Épingler / Désépingler, Couleur,
  Libellés, Archiver, Supprimer (menu : Tout sélectionner) ; Archives → Désarchiver, Supprimer (menu : Tout sélectionner,
  Épingler, Libellés, Couleur) ; Corbeille → Restaurer, Supprimer définitivement (menu : Tout sélectionner, Couleur).
  « Annuler » (snackbar, ou Ctrl+Z) après Archiver, Désarchiver, Supprimer (vers la corbeille), Restaurer, Supprimer
  définitivement. Comme Android : la corbeille donne la date de maintenant comme date de modification, « Annuler » rend dossier
  et date ; couleur, épinglage et étiquettes ne touchent pas la date ; Supprimer demande confirmation (Suppr aussi),
  Supprimer définitivement et Vider la corbeille aussi (en rouge) ; vider la corbeille n'a pas d'« Annuler » ; les notes
  masquées de la corbeille restent (leur corbeille, 13).
- **Étiquettes** : créer (doublon refusé : « Le libellé existe déjà »), renommer (les notes suivent, l'écran de l'étiquette
  aussi), supprimer (le nombre de notes touchées est dit), ordre par poignée ou Monter / Descendre.
- **Raccourcis** : Ctrl+F rechercher (sur les archives ou la corbeille : leur recherche), Ctrl+N nouvelle note du type de
  l'onglet, Ctrl+Maj+N l'autre type, Ctrl+A, Suppr, Ctrl+Z, Ctrl+1 / Ctrl+2, Échap (sélection, recherche, retour), Alt+←. Un
  champ de texte garde ses touches (Ctrl+A, Ctrl+Z, Suppr dans le texte).
- **Fenêtre** : grille adaptative (une colonne sous ~520dp, jusqu'à 1440dp de large puis centrée), vue liste en colonne de 640dp,
  taille minimale 400×360.

### Comparaison avec Android (Pixel 7 et images de référence Android)

Comparé aux images Roborazzi d'Android (`android/src/screenshots/ScreenshotTests/redesign_{light,dark}/00_home_notes`,
`01_selection`, `02_home_lists`, `03_filter`, `04_labels`, `07_view_menu`) et à une capture du Pixel 7 (vue d'ensemble, onglet
Listes, thème sombre ; l'app y était déjà installée avec quelques listes d'essai, rien n'y a été changé). Même structure et mêmes
éléments : grand titre, pilule de recherche avec tri et ⋮, sélecteur avec nombres, puces, sections avec icône, cartes sans bord aux
couleurs de la palette (variantes sombres), « +N éléments », barre de progression et « 2/10 », étiquettes en pastilles, FAB étendu.
Écarts visibles : accent Menthe sur le PC (le téléphone prend l'accent du fond d'écran) ; plusieurs colonnes et puces sur plusieurs
lignes (place du bureau) ; titre des cartes en demi-gras (style `Body.Emphasis` du layout Android ; le téléphone l'affiche en
normal, voir « Choix à vérifier ») ; pas de coche dans le segment choisi (composant de la 08).

Captures de la vraie fenêtre (`./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.theme=light|dark`, langue de
la session : anglais) : voir le rapport. Images de référence (français) : `desktop/src/screenshots/Main_*.png` (15) et
`NotesApp_empty_{light,dark}.png` (réenregistrées : premier lancement, écran vide).

### Tests (`desktop/src/test/kotlin/com/klaver/notes/desktop/main/`)

| Classe | Ce qui est vérifié |
| --- | --- |
| `MainModelTest` (19) | Vue d'ensemble (type, épinglées d'abord, dernières créées), nombres des onglets, puces par onglet, nombre de notes par étiquette, vue d'une étiquette (notes, listes, archives), sans étiquette, recherche (casse, étiquettes, dossiers), Ctrl+F des archives, tri, sélection (clic, plage, tout, fin au changement d'onglet), épingler / désépingler, couleur (date inchangée), étiquettes de la sélection (ajout, retrait, création), archiver + annuler, corbeille (date) + annuler, restaurer + annuler, supprimer définitivement + annuler, vider la corbeille (masquées gardées), **notes masquées jamais montrées** (onglets, recherche dans les 3 dossiers, archives), **changement de la base montré aussitôt** (synchro), étiquettes (ajout, doublon, renommage suivi par l'écran, ordre, suppression), note neuve (vide non créée, étiquette de l'écran, un seul enregistrement), type du FAB |
| `NoteSectionsTest` (5) | Sections, extraits de recherche, ordre des éléments d'une carte, couleurs (palette, sombre, perso), mise en forme qui suit le texte tapé |
| `MainScreenTest` (12) | À la souris et au clavier, rendu hors écran : puces, onglets, recherche et ses dossiers, Échap, clic droit + clic + Archiver + snackbar « Annuler », Suppr + confirmation, FAB → éditeur → note créée, note vide non créée, raccourcis, menu « Affichage et tri » (une colonne, tri par titre), grille selon la largeur (1 colonne à 420, 2 à 960), titre replié à la molette puis déplié, écran des étiquettes (créer, doublon, renommer, supprimer) |
| `MainScreenScreenshotTest` (15) | Images `Main_*` : notes et listes (clair, sombre), étiquette, sélection (clair, sombre), recherche, archives, corbeille, une colonne avec dates, fenêtre étroite, étiquettes (clair, sombre), éditeur provisoire |
| `NotesAppScreenshotTest` (3) | Premier lancement (clair, sombre), écran « Appareils » ouvert depuis le menu ⋮ |

### Pour la suite

- **10 (éditeur)** : remplacer `editor/DraftEditor.kt` ; on y arrive par `Screen.Editor(id, draft)` (`MainModel.openNote`,
  `newNote`), « Retour » par `model.back()`, enregistrement par `MainModel.saveNote(id, note)` (crée la note la première fois).
  Une modification reçue pendant l'édition n'est pas gérée par l'éditeur provisoire (il garde sa version). Le design commun prévoit, à
  partir de 840dp, la liste et le détail côte à côte : à décider en 10 (aujourd'hui l'éditeur prend la fenêtre).
- **13** : `DesktopFeatures.hiddenNotes`, `Screen.HiddenNotes` (branche vide dans `App.kt`), action « Masquer » à ajouter dans
  `SelectionBar` ; la liste vient de `NoteQuery(hidden = true)` (le modèle passe `hidden = false` partout aujourd'hui).
- **14** : `DesktopFeatures.settings`, `Screen.Settings` ; `DisplayOptions` / `CardOptions` (vue, tri, taille du texte, lignes,
  éléments, étiquettes, images, date) sont en mémoire : à enregistrer et à relire (valeurs par défaut d'Android, grille sur PC) ;
  visibilité des étiquettes dans la navigation, couleur par défaut et couleurs perso non reprises ; « Appareils » est dans le menu ⋮
  en attendant la section des réglages.
- **15** : actions Exporter de la sélection (Android) à ajouter dans le menu de `SelectionBar`.
- **17** : `DesktopFeatures.reminders` (puce « Rappels », `Screen.Reminders` racine) et le rappel des cartes (date du prochain
  rappel, répétition) : caché aujourd'hui.

### Problèmes rencontrés

- `MainModel.screen` d'abord dérivé de la pile par un `stateIn` : en retard d'un tour sur la navigation (création d'une note juste
  après un changement d'écran sans l'étiquette). Corrigé : écran et pile mis à jour ensemble.
- Éditeur provisoire : un enregistrement lancé dans la portée du composable était annulé en quittant l'écran (risque de note créée
  deux fois) ; les enregistrements passent par la portée de la fenêtre, l'un après l'autre (`Mutex`).
- Tests : la grille ne compose que les cartes visibles (fenêtres de test plus hautes pour comparer des colonnes) ; la molette ne
  fait défiler qu'avec le pointeur posé sur la liste.

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` (11 min 44 s) : Android **737 tests, 0 échec**, images Android vérifiées,
  `:shared` **161 + 161** (inchangé), `:desktop` **206 tests, 0 échec** (155 avant ; 39 nouveaux dans `main/`), images desktop
  vérifiées, `checkArdoiseSources` vert ; seul `ktfmtCheckTest` de `:desktop` en échec (deux fichiers de test pas encore formatés),
  corrigé par `:desktop:ktfmtFormatTest`, puis `ktfmtCheck :desktop:check :desktop:verifyRoborazziJvm` → vert (206 tests).
- Aucun test de transport de la 05 en échec dans ces passages.
- Fenêtre réellement lancée : `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.theme=light` puis `=dark`
  (dossier de données `desktop/build/tmp/capture-data`, sans synchro) : captures faites, fenêtres refermées par l'app, journal sans
  erreur. Pixel 7 : une capture de l'écran d'accueil de Notes (déjà installée, rien changé), appareil remis sur l'écran d'accueil
  du téléphone. Rien d'installé sur le laptop, Commons non modifié, Pixel 9a jamais utilisé.

### Statut

`done`, commit « feat: écran principal de l'app desktop (notes, étiquettes, recherche, tris, sélection, raccourcis) », non poussé.

## Questions pour l'utilisateur

Aucune question bloquante.

**Vérifications visuelles à faire par l'utilisateur au moment de la revue** (fenêtre de l'app avec le jeu d'essai, dossier de
données d'essai) :

0. Dans un terminal : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run --args="--data-dir /tmp/notes-revue-09 --sample-data --no-sync"`
   (à la fin : fermer la fenêtre, puis `rm -r /tmp/notes-revue-09`).
1. La fenêtre s'ouvre sur « Notes » : grand titre, barre de recherche, « Notes 9 / Listes 3 », puces Travail, Voyage, Idées,
   Maison/Jardin, Sans libellé, puis « Épinglé » (Réunion d'équipe, en bleu, avec gras, italique, lien, chasse fixe, barré) et
   « Autres · par date de création » → l'ensemble ressemble à l'écran d'accueil du téléphone.
2. Faire défiler à la molette → le grand titre se replie, la barre de recherche reste en haut ; remonter tout en haut → il revient.
3. Élargir puis rétrécir la fenêtre au plus étroit → le nombre de colonnes suit (une seule colonne quand elle est étroite), rien ne
   déborde.
4. Cliquer « Listes 3 » → les listes (cases, sous-tâches décalées, « +6 éléments », barre « 2/10 ») ; le bouton devient
   « Nouvelle liste ».
5. Cliquer la puce « Voyage » → ses notes (image avec « 3 » en bas à gauche, trombone « 2 »), puis « Éléments archivés » ;
   recliquer la puce → toutes les notes.
6. Taper « jardin » dans la recherche → deux résultats, le mot surligné ; puces Notes / Archivées / Corbeille ; Échap → retour.
7. Clic droit sur une carte → barre de sélection « 1 » ; clic sur une autre carte → « 2 », les autres cartes pâlissent ;
   « Archiver » → elles disparaissent, snackbar « 2 notes archivées · Annuler » ; « Annuler » (ou Ctrl+Z) → elles reviennent.
8. Sélectionner une note, touche Suppr → dialogue « Supprimer cette note ? » ; « Supprimer » → snackbar ; menu ⋮ → « Éléments
   supprimés » → la note y est ; la sélectionner → « Restaurer ».
9. Sélectionner deux notes → icône palette → choisir une couleur → les cartes changent de couleur ; icône étiquette → cocher
   « À trier » → les deux cartes l'affichent ; « Fermer ».
10. Icône de tri (à gauche du ⋮) → « Liste » → une colonne centrée ; « Titre » → « Autres · par titre », ordre alphabétique.
11. Menu ⋮ → « Modifier les libellés » → nombres de notes ; « Nouveau libellé » ; glisser une étiquette par sa poignée → l'ordre
    des puces de l'écran principal suit ; renommer, supprimer (dialogue en rouge).
12. Bouton « Nouvelle note » (ou Ctrl+N) → éditeur provisoire : taper un titre, Échap → la note est en tête des « Autres ».
13. Lancer avec `--theme dark` (et `--theme light`) → mêmes écrans, couleurs sombres des notes lisibles.
14. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants :

1. **Structure du téléphone gardée sur le PC** (design commun : appli à un seul but, pas de tiroir ni de barre latérale) : grand titre
   repliable, pilule de recherche, Notes / Listes, puces, cartes en colonnes adaptatives (240dp au moins, contenu limité à 1440dp et
   centré), une colonne de 640dp en vue « Liste ». L'éditeur prend toute la fenêtre ; le côte à côte liste / note que le design commun
   prévoit au-delà de 840dp est laissé à la 10. Où le changer : `main/MainScreen.kt` (`CARD_MIN_WIDTH`, `GRID_MAX_WIDTH`).
2. **Options d'affichage en mémoire** (vue, tri, options des cartes aux valeurs d'Android) jusqu'aux réglages (14) : perdues à la
   fermeture. **Grille par défaut sur le PC** (liste sur Android). Où : `DisplayOptions` (`main/MainModel.kt`).
3. **Recherche dans la barre, sans écran à part** : les résultats remplacent la liste dès qu'on tape, avec les puces de dossier.
4. **Sélection à la souris** : clic droit ou Ctrl+clic, Maj+clic pour une plage (pas d'appui long) ; toutes les actions
   fréquentes en icônes dans la barre (la place le permet).

Mineurs :

5. Puces des étiquettes **sur plusieurs lignes** au lieu d'une ligne qui défile ; **puce « Sans libellé »** dès que des notes n'ont
   pas d'étiquette (Android ne la montre que comme écran de départ choisi dans les réglages).
6. **« Appareils » dans le menu ⋮** de la barre de recherche (sur Android, dans les réglages) en attendant la 14.
7. Non repris pour l'instant : Dupliquer, Partager, Épingler dans la barre d'état (hors PC), Exporter (15), Masquer (13), couleurs
   personnalisées et couleur par défaut du dialogue des couleurs (14), visibilité d'une étiquette dans la navigation (14), rappel
   des cartes (17, `DesktopFeatures.reminders`).
8. **Vider la corbeille sans « Annuler »** (comme Android, confirmation en rouge) ; Supprimer définitivement a « Annuler » (comme
   Android).
9. **Titre des cartes en demi-gras** (`TextAppearance.Ardoise.Body.Emphasis` du layout Android) alors que le Pixel 7 le montre en
   graisse normale : à aligner d'un côté ou de l'autre. Où : `main/NoteCard.kt` (`bodyEmphasis`).
10. Couleur personnelle d'une note en thème sombre : variante HSL (Android : HCT), proche. Où : `darkVariant` (`main/NoteSections.kt`).
11. Réordonner les étiquettes : poignée à glisser **et** « Monter » / « Descendre » dans le menu de la ligne (clavier) : 2 chaînes
    PC ajoutées dans les chaînes de Notes Android (`desktop_move_up`, `desktop_move_down`, anglais et français).
12. Raccourcis : Ctrl+N, Ctrl+Maj+N (autre type), Ctrl+F, Ctrl+A, Suppr, Ctrl+Z (« Annuler » du dernier snackbar), Ctrl+1 / Ctrl+2,
    Échap (sélection → recherche → retour), Alt+←. Où : `handleShortcut` (`App.kt`).
13. Éditeur provisoire : enregistre 0,4 s après chaque changement et en quittant, date de modification à chaque frappe ; une note
    neuve vide n'est pas créée.
14. Composants du design du PC étendus (sans toucher Commons) : `ArdoiseCard` (marges, couleur du texte), `ArdoiseMenuItem` (choix
    coché, titre de groupe), `ArdoiseDialog` (contenu libre).
15. Option de lancement `--theme system|light|dark` et `-Pcapture.sampleData`, `-Pcapture.theme` pour `captureWindow`.
16. Taille minimale de la fenêtre 400×360 ; texte vide d'Android repris tel quel (« Touchez « Nouvelle note »… »).
