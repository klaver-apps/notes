# Design des documents et du scan

Document de référence des sous-étapes d'interface du chantier [Documents et scan](../document-scanning.md) : Android (08 à 16) et PC
(17 à 19). Il a été validé par l'utilisateur le 2026-11-21, après cinq versions de l'artefact (sous-étape 01).

- **Maquette** : [`maquette.html`](maquette.html), publiée sur <https://claude.ai/artifact/LuDyV3pujAD6VTJK5tKzJG> (artefact privé). Elle
  montre chaque écran retenu, en clair et en sombre (sélecteur en haut de la page). Le fichier est la source de l'artefact : il n'a
  ni `<!doctype>` ni `<html>`, que l'outil de publication ajoute. Les maquettes sont générées par le script en bas du fichier : les
  tableaux `SCREENS` (écrans), `QUESTIONS` et `QUESTIONS_R` (décisions), `MINOR` (choix mineurs).
- **Codes** : M1 à M11 pour l'app mobile, P1 à P7 pour l'app PC. Les sous-étapes les citent.
- **Tokens** : ceux du design commun (`../commons`, accent menthe dans la maquette ; l'app suit l'accent de l'utilisateur). Ne recopier
  aucune valeur de la maquette dans le code : passer par le thème et les composants communs (Compose de Commons sur Android, D18 ;
  `desktop/…/ardoise` sur le PC).
- **Contenu** : tout ce que montre la maquette est inventé. Les tailles de fichier et les raccourcis clavier sont des propositions,
  à vérifier en 14, 15 et 18.

## Décisions

Les points que la spec laissait au design (tâche 3 de la sous-étape 01), et les trois questions qui en sont nées.

| #   | Sujet                                          | Décision                                                                                                                                                                                                    |
| --- | ---------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Q1  | Reprise d'un scan interrompu                   | **Pas de reprise** : chaque page est enregistrée dans le document dès la photo prise ; il n'y a rien à reprendre. Pas d'écran `ResumeScanScreen`, pas de bandeau. La revue M4 se termine par « Terminé ». |
| Q2  | Point d'entrée du scan                         | **Bouton flottant « Nouveau document »** de l'onglet Documents : il ouvre une feuille Scanner / Images de la galerie / Fichier PDF. L'éditeur ajoute des pages par sa feuille « Ajouter des pages » (M5 E). |
| Q3  | Où se fait la revue des pages                  | **Les deux** : la revue M4 à la fin du scan ; dans l'éditeur, la page ouverte (M5 D) et l'ordre des pages (R2).                                                                                             |
| Q4  | PC : texte du document dans la visionneuse     | **Modifiable**, comme le texte d'une note, y compris en mode lecture. Le texte reconnu (OCR) reste en lecture seule et copiable, sur les deux apps.                                                         |
| Q5  | PDF importé mêlé aux pages scannées            | **Un bloc** : le PDF se déplace en entier, les pages scannées vont avant ou après ; ses pages ne se pivotent, ne se recadrent ni ne changent de couleur (D4).                                                |
| Q6  | Documents hors de l'onglet                     | **Mêlés aux notes et listes**, avec la même carte : étiquettes, archives, corbeille, rappels, résultats de recherche ; sur le PC, dans les mêmes écrans du menu. Pas de filtre par type.                   |
| R1  | M5 D, une page ouverte sur le téléphone        | **Gardée** : toucher une page de l'éditeur l'ouvre en grand, avec ses outils et son texte reconnu.                                                                                                           |
| R2  | Ordre des pages dans l'éditeur du téléphone    | **Appui long puis glisser** dans la bande des pages, en haut de l'éditeur.                                                                                                                                  |
| R3  | Qualité d'export par défaut sur le PC (P5 C)   | **Gardée** : section « Documents » des paramètres du PC, comme M8 sur le téléphone.                                                                                                                         |

## App mobile (Android)

Les écrans des documents et du scan sont en Compose, habillés avec le design commun (D18) ; la vue d'ensemble et la carte restent en Views.

### M1 · Accueil : onglet Documents et carte (08)

- Troisième segment **Documents** à droite de Notes et Listes, dans le sélecteur de `overview_tabs.xml`.
- **Carte** (variante A) : elle se fait avec `BaseNoteVH`, sans rien de neuf. L'image 16:9 montre le **haut de la page 1**, avec un
  badge en bas à gauche (icône `description` et nombre de pages) et un badge « PDF » en bas à droite si le document contient un PDF
  importé. Le texte est celui du document s'il y en a, sinon le début du texte reconnu, en gris (`ink_tertiary`). Viennent ensuite
  les étiquettes et la ligne d'infos (rappel…), comme une note.
- **Bouton flottant « Nouveau document »** (icône `add`) : il ouvre une feuille « Nouveau document » à trois lignes (Scanner, icône
  `photo_camera` ; Images de la galerie ; Fichier PDF). Chacune crée le document.
- Écartées : B, pile de pages en portrait (carte trop haute, moins de documents à l'écran) ; C, sans image (on reconnaît moins vite
  un papier).

### M2 · Scan : caméra (10)

- Toujours **sombre**, quel que soit le thème.
- Variante C, retenue : en haut, fermer, le titre du document visé et la torche. Au milieu, l'aperçu avec le cadre de détection
  (accent clair), le message « Page détectée » et le déclencheur. Plus bas, une **bande des pages prises**, dont la dernière montre
  une roue tant qu'elle est en traitement. En bas, le bouton d'import en icône (`add_photo_alternate`) à gauche et
  **« Terminer · N »** à droite.
- Pas de capture automatique.
- Écartées : A, barre du bas avec la seule dernière page ; B, capture automatique. C reprend tout de A, plus la bande et le bouton
  d'import de B.

### M3 · Scan : recadrage avec loupe (11)

- Variante B, retenue, sur la photo d'origine et toujours sombre.
- **Poignées** aux quatre coins et au **milieu des bords**, pour tirer un bord entier.
- **Loupe fixe** dans le coin opposé au doigt, avec un réticule.
- Outils : Pivoter gauche et droite, **Détecter** (icône `document_scanner`, un cadre de document, pour ne pas faire penser à une
  amélioration de l'image), Image entière. Puis « Annuler » et « Appliquer ».
- Écartée : A, loupe au-dessus du doigt.

### M4 · Scan : revue des pages (11)

- Variante A, retenue. La page choisie est en grand, avec « 2 / 3 » au-dessus.
- Outils dessous : Gauche, Droite, Recadrer, Couleur, Supprimer.
- **Bande de toutes les pages** : glisser pour changer l'ordre, tuile « + » pour ajouter.
- En bas : « Scanner encore » et **« Terminé »**. Les pages sont déjà dans le document (Q1) : « Terminé » ferme la revue et ouvre le
  document.
- Écartées : B, grille ; C, page par page avec les filtres visibles.

### M5 · Éditeur de document (09)

- **B, Pages d'abord** : les barres sont celles de l'éditeur d'une note.
  - En haut : retour, épingler, exporter (icône `share`), plus d'options.
  - En bas : ajouter (`add_circle`), couleur | annuler, rétablir.
  - Les pages défilent en grand dans une bande horizontale en haut, avec « 1 / N » et « Ajouter des pages ». L'ordre se change par
    **appui long puis glisser** dans cette bande (R2).
  - Puis viennent le titre, les étiquettes et le texte du document.
  - Enfin, une ligne repliable « Texte reconnu des pages ».
- **D, une page ouverte** (R1) : toucher une page l'ouvre en grand (« Page 2 sur 4 »).
  - Outils : Gauche, Droite, Recadrer, Couleur, Supprimer.
  - Un panneau « Texte reconnu » se copie (bouton « Copier ») et indique la langue et la date de la reconnaissance.
- **E, Ajouter des pages** : feuille du bouton « ajouter » de la barre du bas, avec Scanner, Images de la galerie et Fichier PDF
  (« gardé tel quel, texte et liens compris »).
- Écartées : A, comme une note puis la grille des pages ; C, onglets Pages | Texte (cache l'un ou l'autre).

### M6 · Export (15)

- **B2**, un écran « Exporter », de haut en bas :
  - un aperçu (miniature, nombre de pages, « texte reconnu inclus », taille estimée) ;
  - le nom du fichier ;
  - le format, PDF | Images JPEG (sélecteur à segments) ;
  - la **qualité dans un menu déroulant** sur une ligne (« Équilibrée · ≈ 2,4 Mo »). Ouvert, le menu montre Basse, Équilibrée et
    Haute, avec la taille et l'usage de chacune ;
  - les boutons « Partager » (plein), « Enregistrer » (SAF) et « Ouvrir avec une autre app ».
- La qualité est préréglée par M8 (D31).
- Écartées : A, une feuille sur l'éditeur ; B, la qualité en trois lignes (prend la moitié de l'écran).

### M7 · Réglage : langues de reconnaissance (16)

- **A, trois groupes** : « Dans l'app » (Français, Anglais, « Incluse »), « Téléchargées » (taille, menu ⋮ pour supprimer),
  « À télécharger » (taille, icône de téléchargement).
- Un téléchargement en cours montre une barre, « 0,9 sur 2,0 Mo » et un bouton pour annuler.
- Description courte en haut : « Le texte est reconnu sur le téléphone, hors ligne. Les autres langues se téléchargent à la
  demande. »
- Toutes les langues présentes servent à la reconnaissance.
- Écartée : B, langues à cocher, avec une recherche.

### M8 · Réglage : qualité d'export par défaut (15)

- **A** : dans les réglages de Notes, une section « Documents » avec deux lignes, « Qualité d'export par défaut » et « Langues de
  reconnaissance du texte ».
- La première ouvre un dialogue à choix unique : Basse (légère, pour l'e-mail), Équilibrée (nette à l'écran), Haute (toute la
  netteté du scan), avec la taille par page.
- Écartée : B, sélecteur dans la page et interrupteur « Demander à chaque export ».

### M9 · États de l'éditeur (09, 13)

- **Document vide** : à la place des pages, une zone en pointillés « Aucune page », avec les boutons « Scanner » et « Importer » ;
  puis le titre et le texte (indications « Titre », « Texte »).
- **PDF importé** :
  - au-dessus des pages, le nom du PDF (« contrat-assurance.pdf · pages 1 à 12 », icône `picture_as_pdf`) ;
  - ses pages portent une étiquette « PDF », puis viennent les pages scannées ;
  - le PDF est un bloc (Q5) ;
  - le texte reconnu est replié.

### M10 · Indicateurs sur les pages (10, 12)

- **B, sous la vignette** : une ligne d'état sous chaque page concernée.
  - « 1 · texte à refaire » : icône `replay`, couleur `warning`.
  - « 2 · lecture du texte » : petite roue.
  - « 3 · traitement… » : petite roue, sur la photo pas encore traitée.
- Pendant la reconnaissance : « Texte : 1 page sur 3 », un bouton « Annuler » et une barre de progression sous la bande des pages.
- Écartée : A, voile sur la vignette et bandeau.

### M11 · Autres états (08, 10, 16, et la synchro)

- **Document masqué** :
  - les notes masquées (barre du haut classique, recherche, verrou) gagnent le segment **Documents** ;
  - un document masqué n'apparaît nulle part ailleurs ;
  - bouton flottant « Nouveau document ».
- **Caméra refusée** (écran sombre) :
  - icône, « Pas d'accès à l'appareil photo », « Notes en a besoin pour scanner. Les photos restent sur ce téléphone. » ;
  - bouton « Autoriser l'accès », qui devient « Ouvrir les réglages » après un refus définitif ;
  - « Importer des images à la place ».
- **Langue non téléchargée** : erreur sur la ligne de la langue (« Échec du téléchargement. Vérifiez la connexion, puis
  réessayez. », bouton « Réessayer »), et un message en bas.
- **Appareils, refus de synchro (D15)** :
  - sur la carte de l'appareil, « Synchronisation arrêtée » (couleur `warning`) ;
  - un bandeau `warning` « Mettez à jour Notes sur ce téléphone » ou « … sur le PC », selon l'appareil en retard ;
  - suivi de « Rien n'est perdu : la synchronisation reprendra après la mise à jour. »

## App PC (Linux)

Dans le cadre réel de l'app : menu de gauche, colonne, onglets de l'éditeur (fenêtre de 1280 × 760 dans la maquette).

### P1 · Menu et colonne des documents (17)

- Entrée **« Documents »** (icône `description`) dans le menu de gauche, après Listes, avec son compte (D6).
- La colonne s'intitule « Documents ». Son bouton plein est **« Importer… »** (icône `upload`) : le PC ne scanne pas (D23). Puis
  viennent la recherche « Rechercher dans les documents », le sélecteur grille | liste et le tri ; les sections « Épinglés » et
  « Autres ».
- **Mode grille** : carte A, comme sur le téléphone. Le bandeau d'image d'une note (96 px) montre le haut de la page 1, avec le
  badge du nombre de pages et le badge « PDF ». Suivent le titre, le texte (ou le texte reconnu en gris), les étiquettes et le
  rappel.
- **Mode liste** : lignes C, avec à gauche une miniature de la page 1, puis le titre, le début du texte et les étiquettes ; à
  droite, le nombre de pages, « PDF » et le rappel.
- Écartée : B, pile de pages.

### P2 · Visionneuse : mode lecture et mode édition (18, 19)

Un document s'ouvre dans un onglet, toujours **en mode lecture**.

- **Mode lecture** :
  - Barre du haut : annuler, rétablir | épingler, rappel, couleur | ouvrir avec l'app par défaut (`open_in_new`), menu ⋮. Pas de
    pivoter, recadrer, couleur ni supprimer.
  - À gauche, les pages défilent comme dans un lecteur de PDF.
  - En bas à gauche des pages, un bouton qui n'est qu'une **icône `edit`**. Au survol ou au focus clavier, il **s'étend pour
    afficher « Modifier les pages »** (classe `.edfab` de la maquette) et passe en mode édition.
  - En bas à droite, le zoom « − 100 % + ». Un clic sur la valeur ajuste à la largeur.
  - À droite, un **panneau de 340 px** avec la date et le nombre de pages, le titre, les étiquettes, le **texte du document,
    modifiable** (Q4), et une ligne repliée « Texte reconnu des pages ».
- **Mode édition** (l'onglet prend l'icône `edit`) :
  - Barre : annuler, rétablir | pivoter à gauche, à droite, recadrer, couleur (`auto_fix`), supprimer la page |
    **« Ajouter des pages… »**, **« Terminé »** (plein, ramène à la lecture), ⋮.
  - Sous la barre : titre, étiquettes, « 4 pages · modifié aujourd'hui à 09:12 ».
  - **Bande de miniatures** à gauche (104 px) : glisser pour changer l'ordre. Le clic droit ouvre le menu Pivoter à gauche
    (Ctrl Maj ←), Pivoter à droite (Ctrl Maj →), Retravailler la page… (Entrée), Copier le texte reconnu, Placer en premier,
    Enregistrer l'image…, Supprimer la page (Suppr).
  - La page choisie en grand, avec le zoom.
  - En bas, la zone de texte à deux onglets : « Texte du document » (par défaut) et « Texte reconnu · page N ».
- Écartées : B, comme une note avec la grille des pages ; C seul, lecteur et panneau sans mode d'édition. Le mode lecture reprend C,
  avec plus de place pour le texte et un zoom.

### P3 · Retravail d'une page (19)

- **A, dans l'onglet**, depuis le mode édition. La barre devient : fermer, « Retravailler la page 2 · original de la photo »,
  « Annuler », « Appliquer ».
- À gauche, la photo d'origine (fond sombre) avec le cadre, ses poignées et la loupe près du pointeur.
- À droite, un panneau de 260 px :
  - Cadre : « Détecter » (`document_scanner`, détection OpenCV classique, D10) et « Image entière ». Aide : glisser les coins ; les
    flèches déplacent le coin choisi d'un pixel.
  - Rotation : Gauche, Droite.
  - Couleur : Auto, Couleur, Gris, N&B, avec un aperçu de chacun.
  - Résultat : un aperçu.
- Écartée : B, grand dialogue avant / après.

### P4 · Import d'images et de PDF (17)

- Le bouton « Importer… » ouvre le sélecteur de fichiers du système.
- **Glisser-déposer, A : deux zones**, qui apparaissent pendant le glisser.
  - Sur la colonne, **« Nouveau document »** : les images deviennent des pages, dans l'ordre, et le PDF reste un bloc.
  - Sur l'onglet ouvert, **« Ajouter à « <titre> » »** : les pages s'ajoutent à la fin.
  - Un badge suit le pointeur (« 3 fichiers »). Aucune question après le dépôt.
- Écartée : B, un dépôt puis un dialogue.

### P5 · Exporter en PDF, ouvrir avec l'app par défaut (18)

- « Exporter », peu fréquent, est dans le **menu ⋮** du document : Exporter en PDF… (Ctrl E, devenu Ctrl Maj E : voir « Écarts décidés après la validation »), Enregistrer les pages en JPEG…,
  Ouvrir avec l'app par défaut (Ctrl Maj O), puis Archiver, Masquer, Mettre à la corbeille.
- « Ouvrir avec l'app par défaut » garde aussi son icône dans la barre. Le PDF va dans `PrivateTemp`, puis `xdg-open` (D9).
- **Dialogue « Exporter en PDF »** : le nom du fichier ; la **qualité en sélecteur à segments** Basse | Équilibrée | Haute, du même
  style que le sélecteur Notes | Listes | Documents ; une ligne qui donne la taille de la qualité choisie et dit que le texte
  reconnu est inclus (PDF cherchable). En bas, « Ouvrir avec l'app par défaut » à gauche, puis « Annuler » et « Exporter… », qui
  ouvre le sélecteur de fichiers du système.
- **C, paramètres** (R3) : section « Documents » des paramètres du PC. Elle contient « Qualité d'export par défaut » (sélecteur à
  segments, « Pour « Exporter en PDF » et « Ouvrir avec l'app par défaut » ») et « Demander la qualité à chaque export »
  (interrupteur).
- Écartée : A, menu du bouton « Exporter en PDF » avec la qualité.

### P6 · Fenêtre étroite (17, 18)

- Menu replié en icônes (60 px) ; l'éditeur prend la place de la colonne. Sans onglet ouvert, la colonne seule (B).
- **Mode lecture** : le même que P2, avec un panneau de 320 px et l'icône d'édition en bas à gauche, qui s'étend au survol.
- **Mode édition** : le même que P2. La barre perd épingler, rappel et couleur, mais **« Ajouter des pages… »** reste visible.

### P7 · États (17 à 19)

- **Document vide** : une zone en pointillés « Aucune page / Glissez ici des images ou des PDF, ou » et le bouton « Importer… »,
  avec « Les pages scannées avec le téléphone arrivent ici par la synchronisation. » Pas de bouton d'édition.
- **PDF importé**, en mode édition :
  - la bande est groupée, d'abord « PDF » (pages étiquetées « PDF »), puis « Scannées » ;
  - sur une page de PDF, pivoter, recadrer et couleur sont grisés ;
  - la zone de texte montre le texte du document ; le texte reconnu n'est pas affiché par défaut.
- **Page « texte à refaire »** (retravaillée sur le PC, D25) : **aucun indicateur**, la page se montre comme les autres. Le téléphone
  relira son texte en fond.
- **Document masqué** : dans l'écran des notes masquées (bouton « Verrouiller »), mêlé aux notes masquées avec la carte A ; ouvert en
  mode lecture. Sa miniature n'est jamais gardée en mémoire (`Thumbnails`, `keep = false`).
- **Appareils, refus « mettez à jour »** :
  - la carte de l'appareil indique « Synchronisation arrêtée » ;
  - un bandeau `warning` dit « Mettez à jour Notes sur le Pixel 7 » ou « … sur ce PC » ;
  - dans le menu, l'état de l'appareil passe à « À mettre à jour ».

## Choix mineurs validés

- Caméra, recadrage et refus de la caméra sont toujours sombres, quel que soit le thème.
- Icônes :
  - `description` pour les documents (menu du PC, carte) ;
  - `add` pour « Nouveau document » ;
  - `photo_camera` pour « Scanner » dans les feuilles ;
  - `document_scanner` pour « Détecter » ;
  - `edit` pour le mode édition du PC.
- Carte : le texte du document, sinon le début du texte reconnu en gris ; badge « PDF » si le document contient un PDF importé.
- Sur le téléphone, « Exporter » est l'icône « partager » de la barre du haut de l'éditeur.
- Le bouton de la colonne du PC est « Importer… », pas « Nouveau document ».
- PC :
  - un document s'ouvre toujours en mode lecture ;
  - l'onglet d'un document en édition prend l'icône d'un crayon ;
  - en lecture, le texte reconnu est replié sous le texte du document ;
  - le bouton d'édition s'étend au survol et au focus clavier ;
  - « Ajuster à la largeur » se fait par un clic sur la valeur du zoom.
- Tailles de fichier (Basse ≈ 150 Ko, Équilibrée ≈ 600 Ko, Haute ≈ 2 Mo par page) et raccourcis clavier (Ctrl E, devenu Ctrl Maj E ; Ctrl Maj O,
  Ctrl Maj ←/→, Entrée, Suppr) : propositions, à mesurer et vérifier en 14, 15 et 18.

## Écarts décidés après la validation

> Ajouté le 2026-12-10 (revue 22, D6). La validation du 2026-11-21 et `maquette.html` ne changent pas : cette section liste ce que
> l'utilisateur a décidé **depuis**, pendant les essais de 21b à 21g, avec la source. En cas de doute, c'est la décision la plus
> récente qui vaut. Les réponses aux questions Q1 à Q17 de la validation du 2026-12-06 sont dans
> [21e](../document-scanning/21e-corrections-choix.md) (les numéros de `choix-a-valider.md`, pas ceux de la table « Décisions »
> ci-dessus).

**Android**

- **M1** : la pastille du nombre de pages des cartes est **sombre, à 64 %**, comme sur le PC (Q8, A3 de 21e).
- **M2 · caméra** : après chaque photo, la page traitée s'affiche en grand **1,5 s** avec une animation, l'aperçu assombri, puis file
  dans la bande ; le déclencheur reste utilisable (10.2, A4 de 21e, A2 de 21f). « Terminer · N » est **grisé tant qu'il n'y a pas de
  page** (10.3, A5 de 21e). « Terminer » et le bouton de la galerie sont plus gros (A34 de 21b). La torche reste en contour (Q2).
- **Boutons et segments** : les boutons secondaires restent **pleins gris** du design commun (pas de contour, Q1) et les sélecteurs à
  segments à **piste pleine** (Q5) ; les groupes des langues restent en **cartes arrondies** (Q6) ; la feuille « Ajouter des pages »
  garde la couleur de l'éditeur (Q4).
- **M5 · éditeur** : le titre est en **gras** dans les notes, les listes et les documents (Q3, A1 de 21e). Une note, liste ou document
  **vide** laissé par un processus tué est supprimé au démarrage suivant (A6 de 21e).
- **M5 D · page ouverte** : plus de rangée d'outils sous la page ; un crayon « Edit » dans la **barre du haut, à gauche de
  « partager »**, ouvre la revue (M4) sur cette page (A23 et A25 de 21b). Le texte reconnu est **replié par défaut** partout, son
  panneau défile sur toute sa surface, avec une barre de défilement discrète ; « Copier » n'est visible que dans le panneau déplié ;
  « Page X sur N » ne se coupe jamais dans le titre (A30 et A32). On va à une page en tapant son numéro (A27).
- **PDF importé** : une page peut être **supprimée seule** (le PDF est réécrit sans elle, la dernière page retire le bloc ; un
  document sans page reste un document, prêt à recevoir des pages) ; les pages d'un PDF ne se pivotent toujours pas (P9 de 21c,
  A28). Un PDF joint à une **note** ou à une liste s'ouvre dans une **visionneuse de Notes** (en lecture, avec « Ouvrir avec une autre
  app » et le partage dans sa barre), sur les deux apps, et non plus directement dans l'app par défaut (A26 de 21b, P10 de 21c).
