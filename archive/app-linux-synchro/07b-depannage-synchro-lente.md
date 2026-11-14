# 07b Dépannage : synchro lente ou figée

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (demande de l'utilisateur).
> Modèle : `fable` / `high`. Dépend de : 07. Statut : tableau de la spec.

## Objectif

Après la 07, l'utilisateur a voulu faire l'essai à la main (liste de la section « Action de l'utilisateur » du
[fichier 07](07-synchro-bidirectionnelle.md)) : la synchro est restée « en cours » plusieurs minutes, sans aboutir. La 07 avait déjà vu
un transfert de 60 Mo se figer par moments sur le Pixel 7 (cause non trouvée ; voir ses notes, « Point non résolu », et la piste
`kill -3`). Le réseau a changé depuis : le laptop et le Pixel 7 sont maintenant tous deux clients du **partage de connexion d'un autre
téléphone**, ce qui peut rendre les échanges entre eux lents, irréguliers, voire bloqués (relais par le téléphone qui partage, isolation
des clients, mise en veille du point d'accès).

Trouver la cause et dire clairement laquelle des deux est la bonne :

- **seulement le réseau** (partage de connexion) : le prouver par des mesures, rendre la synchro robuste à ce réseau si c'est simple
  (délais, reprise, message d'état clair plutôt qu'un « en cours » sans fin), et le dire : l'utilisateur refera les essais ce soir sur son
  vrai point d'accès Wi-Fi ;
- **un défaut du code** (transport, moteur, tâches de fond, gros fichiers) : le corriger, avec un test qui le reproduit.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : sections « Synchro attendue », « Environnement de test », « Règles communes à tous les sous-agents », « Pare-feu (ufw) »
3. Ce fichier, puis en entier les « Notes du sous-agent » de [05](05-transport-appairage.md), [06](06-desktop-base-donnees.md) et
   [07](07-synchro-bidirectionnelle.md)
4. `scripts/sync-e2e.sh`

## Contexte utile

- Laptop : `198.51.100.10/24` sur `$WIFI_IFACE` (nouveau réseau, partage de connexion). Les règles ufw sont liées à `$WIFI_IFACE` et restent
  valables. Le Pixel 7 (`$PIXEL7_SERIAL`) est sur le même réseau et branché en USB.
- Le Pixel 7 porte encore les notes de test de la 07, dont **quatre images de 60 Mo** : elles peuvent expliquer à elles seules une
  synchro interminable sur un réseau lent (premier appairage = tout envoyer).
- L'utilisateur a peut-être laissé tourner l'app PC de son essai (lancée depuis le worktree `~/projects/android-apps/Notes-essai`,
  données dans `/tmp/notes-essai`) : si le port 47231 est occupé, ne pas tuer ce processus ; le noter et attendre, ou travailler sur un
  autre dossier de données une fois le port libre. Ne pas modifier `Notes-essai`.

## Tâches

1. Mesurer le réseau entre le laptop et le Pixel 7 : latence et pertes (`ping` dans les deux sens), débit dans les deux sens (`nc` ou
   équivalent, comme la 07), stabilité sur quelques minutes. Comparer au débit que la synchro obtient.
2. Reproduire le blocage avec l'app : journaux des deux côtés (logcat filtré sur le paquet, journal de l'app PC), état des tâches
   WorkManager, vidage des fils (`kill -3` côté PC, `adb shell am dumpheap`/`debug` ou `kill -3` côté Android) pendant le blocage.
3. Séparer les causes : même essai sans les images de 60 Mo (notes légères), puis avec un gros fichier ; voir si le blocage suit le
   réseau ou le code.
4. Corriger ce qui relève du code (le plus simple qui règle la cause), avec un test qui le reproduit ; rendre l'état affiché honnête
   (« lent », « en attente », progression) si la synchro dure.
5. Vérifier : suite complète verte, et `scripts/sync-e2e.sh` (au moins les scénarios touchés). Si le réseau est seul en cause, dire
   précisément ce qui ne peut être vérifié qu'avec le vrai point d'accès.
6. Mettre à jour la liste de vérifications pour l'utilisateur du fichier 07 si elle change (adresses, délais, précautions).

## Hors périmètre

Toute nouvelle fonctionnalité ; l'éditeur du PC (la 10 travaille en parallèle sur `desktop/.../editor` et l'écran principal) ; la
configuration réseau ou pare-feu du laptop.

