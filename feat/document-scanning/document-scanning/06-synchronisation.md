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
- **Messages** : textes dans `android/src/main/res/values*/strings.xml`. Ceux du PC suivent les règles d'Ardoise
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

### Avancement (pour un agent qui reprendrait)

- [x] Fusion des pages (`:shared`, `merge/PagesMerge.kt`, `PagesMergeTest`).
- [x] Format 3 (`SyncFormat`), garde `DOCUMENTS_EXCHANGED` retirée, `SyncDocumentsTest`, `SyncFormatTest`.
- [x] Refus « mettez à jour » : hello d'adieu (`SyncSession.partingHello`, `SyncRunner`), message gardé pendant les nouveaux
      essais (`SyncManager`, `SyncService`, `DevicesScreen`), tests des deux côtés.
- [x] `SyncSessionSimulationTest` avec des documents ; défaut du moteur trouvé et corrigé (`SyncDeletionCrossedTest`).
- [x] Android : fichiers des pages qui ne sont plus nommés supprimés à la réception (`AndroidSyncStore.dropPageFiles`),
      `DocumentSyncTest`. PC : `SyncSynchronisationTest` (documents, refus).
- [ ] `SyncDebugReceiver`, commandes `--control` du PC, `sync-e2e.sh` avec des documents, mesure des 20 pages.
- [ ] Documentation (`synchronisation.md`, `documents-scan.md`, `AGENTS.md`, site), tableau de la spec, vérification complète.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
