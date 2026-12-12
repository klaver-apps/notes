# Choix à valider après les tests manuels

> **Fichier de travail, gardé pour mémoire.** Les réponses de l'utilisateur n'ont pas été cochées ici : la page locale de validation
> (skill `revue-choix`, 2026-12-06 et 08) les a enregistrées à part, puis elles ont été reportées dans
> [`21e`](document-scanning/21e-corrections-choix.md) (« Hors périmètre », « Réponses de l'utilisateur », « Résultat »), qui fait foi, et
> dans les lots A, B et C de 21e. La section « Réponses de l'utilisateur » ci-dessous les rassemble par numéro (reportées le
> 2026-12-10, revue 22, D9). Les cases `[ ]` des tableaux ne sont donc **pas** des choix en attente. Les lignes dont le texte n'est
> plus vrai portent une mention « Mis à jour … ».

Tous les choix de « Documents et scan » à valider, un tableau par sous-étape, avec des captures des images Roborazzi du dépôt.
Réponse (à l'origine) : cocher `[x]` = je valide ; laisser `[ ]` et écrire une note dans « Remarque » = à changer (pour les questions,
cocher la lettre choisie).

## Réponses de l'utilisateur

Bilan (21e, « Résultat ») : 228 choix des sous-étapes et 17 questions ; **181 choix validés d'office** (pré-tri), **31 par
l'utilisateur**, dont 12 « vraies questions » ; les choix 21e.C1 et 21e.C4 présentés ensuite : A et A, les dix autres de 21e validés
d'office.

| Numéro | Réponse | Suite |
|---|---|---|
| Q1 | **A** : garder le bouton `Secondary` plein gris du design commun | rien (B6 de 21e) |
| Q2 | **A** : torche en contour | rien |
| Q3 | titre en **gras** dans l'éditeur (notes, listes, documents), la puce « + Label » reste | A1 de 21e |
| Q4 | garder la feuille « Add pages » à la couleur de l'éditeur | rien |
| Q5 | **A** : garder la piste pleine des segments | rien (B6 de 21e) |
| Q6 | **A** : cartes arrondies | rien |
| Q7 | **A** : cadenas dans la barre des notes masquées | A2 de 21e |
| Q8 | **B** : pastille sombre, 64 % | A3 de 21e |
| Q9 (21e.C4) | **A** : bandeau « Mettez à jour Notes sur … » et état « À mettre à jour », sur les deux apps (choix 21e.C4 → A : le texte d'aujourd'hui) | C4 de 21e |
| Q10, Q11, Q12, Q13 | garder l'app d'aujourd'hui (icône « Désépingler », menu replié actuel, onglets Notes / Lists / Documents, liste centrée à 640 dp) | rien |
| Q14 | **A** : un agent du chantier reporte les séparateurs du design commun sur le PC | B5 de 21e (`checkArdoiseSources` vert) |
| Q15 | **A** : l'utilisateur lance `backup-e2e.sh --reset-phone` lui-même | fait (vert après P18 de 21c) |
| Q16 | garder (titre du premier fichier donné) | rien |
| Q17 | adresse du code source : `https://github.com/klaver-apps/notes` | `Credits.SOURCE_URL` rempli, ligne « Code source » des crédits |
| 10.2 | « vignette agrandie brève » après chaque photo | A4 de 21e (puis 1,5 s et animation : A2 de 21f) |
| 10.3 | « Finish » grisé tant qu'il n'y a pas de page | A5 de 21e |
| 06.1 (21e.C1) | une page retravaillée des deux côtés : **la plus récente seule** (choix 21e.C1 → A : la date du document, d'aujourd'hui) | C1 de 21e |
| 06.7 | un document modifié par l'utilisateur sur l'autre appareil sort de la corbeille ; la lecture du texte (OCR) ne l'en sort pas | C2 de 21e |
| 14.4 | PDF seul **signé** : à l'octet près ; tous les autres PDF nettoyés | C3 de 21e |
| 17.1 | glisser des fichiers sur l'écran Notes montre aussi la zone « Nouveau document » | B1 de 21e |
| 18.4 | Ctrl+E = chasse fixe, l'export PDF passe à Ctrl+Maj+E | B2 de 21e |
| 21c.1 | « Ajouter des pages… » en icône seule quand la place manque | B3 de 21e |
| 21c.8 | « Enregistrer l'image… » retire aussi les métadonnées des WebP | B4 de 21e |
| 21d.4 | barre de progression du design commun sans point ni écart, dans toutes les apps | C5 de 21e |
| 21b.5 | une note, liste ou document vide laissé par un processus tué est supprimé au démarrage suivant | A6 de 21e |
| 10.13, 11.3, 16.3, 16.12, 21c.9 | garder l'app d'aujourd'hui | rien |
| 16.5 | **A** (revue 22, 2026-12-09) : garder le comportement, corriger le texte | 22b (L3) : politique, site, 16, `documents-scan.md` |
| 02.6 | à changer (revue 22) : l'écran de démonstration Compose est retiré | 22b (L1), `cfe19894` |
| 14.7, 18.8 | texte périmé, à changer (revue 22, D9) | texte des lignes corrigé ci-dessous |

Les autres choix : validés (d'office ou par l'utilisateur), sans changement. Ceux que des décisions ou des essais ont ensuite
modifiés (08.3 par Q8, 09.5 par A23 et A25, 10.2 et 10.3, 14.4, 17.2 par B1, 18.1, 18.4, 18.9, 20b.7…) sont dans
[`design/design.md`](design/design.md), « Écarts décidés après la validation ».
## Questions

