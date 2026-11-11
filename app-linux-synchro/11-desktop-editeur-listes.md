# 11 Éditeur de listes desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `xhigh`. Dépend de : 10. Statut : tableau de la spec.

## Objectif

L'app PC édite une liste de tâches avec exactement le comportement de Notes Android : tâches et sous-tâches, cocher et décocher, tâches
cochées regroupées en bas, sous-tâches repliées, glisser-déposer (une sous-tâche déplacée reste dans sa tâche, une tâche emporte ses
sous-tâches), ajout d'éléments, progression, annuler et rétablir, à la souris et au clavier.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Objectif », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [10](10-desktop-editeur-texte.md) (cadre de l'éditeur)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `presentation/view/note/listitem/ListManager.kt` et le dossier
   `listitem/` (adaptateur, `ListItemVH.kt`, glisser-déposer), `utils/changehistory/List*Change.kt`, `data/model/ListItem.kt`,
   `ListItemExtensions.kt`, `EditListActivity.kt` ; les tests Android de ces classes
5. `git log --oneline -15` : les derniers commits règlent des comportements fins des sous-tâches, à reproduire

## Contexte utile

- La logique de liste d'Android (`ListManager`, environ 900 lignes) est la référence. La faire passer dans `:shared` pour l'utiliser des
  deux côtés est souhaitable si c'est possible sans changer le comportement Android (tous les tests Android restent verts) ; sinon,
  reproduire et tester les mêmes règles.
- Le Pixel 7 sert de référence (captures permises ; créer des listes avec sous-tâches).

## Tâches

1. Affichage et édition d'une liste dans le cadre de la 10.
2. Règles des tâches et sous-tâches identiques à Android (ordre, cochées en bas, repli, indentation, ajout).
3. Glisser-déposer à la souris, et déplacement au clavier.
4. Annuler et rétablir.
5. Tests de comportement (mêmes scénarios que les tests Android) et images de référence.

## Hors périmètre

Pièces jointes (12), rappels (17), toute modification du comportement des listes sur Android.

## Conditions de succès

- Tests de `:desktop` (et `:shared` si la logique y passe) verts ; `ktfmtCheck` vert ; Android vert (`./gradlew assembleDebug
  testDebugUnitTest verifyRoborazziDebug`).
- Captures de la fenêtre de l'app avec une liste à sous-tâches (repliées, cochées, en cours de glisser) jointes au rapport.

## Actions de l'utilisateur

Aucune pendant la sous-étape. En fin d'étape, préparer une liste numérotée de vérifications des listes (action et résultat attendu).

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
