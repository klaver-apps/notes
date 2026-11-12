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

### État : en pause (2026-11-12, vers 20:40, demande de l'utilisateur)

Travail commité en `wip`. Tous les processus d'essai arrêtés (app PC, faux Plasma, faux serveur de notifications,
`dbus-monitor`, bus privé) ; dossier de données d'essai supprimé ; sur le Pixel 7, la note d'essai « Gros fichier 17b »
supprimée et l'appairage du PC d'essai (`3511e5d3…`) retiré, celui de l'utilisateur (`eb0060f3…`, « laptop ») gardé ; pas
d'`adb reverse`. Aucune commande vers Plasma hormis le `Ping` témoin (20:21:18 : `plasmashell` redémarré, pid 891294,
répond aussitôt).

### Cause : très probablement pas l'app (preuves)

1. **Le même blocage existait avant l'app.** Le journal de la session montre le même motif (arrêt de
   `plasma-plasmashell` demandé, `State 'stop-sigterm' timed out`, `SIGKILL`) le 2026-11-02, le 2026-11-06 et deux fois le
   2026-11-09, plus un plantage (`SIGABRT`, 2026-11-10). La couche D-Bus et l'icône de l'app datent du 2026-11-12 16:32
   (commit `1055421e`). L'utilisateur confirme avoir déjà eu ces blocages (il soupçonnait un widget).
2. **« 213 Ko en attente » = tampon du noyau plein, pas un flot.** `net.core.wmem_default` = 212 992 octets : c'est la taille
   du tampon d'un socket Unix. Le chiffre dit seulement que `plasmashell` ne lisait plus du tout son socket D-Bus, pas ce
   qui l'a rempli (tous les programmes de la session lui envoient des signaux).
3. **Le fil D-Bus de `plasmashell` était bloqué, son interface non.** `Peer.Ping` est traité par libdbus dans le fil
   « QDBusConnection » de Qt ; il ne répondait plus, mais `plasmashell` écrivait encore dans le journal à 19:46, 20:19:16 et
   exécutait du QML à 20:19:48 (arrêt), puis restait bloqué 40 s (arrêt qui attend sans doute le bus) → `SIGKILL`. Un autre
   programme ne peut pas bloquer ce fil : `dbus-daemon` valide chaque message avant de le transmettre, et Plasma 6.3.6 ne fait
   que des appels asynchrones vers les icônes (sources lues : `statusnotifieritemsource.cpp` : `GetAll` asynchrone, minuterie
   de 10 ms, un seul à la fois ; `dbusmenuimporter.cpp` : `GetLayout`, `AboutToShow`, `Event` asynchrones, aucune boucle
   imbriquée, aucun `QDBus::Block`). C'est un défaut de Plasma/Qt, ou d'un widget.
4. **Chronologie** (journal de kded, lecture seule) : icône de l'app de l'utilisateur (pid 858470) de 18:55:52 à 19:33:39,
   icône de l'essai de la 17 (pid 877953) de 19:35:07 à 19:41:01 ; l'app de la 17 n'a fait qu'une synchro (une note) et le
   premier `Notify` sans réponse est à 19:37:54. Quatre essais de la 16 (15:59–16:05) sans souci. On ne sait pas depuis quand
   Plasma était bloqué avant 19:37 (aucun appel à Plasma entre-temps dans le journal).

### Mesures sur bus privé (faux Plasma)

