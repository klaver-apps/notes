# 06 Synchronisation

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `fable` / `high` (tâche critique). Dépend de : 04. Statut :
> tableau de la spec.

## Objectif

Les documents se synchronisent entre le téléphone et le PC sans rien perdre :

- le format d'échange monte (D15) ;
- les fichiers des pages passent par empreinte, avec reprise (D14) ;
- les pages fusionnent (D24) ;
- la marque « OCR à refaire » est transportée et fusionnée (D25, D36).

Un appareil qui n'est pas à jour refuse la session avec un message « mettez à jour l'app », sur les deux écrans « Appareils ».

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (« Synchronisation », « Transport and pairing »).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D14, D15, D24, D25, D35, D36, « Règles du chantier », « Risques ».
3. Ce fichier, puis les « Notes du sous-agent » de [04](04-modele-bases.md) (modèle, empreinte d'une page, état intermédiaire laissé
   pour la synchro) et `docs/agent/documents-scan.md`.
4. `docs/agent/synchronisation.md`, `docs/agent/appairage-transport.md` ; au besoin
   `archive/app-linux-synchro/07-synchro-bidirectionnelle.md`, `07b-depannage-synchro-lente.md`, `28-relecture.md`.
5. `:shared` : `sync/SyncFormat.kt`, `sync/engine/SyncSession.kt`, `MemorySyncStore.kt`, `merge/` (`NoteMerge.kt`, `OrderMerge.kt`,
   `ItemsMerge.kt`), et les tests `SyncSessionSimulationTest`, `SyncKnownLimitsTest`, `SyncFormatTest`, `NoteMergeTest`.
6. Android : `data/sync/AndroidSyncStore.kt`, `SyncManager`, l'écran « Appareils » (`DevicesFragment`, `DevicesViewModel`),
   `android/src/debug/` (`SyncDebugReceiver`). PC : `desktop/…/desktop/sync/` (`DesktopSyncStore.kt`, écran « Appareils »).
7. `scripts/sync-e2e.sh`.

## Contexte utile

- **Format** : `SyncFormat` est en `VERSION = 2`, `READABLE_SINCE = 1`. D15 : le format monte avec `READABLE_SINCE`. Un appareil trop
  ancien ou trop récent pour l'autre refuse la session et dit « mettez à jour l'app » sur les deux écrans « Appareils ». Rien ne se perd,
  et les anciennes versions du format se lisent toujours.
- **Fichiers (D14)** : originaux et pages traitées, par empreinte, comme les pièces jointes : morceaux de 256 Kio, reprise d'un fichier
  interrompu, `PendingAttachment`, progression `SyncProgress.filePercent`.
- **Fusion des pages (D24)** : le sous-agent choisit la meilleure fusion (ajouts, suppressions, ordre, réglages d'une page changés des
  deux côtés), la réalise et la documente. Il suit les règles de la fusion actuelle :
  - rien ne se perd en silence ;
  - le même résultat quel que soit l'ordre d'arrivée ;
  - `SyncSessionSimulationTest` reste vert, avec des documents dans les simulations.
- **« OCR à refaire » (D25, D36)** : la marque est transportée et fusionnée. Le texte refait par le téléphone (12) revient au PC.
  Définir ce qui se passe quand le PC change encore la page pendant l'OCR du téléphone : le résultat dont l'empreinte ne correspond plus
  est jeté et la page reste à refaire.
- **Limites connues** : relire `SyncKnownLimitsTest` et la décision D33 prise en 04 (dans ses notes). Les limites restent telles quelles,
  sauf si la réponse D33 les a levées. Ne jamais « réparer » une limite en affaiblissant `SyncSessionSimulationTest`.
- **Règles d'`AGENTS.md`** :
  - un éditeur tient sa note seulement quand il a des changements pas encore enregistrés ;
  - les versions reçues d'une même note se fusionnent dans l'ordre d'envoi ;
  - jamais deux sessions avec le même appareil ;
  - jamais `UNPAIRED` sans avoir lu la liste des appareils ;
  - chaque note a sa révision ;
  - ne jamais journaliser ce qu'échangent les appareils.
- **Messages** : textes dans `android/src/main/res/values*/strings.xml`. Ceux du PC suivent les règles du design commun
  (`docs/agent/desktop-regles.md`, clés `desktop_*` si le texte est propre au PC).
- **Essais (D35)** : `sync-e2e.sh` (Pixel 7 ↔ PC), étendu aux documents. Le téléphone crée des documents avec des pages par
  `SyncDebugReceiver` (build debug seulement) : l'étendre. `scripts/*.sh` est ignoré par `.gitignore` : un nouveau script s'ajoute avec
  `git add -f`. Toujours `adb devices -l` et la série ; un seul agent à la fois sur le Pixel 7.
- **Mesure** : temps de synchro d'un document de 20 pages en Wi-Fi, Pixel 7 ↔ PC. Le partage de connexion lent est un risque connu
  (`07b-depannage-synchro-lente.md`).

## Tâches

Résultats attendus (la manière revient au sous-agent) :

1. Le nouveau format d'échange avec les documents (`VERSION`, `READABLE_SINCE`), les anciennes versions toujours lues, et les tests de
   `SyncFormatTest`.
