# 17f Listes : une tâche déplacée ne devient pas une sous-tâche par un écart du doigt

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (demande de l'utilisateur).
> Modèle : `opus` / `xhigh` (comme les 17c à 17e, même code de glisser). Dépend de : 17e. Statut : tableau de la spec.

## Objectif

L'utilisateur a validé la [17e](17e-android-liste-glisser-replie.md) sur le Pixel 7, sauf ce point (liste « Essai17d ») : quand il saisit
une **tâche** (niveau parent, par exemple « Banque ») par sa poignée pour la **déplacer** vers le haut ou le bas, il suffit que le doigt
dévie un peu **vers la droite** pour qu'elle soit insérée comme **sous-tâche** d'une autre tâche. Il demande de **désactiver** cela :
pendant le déplacement d'une tâche, un écart horizontal ne la transforme jamais en sous-tâche ; elle reste une tâche et se pose entre
deux tâches (jamais au milieu des sous-tâches d'une autre, comme le prévoient déjà les 17c à 17e).

Ce qui ne change pas :

- Faire d'une tâche une sous-tâche reste possible par le geste prévu pour cela **sans déplacement** (glisser vers la droite sur place,
  tel qu'il existe aujourd'hui), à vérifier et à garder.
- Les sous-tâches saisies gardent leur comportement actuel (y compris la sortie vers la gauche de la 17c et la 17d).
- Ce choix remplace le choix 4 de la 17d (« une tâche glissée vers la droite pendant le repli devient la dernière sous-tâche de la tâche
  au-dessus ») : le noter dans « Choix à vérifier ».

Sur le PC (`desktop/…/editor/list/`), où un décalage latéral pendant le glisser indente aussi (sous-étape 11) : appliquer la même règle
aux tâches déplacées à la souris, en gardant Tab et le geste latéral **sans déplacement** vertical s'il existe ; le noter.

## À lire avant de commencer

1. `CLAUDE.md` (en tête : **corriger un bug commence par un test qui échoue**), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Reprise de l'orchestration »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md), [17c](17c-android-liste-sortie-sous-tache.md),
   [17d](17d-android-liste-defilement-repli.md) et [17e](17e-android-liste-glisser-replie.md)

## Tâches

1. Test Robolectric avec de vrais gestes (comme `EditListDragTaskTest`) : saisir « Banque », la déplacer avec un léger écart à droite,
   la lâcher → aujourd'hui elle devient sous-tâche (le test doit **échouer** avant la correction) ; après, elle reste une tâche, entre
   deux tâches. Tests garde-fous : le geste d'indentation sur place marche toujours ; les comportements des 17c à 17e restent verts.
2. Corriger au plus simple ; même règle et mêmes tests côté PC.
3. Suite complète, installation sur le Pixel 7 seulement, liste « Essai17d » remise à son état de départ, courte liste numérotée pour
   l'utilisateur.

## Téléphones

**Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande**, même en lecture. Toujours `adb -s $PIXEL7_SERIAL` et
`ANDROID_SERIAL=$PIXEL7_SERIAL`. Le garde-fou peut refuser `uiautomator dump` ou une capture : ne pas le contourner ; le récepteur de
debug (`dump`, `>` pour une sous-tâche) et logcat restent possibles.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Test rouge avant, vert après (Android et PC) ; garde-fous verts.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Build installé sur le Pixel 7.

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

État (en cours) : commit `wip` 74e46eec : correction Android (`ListItemDragCallback`) et PC (`ListDrag`), tests rouges avant et
verts après (4 Android, 4 PC) ; restent : cas des éléments de hauteurs différentes (tests de chaque partie), suite complète,
Pixel 7, notes finales.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