Script `scratchpad/r17b/fake_plasma.py` (Python/Gio, indépendant de notre code D-Bus) : `StatusNotifierWatcher` + hôte qui
se comporte comme Plasma 6.3.6 (`GetAll` 10 ms après chaque `New*`, `GetLayout(id, 1, [])` après `LayoutUpdated`, ouverture
du menu toutes les 3 s : `AboutToShow` + `Event opened/closed`) et appelle tout le reste (`Introspect`, `Get` de chaque
propriété, `GetGroupProperties`, `GetProperty`, `AboutToShowGroup`, `EventGroup`, `ContextMenu`, `Scroll`,
`SecondaryActivate`, `ProvideXdgActivationToken`, `Ping`, appels faux). App réelle (`--background`, dossier et
`XDG_CONFIG_HOME` d'essai, `DBUS_SESSION_BUS_ADDRESS` = bus privé), synchro réelle Pixel 7 en Wi-Fi.

- **Protocole correct** : toutes les réponses ont le bon type (GLib les vérifie), erreurs attendues bien formées (méthode,
  objet, entrée inconnus), arbre du menu valide ; aucun signal émis en réponse à un appel (pas de boucle) ; au repos, aucun
  signal. Durée max d'une réponse : 4,5 ms.
- **Charge pendant un fichier** (60 Mo PC → téléphone, 3 s en Wi-Fi) : **103 `LayoutUpdated` + 103 `NewToolTip`** (un par
  pour cent), jusqu'à 100 signaux/s ; chaque `NewToolTip` fait relire tout l'item à Plasma : réponse `GetAll` de **86 Ko**
  (les 7 tailles de l'icône, 42,8 Ko, envoyées deux fois : `IconPixmap` et l'image de l'infobulle, que Plasma décode à chaque
  fois mais n'affiche pas). Mon hôte a regroupé en 12 `GetAll` (1 Mo) ; Plasma (10 ms) en ferait jusqu'à ~100 (≈ 8 Mo et
  ~1 400 images décodées dans son fil principal). Pas de quoi bloquer son fil D-Bus, mais du gaspillage → corrigé.
- **Rappel retenté face à un serveur figé** (faux serveur arrêté par `SIGSTOP`, comme Plasma bloqué) : chaque essai (une fois
  par minute) met un `Notify` de ~17 Ko en attente dans `dbus-daemon` ; au réveil (`SIGCONT`) le serveur a reçu **2 `Notify`
  du même rappel après 2 essais** → avec un Plasma qui se débloque après N minutes, N fois la même notification (jusqu'à 1 440
  en un jour) → corrigé.

### Corrections (dans le commit `wip`)

| Où | Quoi | Test |
| --- | --- | --- |
| `integration/DesktopTray.kt` | Menu et infobulle changés **au plus une fois par seconde**, dernier état toujours montré (`conflate` + `delay`, `UPDATE_INTERVAL_MILLIS`) | `DesktopTrayTest.aFileOnItsWayChangesTheMenuAtMostOnceASecond` (0 → 100 % en ~0,6 s puis « À jour » : ≤ 5 `LayoutUpdated`, au lieu de ~100) |
| `integration/tray/StatusNotifierItem.kt` | Infobulle **sans image** (réponse `GetAll` 86 → ~43 Ko) | `StatusNotifierItemTest.registersWithTheWatcherAndIsRead` (image de l'infobulle vide) |
| `integration/DesktopNotifications.kt` | Après un `Notify` sans réponse, les essais suivants attendent que le serveur réponde à un `Peer.Ping` (une erreur compte comme réponse) ; délai d'appel réglable (`timeoutMillis`) | `DesktopNotificationsTest.aServerThatStoppedReadingGetsTheNotificationOnce` (pair `FrozenPeer` qui ne lit plus : reçoit `Notify, Ping, Ping` au lieu de 3 `Notify`) |

Les 3 classes de test passent (16 tests). **Reste à prouver « échoue avant »** : relancer ces 3 tests avec le code de
`main` de chaque correction (git stash des fichiers de `src/main`, le test du notificateur a besoin du paramètre
`timeoutMillis` : enlever seulement la ligne `if (unanswered && !answers(connection))`).

### Prochaine étape (après la pause)

1. Preuve « échoue avant / passe après » des 3 tests (ci-dessus).
2. Suite complète (`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check
   :desktop:verifyRoborazziJvm`), tests sensibles au temps relancés seuls si besoin.
3. Facultatif : remesurer sur bus privé avec le code corrigé (`fake_plasma.py`, même déroulé) pour chiffrer la baisse.
4. Liste numérotée pour l'essai réel de l'utilisateur (dans « Actions de l'utilisateur ») ; ligne du tableau ; commit final
   (remplace le `wip` par un commit `fix:` à part, sans réécrire l'historique).

Écart noté (sans conséquence ici) : `StatusNotifierItem.register()` est appelé depuis le fil des signaux D-Bus (changement de
propriétaire du watcher) et y fait des appels bloquants ; pendant ce temps (10 s au plus par appel si le watcher ne répond pas)
les appels de Plasma à l'icône attendent. Plasma les fait en asynchrone : pas de blocage de son côté. Non corrigé.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
