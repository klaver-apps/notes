# 02b Tests Roborazzi Android rouges

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-11 (choix de l'utilisateur).
> Modèle : `opus` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Cinq tests Roborazzi Android étaient déjà rouges avant la 01 (reproduits sur `2e7fdda0`) : `ScreenshotTests.hiddenNotes`,
`ScreenshotTests.redesignEditorLight`, `ScreenshotTests.redesignEditorDark` et deux tests de `EditListCheckedSubtasksTest`. Comprendre
chaque écart et remettre `testDebugUnitTest` et `verifyRoborazziDebug` au vert, pour que les sous-étapes suivantes disposent d'un garde-fou
fiable.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : sections « Règles communes à tous les sous-agents », « Environnement de test »
3. Ce fichier, puis les « Notes du sous-agent » de [01](01-restructuration-depot.md) et [02](02-squelettes-shared-desktop.md)
4. `.agents/skills/write-ui-tests/SKILL.md` (conventions des tests d'interface)

## Contexte utile

- Le module Android est `:android` (dossier `android/`). Compiler avec `export JAVA_HOME=~/android-studio/jbr`.
- Les tâches sans préfixe s'appliquent à tous les modules ; préférer `:android:testDebugUnitTest`, `:android:verifyRoborazziDebug`,
  `:android:recordRoborazziDebug` (on peut filtrer un test avec `--tests`).
- Rapport de comparaison : `android/build/outputs/screenshots_comparison/`. Lire les images de comparaison est permis (rendus de tests,
  pas de données personnelles).
- Les derniers commits touchent justement les listes et sous-tâches (`05caae5c` texte d'un élément de liste décalé de 2dp, `9b9e45df`
  sous-tâches et tâches cochées) et la refonte de l'éditeur : un écart peut venir d'un changement voulu dont les références n'ont pas été
  réenregistrées, ou d'une vraie régression.

## Tâches

1. Lancer les 5 tests, lire les images de comparaison et l'historique git du code et des références concernés (`git log` sur les fichiers
   de test, les images de référence, les layouts et le code d'affichage touchés).
2. Pour chaque test, classer l'écart : **changement voulu** (un commit récent explique l'écart, le rendu actuel correspond à l'intention du
   commit) → réenregistrer seulement cette référence ; **régression** → corriger le code de l'app, au plus simple ; **test instable ou
   cassé** (dépendance à l'heure, à l'ordre, au moteur de rendu) → corriger le test. Ne jamais réenregistrer pour masquer un bug.
3. Si un écart reste ambigu (impossible de savoir si le nouveau rendu est voulu), ne pas trancher : le décrire dans « Questions pour
   l'utilisateur » avec le chemin des images (référence, actuelle, comparaison), traiter les autres, et le dire dans le rapport.
4. Noter dans « Notes du sous-agent », pour chaque test : cause, décision, commit qui l'explique.

## Hors périmètre

Toute autre amélioration de l'app ou des tests ; `:shared` et `:desktop` ; le téléphone (inutile ici).

## Conditions de succès

- `./gradlew :android:testDebugUnitTest :android:verifyRoborazziDebug ktfmtCheck` verts (sauf écart laissé en question).
- Aucune référence réenregistrée en dehors des tests concernés (`git status` ne montre que leurs images).
- Chaque décision justifiée dans les notes.

## Actions de l'utilisateur

Aucune, sauf écart ambigu (voir tâche 3).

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

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