| Q | Question | Options | Recommandation | Capture | Remarque |
|---|----------|---------|----------------|---------|----------|
| Q1 | Boutons secondaires de la maquette en contour (Annuler, Scanner encore, Détecter, Image entière, Gauche, Droite). | [ ] A : garder le bouton `Secondary` plein gris du design commun<br>[ ] B : ajouter une variante en contour au design commun (toutes les apps) | Aucune | <img src="../../android/src/screenshots/CropScreenScreenshotTest/00_crop_light.png" width="110"> | |
| Q2 | Icône de la torche : contour ou pleine ? | [ ] A : contour, comme les autres icônes (actuel)<br>[ ] B : pleine, comme la maquette | A | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/02_first_photo_torch_light.png" width="110"> | |
| Q3 | Éditeur d'un document : titre en gras, sans puce « + Label », sans bouton de mise en forme (maquette). | [ ] A : garder l'éditeur des notes<br>[ ] B : suivre la maquette pour les documents<br>[ ] C : suivre la maquette pour les trois types | Aucune | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/02_pages_light.png" width="110"> | |
| Q4 | Feuille « Add pages » : couleur de l'éditeur ou `raised` comme la feuille « New document » ? | [ ] A : garder la couleur de l'éditeur<br>[ ] B : `raised` (maquette) | Aucune | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/08_add_pages_light.png" width="110"> | |
| Q5 | Sélecteurs à segments (PDF / JPEG, Notes / Lists / Documents) : piste pleine ou contour à séparateurs ? | [ ] A : garder la piste pleine du design commun<br>[ ] B : contour à séparateurs (change le composant de toutes les apps) | Aucune | <img src="../../android/src/screenshots/DocumentExportScreenTest/00_export_light.png" width="110"> | |
| Q6 | Écran des langues : groupes en cartes arrondies ou lignes à plat ? | [ ] A : cartes arrondies (actuel)<br>[ ] B : lignes à plat (maquette) | A | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | |
| Q7 | Cadenas « verrouiller » dans la barre des notes masquées du téléphone (maquette), s'il manque ? | [ ] A : l'ajouter<br>[ ] B : s'en passer | Aucune | <img src="../../android/src/screenshots/ScreenshotTests/hiddenNotes/00_notes.png" width="110"> | |
| Q8 | Pastille du nombre de pages sur Android : légère ou sombre ? | [ ] A : légère, 32 % (actuel)<br>[ ] B : sombre, 64 % (maquette, et PC) | Aucune | <img src="../../android/src/screenshots/DocumentsTabTest/00_documents_light.png" width="110"> | |
| Q9 | Refus « mettez à jour » de la synchro : bandeau et état « À mettre à jour » de la maquette ? | [ ] A : les faire sur les deux apps<br>[ ] B : garder la ligne de texte et « To check » | Aucune | — | |
| Q10 | Document épinglé sur le PC : épingle pleine sur pastille d'accent ou icône « Unpin » ? | [ ] A : pastille d'accent (maquette)<br>[ ] B : icône « Unpin » sans pastille (actuel) | Aucune | <img src="../../desktop/src/screenshots/DocumentViewer_read_light.png" width="220"> | |
| Q11 | Menu replié du PC avec un onglet ouvert : entrée Documents surlignée ou menu replié actuel ? | [ ] A : Documents surlignée, sans étiquettes (maquette)<br>[ ] B : menu replié actuel, commun aux notes | Aucune | <img src="../../desktop/src/screenshots/Main_narrow_tabs_light.png" width="220"> | |
| Q12 | Notes masquées du PC : documents mêlés aux notes ou onglets Notes / Lists / Documents ? Et bouton « Lock » ? | [ ] A : documents mêlés, sans onglets (maquette)<br>[ ] B : onglets Notes / Lists / Documents (actuel)<br>Bouton « Lock » de l'en-tête : [ ] oui [ ] non | Aucune | <img src="../../desktop/src/screenshots/Documents_hidden_light.png" width="220"> | |
| Q13 | Liste des documents du PC : pleine largeur ou centrée à 640 dp ? | [ ] A : pleine largeur (maquette)<br>[ ] B : centrée à 640 dp, comme Notes (actuel) | Aucune | <img src="../../desktop/src/screenshots/Documents_list_light.png" width="220"> | |
| Q14 | Séparateurs communs de Commons à reporter sur le PC (`checkArdoiseSources` rouge) : qui s'en charge ? | [ ] A : un agent de ce chantier (avec `ArdoiseButton.kt` et `ArdoiseFeedback.kt`)<br>[ ] B : la session qui a fait les commits de Commons<br>[ ] C : plus tard, la tâche reste rouge | Aucune | — | |
| Q15 | `backup-e2e.sh --reset-phone` (remet Notes à neuf sur le Pixel 7) : le lancer ? | [ ] A : tu le lances toi-même à la fin<br>[ ] B : on s'en passe | A, facultatif | — | |
| Q16 | Titre d'un import mêlé sur le PC : le premier fichier donné, même laissé de côté ? | [ ] A : garder (comme Android)<br>[ ] B : prendre le premier fichier importé | Aucune | <img src="../../desktop/src/screenshots/Documents_drop_light.png" width="220"> | |
| Q17 | Adresse du code source (`Credits.SOURCE_URL` vide : pas de ligne « Source code » dans les crédits). | [ ] A : à remplir avant de publier (adresse dans Remarque)<br>[ ] B : plus tard | Aucune | <img src="../../desktop/src/screenshots/Credits_light.png" width="220"> | |

## 01 Design

_Tout a été validé par l'utilisateur le 2026-11-21 (`design/design.md`, « Choix mineurs validés »)._

## 02 Build Android

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 02.1 | `zoomable` 2.12.0 au lieu de 2.16.0, pour rester en compileSdk 36. | — | [ ] | |
| 02.2 | Compose 1.11.1 dans toute l'app, tiré par `zoomable`. | — | [ ] | |
| 02.3 | `android.uniquePackageNames=false` pour tout le projet, à cause de LiteRT 1.4.1. | — | [ ] | |
| 02.4 | Cache des téléchargements du build dans `~/.gradle/notes-build-downloads/`. | — | [ ] | |
| 02.5 | `tessdata_fast` épinglé au commit du 2026-11-21 ; modèle à la racine des assets, langues dans `tessdata/`. | — | [ ] | |
| 02.6 | Écran de démonstration Compose gardé dans `src/debug` jusqu'aux vraies images. **Mis à jour le 2026-12-10** : les vraies images existent, l'écran est retiré (22b, L1). | — | [ ] | |
| 02.7 | `installLocalGitHooks` ignorée dans un worktree. | — | [ ] | |

## 03 Module de traitement d'images

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 03.1 | Module `:scan-core` à part, package `org.fairscan.imageprocessing` gardé. | — | [ ] | |
| 03.2 | OpenCV non aligné : 4.12.0 sur Android (pages de 16 Kio), 4.9.0 sur le PC. | — | [ ] | |
| 03.3 | Bibliothèque native OpenCV du PC non allégée (65 Mo). | — | [ ] | |
| 03.4 | OpenCV chargé au premier usage sur le PC, pas au démarrage. | — | [ ] | |

