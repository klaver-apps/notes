# 21 Corrections de la revue finale

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (décision de l'utilisateur :
> « on corrige tout »). Modèle : `opus` / `high` (choix de l'utilisateur). Dépend de : 20. Statut : tableau de la spec.

## Objectif

Corriger toutes les anomalies du [rapport de revue](20-rapport-revue.md) (1 à 9) et les choix que le relecteur propose de changer
(question de la 15, liens amont, mainteneur du paquet). Chaque correction commence par un test qui **échoue** (règle en tête de
`CLAUDE.md`) ; quand un test n'a pas de sens (documentation, texte d'aide, permission de dossier constatée à la main), le dire et
donner la preuve autrement.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents », « Reprise de l'orchestration »
3. Ce fichier, puis **en entier** [20-rapport-revue.md](20-rapport-revue.md) et [20-revue-finale.md](20-revue-finale.md) ; pour chaque
   point, les « Notes du sous-agent » de la sous-étape concernée (05, 06, 07, 12, 13, 15, 16, 18, 19)

## À corriger

1. **Bloquant : récepteur de debug Android ouvert à toutes les apps** (`android/src/debug/AndroidManifest.xml`, `SyncDebugReceiver.kt`).
   Le réserver à adb (`android:permission="android.permission.DUMP"` ou équivalent sûr, à vérifier sur le Pixel 7 : `adb shell am
   broadcast` doit toujours marcher, une app sans la permission doit être refusée) ; refuser `/`, `..` et les chemins absolus dans
   `file` et toute valeur qui devient un nom de fichier ; `backup-export` ne doit jamais pouvoir effacer la base. Les scripts
   `scripts/sync-e2e.sh` et `scripts/backup-e2e.sh` doivent continuer à marcher.
2. **`--control` contourne les notes masquées et l'écran Appareils sur le vrai dossier du PC** (`ControlSocket.kt`). Refuser
   `data dump` et `pairing open|accept` sur le vrai dossier, comme les autres commandes d'essai ; garder tout ce dont les scripts ont
   besoin sur un dossier d'essai. Test qui reproduit le scénario du rapport (dossier pris pour le vrai, notes masquées en clair).
