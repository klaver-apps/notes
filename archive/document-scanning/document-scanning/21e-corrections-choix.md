# 21e Corrections des choix de l'utilisateur

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-06 après la validation des choix
> par l'utilisateur (page locale de validation : 17 questions Q1–Q17, 228 choix des sous-étapes, dont 12 « vraies questions » après
> tri). Lancement demandé par l'utilisateur : **2026-12-07 à 20 h 01**. Trois lots : A (Android), B (PC), puis C (commun : synchro,
> PDF, bandeau des deux apps). Modèle : `opus` / `high` pour chaque lot. Statut : tableau de la spec.

## Objectif

Appliquer les réponses de l'utilisateur : chaque point ci-dessous est une décision prise, à faire telle quelle (pas à rediscuter).
Pour chaque point qui corrige un comportement : test qui échoue d'abord (règle de `CLAUDE.md`), puis correction ; pour un changement
d'affichage : images Roborazzi. Les identifiants (`Q3`, `06.1`…) renvoient à `archive/document-scanning/choix-a-valider.md` et aux
sections « Choix à vérifier » des sous-étapes.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`, la spec (`../document-scanning.md`, « Suivi des sous-étapes » et « Règles apprises en route » de la
   dernière « Reprise de l'orchestration »).
2. Ce fichier, puis pour chaque point de ton lot la ligne d'origine dans le fichier de sa sous-étape (« Choix à vérifier ») ou dans
   `archive/document-scanning/tests-manuels.md` (« Questions à trancher », Q1–Q17), et `../choix-a-valider.md`.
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
- **B5 · Q14** : reporter les **séparateurs du design commun** de Commons (`2be9c188d`, `c628f3c51`) sur les composants du PC, avec
  `ArdoiseButton.kt` et `ArdoiseFeedback.kt` de `d5c30fab8`, puis `:desktop:updateArdoiseSources` : `:desktop:checkArdoiseSources`
  vert.
- **B6 · Q1 et Q5** (rien à changer) : boutons secondaires pleins gris et piste pleine des segments restent ceux du design commun.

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
  `textFontWeight="@integer/ardoise_weight_bold"` sur le style `title` du design commun, 650) ; « + Label » et barre du bas inchangés.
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
- **B6 · Q1, Q5** : rien à changer (bouton `Secondary` plein et piste pleine des segments du design commun gardés).

### Lot C (commun)

Chaque point : test rouge sur le code d'avant (message noté), vert après, des deux côtés. Pixel 7 absent tout du long
(`adb devices -l` vide) : rien d'essayé sur le téléphone ni par `sync-e2e.sh` ; à voir à la main : « 21e › Les deux apps »
de `tests-manuels.md`.

- **C1 · 06.1** : une page retravaillée des deux côtés garde l'image de la version changée en dernier
  (`mergePage(firstIsLater)`, `NoteMerger.pages`) ; au même moment, celle choisie par les noms des fichiers ; sans base
  (réappairage, copie ancienne), les deux images comme avant. Les fichiers de l'image perdante partent (Android :
  `dropPageFiles` ; PC : un jour, comme toute pièce jointe). Rouges : `PagesMergeTest.aPageWorkedAgainOnBothSidesKeepsThe
  MostRecentImageOnly` (« the image made last expected… »), `…AtTheSameMomentKeepsOneImage` (`expected:<2> but was:<3>`),
  `DocumentSyncTest` « a page worked again on both devices keeps the most recent image… » (`expected:<[cropped.jpg]> but
  was:<[turned.jpg, cropped.jpg]>`), `SyncSynchronisationTest.pagesChangedOnBothDevicesWhileApartAreMerged` (PC, une image
  de trop). Adaptés : `SyncSessionSimulationTest` (une image peut céder la place à celle faite de la même page de l'autre
  côté, jamais revenir à celle remplacée), `SyncDocumentsTest`, le tirage au hasard de `PagesMergeTest`, `sync-e2e.sh`
  (scénario `documents` : trois pages, l'image du PC).
- **C2 · 06.7** : déjà le comportement depuis 06 (`NoteMerger.rewritten` ignore les textes des pages). Tests ajoutés des
  deux côtés, verts d'emblée sur le code d'avant (rien à corriger) : `DocumentSyncTest` « a document in the bin leaves it
  when the user changes it on the other device, not for a text read » et
  `SyncSynchronisationTest.aDocumentInTheBinLeavesItWhenTheUserChangesItOnTheOtherDeviceNotForATextRead` (titre, texte,
  pages ; texte lu par l'OCR : reste à la corbeille).
- **C3 · 14.4** : un document qui n'est qu'un PDF importé signé sort à l'octet près, à toutes les qualités
  (`DocumentPdfWriter.isSigned` : `signatureDictionaries` avec `/ByteRange`, ou `/Perms` signé). Contrat commun
  `aDocumentThatIsOneSignedImportedPdfIsThatPdfByteForByte`, rouge sur les deux apps (`LOW: array lengths differed,
  expected.length=10229 actual.length=10677`). Fixture `signed.pdf` : `contract.pdf` signé par une mise à jour
  incrémentale (certificat auto-signé fait pour l'essai), `pdfsig` : « Signature is Valid », « Total document signed ».
  Les PDF des tests des deux apps restent identiques à l'octet (`build/test-pdf/`).
- **C4 · Q9** : Android : sous l'appareil, « Synchronisation arrêtée » en `warning` et le bandeau `ArdoiseBanner` de
  Commons (Compose dans l'écran en Views, `DevicesFragment.addUpdateRow`) ; PC : même chose (`ArdoiseBanner` porté dans
  `ArdoiseFeedback.kt`, `ArdoiseListRow(warning)`, `UpdateBanner`), et « À mettre à jour » en `warning` dans le menu
  (`deviceShortStatus`, `ArdoiseDeviceRow(warning)`) ; une coupure reste « À vérifier ». La barre système garde ses
  messages. Rouges : `DevicesScreenTest.appsThatCantTalkSayWhichOneToUpdateInABanner` (Android : vrai `SyncManager`
  face à un PC qui répond par un `hello` d'un autre format ; « No views… sync_stopped », la ligne disait encore « Update
  Notes on this device to synchronise » ; PC : « could not find … 'Synchronisation stopped' »),
  `LiveUpdateScreenTest` (`[Pixel 7, À mettre à jour]`). Images nouvelles, regardées : Android
  `DevicesScreenTest/11_update_this_phone`, `12_update_the_computer` ; PC `Devices_update_other_light`,
  `Devices_update_this_fr_dark`, `Menu_device_update_light`. Les autres images des appareils d'Android, réécrites par
  l'enregistrement avec 44 × 3 px d'écart (animation), ont été remises telles quelles.
- **C5 · 21d.4** : aucune autre app n'utilise la barre linéaire (`ArdoiseProgressIndicator(linear = true)` : Notes
  seulement ; Commons ne s'en sert que dans `CreditsScreen`, en cercle) et aucune n'a Roborazzi (pas de
  `verifyRoborazziDebug` : rien à réenregistrer). Les huit apps qui incluent `../commons` compilent
  (`assembleFossDebug`, sans démon, une à la fois) : Calendar, Clock (arbre de travail déjà modifié par une autre
  session, laissé tel quel), Contacts, Files, Launcher, Messages, Phone, Voice-Recorder. Aucun commit dans ces dépôts ni
  dans Commons (rien à changer). `Notes_backup_2026-11-11` (copie de sauvegarde) laissé de côté. Images de Notes à jour
  depuis 21d (MA19), le PC aussi (`ArdoiseFeedback.kt`).
- **Vérifié** : tests ciblés verts des deux côtés (`:shared:jvmTest` merge, `SyncDocumentsTest`,
  `SyncSessionSimulationTest`, `NoteMergeTest` ; Android `DocumentSyncTest`, `DevicesScreenTest`, `documentpdf`,
  `DocumentPdfsTest` ; PC `SyncSynchronisationTest` (C1, C2), `DevicesScreenTest`, `LiveUpdateScreenTest`,
  `documentpdf`, `DocumentPdfsTest`, `DocumentExportsMetadataTest`), `ktfmtCheck`, `:desktop:checkArdoiseSources`,
  `assembleDebug`. **« Tout vérifier » pas fini** : lancé une fois, arrêté par le manque de mémoire de la machine
  (pendant `:desktop:test` et `testDebugUnitTest`), pas relancé ; build du site (npm) pas lancé (textes seulement).

### Fin (2026-12-07)

- **« Tout vérifier »** passé groupe par groupe (orchestrateur) ; seul échec : `DocumentBackupTest` « a text read while
  the backup is made is never lost from it » dans `testDebugUnitTest` complet, vert seul. **Cause : défaut du test**, pas
  de l'app. Le message réel (rapport XML, le journal ne donne que la ligne de la méthode) : `expected:<WRITTEN> but
  was:<HELD>` à l'écriture du texte dans `afterDatabaseCopy`. Un `EditActivityViewModel` d'une classe d'avant, jamais
  `onCleared` sous Robolectric, tient encore la note 1 dans `NotesBeingEdited` (global) : l'écriture en fond attend alors
  l'éditeur (`HELD`). `BackupsInProgress` n'y est pour rien (`running=0` au début du test, sondé). Reproduit à chaque fois
  avec `--tests 'com.klaver.notes.presentation.view.*' --tests '*DocumentBackupTest'` (le groupe `viewmodel.edit.*` et
  `utils.Attachment*` ne le font pas). Correction (`f1e53e04`) : `NotesBeingEdited.clear()` dans le `setUp` de
  `DocumentBackupTest`, comme les 16 autres classes qui écrivent des textes de pages. Après : le même groupe vert (deux
  fois, `--rerun`), `utils.backup.*` vert, `testDebugUnitTest` complet `--max-workers=2` vert (1 349 tests).
- **Synchro réelle** (Pixel 7, Wi-Fi, 0 % de perte) : `scripts/sync-e2e.sh --build appairage documents` : 24
  vérifications `ok`, 0 en échec (dont « page retravaillée des deux côtés : seule l'image la plus récente (celle du PC)
  est gardée », C1). Après : le téléphone n'a plus aucun appareil appairé (le PC d'essai oublié ; il n'était pas appairé
  avant), ses 46 notes du début, port 47231 libre, `/tmp/notes-sync-e2e` effacé.
- **Reste** : l'utilisateur refait ses points de test (« 21e » de `tests-manuels.md`), puis 21e à `done` et 22.

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

- **A · cadenas sur les trois écrans des notes masquées** (notes, archives, corbeille), pas seulement le premier ; il revient à
  l'écran d'où elles ont été ouvertes, comme les quitter. Où : `MainActivity.onCreateOptionsMenu`, `lockHiddenNotes`.
- **A · page traitée en grand** : centrée sur l'aperçu entre la barre du haut et le déclencheur, en feuille de papier, sans voile
  sur l'aperçu ; 1 s puis 0,35 s de sortie (rapetisse vers le bas, s'efface), sans viser la case exacte de la bande ; seulement
  pour les pages de cette ouverture de la caméra, la dernière quand plusieurs finissent ensemble, aucune si le traitement échoue.
  Où : `ProcessedPagePreview`, `CameraModel.onPagesProcessed`.
- **A · pastille** : le `scrim` sombre du design commun (65 %, 80 % en contraste élevé) plutôt qu'un 64 % recopié. Où : `pageCountBadgeColor`.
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

- **C · « la plus récente »** = l'image de la version du document changée en dernier (sa date de modification, que
  retravailler une page met à jour), pas l'heure du retravail lui-même : un titre changé après coup sur l'appareil qui a
  retravaillé le premier fait gagner son image. Changées au même moment : les noms des fichiers tranchent. Sans base
  (réappairage, copie ancienne) : les deux images restent, rien ne dit laquelle est la plus récente. Où : `mergePage`.
- **C · corbeille** : un changement d'étiquette, de couleur ou d'épingle ne sort pas un document de la corbeille (seuls
  titre, texte, pages, pièces jointes) ; une photo traitée en fond par le téléphone (page qui attendait son traitement)
  compte comme un changement de pages. Où : `NoteMerger.rewritten`.
- **C · PDF signé** : signé = une signature dans un champ ou dans `/Perms` (certification, droits du lecteur), lue par
  PDFBox (un PDF illisible n'est pas signé : la fusion dit l'erreur) ; chiffré et signé : tel quel aussi. Mêlé à
  d'autres pages : fusionné, signature perdue (comme avant). Où : `DocumentPdfWriter.isSigned`.
- **C · bandeau** : textes sans « documents » (« … utilise une version plus ancienne de Notes. Rien n'est perdu… »),
  valables pour toute montée du format ; l'autre appareil nommé par son nom (« Mettez à jour Notes sur Pixel 7 ») sur
  les deux apps, la maquette disant « le PC » sur le téléphone ; « Mettez » (vouvoiement, comme la maquette et ta
  réponse) alors que les autres messages de la synchro tutoient (« Mets Notes à jour… », gardés pour la barre système).
  Où : chaînes `sync_update_*`, `desktop_sync_*`.
- **C · bandeau sur Android en Compose** : le `ArdoiseBanner` de Commons dans un `ComposeView`, plutôt qu'un bandeau en
  Views ajouté à Commons (il n'en a pas). Où : `DevicesFragment.addUpdateRow`.

## Résultat (2026-12-08)

- Page de validation (skill `revue-choix`) : 21e.C1 → A (date du document, aujourd'hui) ; 21e.C4 → A (« Mettez à jour Notes sur … »,
  aujourd'hui) ; les 10 autres choix validés d'office (A1–A4, B1–B3, C2, C3, C5).
- Tests manuels de l'utilisateur : PC 1 à 4 OK ; téléphone 1 à 6 OK ; C3, C4 OK. Retours repris dans
  [21f](21f-corrections-test-21e.md) : titre de la liste dans la barre du haut, page en grand après la photo, ordre des réglages,
  progression de la synchro, page grise après une synchro, « Deleted » / « Bin », document modifié pas sorti de la corbeille, ouvrir
  après l'export.
