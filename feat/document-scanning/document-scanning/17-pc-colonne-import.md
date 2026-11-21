# 17 PC : menu, colonne et import

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 01, 04 (et 05, 14 pour PDFBox).
> Statut : tableau de la spec.

## Objectif

Sur l'app PC, selon le design :

- une entrée « Documents » dans le menu de gauche, après « Listes » ;
- la colonne et les cartes des documents ;
- la recherche, texte OCR compris, et les documents masqués ;
- l'import d'images et de PDF, par un bouton et par glisser-déposer.

## À lire avant de commencer

1. `CLAUDE.md` (règles impératives du PC, commandes), `AGENTS.md` (« Main screen of the Linux app », « Hidden notes », « Attachments »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D6, D7, D10, D16, D25, D36, « Règles du chantier » (notes masquées, PC).
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (menu, carte, import, états du PC),
   `docs/agent/documents-scan.md` (modèle, API du PC de 04, notes de 05, PDFBox de 14).
4. `docs/agent/desktop-ecran-principal.md`, `desktop-regles.md` (Ardoise, `SystemFormats`, dossier d'essai), `desktop-pieces-jointes.md`,
   `desktop-notes-masquees-verrouillage.md`.
5. `desktop/…/desktop/main/` (`MainModel.kt`, `NavigationMenu.kt`, `ColumnHeader`, cartes), `attachments/` (`PrivateTemp.kt`, sélecteur
   de fichiers), `data/SampleData.kt`.

## Contexte utile

- **D6** : l'entrée « Documents » va après « Listes », avec son compte, comme les autres entrées de `NavigationMenu`.
- **Règles du cadre** (`AGENTS.md`, `desktop-ecran-principal.md`) :
  - l'état est dans `MainModel` ;
  - les composables lisent ses `StateFlow`s ;
  - rien ne se rafraîchit à la main : une donnée nouvelle se lit par un flux ;
  - les notes masquées ne sont jamais listées hors de leur écran ;
  - leurs miniatures ne sont jamais gardées en mémoire (`Thumbnails`, `keep = false`).
- **Import (D7, D10, D36)** :
  - une image importée devient une page dont le quadrilatère proposé est l'image entière, ou la détection OpenCV classique (pas de
    TFLite sur le PC). Elle est traitée par le module de 03, ajustable plus tard en 19, et marquée « OCR à refaire » (pas d'OCR sur le
    PC, D13) ;
  - un PDF est gardé tel quel, son texte extrait avec Apache PDFBox (ajouté en 14), et ses pages sans texte sont marquées « OCR à
    refaire » ;
  - écritures par `NotesWriter` seulement, fichiers chiffrés par `AttachmentStore`, copies en clair seulement dans `PrivateTemp`.
- **Tests** : jamais de vrai dialogue de fichiers (`LocalFilePicker` en faux), toujours un dossier de données temporaire.
- **Ardoise** : aucune valeur de token, d'icône, de chaîne ni de police recopiée dans `desktop/`. Un texte propre au PC va dans
  `android/src/main/res/values*/strings.xml` (clés `desktop_*`). Dates et nombres par `SystemFormats`.
- **Ouverture** : l'ouverture d'une carte de document va à la visionneuse de 18. Ici, un point d'entrée unique.
- **Données d'essai** : `SampleData.kt` (`--sample-data`, dossiers d'essai seulement) peut recevoir un document d'exemple, pour les essais
  de 18 et 19.

## Tâches

1. Ajouter l'entrée « Documents » du menu, avec son compte.
2. Faire la colonne et la carte d'un document selon le design.
3. Brancher la recherche (texte OCR et texte des PDF importés) et les documents masqués.
4. Faire l'import d'images et de PDF, par bouton et par glisser-déposer, avec l'extraction du texte et la marque « OCR à refaire ».
5. Ajouter un document d'exemple aux données d'essai.
6. Écrire les tests : modèle sans interface (compte, filtre, recherche, document masqué), import (faux sélecteur, glisser-déposer),
   images Roborazzi en clair et en sombre.
7. Mettre à jour `docs/agent/documents-scan.md` et `docs/agent/desktop-ecran-principal.md`.

## Hors périmètre

La visionneuse et l'export (18) ; le retravail des pages (19).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` : vert, nouvelles images
  enregistrées (`:desktop:recordRoborazziJvm`) puis vérifiées.
- `./gradlew assembleDebug` : vert, si des chaînes ont été ajoutées à `android/src/main/res/`.

## Actions de l'utilisateur

Aucune : la vérification sur le PC se fait avec celle de 18.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier : l'app PC lancée
  sur un dossier d'essai neuf (`./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-documents --trial --sample-data"`), la
  commande pour l'effacer ensuite, et la relance des tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
