# 20 Crédits et documentation

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 16, 19. Statut : tableau de la
> spec.

## Objectif

FairScan est crédité partout où D20 le demande, les licences des nouvelles dépendances sont listées, et la documentation du chantier
est complète : site Docusaurus, `docs/agent/documents-scan.md`, `AGENTS.md`, `CLAUDE.md`.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) en entier : décisions, règles, critères d'acceptation.
3. Ce fichier, puis `docs/agent/documents-scan.md` et les « Notes du sous-agent » des sous-étapes 02 à 19 (survol : ce qui a été fait et
   les choix).
4. `docs/agent/documentation-site.md`, `README.md`, `CONTRIBUTORS.md`, `Privacy-Policy.md`, `documentation/docs/` (dont `linux-app/`).
5. Les écrans « À propos » et licences d'Android et du PC (à trouver dans `presentation/` et `desktop/…/settings/`).

## Contexte utile

- **D19** : départ FairScan v2.4.0, commit `1f0fce5` (2026-11-18), copié une fois, sans suivi de l'amont.
- **D20**, crédits à mettre en place :
  - en-têtes de copyright de FairScan gardés dans chaque fichier repris ;
  - écrans « À propos » et licences, sur Android et sur le PC ;
  - `README.md` et `CONTRIBUTORS.md` ;
  - page Documents du site.
- **Licences à lister** :
  - FairScan (GPLv3), modèle de segmentation (licence notée en 02), `tessdata_fast` (Apache 2.0) ;
  - CameraX, LiteRT, OpenCV, `pdfbox-android`, Apache PDFBox, `tesseract4android` ;
  - `reorderable`, `zoomable`, et toute autre dépendance ajoutée par le chantier (voir les catalogues).

  Les écrans de licences existants de l'app sont la référence : les compléter, ne pas en créer un autre système.
- **Site** :
  - une page Documents : scan, import, partage, export, synchro, langues OCR et ce qui part sur le réseau ;
  - les pages de l'app Linux concernées (`documentation/docs/linux-app/` : utilisation, sauvegardes, dépannage) ;
  - les limites connues, si 06 les a changées ;
  - vérification par `npm run build` dans `documentation/` (les liens cassés font échouer le build).
- **Documentation des agents** : `docs/agent/documents-scan.md` est complète (modèle, API, flux, choix, commandes, pièges). Elle est dans
  la table « Où lire quoi » de `CLAUDE.md` (depuis 02, avec une ligne qui dit quand la lire). `AGENTS.md` décrit les modules, le type
  `DOCUMENT`, la règle réseau et la carte du dépôt. Les autres pages de `docs/agent/` touchées par le chantier sont justes.
- Pas de texte en dur dans les écrans : chaînes dans `android/src/main/res/values*/strings.xml` (clés `desktop_*` pour le PC).

## Tâches

1. Vérifier, par un script ou par `grep`, que chaque fichier repris de FairScan garde son en-tête. Corriger ce qui manque.
2. Compléter les écrans « À propos » et licences d'Android et du PC, `README.md` et `CONTRIBUTORS.md`.
3. Écrire la page Documents du site, et mettre à jour les pages de l'app Linux concernées.
4. Relire et compléter `docs/agent/documents-scan.md`, `AGENTS.md`, la table de `CLAUDE.md`, et les pages de `docs/agent/` touchées.
5. Ajouter les images Roborazzi des écrans de licences s'ils changent.

## Hors périmètre

