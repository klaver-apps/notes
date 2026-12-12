# 09 Android : éditeur de document

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 08. Statut : tableau de la spec.

## Objectif

Un éditeur de document sur Android, selon le design. Il a :

- le titre et un texte mis en forme comme dans une note ;
- les pages (vignettes, ouverture d'une page) ;
- les labels, la couleur, les rappels, l'archive, la corbeille et le masquage ;
- un enregistrement qui fusionne comme `NoteModel.write` ;
- les points d'entrée pour ajouter des pages (caméra, galerie, PDF), que 10 à 13 brancheront.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Synchronisation » : règles des éditeurs, « UI Framework & Conventions »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D1, D2, D4, D18, D25, D27, D34, « Règles du chantier ».
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (éditeur, états), `docs/agent/documents-scan.md`
   (modèle, API de 04, points d'ouverture relevés par 05, éléments de 08).
4. `presentation/activity/note/EditActivity.kt`, `EditNoteActivity.kt`, `FormattingActionModeCallback.kt`, `NoteActionHandler.kt`,
   `presentation/viewmodel/NoteModel.kt`, `BaseNoteDao.getForEditing`, `NotesBeingEdited`.
5. Le thème et les composants Compose de Commons (`../commons/commons/src/main/kotlin/com/klaver/commons/compose/`), et l'écran de
   démonstration de 02.

## Contexte utile

- **D18** : les écrans des documents sont en Compose, avec le design commun. Le texte doit avoir la mise en forme de l'éditeur de note, qui est en
  Views (`EditActivity`, spans, `FormattingActionModeCallback`). C'est au sous-agent de choisir comment, selon le design. Par exemple :
  `EditActivity` et `NoteModel` repris pour les documents avec une partie Compose pour les pages (`ComposeView`), ou un écran Compose qui
  embarque l'éditeur en Views. Il note son choix.
- **Règles des éditeurs et de la synchro** (`AGENTS.md`) :
  - l'éditeur déclare la note qu'il tient **avant** de la lire (`NoteModel.prefetch` / `setState`, `BaseNoteDao.getForEditing`) ;
  - il la tient seulement tant qu'il a des changements pas encore enregistrés (`NotesBeingEdited`) ;
  - il montre aussitôt une version reçue (`EditActivity.showStoredChange`) ;
  - l'enregistrement fusionne (`NoteModel.write`) et n'écrase jamais.

  Les changements des pages faits en fond (texte OCR de 12, pages reçues, marque « OCR à refaire ») s'affichent aussi.
- **Points d'ouverture** : la carte (08), une notification de rappel, un résultat de recherche, et ceux relevés par 05. Pas les widgets
  (D28). Aucune conversion (D27).
- Labels, couleur, rappels, archive, corbeille, masquage : reprendre les actions existantes des notes.
- Pages : vignettes des pages traitées. Le rendu des pages de PDF importé vient en 13. Les boutons d'ajout de pages appellent des points
  d'entrée que 10 à 13 brancheront.
- Un composant Compose qui manque se fait dans Commons (D34).
- **Essai (D35)** : `SyncDebugReceiver` (étendu en 06) crée un document d'essai avec des pages et du texte OCR. Toujours `adb devices -l`
  et la série. Pas de capture d'écran.

## Tâches

1. Faire l'éditeur de document selon le design, avec la mise en forme du texte.
2. Brancher les points d'ouverture.
3. Écrire l'enregistrement qui fusionne et l'affichage d'une version reçue, avec des tests du modèle : un enregistrement qui fusionne
   avec une version écrite entre-temps, et une version reçue montrée.
4. Brancher les actions des notes : labels, couleur, rappels, archive, corbeille, masquage.
5. Afficher les pages, et ajouter les points d'entrée pour en ajouter.
6. Ajouter les images Roborazzi de l'éditeur (document vide, avec pages, masqué), en clair et en sombre.
7. Mettre à jour `docs/agent/documents-scan.md`.
8. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

Le scan (10, 11), l'OCR (12), les imports (13), l'export (15).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert.
- Tests verts : enregistrement qui fusionne, version reçue affichée, actions (archive, corbeille, masquage).
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`), avec un document d'essai créé par
  `SyncDebugReceiver`.

## Actions de l'utilisateur

Le sous-agent installe l'app et crée le document d'essai. Il s'arrête ensuite avec une liste numérotée de vérifications sur le Pixel 7,
qui couvre l'onglet et les cartes de 08 : pour chaque point, l'action à faire et le résultat attendu.

Exemples de points :

- segment « Documents » et carte du document d'essai ;
- ouvrir le document ;
- titre et texte mis en forme ;
- labels, couleur, rappel ;
- archive et corbeille ;
- masquer et démasquer ;
- recherche d'un mot du texte OCR ;
- document changé sur le PC pendant que l'éditeur est ouvert.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour installer sur
  le Pixel 7 et relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

**Fait** (détail : `docs/agent/documents-scan.md`, « Éditeur de document sur Android ») :

- **Choix D18** : `EditDocumentActivity` étend l'éditeur des notes (`EditNoteActivity` ouvert, `EditActivity(Type.DOCUMENT)`),
  avec les pages en Compose dans des `ComposeView` : bande des pages en tête de `NoteHeader`, « Texte reconnu des pages » sous le
  texte, page ouverte par-dessus l'éditeur dans la même fenêtre. Titre, texte mis en forme, étiquettes, couleur, rappels,
  épinglage, archive, corbeille, masquage, recherche, « Annuler » et toutes les règles de la synchro sont ceux des notes, sans
  copie. Commons : `AppTheme(systemBars = false)` (les barres suivent la couleur de la note) et quatre icônes
  (`rotate_left`, `rotate_right`, `crop`, `auto_fix_high`), commit à part sur `klaver` (`a3a5936c2`).
- **Design** : M5 B (barres de l'éditeur des notes ; en haut retour, épingler, partager, ⋮ ; bande des pages, « 1 / N »,
  « Ajouter des pages » ; titre, étiquettes, texte ; texte reconnu repliable), R2 (appui long puis glisser, écrit au lâcher),
  M5 D (page ouverte : « Page 2 sur 4 », zoom, glisser vers la page suivante, Gauche / Droite / Recadrer / Couleur /
  Supprimer, panneau « Texte reconnu » copiable avec langues et date), M5 E (feuille « Ajouter des pages »), M9 (zone
  « Aucune page » avec Scanner et Importer ; PDF nommé au-dessus de la bande, étiquette « PDF », bloc), M10 B (ligne sous la
  page : « texte à refaire », et « traitement… » / « lecture du texte » par `setPageWork` pour 10 et 12).
- **Points d'ouverture** : `Type.editor` (`AndroidExtensions.kt`) pour tous : `openNote`, `getOpenNoteIntent` (rappels,
  épinglage, widget verrouillé), carte et recherche (`NotesFragment`), `startNewDocument` (source passée à `addPages`),
  « Dupliquer », liens `note://…/DOCUMENT`, `convertTo`, `SyncDebugReceiver open`. `EXTRA_NEW_DOCUMENT` de 08 retiré
  (l'éditeur de document est de type `DOCUMENT`).
- **Enregistrement et synchro** : les pages s'écrivent tout de suite par `DocumentPages` (`NoteModel.documentPages`), puis
  `showStoredChange` les fusionne avec ce que montre l'éditeur ; l'enregistrement du texte fusionne avec elles
  (`NoteModel.write`). `NoteModel.pages` est porté par un `StateFlow` (`shownPages`). Une version reçue, le texte lu en fond,
  une page retravaillée ailleurs s'affichent comme toute version écrite dans la base.
- **Corrections, test rouge d'abord** :
  1. « Supprimer définitivement » depuis l'éditeur laissait les fichiers des pages (`NoteModel.deleteBaseNote`) : rouge avant
     (`DocumentEditorTest`, fichier de la page toujours là), vert après.
  2. Garde-fous du nouvel éditeur, chacun rouge sans sa partie : un document fermé juste après l'ajout d'une page n'est pas pris
     pour un document vide (`checkSave` relit la base d'abord) ; une note ouverte dans l'éditeur de document reste une note
     (`NoteModel.setState`, et `EditActivity.onCreate` ne donne le type de l'éditeur que tant qu'aucune note n'est lue).
- **Sauvegarde « en quittant une note » (question de 07)** : pas de sauvegarde à chaque page ajoutée ; en quittant l'éditeur,
  `checkSave` lance de toute façon la sauvegarde partielle, qui prend les fichiers des pages qui lui manquent.
- **Document changé sur le PC pendant que l'éditeur est ouvert (06)** : sans changement en cours, montré tout de suite (pages,
  titre) ; avec un texte en cours d'écriture, la version attend (note tenue) puis est fusionnée à l'enregistrement : testé.
- **Récepteur de debug** : `document` et `page-rework` acceptent `paper=true` (vraies pages dessinées, que l'éditeur montre).
- **Tests** : `DocumentEditorTest` (18 : ouverture par type, pages et texte, note qui reste une note, page déplacée / supprimée
  écrite tout de suite avec le texte gardé, enregistrement qui fusionne avec des pages écrites entre-temps, nouveau document
  fermé juste après une page, document vide pas gardé, version reçue montrée, version reçue pendant l'écriture fusionnée des
  deux côtés, texte lu en fond montré, archive, corbeille, masquage, document masqué ouvert, suppression définitive, numéros,
  textes, langues, lignes d'état) ; `DocumentEditorScreenshotTest` (10 images : vide, avec pages, masqué, page ouverte,
  feuille « Ajouter des pages », clair et sombre) ; `DocumentsTabTest` mis à jour (la feuille ouvre `EditDocumentActivity`).

**Statut** : `done`. Premier passage : code, tests, documentation, app installée sur le Pixel 7 avec le document d'essai
« Bail essai 09 ». Second passage, après le retour de l'utilisateur : suite complète relancée (démons Gradle arrêtés d'abord),
`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug --continue` verte en 17 min (1001 tests, aucun
échec ; la première suite complète avait 3 échecs, tous de cette sous-étape, corrigés par `koinOnThisApplication()`).
Commits : Notes `f32d2fc4` puis la fin de la sous-étape ; Commons `a3a5936c2` (`klaver`).

**Retour de l'utilisateur (2026-11-22)** : « pour le pixel 7 ça semble bon, continue en autonomie et laisse les agents
tester, je testerai à la fin ». La liste de vérifications ci-dessous reste pour son essai final (21).

**Liste de vérifications (Pixel 7, document d'essai « Bail essai 09 » du récepteur de debug, `paper=true`)** :

1. Segment « Documents » : carte « Bail essai 09 » avec le haut de la page 1, le badge « 7 » pages et « PDF ».
2. Ouvrir : ligne « import.pdf · pages 4 à 7 », bande des pages, « 2 · texte à refaire » en orange sous la page 2, « 1 / 7 »,
   « Ajouter des pages », titre, texte, « Texte reconnu des pages ».
3. Faire défiler la bande : « N / 7 » suit.
4. Appui long puis glisser une page : l'ordre change et reste après réouverture.
5. Toucher une page : « Page 1 sur 7 », zoom, glisser vers la suivante, panneau « Texte reconnu » (langue, date), « Copier »,
   « Gauche » : « Arrive dans une prochaine version » ; Retour ferme.
6. « Supprimer » une page (confirmer) : elle disparaît ; sur le PDF, le PDF entier, ses outils de retravail grisés.
7. Mettre un mot en gras, quitter, rouvrir : gardé.
8. Déplier « Texte reconnu des pages » : « Page 1 », « Page 2 »…, sélectionnable.
9. Label, couleur (barres et bande suivent), rappel (sa notification ouvre l'éditeur de document).
10. « + » de la barre du bas : feuille « Ajouter des pages » ; une ligne : « Arrive dans une prochaine version ».
11. Archiver puis désarchiver.
12. Masquer : visible seulement dans les notes masquées, segment Documents, ouvert avec le verrou ; démasquer.
13. Corbeille puis restaurer.
14. Rechercher « location » : extrait sur la carte ; ouvert, le texte reconnu est déplié.
15. « Nouveau document » → Scanner : « Aucune page » et le message, sans clavier ; Retour : rien n'est gardé.
16. Éditeur ouvert, `page-remove` d'une page par le récepteur de debug : elle disparaît sans fermer l'éditeur.
17. Avec le PC (dossier d'essai `--trial`) : un titre ou un texte changé sur le PC s'affiche dans l'éditeur ouvert ; avec un
    texte en cours de frappe, les deux sont gardés.

**Problèmes et trouvailles** :

- `BitmapFactory.decodeFile` sur un fil d'arrière-plan fait tomber la JVM de Robolectric en natif (« Class not found:
  java/nio/ShortBuffer ») ; décodage par flux (`decodeStream`), qui passe.
- Une image d'une page ouverte demande deux `idle()` : le panneau du texte n'apparaît qu'au second passage.
- Dans la suite complète, Koin tient l'application d'un autre test (celle de `WorkerFactoryTest`, qui le redémarre) : les
  modèles des éditeurs supprimaient alors les fichiers par ses ombres (« Cannot cast ShadowContextImpl to
  ShadowContextImplMedia ») et les images dépendaient de l'ordre des tests. `koinOnThisApplication()` (`test/TestUtils.kt`)
  redémarre Koin sur l'application du test ; vérifié dans les deux ordres (avec et sans `WorkerFactoryTest` avant).
- Roborazzi de `ScreenshotTests/editNote` (relevé par 08) : je n'ai réenregistré que mes images.

**Ce que la suite doit savoir** :

- **10, 11, 13** : brancher `EditDocumentActivity.addPages(source)` ; écrire les pages par `changePages { add(it, pages) }`
  (une page dès la photo prise, Q1) ; `setPageWork(page, PROCESSING)` pendant le traitement ; 11 : `rotate`, `crop`,
  `changeColor` (`PageViewerActions`) et `DocumentPages.replaceProcessed`.
- **12** : `setPageWork(page, READING)`, puis `writeText(…, byEditor = true)` si l'éditeur tient la note ; la ligne « Texte :
  1 page sur 3 · Annuler » et sa barre (M10) restent à faire.
- **13** : un PDF n'a qu'une place dans la bande (pas dessiné) : y dessiner ses pages (`PageSheet`, `PdfRenderer`) ; l'image
  d'origine n'est pas tournée selon son EXIF (`decodePage`), à voir pour une image importée gardée telle quelle.
- **15** : remplacer « partager » de la barre du haut par l'export (M6), et « partager » de la page ouverte au besoin.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Ajouter des pages et retravailler une page disent « Arrive dans une prochaine version de Notes »** (message court) jusqu'à
   10 à 13, plutôt que des boutons grisés ou cachés : le design est montré entier. Où : `EditDocumentActivity.addPages`,
   `rotate`, `crop`, `changeColor`.
2. **Un nouveau document ouvert depuis la feuille « Nouveau document » passe tout de suite la source choisie à `addPages`** (donc
   ce message dès l'ouverture, en attendant 10 à 13) et n'ouvre pas le clavier.
3. **Un PDF importé a une seule place dans la bande** (icône PDF, étiquette « PDF »), son nom et ses pages au-dessus
   (« contrat.pdf · pages 3 à 14 ») ; la maquette montre chacune de ses pages : à faire avec leur rendu en 13.
4. **« Importer » de la zone « Aucune page » ouvre la feuille « Ajouter des pages »** (Scanner y est aussi), faute d'un choix
   Images / PDF à part.
5. **Page ouverte** : « partager » partage l'image de la page ; pas de menu ⋮ (rien à y mettre avant 15). Supprimer demande
   confirmation (les fichiers partent tout de suite, pas d'« Annuler »).
6. **« Texte reconnu des pages » compte aussi les pages au texte tiré d'un PDF** (« 14 pages · Français ») ; il s'intitule
   « Texte du PDF » quand tout vient du PDF. Ouvert depuis une recherche dont les mots sont dans ce texte, il est déplié.
7. **Indication du texte** : « Texte » (maquette) au lieu de « Note ».