## Conditions de succès

- Cause établie et prouvée par des mesures ou un test (réseau, code, ou les deux).
- Si défaut du code : corrigé, test qui échouait avant et passe après, suite complète verte.
- Notes claires sur ce qui reste à vérifier sur le vrai point d'accès.

## Actions de l'utilisateur

Aucune pendant la sous-étape. En fin d'étape, si utile, une liste numérotée courte pour l'essai de ce soir sur le vrai point d'accès.

## Fin de la sous-étape

- Travail dans le **worktree `~/projects/android-apps/Notes-07b`** (branche `sous-etape-07b`) : la 10 travaille en même temps
  dans le dépôt principal. Committer sur la branche seulement, ne rien fusionner dans `main` (l'orchestrateur s'en charge).
- **Ne pas modifier `app-linux-synchro.md`** (l'orchestrateur tient le tableau) ; tout écrire ici, et un outil installé est à signaler
  dans le rapport.
- Gradle dans un worktree : ajouter `-x installLocalGitHooks`.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, cause trouvée, vérifications et résultats) ;
  2. documentation faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Conclusion (2026-11-12)

**La cause est le réseau, et lui seul : le partage de connexion.** Le code de la 07 n'a aucun défaut qui explique la synchro
« en cours » sans fin. Trois faits le montrent :

1. **Le même code, sur le même téléphone, par le câble au lieu du Wi-Fi, va 250 fois plus vite et ne se fige jamais.** Les
   232 Mio de l'essai (61 notes, 13 fichiers dont les quatre images de 60 Mo) passent en 9,5 s, cinq fois de suite ; 60 Mo du PC
   vers le téléphone en 5 s, trois fois de suite. Sur le partage de connexion, la première image de 60 Mo a mis 11 minutes.
2. **Un transfert sans aucun code de Notes se fige de la même façon sur ce réseau.** Un simple `nc` du téléphone vers le laptop
   part à 1 à 4 Mo/s pendant 5 secondes, puis s'arrête : 60 secondes sans un octet, deux fois sur trois essais.
3. **Pendant le blocage de l'essai de l'utilisateur, les deux apps attendaient le réseau.** Le fil d'envoi du téléphone était
   bloqué dans le noyau (`sendto`), avec des données en attente à chaque mesure ; le PC lisait. La connexion TCP du téléphone
   renvoyait 8,6 % de ses paquets et sa fenêtre était tombée à 1 ou 2 paquets.

Le maillon faible est la liaison **partage de connexion → laptop** : le laptop perd 6 % de ses pings vers le téléphone qui
partage, au repos, quand le Pixel 7 n'en perd aucun. Le premier appairage envoie tout dans ce sens-là (téléphone vers PC).