Le code des fonctions (02–19) ; les essais de bout en bout (21).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:test :desktop:verifyRoborazziJvm` : vert.
- `npm run build` dans `documentation/` : vert.
- Aucun fichier repris de FairScan sans en-tête (commande et résultat notés).

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés et le build du site (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

**État** : fait, sauf les écrans « À propos » et licences (tâche 2 en partie, voir Q1) : aucune des deux apps n'en a.

**En-têtes de FairScan (tâche 1)** : rien ne manquait, aucun fichier corrigé.

- 47 fichiers ont l'en-tête, tous en tête du fichier (`git ls-files '*.kt' | xargs grep -l 'The FairScan authors'`).
- Fichiers au nom d'un fichier de FairScan sans l'en-tête : `Color.kt`, `Type.kt`, `MainActivity.kt`, `SettingsViewModel.kt`,
  `SettingsScreen.kt` (PC), `OcrLanguagesScreen.kt`. C'est du code de Notes qui porte le même nom (`OcrLanguagesScreen` : écran M7 A
  écrit en 16, 7 lignes en commun avec celui de FairScan, toutes ordinaires).
- Lignes communes avec tout le code de FairScan (plus de 30 caractères, imports exclus), pour chaque fichier sans en-tête :
  8 au plus, des lignes ordinaires de Compose. `ScanEngine` (analyse en direct « comme FairScan ») n'a qu'une ligne en commun
  avec `CameraViewModel` : c'est du code de Notes qui appelle l'API de `:scan-core`. Je n'y ai pas mis l'en-tête.
- Fichiers non Kotlin repris : `TesseractGlyphLessFont.ttf` (même SHA-256 que celui de FairScan) et les deux photos de
  référence réduites (`scan-core/src/fixtures/scan/`). Ils sont cités dans `CONTRIBUTORS.md`.
- Les commandes sont dans `docs/agent/documents-scan.md`, « Crédits et licences ».

**Crédits (tâche 2)** :

- `README.md` : une ligne « Documents » dans Features, et FairScan et Tesseract dans « Credits and license ».
- `CONTRIBUTORS.md` : section « Documents and scan ». Elle donne le code repris (v2.4.0, `1f0fce5`, où il est, en-têtes), les
  photos de référence, le modèle (GPL v3), `tessdata_fast` et la police (Apache-2.0), et un tableau des bibliothèques avec leur
  licence. Les licences viennent des POM du cache Gradle : Reorderable, Zoomable (`usuiat/Zoomable`), PdfBox-Android et LiteRT
  sont en Apache-2.0, OpenCV Android aussi. Le POM d'openpnp déclare « BSD License », celle d'OpenCV avant la 4.5 ; OpenCV 4.9
  est sous Apache-2.0. Tesseract4Android embarque Leptonica, libpng et libjpeg, sous des licences de type BSD.
- Pas d'écran « À propos » ni de licences : voir Q1. Je n'ai touché à aucun écran ni à aucun Kotlin. Il n'y a donc ni
  Roborazzi (tâche 5) ni `ktfmtFormat` à lancer.

**Site (tâche 3)** :

- Nouvelle page `documentation/docs/features/documents.mdx` (`sidebar_position: 3.5`, après Task Lists). Elle couvre la
  création (scan, galerie, PDF, partage « Notes document », permissions), la revue et le recadrage, le texte reconnu et la
  recherche, les langues, l'export (formats, qualités, couche de texte, PDF à côté des exports texte), « pas de conversion ni de
  widget », le PC, la synchro (et le refus d'une ancienne app), les sauvegardes, le réseau et les crédits.
- `linux-app/using-the-app.mdx` : section « Documents » (menu, Ctrl+3, Import…, glisser-déposer, lecture, Edit pages et ses
  raccourcis, Rework the page, export, pages pas encore arrivées), raccourcis Ctrl+3 et Ctrl+N, section Documents des
  réglages.
- `linux-app/pairing-and-sync.mdx` (relevé de 06) : documents dans « What is synchronised », fusion des pages dans « Changes made
  on both devices » (pages ajoutées des deux côtés, page retirée mais retravaillée en face, page retravaillée des deux côtés
  gardée deux fois). La page de 04 est relue et se construit.
- `linux-app/troubleshooting.mdx` : les titres « Update Notes on this / the other device » de 06 correspondent aux chaînes de
  l'app (`sync_update_this_device`, `sync_update_other_device`). Ajout de « Some pages are not on this computer yet ».
- `linux-app/backups.mdx`, `features/backups.mdx` (relevé de 07) : documents entiers dans les sauvegardes, langues absentes, et
  une ancienne app qui restaure un document en note sans pages (encadré). Les exports donnent le PDF à côté. Le PDF d'une note
  reste absent sur le PC, celui d'un document se fait depuis son menu.
- `linux-app/installation.mdx` (encadré de ce que le PC n'a pas), `intro.md` (Key Features, Note Types, liste des pages).
- Build : `NO_UPDATE_NOTIFIER=1 npm run build` dans `documentation/` : **vert**, sans avertissement de lien ni d'ancre.

**Documentation des agents (tâche 4)** :

- `docs/agent/documents-scan.md` : un paragraphe sous l'intro dit l'ordre des sections (par sous-étape) et comment chercher un
  sujet. Ajouts : la ligne 20 du tableau « État » et la section « Crédits et licences ». Corrigé ce qui était faux :
  « rien ne l'appelle encore » pour OpenCV du PC (l'appellent l'import, le PDF, les exports et le retravail), « crédits en 20 »
  (deux fois) et « le retravail vient en 19 ». Le reste, relu en survol, est juste et n'est pas réécrit.
- `CLAUDE.md` : la ligne de la table existait, je l'ai complétée (elle s'arrêtait à 06).
- `AGENTS.md` : il décrivait déjà `:scan-core`, `DOCUMENT` et la règle réseau. Ajouts : les documents dans la présentation,
  « four modules » pour ktfmt (le hook formate aussi `scan-core/src/pdfbox/`, `crop/`…), la règle des en-têtes et
  `CONTRIBUTORS.md`, la page Documents du site et la commande de build sans `yarn`.
- `docs/agent/documentation-site.md` : la page Documents et `CONTRIBUTORS.md`.

**Vérifications** (2026-11-22) :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:test :desktop:verifyRoborazziJvm --continue` :
  **BUILD SUCCESSFUL** (34 s, presque tout à jour : 20 ne touche aucun code).
