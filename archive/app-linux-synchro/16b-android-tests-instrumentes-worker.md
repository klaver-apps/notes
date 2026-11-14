# 16b Android : tests instrumentés et nettoyage automatique de la corbeille

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (accord de l'utilisateur).
> Modèle : `opus` / `high`. Dépend de : 07. Statut : tableau de la spec. Faite en parallèle de la 15, dans un worktree.

## Objectif

Deux défauts Android antérieurs au chantier, relevés en chemin, à corriger avant les tests de bout en bout (18) :

- **A. Le dossier `android/src/androidTest` ne compile pas** (relevé par la 03) : notamment `SettingsFragmentTest.kt`,
  `FakeBiometricAuthenticator.kt`, `UiUtils.kt`. La 03 a dû lancer son test instrumenté `Migration14EncryptedTest` seul, avec un script
  d'initialisation Gradle temporaire (recette dans le [fichier 03](03-android-preparation-synchro.md)). But : `assembleDebugAndroidTest`
  (ou la tâche équivalente) compile, et les tests instrumentés passent sur le Pixel 7, ou ceux qui échouent pour une raison sans lien sont
  listés avec leur cause.
- **B. WorkManager n'utiliserait pas la fabrique de Koin** (relevé par la 07, voir ses notes) : `AutoRemoveDeletedNotesWorker`
  (constructeur à trois paramètres) ne pourrait pas être créé, donc la suppression automatique de la corbeille ne tournerait pas. Vérifier
  (preuve par un test ou un essai sur le Pixel 7), corriger si c'est vrai, sans casser les autres workers (`AutoBackupWork`, `SyncWorker`
  de la 07, et `workerModule` qui associe les anciens noms de classes NotallyX enregistrés par WorkManager, voir `AGENTS.md`).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (identifiants hérités de NotallyX, noms des travaux WorkManager à ne jamais renommer)
2. La spec : sections « Environnement de test », « Règles communes à tous les sous-agents »
3. Ce fichier, puis les « Notes du sous-agent » de [03](03-android-preparation-synchro.md) et [07](07-synchro-bidirectionnelle.md)

## Tâches

1. A : réparer la compilation des tests instrumentés au plus simple (adapter les tests au code actuel, pas l'inverse), puis les lancer
   sur le Pixel 7. Corriger les tests cassés par l'évolution de l'app ; ne pas corriger l'app pour faire passer un test sans le signaler.
2. B : établir si le défaut est réel (test Robolectric ou instrumenté qui crée chaque worker par la fabrique réellement utilisée par
   l'app, et essai sur le Pixel 7 : `adb shell dumpsys jobscheduler` / logcat WorkManager). S'il l'est, le corriger (configuration de
   WorkManager avec la fabrique de Koin, en gardant `workerModule`), avec un test qui échoue avant et passe après.
3. Ajouter les commandes utiles à `CLAUDE.md` (lancer les tests instrumentés sur le Pixel 7).

## Hors périmètre

Tout le reste ; le code desktop et `:shared` ; les sauvegardes (la 15 travaille dessus en même temps).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Les tests instrumentés compilent ; leur résultat sur le Pixel 7 est noté (passés, échecs expliqués).
- B établi (réel ou non) avec preuve ; corrigé et testé s'il est réel.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` vert.

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Travail dans le **worktree `~/projects/android-apps/Notes-16b`** (branche `sous-etape-16b`) : la 15 travaille en même temps
  dans le dépôt principal. Committer sur la branche seulement, ne rien fusionner dans `main` (l'orchestrateur s'en charge).
- **Ne pas modifier `app-linux-synchro.md`** (l'orchestrateur tient le tableau) ; tout écrire ici, et un outil installé est à signaler
  dans le rapport.
- Gradle dans un worktree : ajouter `-x installLocalGitHooks` à chaque commande.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications et résultats) ; 2. documentation faite ;
  3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

**Statut : `done`** (2026-11-12). Branche `sous-etape-16b`, deux commits : `308be3c0` (correctif WorkManager, compilation de
`androidTest`) et le commit « test: tests instrumentés Android verts sur le Pixel 7 » qui le suit. Rien de fusionné ni poussé.
Pixel 7 laissé avec le build debug de la branche, animations et « rester allumé » remis comme avant.

## Notes du sous-agent

### B. Fabrique de WorkManager : défaut réel, corrigé

- **Cause** : l'initialiseur de WorkManager d'androidx.startup (fournisseur `InitializationProvider` du manifeste fusionné) est
  créé par Android **avant** `NotesApplication.onCreate`. Il initialise WorkManager avec sa fabrique par défaut ; ensuite
  `workManagerFactory()` de Koin (4.2.2, décompilé) commence par `if (!WorkManager.isInitialized())` et **ne fait rien**. La
  fabrique par défaut ne connaît que le constructeur `(Context, WorkerParameters)` et les classes qui existent.
- **Conséquences** : `AutoRemoveDeletedNotesWorker` (trois paramètres) ne pouvait pas être créé ; **aucun des anciens noms NotallyX
  de `workerModule` non plus** (`com.philkes.notallyx.utils.…`, `ClassNotFoundException`) : une sauvegarde périodique enregistrée
  par WorkManager avant le renommage, jamais replanifiée depuis (même période, même dossier : `checkUpdatePeriodicBackup` ne la
  remplace pas), échouait à chaque passage. `AutoBackupWorker`, `CleanupMissingAttachmentsWorker` et `SyncWorker` sous leur nom
  actuel (deux paramètres) marchaient.
- **Portée réelle aujourd'hui** : la suppression automatique de la corbeille **n'est plus un réglage** depuis le schéma 4 des
  préférences (`FIXED_KEYS_SCHEMA_4` : `autoRemoveDeletedNotesAfterDays` reste à 0, la tâche est annulée au démarrage). Le
  travailleur ne tourne donc jamais dans l'app actuelle, défaut ou pas (des préférences d'avant le schéma 4 importées sont remises
  à 0 par la migration) ; il resservirait si le réglage revenait. Voir « Choix à vérifier ».
