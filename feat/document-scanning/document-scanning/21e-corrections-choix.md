# 21e Corrections des choix de l'utilisateur

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-06 après la validation des choix
> par l'utilisateur (page locale de validation : 17 questions Q1–Q17, 228 choix des sous-étapes, dont 12 « vraies questions » après
> tri). Lancement demandé par l'utilisateur : **2026-12-07 à 20 h 01**. Trois lots : A (Android), B (PC), puis C (commun : synchro,
> PDF, bandeau des deux apps). Modèle : `opus` / `high` pour chaque lot. Statut : tableau de la spec.

## Objectif

Appliquer les réponses de l'utilisateur : chaque point ci-dessous est une décision prise, à faire telle quelle (pas à rediscuter).
Pour chaque point qui corrige un comportement : test qui échoue d'abord (règle de `CLAUDE.md`), puis correction ; pour un changement
d'affichage : images Roborazzi. Les identifiants (`Q3`, `06.1`…) renvoient à `feat/document-scanning/choix-a-valider.md` et aux
sections « Choix à vérifier » des sous-étapes.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`, la spec (`../document-scanning.md`, « Suivi des sous-étapes » et « Règles apprises en route » de la
   dernière « Reprise de l'orchestration »).
2. Ce fichier, puis pour chaque point de ton lot la ligne d'origine dans le fichier de sa sous-étape (« Choix à vérifier ») ou dans
   `feat/document-scanning/tests-manuels.md` (« Questions à trancher », Q1–Q17), et `../choix-a-valider.md`.
3. `docs/agent/documents-scan.md` et les pages de `docs/agent/` du sujet touché.

## Lot A · Android (`opus` / `high`)

- **A1 · Q3 (MA15)** : titre en **gras** dans l'éditeur des notes, des listes et des documents (Android) ; la puce « + Label » reste
  comme aujourd'hui. Le PC : seulement si son titre n'est pas déjà en gras (le dire).
- **A2 · Q7 (MA22)** : un **cadenas** (verrouiller tout de suite) dans la barre du haut de l'écran des notes masquées, comme la maquette
  M11.
- **A3 · Q8 (MA23)** : la pastille du nombre de pages des cartes d'Android passe **sombre, 64 %** (comme la maquette et le PC).
- **A4 · 10.2** : un **aperçu de la page traitée après la photo** (vignette agrandie brève, voir « Réponses de l'utilisateur »).
- **A5 · 10.3** : « Finish » **grisé tant qu'il n'y a pas de page** (la croix reste pour fermer).
- **A6 · 21b.5** : une note, une liste ou un document **vide** (ni titre ni contenu, ni page) laissé quand le système a tué l'app est
  **supprimé tout seul au démarrage suivant**, pour les trois types.

## Lot B · PC (`opus` / `high`)

- **B1 · 17.1** : sur l'écran **Notes**, glisser des images ou des PDF sur la colonne montre aussi la zone « Nouveau document », et le
  dépôt crée un document (sur une note ouverte, le dépôt en pièce jointe reste comme aujourd'hui).
- **B2 · 18.4** : dans un document, **Ctrl+E = chasse fixe**, comme dans les notes ; l'export en PDF passe à **Ctrl+Maj+E** (menus,
  bulles, aide des raccourcis, site).
- **B3 · 21c.1** : dans un éditeur étroit, « Ajouter des pages… » devient **l'icône seule** (avec sa bulle) quand la place manque.
- **B4 · 21c.8** : « Enregistrer l'image… » retire aussi les **métadonnées des WebP** (comme JPEG et PNG, demande P8).
- **B5 · Q14** : reporter les **séparateurs d'Ardoise** de Commons (`2be9c188d`, `c628f3c51`) sur les composants du PC, avec
  `ArdoiseButton.kt` et `ArdoiseFeedback.kt` de `d5c30fab8`, puis `:desktop:updateArdoiseSources` : `:desktop:checkArdoiseSources`
  vert.
- **B6 · Q1 et Q5** (rien à changer) : boutons secondaires pleins gris et piste pleine des segments restent ceux d'Ardoise.

## Lot C · Commun (`opus` / `high`, après A et B)

- **C1 · 06.1** : une page **retravaillée sur les deux appareils** avant la synchro : **seule la plus récente est gardée** (au lieu des
  deux images l'une après l'autre). Fusion de `:shared`, des deux côtés, tests de fusion compris.
- **C2 · 06.7** : un document **dans la corbeille qui est modifié** en sort (restauré) ; la lecture du texte en fond seule ne le sort
  pas (modification de l'utilisateur, voir « Réponses de l'utilisateur »).
- **C3 · 14.4** : un document qui n'est **qu'un seul PDF importé signé** est exporté **tel quel, à l'octet près** (signature valide,
  métadonnées d'origine gardées) ; tous les autres PDF restent nettoyés (P8). Détecter la signature (`/Sig`, `/ByteRange`) ; mêmes
  octets sur les deux apps.
- **C4 · Q9 (MA21, MP16)** : refus « mettez à jour » de la synchro : **bandeau `warning`** « Mettez à jour Notes sur … » avec « Rien
  n'est perdu… » sur les deux apps (comme M11 et P7), et l'état **« À mettre à jour »** dans le menu du PC.
- **C5 · 21d.4** : la barre de progression sans point ni écart est dans Commons : vérifier que **toutes les apps** qui l'utilisent
  compilent et que leurs images Roborazzi sont à jour (réenregistrer celles qui changent, dans Commons et dans chaque app).

## Hors périmètre (décidé, rien à faire)

Q2 (icône de la torche en contour), Q4, Q6, Q10 à Q13, Q16 : on garde l'app d'aujourd'hui. Q15 : fait par l'utilisateur
(`backup-e2e.sh --reset-phone`, vert après P18). Q17 : adresse du code source à remplir avant de publier (aucune adresse donnée).
10.13, 11.3, 16.3, 16.12, 21c.9 : on garde l'app d'aujourd'hui. Les 181 choix validés d'office et les 31 validés par l'utilisateur.

## Réponses de l'utilisateur

- 10.2 (2026-12-06) : « vignette agrandie brève » : après chaque photo, la page traitée (recadrée, redressée) s'affiche en grand
  environ 1 s par-dessus l'aperçu, puis file dans la bande ; on peut photographier aussitôt (l'aperçu ne bloque pas le déclencheur).
- 06.7 (2026-12-06) : « modification de l'utilisateur » : si l'utilisateur modifie le document (titre, texte, pages) sur l'autre
  appareil alors qu'il est dans la corbeille ici, la synchro le restaure ; le texte lu automatiquement (OCR) ne le restaure pas.

## Conditions de succès

- Chaque point fait ou expliqué ; tests rouges puis verts ; `ktfmtCheck`, suites des modules touchés vertes ; images regardées.
- `docs/agent/`, site (`documentation/`) et `tests-manuels.md` à jour (points de test au minimum de texte).
- Après les trois lots : « Tout vérifier » vert (commande de `CLAUDE.md`), `:desktop:checkArdoiseSources` compris.

## Fin de la sous-étape

Statut `done` dans le tableau de la spec quand les trois lots sont faits et que l'utilisateur a refait ses points de test. Puis 22.

## Notes du sous-agent

### Lot A (Android)

Chaque point : test rouge sur le code d'avant (message noté), vert après. Pixel 7 absent (`adb devices -l` vide tout du long) :
rien vu à l'écran, tout est vérifié par les tests JVM ; à voir à la main : points « 21e › Téléphone » de `tests-manuels.md`.

- **A1 · Q3 (C)** : titre de l'éditeur en gras (700) pour notes, listes et documents (`activity_edit.xml`,
  `textFontWeight="@integer/ardoise_weight_bold"` sur le style `title` d'Ardoise, 650) ; « + Label » et barre du bas inchangés.
  `EditorTitleTest` (trois types) : rouge `expected:<700> but was:<400>` (sous Robolectric, le 650 était dessiné en 400 : c'est
  ce que MA15 avait vu sur les images). **PC** : le titre des notes et des listes est déjà en gras (`documentTitle`, 700,
  `TitleField`) ; le titre du panneau d'un document de la visionneuse reste en `title` / `headline` (650 / 600), non touché.
- **A2 · Q7 (A)** : cadenas (`lock`, `ardoise_ic_lock`) après la loupe dans la barre des notes masquées (et de leurs archives et
  corbeille) : verrouille et revient à l'écran d'avant (`MainActivity.lockHiddenNotes`) ; chaîne `lock_hidden_notes` (en, fr).
  `HiddenNotesPadlockTest` : rouge « no padlock in the top bar of the hidden notes ».
- **A3 · Q8 (B)** : pastille du nombre de pages sombre dans les deux thèmes (`page_count_badge`, teinte `pageCountBadgeColor` :
  `scrim` du thème sombre, `#A6000000`, comme le PC). `DocumentsTabTest` « the badge of the number of pages… » : rouge
  « the badge is light: #52000000 ». Deux parties essayées une à une : sans le dessin opaque la teinte donnait `#35000000`
  (rouge) ; la teinte était aussi remise à `null` par le passage des couleurs de la carte (corrigé là).