- `NO_UPDATE_NOTIFIER=1 npm run build` dans `documentation/` : vert.
- En-têtes : commandes et résultats ci-dessus.

**Fin de la sous-étape** : statut `done` dans le tableau de la spec, Q1 en attente (elle ne bloque que les écrans de crédits).
Un seul commit `docs: documents, crédits et documentation (sous-étape 20)`, chemins nommés. Rien n'est poussé.

**Pour la suite** : 21 peut garder sur sa liste finale une relecture de la page Documents du site par l'utilisateur. 22 :
selon la réponse à Q1, un écran de crédits à faire, ou D20 à corriger dans la spec.

## Questions pour l'utilisateur

### Q1 (bloque seulement les écrans « À propos » et licences de D20)

D20 demande de créditer FairScan dans les écrans « À propos » et licences d'Android et du PC. Ces écrans n'existent pas. Vous les
avez retirés de Notes le 3 novembre (`158e5b9f`, « réglages sans À propos, version, diagnostic ni liens ») et de Commons
(`a0bc786f1`, « suppression d'À propos… »). L'app PC n'en a jamais eu. Pour l'instant, FairScan, le modèle, les langues et
toutes les bibliothèques sont crédités dans `README.md`, `CONTRIBUTORS.md` et sur la page Documents du site.

Que voulez-vous ?

- **A (proposé)** : rien de plus. Les crédits restent dans le dépôt et sur le site, comme pour NotallyX et Commons
  aujourd'hui. D20 est corrigée dans la spec.
- **B** : une ligne « Crédits et licences » en bas des réglages des deux apps. Elle ouvrirait un écran court : FairScan,
  NotallyX, Commons et les licences des composants, sans lien vers l'extérieur ni version. Il faudrait la faire dans Commons pour
  Android (D34) et dans l'app PC, avec ses images Roborazzi.
- **C** : remettre l'écran « À propos » de Commons (avec sa page des licences), comme avant `158e5b9f`.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Pas d'en-tête FairScan sur les fichiers de Notes** qui disent suivre FairScan sans en recopier le code (`ScanEngine`,
   `PdfFiles`, `QuadStabilizerTest`…). L'en-tête attribuerait à FairScan du code qu'il n'a pas écrit. Où changer : en tête de ces
   fichiers.
2. **Pas de lien vers le dépôt de Notes sur le site** : le dépôt public de ce fork n'a pas d'URL connue (`url: 'http://localhost'`
   dans `docusaurus.config.ts`). La page Documents nomme donc le fichier `CONTRIBUTORS.md` au lieu d'y renvoyer. Où changer :
   `documentation/docs/features/documents.mdx`, « Credits ».
3. **Place de la page Documents** : dans « Features », après Task Lists (`sidebar_position: 3.5`), plutôt qu'une catégorie à
   part. Où changer : en-tête de la page.
4. **Licence d'OpenCV du PC** : notée Apache-2.0, celle d'OpenCV 4.9, et non « BSD » comme le POM d'openpnp. Où changer :
   `CONTRIBUTORS.md`.
5. **Langue du site** : la page est en anglais, comme tout le site. Ses noms de boutons sont ceux des chaînes anglaises de l'app.
