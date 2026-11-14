# 27 Note ouverte actualisée en direct ; trait à gauche des poignées (PC)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-14 (demande de l'utilisateur).
> Modèle : `opus` / `high` (choix de l'utilisateur). Dépend de : 26. Statut : tableau de la spec.

## Objectif

Retours de l'utilisateur pendant l'essai en conditions réelles, une fois la 26 réparée (« ça fonctionne maintenant ») :

1. **Une note ouverte ne se met pas à jour** : quand il modifie une note sur un appareil alors qu'elle est **ouverte** dans l'éditeur de
   l'autre, il doit la fermer puis la rouvrir pour voir le changement. Attendu : la note ouverte **s'actualise d'elle-même** (environ une
   seconde, comme le reste de la synchro), sur le **téléphone** comme sur le **PC**, pour les notes de texte comme pour les listes.
   - Ce que l'utilisateur est en train d'écrire n'est **jamais perdu** : fusion avec ses changements non enregistrés (la fusion à trois
     voies existe déjà : 04, 10, 23), curseur et sélection gardés au mieux, clavier inchangé sur Android, pas de saut de défilement.
   - L'annulation reste cohérente : décider si un changement reçu entre dans l'historique d'annulation, et le noter dans les choix.
   - Le contexte : aujourd'hui l'éditeur **tient** la note (`database.editing.begin/end` sur le PC, `hold` et `getForEditing` sur
     Android, 10 et 23) et la synchro refuse ou diffère l'écriture d'une note tenue (`applyIncoming`, 23). Il faut que la version reçue
     arrive jusqu'à l'éditeur ouvert et y soit fusionnée, sans rouvrir les pertes corrigées par les 22, 23 et 25 (note reçue pendant que
     l'éditeur s'ouvre, copie ancienne, widget).
2. **PC, éditeur de listes** : un **petit trait coloré clair** apparaît à gauche des poignées de glisser des sous-tâches (« boutons pour
   slider les sous items »). Le retirer. Le trait qui relie les sous-tâches à leur tâche, s'il en est un autre, n'est pas en cause : à
   identifier précisément, au besoin en comparant avec les images Roborazzi d'Android.

## À lire avant de commencer

1. `CLAUDE.md` (en tête : **corriger un bug commence par un test qui échoue**), `AGENTS.md`
2. La spec, dont « Reprise de l'orchestration » et « Règles communes à tous les sous-agents »
3. Ce fichier, puis les « Notes du sous-agent » de [07](07-synchro-bidirectionnelle.md), [10](10-desktop-editeur-texte.md),
   [11](11-desktop-editeur-listes.md), [22-rapport-revue.md](22-rapport-revue.md) (anomalie 2), [23](23-corrections-revue-2.md),
   [25-evaluation.md](25-evaluation.md) et [26](26-depannage-synchro-partielle.md)

## Tâches

1. Tests rouges d'abord : (a) Android, éditeur ouvert sur une note, une version reçue par la synchro → l'éditeur doit la montrer sans
   réouverture (texte, puis liste) ; (b) idem sur le PC ; (c) avec des changements locaux non enregistrés des deux côtés → rien perdu ;
   (d) image Roborazzi ou test d'interface qui montre le trait du PC puis son absence.
2. Corriger, au plus simple et au plus sûr ; garder vertes toutes les preuves des 22, 23, 25 et 26.
3. Essai réel Pixel 7 ↔ PC d'essai (`--trial`, dossier neuf) : note ouverte des deux côtés, modification de l'autre côté, actualisation
   constatée (par le récepteur de debug et les commandes `--control`, sans capture si le garde-fou refuse).
4. Installer le build sur le Pixel 7 ; préparer une courte liste numérotée pour l'utilisateur (Pixel 7 et PC d'essai, puis, **s'il le
   décide**, son Pixel 9a et son PC).

## Téléphones et données

- **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande.** Rien sur le vrai dossier de données du PC de l'utilisateur
  (`~/.local/share/com.klaver.notes`) ni sur l'app installée par le paquet.
- Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis. Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL` (les deux téléphones peuvent être
  branchés).
- Réseau parfois instable : mesurer avant d'accuser l'app ; sinon le câble (`--usb`). Pas d'app avec icône sur le bus de la session
  (`--window` du script utilise un bus privé). Une app PC d'essai lancée depuis le dépôt casse si on recompile : la relancer.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Tests rouges avant, verts après (Android et PC) ; preuves des 22 à 26 toujours vertes.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`
  vert ; `scripts/sync-e2e.sh --usb --window` vert ; build installé sur le Pixel 7 ; `.deb` reconstruit.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous,
  `CLAUDE.md`, `AGENTS.md` et la documentation si un comportement change.
