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

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
