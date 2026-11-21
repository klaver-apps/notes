# 18 PC : visionneuse et export

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 14, 17. Statut : tableau de la spec.

## Objectif

Sur l'app PC, un document s'ouvre dans un onglet de l'éditeur, avec :

- ses pages : miniatures, pleine page, pages de PDF importé rendues ;
- son titre, son texte et ses labels ;
- « Ouvrir avec l'app par défaut » et « Exporter en PDF », avec le choix de la qualité et sa valeur par défaut dans les réglages.

Les exports de notes du PC mettent le PDF du document à côté.

## À lire avant de commencer

1. `CLAUDE.md` (règles impératives du PC), `AGENTS.md` (« Editor of the Linux app », « Attachments », « Settings », « Backups, imports
   and exports »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D9, D29, D31, « Règles du chantier » (PC, notes masquées).
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (visionneuse, onglet, export ; texte modifiable ou non
   sur le PC), `docs/agent/documents-scan.md` (API de 04 et 14, clé de la qualité par défaut choisie en 15, point d'ajout du PDF de 05).
4. `docs/agent/desktop-editeur.md`, `desktop-reglages.md`, `desktop-sauvegardes.md`, `desktop-pieces-jointes.md`.
5. `desktop/…/desktop/editor/` (`EditorTabs.kt`, `EditorPane.kt`, `NoteEditorState.kt`, `EditorStore.kt`, `ImageViewer.kt`,
   `NoteEditor.kt`), `main/MainModel.kt` (`editors`), `attachments/PrivateTemp.kt`, `settings/` (`SettingsSection`, `SettingsStore`),
   `backup/NoteExport.kt`.

## Contexte utile

- **D9** : la visionneuse est un onglet de l'éditeur (pages, texte, labels). Le texte est modifiable ou non selon `design.md`.
- **Règles de l'éditeur** (`AGENTS.md`) :
  - l'état de chaque onglet est dans un modèle testé sans interface, comme `NoteEditorState`, gardé dans `MainModel.editors` hors de la
    composition (jamais `remember` dans un composable) ;
  - l'onglet tient sa note (`database.editing`) seulement tant qu'il a des changements pas encore enregistrés ;
  - il montre aussitôt ce qui change en base (une version reçue du téléphone comprise) ;
  - il enregistre par `EditorStore` seulement, et l'enregistrement fusionne ;
  - un onglet est enregistré quand on le quitte et quand il se ferme ;
  - les onglets des notes masquées se ferment quand elles se verrouillent de nouveau.
- **Pages de PDF importé** : rendues par Apache PDFBox (ajouté en 14) ou autre, au choix du sous-agent, hors du fil de l'interface. Les
  miniatures d'un document masqué ne sont jamais gardées en mémoire (`Thumbnails`, `keep = false`).
- **« Ouvrir avec l'app par défaut »** : PDF fabriqué par 14 dans `PrivateTemp`, puis `LocalFileOpener` (`xdg-open`). **« Exporter en
  PDF »** : `LocalFilePicker`. Dans les tests, les deux en faux, jamais un vrai dialogue ni une autre application.
- **D31** : choix de la qualité à l'export, valeur par défaut dans une `SettingsSection`, sous la même clé qu'Android (15, format de
  `NotesPreferences`) : un fichier de réglages exporté par une app s'importe dans l'autre.
- **D29** : les exports TXT, Markdown, HTML et JSON du PC mettent le PDF du document à côté (`NoteExport.kt`, point d'ajout de 05).
- Ardoise, chaînes `desktop_*` dans `android/src/main/res/values*/strings.xml`, `SystemFormats` pour les dates et nombres.

## Tâches

1. Faire le modèle de l'onglet de document (sans interface) et sa visionneuse selon le design : pages, pleine page, titre, texte, labels.
2. Rendre les pages de PDF importé.
3. Faire « Ouvrir avec l'app par défaut » et « Exporter en PDF », avec le choix de la qualité, et la valeur par défaut dans les réglages.
4. Mettre le PDF à côté dans les exports de notes du PC.
5. Écrire les tests :
   - modèle de l'onglet : enregistrement qui fusionne, version reçue, document masqué verrouillé ;
   - export et ouverture avec des faux, PDF seulement dans `PrivateTemp` ;
   - réglage partagé avec Android ;
   - export Markdown avec le PDF à côté ;
   - images Roborazzi en clair et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`, `desktop-editeur.md` et `desktop-reglages.md`.
7. Préparer l'essai sur le PC (voir « Actions de l'utilisateur »).

## Hors périmètre

Le retravail des pages (19).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` : vert.
- `./gradlew assembleDebug` : vert, si des chaînes ont été ajoutées.

## Actions de l'utilisateur

Le sous-agent prépare la commande de l'app PC sur un dossier d'essai neuf (`export JAVA_HOME=…`, puis
`./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-documents --trial --sample-data"`) et celle qui efface le dossier ensuite.
Il ne lance pas lui-même une fenêtre qu'il ne refermerait pas. Il s'arrête ensuite avec une liste numérotée de vérifications sur le PC,
qui couvre aussi 17 : pour chaque point, l'action à faire et le résultat attendu.

Exemples de points :

- entrée « Documents » et son compte ;
- cartes, et recherche d'un mot de l'OCR ;
- importer une image et un PDF, aussi par glisser-déposer ;
- ouvrir un document dans un onglet : pages, pleine page, PDF importé rendu ;
- modifier le texte (si le design le permet) ;
- « Ouvrir avec l'app par défaut » ouvre le lecteur PDF ;
- exporter en PDF en Haute et en Basse qualité ;
- exporter des notes en Markdown avec le PDF à côté ;
- document masqué.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour l'essai à la
  main (dossier d'essai et son effacement) et pour relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