- Commits intermédiaires réguliers ; messages en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (« échoue avant / passe après ») ; 2. documentation faite ; 3. ce que
  l'utilisateur doit faire (dont ce qui demande son accord).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

### Ce qui empêchait l'actualisation

L'éditeur **tenait** sa note de l'ouverture à la fermeture (`NotesBeingEdited` sur Android, `database.editing` sur le PC, 07, 10,
23) : la synchro ne l'écrivait pas tant qu'elle était ouverte, la version reçue attendait la fermeture. Rien d'autre : le PC savait
déjà fusionner dans l'éditeur ouvert ce qui change en base (`NoteEditorState.onStored`) et son enregistrement ne pouvait rien écraser
(`EditorStore.save`) ; Android ne savait ni l'un ni l'autre (il enregistre la note entière par-dessus).

### Correction (même règle des deux côtés)

1. **La note n'est tenue que tant que l'éditeur a des changements non enregistrés** (du premier changement à l'enregistrement qui
   l'écrit ; sur Android aussi pendant l'ouverture, règle de la 23 gardée). Le reste du temps, la synchro l'écrit aussitôt. Ainsi le
   texte n'est jamais changé sous le curseur pendant la frappe, et une note simplement ouverte suit l'autre appareil en une seconde.
   - PC (`NoteEditorState`) : plus de tenue à l'ouverture ; `changed()` tient, `releaseIfSaved()` rend après l'enregistrement ou
     après une fusion qui ne laisse rien à enregistrer.
   - Android (`NoteModel.holdWhileChanged`, `releaseIfSaved`) : tenue à chaque changement (`EditActivity.resetIdleTimer`), rendue à
     la fin du chargement, après chaque enregistrement, et 200 ms après un changement qui ne change rien (annulé, historique remis à
     zéro). Enregistrement automatique 5 s après le dernier changement (réglage d'Android) : c'est le plus long délai de
     l'actualisation quand on écrit sur le téléphone.
2. **Android : l'éditeur suit sa note en base et fusionne ce qui y est écrit** (`BaseNoteDao.observe`, `NoteModel.storedSignals` →
   `EditActivity.showStoredChange`) : la base relue sous le verrou des enregistrements (`NoteModel.storedChange`), fusionnée avec ce
   que montre l'éditeur, changements non enregistrés compris (`NoteModel.merge` = `mergeNote` de `:shared`, comme la synchro),
   montrée (`showMerged` : titre et texte remplacés seulement là où ils diffèrent, sans l'historique, curseur gardé, `restartInput`
   pour le clavier ; liste rechargée par `ListManager.load`, les éléments retrouvés gardant leur identité donc le focus et le
   curseur ; étiquettes, couleur, épingle, rappels, notes masquées). Note convertie (note ↔ liste) sur l'autre appareil : rouverte
   dans l'éditeur de son type. Note supprimée définitivement sur l'autre appareil : l'éditeur se ferme s'il n'a rien à enregistrer
   (sinon elle revient, comme une note changée d'un côté et supprimée de l'autre).
3. **Android : un enregistrement n'écrase jamais une version écrite depuis ce que l'éditeur montre** (`NoteModel.write`) : dans une
   transaction, la note en base comparée à la version d'où vient l'éditeur (prise en même temps que la note montrée) ; si elle a
   changé, la fusion est écrite, et l'éditeur la reprend ensuite par le point 2. C'est ce qui couvre la course « la synchro écrit au
   moment où l'utilisateur tape ». Les copies d'une fusion (note devenue liste d'un côté et changée de l'autre) sont ajoutées comme
   notes à part, sans les fichiers (qui restent à la note).
4. **Android : pièces jointes et rappels changés dans l'éditeur s'appliquent à ce que la base tient** (`NoteModel.changeInDatabase`,
   une transaction) au lieu de la liste que l'éditeur avait : une image ou un rappel reçu au même moment est gardé.
5. `onRestart` ne remet plus la version de base à celle de la base sans fusion (`refreshOriginalNote` retiré : il aurait fait
   passer une version reçue pour déjà montrée, puis l'éditeur l'aurait effacée) : le retour des rappels passe par le point 2.

