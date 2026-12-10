# 22 Deuxième revue sans contexte (synchro et bases ligne à ligne)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (boucle revue puis corrections
> voulue par l'utilisateur). Modèle : `fable` / `high` (choix de l'utilisateur : la 21, faite par opus, a touché la synchro et les
> bases). Dépend de : 21. Statut : tableau de la spec.

## Objectif

Relire sans contexte le résultat du chantier après les corrections de la [21](21-corrections-revue.md), avec deux priorités :

1. **La synchro et les bases de données, ligne à ligne** (la première revue, [20](20-rapport-revue.md), ne les avait pas relues ainsi) :
   moteur (`SyncSession`, `SyncStore`, `SyncRunner`), fusion (`mergeNote`, `mergeLabels`), transport (TLS, appairage, trames, reprise
   des fichiers), `SyncManager` et `SyncWorker` d'Android, `SyncService` et `DesktopSyncStore` du PC ; migrations Room 14 et 15, suivi par
   triggers, `SyncDao`, base du PC (schéma, migrations, chiffrement), restauration (`importZip` d'Android, `BackupService` du PC).
   Chercher en particulier : perte ou doublon de contenu, note supprimée qui revient, écho infini, course entre l'éditeur et la synchro,
   transaction non atomique, migration qui pourrait perdre des données, identité qui change.
2. **Les corrections de la 21** : chaque point est-il vraiment corrigé, sans régression ? Les changements de comportement (appareil
   oublié qui garde son état, clé déplacée dans le portefeuille, permissions du dossier, `--control` sur le vrai dossier, récepteur de
   debug réservé à adb) sont-ils sûrs ?
3. **Les tests encore fragiles** signalés par la 21 : `DevicesViewModelTest.forgettingADeviceTellsItSoThatItForgetsThisPhone` (rouge 2 fois
   sur 2 en classe entière sous charge) et la classe `TransportTest` (5 échecs sur 20 sous double charge, dont `aChannelCut…` : connexion
   acceptée après `stop()`). Trouver la cause : défaut du test, ou vraie course dans le code (plus grave).

Puis, comme la [20](20-revue-finale.md) : vérifier le reste à grands traits (relancer les commandes des conditions de succès, suite de
bout en bout, documentation, choix à vérifier).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier, dont « Reprise de l'orchestration » et « Règles communes à tous les sous-agents »
3. [20-revue-finale.md](20-revue-finale.md) (méthode), [20-rapport-revue.md](20-rapport-revue.md) (premier rapport),
   [21-corrections-revue.md](21-corrections-revue.md) (corrections et leurs preuves)
4. Le code, d'abord celui de la synchro et des bases. **Juger le code et les preuves, pas les rapports.**

## Tâches

1. Relecture ligne à ligne de la synchro et des bases (liste ci-dessus) ; pour chaque doute, écrire un test ou une simulation qui le
   montre, sans corriger le code de l'app.
2. Vérification des 10 points de la 21.
3. Diagnostic des tests fragiles (avec charge : par exemple une compilation Gradle en parallèle), cause établie si possible.
4. Relancer : suite complète (deux fois), `scripts/sync-e2e.sh --usb --window` complet, construction du site et du `.deb`.
5. Rapport `app-linux-synchro/22-rapport-revue.md` sur le modèle de `20-rapport-revue.md` : synthèse ; anomalies par gravité (bloquant,
   à corriger, remarque), chacune avec un titre court, fichier et ligne, scénario concret, preuve (test ou simulation, commande) ;
   avis sur les choix à vérifier nouveaux ou changés par la 21 ; ce qui n'a pas été vérifié.

## Hors périmètre

Corriger le code de l'app (revue seulement : les corrections viendront dans une sous-étape suivante). Les tests ou simulations écrits
pour montrer un défaut peuvent être committés s'ils sont marqués comme tels (ignorés ou attendus en échec, avec un renvoi au rapport) ;
sinon les laisser dans le rapport.

## Téléphones

Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis, mais garder « Essai17d », ses notes et l'appairage « laptop » (pas de `--reset-phone`, pas
de tests instrumentés qui désinstallent sans remettre l'état). **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande.** Toujours `adb -s` et
`ANDROID_SERIAL=$PIXEL7_SERIAL`. Réseau parfois instable : mesurer (`ping`) avant d'accuser l'app ; sinon le câble (`--usb`). Pas d'app
avec icône sur le bus de la session (`--window` utilise un bus privé).

## Conditions de succès

- Rapport écrit, chaque anomalie prouvée ou clairement marquée « suspicion ».
- Commandes relancées, résultats notés.

## Actions de l'utilisateur

Aucune (l'orchestrateur lui présentera le rapport).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous.
- Commits intermédiaires `wip: …` si le travail est long ; committer seulement ses fichiers, message en français, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. revue terminée (oui / en partie, ce qui n'a pas pu être fait) ; 2. rapport écrit (chemin) ;
  3. anomalies par gravité, résumées (titre, fichier, gravité).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

Rapport complet : [22-rapport-revue.md](22-rapport-revue.md) (synthèse, ce qui a été lu, vérifications relancées, anomalies avec
`fichier:ligne`, scénario et preuve, les 10 points de la 21, avis sur les choix, ce qui n'a pas été vérifié).

- **Lu ligne à ligne** : le moteur (`SyncSession`, `SyncStore`, `MemorySyncStore`, `SyncRunner`), `mergeNote` et `mergeLabels`,
  le transport en entier, `SyncManager`, `SyncWorker`, `AndroidSyncStore`, `SyncDao`, les triggers, les migrations 14 et 15,
  `importZip`, `SyncService`, `DesktopSyncStore`, la base du PC (`Schema`, `NotesDatabase`, `NotesAccess`, `Sql`), la
  restauration du PC, le diff de la 21. Non lus ligne à ligne : l'intérieur des fusions de texte et de listes (liste dans le rapport).
- **Anomalies** : 0 bloquant, 7 à corriger, 5 remarques. Trois pertes de contenu prouvées par des tests (base du PC revenue en
  arrière ; note reçue pendant que son éditeur s'ouvre sur le téléphone ; note reçue pendant une restauration sur le PC).
- **Tests fragiles** : cause établie pour `TransportTest` (deux vraies courses : appairage accepté des deux côtés et « échec »
  sur l'un, 4 sur 300 sous charge ; canal ouvert par un serveur arrêté, une fois sur deux sous charge) et pour
  `DevicesViewModelTest.deviceThatHasForgottenThisPhoneIsRemovedAndTold` (1 échec sur 8 passages sous charge, non listé par la
  21 : pas de message quand le téléphone est prévenu sur un canal ouvert). `forgettingADevice…` : 0 échec sur 8 passages sous
  charge ; cause probable seulement (le canal qui prévient remplacé par celui d'une vérification, mécanisme prouvé par un test).
- **Tests écrits** (commités ignorés, `@Ignore` avec le numéro de l'anomalie ; chacun a été lancé sans son `@Ignore` et échoue
  sur le code actuel) : `SyncReview22Test` (2), `TransportReview22Test` (3), `RestoreReview22Test` (1), un test ajouté à
  `AndroidSyncStoreTest` et un à `DevicesViewModelTest`.
- **Relancé** : suite complète deux fois (verte : 802 + 210 + 210 + 714, puis 804 + 215 + 215 + 715 avec les tests ignorés),
  bout en bout par le câble, site, paquet (résultats dans le rapport).
- **Rien corrigé** dans le code de l'app. Aucune commande sur le Pixel 9a, aucun écran capturé, aucune app sur le bus de la
  session, dossiers d'essai seulement.

## Questions pour l'utilisateur

Aucune question bloquante. À trancher avec le rapport : la gravité de l'anomalie 2 (éditeur d'Android), à corriger ou bloquante
avant l'usage réel sur le Pixel 9a ; un délai d'expiration pour ce qui est gardé d'un appareil oublié (remarque 8) ; dire dans les
réglages que la clé a été déplacée dans le portefeuille (choix 2 de la 21).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Gravités** : les trois pertes de contenu sont classées « à corriger » et non « bloquant » : la 1 demande une base remise
   depuis une copie ancienne, la 3 une restauration pendant une synchro, la 2 une fenêtre d'un dixième de seconde à l'ouverture
   de l'éditeur. La 2 touche pourtant le critère « une modification simultanée ne perd aucun contenu ».
2. **Tests de preuve commités ignorés** (permis par le fichier de la sous-étape) : 8 tests marqués `@Ignore` « Revue 22,
   anomalie N », dont deux ajoutés à des classes existantes d'Android. À retirer de l'`@Ignore` avec chaque correction.
   `TransportReview22Test` occupe tous les processeurs pendant environ 30 s quand ses tests ne sont plus ignorés.
3. **Tests instrumentés Android et `backup-e2e.sh` non relancés** (ils vident ou désinstallent l'app du Pixel 7), comme à la 20.
4. **Le Pixel 7 garde le build de `a3bc279f`** (réinstallé par `--build` du bout en bout, même code que `24441251`), ses notes,
   la liste « Essai17d » et l'appairage « laptop ».

### Statut

`done` : revue terminée, rapport écrit, rien corrigé (les corrections sont pour une sous-étape suivante). Commit « docs: rapport
de la deuxième revue (sous-étape 22) et tests de preuve ignorés », non poussé.
