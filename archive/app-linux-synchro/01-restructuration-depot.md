# 01 Restructuration du dépôt

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `sonnet` / `high`. Dépend de : —. Statut : tableau de la spec (`done`).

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
  `archive/design/redesign/ECARTS_MAQUETTE.md`, `documentation/docs/contributing.md`, `misc/androidTests/README.md`, les skills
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

- `git mv app android` (historique conservé : les fichiers sont renommés à 100 %, `git log --follow` les suit). Module Gradle renommé
  `:android` (`settings.gradle.kts` : `include(":android")`) : aucun problème avec l'extension `android {}` (le nom ne sert qu'aux chemins
  de tâches : `:android:assembleDebug`). `android/build.gradle.kts` n'a besoin d'aucun changement (`room.schemaLocation`,
  `outputDir` Roborazzi, `obfuscation/` sont relatifs à `projectDir` ; `apply(from = "../../commons/gradle/klaver-app.gradle")` reste
  valide car le dossier est à la même profondeur). Le `.gitignore` racine n'avait rien à changer.
- `.scripts/pre-commit` : ne traite plus que les fichiers `.kt` stagés sous `android/` (préfixe `android/` retiré pour
  `ktfmtPrecommit --include-only`), et sort sans erreur s'il n'y en a pas ; les `.kt` de `shared/` et `desktop/` sont ignorés par le hook
  en attendant que la 02 l'étende. `.scripts/pre-commit.bat` (Windows) n'a pas été touché : il ne retirait déjà aucun préfixe et n'a pas de
  filtre par module. Le hook installé dans `.git/hooks` est recopié par `installLocalGitHooks` à chaque build (déjà fait).
- Références mises à jour : `AGENTS.md` (carte du dépôt, chemins `android/src`, `android/schemas`), `.agents/skills/write-ui-tests/SKILL.md`,
  `.claude/skills/diviser-taches/SKILL.md`, `archive/design/redesign/ECARTS_MAQUETTE.md`, `misc/androidTests/README.md` (liens et chemins des APK),
  commentaire de `android/src/test/.../NotesDatabaseMigrationFuzzTest.kt` (commentaire seulement). `CLAUDE.md` ne citait pas `app/`
  (commandes inchangées). Laissés tels quels : `TRANSLATIONS.md` et `documentation/docs/contributing.md` (liens vers le dépôt amont
  NotallyX, `.../main/app/translations.xlsx`, qui existe toujours à ce chemin chez eux), `CHANGELOG.md`, `crashes.txt`, les fichiers de
  mapping R8, les skills `.agents/skills/android-di-migration` (exemples génériques) et `.claude/skills/orchestrateur` (aucune référence).
- Hors dépôt, à mettre à jour par l'orchestrateur : sa mémoire cite encore `app/build/outputs/…` (devient `android/build/outputs/…`).
  Aussi `../commons/gradle/klaver-app.gradle` (commentaire d'en-tête : « à appliquer à la fin de app/build.gradle.kts ») et
  `../commons/fossify-app-fork.md` citent `app/` : non modifiés (hors périmètre, simples commentaires/documentation de Commons).
- Vérifications (JBR) : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : compilation et `ktfmtCheck` verts ;
  `testDebugUnitTest` : 668 tests, **5 échecs, tous des écarts d'images Roborazzi** (`ScreenshotTests.hiddenNotes`, `redesignEditorLight`,
  `redesignEditorDark`, `EditListCheckedSubtasksTest` « checked subtasks are folded… » et « a task folds its subtasks… »). **Ces 5 échecs
  existent déjà avant la restructuration** : reproduits à l'identique sur un worktree temporaire du commit `65c820a5` (`:app:verifyRoborazziDebug
  --tests '*ScreenshotTests' --tests '*EditListCheckedSubtasksTest'`, 5 échecs sur 13, mêmes tests), puis worktree supprimé. Les captures de
  référence ne sont donc plus à jour (vraisemblablement après les derniers correctifs d'interface sur les sous-tâches et l'éditeur) ;
  je n'ai pas réenregistré les références (hors périmètre, à décider par l'utilisateur ou l'orchestrateur : `./gradlew recordRoborazziDebug`
  après avoir regardé les images de comparaison dans `android/build/outputs/screenshots_comparison/`). Les 663 autres tests passent.
- `git grep -nE '(^|[^a-z])app/(src|schemas|build)|:app:'` : ne renvoie plus que `CHANGELOG.md`/`crashes.txt`/mappings (historiques) et ce
  suivi de spec.
- Pixel 7 (`$PIXEL7_SERIAL`, seul appareil branché, Pixel 9a non touché) : `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug` OK
  (`Installed on 1 device`, `Pixel 7 - 17`, `7.11.4-DEBUG`, `applicationId` `com.klaver.notes`), lancement par `monkey`, processus vivant
  6 s après, aucun `FATAL` ni plantage dans `logcat`/buffer `crash` (seulement deux lignes `E` système sans rapport). Aucune capture
  d'écran faite.
- Pour la suite (02) : `settings.gradle.kts` n'a plus que `include(":android")` ; un worktree git temporaire ne peut pas compiler tel quel
  car `installLocalGitHooks` écrit dans `.git/hooks` (`.git` y est un fichier) : utiliser `-x installLocalGitHooks` dans un worktree. Les
  tâches Gradle sans préfixe (`assembleDebug`, `testDebugUnitTest`…) s'appliquent toujours à tous les modules.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

- Nom du module Gradle : `:android` (préféré par la consigne, aucun conflit constaté). À changer dans `settings.gradle.kts` si besoin.
- Les 5 tests Roborazzi déjà rouges avant l'étape n'ont pas été corrigés ni réenregistrés (hors périmètre) : à traiter à part ; la condition
  de succès « `verifyRoborazziDebug` vert » n'est donc pas atteinte, pour une cause qui préexiste à la restructuration.
- `TRANSLATIONS.md` et `documentation/docs/contributing.md` : liens vers le dépôt amont NotallyX laissés en `app/translations.xlsx`.
- Hook `pre-commit` : les `.kt` hors `android/` sont ignorés (pas de formatage automatique) jusqu'à la 02. `pre-commit.bat` non modifié.
- Commentaire du test `NotesDatabaseMigrationFuzzTest.kt` mis à jour (seule touche à un fichier Kotlin, chemin dans un commentaire).
