# 15 Android : export

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 09, 14. Statut : tableau de la spec.

## Objectif

Depuis Android, on exporte un document de quatre façons : partager, enregistrer dans un dossier (SAF), ouvrir avec une autre app,
exporter les pages en JPEG. On choisit la qualité, avec une valeur par défaut dans les réglages. Les exports de notes mettent le PDF du
document à côté.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D8, D29, D31, « Règles du chantier ».
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (menu d'export, choix de la qualité), `docs/agent/documents-scan.md` (API
   de la fabrication du PDF de 14, point d'ajout du PDF laissé par 05).
4. `utils/backup/ExportExtensions.kt`, `presentation/viewmodel/ExportMimeType.kt`, `presentation/view/note/action/ExportBottomSheet.kt`,
   `NotesPreferences`, les réglages Android (`SettingsHolder*` de Commons), le `FileProvider` du manifeste s'il existe.
5. FairScan : `app/…/ui/screens/export/` (`ExportScreen`, `ExportViewModel`, `ExportUiState`).

## Contexte utile

- **D8** : partager, enregistrer (SAF), ouvrir avec, pages en JPEG.
- **D31** : le choix de la qualité se fait à l'export (Basse, Équilibrée, Haute), avec une valeur par défaut dans les réglages. Elle est
  gardée par `NotesPreferences`, pas de DataStore. Le PC (18) reprend la même clé (format de `NotesPreferences`, lu par `SettingsStore`) :
  noter le nom de la clé dans `docs/agent/documents-scan.md`.
- **D29** : pour un document, les exports TXT, Markdown, HTML et JSON mettent le PDF du document à côté, dans le dossier choisi ou dans
  l'archive quand l'export en fait une. Utiliser le point d'ajout laissé par 05. L'export PDF des notes donne, pour un document, le PDF du
  document.
- **Fichiers temporaires** (partage, ouvrir avec) : dans le cache, servis par un `FileProvider`, effacés après usage.
- Écrans des documents en Compose (D18) ; les réglages restent ceux de l'app (Views), avec une entrée de plus.

## Tâches

1. Faire le menu d'export selon le design : partager, enregistrer, ouvrir avec, pages en JPEG, choix de la qualité.
2. Ajouter le réglage de la qualité par défaut.
3. Mettre le PDF à côté dans les exports de notes (D29), et le PDF du document dans l'export PDF.
4. Effacer les fichiers temporaires après usage.
5. Écrire les tests :
   - intents produits (partage, ouvrir avec) ;
   - fichiers temporaires effacés ;
   - réglage par défaut ;
   - export Markdown d'un document avec le PDF à côté ;
   - pages en JPEG à la qualité choisie ;
   - Roborazzi du menu d'export, en clair et en sombre.
6. Mettre à jour `docs/agent/documents-scan.md`.
7. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

La fabrication du PDF elle-même (14) ; l'export sur le PC (18).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`).

## Actions de l'utilisateur

Le sous-agent installe l'app, puis s'arrête avec une liste numérotée de vérifications sur le Pixel 7 : pour chaque point, l'action à faire
et le résultat attendu.

Exemples de points :

- partager le PDF d'un document vers une autre app ;
- l'enregistrer dans un dossier ;
- l'ouvrir avec un lecteur PDF, où le texte se sélectionne et se cherche ;
- exporter les pages en JPEG ;
- comparer les tailles en Basse, Équilibrée et Haute ;
- changer la qualité par défaut ;
- exporter des notes en Markdown avec un document, et trouver le PDF à côté.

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
