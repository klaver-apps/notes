# 14 Fabrication du PDF

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 03, 04 (et 12 pour les positions de
> l'OCR). Statut : tableau de la spec.

## Objectif

Une seule fabrication du PDF d'un document, qui donne le même résultat sur Android et sur le PC :

- les pages scannées à la qualité choisie (Basse, Équilibrée, Haute) ;
- une couche de texte OCR cherchable et bien placée ;
- les pages des PDF importés reprises à l'identique, texte et liens compris ;
- tout dans l'ordre du document.

L'export Android (15) et le PC (18) n'auront qu'à l'appeler.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Shared Code » : où va le code commun).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D3, D4, D11, D25, D29, D31, D36, « Règles du chantier » (comportement
   des deux côtés, PC : `PrivateTemp`), « Contexte technique » (couche de texte).
3. Ce fichier, puis `docs/agent/documents-scan.md` (modèle des pages, OCR et positions de 04 et 12, module de 03).
4. FairScan :
   - `app/…/platform/AndroidPdfWriter.kt` : `OcrDocument`, couche de texte inspirée de `pdfrenderer.cpp` de Tesseract, CCITT G4 pour
     le noir et blanc, `constrainToMaxFormat` ;
   - `app/…/domain/ExportQuality.kt`, `ExportPreparation.kt` et le test `AndroidPdfWriterTest` ;
   - `imageprocessing/…/BitonalPacking.kt`, `Ocr.kt`.
5. L'export PDF actuel des notes sur Android (`ExportMimeType.PDF`, tests `PdfExport*Test`), qu'il ne faut pas casser.

## Contexte utile

- **Même résultat des deux côtés** (P9) : du code commun si possible, sinon des tests qui comparent. Android a `pdfbox-android`
  (`com.tom_roush.pdfbox`, ajouté en 02) ; le PC prendra Apache PDFBox (`org.apache.pdfbox`, nommé par la spec), à ajouter à
  `:desktop`. Les deux API se ressemblent, mais leurs packages diffèrent. Le sous-agent choisit où mettre le code et comment le partager :
  `:shared/jvmCommonMain`, le module de 03, ou une interface et deux implémentations. Il respecte les règles du code commun (pas d'Android
  ni de PC dans `:shared`).
- **D4** : un PDF importé reste tel quel. Le PDF exporté fusionne les pages importées et les pages scannées dans l'ordre du document,
  sans couche de texte ajoutée aux pages importées (D36 : leur OCR sert seulement à la recherche).
- **D25** : une page retravaillée sur le PC garde son ancien texte, dont les positions ne correspondent plus. Décider ce que fait sa
  couche de texte (omise, ou texte gardé avec un autre placement), selon ce que 04 a prévu, et le noter.
- **D31** : la page traitée est gardée en haute qualité. La qualité de l'export (Basse, Équilibrée, Haute, comme `ExportQuality`) est un
  paramètre de l'API ; la valeur par défaut dans les réglages vient en 15 et en 18.
- **Fichiers** : travail lourd hors du fil principal, en flux. Sur Android, fichiers temporaires dans le cache, effacés après usage ; sur
  le PC, un PDF en clair seulement dans `PrivateTemp`.
- L'export PDF des notes existant ne change pas pour les notes et les listes.

## Tâches

1. Concevoir et écrire la fabrication du PDF d'un document : pages scannées (qualité, noir et blanc compact), couche de texte OCR, pages
   de PDF importés reprises, ordre.
2. La rendre utilisable sur Android et sur le PC : code commun, ou deux implémentations comparées par les tests.
3. Écrire les tests des deux côtés :
   - nombre de pages et ordre ;
   - texte cherchable (extraire le texte du PDF produit et y retrouver les mots de l'OCR) ;
   - pages importées identiques (texte et liens) ;
   - taille selon la qualité ;
   - page retravaillée sur le PC ;
   - même résultat Android et PC sur les mêmes entrées.
4. Mettre à jour `docs/agent/documents-scan.md` (API, choix de partage, cas D25). Si une dépendance est ajoutée au PC, mettre à jour
   `AGENTS.md`.

## Hors périmètre

Les écrans et flux d'export (15, 18) ; les exports de notes TXT, Markdown, HTML et JSON (05, et le PDF à côté en 15 et 18).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test` : vert, tests `PdfExport*Test` existants compris.
- Les nouveaux tests passent des deux côtés, y compris la comparaison Android / PC.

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
