# Bureau et paquet (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/integration/`. L'app vit dans la **barre système** (icône `StatusNotifierItem`
par D-Bus, menu `com.canonical.dbusmenu` : ouvrir, nouvelle note, état de la synchro par appareil, quitter) ; **fermer la fenêtre
la laisse en fond** (synchro, sauvegardes et rappels compris) tant que l'icône est affichée et que le réglage « Continuer après la
fermeture de la fenêtre » est actif ; **une seule app par dossier de données** (un second lancement montre la fenêtre de la première
par `control.sock`, puis s'arrête). Ctrl+Q ou « Quitter Notes » arrêtent tout.

```bash
# Démarrer dans la barre système, sans fenêtre (ce que fait le démarrage avec la session) ; dossier et config d'essai
XDG_CONFIG_HOME=/tmp/notes-config desktop/build/launcher/notes-desktop --background --data-dir /tmp/notes-essai --trial --sync-port 0 --no-discovery
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "window status"          # {"window":…,"tray":…}
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "window show-unfocused"  # essais : sans prendre le clavier
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "window close"           # comme le bouton de fermeture
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control quit                     # comme « Quitter Notes »
# Synchro de bout en bout avec l'app restée en fond, fenêtre fermée
scripts/sync-e2e.sh --usb --window
# Tests : D-Bus (bus privé dbus-daemon, jamais celui de la session), icône et menu, réglages, instance unique
./gradlew :desktop:test --tests '*integration*' --tests '*SingleInstanceTest*' --tests '*DesktopIntegrationSettingsTest*'
# Paquet Debian (construit, jamais installé par un agent) : desktop/build/package/notes-desktop_<version>_amd64.deb
./gradlew :desktop:packageDebian
```

- **Icône sur le bureau de l'utilisateur** : une app lancée avec fenêtre ou `--background` publie son icône sur le bus D-Bus de la
  session ; les essais automatiques passent par `--headless` ou par un bus privé (`dbus-daemon`, comme
  `scripts/sync-e2e.sh --window`).
- **D-Bus** : `integration/dbus/` (format, connexion qui appelle et exporte des objets, sans bibliothèque) ; le `SessionBus` de
  `data/` (portefeuille) reste à part. Les tests lancent leur propre `dbus-daemon` (`TestBus`, sans les dossiers de services du
  système) : jamais d'icône de test sur le bureau.
- **Fenêtre** : `Main.kt` (`runDesktop`) ouvre une fenêtre par `application {}` et la rouvre à chaque demande (`AppWindows`,
  `AppRequest` : barre système, second lancement, `--new-note`, clic sur la notification d'un rappel) ; la note neuve ou celle du rappel s'ouvre dans un onglet directement (`MainModel.newNoteFromOutside`, `openReminderNote`), sans revenir en arrière dans les écrans ; la taille, la position et l'état agrandi de la
  fenêtre fermée sont gardés en mémoire (`WindowGeometry`) et reprises par la suivante (sous Wayland natif, le compositeur place la
  fenêtre : taille et état agrandi seulement) ; une fenêtre rouverte agrandie est créée à la taille de la dernière fenêtre
  agrandie (KWin la montre à la taille demandée avant de l'agrandir : partie blanche), et reprend sa taille normale au premier
  rétablissement ; une fenêtre agrandie est rendue transparente juste avant
  sa fermeture (`X11Close`, `_NET_WM_WINDOW_OPACITY`) : AWT la retire avant de la détruire et KWin lui rend alors sa taille normale
  pendant l'animation de fermeture, ce qui clignotait ; le fond de la fenêtre et de sa fenêtre X (`X11Background`, jamais sur le canevas de Skia :
  fenêtre noire) suit le thème (`LocalWindowBackground`) : ce que Compose n'a pas encore dessiné (premier affichage, fenêtre étirée) n'est plus blanc ; le verrou est gardé d'une
  fenêtre à l'autre, une fenêtre fermée compte comme réduite (`lock.onWindowMinimized(true)`). Classe X11 des fenêtres
  `com.klaver.notes` (`--add-opens java.desktop/sun.awt.X11`, dans `run`, `launcher`, `captureWindow` et le paquet) : la barre des
  tâches de Plasma la relie à l'entrée du menu.
- **Réglages** : section « Bureau » (`settings/DesktopIntegrationSettingsSection.kt`) : `desktopRunInBackground` (exporté avec les
  autres), « Lancer avec la session » (copie de l'entrée du paquet dans `$XDG_CONFIG_HOME/autostart`, seulement pour l'app installée
  ; `:desktop:test` fixe `XDG_CONFIG_HOME` sur `desktop/build/tmp/test-config`). **Jamais rien dans `~/.config/autostart` ou
  `~/.local/share/applications` pendant les essais** : `XDG_CONFIG_HOME` d'essai.
- **Icône** : `desktop/src/main/resources/com.klaver.notes.png` (512 px, même dessin que l'icône de lancement d'Android, dont les
  calques sont des PNG dans `mipmap-*/`) ; dessinée par Skia pour la fenêtre et la barre système (`AppIcon`), installée par le
  paquet dans `hicolor/512x512/apps`. À remplacer à la main si l'icône d'Android change.
- **Paquet** : `.deb` (dépend de `ffmpeg`, `polkitd` ; recommande `kdialog | zenity`, un agent polkit) : `/usr/lib/notes-desktop`
  (lanceur natif de jpackage, JVM réduite par jlink, jars, `libsqlitejdbc.so` et `libopencv_java490.so` hors de leurs jars, dans
  `lib/app/native/`, chargées par `-Dorg.sqlite.lib.path` et `-Dnotes.opencv.library`, jamais extraites dans `/tmp` ; OpenCV :
  page [documents-scan](documents-scan.md)), `/usr/bin/notes-desktop`, entrée
  `com.klaver.notes.desktop`, icône, action polkit, entrée de démarrage avec la session. Version = `app.versionName` d'Android. Il
  faut un JDK avec jlink, ses jmods et jpackage (pas le JBR d'Android Studio) : le JBR 21 de `mise`
  (`mise install java@jetbrains-21.0.11-b1163.125`, trouvé seul), ou `-Pnotes.packageJdk=<dossier>` / `NOTES_PACKAGE_JDK`.
- **Démarrage avec la session** (`--background`) : si le portefeuille du bureau ne répond pas encore, l'app réessaie pendant 15 min
  (sauf refus de l'utilisateur) au lieu de s'arrêter avec le code 5.
- Détails (choix, contenu du paquet, limites) : `archive/app-linux-synchro/16-desktop-integration-paquet.md` ; Plasma figé pendant un
  essai (défaut de Plasma, témoin `busctl --user call org.kde.plasmashell /PlasmaShell org.freedesktop.DBus.Peer Ping`) :
  `archive/app-linux-synchro/17b-enquete-plasma-barre-systeme.md`.
