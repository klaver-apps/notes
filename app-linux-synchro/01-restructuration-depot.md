# 01 Restructuration du dépôt

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `sonnet` / `high`. Dépend de : —. Statut : tableau de la spec.

## Objectif

L'app Android passe de `app/` à `android/`, pour laisser la place à `desktop/` et `shared/` (créés par la 02). Rien ne change dans le
comportement de l'app : même `applicationId`, mêmes données, historique git conservé. Toutes les références à l'ancien chemin sont à jour
et le build comme les tests restent verts.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : sections « Décisions prises », « Environnement de test », « Règles communes à tous les sous-agents »
3. Ce fichier
4. `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `.scripts/pre-commit`

## Contexte utile

- `settings.gradle.kts` : `include(":app")` et `includeBuild("../commons")` (build composite de Commons, à garder tel quel).
- `app/build.gradle.kts` : `room.schemaLocation` = `$projectDir/schemas` (suit le dossier), configuration Roborazzi, Firebase Test Lab.
- Fichiers qui citent `app/` (relevé du 2026-11-11, à refaire avec `git grep`) : `AGENTS.md`, `CLAUDE.md`, `.scripts/pre-commit`
  (`sed 's|^app/||'` pour `ktfmtPrecommit`), `.agents/skills/write-ui-tests/SKILL.md`, `TRANSLATIONS.md`,
  `design/redesign/ECARTS_MAQUETTE.md`, `documentation/docs/contributing.md`, `misc/androidTests/README.md`, les skills
  `.claude/skills/diviser-taches` et `.claude/skills/orchestrateur`. Ne pas réécrire les textes historiques (`CHANGELOG.md`, `crashes.txt`).
- Chercher aussi `:app:` (chemins de tâches Gradle) dans les scripts et la doc.

## Tâches

1. `git mv app android`. Nom du module Gradle : `:android` de préférence ; si ce nom pose un problème (conflit avec l'extension `android`
   de Gradle, accesseurs, plugins), en choisir un autre et le noter.
2. Mettre à jour `settings.gradle.kts`, les scripts Gradle et `.gitignore` si besoin.
3. Adapter `.scripts/pre-commit` au nouveau chemin. Prévoir qu'il y aura bientôt plusieurs modules (`android/`, `shared/`, `desktop/`) : le
   hook doit rester correct pour les fichiers du module Android et ne pas casser sur ceux des autres (la 02 l'étendra).
4. Mettre à jour toutes les références relevées ci-dessus (documentation, consignes d'agents, skills du dépôt).
5. Vérifier qu'aucun fichier généré ou local (`.idea`, `build/`) n'est ajouté au commit.
6. Installer sur le Pixel 7 et vérifier que l'app démarre.

## Hors périmètre

Les modules `shared/` et `desktop/` (02). Toute modification de code Kotlin autre que des chemins.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` verts.
- `git grep -nE '(^|[^a-z])app/(src|schemas|build)|:app:'` ne renvoie plus que des textes historiques.
- `git log --follow --oneline android/src/main/AndroidManifest.xml | wc -l` montre l'historique d'avant le déplacement.
- `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug` puis lancement de l'app sur le Pixel 7 (`adb -s $PIXEL7_SERIAL shell monkey -p
  <applicationId> 1`) : elle démarre sans plantage (`adb -s $PIXEL7_SERIAL logcat` filtré sur le paquet).

## Actions de l'utilisateur

Aucune. Signaler dans les notes que la mémoire de l'agent principal cite encore `app/build/outputs/…` (hors dépôt, à mettre à jour par
l'orchestrateur).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