3. **Tests sensibles au temps** : `TransportTest.aChannelCutIsToldToBothEnds`, `DevicesViewModelTest.forgettingADevice…`,
   `HiddenNotesModelTest.theirSearchFindsOnlyThem`, `BackupSettingsScreenTest.backUpNowThenRestoreWithItsPassword`, `MainModelTest`
   (ceux qui ont échoué : `theTypeOfANewNoteFollowsTheTab`, `theNotesWithoutLabel`), `EditListCheckedSubtasksTest`. Les rendre
   déterministes (attente d'une condition avec un délai large, horloge de test, dispatcher de test), sans affaiblir ce qu'ils vérifient.
   Preuve : chacun lancé en boucle (au moins 20 fois) **sous charge** (par exemple pendant une autre compilation Gradle) sans échec,
   alors qu'avant il échouait dans ces conditions (montrer au moins un échec avant si on y arrive, sinon le dire).
4. **`--help` incomplet** (`LaunchOptions.kt`) : lister toutes les commandes `--control` ; test qui compare l'aide à la liste réelle des
   commandes acceptées, pour qu'elle ne puisse plus diverger.
5. **Liens vers le dépôt amont NotallyX** (`documentation/docusaurus.config.ts`, `README.md`, et tout endroit où l'app enverrait un
   rapport de plantage ou un lien d'issue vers l'amont) : le dépôt de ce fork n'a pas d'URL publique (le seul remote est l'amont). Ne
   rien envoyer vers l'amont : retirer ou neutraliser ces liens et l'envoi des rapports vers l'amont, sans inventer d'URL ; garder les
   mentions d'origine (fork de NotallyX, licence, crédits). Noter le choix.
6. **Note supprimée sans appareil appairé qui revient au réappairage** (`SyncManager.kt`, `SyncService.kt`, purge des traces) : soit
   garder les traces tant qu'un appareil a déjà été appairé une fois (ou jusqu'à un délai), soit l'assumer et le documenter clairement
   (`documentation/docs/linux-app/pairing-and-sync.mdx` et l'écran Appareils) ; choisir la solution la plus sûre pour ne jamais
   ressusciter une note supprimée, avec un test de bout en bout du moteur (simulation) qui échoue avant.
7. **Clé laissée pour toujours dans un fichier si KDE Wallet ne répond pas au premier lancement** (`KeyVault.kt`) : la déplacer dans le
   portefeuille dès qu'il répond à un lancement suivant (sans perte, testée contre le faux portefeuille), ou au moins le signaler dans
   l'app (réglages). Jamais `--key-store wallet` dans un essai : faux portefeuille seulement.
8. **Dossier de données en `rwxrwxr-x`** (`NotesStorage.kt`) : créer le dossier (et ses sous-dossiers sensibles) en `rwx------`, et
   corriger les permissions d'un dossier existant au lancement ; test.
9. **Remarques diverses** du rapport : miniatures des notes masquées vidées de la mémoire au reverrouillage (test) ; couleur locale
   dans `ImageViewer.kt` (passer par Ardoise) ; mainteneur du paquet (`desktop/build.gradle.kts`) : ne pas mettre l'adresse de
   l'utilisateur ; mettre un nom neutre sans adresse personnelle, valide pour `dpkg`, et le noter dans « Choix à vérifier » ;
   `PrivateTemp` qui retombe sur le disque sans `$XDG_RUNTIME_DIR` (refuser ou utiliser un dossier `0700` effacé, le noter) ;
   commande `npm run build` de `CLAUDE.md` (ajouter `NO_UPDATE_NOTIFIER=1` ou la bonne commande).
10. **Question de la 15 : pièces jointes en double après la restauration d'un téléphone remis à neuf.** `importZip` d'Android doit
    garder les noms des fichiers d'une note qui garde son identité (comme le PC), sans casser les anciennes sauvegardes ni les
    identifiants hérités ; test Android qui reproduit le scénario de la 15 (restauration puis réappairage : chaque image une seule fois).

## Hors périmètre

Les points « à discuter » du rapport (éditeur qui tient la note, titre « A / B », identité des éléments de liste, sauvegardes non
chiffrées avec notes masquées, HiDPI, corbeille jamais vidée, titre en demi-gras…) : l'utilisateur en décidera à part.

## Téléphones

Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis, mais garder la liste « Essai17d », ses notes et l'appairage « laptop » (pas de
`--reset-phone`, pas de tests instrumentés qui désinstallent sans remettre l'état ; si c'est nécessaire, sauvegarder puis restaurer).
**Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande.** Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL`.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Chaque point corrigé, avec un test qui échouait avant (ou une preuve équivalente notée).
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`
  vert, deux fois de suite.
- `scripts/sync-e2e.sh --usb --window` complet vert ; site Docusaurus construit sans lien cassé ; `:desktop:packageDebian` construit.
- Build installé sur le Pixel 7.

## Actions de l'utilisateur

Aucune pendant la sous-étape.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- Commits intermédiaires `wip: …` réguliers (coupures de l'API possibles) ; `./gradlew ktfmtFormat`, puis committer seulement ses
  fichiers : message en français au format du dépôt, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, point par point, « échoue avant / passe après ») ;
  2. documentation faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Avancement

- [x] 1. Récepteur de debug (`32fa9553`) : `android:permission="android.permission.DUMP"`, `SyncDebugFiles.resolve` (nom simple de
  `files/sync-debug/` seulement) ; `SyncDebugReceiverTest` (`android/src/testDebug`) : 3/4 rouges avant, 4/4 verts après.
  Pixel 7 (branché en cours d'étape, build installé) : `am broadcast` par adb marche (`status` ok) ; `backup-export` avec
  `file=../escape.zip` refusé (« not a plain file name »), rien écrit hors du dossier ; manifeste fusionné du debug :
  `android:permission="android.permission.DUMP"` (protection `signature|privileged|development` sur le téléphone : aucune
  app ne l'a sans `pm grant` par adb). Pas d'essai avec une autre app (aucune app de test à soi sur le téléphone).
- [x] 2. `--control` sur le vrai dossier (`c37a55c8`) : `data dump`, `pairing open`, `pairing accept` refusés sur le vrai dossier
  (paramètre `userData` de `ControlSocket`) ; `ControlSocketTest` : scénario du rapport rouge avant (dump avec « Codes de la
  maison »), vert après.
- [x] 3. Tests sensibles au temps (`228ee46a`) : boucles « avant » sous charge (24 boucles actives `while :; do :; done` sur
  12 cœurs, script `loop.sh` du scratchpad, 20 passages `--rerun`) : `:desktop` 10 passages rouges sur 20
  (`theTypeOfANewNoteFollowsTheTab` ×7, ligne 444 ; `theNotesWithoutLabel` ×2, ligne 140 ; `theirSearchFindsOnlyThem` ×1,
  délai de 10 s ; `backUpNowThenRestoreWithItsPassword` 0) ; `:shared` `aChannelCutIsToldToBothEnds` 0 sur 20 ;
  Android : `DevicesViewModelTest.forgetting…` 1 sur 3 (ligne 295, le PC jamais prévenu : connexion ou poignée de main
  au-delà de 2 s / 5 s), `EditListCheckedSubtasksTest` 0 sur 3 (boucle arrêtée, trop lente : ~4 min par passage).
  Causes et corrections : `MainModel.setBackStack` publiait l'écran avant de vider la recherche (un mot tapé aussitôt
  était effacé) ; `followSettings` lisait les réglages la première fois en retard et remettait l'onglet (démarré
  `UNDISPATCHED`) ; `theNotesWithoutLabel` lisait la liste de l'écran d'avant (attend la liste attendue, calculée depuis la
  base) ; `TEST_TIMINGS` d'Android plus longs (10 s, 20 s, 5 s) ; `EditListCheckedSubtasksTest` attend l'enregistrement
  (15 s au plus) ; `aChannelCutIsToldToBothEnds` avec des délais longs (30 s, 10 s).
- [x] 4. `--help` (`622b71e3`) : `ControlSocket.COMMANDS` / `TRIAL_COMMANDS`, aide faite de ces listes, toute autre commande refusée
  (« unknown command ») ; `ControlSocketTest.theHelpLists…` rouge avant (`--help without "forget <identity>"`), vert après.
- [x] 6. Suppressions (`a7bd3f87`) sans appareil appairé : ce qui est gardé pour un appareil oublié (état, bases, traces) n'est plus
  effacé ; purge jusqu'au plus petit accusé des appareils appairés ou gardés. PC : `SyncSynchronisationTest.aForgottenPhone…`
  rouge avant (les deux notes supprimées revenues sur le PC), vert après. Android : `SyncManagerTest.a computer forgotten…`
  (oubli, suppression, redémarrage de l'app, réappairage) rouge avant (la note revient du PC), vert après. Doc et texte du
  dialogue « Oublier » (en, fr) mis à jour.
- [x] 7. Clé (`afc4df02`) en fichier : `"walletLater"` dans `key.json` quand le portefeuille ne répondait pas (auto, vrai dossier) ; clé
  déplacée au premier lancement où il répond (écrite, relue, `key.json` changé, `master.key` supprimé). `KeyVaultTest` rouge
  avant (ligne 278), vert après.
- [x] 8. Permissions (`afc4df02`) : `prepareDataDirectory` (rwx------ à la création, remis à rwx------ au lancement, avec `attachments`,
  `sync`, `logs`). `NotesStorageTest` rouge avant (`rwxrwxr-x`), vert après.
- [x] 9. Divers (`2a827311`) : miniatures oubliées au reverrouillage (`Thumbnails.clear`, `HiddenNotesScreenTest.theirImagesAre…` rouge
  avant, vert après) ; visionneuse aux couleurs d'Ardoise sombre (`ardoiseColors(isDark = true)`) ; mainteneur neutre ;
  `PrivateTemp` dans `/dev/shm` sans `XDG_RUNTIME_DIR` (`AttachmentImportTest.withoutARuntimeFolder…` rouge avant, vert
  après) ; `NO_UPDATE_NOTIFIER=1` dans `CLAUDE.md`.
- [x] 10. Restauration (`3717e921`) Android : une note qui garde son identité garde les noms de ses fichiers (si aucun fichier de ce nom
  n'existe). `RestoreKeepsAttachmentNamesTest` rouge avant (noms changés), vert après.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
