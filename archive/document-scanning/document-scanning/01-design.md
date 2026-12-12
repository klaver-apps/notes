# 01 Design

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : —. Statut : tableau de la spec.

## Objectif

Avant d'écrire une ligne d'interface, avoir un design de chaque écran des documents et du scan validé par l'utilisateur, **pour l'app
mobile (Android) et pour l'app PC (Linux)**. Les maquettes couvrent les deux apps : chaque écran et chaque état de l'une et de l'autre,
pas seulement ceux du téléphone. On y arrive par un artefact HTML qui montre plusieurs designs de chaque écran, et des itérations avec
l'utilisateur jusqu'à sa validation. À la fin, la maquette retenue (mobile et PC) et la page des choix sont dans
`archive/document-scanning/design/` : toutes les sous-étapes d'interface, Android (08–16) et PC (17–19), s'y conformeront.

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
7. Design commun : les ressources `ardoise_*` de `../commons/commons/src/main/res/` (couleurs, dimensions, styles de texte), le thème Compose
   `../commons/commons/src/main/kotlin/com/klaver/commons/compose/theme/` et les composants `compose/components/ardoise/`.
8. Le skill `artifact-design`, avant d'écrire l'artefact.

## Contexte utile

- D22 : un seul artefact HTML ; pour chaque écran, **plusieurs designs différents** (deux à quatre), côte à côte, aux tokens du design commun,
  en clair et en sombre. La carte d'un document dans les listes est décidée ici, sur les deux apps.
- **Deux apps, deux parties de l'artefact** (demande de l'utilisateur) :
  - **app mobile**, à la largeur d'un téléphone ;
  - **app PC**, à la taille d'une fenêtre de bureau, dans le cadre réel de l'app : menu de gauche, colonne des notes, onglets de
    l'éditeur, comme `archive/design/app-linux/maquette.html`. On montre aussi la fenêtre étroite (menu replié en icônes, éditeur à la
    place de la colonne).

  Les designs du PC ne sont pas une copie agrandie du mobile. Ils suivent les usages de l'app PC (souris, clavier, glisser-déposer,
  onglets, menus du clic droit) tout en restant dans la même famille visuelle que le mobile.
- D18 : sur Android, les écrans des documents et du scan seront en Compose, habillés avec le design commun. La vue d'ensemble (grille, cartes) reste
  en Views : le design de la carte doit pouvoir se faire avec `BaseNoteVH`.
- Exemples de contenu inventés seulement (aucune donnée réelle de l'utilisateur). Aucune capture de l'écran du PC ni du téléphone.
- **Parallélisme (D37)** : pendant ces itérations, 02 puis 03 tournent dans un worktree à côté du dépôt. Ne toucher ni au build ni au
  code (`android/`, `desktop/`, `shared/`, `../commons`) : seulement `archive/document-scanning/design/` et ce fichier.
- Publication : par l'outil Artifact (artefact privé par défaut), republié à la même URL à chaque itération (même chemin de fichier).
  Si cet outil manque au sous-agent, il écrit le fichier HTML et le dit dans son rapport : l'orchestrateur le publie.

## Tâches

1. Lire ce qui précède.
2. Écrire l'artefact, en deux parties : **app mobile** et **app PC**. Pour chaque écran, deux à quatre designs différents, côte à côte,
   aux tokens du design commun, en clair et en sombre.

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
   - `archive/document-scanning/design/maquette.html` : le design retenu, écran par écran, en clair et en sombre, en deux parties (app
     mobile, app PC) ;
   - `archive/document-scanning/design/design.md` : pour l'app mobile puis pour l'app PC, écran par écran, ce qui est retenu, ce qui a été
     écarté et pourquoi. Il donne aussi les réponses aux points de la tâche 3 et le lien de l'artefact.

## Hors périmètre

Tout code (`android/`, `desktop/`, `shared/`, `../commons`) ; le build (02, 03).

## Conditions de succès

- L'utilisateur a validé le design ; ses mots sont rapportés dans « Notes du sous-agent ».
- `archive/document-scanning/design/maquette.html` et `design.md` existent, avec une partie **app mobile** et une partie **app PC**. Ils
  couvrent chaque écran et chaque état listé dans la tâche 2 pour les deux apps, et les points de la tâche 3. `design.md` donne le lien
  de l'artefact.
- L'utilisateur a validé explicitement les designs du PC, pas seulement ceux du mobile.

## Actions de l'utilisateur

Itérations sur le design. À chaque version publiée, le sous-agent s'arrête avec un rapport « en partie » qui donne le lien de
l'artefact et une liste numérotée de ce qu'il faut décider : pour chaque écran de l'app mobile puis de l'app PC, quelle variante garder
ou quoi changer, et les points de la tâche 3. L'orchestrateur la présente à l'utilisateur et reprend ce sous-agent avec ses réponses. On recommence jusqu'à la validation.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous.
- Committer seulement ses fichiers (`archive/document-scanning/design/`, ce fichier, sa ligne du tableau) : `docs: design des documents et
  du scan`, message en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, ce qui a été validé) ; 2. documentation faite ; 3. on peut
  passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

