# 19 Documentation

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high` (changé par l'utilisateur le 2026-11-12). Dépend de : 18. Statut : tableau de la spec.

## Objectif

La documentation du dépôt décrit les deux apps et la synchro : site Docusaurus (installation de l'app PC, appairage, synchro, dépannage
dont le pare-feu), `README.md`, `CLAUDE.md` et `AGENTS.md` (arborescence `android/`, `desktop/`, `shared/`, conventions du code partagé,
commandes), politique de confidentialité (Notes utilise désormais le réseau local).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier
3. Ce fichier, puis les notes de tous les sous-agents (choix retenus, commandes, ports, formats)
4. `documentation/` (Docusaurus : `docs/`, `docusaurus.config.*`, `sidebars.*`), `README.md`, `Privacy-Policy.md`,
   `documentation/docs/security-privacy.mdx`

## Contexte utile

- Ports : 47231/tcp (synchro), 5353/udp (mDNS) ; commandes ufw dans la spec.
- Node est disponible via nvm (`~/.nvm`) pour construire le site ; sinon `mise` (règle 5).
- Ne pas recopier le contenu des fichiers de sous-étapes : la doc s'adresse aux utilisateurs et aux contributeurs.

## Tâches

1. Pages Docusaurus : app PC (installation, démarrage automatique), appairage, synchro (comportement attendu, limites : réseau local,
   délai quand Notes est fermée), notes masquées sur PC, dépannage (pare-feu, découverte, appareil oublié).
2. `README.md` : les deux apps, liens vers la doc.
3. `CLAUDE.md` et `AGENTS.md` : arborescence, commandes desktop et `:shared`, règles du code partagé, tests.
4. `Privacy-Policy.md` et `security-privacy.mdx` : réseau local seulement, aucun serveur, chiffrement, données sur le PC.
5. Construire le site pour vérifier qu'il n'y a pas de lien cassé.

## Hors périmètre

Code de l'app.

## Conditions de succès

- Le site Docusaurus se construit sans erreur ni lien cassé.
- `git grep -n 'app/src'` ne renvoie que des textes historiques.
- Chaque commande citée dans `CLAUDE.md` a été lancée au moins une fois avec succès (liste dans les notes).

## Actions de l'utilisateur

Aucune.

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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

### Ce qui a été fait (2026-11-13)

| Fichier | Changement |
| --- | --- |
| `documentation/docs/linux-app/` (nouveau, 7 pages + `_category_.json`, rubrique « 🐧 Linux App », position 4) | `installation.mdx` (prérequis, paquet `.deb` et ce qu'il installe, construire le paquet, premier lancement et KDE Wallet, barre système et fermeture de la fenêtre, démarrage avec la session, emplacement des données, désinstallation) ; `pairing-and-sync.mdx` (prérequis, appairage pas à pas des deux côtés, quand la synchro a lieu, réseau mesuré, ce qui est synchronisé, modifications des deux côtés, oublier un appareil, sécurité) ; `using-the-app.mdx` (fenêtre, éditeur, listes, pièces jointes, réglages, raccourcis) ; `hidden-notes.mdx` (polkit, notes masquées, verrouillage) ; `backups.mdx` (sauvegarde, restauration qui ajoute, import, export) ; `reminders.mdx` (rappels, notifications, politique des deux appareils) ; `troubleshooting.mdx` (pare-feu ufw/firewalld, découverte, appairage, appareil oublié, versions, port pris, synchro lente, polkit, portefeuille, barre système, ffmpeg, HiDPI, journal) |
| `documentation/docs/intro.md`, `faq.md`, `security-privacy.mdx`, `contributing.md`, `features/backups.mdx`, `features/reminders.mdx`, `features/import-other-apps.mdx` | App Linux et synchro mentionnées ; FAQ : Android 16 et plus (pas 7.0), synchro possible ; confidentialité : réseau local, aucun serveur, TLS, données du PC chiffrées, permissions réseau ; contribution : modules et commandes ; import : Android n'a plus d'entrée « importer », passer par l'app PC |
| `Privacy-Policy.md` | Usage du réseau (réseau local seulement, appareils appairés, aucun serveur), stockage sur le PC, date de mise à jour |
| `README.md` | Section « Linux app and synchronisation » (paquet, liens vers la doc), « Android 16 and up » au lieu de Lollipop, modules dans « Contributing » |
| `CLAUDE.md` | Réorganisé : section de tête gardée telle quelle (vérifiée octet par octet) ; « Dépôt » (modules, spec, scripts, téléphones) ; Android ; « App Linux » (commandes, puis « Règles et repères » regroupant les anciens « Divers ») ; sections par domaine sans numéros de sous-étape dans les titres ; nouvelle section « Rappels (desktop) » (il n'y en avait pas) ; « Documentation ». Corrigé : liste complète des fichiers du dossier de données (une seule), codes de sortie regroupés, `Screen.Reminders` / `DesktopFeatures` (plus « réservés »), tri des éléments cochés fixe comme sur Android (plus « à brancher »), sections des réglages (15, 16, 17 ne sont plus « cachées »), chemin du paquet `desktop/build/package/…`, `:shared:allTests --tests` (refusé par Gradle) remplacé par `:shared:jvmTest --tests … :shared:testAndroidHostTest --tests …`, commandes `reminders …` impossibles en `--headless`, `backup periodic` demande un dossier existant |
| `AGENTS.md` | Vue d'ensemble (app Linux, `:shared`, synchro), modules Gradle, outils du PC, interface de l'app Linux (design commun en Compose) ; les lignes ajoutées au fil des sous-étapes regroupées dans une section « Shared Code, Synchronisation & Linux App », précédée des règles du code partagé (où va le code, comportements à changer des deux côtés, format d'échange, tests, essais) ; carte du dépôt avec `shared/`, `desktop/`, `scripts/`, `android/src/debug`, `app-linux-synchro/` ; Do's / Don'ts (test d'abord, `Res.string`, données de l'utilisateur) ; commandes de test `:shared` / `:desktop`. Identifiants hérités de NotallyX inchangés |

La doc Docusaurus est en anglais (comme le reste du site) ; `CLAUDE.md` en français, `AGENTS.md` en anglais, comme avant.

### Vérifications

- **Site** : `npm ci` puis `npm run build` dans `documentation/` (Node 24 de nvm) : `[SUCCESS] Generated static files`, aucun lien
  ni ancre cassés (seul avertissement : option `onBrokenMarkdownLinks` dépréciée, déjà là). `npm ci` réécrit `yarn.lock` : remis par
  `git checkout`. `node_modules/` (298 Mo) et `build/` du site sont ignorés par git ; aucun serveur lancé.
- **`git grep -n 'app/src'`** : seulement une URL du dépôt amont de Notally (`NotallyUtils.kt`) et le texte de ce fichier.
- **Commandes de `CLAUDE.md`** : voir « Commandes lancées » ci-dessous.

### Commandes lancées

JBR d'Android Studio, après les changements de la doc (aucun code touché). Journaux dans le scratchpad de la session (non commités).

- **Passage complet** `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check :desktop:classes :shared:assemble :desktop:launcher assembleDebugAndroidTest
  kspDebugKotlin :desktop:generateArdoise :desktop:checkArdoiseSources --continue` (13 min 27 s) : tout vert sauf **un** test
  sensible au temps, `TransportTest.aChannelCutIsToldToBothEnds` (`:shared` JVM, déjà signalé comme tel par la 18 ; l'app PC
  d'essai tournait en même temps), **vert relancé seul** (`:shared:jvmTest --tests '*TransportTest*'`). Images Android et PC
  vérifiées, `kspDebugKotlin` sans changement de schéma.
- **Commandes filtrées de `CLAUDE.md`, une par une** : toutes vertes — moteur de synchro (`:shared:jvmTest --tests '*engine*'
  :shared:testAndroidHostTest --tests '*engine*'`), `SyncSynchronisationTest`/`SyncHeadlessTest`, `AndroidSyncStoreTest`/
  `SyncManagerTest`/`Migration15Test`, `SchemaTest -Pnotes.schema.record` (aucun fichier changé), `*main*`, `*editor*`,
  `NoteEditsTest`, `*editor.list*`, `*attachments*`, `*backup*`, `DesktopBackupCompatibilityTest`/`ImportDuplicatesTest`,
  `*integration*`/`SingleInstanceTest`, `*reminders*`/`DesktopNotificationsTest`, `SharedReminderTimesTest`,
  `recordRoborazziJvm --tests` (listes, pièces jointes, notes masquées : images identiques), `updateArdoiseSources` (rien changé),
  `ktfmtFormat` (rien changé). Deux filtres ont eu chacun un échec au premier passage puis **verts deux fois de suite** :
  `*lock* *HiddenNotes*` (`HiddenNotesModelTest.theirSearchFindsOnlyThem`, délai dépassé) et `*settings* *MainModelSettingsTest*`
  (`BackupSettingsScreenTest.backUpNowThenRestoreWithItsPassword`, exception d'une coroutine) : tests sensibles au temps, à
  surveiller (20).
- **`./gradlew :shared:allTests --tests '*engine*'`** (ancienne ligne de `CLAUDE.md`) : refusé par Gradle (« Unknown
  command-line option '--tests' ») ; remplacé.
- `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.settings -Pcapture.theme=light -Pcapture.file=…` : capture faite
  (fenêtre sans focus, refermée seule). `./gradlew :desktop:packageDebian` : paquet `desktop/build/package/notes-desktop_7.11.4_amd64.deb`.
- **Lanceur** : `--help` (code 0) ; `--headless --data-dir <scratchpad> --sync-port 0 --no-discovery --sample-data`, puis
  `--control` : `status`, `pairing open|reject|close`, `sync wait 2000` (refus attendu : aucun appareil), `data status`, `data dump`,
  `note create|get|update|delete`, `attachment add IMAGE`, `attachment record-synthetic 1 440`, `attachment probe … 440`
  (ton 0,99), `backup export|restore|folder|import PLAIN_TEXT`, `window status`, `forget` (refus attendu : appareil inconnu),
  `quit` (arrêt propre). `reminders status|close` et `backup periodic|on-save` refusés en `--headless` / sans dossier existant :
  `CLAUDE.md` le dit maintenant. Puis `--background` sur un **bus D-Bus privé** (faux Plasma et faux serveur de notifications de
  `scripts/e2e-desktop/`, `XDG_CONFIG_HOME` d'essai, rien écrit dedans) : `window status` (barre système présente),
  `reminders status|close`, `backup periodic|on-save` (fichiers `NotallyX_Backup_<date>.zip`, `NotallyX_AutoBackup.zip`),
  `window show-unfocused`, `window close`, `quit`.
- `pkaction --action-id com.klaver.notes.unlock` : répond que l'action n'est pas installée (attendu : paquet pas encore installé
  par l'utilisateur).
- **Non relancées ici** (téléphone, fenêtre interactive, ou réservées à l'utilisateur), toutes passées pendant leur sous-étape :
  `installDebug`, `connectedDebugAndroidTest` (16b), commandes `adb` et `SyncDebugReceiver` (18), `scripts/sync-e2e.sh` (18 :
  102/102 par le câble, 84/84 en Wi-Fi), `scripts/backup-e2e.sh` (15), `:desktop:run …` (fenêtre interactive : options vérifiées
  dans `LaunchOptions.kt`), `-Pcapture.devices`, `-Pcapture.note`, `--capture`, `avahi-browse` (05), `recordRoborazziDebug` et
  `recordRoborazziJvm` sans filtre (réécriraient toutes les images), `NOTES_RECORD_FIXTURES=1 …` (réécrit les sauvegardes de
  référence, 15), `sudo install … polkit` (utilisateur seulement).

### Statut

`done`, commit « docs: documentation de l'app Linux et de la synchro (Docusaurus, README, CLAUDE.md, AGENTS.md, confidentialité) »,
non poussé.

### Pour la suite (20)

- `LaunchOptions.USAGE` (texte de `--help`) ne liste pas toutes les commandes `--control` (`window show-unfocused|close`,
  `reminders …`, `backup …`, `attachment record-synthetic|probe`) ; le commentaire de `ControlSocket` est complet. Code de l'app :
  non touché ici.
- `07-synchro-bidirectionnelle.md` cite encore `./gradlew :shared:allTests --tests '*engine*'` (refusé par Gradle) : texte
  historique, laissé ; `CLAUDE.md` a la bonne commande.
- L'en-tête de `scripts/sync-e2e.sh` dit que la fin de « arriere-plan » échoue sur un Wi-Fi mesuré ; d'après la 18, le script la
  note « attendu ». À vérifier si utile.
- `documentation/docusaurus.config.ts` garde les URL du dépôt amont (NotallyX, Crustack) : non changées (pas de dépôt public de ce
  fork connu).

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Doc de l'app Linux en anglais**, dans une rubrique à part (`documentation/docs/linux-app/`, 7 pages), et un court
   paragraphe « On the Linux App » renvoyant vers elle dans les pages d'Android (sauvegardes, rappels, import). Raison : le site
   entier est en anglais ; l'app Linux a ses propres chemins de menus.
2. **Installation** : comme aucun paquet n'est publié, la page donne l'installation d'un `.deb` (`sudo apt install ./…deb`) et la
   construction (`mise install java@jetbrains-…`, `./gradlew :desktop:packageDebian`). Pare-feu : commandes ufw génériques
   (`wlan0` à remplacer), pas l'interface du laptop. Où : `installation.mdx`, `troubleshooting.mdx`.
3. **Import depuis d'autres apps** : `features/import-other-apps.mdx` disait de passer par les réglages d'Android, qui n'ont plus
   cette entrée (15) ; la page renvoie maintenant vers l'app Linux. À revoir si l'entrée revient sur Android.
4. **FAQ** : « Android 7.0 et plus » corrigé en « Android 16 (API 36) et plus » (minSdk de Commons) ; « pas de synchro » remplacé.
5. **Politique de confidentialité** : paragraphes ajoutés (réseau local, stockage sur le PC) et date de mise à jour ; l'adresse de
   contact (celle du projet amont) et les liens amont du site (`docusaurus.config.ts`, README) laissés tels quels.
6. **HiDPI** : la doc dit seulement que la fenêtre peut être un peu floue (limite connue) ; la piste « applications X11 : mise à
   l'échelle par elles-mêmes » de la 16 n'est pas conseillée, l'app ne lisant pas encore `Xft.dpi`.
7. **`CLAUDE.md` réorganisé par domaine** (plus de « Sous-étape NN : » en tête de section ; les fichiers de détail restent cités).
   Rien d'utile retiré : chaque élément de code cité avant l'est encore (vérifié par comparaison des termes entre accents graves).
8. **`npm ci` dans `documentation/`** (dépendances du site, 298 Mo, ignorées par git) laissé en place pour les prochains builds ;
   noté dans « Outils installés sur le laptop ». Pour le retirer : `rm -r documentation/node_modules`.
