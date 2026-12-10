# Rapport de revue : nouveau design de l'app PC

> Sous-étape [10](10-revue-finale.md) de [implementation](../implementation.md). Revue sans le contexte des autres sous-agents.

## En-tête

- **Commit vérifié** : `8257c72e` (Notes, branche `archive/design/app-linux-maquette`) ; Commons : `574228a87` et `0cb40d680` (branche
  `klaver`, à jour, arbre propre).
- **Chantier** : `8dc7c30d` (exclu) à `8257c72e` : 15 commits, 178 fichiers (dont 91 images), +8 916 / −2 214 lignes.
- **Date** : 16/11/2026.
- **Méthode** : lecture de `CLAUDE.md`, `AGENTS.md`, de la spec, de chaque fichier de sous-étape (01 à 09b) et de
  `correspondance-jetons.md` ; lecture du diff (modèle des onglets `EditorTabs`, `NoteEditorState`, `MainModel`, `App.kt`,
  `Main.kt`, menu, panneau, 09b), recherche de valeurs recopiées, de SQL, d'appels bloquants, d'accès au système dans les tests ;
  commandes relancées (tableau ci-dessous) ; images Roborazzi et captures `captureWindow` regardées par échantillon. Aucun
  téléphone, aucune capture d'écran du système. Rien corrigé.

## Synthèse

Le chantier est **complet et sain**. Toutes les vérifications relancées sont vertes (850 tests du PC, 113 images Roborazzi
inchangées, `checkArdoiseSources`, `ktfmtCheck` des trois modules, `assembleDebug`, site). Le modèle des onglets (03) tient les
règles d'avant pour N éditeurs ; je n'ai trouvé **aucun chemin qui perd une modification**. Les règles du projet sont tenues
(aucune valeur de jeton, couleur, icône ou chaîne recopiée dans `desktop/` ; chaînes `desktop_*` en anglais et en français ;
Commons changé dans son dépôt ; pas de SQL ni de lecture bloquante ajoutés). La documentation (`CLAUDE.md`, `AGENTS.md`,
`docs/agent/`, site) correspond au code.