- **Correctif** (`android/src/main/AndroidManifest.xml`) : retrait de `androidx.work.WorkManagerInitializer` du fournisseur
  d'androidx.startup (`tools:node="remove"`, la recette de Koin) ; WorkManager est alors initialisé par Koin dans
  `NotesApplication.onCreate`, avec `KoinWorkerFactory` devant la fabrique par défaut. `workerModule` est inchangé ; `SyncWorker`
  aussi (il n'a pas de définition dans Koin : la fabrique de Koin rend `null` et la fabrique par défaut le crée ; seul son
  commentaire est mis à jour). Rien n'utilise WorkManager avant `startKoin` (ni Commons, ni un autre initialiseur).
- **Tests** :
  - `android/src/test/kotlin/com/klaver/notes/di/WorkerFactoryTest.kt` (Robolectric, 2 tests). Robolectric ne crée pas les
    fournisseurs du manifeste : le test rejoue le démarrage d'Android (Koin arrêté, WorkManager oublié, `InitializationProvider`
    créé avec son `ProviderInfo` du manifeste fusionné, puis `NotesApplication.onCreate`), puis demande à la fabrique de
    WorkManager les 4 travailleurs sous leur nom et les 3 anciens noms. **Avant le correctif : 2 échecs** (`AutoRemoveDeletedNotesWorker`
    et les 3 anciens noms → `null` ; l'initialiseur de WorkManager présent dans les métadonnées du fournisseur). **Après : verts.**
    (Un premier essai sans rejouer le démarrage passait avant le correctif : il ne prouvait rien.)
  - `android/src/androidTest/kotlin/com/klaver/notes/utils/WorkersCreatedByWorkManagerTest.kt` (instrumenté, 2 tests) : le même
    contrôle sur le téléphone, avec le vrai démarrage ; et une vraie tâche WorkManager `AutoRemoveDeletedNotesWorker` (réglage mis
    à 1 jour dans le test) qui supprime une note de la corbeille vieille de 3 jours et garde une note de la corbeille d'une
    demi-journée et une note normale.

### A. Tests instrumentés : compilation réparée

Erreurs de compilation (toutes dues à l'évolution de l'app, aucune à un défaut de l'app) :

- `FakeBiometricAuthenticator` : `BiometricAuthenticator.authenticateUser` (notes masquées) ajouté depuis ; implémenté (succès si
  la fausse biométrie est prête, comme `authenticate`).
- `UiUtils.kt` : les réglages ne sont plus des lignes « valeur » avec un `R.id.Switch` ou `R.id.Value` à l'intérieur, mais des
  lignes de Commons (`SettingsHolder*`) dont l'interrupteur `MyMaterialSwitch` porte l'id du réglage. `waitUntilSettingsSwitch`,
  `waitUntilSettingsValue`, `enable/disableBiometricLock` (interrupteur, puis le conseil de sauvegarde « Continuer », puis le
  dialogue de chiffrement), `enable/disableDataInPublic` (l'interrupteur déplace les données aussitôt, sans dialogue) adaptés.
- `SettingsFragmentTest` : « Vue », « Tri » et « Date sur les cartes » ne sont plus des réglages (écran principal ; options
  retirées au schéma 4) : retirés du test ; le réglage booléen exporté, réinitialisé puis réimporté est maintenant « Interdire les
  captures d'écran » (`SecureFlag`) ; ids `ExportSettingsHolder`, `ResetSettingsHolder`, `ImportSettingsHolder`,
  `ImportBackupHolder`.

`./gradlew assembleDebugAndroidTest` compile (APK de test).

### Pixel 7 (`$PIXEL7_SERIAL`, téléphone libéré par la 15)

- **Preuve de B sur le téléphone** (`WorkersCreatedByWorkManagerTest`, vrai démarrage de l'app) : **avec le correctif 2/2 verts**
  (la vraie tâche WorkManager supprime la note de la corbeille vieille de 3 jours, garde les deux autres) ; **sans le correctif**
  (manifeste de `634c0dfc` remis le temps de l'essai, non committé) **2/2 rouges**, logcat :
  `WM-WorkerFactory: java.lang.NoSuchMethodException: com.klaver.notes.utils.AutoRemoveDeletedNotesWorker.<init> [Context,
  WorkerParameters]`, `Could not create Worker com.klaver.notes.utils.AutoRemoveDeletedNotesWorker`,
  `Invalid class: com.philkes.notallyx.utils.AutoRemoveDeletedNotesWorker` (et les deux autres anciens noms).
- **Tous les tests instrumentés** (`connectedDebugAndroidTest`, animations du téléphone coupées pendant l'essai puis remises à 1,
  écran gardé allumé puis réglage remis à 0) : premier passage **43 tests, 15 échecs** ; après correction des tests, **43 tests,
  0 échec** (8 min 19 s), deux fois de suite pour les classes corrigées. Les deux fichiers `BaseNoteModel*Test` de `androidTest`
  sont entièrement commentés depuis NotallyX : laissés tels quels.
- Échecs du premier passage, **tous dus à l'évolution de l'app, aucun à un défaut** (tests adaptés, app non modifiée) :
  - `Migration14EncryptedTest` : la base est passée à la version 15 (07) ; le test ajoute `Migration15` (13 → 15).
  - Mettre à la corbeille demande maintenant une confirmation (`DeletedFragmentTest`, `SettingsFragmentTest`) ; « Vider la
    corbeille… » remplace « Tout supprimer » ; l'éditeur met à la corbeille (plus de « Supprimer définitivement ») ; « Archiver »
    est une action de la barre de sélection (`ArchivedFragmentTest`).
  - Le ⋮ n'existe que sur les écrans racine : `navigateTo` revient en arrière avant de l'ouvrir. Le snackbar « Annuler » (10 s,
    Ardoise) couvrait « Restaurer une sauvegarde » : le test attend qu'il parte (`waitUntilNoSnackbar`).
  - Étiquettes : le dialogue est devenu une feuille (`LabelsBottomSheet` : puces cochées aussitôt, champ « Créer ») ; la ligne de
    l'écran Étiquettes n'a plus la même profondeur sous `MainListView`. Désépingler termine la sélection.
  - Éditeur : couleurs en rangée de pastilles (« Coral ») au lieu du dialogue ; « Ajouter » = `adding_files` ; « Rappel… » dans le
    ⋮ ; « Effacer la mise en forme » en texte ou en icône selon la place du panneau ; les images sont au-dessus du titre (l'éditeur
    peut les avoir fait défiler hors de l'écran) ; les pièces jointes de test sont données en `content://` (le FileProvider de
    l'app, comme un sélecteur) : l'app lit leur nom par le content resolver, un `file://` est refusé (`DocumentFile`).
  - Listes : une sous-tâche cochée descend sous les non cochées de sa tâche ; **une tâche dont toutes les sous-tâches sont cochées
    n'est plus cochée automatiquement** (choix de `cac6ec5a`) : le test vérifie qu'elle reste non cochée.
  - `DataSchemaMigrationsTest` (2 tests, processus planté) : course du test, pas de l'app. Au lancement de l'app de test, la
    première sauvegarde automatique ouvre la base pendant que le test la chiffre ; l'instance restée ouverte « en clair » plante à
    la première requête. Le test oublie l'instance une fois la base chiffrée.
- App réinstallée à la fin (`installDebug` de la branche, 7.11.4-DEBUG) ; lancée : pas d'erreur WorkManager ni de plantage dans
  logcat. Les 81 notes de test de la 15 ont été effacées par les tests instrumentés (prévu par l'orchestrateur).

### Vérifications (JBR, worktree, `-x installLocalGitHooks`)

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug assembleDebugAndroidTest --continue` :
  **BUILD SUCCESSFUL** (12 min 56 s), **756 tests, 0 échec** (754 + 2 de `WorkerFactoryTest`), Roborazzi vert, ktfmt vert.
- `WorkerFactoryTest` seul : 2 échecs avant le retrait de l'initialiseur dans le manifeste, 2 verts après.
- `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew connectedDebugAndroidTest` : **43 tests, 0 échec** (8 min 19 s). Puis
  `ktfmtFormat`, `ktfmtCheck`, `assembleDebugAndroidTest`, `installDebug` : verts (seuls des tests instrumentés ont changé depuis
  la suite complète ci-dessus ; l'app est la même).
- Une liste de classes séparées par des virgules dans `-Pandroid.testInstrumentationRunnerArguments.class` ne lance que la
  première avec l'orchestrateur de tests : une classe par commande (noté dans `CLAUDE.md`).

### Fichiers

- Modifiés : `android/src/main/AndroidManifest.xml`, `android/src/main/java/com/klaver/notes/data/sync/SyncWorker.kt`
  (commentaire), `android/src/androidTest/kotlin/com/klaver/notes/test/{UiUtils,FakeBiometricAuthenticator}.kt`,
  `android/src/androidTest/kotlin/com/klaver/notes/presentation/activity/main/fragments/SettingsFragmentTest.kt`, `CLAUDE.md`
  (« Tests instrumentés (Android) »), `AGENTS.md` (WorkManager initialisé par Koin).
- Tests instrumentés adaptés (Pixel 7) : `Migration14EncryptedTest`, `EditActivityTest`, `MainActivityTest`,
  `ArchivedFragmentTest`, `DeletedFragmentTest`, `LabelsFragmentTest`, `SettingsFragmentTest`, `DataSchemaMigrationsTest`,
  `AutoBackupTest`, `UiUtils` (`navigateTo`, `onLabelItem`, `waitUntilNoSnackbar`).
- Nouveaux : `android/src/test/kotlin/com/klaver/notes/di/WorkerFactoryTest.kt`,
  `android/src/androidTest/kotlin/com/klaver/notes/utils/WorkersCreatedByWorkManagerTest.kt`.
- Aucun outil installé sur le laptop.

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Suppression automatique de la corbeille** : elle n'est plus réglable depuis le schéma 4 des préférences (valeur fixe 0 =
   jamais) ; le travailleur est réparé mais ne tourne donc pas. Garder ainsi (corbeille vidée à la main seulement), ou rendre le
   réglage (hors de cette sous-étape) ?
2. **Tâche à sous-tâches toutes cochées** : depuis `cac6ec5a` elle n'est plus cochée automatiquement ; `EditActivityTest.listItems`
   vérifie désormais ce comportement (il attendait l'inverse, celui de NotallyX).
3. **`SettingsFragmentTest`** : les étapes « Vue », « Tri », « Date sur les cartes » ont été retirées (ce ne sont plus des
   réglages) plutôt que déplacées vers l'écran principal ; « Interdire les captures d'écran » sert de réglage témoin pour
   exporter / réinitialiser / importer.