Les images de 60 Mo laissées par la 07 ont rendu le problème visible (240 Mo à envoyer d'un coup), elles n'en sont pas la cause :
sur un réseau sain elles passent en dix secondes.

### Les mesures

Réseau : laptop `198.51.100.10` et Pixel 7 `198.51.100.20`, tous deux clients du partage de connexion (`198.51.100.1`),
Wi-Fi 2,4 GHz canal 11.

| Mesure | Résultat |
| --- | --- |
| Ping au repos, Notes arrêtée, 100 paquets | laptop → partage : **6 % perdus**, 85 ms en moyenne (342 ms au pire) ; Pixel 7 → partage : **0 % perdu**, 24 ms ; laptop ↔ Pixel 7 : 8 à 10 % perdus, 110 à 120 ms |
| Liaison Wi-Fi du laptop (`iw`) | il émet à 229–287 Mbit/s, mais **reçoit du partage à 5,5 Mbit/s** (débit 802.11b) ou 8 à 16 Mbit/s ; signal fort (−31 à −45 dBm) |
| `nc` téléphone → laptop, 3 essais | 7 Mo en 4 s puis **60 s sans rien** ; 20 Mo en 81 s (13 Mo en 5 s, puis quelques dizaines de Ko/s) ; 15 Mo en 5 s puis **60 s sans rien** |
| `nc` laptop → téléphone, 2 essais | 20 Mo en 8,7 s et en 6,2 s (2,2 à 3,2 Mo/s), sans arrêt |
| Pings pendant un `nc` figé | laptop → partage : 37 % perdus ; Pixel 7 → partage : 0 % perdu |
| Après le troisième `nc` | laptop et Pixel 7 **ne se joignent plus du tout pendant au moins 4 min 30**, alors que chacun joint le partage |
| Synchro de l'essai de l'utilisateur (code de la 07) | 45 à 70 Ko/s en médiane, une seconde sur dix sans un octet ; 3 055 paquets renvoyés sur 35 602 ; **45 s de silence complet** (11:27:38 → 11:28:23), canal fermé puis rouvert 19 s après, fichier repris où il s'était arrêté |
| Même code par le câble (`adb reverse`) | téléphone → PC : 232 Mio en 9,5 à 9,7 s, cinq fois ; PC → téléphone : 60 Mo en 4,7 à 5,6 s, trois fois ; aucun canal perdu |

Le partage de connexion compte aussi comme réseau « mesuré » pour Android (pas de capacité `NOT_METERED`) : les tâches de fond
de la synchro n'y tournent pas, comme la 07 l'avait noté.

Le « point non résolu » de la 07 (un fichier de 60 Mo qui se fige par moments sur le Pixel 7) est très probablement ce même
réseau : le laptop était passé sur le partage de connexion pendant ses essais. Par le câble, son scénario « app-tuee » passe à
chaque fois en 2 à 4 s.

### Ce qui a été changé dans le code

Rien ne corrige le réseau. Ces changements rendent la synchro plus solide et plus lisible quand il est mauvais :

| Où | Changement |
| --- | --- |
| `shared/…/transport/TransportProtocol.kt`, `SyncConnection.kt` | **Un envoi lent n'est plus pris pour un envoi bloqué.** Le canal était déclaré perdu si un message n'était pas parti en entier en 45 s : sur une liaison à moins de 6 Ko/s, un morceau de fichier (256 Kio) n'y arrivait jamais, et le fichier ne pouvait plus avancer. Un message part maintenant par pièces de 16 Kio, et le canal n'est perdu que si rien n'avance pendant 45 s. Ce défaut n'a pas joué dans l'essai de l'utilisateur (le réseau y était trop rapide pour le déclencher) |
| `shared/…/engine/SyncSession.kt`, `SyncRunner.kt` | La session dit où en est le fichier en cours, de 0 à 100 (`filePercent`, dans `SyncProgress`) |
| Écrans « Appareils » du téléphone et du PC | **« Synchronisation… fichier : 40 % »** au lieu de « Synchronisation… » tant qu'un fichier est en route. Un texte ajouté, en anglais et en français (`sync_status_syncing_file`) |
| `desktop/…/sync/SyncService.kt` | Le journal du PC note un fichier qui a mis plus de 5 s, et un fichier coupé en route (durées seulement, jamais le contenu) |
| `android/…/sync/SyncManager.kt` | logcat (`NotesSync`) note pourquoi un canal a été perdu |
| `scripts/sync-e2e.sh` | Option **`--usb`** : les essais passent par le câble (`adb reverse`, port 47300), sans dépendre du Wi-Fi ni du port 47231 ; `NOTES_E2E_PORT` |
| `ControlSocket.kt`, `SyncDebugReceiver.kt` | `filePercent` dans la réponse de `status` (essais) |

Tests ajoutés : `TransportTest.aSlowDeviceIsNotLost` (**échoue avant le changement, passe après**),
`TransportTest.aDeviceThatStopsReadingIsLost` (un appareil qui ne lit plus est toujours détecté), `SyncRunnerTest.aFileOnItsWayTellsHowFarItIs`,
un contrôle dans `SyncSessionTest.fileCutOnItsWayIsTakenUpWhereItStopped`, `SyncManagerTest` « a long file on its way tells how
far it is », `SyncSynchronisationTest.longFileOnItsWayIsShownWithHowFarItIs`, `DevicesScreenTest.aLongFileOnItsWayShowsHowFarItIs`.

### Vérifications

- **Sur le Pixel 7, par le câble, avec le nouveau build** : 404 Mio en 15 à 17 s (même débit qu'avant, 25 Mo/s) ; l'écran
  « Appareils » du téléphone affiche « Available · Synchronising… file: 6% », puis 17 %, 26 %, puis « Available · Up to date »
  (liaison ralentie exprès à 1 Mo/s) ; liaison coupée 15 s : le canal tient et repart seul ; coupée 70 s : canal fermé après
  45 s, rouvert 8 s après le retour, fichier repris, et le journal du PC le dit (« Canal fermé … stopped answering », « Échange
  d'un fichier interrompu … après 68 s : il reprendra où il s'est arrêté »).
- **`scripts/sync-e2e.sh --usb`** (tous les scénarios) : 38 vérifications réussies, 3 échecs attendus. Deux venaient du scénario
  « conflit », qui coupe le Wi-Fi pour séparer les appareils et n'a pas de sens par le câble : il est maintenant sauté avec
  `--usb`. Le troisième est la modification faite app fermée, que la tâche de fond n'envoie pas sur un Wi-Fi mesuré. Le
  scénario du gros fichier (« app-tuee »), instable dans la 07, passe.
- **Suite complète** (JBR, `-x installLocalGitHooks`) : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck
  verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue` →
  **BUILD SUCCESSFUL** sur les sources finales : Android **754 tests, 0 échec** (753 avant), `:shared` **196 sur la JVM et 196
  sur Android** (193 avant), `:desktop` **216** (214 avant), `ktfmtCheck` vert, aucune image de référence changée. Le premier
  passage complet (13 min 34 s) n'avait qu'un échec, mon nouveau test du PC (problème 3 ci-dessous) ; les tâches du PC ont été
  relancées après correction, puis la commande entière, verte.

### Ce qui ne peut être vérifié que sur le vrai point d'accès

- La synchro **par le Wi-Fi** avec le nouveau build : je n'ai pas pu la lancer (port 47231 pris par l'app de l'essai, et le
  partage de connexion ne laissait plus passer grand-chose). Tout ce qui précède a été vérifié par le câble.
- Les points de la liste de l'utilisateur, en particulier la **sortie de l'app** et l'**app fermée** (points 8 et 9), qui
  demandent un Wi-Fi non mesuré, et le **conflit** (point 7).
- `scripts/sync-e2e.sh` sans `--usb`, scénarios « conflit » et « arriere-plan ».

La liste pour l'essai de ce soir est dans le [fichier 07](07-synchro-bidirectionnelle.md), section « Action de l'utilisateur »,
mise à jour (réseau, dossier d'essai neuf, ce que l'écran affiche, quoi regarder si ça traîne).

### État laissé

- **L'app PC de l'essai de l'utilisateur tourne toujours** (PID 601248, port 47231, `/tmp/notes-essai`). L'utilisateur a dit
  que je pouvais la fermer, mais l'outil m'a refusé l'arrêt d'un processus que je n'ai pas lancé : **il faut la fermer à la
  main**. Je n'ai rien modifié dans `/tmp/notes-essai` ni dans `Notes-essai`. J'ai arrêté Notes sur le Pixel 7 à 11:38 pour
  libérer le réseau ; son journal le montre (« Canal fermé … Connection reset »).
- **Pixel 7** : build debug de cette branche ; appairé à rien (l'appairage de l'essai a été retiré côté téléphone) ; les dix
  notes « Gros fichier » et leurs images de 60 Mo supprimées ; restent 75 notes de test et 11 petits fichiers (4,7 Mo) ;
  réglage « rester allumé » remis à 0 ; aucun renvoi de port ni ralentissement laissé. Le téléphone a changé d'adresse pendant
  les essais (`198.51.100.21`, après une coupure du Wi-Fi par le script).
- Rien installé sur le laptop. Mes dossiers d'essai sont dans le dossier temporaire de la session.

### Problèmes rencontrés

1. Ralentir la liaison du câble à 3 Ko/s (`tc netem` sur le téléphone) pour montrer le premier changement sur les vrais
   appareils n'a rien donné d'utilisable : une seule file sert les deux sens et retient aussi les accusés de réception. La
   preuve de ce changement est donc le test `aSlowDeviceIsNotLost`, pas un essai sur le téléphone.
2. `SyncSynchronisationTest` a échoué une fois sur son appairage (« no pairing with this code ») : l'outil du test acceptait
   le code avant que le PC n'ait affiché la demande. Il attend maintenant la demande. C'était dans le test, pas dans l'app.
3. Mon nouveau test du PC lisait l'état de l'écran un instant trop tôt : corrigé de la même façon.
4. `android/translations.xlsx` est régénéré par le build avec le nouveau texte et committé, comme aux étapes précédentes. Si
   la 10 ajoute aussi des textes, ce fichier binaire sera en conflit à la fusion : le reprendre d'un côté puis relancer un build.

### Statut

`done` côté sous-agent : cause établie (le réseau seul), synchro rendue plus solide et plus lisible sur un mauvais réseau,
suite verte. Reste à l'utilisateur : fermer l'app PC de l'essai du matin, puis refaire la liste du fichier 07 sur le vrai point
d'accès. Commit « fix: synchro sur un réseau lent… » sur la branche `sous-etape-07b` (celui qui contient ce statut), non
poussé, non fusionné.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **L'état affiché pendant un long transfert est un pourcentage du fichier en cours** (« Synchronisation… fichier : 40 % »),
   sur le téléphone et sur le PC. Je n'ai pas ajouté de mention « lent » ou « en attente du réseau » : un pourcentage qui
   n'avance plus le dit déjà, et la détecter proprement demandait un minuteur de plus dans chaque app. Où le changer :
   `DevicesFragment.statusText`, `DevicesScreen.deviceStatus`.
2. **Le délai de 45 s sans aucun octet avant de fermer un canal est gardé.** Sur le partage de connexion il a joué une fois ;
   le canal a été rouvert et le fichier a repris. Où le changer : `TransportTimings.idleMillis`.
3. **Les notes « Gros fichier » du Pixel 7 sont supprimées**, pour que l'essai de ce soir commence léger. Pour revoir un long
   transfert : joindre une grosse image à une note.
4. **L'appairage du Pixel 7 avec l'app de l'essai du matin est retiré côté téléphone** : l'essai de ce soir repart d'un
   appairage neuf, avec un dossier d'essai neuf (`/tmp/notes-essai-2`).
5. `scripts/sync-e2e.sh --usb` utilise le port **47300** sur l'interface de bouclage (aucune règle ufw).
6. Les tâches de fond restent limitées au Wi-Fi non mesuré (choix de la 07) : sur un partage de connexion, rien ne part app
   fermée.