## 04 Modèle et bases

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 04.1 | Texte reconnu rangé dans un fichier par page (avec la position des mots), pas dans la base ; recherche par un index local refait depuis ces fichiers. | — | [ ] | |
| 04.2 | « OCR à refaire » est déduit, sans marque posée ; changer de langue ne relit rien tout seul. | — | [ ] | |
| 04.3 | Écrire le texte reconnu ne change pas la date de modification du document. | — | [ ] | |
| 04.4 | Fichiers des pages (texte `.json` compris) dans les dossiers existants `Images` et `Files`. | — | [ ] | |
| 04.5 | Une seule rotation gardée par page (le total). | — | [ ] | |
| 04.6 | Colonne `pages` avec le défaut `'[]'` aussi dans une base neuve. | — | [ ] | |
| 04.7 | Page du site sur les limites de synchro remplacée par une phrase et un conseil (restaurer une sauvegarde). | — | [ ] | |
| 04.8 | Repères de synchro d'un appareil migré vides jusqu'à la première synchro. | — | [ ] | |

_Laissés de côté : 04.2 (un PDF ne se coupe pas : remplacé depuis par la suppression d'une page de PDF, P9), 04.5 (fusionné avec 14.5), les choix valables « jusqu'à 06/07/09 » (périmés) et le nom d'un test._

## 05 Comportements par type

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 05.1 | Exports texte : une section « Page N » par page qui a un texte, mot « Page » non traduit. | — | [ ] | |
| 05.2 | JSON d'un document : champ `pageTexts` sans les pages ; réimporté, il donne une note (corps + texte des pages). | — | [ ] | |
| 05.3 | Doublons de documents : mêmes pages dans le même ordre, texte de chaque page et « OCR à refaire » compris. | — | [ ] | |
| 05.4 | Widget qui nommerait un document : traité comme une note disparue ; les liens entre notes peuvent viser un document. | — | [ ] | |

_Laissés de côté : 05.3 (option PDF masquée) et 05.6 (« Partager » sans PDF), périmés par 15._

## 06 Synchronisation

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 06.1 | Page retravaillée sur les deux appareils : les deux images sont gardées, comme deux pages qui se suivent. **Mis à jour le 2026-12-10** : seule l'image la plus récente est gardée (C1 de 21e). | — | [ ] | |
| 06.2 | Page supprimée d'un côté et retravaillée de l'autre : elle revient. | — | [ ] | |
| 06.3 | Note supprimée pour de bon pendant que l'autre appareil avait des changements non lus : elle revient (toutes les notes). | — | [ ] | |
| 06.4 | Texte lu des deux côtés pour la même page : celui qui vient de l'image affichée gagne. | — | [ ] | |
| 06.5 | Sur Android, fichiers d'une page retirée sur le PC supprimés dès la réception (le PC garde les siens un jour). | — | [ ] | |
| 06.6 | Refus « mettez à jour » : message fixe et réessais de plus en plus espacés, 5 s à 2 min (voir Q9). | — | [ ] | |
| 06.7 | Un texte lu en fond ne sort pas un document de la corbeille. | — | [ ] | |
| 06.8 | Mesure de 20 pages avec des pages inventées (88 Mo), sautée en Wi-Fi sans `--big-files`. | — | [ ] | |
| 06.9 | Page de dépannage du site : titre remplacé par les deux vrais messages de l'app. | — | [ ] | |
| 06.10 | Commandes d'essai de debug ajoutées sur le PC (`page …`, `data search`) et le téléphone (`document`, `page-*`, `search`). | — | [ ] | |
| 06.11 | `sync-e2e.sh` s'arrête tôt quand l'essai ne peut pas avoir lieu (pas de Wi-Fi, appairage en échec). | — | [ ] | |
| 06.12 | Essai par le câble sur le port 47231 pour écarter le réseau. | — | [ ] | |

_Laissés de côté : 06.13 et 06.14 (mesure Wi-Fi de 20 pages refaite le 2026-12-06, 7 sur 7 `ok`)._

## 07 Sauvegardes

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 07.1 | Document déjà connu et changé depuis la sauvegarde : celui de la sauvegarde s'ajoute à côté, sans fusion. | — | [ ] | |
| 07.2 | Une ancienne app qui restaure une sauvegarde récente en fait des notes sans pages, sans rien dire. | — | [ ] | |
| 07.3 | Fichiers des pages dans les dossiers existants `Images/` et `Files/` de l'archive. | — | [ ] | |
| 07.4 | Fichier de page absent de la sauvegarde : la page garde ce qui reste, ou est retirée s'il ne reste rien. | — | [ ] | |
| 07.5 | Corps de document de plus de 393 216 caractères : coupé à la limite à la restauration. | — | [ ] | |
| 07.6 | Fichier de page absent du téléphone : compté dans la notification « fichiers ignorés », qui revient à chaque sauvegarde. | — | [ ] | |
| 07.7 | Base nue restaurée : le PC rend titre et texte sans pages, Android garde les noms de pages. | — | [ ] | |
| 07.8 | `backup-e2e.sh` sans option crée puis supprime trois documents d'essai sur le Pixel 7. | — | [ ] | |
| 07.9 | Texte des pages restaurées cherchable tout de suite (index refait à la fin de la restauration). | — | [ ] | |

## 08 Android : onglet et cartes

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 08.1 | Plus de coche sur le segment choisi (Notes, Lists, Documents) : il se voit à sa couleur. | <img src="../../android/src/screenshots/DocumentsTabTest/00_documents_light.png" width="110"> | [ ] | |
| 08.2 | Barre de recherche de l'onglet Documents : « Rechercher dans vos documents ». | <img src="../../android/src/screenshots/DocumentsTabTest/00_documents_light.png" width="110"> | [ ] | |
| 08.3 | Appui long sur le bouton flottant : propose aussi « Nouveau document ». | <img src="../../android/src/screenshots/DocumentsTabTest/06_new_document_light.png" width="110"> | [ ] | |
| 08.4 | Image et texte reconnu d'un document masqué jamais gardés en cache mémoire. | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/04_hidden_light.png" width="110"> | [ ] | |

_Laissés de côté : 08.2 (lignes de la feuille « Nouveau document » : périmé par 09 à 13) ; 08.3 (badge de pages) est la Q8._

## 09 Android : éditeur de document

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 09.1 | « Importer » de la zone « Aucune page » ouvre la feuille « Ajouter des pages ». | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/00_empty_light.png" width="110"> | [ ] | |
| 09.2 | Page ouverte : « partager » partage l'image, pas de menu ⋮ ; supprimer demande confirmation, sans « Annuler ». | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/06_page_open_light.png" width="110"> | [ ] | |
| 09.3 | « Texte reconnu des pages » compte aussi les pages au texte tiré d'un PDF ; « Texte du PDF » si tout en vient. | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/13_page_text_unfolded_light.png" width="110"> | [ ] | |
| 09.4 | Indication du champ de texte : « Texte » (maquette) au lieu de « Note ». | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/02_pages_light.png" width="110"> | [ ] | |

_Laissés de côté : 09.1, 09.2 (« Arrive dans une prochaine version » : périmés par 10 à 13) ; 09.3 est fusionné avec 13.6._

## 10 Android : caméra

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 10.1 | Caméra posée par-dessus l'éditeur, dans sa fenêtre (pas une activité à part). | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/00_detected_light.png" width="110"> | [ ] | |
| 10.2 | Pas d'aperçu de la page traitée après la photo : la page arrive dans la bande avec une roue. | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/02_first_photo_torch_light.png" width="110"> | [ ] | |
| 10.3 | « Terminer » reste actif sans page et ferme alors la caméra. | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/00_detected_light.png" width="110"> | [ ] | |
| 10.4 | Pas de message quand aucune page n'est détectée ; « Page détectée » seulement quand le cadre est stable. | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/00_detected_light.png" width="110"> | [ ] | |
| 10.5 | Torche : une seule icône, fond clair quand elle est allumée, éteinte en fermant la caméra. | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/02_first_photo_torch_light.png" width="110"> | [ ] | |
| 10.6 | Titre vide : « Nouveau document » en haut de la caméra. | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/00_detected_light.png" width="110"> | [ ] | |
| 10.7 | Permission redemandée à chaque ouverture tant qu'elle n'est pas accordée. | <img src="../../android/src/screenshots/CameraScreenScreenshotTest/04_refused_light.png" width="110"> | [ ] | |
| 10.8 | Photo sans page détectée : la page est la photo entière, réduite et tournée, sans amélioration. | — | [ ] | |
| 10.9 | Page dont le traitement échoue : garde sa photo, réessai au prochain lancement de l'app. | — | [ ] | |
| 10.10 | Journal des fichiers du scan (noms seulement) dans `noBackupFilesDir/scan-journal.txt`. | — | [ ] | |
| 10.11 | Roue immobile quand les animations du téléphone sont coupées. | — | [ ] | |
| 10.12 | Deux photos de FairScan (470 Ko) gardées comme références du test instrumenté. | — | [ ] | |
| 10.13 | Volume pour déclencher et mode debug de FairScan non repris. | — | [ ] | |
| 10.14 | Tas des tests JVM d'Android passé à 1 Go. | — | [ ] | |

_Laissé de côté : 10.8 de la liste d'origine (import depuis la caméra : périmé par 13)._

## 11 Android : recadrage et revue

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 11.1 | Bande de la revue : toutes les pages du document, ordre changeable dans tout le document. | <img src="../../android/src/screenshots/ScanReviewScreenshotTest/00_review_light.png" width="110"> | [ ] | |
| 11.2 | « + » de la bande ouvre « Ajouter des pages » ; « Scanner encore » ouvre la caméra. | <img src="../../android/src/screenshots/ScanReviewScreenshotTest/00_review_light.png" width="110"> | [ ] | |
| 11.3 | Couleur : segments Auto / Couleur / Gris / N&B sans aperçu de chaque mode. | <img src="../../android/src/screenshots/ScanReviewScreenshotTest/00_review_light.png" width="110"> | [ ] | |
| 11.4 | Page qui attend son premier traitement : pas de recadrage (« Cette page est encore en traitement »). | — | [ ] | |
| 11.5 | « Image entière » écrit un cadre sur toute la photo, puis la page passe par l'amélioration de son mode. | <img src="../../android/src/screenshots/CropScreenScreenshotTest/00_crop_light.png" width="110"> | [ ] | |
| 11.6 | Loupe dans le coin opposé au doigt, une seconde de plus après le lâcher. | <img src="../../android/src/screenshots/CropScreenScreenshotTest/02_corner_held_light.png" width="110"> | [ ] | |
| 11.7 | Deux outils « Pivoter » (gauche et droite) dans le recadrage. | <img src="../../android/src/screenshots/CropScreenScreenshotTest/00_crop_light.png" width="110"> | [ ] | |
| 11.8 | Annuler et Retour du recadrage ne demandent rien, même si le cadre a bougé. | — | [ ] | |
| 11.9 | Un retravail continue quand l'éditeur se ferme. | — | [ ] | |
| 11.10 | Revue qui suit le thème, recadrage toujours sombre ; pas de menu ⋮ dans la revue ; × et « Terminé » font la même chose. | <img src="../../android/src/screenshots/ScanReviewScreenshotTest/00_review_light.png" width="110"> | [ ] | |
| 11.11 | Retour ferme dans l'ordre : caméra, recadrage, revue, page ouverte, éditeur. | — | [ ] | |
| 11.12 | Photo du recadrage réduite à 2048 px sur son grand côté. | — | [ ] | |

## 12 Android : OCR

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 12.1 | Lecture automatique de toute page « à lire », sans bouton. | <img src="../../android/src/screenshots/TextReadingScreenshotTest/00_reading_light.png" width="110"> | [ ] | |
| 12.2 | « Annuler » vaut jusqu'au prochain démarrage de l'app. | <img src="../../android/src/screenshots/TextReadingScreenshotTest/00_reading_light.png" width="110"> | [ ] | |
| 12.3 | Documents de la corbeille non lus (ils le sont une fois restaurés). | — | [ ] | |
| 12.4 | Langue du téléphone en premier dans la chaîne de Tesseract. | — | [ ] | |
| 12.5 | Texte copié et cherché = tout ce que Tesseract lit ; mots de la couche de texte = confiance supérieure à 50. | — | [ ] | |
| 12.6 | Travail en fond ordinaire (pas « expedited »), batterie pas faible, 9 min au plus. | — | [ ] | |
| 12.7 | Texte lu écrit pour l'éditeur du document ouvert, même avec du texte non enregistré. | — | [ ] | |
| 12.8 | « Texte : N pages sur M » compté depuis le début de la lecture ; « Annuler » en bouton simple à droite. | <img src="../../android/src/screenshots/TextReadingScreenshotTest/00_reading_light.png" width="110"> | [ ] | |
| 12.9 | Image donnée à Tesseract : 4,2 Mpx au plus ; PDF rendu à 300 ppp. | — | [ ] | |
| 12.10 | Langues copiées dans `noBackupFilesDir/ocr/` à chaque mise à jour de l'app (environ 5 Mo). | — | [ ] | |

## 13 Android : imports et partage

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 13.1 | Un partage fait toujours un nouveau document (cible « Document Notes » à part). | — | [ ] | |
| 13.2 | Image importée traitée comme une photo (détection du cadre) puis revue ; « Image entière » remet la page entière. | <img src="../../android/src/screenshots/ScanReviewScreenshotTest/00_review_light.png" width="110"> | [ ] | |
| 13.3 | Images gardées telles quelles : JPEG, PNG, WebP ; les autres (HEIC, AVIF, GIF…) écrites en JPEG 95. | — | [ ] | |
| 13.4 | Plusieurs PDF et plusieurs images d'un coup dans les sélecteurs. | — | [ ] | |
| 13.5 | Pas de revue après un PDF (gardé tel quel). | — | [ ] | |
| 13.6 | PDF importé : une seule place dans la bande, première page dessinée, nom et pages au-dessus. | <img src="../../android/src/screenshots/DocumentImportScreenshotTest/00_pdf_editor_light.png" width="110"> | [ ] | |
| 13.7 | Page ouverte d'un PDF : toutes ses pages l'une sous l'autre, zoom page par page. | <img src="../../android/src/screenshots/DocumentImportScreenshotTest/02_pdf_opened_light.png" width="110"> | [ ] | |
| 13.8 | PDF partiellement sans texte : pas de « texte à refaire », seulement « lecture du texte ». | — | [ ] | |
| 13.9 | Fichiers refusés ou illisibles dits par un message court. | — | [ ] | |
| 13.10 | Titre d'un partage = son sujet, pas le nom du PDF. | — | [ ] | |

## 14 Fabrication du PDF

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 14.1 | Un seul écrivain de PDF compilé par les deux apps (alias de PDFBox), au prix d'un dossier de sources à part dans `scan-core/`. | — | [ ] | |
| 14.2 | Apache PDFBox 2.0.37 sur le PC (pas la 3.0), même API que pdfbox-android. | — | [ ] | |
| 14.3 | Qualité Haute = page gardée telle quelle ; Basse et Équilibrée refont l'image (JPEG 60 et 75). | — | [ ] | |
| 14.4 | Document fait d'un seul PDF importé : fusionné comme les autres (plus copié à l'octet) ; un PDF signé perd sa signature, un PDF protégé ses restrictions (autre choix : à l'octet). **Mis à jour le 2026-12-10** : un PDF importé **signé**, seul dans le document, est copié à l'octet près (C3 de 21e) ; les autres sont fusionnés. | — | [ ] | |
| 14.5 | Texte d'une page retravaillée pas encore relue : mis sans places, invisible, cherchable (autre choix : l'omettre). | — | [ ] | |
| 14.6 | Photo qui attend son traitement : exportée telle que l'app la montre (original tourné, sans recadrage). | — | [ ] | |
| 14.7 | ~~Propriétés du PDF : Creator « Notes », date, `/ID` tiré du contenu, sans titre du document.~~ **Mis à jour le 2026-12-10** : un PDF exporté n'a **aucune** propriété (pas de dictionnaire `Info`, pas de XMP : Creator, date et titre retirés par P8 de 21c, test `aPdfSaysNothingOfItselfNorOfWhereItsPagesComeFrom`). | — | [ ] | |
| 14.8 | Fichier de page absent (pas reçu) : tout l'export est refusé plutôt qu'un PDF sans cette page. | — | [ ] | |
| 14.9 | Taille des pages : physique si la photo la donne, sinon A4 sur le plus grand côté. | — | [ ] | |
| 14.10 | Couche de texte du PDF : mots de confiance supérieure à 50 seulement. | — | [ ] | |
| 14.11 | Lecteur PNG pur pour le noir et blanc en Haute (plus lent sur le téléphone : 2,1 s contre 1,0 s pour 16 Mpx). | — | [ ] | |
| 14.12 | Essais instrumentés lancés sans orchestrateur (`am instrument`). | — | [ ] | |

