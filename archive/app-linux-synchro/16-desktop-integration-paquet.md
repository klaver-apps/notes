# 16 Intégration au bureau et paquet

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 07, 09. Statut : tableau de la spec.

## Objectif

L'app PC s'intègre à KDE Plasma : icône dans la barre système, fenêtre qui se ferme sans arrêter la synchro (l'app continue en fond),
une seule instance, lancement au démarrage de la session (préparé, posé par l'utilisateur), fichier `.desktop` et icône, et un paquet
installable.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Synchro attendue », « Règles communes » (règles 1, 2 et 5)
3. Ce fichier, puis les notes du sous-agent de la [02](02-squelettes-shared-desktop.md) (mode sans fenêtre) et de la
   [07](07-synchro-bidirectionnelle.md)

## Contexte utile

- Plasma 6 sous Wayland : l'icône de la barre système de Compose (AWT `SystemTray`) peut mal fonctionner ; le standard de KDE est
  StatusNotifierItem par D-Bus. À évaluer.
- Règle 2 : rien dans `~/.config/autostart` ni `~/.local/share/applications` sans l'accord de l'utilisateur ; préparer les fichiers et les
  commandes, l'utilisateur les pose.
- Format de paquet à choisir et justifier (AppImage, `.deb`, Flatpak…) ; la construction du paquet ne l'installe pas.
- Une option des réglages pour le démarrage automatique passe par le point d'extension de la 14.

## Tâches

1. Icône dans la barre système (ouvrir, nouvelle note, état de la synchro, quitter).
2. Fermeture de la fenêtre sans arrêt de la synchro ; une seule instance (un second lancement ouvre la fenêtre existante).
3. Fichier `.desktop`, icône de l'app (depuis les ressources du projet ou de Commons, pas une copie modifiée à la main), fichier de
   démarrage automatique.
4. Paquet construit par Gradle.
5. Tests de ce qui est testable ; essai réel de l'icône dans la barre système (puis arrêt de l'app).

## Hors périmètre

Le fonctionnement de la synchro elle-même (07).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert.
- Le paquet se construit ; son contenu est listé dans les notes.
- L'app lancée puis fenêtre fermée : le processus reste et la synchro avec le Pixel 7 fonctionne encore (essai de la 07 rejoué).

## Actions de l'utilisateur

En fin d'étape, donner les commandes pour installer le paquet et poser le démarrage automatique, puis une liste numérotée : redémarrer la
session, constater l'icône dans la barre système, modifier une note sur le Pixel 7, la retrouver sur le PC.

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

L'app PC vit dans la barre système de Plasma, continue en fond (synchro comprise) quand sa fenêtre est fermée, ne tourne qu'une
fois par dossier de données, démarre avec la session si l'utilisateur l'active dans ses réglages, et se construit en paquet Debian.

| Où | Contenu |
| --- | --- |
| `desktop/…/integration/dbus/` | **D-Bus sans bibliothèque** : `DBusWire.kt` (types, signatures, valeurs, messages), `DBusConnection.kt` (appels, signaux, objets exportés dont d'autres programmes appellent les méthodes ; un fil lit, un autre traite), `DBusInterface.kt` (objet avec propriétés et introspection) |
| `desktop/…/integration/tray/` | `StatusNotifierItem` (l'icône : propriétés, `Activate`, enregistrement auprès du `StatusNotifierWatcher`, réenregistrement si le panneau redémarre) et `DBusMenu` (`com.canonical.dbusmenu` : le menu que Plasma dessine) |
| `desktop/…/integration/DesktopTray.kt` | Le menu de Notes : « Ouvrir Notes », « Nouvelle note », une ligne d'état par appareil appairé (même texte que l'écran « Appareils », `deviceStatusParts`), « Quitter Notes » ; infobulle = l'état ; textes dans la langue de l'app |
| `desktop/…/integration/AppWindows.kt` | Les demandes à la fenêtre (montrer, nouvelle note, fermer, quitter), prises une à une par la fenêtre ouverte ou par la boucle de `Main.kt` qui la rouvre |
| `desktop/…/integration/Autostart.kt` | Démarrage avec la session : copie de l'entrée du paquet dans `$XDG_CONFIG_HOME/autostart/com.klaver.notes.desktop` |
| `desktop/…/integration/AppIcon.kt` | L'icône (SVG généré) dessinée par Skia : icônes de la fenêtre (16 à 256 px), de la barre système (16 à 64 px) |
| `desktop/src/ardoiseGenerator/…/AppIconGenerator.kt` | L'icône de lancement ronde d'Android (`mipmap-anydpi/ic_launcher_round.xml` : fond `#7184D0`, premier plan vectoriel avec dégradé) en SVG, disque des 72 dp visibles ; générée avec le design commun (`composeResources/files/com.klaver.notes.svg`) |
| `desktop/…/Main.kt` | Boucle de vie de l'app (`runDesktop`) : une fenêtre par `application {}`, rouverte à la demande ; passage de la main au second lancement (`handOver`) ; canal de commandes démarré même sans synchro ; verrou (13) gardé d'une fenêtre à l'autre ; classe X11 `com.klaver.notes` ; Ctrl+Q ; attente du portefeuille au démarrage avec la session |
| `desktop/…/settings/DesktopIntegrationSettingsSection.kt` | Section « Bureau » : « Continuer après la fermeture de la fenêtre » (`desktopRunInBackground`, par défaut oui), « Lancer avec la session » |
| `desktop/…/sync/ControlSocket.kt` | Marche sans synchro ; commandes `window show / new-note / show-unfocused / close / status`, `quit` |
| `desktop/…/LaunchOptions.kt` | `--background` (barre système, sans fenêtre), `--new-note` |
| `desktop/build.gradle.kts` | `packageDesktopEntries`, `packageInput`, `packageRuntime` (jlink), `packageAppFolder` (jpackage `app-image`), `packageDebian` ; `--add-opens` pour `run`, `captureWindow`, `launcher` ; `XDG_CONFIG_HOME` des tests |
| `scripts/sync-e2e.sh` | Option `--window` : l'app PC lancée avec sa barre système, fenêtre ouverte (sans prendre le clavier) puis fermée, avant les essais |
| `android/src/main/res/values{,-fr}/strings.xml` | 12 chaînes `desktop_*` (bloc « Bureau de l'app PC »), dont `desktop_app_comment`, reprise par l'entrée de bureau du paquet |

### Barre système : StatusNotifierItem plutôt que l'AWT `SystemTray`

Évalué sur le laptop (Plasma 6.3.6, Wayland) : le `Tray` de Compose passe par l'AWT `SystemTray`, c'est-à-dire par l'ancien
protocole XEmbed de X11, que Plasma ne montre que par son mandataire `xembedsniproxy` (icône bitmap, menu AWT hors du style du
bureau, mal placé sous Wayland). Le standard de KDE (et de GNOME avec AppIndicator, de Xfce, LXQt…) est `StatusNotifierItem` sur
D-Bus : Plasma dessine lui-même l'icône et le menu, à son échelle, sans que la boîte à outils de l'app intervienne. Il marche aussi
sans fenêtre, donc sans connexion à l'affichage (démarrage avec la session). Coût : une petite couche D-Bus capable d'exporter des
objets (la 06 n'en avait qu'une pour appeler le portefeuille, laissée telle quelle).

### Fenêtre, fond, instance unique

- **Fermer la fenêtre** : l'app reste en fond si l'icône est affichée (un hôte de barre système l'a reçue) et si le réglage est
  actif ; sinon elle s'arrête comme avant (sans barre système, plus rien ne permettrait de la rouvrir ou de la quitter). La fenêtre
  est détruite (pas cachée) : la mémoire de Compose et de Skia est rendue ; elle est recréée à la demande, sur la vue d'ensemble.
  Le dernier enregistrement de l'éditeur se fait à la fermeture, comme avant.
- **Verrou (13)** : créé dans `main()`, gardé d'une fenêtre à l'autre. Fenêtre fermée = réduite (`lock.onWindowMinimized(true)` :
  notes masquées reverrouillées, app verrouillée tout de suite avec « dès que la fenêtre est quittée ») ; à la réouverture,
  `onWindowMinimized(false)` passe d'abord, donc l'app est verrouillée avant d'afficher quoi que ce soit si son délai est passé.
- **Second lancement** (menu des applications, `notes-desktop`) : il envoie `window show` (ou `window new-note`) à l'app déjà
  lancée par `control.sock`, qui montre sa fenêtre, puis s'arrête (code 0). Avec `--background` : rien (code 0). Face à une app
  sans fenêtre (`--headless`) : code 4 et message. Le canal de commandes démarre maintenant même avec `--no-sync`.
- **Quitter** : « Quitter Notes » (barre système), Ctrl+Q dans la fenêtre, `--control quit`, ou SIGTERM.
- **Synchro** : rien n'a changé dans la synchro (07) ; elle tourne avec ou sans fenêtre, comme en mode sans fenêtre.

### Paquet : `.deb`

Choix : **paquet Debian** construit par Gradle (`./gradlew :desktop:packageDebian`). Le laptop est sous Debian 13 ; seul un paquet
système peut installer l'action polkit dans `/usr/share/polkit-1/actions` (13), déclarer `ffmpeg` (12) et un agent polkit en
dépendances, et poser l'entrée du menu et l'icône aux endroits du système. *Écartés* : AppImage (ni polkit, ni dépendances, pas
d'entrée de menu sans outil en plus), Flatpak (bac à sable : `pkcheck`, le portefeuille, le mDNS et `ffmpeg` demanderaient des
dérogations ou des extensions), `packageDeb` de Compose (jpackage met tout dans `/opt`, sans moyen propre d'y ajouter l'action polkit).

Construction : `jlink` fait une JVM réduite aux modules dont l'app se sert (`java.base`, `java.desktop`, `java.logging`, `java.sql`,
`jdk.unsupported`, `jdk.crypto.ec`, `jdk.localedata` limité aux langues de Notes ; liste vérifiée par `:desktop:suggestRuntimeModules`),
`jpackage --type app-image` le lanceur natif (le processus s'appelle `notes-desktop`), puis `dpkg-deb --root-owner-group` le
paquet ; `desktop-file-validate` vérifie les deux entrées de bureau. **Le JDK du paquet** doit avoir `jlink`, ses `jmods` et
`jpackage`, ce que le JBR d'Android Studio n'a pas : JBR 21 installé par `mise` (même famille que le JBR de développement), trouvé
tout seul, ou `-Pnotes.packageJdk=<dossier>` / `NOTES_PACKAGE_JDK`. Le reste de la compilation garde le JBR d'Android Studio.

**Contenu du paquet** (`notes-desktop_7.11.4_amd64.deb`, version de `app.versionName`, 62 Mo, 147 Mo installé) :

| Chemin | Contenu |
| --- | --- |
| `/usr/bin/notes-desktop` | lien relatif vers le lanceur |
| `/usr/lib/notes-desktop/bin/notes-desktop` | lanceur natif (jpackage) |
| `/usr/lib/notes-desktop/lib/runtime/` | JVM réduite (JBR 21.0.11, ~104 Mo) |
| `/usr/lib/notes-desktop/lib/app/*.jar` | l'app (`desktop.jar`, `shared-jvm.jar`) et ses bibliothèques (Compose, Skia pour Linux x86-64 seulement, Kotlin…), `notes-desktop.cfg` (classpath, options de la JVM) |
| `/usr/lib/notes-desktop/lib/app/sqlite-jdbc-3.53.4.0.jar` | le pilote SQLite **sans ses bibliothèques natives** (16 Mo → 270 Ko) |
| `/usr/lib/notes-desktop/lib/app/native/libsqlitejdbc.so` | sa bibliothèque native Linux x86-64, chargée de là (`org.sqlite.lib.path`) : **plus rien d'extrait dans `/tmp`** à chaque lancement (06) |
| `/usr/lib/notes-desktop/lib/app/com.klaver.notes-autostart.desktop` | l'entrée de démarrage avec la session (`notes-desktop --background`, `X-KDE-autostart-phase=2`), copiée par le réglage |
| `/usr/share/applications/com.klaver.notes.desktop` | entrée du menu (nom, commentaire traduit depuis Notes, catégories Office/Utility, action « Nouvelle note », `StartupWMClass=com.klaver.notes`) |
| `/usr/share/icons/hicolor/scalable/apps/com.klaver.notes.svg` | l'icône |
| `/usr/share/polkit-1/actions/com.klaver.notes.policy` | l'action polkit des notes masquées et du verrouillage (13) |
| `/usr/share/doc/notes-desktop/copyright` | licence (GPL v3) |

Dépendances : `ffmpeg, polkitd, libc6, libgcc-s1, libstdc++6, zlib1g, libx11-6, libxext6, libxi6, libxrender1, libxtst6, libfreetype6,
libfontconfig1, libgl1, libasound2t64 | libasound2` (bibliothèques relevées par `ldd` sur la JVM et Skia) ; recommandés : `kdialog |
zenity` (dialogues de fichiers, 12), `polkit-1-auth-agent` (dialogue du mot de passe, 13).

### Démarrage avec la session et portefeuille (06)

L'entrée de démarrage lance `notes-desktop --background` : l'app démarre sans fenêtre, ouvre ses données, sa synchro et son icône.
Avant, si le portefeuille du bureau ne répondait pas encore, l'app attendait 2 min puis s'arrêtait (code 5). Avec `--background`,
elle réessaie toutes les 20 s pendant 15 min (`WALLET_WAIT_NANOS`), **sauf si l'utilisateur a refusé d'ouvrir le portefeuille**
(nouvelle `WalletRefusedException` dans `SecretStores.kt` : elle ne redemande pas en boucle) ; une clé perdue reste un arrêt immédiat
(code 5, rien de supprimé).

### Essais réels (laptop, Plasma 6.3.6 Wayland)

- **Icône dans la vraie barre système** (lanceur de développement, dossier de données et `XDG_CONFIG_HOME` d'essai, `--background`) :
  enregistrée auprès du `StatusNotifierWatcher` de Plasma (`IsStatusNotifierHostRegistered` vrai, l'item listé dans
  `RegisteredStatusNotifierItems`) ; propriétés, icônes (ARGB #7184D0) et menu relus par `gdbus`/`busctl` sur l'objet de l'app ;
  fenêtre ouverte (`window show-unfocused`) puis fermée deux fois : processus toujours là, `{"window":false,"tray":true}` ; clic
  sur « Quitter Notes » envoyé comme Plasma (`com.canonical.dbusmenu.Event 3 clicked`) : arrêt propre, code 0. L'aspect de l'icône
  et du menu dans le panneau n'a pas été regardé (pas de capture d'écran) : point de la liste de l'utilisateur.
- **Paquet** : construit, son app lancée depuis `build/package/app-image` (sans installer) avec un dossier d'essai : base chiffrée
  ouverte avec `libsqlitejdbc.so` du paquet (rien d'extrait dans `/tmp`), TLS de la synchro, commandes ; arrêt par `--control quit`.
- **Synchro fenêtre fermée avec le Pixel 7** (par le câble, port 47300) : app lancée avec sa barre système, fenêtre ouverte puis
  fermée, processus resté ; appairage, note créée sur le PC reçue par le téléphone (3 s), note créée sur le téléphone reçue par le
  PC, par la tâche de synchro de WorkManager (`phone job`). `scripts/sync-e2e.sh --usb --window` n'a pas pu dérouler ses scénarios :
  **le Pixel 7 a maintenant un code de verrouillage** (`locksettings verify` : « User has a lock credential »), le script ne peut plus
  mettre Notes au premier plan ; l'essai a été rejoué à la main par les commandes de `SyncDebugReceiver`, qui marchent écran
  verrouillé. Fin : téléphone désappairé, `adb reverse` retiré, dossiers d'essai supprimés.

### Tests

| Classe | Ce qui est vérifié |
| --- | --- |
| `integration/dbus/DBusWireTest` (6) | Signatures, valeurs simples et conteneurs écrits puis relus (dont l'arbre du menu, les icônes `a(iiay)`), valeurs refusées, messages |
| `integration/dbus/DBusConnectionTest` (6) | Sur un `dbus-daemon` de test : appels par nom connu et unique, propriétés, introspection, erreurs (méthode, arguments, objet), signaux filtrés, appel au bus depuis un traitement, connexion fermée |
| `integration/tray/StatusNotifierItemTest` (5) | Faux watcher et faux hôte : enregistrement, propriétés et icônes lues, `Activate`, menu lu (séparateurs, entrées d'information, `_` doublé) et cliqué, sans panneau, panneau redémarré → réenregistré |
| `integration/DesktopTrayTest` (5) | Menu en français (aucun appareil, état de chaque appareil, synchro coupée) ; de bout en bout sur le bus de test : clic sur l'icône → `SHOW`, appareil appairé → menu mis à jour, « Nouvelle note », « Quitter » ; sans bus de session |
| `integration/AutostartTest` (4), `AppIconTest` (2), `AppWindowsTest` (2) | Entrée copiée puis retirée, `Hidden=true`, app non installée, `XDG_CONFIG_HOME` ; couleurs et transparence de l'icône aux tailles de la fenêtre et de la barre ; ordre des demandes |
| `ardoise/AppIconGeneratorTest` (3) | SVG depuis les vraies ressources d'Android, changement de la couleur de fond suivi, dégradé non géré → échec |
| `SingleInstanceTest` (1) | Processus réels : second lancement `--background` → code 0, avec fenêtre face à une app sans fenêtre → code 4, `window status`, `quit` |
| `settings/DesktopIntegrationSettingsTest` (3) | Souris : « Continuer… » (réglage, exporté, désactivé sans barre système), « Lancer avec la session » (fichier écrit puis retiré dans un dossier de test), app non installée |
| `LaunchOptionsTest` (+1), `SettingsScreenTest` (section « Bureau ») | `--background`, `--new-note` et leurs incompatibilités |

Images réenregistrées (section « Bureau » ajoutée à l'écran des réglages) : `Settings_light`, `Settings_dark`,
`Settings_language_light`, `Lock_settings_light`, `Lock_settings_dark`.

### Limites, écarts, ce que la suite doit savoir

- **HiDPI (02)** : rien changé. L'app tourne par XWayland à l'échelle 1 et KWin l'agrandit (×1,15 sur l'écran externe) : rendu
  un peu flou. L'icône de la barre système et le menu sont dessinés par Plasma, donc nets. Voir « Choix à vérifier ».
- **Focus** : la fenêtre rouverte par un clic sur l'icône prend le focus (fenêtre neuve) ; une fenêtre déjà ouverte derrière
  d'autres est ramenée par `toFront()`, que KWin peut transformer en simple demande d'attention (prévention du vol de focus pour
  les fenêtres X11). Le jeton d'activation de Wayland que Plasma donne (`ProvideXdgActivationToken`) ne sert pas à une fenêtre X11.
- **Rouvrir la fenêtre** la remet sur la vue d'ensemble (l'éditeur ouvert a enregistré sa note en se fermant).
- **Sans hôte de barre système** (autre bureau, panneau absent) : fermer la fenêtre quitte l'app, le réglage le dit.
- **Le Pixel 7 a un code de verrouillage** : `scripts/sync-e2e.sh` (et la 18) ne peuvent plus mettre Notes au premier plan sans lui
  (voir « Questions pour l'utilisateur »).
- **17 (rappels)** : l'app tourne en fond avec la session : les rappels du PC peuvent s'afficher par les notifications du bureau
  (`org.freedesktop.Notifications`, par `integration/dbus`), sans fenêtre ; `AppRequest` peut recevoir « ouvrir la note ».
- **18 (bout en bout)** : `scripts/sync-e2e.sh --usb --window` ; `--control "window …"` et `quit` pour piloter la fenêtre.
- **19 (documentation)** : installation du paquet et démarrage avec la session à documenter pour l'utilisateur (commandes
  ci-dessous).
- Le `SessionBus` de la 06 (portefeuille) et la nouvelle couche `integration/dbus` font la même chose côté appel : à réunir un jour
  (non fait ici pour ne pas toucher au code du portefeuille, testé avec son faux bus).

### Outil installé

JBR 21 SDK (`java@jetbrains-21.0.11-b1163.125`) par `mise install`, sans `mise use` (aucun fichier de configuration de `mise`
modifié, rien d'activé dans le dépôt) : `~/.local/share/mise/installs/java/jetbrains-21.0.11-b1163.125`. Noté dans « Outils installés
sur le laptop » de la spec.

### Actions de l'utilisateur

**Installer le paquet** (depuis le dépôt ; `apt` installe aussi les dépendances ; remplace l'action polkit posée à la main pendant
la 13, s'il y en a une) :

```bash
cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr
./gradlew :desktop:packageDebian
sudo apt install ./desktop/build/package/notes-desktop_7.11.4_amd64.deb
```

**Démarrage avec la session** : dans Notes, ⋮ › Paramètres › Bureau › « Lancer avec la session » ; ou, en ligne de commande :

```bash
mkdir -p ~/.config/autostart
cp /usr/lib/notes-desktop/lib/app/com.klaver.notes-autostart.desktop ~/.config/autostart/com.klaver.notes.desktop
```

Pour tout retirer plus tard : `rm ~/.config/autostart/com.klaver.notes.desktop` puis `sudo apt remove notes-desktop` (les notes du
PC restent dans `~/.local/share/com.klaver.notes`).

Puis, à vérifier (l'app installée utilise les vraies données de l'utilisateur, `~/.local/share/com.klaver.notes` ; le Pixel 7 et le laptop sur le même Wi-Fi) :

1. Lancer « Notes » depuis le menu des applications → la fenêtre s'ouvre ; l'icône ronde bleue de Notes est dans la barre des
   tâches et dans la barre système (zone de notification ; peut-être dans les icônes masquées, flèche ^). Si KDE Wallet demande
   son mot de passe ou s'il peut être utilisé par « Notes » : accepter.
2. Dans Notes, ⋮ › Paramètres › Bureau : « Continuer après la fermeture de la fenêtre » est actif ; activer « Lancer avec la
   session » → l'interrupteur reste actif.
3. Dans Paramètres › Synchronisation › Appareils, appairer le Pixel 7 (sur le téléphone : Notes › ⋮ › Settings › Devices ›
   « laptop » › Pair, même code des deux côtés, « Pair » sur le PC) → « Pixel 7 — Connected · Up to date » en moins de 10 s.
4. Fermer la fenêtre (croix) → la fenêtre disparaît, l'icône reste dans la barre système.
5. Clic droit sur l'icône → menu de Plasma : « Ouvrir Notes », « Nouvelle note », une ligne grisée « Pixel 7 — … », « Quitter
   Notes ». Clic gauche sur l'icône → la fenêtre revient.
6. Refermer la fenêtre. **Redémarrer la session** (se déconnecter, se reconnecter) → sans rien lancer, l'icône de Notes est dans la
   barre système, sans fenêtre ouverte.
7. Sur le Pixel 7, ouvrir une note, la modifier (ajouter une ligne), revenir à la liste → sur le PC, clic sur l'icône de Notes :
   la carte de la note montre la nouvelle ligne (en 2 s environ si Notes était ouverte sur le téléphone ; sinon à la prochaine
   synchro du téléphone, 15 min au plus en Wi-Fi).
8. Lancer « Notes » une seconde fois depuis le menu alors qu'elle tourne → la fenêtre existante revient (pas de seconde app).
9. Netteté : la fenêtre est-elle floue sur l'écran externe (×1,15) ? (Voir « Choix à vérifier », point HiDPI.)
10. Dire ce qui s'est passé à chaque point, ou seulement « tout est bon ».

### Vérifications

- `./gradlew ktfmtCheck :desktop:verifyRoborazziJvm :desktop:check :shared:allTests assembleDebug testDebugUnitTest
  verifyRoborazziDebug --continue` : `:desktop` **597 tests** (559 avant, +38), un seul échec, `MainModelTest >
  theTypeOfANewNoteFollowsTheTab` (code non touché ici), vert relancé seul (19/19) ; images du PC à jour ; `:shared` vert ; Android
  **754 tests, 0 échec**, `verifyRoborazziDebug` vert, `assembleDebug` vert ; `ktfmtCheck` vert ; `checkArdoiseSources` vert.
- `./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.settings` : capture faite (950×650), l'app s'arrête seule.
- `./gradlew :desktop:packageDebian` : paquet construit (62 Mo), entrées de bureau validées par `desktop-file-validate`.

### Statut

`done`, commit « feat: intégration au bureau de l'app desktop (barre système, fond, instance unique, démarrage avec la session,
paquet Debian) », non poussé. Restent les actions de l'utilisateur ci-dessus (installation, vérification).

## Questions pour l'utilisateur

Aucune question bloquante.

- (Non bloquant, pour la 18) **Le Pixel 7 de test a maintenant un code de verrouillage d'écran** : `scripts/sync-e2e.sh` ne peut
  plus mettre Notes au premier plan et s'arrête au démarrage. Le retirer (Settings › Security › Screen lock › None/Swipe), ou donner
  le code aux agents ?

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Barre système par `StatusNotifierItem` (D-Bus), pas l'AWT `SystemTray` de Compose** : rendu et menu natifs de Plasma, marche
   sans fenêtre. Prix : une couche D-Bus écrite dans l'app (`integration/dbus` et `integration/tray`, environ 1 500 lignes,
   testées). Où : `integration/tray`.
2. **Fermer la fenêtre laisse l'app en fond par défaut** (réglage « Continuer après la fermeture de la fenêtre », clé
   `desktopRunInBackground`) ; sans barre système affichée, fermer quitte. Quitter : menu de l'icône, Ctrl+Q.
3. **Clic gauche sur l'icône : montre la fenêtre** (ne la cache pas si elle est déjà devant) ; le menu reprend les quatre actions
   demandées, l'état de chaque appareil en lignes grisées, l'infobulle aussi. Où : `DesktopTray`.
4. **La fenêtre fermée est détruite** et recréée sur la vue d'ensemble (mémoire rendue pour une app qui reste lancée des jours).
5. **Démarrage avec la session : réglage de l'app** (copie de l'entrée du paquet dans `~/.config/autostart`), désactivé tant que l'app
   n'est pas installée par le paquet ; l'app démarre dans la barre système sans fenêtre (`--background`). Pas d'entrée dans
   `/etc/xdg/autostart` (elle s'imposerait à tous les utilisateurs).
6. **Attente du portefeuille au démarrage avec la session** : 15 min, un essai toutes les 20 s, sauf refus de l'utilisateur.
7. **Paquet `.deb`** (pas AppImage ni Flatpak), JVM JBR 21 réduite par jlink et embarquée (pas de dépendance à un Java du système),
   installée dans `/usr/lib/notes-desktop`, nom du paquet `notes-desktop`, version = `app.versionName` d'Android (7.11.4),
   mainteneur `Notes <notes@localhost>`, section `utils`. JVM non compressée (paquet 62 Mo au lieu de 65, démarrage plus rapide ;
   147 Mo installés).
8. **`ffmpeg` et `polkitd` en dépendances** (pas seulement recommandés), `kdialog | zenity` et un agent polkit recommandés.
9. **Icône** : le disque de l'icône de lancement ronde d'Android (comme sur le Pixel), en SVG généré ; même icône dans la barre
   système (pas d'icône monochrome).
10. **Classe X11 des fenêtres `com.klaver.notes`** (option `--add-opens` de la JVM, réflexion sur AWT) pour que Plasma relie la
    fenêtre à l'entrée du menu.
11. **HiDPI non traité** : l'app reste à l'échelle 1, agrandie par KWin (légèrement floue à ×1,15). Piste si c'est gênant : réglage
    KDE « Applications X11 : mise à l'échelle par elles-mêmes », puis faire lire `Xft.dpi` par l'app (à essayer ensemble).
12. Commandes d'essai ajoutées : `window show-unfocused` (fenêtre ouverte sans prendre le clavier) et `window close`, et l'option
    `--window` de `scripts/sync-e2e.sh`.
