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
4. `feat/document-scanning/design/design.md` et `maquette.html` (écrans P1 à P7).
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
- `:desktop:checkArdoiseSources` est rouge à cause de commits de Commons d'une autre session (séparateurs Ardoise) : pas une anomalie de
  21c, ne le corrige pas.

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

- [~] 62 : menu (Documents entre Lists et Reminders, icône feuille, compte 2, sélectionné) vu sur la fenêtre réelle ; Ctrl+3 lu dans
  `App.kt` (`Key.Three` → `showType(DOCUMENT)`), pas de test de la touche.
- [~] 63 : colonne « Documents », « Import… » plein, recherche « Search your documents », cartes de « Contrat d'assurance » (page 1 du PDF,
  « 4 », « PDF » rouge, « Reçu par courrier le 2 novembre. ») et « Bail de l'appartement » (« 2 », texte reconnu en gris), grille et liste,
  thèmes clair et sombre vus sur la fenêtre réelle. Pas vu : les documents du téléphone (Pixel 7 occupé).
- [x] 64 : `data search garantie` trouve « Bail de l'appartement » ; extrait « Dépôt de garantie » surligné sur l'image `Documents_search_light`
  (vérifiée par `verifyRoborazziJvm`).
- [u] 65 : le sélecteur réel du bureau est interdit ; fait par les faux : `DocumentsScreenTest` (« Importer… » ouvre le sélecteur de
  images et PDF puis le nouveau document) et `DocumentImportTest` (titre du premier fichier, ordre, EXIF 6 → page tournée, PDF compté
  en pages), verts.
- [~] 66 : Ctrl+N → demande d'import testé dans `DocumentsModelTest` (modèle), pas par la touche ; Ctrl+Maj+N non essayé.
- [~] 67 : `DocumentImportTest` (fichier laissé de côté, fichier illisible, rien de gardé), messages dans `DocumentsModelTest` ; fichiers
  `notes.txt` / `abime.pdf` d'essai faits mais pas de dialogue pour les donner à l'app.