- **M11** : un cadenas « verrouiller » dans la barre des notes masquées (Q7, A2 de 21e) ; refus « mettez à jour » : bandeau
  `warning` « Mettez à jour Notes sur <appareil> » et « Rien n'est perdu… », sur les deux apps (Q9, C4 de 21e).
- **Notes masquées** : les documents ont leur **onglet** Notes | Listes | Documents sur les deux apps (Q12 de la validation : l'app
  d'aujourd'hui gardée, alors que la maquette P7 les mêle aux notes) ; ailleurs, ils restent mêlés aux notes (Q6 de la table).
- **Autres** : « Bin » / « Corbeille » partout (A5 de 21f) ; section Synchronisation avant Sauvegardes dans les réglages (A3 de
  21f) ; icônes à côté des entrées du menu ⋮ de l'accueil, points et « 2 / 5 » sous les images d'une note (21g).

**PC**

- **Raccourcis** : dans un document, **Ctrl+E = chasse fixe** (comme dans les notes) ; l'export en PDF est **Ctrl+Maj+E** (B2 de 21e).
  « Ajouter des pages… » devient l'icône seule quand l'onglet est étroit (B3). « Aller à la page » : Ctrl+G (P13).
- **Visionneuse** : zoom par défaut **plafonné à une page A4**, le bouton du zoom donne la pleine largeur ; panneau de droite
  **redimensionnable** (largeur gardée), texte reconnu **replié** par défaut ; numéro de page posé sur la page, bulles du zoom qui ne
  gênent plus le clic (P14, P15, P17 de 21c).
- **Import** : glisser des images ou des PDF sur la colonne des **Notes** montre aussi la zone « Nouveau document » (B1 de 21e) ;
  le glisser depuis le gestionnaire de fichiers marche partout (P6). Après un export, le message a « Ouvrir » (B1 de 21f).
- **Écrans gardés tels quels** (Q10, Q11, Q13) : icône « Désépingler » sans pastille d'accent, menu replié des notes avec un onglet
  ouvert, liste des documents centrée à 640 dp.
- **P7 · refus « mettez à jour »** : bandeau `warning` et état « À mettre à jour » dans le menu (Q9, C4 de 21e).

**Les deux apps**

- **Export** : un PDF exporté n'a **aucune métadonnée** (ni `Info`, ni XMP), un JPEG non plus ; un document qui n'est qu'un PDF
  importé **signé** sort tel quel, à l'octet près (P8 de 21c, C3 de 21e).
- **Synchro** : une progression **globale** (« 12 sur 48 · 3,2 Mo sur 40 Mo » et une barre) à la place du fichier en cours (21f C) ;
  une page retravaillée des deux côtés garde l'image la plus récente seule (C1 de 21e) ; un document de la corbeille que
  l'utilisateur modifie en sort (C2).