## 15 Android : export

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 15.1 | Écran « Exporter » : un calque de l'éditeur, pas une activité à part. | <img src="../../android/src/screenshots/DocumentExportScreenTest/00_export_light.png" width="110"> | [ ] | |
| 15.2 | « Ouvrir avec une autre app » caché pour plusieurs images. | <img src="../../android/src/screenshots/DocumentExportScreenTest/00_export_light.png" width="110"> | [ ] | |
| 15.3 | Copies partagées effacées à la fermeture de l'écran. | — | [ ] | |
| 15.4 | Document seul en format texte : demande un dossier, pour que son PDF soit à côté. | — | [ ] | |
| 15.5 | PDF à côté et export « PDF » des notes à la qualité par défaut du réglage. | — | [ ] | |
| 15.6 | Images JPEG : noir et blanc = JPEG gris, noms `<nom> - 01.jpg`. | <img src="../../android/src/screenshots/DocumentExportScreenTest/00_export_light.png" width="110"> | [ ] | |
| 15.7 | Taille montrée = taille réelle, calculée en écrivant l'export en fond. | <img src="../../android/src/screenshots/DocumentExportScreenTest/00_export_light.png" width="110"> | [ ] | |
| 15.8 | Poids d'une page dans le dialogue : 200, 400, 800 Ko (mesurés). | <img src="../../android/src/screenshots/DocumentExportScreenTest/00_export_light.png" width="110"> | [ ] | |
| 15.9 | Après « Enregistrer », l'écran reste ouvert avec un message. | — | [ ] | |
| 15.10 | Nom du fichier tapé sans extension ; caractères interdits remplacés par « _ ». | <img src="../../android/src/screenshots/DocumentExportScreenTest/00_export_light.png" width="110"> | [ ] | |
| 15.11 | Pas d'image Roborazzi du menu de qualité ouvert. | — | [ ] | |

