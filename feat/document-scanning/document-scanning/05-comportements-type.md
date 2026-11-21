# 05 Comportements par type

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 04. Statut : tableau de la spec.

## Objectif

Sur les deux apps, chaque comportement qui dépend du type d'une note traite `DOCUMENT` selon les décisions, avec des tests :

- widgets (D28) et conversion (D27) ;
- exports TXT, Markdown, HTML et JSON (partie texte de D29) ;
- doublons, rappels, notes masquées ;
- tout test sur le type qui reste après 04.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D1, D27, D28, D29, D36, « Règles du chantier ».
3. Ce fichier, puis les « Notes du sous-agent » de [04](04-modele-bases.md) (liste de ce qui reste pour 05) et
   `docs/agent/documents-scan.md` (modèle des pages, API).
4. `docs/agent/desktop-sauvegardes.md` (exports du PC).
5. Android : `utils/backup/ExportExtensions.kt`, `presentation/viewmodel/ExportMimeType.kt`, `data/imports/DuplicateNotes.kt`,
   `data/imports/` (import JSON), `presentation/activity/note/PickNoteActivity.kt` et le fournisseur des widgets (`WidgetProvider`),
   les menus « Convertir » (à chercher). PC : `desktop/…/desktop/backup/NoteExport.kt`, `ExportDialog.kt`.

## Contexte utile

- Au 2026-11-21, environ 21 fichiers d'Android utilisent `Type.LIST` et environ 21 du PC et de `:shared` utilisent `NoteType.LIST`.
  Chercher `Type\.LIST|Type\.NOTE|NoteType\.` dans les trois modules et revoir chaque usage : ce que fait un document à cet endroit.
- **D29** : pour un document, les exports TXT, Markdown, HTML et JSON des deux apps contiennent le titre, le corps et le texte OCR des
  pages, avec le PDF du document à côté. Le PDF lui-même vient en 15 (Android) et en 18 (PC). Ici :
  - faire et tester la partie texte ;
  - laisser un point clair où le PDF s'ajoutera ;
  - pour le JSON exporté, vérifier ce que l'import JSON (`data/imports/`) en fait : le texte de la note ne se perd pas. Ce que deviennent
    les pages est au choix du sous-agent, à noter.
- **Export PDF des notes** : il existe déjà (`ExportMimeType.PDF`, tests `PdfExport*Test`). Pour un document, ce PDF sera celui du
  document (14, 15). En attendant, l'export ne doit pas produire un PDF faux : masquer l'option, ou autre choix, à noter.
- **D27** : aucune conversion entre note et document. Les menus « Convertir » ne proposent pas Document, et un document n'a pas de menu
  « Convertir ».
- **D28** : un widget ne propose jamais un document. Le choix de la note (`PickNoteActivity`) les écarte, et un widget existant ne peut
  pas pointer vers un document.
- **Doublons** (`DuplicateNotes`, détection à l'import) : définir quand deux documents sont des doublons (titre, corps, empreintes des
  pages…) et le tester.
- **Notes masquées et rappels** : un document suit les règles des notes, des deux côtés. Les requêtes sont faites par 04 ; ici, les
  chemins de l'interface. Les points qui ouvrent une note (notification de rappel, recherche, raccourcis) devront ouvrir l'éditeur de
  document (09 sur Android, 18 sur le PC) : les relever dans « Notes du sous-agent », sans écrire ces écrans.
- Si la logique des listes est touchée, la changer des deux côtés (`ListManager` et `editor/list/`). Un bug trouvé en route : d'abord un
  test rouge.

## Tâches

1. Revoir chaque usage du type dans les trois modules, et décider du comportement pour un document selon D27, D28, D29 et les règles des
   notes.
2. Widgets : aucun document proposé, test compris.
3. Conversion : aucune vers ni depuis un document, test compris.
4. Exports TXT, Markdown, HTML et JSON d'un document, des deux côtés : titre, corps, texte OCR, avec le point d'ajout du PDF. Tests des
   deux côtés.
5. Doublons, rappels, notes masquées : comportement et tests.
6. Mettre à jour `docs/agent/documents-scan.md` : ce que fait un document à chaque endroit, et les points d'ouverture pour 09 et 18.

## Hors périmètre

Le PDF du document et son export (14, 15, 18) ; les écrans des documents (08, 09, 17, 18) ; le modèle et les bases (04).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm`
  : vert.
- Nouveaux tests verts : widgets, conversion, exports texte d'un document (Android et PC), doublons.
- Il ne reste dans le code aucun usage du type dont le cas « document » n'a pas été décidé (liste dans « Notes du sous-agent »).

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
  tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
