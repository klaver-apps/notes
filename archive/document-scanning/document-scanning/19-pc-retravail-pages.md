# 19 PC : retravail des pages

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 03, 18. Statut : tableau de la spec.

## Objectif

Sur l'app PC, on retravaille les pages d'un document, selon le design : ordre, suppression, rotation, mode de couleur, et recadrage
manuel avec loupe sur la photo d'origine. Une page recadrée ou filtrée garde son texte et reçoit la marque « OCR à refaire ». Pour les
mêmes réglages, le résultat est le même qu'Android.

## À lire avant de commencer

1. `CLAUDE.md` (règles impératives du PC), `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D9, D10, D13, D25, « Règles du chantier » (comportement des deux côtés,
   PC), « Risques » (rendu Android / PC).
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (retravail d'une page sur le PC),
   `docs/agent/documents-scan.md` (module de 03 et versions d'OpenCV, API du PC de 04, fusion des pages de 06, recadrage Android de 11,
   onglet de 18).
4. FairScan, `app/…/ui/screens/crop/` : `CropScreen`, `CropScreenState`, `QuadOverlay`, `MagnifyingGlass`, `QuadEditingHandler`,
   `QuadCoordinateUtils`, et leurs tests. Ce sont des Compose Android, en grande partie portables vers Compose Desktop. Le recadrage
   Android repris en 11 est la référence.
5. `desktop/…/desktop/editor/` (onglet de document de 18), `docs/agent/desktop-bureau-paquet.md`.

## Contexte utile

- **D10** : recadrage **manuel** et filtres avec le module de 03 (OpenCV sur JVM, chargé hors de `/tmp`). Le quadrilatère proposé est
  l'image entière, ou la détection OpenCV classique ; pas de TFLite sur le PC.
- **D25** : une page recadrée ou filtrée garde son ancien texte (la recherche la trouve encore) et reçoit la marque « OCR à refaire ».
  Le téléphone refait l'OCR (12) et renvoie le texte par la synchro (06).
- **Comportement des deux côtés** : la logique du recadrage et des filtres (état du quadrilatère, coordonnées, traitement) est dans le
  code commun, ou portée avec ses tests et testée des deux côtés. Le choix revient au sous-agent : par exemple, la logique sans Compose
  partagée par le module de 03 ou par `:shared`, et l'interface propre à chaque app.
- **Même résultat qu'Android** : les tests comparent, sur des images de référence, Android (Robolectric ou tests JVM du module) et le PC,
  pour les mêmes réglages. OpenCV peut différer entre Android et JVM (voir les notes de 03) : si le résultat n'est pas identique au bit
  près, définir et documenter une tolérance.
- **Écritures** : par `NotesWriter` (API du PC de 04) ; un enregistrement fusionne (`EditorStore`). Fichiers chiffrés par
  `AttachmentStore`, images en clair seulement dans `PrivateTemp`.
- **Paquet** : OpenCV natif est dans le `.deb` depuis 03 ; vérifier que `:desktop:packageDebian` le contient toujours. L'installation du
  paquet reste à l'utilisateur.
- Design commun, chaînes `desktop_*`, `SystemFormats`.

## Tâches

1. Faire le retravail des pages dans l'onglet de document de 18, selon le design : ordre, suppression, rotation, mode de couleur,
   recadrage manuel avec loupe sur l'original.
2. Enregistrer une page changée : page traitée recalculée, réglages, texte gardé, marque « OCR à refaire ».
3. Partager ou porter la logique du recadrage et des filtres, et la tester des deux côtés.
4. Écrire les tests : modèle sans interface, comparaison Android / PC sur des images de référence, page changée marquée, images
   Roborazzi en clair et en sombre.
5. Mettre à jour `docs/agent/documents-scan.md` et `desktop-editeur.md`.
6. Préparer l'essai PC ↔ Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

L'OCR sur le PC (D13, hors périmètre du chantier) ; le scanner à plat (D23).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check` :
  vert.