## 16 Android : langues OCR

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 16.1 | Langues proposées : les 118 de FairScan, pas toutes celles de `tessdata_fast`. | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | [ ] | |
| 16.2 | Table des empreintes (taille et SHA-256) committée en Kotlin, faite une fois par un script. | — | [ ] | |
| 16.3 | Pas de choix des langues : toutes celles présentes servent. | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | [ ] | |
| 16.4 | Pas de reprise d'un téléchargement coupé : il repart du début. | — | [ ] | |
| 16.5 | Un téléchargement appartient à l'écran : le quitter l'annule ; plusieurs en parallèle. **Mis à jour le 2026-12-10** (A) : il continue tant que l'écran est ouvert, même si l'app passe en fond ; il ne s'arrête qu'en quittant l'écran. | — | [ ] | |
| 16.6 | Redirection jamais suivie (URL fixe). | — | [ ] | |
| 16.7 | Suppression d'une langue sans confirmation. | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | [ ] | |
| 16.8 | Trois messages d'échec : réseau, fichier faux, pas assez de place. | — | [ ] | |
| 16.9 | Toute la ligne d'une langue la télécharge ; « Réessayer » en bouton secondaire. | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | [ ] | |
| 16.10 | Ordre : français puis anglais dans « Dans l'app », autres groupes par nom. | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | [ ] | |
| 16.11 | Délais réseau : connexion 15 s, lecture 30 s. | — | [ ] | |
| 16.12 | Description de l'écran sans nommer GitHub. | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | [ ] | |

