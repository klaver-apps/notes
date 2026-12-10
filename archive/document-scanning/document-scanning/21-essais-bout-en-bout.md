# 21 Essais de bout en bout

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 20. Statut : tableau de la spec.

## Objectif

Les essais de bout en bout des documents entre le Pixel 7 et le PC passent : synchro, sauvegardes, et refus d'une ancienne version de
l'autre app. L'utilisateur a ensuite fait la liste de vérifications finale du chantier, et ses résultats sont notés.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : critères d'acceptation globaux, D15, D25, D35, « Règles du chantier »
   (Pixel 7).
3. Ce fichier, puis `docs/agent/documents-scan.md`, `docs/agent/synchronisation.md`, `docs/agent/desktop-sauvegardes.md`, et les
   « Notes du sous-agent » de [06](06-synchronisation.md) et de [07](07-sauvegardes.md) (comment lancer les essais étendus).
4. `scripts/sync-e2e.sh`, `scripts/backup-e2e.sh`, `docs/agent/desktop-commandes.md`.

## Contexte utile

- **Pixel 7 (D35)** : branché, utilisable sans demander ; toujours `adb devices -l` et la série. Jamais le Pixel 9a. Pas de capture
  d'écran ni de dump d'interface. Si l'écran est verrouillé, le dire dans le rapport : l'orchestrateur demande le geste.
- **Ancienne version qui refuse (D15)** : construire l'app PC d'avant la montée du format (commit d'avant 06), dans un worktree à côté
  du dépôt pour que `../commons` reste juste. Si Commons a changé depuis et que l'ancien commit ne compile plus, prendre aussi un
  worktree de Commons au commit qui correspond. Lancer cette ancienne app sur un dossier d'essai neuf (`--data-dir … --trial`), appairée
  au Pixel 7 qui a la nouvelle app. Les deux écrans « Appareils » doivent dire « mettez à jour l'app », et rien ne se perd. Ne jamais
  installer une ancienne app sur le téléphone par-dessus la nouvelle : sa base est plus récente.
- **Un bug trouvé** : d'abord un test rouge, puis la correction. Si la correction touche une partie critique (synchro, bases,
  sauvegardes) et n'est pas petite, ne pas la faire : l'écrire dans « Questions pour l'utilisateur » et s'arrêter. L'orchestrateur
  ajoutera une sous-étape pour `fable`.
- Toujours des dossiers de données d'essai ; jamais le vrai dossier de l'utilisateur ; refermer les fenêtres lancées.

## Tâches

1. Lancer `scripts/sync-e2e.sh` et `scripts/backup-e2e.sh` avec des documents (Pixel 7 ↔ PC), et noter les commandes et les sorties.
2. Faire l'essai de l'ancienne app PC qui refuse la session, et noter le résultat.
3. Lancer la commande « Tout vérifier » de `CLAUDE.md`, avec les tests du module de 03.
4. Préparer la liste de vérifications finale pour l'utilisateur (voir « Actions de l'utilisateur ») : app installée sur le Pixel 7, app
   PC sur un dossier d'essai neuf, appairée, avec les commandes pour la lancer et pour effacer le dossier ensuite.
5. Noter les résultats de l'utilisateur et ce qui reste ouvert, dans ce fichier et dans `docs/agent/documents-scan.md`.

## Hors périmètre

Les nouvelles fonctions ; les corrections d'une partie critique (sous-étape ajoutée par l'orchestrateur).

## Conditions de succès

- `sync-e2e.sh` et `backup-e2e.sh` passent avec des documents.
- L'ancienne app PC refuse la session avec le message attendu, et rien ne se perd.
- La commande « Tout vérifier » de `CLAUDE.md` est verte (avec `export JAVA_HOME=~/android-studio/jbr`).
- L'utilisateur a rendu ses résultats sur la liste finale, et ils sont notés.

## Actions de l'utilisateur

Une liste numérotée de vérifications, sur le Pixel 7 et le PC, avec pour chaque point l'action à faire et le résultat attendu. Elle
couvre au moins :

1. scanner un vrai document de plusieurs pages ;
2. OCR et recherche, sur les deux appareils ;
3. export du PDF et son ouverture, sur les deux appareils ;
4. retravail d'une page sur le PC, puis retour sur le téléphone (OCR refait) ;
5. document masqué, sur les deux appareils ;
6. sauvegarde puis restauration, dans les deux sens ;
7. ancienne version de l'autre app qui refuse la session.

Le sous-agent s'arrête avec cette liste. L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser. Supprimer les worktrees d'essai créés (`git worktree remove`).
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  essais (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Clôture (2026-12-10)

Sous-étape `done`. L'utilisateur a fait la liste de vérifications finale en neuf passages (2026-12-04 au 09, voir
[`tests-manuels.md`](../tests-manuels.md) : « tout le reste est validé ») ; ses retours sont les anomalies A22 à A34 de
[21b](21b-essais-interface-android.md) et P6 à P18 de [21c](21c-essais-app-pc.md), corrigées et validées, et ses réponses Q1 à Q17
sont dans [21e](21e-corrections-choix.md) et [21f](21f-corrections-test-21e.md). Ce qui reste, hors de cette sous-étape :
**Q17** (adresse du code source, `Credits.SOURCE_URL`, à donner avant de publier). Le point 27 (mesure de 20 pages en Wi-Fi) est fait :
68,0 s du téléphone vers le PC (création comprise), 36,6 s du PC vers le téléphone (2026-12-06, 7 vérifications sur 7). Les essais
`sync-e2e.sh` et `backup-e2e.sh` complets d'après 21e–21g sont refaits par 22b (lot L4).

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

### Quatrième passage (2026-12-04) : « Tout vérifier » et `tests-manuels.md`

Périmètre : « Tout vérifier » (avec `:scan-core:test`) sur le dernier commit, après la convergence des boucles 21b, 21c et 21d ;
le document [`../tests-manuels.md`](../tests-manuels.md) ; le tableau de la spec (21b, 21c, 21d à `done`, 21 reste `ongoing`).

