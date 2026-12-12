# 21f Corrections après le test de 21e

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-08 après les tests manuels de 21e
> par l'utilisateur. Lot A (Android) et lot B (PC et corbeille) en parallèle, puis lot C (progression de la synchro, deux apps).
> Modèle : `opus` / `high`. Statut : tableau de la spec.

## Objectif

Chaque point est un retour de l'utilisateur (mot pour mot entre guillemets), à faire tel quel. Bug : test qui échoue d'abord (règle de
`CLAUDE.md`). Affichage : images Roborazzi. Chaque lot ajoute ses points à la section « 21f » de `../tests-manuels.md`, au minimum de
texte (titre en gras, action, « → » résultat attendu, une ligne).

## À lire avant de commencer

`CLAUDE.md`, `AGENTS.md`, la spec (« Suivi des sous-étapes », « Règles apprises en route » de la dernière « Reprise de
l'orchestration »), ce fichier, [21e](21e-corrections-choix.md) (notes des lots A, B, C), `docs/agent/documents-scan.md` et les pages de
`docs/agent/` du sujet touché.

## Lot A · Android (`opus` / `high`)

- **A1 · titre d'une liste dans la barre du haut** : « le titre passe dans le header de la note quand plus visible mais il ne le fait
  pas tout de suite, il attend que la barre de progression de la liste ne soit plus visible alors que dans une note dès qu'il est
  caché il apparaît en haut, fix ça » → dans l'éditeur des listes, le titre apparaît dans la barre du haut dès que le titre de la page
  sort de l'écran, comme dans une note (et dans un document). Règle des listes de `CLAUDE.md` : regarder si le PC a l'équivalent.
- **A2 · page en grand après la photo** (A4 de 21e) : « passer à 1.5 s et mettre une animation + assombrir la caméra pour faire
  ressortir le scan » → 1,5 s, une animation d'entrée (et la sortie vers la bande déjà là), aperçu de la caméra assombri pendant
  l'affichage ; le déclencheur reste utilisable.
- **A3 · ordre des réglages** : « dans les settings mettre la section sync avant backups » → section Synchronisation avant Sauvegardes
  dans les réglages d'Android (le lot B aligne le PC si ses réglages ont les deux sections dans l'autre ordre).
- **A4 · page grise après une synchro** (C1 de 21e) : « on est obligé de quitter puis revenir dans le doc sur téléphone car sinon la
  page affiche juste du gris avec l'icône PDF » → une page changée par la synchro pendant que le document est ouvert (éditeur, page
  ouverte, revue) se redessine d'elle-même (cache des rendus `PdfPageCache` / vignettes à invalider quand le fichier change).
- **A5 · « Deleted » → « Bin »** : « sur PC la corbeille est "Bin" mais sur téléphone "Deleted" ; corrige l'UI et les messages pour
  remplacer delete par bin » → sur Android, tout ce qui parle de la corbeille dit « Bin » comme le PC (écran, menu, « Move to bin »,
  messages, confirmations, widgets, site) en anglais, et l'équivalent français (« Corbeille ») ; une suppression **définitive** garde
  « Delete » / « Supprimer ». Ne pas toucher aux clés de préférences ni au format.

## Lot B · PC et corbeille (`opus` / `high`)

- **B1 · ouvrir après l'export** (C3 de 21e) : « dans la popup qui s'affiche une fois exporté, ajouter un bouton/lien pour ouvrir dans
  l'app par défaut » → le message de fin d'export du PC (PDF, JPEG, et exports à côté des notes si même message) a « Ouvrir » qui
  ouvre le fichier exporté avec l'app par défaut (`PrivateTemp` ou chemin exporté, comme « Ouvrir avec l'app par défaut »).
- **B2 · ordre des réglages et « Bin » sur le PC** : aligner l'ordre des sections du PC sur A3 si besoin ; vérifier que le PC dit
  partout « Bin » / « Corbeille » (A5).