## 17 PC : menu, colonne et import

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 17.1 | Zone « Nouveau document » seulement sur un écran des documents. | <img src="../../desktop/src/screenshots/Documents_drop_light.png" width="220"> | [ ] | |
| 17.2 | Zone « Ajouter à » seulement quand l'onglet affiché est un document. | <img src="../../desktop/src/screenshots/Documents_drop_light.png" width="220"> | [ ] | |
| 17.3 | Ctrl+N sur les documents = « Importer… », Ctrl+Maj+N = une note. | <img src="../../desktop/src/screenshots/Documents_grid_light.png" width="220"> | [ ] | |
| 17.4 | Image de carte de 80 dp (jeton du design commun), pas les 96 px de la maquette. | <img src="../../desktop/src/screenshots/Documents_grid_light.png" width="220"> | [ ] | |
| 17.5 | Texte reconnu en gris : encre de la carte à 50 %. | <img src="../../desktop/src/screenshots/Documents_grid_light.png" width="220"> | [ ] | |
| 17.6 | Messages d'import : ceux d'Android, et « N pages ajoutées à « titre » » pour un dépôt sur l'onglet. | — | [ ] | |
| 17.7 | Formats d'image : JPEG, PNG, WebP gardés ; GIF, BMP… en JPEG 95 ; HEIC et AVIF refusés. | — | [ ] | |
| 17.8 | OpenCV absent : image gardée sans traitement plutôt que refusée. | — | [ ] | |
| 17.9 | Pas de libellé sur les documents d'exemple. | <img src="../../desktop/src/screenshots/Documents_grid_light.png" width="220"> | [ ] | |
| 17.10 | Badge « N fichiers » absent quand le bureau ne donne pas la liste avant le dépôt. | <img src="../../desktop/src/screenshots/Documents_drop_light.png" width="220"> | [ ] | |

_Laissé de côté : 17.1 (titre d'un import), c'est la Q16._

## 18 PC : visionneuse et export

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 18.1 | Zoom : 100 % = A4 (595 dp), ouverture ajustée à la largeur, clic sur la valeur pour ajuster, crans de 25 à 400 %. **Mis à jour le 2026-12-10** : à l'ouverture, la page est ajustée à la largeur mais **plafonnée à une page A4** (P15 de 21c) ; un clic sur la valeur donne la pleine largeur. | <img src="../../desktop/src/screenshots/DocumentViewer_read_light.png" width="220"> | [ ] | |
| 18.2 | « Demander la qualité à chaque export » activé par défaut (coupé dans la maquette). | <img src="../../desktop/src/screenshots/DocumentViewer_export_light.png" width="220"> | [ ] | |
| 18.3 | « Ouvrir avec l'app par défaut » ne demande jamais la qualité. | — | [ ] | |
| 18.4 | Ctrl+E exporte dans un document : la chasse fixe n'y a pas de raccourci. **Mis à jour le 2026-12-10** : Ctrl+E = chasse fixe, l'export en PDF est Ctrl+Maj+E (B2 de 21e). | — | [ ] | |
| 18.5 | Export texte d'un document seul : le PDF est écrit à côté du fichier choisi. | <img src="../../desktop/src/screenshots/DocumentViewer_export_light.png" width="220"> | [ ] | |
| 18.6 | PDF ouvert gardé dans `PrivateTemp` jusqu'à l'arrêt de l'app. | — | [ ] | |
| 18.7 | Menu ⋮ d'un document : seulement exports, archiver, masquer, corbeille. | <img src="../../desktop/src/screenshots/DocumentViewer_read_light.png" width="220"> | [ ] | |
| 18.8 | ~~Clic droit de la bande : seulement « Copier le texte reconnu » et « Enregistrer l'image… ».~~ **Mis à jour le 2026-12-10** : le menu a aussi pivoter à gauche et à droite, « Retravailler la page… » (Entrée), « Déplacer en premier » et « Supprimer la page » (sous-étape 19). | — | [ ] | |
| 18.9 | Panneau de la note : 340 dp (320 sous 760 dp), titre en 24 sp. | <img src="../../desktop/src/screenshots/DocumentViewer_read_light.png" width="220"> | [ ] | |
| 18.10 | Fond du lecteur `surfaceHigh`, pages sur `surfaceRaised` tant qu'elles ne sont pas dessinées. | <img src="../../desktop/src/screenshots/DocumentViewer_read_light.png" width="220"> | [ ] | |
| 18.11 | Mémoire : pages dessinées gardées jusqu'à 96 Mo par onglet, rien pour un document masqué. | — | [ ] | |
| 18.12 | Taille du dialogue d'export mesurée en écrivant le PDF, unités de 1000. | <img src="../../desktop/src/screenshots/DocumentViewer_export_light.png" width="220"> | [ ] | |
| 18.13 | « Modifier les pages » déplié peut toucher le zoom dans un lecteur étroit. | <img src="../../desktop/src/screenshots/DocumentViewer_narrow_light.png" width="220"> | [ ] | |

## 19 PC : retravail des pages

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 19.1 | Poignées au milieu des bords aussi (la maquette n'en a qu'aux coins). | <img src="../../desktop/src/screenshots/DocumentViewer_rework_light.png" width="220"> | [ ] | |
| 19.2 | Couleur dans la barre : menu Auto / Couleur / Gris / N&B sans aperçu. | <img src="../../desktop/src/screenshots/DocumentViewer_edit_tools_light.png" width="220"> | [ ] | |
| 19.3 | Supprimer une page demande un dialogue, sans « Annuler » après coup. | <img src="../../desktop/src/screenshots/DocumentViewer_delete_pdf_light.png" width="220"> | [ ] | |
| 19.4 | Loupe en haut à droite du pointeur, seulement pendant qu'une poignée est tenue. | <img src="../../desktop/src/screenshots/DocumentViewer_rework_loupe_light.png" width="220"> | [ ] | |
| 19.5 | Flèches : sans poignée choisie, le premier coin ; Maj = 10 pixels. | — | [ ] | |
| 19.6 | Entrée et Suppr n'agissent que sur l'onglet ou la bande qui a le focus. | — | [ ] | |
| 19.7 | Alt+↑ / Alt+↓ déplacent la page choisie. | — | [ ] | |
| 19.8 | Photo qui attend son premier traitement : non retravaillable sur le PC. | — | [ ] | |
| 19.9 | « Appliquer » referme tout de suite, la page est refaite en fond avec une roue. | <img src="../../desktop/src/screenshots/DocumentViewer_rework_light.png" width="220"> | [ ] | |
| 19.10 | Aperçus faits depuis la photo réduite à 1024 px, 150 ms après le dernier changement. | <img src="../../desktop/src/screenshots/DocumentViewer_rework_light.png" width="220"> | [ ] | |
| 19.11 | Tolérance Android / PC de la page refaite définie sur des copies à 320 px. | — | [ ] | |
| 19.12 | assertj ajouté aux tests du PC. | — | [ ] | |
| 19.13 | `LocalArdoiseAccent` ajouté au thème du design du PC. | — | [ ] | |
| 19.14 | Pas de Ctrl+Z des gestes de pages. | — | [ ] | |

_Laissé de côté : « un PDF importé part entier » (19.3 d'origine), remplacé par la suppression d'une page de PDF (P9)._

## 20 Crédits et documentation

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 20.1 | Pas d'en-tête FairScan sur les fichiers de Notes qui ne font que suivre FairScan. | — | [ ] | |
| 20.2 | Pas de lien vers le dépôt de Notes sur le site (URL inconnue) : la page nomme `CONTRIBUTORS.md`. | — | [ ] | |
| 20.3 | Page Documents du site dans « Features », après Task Lists. | — | [ ] | |
| 20.4 | Licence d'OpenCV du PC notée Apache-2.0 (et non « BSD » du POM d'openpnp). | — | [ ] | |
| 20.5 | Page du site en anglais, comme tout le site. | — | [ ] | |

## 20b Crédits et licences dans les apps

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 20b.1 | Ligne « Crédits et licences » à la fin des réglages, sans en-tête « À propos ». | — | [ ] | |
| 20b.2 | Écran Android dans une activité de Commons (`CreditsActivity`), non verrouillée par le verrou de l'app. | <img src="../../android/src/screenshots/CreditsScreenTest/06_activity_light.png" width="110"> | [ ] | |
| 20b.3 | Adresses des composants en texte, pas en liens. | <img src="../../desktop/src/screenshots/Credits_light.png" width="220"> | [ ] | |
| 20b.4 | Avis = fichier de licence du projet puis texte de référence (le texte paraît deux fois). | <img src="../../desktop/src/screenshots/Credits_license_light.png" width="220"> | [ ] | |
| 20b.5 | Avis libjpeg et Tesseract4Android écrits à la main, textes et années de BSD, IJG, libpng à relire avant publication. | — | [ ] | |
| 20b.6 | Regroupements : AndroidX, Kotlin, Compose, bibliothèques Google : une ligne chacun. | <img src="../../desktop/src/screenshots/Credits_light.png" width="220"> | [ ] | |
| 20b.7 | Copyright de l'app « 2020–2026 les auteurs de Notes, NotallyX et Notally ». **Mis à jour le 2026-12-10** : « Copyright © 2026 Klaver » puis « Copyright © 2020–2026 les auteurs de NotallyX et Notally » (réponse de l'utilisateur, 2026-11-30). | — | [ ] | |
| 20b.8 | SQLite et CC0 listés, sans texte de licence pour SQLite. | — | [ ] | |
| 20b.9 | JetBrains Runtime listé sur le PC, avis renvoyant au dossier `legal/` du runtime du paquet. | — | [ ] | |

