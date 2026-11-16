# 05 Colonne des notes

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 04. Statut : `done`.

## Objectif

La colonne centrale suit la maquette : en-tête (titre de la destination, bouton « Nouvelle note » ou « Nouvelle liste », recherche,
grille / liste, tri), sections « Épinglées » et « Autres », cartes du nouveau style, la carte de la note ouverte mise en évidence, et la
sélection multiple.

## À lire avant de commencer

1. `CLAUDE.md` (« Écran principal (desktop) »), `AGENTS.md`.
2. Ce fichier, `archive/design/app-linux/implementation.md`, `implementation/correspondance-jetons.md`, notes de 03 et de 04.
3. `archive/design/app-linux/maquette.html` (`.list`, en-tête de la colonne, `.search`, `.seg`, `.cards.grid`, `.solo .cards.grid`, `.cards.list`,
   `.card`, `.card.sel`, `.thumbs`, `.pill`, `.tags`, `.item`, sections `.cap`).
4. Code : `desktop/…/desktop/main/MainScreen.kt` (`NotesList`, `SearchBar`, `ViewMenu`, `SectionHeader`, `EmptyNotes`), `NoteCard.kt`,
   `NoteSections.kt`, `SelectionBar.kt`, `Thumbnails.kt`.
5. Tests : `desktop/src/test/…/main/MainScreenTest.kt`, `MainScreenScreenshotTest.kt`, `NoteSectionsTest.kt`, `HiddenNotesScreenTest.kt`,
   `reminders/RemindersScreenshotTest.kt`.

## Contexte utile

- Grille : deux colonnes quand le panneau est ouvert, colonnes de 200 px au moins (jusqu'à 4) quand la colonne est seule ; liste : une
  colonne (640 px au plus quand elle est seule). Placement en maçonnerie comme la maquette (`columns`) ou comme aujourd'hui, à juger.
- Cartes : rayon 20, fond de la couleur de la note (couleurs de Notes), survol bordé (`lineStrong`), carte ouverte bordée de l'accent
  (2 px). Contenu actuel gardé (texte mis en forme, éléments de liste avec indentation et « + N éléments cochés », miniatures en haut,
  pastilles : enregistrement avec durée, rappel avec date, fichiers ; étiquettes). `CardOptions` fixes comme aujourd'hui.
- Le bouton de l'en-tête crée une note du type de la destination (« Nouvelle note » sur Notes, « Nouvelle liste » sur Listes ; sur une
  étiquette : note avec l'étiquette, comme Ctrl+N aujourd'hui) et l'ouvre dans un onglet (modèle de 03).
- Les autres destinations (Rappels et ses filtres, Archives, Corbeille avec « Vider la corbeille », Notes masquées et leurs filtres,
  recherche dans un dossier) utilisent la même colonne : leurs boutons propres vont dans l'en-tête.
- Sélection multiple (clic droit, Ctrl+clic, Maj+clic) : la barre de sélection (`SelectionBar`) prend la place de l'en-tête ou s'y
  ajoute ; ses actions ne changent pas.
- Le tri ouvre le menu de tri d'aujourd'hui (`ViewMenu`) ; la grille / liste écrit `DisplayOptions` (réglages, comme aujourd'hui).

## Tâches

1. En-tête de la colonne et de chaque destination.
2. Sections et cartes du nouveau style, grille et liste selon la largeur.
3. Carte de la note de l'onglet actif mise en évidence ; clic sur une carte : ouvre ou active son onglet.
4. Barre de sélection dans la colonne ; état vide (`EmptyNotes`) dans le nouveau cadre.
5. Tests d'écran et images `Main_*`, `Hidden_*`, `Reminders_*`, `Labels_*` refaits (clair, sombre) et regardés.

## Hors périmètre

Panneau de l'éditeur (06), raccourcis (07), mise à jour en direct (08).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.theme=light` (base de capture vide) regardée : colonne fidèle à la
  maquette, en grille et en liste.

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

Fait le 16/11/2026 (`desktop/` et 2 chaînes dans `android/`).

**Composants Ardoise ajoutés** (`desktop/.../ardoise/`) :
- `ArdoiseSearchBox` (`ArdoiseFields.kt`, `.search`) : pilule `controlMd` sur `surfaceHigh`, loupe, texte `subtext`, bouton d'effacement ;
  toute la pilule prend le focus ; le curseur se place après le texte quand il est mis de l'extérieur (une recherche lancée depuis
  Archivées). `.kbd` n'est pas fait : la maquette ne l'emploie nulle part.