- **A4 · 10.2** : page traitée en grand par-dessus l'aperçu 1 s, puis elle rapetisse et descend vers la bande (0,35 s) ; le
  déclencheur reste actif (`CameraModel.onPagesProcessed` / `shownProcessed`, `ProcessedPagePreview`). `DocumentCameraTest.
  aPageProcessedIsShownBigAMomentWhileTheShutterStaysReady` : rouge « Timed out » (rien de montré) ; ajoutés après :
  `CameraModelTest.eachPageProcessedIsShownOnce`, `CameraScreenTest.aPageProcessedIsShownBigAboutASecond…`, images
  `CameraScreenScreenshotTest/08_processed_page_*`.
- **A5 · 10.3** : « Finish » grisé sans page (`enabled = count > 0`), la croix ferme. `CameraScreenTest.finishIsGreyedWithoutAPage` :
  rouge « Finish can be pressed without a page ».
- **A6 · 21b.5** : `EditorNewNotes` (`data/`) garde les ids des notes créées par un éditeur jusqu'à sa fin ; au premier écran
  principal de chaque processus, celles restées vides (règle de `NoteModel.isEmpty`) sont supprimées dans une transaction,
  sauf la note d'un éditeur ouvert dans ce processus. `EmptyNotesLeftByEditorsTest` (note, liste, document ; une note titrée et
  une note vide reçue gardées ; éditeur encore ouvert ; éditeur restauré) : rouge, les trois notes vides restaient ; essai sans
  `EditorNewNotes.opened` : `theEmptyNoteOfAnEditorRestoredIsKept` rouge (la note de l'éditeur restauré était supprimée).
- **Vérifié** : tests ci-dessus ; `verifyRoborazziDebug --tests 'com.klaver.notes.presentation.*'` vert (453 tests, images
  comprises) ; `:android:ktfmtCheck`. 51 images réenregistrées ou nouvelles (éditeurs : titre ; notes masquées : cadenas ; onglet Documents :
  pastille ; caméra : « Finish » grisé, page traitée), regardées. La suite JVM complète n'a pas tourné : le premier
  `verifyRoborazziDebug` entier a été arrêté par le manque de mémoire de la machine (autre lot en parallèle) ; les tests hors de
  `presentation` (données, synchro, sauvegardes) restent à passer dans « Tout vérifier ».

### Lot B (PC)

- **B1 · 17.1** : `MainModel.dropZones` offre « Nouveau document » aussi sur l'écran Notes et sur l'onglet Notes des notes
  masquées (document masqué là), jamais sur les listes ; une note ouverte garde son dépôt en pièces jointes (pas de zone sur
  elle). Tests rouges puis verts : `DocumentsModelTest` (`theZonesOfADrag…`, `aDropOnTheColumnOfTheNotes…`,
  `aDropOnTheColumnOfTheHiddenNotes…`), `DesktopDropTest.onTheNotesFilesFromDolphin…` (vrais événements AWT : sur la note,
  pièce jointe ; sur la colonne, nouveau document). Images `Documents_drop_notes_light/dark`. Relevé : `followSettings` relit
  l'onglet choisi dans les réglages sur un autre fil, un test qui change deux fois d'onglet attend donc (`poll`).
- **B2 · 18.4** : dans un document, Ctrl+E = chasse fixe dans le texte (comme une note), Ctrl+Maj+E = « Exporter en PDF… »
  (aussi depuis le texte) ; menu ⋮ « Exporter en PDF… (Ctrl+Maj+E) ». Test rouge puis vert
  `DocumentGesturesTest.ctrlEInTheTextIsTheMonospaceAndCtrlShiftEExports` ; tests d'export passés à Ctrl+Maj+E. L'app n'a pas
  d'écran d'aide des raccourcis : site (`using-the-app.mdx`) et `docs/agent/` mis à jour.
- **B3 · 21c.1** : `AddPagesButton` (`DocumentViewer.kt`) mesure le bouton avec ses mots à part (hors sémantique) et montre
  l'icône seule (`ArdoiseToolButton`, bulle « Ajouter des pages… ») quand la place manque. Test rouge puis vert
  `DocumentViewerScreenTest.inAnEditorTooNarrowAddPagesIsItsIconAlone` ; image `DocumentViewer_narrower_edit_light` (600 px).
- **B4 · 21c.8** : `imageWithoutMetadata` (`:scan-core`) retire des WebP `EXIF`, `XMP `, tout autre bloc et ce qui suit
  l'image, remet les drapeaux de `VP8X` ; garde `VP8X`, `VP8 `, `VP8L`, `ALPH`, `ANIM`, `ANMF`, `ICCP`. Tests rouges puis
  verts : `ImageMetadataTest.aWebpLosesItsExifItsXmpAndWhatFollowsIt` et
  `DocumentExportsMetadataTest.theWebpOfAPageSavedSaysNothingOfThePhoto` (vrai WebP de Skia, relu par Skia). Rien de visible
  à la main : une page WebP n'est enregistrée telle quelle que sans `processed` (pas de point dans `tests-manuels.md`).
- **B5 · Q14** : reporté de Commons (`c0e93381c..d5c30fab8`) : bord `line` des menus (`ardoiseMenuBorder`, menu déroulant,
  panneau, popover, menu du clic droit), `ArdoiseListDivider` en retrait des deux côtés (ou du texte au bord de fin avec une
  icône), état de survol des pastilles de l'accent sur leur rond, trait sous la barre du haut quand le contenu passe dessous
  (`ArdoiseTopAppBar(scrolled)`, réglages et appareils). `ArdoiseButton.kt` et `ArdoiseFeedback.kt` étaient déjà suivis.
  `:desktop:updateArdoiseSources` fait, `checkArdoiseSources` vert. Test `ArdoiseSeparatorsTest` ; 34 images réenregistrées
  (galerie, menus, réglages, appareils, crédits…), regardées. Commons non modifié.
- **B6 · Q1, Q5** : rien à changer (bouton `Secondary` plein et piste pleine des segments d'Ardoise gardés).

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

- **A · cadenas sur les trois écrans des notes masquées** (notes, archives, corbeille), pas seulement le premier ; il revient à
  l'écran d'où elles ont été ouvertes, comme les quitter. Où : `MainActivity.onCreateOptionsMenu`, `lockHiddenNotes`.
- **A · page traitée en grand** : centrée sur l'aperçu entre la barre du haut et le déclencheur, en feuille de papier, sans voile
  sur l'aperçu ; 1 s puis 0,35 s de sortie (rapetisse vers le bas, s'efface), sans viser la case exacte de la bande ; seulement
  pour les pages de cette ouverture de la caméra, la dernière quand plusieurs finissent ensemble, aucune si le traitement échoue.
  Où : `ProcessedPagePreview`, `CameraModel.onPagesProcessed`.
- **A · pastille** : le `scrim` sombre d'Ardoise (65 %, 80 % en contraste élevé) plutôt qu'un 64 % recopié. Où : `pageCountBadgeColor`.
- **A · notes vides au démarrage** : nettoyées au premier écran principal du processus (pas au démarrage de l'application : un
  éditeur restauré y aurait perdu sa note) ; une note vide qui n'a qu'une étiquette, une couleur ou un rappel est supprimée,
  comme à la fermeture de l'éditeur ; limite : un éditeur d'une autre tâche (partage) pas encore recréé perd sa note vide si
  l'écran principal s'ouvre avant lui (il en refait une, toast « Can’t find note »). Où : `EditorNewNotes`.

- **B · dépôt sur les notes** : la zone « Nouveau document » vaut aussi pour l'onglet Notes des notes masquées (document
  masqué), pas pour les listes ; elle s'affiche pour tout fichier glissé (un fichier qui n'est ni image ni PDF est dit
  « laissé de côté », comme sur l'écran Documents). Où : `MainModel.dropZones`, `isNotesScreen`.
- **B · trait sous la barre du haut** : le PC n'a pas de `scrollBehavior` ; la barre prend la couleur `bar` et son trait dès
  que la page des réglages ou des appareils a défilé (`scroll.canScrollBackward`), sans animation de couleur. La barre de
  navigation du bas et le choix exclusif en feuille de Commons n'ont pas d'équivalent sur le PC. Où : `ArdoiseTopAppBar`.
- **B · « Ajouter des pages… » en icône** : bouton d'outil rond (`ArdoiseToolButton`, encre secondaire) plutôt qu'un petit
  bouton sans mots. Où : `AddPagesButton`.