## 21 Essais de bout en bout

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 21.1 | Ancienne app des essais de mise à jour : le commit `b05dd4d7`, dernier à ignorer le format 3. | — | [ ] | |
| 21.2 | Liste de l'utilisateur en une seule (108 points), libellés en anglais, point 15.15 laissé aux tests. | — | [ ] | |

## 21b Essais de l'interface Android

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 21b.1 | Toutes les anomalies notées `mineure` ; A7 pourrait être `importante`. | — | [ ] | |
| 21b.2 | Un point impossible à mesurer à la main (torche, barre de téléchargement) est `[~]` plutôt que `[x]`. | — | [ ] | |
| 21b.3 | A2 : titre hors de la recherche de la barre ; résultats du texte reconnu après ceux du texte, résultat mis au tiers de l'écran. | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/10_search_in_pages_light.png" width="110"> | [ ] | |
| 21b.4 | A4 : croix du cadre à 1,5 dp, sur un contour noir à 70 %. | <img src="../../android/src/screenshots/CropScreenScreenshotTest/02_corner_held_light.png" width="110"> | [ ] | |
| 21b.5 | A5 : une note vide laissée par un éditeur tué n'est pas un défaut (commun aux trois types) ; nettoyage proposé à la revue finale. | — | [ ] | |
| 21b.6 | A6 : nom d'export par défaut « Document ». | — | [ ] | |
| 21b.7 | A7 : fichier créé par le sélecteur pour un export PDF en échec effacé, aussi pour une note. | — | [ ] | |
| 21b.8 | A9 : seuils de détection d'une image importée réglés sur cinq images ; une image importée se reconnaît à son nom de fichier. | — | [ ] | |
| 21b.9 | A10 : la carte de la liste garde le haut de la page 1, recadré. | <img src="../../android/src/screenshots/DocumentsTabTest/00_documents_light.png" width="110"> | [ ] | |
| 21b.10 | A13 : petite pastille de pages sous 72 dp de large. | <img src="../../android/src/screenshots/DocumentsTabTest/00_documents_light.png" width="110"> | [ ] | |
| 21b.11 | A14 : seule l'extension d'une image ou d'un PDF est ôtée du titre d'un partage. | — | [ ] | |
| 21b.12 | A15 : un fichier texte partagé vers « Notes » met son texte dans le corps et reste joint (texte en double), comme avant. | — | [ ] | |
| 21b.13 | A16 : pas de message quand rien n'est laissé de côté ; sinon le nombre exact. | — | [ ] | |