- [u] 68 : glisser depuis Dolphin (zones, badge « N files » à l'échelle 1,15) : impossible sans gestionnaire de fichiers ; zones vues sur
  l'image `Documents_drop_light`, bascule et dépôts dans `DocumentsModelTest`.
- [u] 69 : dépôt de fichiers sur une note (pièces jointes comme avant) : aucun test de l'interface, geste réel nécessaire.
- [x] 70 : carte du bail → onglet en lecture (icône feuille dans l'onglet), les pages l'une sous l'autre, panneau « 2 pages · Modified… »,
  titre, « + Label », « Text », « Recognized text of the pages » replié, crayon et zoom en bas : fenêtre réelle, clair, sombre
  (`bail-view`, `contrat-view`, `doc2-view`).
- [~] 71 : test : « + » puis clic sur la valeur → retour à la largeur ; molette et bouton « − » grisé à 25 % non essayés.
- [~] 72 : crayon présent en bas à gauche de la fenêtre réelle ; survol (« Edit pages ») et Tab (anneau de focus) non essayés.
- [~] 73 : test : « Recognized text of the pages » déplié, texte de la page affiché ; sélection, Ctrl+C et « Copy » non essayés.
- [~] 74 : test : texte tapé dans « Text » du panneau enregistré dans la note ; réouverture et Ctrl+Z non essayés.
- [~] 75 : test : crayon → bande à gauche, page choisie, onglets « Texte du document » / « Texte reconnu · page 2 », « Done » → lecture ;
  flèche bas non essayée ; image `DocumentViewer_edit_light`. Voir P1 (menu ⋮ absent de la barre à 1280 px).
- [x] 76 : bande groupée « PDF » (pages 1 à 3, étiquette rouge) puis page scannée sur `DocumentViewer_edit_light` ; groupes dans
  `DocumentViewerStateTest` ; le PDF du contrat exporté contient « Article 4 Exclusions ».
- [~] 77 : menu du clic droit non essayé ; code lu (`savePageImage` : nom proposé « <titre> - 04.jpg », page image seulement), pas de test.
- [u] 78 : Okular réel interdit (`xdg-open`) ; `openWithTheDefaultAppAndExportAsPdf` (faux ouvreur) : « Bail de l'appartement.pdf ». Ctrl+Maj+O
  lu dans `DocumentViewer.kt` seulement.
- [~] 79 : `document pdf` du bail en Low 89 520 o, Balanced 100 904 o, High 100 986 o (Low plus petit ; les images du jeu d'exemple font
  620 px, d'où l'écart minime Balanced/High) ; PDF du contrat : 4 pages, A4, titre, texte cherchable ; PDF importé (60 pages) rendu à
  l'octet près (`cmp`) ; test `ctrlEAsksTheQualityThenTheFile` et image `DocumentViewer_export_light` ; « Open with the default app »
  du dialogue non essayé.
- [~] 80 : JPEG des pages : `DocumentPdfsTest` / `DocumentViewerStateTest` verts ; aucun moyen d'essai réel (pas de commande `--control`).
- [x] 81 : réglages réels : section « DOCUMENTS » (Low | Balanced | High, Balanced choisi) et « Ask for the quality at each export »
  (activé) ; `theDefaultQualityIsChosenInTheSettings` et `openWithTheDefaultAppAndExportAsPdf` (sans question → sélecteur de fichier
  directement), verts.
- [x] 82 : `document export MD` : `Bail de l'appartement.md` + `.pdf`, deuxième fois `(1).md` + `(1).pdf` ; `TXT` : `.pdf` à côté du `.txt`
  (sélection mêlée à une note : `DocumentPdfBesideTest`, vert).
- [x] 83 : document sans page sur la fenêtre réelle : zone en pointillés « No pages », « Import… », pas de crayon, pas d'icône « open
  with » (`vide.png`) ; `document pdf` d'un document vide : `error: NoPages`.
- [~] 84 : images `DocumentViewer_narrow_light` et `_narrow_edit_light` (menu en icônes, « Add pages… » et « Done » visibles) et thèmes
  sombres du jeu d'images ; la fenêtre réelle ne se redimensionne pas par capture. Voir P1.
- [x] 85 : PDF de 60 pages (6,3 Mo) ouvert dans la fenêtre réelle : cadres gris à 0,5 s, pages dessinées à 1,5 s après le lancement,
  carte à 60 pages avec sa page 1 ; export `document pdf` du même document en 0,3 s. Défilement rapide à la main : `[u]`.
- [~] 86 : barre des outils de la page vue sur `DocumentViewer_edit_tools_light` (pivoter ×2, recadrer, baguette, corbeille) ; infobulles
  (raccourcis) non vues.
- [x] 87 : test `theToolsOfThePageAndTheReworkInTheTab` : « pivoter à droite » → page tournée (rotation 90), Ctrl+Maj+← la remet ;
  `document rework … right` écrit une page à rotation 90, texte « à refaire ».
- [~] 88 : `color=bw`, `gray`, `auto` écrivent le mode de couleur (`document rework`, test B&W + Apply) ; coche du menu non vue.
- [x] 89 : test : clic sur la vignette puis Entrée ouvre « Rework page » ; image `DocumentViewer_rework_light` : « Retravailler la page 1 ·
  original de la photo », photo sur fond sombre, cadre en accent, poignées aux coins et au milieu des bords.
- [x] 90 : test « Detect » (cadre posé hors image entière) ; `frame=detect` et `frame=whole` via `--control` : DONE.
- [~] 91 : loupe sur `DocumentViewer_rework_loupe_light` ; glisser d'un coin ou d'un bord, flèches (Maj : dix) non essayés.
- [~] 92 : « Left » du panneau cliqué dans un test (modèle) ; aperçus qui suivent non vérifiés.
- [x] 93 : test : « Apply » écrit cadre, rotation, couleur ; Échap avant → rien ne change (page identique).
- [~] 94 : `DocumentPageToolsTest.theOrderChangesAndThePageChosenFollowsItsPage` (ordre, page choisie) ; clic droit, glisser et Alt+↓/↑ non
  essayés (`DocumentViewer.kt:1747` lu).
- [~] 95 : image `DocumentViewer_delete_pdf_light` et test (« Supprimer » ; le PDF part entier) ; outils grisés sur une page PDF vus dans
  `DocumentViewerStateTest.canRework` ; glisser de la page scannée non essayé.
- [~] 96 : image `DocumentViewer_rework_dark` (scène sombre) ; Entrée / Suppr dans le titre et le texte non essayés.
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

## Anomalies

<!-- « P1 · point 66 · importante · ouverte : titre », puis les détails -->

P1 · points 75, 84, 79 (menu ⋮ en édition) · mineure · ouverte : en mode édition d'un document, le menu ⋮ n'est pas visible à la taille par défaut de la fenêtre (1280 × 680)

- **Étapes** : ouvrir un document (menu Documents ou carte), toucher le crayon « Edit pages » (la fenêtre a la taille par défaut,
  `WINDOW_WIDTH` 1280 dp, trois colonnes : menu, colonne, éditeur ≈ 628 dp).
- **Attendu** : la barre d'édition (`EditBar`, `ebar` de la maquette) finit par « Add pages… », « Done » **puis le menu ⋮**
  (`more_vert`), comme en lecture ; le ⋮ y donne « Export as PDF… », « Save the pages as JPEG… » (maquette
  `feat/document-scanning/design/maquette.html`, ligne 718 : `ebar` termine par `more_vert` ; pour la fenêtre étroite elle ne retire que
  le texte de « Ajouter des pages… » via `compact`).
- **Observé** : la barre déborde, « Terminé » touche le bord droit et le ⋮ n'est pas affiché ; il l'est dans l'image `_narrow_edit_light`
  (éditeur plus large). En lecture, le ⋮ est là. Vu sur l'image de référence de `DocumentViewerScreenshotTest`
  (`desktop/src/screenshots/DocumentViewer_edit_light.png` et `_edit_tools_light.png`, même rendu que l'app réelle) ; rogné et agrandi :
  `<scratchpad>/21c-tour1/crop-editbar.png`. Le mode édition de la fenêtre réelle ne se capture pas (aucun pilotage) : constat par l'image du test.
- **Gravité** : mineure (Ctrl+E et « Done » puis ⋮ en lecture restent possibles), mais le menu de l'édition manque au premier usage.
- **Piste** : `DocumentViewer.kt`, `EditBar` : passer en `compact` (« Add pages… » en icône seule) sous une largeur d'éditeur, ou
  réduire les espacements des outils de page, puis une image Roborazzi à 1280 px avec le ⋮ visible.

Autres écarts relevés, **pas des anomalies** : `document rework` (commande d'essai) répond `ok` / `GONE` sur une page de PDF au lieu de la
refuser (l'interface grise ces outils) ; un document sans page exporté seul en TXT répond `pdfsMissing: 1` sans PDF (message de
l'interface non vu) ; les dates « Modified … » de la fenêtre capturée sont en anglais et en 12 h parce qu'une capture ne lit pas les
formats de la session (règle de `desktop-regles`).

## Tours

### Tour d'essai 1 (`sonnet` / `high`, 2026-12-03, vers 23 h 40 à 0 h)

Aucune anomalie `corrigée` à revérifier. Points 62 à 96 parcourus : 11 `[x]`, 20 `[~]`, 4 `[u]` (65, 68, 69, 78) ; points 97 à 107 : 11 `[p]`. Une anomalie ouverte (P1, mineure). Tests lancés, tous verts : `DocumentsScreenTest`,
`DocumentsModelTest`, `DocumentTabTest`, `DocumentViewerScreenTest`, `DocumentViewerStateTest`, `DocumentPageToolsTest`,
`PageReworkStateTest`, `DocumentImportTest`, `DocumentReworksTest`, `DocumentExportTest`, `DocumentPdfBesideTest`, `DocumentPdfsTest`,
`DocumentPagesTest`, `DocumentBackupTest` (93 tests) ; `:desktop:verifyRoborazziJvm` sur `DocumentsScreenshotTest` et
`DocumentViewerScreenshotTest` vert. Dossiers d'essai et fichiers temporaires effacés, aucune app laissée lancée, port 47231 libre.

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

## Ce qui reste à l'utilisateur

(Provisoire, après le tour 1.) `[u]` : 65 (sélecteur réel), 68 (glisser depuis Dolphin, badge à l'échelle 1,15), 69, 78 (Okular).
`[~]` : 62, 63, 66, 67, 71 à 75, 77, 79, 80, 84, 86, 88, 91, 92, 94 à 96. Points 97 à 107 : après le tour avec le Pixel 7. Jugement du design : à faire à la fin.
