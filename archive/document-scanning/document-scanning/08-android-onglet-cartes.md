# 08 Android : onglet et cartes

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 01, 04 (et 05). Statut : tableau de
> la spec.

## Objectif

Dans la vue d'ensemble Android, un troisième segment « Documents » montre la grille des documents, avec leurs cartes selon le design.
La recherche trouve les documents par leur texte, OCR compris, et l'écran des notes masquées montre aussi les documents masqués.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« UI Framework & Conventions »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D1, D5, D18, D36, « Règles du chantier » (notes masquées, design).
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (sélecteur, carte, états), `docs/agent/documents-scan.md`
   (modèle, API, requêtes de 04, notes de 05).
4. `android/src/main/res/layout/overview_tabs.xml`, `presentation/activity/main/MainActivity.kt` et les fragments de la vue d'ensemble,
   `BaseNoteVH`, `BaseNoteAdapter` et leurs layouts, `NotesPreferences` (`overviewTab`, `hiddenOverviewTab`), les tests Roborazzi de la
   vue d'ensemble.

## Contexte utile

- **D5** : troisième segment « Documents », à droite de « Notes » et « Listes », dans le `MaterialButtonToggleGroup` de
  `overview_tabs.xml`. Les préférences `overviewTab` et `hiddenOverviewTab` prennent la nouvelle valeur, et les anciennes valeurs se
  lisent toujours. Il n'y a pas de menu latéral sur Android.
- **D18** : la vue d'ensemble et ses cartes restent en Views (`BaseNoteVH`), aux styles et tokens du design commun de Commons, sans copier de
  valeur ni de ressource de Commons.
- La carte (vignette de la première page traitée, nombre de pages, labels…) suit le design. Les vignettes se chargent hors du fil
  principal, comme les images des notes.
