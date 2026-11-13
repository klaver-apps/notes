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

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