**Version 1 (2026-11-21)** : artefact publié, <https://claude.ai/artifact/LuDyV3pujAD6VTJK5tKzJG>, depuis
`archive/document-scanning/design/maquette.html` (republier ce même chemin à chaque version, pour garder l'URL). En attente des choix de
l'utilisateur ; rien n'est committé tant que le design n'est pas validé.

- Lu : `CLAUDE.md`, `AGENTS.md`, la spec, les écrans de FairScan (`camera/`, `crop/`, `document/`, `export/`, `settings/`,
  `ResumeScanScreen.kt`) et ses quatre captures `metadata/`, `overview_tabs.xml`, `activity_main.xml`, `recycler_base_note.xml`,
  `activity_edit.xml` et `EditActivity` (barres), `MainActivity.updateHeader` (le sélecteur n'est que sur l'accueil et les notes
  masquées ; étiquettes, archives, rappels et recherche mêlent les types), `archive/design/app-linux/maquette.html`,
  `NavigationMenu.kt`, les jetons du design commun de `../commons` (couleurs clair et sombre, dimensions, typographie).
- Contenu de l'artefact : app mobile M1 à M11 (accueil et carte, caméra, recadrage, revue, éditeur avec page ouverte et feuille
  d'ajout, export, langues OCR, qualité par défaut, états de l'éditeur, indicateurs de page, autres états dont caméra refusée,
  langue non téléchargée, appareils), app PC P1 à P7 (colonne et carte, visionneuse, retravail, import, export et paramètres,
  fenêtre étroite, états), puis les six points « À trancher » de la tâche 3 et la liste des choix mineurs. Deux à quatre variantes
  par écran, une marquée « Proposée ». Sélecteur Auto / Clair / Sombre / Les deux pour les maquettes.
- Fabrication : page HTML sans bibliothèque ; les maquettes sont générées par le script en bas du fichier (fonctions `pg`, `P`, `W`,
  `side`, `column`, tableau `SCREENS`, `QUESTIONS`, `MINOR`) : pour une nouvelle version, modifier ce script dans
  `maquette.html`. Icônes : tracés Material Symbols repris des `ardoise_ic_*` de Commons (plus `flash_on`, `crop`, `auto_fix`,
  `download`, `rotate_*`, `devices`, `cloud_off` d'autres jeux Apache 2.0 présents sur le disque, faute d'équivalent dans Commons).
  Jetons : ceux du design commun (accent menthe), clair et sombre.