- Les autres listes (labels, archive, corbeille, rappels, résultats de recherche) montrent les documents comme le décide `design.md`.
- **Notes masquées** : un document masqué n'est jamais listé hors de son écran.
- L'ouverture d'un document (clic sur la carte, bouton d'ajout) se branche sur l'éditeur en 09 : ici, un point d'entrée unique, sans
  écran.
- Pas de texte en dur : chaînes dans `android/src/main/res/values*/strings.xml`, avec les traductions comme le fait le dépôt.

## Tâches

1. Ajouter le segment « Documents » et étendre les préférences, avec la lecture des anciennes valeurs.
2. Faire la grille des documents et la carte d'un document selon le design.
3. Brancher la recherche (texte OCR et texte des PDF importés, requêtes de 04) et l'écran des notes masquées.
4. Montrer les documents dans les autres listes, selon `design.md`.
5. Écrire les tests : préférences, recherche par le texte d'une page, document masqué jamais listé hors de son écran. Ajouter les images
   Roborazzi de la grille et des cartes, en clair et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`.

## Hors périmètre

L'éditeur de document (09) ; le scan et les imports (10–13).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert, nouvelles images enregistrées
  (`recordRoborazziDebug`) puis vérifiées.
- Tests verts : préférences (anciennes et nouvelles valeurs), recherche par le texte OCR, document masqué.

## Actions de l'utilisateur

Aucune : la vérification sur le téléphone de l'onglet et des cartes se fait avec celle de 09.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés et les images Roborazzi (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

**Fait** (détail : `docs/agent/documents-scan.md`, « Onglet et cartes sur Android ») :

- **Segment « Documents »** (`overview_tabs.xml`, `OverviewTabDocuments`) dans la vue d'ensemble et dans l'écran des notes
  masquées (`NotesOverviewFragment.TAB_TYPES`, `segmentOf`, `typeOf`, titre ; `OverviewPageFragment` : fond et textes de
  l'état vide). Les préférences `overviewTab` / `hiddenOverviewTab` gardaient déjà le nom du type : `DOCUMENT` se lit et
  s'écrit, `NOTE` et `LIST` se lisent comme avant, une valeur inconnue ouvre les notes (testé).
- **Carte A** dans `BaseNoteVH` : haut de la page 1 (Glide, transformation `TopCrop`, hors du fil principal, pas gardé en
  mémoire pour un document masqué), badge du nombre de pages (pages d'un PDF comptées), badge « PDF », texte du document ou
  sinon début du texte reconnu en gris (`DocumentCardTexts`, lu dans `PageTextIndex` hors du fil principal). Mêmes cartes dans
  les étiquettes, archives, corbeille et résultats de recherche (Q6), rien à faire de plus.
- **Recherche** : les requêtes de 04 trouvaient déjà un document par son texte ; la carte montre maintenant l'extrait de la
  page qui contient le mot, surligné.
- **Bouton « Nouveau document »** (icône `add`) et sa feuille `NewDocumentBottomSheet` (Scanner, Images de la galerie,
  Fichier PDF, avec une ligne d'aide : `Action.summaryResId` ajouté à `ActionBottomSheet`). Appui long du bouton : « Nouveau
  document » en plus. Indication de recherche « Rechercher dans vos documents ».
- **Point d'entrée unique** : `MainActivity.startNewDocument(source: DocumentSource)`. Aujourd'hui, les trois sources ouvrent
  l'éditeur des notes sur un nouveau document (`EditActivity.EXTRA_NEW_DOCUMENT`, source dans `EXTRA_DOCUMENT_SOURCE`) : il
  est enregistré comme document s'il a un contenu, oublié s'il reste vide.
- **Défaut corrigé** (test rouge d'abord) : un document ouvert dans l'éditeur des notes devenait une **note** quand l'éditeur
  était recréé (rotation, thème) puis enregistré : `EditActivity.onCreate` remettait `noteModel.type` au type de l'éditeur
  alors que `setState` n'est pas rappelé. Test `DocumentsTabTest.a document stays a document when its editor is recreated` :
  rouge avant (`expected:<DOCUMENT> but was:<NOTE>`), vert après.
- Textes : `values/strings.xml` et `values-fr/strings.xml` (les autres langues du dépôt ne reçoivent pas les nouvelles clés,
  comme pour les sous-étapes d'avant) ; « empty_hidden_notes_message » dit maintenant « notes, listes et documents ».
  Icônes : alias `document`, `photo_camera`, `picture_as_pdf` (`ardoise_icon_aliases.xml`), `document_14.xml`,
  `pdf_badge.xml`. Rien dans Commons.
- Tests : `DocumentsTabTest` (12 : onglet et préférences, cartes, notes masquées, recherche, feuille, nouveau document,
  document recréé) ; images `android/src/screenshots/DocumentsTabTest/` (onglet, notes masquées, recherche, feuille ; clair
  et sombre). Les images existantes qui montrent le sélecteur ont été réenregistrées (troisième segment, plus de coche).

**Ce que la suite doit savoir** :

- **09** : brancher l'éditeur de document sur `MainActivity.startNewDocument` (aujourd'hui `EditNoteActivity` avec
  `EXTRA_NEW_DOCUMENT`) et sur les points d'ouverture (`NotesFragment.onClick`, `openNote`…). Le correctif de
  `EditActivity.onCreate` (type gardé à la recréation) est à reprendre si l'éditeur de document reste sur `EditActivity`.
- **10, 11, 13** : la source choisie arrive dans `startNewDocument(source)` (`DocumentSource.SCAN`, `GALLERY`, `PDF`).
- **13** : la carte d'un document dont la première entrée est un PDF n'a pas d'image (seulement la place grise et les
  badges) : y dessiner la première page du PDF (`List<NotePage>.cardImage()` rend `null` pour un PDF).
- **17** (PC) : mêmes règles de carte (badge des pages, « PDF », texte reconnu en gris) ; nouvelles chaînes réutilisables
  (`documents`, `pages_count`, `search_documents`, `empty_documents_title`…).
- Tests Robolectric qui chargent des images par Glide : `Glide.tearDown()` entre les tests et dossiers de l'application de
  Koin (voir `docs/agent/documents-scan.md`).

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Plus de coche sur le segment choisi** (Notes, Listes et Documents, vue d'ensemble et notes masquées) : avec les comptes,
   « Documents 4 » et la coche ne tenaient pas (libellé coupé en « Docume… » sur un Pixel 5). Le segment choisi se voit à sa
   couleur, comme dans la maquette ; marges des segments réduites. À changer : `NotesOverviewFragment` (ancienne
   `updateCheckedIcon`) et `overview_tabs.xml`.
2. **Les trois lignes de la feuille « Nouveau document » ouvrent pour l'instant l'éditeur des notes sur un nouveau
   document** (vide, enregistré comme document s'il a un contenu), en attendant 09 à 13. Autre choix possible : des lignes
   grisées. À changer : `MainActivity.startNewDocument`.
3. **Badge du nombre de pages sur le voile des badges d'images des notes** (`image_count_badge`, `ardoise_scrim`) : en thème
   clair il est léger sur une page blanche (la maquette le montre plus sombre). Gardé pour rester comme les images des notes.
4. **Indication de la barre de recherche dans l'onglet Documents** : « Rechercher dans vos documents » (comme « … vos
   listes » dans l'onglet Listes), alors que la maquette garde « Rechercher dans les notes ». La recherche porte sur tous les
   types dans les deux cas.
5. **Appui long sur le bouton flottant** : propose « Nouveau document » en plus de « Nouvelle note » et « Nouvelle liste »
   (ouvre la feuille).
6. **Image d'un document masqué** : jamais gardée dans le cache mémoire de Glide (`skipMemoryCache`), son texte reconnu non
   plus (`DocumentCardTexts`), par analogie avec la règle du PC. Les images des notes masquées ne sont pas touchées.
