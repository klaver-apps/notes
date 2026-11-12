# 17d Listes : suivre l'élément sorti de ses sous-tâches, replier en déplaçant une tâche seule

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (demande de l'utilisateur).
> Modèle : `opus` / `high` (choix de l'utilisateur). Dépend de : 17c. Statut : tableau de la spec.

## Objectif

Après la 17c (validée à la main par l'utilisateur sur le Pixel 7), deux demandes sur l'éditeur de listes d'Android :

1. **Suivre l'élément sorti** : quand une sous-tâche glissée à gauche devient une tâche et descend sous sa tâche parente et toutes ses
   sous-tâches (règle de la 17c), **l'écran doit défiler** pour la garder visible et **la mettre en évidence** comme on le fait déjà quand
   on déplace une tâche parente (même effet, même durée).
2. **Replier aussi en déplaçant une tâche sans sous-tâche** : aujourd'hui, saisir une tâche qui a des sous-tâches replie les sous-tâches
   pendant le glisser ; saisir une tâche **sans** sous-tâche ne replie pas les **autres** tâches qui en ont. Attendu : saisir n'importe
   quelle tâche (niveau parent) replie les sous-tâches de toutes les tâches pendant le glisser, et tout se déplie au lâcher, comme pour une
   tâche avec sous-tâches. (Une sous-tâche saisie garde le comportement actuel.)

Reporter sur le PC (`desktop/…/editor/list/`, portage de la 11) ce qui a un sens avec la souris : même règle de repli au glisser d'une
tâche, et défilement jusqu'à l'élément sorti (Maj+Tab ou glisser à gauche).

## À lire avant de commencer

1. `CLAUDE.md` (éditeur de listes, tests instrumentés), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Environnement de test », section « Reprise de l'orchestration »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md) et [17c](17c-android-liste-sortie-sous-tache.md)

## Tâches

1. Trouver comment Android met en évidence et fait défiler vers une tâche déplacée aujourd'hui ; réutiliser le même mécanisme après la
   sortie d'une sous-tâche (`unindentAfterTask` de la 17c), y compris quand l'élément arrive hors de l'écran.
2. Étendre le repli pendant le glisser à toute tâche saisie ; garder intacts les garde-fous de la 17c (la tâche saisie n'est jamais
   repliée, ligne reliée de nouveau, pas de réentrée dans `fitRow`) et l'état de repli enregistré dans la note (rien ne doit changer après
   le lâcher).
3. Tests Robolectric (gestes réels, comme `EditListUnindentSubtaskTest`) qui échouent avant et passent après, images Roborazzi si
   l'affichage change ; mêmes règles côté PC avec leurs tests.
4. **Installer le build debug sur le Pixel 7** (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`) et vérifier les deux
   comportements dessus ; préparer une courte liste numérotée pour l'utilisateur.

## Téléphones

Deux téléphones peuvent être branchés. **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande**, même en lecture. Toujours `adb -s
$PIXEL7_SERIAL` et `ANDROID_SERIAL=$PIXEL7_SERIAL` (`installDebug` sans série installerait sur les deux). Sur le Pixel 7, tout est permis
(captures, dumps, installations) ; il a des appuis fantômes de l'écran tactile ; la liste d'essai « Courses17c » y est encore.

## Hors périmètre

Toute autre amélioration des listes ; la synchro.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Les deux comportements couverts par des tests qui échouaient avant, côté Android et côté PC.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Build installé sur le Pixel 7 et les deux comportements constatés dessus.

## Actions de l'utilisateur

Vérifier sur le Pixel 7 avec la liste préparée.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications et résultats) ; 2. documentation faite ;
  3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