**« Tout vérifier », découpé en trois** (tests forcés par `clean…Test`). Trois démons Gradle d'autres sessions tournaient (un sur
le JDK 25, deux sur le JBR, de 2 à 3,5 Go chacun), 2 à 10 Go libres selon le moment : pas de `./gradlew --stop`.

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :android:cleanTestDebugUnitTest assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug --continue
./gradlew :shared:cleanJvmTest :shared:cleanTestAndroidHostTest :scan-core:cleanTest :shared:allTests :scan-core:test --continue
./gradlew :desktop:cleanTest :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue
```

- **`:shared` et `:scan-core`** (sur `cb27bece`) : BUILD SUCCESSFUL en 4 min 11 s. `:shared` : 343 tests JVM et 338 Android, 4
  ignorés chacun ; `:scan-core` : 78 tests, 1 ignoré ; aucun échec.
- **PC** (sur `cb27bece`) : 1 195 tests, aucun échec, images Roborazzi vérifiées, `ktfmtCheck…` verts. **`:desktop:checkArdoiseSources`
  seul rouge**, comme prévu (« Ardoise a changé dans Commons ») : `ArdoiseBars.kt`, `ArdoiseChoices.kt`, `ArdoiseList.kt`,
  `ArdoiseTheme.kt`, `ardoise_components.xml`, `ardoise_themes.xml` (séparateurs `c628f3c51`, `2be9c188d`), et maintenant aussi
  `ArdoiseButton.kt` et `ArdoiseFeedback.kt` (`d5c30fab8`, que le PC suit déjà : P1, P5). Non corrigé : décision de l'utilisateur
  (Q14 de `tests-manuels.md`).
- **Android : rouge sur `cb27bece`, cause trouvée et corrigée (`57ca42e1`), puis vert.**
  - Premier lancement : 1 284 tests, **22 en échec**, tous des écrans des documents en Compose : images de
    `DocumentEditorScreenshotTest` (12) et `DocumentImportScreenshotTest` (4) avec les pages jamais dessinées (icône d'attente),
    `CameraScreenScreenshotTest` (« The frame of the page is not drawn after 60 frames »), `CameraScreenTest`
    (`aPageDetectedStandsOutOfAShade`), `DocumentCameraTest.cameraOverTheEditor` et `DocumentReviewTest` (« Timed out »),
    `DocumentPageViewerTest` (« a wheel in the panel »). Les 8 classes, relancées seules : 44 tests, tous verts.
  - Pas une instabilité de charge : mêmes 22 échecs en relançant la suite avec 10 Go libres, et encore avec un tas de test de 3 Go
    (essai local, non gardé ; journal du GC : jamais plein au moment des échecs). Les fils de `Dispatchers.IO` étaient libres
    (`jstack`), les fichiers des pages présents dans le dossier lu par l'app, et `decodePage` les décodait bien quand on
    l'appelait directement (relevés temporaires, retirés).
  - **Cause** : dans la suite complète, `AndroidUiDispatcher.Main` (et `CurrentThread`) ne faisait plus tourner aucune coroutine
    (relevé : `uiMainRan=false`, `true` pour la classe seule). Ce répartiteur de Compose est un statique du bac à sable de
    Robolectric, gardé d'une classe à l'autre, alors que la file du looper principal est vidée entre deux tests : un test qui
    finit avec une coroutine ou une image de la composition en attente perd le message que le répartiteur avait posté, son
    drapeau « déjà posté » reste levé, et plus rien ne tourne ensuite (`produceState`, `LaunchedEffect`).
  - **Test rouge d'abord** : `ComposeUiDispatcherTest` (une coroutine lancée, le looper vidé comme entre deux tests, puis une
    autre coroutine qui doit tourner) : rouge avec une fonction vide (« a coroutine of the UI dispatcher runs »), vert avec la
    correction.
  - **Correction** (tests seulement) : `unstickComposeUiDispatchers()` (`test/TestUtils.kt`) remet les drapeaux et reposte le
    répartiteur ; appelée au début du `@Before` des 16 classes de test des écrans des documents en Compose. Avec elle, la suite
    complète passait de 22 à 8 échecs, sur trois jeux d'images **enregistrés avec le répartiteur bloqué** (images fausses, qui
    ne passaient que dans la suite complète) : recadrage sans son cadre ni ses poignées (`CropScreenScreenshotTest`, 4 ; les
    images claire et sombre étaient identiques), l'éditeur au lieu de l'écran Export (`DocumentExportScreenTest`, 2), langue en
    échec sans le message du bas (`OcrLanguagesScreenTest`, 2). Réenregistrées classe par classe, lues : conformes à M3, M6, MA20.
  - **Ensuite : BUILD SUCCESSFUL en 15 min 19 s**, 1 285 tests, aucun échec, images vérifiées, `ktfmtCheck` vert (sur le code
    de `57ca42e1` avant son seul reformatage par le hook : commentaires).
  - Documenté : `docs/agent/documents-scan.md` (« Environnement des tests Robolectric » ; l'ancienne explication « pages pas
    dessinées faute de mémoire » corrigée), commentaire du tas dans `android/build.gradle.kts` (gardé à 1,5 Go).
  - À retenir pour 22 : les images des documents enregistrées par une suite complète avant `57ca42e1` peuvent montrer un état
    pas fini ; celles qui restaient fausses sont tombées ici, les autres passent dans les deux sens. Une nouvelle classe de test
    qui montre un écran en Compose appelle aussi `unstickComposeUiDispatchers()`.

**`tests-manuels.md`** : 29 points (téléphone 13, PC 8, les deux appareils 6, design 2) et 17 questions, avec les commandes
d'installation sur le Pixel 7, de copie des fichiers d'essai (ceux de `/tmp/notes-essai-21-fichiers/` ont été effacés : ils sont
repris de `Download/essai-notes-13/` et `essai-notes-21/` du Pixel 7, vérifiés par `adb shell ls`), de lancement de l'app PC
(`/tmp/notes-essai-manuel`, `--sample-data`), de la mesure des 20 pages en Wi-Fi et de l'effacement. Seuls des points qu'aucun
agent n'a faits, plus ceux qu'une sous-étape demande de « voir une fois » (A17 à A21 de 21b, P1 et P2 de 21c). Le dossier
d'essai n'est pas préparé ni appairé d'avance : l'appairage est le point 22 (un dossier préparé la veille, comme
`/tmp/notes-essai-21`, risque d'être vidé par le nettoyage de `/tmp`).

**Relevés en route, pour 22** (non corrigés, hors du périmètre) :
- PC : le message de l'écran vide des notes masquées dit « Notes and lists you hide appear here » (`desktop_empty_hidden_notes_message`,
  aussi en français) sans les documents, alors qu'Android dit « Notes, lists and documents » ; il s'affiche aussi sur l'onglet
  Documents des notes masquées.
- Site : `documentation/docs/linux-app/hidden-notes.mdx` dit que les notes masquées du PC ont des onglets « Notes » et « Lists »,
  sans « Documents ».

**État laissé** : Pixel 7 non touché (seul `adb shell ls` des dossiers d'essai) ; aucune app PC lancée ; aucun dossier d'essai
créé ; `/tmp/notes-essai-21` (resté vide depuis le troisième passage) effacé.

**Reste pour finir 21** : les résultats de l'utilisateur sur `tests-manuels.md` (points qui diffèrent, mesure Wi-Fi, réponses aux
questions), les corrections qu'ils demandent (test rouge d'abord), puis 21 à `done`.

### Troisième passage (2026-12-03) : test de la caméra, PC d'essai oublié, « Tout vérifier »

Périmètre donné par l'orchestrateur : les trois tâches ci-dessous seulement. La liste de l'utilisateur, la boucle du PC et
`tests-manuels.md` viendront après. Pixel 7 seul branché (`adb devices -l`), `adbd` sans root (`uid=2000(shell)`), écran
déverrouillé.

**1. `DocumentScanInstrumentedTest#theCameraOfADocument` : vert, après une correction du test lui-même.**

- Accès à l'appareil photo **déjà rétabli** : `dumpsys sensor_privacy`, capteurs 1 et 2 en `state_type=2` (accès permis). Aucun
  geste fait dans les réglages rapides.
- La classe n'hérite pas de `UiTestBase` : lancée par `am instrument`, après `installDebug installDebugAndroidTest`
  (`ANDROID_SERIAL=$PIXEL7_SERIAL`).
- **Premier lancement : rouge**, ligne 170 : `Activity never becomes requested state "[RESUMED]" (last lifecycle transition =
  "STOPPED")`. Jusque-là, tout passait : éditeur ouvert, caméra ouverte, torche allumée, Home, éditeur arrêté, caméra fermée.
- **Cause : le test, pas l'app.** `ActivityScenario.moveToState(RESUMED)` (androidx.test core 1.7.0, `resumeActivity`) ne fait
  qu'envoyer la diffusion qui ferme l'`EmptyActivity`. C'est cette activité vide que son propre `moveToState(CREATED)` pose
  par-dessus l'activité. Après un vrai Home, il n'y a rien à fermer, et l'éditeur reste en arrière-plan. Le journal n'a montré
  aucun démarrage pendant les 45 s d'attente.
- **Correction** (`9d192624`) : la tâche de l'éditeur revient devant par `ActivityManager.moveTaskToFront`, comme depuis
  « Récents ». La permission `REORDER_TASKS` est prise au shell le temps de l'appel (`adoptShellPermissionIdentity`). Le test
  attend ensuite `RESUMED`. Le geste Home est gardé.
- **Ensuite : vert**, la méthode seule 7 fois, puis la classe (3 tests) 9 fois. Photo du Pixel 7 posé : 4080 × 3072, rotation
  90, EXIF 6, pas de page trouvée (aucune feuille devant).
- **Un échec isolé**, sur la classe entière, lancée deux fois de suite juste après la correction. Je n'ai pas gardé sa sortie
  (lancement sans fichier de sortie). Les 18 lancements suivants (méthode seule et classe) sont verts. Il reste à surveiller (22).
- **Le test laissait un document « Essai caméra » à chaque passage** par `am instrument`. Il n'en retirait que les pages
  (`documents.remove`) et comptait sur `clearPackageData`. 17 étaient restés dans les notes du téléphone, sans page. Ils sont
  supprimés par le récepteur de debug (`delete`). Dans le même commit, le test supprime aussi la note (`BaseNoteDao.delete`), dans
  un `finally`, donc même en échec. Vérifié : trois passages de la classe, puis `dump` : 34 notes, aucun « Essai caméra ».

**2. PC d'essai oublié sur le téléphone.**

- Le téléphone n'avait qu'un seul appareil appairé (`status`) : « laptop », `<identifiant du PC>`, 192.0.2.10.
  Sa dernière synchro date du 22/11 à 23 h 32, l'heure où `/tmp/notes-essai-21` a été préparé.
- Cet identifiant n'apparaît pas dans `devices.json` du vrai dossier de l'utilisateur (`~/.local/share/com.klaver.notes`, lu
  par `grep -l` seulement).
- Oublié par le récepteur de debug : `unpair --es id <identifiant du PC>…`. `status` donne ensuite `"devices":[]`. Aucun autre appareil
  n'était appairé, rien d'autre n'a été touché.
- **`/tmp/notes-essai-21` est vide** : il reste les dossiers, mais plus aucun fichier (ni base, ni `sync/devices.json`). C'est
  sans doute le nettoyage de `/tmp` par âge. Il faudra donc un dossier d'essai neuf pour la liste de l'utilisateur (PC et
  « les deux appareils »), puis l'appairer de nouveau.

**3. « Tout vérifier » (avec `:scan-core:test`), sur `9d192624` : vert, sauf `:desktop:checkArdoiseSources` (extérieur).**