2. Le refus « mettez à jour l'app » sur les deux écrans « Appareils », quand l'autre appareil est trop ancien ou trop récent.
3. Le transport des fichiers des pages (originaux et pages traitées) par empreinte, avec reprise.
4. La fusion des pages, documentée dans `docs/agent/synchronisation.md` et `docs/agent/documents-scan.md`, avec ses tests.
5. La marque « OCR à refaire » et le texte refait, transportés et fusionnés.
6. La fin de l'état intermédiaire laissé par 04 : les documents passent par la synchro.
7. `SyncSessionSimulationTest` avec des documents ; `SyncKnownLimitsTest` relu, et ses conclusions notées.
8. `sync-e2e.sh` étendu aux documents (et `SyncDebugReceiver`), passé sur Pixel 7 ↔ PC ; le temps d'un document de 20 pages en Wi-Fi,
   noté dans `docs/agent/documents-scan.md`.
9. `AGENTS.md` (« Synchronisation ») à jour.

## Choix techniques

À la charge du sous-agent :

- l'algorithme de fusion des pages ;
- les changements du format (champs, versions, lecture des anciennes) ;
- le transport des fichiers des pages (reprise du mécanisme des pièces jointes ou non) ;
- la fusion de la marque « OCR à refaire » et du texte OCR ;
- la forme du refus.

Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans
« Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Les sauvegardes (07) ; l'OCR lui-même sur le téléphone (12) ; le retravail des pages sur le PC (19) ; les écrans des documents.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test` : vert, avec `SyncSessionSimulationTest` qui
  contient des documents (deux appareils, tout ordre, coupures).
- Tests de la fusion des pages : ajouts, suppressions et ordre des deux côtés, réglages d'une même page changés des deux côtés, résultat
  indépendant de l'ordre d'arrivée, rien de perdu.
- Test du refus d'un appareil trop ancien et d'un appareil trop récent.
- `scripts/sync-e2e.sh` avec des documents : passe sur Pixel 7 ↔ PC (commande et sortie notées), temps d'un document de 20 pages noté.

## Actions de l'utilisateur

