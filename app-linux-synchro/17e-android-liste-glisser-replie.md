# 17e Listes : la tâche saisie reste sous le doigt quand tout se replie, chevron juste, « Annuler » sans clavier

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (demande de l'utilisateur).
> Modèle : `opus` / `xhigh` (choix de l'utilisateur). Dépend de : 17d. Statut : tableau de la spec.

## Objectif

L'utilisateur a fait la liste de vérification de la [17d](17d-android-liste-defilement-repli.md) sur le Pixel 7 (liste « Essai17d » :
« Marché » avec « Article 1 » à « Article 18 », « Banque », « Fromagerie » avec « Comté » et « Brie », « Poste »). Points 1 à 4 et 6
bons. Défauts à corriger dans l'éditeur de listes d'Android :

1. **La tâche saisie quitte le doigt quand les sous-tâches se replient** (points 5 et 7). En saisissant « Banque » (ou « Poste ») par sa
   poignée, les sous-tâches de toutes les tâches se replient bien, mais « Banque » n'est plus sous le doigt : elle part **tout en haut de
   l'écran**, et bouger le doigt **n'a plus d'effet**. Il faut lâcher (elle se pose alors en haut de la liste) puis recommencer pour la
   mettre où on voulait. Attendu : après le repli, la tâche saisie reste **sous le doigt** (la liste défile ou se recale pour cela) et
   le glisser continue sans interruption, du premier coup.
2. **Chevron faux après un glisser** (point 7) : après avoir monté « Poste » au-dessus de « Fromagerie », « Fromagerie » montre le
   chevron « déplié » mais **n'affiche pas ses sous-tâches** ; il faut toucher deux fois le chevron pour les revoir. Attendu : au lâcher,
   chaque tâche retrouve exactement son état d'avant le glisser (dépliée : sous-tâches visibles et chevron « déplié » ; repliée : l'inverse),
   et un seul appui sur le chevron suffit toujours.
3. **« Annuler » ouvre le clavier à chaque fois** (point 9). Attendu : annuler et rétablir ne font **pas** apparaître le clavier (pas de
   demande de focus avec clavier sur l'élément touché ; le clavier ne s'ouvre que si l'utilisateur touche un élément pour l'écrire). S'il
   était déjà ouvert, il peut le rester.

Le point 8 (« Fromagerie » repliée reste repliée après le glisser de « Banque ») est bon, au défaut 1 près.

Vérifier aussi le PC (`desktop/…/editor/list/`, portage de la 11 ; 17c et 17d y ont reporté leurs règles) : même état de repli
retrouvé au lâcher, même comportement d'« Annuler » vis-à-vis du focus si cela a un sens ; la tâche saisie à la souris doit rester sous
le pointeur après le repli (la 17d a fait défiler la note au repli et au dépli : vérifier que c'est juste).

## À lire avant de commencer

1. `CLAUDE.md` (en tête : **corriger un bug commence par un test qui échoue** ; éditeur de listes ; tests instrumentés), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Reprise de l'orchestration »
3. Ce fichier, puis les « Notes du sous-agent » de [11](11-desktop-editeur-listes.md), [17c](17c-android-liste-sortie-sous-tache.md)
   et [17d](17d-android-liste-defilement-repli.md) (en particulier le repli au glisser, le recalage de la tâche lâchée sur place et les
   garde-fous : tâche saisie jamais repliée, ligne reliée de nouveau, pas de réentrée dans `fitRow`)

## Tâches

1. Pour chaque défaut, un test Robolectric avec de vrais gestes (comme `EditListUnindentSubtaskTest`) qui **échoue** sur le code actuel,
   avec une liste assez longue pour que le repli déplace la tâche saisie (par exemple celle d'« Essai17d ») ; constater l'échec avant
   de corriger.
2. Corriger, au plus simple, sans casser les règles de la 17c et de la 17d ; retirer chaque partie de la correction le temps d'un essai
   pour voir son test échouer.
3. Même travail côté PC si le défaut y existe.
4. Si `ItemTouchHelper` ne permet pas de garder la vue saisie sous le doigt quand des éléments au-dessus disparaissent, l'expliquer dans
   les notes et choisir la solution la plus sûre (par exemple replier seulement les éléments **sous** la tâche saisie avant de la
   soulever, ou recaler le défilement dans la même image), en le notant dans « Choix à vérifier ».
5. Installer le build debug sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`), remettre la liste « Essai17d » dans
   son état de départ (par le récepteur de debug, `>` en tête de ligne pour une sous-tâche), et préparer une courte liste numérotée pour
   l'utilisateur reprenant les points 5, 7, 8 et 9.

## Téléphones

Deux téléphones peuvent être branchés. **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande**, même en lecture. Toujours `adb -s
$PIXEL7_SERIAL` et `ANDROID_SERIAL=$PIXEL7_SERIAL`. Sur le Pixel 7, tout est permis par l'utilisateur, mais le garde-fou de la session
peut refuser `uiautomator dump` ou une capture : ne pas le contourner ; les commandes du récepteur de debug (`dump`) et logcat restent
possibles.

## Hors périmètre

Toute autre amélioration des listes ; la synchro.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Les trois défauts couverts par des tests qui échouaient avant et passent après (Android, et PC si concerné).
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:check :desktop:verifyRoborazziJvm` vert (tests
  sensibles au temps relancés seuls).
- Build installé sur le Pixel 7, liste d'essai prête.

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

### Où j'en suis (point d'étape, commit `wip`)

- Android corrigé (non fini) : `ListItemDragCallback` (place ajoutée au-dessus et au-dessous des éléments pendant le repli,
  `roomAbove` / `roomBelow`, défilement compté depuis avant la mise en page, `requestLayout` au lâcher),
  `NestedScrollViewItemTouchHelper` (`onScrolledWhileDragging(dy, scrolled)`, bords du défilement automatique sans la place
  ajoutée, décalage de l'élément compté depuis sa place), `ListItemAdapterBase.onViewAttachedToWindow` (ligne remise sans
  être reliée), `ListManager.setState` (focus rendu seulement si un élément est en cours d'écriture, sans clavier).
- Tests : `EditListDragTaskTest` (10, vrais gestes envoyés à la fenêtre) ; rouges avant sur le code d'avant (à refaire
  proprement pour le rapport), verts après sauf « clavier fermé » (le champ ouvre le clavier en prenant le focus :
  `EditTextWithWatcher.onFocusChanged`, à traiter).
- Reste : clavier fermé, PC (`ListEditor.kt` : même place au-dessus / au-dessous dans `ListDrag` ; `ListManager.setState`
  focus), tests PC, suite complète, Pixel 7, liste d'essai, notes finales.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
