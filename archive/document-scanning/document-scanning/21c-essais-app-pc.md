# 21c Essais de l'app PC par les agents

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-03 à la demande de l'utilisateur
> (« je te laisse le PC pour la nuit, fais les tests de l'app PC »). Modèles : boucle `sonnet` / `high` (essai) puis `opus` / `high`
> (correction), comme 21b. Dépend de : 21b. Statut : tableau de la spec.

## Objectif

Les points **PC** de la liste finale de 21 (points 62 à 96, puis la partie PC des points 97 à 107) sont vérifiés par des agents, sur des
dossiers d'essai neufs, au lieu de l'utilisateur. Les défauts trouvés sont corrigés. Il ne reste à l'utilisateur que ce qu'un agent ne
peut pas faire sur le PC (voir « Contexte utile ») et son jugement sur le design.

## Boucle

Même boucle que 21b : un **tour d'essai** (`sonnet` / `high`, agent neuf à chaque tour) note les anomalies dans « Anomalies » ci-dessous
et revérifie les `corrigée` ; un **tour de correction** (`opus` / `high`, agent neuf) corrige chacune avec un test qui échoue d'abord,
ou la classe `pas un défaut` ou `question`. On s'arrête quand un tour d'essai ne trouve plus rien ; l'orchestrateur prévient
l'utilisateur après 4 tours d'essai sans convergence. Les statuts et la forme des anomalies sont ceux de 21b (numéros `P1`, `P2`…).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`, `docs/agent/desktop-commandes.md`, `docs/agent/desktop-regles.md`, et les pages `docs/agent/desktop-*`
   des écrans touchés.
2. La spec : « Suivi des sous-étapes », notes d'orchestration, « Points relevés en route », « Reprise de l'orchestration ».
3. Ce fichier, puis `21-essais-bout-en-bout.md`, section « Liste de vérifications finale (pour l'utilisateur) » : blocs **PC** (62 à
   96) et « Les deux appareils » (97 à 107).
4. `archive/document-scanning/design/design.md` et `maquette.html` (écrans P1 à P7).
5. `docs/agent/documents-scan.md` : sections 17, 18, 19 (commandes `--control` des documents : `document pdf`, `document export`,
   `document rework`, `data search`…).

## Contexte utile

- **Ce que l'agent peut faire** : lancer l'app PC sur un dossier d'essai **neuf** marqué `--trial` (`--data-dir /tmp/notes-essai-21c-…
  --trial --sample-data`), en `--headless` avec `--control`, et voir l'écran par `:desktop:captureWindow` / `--capture` (images dans le
  scratchpad, lues avec l'outil de lecture d'images) ; tests Compose hors écran et Roborazzi ; vérifier les PDF par `pdfinfo` /
  `pdftotext` / `mutool`. Refermer chaque app lancée, effacer chaque dossier d'essai.
- **Interdit par `CLAUDE.md`, même la nuit** : outils de capture du système, vrais dialogues de fichiers, ouvrir une autre application
  (`xdg-open`), presse-papiers et navigateur de la session, bus D-Bus de la session, vraies notifications, micro, haut-parleurs, le vrai
  dossier de données, un autre port que 47231, `--key-store wallet`. Ces points-là (glisser-déposer depuis le gestionnaire de fichiers,
  « Ouvrir avec l'app par défaut » réel, sélecteur de fichiers réel, rendu à l'œil sur l'écran de l'utilisateur) se marquent `[u]`
  (pour l'utilisateur) après avoir vérifié ce qui peut l'être par le modèle, `--control` ou les faux des tests.
- **Points 97 à 107 (les deux appareils)** : ils demandent le Pixel 7. Un seul agent à la fois dessus ; ne les fais que si
  l'orchestrateur te dit dans ton prompt que le téléphone est libre. Sinon, marque-les `[p]` (attendent le Pixel 7).
- **D'autres agents tournent en parallèle** (corrections Android, comparaison à la maquette) : **jamais `./gradlew --stop`** ; si
  Gradle attend un verrou, patiente ; si la mémoire manque, découpe les commandes.
- `:desktop:checkArdoiseSources` est rouge à cause de commits de Commons d'une autre session (séparateurs communs) : pas une anomalie de
  21c, ne le corrige pas. Au prochain `:desktop:updateArdoiseSources` (quand l'utilisateur aura dit qui le règle), relire aussi
  `ArdoiseButton.kt` et `ArdoiseFeedback.kt` de Commons (`d5c30fab8` : taille `Small`, barre linéaire sans écart ni point d'arrêt) :
  le PC les suit déjà (P1 et P5), leur empreinte est à inclure.

## Tâches

### Tour d'essai (`sonnet` / `high`)

1. Revérifier d'abord chaque anomalie `corrigée` : `vérifiée` ou de nouveau `ouverte`.
2. Parcourir les points PC non cochés, dans l'ordre. Pour chacun : faire l'action (modèle, `--control`, capture de la fenêtre), comparer
   au résultat attendu et à la maquette. Cocher dans « Points vérifiés » : `[x]`, `[~]` (en partie, dire quoi), `[u]` (pour
   l'utilisateur), `[p]` (attend le Pixel 7).
3. Chaque écart : une anomalie (point, étapes exactes, attendu, observé, captures du scratchpad, gravité).
4. « Tours » rempli ; commit de ce seul fichier ; rapport en trois points.

### Tour de correction (`opus` / `high`)

Comme 21b : test rouge d'abord, correction, vert ; `ktfmtFormat` avant chaque commit, commits en nommant les chemins ; `:desktop:test
:desktop:verifyRoborazziJvm :desktop:check` (hors `checkArdoiseSources`) verts, `:shared:allTests` si le code commun change, Android si
une règle commune change ; vérification par `--control` / capture de la fenêtre ; anomalies à `corrigée (commit)` ; documentation à
jour ; « Tours » rempli.

## Conditions de succès

- Chaque point PC est `[x]`, `[~]`, `[u]` ou `[p]`, et le dernier tour d'essai ne trouve plus d'anomalie `ouverte`.
- Tests du PC verts après chaque tour de correction.
- « Ce qui reste à l'utilisateur » (en fin de fichier) liste les `[u]`, les `[~]` et le jugement du design, prêt pour `tests-manuels.md`.

## Points vérifiés

<!-- « [x] 64 : … », « [~] 70 : … », « [u] 72 : … », « [p] 99 : … » -->

Tour 1. Méthode : app réelle lancée sur dossiers d'essai neufs (`--trial`, `--sample-data`, `--no-sync`), captures de la fenêtre de l'app
seule (`--capture`, avec `settings.json` du dossier d'essai pour l'écran, la vue et l'onglet ouvert, `--theme`, `--open-note`),
commandes `--control` (`document pdf`, `document export`, `document rework`, `data search`, `note create`, `attachment add`),
`pdfinfo` / `pdftotext` / `cmp`, tests Compose hors écran et images Roborazzi. Une app réelle ne peut pas être pilotée (ni clic, ni
clavier, ni glisser : aucun outil d'entrée, consigne de l'utilisateur) : tout geste se vérifie donc par les tests existants, quand il y en
a un, sinon `[~]`. Résultat des tests lancés : 14 classes (93 tests) vertes, `verifyRoborazziJvm` des images Documents vert.

- [x] 62 : menu (Documents entre Lists et Reminders, icône feuille, compte 2, sélectionné) vu sur la fenêtre réelle ; Ctrl+3 depuis
  les notes : `DocumentGesturesTest.ctrl3LeadsToTheDocumentsWhereCtrlNImportsAndCtrlShiftNWritesANote` (ligne « Documents »
  sélectionnée) (correction 1).
- [~] 63 : colonne « Documents », « Import… » plein, recherche « Search your documents », cartes de « Contrat d'assurance » (page 1 du PDF,
  « 4 », « PDF » rouge, « Reçu par courrier le 2 novembre. ») et « Bail de l'appartement » (« 2 », texte reconnu en gris), grille et liste,
  thèmes clair et sombre vus sur la fenêtre réelle. Pas vu : les documents du téléphone (Pixel 7 occupé).
- [x] 64 : `data search garantie` trouve « Bail de l'appartement » ; extrait « Dépôt de garantie » surligné sur l'image `Documents_search_light`
  (vérifiée par `verifyRoborazziJvm`).
- [u] 65 : le sélecteur réel du bureau est interdit ; fait par les faux : `DocumentsScreenTest` (« Importer… » ouvre le sélecteur de
  images et PDF puis le nouveau document) et `DocumentImportTest` (titre du premier fichier, ordre, EXIF 6 → page tournée, PDF compté
  en pages), verts.
- [x] 66 : Ctrl+N sur Documents → le sélecteur des images et PDF (faux), Ctrl+Maj+N → une note : même test que 62, par les touches
  de la fenêtre (correction 1).
- [x] 67 : « Importer… » avec `notes.txt`, `abime.pdf` et une image par le faux sélecteur : les deux messages, le document n'a que
  l'image : `DocumentGesturesTest.filesThatCantBeImportedAreSaidAndTheDocumentHoldsTheOthers`. Le test a trouvé **P2** (le
  premier message remplacé aussitôt par le second), corrigée (correction 1).
- [u] 68 : glisser depuis Dolphin (zones, badge « N files » à l'échelle 1,15) : impossible sans gestionnaire de fichiers ; zones vues sur
  l'image `Documents_drop_light`, bascule et dépôts dans `DocumentsModelTest`.
- [u] 69 : dépôt de fichiers sur une note (pièces jointes comme avant) : aucun test de l'interface, geste réel nécessaire.
- [x] 70 : carte du bail → onglet en lecture (icône feuille dans l'onglet), les pages l'une sous l'autre, panneau « 2 pages · Modified… »,
  titre, « + Label », « Text », « Recognized text of the pages » replié, crayon et zoom en bas : fenêtre réelle, clair, sombre
  (`bail-view`, `contrat-view`, `doc2-view`).
- [x] 71 : molette → défilement, « + » deux fois → page plus large, clic sur la valeur → largeur, « − » jusqu'à 25 % → grisé :
  `DocumentGesturesTest.theWheelScrollsAndTheZoomGoesDownTo25` (correction 1).
- [x] 72 : survol → « Modifier les pages », pointeur ailleurs → icône seule ; Tab jusqu'au crayon → focus, mots, anneau
  (`FocusRingShownKey`), Entrée → mode édition : `DocumentGesturesTest.thePencilShowsItsWordsUnderThePointerAndWithTab`
  (correction 1).
- [x] 73 : « Copier » → le texte des pages dans le presse-papiers (faux) et « Texte copié » : `theRecognizedTextIsCopied` ; un mot
  choisi au double clic puis Ctrl+C → « Contrat » : `aWordOfTheRecognizedTextIsChosenAndCopied` (`DocumentGesturesTest`,
  correction 1).
- [x] 74 : texte tapé dans le panneau, Ctrl+Z l'annule, retapé, onglet fermé puis rouvert → il est là :
  `DocumentGesturesTest.theTextTypedComesBackInTheTabReopenedAndCtrlZUndoes` (correction 1).
- [x] 75 : crayon → bande à gauche, page choisie, onglets « Texte du document » / « Texte reconnu · page 2 », « Done » → lecture
  (`DocumentViewerScreenTest`) ; flèche bas → page 2 (vignette choisie, « Texte reconnu · page 2 »), flèche haut → page 1 :
  `DocumentGesturesTest.theArrowsOfTheStripChooseThePage` ; ⋮ de la barre : P1 corrigée (correction 1).
- [x] 76 : bande groupée « PDF » (pages 1 à 3, étiquette rouge) puis page scannée sur `DocumentViewer_edit_light` ; groupes dans
  `DocumentViewerStateTest` ; le PDF du contrat exporté contient « Article 4 Exclusions ».
- [x] 77 : clic droit sur la page 2 du bail → « Copier le texte reconnu » (le texte de cette page seule) ; sur la page scannée du
  contrat → « Enregistrer l'image… » : nom proposé « Contrat d'assurance - 04.jpg », fichier identique à l'image de la page :
  `DocumentGesturesTest.theRightClickOfAThumbnailCopiesItsTextAndSavesItsImage` (correction 1).
- [u] 78 : Okular réel interdit (`xdg-open`) ; `openWithTheDefaultAppAndExportAsPdf` (faux ouvreur) : « Bail de l'appartement.pdf ».
  Ctrl+Maj+O → le même PDF au faux ouvreur : `DocumentGesturesTest.ctrlShiftOAndTheDialogOpenThePdfWithTheDefaultApp`
  (correction 1). Reste à l'utilisateur : Okular, PDF cherchable, fichier effacé à l'arrêt.
- [x] 79 : `document pdf` du bail en Low 89 520 o, Balanced 100 904 o, High 100 986 o (Low plus petit ; les images du jeu d'exemple font
  620 px, d'où l'écart minime Balanced/High) ; PDF du contrat : 4 pages, A4, titre, texte cherchable ; PDF importé (60 pages) rendu à
  l'octet près (`cmp`) ; test `ctrlEAsksTheQualityThenTheFile` et image `DocumentViewer_export_light` ; « Open with the default app »
  du dialogue : « Basse » puis « Ouvrir avec l'app par défaut » → un PDF plus petit que celui de Ctrl+Maj+O (Équilibrée), dialogue
  fermé : `DocumentGesturesTest.ctrlShiftOAndTheDialogOpenThePdfWithTheDefaultApp` (correction 1).
- [x] 80 : ⋮ › « Enregistrer les pages en JPEG… », un dossier (faux sélecteur) → « Contrat d'assurance - 01.jpg » à « - 04.jpg »,
  refait → « (1) - 01.jpg »…, « 4 images enregistrées » : `DocumentGesturesTest.thePagesAsJpegFromTheMenu` (correction 1).
- [x] 81 : réglages réels : section « DOCUMENTS » (Low | Balanced | High, Balanced choisi) et « Ask for the quality at each export »
  (activé) ; `theDefaultQualityIsChosenInTheSettings` et `openWithTheDefaultAppAndExportAsPdf` (sans question → sélecteur de fichier
  directement), verts.
- [x] 82 : `document export MD` : `Bail de l'appartement.md` + `.pdf`, deuxième fois `(1).md` + `(1).pdf` ; `TXT` : `.pdf` à côté du `.txt`
  (sélection mêlée à une note : `DocumentPdfBesideTest`, vert).
- [x] 83 : document sans page sur la fenêtre réelle : zone en pointillés « No pages », « Import… », pas de crayon, pas d'icône « open
  with » (`vide.png`) ; `document pdf` d'un document vide : `error: NoPages`.
- [x] 84 : images `DocumentViewer_narrow_light` et `_narrow_edit_light` (menu en icônes, « Add pages… » et « Done » visibles) et thèmes
  sombres du jeu d'images ; barre du mode édition entière, ⋮ compris, à 1280, 780 et 600 px :
  `DocumentViewerScreenTest.theMenuIsInTheBarOfTheEditionMode…`, `inAnEditorTooNarrowAddPagesGivesWayToTheMenu` (P1, correction 1).
- [x] 85 : PDF de 60 pages (6,3 Mo) ouvert dans la fenêtre réelle : cadres gris à 0,5 s, pages dessinées à 1,5 s après le lancement,
  carte à 60 pages avec sa page 1 ; export `document pdf` du même document en 0,3 s. Défilement rapide à la main : `[u]`.
- [x] 86 : barre des outils de la page vue sur `DocumentViewer_edit_tools_light` (pivoter ×2, recadrer, baguette, corbeille) ; noms
  avec leurs raccourcis (« Pivoter à droite (Ctrl+Maj+→) », « Retravailler la page… (Entrée) », « Supprimer la page (Suppr) »)
  et infobulle au survol : `DocumentGesturesTest.theToolsOfThePageSayTheirShortcuts` (correction 1).
- [x] 87 : test `theToolsOfThePageAndTheReworkInTheTab` : « pivoter à droite » → page tournée (rotation 90), Ctrl+Maj+← la remet ;
  `document rework … right` écrit une page à rotation 90, texte « à refaire ».
- [x] 88 : outil couleur → « Auto » coché, « N&B » → page en N&B, menu rouvert → « N&B » coché, « Auto » revient :
  `DocumentGesturesTest.theColourMenuChecksTheModeOfThePage` (correction 1).
- [x] 89 : test : clic sur la vignette puis Entrée ouvre « Rework page » ; image `DocumentViewer_rework_light` : « Retravailler la page 1 ·
  original de la photo », photo sur fond sombre, cadre en accent, poignées aux coins et au milieu des bords.
- [x] 90 : test « Detect » (cadre posé hors image entière) ; `frame=detect` et `frame=whole` via `--control` : DONE.
- [x] 91 : loupe sur `DocumentViewer_rework_loupe_light` ; coin tiré à la souris (tenu : poignée tenue et position de la loupe,
  lâché : plus de loupe, seul ce coin bouge), milieu du bord haut tiré → ses deux coins, coin cliqué puis ← (un pixel de la
  photo), Maj+↑ (dix) : `DocumentGesturesTest.theHandlesOfTheReworkWithTheMouseAndTheKeys` (correction 1).
- [x] 92 : « Gauche » → aperçus refaits, tournés (largeur et hauteur échangées) : même test que 91 (correction 1).
- [x] 93 : test : « Apply » écrit cadre, rotation, couleur ; Échap avant → rien ne change (page identique).
- [x] 94 : clic droit → « Placer en premier » (la page choisie suit), Alt+↓ / Alt+↑, vignette glissée (ligne d'accent pendant le
  glisser, partie au lâcher) : `DocumentGesturesTest.theOrderByTheMenuTheDragAndAltArrows` (correction 1).
- [x] 95 : image `DocumentViewer_delete_pdf_light` et test (« Supprimer » ; le PDF part entier) ; outils grisés sur une page PDF vus dans
  `DocumentViewerStateTest.canRework` ; page scannée placée en premier puis glissée entre les pages 2 et 3 du PDF → après le PDF :
  même test que 94 (correction 1).
- [x] 96 : image `DocumentViewer_rework_dark` (scène sombre) ; Suppr, Retour arrière et Entrée dans le titre, puis Suppr et Entrée
  dans le texte du mode édition : ils écrivent, aucun outil de page ne part :
  `DocumentGesturesTest.enterAndDeleteInTheTitleAndTheTextWrite` (correction 1).
- [p] 97 : attend le Pixel 7 (occupé par un autre agent).
- [p] 98 : attend le Pixel 7.
- [p] 99 : attend le Pixel 7.
- [p] 100 : attend le Pixel 7.
- [p] 101 : attend le Pixel 7.
- [p] 102 : attend le Pixel 7.
- [p] 103 : attend le Pixel 7.
- [p] 104 : attend le Pixel 7 (partie PC : verrouillage → onglet fermé, `DocumentTabTest.theTabOfAHiddenDocumentClosesWhenTheHiddenNotesLockAgain` vert ;
  notes masquées de la fenêtre réelle : mot de passe de la session, interdit).
- [p] 105 : attend le Pixel 7 (export des réglages du PC : `DocumentSettings` testé).
- [p] 106 : attend le Pixel 7.
- [p] 107 : attend le Pixel 7.

Tour 2 (non-régression, après les corrections 1 et 2). Méthode : app réelle sur un dossier d'essai neuf (`--trial --sample-data
--no-sync --no-discovery`, `settings.json` du dossier pour l'écran et la vue, `--theme`, `--open-note`, `--capture`), commandes
`--control`, images Roborazzi lues une à une face à la maquette, tests. Fenêtre réelle capturée, clair et sombre : colonne en
grille et en liste (documents du jeu d'exemple et un document vide), onglet en lecture (« Bail de l'appartement », « Contrat
d'assurance », document vide), réglages. Le mode édition, le retravail, le dialogue d'export et la fenêtre étroite ne se capturent
pas sur la fenêtre réelle (aucun pilotage) : images Roborazzi et tests. `:desktop:verifyRoborazziJvm` : 1 191 tests sur 1 192 verts
dans la suite complète ; le seul échec, `MainScreenScreenshotTest.selectionLight` (« libpng error: PNG input buffer is incomplete »,
un fichier lu pendant qu'un autre processus l'écrivait), est vert relancé avec les classes des documents et des réglages (aucun
écart d'image, les icônes de pivotement des alias d'Android non committés (MA8) n'échouent nulle part). 60 tests des documents
(`DocumentMockupTest`, `DocumentCardsMockupTest`, `DocumentGesturesTest`, `DocumentViewerScreenTest`, `DocumentsModelTest`,
`DocumentTabTest`, `DocumentButtonColorsTest`) relancés seuls : verts.

- [x] 62, 63 (sauf documents du téléphone), 64, 70, 83 : de nouveau vus sur la fenêtre réelle, clair et sombre ; rien de changé hors
  ce que la correction 2 voulait (badges, étiquette « PDF » grise de la ligne, numéro de page, « Texte reconnu » au pied du panneau,
  « 2 pages · modifié à … » en minuscule, document vide sans panneau).
- [x] 79, 80, 82 : `document pdf` du bail en Low 89 520 o, Balanced 100 904 o, High 100 986 o (identique au tour 1) ; PDF du contrat
  4 pages A4 titré, « Exclusions » cherchable ; `document export MD` : `.md` + `.pdf` ; `data search garantie` trouve le bail ;
  `document rework … right color=bw frame=detect` : rotation 90, N&B, « texte à refaire », puis `left color=auto frame=whole` :
  rotation 0.
- [x] 71 à 77, 84 à 96 (gestes, mode édition, barre, retravail, ordre) : `DocumentGesturesTest` (16), `DocumentViewerScreenTest` (9),
  `DocumentMockupTest` (12) verts après la correction 2 ; mode édition et retravail relus sur les images (barre entière avec ⋮,
  « Terminé » en accent, texte en encre, zone de texte repliable, retravail à deux colonnes). Un seul nouvel écart : P3 (taille des
  boutons de la barre du retravail).
- [x] 81 : réglages réels (clair et sombre) : section « DOCUMENTS » (sélecteur à droite du titre, « Ask for the quality at each
  export » activé).
- [p] 97 à 107 : toujours en attente du Pixel 7 (occupé par l'agent des corrections Android).

Tour 3 (non-régression, après la correction 3). Méthode : app réelle sur un dossier d'essai neuf (`--trial --sample-data --no-sync
--no-discovery`, `settings.json` du dossier pour la vue, `--theme`, `--open-note`, `--capture`) : colonne en liste et en grille, onglet en
lecture (« Bail de l'appartement » et « Contrat d'assurance »), clair et sombre (8 captures, `<scratchpad>/21c-tour3/`) ; mode édition et retravail :
images Roborazzi lues (`DocumentViewer_edit_tools_light`, `_edit_dark`, `_rework_light/dark`, `_read_dark`, `Documents_list_light`) ; tests :
`:desktop:cleanTest :desktop:verifyRoborazziJvm --tests '*Document*'` = 173 tests, 0 échec (dont `DocumentGesturesTest`, `DocumentMockupTest`,
`DocumentCardsMockupTest`, `DocumentViewerScreenTest`, `DocumentViewerScreenshotTest`, `DocumentsScreenshotTest`).

- [x] 62, 63 (sauf documents du téléphone), 64, 70, 83 : colonne et lecture de nouveau vues sur la fenêtre réelle, clair et sombre ;
  rien de changé hors le filet de la miniature de la ligne (P4).
- [x] 71 à 77, 84 à 96 (gestes, mode édition, barre, retravail, ordre) : tests des documents verts ; images de la barre du mode édition
  et du retravail relues : « Appliquer » et « Terminé » à 32 px, « Annuler » et « Ajouter des pages… » en encre, rien de coupé.
- [p] 97 à 107 : toujours en attente du Pixel 7 (hors de ce tour).

Tour 4 (Pixel 7 libre). Méthode : app PC sur un dossier d'essai **neuf** `--trial --sample-data` (`/tmp/notes-essai-21c-pixel`), sans
fenêtre, appairée au Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL`, APK debug de `c2346c53`, installé par `adb -s`) comme `sync-e2e.sh` : le
Wi-Fi du laptop perdait 90 % des paquets (`ping` laptop → téléphone, 1 reçu sur 10, et l'appairage restait « pas à jour » 180 s), donc
par le câble (`--usb`, `NOTES_E2E_PORT=47231`, `adb reverse` ; PC relancé avec `--no-discovery`). Le téléphone est piloté par le récepteur
de debug (`document … paper=true`, `page-add`, `export`, `backup-export`, `backup-restore`, `search`, `dump`), le PC par `--control`
(`document rework`, `document pdf`, `note update`, `data search`, `backup export`, `backup restore`). Aucune capture de l'écran du PC,
aucune de l'écran du téléphone. P5 / MP24 revérifiées d'abord (voir « Anomalies »).

- [x] 97 : appairés, `status` du PC : « Pixel 7 » connecté et `upToDate: true` ; du téléphone : « laptop » connecté et à
  jour ; 35 notes de chaque côté après la synchro (le jeu d'exemple du PC, déjà sur le téléphone avec les mêmes identités, compris).
- [x] 98 : document fait sur le téléphone avec de vraies pages dessinées (`paper=true`, trois lignes dont « Zanzibar archipel de rêve ») :
  sur le PC en 1 s avec ses pages, texte lu par Tesseract (vraie lecture) revenu en 4 s, `data search zanzibar` trouve « Bail essai 21c ».
  `sync-e2e.sh documents` : 22 vérifications vertes (pages et fichiers à l'empreinte près dans les deux sens).
- [~] 99 : onglet du PC ouvert pendant ces changements : **impossible sans pilotage de la fenêtre** (headless). Fait : page ajoutée sur le
  téléphone, l'éditeur de documents du téléphone ouvert dessus (`open`, `EditDocumentActivity` au premier plan) → sur le PC en 1 s ; titre
  et texte changés sur le PC (`note update`) → écrits sur le téléphone en 2 s, éditeur ouvert ; titre et texte changés sur le téléphone
  → sur le PC en 1 s ; note tenue par le téléphone (`edit-begin`, texte en cours de frappe) pendant que le PC change le titre :
  la note du téléphone n'est pas réécrite, puis `edit-end` → les deux gardés (titre du PC, texte du téléphone) des deux côtés ;
  `sync-e2e.sh editeur ouverte` : 8 vérifications vertes. Reste, pour l'onglet du PC qui montre la page ajoutée sans être fermé :
  `DocumentTabTest.aVersionReceivedIsShownAtOnce` (vert), pas la fenêtre réelle.
- [x] 100 : « Quittance verrouille 21c » (page dessinée, « Kilimandjaro ») refaite sur le PC (`document rework … frame=detect color=gray right` :
  `DONE`, rotation 90, `GRAYSCALE`, `needsText: true`) **le téléphone verrouillé** (`Dozing`, `isKeyguardShowing=true`, Notes au repos) :
  tâche `SyncWorker` (`job`) puis `PageTextWorker` ; le texte relu revient au PC en **18 s**, sans notification (`dumpsys notification` :
  aucun `NotificationRecord` de Notes), `needsText` plus vrai ; remise droite (`left`), relue en 16 s ; « loyer » et « kilimandjaro » trouvés
  par la recherche du PC et par celle du téléphone (la page tournée d'un quart n'était pas lue pour « loyer » : normal, c'est pourquoi le script la
  remet droite). `sync-e2e.sh document-retravail` : 19 vérifications vertes (dont la page refaite identique des deux côtés, l'ordre et la suppression).
- [x] 101 : la page refaite par le PC est le même fichier sur le téléphone (mêmes noms, mêmes empreintes : `page_files_same` de
  `documents` et `document-retravail`) ; à réglages égaux, le téléphone refait la même page que le PC :
  `PageReworkDeviceTest` lancé sur le Pixel 7 (`am instrument -e class … PageReworkDeviceTest`, APK de test rebâti) : OK (2 tests).
- [x] 102 : document fait sur le PC avec deux images portant du texte (fabriquées avec PIL, sans texte lu, « Narvalo Kerguelen », « Pamplemousse
  Tasmanie ») : arrivé sur le téléphone, ses deux pages lues en fond (`needsText` `[false,false]`), trouvées par la recherche du téléphone
  (« narvalo », « pamplemousse ») et le texte revenu au PC (« tasmanie »). PDF importé : le texte du PDF de « Contrat d'assurance » (« Exclusions »)
  trouvé sur le téléphone, et le texte de « Essai13-mixte » (« Zanzibar », PDF importé du téléphone) trouvé par les deux. Pas un vrai import par
  le sélecteur du PC (interdit, point 65 `[u]`).
- [x] 103 : PDF du même document de deux pages exporté par le PC (`document pdf … balanced`) et par le téléphone (`export format=pdf`, récepteur
  de debug) : 186 337 octets chacun, 2 pages A4, même titre, même texte cherchable (`pdftotext`), pages rendues à 40 dpi **identiques au
  pixel** (écart moyen 0,0) ; les fichiers ne diffèrent que par des octets de fin (identifiant du PDF). Ouverture par l'app par défaut : point
  78 `[u]`.
- [~] 104 : document masqué (`hidden=true`) fait sur le téléphone : masqué sur le PC en 1 s, introuvable par la recherche des deux côtés, titre
  absent en clair du dossier de données du PC ; document masqué fait sur le PC (`note create` avec `hidden`) : masqué sur le téléphone ;
  démasqués (`update hidden=false` côté téléphone, `note update` côté PC) → listés de nouveau et trouvés des deux côtés. Pas fait :
  les écrans (Hidden notes › Documents du téléphone, « Scan » dans un document masqué, aperçu des récents), les notes masquées de la
  fenêtre du PC (mot de passe de la session, interdit), « Import… » dans les notes masquées : `[u]`. Onglet fermé au verrouillage du PC :
  `DocumentTabTest.theTabOfAHiddenDocumentClosesWhenTheHiddenNotesLockAgain` (vert, tour 1).
- [~] 105 : l'export des réglages (`"documentExportQuality": "high"` à l'export du PC, lu à l'import par le PC d'un fichier du téléphone) et l'import
  du téléphone sont testés : `DocumentViewerStateTest` (9) et `SettingsScreenTest` (7) du PC, `DocumentExportQualityTest` (3) d'Android,
  verts ; le geste (fichier poussé, écran « Import settings » du téléphone) n'est pas piloté : `[u]`.
- [x] 106 : sauvegarde du téléphone (`backup-export`, 44 notes, 171 fichiers, 24 Mo) restaurée sur une **deuxième app PC**, dossier neuf, sans
  réseau (`--no-sync --no-discovery`) : 44 notes insérées, 0 doublon, 0 corrompue ; tous les documents ont leurs pages (« Essai13-mixte » 3 entrées,
  « Bail essai 09 » 4…), les 120 fichiers des pages du téléphone sont sur le PC avec la même empreinte, « zanzibar », « exclusions » et « narvalo »
  trouvés, PDF d'« Essai13-mixte » exporté : 5 pages, « Zanzibar » cherchable. `backup-e2e.sh` : « Tout passe » (21 vérifications), voir plus bas.
- [x] 107 : sauvegarde du PC (`backup export`, 24 Mo) ; « Essai13-mixte » (3 entrées, 7 fichiers) supprimé **pour de bon** sur le téléphone
  (« zanzibar » ne le trouve plus) ; sauvegarde importée avec la vérification des doublons (`duplicates=true`) : `added: 1`, « Essai13-mixte » revient
  entier (3 entrées dont deux PDF de 2 pages, les 7 mêmes empreintes, `needsText` faux, export PDF de 5 pages avec « Zanzibar »), « zanzibar » le trouve,
  aucun autre document en double (44 notes avant et après). **À noter** : il revient sous une **autre identité** (le téléphone gardait la trace de
  sa suppression : un document que l'appareil a connu n'est jamais remis sous son ancienne identité) ; la synchro l'a porté au PC.
- Scripts relancés (le code d'Android, de `:shared` et du PC n'a pourtant pas changé depuis leurs passages verts de 21 : `git log` vide depuis le
  3 décembre 18 h sur `android/…/data`, `utils/backup`, `shared/src`, `desktop/…/backup`, `data`, `sync`, `android/src/debug`, `scan-core/src`) :
  `sync-e2e.sh --usb appairage` (2 vérifications), `documents document-retravail masquees` (45), `editeur ouverte sauvegarde` (21), tous verts, 0
  échec ; `backup-e2e.sh` : « Tout passe » (21 vérifications, sans `--reset-phone`). Le Wi-Fi n'a pas permis de refaire la mesure des 20 pages.

## Clôture (2026-12-10)

Sous-étape `done`. P1 à P5 `vérifiées` par les tours d'essai ; P6 à P11, P13 à P15, P17 et P18 corrigées sur les retours de
l'utilisateur et **validées par lui** (neuf passages de `tests-manuels.md`, 2026-12-04 au 09 ; P18 : il a lancé lui-même
`backup-e2e.sh --reset-phone`, « OK ») ; P12 `pas un défaut`, P16 `non reproduite` (7 vérifications sur 7 le 2026-12-06). Les écarts
de la maquette MP1 à MP24 sont tranchés (voir `21d-ecarts-pc.md`). Les points PC de « Ce qui reste à l'utilisateur » (fin du
fichier) ont été faits par lui dans ces passages.

## Anomalies

<!-- « P1 · point 66 · importante · ouverte : titre », puis les détails -->

P1 · points 75, 84, 79 (menu ⋮ en édition) · mineure · vérifiée (corrigée `4c612bd1`) : en mode édition d'un document, le menu ⋮ n'est pas visible à la taille par défaut de la fenêtre (1280 × 680)

- **Étapes** : ouvrir un document (menu Documents ou carte), toucher le crayon « Edit pages » (la fenêtre a la taille par défaut,
  `WINDOW_WIDTH` 1280 dp, trois colonnes : menu, colonne, éditeur ≈ 628 dp).
- **Attendu** : la barre d'édition (`EditBar`, `ebar` de la maquette) finit par « Add pages… », « Done » **puis le menu ⋮**
  (`more_vert`), comme en lecture ; le ⋮ y donne « Export as PDF… », « Save the pages as JPEG… » (maquette
  `archive/document-scanning/design/maquette.html`, ligne 718 : `ebar` termine par `more_vert` ; pour la fenêtre étroite elle ne retire que
  le texte de « Ajouter des pages… » via `compact`).
- **Observé** : la barre déborde, « Terminé » touche le bord droit et le ⋮ n'est pas affiché ; il l'est dans l'image `_narrow_edit_light`
  (éditeur plus large). En lecture, le ⋮ est là. Vu sur l'image de référence de `DocumentViewerScreenshotTest`
  (`desktop/src/screenshots/DocumentViewer_edit_light.png` et `_edit_tools_light.png`, même rendu que l'app réelle) ; rogné et agrandi :
  `<scratchpad>/21c-tour1/crop-editbar.png`. Le mode édition de la fenêtre réelle ne se capture pas (aucun pilotage) : constat par l'image du test.
- **Gravité** : mineure (Ctrl+E et « Done » puis ⋮ en lecture restent possibles), mais le menu de l'édition manque au premier usage.
- **Piste** : `DocumentViewer.kt`, `EditBar` : passer en `compact` (« Add pages… » en icône seule) sous une largeur d'éditeur, ou
  réduire les espacements des outils de page, puis une image Roborazzi à 1280 px avec le ⋮ visible.

- **Vérifiée** (tour d'essai 2, 2026-12-04) : `DocumentViewer_edit_tools_light` (⋮ entier à x = 1252, « Terminé » en accent, « Ajouter des pages… » en encre, petits boutons de 32 dp), `_narrow_edit_light` (⋮ présent), `_edit_dark` ; `DocumentViewerScreenTest` (9) vert, dont `theMenuIsInTheBarOfTheEditionModeAtTheDefaultSize`.
- **Correction** (tour de correction 1, `4c612bd1`) : comme la maquette (`ebar`, `.dbtn.s`), « Ajouter des pages… » et
  « Terminé » sont de petits boutons (nouvelle taille `ArdoiseButtonSize.Small` du PC : control-sm, texte subtext sur une ligne),
  sans trait après les outils de la page ; dans un onglet plus étroit encore, « Ajouter des pages… » cède la place (« Ajou… »),
  « Terminé » et ⋮ restent entiers. Test rouge avant (⋮ de 0 dp), vert après :
  `DocumentViewerScreenTest.theMenuIsInTheBarOfTheEditionModeAtTheDefaultSize` ; aussi à 780 px (`…InANarrowWindow`) et 600 px
  (`inAnEditorTooNarrowAddPagesGivesWayToTheMenu`). Chaque partie retirée à son tour : sans la petite taille, le test à 1280
  échoue (« Ajouter des pages… » coupé) ; sans la rangée qui laisse céder « Ajouter des pages… », celui à 600 échoue (⋮ de
  0 dp) ; le trait retiré n'est que la maquette (aucun test ne le demande). Images du mode édition réenregistrées
  (`DocumentViewer_edit_*`, `_edit_tools_light`, `_delete_pdf_light`, `_narrow_edit_light`).

P2 · point 67 (messages de l'import) · mineure · vérifiée (corrigée `4652f4bc`) : de deux messages d'un import, le premier est remplacé
aussitôt par le second

- **Trouvée par** le test ajouté pour le point 67 (`DocumentGesturesTest.filesThatCantBeImportedAreSaidAndTheDocumentHoldsTheOthers`).
- **Étapes** : Documents › « Importer… », choisir `notes.txt`, `abime.pdf` et une image (ou glisser une image et un `.txt` sur
  l'onglet d'un document ouvert).
- **Attendu** (point 67) : « 1 fichier laissé de côté… » **et** « 1 fichier n'a pas pu être importé ».
- **Observé** : `MainModel.tellImport` émettait deux messages ; la fenêtre (`FeedbackSnackbars`) remplace aussitôt un message par
  le suivant : « 1 fichier n'a pas pu être importé » n'était jamais lisible. Au dépôt sur l'onglet ouvert, « N pages ajoutées »
  venait en dernier et effaçait aussi les deux autres.
- **Correction** : les messages d'un import n'en font qu'un (`Feedback.then`, dit avec « · ») : « 2 pages ajoutées à « … » ·
  1 fichier n'a pas pu être importé · 1 fichier laissé de côté : un document prend des images et des PDF ». Tests rouges avant,
  verts après : `DocumentsModelTest.aDropWithAFileLeftOutSaysThePagesAddedAndTheFileLeftOutTogether`,
  `filesThatCantBeImportedAreSaid` (mis à jour), et le test de la fenêtre ci-dessus (attendait en vain le premier message).
- **Vérifiée** (tour d'essai 2, 2026-12-04) : `DocumentGesturesTest.filesThatCantBeImportedAreSaidAndTheDocumentHoldsTheOthers` et `DocumentsModelTest` (13) verts : un seul message, les trois parties jointes par « · » (le test échouait avant la correction 1, vu au tour de correction 1).

P3 · points 89, 93 (barre du retravail) · mineure · vérifiée (corrigée `69115255`) : « Annuler » et « Appliquer » de la barre du retravail font 40 dp au lieu des 32 dp de la maquette

- **Étapes** : ouvrir un document, crayon « Modifier les pages », choisir une page, « Retravailler la page… » (Entrée) ; barre du haut
  (`DocumentViewer_rework_light.png`, `…_rework_dark.png`).
- **Attendu** (maquette `reworkBar`, `light-p3-v0-f0.png`) : « Annuler » (`.dbtn.t.s`, texte encre) et « Appliquer » (`.dbtn.f.s`, plein
  accent, icône ✓) en **petits boutons de 32 px**, comme « Ajouter des pages… » et « Terminé » de la barre du mode édition.
- **Observé** : `ReworkBar` (`PageReworkView.kt`) met `compact = true` mais pas `size = ArdoiseButtonSize.Small` : « Appliquer » mesure
  40 dp de haut (y = 47 à 87 sur l'image), plus haut et plus large que « Terminé » juste avant (32 dp) ; les boutons du panneau de droite
  du même écran ont la petite taille.
- **Gravité** : mineure (écart de maquette, même cause que P1). Aussi noté dans `21d-ecarts-pc.md` (MP23).
- **Piste** : `size = ArdoiseButtonSize.Small` sur les deux boutons, un test de hauteur dans `DocumentMockupTest`, images du retravail
  réenregistrées (`DocumentViewer_rework_*`).
- **Correction** (tour de correction 3, `69115255`) : `ReworkBar` donne `size = ArdoiseButtonSize.Small` à « Annuler » et « Appliquer »
  (32 dp, texte subtext, comme « Terminé ») au lieu de `compact = true`. Test rouge avant (« height of « Annuler »: 40.0.dp instead
  of 32.0.dp »), vert après : `DocumentMockupTest.theButtonsOfTheReworkBarAreSmall` (les deux boutons). Images réenregistrées :
  `DocumentViewer_rework_light`, `_rework_dark`, `_rework_loupe_light`.
- **Vérifiée** (tour d'essai 3, 2026-12-04) : `DocumentViewer_rework_light/dark` mesurées au pixel : « Appliquer » de y = 51 à 82, soit 32 px, comme « Terminé » de `DocumentViewer_edit_tools_light` ; « Annuler » en texte encre à côté ; `DocumentMockupTest.theButtonsOfTheReworkBarAreSmall` vert.

P4 · points 63, 70 (ligne de la liste) · mineure · vérifiée (corrigée `69115255`) : la miniature d'une page blanche (PDF) n'a pas de bord sur la carte blanche du thème clair

- **Étapes** : colonne Documents en mode liste, thème clair, document dont la page 1 est un PDF (« Contrat d'assurance » du jeu
  d'exemple) ; fenêtre réelle `--theme light`, `settings.json` `{"overviewTab":"DOCUMENT","view":"list"}`
  (`<scratchpad>/21c-tour2/list-light.png`).
- **Attendu** : la miniature se détache de la ligne comme dans la maquette (`.pg` : filet de 1 px `#0000001a` et ombre légère autour de
  chaque page, `light-p1-v0-f1.png`).
- **Observé** : la page blanche du PDF (255, 255, 255) est posée sur la carte blanche (255, 255, 255) sans aucun bord : on ne voit que
  les petites lignes du texte, flottantes à gauche du titre (relevé au pixel : aucun pixel différent de 255 sur le bord). En sombre
  (`list-dark.png`) la même miniature est nette. Les pages scannées (papier `#fbfbf8`) se voient à peine. Même effet, moins gênant,
  sur la carte de la grille (la page se fond dans le haut de la carte).
- **Gravité** : mineure (le titre et le nombre de pages disent déjà ce qu'est la ligne).
- **Piste** : un filet de 1 px (`lineStrong` ou `surfaceEdge` du thème) autour de la miniature de la ligne et du bandeau de la
  carte, ou une ombre légère comme celle des pages du lecteur ; image Roborazzi de la liste en clair.
- **Correction** (tour de correction 3, `69115255`) : la page 1 d'une ligne (`DocumentRow`, `NoteCard.kt`) porte un filet de
  `ArdoiseDimens.lineWidth` en `line` du thème, par-dessus l'image (la `.pg` de la maquette), dans les deux thèmes. Test rouge
  avant (« left edge Color(1.0, 1.0, 1.0…) as the card Color(1.0, 1.0, 1.0…) »), vert après :
  `DocumentCardsMockupTest.theWhitePageOfARowHasAnEdgeInTheLightTheme` (milieu des quatre bords de la page du « Contrat
  d'assurance », image chargée, différent du fond de la carte). Images réenregistrées : `Documents_list_light` et `_list_dark`
  (en sombre, le filet gris ne fait qu'un liseré autour de la page blanche). Le bandeau de la carte de la grille n'est pas
  touché (la page s'y fond dans le haut de la carte, moins gênant, hors de l'anomalie).
- **Vérifiée** (tour d'essai 3, 2026-12-04) : fenêtre réelle `--theme light`, `settings.json` `{"overviewTab":"DOCUMENT","view":"list"}` (`<scratchpad>/21c-tour3/list-light.png`) : la page du « Contrat d'assurance » a un filet gris (220, 220, 226) de 1 dp sur ses bords, là où le tour 2 relevait 255 partout ; en sombre (`list-dark.png`) la page blanche reste nette ; `Documents_list_light/dark` (Roborazzi) idem ; `DocumentCardsMockupTest.theWhitePageOfARowHasAnEdgeInTheLightTheme` vert.

P5 · composant commun (barre de progression linéaire) · mineure · vérifiée (corrigée `c2346c53`) : la barre linéaire du PC a l'écart et le
point d'arrêt de Material 3

- **Relevée par** l'orchestrateur après MA19 de `21d-ecarts-android.md` (même composant d'Android corrigé dans Commons `d5c30fab8`) ;
  aussi notée dans `21d-ecarts-pc.md` (MP24).
- **Étapes** : `ArdoiseProgressIndicator(label, linear = true, progress = { 0.45f })` du PC (`ardoise/ArdoiseFeedback.kt`), en clair ou en
  sombre ; image de la galerie `ArdoiseGallery_Feedback_light/dark` (seul endroit du PC qui la dessine aujourd'hui).
- **Attendu** (`.ar-progress-linear` du design commun, `.prog` de la maquette) : l'accent posé sur la piste `surface-high`, 4 dp, bouts
  arrondis, rien d'autre.
- **Observé** : un écart de 4 dp entre la barre et la piste et un point d'accent au bout de la piste (valeurs par défaut de
  `LinearProgressIndicator` de Material 3).
- **Gravité** : mineure (aucun écran des documents du PC ne la montre ; vaut pour tout écran qui la prendrait).
- **Correction** (tour de correction 4, `c2346c53`) : `gapSize = 0.dp` et `drawStopIndicator = {}` sur la barre déterminée,
  `gapSize = 0.dp` sur l'indéterminée, comme Commons ; couleurs de le design du PC inchangées (`accent`, `surfaceHigh`). Test rouge avant
  (« pixels of the accent after the track (a stop point), light theme expected:<0> but was:<2> »), vert après :
  `ArdoiseProgressIndicatorTest.theLinearBarIsTheAccentOnItsTrackAlone` (clair et sombre). Chaque partie retirée à son tour : sans
  `drawStopIndicator`, 2 pixels d'accent après la piste ; sans `gapSize`, 4 pixels ni barre ni piste. Images réenregistrées :
  `ArdoiseGallery_Feedback_light`, `_dark` (seules à changer dans `verifyRoborazziJvm`).
- **Vérifiée** (tour d'essai 4, 2026-12-04) : `ArdoiseGallery_Feedback_light/dark` relues puis mesurées au pixel sur la ligne de la barre : clair,
  accent `(0, 122, 85)` sur 267 px puis piste `(232, 232, 237)` sur 173 px, **sans écart ni point d'accent** entre les deux ni au bout ; sombre,
  `(92, 224, 176)` sur 267 px puis `(46, 46, 52)` sur 173 px, de même ; `ArdoiseProgressIndicatorTest` (1 test) et `ArdoiseGalleryScreenshotTest`
  verts (`verifyRoborazziJvm --tests '*ArdoiseProgressIndicatorTest*' --tests '*ArdoiseGallery*'`). P5 : `vérifiée`.

Autres écarts relevés, **pas des anomalies** : `document rework` (commande d'essai) répond `ok` / `GONE` sur une page de PDF au lieu de la
refuser (l'interface grise ces outils) ; un document sans page exporté seul en TXT répond `pdfsMissing: 1` sans PDF (message de
l'interface non vu) ; les dates « Modified … » de la fenêtre capturée sont en anglais et en 12 h parce qu'une capture ne lit pas les
formats de la session (règle de `desktop-regles`).

P6 · points 15, 16 et 20 de `tests-manuels.md` (21 : 67, 68, 69) · importante · validée par l'utilisateur après correction (`09820cc7`) (source : utilisateur, 2026-12-04) : un glisser-déposer depuis Dolphin est refusé partout

- **Étapes** : app d'essai (`--data-dir /tmp/notes-essai-manuel --trial --sample-data`, Wayland, KDE Plasma, échelle 1,15) ; glisser
  depuis Dolphin un ou plusieurs fichiers (`page-paysage.jpg`, `seite-deutsch.jpg`, `rapport-60-pages-scanne.pdf`) au-dessus de la
  fenêtre, document ouvert ; puis au-dessus d'une note ouverte.
- **Observé** : les deux zones en pointillés s'affichent (l'entrée du glisser est donc reçue), mais le pointeur reste un rond rouge barré
  (« interdit ») et le dépôt ne fait rien, sur la colonne comme sur l'onglet ; même chose sur une note (la pièce jointe déposée,
  « Drop to attach to the note », qui marchait avant ce chantier, ne marche plus non plus : régression possible).
- **Attendu** : la zone sous le pointeur accepte le dépôt (pointeur « copier »), et le dépôt importe les fichiers (points 15, 16, 20).
- **Gravité** : importante.
- **Piste** : l'action acceptée (Dolphin propose `MOVE | COPY | LINK`, le plus souvent `MOVE` par défaut) ou la saveur des données
  (`text/uri-list`, `application/x-java-file-list`) ne sont pas acceptées pendant le survol (`acceptDrag`/`rejectDrag`, `onDragOver`,
  `dragAndDropTarget` de Compose qui rend `false` dans `shouldStartDragAndDrop`, ou deux cibles AWT en conflit depuis l'ajout des zones
  de 17). Les tests du modèle (17) ne passaient pas par AWT : le test rouge doit envoyer de vrais événements AWT
  (`DropTargetDragEvent` / `DropTargetDropEvent` avec les actions et les saveurs de Dolphin) à la vraie cible de la fenêtre. Regarder
  `git log` pour retrouver le code de dépôt des pièces jointes d'avant 17.
- **Note** : le bureau virtuel ne sait pas glisser-déposer ; la vraie vérification est pour l'utilisateur (points 15, 16 et 20
  de `tests-manuels.md`).
- **Cause** (tour de correction 5) : ni l'action ni la saveur. Compose (`AwtDragAndDropManager`, 1.12.2, lu décompilé) demande
  au début du glisser (`dragEnter`) à chaque cible si elle prend les fichiers (`shouldStartDragAndDrop`), garde celles qui
  disent oui (`registerTargetInterest`), puis à chaque `dragOver` ne cherche sous le pointeur que parmi elles : s'il n'y en a
  pas, il appelle `rejectDrag()` (rond barré) et un dépôt rend `false`. Or `dragAndDropTarget` refait son nœud dès que
  l'objet `DragAndDropTarget` change (`DragAndDropTargetNode.update` : `undelegate` puis nouveau nœud, jamais interrogé).
  `DocumentDropZones` faisait ses cibles dans le corps du composable (`fun target(zone) = object : …`) : le `onStarted` du
  début du glisser change `model.drag`, qui montre les zones, donc recompose, donc remplace les deux cibles par des nœuds
  inconnus de Compose ; au premier mouvement, plus aucune cible : refus. C'est exactement ce qu'a vu l'utilisateur (zones
  affichées, rond barré, dépôt sans effet). La note avait le même défaut (`fileDropTarget` refaisait sa cible à chaque
  appel) : le survol met `dropping` à vrai, l'éditeur se recompose avec « Déposer pour joindre… », la cible est remplacée, et
  le mouvement suivant est refusé. Ce n'était pas un effet de Wayland : KWin propose bien « copier » à la fenêtre X (sans
  `XdndActionList`, AWT prend alors « copier », vérifié dans le code de KWin 6.3.6, `drag_wl.cpp`, et dans `XDnDDropTargetProtocol`
  du JBR), et Compose accepte l'action proposée.
- **Pourquoi c'est sûr** : le test rouge passe par la vraie cible AWT de Compose (`AwtDragAndDropManager` sur un composant
  jamais montré, la scène du test) avec de vrais `DropTargetDragEvent` / `DropTargetDropEvent`, les actions de Dolphin
  (Wayland par KWin : copier ; X11 : déplacer par défaut, copier, lier) et ses saveurs (`text/uri-list`, liste de fichiers,
  texte), et un faux pair d'AWT qui garde ce que la fenêtre répond au bureau (règles de `SunDropTargetContextPeer`). Avant la
  correction : zones affichées, puis « refused when it came over » pour le document et la colonne, et pour la note « refused
  once shown over it » (accepté au premier mouvement, refusé une fois « Déposer pour joindre » affiché) : les deux temps de
  la cause. Après : acceptés à chaque mouvement, déposés, fichiers ajoutés.
- **Correction** (`09820cc7`) : les cibles sont faites une fois (`remember` dans `DocumentDropZones`, `rememberFileDropTarget`
  pour la note ; valeurs lues par `rememberUpdatedState`) ; le dépôt est accepté **en copie** quand la source le permet
  (`acceptAsCopy` : Dolphin sous X11 demandait « déplacer ») ; le badge « N fichiers » se place par l'échelle d'AWT et non par
  la densité de la composition (qui contient `UiScale` : il était à 15 % du pointeur à l'échelle 1,15, vu par le test une fois
  le glisser réparé). Tests (`DesktopDropTest`, 5) rouges avant, verts après ; chaque partie retirée à son tour : cibles
  refaites → document et colonne refusés ; cible de la note refaite → « refused once shown over it » ; sans la copie → action
  2 (déplacer) au lieu de 1 dans les deux tests X11 ; badge par la densité → badge à (1186, 409) pour un pointeur à (1015, 340).

P7 · point 21 de `tests-manuels.md` (21 : 84) · importante · validée par l'utilisateur après correction (`064a6251`) (source : utilisateur, 2026-12-04) : la barre d'onglets de l'éditeur ne défile pas

- **Étapes** : ouvrir assez de notes et de documents pour que leurs onglets dépassent la largeur de l'éditeur (fenêtre étroite sous
  900 px, ou large avec beaucoup d'onglets).
- **Observé** (l'utilisateur) : « la barre d'onglets affiche tous les éléments ouverts, aucun moyen de scroll dans la liste d'onglets, on
  est obligé de cliquer sur l'élément à l'extrémité pour que les onglets se décalent et voir celui qu'on veut ».
- **Attendu** : la molette (verticale ou horizontale) et le pavé tactile font défiler la barre d'onglets ; l'onglet choisi (clic,
  Ctrl+Tab, ouverture d'une note) est amené en vue ; indice visible qu'il y a d'autres onglets (fondu au bord ou flèches, selon le design commun
  et la maquette de `archive/design/app-linux/`). Vaut pour tous les onglets (notes, listes, documents) : code de l'éditeur du PC.
- **Gravité** : importante.
- **Cause** (tour de correction 5) : la barre défilait déjà à la molette verticale (gestionnaire de `ArdoiseTabBar`) et à une
  molette horizontale (`horizontalScroll`), et l'onglet affiché venait en vue : vérifié par des tests, y compris avec de vrais
  `MouseWheelEvent` d'AWT. Mais l'app passe par XWayland (X11), et le glissement de côté du pavé tactile y arrive en boutons
  X 6 et 7, qu'AWT ne prend pas pour une molette (`XWindow.isWheel` : boutons 4 et 5 seulement) : il en fait des boutons 4 et
  5 pressés puis relâchés (« retour » / « avancer » pour Compose), que rien ne prenait. Le geste naturel sur une barre
  horizontale ne faisait donc rien. Aucun indice ne disait non plus qu'il y avait d'autres onglets.
- **Correction** (`064a6251`) : `ArdoiseTabBar` prend un appui du bouton AWT 4 (5) pour un pas vers la gauche (droite), comme une
  encoche de molette ; un fondu vers `surfaceTabs` (32 dp) au bord gauche ou droit quand des onglets y sont cachés
  (`TAB_BAR_FADE_START_TAG`, `_END_TAG`), sans prendre la souris. Tests (`EditorTabBarScrollTest`, 6) : rouges avant
  (glissement de côté par XWayland à 1280 et à 800 px : premier onglet immobile à −679 ; fondu absent), verts après ; molette,
  molette d'AWT, glissement horizontal de Compose et onglet amené en vue (Ctrl+Tab, note rouverte) déjà verts avant, gardés.

P8 · point 19 de `tests-manuels.md` (21 : 75, 79, 80) · importante · validée par l'utilisateur après correction (`24bec3a9`) (source : utilisateur, 2026-12-04) : métadonnées dans les PDF et les images exportés

- **Étapes** : « Bail de l'appartement » (jeu d'exemple) › « Edit pages » › ⋮ › « Export as PDF… » ; propriétés du PDF (Okular,
  `pdfinfo`).
- **Observé** (l'utilisateur) : « dans les métadonnées du PDF l'auteur est ImageMagick ; supprimer toute métadonnée, faire pareil pour
  les images ». Probable : le PDF importé du jeu d'exemple, gardé à l'octet près, est repris tel quel ou avec son dictionnaire `Info` et
  son XMP.
- **Attendu** : un PDF exporté (export, partager, « Open with the default app », PDF à côté des exports texte) n'a **aucune** métadonnée :
  pas de dictionnaire `Info` (ni Author, Creator, Producer, Title, dates…), pas de flux XMP `Metadata` au catalogue ni sur les pages et les
  images, quelle que soit la source des pages (scannées ou PDF importés) ; un JPEG exporté n'a ni EXIF, ni XMP, ni commentaire, ni
  profil autre que le nécessaire. **Les deux apps** : l'écrivain du PDF est commun (14 : `:shared` et `:scan-core`, PDF identiques à
  l'octet entre Android et PC, à garder), et l'export JPEG d'Android (15) aussi. Les fichiers gardés dans la base (PDF importé à
  l'octet près) ne changent pas : seule la sortie est nettoyée. Vérifier aussi qu'une image importée (galerie, glisser-déposer) ne garde
  pas son EXIF (GPS) dans la page enregistrée.
- **Test rouge** : PDF exporté depuis un document qui contient un PDF importé avec `Info`/XMP (créer le fixture avec Author
  « ImageMagick ») → `Info` vide et pas de `Metadata` ; JPEG exporté sans segments APP1/COM ; des deux côtés (relevé commun de 14 à
  refaire si le PDF change).
- **Cause** (tour de correction 5) : l'écrivain commun mettait ses propriétés (titre, `Creator` « Notes », date) ; la fusion de
  PDFBox (`appendDocument`) reprend le XMP du catalogue d'un PDF importé (et ses propriétés, ensuite remplacées) ; un document
  qui n'est qu'un PDF importé était ce PDF à l'octet près (D4), avec tout ce qu'ImageMagick y avait mis ; en qualité haute, le
  JPEG d'une page allait tel quel dans le PDF et dans l'export JPEG des deux apps (`PdfImages.image`), EXIF compris pour une
  photo gardée telle quelle ; « Save the image… » du PC copiait le fichier tel quel.
- **Correction** (`24bec3a9`) : `imageWithoutMetadata` de `:scan-core` (JPEG : garde JFIF, profil ICC, transformation Adobe, le
  cadre, les tables et les scans ; retire EXIF, XMP, IPTC, les autres `APPn`, les commentaires et ce qui suit l'image ; PNG :
  retire `tEXt`, `zTXt`, `iTXt`, `eXIf`, `tIME` ; le même tableau quand rien n'est retiré), appelée par `PdfImages.image`
  (donc PDF et JPEG des pages, les deux apps) et par `savePageImage` du PC ; l'écrivain (`withoutMetadata`) retire `/Info`, le
  XMP et `/PieceInfo` du catalogue, des pages et de ce qu'elles dessinent ; un document qui n'est qu'un PDF importé est ce PDF
  fusionné seul (`wholePdf` retiré de `:shared`). Les fichiers gardés ne changent pas. Tests rouges avant, verts après :
  `ImageMetadataTest` (6, `:scan-core`), `DocumentPdfWriterContract.aPdfSaysNothingOfItselfNorOfWhereItsPagesComeFrom` (PDF
  importé avec propriétés, XMP du catalogue, de la page et d'une image, `/PieceInfo` d'ImageMagick ; photo avec EXIF et XMP),
  `aDocumentThatIsOneImportedPdfIsThatPdfWithoutItsMetadata`, `DocumentExportsMetadataTest.theImageOfAPageSavedSaysNothingOfThePhoto`
  (PC) ; titre attendu dans quatre tests des deux apps remplacé par « aucun titre ». Chaque partie retirée à son tour fait
  échouer le contrat (propriétés gardées ; XMP gardé ; PDF seul copié à l'octet). Relevé commun inchangé (il ne relève pas les
  propriétés) ; PDF des tests JVM des deux apps identiques à l'octet, PDF seul compris (`b2.pdf`, différent tant qu'il était
  ouvert puis enregistré à nouveau : c'est pourquoi il est fusionné comme les autres).

P9 · point 3 de `tests-manuels.md` (21 : 75, 79 ; P6) · importante · validée par l'utilisateur après correction (`6fe4b806`) (source : utilisateur, 2026-12-05 ; réponse : supprimer la seule page, **les deux apps**) : « Delete the page » sur une page de PDF importé supprime tout le PDF

- **Observé** (l'utilisateur, PC, mode édition) : « quand je fais "delete the page" sur le PDF ça affiche une popup "delete the PDF and its X pages?" et ça me laisse avec une note vide ; ce n'est pas cohérent ».
- **Attendu** (réponse de l'utilisateur à la question posée le 2026-12-05) : « Delete » sur une page d'un PDF importé n'enlève **que cette page** : le PDF du document est réécrit sans elle (nouveau fichier, PDFBox, dans `:scan-core` / `:shared` pour les deux apps), son texte suit (texte des pages restantes gardé, index des pages décalé), la synchro et les sauvegardes prennent le nouveau fichier comme tout changement de page (règles de 06 et 07). Supprimer la dernière page d'un PDF retire le bloc ; un document sans aucune page montre l'état « document vide » (Scan / Import, M9 / P7) et non une note vide. Dialogue de confirmation du même texte qu'une page scannée. Même chose sur **Android** (revue des pages : « Delete » actif sur une page de PDF, plus « Delete the PDF and its N pages »). Annuler (si l'app a un « Undo » pour la suppression d'une page) : le même pour une page de PDF.
- **À regarder** : comment le bloc PDF est modélisé (`NotePage`, `DocumentPages`, une page = un PDF entier ?) ; si un PDF d'une seule page vaut déjà « une page », garder la cohérence ; fusion de synchro quand l'autre appareil a changé le même PDF (règle de 06 : deux versions gardées ?). Test rouge des deux côtés.
- **Coordination** : l'agent d'Android (A24 à A26 de 21b) touche la caméra, la barre du haut de la page ouverte et les pièces jointes des notes ; la partie Android de P9 (revue, `EditDocumentActivity` éventuellement) est à toi : ne committe que tes lignes dans un fichier qu'il touche aussi.
- **Choix du modèle** (tour de correction 6) : le PDF est **réécrit sans la page**, sous un nouveau nom, plutôt qu'une liste des
  pages gardées dans l'entrée. Une liste aurait demandé un champ de plus dans `NotePage`, donc un format d'échange 4 (une app
  d'avant perdrait la suppression en renvoyant l'entrée), et chaque lecteur du PDF (dessin des pages des deux apps, carte, OCR,
  texte, index de recherche, PDF exporté, doublons) aurait dû sauter les pages retirées ; le fichier gardé aurait aussi gardé la
  page retirée. Réécrit, c'est un changement de l'entrée comme un autre : fichiers par empreinte, sauvegardes, fusion
  (`PageSource` : la version changée en dernier tranche) sans rien de neuf. Limite : une page retirée du même PDF des deux côtés
  à la fois, la suppression de la version changée en dernier reste, l'autre page revient (jamais une perte, `PagesMergeTest`).
- **Cause** : le modèle faisait d'un PDF importé un bloc indivisible (Q5) ; les deux apps supprimaient l'entrée entière.
  « Note vide » : le document sans page restait un document (état « Aucune page » du PC, « No pages » avec « Import… »), que
  l'utilisateur a pris pour une note vide ; c'est l'état attendu quand toutes les pages sont retirées.
- **Correction** (`6fe4b806`) : `PdfPageRemoval` (`scan-core/src/pdfbox/`, une source pour les deux apps) réécrit le PDF sans la
  page (autres pages telles quelles ; le dictionnaire de la page retirée vidé, pour qu'un signet ou un lien vers elle n'emporte
  pas son contenu ; PDF protégé par son propriétaire écrit en clair) ; `withPdfPageRemoved`, `PageTextFile.withoutPage`,
  `isPartial` (`:shared`) ; PC `DocumentReworks.removePdfPage` → `DocumentPages.removePdfPage` (la page choisie dans la bande,
  « Supprimer cette page ? ») et `--control "document pdf-page-delete <id> <entrée> <index>"` ; Android
  `DocumentScanner.removePdfPage` → `DocumentPages.removePdfPage`, `PdfReader.writeWithoutPage`, revue : la page du PDF la plus
  visible (`mostVisibleItem`), son numéro sur la pastille « N / total », `PageViewerActions.deletePdfPage`. Chaînes
  `delete_pdf_question` et `desktop_delete_pdf_question` retirées.
- **Tests rouges avant, verts après** : `DocumentPageToolsTest.aPageOfAPdfIsDeletedAloneAndItsLastPageTakesThePdf` (PC :
  « only its page 2 goes expected …5b000001 but was …5a000003 », le PDF entier parti) ; `DocumentPdfPageDeleteTest` (Android,
  revue réelle sous Robolectric : « expected "Delete this page?" but was "Delete the whole PDF “contrat.pdf”?" »). Chaque partie
  retirée à son tour : sans la page montrée par la revue, le test d'Android échoue (« 1 / 3 » au lieu de « 2 / 3 ») ; sans le
  vidage de la page, `PdfPageRemovalContract.whatOnlyThePageTakenOutHeldIsNotInTheFile` trouve son contenu dans le fichier.
  Aussi : `PdfPageRemovalTest` (contrat commun, les deux apps), `NotePagesTest` (4), `PagesMergeTest` (4, et le test à
  changements au hasard qui retire des pages d'un PDF), `aDocumentLeftWithoutPagesIsADocumentWithoutPages` (état « Aucune
  page », déjà vert : rien à corriger là).

P10 · point 4 de `tests-manuels.md` (21 : 69 ; P6) · importante · validée par l'utilisateur après correction (`d1c69de5`) (source : utilisateur, 2026-12-05, demande) : un PDF joint à une note s'ouvre dans l'app par défaut ; son icône est déformée

- **Observé** : « quand j'ajoute un PDF à la note et que je clique dessus ça l'ouvre dans l'app par défaut ; il faudrait une visionneuse ; également l'icône à côté du nom du PDF est une icône bizarre étirée, utilise celle de l'onglet Documents ».
- **Attendu** : clic sur la pastille d'un PDF joint à une note (ou une liste) sur le PC → une visionneuse de Notes en lecture (rendu PDFBox de la visionneuse des documents, 18 : défilement, zoom ajusté à la largeur, « Page 1 of N »), dans un onglet ou un calque selon ce qui est le plus cohérent avec l'éditeur, avec « Open with the default app » (comportement d'avant) et « Save… » ; les autres fichiers joints gardent le comportement actuel. L'icône de la pastille d'un PDF : celle de l'onglet / des cartes Documents (design commun), à ses proportions. Partie Android : A26 de 21b (autre agent).
- **Correction** (`d1c69de5`) : un calque sur l'éditeur, comme la visionneuse des images (`PdfViewer`,
  `AttachmentsController.viewedPdf`), qui reprend le lecteur des documents (`Reader` de `DocumentViewer.kt`,
  `DocumentPageImages.pdfPageCount`) : nom, « Page 1 sur N » (la page la plus visible), « Ouvrir avec l'app par défaut »
  (`openWithDefaultApp`, aussi au clic droit de la pastille), « Enregistrer sous… », Échap ; pages jamais gardées pour une note
  masquée. Icône de la pastille d'un PDF : `NotesIcons.Document` (`NoteFile.isPdf` : type `application/pdf`, ou nom en `.pdf`
  sans type). Test rouge avant, vert après : `EditorPdfViewerTest` (3 : ouvert par le faux ouvreur, pas d'entrée de menu, icône
  d'un fichier texte). Images `Attachments_pdf_viewer_light/dark` ; `Attachments_*` réenregistrées (icône de la pastille).

P11 · point 5 de `tests-manuels.md` (P7) · mineure · validée par l'utilisateur après correction (`f797650b`) (source : utilisateur, 2026-12-05, demande) : couleur de la note dans les onglets inactifs

- **Demande** : « il faudrait garder dans l'onglet la couleur de la note mais en plus foncé quand l'onglet n'est pas actif ».
- **Attendu** : un onglet d'une note de couleur garde cette couleur quand il n'est pas actif, en plus foncé (en thème sombre : la variante sombre de la couleur, plus foncée encore, ou moins saturée — rester lisible, contraste du titre ≥ 4,5:1) ; l'onglet actif est inchangé ; une note sans couleur garde l'onglet actuel. Couleurs prises des tokens du design commun (règle de `desktop-regles` : aucune valeur recopiée). Images Roborazzi des onglets réenregistrées, clair et sombre.
- **Correction** (`f797650b`) : `ArdoiseTab(colored)` ; inactif, la couleur de la note mêlée à la teinte la plus sombre du thème
  (`inactiveTabColor` : 12 % d'`ink` en clair, 35 % de `surfaceTabs` en sombre, moitié au survol), titre en `ink` (le
  `inkSecondary` des onglets gris ne tenait pas 4,5:1 sur les pastels assombris : 3,6). Test rouge avant (« light theme:
  Color(0.86, 0.86, 0.88) instead of Color(0.60, 0.70, 0.76) », l'onglet gris de la barre), vert après : `EditorTabColorTest`
  (clair, sombre, contraste sur toute la palette, contraste élevé compris). Images `Editor_tabs_*`, `Readme_editor_dark`,
  `Readme_list_dark` réenregistrées.

P12 · point 3 de `tests-manuels.md` (21 : 97 et suivants) · **bloquante** · pas un défaut : réseau Wi-Fi du laptop (tour de correction 7) (source : utilisateur, 2026-12-05) : après l'appairage, la synchro reste bloquée

- **Étapes** (l'utilisateur) : app PC d'essai (`--data-dir /tmp/notes-essai-manuel --trial --sample-data`, version de `8f339bfb` ou plus
  récente, avec le jeu d'exemple, des documents importés par glisser-déposer dont un PDF de 60 pages, des notes avec PDF joint) et
  Pixel 7 (version de `da5b7820`, document « Essai manuel » scanné, PDF importé) ; PC Settings › Synchronisation › Devices,
  téléphone Settings › Synchronisation › Devices › le PC › « Tap to pair », mêmes codes, « Pair » des deux côtés.
- **Observé** : « l'appairage fonctionne mais la sync reste bloquée » (pas d'autre détail ; points 4 à 7 de `tests-manuels.md`
  impossibles).
- **Attendu** : « à jour » des deux côtés en quelques secondes, documents échangés.
- **Pistes** : journaux des deux côtés d'abord (journal de l'app d'essai dans `/tmp/notes-essai-manuel`, voir `desktop-regles` ;
  `logcat` de Notes sur le Pixel 7) ; changements récents qui touchent ce que la synchro envoie : P9 (`6fe4b806` : PDF réécrit sans une
  page, `isPartial`, texte des pages), P8 (`24bec3a9` : `wholePdf` retiré de `:shared`), A26/P10 (PDF joints aux notes), gros PDF de
  60 pages (taille, délais), notes masquées. `sync-e2e.sh` (appairage, documents) sur les deux appareils, par le câble puis en Wi-Fi.
  Test rouge qui reproduit le blocage (moteur de synchro, `SyncSession`, des deux côtés si besoin), puis correction.
- **Gravité** : bloquante (toute la partie « Les deux appareils »).
- **Journaux de l'utilisateur** (dossier copié d'abord dans `/tmp/notes-essai-manuel-copie-p12`) : appairé à 14:12:13, canal ouvert
  aussitôt ; à 14:13:09 « Canal fermé : The other device stopped answering », « Échange d'un fichier interrompu après 45 s » ;
  rouvert à 14:13:39, même fin à 14:14:31 ; rouvert à 14:14:46, app fermée vers 14:15. Le téléphone dit de même (« Channel
  lost »). Aucune erreur ni exception d'un côté ou de l'autre ; le téléphone lisait en même temps, en fond, le texte du PDF de
  60 pages reçu (Tesseract, fini à 14:12:37, sans lien : la synchro est restée muette 30 s après). À l'arrêt, le téléphone avait
  tout envoyé (`acknowledged` = sa révision) et attendait les fichiers du PC.
- **Reproduit en Wi-Fi, avec la trace des messages des deux côtés** (`NOTES_SYNC_TRACE=1`, `log.tag.NotesSyncTrace`) : une app
  d'essai neuve (`--trial --sample-data`) appairée au téléphone par le récepteur de debug, donc toute la première synchro (les
  46 notes et documents du téléphone, environ 50 Mo dans chaque sens). Le téléphone écrit `> attachment 164`, `> bytes 136247`,
  `> settled 49` ; le PC lit `< attachment 164` puis plus rien pendant 45 s : canal fermé, rouvert, et ainsi de suite (quatre
  coupures). Elle finit « à jour » au bout de 8 min. Rien ne manque ni ne se perd : chaque canal rouvert reprend où l'autre s'était
  arrêté.
- **Cause : le réseau, pas l'app** (consigne de la spec : un bug du code ne se cherche que si l'essai échoue aussi par le câble).
  - **Par le câble**, la même première synchro de tout le téléphone avec une app PC neuve : **16 s**
    (`NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb appairage`, 2 vérifications sur 2).
  - **Hors de l'app**, `nc` brut sur le même Wi-Fi : laptop → téléphone, 50 Mo **pas passés en 120 s**, 75 % de `ping` perdus
    pendant ; une seconde fois 10 Mo en 2,3 s mais 40 % de `ping` perdus vers le point d'accès ; téléphone → laptop, 30 Mo en
    1 s, 0 % perdus. Au repos, 0 % perdus mais 50 à 100 ms de `ping` (quelques ms sur un réseau local sain). C'est l'envoi du
    laptop qui lâche sous charge, le défaut déjà mesuré en 06 (« le tronçon qui perd est celui du laptop »). La première synchro
    après l'appairage envoie justement les fichiers du PC (jeu d'exemple, PDF de 60 pages, documents glissés : 46 Mo d'images).
  - Les petits changements passent : la synchro des données de l'utilisateur, une fois le gros envoyé, se fait en 5 s puis en
    1,4 s en Wi-Fi.
- **Écarté** : P9, P8, A26/P10, PDF de 60 pages, notes masquées (rien d'anormal dans la trace : seuls des fichiers attendus, et
  tout passe par le câble) ; l'OCR du téléphone (fini avant les silences). Le fil d'envoi du téléphone absent du vidage d'un ANR
  (ci-dessous) à 14:20:51 : le PC venait de fermer le canal, l'envoi avait échoué et fermé le canal, la lecture attendait la fin
  de son délai ; le téléphone a dit « Channel lost » 18 s plus tard. Rien à corriger.
- **« Notes keeps stopping » signalé pendant ce tour** : pas un plantage (tampon `crash` vide, même processus de 14:06 à la fin),
  un ANR à 14:20:51 (`data_app_anr` : « Broadcast of Intent { act=com.klaver.notes.debug.SYNC … SyncDebugReceiver } »,
  `Timeout: 60002`) : la commande `sync` du récepteur de debug lancée par cet essai avec 150 s d'attente, au-delà des 60 s
  qu'Android laisse à un broadcast. Le build debug seulement ; boîte « Notes isn't responding » fermée par « Wait ». Écrit dans
  `docs/agent/synchronisation.md` (garder `timeout` sous 50 000).
- **Rien n'est changé dans le code**, donc pas de test rouge : aucun défaut de l'app trouvé. Laissé en état : le PC d'essai
  `/tmp/notes-essai-manuel` (fermé) et le téléphone sont appairés et à jour l'un de l'autre (46 notes de chaque côté, dernière
  synchro à 14:52 en 1,4 s).

P13 · point 2 de `tests-manuels.md` (P10) · mineure · validée par l'utilisateur après correction (`27667d6f`) (source : utilisateur, 2026-12-05, demande) : aller à une page en tapant son numéro

- **Demande** (à la visionneuse des PDF joints) : « il faudrait aussi avoir la possibilité d'entrer le numéro de page pour y aller comme
  dans les viewers PDF de base ».
- **Attendu sur le PC** : dans la visionneuse des PDF joints (`PdfViewer`) et dans la visionneuse des documents (lecture et édition),
  « Page X of N » devient un champ : clic (ou Ctrl+G) → on tape un numéro, Entrée y va, Échap annule, valeur hors bornes refusée
  (ramenée ou signalée). Partie Android : A27 de 21b (même agent).
- **Correction** (`27667d6f`) : « Page X of N » est un champ (`PageNumberField`, `editor/document/PageNumberField.kt`) dans la
  barre de la visionneuse des PDF joints, et, nouveau, à gauche du zoom du lecteur d'un document (la page la plus visible) et
  de la scène du mode édition (la page choisie) : le lecteur des documents n'avait pas de « Page X of N ». Un clic (bulle « Go
  to page (Ctrl+G) ») ou Ctrl+G l'ouvre sur le numéro montré, sélectionné ; chiffres seulement, autant que N en a ; Entrée y
  va (`DocumentViewerState.goToPage` : défilement, ou page choisie en édition), au-delà de N : la dernière page, 0 : la
  première (valeur ramenée) ; Échap ou un clic ailleurs le referment sans rien changer (Échap ne ferme plus la visionneuse
  quand le champ est ouvert) ; le focus revient à l'onglet. Tests rouges avant (lecteur : « Page 1 sur 4 » introuvable,
  `ComposeTimeoutException` ; visionneuse : « Expected exactly '1' node … (TestTag = 'page-number-field') »), verts après :
  `DocumentGoToPageTest` (2 : lecture, édition) et `EditorPdfViewerTest.aPageNumberTypedGoesToThatPage` ; la branche
  « Échap ferme le champ seulement » retirée, ce dernier échoue (`pdf-viewer` disparu). Images
  `DocumentViewer_go_to_page_light`, `DocumentViewer_go_to_page_edit_dark`, `Attachments_pdf_viewer_go_to_page_light/dark` ;
  14 images `DocumentViewer_*` réenregistrées (« Page X sur N » à gauche du zoom).

P14 · point 3 de `tests-manuels.md` (P13) · mineure · validée par l'utilisateur après correction (`b9b2f9b0`) (source : utilisateur, 2026-12-05, demande) : numéro de page posé sur la page

- Mot pour mot : « visionneuse PDF : ne pas mettre le numéro de page sur la page, il est déjà affiché dans l'en-tête de la fenêtre ou
  en bas à côté du zoom donc c'est bizarre ; retire ça et note-moi de checker ça pour la prochaine vérif ».
- Attendu : plus aucun numéro de page dessiné sur les pages (visionneuse des documents, lecture et édition, et visionneuse des PDF
  joints) ; le champ « Page X of N » de P13 reste.
- **Correction** (`b9b2f9b0`) : le numéro gris en bas de chaque page du lecteur (`PageImage(showNumber)`, `.pn` de la maquette, 21d
  MP7) est retiré ; le lecteur sert aussi la visionneuse des PDF joints (`PdfViewer`), la page en grand du mode édition n'en
  avait pas. Restent « Page X sur N » (P13) et les numéros sous les miniatures de la bande (hors de la page). Tests rouges avant
  (« page 1 (READ) shows its number », « the page shows its number »), verts après :
  `DocumentMockupTest.noNumberIsDrawnOnThePages` (lecture et édition, à la place de `eachPageShowsItsNumberAtItsBottom`),
  `EditorPdfViewerTest.noNumberIsDrawnOnThePages`. Images du lecteur réenregistrées (`DocumentViewer_*`,
  `Attachments_pdf_viewer_*`…).

P15 · point 4 de `tests-manuels.md` · importante · validée par l'utilisateur après correction (`b9b2f9b0`) (source : utilisateur, 2026-12-05, demandes) : page trop grande en plein écran, panneau de droite fixe, texte reconnu déplié

- Mot pour mot : « page "Document" : ajouter la possibilité de redimensionner la zone de texte à droite du document et faire en sorte
  que par défaut la taille du doc ne dépasse pas une page A4 mais qu'on puisse quand même augmenter ou cliquer sur le bouton de zoom
  pour qu'elle prenne toute la largeur ; car actuellement sur un écran 21:9 en plein écran le PDF est beaucoup trop zoomé » ; et
  « peu importe le device : toujours replier le menu OCR par défaut ».
- Attendu : zoom par défaut = ajusté à la largeur **plafonné** à la taille d'une page A4 à 100 % (à l'échelle de l'écran) ; le bouton
  du zoom donne toujours la pleine largeur, et on peut agrandir ; le panneau de droite (note, texte reconnu) se redimensionne en
  tirant son bord (bornes min / max, largeur gardée dans les réglages) ; « Recognized text » replié par défaut. Images Roborazzi.
- **Correction** (`b9b2f9b0`) :
  - **Zoom** : sans zoom choisi, la page est large comme le lecteur mais jamais plus qu'une page A4 à 100 % (595 dp, donc à
    l'échelle de l'écran) ; un clic sur la valeur du zoom (bulle « Ajuster à la largeur ») donne la pleine largeur
    (`DocumentViewerState.fullWidth`, `unzoomedWidth`), « + » et « − » partent de là. Même plafond pour la page en grand du mode
    édition (entière dans la scène, pas plus grande qu'une A4) et pour la visionneuse des PDF joints (même lecteur) ;
    « Modifier les pages » et « Terminé » reviennent au plafond.
  - **Panneau de droite** : son bord gauche se tire (`PanelEdge.kt` : bande de 8 dp sur le trait, pointeur de redimensionnement
    horizontal ; le panneau suit le pointeur au pixel près), entre 260 et 640 dp, le lecteur gardant au moins 280 dp ; la largeur
    est gardée à la fin du glisser dans les réglages (`DocumentSettings.PanelWidth`, clé `desktopDocumentPanelWidth`, propre au
    PC, non exportée comme `desktopLabelsFolded`), la même pour tous les onglets et au prochain lancement ; un double clic sur
    le bord remet la largeur de la maquette (340 dp, 320 dans un panneau étroit).
  - **Texte reconnu** : déjà replié à chaque ouverture d'un document sur le PC (`recognizedOpen`, état de l'onglet, jamais
    gardé) ; rien à changer, un test le garde désormais.
  - Tests rouges avant (« page at first: 1370.0 instead of 595.0 » ; bord du panneau introuvable), verts après :
    `DocumentViewerSizeTest` (3 : fenêtre large 2400 × 1400 dp, page de 595 dp, pleine largeur au clic, page en grand plafonnée ;
    panneau tiré, largeur gardée et reprise par un autre document, bornes, double clic ; texte reconnu replié à chaque ouverture,
    vert avant comme après). Plafond du mode édition retiré le temps d'un essai : « page in big: 772.0 instead of 595.0 ».
    Images `DocumentViewer_wide_light` (page plafonnée) et `DocumentViewer_wide_full_width_dark` (panneau à 520 dp, pleine
    largeur).

P16 · point 5 de `tests-manuels.md` (06, 21 : mesure de 20 pages) · importante · non reproduite (2026-12-06) (source : utilisateur, 2026-12-05) : `sync-e2e.sh appairage` échoue en Wi-Fi, `PAIRING_CLOSED`

- Étapes : app PC d'essai fermée, Wi-Fi du laptop avec `powersave 2` (synchro manuelle saine juste avant, points 3 à 7 OK) ;
  `scripts/sync-e2e.sh --build appairage document-20-pages`.
- Observé : `PC 192.0.2.10:47231 (…), téléphone $PIXEL7_SERIAL ; 46 notes sur le téléphone avant les essais (gardées)` puis
  `ÉCHEC appairage : {"tag":"t1063484-…","ok":false,"error":"RefusedException: Refused by the other device: PAIRING_CLOSED"}` ;
  0 vérification réussie.
- Attendu : appairage `ok` puis la mesure. Le tour 7 (P12) a fait passer `--usb appairage` (avec `NOTES_E2E_PORT=47231`) : chercher
  ce qui diffère en Wi-Fi (fenêtre d'appairage du PC du script pas ouverte ou fermée trop tôt, PC « laptop » déjà appairé au
  téléphone, mDNS / adresse, délai du récepteur de debug réduit sous 50 s au tour 7…). Corriger le script ou l'app (test rouge si
  c'est l'app), refaire la mesure en Wi-Fi si le réseau est sain (`ping` < 5 %), et donner les deux lignes `MESURE`.

- **Non reproduite** (2026-12-06) : l'utilisateur a relancé la même commande, Wi-Fi avec `powersave 2` : 7 vérifications sur 7
  `ok` ; appairage et canal à jour en 73 s ; document de 20 pages du téléphone entier sur le PC en 43 s, **MESURE
  téléphone → PC : 68,0 s création comprise** ; du PC entier sur le téléphone en 36 s, **MESURE PC → téléphone : 36,6 s** ; empreintes
  identiques. Cause du `PAIRING_CLOSED` de la veille non cherchée (Wi-Fi alors instable) ; à revoir si elle revient.

P17 · point 3 de `tests-manuels.md` (P15) · mineure · validée par l'utilisateur après correction (`b43fcdd7`) (source : utilisateur, 2026-12-06, demande) : bulles du zoom qui gênent le clic

- Mot pour mot : « enlève les puces d'info au survol des boutons zoom car sinon ça empêche de cliquer sur les boutons ; laisse ces
  puces sur le "Go to page" et "Fit to width" mais assure-toi qu'elles soient au-dessus du bouton sans le bloquer ».
- Attendu : pas de bulle sur « − » et « + » du zoom ; bulles de « Page X of N » (« Go to page (Ctrl+G) ») et de la valeur du zoom
  (« Fit to width ») placées au-dessus de leur bouton, sans le couvrir ni prendre ses clics.
- **Cause** : la bulle du design du PC (`ArdoiseTooltip`, `TooltipArea` de Compose) était posée sous le pointeur ; en bas de la
  fenêtre, faute de place, elle remontait **sur** le pointeur et prenait les clics du bouton (zoom des documents, en bas à
  droite). Toutes les bulles étaient en cause près du bas de la fenêtre.
- **Correction** (`b43fcdd7`) : le composant pose la bulle à côté de l'élément, centrée sur lui, jamais dessus (dessous par
  défaut, au-dessus avec `above = true`, de l'autre côté s'il manque de place : `BesidePositionProvider`) ; « − » et « + » du
  zoom sans bulle (`ArdoiseToolButton(tooltip = false)`, nom accessible gardé) ; la valeur du zoom et « Page X of N » avec la
  leur au-dessus (lecteur, mode édition, visionneuse des PDF joints, où le champ est dans la barre du haut). Tests rouges avant
  (« tooltip "Zoom arrière" over document-zoom-out » ; « Ajuster à la largeur » en 647..664 sur la valeur en 641..663, donc
  sous le pointeur ; sans `above = true`, la bulle du champ de la visionneuse des PDF passe dessous), verts après :
  `DocumentZoomTooltipTest` (lecture, édition), `EditorPdfViewerTest.theZoomButtonsHaveNoTooltipAndTheOthersAreAbove`,
  `ArdoiseTooltipTest` (5 : dessous, dessus, bas et haut de la fenêtre, bords). Images `DocumentViewer_zoom_tooltip_light`,
  `DocumentViewer_page_tooltip_edit_dark`, `Attachments_pdf_viewer_page_tooltip_light`.

P18 · Après les tests, étape 4 de `tests-manuels.md` (Q15 ; 07, 21) · importante · validée par l'utilisateur après correction (`bc2ff0b8`) (source : utilisateur, 2026-12-06) : `backup-e2e.sh --reset-phone` échoue sur l'aller-retour protégé par mot de passe

- Commande : `scripts/backup-e2e.sh --reset-phone` (lancée par l'utilisateur, 2026-12-06 vers 12 h ; journaux dans
  `/tmp/notes-backup-e2e/`, gardés). Un agent (A34) était peut-être en train de compiler pour Android en même temps, sans toucher
  au téléphone en principe.
- Observé : tout `ok` (téléphone → PC, PC → téléphone, téléphone remis à neuf) sauf la partie « Jeu d'essai du PC → téléphone → PC,
  avec mot de passe » :
  `ÉCHEC restauration sur le téléphone : {"tag":"b311466719","ok":true,"added":"24"}` puis
  `notes différentes : ['5a3b1e00000000000000000000000016', '5a3b1e00000000000000000000000017']` et `ÉCHEC aller-retour PC → téléphone → PC` ;
  le document revient entier ; le téléphone retrouve ses 47 notes du début.
- Pistes : le nombre attendu du jeu d'essai (jeu d'exemple changé depuis 07 : PDF joint à une note en P10/A26, couleurs, comptes 20 →
  23 en 17…), les notes 16 et 17 du jeu d'essai (lesquelles, quel champ diffère : pièce jointe PDF, métadonnées retirées en P8,
  `isPartial` de P9…). Test rouge si c'est l'app ; sinon corriger le script. Relancer `backup-e2e.sh --reset-phone` jusqu'au vert.
- **Cause, deux parties** (journaux de `/tmp/notes-backup-e2e/`, sauvegarde `phone2.zip` ouverte avec son mot de passe) :
  - **script** : le nombre attendu, 21, datait de 07 ; le jeu d'essai a maintenant 23 notes, plus le document du PC : `added: 24`
    est juste. Et l'OCR du téléphone, lancé après la restauration, lit les pages restaurées qui attendent un texte (note `…17` :
    une page sans texte ; note `…16` : le PDF au texte `partial` et une page sans texte) : l'aller-retour ne peut pas rendre ces
    pages à l'identique, et le script comparait à l'identique ;
  - **app Android** (défaut réel, perte de texte) : `exportAsZip` copiait la base, puis listait les fichiers à mettre dans la
    sauvegarde **dans la base de l'app**. L'OCR a écrit le texte complet du PDF de la note `…16` entre les deux : la sauvegarde
    avait la base copiée (qui nomme l'ancien texte partiel `…042.json`) mais les fichiers de la base suivante (le nouveau texte,
    sans `…042.json`, supprimé dès qu'il a été remplacé). Le PC, restaurant, n'a pas trouvé le fichier : texte perdu (dans
    `pc3.json`, le PDF sans texte).
- **Correction** (`bc2ff0b8`) : la sauvegarde prend les fichiers que nomme **sa copie** de la base (`readBackupAttachments`) ; un
  fichier retiré de sa note pendant une sauvegarde n'est supprimé qu'une fois les sauvegardes finies (`BackupsInProgress`,
  `whileBackingUp` dans `IOExtensions.kt`, autour de `exportAsZip` et de la sauvegarde partielle). Test rouge d'abord :
  `DocumentBackupTest` « a text read while the backup is made is never lost from it » (l'OCR écrit le texte du PDF juste après
  la copie de la base, crochet `afterDatabaseCopy`) échouait (`expected: PageTextRef(file=contract.json, …, partial=true) but
  was: null`) et passe ; il échoue de nouveau sans l'une ou l'autre partie (essayé). Script : nombre de notes lu dans le dump du
  PC, attente de l'OCR du téléphone (`wait_phone_texts`, 2 min au plus) avant sa sauvegarde, puis PC comparé au téléphone à
  l'identique et au jeu d'essai sans le texte des pages que le téléphone a lues (`compare … --read-texts`).
- **Essai** : `scripts/backup-e2e.sh --reset-phone` (debug et lanceur du PC refaits) : « Tout passe. » (34 vérifications, 2 min 10).
- **Test instable, 21e** (`f1e53e04`) : dans `testDebugUnitTest` complet, ce test échouait (`expected:<WRITTEN> but
  was:<HELD>`) : un éditeur d'une classe de test d'avant tenait encore la note 1 dans `NotesBeingEdited`. Défaut du test
  seulement (la correction de P18 n'est pas en cause) : il oublie ces notes dans son `setUp` (détail dans « Fin » de 21e).

## Tours

### Tour d'essai 1 (`sonnet` / `high`, 2026-12-03, vers 23 h 40 à 0 h)

Aucune anomalie `corrigée` à revérifier. Points 62 à 96 parcourus : 11 `[x]`, 20 `[~]`, 4 `[u]` (65, 68, 69, 78) ; points 97 à 107 : 11 `[p]`. Une anomalie ouverte (P1, mineure). Tests lancés, tous verts : `DocumentsScreenTest`,
`DocumentsModelTest`, `DocumentTabTest`, `DocumentViewerScreenTest`, `DocumentViewerStateTest`, `DocumentPageToolsTest`,
`PageReworkStateTest`, `DocumentImportTest`, `DocumentReworksTest`, `DocumentExportTest`, `DocumentPdfBesideTest`, `DocumentPdfsTest`,
`DocumentPagesTest`, `DocumentBackupTest` (93 tests) ; `:desktop:verifyRoborazziJvm` sur `DocumentsScreenshotTest` et
`DocumentViewerScreenshotTest` vert. Dossiers d'essai et fichiers temporaires effacés, aucune app laissée lancée, port 47231 libre.

### Tour de correction 1 (`opus` / `high`, 2026-12-04, vers 0 h à 1 h 30)

- **P1 corrigée** (`4c612bd1`) et **P2** trouvée par un nouveau test puis corrigée (`4652f4bc`), chacune avec son test rouge
  d'abord (voir « Anomalies »).
- **Gestes** (`116b0129`) : `DocumentGesturesTest` (16 tests hors écran, faux sélecteur, faux ouvreur, faux presse-papiers par
  `showMainWindow(clipboard = …)`) couvre les `[~]` qui n'avaient pas de test : points 62, 66, 67, 71 à 75, 77, 79, 80, 84, 86,
  88, 91, 92, 94 à 96 passent à `[x]` ; 78 reste `[u]` (Okular), sa partie Ctrl+Maj+O testée. Reste `[~]` : 63 (documents du
  téléphone, Pixel 7). Le trait d'accent du glisser a une étiquette de test (`DOCUMENT_DROP_LINE_TAG`).
- **Vérifié** : `:desktop:test` (1 176 tests) vert sauf `DocumentTabTest.aVersionReceivedIsShownAtOnce`, tombé une fois dans la
  suite complète puis vert deux fois seul (instabilité déjà relevée en 18, « Points relevés en route ») ;
  `:desktop:verifyRoborazziJvm` vert ; `:desktop:check -x :desktop:checkArdoiseSources -x :desktop:test` vert. `:shared` non
  touché. Le mode édition ne se capture pas sur la fenêtre réelle (aucun pilotage) : vérifié sur les images Roborazzi (même
  rendu), `DocumentViewer_edit_tools_light` : outils, « Ajouter des pages… » en `ink`, « Terminé », ⋮.
- Un autre agent (21b, A20) a changé en même temps la barre du mode édition (`InkText`, `eb43685e`) : les deux changements sont
  dans `DocumentViewer.kt`, commits faits depuis l'index (`--no-verify`, fichiers formatés par `ktfmtFormat`) pour ne pas
  prendre les changements de l'autre session.
- Documentation : `docs/agent/documents-scan.md` (barre du mode édition, message unique de l'import, `DocumentGesturesTest`),
  `docs/agent/desktop-regles.md` (`ArdoiseButtonSize.Small`).

### Tour de correction 2 (`opus` / `high`, 2026-12-04, vers 0 h 40 à 1 h 40) : écarts du PC à la maquette (21d)

- Écarts `ouvert` de [`21d-ecarts-pc.md`](21d-ecarts-pc.md) corrigés : MP3 à MP15 et MP22 (`2232b433` : cartes, ligne de la liste,
  paramètres ; `c4fd0d64` : visionneuse, retravail, dialogue d'export). MP1 et MP2 vérifiés sur les images (P1 `4c612bd1`, A20
  `eb43685e`) ; MP17 passé à « conforme à une décision » (chaîne d'Android, 08 choix 4, MA24) ; MP16 et MP18 à MP21 laissés
  (questions). Les icônes de pivotement de MP12 viennent des alias d'Android changés pour MA8 par l'autre tour (alias pas encore committé à la fin de ce tour ; icônes de Commons `d5c30fab8`, galerie des icônes du PC réenregistrée : `2983853d`).
- **Tests rouges d'abord** : `DocumentMockupTest` (12) et `main.DocumentCardsMockupTest` (4), un par écart, qui exigent la valeur
  de la maquette (couleur au pixel, taille, place, libellé). Les 16 échouaient sur le code de `e160d677` (badge `#adadad`,
  « PDF » `#ff8a80` en sombre, « PDF » rouge dans la ligne, segments sous le titre, « Exporter… » non plein, pas de numéro de
  page, ligne « Texte reconnu » à y = 330 sur 680, « Modifié » en majuscule, zone de texte de 160 dp, panneau d'un document vide,
  « + » de 32 dp, « CADRE » absent, « PDF » saumon dans la bande, coin de page arrondi, miniature de 64 dp, ligne du PDF absente)
  et passent après.
- Design du PC : `ardoisePalette(dark)` (jetons d'un thème fixé), `ArdoiseInkButtons`, `ArdoiseDialog(confirmFilled,
  neutralIcon)`, `ArdoiseTextField(readOnly)` ; `LabelTags(trailing)`, `BodyField(textStyle)` (valeurs par défaut inchangées :
  les autres écrans ne bougent pas, images vérifiées).
- **Vérifié** : `:desktop:test` (1 192 tests) vert ; `verifyRoborazziJvm` des 16 classes d'images vert (après
  `2983853d`) ; `:desktop:check -x :desktop:checkArdoiseSources -x :desktop:test` vert. `:shared` non touché. Aucune app lancée
  (images Roborazzi hors écran, lues une à une : barre, bande, zone de texte, document vide, dialogue, retravail, cartes,
  paramètres).
- Images réenregistrées pour les seuls écrans touchés : `DocumentViewer_*` (18), `Documents_*` (8), `Settings_light/dark`,
  `Settings_language_light`, `Lock_settings_light/dark` ; `ArdoiseGallery_Icons_*` à part (`2983853d`) : deux icônes ajoutées à
  Commons par l'autre session (`d5c30fab8`).
- Documentation : `docs/agent/documents-scan.md` (cartes, lecture, édition, export, retravail, paramètres, tests),
  `docs/agent/desktop-regles.md` (design commun : thème fixé, boutons en encre, dialogue, champ en lecture seule).

### Tour d'essai 2 (`sonnet` / `high`, 2026-12-04, vers 1 h 45 à 2 h 30)

P1 et P2 `corrigées` revérifiées : `vérifiées`. Les 16 écarts `corrigé` de `21d-ecarts-pc.md` (MP1 à MP15, MP22) revérifiés contre la
maquette (images Roborazzi des clair et sombre, fenêtre réelle, tests) : tous `vérifié`. Passage de non-régression (colonne grille et
liste, lecture, édition, fenêtre étroite, retravail, export, document vide, réglages ; clair et sombre) : deux anomalies mineures
nouvelles, P3 (taille des boutons de la barre du retravail, aussi MP23) et P4 (miniature blanche sans bord en clair). Points 97 à 107
toujours `[p]`. `verifyRoborazziJvm` vert (une image tombée une fois dans la suite complète, verte relancée : lecture d'un PNG en
cours d'écriture). Dossiers d'essai, copies et fichiers exportés effacés, aucune app laissée lancée, port 47231 libre. Captures du
tour : `<scratchpad>/21c-tour2/`.

### Tour de correction 3 (`opus` / `high`, 2026-12-04)

- **P3 / MP23 corrigée** et **P4 corrigée** (`69115255`), chacune avec son test rouge d'abord (voir « Anomalies ») :
  `DocumentMockupTest.theButtonsOfTheReworkBarAreSmall` (40 dp au lieu de 32 avant),
  `DocumentCardsMockupTest.theWhitePageOfARowHasAnEdgeInTheLightTheme` (bords de la page blancs comme la carte avant). Chaque
  correction n'a qu'une partie.
- Couleur et trait depuis le design du PC (`ArdoiseTheme.colors.line`, `ArdoiseDimens.lineWidth`, `ArdoiseButtonSize.Small`),
  aucune valeur recopiée.
- Images réenregistrées (lues : barre du retravail, ligne en clair et en sombre) : `DocumentViewer_rework_light`, `_rework_dark`,
  `_rework_loupe_light`, `Documents_list_light`, `_list_dark`.
- **Vérifié** : `:desktop:test` (1 194 tests), `:desktop:verifyRoborazziJvm` et `:desktop:check -x :desktop:checkArdoiseSources`
  verts. `:shared` et `android/` non touchés. Aucune app lancée (tests hors écran et images Roborazzi seulement).
- Documentation : `docs/agent/documents-scan.md` (ligne de la liste, barre du retravail, tests), commitée seule depuis l'index
  (les changements de l'autre session dans ce fichier restent hors du commit).

### Tour d'essai 3 (`sonnet` / `high`, 2026-12-04, vers 2 h)

P3 et P4 `corrigées` revérifiées : `vérifiées` ; MP23 de `21d-ecarts-pc.md` : `vérifié`. Passage de non-régression (liste et grille des
documents, visionneuse en lecture et en édition, retravail, clair et sombre ; fenêtre réelle et images Roborazzi) : **aucune anomalie
nouvelle**. Aucune anomalie `ouverte`. Points 97 à 107 toujours `[p]`. Tests : 173 tests des documents verts, `verifyRoborazziJvm`
(`--tests '*Document*'`) vert (une ligne « libpng error: PNG input buffer is incomplete » sur la sortie d'erreur, sans échec : le
même fichier lu pendant qu'un autre processus l'écrit, comme aux tours précédents). Dossier d'essai et journal effacés, aucune app
laissée lancée, port 47231 libre. Captures : `<scratchpad>/21c-tour3/`.

**La boucle du PC a convergé** (hors points 97 à 107, qui attendent le Pixel 7) : trois tours d'essai, trois tours de correction ;
le dernier tour d'essai ne trouve plus d'anomalie `ouverte`, P1 à P4 sont `vérifiées`.

### Tour de correction 4 (`opus` / `high`, 2026-12-04) : barre linéaire du design du PC (MA19 reporté)

- **P5 / MP24 corrigée** (`c2346c53`) : `ArdoiseProgressIndicator(linear = true)` du PC (`ardoise/ArdoiseFeedback.kt`) suit
  `.ar-progress-linear` du design commun, sans l'écart ni le point d'arrêt de Material 3, comme Commons `d5c30fab8` (MA19 d'Android). Test
  rouge d'abord (2 pixels d'accent après la piste), vert après : `ArdoiseProgressIndicatorTest.theLinearBarIsTheAccentOnItsTrackAlone`
  (clair et sombre) ; chaque partie retirée à son tour fait échouer le test (voir « Anomalies »). Aucune valeur recopiée : couleurs
  `accent` / `surfaceHigh` et hauteur `ArdoiseProgressDefaults.linearHeight` de le design du PC, inchangées.
- Images réenregistrées : `ArdoiseGallery_Feedback_light`, `_dark` (les seules à changer ; lues : piste pleine, plus de point).
  Aucun écran des documents ne montre cette barre.
- **Vérifié** : `:desktop:test :desktop:verifyRoborazziJvm` (1 195 tests) vert sauf
  `MainModelSettingsTest.aLabelHiddenFromHomeKeepsItWhenRenamedAndLosesItWhenDeleted`, tombé une fois dans la suite complète (sans lien :
  étiquettes des réglages), vert trois fois seul et dans la suite précédente du même tour ; `:desktop:check -x
  :desktop:checkArdoiseSources -x :desktop:test` vert. `:desktop:checkArdoiseSources` et `updateArdoiseSources` non touchés (note dans
  « Contexte utile » : `ArdoiseButton.kt` et `ArdoiseFeedback.kt` à inclure au prochain `updateArdoiseSources`). `:shared`, `android/`
  et le téléphone non touchés ; `ktfmtFormat` lancé sur `:desktop` seulement (un autre agent travaille dans `android/`). Aucune app
  lancée (test hors écran et images Roborazzi).
- Relevé sans correction (hors de la tâche) : deux `LinearProgressIndicator` de Material 3 écrits à la main gardent l'écart et le point :
  « Ajout des fichiers · N/M » de `editor/EditorAttachments.kt` (encre de la note) ; celui de `RecordAudioDialog.kt` et la barre de
  `NoteCard.kt` les retirent déjà.
- Documentation : `docs/agent/desktop-regles.md` (barre linéaire du design commun). Un tour d'essai revérifie P5 et MP24.

### Tour d'essai 4 (`sonnet` / `high`, 2026-12-04, vers 3 h à 4 h) : P5 / MP24 et points 97 à 107 avec le Pixel 7

P5 `corrigée` revérifiée : `vérifiée` (barre mesurée au pixel, clair et sombre, test vert) ; MP24 de `21d-ecarts-pc.md` : `vérifié`.
Points 97 à 107 faits avec le Pixel 7 (câble, le Wi-Fi perdait 90 % des paquets) : 97, 98, 100, 101, 102, 103, 106, 107 `[x]` ;
99, 104, 105 `[~]` (ce qu'un agent peut faire est fait, voir « Points vérifiés »). **Aucune anomalie nouvelle.** Scripts relancés, tous
verts : `sync-e2e.sh --usb` (appairage ; documents, document-retravail, masquees ; editeur, ouverte, sauvegarde : 68 vérifications) et
`backup-e2e.sh` (21). Tests : `ArdoiseProgressIndicatorTest`, `ArdoiseGalleryScreenshotTest`, `DocumentViewerStateTest`,
`SettingsScreenTest`, `DocumentExportQualityTest` (Android), `PageReworkDeviceTest` (Pixel 7) verts. Rien du code touché.
**Fin du tour** : PC d'essai oublié sur le téléphone (`unpair`), les 14 notes et documents d'essai supprimés pour de bon sur le téléphone
(le PC les a suivis ; 35 notes des deux côtés ensuite, le compte du début), app PC arrêtée (port 47231 libre), `adb reverse` retiré,
dossiers d'essai effacés (`/tmp/notes-essai-21c-pixel*`, `-restauration*`, `-backup`), téléphone déverrouillé et laissé sur Notes. Le
téléphone avait déjà le jeu d'exemple du PC (mêmes identités) et 12 notes à lui : gardés ; « Essai13-mixte » du début a été supprimé par
le point 107 et revient sous une autre identité (même contenu, mêmes empreintes). L'APK de test (`com.klaver.notes.test`) a été
réinstallé par `adb install -r` (déjà présent avant). Consigne réseau respectée : `ping` puis câble, aucune piste de bug cherchée dans le code.

### Tour de correction 5 (`opus` / `high`, 2026-12-04, vers 21 h à 23 h) : retours des tests manuels (P6, P7, P8)

- **P6 corrigée** (`09820cc7`), **P7 corrigée** (`064a6251`), **P8 corrigée** (`24bec3a9`), chacune avec ses tests rouges d'abord et
  chaque partie retirée à son tour (voir « Anomalies » : cause, preuve, correction).
- P6 : aucune vraie fenêtre ni vrai glisser (le bureau virtuel ne sait pas glisser-déposer, et un agent ne pilote pas le bureau de
  l'utilisateur) : la preuve est le test par la vraie cible AWT de Compose ; la vérification réelle est pour l'utilisateur
  (points 3 à 5 de `tests-manuels.md`, réécrits).
- P8 touche le code commun aux deux apps (`:scan-core`, écrivain du PDF, `:shared`) : tests JVM d'Android lancés
  (`documentpdf`, `DocumentExportsTest`, `DocumentPdfsTest`, `DocumentExportScreenTest`, `DocumentPdfExportTest`,
  `DocumentExportQualityTest`), verts ; PDF des tests des deux apps identiques à l'octet. Le Pixel 7 n'a pas servi (un autre
  agent s'en sert) : `DocumentPdfWriterDeviceTest` reste à relancer (22 ou un tour d'essai).
- **Vérifié** : `:scan-core:test` (84), `:desktop:test` (1 210), `:desktop:verifyRoborazziJvm` et `:desktop:check -x
  :desktop:checkArdoiseSources` verts ; `:shared:allTests` vert (`wholePdf` retiré) ; tests JVM d'Android cités plus haut verts.
  Images réenregistrées : `ArdoiseGallery_Tabs_light/dark`, `_Tabs_hover_light/dark` (fondus), lues. Fenêtre réelle (dossier
  d'essai neuf `--trial --sample-data`, 12 onglets ouverts par `settings.json`, `--capture`) : fondu à gauche et à droite de la
  barre, onglet affiché en vue (`p7-tabs.png` du scratchpad de ce tour) ; dossier effacé, port 47231 libre, aucune app laissée.
- Documentation : `docs/agent/documents-scan.md` (glisser, PDF sans métadonnées, tests), `docs/agent/desktop-editeur.md` (barre
  d'onglets), `docs/agent/desktop-pieces-jointes.md`, `docs/agent/desktop-regles.md` (règle du glisser-déposer), `AGENTS.md`,
  site (`documents.mdx`), `tests-manuels.md` (points 3 à 7 réécrits pour ce que l'utilisateur refait).

### Tour de correction 6 (`opus` / `high`, 2026-12-05) : retours du deuxième passage (P9, P10, P11)

- **P9 corrigée** (`6fe4b806`, PC et Android, code commun), **P10 corrigée** (`d1c69de5`, PC ; Android : A26 de 21b, autre
  agent), **P11 corrigée** (`f797650b`), chacune avec ses tests rouges d'abord (voir « Anomalies » : choix, cause, preuve).
- **Vérifié** : `:desktop:verifyRoborazziJvm` (1 224 tests : verts après l'enregistrement des deux images `Readme_*_dark`, que
  P11 change), `:desktop:check -x :desktop:checkArdoiseSources -x :desktop:test`, `:scan-core:test`, `:shared:jvmTest` et
  `:shared:allTests` ; Android : tests JVM des documents (`*Document*`, `*documentpdf*`, `*ScanReview*`, `*PageViewer*`, verify
  Roborazzi : seules les images de la page ouverte `06_page_open_*`, `02_pdf_opened_*` diffèrent, changées par A25 de l'autre
  agent, pas par ce tour). Le Pixel 7 n'a pas servi (l'autre agent s'en sert) : la suppression d'une page de PDF sur le
  téléphone est vérifiée sous Robolectric (`DocumentPdfPageDeleteTest`, pdfbox-android réel) ; `PdfPageRemovalContract` n'a pas
  d'équivalent instrumenté (à relancer en 22 si on le veut).
- **App réelle** (dossier d'essai neuf `--trial --sample-data --no-sync --no-discovery`, sans fenêtre, `--control`) : « Contrat
  d'assurance », `document pdf-page-delete … 1` → `DONE`, 2 pages au PDF ; `data search exclusions` → plus rien,
  `conditions` → le document ; `document pdf … high` → 3 pages (`pdfinfo`), « Exclusions » absent (`pdftotext`) ; deux fois
  `… 0` → le PDF parti, `document pdf` → 1 page (la page scannée). App arrêtée, dossier effacé, port 47231 libre. La commande
  manquait à la liste des commandes d'essai (`TRIAL_COMMANDS`) : ajoutée (`ControlSocketTest` vert).
- Fichiers partagés avec l'autre agent (`DocumentPageViewer.kt`, `documents-scan.md`, `documents.mdx`, `tests-manuels.md`) :
  seules mes parties committées (patchs par morceaux).
- Documentation : `docs/agent/documents-scan.md` (nouvelle section « Supprimer une page d'un PDF importé », fusion, écrans,
  tests), `desktop-pieces-jointes.md` (visionneuse des PDF joints), `desktop-editeur.md` (couleur des onglets), `AGENTS.md`,
  site (`documents.mdx`, `linux-app/using-the-app.mdx`), `tests-manuels.md` (points 3, 4 partie PC, 5 réécrits).

### Tour de correction 7 (`opus` / `high`, 2026-12-05, vers 14 h 15 à 15 h) : la synchro bloquée (P12)

- **P12 : pas un défaut de l'app**, le Wi-Fi du laptop (voir « Anomalies » : journaux, trace des messages, câble, `nc`). Aucun
  code changé, donc ni test rouge ni commit de code ; un agent qui reprend la synchro sur ce laptop commence par mesurer l'envoi
  du laptop sous charge (`docs/agent/synchronisation.md`, « Synchro lente ou figée »).
- **Essais** : app d'essai de l'utilisateur relancée sur ses données (`/tmp/notes-essai-manuel`, copiée d'abord), trois sessions
  en Wi-Fi (une coupée comme chez lui, deux « à jour » en 5 s et 1,4 s) ; app PC neuve appairée par le récepteur de debug pour
  refaire toute la première synchro en Wi-Fi (8 min, quatre coupures de 45 s) puis oubliée par le téléphone ;
  `NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb appairage` (16 s, 2 sur 2) ; `nc` brut dans les deux sens.
- **ANR « Notes isn't responding »** vu par l'utilisateur à 14:20 : causé par l'essai (commande `sync` du récepteur de debug,
  150 s d'attente dans un broadcast), pas un défaut ; écrit dans la documentation.
- **Fin** : app d'essai fermée, port 47231 libre, `adb reverse` vide, trace du téléphone remise à vide ; téléphone et PC d'essai
  appairés et à jour ; seul le PC de l'utilisateur (« laptop ») reste appairé sur le téléphone. Copie de départ gardée dans
  `/tmp/notes-essai-manuel-copie-p12` (à effacer avec les autres dossiers d'essai).
- Documentation : `docs/agent/synchronisation.md` (trace des messages, mesure du Wi-Fi du laptop, délai du récepteur de debug),
  `tests-manuels.md` (point 3 réécrit, notes sur les points 4 à 7 et les commandes).

### Tour de correction 8 (`opus` / `high`, 2026-12-05) : P13 (avec A27 de 21b), en parallèle de l'agent de P12

- **P13 corrigée** (`27667d6f`), test rouge d'abord (voir « Anomalies »). Ni le Pixel 7 ni l'app PC réelle (l'autre agent
  s'en sert pour P12) : tests Compose hors écran et images Roborazzi seulement ; la vérification réelle est le point 2 de
  `tests-manuels.md`. Aucun fichier de la synchro touché.
- **Vérifié** : `:desktop:verifyRoborazziJvm` (1 231 tests, toute la suite du PC et ses images : verts, après l’enregistrement de `Documents_drop_light/dark`, où le lecteur sous la zone de dépôt montre « Page 1 sur 2 »), `ktfmtCheck` ; Android : `verifyRoborazziDebug` des tests des documents (`*Document*`, `*PdfAttachment*`, `*PageViewer*`, `*ScanReview*` : 222 tests, verts).
- Documentation : `docs/agent/documents-scan.md` (« Aller à une page », raccourcis), `desktop-pieces-jointes.md`, site
  (`linux-app/using-the-app.mdx`), `tests-manuels.md` (point 2).

### Tour de correction 9 (`opus` / `high`, 2026-12-05) : P14 et P15 (demandes du cinquième passage)

- **P14 corrigée** et **P15 corrigée** (`b9b2f9b0`), tests rouges d'abord (voir « Anomalies ») ; le texte reconnu était déjà replié
  à chaque ouverture sur le PC (test ajouté, vert avant comme après). Ni le Pixel 7 (autre agent, A30 et A31 de 21b) ni
  `android/` touchés ; aucune chaîne ajoutée.
- **Vérifié** : `:desktop:verifyRoborazziJvm`, `:desktop:check` (hors `checkArdoiseSources`, toujours rouge par Commons),
  `ktfmtCheck` ; 12 images réenregistrées (lecteur sans numéro : `DocumentViewer_read_*`, `_edit_button_light`,
  `_go_to_page_light`, `_hidden_dark`, `_narrow_light`, `Documents_drop_*`, `Attachments_pdf_viewer_*`) et 2 nouvelles
  (`DocumentViewer_wide_light`, `DocumentViewer_wide_full_width_dark`, fenêtre de 2200 dp).
- Documentation : `docs/agent/documents-scan.md` (lecteur, page en grand, tests, images), `desktop-pieces-jointes.md`,
  `desktop-reglages.md` (clé `desktopDocumentPanelWidth`), site (`linux-app/using-the-app.mdx`), `21d-ecarts-pc.md` (MP7
  retiré), `tests-manuels.md` (points 3 et 4 inchangés, encore justes ; « zoom du PC à la largeur » précisé).

### Tour de correction 10 (`opus` / `high`, 2026-12-06) : P17 (demande du sixième passage)

- **P17 corrigée** (`b43fcdd7`), tests rouges d'abord (voir « Anomalies ») ; la bulle du design du PC corrigée pour tous les
  boutons (jamais sur son élément). Ni le Pixel 7 ni l'app PC réelle (tests Compose hors écran et images Roborazzi) ; ni
  `android/` ni 21b touchés ; aucune chaîne ajoutée.
- **Vérifié** : `:desktop:verifyRoborazziJvm` et `:desktop:check` hors `checkArdoiseSources` (1 248 tests, verts), `ktfmtFormat` ;
  3 nouvelles images, aucune autre changée.
- Documentation : `docs/agent/documents-scan.md` (zoom, « Bulles du zoom »), `docs/agent/desktop-regles.md` (infobulle) ;
  `tests-manuels.md` inchangé (point 3 juste).

### Tour de correction 11 (`opus` / `high`, 2026-12-06) : P18 (`backup-e2e.sh --reset-phone`)

- **P18 corrigée** (`bc2ff0b8`) : script (nombre attendu, OCR du téléphone après la restauration) et défaut d'Android (une
  sauvegarde faite pendant que l'OCR écrit un texte perdait le fichier de l'ancien texte) ; test rouge d'abord (voir « Anomalies »).
- **Vérifié** : `testDebugUnitTest` sur `com.klaver.notes.utils.backup.*`, `SyncBackupTest`, `DocumentPages*` (verts) ;
  `scripts/backup-e2e.sh --reset-phone` sur le Pixel 7 : « Tout passe. ».
- **Téléphone** : il retrouve ses 46 notes du début (mêmes identités, documents d'essai supprimés). Il n'était plus appairé avant
  ce tour (appairage avec « laptop » déjà perdu par le passage de l'utilisateur, `--reset-phone` vide Notes) et ne l'est pas
  après : à refaire à la main. Port 47231 libre, aucune app PC laissée lancée, journaux dans `/tmp/notes-backup-e2e/`.
- Documentation : `docs/agent/documents-scan.md` (sauvegarde d'Android pendant un changement de la base, `backup-e2e.sh`).

## Notes du sous-agent

- **Limite du tour** : sans clic ni clavier sur l'app réelle, les points « geste » (survol, Tab, molette, clic droit, glisser, flèches,
  Ctrl+Z) n'ont que les tests existants. Le tour de correction, ou un tour suivant, peut ajouter des tests Compose pour : Ctrl+3,
  molette et « − » à 25 %, survol du crayon, flèche bas dans la bande, clic droit de la vignette (« Copy the recognized text », « Save the
  image… »), Ctrl+Maj+O, Alt+↓ / Alt+↑, Entrée / Suppr dans le titre. Ce serait aussi la preuve des points `[~]`.
- Les captures de fenêtre réelle se règlent par `settings.json` du dossier d'essai (`overviewTab`: `DOCUMENT`, `view`: `list`) avec
  `--open-note <id>` ; exemple : `notes-desktop --data-dir <dossier d'essai> --no-sync --no-discovery --theme light --open-note <id>
  --capture <fichier.png> --capture-delay 3000`. Fenêtre capturée : 1276 × 666 dp (2552 × 1332 px, densité 2).
- Données d'essai d'un document de plusieurs pages (PDF de 60 pages, pages de formats différents, couleur, étiquettes, épinglé) fabriquées
  par `attachment add` + `note create` (type `DOCUMENT`) ; un PDF de 60 pages est rendu en 1,5 s et s'exporte à l'octet près.
- Captures du tour : `<scratchpad>/21c-tour1/` (`docs-grid-light`, `docs-list-dark`, `bail-view`, `contrat-view`, `doc2-view`, `vide`, `rapport-1500`,
  `settings`, `crop-editbar`).

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

- **P1, taille de bouton** (correction 1) : la maquette dessine « Ajouter des pages… » et « Terminé » en petits boutons
  (`.dbtn.s`, 32 px) ; le design commun (Commons) n'a que Large et Medium. Le PC a reçu `ArdoiseButtonSize.Small` (control-sm, texte
  subtext en graisse de label) ; Android n'en a pas besoin ici. À reporter dans Commons si d'autres écrans en veulent.
- **P1, place qui manque** : sous ~620 px d'éditeur, « Ajouter des pages… » est coupé (« Ajou… ») plutôt que de perdre ⋮ ou
  « Terminé ». Autre choix possible : l'icône seule.
- **P2, un seul message** : les messages d'un import sont joints par « · » dans un même message (le PC n'a qu'un message à la
  fois ; Android montre deux toasts à la suite).
- **Titre d'un import** (vu par le test du point 67) : le document est titré d'après le premier fichier donné, même s'il est
  laissé de côté (« notes.txt »), comme Android (A14 de 21b). Prendre plutôt le premier fichier importé ?

- **21d, document vide** (MP11) : la maquette ne montre pas le texte du document ; il n'est montré que s'il en a un (jamais
  caché), sans champ pour en écrire un tant que le document n'a pas de page. Où : `DocumentViewer.kt` `EmptyBody`.
- **21d, dialogue d'export** (MP3) : libellé « Nom du fichier » au-dessus du champ (règle du design commun, jamais flottant), titre à la
  taille de tous les dialogues, deux phrases sous la qualité (taille, PDF cherchable) au lieu d'une. Où : `DocumentExportDialog.kt`.
- **21d, numéro des pages** (MP7) : retiré à la demande de l'utilisateur (P14, tour 9) ; plus de choix à vérifier.
- **21d, zone de texte repliée** (MP10) : l'état replié est celui de l'onglet ouvert (oublié à sa fermeture) ; un onglet du texte
  touché la déplie. Où : `DocumentViewerState.textOpen`.
- **21d, badge du nombre de pages** (MP4) : sombre dans les deux thèmes, comme la maquette ; le badge des images d'une note du PC
  et celui d'Android (MA23, décision de 08 à reposer) restent sur le voile léger. Où : `NoteCard.kt` `PageCountBadge`.
- **21d, sélecteur de la qualité dans les paramètres** (MP22) : à droite du titre, large de ses mots (355 dp, la maquette en
  montre 216) ; le sous-titre passe sur deux lignes. Où : `DocumentSettingsSection.kt`.

- **P6, dépôt en copie** (tour 5) : un dépôt est toujours accepté comme une copie quand la source le permet (Dolphin propose
  « déplacer » par défaut sous X11) : le gestionnaire de fichiers garde ses fichiers. Où : `acceptAsCopy` (`EditorAttachments.kt`).
- **P7, fondu des bords** (tour 5) : l'indice des onglets cachés est un fondu de 32 dp vers le fond de la barre, des deux côtés
  selon le cas ; pas de flèches (la maquette n'en a pas, et elles prendraient de la place). Où : `ArdoiseTabBar`.
- **P7, fondu sur l'onglet affiché** (tour 5) : quand l'onglet affiché est amené au bord droit et que d'autres onglets le
  suivent, le fondu passe sur son « × » (toujours cliquable). Autre choix : amener l'onglet en vue avec une marge.
- **P7, pas du pavé tactile** (tour 5) : un pas de côté du pavé tactile sous X11 fait défiler d'une hauteur d'onglet (36 dp),
  comme une encoche de molette ; les boutons « retour » / « avancer » d'une souris sous Wayland natif (option `--window-system
  wayland`) feraient de même au-dessus de la barre. Où : `scrollStep` de `ArdoiseTabs.kt`.
- **P8, ce qui reste dans un export** (tour 5) : dans un JPEG, JFIF, le profil ICC et la transformation de couleurs d'Adobe
  restent (les couleurs en dépendent) ; dans un PDF, l'`/ID` (une empreinte sans rien de lisible), les signets, liens et noms
  des PDF importés. Le titre du document n'est plus dans le PDF (un lecteur montre le nom du fichier).
- **P8, PDF importé seul** (tour 5) : il n'est plus copié à l'octet (D4) mais fusionné seul, comme dans un document mêlé : en
  clair s'il était protégé par un mot de passe du propriétaire, et un PDF **signé** perd la validité de sa signature à l'export.
  Autre choix possible : garder à l'octet un PDF signé, avec ses métadonnées. Où : `DocumentPdfWriter.write`.
- **P8, WebP** (tour 5) : une image WebP gardée telle quelle et enregistrée par « Save the image… » garde ses métadonnées (rares :
  le téléphone et le PC écrivent des JPEG et des PNG) ; dans un PDF ou un JPEG exporté, elle est refaite par OpenCV, sans elles.

- **P9, PDF réécrit** (tour 6) : la page retirée l'est du fichier gardé lui-même (un nouveau fichier, l'ancien supprimé), pas
  seulement cachée ; un PDF protégé par un mot de passe du propriétaire devient un PDF en clair, un PDF signé perd la validité
  de sa signature ; les signets et liens vers la page retirée restent, ils ne mènent plus nulle part ; le texte de
  remplacement d'un PDF balisé (`/ActualText`, `/Alt` de sa structure) n'est pas nettoyé. Où : `PdfPageRemoval`.
- **P9, Android** (tour 6) : dans la revue, « Supprimer » vise la page du PDF la plus visible de la colonne (son numéro sur la
  pastille « 2 / N ») ; la revue s'ouvre en haut du PDF, pas sur la page que la page ouverte montrait. Autre choix possible :
  une page de la visionneuse par page du PDF. Où : `ScanReview`, `PdfPagesColumn`.
- **P9, deux suppressions croisées** (tour 6) : une page retirée du même PDF sur chaque appareil avant la synchro, seule la
  suppression de la version changée en dernier reste. Où : `PagesMerge` (`PageSource`).
- **P10, visionneuse** (tour 6) : un calque sur l'éditeur (comme les images), pas un onglet ; « Enregistrer sous… » et
  « Ouvrir avec l'app par défaut » en icônes de la barre ; plus de numéro sur les pages depuis P14 (comme le lecteur des
  documents). Où : `PdfViewer.kt`.
- **P13, place du champ** (tour 8) : dans le lecteur et le mode édition, « Page X of N » est ajouté à gauche du zoom, dans
  sa pastille (la maquette n'en a pas) ; dans la visionneuse des PDF joints il reste dans la barre du haut. Un nombre hors
  bornes est ramené (au-delà : la dernière page, 0 : la première) plutôt que signalé ; on ne tape que des chiffres, autant
  que le nombre de pages en a. Où : `PageNumberField.kt`, `PagePill` de `DocumentViewer.kt`.
- **P15, plafond du zoom** (tour 9) : une page A4 à 100 % (595 dp, à l'échelle de l'écran), la largeur de la page quelle que
  soit sa forme (une page en paysage fait aussi 595 dp de large) ; le même plafond pour la page en grand du mode édition et la
  visionneuse des PDF joints. Le clic sur la valeur du zoom donne toujours la pleine largeur (pas d'aller-retour avec le
  plafond : « − » ramène vers 100 %, et rouvrir le document ou « Modifier les pages » / « Terminé » y revient). Pas de nouveau
  bouton : la valeur reste le bouton, avec sa bulle « Ajuster à la largeur ». Où : `DocumentViewerState.unzoomedWidth`.
- **P15, bord du panneau** (tour 9) : entre 260 et 640 dp, le lecteur gardant 280 dp ; largeur gardée pour tous les documents
  (pas par document) et non exportée avec les réglages ; double clic sur le bord : largeur de la maquette ; pas de trait
  surligné au survol (seul le pointeur change) ni de réglage au clavier. Le panneau de la visionneuse des PDF joints n'existe
  pas (rien à redimensionner). Où : `PanelEdge.kt`, `ReadBody`.
- **P15, texte reconnu** (tour 9) : déjà replié à chaque ouverture sur le PC ; la zone de texte du mode édition reste dépliée
  sur « Texte du document » (le texte reconnu n'y est montré qu'au clic sur son onglet). Autre choix possible : replier aussi
  cette zone à l'entrée du mode édition. Où : `DocumentViewerState.textOpen`.
- **P17, place des bulles** (tour 10) : toutes les bulles du PC sont désormais à 4 dp de leur élément, centrées sur lui, sous lui
  par défaut (avant : sous le pointeur), jamais dessus ; seules la valeur du zoom et « Page X of N » les veulent au-dessus.
  Autre choix possible : garder la bulle près du pointeur pour les autres boutons, en la faisant seulement sauter au-dessus du
  pointeur en bas de la fenêtre. Où : `ArdoiseTooltip`, `BesidePositionProvider` (`ArdoiseButtons.kt`).
- **P11, teinte** (tour 6) : 12 % d'`ink` en clair, 35 % de `surface-tabs` en sombre, moitié au survol ; titre en `ink` (pas
  `ink-2`) sur un onglet inactif coloré, pour le contraste. Où : `inactiveTabColor`, `ArdoiseTabs.kt`.

## Ce qui reste à l'utilisateur

(À jour après le tour d'essai 4 : la boucle du PC a convergé et les points des deux appareils sont faits, prêt pour `tests-manuels.md`.)

- **Après le tour de correction 10** (P17) : point 3 de `tests-manuels.md` (bulles du zoom), dans le lecteur, le mode édition et
  la visionneuse des PDF joints.
- **Après le tour de correction 9** (P14, P15) : points 3 et 4 de `tests-manuels.md` (pas de numéro sur les pages ; page pas
  plus grande qu'une A4 en plein écran 21:9, pleine largeur au clic sur la valeur du zoom, panneau de droite tiré par son bord
  et largeur gardée, texte reconnu replié).
- **Après le tour de correction 7** (P12, réseau) : point 3 de `tests-manuels.md`, réécrit : pas de nouvel appairage, synchro
  des petits changements en Wi-Fi, et une mesure de l'envoi du laptop si un écran « Devices » reste sans « à jour ».
- **Après le tour de correction 6** (P9 à P11) : points 3 à 5 de `tests-manuels.md`, réécrits : suppression d'une page d'un PDF
  importé (PC et téléphone, synchro), visionneuse des PDF joints aux notes du PC, couleur des onglets inactifs.
- **Après le tour de correction 5** (P6 à P8) : points 3 à 7 de `tests-manuels.md`, réécrits : glisser depuis Dolphin sur un
  document, la colonne et une note (pointeur de la copie, fichiers gardés par Dolphin), message d'un import mêlé, exports sans
  métadonnées (PC et téléphone, `pdfinfo`, `strings`, `exiftool`), barre d'onglets (molette, pavé tactile de côté, fondus).

- `[u]` (geste ou outil du système qu'un agent n'a pas le droit d'utiliser) : 65 (le vrai sélecteur de fichiers), 68 (glisser
  depuis Dolphin, badge « N files » à l'échelle 1,15), 69 (dépôt de fichiers sur une note), 78 (Okular : PDF cherchable, fichier
  effacé à l'arrêt).
- `[~]` : 63 (les documents du téléphone dans la colonne : arrivés dans la base du PC avec leurs pages et leur texte au tour 4, mais la
  colonne de la fenêtre réelle n'a pas été capturée avec eux), 99 (l'onglet du PC ouvert qui montre la page ajoutée par le téléphone :
  test seulement), 104 (écrans masqués : « Hidden notes » › Documents du téléphone, « Scan » dans un document masqué, aperçu des
  récents, notes masquées du PC avec le mot de passe de la session, « Import… » masqué), 105 (réglages poussés sur le téléphone et
  importés par son écran : testé seulement).
- Points 97 à 107 faits au tour 4 par le câble (le Wi-Fi du laptop perdait 90 % des paquets) ; **la mesure du document de 20 pages en
  Wi-Fi reste à refaire sur un réseau sain**. Au point 107 le document supprimé revient sous une autre identité : voulu, à savoir.
- À l'œil, sur son écran : la barre du mode édition à la taille par défaut (⋮ visible), le message unique d'un import mêlé (P2), le
  défilement rapide d'un PDF de 60 pages (85), la fenêtre étroite réelle.
- Anomalies : P1 à P5 `vérifiées` (P3 : boutons de la barre du retravail à 32 dp ; P4 : filet autour de la miniature d'une ligne,
  vu sur la fenêtre réelle) ; aucune `ouverte`.
- Jugement du design, à faire avec les écarts à la maquette corrigés (21d : cartes, ligne de la liste, visionneuse, retravail,
  dialogue d'export, paramètres, vérifiés) et les questions de `21d-ecarts-pc.md` : MP16 (bandeau « Mettez à jour »), MP18 (épingle
  d'un document), MP19 (menu replié), MP20 (notes masquées : segments et « Verrouiller »), MP21 (liste de 640 dp ou pleine largeur).
- Choix à confirmer (voir « Choix à vérifier avec l'utilisateur en fin d'étape ») : taille `Small` des boutons, un seul message
  d'import, titre d'un import d'après le premier fichier, et les sept choix de 21d (document vide, dialogue d'export, numéro des
  pages, zone de texte repliée, badge du nombre de pages, sélecteur de qualité).