Aucune, sauf si le Pixel 7 est verrouillé : le dire dans le rapport, l'orchestrateur demande le geste.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés et l'essai `sync-e2e.sh` (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

### État (2026-11-22) : terminé, essai Pixel 7 ↔ PC passé (29 sur 29 en Wi-Fi et par le câble)

**Statut** : `done` — commentaire : « format 3, fusion des pages, refus, simulation et tests verts ; `sync-e2e.sh`
des documents passé sur Pixel 7 ↔ PC en Wi-Fi et par le câble ; 20 pages : 8 s et 15 s par le câble, 494 s et 665 s
sur le Wi-Fi de ce soir, en panne sous charge (mesuré hors de l'app) : mesure Wi-Fi à refaire en 21 ».
Commits sur `main`, non poussés : `59b1637d` (moteur et branchements), `8d978f5c` (essais, commandes d'essai,
suppression croisée, documentation), `29cd34e5` (notes), `b26bd72b` (script : arrêt sans Wi-Fi ou sans appairage),
puis le commit de fin (notes, mesure, statut).
Commons inchangé.

**Troisième passage (2026-11-21 au soir et nuit, après la réponse A à Q2)** : aucun code de l'app touché, aucun
réglage des scénarios nécessaire, aucun test Gradle relancé (rien n'a changé depuis la suite verte du premier
passage). Pixel 7 seul visé (`adb -s`), déverrouillé, connecté au Wi-Fi du laptop ; port 47231 libre.

1. **Premier essai en Wi-Fi** (22:22, `scripts/sync-e2e.sh appairage documents document-20-pages`) : 19 réussies,
   10 en échec, toutes sur des délais dépassés ; 20 pages : PC → téléphone 766,1 s, téléphone → PC pas fini en
   900 s. Repris à la main (app PC d'essai gardée, mêmes commandes) : le blocage vient et repart d'un essai à
   l'autre. Pendant un blocage : l'app PC attend, rien à envoyer (`kill -3`) ; le téléphone a envoyé sa demande de
   fichier (trace `NotesSyncTrace`) ; `ping` laptop → téléphone 100 % de pertes ; `ss -tni` des deux côtés : paquets
   sans accusé, retransmissions, `backoff:6`. **C'est le réseau, pas le code** (démarche de
   `archive/app-linux-synchro/07b-depannage-synchro-lente.md`).
2. **Réseau mesuré hors de l'app** (`nc`, le téléphone écoute ; `ping` en parallèle) : au repos, 0 % de pertes sur
   60 s. Sous charge, un premier envoi de 88 Mo passe à 20 ou 30 Mo/s, les suivants tombent à 1 ou 2 Mo/s puis à
   rien (0 Mo en 44 s), avec 75 à 89 % de `ping` perdus et des trous jusqu'à 8,6 s. Même chose après le
   redémarrage du point d'accès par l'utilisateur (00:15). `ping` de chaque tronçon pendant un envoi : laptop →
   point d'accès 34 % de pertes, laptop → téléphone 58 %, téléphone → point d'accès 0 % : le tronçon qui perd est
   celui du laptop. L'utilisateur a constaté le même soir des lenteurs de son navigateur sur ce laptop.
3. **Essai par le câble, sur le port 47231** (23:43, 2 min 37 s), pour écarter le réseau :

   ```text
   $ NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb appairage documents document-20-pages
   == Appairage ==
     ok    appairés (code …)
     ok    canal ouvert et à jour des deux côtés (0 s)
   == Documents (pages et fichiers dans les deux sens, page retravaillée, pages fusionnées) ==
     ok    document du téléphone sur le PC, avec ses deux pages (0 s)
     ok    fichiers de ses pages sur le PC, mêmes empreintes (photos, pages, textes) (2 s)
     ok    mêmes pages des deux côtés (1 s)
     ok    texte lu par le téléphone trouvé par la recherche du PC (1 s)
     ok    document du PC sur le téléphone (1 s)
     ok    fichiers de sa page sur le téléphone, mêmes empreintes (1 s)
     ok    texte écrit sur le PC trouvé par la recherche du téléphone (1 s)
     ok    page retravaillée sur le PC arrivée sur le téléphone (1 s)
     ok    elle est « OCR à refaire » sur le téléphone (1 s)
     ok    son ancien texte sert toujours à la recherche du téléphone (0 s)
     ok    texte lu sur l'image d'avant : jeté, la page reste à refaire
     ok    page relue par le téléphone
     ok    texte refait revenu sur le PC, lu sur la nouvelle image (0 s)
     ok    trouvé par la recherche du PC (0 s)
     ok    fichiers des pages à jour des deux côtés (2 s)
     ok    appareils séparés (0 s)
     ok    mêmes quatre pages des deux côtés après la séparation (2 s)
     ok    page déplacée sur le téléphone en tête, page ajoutée à la fin
     ok    page retravaillée des deux côtés : les deux images sont gardées, l'une après l'autre
     ok    fichiers des pages sur les deux appareils, mêmes empreintes (5 s)
     ok    document supprimé sur le PC supprimé sur le téléphone (0 s)
     ok    à jour des deux côtés (1 s)
   == Document de 20 pages (temps de synchro, par le câble) ==
     ok    à jour des deux côtés avant la mesure (1 s)
     document fait sur le téléphone en 26.4 s (20 photos de 3500000 octets, 20 pages de 900000 octets, 20 textes)
     ok    document de 20 pages du téléphone entier sur le PC (8 s)
     MESURE téléphone → PC : 34.2 s, création comprise
     ok    ses 60 fichiers sur le PC, mêmes empreintes (27 s)
     ok    document de 20 pages du PC entier sur le téléphone (15 s)
     MESURE PC → téléphone : 14.7 s
     ok    ses 40 fichiers sur le téléphone, mêmes empreintes (19 s)
   Résultat : 29 vérifications réussies, 0 en échec
   ```

4. **Deuxième essai en Wi-Fi** (23:46, 22 min, juste après un envoi brut de 88 Mo en 2,6 s sans perte) : même
   commande que le premier, **29 réussies, 0 en échec**. Les vérifications de `documents` ont les mêmes temps que
   par le câble (0 à 3 s ; « appareils séparés » 41 s et « mêmes quatre pages » 34 s : le Wi-Fi du téléphone coupé
   puis rallumé, revenu seul). Les deux lignes de mesure :

   ```text
     document fait sur le téléphone en 26.6 s (20 photos de 3500000 octets, 20 pages de 900000 octets, 20 textes)
     ok    document de 20 pages du téléphone entier sur le PC (467 s)
     MESURE téléphone → PC : 493.7 s, création comprise
     ok    ses 60 fichiers sur le PC, mêmes empreintes (20 s)
     ok    document de 20 pages du PC entier sur le téléphone (665 s)
     MESURE PC → téléphone : 665.1 s
     ok    ses 40 fichiers sur le téléphone, mêmes empreintes (18 s)
   ```

   Trois envois bruts de 88 Mo faits juste après (00:09) : 1 Mo/s avec 82 % de `ping` perdus, 20 Mo/s, puis rien
   en 79 s. Les 494 s et 665 s sont donc le temps de ce réseau, pas celui de l'app : par le câble, les mêmes 88 Mo
   passent en 8 s et 15 s. Sur ce réseau l'app a fait ce qu'elle doit : canal perdu après 45 s sans octet, rouvert
   (vu dans le journal du PC et la trace du téléphone à la reprise à la main), fichiers manquants redemandés, tout
   arrivé avec les mêmes empreintes, aucune vérification en échec.
5. **Mesure en Wi-Fi sur un réseau sain : pas faite.** Elle n'a pas de sens tant que le laptop perd des paquets sous
   charge ; à refaire en 21 (deux à trois minutes quand le réseau va bien), en vérifiant d'abord le réseau.
6. État laissé : dossier d'essai effacé, app PC d'essai arrêtée, port 47231 libre, PC d'essai oublié du téléphone,
   0 note sur le téléphone, debug de `29cd34e5` installé sur le Pixel 7, Wi-Fi du téléphone connecté (« Connexion
   automatique » activée par l'utilisateur). Le Pixel 9a a été branché pendant le passage : jamais visé.

**Deuxième passage (agent de reprise, 2026-11-21 au soir)** : aucun code de l'app touché, aucun test relancé (rien
n'a changé depuis la suite verte du premier passage).

- Q1 répondue (A) : port 47231 libre, vérifié. `adb devices -l` : le Pixel 7 seul, déverrouillé.
- `scripts/sync-e2e.sh --build appairage documents document-20-pages` lancé : compilation et installation du debug
  faites, puis **appairage en échec** : le téléphone ne joint pas le PC (`ENETUNREACH`, « Network is unreachable »).
  Tout le reste a échoué en cascade, chaque vérification attendant son délai (44 min, 3 réussies, 25 en échec) :
  **ce passage ne dit rien du code**, aucun échange n'a eu lieu, aucune ligne « MESURE ».
- Cause : **le Pixel 7 n'est connecté à aucun Wi-Fi.** Son Wi-Fi est allumé, le réseau du laptop est enregistré sur
  le téléphone et à portée, mais sa « Connexion automatique » est désactivée (journal du Wi-Fi du téléphone :
  réseau écarté à chaque recherche, « auto join disabled », depuis avant le lancement de l'essai) : le téléphone ne
  le rejoint jamais seul. Éteindre puis rallumer le Wi-Fi par adb n'y change rien (essayé, 60 s). C'est le cas déjà
  relevé par `archive/app-linux-synchro/18-tests-bout-en-bout.md` (« Réseau » et « Résultats »).
- Je ne l'ai pas connecté moi-même : il faudrait soit toucher les réglages Wi-Fi du téléphone à l'aveugle ou avec un
  dump de l'interface (interdit sans accord), soit le mot de passe du réseau, que personne ne m'a donné (je ne suis
  pas allé le chercher sur le PC). `--usb` ne règle rien : il demande un autre port (accord nécessaire, et Q1 a
  choisi le Wi-Fi) et Notes ne cherche pas le PC quand le téléphone n'a aucun réseau local.
- **Script réglé** (seuls changements, essayés tous les deux sur le Pixel 7 sans Wi-Fi) :
  - au démarrage, il attend 30 s que le téléphone ait une adresse Wi-Fi, sinon il s'arrête (code 2) en disant de
    connecter le téléphone : 40 s au lieu de 44 min ;
  - un appairage en échec arrête la suite (« Appairage impossible : les scénarios suivants ne sont pas lancés »,
    code 1), essayé avec une copie jetable du script sans la première vérification.
  Le chemin normal (téléphone connecté, appairage réussi) a tourné au troisième passage.
- État laissé : dossier d'essai `/tmp/notes-sync-e2e*` effacé, app PC d'essai arrêtée, port 47231 libre, PC d'essai
  oublié du téléphone, notes d'essai supprimées du téléphone (0 note, 30 Kio de fichiers), Wi-Fi du téléphone
  allumé comme avant, debug de `29cd34e5` installé sur le Pixel 7.

**Ce qui reste** : rien pour 06. Pour 21 : la mesure des 20 pages en Wi-Fi sur un réseau sain (voir « Ce que la
suite doit savoir »).

**Vérifications** (`export JAVA_HOME=~/android-studio/jbr`) :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :scan-core:test
  :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue` : **vert** (BUILD SUCCESSFUL, 15 min, sur l'état
  committé). Android 950 tests, PC 972, `:shared` 319 (JVM) et 319 (Android), `:scan-core` 33 ; aucun échec ; ignorés :
  les 3 d'avant (`SyncOnceSimulationTest`), le test de mesure ajouté, 1 de FairScan. Aucune image Roborazzi ne change.
- `SyncSessionSimulationTest` contient des documents (un document scanné sur le téléphone, un importé sur le PC, des
  documents créés en route ; pages ajoutées, retirées, déplacées, retravaillées, lues, marquées « à refaire » des deux
  côtés, n'importe quel ordre, coupures, éditeurs, copies anciennes) : 31 000 scénarios verts. Il vérifie en plus
  qu'aucune page scannée ni image retravaillée ne se perd, et que chaque fichier nommé par une page est sur les deux
  appareils.
- Rouges avant, verts après (vérifié en retirant la correction, une à une) : `PagesMergeTest` (9 tests rouges sur la
  fusion d'avant, dont `aDocumentStaysInTheBinWhenOnlyATextIsRead…` : `expected:<DELETED> but was:<NOTES>`) ;
  `SyncDeletionCrossedTest` (2 rouges, puis 1 rouge de plus sur ma première correction : voir « Problèmes ») ;
  `DocumentSyncTest` (2 rouges : fichier `processed1.jpg` encore là) ;
  `SyncManagerTest` « a computer whose app is of before the documents… » (`[UPDATE_OTHER_APP, null]` : le message
  disparaissait à chaque nouvel essai) ; `SyncSynchronisationTest.aPhoneOfBeforeTheDocuments…` (le PC affichait
  « connecté » pendant le nouvel essai).
- Pixel 7 (`adb devices -l` : lui seul, déverrouillé) : debug de l'état committé installé, app lancée, tampon `crash`
  vide. Commandes de
  documents du récepteur de debug essayées une à une sur la vraie base et les vrais fichiers : `document` (2 pages,
  6 fichiers avec empreintes, texte trouvé par `search`), `page-rework` (page « à refaire »), `page-read` avec
  l'ancienne empreinte (`CHANGED`) puis sans (`WRITTEN`), `page-add`, `page-move`, `page-stale`, `page-remove`,
  `delete` (plus aucun fichier). Le téléphone n'a aucun appareil appairé et aucune note.
- App PC : lanceur construit, lancé sans fenêtre et **sans réseau** (`--headless --trial --no-sync`, dossier
  `/tmp/notes-essai-06-commandes`, effacé ensuite) : `attachment add`, `note create` (type DOCUMENT), `page text`,
  `data search`, `page rework`, `note delete` répondent comme attendu.
- `scripts/sync-e2e.sh` Pixel 7 ↔ PC et la mesure des 20 pages : faits au troisième passage (voir « État »), après
  le port 47231 pris (premier passage) et le Pixel 7 sans Wi-Fi (deuxième).

**Fait, par module** (références à jour : `docs/agent/synchronisation.md`, « Documents » ;
`docs/agent/documents-scan.md`, « Synchronisation des documents ») :

- **`:shared`**
  - `SyncFormat` : `VERSION = 3`, `READABLE_SINCE = 3`, `OLDEST_READ = 1` ; `DOCUMENTS_EXCHANGED` et `isExchanged`
    retirés. Aucun message nouveau : seuls le type `DOCUMENT` et `Note.pages` (déjà là depuis 04) justifient la montée.
  - `merge/PagesMerge.kt` : `mergePages`, appelée par `NoteMerger.pages()`. `NoteMerger.rewritten` ne compte plus un
    texte lu comme une réécriture (un document ne sort plus de la corbeille parce que le téléphone a lu une page).
  - `SyncSession` : les documents partent comme les notes ; `partingHello` ; correction de la suppression croisée
    dans `plan()`. `SyncRunner` : le hello d'adieu est envoyé avant de fermer le canal.
  - Tests : `PagesMergeTest` (20, dont 3 000 tirages), `SyncDocumentsTest` (12, remplace
    `SyncDocumentsNotExchangedTest`), `SyncFormatTest` (4 de plus), `SyncDeletionCrossedTest` (5),
    `SyncSessionSimulationTest` (documents), `SyncSessionTest` (hello d'adieu).
- **Android** : `AndroidSyncStore.dropPageFiles` (fichiers de pages plus nommés après une version reçue, index du
  texte suivi), fichier de texte adopté ou copié indexé ; `SyncManager` (`SyncProblem.isVersion`, message gardé,
  `Outcome.INCOMPATIBLE`) ; `SyncDebugReceiver` (commandes de documents). Tests : `DocumentSyncTest` (5),
  `SyncManagerTest` (2 de plus).
- **PC** : `SyncService` et `DevicesScreen` (message gardé pendant un nouvel essai) ; `DesktopSyncStore` (index du
  texte pour un fichier adopté ou une copie) ; `ControlSocket` (`page add|remove|move|rework|text|stale`,
  `data search`, dans `--help`). Tests : `SyncSynchronisationTest` (6 de plus), `ControlSocketTest`.
- **Essais** : `scripts/sync-e2e.sh`, scénarios `documents` et `document-20-pages`.
- **Documentation** : `docs/agent/synchronisation.md`, `docs/agent/documents-scan.md`, `AGENTS.md` (« Documents »,
  « Synchronisation »), site (`troubleshooting.mdx` : les deux vrais messages « Update Notes on this / the other
  device »), contexte technique de la spec.

**Choix techniques** (détail et options écartées : `documents-scan.md`, « Fusion des pages »)

- **Fusion des pages** : par `id`, ordre par `mergeOrder` (celui des listes), chaque page en trois parties (ce dont
  elle est faite, son image, son texte). Le point structurant : une page **retravaillée des deux côtés garde ses deux
  images**, en deux pages qui se suivent. *Écartés* : la page de la version changée en dernier (une perte sans rien
  dire, contraire à D24) ; la fusion des réglages champ par champ (personne n'a le fichier des réglages fusionnés : il
  faudrait un traitement d'image en fond à la réception sur les deux appareils, et le même réglage changé des deux
  côtés resterait à trancher). *Risque* : des pages en double dans les fusions sans base (réappairage après trois
  mois, copie ancienne remise) quand une page a été retravaillée d'un seul côté entre-temps ; c'est la règle des
  textes sans base (les deux versions sont gardées), jamais une perte.
- **Format** : rien n'est ajouté aux messages. La montée de `READABLE_SINCE` suffit à faire refuser la session par
  l'ancienne app (elle le faisait déjà pour toute version future : `SyncDecoded.TooNew`), ce qui évite toute
  négociation.
- **Fichiers des pages** : le mécanisme des pièces jointes tel quel (c'était préparé par 04).
- **« OCR à refaire »** : pas transportée, calculée du résultat de la fusion ; le texte suit la règle « le texte de
  l'image montrée gagne ».
- **Forme du refus** : les messages et les états existaient (`UPDATE_THIS_APP`, `UPDATE_OTHER_APP`). Ajouté : chaque
  appareil dit son hello même en échec (les deux écrans le savent toujours), le message ne clignote plus, le téléphone
  espace ses essais.

**Problèmes et trouvailles**

- **Défaut du moteur de synchro, sans rapport avec les documents** : la simulation avec des documents a tiré d'autres
  scénarios, et l'un (graine 3062) a fini avec une note présente sur un appareil et absente de l'autre, les deux
  disant « à jour ». Enchaînement : le téléphone change une note puis la remet comme avant ; pendant ce temps le PC,
  qui n'a pas encore lu le premier changement (note ouverte dans son éditeur), la supprime ; le téléphone, dont la
  note est revenue à l'état commun, accepte la suppression ; le PC lit ensuite le changement en attente et fait
  revenir la note. Corrigé dans `SyncSession.plan()` (test d'abord : `SyncDeletionCrossedTest`). Cela touche toutes
  les notes : à relire à la revue finale (22).
- **Ma première correction créait un échange sans fin**, que la simulation ne voyait pas : gardée sans condition, une
  note renvoyée telle quelle pendant que l'autre appareil la supprime faisait répondre les deux appareils l'un à
  l'autre indéfiniment dès que leurs messages se croisaient. Trouvé en relisant, reproduit par un test
  (`aNoteSentAgainUnchangedWhileItIsDeletedThereIsDeletedOnBoth` : « The devices never stop talking »), corrigé : la
  note n'est gardée que si une version envoyée et pas encore lue diffère de la note commune.
- **Limite plus ancienne que ce chantier, relevée en cherchant** : la simulation ne faisait jamais se croiser tous les
  messages (un appareil répond à tout avant que l'autre parle). Avec un ordre où tout se croise, tour après tour
  (`Link.runCrossing`, ajouté), environ 2 scénarios sur 1 000 ne s'arrêtent jamais (les deux appareils se renvoient la
  même note, sans qu'elle grossisse), **sur le code d'avant la sous-étape aussi** (vérifié sur `b05dd4d7` dans un
  worktree jetable : 3 sur 2 000 sans suppressions, 10 sur 4 000 avec ; après mes changements : 5 et 9 sur 4 000). Rien
  d'autre ne casse sous cet ordre (mêmes notes, rien de perdu). Je n'y ai pas touché (hors périmètre) : test de
  mesure ignoré `changesInAnyOrderWhenEveryMessageCrosses`, à regarder à part (noté dans la spec pour 22).
- **Port 47231 pris** (premier passage ; réglé depuis, Q1) par l'app PC installée (`/usr/bin/notes-desktop`, lancée, les vraies données) : l'app d'essai
  ne peut pas écouter. Je n'ai ni quitté cette app ni pris un autre port (`--usb` utilise 47300) : les deux demandent
  l'accord de l'utilisateur.
- Le build du site n'est toujours pas vérifiable ici (`yarn` absent, relevé par 04) : `troubleshooting.mdx` n'a qu'un
  titre et un paragraphe changés.
- `android/build.gradle.kts`, schémas, Commons : pas touchés. Aucune chaîne nouvelle (les deux messages existaient
  dans toutes les langues).

**Écarts** : la mesure des 20 pages en Wi-Fi est celle d'un réseau en panne sous charge (celle du câble est donnée
à côté) ; `:scan-core:test` ajouté à la commande
de vérification. `SyncKnownLimitsTest` relu : ses deux enchaînements passent tels quels (les limites restent
fermées, D33) ; rien n'y est changé.

**Ce que la suite doit savoir**

- **07** : rien de la synchro ne touche aux sauvegardes. Les fichiers des pages restent dans `Note.attachmentKeys()`.
- **09, 18 (éditeurs)** : après une fusion, une page peut apparaître deux fois de suite avec deux images différentes
  et le même original (retravaillée des deux côtés) : c'est voulu, l'utilisateur retire celle en trop avec la
  suppression de page normale (le fichier d'origine partagé reste tant qu'une page le nomme).
- **10, 11, 19 (traitement, retravail)** : toujours écrire les `settings` réellement utilisés avec le `processed`
  (`DocumentPages.replaceProcessed`). Deux fichiers différents avec les **mêmes** réglages sont tenus pour la même
  image (un seul est gardé) ; des réglages différents, pour deux retravails.
- **12 (OCR)** : après une réception, les pages à relire sont celles dont `needsText` est vrai (page reçue du PC,
  retravaillée sur le PC, PDF `partial`, deuxième image d'une page fusionnée). `writeText` rend `CHANGED` si la page a
  changé entre-temps (essayé sur le Pixel 7). Rien ne déclenche encore l'OCR à la réception : à brancher en 12 (par
  exemple sur le suivi de la base, comme `SyncManager.follow`), sans notification ni service.
- **20 (site)** : ajouter les documents à « What is synchronised » et dire qu'une page retravaillée sur les deux
  appareils est gardée en deux pages.
- **21 (essais)** : refaire la mesure des 20 pages en Wi-Fi quand le réseau va bien
  (`scripts/sync-e2e.sh appairage document-20-pages`), après l'avoir vérifié hors de l'app : trois envois bruts de
  88 Mo de suite par `nc` (le téléphone écoute) avec un `ping` en parallèle, sans perte ni chute de débit. Le
  3e passage de 06 a trouvé le tronçon du laptop en panne sous charge ; les temps du câble (8 s et 15 s) disent ce
  que l'app fait quand le réseau ne la freine pas. `scripts/sync-e2e.sh` complet avec `documents` ; « l'ancienne app qui refuse » peut se voir pour
  de vrai entre le Pixel 7 (nouveau debug, format 3) et une app PC d'avant (format 2), seulement avec l'accord de
  l'utilisateur si c'est son app installée.
- **Mise à jour des vraies apps** : dès que l'utilisateur installe ce code sur un de ses appareils, il doit l'installer
  sur l'autre aussi (D15) ; d'ici là chaque écran « Appareils » dit lequel mettre à jour, et rien ne se perd.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

### Q1 (bloque seulement l'essai Pixel 7 ↔ PC et la mesure des 20 pages)

**Constat.** Votre app Notes du PC (celle installée, `/usr/bin/notes-desktop`) est lancée et écoute sur le port 47231.
L'app PC d'essai, qui tourne sur un dossier à part, a besoin de ce même port pour l'essai en Wi-Fi : elle ne peut pas
démarrer tant que la vôtre tourne. Je n'ai touché ni à votre app ni à un autre port.

**Que préférez-vous ?**

- **A (recommandé) : quitter Notes sur le PC le temps de l'essai** (icône de la barre système, « Quitter »), environ
  dix minutes, puis la relancer. L'essai se fait alors comme prévu, en Wi-Fi sur le port 47231, et donne le temps de
  synchro d'un document de 20 pages demandé. Vos notes ne sont pas touchées : l'app d'essai a son propre dossier.
- **B : garder votre app lancée et autoriser le port 47300 par le câble** (`scripts/sync-e2e.sh --usb`, sans règle de
  pare-feu). Les scénarios des documents sont vérifiés, mais le temps mesuré est celui du câble, pas du Wi-Fi : la
  mesure en Wi-Fi resterait à faire plus tard (sous-étape 21).

Commande que l'agent lancera ensuite : `scripts/sync-e2e.sh --build appairage documents document-20-pages` (avec
`--usb` pour B).

**Réponse de l'utilisateur (2026-11-21, transmise par l'orchestrateur) : A.** Il a quitté son app Notes du PC et ne
compte pas la relancer pendant l'essai ; l'agent continue en autonomie. Vérifié avant l'essai : rien n'écoute sur
47231 (`ss -ltnp | grep 47231` ne rend rien), aucune app `notes-desktop` lancée.

### Q2 (bloque l'essai Pixel 7 ↔ PC et la mesure des 20 pages : rien d'autre ne reste)

**Constat.** Le Pixel 7 de test n'est connecté à aucun Wi-Fi. Son Wi-Fi est allumé et le réseau où se trouve le
laptop y est enregistré, mais la « Connexion automatique » de ce réseau est désactivée sur le téléphone : il ne le
rejoint pas seul. Sans réseau commun, le téléphone ne peut pas joindre l'app PC d'essai, et l'essai s'arrête à
l'appairage. Je n'ai touché ni aux réglages Wi-Fi du téléphone ni au mot de passe du réseau.

**Ce qu'il faut faire sur le Pixel 7** (une minute) :

1. Réglages → Réseau et Internet → Internet : toucher le réseau Wi-Fi du laptop. Attendu : « Connecté ».
2. Toucher la roue dentée de ce réseau et activer « Connexion automatique ». Attendu : l'interrupteur est allumé.
   C'est nécessaire, pas seulement pratique : le scénario `documents` coupe puis rallume le Wi-Fi du téléphone pour
   séparer les appareils, et le téléphone doit revenir seul sur le réseau.
3. Laisser le téléphone branché et déverrouillé, et l'app Notes du PC fermée (port 47231) le temps de l'essai
   (environ dix minutes, davantage si le réseau est lent).

**Que préférez-vous ?**

- **A (recommandé) : faire ces trois points**, puis l'agent relance
  `scripts/sync-e2e.sh appairage documents document-20-pages` et note la mesure. La « Connexion automatique » peut
  être désactivée de nouveau après l'essai si vous y tenez.
- **B : ne pas activer la « Connexion automatique »** et autoriser l'agent, pour cette fois, à lire l'interface des
  réglages Wi-Fi du téléphone (`uiautomator dump`, comme à la sous-étape 18 de l'app Linux) pour toucher le réseau à
  chaque fois que le script rallume le Wi-Fi. Plus fragile, et le script devrait être changé pour attendre ce geste.
- **C : reporter l'essai et la mesure à la sous-étape 21** (essais de bout en bout) et passer 06 à `done` sur la foi
  des tests (suite complète verte, simulation avec documents, commandes des deux côtés essayées une à une). Risque :
  un défaut que seul l'essai réel montrerait serait trouvé plus tard, après 07 à 20.

Si le laptop est sur un partage de connexion, la mesure des 20 pages (88 Mo dans chaque sens, entre le téléphone et
le PC, sans passer par Internet) peut être très longue (`archive/app-linux-synchro/07b-depannage-synchro-lente.md`) :
le dire si vous préférez la faire sur un autre réseau.

**Réponse de l'utilisateur (2026-11-21, transmise par l'orchestrateur) : A.** Il a connecté le Pixel 7 au Wi-Fi du
laptop et activé la « Connexion automatique ». Vérifié avant de relancer l'essai : le Pixel 7 seul dans
`adb devices -l`, une adresse Wi-Fi du même réseau que le laptop, le laptop joint par `ping` depuis le téléphone
(0 % de pertes), rien sur le port 47231.

Pendant l'essai, l'utilisateur a signalé des lenteurs de son réseau local ce soir-là (son navigateur aussi), puis a
redémarré son point d'accès Wi-Fi ; les mesures du réseau sont dans « État », troisième passage.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

Les plus structurants d'abord.

1. **Une page retravaillée sur les deux appareils est gardée deux fois** : les deux images deviennent deux pages qui
   se suivent (même photo d'origine), et vous retirez celle en trop. Raison : D24, « rien ne se perd en silence » ;
   garder seulement la plus récente aurait jeté un recadrage sans rien dire. Où changer : `mergePage`
   (`shared/…/merge/PagesMerge.kt`).
2. **Une page supprimée d'un côté et retravaillée de l'autre revient** (retravaillée), comme une ligne de liste
   supprimée d'un côté et réécrite de l'autre. Une page supprimée d'un côté pendant que le téléphone la lisait (OCR)
   reste supprimée. Où changer : `mergePages`.
3. **Une note supprimée pour de bon sur un appareil pendant que l'autre avait des changements pas encore lus revient**,
   même si ces changements se sont annulés entre-temps (une note seulement renvoyée sans changement, elle, est
   supprimée). C'est la correction du défaut trouvé par la simulation ; elle vaut pour toutes les notes, pas seulement
   les documents. Où changer : `SyncSession.plan`.
4. **Texte lu des deux côtés pour la même page** : celui qui vient de l'image affichée gagne ; un texte fraîchement
   relu par le téléphone gagne sur une marque « à refaire » posée au même moment sur le PC. Où changer :
   `mergePageText`.
5. **Sur Android, les fichiers d'une page retirée ou retravaillée sur le PC sont supprimés dès la réception** ; le PC
   les garde un jour (règle existante de ses pièces jointes, pour « Annuler »). Les images et fichiers joints des
   notes ne changent pas de règle. Où changer : `AndroidSyncStore.dropPageFiles`.
6. **Refus « mettez à jour »** : les deux messages existants sont repris tels quels. Ajouts : le message reste affiché
   au lieu de clignoter à chaque nouvel essai, et le téléphone réessaie de moins en moins souvent (toutes les 5 s,
   puis jusqu'à toutes les 2 min) tant que les versions ne vont pas ensemble. Où changer : `SyncManager`
   (`Outcome.INCOMPATIBLE`), `SyncProblem.isVersion`.
7. **Un texte lu en fond ne sort plus un document de la corbeille** (seul un vrai changement le fait : page ajoutée,
   retirée, retravaillée, texte ou titre réécrit). Où changer : `NoteMerger.rewritten`.
8. **Mesure des 20 pages** : des pages inventées de 3,5 Mo (photo) et 0,9 Mo (page traitée), soit 88 Mo, sans vraies
   images (aucun écran ne les montre encore). Le scénario est sauté en Wi-Fi sans `--big-files`, sauf nommé sur la
   ligne de commande. Où changer : `scenario_document-20-pages` de `scripts/sync-e2e.sh`.
9. **Site** : le titre « Update Notes on both devices » de la page de dépannage, qui ne correspondait à aucun message
   de l'app, est remplacé par les deux vrais messages. Les documents ne sont pas encore annoncés sur le site (20).
10. **Commandes d'essai nouvelles** : sur le PC `page add|remove|move|rework|text|stale` et `data search` (dossier
    d'essai seulement) ; sur le téléphone `document`, `page-*`, `search` (build debug seulement, adb seulement).
11. **`sync-e2e.sh` s'arrête tôt quand l'essai ne peut pas avoir lieu** (deuxième passage) : téléphone sans Wi-Fi
    après 30 s d'attente au démarrage (code 2, y compris avec `--usb`, puisque Notes ne cherche pas le PC sans
    réseau local) ; appairage en échec (les scénarios suivants ne sont pas lancés, code 1). Avant, chaque
    vérification attendait son délai : 44 min pour les trois scénarios des documents. Où changer : `phone_on_wifi`
    et `PAIRING_FAILED` dans `scripts/sync-e2e.sh`.
12. **Essai par le câble sur le port 47231** (`NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb …`), pour écarter le
    réseau sans ouvrir un autre port que celui autorisé (47300, le port par défaut de `--usb`, demande votre
    accord). Possible seulement quand votre app Notes du PC est fermée. Noté dans `docs/agent/synchronisation.md`.
13. **06 passée à `done` avec une mesure Wi-Fi prise sur un réseau en panne sous charge** (494 s et 665 s pour
    88 Mo, contre 8 s et 15 s par le câble). Raison : l'essai passe en entier dans les deux modes, et les mesures
    hors de l'app montrent que le temps est celui du réseau. La mesure en Wi-Fi sur un réseau sain est renvoyée à
    21. Si vous préférez la refaire avant de continuer : `scripts/sync-e2e.sh appairage document-20-pages`.
14. **Mesures du réseau hors de l'app** : `ping` et envois bruts par `nc` entre le laptop et le Pixel 7, le
    téléphone écoutant (ports 5598 à 5623 sur le téléphone de test, fermés à la fin de chaque envoi) ; aucun port
    ouvert sur le laptop, aucun réglage du réseau touché.
