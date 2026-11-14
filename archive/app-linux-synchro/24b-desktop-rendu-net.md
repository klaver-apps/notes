# 24b App desktop : rendu flou (mise à l'échelle)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (demande de l'utilisateur).
> Modèle : `opus` / `high` (choix de l'utilisateur). Dépend de : 16. Statut : tableau de la spec. La 25 attend sa fin.

## Objectif

L'utilisateur trouve l'app desktop **floue**, comme trop lissée. Ce défaut est connu depuis la [02](02-squelettes-shared-desktop.md)
et laissé ouvert par la [16](16-desktop-integration-paquet.md), choix « HiDPI non traité ». La fenêtre passe par XWayland
(AWT X11) à l'échelle 1.0. L'écran actif est le moniteur externe à l'échelle **1.15** sous KDE Plasma 6 Wayland, avec
`XwaylandClientsScale=false` : KWin agrandit lui-même l'image de la fenêtre, d'où le flou. L'icône et le menu de la barre système
sont nets, parce qu'ils sont dessinés par Plasma.

But : un rendu **net** à l'échelle réelle de l'écran (1.15, et aussi 1, 1.25, 1.5, 2), texte et icônes compris, sans casser le reste
(captures, tests hors écran, barre système, paquet).

## À lire avant de commencer

1. `CLAUDE.md` (sections desktop, bureau et paquet), `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents » (surtout 1, 3 et 6), « Reprise de l'orchestration »
3. Ce fichier, puis les « Notes du sous-agent » de [02](02-squelettes-shared-desktop.md) et [16](16-desktop-integration-paquet.md)
   (HiDPI, JBR, jpackage, lanceur)

## Pistes

À évaluer et à mesurer, sans les prendre pour acquises :

- **Wayland natif** : le JBR propose une boîte à outils Wayland native (WLToolkit, `-Dawt.toolkit.name=WLToolkit`), qui donne
  l'échelle fractionnaire réelle. Vérifier sa maturité avec Compose et Skiko : rendu, saisie, presse-papiers, glisser-déposer, menus,
  dialogues, `--capture`.
- **Échelle passée à la JVM sous XWayland** : `sun.java2d.uiScale`, `GDK_SCALE`, ou `XwaylandClientsScale` côté KDE. Ce dernier est un
  réglage du bureau : ne jamais le changer soi-même, seulement le proposer à l'utilisateur.
- **Densité Compose** (`LocalDensity`) calée sur l'échelle de l'écran.
- **Lissage du texte** de Skia (sous-pixel, hinting).

Garder un repli sûr (XWayland) si une piste échoue, et ne rien changer dans la configuration du bureau ni dans `/etc`.

## Vérification

Une capture de l'app (`--capture`, rendu Skia) **ne montre pas** le flou dû à la mise à l'échelle par KWin. Les captures de l'écran
entier ou d'autres fenêtres sont interdites (règle commune 3). **Le constat visuel revient donc à l'utilisateur.**

- Prépare des variantes faciles à lancer : une commande par piste, avec un dossier d'essai neuf (`--data-dir /tmp/notes-net-N --trial
  --sample-data`). Le port de synchro doit rester libre (`--no-sync`).
- Puis **arrête-toi** avec un rapport intermédiaire « en attente de l'utilisateur », qui donne une liste numérotée : lancer telle
  commande, regarder tel détail (texte d'une carte, icônes, bordures), comparer avec l'app actuelle, dire laquelle est nette.
  L'orchestrateur la lui transmettra et te renverra ses réponses.
- Une fois la piste choisie, termine : réglage par défaut dans l'app, lanceur et paquet, tests, documentation.

## Hors périmètre

Le reste de l'interface ; la synchro ; Android.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- L'utilisateur confirme un rendu net à 1.15 sur son écran.
- `:desktop:check :desktop:verifyRoborazziJvm` vert, `captureWindow` et `--capture` toujours bons, `:desktop:packageDebian` construit,
  barre système intacte (sur bus privé, comme le mode `--window` de `scripts/sync-e2e.sh`).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous,
  `CLAUDE.md` et la documentation (`documentation/docs/linux-app/`).
- `./gradlew ktfmtFormat`, commits en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée ; 2. documentation faite ; 3. on peut passer à la suite.
- Ne jamais poser de question directement à l'utilisateur : passer par le rapport intermédiaire, comme décrit plus haut.

## Notes du sous-agent

### Mesures (2026-11-13, avant tout choix)

Rien n'a été changé dans la configuration du bureau ; aucune capture de l'écran : seulement le rendu de l'app (`--capture`), le
protocole Wayland de l'app elle-même (`WAYLAND_DEBUG=client`, ses propres messages) et la configuration lue (`kscreen-doctor -o`,
`xdpyinfo`, `xrdb -query`).

- **Écran** : DP-2 3440×1440 à l'échelle 1,15 (2992×1253 logiques) ; dalle du laptop (×2) éteinte. XWayland : écran X de 2991×1252,
  `Xft.dpi` 96 : KWin agrandit les applications X11 (`XwaylandClientsScale` absent de `kwinrc`, valeur par défaut).
- **XWayland (`XToolkit`)** : `sun.java2d.uiScale` et `GDK_SCALE` ne prennent que des entiers (1,15 donne 1 ; 2 donne une fenêtre deux
  fois plus grande, que KWin agrandit encore). Tant que KWin agrandit les applications X11, **aucun réglage de l'app ne peut être
  net** sous XWayland. Le lissage du texte de Skia n'y change rien (le flou vient de l'agrandissement de l'image entière).
- **Wayland natif (`WLToolkit`)** : présent dans les deux JBR (21.0.6 d'Android Studio, 21.0.11 du paquet). Échelle 2 (KWin annonce
  l'entier supérieur, `wl_output.scale`) ; le JBR 21 ne connaît pas `wp_fractional_scale_v1`. `-Dsun.java2d.uiScale=1.15` y donne
  une fenêtre fausse (tampon ×1,15 mais taille logique = tampon ÷ 2 : fenêtre à 58 %), dans les deux JBR. Seul rendu juste :
  **dessiné ×2, réduit à ×1,15 par KWin** (ce que fait macOS), tampon 1920×1360 pour 960×680 logiques (`wp_viewport`), vérifié par
  `WAYLAND_DEBUG`.
- **Compose sous `WLToolkit`** : la fenêtre de Compose (`Window`, `ComposeWindow`) plante (« Can't lock DrawingSurface » : Skia veut
  la surface native d'AWT, que `WLToolkit` ne donne pas), avec ou sans `skiko.renderApi=SOFTWARE_COMPAT` ;
  `compose.swing.render.on.graphics` ne vaut que pour `ComposePanel`, et `ComposeWindow` fixe son rendu en dur. Seule voie : une
  `JFrame` avec un `ComposePanel(renderSettings = RenderSettings.SwingGraphics())` : Compose dessine dans une image que Swing pose
  sur la fenêtre. OpenGL hors écran y échoue (GLX) : Skia sur le processeur (`skiko.renderApi=SOFTWARE`, posé par l'app).
- **JBR 21.0.11 (paquet)** sous Wayland : barre de titre de KWin (`xdg-decoration`, mode serveur, avec
  `-Dsun.awt.wl.WindowDecorationStyle=server`), `app_id` `com.klaver.notes` (`-Dawt.app.id`), icône de fenêtre
  (`xdg_toplevel_icon`), glisser-déposer, saisie (`text-input-v3`). **JBR 21.0.6 (Android Studio)** : barre de titre dessinée par le
  JBR, pas de glisser-déposer.
- **Limite Wayland** : le JBR lie `xdg_wm_base` en version 3, KWin ne lui dit donc pas qu'il a réduit la fenêtre (état `suspended`
  de la version 6) : `state.isMinimized` ne passe pas à vrai (notes masquées pas reverrouillées à la réduction ; le reste : 2 min,
  quitter l'écran). L'app note désormais « Fenêtre réduite / rétablie » au journal pour le constater.

### Variantes préparées (code, défaut inchangé : X11)

- `--window-system auto|wayland|x11` (variable `NOTES_WINDOW_SYSTEM`) : `WindowSystem.kt` choisit la boîte à outils avant tout accès à
  AWT (`awt.toolkit.name=WLToolkit`, `awt.app.id`, décoration du serveur, Skia sur le processeur). `auto` reste X11 tant que
  l'utilisateur n'a pas choisi (`WindowSystems.DEFAULT_AUTO`) ; Wayland automatique seulement avec un `WLToolkit` complet (21.0.11).
- `PanelWindow.kt` : la fenêtre Swing qui porte Compose sous Wayland (taille, état réduit, fermeture, raccourcis par la même voie que la
  fenêtre de Compose : `ComposeContainer.setKeyEventListeners`, par réflexion, test qui le surveille ; repli : Ctrl+Q seul). `Main.kt` :
  le contenu de la fenêtre (`MainWindow`) ne dépend plus de la fenêtre qui le porte (`runComposeWindow` / `runPanelWindow`).
- `--ui-scale <facteur>` : agrandit le contenu (densité de Compose) et la fenêtre, pour le cas où KDE laisse les applications X11 se
  mettre à l'échelle elles-mêmes.
- `--capture` sans surface Skia : le contenu de la fenêtre redessiné dans une image (`WindowCapture.kt`).
- `scripts/essai-rendu-net.sh <0|1|3>` : une variante par commande, dossier d'essai neuf `/tmp/notes-net-<n>`, jeu d'essai, sans
  réseau, JBR 21.0.11 du paquet.
- Tests : `WindowSystemTest` (choix, options, voie des raccourcis de Compose).

### Réponse de l'utilisateur (1er constat) et mesures de fluidité

Réponse : variante 1 nette « comme les autres apps » mais **pas fluide** (la 0 l'est) ; variante 3 zoomée et un peu floue, écartée ;
la 1 est gardée **si elle devient fluide**. Points 3 et 5 à 9 non constatés.

Mesure : programme d'essai jetable (non commité) qui fait défiler en continu une grille de 400 cartes de texte (Material 3), images
par seconde comptées par l'horloge de Compose, temps de dessin de Swing ; écran à 180 Hz ; profil par JFR (échantillons du fil de
l'interface).

| Rendu | 960×680 (défaut) | 1600×1000 | 2990×1220 (plein écran) |
| --- | --- | --- | --- |
| X11 / XWayland, fenêtre de Compose (OpenGL, ×1) | 180 im/s | — | 180 im/s |
| Wayland ×2, avant | 90 im/s (9,5 ms par image) | 38 im/s | 16 im/s (56 ms) |
| Wayland ×2, après correction | 110 im/s (8 ms) | — | 23 im/s (42 ms) |

- **Où passe le temps** (plein écran, ×2 : 5980×2440 = 15 Mpx par image) : Skia sur le processeur ~35 %, recopie de l'image vers la
  fenêtre par Java2D ~35 % (boucle générale de mélange `GeneralMaskBlit`, plus une recopie dans le tampon de Swing), lecture des
  pixels de Skia et recopie dans l'image AWT (dans Skiko) ~15 %, fond repeint par Swing ~5 %.
- **Corrigé** (`PanelWindow`) : plus de tampon de Swing entre Compose et la fenêtre (`RepaintManager`), fond de la fenêtre opaque mais
  pas repeint, image posée en `AlphaComposite.Src` (copie directe). +20 à +40 %.
- **Essayé sans gain** : Vulkan de Java2D (`-Dsun.java2d.vulkan=true` : bibliothèque native absente du JBR 21.0.11 comme du JBR
  25.0.4.1), OpenGL hors écran de Skiko (« Cannot create OpenGL context », sous X11 aussi : GLX pbuffer), JBR 25.0.4.1 (installé
  par `mise` pour l'essai : même rendu, toujours pas d'échelle fractionnaire, même erreur de taille avec `uiScale=1.15`).
- **Limite** : sous `WLToolkit`, le JBR n'a que des tampons en mémoire partagée (pas de surface GPU), et ne sait dessiner qu'à
  l'échelle entière (2). Chaque image entière (Compose redessine tout) passe donc par le processeur, à 2² = 4 fois les pixels de
  l'échelle 1 : à 15 Mpx, même sans aucune recopie, Skia seul prend ~15 ms. 60 im/s en plein écran est hors de portée par cette voie ;
  la fenêtre par défaut (2,6 Mpx) dépasse 100 im/s.
- **Variante 3** : la réponse « zoomée et un peu floue » est exactement ce que donne `--ui-scale 1.15` quand KWin agrandit encore
  les applications X11 (réglage pas actif au lancement) ; actif, l'écran X fait 3440×1440. Le script vérifie maintenant le réglage
  avant la variante 3.

### Décision de l'utilisateur et fin (2026-11-13)

L'utilisateur **valide la variante 3** avec le réglage KDE « Applications X11 : appliquer la mise à l'échelle elles-mêmes » actif
(session rouverte ; relevé ensuite : écran X 3440×1440, `Xft.dpi` 110, XSETTINGS `Gdk/UnscaledDPI` 113049 = 96 × 1,15 × 1024).

- **Défaut de l'app** : XWayland (`--window-system auto` = X11, inchangé) et **échelle lue sur le bureau** : `DesktopScale.fromDesktop()`
  (`UiScale.kt`) lit les XSETTINGS par AWT (`Toolkit.getDesktopProperty("gnome.Gdk/UnscaledDPI")` × `Gdk/WindowScalingFactor`,
  sinon `gnome.Xft/DPI`), divise par l'échelle qu'AWT applique déjà, arrondit au centième ; 1 hors de 0,5–4 ou à moins de 1 %. Le
  contenu est agrandi par la densité de Compose (`UiScale`, à la racine du contenu : dialogues et menus compris), la fenêtre et sa
  taille minimale aussi. Journal : « Contenu de la fenêtre agrandi ×1.15 ». **Réglage KDE inactif** : `Gdk/UnscaledDPI` vaut 96 ×
  1024, échelle 1, comportement d'avant (KWin agrandit, un peu flou).
- `--ui-scale <f>` force l'échelle (`1` : jamais) ; `LaunchOptions.uiScale` vaut `null` par défaut (= celle du bureau).
- **Wayland natif gardé en option** (`--window-system wayland`), jamais par défaut (voir « Choix à vérifier »).
- **Tests** : `DesktopScaleTest` écrit d'abord contre une fonction qui renvoyait toujours 1 : **3 tests sur 5 rouges** (1,15 attendu,
  1,0 obtenu ; 1,5 ; 1,25), verts après ; `UiScaleTest` (fenêtre, `Dialog` et `Popup` agrandis de ×1,5 : 150 px pour 100 dp) ;
  `WindowSystemTest`, `LaunchOptionsTest`.
- **Vérifications** (JBR d'Android Studio) : `ktfmtCheck :desktop:check :desktop:verifyRoborazziJvm` verts (735 tests, 0 échec,
  images inchangées) ; `captureWindow -Pcapture.sampleData` : « agrandi ×1.15 », fenêtre 1096×786, capture 1094×752 ; `--capture`
  (lanceur) : idem, et avec `--ui-scale 1` fenêtre 952×684 ; `packageDebian` construit (`notes-desktop_7.11.4_amd64.deb`, 67 Mo),
  l'app du paquet (`app-image`) : X11 agrandi ×1,15 et `--window-system wayland` capturés ; barre système sur bus D-Bus privé
  (faux Plasma de `scripts/e2e-desktop/`, `--background`) : icône enregistrée, `window show-unfocused` → `{"window":true,"tray":true}`,
  `window close` → l'app reste dans la barre système, `quit` → code 0 ; site Docusaurus construit sans lien cassé.
- **Documentation** : `CLAUDE.md` (« Wayland et échelle »), `documentation/docs/linux-app/troubleshooting.mdx` (fenêtre floue :
  activer le réglage KDE, il vaut pour toutes les applications X11, `--ui-scale`, `--window-system wayland`), `installation.mdx`
  (renvoi). `scripts/essai-rendu-net.sh` : 0 = sans échelle, 1 = Wayland natif, 3 = l'app par défaut.
- **Outils** : JBR 25 laissé installé (`mise`, noté dans la spec avec sa commande de retrait) : l'utilisateur décidera.

### Vérification par l'utilisateur (app finale)

Réglage KDE actif. Dans le dépôt : `export JAVA_HOME=~/android-studio/jbr && ./gradlew -q :desktop:launcher`, puis
`scripts/essai-rendu-net.sh 3` (le terminal doit afficher « Écran X : 3440x1440, Xft.dpi : 110 », sans « Attention »).

1. Taille : le texte des cartes a la même taille que celui de Dolphin ou Konsole (ni petit, ni zoomé).
2. Netteté : texte des cartes, grand titre « Notes », icônes (loupe, tri, ⋮, crayon) nets.
3. Fluidité : maximiser la fenêtre, faire défiler à la molette, ouvrir une note et taper : aussi fluide qu'avant la 24b.
4. Menus et dialogues : menu ⋮, menu de tri, ⋮ › Paramètres › Thème (dialogue), survol d'une icône (infobulle) : bien placés, à
   la bonne taille, nets.
5. Touches mortes : taper « être, Noël, garçon, œuf » dans une note.
6. Copier un texte de la note dans Kate, puis l'inverse.
7. Glisser une image depuis Dolphin sur la note ouverte : ajoutée.
8. Réduire la fenêtre et la rouvrir ; « Ouvrir » de l'icône de la barre système la ramène devant.
9. Quitter par Ctrl+Q. Dire ce qui ne va pas, ou « tout est bon ».

## Questions pour l'utilisateur

**Répondu** (variante 1 nette mais pas fluide, voir les notes). Constat à l'œil sur l'écran externe (×1,15). Une capture de l'app ne montre pas le
flou de KWin, d'où cette liste.

Préparer (dans le dépôt) :

```bash
cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew -q :desktop:launcher
```

1. Lancer `scripts/essai-rendu-net.sh 0` (l'app actuelle), puis dans un autre terminal `scripts/essai-rendu-net.sh 1` (Wayland
   natif). Mettre les deux fenêtres côte à côte sur l'écran externe.
2. Comparer, dans les deux : le texte des cartes (« Réunion d'équipe », l'italique de « Budget », le lien souligné, le texte à chasse
   fixe `./gradlew :desktop:run`), le grand titre « Notes », les icônes (loupe, tri, ⋮, crayon du bouton « Nouvelle note »), les
   bordures des puces. Laquelle est nette ? La 1 est-elle aussi nette que Dolphin ou Konsole ?
3. Variante 1 : la barre de titre est-elle celle de KDE (thème, boutons) ? Dans la barre des tâches, le nom « Notes » et l'icône
   de l'app sont-ils là ?
4. Variante 1 : maximiser la fenêtre, faire défiler les notes à la molette, ouvrir une note et taper du texte : est-ce fluide, ou plus
   lent que la 0 ? (Sous Wayland, Compose est dessiné par le processeur.)
5. Variante 1 : dans une note, taper « être, Noël, garçon, œuf » (touches mortes ^ et ¨) : les caractères arrivent-ils bien ?
6. Variante 1 : copier un texte de la note (Ctrl+C) et le coller dans Kate ou Konsole, puis l'inverse.
7. Variante 1 : glisser une image depuis Dolphin sur la note ouverte : est-elle ajoutée ?
8. Variante 1 : ouvrir le menu ⋮, le menu de tri, ⋮ › Paramètres et un de ses choix (dialogue), survoler une icône (infobulle) :
   tout est-il bien placé et net ?
9. Variante 1 : réduire la fenêtre, la rouvrir par la barre des tâches ; puis, la fenêtre derrière une autre, cliquer sur l'icône
   Notes de la barre système (« Ouvrir ») : revient-elle devant ?
10. Quitter chaque variante par **Ctrl+Q** (fermer la fenêtre laisse l'app dans la barre système).
11. Facultatif, réglage du bureau (à faire et défaire vous-même) : Configuration du système › Affichage et écran › Configuration de
    l'écran › « Applications historiques (X11) » : « Appliquer la mise à l'échelle elles-mêmes » (libellés approchés), Appliquer. Lancer
    `scripts/essai-rendu-net.sh 3` (contenu agrandi ×1,15 par l'app) : est-elle nette et de la bonne taille ? (La 0 y serait nette
    mais petite.) Remettre ensuite « Mises à l'échelle par le système ». Ce réglage vaut pour toutes les applications X11 du bureau.
12. Dire quelle variante garder : **1** (Wayland natif, par défaut dans une session Wayland, XWayland en repli), **3** (demande ce
    réglage de KDE ; l'app lirait alors l'échelle elle-même), ou **0** (rien ne change) ; et ce qui n'allait pas aux points 3 à 9.

**Répondu : option D, variante 3 validée** avec le réglage KDE actif (voir « Décision de l'utilisateur et fin »). la variante 1 ne peut pas devenir aussi fluide que la 0 en plein écran
(voir « Réponse de l'utilisateur (1er constat) et mesures de fluidité »). Choisir :

- **A. Wayland natif quand même** (net) : fluide en fenêtre moyenne (110 im/s à 960×680), saccadé en grande fenêtre (23 im/s en
  plein écran sur l'écran externe). Pas de réglage du bureau.
- **B. Rester en XWayland** (variante 0) : fluide partout (180 im/s, carte graphique), un peu flou à 1,15.
- **C. Choix laissé à l'utilisateur dans l'app** : réglage « Rendu net sous Wayland (plus lent) » (Paramètres › Bureau), XWayland par
  défaut ; ou l'inverse.
- **D. Réessayer la variante 3 proprement** : nette au pixel près et fluide (rendu par la carte graphique), mais demande le réglage
  KDE « Applications X11 : appliquer la mise à l'échelle elles-mêmes », qui vaut pour toutes les applications X11 (celles qui ne
  savent pas s'agrandir seraient petites). Le premier essai a sans doute été fait réglage inactif. Pour réessayer : activer le
  réglage, rouvrir la session si `scripts/essai-rendu-net.sh 3` affiche « Attention », lancer la 3 et la comparer à la 1 (netteté,
  taille, fluidité) ; remettre le réglage ensuite si elle n'est pas gardée. Retenue, l'app lirait l'échelle d'elle-même (`Xft.dpi`).

Les points 3 et 5 à 9 de la première liste restent à vérifier pour A et C.

**Résultat (ajouté par l'orchestrateur, 2026-11-13, 23:45)** : l'utilisateur a fait la liste de l'app finale (variante 3, réglage KDE
actif, « Écran X : 3440x1440, Xft.dpi : 110 », « Contenu de la fenêtre agrandi ×1.15 ») : « tout semble ok ».

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Échelle lue dans les XSETTINGS** (`Gdk/UnscaledDPI` × `Gdk/WindowScalingFactor`, sinon `Xft/DPI`) par AWT, pas `Xft.dpi` des
   ressources X (`xrdb`) : pas de processus lancé, et plus précis (1,15 au lieu de 110 / 96 = 1,146). Sans XSETTINGS (autre bureau
   sans démon de réglages), échelle 1 ; `--ui-scale` reste possible.
2. **Agrandissement par la densité de Compose** (AWT reste à l'échelle 1, qu'il ne sait pas dépasser autrement qu'en entier) : la
   fenêtre et sa taille minimale sont agrandies d'autant ; captures en pixels réels (1094×752 au lieu de 950×650 sur ce laptop,
   réglage actif). Pas d'option `-Pcapture.*` pour forcer l'échelle d'une capture : `--capture … --ui-scale 1` sur le lanceur.
3. **Le code Wayland natif reste**, en option seulement (`--window-system wayland`, `NOTES_WINDOW_SYSTEM`) : demandé par
   l'orchestrateur, net sans réglage du bureau (utile sur un autre bureau, ou si le réglage gêne d'autres applications X11). Coût :
   `WindowSystem.kt` et `PanelWindow.kt` (~300 lignes), et une voie interne de Compose prise par réflexion pour les raccourcis
   (`ComposePanel._composeContainer.setKeyEventListeners`), surveillée par `WindowSystemTest` (repli : Ctrl+Q seul). Limites
   écrites dans les notes : dessiné ×2 par le processeur (23 im/s en plein écran), réduction de la fenêtre non signalée, JBR
   d'Android Studio incomplet (jamais choisi d'office). À retirer si l'utilisateur préfère moins de code.
4. **Optimisations de la fenêtre Swing** (sans tampon de Swing, image posée en `Src`) gardées dans `PanelWindow`.
5. **Journal** : « Contenu de la fenêtre agrandi ×… », « Système de fenêtres : … », « Fenêtre réduite / rétablie ».
6. **`scripts/essai-rendu-net.sh`** commité (ajouté avec `-f`) pour refaire la comparaison (après une mise à jour du JBR, par
   exemple).
7. **JBR 25** (`mise`) laissé installé, noté dans la spec ; aucune autre installation.
8. Pas de nouvelle image Roborazzi : les tests hors écran ont une densité fixe, leurs images sont inchangées ; l'agrandissement des
   dialogues et menus est vérifié par mesure (`UiScaleTest`).
