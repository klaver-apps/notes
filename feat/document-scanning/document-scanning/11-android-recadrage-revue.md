# 11 Android : recadrage et revue

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 10. Statut : tableau de la spec.

## Objectif

Les dernières étapes du flux de scan Android, selon le design :

- recadrage d'une page avec loupe ;
- revue des pages : ordre par glisser-déposer, rotation, mode de couleur, suppression, ajout ;
- reprise d'un scan interrompu, si le design la garde.

Une page changée est retraitée depuis son original et enregistrée par l'API de 04.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D3, D18, D19, D25, D31, D34, « Règles du chantier ».
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (recadrage, revue, reprise d'un scan),
   `docs/agent/documents-scan.md` (passage depuis 10, API de 04), les « Notes du sous-agent » de [10](10-android-camera.md).
4. FairScan (`app/src/main/java/org/fairscan/app/`) :
   - recadrage : `ui/screens/crop/` (`CropScreen`, `CropScreenState`, `QuadOverlay`, `MagnifyingGlass`, `QuadEditingHandler`,
     `QuadCoordinateUtils`) ;
   - revue : `ui/screens/document/` (`DocumentScreen`, `DocumentUiState`), `ui/components/PageList.kt`, `ui/screens/ResumeScanScreen.kt`,
     `domain/Page.kt` ;
   - tests : `app/src/test/…/ui/screens/crop/`, `domain/RotationTest.kt`.

## Contexte utile

- **Code de FairScan** : repris et adapté, en-têtes gardés. Ses tests sont repris avec lui (`EditPageScreenStateTest`,
  `QuadEditingHandlerTest`, `MagnifyingGlassTest`, `QuadCoordinateUtilsTest`, `RotationTest`).
- **Ordre des pages** : glisser-déposer avec `reorderable` (ajouté en 02).
- **Recalcul d'une page** : un recadrage, une rotation ou un mode de couleur changé recalcule la page traitée depuis l'original (module de
  03), en haute qualité (D31), et la remplace par l'API de 04.
- **OCR** : après un changement, l'OCR de la page est à refaire. 12 fait l'OCR ; ici, laisser l'appel prévu par 04 et 12 (ou une marque),
  documenté.
- **Où se fait la revue** (fin du scan, éditeur, ou les deux) et **reprise d'un scan** (`ResumeScanScreen`) : selon `design.md`.
- Glisser, gestes de la loupe : à tester par des tests du modèle (état du recadrage, coordonnées) et par Roborazzi. Les gestes réels se
  vérifient sur le téléphone.
- Un composant Compose qui manque se fait dans Commons (D34).

## Tâches

1. Reprendre et adapter le recadrage avec loupe.
2. Faire la revue des pages selon le design : ordre, rotation, mode de couleur, suppression, ajout (retour à la caméra de 10).
3. Recalculer et remplacer une page changée.
4. Faire la reprise d'un scan interrompu, si le design la garde.
5. Écrire les tests : modèle du recadrage et de la revue, tests repris de FairScan, Roborazzi (recadrage, revue, états du design) en clair
   et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`.
7. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

OCR (12) ; imports (13) ; export (15).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert, tests repris de FairScan compris.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`).

## Actions de l'utilisateur

Le sous-agent installe l'app, puis s'arrête avec une liste numérotée de vérifications sur le Pixel 7, qui couvre aussi la caméra de 10 :
pour chaque point, l'action à faire et le résultat attendu.

Exemples de points :

- depuis un document, scanner un vrai papier de plusieurs pages ;
- le cadre détecté suit la page, puis capture et compteur de pages ;
- refus puis accord de la permission caméra ;
- recadrer une page avec la loupe ;
- changer l'ordre, tourner une page, changer le mode de couleur ;
- supprimer une page, en ajouter une ;
- interrompre un scan et le reprendre (si gardé) ;
- les pages dans l'éditeur, nettes en pleine page.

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