- Les tests de comparaison Android / PC passent (tolérance documentée s'il y en a une).
- `./gradlew :desktop:packageDebian` : le `.deb` contient toujours OpenCV natif (`dpkg-deb -c`).

## Actions de l'utilisateur

Le sous-agent prépare l'essai. L'app debug est installée sur le Pixel 7 ; l'app PC tourne sur un dossier d'essai neuf, appairée au
Pixel 7 comme le fait `sync-e2e.sh`, avec les commandes pour la lancer et pour effacer le dossier ensuite. Un document scanné sur le
téléphone est synchronisé. Le sous-agent s'arrête ensuite avec une liste numérotée de vérifications : pour chaque point, l'action à faire
et le résultat attendu.

Exemples de points :

- sur le PC, changer l'ordre, tourner une page, changer le mode de couleur ;
- recadrer une page avec la loupe, supprimer une page ;
- synchroniser : le téléphone montre les pages changées ;
- après l'OCR refait en fond, chercher un mot de la page recadrée sur les deux appareils ;
- même rendu sur les deux appareils.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour l'essai à la
  main (dossier d'essai, installation sur le Pixel 7, effacement) et pour relancer les tests touchés (`CLAUDE.md`, « Après une
  modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

**État (2026-11-22)** : `done`. Commande complète (`assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :scan-core:test
:shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check`) verte : Android 1222 tests, PC 1143, `:scan-core` 73,
`:shared` 668, aucun échec. `:desktop:packageDebian` : le `.deb` (88,9 Mo) contient toujours `lib/app/native/libopencv_java490.so`.
Pixel 7 : `PageReworkDeviceTest` 2/2 ; `sync-e2e.sh appairage document-retravail` 20/20 en Wi-Fi. Commits : `07b72138` (commun,
détection, comparaison), puis celui du PC (voir `git log`).

## Notes du sous-agent

**Fait** (design P2 É, P3 A, D10, D25) :

- **Code commun avec Android** : `scan-core/src/crop/` (paquet `com.klaver.notes.documentcrop`), dossier de sources compilé par
  `:android` et `:desktop` sur leur Compose (comme `src/pdfbox/`) : `QuadEditingHandler`, `QuadCoordinateUtils`,
  `CropScreenState`, `Rotation`, conversions des réglages (déplacés d'Android, en-têtes de FairScan gardés), `PageFrame` (le cadre
  de `PageCrop` sans la photo ; `PageCrop` d'Android l'étend), `reworkPhoto` (la page refaite depuis les octets de sa photo, le
  corps de `OpenCvPageReworker.rework`, qu'Android appelle maintenant), `detectPageClassically`, `awaitsProcessing`. Tests repris
  de FairScan déplacés dans `scan-core/src/cropTest/` (dont `PageCropTest` → `PageFrameTest`), lancés par les deux apps.
- **« Détecter » du PC** : `findPageOnPhoto` (`:scan-core/PageDetection.kt`, code de Notes) : cadres proposés par les bords, les
  parties claires et le papier, gardé celui dont le contour tombe le mieux sur des bords. Sur les deux photos de référence de
  FairScan, le cadre du Pixel 7 (LiteRT) à 0,03 près (relevés par `PageReworkDeviceTest`).
- **Même page qu'Android** : `PageReworkContract` (`scan-core/src/reworkContract/`) et 8 pages de référence du PC
  (`scan-core/src/fixtures/rework/`, photos de référence déplacées de `android/src/androidTest/assets/scan/` vers
  `scan-core/src/fixtures/scan/`, mêmes chemins d'assets). Mesuré sur le Pixel 7 (OpenCV 4.12.0) contre le PC (4.9.0) : mêmes
  tailles et codages, écart moyen 0,0000 à 0,0001 sur 255 en JPEG, 0,008 et 0,013 en N&B, aucun pixel écarté de plus de 48 ;
  deux cas identiques à l'octet, les autres diffèrent par le codeur JPEG/PNG seulement. Tolérance définie et documentée : écart
  moyen ≤ 1,0, ≤ 0,5 % de pixels à plus de 48, taille à 1 px (copies réduites à 320 px). L'app PC refait les pages de référence à
  l'octet (`DocumentReworksTest`).
- **PC** : `DocumentReworks` (`desktop/…/scan/`) : page refaite depuis sa photo, une à la fois, écrite seulement si inchangée
  (`DocumentPages.reworkProcessed`, nouveau pendant PC de celui d'Android ; trois essais), texte gardé et « à refaire » ; photo
  ouverte pour le recadrage (OpenCV, sans EXIF, en mémoire), détection, aperçus des quatre couleurs, ordre, suppression.
  `DocumentViewerState` : outils (`rotate`, `setColorMode`, `startRework`/`applyRework`/`cancelRework`, `requestDelete`/
  `confirmDelete`, `moveToFirst`, `drop`, `moveBy`), sélection par clé (suit la page déplacée). `PageReworkState` et
  `PageReworkView` : P3 A dans l'onglet (photo sur fond sombre, cadre, poignées des coins et des bords, loupe près du pointeur,
  flèches au pixel, Détecter, Image entière, rotation, couleur avec aperçus, résultat). `DocumentViewer` : `PageTools` de la barre,
  menu complet de la bande, glisser dans la bande (ligne d'insertion), roue sur une page en cours, dialogue de suppression,
  raccourcis (Ctrl+Maj+← / →, Entrée, Suppr, Alt+↑ / ↓). `LocalArdoiseAccent` ajouté au thème du PC (scène sombre à l'accent de
  l'utilisateur). Commande d'essai `document rework <id> <page> <changements>` (`ControlSocket`). Chaînes `desktop_*` (en, fr).
- **Essai Pixel 7 ↔ PC** : nouveau scénario `document-retravail` de `scripts/sync-e2e.sh` (dossier d'essai neuf `--trial`,
  headless, `--control`, port 47231, appairage du script) : document `paper=true` fait sur le téléphone, son texte lu par le
  téléphone, page refaite sur le PC (Détecter, gris, tournée) puis remise droite, arrivée sur le téléphone, mêmes fichiers des deux
  côtés, OCR refait en fond sur le téléphone, texte revenu au PC, recherche des deux côtés, ordre et suppression sur le PC.
  **20 sur 20 en Wi-Fi** (2026-11-22, `NOTES_E2E_DIR=/tmp/notes-essai-19 scripts/sync-e2e.sh appairage document-retravail`), pas
  besoin du câble. Premier passage : 2 échecs dus au scénario (la page tournée d'un quart était lue de travers par l'OCR ; le
  scénario la remet droite avant de chercher). Dossier effacé, PC d'essai oublié par le script, notes d'essai supprimées du
  téléphone.

**Vérifications** : `:scan-core:test` (dont `PageDetectionTest` 5, `PageReworkFixturesTest` 2) ; `:desktop:test` (dont
`DocumentReworksTest` 8, `PageReworkStateTest` 7, `DocumentPageToolsTest` 7, `DocumentViewerScreenTest` 6, tests du recadrage
communs) ; `testDebugUnitTest` (mêmes tests communs, `DocumentReviewTest`, `CropScreenScreenshotTest`) ; Pixel 7 :
`PageReworkDeviceTest` 2/2 ; images Roborazzi (5 nouvelles, 4 réenregistrées : la barre du mode édition montre les outils).
Résultat de la commande complète : voir « Fin de la sous-étape ».

**Écarts** :

- Les poignées du milieu des bords sont aussi sur le PC (la maquette P3 A ne montre que les coins) : même gestionnaire que le
  téléphone (M3 B). Voir les choix.
- Pas de « Annuler » (Ctrl+Z) des gestes de pages : comme Android, l'historique de l'éditeur ne couvre que le texte.

**Ce que la suite doit savoir** :

- **20 (documentation, site)** : page Linux du site : retravail des pages (outils, raccourcis, « Détecter » sans modèle, OCR refait
  par le téléphone). `docs/agent/documents-scan.md` a sa section « Retravail des pages sur le PC ».
- **21** : scénario `document-retravail` à garder dans le passage complet ; liste ci-dessous.
- **22** : `ktfmtCheck` ne vérifie pas `scan-core/src/crop/`, `cropTest/`, `reworkContract/` (comme `src/pdfbox/` : seul le hook
  les formate ; `:scan-core:ktfmtPrecommit` aussi). Relire `findPageOnPhoto` (seuils empiriques : bords à 55 %, aire ≥ 8 %), la
  règle des touches de la page (Entrée et Suppr seulement onglet ou bande focalisés), `DocumentReworks` (portée à lui, essais).
- Commit avec chemins nommés : le hook formate dans l'index principal, pas dans l'index temporaire d'un `git commit -- <chemins>` :
  formater (`ktfmtFormat`, `:scan-core:ktfmtPrecommit`) **avant** de committer.

### Points pour l'essai final (21)

Lancer sur un dossier d'essai neuf, puis l'effacer :

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-19 --trial --sample-data"
rm -rf /tmp/notes-essai-19
```

1. Documents › « Bail de l'appartement » › « Modifier les pages » : la barre montre pivoter à gauche, à droite, recadrer, couleur
   (baguette), supprimer ; infobulles avec les raccourcis.
2. Page 1, « Pivoter à droite » : une roue sur la vignette et la page, puis la page tournée ; Ctrl+Maj+← la remet droite.
3. Outil couleur › « N&B » : la page en noir et blanc ; le menu coche le mode courant ; « Auto » revient.
4. Clic sur la vignette 2, puis Entrée : « Retravailler la page 2 · original de la photo », photo sur fond sombre (même en thème
   clair), cadre en accent, poignées aux coins et au milieu des bords.
5. « Détecter » : le cadre se pose sur la feuille ; « Image entière » le remet sur toute la photo.
6. Tirer un coin : la loupe apparaît près du pointeur (en haut à droite, de l'autre côté près d'un bord), avec réticule et cadre ;
   elle disparaît au lâcher. Tirer le milieu d'un bord : tout le bord se déplace.
7. Cliquer un coin puis flèches : il bouge d'un pixel (Maj : dix).
8. « Gauche » / « Droite » du panneau : la photo et le cadre tournent ; les aperçus de couleur et le résultat suivent.
9. Choisir « Gris » (tuile sur l'accent), « Appliquer » : la page refaite (recadrée, tournée, grise) ; « Annuler » ou Échap avant :
   rien ne change.
10. Clic droit sur une vignette : pivoter, retravailler, copier le texte reconnu | placer en premier, enregistrer l'image |
    supprimer. « Placer en premier » : la page passe en tête et reste choisie.
11. Glisser une vignette dans la bande : une ligne en accent montre où elle ira ; lâchée, l'ordre change. Alt+↓ / Alt+↑ aussi.
12. « Contrat d'assurance » (PDF + page) : sur une page du PDF, pivoter, recadrer, couleur grisés ; Suppr : « Supprimer le PDF et
    ses 3 pages ? » ; glisser la page scannée entre deux pages du PDF : elle va après le PDF.
13. Dans le titre ou le texte, Entrée et Suppr écrivent normalement (aucun outil de page ne part).
14. Thème sombre : écran de retravail lisible, scène sombre.
15. Avec le Pixel 7 appairé : une page scannée sur le téléphone, retravaillée sur le PC (recadrage, gris) : sur le téléphone, la page
    refaite arrive, sans indicateur sur le PC ; après quelques secondes le téléphone a relu son texte (« N · texte à refaire » puis
    plus rien) ; un mot de la page se trouve par la recherche des deux appareils.
16. Même rendu sur les deux appareils : la page refaite est le même fichier (mêmes empreintes) ; à réglages égaux, une page refaite
    sur le téléphone ressemble à l'identique (écart mesuré : invisible).

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Poignées au milieu des bords sur le PC aussi** (P3 A n'en montre qu'aux coins) : même `QuadEditingHandler` que le téléphone
   (M3 B), un bord se tire en entier. Où : `PageReworkView.FrameEditor`.
2. **Couleur dans la barre : un menu Auto / Couleur / Gris / N&B sans aperçu**, le mode coché ; les aperçus sont dans
   « Retravailler la page ». Où : `DocumentViewer.PageTools`.
3. **Supprimer une page est demandé par un dialogue** (pas d'« Annuler » après coup, comme Android) ; un PDF importé part entier,
   dit dans la question. Où : `DocumentViewer`, `deleteRequest`.
4. **Loupe en haut à droite du pointeur**, de l'autre côté près d'un bord, seulement pendant qu'une poignée est tenue (× 3, 56 dp
   de rayon). Où : `loupeCenterNearPointer`.
5. **Flèches** : sans poignée choisie, le premier coin ; Maj = 10 pixels ; un bord choisi se déplace perpendiculairement. Où :
   `PageReworkState.nudge`.
6. **Entrée et Suppr n'agissent que l'onglet ou la bande ayant le focus** (un clic sur une vignette met le focus dans la bande) ;
   jamais dans le titre ou le texte, ni sur un bouton focalisé. Ctrl+Maj+← / → partout hors du texte. Où : `DocumentViewer.onKey`.
7. **Alt+↑ / Alt+↓** déplacent la page choisie (pas dans la maquette : l'ordre au clavier). Où : `PageStrip`.
8. **Une photo qui attend son premier traitement** (venue du téléphone, pas encore traitée) ne se retravaille pas sur le PC : « Cette
   page est encore en traitement » ; le téléphone la traite. Où : `DocumentReworks`, `startRework`.
9. **« Appliquer » referme tout de suite**, la page est refaite en fond avec une roue sur la vignette et la page (comme le
   téléphone). Où : `applyRework`, `WorkingSpinner`.
10. **Aperçus** faits depuis la photo réduite à 1024 px en qualité basse, 150 ms après le dernier changement ; photo affichée réduite
    à 2048 px (comme le téléphone). Où : `DocumentReworks`, `PageReworkState`.
11. **Tolérance Android / PC** définie sur des copies réduites à 320 px (écart moyen ≤ 1,0, ≤ 0,5 % de pixels à plus de 48, taille à
    1 px), mesurée 100 fois plus petite. Où : `PageReworkContract`.
12. **assertj ajouté aux tests du PC** (tests du recadrage repris de FairScan, communs). Où : `desktop/build.gradle.kts`.
13. **`LocalArdoiseAccent`** ajouté au thème du design du PC (scène sombre à l'accent de l'utilisateur). Où : `ArdoiseTheme.kt`.
14. **Pas de Ctrl+Z des gestes de pages** (comme Android).
