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

### État

Pause de 20:40 à 21:33 (demande de l'utilisateur, commit `wip` `f7889eb8`), puis reprise et fin. Aucune commande vers Plasma
hormis le `Ping` témoin (20:21:18 : `plasmashell` redémarré, pid 891294, répond aussitôt). Après chaque essai : app PC, faux
Plasma, faux serveur de notifications, `dbus-monitor` et bus privé arrêtés, dossiers de données d'essai supprimés ; sur le
Pixel 7, notes d'essai supprimées et appairage du PC d'essai retiré (celui de l'utilisateur, `eb0060f3…` « laptop », gardé) ;
aucun `adb reverse`. Pixel 9a, `Notes-essai` et `/tmp/notes-essai-2` jamais touchés.

### Cause : très probablement pas l'app (preuves)

1. **Le même blocage existait avant l'app.** Le journal de la session montre le même motif (arrêt de
   `plasma-plasmashell` demandé, `State 'stop-sigterm' timed out`, `SIGKILL`) le 2026-11-02, le 2026-11-06 et deux fois le
   2026-11-09, plus un plantage (`SIGABRT`, 2026-11-10). La couche D-Bus et l'icône de l'app datent du 2026-11-12 16:32
   (commit `aa7592f9`). L'utilisateur confirme avoir déjà eu ces blocages (il soupçonnait un widget).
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

### Corrections

| Où | Quoi | Test (échoue avec l'ancien code → passe) |
| --- | --- | --- |
| `integration/DesktopTray.kt` | Menu et infobulle changés **au plus une fois par seconde**, dernier état toujours montré (`conflate` + `delay`, `UPDATE_INTERVAL_MILLIS`) | `DesktopTrayTest.aFileOnItsWayChangesTheMenuAtMostOnceASecond` : 0 → 100 % en ~0,6 s puis « À jour » ; avant **101 `LayoutUpdated`**, après ≤ 4 (2 mesurés) |
| `integration/tray/StatusNotifierItem.kt` | Infobulle **sans image** (réponse `GetAll` 86 → 43 Ko) | `StatusNotifierItemTest.registersWithTheWatcherAndIsRead` : avant, l'image de l'infobulle est là ; après, vide |
| `integration/DesktopNotifications.kt` | Après un `Notify` sans réponse, les essais suivants attendent que le serveur réponde à un `Peer.Ping` (une erreur compte comme réponse) ; délai d'appel réglable (`timeoutMillis`) | `DesktopNotificationsTest.aServerThatStoppedReadingGetsTheNotificationOnce` (pair `FrozenPeer` qui ne lit plus le bus) : avant **3 `Notify`** en attente pour 3 essais, après `Notify, Ping, Ping` |

« Échoue avant » vérifié en remettant l'ancien comportement dans `src/main` (sans toucher aux tests), puis `git checkout`.
Les 3 classes passent trois fois de suite (16 tests).

**Remesure avec le code corrigé** (même déroulé, bus privé, faux Plasma, Pixel 7 en Wi-Fi, 21:35) : fichier de 60 Mo
PC → téléphone (même empreinte des deux côtés), **4 `LayoutUpdated` + 4 `NewToolTip`** (au lieu de 103 + 103), 2 signaux/s
au plus, 4 `GetAll` de 43 Ko (173 Ko au lieu de 1 Mo pour mon hôte, ~8 Mo pour Plasma). Serveur de notifications figé
(`SIGSTOP`) pendant 4 essais du rappel (21:41 → 21:44) : au réveil il reçoit **1 `Notify`**, puis l'app le renvoie à l'essai
suivant (21:45:34, « en retard ») : 2 au total, et jamais plus quelle que soit la durée du blocage.

**Réseau** (demande de l'utilisateur, mesuré à 21:41, 50 pings) : laptop → 1.1.1.1 0 % de pertes, 11 ms ; laptop → Pixel 7
0 % de pertes, 484 ms en moyenne (jusqu'à 1,8 s, économie d'énergie du Wi-Fi du téléphone) ; Pixel 7 → laptop 0 %, 12 ms. Les
deux transferts de 60 Mo ont réussi en Wi-Fi (~3 s). La commande de debug `sync` du téléphone a répondu `ok:false` les deux
fois alors que la synchro était faite (journal du PC « à jour », fichier arrivé) : sans lien avec cette sous-étape, non creusé.

**Écart noté** (sans conséquence ici) : `StatusNotifierItem.register()` est appelé depuis le fil des signaux D-Bus (changement de
propriétaire du watcher) et y fait des appels bloquants ; pendant ce temps (10 s au plus par appel si le watcher ne répond pas)
les appels de Plasma à l'icône attendent. Plasma les fait en asynchrone : pas de blocage de son côté. Non corrigé.

### Action de l'utilisateur : essai réel (liste)

Témoin, à lancer à chaque point marqué (T) dans un terminal : `busctl --user call org.kde.plasmashell /PlasmaShell
org.freedesktop.DBus.Peer Ping` → doit rendre la main **aussitôt**, sans rien afficher. Une attente de ~25 s puis
« Connection timed out » = Plasma bloqué.

1. (T) Avant tout : le témoin répond aussitôt.
2. Lancer l'app PC avec son icône (dossier d'essai déjà appairé au Pixel 7, par exemple `/tmp/notes-essai-2` ; sinon un
   dossier neuf, puis appairer par ⋮ › Paramètres › Synchronisation › Appareils) :
   `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:launcher &&
   XDG_CONFIG_HOME=/tmp/notes-config-17b desktop/build/launcher/notes-desktop --background --data-dir /tmp/notes-essai-2`
   → l'icône ronde bleue de Notes apparaît dans la barre système. (T)
3. Clic droit sur l'icône → le menu de Plasma s'ouvre aussitôt (« Ouvrir Notes », « Nouvelle note », ligne grisée
   « Pixel 7 — … », « Quitter Notes »). Le refermer. (T)
4. Sur le Pixel 7, ouvrir Notes, ajouter une grosse image (photo) à une note, revenir à la liste ; tout de suite, sur le PC,
   rouvrir le menu de l'icône → la ligne « Pixel 7 » passe par « fichier : N % » (le pourcentage change environ une fois par
   seconde, pas plus), puis « À jour ». (T)
5. Clic gauche sur l'icône → la fenêtre s'ouvre ; ouvrir une note, ⋮ › « Rappel… », heure dans 2 minutes, « Aucune
   répétition », « Enregistrer » ; fermer la fenêtre (l'icône reste). À l'heure : **une** notification « Notes » avec le titre
   de la note ; un clic dessus rouvre la fenêtre sur la note. (T)
6. Laisser l'app tourner au moins 45 minutes en travaillant normalement (le blocage du 12 est venu après ~40 min), le
   panneau et les notifications des autres applications répondent ; (T) de temps en temps.
7. Menu de l'icône › « Quitter Notes » → l'icône disparaît. (T) Puis, si vous voulez : `rm -r /tmp/notes-config-17b`.
8. **Si le témoin ne répond plus à un point** : noter l'heure et le point ; si possible, **avant** de redémarrer Plasma, lancer
   la commande de « Questions pour l'utilisateur » (où le fil D-Bus de Plasma est arrêté) ; puis
   `systemctl --user restart plasma-plasmashell`.
9. Dire ce qui s'est passé à chaque point, ou seulement « tout est bon ».

### Vérifications

- Suite complète (JBR), au premier passage : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug
  :shared:allTests :desktop:check :desktop:verifyRoborazziJvm --continue` : **BUILD SUCCESSFUL** (11 min 39 s). Android
  761 tests, `:desktop` 685 (+3), `:shared` 210 JVM et 210 Android : aucun échec, aucun test sensible au temps à relancer ;
  images Android et PC à jour.
- Les 3 tests nouveaux ou modifiés échouent avec l'ancien comportement, puis passent (trois passages de suite).
- Remesure sur bus privé avec l'app corrigée et le Pixel 7 (voir « Corrections »).

### Statut

`done`. Cause : très probablement Plasma (blocages identiques avant l'app), l'app n'envoyant que des messages corrects et
Plasma ne faisant que des appels asynchrones ; trois défauts de charge et de comportement de l'app corrigés. L'essai réel
(liste ci-dessus) est l'action de l'utilisateur. Commits : `f7889eb8` (`wip`, pause), puis « fix: barre système et
notifications de l'app desktop… » (celui-ci), non poussés.

## Questions pour l'utilisateur

Aucune question bloquante.

- (Non bloquant) Si Plasma se bloque encore **sans** l'app PC lancée, c'est confirmé hors de l'app. Pour trouver le
  coupable (widget, Qt), au prochain blocage et **avant** de redémarrer Plasma, cette commande (lecture seule, sur votre
  machine) dit où le fil D-Bus de Plasma est arrêté : `gdb -p $(pidof plasmashell) -batch -ex "thread apply all bt" 2>/dev/null
  | grep -B2 -A25 QDBusConnection > /tmp/plasma-bt.txt`. Un agent ne l'a pas fait : c'est votre session (sans `sudo`). Le fichier peut se
  joindre à un rapport de bogue KDE.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Menu et infobulle de la barre système mis à jour au plus une fois par seconde** (le dernier état toujours montré, une
   seconde de retard au plus sur « fichier : N % »). Où : `DesktopTray.UPDATE_INTERVAL_MILLIS`.
2. **Infobulle sans image** : Plasma 6 ne l'affiche pas (`StatusNotifierItem.qml` n'utilise pas `ToolTipIcon`) ; un autre
   bureau qui l'affiche montrerait l'infobulle sans icône. Où : `StatusNotifierItem.properties`.
3. **Notification face à un serveur qui ne répond plus** : après un `Notify` sans réponse, les essais suivants (chaque
   minute, un jour au plus, règle de la 17) commencent par un `Peer.Ping` et n'envoient rien sans réponse. Si le serveur se
   débloque, il peut montrer une fois la notification restée en attente, puis l'app la renvoie au retry suivant : **deux
   fois au plus** (au lieu d'une par minute de blocage). Où : `FreedesktopNotifier.unanswered`.
4. **Non corrigé** (sans effet sur Plasma) : la réinscription de l'icône quand le watcher redémarre fait des appels bloquants
   dans le fil des signaux D-Bus de l'app (voir notes). Où : `StatusNotifierItem.register`.
5. Le chemin et le nom de l'icône (`IconName`) restent vides : Plasma décode donc toujours `IconPixmap` (43 Ko, 7 tailles)
   à chaque relecture ; donner `com.klaver.notes` quand l'app est installée par le paquet (Plasma charge alors l'icône du
   thème, sans décoder) serait un petit plus, non fait ici (hors enquête).
