# 07 Synchro bidirectionnelle

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 03, 04, 05, 06. Statut : tableau de la
> spec.

## Objectif

Les notes se synchronisent dans les deux sens comme décrit dans « Synchro attendue » de la spec : en direct quand Notes est ouverte, dès la
sortie de l'app après une modification, périodiquement quand elle est fermée, immédiatement à l'ouverture ; le PC accepte la synchro même
sans fenêtre. Les conflits suivent la politique de la 04, les pièces jointes passent par empreinte, les traces de suppression sont
purgées, l'heure de la dernière synchro est visible des deux côtés. Aucune notification permanente sur le téléphone.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Synchro attendue », « Critères d'acceptation globaux », « Environnement de test », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md), [04](04-shared-modeles-fusion.md),
   [05](05-transport-appairage.md) et [06](06-desktop-base-donnees.md)
4. Côté Android : `utils/AutoRemoveDeletedNotesWorker.kt` et `utils/backup/AutoBackupWorker.kt` (WorkManager), les widgets
   (`android/src/main/res/xml/widget.xml` et leur fournisseur)

## Contexte utile

- Pas de service au premier plan permanent ni de serveur : une modification faite sur le PC arrive sur le téléphone à l'ouverture de Notes
  ou à la synchro périodique suivante. Les widgets doivent refléter les changements reçus.
