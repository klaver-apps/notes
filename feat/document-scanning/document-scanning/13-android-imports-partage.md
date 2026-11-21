# 13 Android : imports et partage

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 12. Statut : tableau de la spec.

## Objectif

On ajoute à un document des images de la galerie, avec le même traitement que la caméra (détection, recadrage), et des PDF existants,
gardés tels quels, leur texte extrait pour la recherche. L'app reçoit aussi les images et les PDF partagés par d'autres apps (`SEND`,
`SEND_MULTIPLE`).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D4, D7, D16, D31, D36, « Règles du chantier » (permissions).
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (imports, partage, pages de PDF importé), `docs/agent/documents-scan.md`
   (API de 04, flux de 10–11, OCR en fond de 12).
4. FairScan : la gestion des imports et des intents dans `app/…/MainActivity.kt` et `MainViewModel.kt`.
5. `android/src/main/AndroidManifest.xml` (filtres d'intents existants), `utils/IOExtensions.kt`, l'éditeur de 09.

## Contexte utile

- **D7** : appareil photo (10), images de la galerie, PDF existants, partage vers l'app (`SEND`, `SEND_MULTIPLE` d'images et de PDF).
  Le partage crée un document, ou l'ajoute à un document existant, selon `design.md`.
- **Permissions** : l'import passe par le sélecteur du système, sans permission de stockage.
- **Images importées** : même traitement que la caméra (détection, recadrage de 11). L'original est gardé tel quel (D31).
- **PDF importé (D4)** : octets d'origine gardés, texte et liens compris, ses pages référencées dans l'ordre du document.
- **Texte des PDF importés (D36)** : à l'import, extraire le texte du PDF lui-même (avec `pdfbox-android`, ajouté en 02), page par page.
  Une page sans texte reçoit la marque « OCR à refaire » : la tâche en fond de 12 la traite, pour la recherche seulement.
- **Miniatures** : les pages de PDF se rendent par `PdfRenderer` dans l'éditeur et les cartes, hors du fil principal.
- **Fichiers** : copiés dans les pièces jointes de Notes (D16), par l'API de 04. Gros fichiers : en flux, hors du fil principal.

## Tâches

1. Faire l'import d'images de la galerie, avec le traitement et le recadrage du flux de scan.
2. Faire l'import de PDF : copie à l'identique, pages référencées, texte extrait, marque « OCR à refaire » sur les pages sans texte,
   miniatures.
3. Recevoir les partages `SEND` et `SEND_MULTIPLE` d'images et de PDF : filtres du manifeste, document créé ou complété selon le design.
4. Écrire les tests :
   - lecture des intents (un, plusieurs, types mélangés, type refusé) ;
   - extraction du texte d'un PDF de test (avec et sans texte) ;
   - nombre de pages et octets gardés à l'identique ;
   - Roborazzi d'un document avec des pages de PDF importé, en clair et en sombre.
5. Mettre à jour `docs/agent/documents-scan.md`.
6. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

L'export (15) ; les langues téléchargeables (16) ; l'import sur le PC (17).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`). Les fichiers de test nécessaires sont poussés
  sur le téléphone de test par `adb push`, dans un dossier d'essai (jamais `adb pull` des médias du téléphone).

## Actions de l'utilisateur

Le sous-agent installe l'app et pousse quelques fichiers d'essai : une image, un PDF avec du texte, un PDF scanné sans texte. Il
s'arrête ensuite avec une liste numérotée de vérifications sur le Pixel 7, qui couvre aussi l'OCR de 12 : pour chaque point, l'action à
faire et le résultat attendu.

Exemples de points :

- scanner une page, attendre la fin de l'OCR, chercher un de ses mots ;
- importer une image de la galerie et la recadrer ;
- importer le PDF avec texte, chercher un de ses mots ;
- importer le PDF sans texte, attendre, chercher un de ses mots ;
- partager une image, puis plusieurs, depuis une autre app vers Notes ;
- partager un PDF ;
- mêler pages scannées et pages de PDF dans un document.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour installer sur
  le Pixel 7 et relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