`./gradlew --stop` d'abord. Deux démons Gradle d'autres sessions tournaient encore, avec 8 Go libres : je n'y ai pas touché, et
j'ai découpé la commande en trois. Tests forcés par les tâches `clean…Test` :

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :android:cleanTestDebugUnitTest assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug --continue
./gradlew :shared:cleanJvmTest :shared:cleanTestAndroidHostTest :scan-core:cleanTest :shared:allTests :scan-core:test --continue
./gradlew :desktop:cleanTest :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue
```

- **Android** : BUILD SUCCESSFUL en 16 min 15 s. 1 260 tests, aucun échec, rien d'ignoré. Images Roborazzi vérifiées,
  `ktfmtCheck` vert.
- **`:shared` et `:scan-core`** : BUILD SUCCESSFUL en 5 min 24 s. `:shared` : 343 tests JVM et 338 Android, 4 ignorés chacun.
  `:scan-core` : 78 tests, 1 ignoré.
- **PC** : 1 154 tests, aucun échec, images Roborazzi vérifiées. Les `ktfmtCheck…` du PC sont verts.
- **`:desktop:checkArdoiseSources` est rouge**, seul : « Ardoise a changé dans Commons » (`ArdoiseBars.kt`,
  `ArdoiseChoices.kt`, `ArdoiseList.kt`, `ArdoiseTheme.kt`, `ardoise_components.xml`, `ardoise_themes.xml`). Les derniers
  commits de Commons sur ces fichiers sont bien `c628f3c51` (« Ardoise separators ») et `2be9c188d`, d'une autre session.
  **Non corrigé**, sur consigne : l'utilisateur n'a pas encore décidé qui reporte ce changement sur l'Ardoise du PC.
- Les lignes `java.lang.instrument ASSERTION FAILED` du journal viennent de l'agent de test des JVM, comme au premier passage.

**État laissé** :
- Pixel 7 : 34 notes, aucun appareil appairé, app debug et APK de test de `9d192624` installés, animations à `1.0`.
- `/tmp/notes-essai-21` : vide, non effacé.

**Reste pour finir 21** (hors de ce passage) :
- la boucle d'essais du PC, quand l'utilisateur le dira ;
- `archive/document-scanning/tests-manuels.md`, avec un dossier d'essai du PC neuf et appairé ;
- les résultats de l'utilisateur ;
- `checkArdoiseSources`, selon sa décision ;
- puis 21 à `done`.

### Deuxième passage (2026-11-22, 22 h 50) : après la remise à neuf

**Q1 répondue** : l'utilisateur a lancé lui-même `adb -s $PIXEL7_SERIAL shell pm clear com.klaver.notes` (« Success »).

**État du téléphone vérifié sans capture** :
- écran allumé et déverrouillé (`dumpsys power` : `Awake` ; `dumpsys trust` : `deviceLocked=0`) ;
- Wi-Fi du laptop (`wlan0` en 192.0.2.30, laptop en 192.0.2.10) ;
- **accès à l'appareil photo toujours coupé** (`dumpsys sensor_privacy` : capteur 2, `state_type=1`) : geste encore à faire
  (point A de la liste).

**Données remises** : `avant-21.zip` restaurée par le récepteur de debug (`backup-restore` : 8 notes ajoutées). Les deux
« Migration Test Note », « Essai revue » et « Essai OCR » sont supprimées. Restent les quatre documents d'essai (« Essai13-image »
1 entrée, « Essai13-mixte » 3, « Export essai 15 » 4, « Export essai 15b » 3). La base est de nouveau en clair (`SQLite format 3`),
`dataSchemaId = 3`, sans verrou biométrique.

**`scripts/backup-e2e.sh` : « Tout passe. »** (28 s, 21 vérifications, app PC d'essai sans fenêtre ni réseau, dossier effacé
ensuite). Le téléphone retrouve ses 4 documents.

**`scripts/backup-e2e.sh --reset-phone` : refusé par le garde-fou de l'environnement** (il fait `pm clear` sur le Pixel 7).
Pas contourné : voir Q2. Ses parties (téléphone remis à neuf, jeu du PC avec mot de passe, aller-retour) ont passé en 07, et le
code des sauvegardes n'a pas changé depuis.

**Réseau ce soir : pas sain** (l'utilisateur signale aussi des lenteurs du réseau local).
- Au repos : `ping` laptop → téléphone sans perte (20 sur 20).
- Trois envois bruts de 88 Mo par `nc` (le téléphone écoute), avec un `ping` en parallèle :
  - 1 : 3,3 s, sans perte ;
  - 2 : 50,8 s, 48 % de `ping` perdus ;
  - 3 : 12,0 s, 43 % perdus.
- **La mesure des 20 pages en Wi-Fi n'est donc pas refaite** : elle reste « à refaire sur un réseau sain ». C'est la mesure par
  le câble qui est donnée.

**`scripts/sync-e2e.sh appairage documents document-retravail`, en Wi-Fi** :
- Premier essai : l'appairage échoue (`SocketTimeoutException` vers 192.0.2.10:47231), alors que le port répond juste après à
  un `nc` du téléphone.
- Deuxième essai : **35 vérifications réussies, 8 en échec, toutes sur des délais dépassés** (fichiers des pages, recherches,
  document du PC sur le téléphone). Pendant le blocage, `ping` laptop → téléphone perd 80 % des paquets (12 sur 15) : c'est le
  réseau, pas l'app (consigne de la spec).
- Le scénario `document-retravail` passe en entier, ensuite.

Le câble a donc été pris, voir plus bas.

**`NOTES_E2E_PORT=47231 scripts/sync-e2e.sh --usb` (suite complète, par le câble) : 148 vérifications réussies, 0 en échec**,
en 7 min 17 s. Les 27 scénarios y sont, dont `documents` et `document-retravail` (40 vérifications à eux deux) et
`document-20-pages`. Mesure du document de 20 pages, par le câble (88 Mo) :

```text
  document fait sur le téléphone en 25.7 s (20 photos de 3500000 octets, 20 pages de 900000 octets, 20 textes)
  ok    document de 20 pages du téléphone entier sur le PC (12 s)
  MESURE téléphone → PC : 37.7 s, création comprise
  ok    ses 60 fichiers sur le PC, mêmes empreintes (29 s)
  ok    document de 20 pages du PC entier sur le téléphone (9 s)
  MESURE PC → téléphone : 9.1 s
  ok    ses 40 fichiers sur le téléphone, mêmes empreintes (21 s)