- Pixel 7 de test (`$PIXEL7_SERIAL`) : tout est permis (forcer des tâches planifiées, tuer l'app, couper le Wi-Fi, captures). Pixel 9a :
  jamais.
- L'interface PC complète n'existe pas encore (09 en parallèle) : tester avec l'app PC en mode sans fenêtre et la couche de données (06).

## Tâches

1. Moteur de synchro commun (dans `:shared` autant que possible) et son branchement des deux côtés.
2. Déclencheurs Android selon le tableau « Synchro attendue ».
3. Côté PC : synchro dans l'app et en mode sans fenêtre ; envoi immédiat des modifications locales quand le téléphone est connecté.
4. Transfert des pièces jointes (seulement si l'autre côté ne les a pas), reprise après interruption.
5. Heure de la dernière synchro et erreurs visibles (Android : écran « Appareils » de la 05 ; PC : emplacement minimal en attendant la 09).
6. Scripts d'essai de bout en bout Pixel 7 ↔ PC, rejouables par la 18 : création, modification, suppression, conflit, pièces jointes,
   notes masquées, app tuée en pleine synchro, app en arrière-plan, synchro périodique forcée.

## Choix techniques

À la charge du sous-agent : protocole de session de synchro, ordre et regroupement des échanges, gestion des interruptions, choix précis des
tâches Android (prioritaire, périodique, contraintes), purge des traces de suppression, politique en cas d'appareil absent longtemps. Les
exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans « Choix
à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Interface PC complète (09 et suivantes), barre système et démarrage automatique (16), rappels (17).

## Conditions de succès

- Android vert : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` ; tests de `:shared` et `:desktop` verts.
- Les scripts d'essai passent sur le Pixel 7 et le PC ; résultats et commandes notés.
- Aucune notification permanente sur le Pixel 7 pendant et après les essais (`adb -s $PIXEL7_SERIAL shell dumpsys notification`).

## Actions de l'utilisateur

En fin d'étape, préparer une liste numérotée de vérifications (Pixel 7 et app PC) : modifier d'un côté, constater de l'autre, avec le
délai attendu à chaque point.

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

### Ce qui a été fait (2026-11-12)

Les notes, les étiquettes et les pièces jointes se synchronisent dans les deux sens entre le téléphone et le PC. Le même moteur tourne
des deux côtés ; chaque appareil lui donne accès à ses données par une petite interface.

| Où | Contenu |
| --- | --- |
| `shared/src/commonMain/…/shared/sync/engine/` | **Le moteur**, en Kotlin pur : `SyncSession` (une session avec un appareil : ce qu'on dit, ce qu'on fait de ce qu'on reçoit), `SyncStore` (ce que le moteur lit et écrit sur un appareil), `MemorySyncStore` (un appareil en mémoire : la référence, et l'autre appareil dans les tests) |
| `shared/src/jvmCommonMain/…/shared/sync/engine/SyncRunner.kt` | Fait tourner une session sur un canal de la 05 (un fil qui lit, un fil qui envoie), `awaitSettled` |
| `shared/…/sync/SyncMessages.kt` | Messages ajoutés : `SyncSettled`, `SyncAttachmentQuery`, `SyncAttachmentFiles` ; propriétés ajoutées : `SyncLabels.base`, `SyncNoteChange.labelIds` et `after`, `SyncNoteDeletion.after` |
| `android/…/data/sync/` | `AndroidSyncStore` (le moteur sur Room), `SyncManager` (quand synchroniser), `SyncWorker` (tâches de fond), `NotesBeingEdited` (notes ouvertes dans un éditeur), tables `SyncDevice`, `SyncNoteBase`, `PendingAttachment` (base **15**, `Migration15`) |
| `android/…/presentation/` | Écran « Appareils » : état de la synchro et date de la dernière (`DevicesViewModel`, `DevicesFragment`) ; `NoteModel` déclare la note qu'il tient ; liens `note://` (`EditNoteActivity`, `ModelExtensions`) |
| `android/src/debug/…/SyncDebugReceiver.kt` | Builds debug : ce qu'un utilisateur ferait dans l'app, par adb (pour les scripts) |
| `desktop/…/sync/` | `DesktopSyncStore` (le moteur sur la base du PC), `SyncService` (une session par canal ouvert, envoi immédiat des changements du PC, état pour l'écran), `ControlSocket` (commandes d'essai), `DevicesScreen` (état et date) |
| `desktop/…/data/` | Schéma **2** (`PendingAttachment`), `NotesWriter.asLocal`, `touchNote`, `EditingNotes` (`database.editing`), `resetDevice` qui oublie aussi l'origine des notes |
| `scripts/sync-e2e.sh` | Les essais de bout en bout Pixel 7 ↔ PC |

### Le protocole d'une session

Le téléphone ouvre un canal (05), les deux appareils déroulent la même chose (`SyncSession`) :

1. **`SyncHello`** dans les deux sens : identité de la base, compteur de changements, jusqu'où on a reçu les changements de l'autre.
   Si les deux ne sont pas d'accord (base refaite, compteur revenu en arrière, un des deux a oublié l'autre), **les deux** oublient
   leurs bases de fusion et tout est recomparé (fusion sans base : rien n'est perdu). Les accusés de réception perdus par une coupure
   sont rattrapés ici (le `received` de l'autre dit ce qu'il a appliqué).
2. **Étiquettes** (`SyncLabels`, toutes à chaque fois) : fusionnées à chaque réception (`mergeLabels`) ; un appareil renvoie les
   siennes dès qu'elles ne sont plus celles qu'il a envoyées. La base de la fusion suivante est ce que les deux tiennent quand ils
   tiennent la même chose ; le message porte l'empreinte de la base de l'émetteur, et la fusion ne s'en sert que si les deux ont la
   même (sinon fusion sans base, qui donne le même résultat des deux côtés).
3. **Notes** (`SyncChanges`), une fois les étiquettes de l'autre fusionnées : ce qui a changé depuis ce que l'autre a reçu, par
   lots (50 notes ou 1 Mo, 4 lots non accusés au plus). Chaque note reçue est fusionnée (`mergeNote`, politique `KEEP_BOTH`) avec la
   note locale et la base gardée pour cette paire d'appareils, le tout **en une transaction** (les écritures « reçues » estampillées
   de l'origine, ce que l'autre n'a pas encore écrit comme changement local) ; puis un `SyncAck` par lot, dans l'ordre. La version
   envoyée devient la base à son accusé.
4. **Fichiers** : la note reçue vient avec l'empreinte de ses fichiers ; ceux qu'on n'a pas (ni sous ce nom, ni sous un autre avec
   le même contenu) sont demandés un par un (`SyncAttachmentRequest`, à partir de ce qui est déjà reçu) et arrivent par morceaux de
   256 Kio, entre lesquels le reste continue de passer. Les fichiers à recevoir sont notés dans la base (`PendingAttachment`) :
   **une réception coupée reprend à la session suivante, là où elle s'est arrêtée**.
5. **`SyncSettled`** quand un appareil n'a plus rien à envoyer ni à attendre. Quand les deux l'ont dit en ayant tout lu de l'autre,
   la synchro est faite : la date est gardée, et une tâche de fond peut fermer le canal. Le canal ouvert continue de servir : un
   changement d'un côté repart à l'étape 2.

Ce qui rend le tout sûr quand les messages se croisent, que le canal coupe n'importe où ou qu'une note est ouverte :

- **Rien n'est accusé avant d'être écrit**, et appliquer deux fois ne change rien : une session coupée est simplement reprise.
- **Une note ouverte dans un éditeur n'est pas réécrite** : l'éditeur tient la note en mémoire et l'enregistre en entier, une
  version reçue entre-temps serait écrasée (et perdue partout). Ce qui est reçu pour elle attend, avec l'accusé de son lot, la
  fermeture de l'éditeur, puis est fusionné avec ce que l'éditeur a enregistré.
- **Les étiquettes voyagent avec leur identité** (`labelIds`), dans les notes envoyées et dans les bases gardées : un renommage fait
  d'un côté ou de l'autre pendant qu'une note est en route ne la laisse pas avec un ancien nom.
- **Une version dit de quelle version reçue elle descend** (`after`) : une version qui arrive avant l'accusé de celle dont elle
  descend est fusionnée contre la bonne base ; deux versions qui se sont croisées restent des changements locaux tant que l'autre
  n'a pas accusé (elles repartent si le canal coupe).
- **« L'autre doit recevoir ce que je tiens » est durable** (`NoteWrite.Touch`) : la note (ou la trace de sa suppression) prend une
  nouvelle révision au lieu d'être gardée en mémoire pour un renvoi.
- **Un renommage d'étiquette reçu ne cache pas un changement local pas encore envoyé** : la note concernée reste « à envoyer ».

### Quand le téléphone synchronise (`SyncManager`)

| Situation | Ce qui se passe |
| --- | --- |
| Notes à l'écran | Un canal reste ouvert avec chaque appareil appairé qui répond ; un changement de la base (`SyncDao.observeRevision`) part aussitôt, ceux du PC arrivent sur le même canal. Appareil injoignable : nouvelle tentative après 5 s, puis de moins en moins souvent (2 min au plus), avec recherche sur le réseau si l'adresse a changé |
| Sortie de Notes | Les sessions ont 8 s pour finir, puis les canaux sont fermés. S'il reste à envoyer : tâche `SyncWorker` **accélérée, sans notification**, lancée dès que le Wi-Fi est là |
| Notes fermée | Tâche `SyncWorker` **périodique, 15 min, Wi-Fi** (réseau non mesuré) : ouvre un canal, synchronise, ferme. Un changement fait sans l'app à l'écran (widget) part comme à la sortie |
| Ouverture de Notes | Canal ouvert aussitôt |

Aucun service, aucune notification (une tâche accélérée n'en affiche pas depuis Android 12). Les tâches périodiques n'existent que
s'il y a un appareil appairé. Les widgets, les alarmes des rappels et les fichiers d'une note supprimée suivent ce qui est reçu
(`AndroidSyncStore.afterWrites`). Sur le PC, `SyncService` lance une session par canal ouvert et lui signale chaque changement de la
base (`observeRevision`) : l'envoi est immédiat tant que le téléphone est connecté, avec ou sans fenêtre.

### Choix retenus, options écartées, risques

1. **Le moteur ne connaît ni le réseau, ni les fils, ni la base** (`SyncSession` : `nextOutgoing()`, `receive()`, `localChanged()`).
   C'est ce qui permet de le tester en faisant bouger les messages un par un dans n'importe quel ordre
   (`SyncSessionSimulationTest`). *Écarté* : un moteur à coroutines ou à fils dans `:shared` (ordres impossibles à rejouer).
2. **L'accès aux données est un plan appliqué d'un bloc** (`IncomingPlan`, `applyIncoming`) : le moteur lit, calcule les fusions,
   et le magasin écrit tout en une transaction, seulement si aucune note n'a changé entre-temps (sinon le moteur recalcule).
   *Écarté* : des écritures une à une (une coupure laisserait une note écrite sans sa base) ; une interface `suspend` (Room l'aurait
   voulu, mais `:shared` reste sans coroutines).
3. **Un accusé par lot, dans l'ordre** ; un lot dont une note attend un éditeur n'est pas accusé, les suivants non plus.
   *Écarté* : accuser « jusqu'à la révision d'avant la note en attente » (plus fin, mais les notes renvoyées hors de leur révision
   ne s'y rangent pas).
4. **Politique de conflit de texte : `KEEP_BOTH`** (les deux versions restent dans la note), celle par défaut de la 04. L'autre
   (`CONFLICT_COPY`) est testée par les simulations et se choisit à la création de `SyncSession`.
5. **Traces de suppression** : gardées tant qu'un appareil appairé ne les a pas accusées, **sans limite de durée** ; purgées quand
   tous les ont (à chaque synchro terminée), et toutes quand plus aucun appareil n'est appairé. Un appareil absent des mois
   retrouve donc les suppressions à son retour ; le coût est d'une centaine d'octets par note supprimée. *Écarté* : une limite de
   temps (une note supprimée reviendrait d'un appareil resté éteint plus longtemps). Pour arrêter d'attendre un appareil disparu :
   l'oublier dans « Appareils ».
6. **Tâches Android** : périodique 15 min avec contrainte « réseau non mesuré » (le Wi-Fi) ; tâche unique accélérée pour la
   sortie de l'app, avec repli en tâche normale quand le système n'accorde plus l'accéléré. **La permission
   `ACCESS_NETWORK_STATE` est de nouveau déclarée** (accordée sans question) : Android refuse de planifier une tâche avec une
   contrainte de réseau sans elle (`SecurityException` constatée sur le Pixel 7). Elle sert aussi à ne pas chercher le PC quand
   le téléphone n'est que sur le réseau mobile (`SyncManager.isOnLocalNetwork`). `SyncWorker` prend `SyncManager` dans Koin
   lui-même : sur le téléphone, WorkManager crée les tâches avec sa fabrique par défaut (voir « Problèmes rencontrés »). *Écarté* : un service au premier plan (notification) ; une alarme exacte (inutile, et visible dans la batterie).
7. **Liens d'une note vers une autre** (signalé par la 06) : traité. Envoyé, un lien `note://<id local>/<type>` devient
   `note://<identité de la note>/<type>` ; reçu, il est gardé sous cette forme, que l'éditeur Android sait ouvrir
   (`EditNoteActivity.navigateToNote`) et que la restauration d'une sauvegarde laisse tel quel. Sur le PC (sous-étape 10), un lien
   est donc toujours `note://<identité>/<type>`.
8. **Empreinte d'un fichier inconnue** : une note peut arriver sans l'empreinte d'un fichier (l'appareil qui l'envoie ne l'avait
   pas encore). L'appareil qui reçoit la demande ensuite (`SyncAttachmentQuery`), et l'autre la donne dès qu'il a le fichier.

Risques et limites connus :

- **Éditeur du PC** : l'éditeur provisoire de la 09 déclare la note qu'il tient (`MainModel.beginEditing`). **L'éditeur de la 10
  doit faire de même**, sinon une modification reçue pendant l'édition est écrasée par l'enregistrement suivant.
- **Note ouverte longtemps** : tant qu'une note reste ouverte dans l'éditeur du téléphone alors que le PC l'a modifiée, la synchro
  n'est pas « à jour » (les autres notes passent, mais les accusés attendent). Elle se termine à la fermeture de l'éditeur.
- **Renommage d'étiquette pendant qu'une note est ouverte dans l'éditeur** : l'éditeur enregistre la note avec l'ancien nom.
- **Note très longue venue du PC** : Android coupe à l'enregistrement les notes de plus de 1,5 Mo ; la synchro écrit la note
  reçue telle quelle. L'éditeur du PC (10) doit garder la même limite.
- **Wi-Fi « mesuré »** : les tâches de fond ne tournent pas sur un Wi-Fi marqué « mesuré » (partage de connexion) ; l'app
  ouverte synchronise quand même.
- **Sur un autre Wi-Fi, app ouverte** : le téléphone cherche quand même le PC (une tentative, puis toutes les 2 min au plus) ;
  sur le réseau mobile seul, il ne cherche pas.
- **Gros fichiers sur le Pixel 7** : voir « Problèmes rencontrés », point 1 (expliqué par la 07b : le réseau).
- Les traces de suppression reçues d'un appareil ne sont purgées qu'après un envoi vers lui (elles n'ont pas d'accusé propre).

### Problèmes rencontrés

1. **Expliqué par la [07b](07b-depannage-synchro-lente.md) : c'était le partage de connexion, pas le code** (le même transfert
   passe à 25 Mo/s par le câble, dix fois de suite, et un simple `nc` se fige de la même façon sur ce réseau). Constat d'origine :
   **le transfert d'un gros fichier (60 Mo) se fige par moments sur le Pixel 7.** Au milieu du transfert, le
   téléphone cesse de lire ou d'écrire sur le canal pendant des dizaines de secondes (vu dans les deux sens ; l'app est au premier
   plan, écran allumé ; le même volume passe en 2,5 s par `nc` entre le téléphone et le laptop, donc pas le Wi-Fi). Cause non
   trouvée (piste : le fil de lecture ou d'envoi du téléphone attend autre chose que le réseau ; un `kill -3` du processus pendant
   le blocage, lu par `su 0 cat /data/anr/trace_*`, le dirait). Ce qui est en place : le transport voit maintenant le blocage
   (45 s sans lecture ou sans écriture → canal perdu, `SyncConnection.pingLoop`), le téléphone rouvre un canal et **le fichier
   reprend où il s'était arrêté** ; rien n'est perdu ni corrompu (empreinte vérifiée), mais un fichier de 60 Mo peut mettre
   plusieurs minutes. Les notes et les fichiers de quelques centaines de Ko passent en une seconde, à chaque essai. Le scénario
   « app-tuee » du script (fichier de 60 Mo) a passé trois fois puis échoué trois fois sur son délai de 2 minutes.
2. **Blocage possible du transport de la 05, corrigé** : le fil qui lit répondait aux « toujours là » en attendant son tour
   d'écrire ; si l'écriture en cours ne finissait pas, il ne lisait plus et le canal restait pendu sans fin. Il ne répond plus que
   si rien n'est en train d'être écrit, et une écriture qui dure plus de 45 s déclare le canal perdu.
3. **WorkManager n'utilise pas la fabrique de Koin sur le téléphone** : l'initialisation par défaut d'androidx.startup passe
   avant `workManagerFactory()` de Koin, donc une tâche dont le constructeur a d'autres paramètres que `(Context,
   WorkerParameters)` ne peut pas être créée (`NoSuchMethodException` dans logcat pour `SyncWorker`, corrigé en le rendant
   constructible ainsi). **`AutoRemoveDeletedNotesWorker` (trois paramètres) est probablement dans ce cas depuis avant cette
   sous-étape** : la suppression automatique de la corbeille ne tournerait pas. Hors périmètre, à vérifier.
4. **Une tâche périodique de WorkManager ne se force pas** (`cmd jobscheduler run -f` : « executed before schedule », reportée).
   Le script vérifie qu'elle est planifiée avec la contrainte Wi-Fi, puis fait lancer la même tâche une fois par WorkManager
   (`SyncDebugReceiver`, commande `job`).
5. **Défauts du moteur trouvés par les simulations** avant tout essai réel, tous corrigés : changement local caché par un
   renommage d'étiquette reçu, bases de fusion en retard ou en avance après une coupure ou une note ouverte, renvois perdus à la
   coupure du canal, copie de conflit réécrite, fichier d'une copie jamais demandé, étiquettes qui divergeaient quand les deux
   appareils n'avaient pas la même base.
6. **Tests Android pollués par un test** : `SyncManagerTest` laissait tourner la synchro après lui ; la base fermée par les tests
   suivants la faisait échouer chez eux (64 échecs en cascade). `SyncManager.close()` et un garde-fou sur ses coroutines.
7. Écran du Pixel 7 verrouillé (simple balayage) pendant un essai : Notes s'ouvrait derrière et le système figeait son
   processus. Le script réveille l'écran, lève le verrou et vérifie que Notes est au premier plan.
8. Pendant la session, deux builds Gradle se sont chevauchés après un arrêt raté du premier (journal mélangé, un échec
   `EOFException` sans rapport avec le code) ; relancés proprement ensuite.

### Vérifications

- Commande (JBR) : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` → **BUILD SUCCESSFUL (11 min 59 s)** : Android **753 tests, 0 échec**
  (737 avant), `:shared` **193 sur la JVM et 193 sur Android** (161 avant), `:desktop` **214** (206 avant), `ktfmtCheck` vert,
  images de référence Android inchangées, deux images du PC réenregistrées (`Devices_paired_fr_light.png`,
  `Devices_pairing_light.png` : ligne d'état des appareils).
- **Moteur** (`:shared`, JVM et Android) : 31 tests de `SyncSession` (27 scénarios pas à pas, 4 simulations : 15 000 scénarios
  aléatoires par cible, deux appareils qui modifient notes, étiquettes et fichiers pendant que les messages circulent dans
  n'importe quel ordre, canaux coupés, notes ouvertes ; à la fin mêmes notes, mêmes étiquettes, aucun mot perdu, bases égales
  aux notes) ; 160 000 simulations de plus lancées une fois sans échec. `SyncRunnerTest` (2) sur le vrai canal TLS.
- **PC** : `SyncSynchronisationTest` (8, deux dossiers de données réels face à face : première synchro du jeu d'essai avec
  fichiers chiffrés, en direct dans les deux sens, fusion, étiquettes, note ouverte, oubli, commandes d'essai),
  `SyncHeadlessTest` (app sans fenêtre dans un autre processus), schéma 2 enregistré.
- **Android** : `AndroidSyncStoreTest` (10, la vraie base Room et les vrais fichiers face à un appareil en mémoire),
  `SyncManagerTest` (5, face à un vrai serveur sur l'interface de bouclage : en direct, sortie de l'app, tâche, PC qui a changé
  d'adresse, PC qui a oublié le téléphone), `Migration15Test`.
- **Pixel 7 ↔ PC** (`scripts/sync-e2e.sh`, app PC sans fenêtre, port 47231, découverte mDNS) : appairage, création,
  modification, suppression (corbeille et définitive), conflit hors Wi-Fi (les deux modifications des deux côtés, 8 s après le
  retour du Wi-Fi), étiquettes, pièces jointes dans les deux sens (empreintes égales), note masquée, note ouverte dans l'éditeur,
  sortie de l'app (note partie en moins d'une seconde, canal fermé), modification app fermée (envoyée par la tâche accélérée en
  5 s), tâche de synchro app fermée, aucune notification ni service au premier plan (`dumpsys notification`) : **tout passe**,
  en 0 à 2 s par vérification. Seul le scénario « app-tuee » (60 Mo) est instable (point 1 ci-dessus). Après un changement de
  réseau Wi-Fi en cours de journée (laptop passé de 192.0.2.10 à 198.51.100.10), le téléphone a retrouvé le PC tout seul.
- Fin des essais : téléphone désappairé, app PC arrêtée, dossier `/tmp/notes-sync-e2e` supprimé, réglage « rester allumé » du
  Pixel 7 remis à 0. Les notes de test restent sur le Pixel 7 (dont quatre images de 60 Mo). Rien installé sur le laptop.

### Statut

`done` côté sous-agent, avec un point non résolu (gros fichiers sur le Pixel 7, « Problèmes rencontrés » point 1). Commits
`edc81c2b` (intermédiaire) puis « feat: synchro bidirectionnelle entre le téléphone et le PC » (celui qui contient ce statut),
non poussés. Reste l'action de l'utilisateur ci-dessous.

### Ce que la suite doit savoir

- **10 (éditeur PC)** : déclarer la note éditée (`database.editing.begin(id)` / `end(id)` après le dernier enregistrement, voir
  `DraftSession`) ; liens `note://<identité>/<NOTE|LIST>` ; limite de taille d'une note.
- **12 (pièces jointes PC)** : un fichier ajouté à une note part à la synchro suivante par son empreinte ; rien à faire de plus.
- **13 (notes masquées)** : elles se synchronisent comme les autres (leur contenu passe par le canal chiffré).
- **14 (réglages)** : l'écran « Appareils » du PC affiche l'état et la date (`DeviceRow.upToDate`, `lastSync`, `problem`).
- **16 (fond, démarrage)** : rien à changer dans la synchro ; `SyncService` tourne déjà sans fenêtre.
- **17 (rappels)** : les alarmes Android sont replanifiées quand une note reçue change ses rappels (`followReminders`).
- **18 (bout en bout)** : `scripts/sync-e2e.sh` (scénarios nommés, rejouables un par un), `SyncDebugReceiver` côté téléphone,
  commandes `note …`, `label …`, `attachment …`, `edit …`, `sync wait` côté PC (refusées sur les données réelles).
- Toute modification de `SyncSession` : relancer `./gradlew :shared:allTests --tests '*engine*'` (les simulations trouvent en
  quelques secondes ce que la lecture ne voit pas).

### Action de l'utilisateur : vérifier la synchro à la main

Préparé pour être transmis tel quel. **Mis à jour par la sous-étape 07b (2026-11-12)** : le premier essai a échoué à cause du
réseau (partage de connexion), pas du code ; voir [07b](07b-depannage-synchro-lente.md). Le Pixel 7 est en anglais, les libellés
anglais sont donnés (le français entre parenthèses). L'écran du Pixel 7 reçoit des appuis fantômes vers le milieu de l'écran
(voir la 05) : si une note s'ouvre toute seule, la refermer.

Avant de commencer :

- **Le laptop et le Pixel 7 sur le vrai point d'accès Wi-Fi**, pas sur le partage de connexion d'un téléphone (il relaie mal
  entre ses clients et compte comme réseau « mesuré » : les points 8 et 9 n'y passent pas).
- **Fermer la fenêtre de l'app PC restée ouverte de l'essai du matin** (dossier `/tmp/notes-essai`), sinon le port 47231 est pris.
- Le Pixel 7 a le build debug de la 07b, n'est appairé à rien, et n'a plus les images de 60 Mo des essais : la première synchro
  envoie une soixantaine de notes de test et quelques petites images.

1. **Sur le laptop**, lancer l'app PC avec un dossier d'essai neuf, sur l'écran des appareils :
   `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-2 --devices"`
   → la fenêtre s'ouvre sur « Devices » (« Appareils »).
2. **Sur le Pixel 7**, ouvrir Notes, ⋮ › « Settings » › « Devices », toucher « laptop » (s'il n'apparaît pas : « Add by address »,
   avec l'adresse du laptop donnée par `ip -4 addr show $WIFI_IFACE`), vérifier que le code est le même sur les
   deux écrans, toucher « Pair » sur le téléphone puis cliquer « Pair » sur le PC
   → en moins de 10 secondes : sur le PC, « Pixel 7 — Connected · Up to date » ; sur le téléphone, « laptop — Available · Up to
   date ». Tant que ce n'est pas fini, la ligne dit « Synchronising… », et « Synchronising… file: 40% » quand un fichier est en
   route : le pourcentage doit avancer.
3. **Sur le PC**, cliquer « ← », puis créer une note (bouton « + » ou Ctrl+N), taper un titre et une ligne, revenir à la liste
   → **sur le Pixel 7**, revenir à la liste des notes : la note est là **en 2 secondes au plus**, sans rien toucher.
4. **Sur le Pixel 7**, ouvrir cette note, ajouter une ligne, revenir à la liste
   → **sur le PC** : la carte de la note montre la nouvelle ligne **en 2 secondes au plus**.
5. **Sur le Pixel 7**, créer une note avec une photo (ou une image du téléphone), revenir à la liste
   → **sur le PC** : la note apparaît en 2 secondes, son image quelques secondes après (selon sa taille).
6. **Sur le PC**, mettre une note à la corbeille (clic droit › « Delete »)
   → **sur le Pixel 7** : elle disparaît de la liste en 2 secondes, et se trouve dans « Deleted » (« Corbeille »).
7. **Conflit** : sur le Pixel 7, couper le Wi-Fi ; modifier la première ligne d'une note sur le téléphone, et sa dernière ligne
   sur le PC ; remettre le Wi-Fi et rouvrir Notes sur le téléphone
   → en 10 secondes au plus (le temps que le Wi-Fi revienne), la note a **les deux modifications** des deux côtés.
8. **Sortie de l'app** : sur le Pixel 7, créer une note puis appuyer aussitôt sur le bouton d'accueil
   → **sur le PC** : la note arrive en 2 secondes ; quelques secondes plus tard, « Pixel 7 — Not connected · Last synchronised: … ».
9. **App fermée** : Notes toujours fermée sur le Pixel 7, créer une note sur le PC ; attendre **15 à 20 minutes** (téléphone en
   Wi-Fi), puis ouvrir Notes
   → la note est déjà dans la liste à l'ouverture (elle y est aussi tout de suite en ouvrant Notes sans attendre).
10. **Aucune notification** : pendant tout l'essai, la barre d'état du Pixel 7 ne montre aucune icône de Notes.
11. Fermer la fenêtre du PC. Dire ce qui s'est passé à chaque point, ou seulement « tout est bon ».

**Résultat (ajouté par l'orchestrateur, 2026-11-12, soir)** : refait par l'utilisateur sur le Wi-Fi stable (laptop 192.0.2.10), build
`main` 1aadaabd (jusqu'à la 16b) depuis le worktree `Notes-essai`, dossier `/tmp/notes-essai-2` : points 0 à 10 validés, « tout
fonctionne parfaitement » ; point 9 : synchro faite app fermée et téléphone verrouillé.

Si la synchro reste sur « Synchronising… » plus d'une minute : noter si le pourcentage avance, puis lancer
`ping -c 20 <adresse du Pixel 7>` depuis le laptop (des pertes ou des temps de plus de 100 ms désignent le réseau) et garder le
journal `/tmp/notes-essai-2/logs/notes-desktop.log` (il dit pourquoi un canal a été fermé et combien de temps un fichier a mis).

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants (détail et options écartées dans « Notes du sous-agent ») :

0. **La permission `ACCESS_NETWORK_STATE` revient dans le manifeste Android** (accordée sans question à l'installation ; elle
   avait été retirée quand l'app n'avait aucun accès au réseau). Sans elle, Android refuse les synchros de fond « en Wi-Fi
   seulement ». Où le changer : `AndroidManifest.xml` ; sans elle il faudrait des tâches sans contrainte de réseau.
1. **Conflit de texte : les deux versions restent dans la note** (politique `KEEP_BOTH` de la 04, son choix 1 resté ouvert), plutôt
   qu'une note « copie de conflit ». Où le changer : `MergeOptions` passé à `SyncSession` (`SyncManager.session`,
   `SyncService.synchronise`), le même des deux côtés.
2. **Une note ouverte dans un éditeur n'est pas mise à jour pendant l'édition** : ce que l'autre appareil a changé est fusionné à
   la fermeture de l'éditeur (environ une seconde après). C'est ce qui empêche l'éditeur d'écraser une modification reçue.
3. **Traces de suppression gardées sans limite de durée** tant qu'un appareil appairé ne les a pas reçues ; purgées dès que tous
   les ont. Pour ne plus attendre un appareil disparu : l'oublier dans « Appareils ».
4. **Synchro de fond du téléphone** : tâche périodique de 15 minutes sur réseau non mesuré (Wi-Fi), et une tâche accélérée sans
   notification quand l'app est quittée avec quelque chose à envoyer. Pas de synchro de fond sur un Wi-Fi marqué « mesuré ».
5. **À la sortie de Notes, 8 secondes** sont laissées aux échanges en cours avant de fermer le canal (`SyncManager.Timings`).
6. **Appareil injoignable, app ouverte** : nouvelles tentatives après 5 s, puis de plus en plus espacées, 2 minutes au plus
   (`SyncManager.Timings.retryMaxMillis`). Un PC allumé après coup est donc rejoint en 2 minutes au plus, ou tout de suite en
   rouvrant Notes ou l'écran « Appareils ».
7. **Liens entre notes** : envoyés avec l'identité de la note visée ; l'éditeur Android ouvre les deux formes de lien.

Mineurs :

8. Base Android **15** : trois tables de plus (`SyncDevice`, `SyncNoteBase`, `PendingAttachment`), aucune note touchée. Base PC
   **2** : une table de plus (`PendingAttachment`).
9. Écran « Appareils » : une ligne d'état par appareil (« Disponible · À jour », « Synchronisation… », « Dernière synchronisation :
   date », ou la raison d'un échec). Sept textes ajoutés, en anglais et en français (`sync_status_syncing`, `sync_status_synced`,
   `sync_last_sync`, `sync_never_synced`, `sync_update_this_device`, `sync_update_other_device`, `sync_failed`).
10. Sur le téléphone, l'écran « Appareils » n'ouvre plus son propre canal pour savoir si un appareil répond : il lit l'état de la
    synchro (un second canal fermerait le premier).
11. Sans appareil appairé, les traces de suppression sont toutes purgées (elles ne servent à personne) ; un test de la 06 qui en
    attendait une a été ajusté (`DataHeadlessTest`).
12. Les commandes `send` et `received` de l'app PC (écho de la 05) sont retirées, remplacées par `sync wait` et par les commandes
    d'essai `note`, `label`, `attachment`, `edit`, refusées sur le dossier de données réel de l'utilisateur.
13. `SyncDebugReceiver` (builds debug seulement) : l'action devient `com.klaver.notes.debug.SYNC`, avec des commandes pour créer,
    modifier, supprimer, appairer, synchroniser et lister.
14. Fichiers en cours de réception sur le téléphone : `files/sync/partial/<empreinte>`, en clair comme les pièces jointes
    d'Android, supprimés après une semaine sans reprise.
15. Lots de 50 notes ou 1 Mo, 4 lots non accusés au plus, morceaux de fichier de 256 Kio (`SyncLimits`).
16. `scripts/sync-e2e.sh` : nouveau dossier `scripts/` à la racine du dépôt pour les essais rejouables.
17. `AGENTS.md` et `CLAUDE.md` : une section « Synchronisation » ajoutée (la documentation complète reste à la 19).