- **B3 · document modifié pas sorti de la corbeille** (C2 de 21e, **bug**) : « la liste ou document dans la corbeille avec nom modifié
  n'est pas restauré ni même quand on écrit dedans » → refaire le cas réel : téléphone et PC appairés, une liste et un document mis à
  la corbeille sur un appareil (Wi-Fi coupé ou pas), titre changé puis texte écrit sur l'autre ; à la synchro, ils doivent sortir de la
  corbeille des deux côtés. Les tests de C2 (21e) passaient : trouver ce qui diffère du vrai cas (qui met à la corbeille, sens de la
  synchro, liste vs note, l'éditeur du PC sur une note à la corbeille, date de mise à la corbeille, `NoteMerger.rewritten`…), test
  rouge qui reproduit, correction des deux côtés (`:shared` si commun). Essai réel avec le Pixel 7 (`sync-e2e.sh` si un scénario
  convient, sinon à la main par `--control` et le récepteur de debug).

## Lot C · progression de la synchro (`opus` / `high`, après A et B)

- **C1** : « la sync ne donne pas assez d'infos, j'ai juste "Synchronising... File: 0%", ça serait bien d'avoir une barre de
  progression globale sur les 2 appareils » → pendant une synchro, les deux apps montrent une barre de progression **globale**
  (notes et fichiers à échanger, octets si connus) avec un texte du type « 12 sur 48 · 3,2 Mo sur 40 Mo », là où l'état de la synchro
  s'affiche (écran « Devices », menu du PC, ligne de l'appareil) ; plus de « File: 0% » seul. Si le protocole ne donne pas le total,
  l'ajouter de façon compatible (règles de version de `docs/agent/synchronisation.md`), test des deux côtés.

## Hors périmètre

21e.C1 et 21e.C4 : on garde l'app d'aujourd'hui (réponses de l'utilisateur, 2026-12-08). Le reste de 21e est validé.

## Conditions de succès

Chaque point fait ; tests rouges puis verts ; `ktfmtCheck` ; tests ciblés verts ; images regardées ; doc et site à jour ; points de
test ajoutés. « Tout vérifier » est relancé par l'orchestrateur à la fin, groupe par groupe (mémoire juste).

## Fin de la sous-étape

`done` quand les trois lots sont faits et que l'utilisateur a refait ses points de test. Puis 22.

## Notes du sous-agent

### Lot A (Android)

Chaque point : test rouge sur le code d'avant (message noté), vert après.

