# 01 Design

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : —. Statut : tableau de la spec.

## Objectif

Avant d'écrire une ligne d'interface, avoir un design de chaque écran des documents et du scan validé par l'utilisateur, **pour l'app
mobile (Android) et pour l'app PC (Linux)**. Les maquettes couvrent les deux apps : chaque écran et chaque état de l'une et de l'autre,
pas seulement ceux du téléphone. On y arrive par un artefact HTML qui montre plusieurs designs de chaque écran, et des itérations avec
l'utilisateur jusqu'à sa validation. À la fin, la maquette retenue (mobile et PC) et la page des choix sont dans
`feat/document-scanning/design/` : toutes les sous-étapes d'interface, Android (08–16) et PC (17–19), s'y conformeront.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : décisions D1 à D37 (surtout D2–D10, D12, D18, D22, D27, D28, D31,
   D36), « Contexte technique », « Règles du chantier ».
3. Ce fichier.
4. FairScan (`~/projects/android-apps/not-our-apps/FairScan`) : les écrans de `app/src/main/java/org/fairscan/app/ui/screens/`
   (`camera/`, `crop/`, `document/`, `export/`, `settings/` dont `OcrLanguagesScreen.kt`, `ResumeScanScreen.kt`) et les captures de
   `metadata/en-US/images/phoneScreenshots/`.
5. Notes Android : `android/src/main/res/layout/overview_tabs.xml`, la vue d'ensemble (`presentation/activity/main/MainActivity.kt` et
   ses fragments), la carte d'une note (`BaseNoteVH` et son layout), l'éditeur (`presentation/activity/note/EditActivity.kt`, layouts
   `activity_edit*`).
6. App PC : `archive/design/app-linux/maquette.html` (menu de gauche, colonne, onglets de l'éditeur, faite pour l'ancien chantier de
   design), `desktop/src/main/kotlin/com/klaver/notes/desktop/main/NavigationMenu.kt`.
7. Ardoise : les ressources `ardoise_*` de `../commons/commons/src/main/res/` (couleurs, dimensions, styles de texte), le thème Compose
   `../commons/commons/src/main/kotlin/com/klaver/commons/compose/theme/` et les composants `compose/components/ardoise/`.
8. Le skill `artifact-design`, avant d'écrire l'artefact.

## Contexte utile

- D22 : un seul artefact HTML ; pour chaque écran, **plusieurs designs différents** (deux à quatre), côte à côte, aux tokens d'Ardoise,
  en clair et en sombre. La carte d'un document dans les listes est décidée ici, sur les deux apps.
- **Deux apps, deux parties de l'artefact** (demande de l'utilisateur) :
  - **app mobile**, à la largeur d'un téléphone ;
  - **app PC**, à la taille d'une fenêtre de bureau, dans le cadre réel de l'app : menu de gauche, colonne des notes, onglets de
    l'éditeur, comme `archive/design/app-linux/maquette.html`. On montre aussi la fenêtre étroite (menu replié en icônes, éditeur à la
    place de la colonne).

  Les designs du PC ne sont pas une copie agrandie du mobile. Ils suivent les usages de l'app PC (souris, clavier, glisser-déposer,
  onglets, menus du clic droit) tout en restant dans la même famille visuelle que le mobile.
- D18 : sur Android, les écrans des documents et du scan seront en Compose, habillés en Ardoise. La vue d'ensemble (grille, cartes) reste
  en Views : le design de la carte doit pouvoir se faire avec `BaseNoteVH`.