**Annulation** : une version reçue n'entre pas dans l'historique ; quand elle change le titre, le texte ou les éléments, l'historique
repart de zéro (ses pas étaient faits sur un texte qui n'est plus là), comme le PC le faisait déjà.

### Trait du PC

Le « petit trait coloré clair à gauche des poignées des sous-tâches » est le trait que l'éditeur de listes du PC dessinait dans le
retrait de chaque sous-tâche (`ItemLine`, `drawBehind`, encre de la note à 12 %, clair sur une note sombre ou colorée). Android a une
vue pour ce trait (`IndentLine` de `recycler_list_item`, `colorOutlineVariant` à 25 %) mais on ne la voit pas : aucun pixel dans le
retrait de « Comté » sur `redesign_light/11_editor_list_focused.png`. Il n'y a pas d'autre trait (la poignée, le chevron et la case
sont à droite du retrait). Retiré, avec `ListColors.line` devenu inutile.

### Tests (rouges avant, verts après)

| Test | Avant | Partie prouvée |
| --- | --- | --- |
| PC `ListEditorScreenTest.nothingIsDrawnInTheIndentOfASubtask` (pixels du retrait des sous-tâches dans la vraie fenêtre rendue) | rouge (pixel (163, 263) gris du trait) | trait retiré ; images `List_*` et `Editor_list_dark` réenregistrées |
| PC `SyncSynchronisationTest.aNoteOpenInTheEditorOfTheComputerShowsAChangeOfThePhoneAtOnce` (deux vrais dossiers, canal TLS, vrai `NoteEditorState` : texte puis liste) | rouge (« Nothing happened in 10000 ms ») | plus de tenue à l'ouverture |
| PC `SyncSynchronisationTest.aNoteChangedOnBothSidesWhileOpenOnTheComputerLosesNothing` | rouge | rendue après l'enregistrement (sans `releaseIfSaved` : rouge) |
| PC `NoteEditorStateTest` (tenue seulement avec des changements non enregistrés) | adapté | tenue au changement (sans elle : rouge), rendue après |
| Android `EditorFollowsSyncTest` (vrai `EditNoteActivity` / `EditListActivity` Robolectric, vraie base Room, synchro message par message) : note et liste ouvertes actualisées, curseur gardé ; note et liste changées des deux côtés | 3 rouges sur le code d'avant (« not held », liste sans « Sel », « Trois » absent) | points 1 et 2 ; le cas des deux côtés aussi sans la fusion de `write` |
| Android `AndroidSyncStoreTest` « a save of the editor never writes over a version received… » | rouge sans la fusion de `write` (« Trois » perdu) | point 3 |
| Android `AndroidSyncStoreTest` « a reminder added in the editor keeps one received… » | rouge sans `changeInDatabase` (un rappel au lieu de deux) | point 4 |

Les preuves des 22, 23, 25 et 26 restent vertes (`AndroidSyncStoreTest` entier, `SyncReview22Test`, `SyncKnownLimitsTest`,
`SyncOfMigratedNotesTest`, `SyncSharedRevisionTest`, `RestoreReview22Test`, `SyncSessionSimulationTest`).

### Vérifications

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check
  :desktop:verifyRoborazziJvm --continue` : **vert** (Android **823** tests, `:shared` **241 + 241**, `:desktop` **741**, 0 échec ;
  images Android inchangées, images du PC `List_*` et `Editor_list_dark` réenregistrées sans le trait). `SyncBothHeldTest`
  (`:shared`, ajouté après : 3 000 ordres d'une note tenue des deux côtés puis rendue) vert.
- En route, quatre tests existants sont passés au rouge puis au vert par des corrections du code (pas des tests) :
  `NoteModelConcurrentSaveFuzzTest` (2) et `NoteModelLifecycleFuzzTest` (deux enregistrements de l'éditeur qui se chevauchent
  se fusionnaient l'un avec l'autre : base = la note du dernier enregistrement écrit quand elle est plus récente, et une fusion
  qui n'apporte rien écrit la note telle que montrée) ; `EditListUnindentSubtaskTest` (un enregistrement commencé était annulé par
  la fermeture de l'écran dans sa transaction : il est maintenant `NonCancellable`). `EditorFollowsSyncTest` vide
  `NotesBeingEdited` au départ (`clear`, pour les tests) : un test d'avant laisse un modèle jamais nettoyé qui tient la note 1.
- **Essai réel Pixel 7 ↔ PC d'essai** (`ANDROID_SERIAL=$PIXEL7_SERIAL scripts/sync-e2e.sh --build --usb --window` : câble, port
  47300, sans mDNS, dossier `--trial` neuf, bus D-Bus privé) : le nouveau scénario `ouverte` passe en entier (note ouverte dans le
  vrai éditeur du téléphone, changée par le PC : écrite et montrée en 1 s ; ouverte aussi dans le vrai éditeur du PC, changée par
  le téléphone : écrite et montrée par les deux éditeurs ; refermées, même note des deux côtés). Résultat du passage complet :
  107 vérifications réussies, 2 en échec, dans le scénario `simultane` (voir ci-dessous) ; second passage complet : **108 vérifications réussies, 0 en échec**.
- Build installé sur le Pixel 7 (par `--build`, il garde ses notes) ; `.deb` reconstruit (`:desktop:packageDebian`,
  `desktop/build/package/notes-desktop_7.11.4_amd64.deb`, non installé). Rien sur le Pixel 9a, ni sur le vrai dossier du PC ni
  sur l'app du paquet ; le worktree temporaire `../Notes-27check` (build d'avant la 27) et ses dossiers d'essai sont retirés.
- Statut : `done`. Commits de `df4950df` à celui de la fin de sous-étape, non poussés.

### Défaut trouvé, antérieur à cette sous-étape : `simultane` perd parfois une modification sur le téléphone

Le scénario `simultane` (note **tenue** des deux côtés par `edit-begin` / `edit begin`, modifiée des deux côtés, puis rendue
des deux côtés au même instant) échoue de temps en temps : « les deux modifications sont sur le PC / sur le téléphone (rien après
10 s) ». Mesuré : nouveau build 3 fois sur environ 17 passages ; **build d'avant la 27 (3fd729e2, worktree temporaire) 1 fois sur
16** : le défaut existait déjà (le chemin suivi par ce scénario, récepteur de debug, `NotesBeingEdited`, `AndroidSyncStore`,
`edit begin` du PC, n'est pas touché par la 27). Une fois, l'état final était **divergent et « à jour » des deux côtés** : le PC
avait « début (PC) / milieu / fin (téléphone) », le téléphone « début (PC) / milieu » (la ligne du téléphone perdue sur le
téléphone seulement). Le moteur en mémoire ne le reproduit pas (`SyncBothHeldTest`, 3 000 ordres des messages et des deux
remises) : la cause est probablement côté Android (`AndroidSyncStore`, ou ce que fait `SyncManager` quand une note est rendue
pendant qu'un message est en cours), ou dans les commandes d'essai (`append` relit puis réécrit la note sans transaction).
Non corrigé ici (hors périmètre, et il faut d'abord le reproduire sans le téléphone) ; à traiter dans une sous-étape de
dépannage. La 27 rend la note plus souvent (à chaque enregistrement) : la fenêtre de ce défaut s'ouvre donc plus souvent dans
l'usage réel, avec des éditeurs des deux côtés.

## Questions pour l'utilisateur

Aucune question bloquante. À décider par l'orchestrateur : ouvrir une sous-étape de dépannage pour le défaut antérieur du
scénario `simultane` (perte d'une modification sur le téléphone, rare ; voir « Défaut trouvé ») avant l'essai sur le Pixel 9a.

**Liste pour l'utilisateur** (vérification humaine ; d'abord le Pixel 7 et un PC d'essai, puis, s'il le décide, son Pixel 9a et
son PC) :

0. PC d'essai, dans un terminal : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr &&
   ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-27 --trial --sync-port 47300 --no-discovery --devices"`, puis sur le
   Pixel 7 (build déjà installé) : `adb -s $PIXEL7_SERIAL reverse tcp:47300 tcp:47300`, Notes › Paramètres › Appareils › « Ajouter
   par adresse » `127.0.0.1:47300`, appairer (même code des deux côtés). À la fin : fermer la fenêtre, `rm -r
   /tmp/notes-essai-27`.
1. Sur le PC, créer une note « Essai 27 » avec deux lignes ; l'ouvrir sur le Pixel 7 sans rien toucher → elle s'ouvre.
2. Sur le PC, ajouter une troisième ligne → **sur le Pixel 7, la ligne apparaît en 1 à 2 s dans l'éditeur ouvert**, sans le
   refermer ; le clavier ne s'ouvre pas tout seul.
3. Sur le Pixel 7, toucher la fin de la première ligne (le clavier s'ouvre), taper « A » ; tout de suite, sur le PC, ajouter « B »
   à la fin de la dernière ligne → sur le Pixel 7, « B » apparaît **environ 5 s** après la dernière frappe (le temps de
   l'enregistrement), le curseur reste après « A », le clavier reste ouvert ; sur le PC, « A » apparaît dans l'éditeur ouvert.
4. Ouvrir la même note dans l'éditeur du PC, et sur le Pixel 7 la modifier puis revenir à la liste → **l'éditeur du PC montre la
   modification en 1 à 2 s**, sans être refermé ; le curseur du PC ne saute pas.
5. Même chose avec une liste : ouverte des deux côtés, cocher un élément sur le téléphone → coché aussitôt sur le PC ; ajouter un
   élément sur le PC → il apparaît sur le téléphone ; l'élément en cours d'écriture garde le curseur.
6. Après une modification reçue, « Annuler » ne défait pas ce qui vient de l'autre appareil (il est grisé jusqu'à la prochaine
   frappe).
7. PC, éditeur de listes, note colorée ou thème sombre : **plus de petit trait clair à gauche des poignées des sous-tâches** (le
   décalage des sous-tâches reste).
8. Dire ce qui ne va pas à chaque point, ou « tout est bon ». Ensuite, s'il le décide : installer le build sur le Pixel 9a
   (`adb -s $PIXEL9A_SERIAL install -r android/build/outputs/apk/debug/Notes-7.11.4.apk`) et reconstruire / réinstaller le paquet
   du PC (`./gradlew :desktop:packageDebian`, `.deb` dans `desktop/build/`), puis refaire les points 1 à 7 avec ses appareils.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Pendant la frappe, la version reçue attend l'enregistrement** (la note n'est tenue que tant qu'il y a des changements non
   enregistrés) : le texte n'est jamais changé sous les doigts. Délai : environ 1 s sur le PC, 5 s sur le téléphone (réglage
   « Enregistrement automatique » d'Android, 5 s par défaut). L'autre choix (fusionner aussitôt, même pendant la frappe) aurait
   modifié le texte en cours de composition (clavier, accents). Où : `NoteModel.holdWhileChanged` / `releaseIfSaved`,
   `NoteEditorState.changed` / `releaseIfSaved`.
2. **Annuler** : une version reçue n'entre pas dans l'historique, et l'historique repart de zéro quand elle change le titre, le
   texte ou les éléments (ses pas, faits sur l'ancien texte, risqueraient d'effacer ce qui est arrivé). Couleur, étiquettes,
   épingle, rappels reçus ne touchent pas à l'historique. Où : `EditActivity.showMerged`, `NoteEditorState.applyMerged`.
3. **Note convertie (note ↔ liste) sur l'autre appareil pendant qu'elle est ouverte sur le téléphone** : l'éditeur se ferme et la
   rouvre dans l'éditeur de son nouveau type (le PC, lui, change d'éditeur sur place, comme avant).
