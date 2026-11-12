# 17c Android : sortir une sous-tâche de sa tâche (mauvais placement, éléments disparus, plantage)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (demande de l'utilisateur).
> Modèle : `opus` / `xhigh` (comme la 11, éditeur de listes). Dépend de : 11. Statut : tableau de la spec.

## Objectif

Bug signalé par l'utilisateur sur son **Pixel 9a** (téléphone personnel, version installée : `7.11.4-DEBUG`, **antérieure** aux
changements du chantier : ni la restructuration, ni la synchro), dans l'éditeur de listes d'Android :

1. Dans une liste, une tâche a plusieurs sous-tâches. L'utilisateur glisse **vers la gauche** une sous-tâche placée **au milieu** de ces
   sous-tâches, pour en faire une tâche normale.
2. **Premier bug** : elle devient une tâche, mais reste au milieu, coupe la tâche parente en deux et **récupère toutes les sous-tâches
   qui étaient en dessous d'elle**. Attendu : elle va **sous la tâche parente et toutes ses sous-tâches** (après le bloc), **sans aucune
   sous-tâche**.
3. **Deuxième bug** : quand il la sélectionne, **tous les autres éléments et sous-éléments disparaissent** de l'écran.
4. **Plantage** : pensant qu'ils étaient cachés, il glisse vers le haut, et l'app plante.

Corriger les trois sur **Android** (le code actuel, pas la version du 9a) et **sur le PC**, dont l'éditeur de listes est un portage
fonction par fonction de `ListManager` d'Android (sous-étape 11 : une correction des listes se fait des deux côtés, voir `CLAUDE.md`).

## À lire avant de commencer

1. `CLAUDE.md` (sections éditeur de listes, tests instrumentés), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Environnement de test »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md) et [16b](16b-android-tests-instrumentes-worker.md)
4. L'historique récent des listes : `git log --oneline -- android/src/main/java/com/klaver/notes/presentation/view/note/listitem`
   (commits sur les sous-tâches, le repli, les tâches cochées), et leurs tests Robolectric et Roborazzi.

## Tâches

1. **Lire le plantage sur le Pixel 9a, en lecture seule** (voir « Règles du Pixel 9a ») : pile d'appel du plantage, et contexte juste
   avant.
2. **Reproduire sur le code actuel** : test Robolectric ou unitaire de `ListManager` qui rejoue la séquence (sous-tâche du milieu
   glissée à gauche, puis sélection, puis glisser vers le haut), puis sur le **Pixel 7** de test (build debug actuel) si le téléphone est
   libre (voir plus bas). Vérifier si le défaut existe encore dans le code actuel ou s'il a été corrigé depuis la version du 9a ; le dire.
3. **Corriger** les trois défauts côté Android, avec un test qui échoue avant et passe après pour chacun (et une image Roborazzi si
   l'affichage est en cause).
4. **Reporter la correction sur le PC** (`desktop/…/editor/list/`, portage de la 11) avec les mêmes tests portés ; vérifier que le
   glisser à gauche d'une sous-tâche au milieu de ses sœurs se comporte pareil.
5. Préparer une courte liste numérotée pour que l'utilisateur vérifie sur le Pixel 7 (et plus tard sur le 9a, **s'il décide** d'y
   installer la nouvelle version).

## Règles du Pixel 9a (`$PIXEL9A_SERIAL`, téléphone personnel avec ses vraies notes)

- **Lecture seule, et seulement pour ce plantage.** Permis : `adb -s $PIXEL9A_SERIAL logcat -d -b crash` et
  `adb -s $PIXEL9A_SERIAL logcat -d` **filtré** sur le paquet `com.klaver.notes` et autour de l'heure du plantage (avec `grep`, `tail`,
  `--pid` ; les journaux sont **très longs** : ne jamais les afficher en entier, filtrer d'abord, écrire dans un fichier temporaire et
  n'en lire que les extraits utiles) ; si la pile n'y est pas, le journal de l'app (`notallyx-logs`, nom hérité de NotallyX, à ne pas
  renommer, voir `AGENTS.md`) par `adb -s $PIXEL9A_SERIAL exec-out run-as com.klaver.notes …` en lecture, filtré de la même façon.
- **Interdit** : installer, désinstaller, effacer, lancer ou arrêter l'app, `am`, `pm`, `input`, captures d'écran, dumps d'interface,
  lecture de la base ou des fichiers de notes, `pull` de quoi que ce soit d'autre que les extraits de journal.
- **Contenu des notes** : les journaux peuvent contenir du texte de notes de l'utilisateur. Ne jamais le citer ni le résumer dans les
  notes, le rapport ou un commit ; ne garder que les noms de classes, les piles d'appel et les messages techniques. Supprimer les
  fichiers temporaires de journaux à la fin.

## Pixel 7 de test (`$PIXEL7_SERIAL`)

Partagé avec la sous-étape 17b, qui peut s'en servir en ce moment. Avant toute commande qui installe, efface ou lance l'app sur le
Pixel 7, vérifier que le fichier
`<scratchpad>/pixel7-libre` existe
(l'orchestrateur le crée quand la 17b a fini). S'il n'existe pas : tout faire sans le téléphone (tests Robolectric), committer, puis
s'arrêter avec un rapport intermédiaire « en attente du téléphone ». Sur le Pixel 7, tout est permis (captures, dumps, installations).

## Hors périmètre

Toute autre amélioration des listes ; la synchro ; le Pixel 9a au-delà de la lecture du plantage.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` (et `-x installLocalGitHooks` dans le worktree) :

- Les trois défauts reproduits par des tests qui échouaient et passent maintenant, côté Android et côté PC.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Essai sur le Pixel 7 quand il est libre.

## Actions de l'utilisateur

Vérifier sur le Pixel 7 avec la liste préparée ; décider lui-même s'il installe la nouvelle version sur son Pixel 9a.

## Fin de la sous-étape

- Travail dans le **worktree `~/projects/android-apps/Notes-17c`** (branche `sous-etape-17c`) : la 17b travaille en même temps
  dans le dépôt principal. Committer sur la branche seulement, ne rien fusionner dans `main` (l'orchestrateur s'en charge).
- **Ne pas modifier `app-linux-synchro.md`** (l'orchestrateur tient le tableau) ; tout écrire ici.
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