_Laissés de côté : A17 à A34 et leurs corrections (retours de l'utilisateur, déjà tranchés)._

## 21c Essais de l'app PC

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 21c.1 | P1 : sous environ 620 px d'éditeur, « Ajouter des pages… » est coupé (autre choix : l'icône seule). | <img src="../../desktop/src/screenshots/DocumentViewer_narrow_edit_light.png" width="220"> | [ ] | |
| 21c.2 | P2 : les messages d'un import sont joints par « · » dans un seul message. | — | [ ] | |
| 21c.3 | P6 : un dépôt est toujours accepté comme une copie (le gestionnaire de fichiers garde ses fichiers). | — | [ ] | |
| 21c.4 | P7 : indice des onglets cachés = fondu de 32 dp, sans flèches. | <img src="../../desktop/src/screenshots/Editor_tabs_light.png" width="220"> | [ ] | |
| 21c.5 | P7 : le fondu passe sur le « × » de l'onglet affiché (autre choix : marge). | <img src="../../desktop/src/screenshots/Editor_tabs_light.png" width="220"> | [ ] | |
| 21c.6 | P7 : un pas de côté du pavé tactile fait défiler d'une hauteur d'onglet. | — | [ ] | |
| 21c.7 | P8 : un export JPEG garde JFIF et ICC, un PDF garde `/ID`, signets, liens et noms des PDF importés. | — | [ ] | |
| 21c.8 | P8 : une image WebP enregistrée par « Save the image… » garde ses métadonnées. | — | [ ] | |
| 21c.9 | P9 : page retirée d'un PDF = retirée du fichier ; signets et liens vers elle restent, `/ActualText` non nettoyé. | <img src="../../desktop/src/screenshots/DocumentViewer_delete_pdf_light.png" width="220"> | [ ] | |
| 21c.10 | P9 Android : « Supprimer » de la revue vise la page de PDF la plus visible ; la revue s'ouvre en haut du PDF. | <img src="../../android/src/screenshots/ScanReviewScreenshotTest/04_review_pdf_light.png" width="110"> | [ ] | |
| 21c.11 | P9 : deux suppressions croisées d'une page de PDF : seule celle de la version changée en dernier reste. | — | [ ] | |
| 21c.12 | P10 : visionneuse des PDF joints = un calque sur l'éditeur ; « Enregistrer sous… » et « Ouvrir avec… » en icônes. | <img src="../../desktop/src/screenshots/Attachments_pdf_viewer_light.png" width="220"> | [ ] | |
| 21c.13 | P13 : « Page X of N » à gauche du zoom ; un nombre hors bornes est ramené. | <img src="../../desktop/src/screenshots/DocumentViewer_go_to_page_light.png" width="220"> | [ ] | |
| 21c.14 | P15 : plafond du zoom = A4 à 100 % (595 dp) ; le clic sur la valeur donne la pleine largeur. | <img src="../../desktop/src/screenshots/DocumentViewer_zoom_tooltip_light.png" width="220"> | [ ] | |
| 21c.15 | P15 : bord du panneau tirable de 260 à 640 dp, largeur commune à tous les documents, double clic = largeur de la maquette. | <img src="../../desktop/src/screenshots/DocumentViewer_read_light.png" width="220"> | [ ] | |
| 21c.16 | P15 : zone de texte du mode édition dépliée (autre choix : repliée aussi). | <img src="../../desktop/src/screenshots/DocumentViewer_edit_recognized_light.png" width="220"> | [ ] | |
| 21c.17 | P17 : bulles du PC à 4 dp de leur élément, sous lui par défaut. | <img src="../../desktop/src/screenshots/DocumentViewer_zoom_tooltip_light.png" width="220"> | [ ] | |
| 21c.18 | P11 : onglet inactif coloré = 12 % d'`ink` en clair, 35 % de `surface-tabs` en sombre. | <img src="../../desktop/src/screenshots/Editor_tabs_light.png" width="220"> | [ ] | |

_Laissés de côté : P6 à P17 sauf les points ci-dessus avec alternative (retours de l'utilisateur, déjà tranchés) ; le titre d'un import est la Q16._

## 21d Conformité à la maquette

| # | Choix | Capture | Valide | Remarque |
|---|-------|---------|--------|----------|
| 21d.1 | Petit bouton `Small` (32 dp, pas les 34 px de la maquette) pour « Ajouter des pages… » et « Terminé » (MA7, P1). | <img src="../../desktop/src/screenshots/DocumentViewer_edit_light.png" width="220"> | [ ] | |
| 21d.2 | Contour de la page choisie aux valeurs de l'anneau de focus du design commun, 2 dp (MA13). | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/02_pages_light.png" width="110"> | [ ] | |
| 21d.3 | Page de la bande de l'éditeur agrandie, style « feuille de papier » pour toutes les pages (MA14). | <img src="../../android/src/screenshots/DocumentEditorScreenshotTest/02_pages_light.png" width="110"> | [ ] | |
| 21d.4 | Barre de progression linéaire changée dans Commons, donc dans toutes les apps (MA19). | — | [ ] | |
| 21d.5 | Sans croix, le message d'échec d'une langue reste 10 s au moins ou jusqu'à « Réessayer » (MA20). | <img src="../../android/src/screenshots/OcrLanguagesScreenTest/00_languages_light.png" width="110"> | [ ] | |
| 21d.6 | Badge « PDF » au rouge du design commun (`#c0261d`) plutôt que le `#b3261e` de la maquette (MA32). | <img src="../../android/src/screenshots/DocumentImportScreenshotTest/00_pdf_editor_light.png" width="110"> | [ ] | |
| 21d.7 | Document vide du PC : texte montré seulement s'il existe, sans champ pour en écrire (MP11). | <img src="../../desktop/src/screenshots/DocumentViewer_empty_light.png" width="220"> | [ ] | |
| 21d.8 | Dialogue d'export du PC : libellé « Nom du fichier » au-dessus du champ, deux phrases sous la qualité (MP3). | <img src="../../desktop/src/screenshots/DocumentViewer_export_light.png" width="220"> | [ ] | |
| 21d.9 | Zone de texte repliée du PC : état propre à l'onglet, oublié à sa fermeture (MP10). | <img src="../../desktop/src/screenshots/DocumentViewer_recognized_light.png" width="220"> | [ ] | |
| 21d.10 | Badge du nombre de pages sombre sur le PC, léger sur Android (MP4 ; Android : Q8). | <img src="../../desktop/src/screenshots/Documents_grid_light.png" width="220"> | [ ] | |
| 21d.11 | Sélecteur de qualité des paramètres du PC : à droite du titre, 355 dp, sous-titre sur deux lignes (MP22). | <img src="../../desktop/src/screenshots/Settings_light.png" width="220"> | [ ] | |

_Laissés de côté : MP7 (numéro des pages, retiré à la demande de l'utilisateur) ; les écarts `conforme à une décision` reprennent des choix déjà listés ci-dessus._
