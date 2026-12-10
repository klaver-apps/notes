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
2. Ce fichier, `archive/design/app-linux/implementation.md`, `implementation/correspondance-jetons.md`, notes de 02 et de 03 (interface du modèle
   des onglets).
3. `archive/design/app-linux/maquette.html` (`.side`, `.content`, `.solo`, `.list`, `.pane`, la règle `@media (max-width:900px)`).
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

- Mettre à jour : sa ligne du tableau de la spec (`archive/design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

Fait le 16/11/2026.

### Ce qui a été fait

- **Cadre** (`App.kt`, `WindowContent`) : `NavigationMenu` à gauche, puis la zone de contenu. Écran de notes
  (`Screen.hasNoteList` : vue d'ensemble, étiquette, rappels, archives, corbeille, notes masquées) : la colonne (`NotesScreen`) et,
  quand un onglet est ouvert, l'éditeur de l'onglet actif à sa droite (`NotesAndEditor` : colonne de `listPaneWidth`, trait `line`,
  éditeur sur le reste, fond de la note). Réglages, pages des réglages, appareils, gestion des étiquettes : à la place des deux
  (`OtherScreen`), le menu restant visible. Verrouillée : `LockScreen` seul, sur toute la fenêtre (comme avant).
- **Fenêtre étroite** (`FrameLayout.of(largeur)`, calculé dans un `BoxWithConstraints`, seulement des jetons) : menu replié en icônes
  sous `sideWidth + 2 × listPaneWidth` (1 072 dp ; largeur `COMPACT_MENU_WIDTH` = `navIndicatorWidth + 2 × space2` = 80 dp, noms en
  infobulle et en nom accessible) ; colonne et éditeur côte à côte tant que chacun a `listPaneWidth`, sinon l'éditeur prend la place
  de la colonne (`MainModel.listInFront` : une entrée du menu, « Retour », une recherche remettent la liste devant ; une note ouverte
  ou créée remet l'éditeur ; fermer l'onglet rend la liste).
- **Menu** (`main/NavigationMenu.kt`, nouveau) avec les composants de 02 : Notes, Listes (compteurs `OverviewSummary.counts`), Rappels
  (compteur `reminderCount`, nouveau ; ligne présente si une note en a, ou écran affiché) ; en-tête « Libellés » (`ArdoiseNavSectionHeader`)
  avec un `ArdoiseMiniButton` crayon « Modifier les libellés » → `Screen.Labels` ; une ligne par étiquette (sauf masquées de
  l'accueil), compteur `labelCounts`, zone qui défile ; en bas Archivées, Corbeille, Notes masquées (mot de passe), Paramètres,
  séparateur, une `ArdoiseDeviceRow` par appareil appairé (état court : À jour / Synchronisation… / Non connecté ; ouvre
  `Screen.Devices`), « Appareils » tant qu'aucun ne l'est, rien sans synchro. Ligne sélectionnée = écran affiché. Tags
  `NavigationTags` pour les tests.
- **Composants de 02 touchés** : `ArdoiseNavRow` et `ArdoiseDeviceRow` ont un paramètre `compact` (défaut `false` : rien ne change,
  images de la galerie identiques) pour le menu replié.
- **Navigation** (`MainModel`) : `navigate(screen)` (pile `[Overview, écran]`), `showType(type)` ; `showRoot` (bascule des puces)
  retiré ; `back()` ne ferme plus d'onglet ; `open()` garde l'empilement (pages des réglages, appareils depuis les réglages) ;
  `openHiddenNotes` passe par `navigate` ; un écran qui remplace la colonne et l'éditeur enregistre les onglets aussitôt
  (`editors.saveAll()` dans `setBackStack`, onglets gardés). `Screen.hasNoteList` ajouté. `DesktopFeatures` retiré (drapeaux tous
  vrais, plus aucune utilité ; `NoteCard`, `SelectionBar` simplifiés).
- **Colonne** (`MainScreen.kt`) : plus d'onglets Notes / Listes, de puces d'étiquettes ni de puce Rappels, plus de menu ⋮ principal
  (`mainMenu` retiré, `CHIP_TAG` retiré) ; restent la recherche et « Affichage et tri », les dossiers de la recherche, le filtre des
  rappels, les filtres propres aux notes masquées. Le grand titre dit l'entrée (Notes, Listes, l'étiquette, Rappels). Plus de
  « Retour » sur Archives, Corbeille, Notes masquées et Paramètres (`SettingsScreen(onBack = null)`) ; gardé sur la gestion des
  étiquettes, les appareils et les pages des réglages.
- **Raccourcis** (`handleShortcut`) : la mise en attente provisoire de 03 (`editing`) est retirée ; Ctrl+1 / Ctrl+2 mènent à Notes /
  Listes depuis tout écran (dans les notes masquées : les leurs) ; Échap : sélection, puis onglet affiché, puis recherche, puis
  `back()` ; Alt+← : `back()` seul ; Ctrl+A seulement si la liste est à l'écran.
- **Fenêtre à l'ouverture** : 1 280 × 680 dp (`Main.kt`, au lieu de 960) pour avoir menu + colonne + éditeur côte à côte ;
  `WINDOW_WIDTH` des tests suit (1 280).
- **Tests** : `MainFrameTest` (nouveau, 8 : chaque ligne → son écran et seule sélectionnée, « Retour » seulement là où le menu n'a pas
  de ligne, compteurs, trois zones et largeurs, réglages à la place de la colonne et de l'éditeur puis l'onglet revient, Échap /
  Alt+←, menu replié à 960, éditeur à la place de la liste à 720) ; `EditorTabsTest` +3 (écran à la place de l'éditeur : onglet
  enregistré aussitôt et gardé ; menu et « Retour » laissent les onglets ; liste devant / éditeur devant) ; adaptés :
  `MainScreenTest` (entrées du menu au lieu des puces et des onglets, Rappels qui apparaît puis disparaît, étiquettes créées /
  renommées / supprimées visibles dans le menu), `HiddenNotesScreenTest` (menu, mot de passe, quitter les reverrouille et le
  redemande), `SettingsScreenTest` (`aLabelHiddenFromHomeByItsMenu` : étiquette masquée absente du menu), `NotesAppScreenshotTest`
  (appareils depuis les réglages et depuis la ligne du menu), `HiddenNotesModelTest`, `MainModelTest`, `MainModelSettingsTest`,
  `EditorTabsTest` (`model.back()` → `editors.closeActive()`), `NoteEditorScreenTest` (étiquette choisie dans le dialogue : le menu a
  une ligne du même nom), `DesktopIntegrationSettingsTest`, `EditorTabsScreenTest`, `RemindersScreenshotTest`.
- **Chaque règle retirée fait échouer son test** (essayé puis remis) : sans `saveAll` en quittant pour un écran plein →
  `aScreenInPlaceOfTheEditorSavesTheTabAtOnceAndKeepsIt` ; `back()` qui ferme l'onglet → `theMenuAndBackLeaveTheTabsOpen`,
  `escapeClosesTheTabShownAndBackLeavesItOpen` ; `openNote` qui laisse la liste devant →
  `theListComesInFrontOfTheEditorByTheMenuAndANoteOpenedPutsItBack`, `aNarrowWindowShowsTheEditorInPlaceOfTheList`.
- **Images** : 65 images Roborazzi refaites (`recordRoborazziJvm`) et regardées une à une (planches 2 × 2) : toutes les fenêtres
  montrent le menu ; éditeur à côté de la colonne ; menu replié à 420 et 720 dp. Les images de la galerie et des appareils
  (rendus seuls) n'ont pas changé.
- **Capture de la vraie fenêtre** (`captureWindow -Pcapture.sampleData`, sombre, puis clair avec `-Pcapture.note=…01`) : regardée,
  cadre fidèle à la maquette (menu 232, colonne 420 + trait, éditeur à droite sur la couleur de la note).
- **Documentation** : `docs/agent/desktop-ecran-principal.md` (cadre, menu, navigation, raccourcis), `desktop-editeur.md`,
  `desktop-notes-masquees-verrouillage.md`, `desktop-reglages.md`, `desktop-rappels.md`, `AGENTS.md` (écran principal du PC).
- **Commit à part** `style:` : `desktop/build.gradle.kts` formaté par ktfmt (`ktfmtCheckScripts` vert, `80d12251`).
- **Statut** : `done`, commit `61e148d3`. Vérifications du 16/11/2026 sur ce code : `./gradlew :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck --continue` vert (794 tests, 0 échec).

### Où chaque entrée de l'ancien menu ⋮ et des anciennes puces se trouve

| Avant | Maintenant |
| ----- | ---------- |
| ⋮ « Modifier les libellés » | crayon de l'en-tête « Libellés » du menu (`NavigationTags.EDIT_LABELS`) |
| ⋮ « Éléments archivés » | ligne « Archivées » |
| ⋮ « Éléments supprimés » | ligne « Corbeille » |
| ⋮ « Notes masquées » | ligne « Notes masquées » (mot de passe) |
| ⋮ « Paramètres » | ligne « Paramètres » |
| onglets Notes / Listes (Ctrl+1 / Ctrl+2) | lignes « Notes » / « Listes » (Ctrl+1 / Ctrl+2, depuis tout écran) |
| puce « Rappels » | ligne « Rappels » (mêmes règles d'apparition) |
| puces des étiquettes | une ligne par étiquette (toutes, sauf masquées de l'accueil) |
| « Appareils » (dans les réglages) | toujours dans les réglages, et lignes des appareils en bas du menu |
| puces Archivées / Corbeille et Notes / Listes des notes masquées | inchangées, dans la colonne |
| dossiers de la recherche, filtre des rappels, « Affichage et tri » | inchangés, dans la colonne |

### Pour la suite

- **05** : la colonne garde l'en-tête provisoire (grand titre repliable, barre de recherche de 64 dp avec « Affichage et tri », bouton
  flottant « Nouvelle note » en bas à droite, cartes de 240 dp mini : une seule colonne de cartes dans 420 dp). Dans une fenêtre
  étroite (420 dp), le texte d'attente de la recherche passe à la ligne (`Main_narrow_dark`). La carte de la note ouverte n'est pas
  marquée (`editors.activeNoteId`).
- **06** : l'éditeur garde sa barre du haut (flèche « Retour » qui ferme l'onglet) et sa barre du bas ; le snackbar se place encore
  au-dessus de la barre du bas quand l'éditeur est à l'écran. Le panneau reçoit `NoteEditor(model, tab, attachments)` tel quel.
- **07** : « + » et repli de l'en-tête « Libellés », menu contextuel d'une étiquette ; `Main.kt` (`openNewNote`,
  `openReminderNote`) fait encore `back()` jusqu'à un écran racine (ne ferme plus d'onglet : seulement l'écran) ; Échap sans focus
  ferme l'onglet affiché (provisoire, à revoir avec les raccourcis des onglets).
- **08** : l'état court des appareils (`DeviceRow.shortStatus`, `NavigationMenu.kt`) suit déjà `sync.state` ; les compteurs suivent
  `MainModel.overview`. À vérifier en direct.

### Problèmes

- `HiddenNotesModelTest.lockedWhileShownTheirScreensAndTheirNotesAreLeft` a échoué une fois sur une exécution complète (puis passé
  trois fois seul) : course ancienne du test, qui prenait parfois la première note de la liste d'avant (les archives, encore
  affichées un instant) au lieu d'une note masquée. Le test attend maintenant une liste de notes masquées seulement.
- Deux images `Reminders_*` de l'éditeur changeaient d'une exécution à l'autre : la colonne, maintenant visible à côté de
  l'éditeur, triait par date de création quatre notes de `addReminderNotes` (`RemindersTesting.kt`) créées à la même date. Elles ont
  maintenant chacune la leur (une minute d'écart) ; images `Reminders_*` refaites et regardées.

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Fenêtre étroite** : menu replié en icônes sous 1 072 dp de large (`sideWidth + 2 × listPaneWidth`) ; sous 2 × 420 dp de contenu,
   l'éditeur prend la place de la colonne, une entrée du menu remet la liste devant (onglets gardés). Où : `FrameLayout` (`App.kt`),
   `MainModel.listInFront`. Écarté : l'empilement vertical de la maquette (`@media (max-width:900px)`), qui ne convient pas à une
   fenêtre de bureau.
2. **Fenêtre de 1 280 × 680 dp à l'ouverture** (au lieu de 960) : à 960, le menu se replie. Où : `WINDOW_WIDTH` de `Main.kt`.
3. **Gestion des étiquettes** : crayon « Modifier les libellés » dans l'en-tête « Libellés » du menu (07 ajoute « + » et le repli).
   Où : `NavigationMenu.kt`.
4. **Textes** : ceux de l'app, pas ceux de la maquette : « Libellés » (et non « Étiquettes »), « Archivées » / « Corbeille »
   (`archived_chip`, `deleted_chip`, déjà traduits) au lieu de « Archives ». Où : `NavigationMenu.kt`.
5. **Toutes les étiquettes** dans le menu (même sans note), dans leur ordre, sauf celles masquées de l'accueil ; compteur caché
   quand il vaut 0 (comme les onglets d'Android). Avant, les puces ne montraient que les étiquettes des notes de l'onglet.
6. **Compteur des rappels** : nombre de notes du dossier Notes (non masquées) qui ont un rappel, à venir ou passé (pas seulement à
   venir). Où : `summary()` (`MainModel.kt`).
7. **« Retour »** retiré des écrans qui ont leur ligne dans le menu (Archivées, Corbeille, Notes masquées, Paramètres), gardé sur la
   gestion des étiquettes, les appareils et les pages des réglages. Toucher la ligne déjà sélectionnée ne fait rien (la puce
   d'Android ramenait à l'accueil).
8. **Raccourcis** : Ctrl+1 / Ctrl+2 depuis tout écran ; Échap : sélection, puis onglet affiché, puis recherche, puis écran
   précédent ; Alt+← ne ferme jamais d'onglet. Où : `handleShortcut` (`App.kt`).
9. **Notes masquées reverrouillées** (2 min, fenêtre réduite) : retour à la vue d'ensemble, et non à l'écran d'où elles avaient été
   ouvertes (elles le remplacent, comme toute entrée du menu).
10. **Ligne d'un appareil** : icône du téléphone pour tous, état en un mot (À jour, Synchronisation…, Non connecté), une ligne
    « Appareils » tant qu'aucun appareil n'est appairé, aucune ligne avec `--no-sync`. Où : `NavigationMenu.kt`.
11. **Grand titre de la colonne** = nom de l'entrée (Notes, Listes, l'étiquette, Rappels) au lieu de « Notes » partout (05 refait
    l'en-tête).
12. **`DesktopFeatures` retiré** (tous les drapeaux étaient vrais).