- Vérification : rendu de mon propre fichier avec `chromium --headless` (pas une capture d'écran du bureau), qui a montré deux
  défauts corrigés avant publication (pages dessinées en `cqw` sur le conteneur lui-même ; classe `stack` en double).
- Écart : le type d'artefact « Design » (toile) proposé par l'outil n'a pas été pris, parce que la sous-étape demande un fichier
  `maquette.html` dans le dépôt, republié à la même URL.

**Version 2 (2026-11-21)**, même URL. Les réponses de l'utilisateur à la version 1 sont recopiées ci-dessous, mot pour mot (texte
transmis par l'orchestrateur) :

> M1 : garde "A Haut de la première page" et retire les autres. M2 : supprime C et remplace la par un melange de A et B en prenant
> tout de A et en rajoutant la visulisation de plusieurs pages comme B et garde le meme buton importer photo de B. M3 : on garde
> "B Loupe dans un coin, poignées au milieu des bords" et retire l'autre option; change l'icone du bouton détecter car on dirait une
> feature "enhance". M4 : garde "A Page en grand et bande" et retire les autres. M5 : garde "B Pages d'abord" pour la mise en page,
> garde le menu ajouter de "E Ajouter des pages". M6 : retire A et fait une nouvelle variante de "B Écran d'export" appelé B2 et qui
> aura un menu déroulant pour le choix de la qualité pour ne pas prendre la moitié de l'écran. M7 : garde "A Trois groupes" et retire
> les autres et racourcie la description dans le menu. M8 : garde "A Ligne et dialogue " et retire les autres. M9 : je valide.
> M10 : garde "B Sous la vignette". M11 : je valide.
> P1 : en mode grille met "A Bandeau du haut de page", en mode liste met "C Vue en liste". P2 : en mode édition du PDF je veut le
> meme editeur que "A Bande de miniatures et page en grand" sinon je prefere "C Lecteur et panneau" en mode lecture mais ajouter plus
> d'espace pour la note sur la droite et la possibilité de zoomer dans le PDF; en mode lecture on ne doit pas voir les boutons
> rogner/enhance/delete, uniquement voir un bouton pour entrer dans le mode édition; ajoute une nouvelle visualisation pour ces 2
> modes. P3 : garde "A Dans l'onglet". P4 : garde "A Deux zones de dépôt". P5 : je valide le dialogue; met le bouton exporter dans
> le menu trois petit point car ce n'est pas une feature utilisé frequement. P6 : modifie en fonction de mes retours précédents.
> P7 : 2 PDF importé : n'affiche pas le texte OCR par défaut; 3 Page « texte à refaire » : ne met pas de message; 4 Document
> masqué : adapte en fonction de mes retours précedents. Pour tous les nouveaux écrans demandés ou modifiés : titre de la maquette
> sur fond bleu.

Ce qui a changé :

- Les variantes écartées sont retirées. Les titres sur fond bleu marquent ce qui est nouveau ou modifié. Les badges « Retenue »
  (choix de l'utilisateur), « Proposée » (ma recommandation) et « Validé » (écran entier) sont ajoutés.
- M2 C (nouvelle) : tout de A, plus la bande des pages et le bouton d'import en icône de B. M3 B : « Détecter » prend l'icône
  `document_scanner`, et P3 aussi. M5 E est refaite sur la mise en page B. M6 B2 (nouvelle) : la qualité dans un menu déroulant,
  montré fermé et ouvert. M7 : description raccourcie (même texte dans M11 3).
- Les états validés M9, et M10 B, sont adaptés à la mise en page « Pages d'abord ».
- P2 est refait en deux modes. Le **mode lecture** est montré par défaut : pages, zoom, panneau de 340 px (titre, étiquettes,
  texte modifiable, texte reconnu replié), et seulement « Modifier les pages ». Le **mode édition** est l'ancienne A, avec
  « Ajouter des pages… » et « Terminé ». « Exporter en PDF » passe dans le menu ⋮ (P5, nouveau cadre), et le dialogue P5 B est
  validé. P4 et le dialogue sont montrés sur le mode lecture. P6 est refait (lecture et édition en fenêtre étroite). P7 2 n'affiche
  plus le texte reconnu, P7 3 n'a plus de message, et P7 4 montre la carte A et le document ouvert en lecture.
- Q1 à Q6 et les choix mineurs restent dans « À trancher » : l'utilisateur n'y a pas répondu. Q3 et Q4 sont précisés pour la
  mise en page B et le mode lecture.
- Pour la version suivante, modifier le script en bas de `maquette.html` (tableaux `SCREENS`, `QUESTIONS`, `MINOR`). Les vieilles
  constructions de la version 1 y sont encore, même quand elles ne servent plus.

**Version 3 (2026-11-21)**, même URL. Les réponses de l'utilisateur à la version 2, mot pour mot :

> M2 : je valide "C A, avec la bande des pages de B". M3 : je valide "B Loupe dans un coin, poignées au milieu des bords".
> M5 : je valide "E Ajouter des pages". M6 : je valide B2. M7 : je valide. M9 : je valide. M10 : je valide.
> P2 : Mode édition: je valide ; Mode lecture: essaye de mettre le bouton edit en bas à gauche de la visionneuse. P3 : je valide.
> P4 : je valide. P5 : je valide. P6 : A Document ouvert : met le bouton ajouter de pages visible et met le bouton edit comme je
> lai dit plus haut. P7 : 2 PDF importé : retire "Les pages d'un PDF importé restent telles quelles" qui est par dessus un autre
> texte ; 3 Page « texte à refaire » : retire complettement l'indicateur. Comme pour avant update en fonction de mes retours et cette
> fois ci met les titres en violet pour les elements modifiés.

Ce qui a changé :

- M2 C, M3 B, M5 E, M6 B2, M7, M9, M10, P2 édition, P3 : validés. Les variantes écartées (M2 A et B, M6 B) sont retirées, et le
  fond bleu de la version 2 aussi. Les titres modifiés dans cette version sont en violet.
- P2 lecture : « Modifier les pages » est en bas à gauche de la visionneuse, le zoom (− 100 % +) en bas à droite ; la barre du
  haut n'a plus le bouton. Le même changement est reporté partout où le mode lecture apparaît : P4, P5 (menu ⋮ et dialogue),
  P6 A et P7 4, tous en violet. En P7 1 (document vide), il n'y a pas de bouton.
- P6 A : en édition, « Ajouter des pages… » reste visible dans la barre. P7 2 : la bulle est retirée. P7 3 : la pastille est
  retirée, la page se montre comme les autres.
- Restent sans réponse et dans « À trancher » : M5 D, l'ordre des pages dans l'éditeur, P5 C (qualité par défaut dans les
  paramètres du PC), P6 A, P7 2 à 4 (modifiés), Q1 à Q6, les choix mineurs.

**Version 4 (2026-11-21)**, même URL. Les réponses de l'utilisateur à la version 3, mot pour mot :

> P2 : L Mode lecture : met juste l'icone editer et quand on le survol il s'étend pour afficher son texte: update sur les autres
> vues également. P7 : 2 PDF importé: je valide ; 3 Page « texte à refaire » : je valide. update les vues ; les nouvelles modifs
> auront un titre orange ; replie les vues que tu n'a pas modifier pour que je perde moins de temps à chercher les modifs.
> Q1: Pas de reprise : chaque page est enregistrée dans le document dès la photo prise ; rien à reprendre. Q2: Bouton « Nouveau
> document » : ouvre une feuille Scanner / Images / PDF. Q3: Les deux. Q4: Modifiable. Q5: Un bloc. Q6: Mêlés aux notes et listes.

Ce qui a changé :

- PC, mode lecture : le bouton d'édition en bas à gauche n'est plus qu'une icône (`edit`), qui s'étend au survol ou au focus
  clavier pour afficher « Modifier les pages » (vrai survol en CSS dans la maquette, `.edfab`). P2 L le montre au repos et au survol.
  Le même changement est reporté sur P4, P5 (menu ⋮ et dialogue), P6 A et P7 4.
- Q1, pas de reprise : la revue M4 se termine par « Terminé » au lieu d'« Enregistrer », puisque les pages sont déjà dans le
  document. Q2 : le bouton flottant de l'onglet Documents devient « Nouveau document » (icône `add`) et ouvre une feuille
  Scanner / Images de la galerie / Fichier PDF (M1, nouveau cadre), de même dans les notes masquées (M11 1).
- Q1 à Q6 passent dans une section « Décidé », avec le choix de l'utilisateur. La section « À trancher » garde R1 (M5 D),
  R2 (l'ordre des pages dans l'éditeur du téléphone), R3 (P5 C) et les choix mineurs.
- Le violet de la version 3 est retiré ; les titres modifiés dans cette version sont en orange. Les écrans sans changement sont
  repliés (`<details>`), et dans un écran modifié, les variantes sans changement le sont aussi.

**Version 5 (2026-11-21)**, même URL. Les réponses de l'utilisateur à la version 4, mot pour mot :

> M1 : A Haut de la première page, bouton « Nouveau document » : je valide. M4 : A Page en grand et bande : je valide.
> M11 : 1 Document masqué : je valide. P2 : L Mode lecture : je valide. P4 : A : Deux zones de dépôt : je valide.
> P5 : Menu ⋮ du document : je valide ; B Dialogue d'export : met un selecteur a bulle comme dans le menu principale avec
> note/lists/documents. P6 : A Document ouvert : je valide. P7 : 4 Document masqué : je valide.
> À trancher : R1 · M5 D · une page ouverte, sur le téléphone : La garder ; R2 · Ordre des pages dans l'éditeur du téléphone :
> Appui long et glisser ; R3 · P5 C · qualité par défaut dans les paramètres du PC : La garder. Nouvelle couleur pour les modifs :
> rouge.

Ce qui a changé :

- P5 B : la qualité du dialogue d'export est un sélecteur à segments Basse | Équilibrée | Haute, du même style que le sélecteur
  Notes | Listes | Documents ; la ligne dessous donne la taille de la qualité choisie. C'est le seul titre en rouge.
- R1 (garder M5 D), R2 (appui long et glisser dans la bande du haut) et R3 (garder P5 C) passent dans « Décidé ». Tous les
  autres écrans sont validés et repliés, et le fond orange est retiré.
- « À trancher » ne garde que les choix mineurs. Restent à valider : P5 B et ces choix mineurs.

**Validation (2026-11-21)**. Les mots de l'utilisateur : « Dialogue d'export, qualité en segments : je valide / je valide les choix a
trancher, l'agent devra télécharger la maquette dans le repo ».

- J'ai relu l'artefact publié (version 5) : `archive/document-scanning/design/maquette.html` en est bien la source, au même octet près.
- J'ai figé la maquette : tous les écrans sont ouverts, sans couleur de modification ni repli. Le titre dit « Design validé », la
  section des choix mineurs dit « validés ». Je l'ai republiée à la même URL (version 6, « Version finale »).
- `archive/document-scanning/design/design.md` décrit le design retenu, écran par écran, pour l'app mobile puis l'app PC, avec ce qui a
  été écarté et pourquoi, les décisions Q1–Q6 et R1–R3, les choix mineurs validés et le lien de l'artefact. C'est la référence des
  sous-étapes 08 à 19, qui ne voient pas ces échanges.
- Pour la suite :
  - Q1 (pas de reprise de scan, pages enregistrées dès la photo prise) touche 10 et 11 : pas de `ResumeScanScreen`.
  - Q2 remplace le bouton « Scanner » de l'onglet par « Nouveau document » et sa feuille (08).
  - Le PC a deux modes, lecture et édition (18, 19).

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Version 1 : les décisions à prendre sont listées dans le rapport « en partie » (une par écran, puis Q1 à Q6 de l'artefact). Aucune
question ne bloque.

Toutes ont reçu une réponse entre les versions 1 et 5 (voir « Notes du sous-agent » et `design/design.md`). Il n'en reste aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

**Tous validés par l'utilisateur le 2026-11-21** (liste finale dans `design/design.md`, section « Choix mineurs validés »).

Version 1 (aussi en bas de l'artefact, tableau `MINOR` du script) :

- Caméra, recadrage et refus de la caméra toujours sombres, quel que soit le thème (la photo se juge mieux sur fond sombre).
- Icône des documents : `description` dans le menu du PC et sur la carte ; `document_scanner` pour le bouton « Scanner ».
- Carte : le texte du document s'il y en a, sinon le début du texte reconnu, en gris ; badge « PDF » si le document contient un PDF
  importé.
- Sur le téléphone, « Exporter » est l'icône « partager » de la barre du haut de l'éditeur.
- Bouton de la colonne du PC : « Importer… » plutôt que « Nouveau document ».
- Tailles de fichier et raccourcis clavier (Ctrl E, Ctrl Maj O, Ctrl Maj ←/→) : propositions à vérifier en 14, 15 et 18.

Ajoutés en version 2 :

- Icône de « Détecter » : `document_scanner` sur les deux apps.
- PC : un document s'ouvre toujours en mode lecture ; l'onglet d'un document en édition prend l'icône d'un crayon ; en mode
  lecture, le texte reconnu est replié sous le texte du document.

Ajouté en version 3 :

- PC, mode lecture : le bouton « Ajuster » du zoom a laissé la place à « Modifier les pages » ; ajuster à la largeur se fait par un
  clic sur la valeur du zoom.

Ajouté en version 4 :

- Icônes : `add` pour « Nouveau document », `photo_camera` pour « Scanner » dans les feuilles.
- M4 : « Terminé » ferme la revue et ouvre le document.
- PC : le bouton d'édition s'étend aussi au focus clavier, pas seulement au survol.