4. **Note supprimée définitivement sur l'autre appareil pendant qu'elle est ouverte** : l'éditeur se ferme s'il n'a rien à
   enregistrer ; s'il a des changements non enregistrés, la note revient avec eux (règle de la fusion : changée d'un côté,
   supprimée de l'autre, elle reste). Le PC ferme l'éditeur comme avant.
5. **Liste reçue sur le téléphone** : les éléments retrouvés (même texte) gardent leur place dans la vue, le focus et le curseur ;
   un élément en cours d'écriture dont le texte a changé de l'autre côté perd le focus (le clavier reste ouvert). Pas de défilement
   forcé.
6. **Trait du PC retiré** plutôt que rendu identique à celui d'Android : celui d'Android ne se voit pas (25 % de `colorOutlineVariant`
   dans une vue de 1 dp, aucun pixel sur les images Roborazzi).
7. **Commandes d'essai ajoutées** : `--control "window open-note <id>"` (le PC montre la note dans son éditeur, sans prendre le
   focus) et `open` du récepteur de debug Android (ouvre l'éditeur d'une note) ; scénario `ouverte` de `scripts/sync-e2e.sh`,
   vérifié par une ligne de journal sans contenu de chaque app (« Open note: a version written in the database is shown »,
   « Note ouverte : version changée en base montrée dans l'éditeur »).
8. Les commandes `edit-begin` / `edit-end` (téléphone) et `edit begin` / `edit end` (PC) gardent leur sens : une note **tenue**,
   comme par un éditeur qui a des changements non enregistrés ; les scénarios `editeur` et `simultane` ont été renommés en ce sens.
