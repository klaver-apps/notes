# 17b Enquête : Plasma figé, icône de la barre système en cause ?

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (accord de l'utilisateur).
> Modèle : `opus` / `high`. Dépend de : 16, 17. Statut : tableau de la spec.

## Objectif

Pendant l'essai réel de la 17 (vers 19:37), `plasmashell` a cessé de répondre sur le bus D-Bus de la session : plus de réponse à
`Peer.Ping` ni à `GetServerInformation` (28 s d'attente), **213 Ko en attente dans le tampon de `dbus-daemon` vers lui**, KWin et kded
normaux, blocage maintenu après l'arrêt de l'app PC. Le premier signe est venu 30 s après le lancement d'une app PC avec son icône de
barre système (StatusNotifierItem + `com.canonical.dbusmenu`, couche D-Bus écrite par la 16 dans `integration/dbus` et
`integration/tray`). L'utilisateur avait aussi fait tourner une app PC avec icône pendant son essai de synchro juste avant. Lien non
prouvé : la 16 avait fait le même lancement sans souci.

Établir si l'app peut figer ou surcharger `plasmashell`, et si oui corriger. Sinon, le montrer de façon convaincante.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : « Règles communes à tous les sous-agents » (surtout 1, 3 et 6)
3. Ce fichier, puis en entier les « Notes du sous-agent » de [16](16-desktop-integration-paquet.md) et [17](17-rappels.md) (diagnostic
   de Plasma, faux serveur de notifications sur bus privé)

## Pistes

- **Flot de signaux** : 213 Ko en attente vers `plasmashell` évoquent une app qui émet beaucoup de signaux (`LayoutUpdated`,
  `ItemsPropertiesUpdated`, `NewStatus`, `NewToolTip`, `NewTitle`, `PropertiesChanged`…) que Plasma traite un par un, par exemple à
  chaque changement d'état de la synchro (ligne d'état par appareil du menu, avancement « fichier : N % ») ou en boucle (signal émis en
  réponse à un appel de Plasma, qui rappelle à son tour).
- **Appel sans réponse** : une méthode appelée par Plasma (`GetLayout`, `GetGroupProperties`, `AboutToShow(Group)`, `Event(Group)`,
  `Get`/`GetAll` sur `org.kde.StatusNotifierItem`, `ContextMenu`, `Activate`…) à laquelle l'app ne répond pas, répond en retard ou par
  une erreur mal formée ; Plasma fait certains appels de façon synchrone.
- **Messages mal formés** : signature, type de variant, arbre de menu (ids, `children-display`), icône (`IconPixmap` trop grande ou
  envoyée trop souvent).
- **Notifications** de la 17 (`org.freedesktop.Notifications`) : appels répétés (la 17 retente chaque minute ce qui n'a pas été montré).
- **Cause sans lien** : bogue de Plasma 6.3.6 indépendant (journal de la session : `journalctl --user -u plasma-plasmashell`, en
  lecture, filtré, sans citer de contenu personnel).

## Tâches

1. Relire le code de `integration/dbus`, `integration/tray` et des notifications de la 17 avec ces pistes ; compter les signaux émis
   par seconde dans les situations réelles (synchro en cours, fichier qui avance, rappel retenté).
2. Reproduire sur un **bus D-Bus privé** (comme la 17) avec un hôte de test qui joue le rôle de Plasma : `StatusNotifierWatcher`,
   lecture des propriétés, du menu, ouverture du menu, clics ; mesurer le débit de signaux et vérifier que chaque appel reçoit une réponse
   correcte et rapide (`dbus-monitor` sur le bus privé).
3. Si un défaut est trouvé : le corriger (limiter et regrouper les signaux, ne jamais en émettre en réponse à un appel, répondre à
   tout, borner l'icône…), avec un test qui échoue avant et passe après.
4. Ne **pas** relancer d'essai sur le bus de la session ni sur le vrai Plasma : l'essai réel est l'action de l'utilisateur (liste
   numérotée courte : lancer l'app avec icône, faire une synchro avec un fichier, ouvrir le menu, vérifier que le panneau et les
   notifications répondent, avec `busctl --user call org.kde.plasmashell /PlasmaShell org.freedesktop.DBus.Peer Ping` comme témoin).

## Hors périmètre

Toute nouvelle fonctionnalité ; redémarrer `plasmashell` ou toucher à la session de l'utilisateur ; modifier Plasma.

## Règles particulières

- **Bus de la session : lecture seule et minimale.** Permis : `busctl --user call org.kde.plasmashell … Peer Ping` (témoin) et
  `busctl --user status` sur `plasmashell`. Interdit : lister ou lire les objets d'autres applications, `dbus-monitor` sur le bus de la
  session, envoyer quoi que ce soit à Plasma, lancer l'app avec son icône sur le bus de la session.
- Pour tout lancement de l'app PC : bus privé (`dbus-daemon --session --print-address` dans un dossier temporaire), dossier de
  données et `XDG_CONFIG_HOME` d'essai, jamais `--key-store wallet`, processus arrêtés ensuite.
- Le Pixel 7 ($PIXEL7_SERIAL) est à toi si besoin (synchro réelle pour produire des changements d'état) ; ne touche jamais au Pixel 9a.

## Conditions de succès

- Cause établie ou écartée, preuves à l'appui (mesures sur bus privé, code, journal).
- Si défaut : corrigé, test qui échoue avant et passe après, suite complète verte
  (`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`).
- Liste numérotée pour l'essai réel de l'utilisateur.

## Actions de l'utilisateur

Redémarrer `plasmashell` avant ou pendant la sous-étape (`systemctl --user restart plasma-plasmashell`), puis, en fin d'étape, l'essai
réel de la liste préparée.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, cause, vérifications et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