- **A1 · titre d'une liste dans la barre du haut** : `EditActivity.updateCompactHeader` prenait le bas de la progression
  quand la liste en a une ; il prend le bas du titre dès qu'il y a un titre (une liste sans titre attend sa progression). La
  barre montre alors titre et progression ensemble. `EditListScrollingTest` « the title goes to the top bar as soon as it is
  scrolled away, the progress still in view » : rouge « title out of view, not in the top bar ». **PC** : rien d'équivalent
  pour le titre (il est dans l'onglet, seule la progression monte dans la barre, `progressAway`) : rien à faire.
- **A2 · page en grand après la photo** : 1,5 s (entrée comprise), entrée animée (de 85 % à 100 % et de transparente à
  opaque, 300 ms, courbe d'entrée du design commun), aperçu assombri sous la page (`scrim` du design commun, qui suit l'entrée puis la
  sortie) ; le déclencheur, dessiné par-dessus, reste actif (`ProcessedPagePreview`). Rouges sur le code d'avant
  (`CameraScreenTest`) : `aPageProcessedComesIn` « no animation: the page is there at once » ; `thePreviewIsDarkened…`
  « the preview is not darkened around the page expected:<0> but was:<400> » ; `aPageProcessedIsShownBigOneAndAHalfSeconds…`
  « gone after 1464 ms » (au moins 1 800 ms attendus : 1,5 s puis 0,35 s). Les deux tests de temps mettent le chorégraphe
  de Robolectric en pause (sinon il passe toute l'animation d'un coup, et l'attente suit l'horloge réelle). Images
  `CameraScreenScreenshotTest/08_processed_page_light`, `09_processed_page_dark`, regardées.
- **A3 · ordre des réglages** : section Synchronisation avant Sauvegardes (`fragment_settings.xml`).
  `SettingsSectionsOrderTest` : rouge « Synchronisation (child 6) is not before Backups (child 4) ». Images
  `ScreenshotTests/settings/*` et `redesign_*/05_settings`, regardées. Site : section « Synchronisation » ajoutée avant
  « Backups » dans `settings.mdx`.
- **A4 · page grise après une synchro** : la synchro écrit l'entrée d'une page (fusionnée dans l'éditeur ouvert) avant que
  son fichier arrive ; `rememberPdfPageBitmap` et `rememberPageBitmap` ne réessayaient jamais (clés : le nom du fichier). Ils
  regardent maintenant toutes les 500 ms si le fichier est là, tant que la page est à l'écran (`awaitFile`,
  `PageImages.pdfFile`), puis la dessinent : éditeur, page ouverte, revue, visionneuse d'un PDF joint. Un fichier ne change
  jamais de contenu (nouveau nom) : rien à invalider dans `PdfPageCache`. Rouges : `DocumentPageViewerTest`
  `aPageOfAPdfWhoseFileComesAfterItIsDrawnOnceTheFileIsThere` (« still grey once its file is there »),
  `aPageWhoseImageComesAfterItIsDrawnOnceTheImageIsThere` (« still grey once its image is there »). Rien touché à la synchro.
- **A5 · « Deleted » → « Bin »** : menu ⋮, titre de l'écran et puce de la recherche : `deleted_chip` (« Bin » /
  « Corbeille »), plus `deleted` (gardé tel quel : la galerie des composants du PC s'en sert) ; les 29 autres langues reçoivent
  pour `deleted_chip` leur traduction de `deleted` (ce qu'elles montraient déjà, « Papierkorb »…) ; « Move to bin » / « Mettre à la corbeille » (`move_to_bin`, nouveau) pour l'action
  de la sélection, l'action de l'éditeur (`EditAction.DELETE`), le bouton de la confirmation et l'action de la notification
  d'un rappel ; message après coup « Moved 1 note to the bin » / « 1 note mise à la corbeille »
  (`moved_to_bin_selected_notes`, nouveau ; `deleted_selected_notes` reste pour la suppression définitive) ; question
  « Move this note to the bin? » / « Mettre cette note à la corbeille ? », conséquence « Notes stay in the bin until you
  empty it. », écran vide, réglage de suppression automatique (« notes in the bin »). « Delete forever », « Empty bin »,
  « Delete » des définitives : inchangés. Ni clé de préférence ni format touchés. `BinWordingTest` : rouge « expected:<[Move
  to bin]> but was:<[Delete]> », « no "Bin" in [View and sort, Edit labels, Archived, Deleted, Hidden notes, Settings] »,
  écran vide. Tests instrumentés (`DeletedFragmentTest`, `SettingsFragmentTest`, `UiUtils`) passés à « Move to bin » /
  `deleted_chip` (pas lancés). Images `ScreenshotTests/redesign_*/15_search` (puce « Bin »), regardées. Site : `faq.md`,
  `settings.mdx`, `features/edit-actions.mdx`. `move_notes_to_bin_title` et `move_to_bin_consequence` sont communs
  aux deux apps (le PC : voir B2).

### Lot B (PC et corbeille)

- **B3 · corbeille (bug)** : cause trouvée en rejouant le cas en JVM avec les vrais éditeurs (`NoteEditorState`) et la vraie
  synchro du PC des deux côtés. Appareils **séparés** (Wi-Fi coupé) : la fusion sortait déjà la note de la corbeille (vert
  d'emblée). Appareils **connectés** (ou synchro passée avant la modification) : la mise à la corbeille arrive d'abord sur
  l'autre appareil, l'onglet ouvert la suit (titre et texte restent modifiables), puis l'utilisateur écrit dans une note **déjà
  à la corbeille des deux côtés** : base et versions sont à la corbeille, la fusion n'a rien pour l'en sortir, et l'éditeur
  l'enregistrait à la corbeille (pareil sur Android, dont l'éditeur laisse écrire dans une note de la corbeille). Rouge :
  `SyncSynchronisationTest.aDocumentAndAListInTheBinOnThePhoneLeaveItWhenTheComputerEditorChangesThem` (« apart: false
  expected:<NOTES> but was:<DELETED> ») ; Android `EditorBinWriteTest` (« NOTE expected:<(NOTES, Assurance habitation)> but
  was:<(DELETED, Assurance habitation)> »). Correction commune : `outOfTheBinIfRewritten` (`:shared`, `NoteMerge.kt`, même
  règle `rewrittenSince` que la fusion : titre, texte, éléments, type, pièces jointes, pages hors texte de l'OCR), appliquée à
  l'enregistrement de l'éditeur des deux apps (`NoteEditorState.saveLocked`, `NoteModel.leaveTheBinIfWritten`), seulement si
  la version lue était déjà à la corbeille (une note écrite puis mise à la corbeille par le même enregistrement y reste). Puis
  la synchro la sort de la corbeille de l'autre appareil (règle de 06 : base à la corbeille, une version dehors). Deux parties
  sur le PC, chacune retirée le temps d'un essai : sans la règle, rouge ; sans `folder = written.folder` dans l'état de
  l'éditeur, le deuxième enregistrement la remettait à la corbeille (rouge, même message). Android : barre du haut et étiquettes
  redessinées quand la note sort (`EditActivity.saveNote`). Test `BinRewriteTest` (`:shared`).
- **B1 · « Ouvrir » après l'export** : `Feedback.file` (ce que l'export a écrit), `MainModel.showExported`, snackbar
  « … · Ouvrir » (`showOpenSnackbar` dans `App.kt`, 10 s comme « Annuler ») qui donne le fichier à `LocalFileOpener`
  (« Aucune application… » sinon). PDF : le fichier exporté ; JPEG : le dossier ; export de notes : le fichier (une note) ou
  le dossier (plusieurs). Rouge puis vert : `ExportOpenScreenTest` (« could not find any node … 'Ouvrir' »). Images
  `Export_open_light`, `Export_open_dark`, regardées.
- **B2 · réglages** : `SettingsSlot.SYNC` avant `BACKUPS` (A3). Rouge puis vert :
  `SettingsScreenTest.theSynchronisationComesBeforeTheBackups` ; image `Settings_sync_backups_light`. « Bin » / « Corbeille »
  sur le PC avec les clés d'Android de A5 : « Mettre à la corbeille » (`move_to_bin`) dans la barre de la sélection, le menu ⋮
  des notes, listes et documents et le bouton de la question ; message `moved_to_bin_selected_notes` ; « Supprimer » et
  `deleted_selected_notes` gardés pour la suppression définitive. Rouge puis vert : `MainScreenTest.deleteAsksFirstThenThe
  NoteIsInTheBin` (« could not find … 'Mettre à la corbeille' ») ; `ButtonsAndShortcutsTest` adapté ; image
  `Editor_menu_dark` réenregistrée (seule image du PC changée, toutes vérifiées).
- **Essai réel B3** (Pixel 7, Wi-Fi) : `scripts/sync-e2e.sh appairage corbeille` (nouveau scénario : séparés, la liste et le
  document mis à la corbeille sur le téléphone, titre puis texte changés sur le PC ; puis connectés, mis à la corbeille sur le
  PC et écrits dans le vrai éditeur du téléphone, frappe par adb) : 12 vérifications sur 12. Le premier passage avait 4
  échecs, défaut du script (le PC n'écrit pas `folder` pour une note dans Notes : lu `// "NOTES"` depuis). Après : téléphone
  sans le PC d'essai, ses 48 notes, port 47231 libre, `/tmp/notes-sync-e2e` effacé.

### Lot C (progression de la synchro)

- **Avant** : chaque écran ne montrait que le fichier en cours (`SyncProgress.filePercent`, « Synchronising… file: 0% ») ;
  aucun appareil ne savait combien de notes l'autre allait envoyer (seulement `more`), ni combien de fichiers il allait demander.
- **C1 · progression globale** : `SyncAmount` (`:shared`, `SyncSession.amount`, publié dans `SyncProgress.amount`) compte tout
  ce que les deux appareils échangent dans les deux sens depuis la dernière fois qu'ils étaient à jour : notes (et
  suppressions définitives) et fichiers un par un, octets des fichiers (morceau par morceau) ; remis à zéro quand la session
  est à jour. Chaque appareil compte ce qu'il envoie, ce qu'il reçoit et ce que l'autre lui annonce : **format 4**,
  `SyncChanges.left` (notes après ce message, `SyncStore.changesCount`, `COUNT` en SQL sur Android et le PC) et
  `SyncAttachmentRequest.size`, `more`, `moreBytes` (fichiers encore voulus). Information seulement : `VERSION = 4`,
  `READABLE_SINCE` reste 3, une app au format 3 lit tout et synchronise comme avant (test `whatIsLeftToExchangeIsRead…` ;
  face à elle, seul ce qui est arrivé est compté, `withAnAppOfBeforeWhatCameIsStillCounted`). Écrans : Android, ligne de
  l'appareil de « Appareils » : « Disponible · Synchronisation… · 1 sur 11 · 1,0 Mo sur 4,2 Mo » et la barre linéaire
  du design commun de Commons (`ArdoiseProgressIndicator`, dans un `ComposeView` de `item_device.xml`) ; PC, même texte et même
  barre sous la ligne de l'écran « Appareils », pourcentage et barre sous la ligne du menu de gauche, texte dans la barre
  système (`StatusPart` accepte une partie dans une partie : la taille). « file: 40% » retiré (`sync_status_syncing_file`
  supprimée ; nouvelles `sync_progress_of`, `sync_progress`, en et fr, communes aux deux apps). La taille « 3,2 Mo » du PC
  vient de `sizePart` (déplacée de l'export, `fileSizeText` s'en sert). Statuts de debug : `progress` dans `--control
  status` et `do status`.
- **Rouges** (avant le câblage, `amount` vide ou non transmis aux écrans) : `SyncAmountTest` (`:shared`, 4 tests ; ex.
  « SyncAmount(done=5, total=5…) expected:<30> but was:<5> » sans `left`, « total 2 » au lieu de 4 sans `more` de la
  demande, chaque partie retirée le temps d'un essai) ; Android `SyncManagerTest` « a synchronisation tells how far it is over
  all it exchanges » (« [] expected:<5> but was:<null> »), `DevicesScreenTest.aSynchronisationGoingOn…` (2 tests, « No
  views … "Synchronising… · 1 of 11 · 1.0 MB of 4.2 MB" ») ; PC `SyncSynchronisationTest.aSynchronisationShowsHowFar…`
  (« [] expected:<2> but was:<null> »), `DevicesScreenTest.aSynchronisationGoingOnSaysHowFarItIsWithABar`,
  `LiveUpdateScreenTest` (« [Pixel 7, 12 %] »), `DesktopTrayTest.menuWithTheStateOfEachDevice`. Tous verts après.
  `SyncFormatTest` adapté au format 4 (« un format plus récent » passe de `since` 4 à 5).
- **Images** (regardées) : Android `DevicesScreenTest/13_syncing`, `14_syncing_french_dark` ; PC `Devices_syncing_light`,
  `Devices_syncing_fr_dark`, `Menu_device_syncing_light`. Les autres images des appareils d'Android, réécrites par
  l'enregistrement (animation), remises telles quelles ; vérification des deux côtés verte.
- **Vérifié** : `:shared:jvmTest` (`*engine*`, `SyncFormatTest`), Android `SyncManagerTest`, `DevicesScreenTest`,
  `AndroidSyncStoreTest`, `DocumentSyncTest`, `SyncOfMigratedNotesTest`, `SyncPhoneMarksTest` (avec Roborazzi) ; PC
  `DevicesScreenTest`, `LiveUpdateScreenTest`, `DesktopTrayTest`, `SyncSynchronisationTest`, `SyncHeadlessTest`,
  `ControlSocketTest`, exports et visionneuse des documents (avec Roborazzi), `ktfmtFormat`. Essai réel Pixel 7 en Wi-Fi :
  `scripts/sync-e2e.sh --build appairage documents` 24 sur 24 ; pendant la première synchro de l'appairage (48 notes du
  téléphone, 58 Mo de fichiers), le PC disait dès le premier relevé « 55 sur 205 · 83 Ko sur 58 Mo », total stable jusqu'au
  bout. Document de 20 pages fait sur le téléphone, PC relancé : les deux appareils disaient le **même** total (61 : la note
  et ses 60 fichiers ; 88 Mo), relevés côte à côte (`--control status` et `do status`). Capture de la fenêtre du PC
  (`--capture`, écran « Appareils ») pendant la synchro d'un document de 30 pages : « Connected · Synchronising… · 31 of 65 ·
  78 MB of 177 MB », barre à 44 % sous la ligne, « 44% » et barre dans le menu. Rien n'a été capturé sur le téléphone
  (refusé par le garde-fou) : son écran est couvert par les images Roborazzi et le relevé de `do status`. Après : téléphone
  sans le PC d'essai (son appairage d'avant gardé), ses 48 notes, port 47231 libre, `/tmp/notes-sync-e2e` effacé.
### Fin (« Tout vérifier »)

- Trois échecs Android corrigés : `DocumentsTabTest.searchLight`/`searchDark`, écart voulu (puce « Deleted » devenue « Bin » au
  lot A), deux images réenregistrées et regardées ; `DocumentImportTest.anImageThatCantBeReadIsCountedAndTheOthersAdded`, test
  instable : `addImages` lance le traitement de la page en arrière-plan, qui écrit l'image traitée dans le même dossier, et le
  test regardait le dossier sans l'attendre (rouge reproduit à coup sûr en attendant la fin du traitement : un `.jpg` de trop) ;
  il attend désormais la fin du traitement et attend l'original et l'image traitée. Voisins (`imports`, `scan`,
  `DocumentsTab*`, `DocumentTab*`) verts trois fois avec Roborazzi, puis `testDebugUnitTest` complet (1362 tests) et
  `verifyRoborazziDebug` complet verts.
## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

- **A · titre d'une liste dans la barre** : la progression monte avec le titre, sous lui, même si la barre de progression de
  la page est encore visible un instant (sinon le titre sauterait quand elle arrive). Où : `updateCompactHeader`.
- **A · page en grand** : 1,5 s comptées dès le début de l'entrée (300 ms), puis 0,35 s de sortie ; elle entre depuis 85 %
  de sa taille, centrée ; l'aperçu s'assombrit au `scrim` du design commun (65 %, comme la pastille), les boutons restent clairs.
  Où : `ProcessedPagePreview`.
- **A · page dont le fichier arrive** : regardée toutes les 500 ms (pas d'écoute du dossier) ; la carte de l'onglet
  Documents (Glide) n'attend pas son fichier. Où : `awaitFile`.
- **A · « Bin »** : seulement l'anglais et le français ; « Move to bin » partout où une note part à la corbeille
  (sélection, éditeur, confirmation, notification), « Delete » pour ce qui supprime pour de bon. Où : `move_to_bin`.

- **B · écrire dans la corbeille la restaure, sur l'appareil même** : pas seulement à la synchro ; dès l'enregistrement de
  l'éditeur (une seconde après la frappe sur le PC), sans message, l'onglet ou l'écran restant ouvert. Ce qui restaure :
  titre, texte, éléments (cocher compris), pièces jointes, pages ; pas les étiquettes, la couleur, l'épingle ni le texte de
  l'OCR (même règle que la fusion). Où : `outOfTheBinIfRewritten`.
- **B · « Ouvrir » après l'export** : action du message (comme « Annuler »), 10 s ; JPEG et export de plusieurs notes ouvrent
  le **dossier** (gestionnaire de fichiers), un export d'une note ouvre son fichier (pas le PDF d'à côté). Où :
  `FeedbackSnackbars`, `showExported`.

- **C · ce que compte la progression** : notes et fichiers mélangés dans « 12 sur 48 » (le texte de l'utilisateur), puis les
  octets ; les deux sens ensemble ; compté depuis la dernière fois que les appareils étaient à jour (une modification en
  direct montre un bref « 0 sur 1 ») ; les totaux grandissent quand une note arrive avec des fichiers. Où : `SyncAmount`.
- **C · la barre** : une note ou un fichier compte pour un pas, et chaque 256 Kio d'un fichier pour un pas de plus (un gros
  fichier fait avancer la barre pendant qu'il passe). Où : `SyncAmount.fraction`.
- **C · place du texte** : dans la ligne d'état existante (« Disponible · Synchronisation… · 12 sur 48 · 3,2 Mo sur 40 Mo »,
  sur deux lignes sur le téléphone), la barre dessous, dans la ligne de l'appareil ; le menu du PC n'a que le pourcentage,
  avec la barre sous la ligne, dont la piste (`surfaceHigh`) se voit à peine sur le fond du menu (composant du design commun non
  changé). Où : `DevicesFragment.showProgress`, `DevicesScreen`, `NavigationMenu`.
- **C · format 4** : `SyncFormat.VERSION` monté à 4 (règle de `SyncFormat` pour un ajout d'information), `READABLE_SINCE` à
  3 : les apps déjà installées synchronisent toujours avec la nouvelle. Où : `SyncFormat`.