**Aucune anomalie bloquante.** Deux points **à corriger** (petits) : `android/translations.xlsx` à committer, et la course ancienne de
`Thumbnails` (image d'une note masquée qui peut rester en cache). Sept **remarques**.

## Vérifications relancées

Toutes avec `export JAVA_HOME=~/android-studio/jbr`, sur `8257c72e`.

| Commande | Résultat |
| -------- | -------- |
| `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck assembleDebug --continue` | BUILD SUCCESSFUL, mais tâches de test **à jour** (rien relancé) : relancé ci-dessous ; `assembleDebug` vert |
| `./gradlew :desktop:verifyRoborazziJvm :desktop:test --rerun :desktop:check ktfmtCheck --continue` | BUILD SUCCESSFUL : **850 tests, 0 échec, 0 ignoré** ; Roborazzi : 113 images, **113 inchangées**, 0 changée ; `checkArdoiseSources` vert ; `ktfmtCheck` vert (`:android`, `:shared`, `:desktop`, scripts compris) |
| `./gradlew :desktop:verifyRoborazziJvm :desktop:test --rerun --tests '*MainScreenScreenshotTest*'`, 6 fois | 6 fois vert (dont `selectionLight`, vu en échec une fois par 09b) |
| `captureWindow -Pcapture.sampleData -Pcapture.theme=light` (base de capture vidée) | code 0 ; regardée : menu, compteurs, en-tête « Libellés » (+, crayon, chevron), grille de 4 colonnes, carte épinglée |
| `captureWindow … -Pcapture.theme=dark` | code 0 |
| `captureWindow … -Pcapture.note=5a3b1e00000000000000000000000001 -Pcapture.theme=light` | code 0 |
| `captureWindow … -Pcapture.note=…01 -Pcapture.theme=dark` | code 0 ; regardée : onglet à la couleur de la note, barre d'outils (épingle active), dates, titre, étiquettes, carte ouverte contourée, colonne en 2 colonnes |
| `cd documentation && npm ci && NO_UPDATE_NOTIFIER=1 npm run build` (Node 24.11.1), puis `git checkout -- yarn.lock` | succès, aucun lien cassé (seul avertissement : option `onBrokenMarkdownLinks` dépréciée, ancien) |
| Commons : `git status`, `git branch --contains 574228a87` | arbre propre, commits sur `klaver`, non poussés |

Images regardées (échantillon) : `Editor_tabs_dark`, `Attachments_recording_light` (forme d'onde, bouton lecture rond),
`Editor_narrow_light`, et l'ancienne comparaison `Main_selection_light_compare` (22:22, écart dû à l'ajout de « + » et du chevron
par 07, pas au défaut fragile).

## Vérification par sous-étape

| Sous-étape | Tâches et conditions | Constat |
| ---------- | -------------------- | ------- |
| 01 Jetons | 3 couleurs (clair, sombre, `_hc`) et 11 mesures dans Commons, table de correspondance | Conforme : `574228a87` (XML seulement), générées dans `ArdoiseColors` / `ArdoiseDimens`, utilisées par `desktop/` (`sideWidth`, `listPaneWidth`, `tabBarHeight`…). Ordre `#AARRGGBB` du survol correct. |
| 02 Composants | menu, onglets, barre d'outils, puces, galerie, tests | Conforme : `ArdoiseNavigation/Tabs/Toolbar/Tags.kt`, 16 images de galerie (clair, sombre, survol), `ArdoiseDesktopComponentsTest`. |
| 03 Onglets | modèle hors composition, enregistrement en quittant, règles pour N éditeurs, tests | Conforme (voir « Intégrité des notes ») ; `EditorTabsTest`, `EditorTabsScreenTest`, 3 tests de synchro réelle. |
| 04 Cadre | trois zones, menu, navigation, écrans secondaires, fenêtre étroite | Conforme : `FrameLayout`, `NavigationMenu`, `navigate` / `showType`, `MainFrameTest` ; chaque entrée de l'ancien ⋮ et des puces a sa place (table de 04, vérifiée dans le code). |
| 05 Colonne | en-tête, cartes, grille / liste, carte ouverte, sélection | Conforme : `ColumnHeader.kt`, `NoteCard.kt`, `gridColumns`, `OpenNoteKey`. |
| 06 Panneau | barre d'onglets, barre d'outils, document, fonctions replacées | Conforme : `EditorPane`, `EditorToolbar` ; chaque fonction du « Aa », de la barre du bas et du ⋮ a sa place (table de 06, vérifiée). |
| 07 Boutons | boutons, raccourcis des onglets, ouvertures externes | Conforme : `handleShortcut`, `newNoteFromOutside`, `openReminderNote` sans `back()` en boucle, `ButtonsAndShortcutsTest` (17). |
| 08 Direct | compteurs, étiquettes, appareils, onglets, dates | Conforme : `followLabelsOfTheDatabase` (dans le flux de `labels`), `deviceShortStatus`, `rememberNow` ; `LiveUpdate*Test`. |
| 09 Docs, essai | `CLAUDE.md`, `AGENTS.md`, site, essai | Conforme ; essai validé par l'utilisateur ; points 25 à 28 (téléphone) couverts par les tests seulement. |
| 09b Retouches | anneau au clavier seulement, enregistrement avec forme d'onde et lecture | Conforme : `FocusRingNode` lit `LocalInputModeManager`, `ArdoiseFocusRingTest` ; `AudioRow`, `ardoise_ic_waveform` (`0cb40d680`). **Pas encore vu par l'utilisateur** sur son bureau (liste courte dans 09b). |

## Code contre la spec

- **Enregistrement** 1 s après le dernier changement (`NoteEditorState.changed`), Ctrl+S, en quittant un onglet (`EditorTabs.activate`
  → `saveNow`), onglet fermé (`close` → `PendingWrites`), autre écran (`MainModel.setBackStack` → `saveAll`), fenêtre fermée
  (`NotesWindow` → `closeEditors`), app verrouillée (`appLocked` → `saveAll`) : **tenu**.
- **Aucun indicateur « non enregistré »** : l'onglet n'a que l'icône du type (`EditorPane`) : **tenu**.
- **Jetons dans Commons** : **tenu** (aucune valeur recopiée trouvée ; seuls littéraux ajoutés : `0.dp` et `WINDOW_WIDTH = 1280.dp`,
  taille de fenêtre comme avant).
- **Couleur de la note dans le panneau** : `noteColor(note.color, …, colors.surface)` pour le panneau et l'onglet : **tenu**.
- **Critères globaux** : fonctions atteignables au clavier et à la souris (tables de 04, 06, 07), vérifications vertes, docs à jour,
  essai validé : **tenus**.

## Intégrité des notes avec plusieurs onglets

Relu : `EditorTabs` (en entier), `NoteEditorState` (`changed`, `saveNow`, `save`, `onStored`, `releaseIfSaved`, `close`,
`finalSave`), `MainModel` (`setBackStack`, `leaveHiddenNotes`, `awaitUnlisted`, verrou de l'app), `NotesWindow`, `Main.kt`.

- **Onglet inactif** : chaque onglet a sa portée et son observation (`watch`) ; la fusion (`onStored` → `mergeNote`) et la note tenue
  (`hold` / `releaseIfSaved`) sont celles d'un seul éditeur. Testé avec et sans changements non enregistrés, et par une vraie synchro.
- **`saveNow` puis frappe ou fermeture** : `changed()` annule un `saveNow` pas encore démarré mais programme le sien ; un `saveNow`
  démarré est `NonCancellable` et tient le `mutex` ; `close()` met `isClosed` puis `finalSave` attend ce `mutex` dans `PendingWrites` :
  rien de perdu, et `Main.kt` attend `PendingWrites` avant de fermer la base (le `finalSave` attend lui-même l'enregistrement en cours).
- **Fenêtre fermée, Ctrl+Q, barre système** : `closeAll` ferme chaque onglet (`finalSave` dans `PendingWrites`) ; testé
  (`threeTabsChangedThenTheAppIsQuitEverythingIsWritten`, `theWindowClosedSavesEveryTab`).
- **Notes masquées** : reverrouillées → `closeHidden` (enregistrées) ; masquée ailleurs pendant le verrou → fermée après
  `awaitUnlisted` (enregistrée) ; app verrouillée → onglets enregistrés et gardés, ceux des notes masquées fermés ; jamais montrées
  après le seul déverrouillage de l'app.
- **Note supprimée** : définitivement ailleurs → `NoteGone` → onglet fermé (ce qui n'était pas enregistré est perdu, mais la note n'existe
  plus : comportement d'avant) ; corbeille ou archives → onglet gardé, fusion.
- **Note neuve vide** remplacée par la suivante (`openNew`) : `isEmpty()` ignore couleur et étiquettes ; une note neuve qui n'a qu'une
  couleur n'est pas créée, comme la règle d'avant (« créée seulement une fois non vide »).

**Aucun chemin de perte trouvé.**

## Anomalies

### À corriger

**1. `android/translations.xlsx` régénéré mais pas commité.**
- Où : `android/translations.xlsx` (modifié dans l'arbre, non commité depuis 08).
- Constat : le fichier est produit par `exportTranslationsToExcel` (dépendance de `preBuild`, `android/build.gradle.kts:310`) depuis
  `strings.xml`. La seule différence avec `HEAD` est l'ajout des 9 chaînes `desktop_*` du chantier (`desktop_view_mode`,
  `desktop_fold_labels`, `desktop_unfold_labels`, `desktop_close_tab`, `desktop_attach`, `desktop_sync_status_check`,
  `desktop_sync_status_unavailable`, en et fr) ; rien de retiré.
- Règle : pratique du dépôt (`archive/app-linux-synchro/05-transport-appairage.md` : « régénéré par le build … et committé » ; 07b ; le
  fichier a 8 commits de ce genre).
- Correctif : **le garder et le committer** (commit à part, `chore: translations.xlsx régénéré avec les chaînes du nouveau design de
  l'app PC`). Le remettre serait faux : il redeviendrait modifié au prochain build.

**2. `Thumbnails.load` peut remettre en cache l'image d'une note qui vient d'être masquée (défaut ancien).**
- Où : `desktop/src/main/kotlin/com/klaver/notes/desktop/main/Thumbnails.kt:81` (`load`) et `:105` (`forget`).
- Constat (lecture du code, confirme ce que 03 avait vu ; non reproduit par un test) : `load` lit la version de `changes`, décode
  l'image sur `Dispatchers.IO`, puis range le résultat dans `cache` sans regarder si `forget` a été appelé pendant la lecture. Si une note
  est masquée (« Masquer » depuis l'éditeur, la sélection, le téléphone) pendant que la carte lit sa miniature, `forget` passe, puis
  `load` remet l'image en cache, où elle reste jusqu'à ce que 96 autres images la poussent dehors. Défaut d'avant le chantier
  (`Thumbnails.kt` non touché), mais **plus probable maintenant** : la colonne reste composée à côté de l'éditeur (avant, l'éditeur
  couvrait l'écran et la liste n'était pas composée).
- Règle : `AGENTS.md`, notes masquées : « their images are never kept in memory (`Thumbnails`: `keep = false`, `mayKeep`, `forget`) ».
- Gravité : à corriger (mémoire du processus seulement, fenêtre de quelques millisecondes, rien sur le disque).
- Correctif proposé : un compteur d'oubli par nom (ou global) incrémenté par `forget` ; `load` le lit avant la lecture et ne range le
  résultat que s'il n'a pas changé. **Test d'abord** (règle du dépôt) : rendre la lecture injectable (paramètre `read` de
  `Thumbnails`, l'`AttachmentStore` par défaut), bloquer la lecture sur un verrou, appeler `forget`, débloquer, puis vérifier
  `peek(name) == null`.

### Remarques

**3. Test d'image `MainScreenScreenshotTest > selectionLight` fragile (vu une fois par 09b).**
- Où : `desktop/src/test/kotlin/com/klaver/notes/desktop/main/MainScreenScreenshotTest.kt:73`.
- Constat : vert dans la suite complète relancée et 6 fois de suite seul ; l'échec de 09b n'a pas laissé d'image de comparaison (celle
  du dossier date de 22:22, écart légitime de 07). Cause non trouvée ; hypothèse : `capture` n'attend que la carte `meeting`, alors
  que les miniatures des autres cartes se lisent sur `Dispatchers.IO`, que `waitForIdle` n'attend pas.
- Correctif : à surveiller ; s'il revient, garder `build/outputs/screenshots_comparison/Main_selection_light_compare.png` et attendre
  aussi les miniatures dans `capture`.

**4. Barre d'outils de l'éditeur à 420 dp : un bouton à moitié caché.**
- Où : `EditorToolbar` (`NoteEditor.kt`), image `Editor_narrow_light` (« I » sous l'épingle).
- Constat : choix 10 de 06, connu ; se voit.
- Correctif : à discuter (fondu au bord de la partie qui défile, ou styles dans un menu sous une largeur donnée).

**5. Ctrl+W ferme un onglet que l'on ne voit pas dans une fenêtre étroite.**
- Où : `desktop/src/main/kotlin/com/klaver/notes/desktop/App.kt:578` (`hasTab` ne regarde pas `listInFront`).
- Constat : quand la liste est devant l'éditeur (fenêtre étroite), Ctrl+W ferme l'onglet affiché derrière, sans qu'on le voie
  (Ctrl+Tab, lui, remet l'éditeur devant).
- Correctif : ne prendre Ctrl+W que si l'éditeur est à l'écran, ou remettre l'éditeur devant. Mineur.

**6. Images nouvelles dans un seul thème.**
- Où : `desktop/src/screenshots/` : `Editor_attach_light`, `Editor_menu_dark`, `Main_label_menu_dark`, `Main_labels_folded_light`
  ajoutées seules ; `Editor_formatting_dark` retirée (reste `Editor_formatting_light`).
- Constat : la spec demande des images « en clair et en sombre » ; le dépôt alterne déjà les thèmes d'un état à l'autre (63 images
  claires, 48 sombres) et chaque écran du chantier a au moins une image dans chaque thème. Conforme à l'usage, pas à la lettre.
- Correctif : rien, ou la paire manquante si l'utilisateur la veut.

**7. L'enregistrement audio n'a pas l'anneau de focus Ardoise.**
- Où : `desktop/src/main/kotlin/com/klaver/notes/desktop/editor/EditorAttachments.kt:505` (`AudioRow` : `clickable` sans
  `ardoiseFocusRing`).
- Constat : au clavier, la rangée n'a que le voile de focus du ripple, pas l'anneau des autres éléments (déjà ainsi avant 09b). 09b
  voulait un comportement identique partout.
- Correctif : ajouter `ardoiseFocusRing` (il ne se montre qu'au clavier depuis 09b).

**8. Choix 8 de 04 dépassé.**
- Où : `04-cadre-menu-lateral.md`, choix 8 (« Échap : sélection, puis onglet affiché… »).
- Constat : remplacé par le choix 1 de 07 (Échap ne ferme jamais un onglet), que le code et les docs suivent. Simple historique.

**9. « onglets » ambigu dans `docs/agent/desktop-ecran-principal.md` (« Options d'affichage … ; onglets »).**
- Constat : désigne le choix Notes / Listes gardé dans `AppSettings.OverviewTab`, qui sont maintenant des lignes du menu ; se confond
  avec les onglets de l'éditeur. Écrire « Notes ou Listes (`OverviewTab`) ».

## Avis sur les « Choix à vérifier » des sous-étapes

Tous correspondent au code. L'utilisateur a validé à l'essai (09) les choix par défaut de la spec et ceux qu'il a vus. Avis :
**garder** sauf mention contraire.

- **01** : 1 arrondi sur la grille de 4 dp : garder. 2 variantes de contraste élevé inventées : garder (à regarder une fois en contraste
  élevé). 3 titre du document à 20 sp au lieu de 30 : **à discuter** (le seul écart visible de la maquette qui reste ; un style
  `DocumentTitle` dans Commons suffirait). 4 mesures du bureau dans Commons : garder ; les reporter dans `tokens.json` si on le
  tient. 5 `--hover` en jeton : garder. 6 chasse fixe du système : garder.
- **02** : 1 à 10 garder (barre d'onglets qui défile, cibles de souris, séparateur, `compact`, nouveaux composants, survol à la main,
  `.kbd` non fait, pointillé, bord de l'onglet, rayon 8).
- **03** : 1 onglet précédent par usage, 2 nouvel onglet à la fin, 3 pas de limite, 4 onglets gardés au verrouillage de l'app,
  5 « Masquer » ferme l'onglet, 6 masquée ailleurs, 8 note neuve vide remplacée, 9 fenêtre fermée sans onglets : garder.
  7 note mise à la corbeille **par la sélection de la colonne** pendant qu'elle est ouverte : l'onglet reste, en lecture seule ;
  **à discuter** (logique pour la synchro, surprenant quand l'utilisateur la jette lui-même ; fermer l'onglet pour une action locale
  serait une option). 10 interface provisoire : sans objet (remplacée par 04 et 07).
- **04** : 1 fenêtre étroite, 2 1 280 × 680, 3 crayon, 4 textes de l'app (« Libellés », « Archivées »), 5 toutes les étiquettes,
  6 compteur des rappels passés compris, 7 « Retour » retiré, 9 retour à l'accueil au reverrouillage, 10 ligne d'appareil (étendue
  par 08), 11 titre de la colonne, 12 `DesktopFeatures` retiré : garder. 8 : dépassé par 07 (remarque 8).
- **05** : 1 à 12 garder (en-tête fixe, grille en maçonnerie, miniatures, pastilles, contour de la carte ouverte, cartes à la main,
  barre de sélection, archives et corbeille, capitales, tri, titres, tailles).
- **06** : 1 fond `surface`, 2 styles sur le mot, 3 « Effacer la mise en forme » dans ⋮, 4 « Lier une note » dans « Joindre… »,
  5 styles cachés pour une liste, 6 « Rappel… » dans la barre, 7 rangée des couleurs, 8 clic sur une étiquette (07 a rendu
  « Retirer » au clic droit), 9 dates, 11 titre compact retiré, 12 titre d'onglet, 13 focus, 14 recherche : garder.
  10 panneau étroit : **à changer** à terme (remarque 4). 15 titre 20 sp : à discuter (comme 01-3).
- **07** : 1 à 10 garder (Échap validé à l'essai, focus, raccourcis, en-tête, repli non exporté, menu d'étiquette, retrait au clic
  droit, infobulles, ouvertures externes, Ctrl+Pg).
- **08** : 1 à 6 garder.
- **09** : 1 site sans captures, 2 onglets non gardés, 3 page `using-the-app` : garder.
- **09b** : 1 anneau gardé au clavier, 3 bouton lecture à anneau, 4 icône à cinq barres : garder. 2 voile de focus du ripple gardé
  après un clic : **à faire constater** par l'utilisateur (il n'a pas encore vu 09b sur son bureau).
