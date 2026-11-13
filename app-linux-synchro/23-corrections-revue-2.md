# 23 Corrections de la deuxième revue

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (décision de l'utilisateur :
> tout corriger). Modèle : `fable` / `high` (choix de l'utilisateur). Dépend de : 22. Statut : tableau de la spec. Une revue sans
> contexte par **opus** suivra.

## Objectif

Corriger les 7 anomalies et les 5 remarques du [rapport de la deuxième revue](22-rapport-revue.md). Les **8 tests de preuve** déjà
commités avec `@Ignore("Revue 22, anomalie N")` sont les tests rouges de départ : retirer leur `@Ignore`, constater l'échec, corriger,
constater le succès (règle en tête de `CLAUDE.md`). Ajouter un test rouge pour ce qui n'en a pas encore.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier, dont « Reprise de l'orchestration » et « Règles communes à tous les sous-agents »
3. **En entier** : [22-rapport-revue.md](22-rapport-revue.md), [22-revue-2.md](22-revue-2.md), puis [21-corrections-revue.md](21-corrections-revue.md),
   [04](04-shared-modeles-fusion.md), [05](05-transport-appairage.md), [07](07-synchro-bidirectionnelle.md) (notes du sous-agent)

## À corriger

Pertes de contenu (priorité) :

1. **Ancienne copie de la base remise en place puis modification écrasée** (`SyncSession.kt`, `acknowledgeLost` après la remise à zéro ;
   `acknowledgedRevision` gonflée qui purge des traces trop tôt).
2. **Note reçue pendant que son éditeur s'ouvre sur le téléphone, écrasée** (`EditActivity.kt`, `NoteModel.kt`, `AndroidSyncStore.kt`) :
   la note doit être tenue dès la lecture, ou l'écriture doit refaire le contrôle (aucune fenêtre entre lecture et tenue). Critère de la
   spec : une modification simultanée ne perd aucun contenu.
3. **Note reçue pendant la restauration d'une sauvegarde sur le PC, écrasée** (`BackupArchive.kt`) : décision d'identité et écriture
   cohérentes avec la synchro (transaction, ou contrôle de révision à l'écriture).

Courses (cause des tests fragiles) :

4. **Appairage accepté des deux côtés, « échec » sur l'un** (`PairingSession.kt`).
5. **Canal ouvert par un serveur déjà arrêté** (`SyncServer.kt`) ; `TransportTest.aChannelCutIsToldToBothEnds` doit devenir stable.
6. **« Oublier » ne prévient pas le PC quand un autre canal vient de prendre la place** (`SyncClient.kt`, `SyncConnection.kt`) ;
   `DevicesViewModelTest.forgettingADevice…` doit devenir stable.
7. **Oublié par le PC sur un canal ouvert : le téléphone retire le PC sans message** (`SyncConnection.kt`, `DevicesViewModel.kt`) ;
   `DevicesViewModelTest.deviceThatHasForgottenThisPhoneIsRemovedAndTold` doit devenir stable.

Remarques :

8. **Ce qui est gardé pour un appareil oublié n'est jamais effacé** (et part dans les sauvegardes Android) : ajouter une limite sûre
   (délai d'expiration, ou effacement à l'oubli définitif) sans rouvrir le défaut corrigé par la 21 (note supprimée qui revient au
   réappairage) ; exclure des sauvegardes ce qui n'y a pas sa place. Choix à noter.
9. **Images des notes masquées encore en mémoire** (`EditorAttachments.kt` sans `keep = false` ; miniature mise en cache avant le
   masquage).
10. **Vrai dossier ou dossier d'essai décidé par l'emplacement seul** (`NotesStorage.kt`) : rendre la distinction explicite et sûre
    (par exemple marque dans le dossier d'essai créée par les scripts et les tests), pour que de vraies notes dans un `--data-dir` ne
    soient pas ouvertes à `data dump`.
11. **`prepareDataDirectory` remet en `rwx------` un dossier existant qu'il n'a pas créé** (`DataDirectory.kt`) : ne toucher qu'aux
    dossiers de l'app.
12. **Divers** du rapport : `devices.save` après un `remove` concurrent, `devices.json` illisible donnant une liste vide (ne jamais
    perdre les appairages en silence), `notes.last()` sur une liste vide, `drop(1)` des reverrouillages, « Annuler » d'une suppression
    sous une nouvelle identité, deux canaux ouverts au même instant.

Choix de la 21 à compléter selon l'avis de la revue : dire dans les réglages du PC que la clé a été déplacée dans le portefeuille
(`master.key` supprimé).

## Preuve de stabilité

Pour les tests liés aux courses (4 à 7 et les tests fragiles cités), montrer qu'ils passent **en boucle sous charge** (au moins 20 passages
de la classe entière pendant une compilation Gradle en parallèle), là où ils échouaient avant.

## Téléphones

Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis, mais garder « Essai17d », ses notes et l'appairage « laptop ». **Pixel 9a
(`$PIXEL9A_SERIAL`) : aucune commande.** Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL`. Réseau parfois instable : mesurer avant
d'accuser l'app ; sinon le câble. Pas d'app avec icône sur le bus de la session.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Chaque point corrigé avec son test rouge avant / vert après ; plus aucun `@Ignore("Revue 22…")`.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`
  vert deux fois de suite ; preuve de stabilité ci-dessus.
- `scripts/sync-e2e.sh --usb --window` complet vert ; build installé sur le Pixel 7.

## Actions de l'utilisateur

Aucune pendant la sous-étape.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous,
  `CLAUDE.md`, `AGENTS.md` et la documentation si un comportement change.
- Commits intermédiaires `wip: …` réguliers ; un commit par point ou groupe de points ; `./gradlew ktfmtFormat` ; messages en français,
  lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (point par point, « échoue avant / passe après ») ; 2. documentation faite ;
  3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