```

Soit 12 s de synchro téléphone → PC et 9 s PC → téléphone, comme en 06 (8 s et 15 s). **La mesure en Wi-Fi reste à refaire sur
un réseau sain.** À la fin, le téléphone a ses 4 documents et n'a plus d'appareil appairé.

**D15, ancienne app PC qui refuse : défaut trouvé, puis corrigé, et l'essai passe.** Fait par le câble (`d15.sh`, `adb reverse`
sur 47231, `--no-discovery`), à cause du Wi-Fi.

- **Premier essai, sur le code de `34350adf`** : appairage réussi.
  - L'ancienne app PC refuse bien : `problem = UPDATE_THIS_APP`, journal « Synchronisation impossible avec « Pixel 7 » :
    UPDATE_THIS_APP ».
  - Rien ne passe : les notes du téléphone ne sont pas sur le PC, celle du PC n'est pas sur le téléphone.
  - Mais **le téléphone ne dit rien** : `problem = null` pendant 150 s, et un nouvel essai toutes les 5 s, au lieu d'espacer
    jusqu'à 2 min. Sa trace (`NotesSyncTrace`) montre qu'il reçoit le `hello` du PC et continue la session (`> labels`).
- **Cause** : une app n'écrit aucune valeur par défaut (`encodeDefaults = false`). Or les valeurs par défaut de
  `SyncHello.version` et `readableSince` sont `SyncFormat.VERSION` et `READABLE_SINCE`, c'est-à-dire le format de l'app qui
  écrit.
  - L'app au format 2 (`fe8069fd`, vérifié dans son code) laisse donc les deux de côté : son `hello` ne dit sa version que par
    `"format":2,"since":1`.
  - La nouvelle app lisait à la place ses propres valeurs par défaut, 3 et 3, et `SyncFormat.compatible` disait oui.
  - Les tests de 06 ne le voyaient pas : leur `hello` de l'app d'avant (`helloOfVersion`, et le texte de
    `whatTheVersionsOfBeforeWroteIsStillRead`) écrivait `"version":2,"readableSince":1`, ce que l'app d'avant ne fait pas.
  - Même défaut dans l'autre sens : un PC à jour face à un téléphone d'avant ne l'aurait pas dit non plus (code commun).
- **Tests d'abord, rouges sur le code d'avant** (`./gradlew :shared:jvmTest --tests '*SyncFormatTest*' --tests
  '*SyncDocumentsTest*'`) :
  - `SyncFormatTest.theHelloOfAnAppOfBeforeTellsItsVersionAsThatAppWritesIt` (`expected:<2> but was:<3>`) : le texte d'un
    `hello` au format 2 et au format 1, tel que ces apps l'écrivent ;
  - `SyncDocumentsTest.aDeviceOfBeforeTheDocumentsIsRefusedWithTheHelloThatAppReallyWrites`
    (`expected:<UPDATE_OTHER_APP> but was:<null>`) : la session du téléphone avec ce `hello`.
- **Correction** (`SyncFormat.decode`, quelques lignes) : quand un `hello` ne les écrit pas, `version` et `readableSince` se
  lisent dans `format` et `since`. Écrits, ils sont gardés.
  - Une première version les prenait toujours dans l'enveloppe. Deux tests existants sont alors tombés
    (`SyncFormatTest.messageOfANewerVersionThatThisOneWouldGetWrongIsRefused`,
    `SyncSessionTest.deviceOfAVersionThatCanNotBeReadIsRefused`) : un `hello` peut être lisible par des apps plus anciennes
    que le reste des messages de son auteur.
  - Les tests de `sync` de `:shared` sont ensuite verts (les deux nouveaux compris), puis la commande complète (plus bas).
  - Documenté dans `docs/agent/synchronisation.md` (« Refus “mettez à jour l'app” »).
- **Deuxième essai, app du téléphone et lanceur du PC reconstruits avec la correction** :

  ```text
  after 2 s: phone sees 'UPDATE_OTHER_APP', old PC sees 'UPDATE_THIS_APP'
  30 s later: phone 'UPDATE_OTHER_APP', PC 'UPDATE_THIS_APP'
  PC has the phone note? error: unknown note      (rien n'est passé)
  phone has the PC note? 0
  == The PC app updated (new launcher, same data folder)
  after 34 s: PC upToDate true, phone upToDate true, problem phone 'null', PC 'null'
  phone document on the PC: {"title":"Document D15","type":"DOCUMENT","pages":2}
  PC note on the phone: [{"title":"Note du PC d avant D15","body":"écrite sur l ancienne app PC"}]
  ```

  Les deux écrans « Appareils » disent donc « mettez à jour » (`sync_update_other_device` sur le téléphone,
  `sync_update_this_device` sur le PC). Rien ne se perd. Une fois l'app PC mise à jour sur le même dossier, tout passe, document
  et pages compris. Ensuite : PC oublié du téléphone, notes d'essai supprimées, dossier effacé.

**Vérification complète après la correction : pas finie.** La commande « Tout vérifier » relancée après la correction a été
arrêtée par Claude Code, faute de mémoire sur la machine (un démon Gradle d'un autre projet tenait 5 Go). Avant l'arrêt,
`:desktop:test` (1143 tests), `:desktop:verifyRoborazziJvm` et `:desktop:check` étaient passés, verts. Restent
`testDebugUnitTest`, `verifyRoborazziDebug` et `:shared:allTests` complet (seuls les tests de `sync` de `:shared` JVM ont tourné,
90, verts). À relancer à la reprise, quand la mémoire le permet. L'app debug installée sur le Pixel 7 a compilé avec la
correction.

**Données de la liste** (`prepare.sh` dans le dossier de travail de l'agent) :
- dossier d'essai du PC `/tmp/notes-essai-21`, avec `--sample-data`, appairé au Pixel 7 en Wi-Fi (adresse 192.0.2.10, port
  47231), puis l'app arrêtée ;
- « Bail essai 09 » fait sur le téléphone, synchronisé : 28 notes de chaque côté ;
- app debug de la correction installée sur le Pixel 7.

### Premier passage (2026-11-22 au soir) : arrêté sur Q1, Notes du Pixel 7 à remettre à neuf

**Statut** : `ongoing`. Fait : la commande « Tout vérifier », les tests instrumentés des documents, l'ancienne app PC construite,
les fichiers d'essai. Pas encore fait : `sync-e2e.sh`, `backup-e2e.sh`, l'essai de D15, la préparation du dossier d'essai du PC
et des documents du téléphone. Raison : j'ai abîmé les données de Notes sur le Pixel 7 (voir « Problème »). Les remettre à neuf
(`pm clear`) a été refusé par le garde-fou de l'environnement. Voir Q1.

**« Tout vérifier » : vert.** `./gradlew --stop` d'abord. Un premier lancement de la commande (avec `:scan-core:test`) a fini
en 51 s : tout était à jour depuis 20, qui n'a pas changé de code. Je l'ai donc relancée avec les tests forcés :

```bash
./gradlew :android:cleanTestDebugUnitTest :shared:cleanJvmTest :shared:cleanTestAndroidHostTest :scan-core:cleanTest \
  :desktop:cleanTest assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :scan-core:test \
  :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue
```

Résultat : **BUILD SUCCESSFUL en 22 min 26 s**, sur `34350adf`, d'une traite, sans manquer de mémoire. Aucun échec :
Android 1222 tests, PC 1143, `:shared` 334 (JVM) et 334 (Android), 4 ignorés chacun, `:scan-core` 73, 1 ignoré. Les lignes
`java.lang.instrument ASSERTION FAILED` du journal viennent de l'agent de test des JVM, pas d'un test.

**Tests instrumentés des documents, Pixel 7** (`adb devices -l` : le Pixel 7 seul ; `installDebug installDebugAndroidTest`,
puis `am instrument`) :

```bash
adb -s $PIXEL7_SERIAL shell am instrument -w -e package com.klaver.notes.scan \
  -e notClass com.klaver.notes.scan.DocumentScanInstrumentedTest#theCameraOfADocument \
  com.klaver.notes.test/androidx.test.runner.AndroidJUnitRunner
```

**OK (28 tests)**, 56 s : `DocumentExportInstrumentedTest` 3, `DocumentPdfInstrumentedTest` 1, `DocumentPdfWriterDeviceTest` 11,
`DocumentReworkInstrumentedTest` 2, `DocumentScanInstrumentedTest` 2 (sans la caméra), `OpenCvLoadTest` 1,
`PageReworkDeviceTest` 2, `PageTextInstrumentedTest` 6. Le test de la caméra (`theCameraOfADocument`) attend que l'accès à
l'appareil photo soit rétabli.

Ensuite, `Migration16EncryptedTest`, `Migration14EncryptedTest` et `DataSchemaMigrationsTest` (6 tests), 2 en échec :
`Migration14EncryptedTest.anEncryptedDatabaseIsMigratedAndTracked`, déjà rouge avant 04 (relevé de la spec), et
`DataSchemaMigrationsTest.migration3_whenBiometricLockEnabledButDatabaseUnencrypted_doesNotShowWarning` (ligne 65 : la base de
l'app n'était plus en clair, chiffrée par un autre test de la classe passé avant). `Migration16EncryptedTest` passe.

**Problème : `DataSchemaMigrationsTest` a abîmé les données de Notes sur le Pixel 7.** C'est une erreur de ma part. Ce test n'est
pas du chantier. Il travaille sur la vraie base et les vraies préférences de l'app (`UiTestBase`). Il n'est sûr qu'avec
`connectedDebugAndroidTest`, qui efface les données avant. Je l'ai lancé par `am instrument`, sans l'avoir lu. Il a laissé :

- la base `NotallyDatabase` chiffrée avec sa phrase de passe (gardée dans `secret_shared_prefs`) ;
- `biometricLock = enabled` et `dataSchemaId = 2` ;
- des réglages remis par `UiTestBase` (dossier des sauvegardes vide, sauvegardes périodiques et « en quittant une note »
  coupées) ;
- deux notes « Migration Test Note ».

L'app s'ouvre encore et lit la base (clé de secours). Mais à chaque démarrage elle affiche le dialogue de la migration 3
(chiffrement biométrique), qui attend un geste. Le verrou biométrique est actif. Avec cet état, ni les scripts ni la liste de
l'utilisateur ne donneraient de résultat fiable.

- **Sauvé avant toute remise à neuf** : une sauvegarde complète du téléphone, faite par le récepteur de debug
  (`backup-export`). Elle contient 8 notes et 40 fichiers, dont les quatre documents d'essai de 13 et de 15. Elle est copiée sur
  le PC : `<scratchpad>/telephone/avant-21.zip`.
- **Remise à neuf refusée** : `adb shell pm clear com.klaver.notes` a été refusé par le garde-fou de l'environnement (action
  destructrice). Je n'ai pas cherché à le contourner, ni par `backup-e2e.sh --reset-phone` (qui fait le même `pm clear`), ni par
  un test qui déchiffrerait la base. Voir Q1.
- **À retenir pour la suite (22, et la page `android-tests-instrumentes`)** : par `am instrument` sans effacer l'app, seuls les
  tests de `com.klaver.notes.scan` et `Migration16EncryptedTest` sont sûrs. Les tests qui héritent de `UiTestBase`
  (`DataSchemaMigrationsTest`, les tests d'écrans…) changent les vraies données. Les tests de `scan` laissent aussi des notes
  dans la vraie base : « Essai revue » (0 page) et « Essai OCR » (1 page) sont restées après le passage. C'est sans effet sous
  `connectedDebugAndroidTest`, qui efface les données, mais ces tests ne rangent pas derrière eux (à relire en 22).

**Ancienne app PC (D15)** : worktree détaché `../Notes-ancienne` sur `fe8069fd`, le commit d'avant 06, au format d'échange 2
(`SyncFormat.VERSION = 2`, `READABLE_SINCE = 1`) et au schéma 4 du PC, comme la nouvelle. `./gradlew :desktop:launcher` y passe
avec le Commons d'aujourd'hui (pas besoin d'un worktree de Commons). L'app démarre sans fenêtre sur un dossier d'essai neuf
(vérifié, puis effacé). L'essai lui-même attend le téléphone. Il est écrit dans
`<scratchpad>/d15.sh` :

1. l'ancienne app PC sur `/tmp/notes-essai-21-ancienne` ;
2. une note créée sur le PC, une note et un document de 2 pages créés sur le téléphone ;
3. l'appairage ;
4. attendre `UPDATE_OTHER_APP` sur le téléphone et `UPDATE_THIS_APP` sur le PC (champ `problem` de `status`), puis vérifier
   que rien n'est passé ;
5. mettre à jour l'app PC (nouveau lanceur, même dossier) et vérifier que tout passe, document et pages compris, ainsi que la
   recherche ;
6. ranger : oublier le PC, supprimer les notes d'essai.

**Fichiers d'essai** (pour la liste de l'utilisateur) :

- sur le PC, dans `/tmp/notes-essai-21-fichiers/` : `photo-en-portrait.jpg` (EXIF « rotation 90 »), `page-paysage.jpg`
  (« Pamplemousse »), `essai13-texte.pdf`, `essai13-scan.pdf`, `notes.txt`, `abime.pdf` (PDF coupé), `seite-deutsch.jpg`
  (texte allemand avec ä, ö, ü, ß), `rapport-60-pages-scanne.pdf` (60 pages sans texte, « Hippocampe1 » à « Hippocampe60 ») ;
- sur le téléphone, dans `Download/essai-notes-21/` : `seite-deutsch.jpg`, `page-paysage.jpg`, `rapport-60-pages-scanne.pdf`.
  `Download/essai-notes-13/`, laissé par 13, est toujours là.

**Reste à faire, à la reprise** (après Q1) :

1. remettre Notes à neuf sur le Pixel 7, restaurer `avant-21.zip` (`backup-restore`), retirer les notes laissées par les tests ;
2. `scripts/backup-e2e.sh`, puis `--reset-phone` ;
3. `scripts/sync-e2e.sh` complet, `documents`, `document-20-pages` (mesure en Wi-Fi, après un contrôle du réseau par `ping` et
   `nc`) et `document-retravail` ;
4. `d15.sh` ;
5. le dossier d'essai du PC `/tmp/notes-essai-21` (jeu d'exemple, appairé au Pixel 7) et « Bail essai 09 » sur le téléphone ;
6. donner la liste ci-dessous, puis, avec les résultats de l'utilisateur, `DocumentScanInstrumentedTest`, les notes et la
   documentation.

### Liste de vérifications finale (pour l'utilisateur)

> **Remplacée pour l'utilisateur par [`../tests-manuels.md`](../tests-manuels.md)** (quatrième passage, 2026-12-04) : la liste
> ci-dessous reste la référence des numéros ; la plupart de ses points ont été faits par les boucles d'agents 21b et 21c, et
> `tests-manuels.md` ne garde que ce qui reste à l'utilisateur (29 points) et les questions à trancher (17).

**Liste définitive (deuxième passage)**. Les essais automatiques sont faits et les données sont prêtes. Elle rassemble les listes de 09 à 19 (sans doublons, mises à jour de ce qui a changé depuis : par exemple « Arrive dans une
prochaine version » n'existe plus) et les sept points demandés par ce fichier. Le Pixel 7 et la session du PC sont en
anglais : les libellés sont donnés tels que l'app les affiche. Pour chaque point : l'action, puis « → » le résultat attendu.

**Avant de commencer**

- **A. Pixel 7 : rétablir l'accès à l'appareil photo** (réglages rapides › « Camera access », ou Settings › Security &
  privacy › Privacy › « Camera access ») : **toujours coupé** au deuxième passage (`dumpsys sensor_privacy`). Laisser le
  téléphone déverrouillé, branché, sur le Wi-Fi du laptop. Le dire à l'orchestrateur : l'agent lancera à la reprise le test
  instrumenté de la caméra (`DocumentScanInstrumentedTest`). Ce test prend une photo de ce qui est devant le téléphone : elle
  reste dans l'app et n'est jamais regardée.
- **B. App Notes installée sur le PC : fermée** pendant toute la liste (l'app d'essai écoute sur le port 47231).
- **C. Lancer l'app PC d'essai** (dossier d'essai `/tmp/notes-essai-21`, déjà prêt : jeu d'exemple, appairé au Pixel 7) :

  ```bash
  ! export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-21 --trial"
  ```

- **D. Journal des erreurs du téléphone**, dans un autre terminal, pendant toute la partie téléphone (remplace les points
  « logcat » de 10, 11, 13 et 15) → aucune ligne de `com.klaver.notes` :

  ```bash
  ! adb -s $PIXEL7_SERIAL logcat -T 1 --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'
  ```

- Fichiers d'essai : sur le téléphone, `Download/essai-notes-13/` (`essai13-quittance.jpg`, `essai13-texte.pdf`,
  `essai13-scan.pdf`) et `Download/essai-notes-21/` (`seite-deutsch.jpg`, `page-paysage.jpg`,
  `rapport-60-pages-scanne.pdf`) ; sur le PC, `/tmp/notes-essai-21-fichiers/` (photo en portrait, page en paysage, PDF avec
  et sans texte, un fichier texte, un PDF abîmé, l'image allemande, le PDF de 60 pages).
- Documents d'essai sur le téléphone :
  - « Bail essai 09 » : 3 pages dessinées et un PDF de 4 pages, texte « Bail de location » ;
  - « Essai13-image », « Essai13-mixte » ;
  - « Export essai 15 » : PDF factice, son export dit « page illisible » ;
  - « Export essai 15b ».
- Sur le PC : le jeu d'exemple (20 notes, et « Bail de l'appartement », « Contrat d'assurance » (PDF de 3 pages et une page
  scannée), « Carnet de santé de Moka », masqué). Les deux appareils sont synchronisés : 28 notes de chaque côté, le jeu
  d'exemple compris, arrivé sur le téléphone.

**Téléphone : onglet et éditeur (08, 09)**

1. Documents (troisième segment, à droite de Notes et Lists) → carte « Bail essai 09 » : haut de la page 1, badge « 7 »
   (pages), « PDF », texte reconnu en gris.
2. L'ouvrir → bande des pages en haut, « 1 / 7 », ligne « import.pdf · pages 4 to 7 », « Add pages », titre, texte,
   « Recognized text of the pages » replié ; sous une page « text to read again » ou « reading the text » un instant (relue
   en fond), puis plus rien.
3. Faire défiler la bande → « N / 7 » suit. Appui long sur une page puis glisser → l'ordre change, et reste après
   réouverture.
4. Toucher une page → « Page 1 of 7 », zoom à deux doigts, glisser vers la suivante, panneau « Recognized text » (langue,
   date), « Copy » ; Retour ferme.
5. « Delete » une page scannée (confirmer) → elle disparaît ; sur le PDF → le PDF entier part ; ses outils de retravail
   (Left, Right, Crop, Color) sont grisés.
6. Mettre un mot du texte en gras, quitter, rouvrir → gardé. Déplier « Recognized text of the pages » → « Page 1 »,
   « Page 2 »…, texte sélectionnable.
7. Label, couleur (les barres et la bande suivent), rappel → sa notification ouvre l'éditeur du document.
8. Archive puis Unarchive ; corbeille puis Restore → le document revient à sa place, pages comprises.
9. Rechercher « location » dans la vue d'ensemble → la carte avec l'extrait ; ouverte, le texte reconnu est déplié.

**Téléphone : scan réel, revue, recadrage, OCR (10, 11, 12) — point 1 de ce fichier**

10. Documents › « New document » › Scan → l'éditeur s'ouvre sur la caméra, sombre ; Android demande l'accès à l'appareil
    photo (la première fois).
11. Refuser → « No access to the camera », « Allow access », « Import images instead » ; « Allow access » redemande.
    Refuser encore, fermer et rouvrir la caméra → le bouton devient « Open the settings », qui ouvre la page de Notes dans
    les réglages ; y accorder la caméra, revenir → l'aperçu s'affiche.
12. En haut : fermer, « New document », la torche → la torche s'allume et s'éteint.
13. Viser une vraie feuille imprimée → un cadre l'entoure, « Page detected » au-dessus du déclencheur ; bouger la feuille → le
    cadre suit, disparaît sans feuille. Toucher l'aperçu → un carré de mise au point une seconde.
14. Déclencheur → l'aperçu se fige un instant, la page arrive dans la bande avec une roue, « Finish · 1 » ; enchaîner une
    deuxième et une troisième photo (une en paysage) → la roue disparaît (page redressée et recadrée).
15. « Finish · 3 » → la revue s'ouvre sur la page 1 : « 1 / 3 », la page en grand, Left / Right / Crop / Color / Delete, la
    bande et « + », « Scan again », « Done ». Glisser la grande page → page 2, entourée dans la bande ; toucher la page 3 de
    la bande → elle s'affiche.
16. « Right » → roue, puis la page tournée d'un quart ; « Left » deux fois → de l'autre côté.
17. « Color » → Auto | Color | Gray | B&W, Auto choisi ; Gray, B&W, Auto → la page suit ; « Color » de nouveau → la ligne
    disparaît.
18. « Crop » → écran sombre « Crop page N », photo d'origine (avec la table), le cadre sur la feuille, ronds aux coins,
    carrés au milieu des bords. Tirer un coin → il grossit, la loupe dans le coin opposé avec la croix sur le coin tenu,
    disparaît une seconde après le lâcher ; le cadre ne se croise jamais. Tirer le carré d'un bord → le bord entier se
    déplace, parallèle.
19. « Rotate » (les deux) → photo et cadre tournent ensemble. « Whole image » → cadre sur toute la photo ; « Detect » → roue,
    puis le cadre revient sur la feuille (sur une photo sans feuille : « No page found on the photo »).
20. « Cancel » (ou Retour) → rien ne change ; recadrer puis « Apply » → la page recadrée et redressée.
21. Dans la revue, appui long puis glisser une page → l'ordre change ; « Delete » → confirmation, la page part, le compteur
    suit.
22. « + » → la feuille « Add pages » ; « Scan again » → la caméra par-dessus la revue ; une photo puis « Finish · 1 » → la
    revue revient sur la nouvelle page. Retour depuis la caméra → la revue ; « Done » → le document, pages retravaillées,
    dans l'ordre, nettes.
23. Sous chaque nouvelle page : « N · processing… » puis « N · reading the text » ; sous la bande « Text: 1 page of 3 »,
    « Cancel » et une barre ; à la fin plus rien. Déplier « Recognized text of the pages » → le texte du papier, langues
    anglais et français.
24. Rechercher un mot qui n'est que sur le papier → le document est trouvé, avec l'extrait (**OCR et recherche sur le
    téléphone, point 2 de ce fichier**).
25. Ouvrir une page dans l'éditeur → « Page 2 of 4 », mêmes outils (Left, Right, Crop, Color) ; « Right » → « text to read
    again » ne reste pas, la page est relue, le texte est celui de la page tournée.
26. Tourner une page puis quitter l'éditeur aussitôt, rouvrir → la page est tournée.
27. Rouvrir Scan, prendre une photo et fermer aussitôt (×) → la page est dans le document, « N · processing… » le temps du
    traitement. Photo d'une surface sans feuille → une page est ajoutée (la photo entière).
28. Caméra ouverte : Accueil puis retour à Notes → l'aperçu reprend ; Retour → la caméra se ferme, l'éditeur reste.
29. Scanner cinq pages puis « Cancel » pendant la lecture → la ligne disparaît ; les pages non lues ne disent rien et ne sont
    plus lues jusqu'au prochain lancement (forcer l'arrêt, rouvrir → elles sont lues).
30. Taper du texte dans le document pendant la lecture → rien de ce qui est tapé ne se perd, le texte lu apparaît.
    Supprimer une page pendant sa lecture → la lecture passe à la suivante, rien ne reste de la page supprimée.
31. « New document » › Scan, fermer la caméra sans photo → l'éditeur « No pages » et son message, sans clavier ; Retour →
    aucun document gardé.
32. Thème sombre du téléphone → la revue est sombre ; la caméra et le recadrage sont sombres dans les deux thèmes.

**Téléphone : imports et partage (13)**

33. « New document » › « Images from the gallery » → le sélecteur de photos du système (aucune demande de permission) ;
    `essai13-quittance.jpg` (Download › essai-notes-13) → la revue, « 1 / 1 », la page droite (texte horizontal),
    « processing… » puis la page. « Crop » → la photo d'origine droite ; « Whole image » puis « Apply », « Done » → quelques
    secondes plus tard, la recherche « Quittance » trouve le document.
34. Même chose en annulant le sélecteur → un document vide (« No pages ») ; Retour → rien n'est gardé.
35. Dans un document, « + » › « PDF file » → le sélecteur ne montre que des PDF ; `essai13-texte.pdf` → un bloc
    « essai13-texte.pdf · pages N to N+1 », sa première page dessinée, badge « PDF », pas de revue. Le toucher → ses deux
    pages l'une sous l'autre, zoom ; Left, Right, Crop, Color grisés ; « Texte du PDF » sous la page. Recherche « Zanzibar »
    → trouvé tout de suite.
36. « + » › « PDF file » › `essai13-scan.pdf` → ses pages dessinées ; « Text: 1 page of 2 » puis plus rien ; recherche
    « Mandragore » → trouvé ; pas de « text to read again » sous le PDF. Exporter ce document seul (écran Export, PDF) → le
    PDF exporté est le fichier d'origine (D4).
37. Choisir plusieurs images ou plusieurs PDF d'un coup → tous, dans l'ordre choisi (chaque PDF un bloc). Mêler pages
    scannées et PDF, appui long sur le PDF et glisser avant les pages → il se déplace en un bloc.
38. Onglet Documents → la carte d'un document qui commence par un PDF montre le haut de sa première page, « PDF » et le
    nombre de pages.
39. Depuis l'app Fichiers (ou Photos), partager une image → la feuille de partage montre « Notes document » (et Notes) ;
    « Notes document » → nouveau document avec l'image, la revue s'ouvre.
40. Partager plusieurs images et un PDF ensemble → un document, chaque fichier dans l'ordre ; avec une vidéo en plus →
    « 1 file left out: a document takes images and PDFs ». Partager un PDF à « Notes » (cible note) → une note avec le PDF
    en pièce jointe, comme avant.
41. Caméra ouverte, bouton d'import en bas à gauche → le sélecteur de photos ; une image → la caméra se ferme sur la revue
    de l'image.
42. « + » › « PDF file » › `rapport-60-pages-scanne.pdf` (Download › essai-notes-21, 60 pages sans texte), quitter l'app
    aussitôt (Accueil, puis la balayer des récentes) ; rouvrir plus tard → le PDF est là ; ses pages sont lues peu à peu
    (« Text: N pages of 60 ») ; recherche « Hippocampe42 » → trouvé une fois la page lue.

**Téléphone : export (15) — point 3 de ce fichier, côté téléphone**

43. Ouvrir le document scanné au point 22, icône « partager » en haut → l'écran Export : aperçu de la page 1, « N pages ·
    recognized text included », « ≈ x MB » après un instant, nom = titre, PDF choisi, qualité du réglage.
44. Ligne « Quality » → Low, Balanced, High avec « ≈ taille · usage », la qualité en cours en gras ; en choisir une → la
    ligne et l'aperçu donnent sa taille ; Low < Balanced < High pour des pages de la caméra.
45. « Share » → la feuille de partage ; vers Gmail ou Drive → « <nom>.pdf », qui s'ouvre.
46. « Open with another app » → un lecteur PDF ; le texte reconnu se sélectionne et se cherche (un mot de la page).
47. « Save » → le sélecteur propose « <nom>.pdf » ; enregistrer dans Downloads → l'app Fichiers l'ouvre. Changer le nom puis
    « Save » → le nom proposé suit (« .pdf » ajouté).
48. Format « JPEG images » → « Open with another app » disparaît pour plusieurs pages ; « Share » envoie une image par page
    (« <nom> - 01.jpg »…) ; « Save » demande un dossier et y écrit une image par page. Un document d'une page en JPEG →
    « Open with another app » ouvre l'image.
49. Settings › Documents › « Default export quality » → Low / Balanced / High avec usage et poids d'une page ; High, OK → la
    ligne dit « High », l'écran Export suivant part de High.
50. Retour depuis Export → l'éditeur. Liste Documents, appui long sur un document › « Share » → l'éditeur s'ouvre
    directement sur Export.
51. Sélection d'une note et d'un document › Export › Markdown, choisir un dossier → « <titre>.md » et « <titre>.pdf » côte à
    côte ; refaire → « <titre> (1).md » et « <titre> (1).pdf ». Dans l'éditeur du document, ⋮ › Export › Markdown → un
    dossier est demandé, le PDF à côté ; ⋮ › Export › PDF → le PDF des pages (pas le texte imprimé).
52. « Export essai 15 » › Export › PDF → « A page could not be read: nothing was exported ».
53. Après avoir quitté l'éditeur → plus de dossier `documents` dans le cache des exports :
    `! adb -s $PIXEL7_SERIAL shell run-as com.klaver.notes ls cache/exported`

**Téléphone : langues de la reconnaissance (16)**

54. Settings › Documents › « Text recognition languages » dit « English, French » ; la toucher → « Recognition languages »
    (flèche de retour, pas de loupe), « Text is recognized on the phone, offline… » ; « In the app » : English, French,
    « Included », une coche, ni menu ni bouton.
55. « To download » → par ordre alphabétique, chacune avec sa taille (German ≈ 1.5 MB) et une icône ; rien ne se télécharge
    tant qu'on ne touche rien.
56. Toucher German → barre et « 0.3 MB of 1.5 MB » qui avance, une croix ; à la fin, German dans « Downloaded » (⋮). Retour →
    la ligne dit aussi German.
57. Sanskrit (12 MB) puis la croix pendant la barre → la ligne redevient « 12 MB » et l'icône ; rien dans « Downloaded ».
    Sanskrit puis retour aux réglages pendant le téléchargement → en revenant, Sanskrit est toujours à télécharger.
58. Mode avion, toucher Spanish → sur sa ligne une icône rouge, « Download failed. Check the connection, then try again. »,
    « Try again » ; en bas « Spanish could not be downloaded · Try again ». Quitter le mode avion, « Try again » → Spanish
    se télécharge. (Remettre le Wi-Fi du laptop ensuite.)
59. German téléchargé : « New document » › « Images from the gallery » › `seite-deutsch.jpg` (Download › essai-notes-21),
    « Done » → dans « Recognized text of the pages », « Größere Fußgänger grüßen » avec ä, ö, ü, ß, la langue `deu` ;
    recherche « Straßenbahn » → trouvé.
60. German › ⋮ › Delete → German revient dans « To download » ; la ligne des réglages ne le nomme plus.
61. Thème sombre → l'écran suit (fond, groupes, barre, message en bas lisibles).

**PC : menu, colonne, import (17, 18)** (app d'essai du point C)

62. Menu de gauche → « Documents » entre « Lists » et « Reminders », icône d'une feuille, son compte ; Ctrl+3 depuis les
    notes l'ouvre, la ligne sélectionnée.
63. Colonne « Documents », bouton plein « Import… », recherche « Search your documents » ; cartes : « Contrat
    d'assurance » (haut de la page 1 du PDF, « 4 », « PDF » en rouge, « Reçu par courrier… »), « Bail de l'appartement »
    (« 2 », texte reconnu en gris), et les documents du téléphone. Bascule en liste → une ligne par document, page 1 à
    gauche, « 4 pages », « PDF ». Thème sombre → lisible.
64. Écran Notes, rechercher « garantie » → la carte du bail parmi les notes, l'extrait « Dépôt de garantie » surligné.
65. « Import… » → le sélecteur du bureau, filtré sur images et PDF ; dans `/tmp/notes-essai-21-fichiers/`,
    `photo-en-portrait.jpg`, `page-paysage.jpg` et `essai13-texte.pdf` → un nouveau document, titré comme le premier
    fichier, s'ouvre en lecture ; pages dans l'ordre, la photo à l'endroit, pages du PDF dessinées ; sa carte : la première
    photo à l'endroit, le nombre de pages (le PDF compte toutes ses pages), « PDF ».
66. Ctrl+N sur l'écran Documents → le même sélecteur ; Ctrl+Shift+N → une nouvelle note.
67. Importer `notes.txt`, `abime.pdf` et `page-paysage.jpg` → « 1 file left out… », « 1 file could not be imported » ; le
    document n'a que l'image.
68. Glisser trois fichiers depuis Dolphin au-dessus de la fenêtre, un document ouvert → deux zones en pointillés (« New
    document » sur la colonne, « Add to “…” » sur l'onglet), celle sous le pointeur en couleur ; un badge « 3 files » suit
    le pointeur **sans décalage, à l'échelle 1,15 de l'écran**. Lâcher sur la colonne → un nouveau document s'ouvre ; sur
    l'onglet → « N pages added to “…” », les pages apparaissent ; sortir sans lâcher → les zones disparaissent.
69. Écran Notes, glisser des fichiers sur une note ouverte → pas de zone, ils s'ajoutent en pièces jointes comme avant.

**PC : visionneuse et export (18) — point 3 de ce fichier, côté PC**

70. Carte du bail → un onglet **en lecture**, icône d'une feuille ; les deux pages l'une sous l'autre, à la largeur ; à
    droite le panneau (« 2 pages · Modified … », titre, « + Label », « Text », « Recognized text of the pages » replié).
71. Molette → défilement ; « + » deux fois → les pages grandissent, défilement horizontal ; clic sur la valeur → retour à la
    largeur ; « − » jusqu'à 25 % → le bouton se grise.
72. Survoler le crayon en bas à gauche → il s'étend en « Edit pages » ; Tab jusqu'à lui → pareil, anneau de focus.
73. Déplier « Recognized text of the pages » → « Page 1 », « Page 2 » et leur texte ; sélectionner un mot, Ctrl+C ;
    « Copy » → « Text copied ».
74. Taper un texte dans « Text » du panneau, fermer l'onglet, rouvrir → il est là ; Ctrl+Z annule une frappe.
75. « Edit pages » → un crayon sur l'onglet, bande à gauche, page 1 en grand, entière ; flèche bas → page 2 ; onglets
    « Text of the document » / « Recognized text · page 2 » ; « Done » → retour à la lecture.
76. « Contrat d'assurance » › « Edit pages » → bande groupée « PDF » (pages 1 à 3, étiquette rouge) puis « Scanned »
    (page 4) ; page 2 → son texte reconnu est celui du PDF (« Article 4 Exclusions »).
77. Clic droit sur une page scannée de la bande → « Copy the recognized text », « Save the image… » ; enregistrer → le
    sélecteur propose « Contrat d'assurance - 04.jpg » ; le fichier est l'image de la page.
78. Icône « Open with the default app » (ou Ctrl+Shift+O) sur le bail → Okular ouvre « Bail de l'appartement.pdf »,
    cherchable (« garantie »). Le fichier est dans `$XDG_RUNTIME_DIR/com.klaver.notes/<pid>/`, effacé quand l'app s'arrête.
79. ⋮ › « Export as PDF… » (ou Ctrl+E) → dialogue : nom, Low | Balanced | High (Balanced choisi), « Sharp on screen · ≈ … »
    (d'abord « Measuring the size… ») ; High, « Export… », enregistrer ; refaire en Low → plus petit ; « Exported to “…” ».
    Dans le dialogue, « Open with the default app » → le PDF dans la qualité choisie.
80. ⋮ › « Save the pages as JPEG… » sur le contrat, un dossier → « Contrat d'assurance - 01.jpg » à « - 04.jpg » ; refaire →
    « Contrat d'assurance (1) - 01.jpg »… ; « 4 images saved ».
81. Settings › Documents → « Default export quality » Low | Balanced | High ; High, rouvrir le dialogue → High choisi. Couper
    « Ask for the quality at each export » → Ctrl+E ouvre directement le sélecteur de fichiers.
82. Sélectionner le bail et une note dans la colonne, ⋮ › Export… › MD, un dossier → `Bail de l'appartement.md`,
    `Bail de l'appartement.pdf` et le fichier de la note ; le bail seul en TXT → le PDF à côté du `.txt`.
83. Un document sans page (créé sur le téléphone, toutes ses pages supprimées) → zone en pointillés « No pages »,
    « Import… », pas de crayon.
84. Fenêtre étroite (moins de 900 px) → menu en icônes, l'onglet à la place de la colonne, panneau de 320 ; en édition,
    « Add pages… » et « Done » visibles. Thème sombre → visionneuse, dialogue d'export, bande, panneau lisibles.
85. Ouvrir « Contrat d'assurance » (gros PDF dessiné une page à la fois) : défiler vite → les pages arrivent sans bloquer la
    fenêtre (impression de vitesse à noter).

**PC : retravail des pages (19)**

86. Bail › « Edit pages » → la barre : pivoter à gauche, à droite, recadrer, couleur (baguette), supprimer ; infobulles avec
    les raccourcis.
87. Page 1, « pivoter à droite » → une roue sur la vignette et la page, puis la page tournée ; Ctrl+Shift+← la remet droite.
88. Outil couleur › « B&W » → la page en noir et blanc, le menu coche le mode courant ; « Auto » revient.
89. Clic sur la vignette 2, puis Entrée → « Rework page 2 · original de la photo », photo sur fond sombre (même en thème
    clair), cadre en accent, poignées aux coins et au milieu des bords.
90. « Detect » → le cadre se pose sur la feuille ; « Whole image » → toute la photo.
91. Tirer un coin → la loupe près du pointeur (de l'autre côté près d'un bord), réticule et cadre, disparaît au lâcher ;
    tirer le milieu d'un bord → tout le bord se déplace. Cliquer un coin puis flèches → un pixel (Shift : dix).
92. Gauche / Droite du panneau → la photo et le cadre tournent ; les aperçus de couleur et le résultat suivent.
93. « Gray » (tuile sur l'accent), « Apply » → la page refaite (recadrée, tournée, grise) ; « Cancel » ou Échap avant → rien
    ne change.
94. Clic droit sur une vignette → pivoter, retravailler, copier le texte | placer en premier, enregistrer l'image |
    supprimer ; « placer en premier » → la page en tête, toujours choisie. Glisser une vignette → une ligne en accent montre
    où elle ira ; lâchée, l'ordre change ; Alt+↓ / Alt+↑ aussi.
95. « Contrat d'assurance » : sur une page du PDF, pivoter, recadrer, couleur grisés ; Suppr → « Delete the PDF and its 3
    pages? » ; glisser la page scannée entre deux pages du PDF → elle va après le PDF.
96. Dans le titre ou le texte, Entrée et Suppr écrivent normalement (aucun outil de page ne part). Thème sombre → l'écran de
    retravail lisible, scène sombre.

**Les deux appareils (synchro, OCR, recherche, masquage, sauvegardes)**

97. Écran « Devices » des deux apps → le Pixel 7 et le PC d'essai appairés, « up to date ».
98. Le document scanné au point 22 → il arrive dans la colonne Documents du PC, s'ouvre en lecture avec ses pages ; son texte
    reconnu est dans le panneau ; un mot lu par le téléphone le trouve dans la recherche du PC (**OCR et recherche sur le
    PC, point 2**).
99. Onglet de ce document ouvert sur le PC, ajouter une page sur le téléphone (Scan) → elle apparaît sans fermer l'onglet.
    Texte tapé sur le PC → il arrive sur le téléphone ; un titre changé sur le PC, l'éditeur du téléphone ouvert dessus →
    il s'affiche ; avec un texte en cours de frappe sur le téléphone, les deux sont gardés.
100. **Retravail sur le PC, puis le téléphone (point 4)** : une page scannée sur le téléphone, retravaillée sur le PC
     (recadrage, gris) → sur le téléphone, la page refaite arrive ; « N · text to read again » puis plus rien (relue) ; le
     même essai le téléphone verrouillé → quelques minutes plus tard le texte est relu sans notification ; un mot de la
     page se trouve par la recherche des deux appareils.
101. La page refaite sur le PC est la même sur le téléphone (même image) ; à réglages égaux, une page refaite sur le téléphone
     lui ressemble à l'identique.
102. Le document importé au point 65 → sur le téléphone, ses images « text to read » sont lues en fond ; le PDF importé sur
     le PC est trouvé par son texte sur le téléphone (« Zanzibar »).
103. Export du PDF de ce même document sur les deux appareils et ouverture (points 45–47 et 78–79) → mêmes pages, même
     texte cherchable.
104. **Document masqué sur les deux appareils (point 5)** : masquer « Bail essai 09 » sur le téléphone → plus listé nulle
     part (Documents, recherche) ; seulement dans Hidden notes › Documents, ouvert avec le verrou ; sur le PC, il apparaît
     dans les notes masquées (mot de passe) › Documents, nulle part ailleurs ; Scan dans ce document masqué fonctionne et
     l'app n'apparaît pas dans l'aperçu des récents. Sur le PC : « Carnet de santé de Moka » ouvert en lecture,
     verrouiller → l'onglet se ferme ; sur le téléphone il est dans Hidden notes › Documents. « Import… » dans les notes
     masquées du PC → un document masqué, masqué aussi sur le téléphone. Démasquer → listé de nouveau des deux côtés.
105. Réglages du PC › Settings › Export → le fichier contient `"documentExportQuality": "high"` ; le pousser sur le téléphone
     et l'importer (Settings › Import settings) → la qualité par défaut du téléphone passe à High.
106. **Sauvegarde du téléphone restaurée sur le PC (point 6)** : téléphone, Settings › Backup › « Export backup » vers
     Downloads, puis la copier et l'ouvrir dans une deuxième app PC, sur un dossier neuf et sans réseau (fermer d'abord la
     première) :

     ```bash
     ! adb -s $PIXEL7_SERIAL pull /sdcard/Download/ /tmp/notes-essai-21-sauvegardes/ && ls /tmp/notes-essai-21-sauvegardes/Download/*.zip
     ! export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-21-restauration --trial --no-sync"
     ```

     Settings › Backups › « Restore a backup… » › le `.zip` → les documents du téléphone, avec leurs pages, leurs PDF et
     leur texte (recherche d'un mot lu par le téléphone : trouvé). Fermer cette app.
107. **Sauvegarde du PC restaurée sur le téléphone (point 6)** : relancer l'app du point C ; Settings › Backups › « Back up
     now… » ; sur le téléphone, supprimer pour de bon « Essai13-mixte » (corbeille, puis supprimer définitivement) ; pousser
     la sauvegarde du PC et l'importer (Settings › Backup › « Import backup », « Check for duplicates » coché) :

     ```bash
     ! adb -s $PIXEL7_SERIAL push <sauvegarde du PC>.zip /sdcard/Download/
     ```

     → « Essai13-mixte » revient, entier (3 entrées, PDF dessinés, texte trouvé par la recherche « Zanzibar ») ; aucun autre
     document n'est ajouté en double.
108. **Ancienne version de l'autre app (point 7)** : fait par l'agent (deuxième passage, « D15 »). Il a trouvé et corrigé un
     défaut : l'écran du téléphone ne disait rien face à l'ancienne app PC. Rien à faire ici.

**Après la liste**

```bash
! rm -rf /tmp/notes-essai-21 /tmp/notes-essai-21.log /tmp/notes-essai-21-restauration /tmp/notes-essai-21-fichiers /tmp/notes-essai-21-sauvegardes
```

Fermer l'app PC d'essai d'abord. Le PC d'essai reste dans les appareils du téléphone : l'oublier (« Devices › Forget »),
ou l'agent le fera à la reprise.

Facultatif, après tout le reste (Q2) : les essais de `backup-e2e.sh` qui remettent Notes à neuf sur le Pixel 7. Il les
remet ensuite dans l'état de départ, sans les appairages :

```bash
! cd ~/projects/android-apps/Notes && scripts/backup-e2e.sh --reset-phone
```

Résultats à rendre : le numéro de chaque point qui ne va pas, avec ce qui a été vu.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

### Q2 (non bloquante, **répondue** le 2026-12-06 : l'utilisateur l'a lancé lui-même, vert après P18 de 21c) : `backup-e2e.sh --reset-phone`

Le garde-fou de l'environnement refuse à l'agent `scripts/backup-e2e.sh --reset-phone`, qui fait `pm clear` sur le Pixel 7.
Ces essais ont passé en 07, et le code des sauvegardes n'a pas changé depuis. Proposé : l'utilisateur les lance lui-même à la
fin de sa liste (dernière commande de la liste), ou on s'en passe pour ce chantier.

### Q1 (bloquante, **répondue** le 2026-11-22 : l'utilisateur a lancé `pm clear` lui-même, « Success ») : remettre à neuf Notes sur le Pixel 7 de test

Un test instrumenté qui n'est pas du chantier (`DataSchemaMigrationsTest`) a chiffré la base de Notes sur le Pixel 7 et activé le
verrou biométrique (voir « Notes du sous-agent », « Problème »). Les données du téléphone sont sauvées sur le PC
(`avant-21.zip` : les documents d'essai de 13 et 15). Pour repartir d'un état propre, il faut effacer les données de Notes sur le
**Pixel 7 seulement** :

```bash
! adb -s $PIXEL7_SERIAL shell pm clear com.klaver.notes
```

Puis l'agent restaure `avant-21.zip` par le récepteur de debug et retire les notes laissées par les tests. La commande a été
refusée par le garde-fou de l'environnement. Je ne l'ai pas contournée.

- **A (proposé)** : l'utilisateur lance la commande ci-dessus lui-même (ou autorise l'agent à le faire). À la reprise, l'agent
  restaure, lance les essais automatiques, prépare les données, puis donne la liste. Effet de bord utile : la permission de la
  caméra repart de zéro, comme le veut le point 10 de la liste.
- **B** : l'utilisateur désactive le verrou biométrique dans Notes (Settings, confirmer avec le code du téléphone), ce qui
  déchiffre la base. Il reste alors à remettre `dataSchemaId` et les réglages de sauvegarde, et à supprimer les deux
  « Migration Test Note ». C'est moins sûr que A.

En même temps : rétablir l'accès à l'appareil photo du Pixel 7 (point A de la liste) et laisser le téléphone déverrouillé, sur
le Wi-Fi du laptop. L'app Notes installée sur le PC doit rester fermée.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Ancienne app de D15 : `fe8069fd`** (le commit juste avant 06, format 2), plutôt qu'une version d'avant tout le chantier :
   c'est la dernière app qui ne connaît pas le format 3. Elle a déjà le schéma 4 du PC, donc le passage à la nouvelle app sur le
   même dossier est la vraie mise à jour. Une app d'avant 04 demanderait une migration du schéma en plus, déjà testée à part. À
   changer dans `d15.sh` (`OLD`) et le worktree.
2. **Liste de l'utilisateur rassemblée en une seule** (108 points, dans l'ordre téléphone, PC, puis les deux) :
   - les points devenus faux depuis leur sous-étape sont mis à jour (outils de 09 « Arrive dans une prochaine version », bouton
     d'import de la caméra de 10, « text to read again » de 09, relu tout de suite depuis 12) ;
   - les points « logcat » sont réunis en un seul terminal (point D) ;
   - les libellés sont en anglais, comme le Pixel 7 (`en-FR`) et la session du PC (`en_US`) les affichent ;
   - le point 15.15 (« pages pas encore reçues », difficile à produire à la main) est laissé aux tests
     (`DocumentExportScreenTest`) ;
   - un point est ajouté pour la vitesse du dessin d'un gros PDF (demandé par 18).