- Exemples de contenu inventés seulement (aucune donnée réelle de l'utilisateur). Aucune capture de l'écran du PC ni du téléphone.
- **Parallélisme (D37)** : pendant ces itérations, 02 puis 03 tournent dans un worktree à côté du dépôt. Ne toucher ni au build ni au
  code (`android/`, `desktop/`, `shared/`, `../commons`) : seulement `feat/document-scanning/design/` et ce fichier.
- Publication : par l'outil Artifact (artefact privé par défaut), republié à la même URL à chaque itération (même chemin de fichier).
  Si cet outil manque au sous-agent, il écrit le fichier HTML et le dit dans son rapport : l'orchestrateur le publie.

## Tâches

1. Lire ce qui précède.
2. Écrire l'artefact, en deux parties : **app mobile** et **app PC**. Pour chaque écran, deux à quatre designs différents, côte à côte,
   aux tokens d'Ardoise, en clair et en sombre.

   **App mobile** (largeur d'un téléphone) :
   1. le sélecteur Notes | Listes | Documents et la **carte** d'un document (vignette, nombre de pages, labels…) dans la grille ;
   2. le flux de scan : caméra (détection, déclenchement, compteur de pages), recadrage avec loupe, revue des pages (ordre, rotation,
      mode de couleur, suppression, ajout) ;
   3. l'éditeur de document : titre, texte, pages, ajout de pages (caméra, galerie, PDF), menu d'export (D8) avec le choix de la qualité
      (Basse, Équilibrée, Haute, D31) ;
   4. le réglage des langues OCR : langues embarquées, langues téléchargeables, taille, progression, suppression ;
   5. le réglage de la qualité d'export par défaut (D31) ;
   6. les états : document vide, PDF importé, page en cours de traitement, OCR en cours, page « OCR à refaire » (D25), document masqué,
      erreurs (caméra refusée, langue non téléchargée), refus de synchro « mettez à jour l'app » sur l'écran « Appareils » (D15).

   **App PC** (fenêtre de bureau, dans le cadre réel de l'app, et en fenêtre étroite) :
   1. l'entrée « Documents » du menu de gauche, après « Listes » (D6), avec son compte ;
   2. la colonne et la **carte** d'un document ;
   3. la visionneuse dans un onglet de l'éditeur (D9) : miniatures, pleine page, titre, texte, labels, pages de PDF importé ;
   4. le retravail d'une page (D10) : ordre, suppression, rotation, mode de couleur, recadrage manuel avec loupe sur l'original,
      quadrilatère proposé ;
   5. l'import d'images et de PDF : bouton, et glisser-déposer sur la fenêtre ou dans un document ;
   6. « Ouvrir avec l'app par défaut » et « Exporter en PDF », avec le choix de la qualité ; le réglage de la qualité par défaut ;
   7. les états : document vide, PDF importé, page « OCR à refaire » (en attente du téléphone), document masqué, refus de synchro
      « mettez à jour l'app » sur l'écran « Appareils ».
3. Proposer, dans l'artefact, des réponses aux points que la spec laisse au design, pour que l'utilisateur tranche :
   - reprise d'un scan interrompu (`ResumeScanScreen` de FairScan) : à garder ou non, et sous quelle forme ;
   - point d'entrée du scan : bouton de l'onglet Documents, éditeur, ou les deux ; ce que fait le bouton d'ajout de l'onglet ;
   - où se fait la revue des pages : à la fin du scan, dans l'éditeur, ou les deux ;
   - sur le PC, le texte du document : modifiable dans la visionneuse, ou en lecture seule (D9 dit « pages, texte, labels ») ;
   - comment se montrent les pages d'un PDF importé (D4, D36) mêlées aux pages scannées ;
   - où apparaissent les documents hors de l'onglet (labels, archive, corbeille, rappels, résultats de recherche) sur les deux apps.
4. Publier, puis s'arrêter (voir « Actions de l'utilisateur »). À chaque reprise, l'orchestrateur transmet les remarques : faire une
   nouvelle version, publiée à la même URL, jusqu'à la validation.
5. Après la validation, écrire et committer deux fichiers :
   - `feat/document-scanning/design/maquette.html` : le design retenu, écran par écran, en clair et en sombre, en deux parties (app
     mobile, app PC) ;
   - `feat/document-scanning/design/design.md` : pour l'app mobile puis pour l'app PC, écran par écran, ce qui est retenu, ce qui a été
     écarté et pourquoi. Il donne aussi les réponses aux points de la tâche 3 et le lien de l'artefact.

## Hors périmètre

Tout code (`android/`, `desktop/`, `shared/`, `../commons`) ; le build (02, 03).

## Conditions de succès

- L'utilisateur a validé le design ; ses mots sont rapportés dans « Notes du sous-agent ».
- `feat/document-scanning/design/maquette.html` et `design.md` existent, avec une partie **app mobile** et une partie **app PC**. Ils
  couvrent chaque écran et chaque état listé dans la tâche 2 pour les deux apps, et les points de la tâche 3. `design.md` donne le lien
  de l'artefact.
- L'utilisateur a validé explicitement les designs du PC, pas seulement ceux du mobile.

## Actions de l'utilisateur

Itérations sur le design. À chaque version publiée, le sous-agent s'arrête avec un rapport « en partie » qui donne le lien de
l'artefact et une liste numérotée de ce qu'il faut décider : pour chaque écran de l'app mobile puis de l'app PC, quelle variante garder
ou quoi changer, et les points de la tâche 3. L'orchestrateur la présente à l'utilisateur et reprend ce sous-agent avec ses réponses. On recommence jusqu'à la validation.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous.
- Committer seulement ses fichiers (`feat/document-scanning/design/`, ce fichier, sa ligne du tableau) : `docs: design des documents et
  du scan`, message en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, ce qui a été validé) ; 2. documentation faite ; 3. on peut
  passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