- `ArdoiseSectionCaption` (`ArdoiseNavigation.kt`, `.cap` : capitales, icône 16, titre annoncé) ; `ArdoiseTag` et `ArdoisePill` ont
  maintenant `containerColor` / `contentColor` (encre d'une note de couleur) ; `ArdoisePill` a `trailingIcon` et `strikethrough`
  (rappel répété, rappel passé).
- Galerie : `ArdoiseSearchBox` (section Toolbar), `ArdoiseSectionCaption` (Navigation), pastille barrée à icône finale (Tags) ; leurs
  12 images refaites.

**Colonne** :
- `ColumnHeader.kt` (nouveau) : en-tête fixe (le grand titre repliable et `nestedScroll` sont retirés), `ContentWidth`, `screenTitle`,
  bouton de l'écran, ligne recherche + bascule grille / liste + tri (`SortMenu` : l'ancien « Affichage et tri » sans la vue). Une seule
  mise en forme pour toutes les destinations : `SecondaryBar` et `HiddenNotesBar` sont supprimés (`HIDDEN_NOTES_BAR_TAG` est posé sur
  l'en-tête des notes masquées). Chaîne ajoutée : `desktop_view_mode` (« Affichage » / « View »), nom du groupe grille / liste.
- `MainScreen.kt` : le bouton flottant est retiré (« Nouvelle note » est dans l'en-tête, même tag `NEW_NOTE_TAG`) ; `NotesList` calcule
  les colonnes (`gridColumns`), espace de 12 dp, marque la carte ouverte, passe 2 ou 3 miniatures selon la vue ; `SectionHeader` utilise
  `ArdoiseSectionCaption` (icône `Keep` pour « Épinglé »). `NotesScreen` reçoit `onSearch` et `beside` (`App.kt` les passe).
- `NoteCard.kt` réécrit : conteneur dessiné à la main (plus d'`ArdoiseCard` : pas d'onde Material, contour au survol, contour d'accent
  par-dessus les miniatures), miniatures (`CardThumbs`), pastilles (`CardPills`), étiquettes en `ArdoiseTag`, cases de liste de 16 dp,
  sémantique `OpenNoteKey` (carte ouverte). `SelectionBar.kt` : barre en pilule de boutons de 32 dp, mêmes actions, à la place de la
  ligne de recherche ; le titre de l'écran reste.
- `reminders/ReminderRows.kt` : titres de période en `ArdoiseSectionCaption`.

**Tests** : `MainScreenTest` (remplace le test du grand titre et celui du menu d'affichage ; +9 : en-tête fixe, bascule et tri,
`gridColumns`, deux colonnes à côté de l'éditeur, carte ouverte, barre de sélection à la place de la recherche, bouton de chaque
destination, archivées / corbeille, recherche depuis les archivées, pastilles), `ArdoiseDesktopComponentsTest` (+3 : champ de
recherche, titre de section, pastille). Adaptés : `RemindersScreenTest` (titres de période en capitales), `EditorAttachmentsScreenTest`
(« 0:02 » est aussi sur la pastille de la carte à côté). Un essai a échoué avant correction : le bouton restait « Nouvelle note » sur
Listes (le type n'était pas lu dans un composable qui s'abonne) ; `theButtonOfTheHeaderCreatesTheNoteOfItsScreen` le couvre.
**Images** : 61 images refaites (`recordRoborazziJvm`) et regardées par planches : `Main_*` (11), `Hidden_*`, `Reminders_*`, galerie, et
celles où la colonne est à côté de l'éditeur (`Editor_*`, `Attachments_*`, `List_*`, `NotesApp_empty_*`, `Settings_english_light`).
`Main_labels_*` et `Labels_hidden_light` (écran des libellés, sans colonne) n'ont pas changé. Capture de la vraie fenêtre
(`captureWindow -Pcapture.sampleData`, clair en grille de 4 colonnes ; sombre avec la note 01 ouverte : 2 colonnes, carte contourée)
regardée : fidèle à la maquette.
**Vérifications** : `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck --continue` vert.
**Documentation** : `docs/agent/desktop-ecran-principal.md` (nouvelle entrée « Colonne des notes »).
**Pour la suite** : le « + » de l'en-tête « Libellés » et le menu d'étiquette restent pour 07 ; 06 trouve le champ de recherche
inchangé (tag `SEARCH_FIELD_TAG`, focus par `searchFocus`) ; 08 : la carte ouverte suit déjà `editors.activeNoteId`.

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **En-tête fixe** : le grand titre repliable d'Android est retiré (la maquette n'en a pas). Où : `ColumnHeader.kt`.
2. **Grille de cartes** : 2 colonnes quand l'éditeur est à côté, sinon colonnes d'au moins 200 dp jusqu'à 4 (comme `.solo`) ; en
   liste, une colonne de 640 dp au plus ; espace entre cartes de 12 dp ; placement en maçonnerie (la carte suivante va dans la colonne
   la plus courte) et non en colonnes CSS qui se remplissent l'une après l'autre. Largeur totale plafonnée à 2 × 640 + marges.
   Où : `gridColumns`, `GRID_MAX_WIDTH`.
3. **Miniatures** : jusqu'à 2 (3 en liste) côte à côte, 80 dp de haut, au lieu d'une seule image 16:9 ; une seule image occupe toute
   la largeur ; « N » (nombre total) sur la dernière quand il y en a plus. Où : `CardThumbs` (`NoteCard.kt`).
4. **Pastille d'enregistrement** : n'existait pas sur la carte (Android n'en montre pas) ; ajoutée comme la maquette : une pastille par
   enregistrement avec sa durée (3 au plus, puis « +N »). Fichiers : pastille « 2 pièces jointes » (texte de `attachments_count`) au
   lieu de l'icône et du chiffre. Rappel : en pastille, avec son texte barré une fois passé et l'icône de répétition à la fin.
5. **Carte ouverte** : contour d'accent de 2 dp, le même que celui de la sélection (la sélection garde en plus sa coche et la
   transparence des autres cartes).
6. **Cartes dessinées à la main** (pas d'`ArdoiseCard`) : pas d'onde au clic, contour `lineStrong` au survol, anneau de focus.
7. **Barre de sélection** : en pilule de boutons de 32 dp à la place de la ligne de recherche (le nom de l'écran et la hauteur de
   l'en-tête restent, la liste ne saute pas) ; le bouton « Nouvelle note » disparaît pendant la sélection (comme l'ancien bouton
   flottant). Où : `SelectionBar.kt`, `ColumnHeader`.
8. **Archivées et Corbeille** : ont la même ligne de recherche (taper lance la recherche de leur dossier dans la vue d'ensemble, comme
   Ctrl+F) et la bascule grille / liste et le tri ; « Vider la corbeille… » est un bouton rouge doux dans l'en-tête de la corbeille et
   de la corbeille des notes masquées (avant : dans le menu ⋮).
9. **Titres de section en capitales** (« ÉPINGLÉ », « AUTRES · PAR DATE DE CRÉATION », périodes des rappels) comme `.cap` ; le texte
   porte les capitales (les tests cherchent « AUTRES · PAR TITRE »).
10. **Bouton du tri** : nom « Trier par » (`sort_by`), son menu n'a plus la liste / grille (elle est dans la bascule). Nom du groupe
    de la bascule : « Affichage » (nouvelle chaîne `desktop_view_mode`).
11. **Titres des écrans** : « Archivées » et « Corbeille » (comme le menu), « Notes masquées ». Filtres (À venir / Passé / Tous,
    Notes / Listes des notes masquées, dossiers d'une recherche) gardés tels quels sous l'en-tête, dans la liste qui défile.
12. **Écart de taille** : le champ de recherche fait 40 dp (maquette 38), comme `controlMd` ; le titre de l'écran est en style
    `title` (24 sp) ; les titres de cartes gardent la taille des réglages de carte (16 sp, semi-gras) et non les 15 sp de la maquette.
