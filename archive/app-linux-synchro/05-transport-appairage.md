# 05 Transport et appairage

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 02. Statut : tableau de la spec.

## Objectif

Le téléphone et le PC se trouvent sur le réseau local, s'appairent une fois de façon sûre (confirmation sur les deux appareils), puis
ouvrent à la demande un canal authentifié et chiffré pour échanger des messages. Côté Android : un écran « Appareils » (appairer, lister,
oublier un appareil) selon le design commun et Commons. Côté PC : l'écoute sur le réseau (y compris en mode sans fenêtre) et une interface minimale
d'appairage.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md` (Commons et son design pour l'écran Android)
2. La spec : « Décisions prises » (port, permissions), « Synchro attendue », « Environnement de test », « Pare-feu », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [02](02-squelettes-shared-desktop.md)
4. `android/src/main/AndroidManifest.xml`, un écran de réglages Android existant comme modèle
   (`presentation/activity/main/fragment/settings/`)

## Contexte utile

- Port **47231/tcp** pour la synchro, **5353/udp** pour mDNS. Avahi est actif sur le laptop ; KDE Connect écoute déjà sur 1716 (pas de
  conflit). ufw est actif : les règles sont ajoutées par l'utilisateur (section « Pare-feu » de la spec). Si elles ne le sont pas encore
  et que la connexion du téléphone vers le PC échoue, s'arrêter et le dire.
- Notes Android n'a aujourd'hui **aucune** permission réseau (`ACCESS_NETWORK_STATE` est même retirée par `tools:node="remove"`). Ajouter
  `INTERNET` ; prévoir `ACCESS_LOCAL_NETWORK` (obligatoire en ciblant l'API 37, Android 17).
- Contraintes de la synchro attendue : pas de service au premier plan permanent, pas de notification permanente ; le téléphone ne peut pas
  écouter quand Notes est fermée.
- Pixel 7 de test : sur le même Wi-Fi ; les agents peuvent tout y faire (interface via adb, captures). Pixel 9a : jamais.
- Pendant les tests, les clés et l'état côté PC vont dans le dossier de données isolé (02).
- Interfaces : la **04** (en parallèle) définit le contenu des messages ; la **07** construit la synchro sur ce canal (connexion,
  envoi et réception, identité de l'appareil, événements de connexion et de perte). Documenter l'interface pour elle.

## Tâches

1. Découverte des appareils sur le réseau local, des deux côtés.
2. Appairage avec confirmation sur les deux appareils ; refus de tout appareil non appairé ; possibilité d'oublier un appareil.
3. Canal authentifié et chiffré, avec négociation de version du protocole.
4. Écran Android « Appareils » (chaînes de texte dans les ressources, au moins anglais et français), accessible depuis les réglages.
5. Côté PC : écoute dans l'app et en mode sans fenêtre ; interface minimale d'appairage.
6. Permissions Android et leur demande au bon moment.
7. Tests automatisés, dont un essai réel : le Pixel 7 s'appaire avec une instance PC en mode sans fenêtre et échange un message ; un
   appareil inconnu est refusé ; un appareil oublié ne peut plus se connecter.

## Choix techniques

À la charge du sous-agent : découverte, cryptographie et certificats, déroulé de l'appairage (code à comparer, QR code, autre), stockage
des clés des deux côtés, format des trames, versionnage du protocole, cycle de vie de la connexion sur Android. Les exposer dans « Notes du
sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans « Choix à vérifier avec
l'utilisateur en fin d'étape ».

## Hors périmètre

Le contenu des messages et la fusion (04), l'orchestration de la synchro et ses déclencheurs (07), la barre système (16).

## Conditions de succès

- Android vert : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` (images de référence du nouvel écran
  comprises).
- Tests de `:shared` et `:desktop` verts.
- Essai réel Pixel 7 ↔ PC réussi et décrit dans les notes (commandes pour le rejouer).

## Actions de l'utilisateur

Ouvrir les ports dans ufw si ce n'est pas fait (section « Pare-feu » de la spec). En fin d'étape, préparer une courte liste numérotée pour
que l'utilisateur fasse un appairage lui-même (Pixel 7 et app PC ouverte) : action et résultat attendu à chaque point.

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

### Ce qui a été fait (2026-11-11)

Le téléphone trouve le PC sur le réseau local, s'appaire avec lui (un code à six chiffres à comparer sur les deux écrans, à confirmer
sur les deux appareils), puis ouvre à la demande un canal chiffré que seul un appareil appairé peut ouvrir. Le canal porte des trames de
texte et d'octets. Rien n'est encore synchronisé : la 07 se branche dessus.

| Où | Contenu |
| --- | --- |
| `shared/src/jvmCommonMain/kotlin/com/klaver/notes/shared/transport/` | Le protocole, le même code pour Android et le PC : `TransportProtocol.kt` (constantes `SyncTransport`, trames, messages du transport, code d'appairage), `TlsChannel.kt` (TLS 1.3), `SyncServer.kt` (côté qui écoute), `SyncClient.kt` (côté qui appelle), `SyncConnection.kt` (canal ouvert), `PairingSession.kt` (appairage en attente des utilisateurs), `DeviceIdentity.kt` (clé de l'appareil, `Pkcs12IdentityStore`), `SelfSignedCertificate.kt`, `PairedDevices.kt` (`PairedDevice`, `PairedDeviceStore`, `FilePairedDeviceStore`), `ServiceAdvert.kt` (ce que l'appareil annonce) |
| `desktop/src/main/kotlin/com/klaver/notes/desktop/sync/` | `SyncService.kt` (écoute, annonce, état pour l'interface, avec ou sans fenêtre), `MdnsResponder.kt` et `DnsMessage.kt` (annonce mDNS), `ControlSocket.kt` (commandes `--control`), `DevicesScreen.kt` (écran minimal) ; `Strings.kt` (textes en anglais et en français) ; options dans `LaunchOptions.kt`, branchement dans `Main.kt` et `App.kt` |
| `android/src/main/java/com/klaver/notes/data/sync/transport/` | `SyncDevices.kt` (identité, appareils appairés, client ; fourni par Koin), `AndroidKeystoreIdentityStore.kt`, `DeviceDiscovery.kt` (`NsdDeviceDiscovery`), `NetworkPermissions.kt` |
| `android/…/presentation/` | `activity/main/fragment/DevicesFragment.kt`, `viewmodel/main/fragment/DevicesViewModel.kt`, `res/layout/{fragment_devices,item_device,dialog_pairing}.xml`, ligne « Appareils » dans les réglages (`fragment_settings.xml`, `SettingsFragment.setupDevices`), destination `Devices` de `navigation.xml`, textes `sync_*` (anglais et français) |
| `android/src/debug/` | `SyncDebugReceiver` : envoi d'un texte à l'appareil appairé depuis adb (builds debug seulement) |

### Le protocole, en bref

1. **Découverte.** Le PC annonce le service DNS-SD `_notes-sync._tcp` par mDNS (5353/udp) : instance nommée par l'identité de l'appareil,
   enregistrement TXT `id`, `name`, `kind`, `v` (version du transport), `min` (plus vieille version parlée), port 47231. Le téléphone le
   cherche avec `NsdManager`, seulement quand l'écran « Appareils » est affiché. Ce que l'annonce dit n'est jamais cru sur parole : c'est
   la clé vérifiée à l'ouverture du canal qui dit qui répond. Si le réseau cache le PC, « Ajouter par adresse » sur le téléphone.
2. **Canal.** TCP 47231, TLS 1.3 seulement, chaque appareil présente un certificat de sa propre clé (EC P-256, signé par lui-même) et
   doit prouver qu'il la possède (authentification mutuelle). Aucune autorité : la confiance vient de l'appairage, qui retient la **clé
   publique** de l'autre. L'identité d'un appareil est dérivée de sa clé (32 caractères hexadécimaux, les 128 premiers bits du SHA-256
   de la clé publique) : elle ne peut être ni choisie ni empruntée. C'est le `device` de `SyncHello` et l'`origin` de la 03.
3. **Premier message de chaque côté** (`hello`) : versions du transport parlées (`version`, `oldest`), nom et type de l'appareil, ce que
   veut celui qui appelle (`PAIR` ou `CONNECT`), et dans la réponse un éventuel refus (`VERSION`, `UNPAIRED`, `PAIRING_CLOSED`, `BUSY`).
   Version retenue : la plus haute que les deux parlent (`SyncTransport.agreeOnVersion`) ; aucune en commun → refus `VERSION`, l'app
   propose une mise à jour. Les propriétés inconnues sont ignorées, un refus inconnu se lit `OTHER`.
4. **Appairage** (`PAIR`, accepté seulement quand l'écran « Appareils » du PC est ouvert, un seul à la fois) : le téléphone envoie
   l'empreinte d'un nombre aléatoire, le PC répond par le sien, le téléphone révèle le sien ; les deux calculent le même code à six
   chiffres à partir des deux clés et des deux nombres. L'utilisateur compare et confirme **sur les deux appareils** ; alors seulement
   chacun enregistre la clé de l'autre. Quelqu'un placé entre les deux appareils montrerait une clé différente à chacun, donc deux codes
   différents ; l'ordre des messages (engagement avant révélation) l'empêche de choisir ses nombres pour rendre les codes égaux : une
   chance sur un million, et l'échec se voit. Sans réponse en deux minutes, l'appairage est abandonné.
5. **Ensuite** (`CONNECT`) : le téléphone vérifie pendant la poignée de main TLS que le PC a la clé retenue (sinon
   `WrongDeviceException`, rien n'est envoyé) ; le PC refuse toute clé qu'il n'a pas appairée (`UNPAIRED`). Le canal est alors remis à
   l'application : trames de texte et d'octets, entières et dans l'ordre.
6. **Trames** : 1 octet de type, 4 octets de longueur (16 Mio au plus), contenu. Types : message du transport (JSON), texte (UTF-8),
   octets, « toujours là » et sa réponse, fermeture. Un appareil qui n'a rien envoyé depuis 15 s envoie un « toujours là » ; un canal sur
   lequel rien n'arrive pendant 45 s est déclaré perdu.
7. **Oubli** : le PC qui oublie un téléphone ferme son canal et refuse les suivants ; il le lui dit s'il est connecté (`unpair`), sinon
   le téléphone l'apprend au canal suivant (refus `UNPAIRED`) et retire l'appairage de sa liste. Le téléphone qui oublie un PC le lui
   dit s'il est joignable, pour que le PC l'oublie aussi.

Les contenus échangés ne sont jamais écrits dans les journaux (seulement le type et la taille des trames).

### Choix retenus, options écartées, risques

1. **Qui écoute, qui appelle.** Le PC écoute, le téléphone appelle toujours, pour l'appairage comme pour la synchro : Android ne laisse
   pas une app écouter quand elle est fermée, et la spec refuse le service permanent. Une connexion ouverte par le téléphone sert dans les
   deux sens (le PC y pousse ses changements tant que Notes est ouverte). Le PC s'annonce, le téléphone cherche ; le PC ne cherche pas
   les téléphones (il n'aurait rien à en faire). *Écarté* : un appairage lancé depuis le PC (le téléphone devrait écouter).
2. **Découverte : mDNS / DNS-SD.** Côté Android, `NsdManager` (service du système, rien à embarquer, pas de verrou Wi-Fi à tenir), actif
   seulement quand l'écran est affiché. Côté PC, un petit répondeur mDNS écrit pour l'app (`MdnsResponder`, environ 350 lignes avec le
   codage DNS) : il répond aux questions sur le service, l'annonce au démarrage et quand une adresse change, dit au revoir à l'arrêt.
   Il cohabite avec Avahi (et avec kdeconnectd, qui parle aussi mDNS) : son socket est lié au groupe multicast lui-même
   (`224.0.0.251:5353`), il ne reçoit donc que ce qui est envoyé au groupe et ne prend rien au démon ; il annonce un nom d'hôte à lui
   (`notes-<début de l'identité>.local`), aucun conflit de nom avec celui qu'Avahi annonce pour le laptop. Vérifié avec
   `avahi-browse -rt _notes-sync._tcp`. *Écartés* : JmDNS (dépendance de plus, et il réclame le nom d'hôte de la machine, ce qui entre
   en conflit avec Avahi) ; passer par Avahi (D-Bus : une bibliothèque de plus ; `avahi-publish` : dépend d'un paquet installé, et rien
   si Avahi ne tourne pas) ; une diffusion UDP maison (un port de plus à ouvrir dans ufw). *Limites* : IPv4 seulement ; l'annonce part
   aussi sur les ponts Docker du laptop (sans effet) ; certains réseaux Wi-Fi bloquent le multicast entre clients, d'où « Ajouter par
   adresse ».
3. **Chiffrement : TLS 1.3 de la plateforme** (JSSE sur le PC, Conscrypt sur Android), authentification mutuelle par certificats
   auto-signés, confiance par clé retenue à l'appairage (ce que fait KDE Connect). Aucune bibliothèque ajoutée. *Écartés* : un protocole
   chiffré maison (Noise et autres : du code cryptographique à écrire et à maintenir) ; TLS avec clé partagée ou clés publiques nues
   (pas dans JSSE). Ni l'API publique du JDK ni celle d'Android ne savent écrire un certificat : `SelfSignedCertificate` en écrit un en
   DER (une centaine de lignes, X.509 v3 sans extension), la signature est faite par la plateforme et le résultat est relu par elle
   avant usage. Sur Android le Keystore signe lui-même le certificat de sa clé. Les dates et le nom du certificat ne servent à rien
   (seule la clé compte) : pas d'expiration à gérer.
4. **Appairage : code à comparer**, avec engagement (schéma de la « comparaison numérique » du Bluetooth). *Écartés* : le code dérivé
   seulement des deux clés (KDE Connect l'a fait longtemps) : un attaquant actif sur le Wi-Fi peut fabriquer des clés jusqu'à obtenir
   le même code des deux côtés (un million d'essais, quelques secondes) ; un QR code (caméra et bibliothèque de lecture côté Android,
   génération côté PC, et inutilisable sans fenêtre) ; un code à taper (plus lent, n'apporte rien de plus ici).
5. **Demandes d'appairage acceptées seulement quand l'écran « Appareils » du PC est ouvert** (ou après `--control "pairing open"`) :
   personne sur le réseau ne peut faire surgir des questions à l'écran. Un seul appairage à la fois.
6. **Stockage des clés.** Android : la clé privée naît dans l'**Android Keystore** et n'en sort jamais (ni l'app ni une sauvegarde ne
   peuvent la lire) ; les appareils appairés (clés publiques, noms) sont dans `files/sync/devices.json`, exclu des sauvegardes Android
   (`data_rules.xml`, `backup_content.xml`) : restaurée sur un autre téléphone, l'app a une autre identité et se réappaire. PC :
   `sync/identity.p12` dans le dossier de données, droits `rw-------` (comme une clé SSH ou la clé de KDE Connect), et
   `sync/devices.json`. La 06 pourra mettre la clé du PC sous la même protection que la base si elle en crée une.
7. **Un canal par appareil** : un nouveau canal du même appareil ferme l'ancien (le téléphone a changé de réseau et l'ancien est mort
   sans que le PC le sache encore).
8. **Cycle de vie sur Android** : aucun service, aucune écoute. L'écran « Appareils » cherche tant qu'il est affiché et vérifie chaque
   appareil appairé en ouvrant un canal, le temps d'un aller-retour (« Disponible », « Introuvable sur ce réseau », « Mets Notes à
   jour… »). Le téléphone retient la dernière adresse où il a joint le PC : la 07 peut ouvrir un canal sans relancer la découverte
   (`SyncClient.connect(device)`), et la relancer si l'adresse ne répond plus.
9. **Commandes pour l'app sans fenêtre** (`--control`, socket Unix du dossier de données) : c'est ainsi que les scripts répondent à un
   appairage, et la garantie d'une seule app par dossier de données (le reste de « une seule instance » est à la 16).
10. **Emplacement du code commun** : `shared/src/jvmCommonMain`, compilé par les deux cibles (`jvm` et `android`). Kotlin n'a pas de
    source set partagé entre une cible JVM et une cible Android seulement ; `commonMain` ne voit pas le JDK. Les tests correspondants
    sont dans `shared/src/jvmCommonTest` et tournent sur les deux cibles.

Risques connus :

- **Appairage à moitié fait** : si le réseau coupe juste entre les deux confirmations, un appareil peut avoir enregistré l'autre et pas
  l'inverse. Sans danger (le canal est refusé `UNPAIRED`, le téléphone retire l'appairage et le PC garde une ligne à oublier), il suffit
  de recommencer.
- **Permissions réseau sur le téléphone** : voir « Permissions » ci-dessous ; sur le système du Pixel 7 de test, la permission Réseau
  est restée coupée après la mise à jour de l'app.
- **Clé du PC en clair dans un fichier** protégé par les seuls droits Unix : quelqu'un qui lit les fichiers de la session peut se faire
  passer pour ce PC auprès du téléphone (il lit aussi bien la base de notes tant que la 06 ne l'a pas chiffrée).
- **Un certificat écrit par l'app** : c'est du codage, pas de la cryptographie, mais un autre empilement TLS pourrait être plus strict
  que JSSE et Conscrypt (aucun n'est prévu).
- **Trames en mémoire** : une trame fait 16 Mio au plus et jusqu'à 32 Mio de trames reçues attendent en mémoire ; au-delà l'émetteur
  est ralenti. Les fichiers se découpent (`SyncTransport.FILE_CHUNK_BYTES`, 256 Kio conseillés).

### Interface pour la 07 (et la 06, la 16)

Tout est dans le paquet `com.klaver.notes.shared.transport` (`:shared`, cibles Android et JVM). Les appels bloquent : jamais sur le fil
principal (`Dispatchers.IO`). Aucune coroutine dans `:shared` : la 07 enveloppe comme elle veut.

- **Le canal** : `SyncConnection`.
  - `sendText(text)` : un message de la 04 (`SyncFormat.encode(message)`) ; `sendBytes(bytes, offset, length)` : un morceau de pièce
    jointe, après son `SyncAttachmentData`. N'importe quel fil peut envoyer, les trames ne se mélangent pas.
  - `receive()` : la trame suivante, `Frame.Text(text)` ou `Frame.Binary(bytes)` ; `null` quand le canal a été fermé exprès par l'un
    des deux côtés ; `IOException` quand il est perdu (réseau coupé, autre appareil disparu ou muet depuis 45 s). `receive(timeoutMillis)`
    lève `SocketTimeoutException` sans fermer le canal.
  - `peer` : `PeerDevice(id, name, kind, publicKey)` ; **`peer.id` est le `device` de `SyncHello` et l'`origin` à passer à
    `applyRemoteChanges`** (stable tant que l'app n'est pas réinstallée). `version` : version du transport retenue.
  - `onClose { error -> }` : appelé une fois, `null` si fermé exprès, la raison si perdu. `isOpen`, `ping()`, `close()`.
  - Tailles : une trame fait au plus `SyncTransport.MAX_FRAME_BYTES` (16 Mio) : découper les `SyncChanges` en lots (`more`) et les
    fichiers en morceaux de `SyncTransport.FILE_CHUNK_BYTES`. Les trames reçues attendent en mémoire jusqu'à `MAX_QUEUED_BYTES`
    (32 Mio), au-delà l'émetteur est ralenti : lire au fur et à mesure.
- **Côté PC** : `SyncService` (`desktop/…/sync/SyncService.kt`) possède le `SyncServer`. Remplacer
  **`SyncService.connectionHandler`** (aujourd'hui `EchoHandler`, qui renvoie les trames reçues : à supprimer avec la commande
  `received`) : il est appelé sur un fil réservé au canal chaque fois qu'un téléphone appairé ouvre un canal, et peut y dérouler toute
  la session. `SyncService.connection(id)` rend le canal ouvert d'un appareil (pour pousser un changement local). La perte du canal :
  `receive()` ou `connection.onClose`. `SyncService.state` (`StateFlow<SyncState>`) donne les appareils appairés et connectés à
  l'interface. Un nouveau canal du même appareil ferme l'ancien.
- **Côté Android** : `SyncDevices` (Koin, `single`) : `paired` (`PairedDeviceStore` : `all()`, `get(id)`, `addListener`), `client`
  (`SyncClient`), `local` (`LocalDevice`, `local.id` = identité de ce téléphone), `discovery`. Ouvrir un canal :
  `syncDevices.client.connect(device)` (dernière adresse connue, `device.host` / `device.port`) ou `connect(device, address)` avec une
  adresse trouvée par `syncDevices.discovery.start { devices -> … }` (`DiscoveredDevice(advert, host, port)`, `advert.id` = identité).
  Erreurs : `RefusedException(Refusal.UNPAIRED)` → l'autre appareil a oublié ce téléphone : retirer l'appairage
  (`paired.remove(id)`) et ce que la synchro garde pour lui ; `RefusedException(Refusal.VERSION)` → proposer une mise à jour ;
  `WrongDeviceException` → un autre appareil répond à cette adresse (relancer la découverte) ; toute autre `IOException` →
  injoignable. Avant tout appel réseau, `NetworkPermissions.missing(context)` doit être vide (une tâche de fond ne peut rien demander :
  elle abandonne). La découverte ne doit tourner que le temps de trouver l'appareil (`stop()` ensuite).
- **Oubli d'un appareil** : `PairedDeviceStore.addListener` prévient des deux côtés ; la 07 y supprime les bases de fusion et les
  repères de l'appareil disparu. L'écran Android appelle `SyncClient.forget(device)`, le PC `SyncService.forget(id)`.
- **Écran « Appareils » Android** (tâche 5 de la 07 : heure de la dernière synchro, erreurs) : `DevicesViewModel.check` ouvre aujourd'hui
  un canal juste pour vérifier que l'appareil répond (`connect` puis `ping`) ; quand la 07 tiendra un canal ouvert, l'état de la ligne
  (`DeviceStatus`, `PairedDeviceUi`) est à tirer de son moteur plutôt que d'un second canal (un second canal fermerait le premier côté
  PC, voir « un canal par appareil »).
- **Versions** : `SyncTransport.VERSION` (transport) est indépendante de `SyncFormat.VERSION` (messages). Un changement que l'ancien
  code ne peut pas ignorer monte `VERSION` ; `OLDEST_VERSION` monte quand le nouveau code cesse de parler l'ancienne version.
- **Pour la 06** : la clé du PC est dans `<données>/sync/identity.p12` (`Pkcs12IdentityStore`, interface `IdentityStore`) ; si la 06
  protège une clé de base par le trousseau du bureau, la même protection peut envelopper ce fichier.
- **Pour la 16** : le canal de commandes (`ControlSocket`) refuse déjà une seconde app sur le même dossier de données (code de sortie
  4) ; « ouvrir la fenêtre existante » peut devenir une commande de plus. L'écran `DevicesScreen` est à replacer dans les réglages
  (14) ; ses textes (`Strings.kt`) sont à reprendre par les traductions générées de la 08.

### Permissions Android

- `INTERNET` et `ACCESS_LOCAL_NETWORK` sont déclarées dans le manifeste ; `ACCESS_NETWORK_STATE` reste retirée (inutile).
- **`ACCESS_LOCAL_NETWORK`** (Android 17) : demandée quand l'utilisateur ouvre l'écran « Appareils », une fois par ouverture. Refusée :
  une ligne « Notes a besoin de l'accès au réseau local… / Autoriser » la redemande, puis ouvre les réglages de l'app quand Android ne
  pose plus la question. **Constat sur le Pixel 7 (Android 17, app ciblant l'API 36)** : sans elle, la découverte du système refuse de
  démarrer (`NsdManager`, erreur 7) ; elle est donc demandée dès qu'elle existe (API 37 et plus), sans attendre que l'app cible
  l'API 37.
- **`INTERNET`** : sur le système du Pixel 7 de test (build `userdebug` maison, où le réseau se coupe app par app comme sur
  GrapheneOS), c'est une permission que l'utilisateur donne ou retire. **Après la mise à jour de l'app qui l'ajoute, elle est restée
  coupée** : la découverte échouait (erreur 0) et le système répond à l'app qu'elle a la permission, donc l'app ne peut ni le voir ni
  la demander. L'écran affiche alors « Notes ne peut pas chercher sur le réseau local… / Ouvrir les réglages de l'app ». Pour l'essai,
  elle a été donnée par adb (`pm grant com.klaver.notes android.permission.INTERNET`). **Sur le Pixel 9a, il faudra l'activer à la main
  après la mise à jour** (Réglages › Applications › Notes › Autorisations › Réseau), si son système est le même.

### Tests automatisés

| Où | Classe | Ce qui est vérifié |
| --- | --- | --- |
| `shared/src/jvmCommonTest` (JVM **et** Android) | `TransportTest` (22) | Deux appareils sur l'interface de bouclage, avec le vrai TLS : même code des deux côtés et rien d'enregistré avant les deux confirmations ; refus d'un côté ou de l'autre ; appairage fermé, déjà en cours, laissé sans réponse ; échange de textes et d'octets dans les deux sens (message de 5 Mo, fichier en morceaux, ordre) ; trames envoyées avant la fermeture bien reçues ; **appareil inconnu refusé** ; identité empruntée sans la clé refusée ; **appareil oublié par le PC : canal fermé, puis refusé** ; appareil oublié par le téléphone : oublié aussi par le PC ; autre appareil à l'adresse d'un appareil appairé non cru (`WrongDeviceException`) ; aucune version commune refusée ; appareil d'une version plus récente accepté, messages et trames inconnus ignorés ; ce qui n'est pas Notes abandonné ; appareil muet déclaré perdu ; canal inactif gardé ouvert ; fermeture signalée aux deux côtés ; fermeture qui n'attend pas un appareil qui continue d'envoyer ; nouveau canal qui remplace l'ancien ; nom de l'appareil suivi |
| | `TransportProtocolTest` (7) | Format des trames sur le fil, trames trop longues ou coupées, messages du transport tolérants aux ajouts, code d'appairage (dépend des deux clés et des deux nombres, bien réparti), noms venus du réseau assainis, annonce du service |
| | `DeviceIdentityTest` (7) | Certificat relu par la plateforme et signé par sa clé, identité tirée de la clé, identité créée une fois dans un fichier `rw-------`, appareils appairés gardés dans un fichier (relecture, version plus récente, fichier illisible) |
| `desktop/src/test` | `MdnsServiceTest` (10) | Codage DNS (écriture, lecture de noms compressés, paquets invalides), enregistrements annoncés, réponses aux questions, silence sur ce qui n'est pas le service ou déjà connu, réponse aux résolveurs simples |
| | `SyncServiceTest` (9) | La synchro de l'app dans le processus de test, un téléphone joué par `SyncClient` : identité gardée, appairage répondu par commandes et visible dans l'état, refus, échange de messages et état « connecté », inconnu refusé et oublié refusé (même après redémarrage), appareils gardés après redémarrage, port occupé signalé, commandes par le socket, seconde app refusée |
| | `SyncHeadlessTest` (1) | **L'app sans fenêtre dans un autre processus**, pilotée par `--control` comme par un script : appairage, échange d'un message dans les deux sens, inconnu refusé, oublié refusé, second lancement refusé (code 4), arrêt propre sur SIGTERM, et rien de ce qui est échangé dans le journal |
| | `DevicesScreenTest` (7), `NotesAppScreenshotTest` (+1) | Écran des appareils rendu hors écran, clair et sombre, anglais et français (6 images `desktop/src/screenshots/Devices_*.png`) ; boutons ; l'écran ouvre et referme l'appairage |
| | `LaunchOptionsTest` (+1) | Nouvelles options |
| `android/src/test` | `DevicesViewModelTest` (15) | Le téléphone (Robolectric) face à un PC qui écoute vraiment sur l'interface de bouclage (`SyncServer`) : découverte seulement quand l'écran est affiché, appairage complet, refus, annulation, appairage fermé, adresse tapée à la main, appareil injoignable, version incompatible, oubli (le PC oublie aussi), appareil qui a oublié le téléphone retiré et signalé |
| | `DevicesScreenTest` (7) | L'écran lui-même, avec ses images de référence (`android/src/screenshots/DevicesScreenTest/`, 11 images) : appairer puis oublier, refus, annulation, ajout par adresse, découverte refusée par le système, français et sombre, ouverture depuis les réglages |
| | `NetworkPermissionsTest` (1) | Permissions demandées selon la version d'Android |

Les tests du PC n'annoncent rien sur le réseau (`--no-discovery`) et écoutent sur un port libre (`--sync-port 0`) de l'interface de
bouclage ou de la machine ; l'annonce mDNS réelle a été vérifiée à la main (`avahi-browse`, puis le Pixel 7).

### Essai réel Pixel 7 ↔ PC (2026-11-11)

App PC sans fenêtre sur le laptop (192.0.2.10), build debug sur le Pixel 7 (192.0.2.20, Android 17), même Wi-Fi, règles ufw en
place. Résultats :

1. **Découverte** : `avahi-browse -rt _notes-sync._tcp` voit le service sur `$WIFI_IFACE` (adresse, port 47231, `name=laptop`) ; sur le
   Pixel 7, « laptop — Tap to pair » apparaît sous « Nearby devices » en une à deux secondes.
2. **Appairage** : le téléphone affiche « Pair with laptop » et un code à six chiffres, `--control status` donne le même code ; un mauvais
   code est refusé par la commande (`error: no pairing with this code`) ; « Pair » sur le téléphone (« Waiting for the other device… »)
   puis `pairing accept <code>` sur le PC → `PAIRED` des deux côtés, message « Paired with laptop », « laptop — Available ». La clé du
   téléphone vient de l'Android Keystore (TLS 1.3 entre Conscrypt et la JVM du PC) ; son identité est restée la même après les mises à
   jour de l'app.
3. **Échange d'un message** : `SyncDebugReceiver` envoie `bonjour-du-Pixel-7` ; journal du PC : « Trame de texte reçue de « Pixel 7 » :
   18 caractères » ; `--control received` rend `["bonjour-du-Pixel-7"]` ; le téléphone reçoit la réponse `echo:bonjour-du-Pixel-7`.
4. **Oubli et refus** : `--control "forget <identité>"` ; le téléphone qui réessaie est refusé (`RefusedException: UNPAIRED`, journal du
   PC : « Appareil refusé (UNPAIRED) : « Pixel 7 » ») ; à la réouverture de l'écran, le téléphone retire « laptop » de ses appareils
   appairés et le remet sous « Nearby devices ». Pour le PC, ce téléphone oublié est un appareil inconnu : c'est le même refus.
5. **Avec la fenêtre** : app PC lancée avec `--devices`, le Pixel 7 s'appaire (réponse du PC donnée par `--control`), la capture de la
   fenêtre montre « Pairing done » et « Pixel 7 » sous « Paired devices » ; à la fermeture, la synchro s'arrête proprement.

Pour le rejouer (le téléphone doit être sur le même Wi-Fi ; `D` est un dossier de données d'essai) :

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew assembleDebug :desktop:launcher
adb -s $PIXEL7_SERIAL install -r android/build/outputs/apk/debug/Notes-*.apk
D=/tmp/notes-essai; PC="desktop/build/launcher/notes-desktop --data-dir $D --control"
desktop/build/launcher/notes-desktop --headless --data-dir $D &          # écoute sur 47231 et s'annonce
avahi-browse -rt _notes-sync._tcp                                         # le service est visible
# Téléphone : ouvrir Notes directement sur l'écran « Appareils »
ID=$(grep -rh "^int id Devices " android/build/intermediates/runtime_symbol_list/debug/*/R.txt | awk '{print $4}')
adb -s $PIXEL7_SERIAL shell am start -n com.klaver.notes/.presentation.activity.main.MainActivity \
    --ei notallyx.intent.extra.FRAGMENT_TO_OPEN $((ID))
$PC "pairing open"
adb -s $PIXEL7_SERIAL shell input tap 540 747                             # la ligne « laptop » (ou la toucher)
$PC status                                                                # "pairing":{"name":"Pixel 7","code":"……"}
adb -s $PIXEL7_SERIAL shell input tap 842 1472                            # « Pair » sur le téléphone
$PC "pairing accept <code>"; $PC "pairing close"; $PC status              # "devices":[{"name":"Pixel 7",…}]
adb -s $PIXEL7_SERIAL shell am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver \
    -a com.klaver.notes.debug.SYNC_SEND --es text "bonjour"
adb -s $PIXEL7_SERIAL logcat -d -s NotesSyncDebug                         # answer: text "echo:bonjour"
$PC received                                                              # ["bonjour"]
$PC "forget <identité du téléphone donnée par status>"
adb -s $PIXEL7_SERIAL shell am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver \
    -a com.klaver.notes.debug.SYNC_SEND --es text "encore"                # logcat : RefusedException … UNPAIRED
kill -TERM %1                                                             # arrêt propre de l'app PC
```

Sur ce téléphone, il a fallu une fois `adb -s $PIXEL7_SERIAL shell pm grant com.klaver.notes android.permission.INTERNET` (voir
« Permissions Android »). À la fin de l'essai : téléphone non appairé, aucune app PC lancée, dossiers d'essai supprimés, rotation
automatique du Pixel 7 remise.

### Problèmes rencontrés

- **Appuis fantômes sur le Pixel 7.** L'écran tactile du téléphone (`fts_ts`, `/dev/input/event4`) envoie de lui-même des appuis très
  brefs (8 ms), toujours vers (695, 765), plusieurs fois par minute (vu avec `adb shell getevent -lt /dev/input/event4`, téléphone posé,
  sans y toucher ; ce ne sont pas des appuis injectés par adb). Conséquences pendant l'essai : la première note de la liste s'ouvrait
  toute seule, et la ligne « laptop » de l'écran « Appareils », qui tombe à cet endroit, lançait des appairages. Les essais par script
  doivent en tenir compte (ne rien conclure d'un écran qui change tout seul).
- **Permissions** : `INTERNET` coupée après la mise à jour sur ce système, `ACCESS_LOCAL_NETWORK` exigée par la découverte dès
  Android 17 (voir « Permissions Android »).
- **Appairage qui échouait d'un côté une fois sur dix dans les tests** : l'appareil qui recevait la confirmation de l'autre pendant
  qu'il envoyait la sienne pouvait conclure et fermer avant que la sienne parte. Corrigé (`PairingSession.answer` : la réponse ne
  compte qu'une fois envoyée) ; 15 passages de `TransportTest` de suite sans échec.
- **Test d'images existant qui dépendait de l'ordre** : `ScreenshotTests.redesignHome` capturait la recherche (`15_search.png`) sans
  attendre ses notes, lues sur un autre fil. Le résultat dépendait de la vitesse du moment : l'image de référence sombre montrait les
  notes, la claire montrait l'écran vide. Avec la nouvelle classe de tests exécutée juste avant, la variante sombre échouait à chaque
  passage complet. Le test attend maintenant les notes (en temps réel) et `redesign_light/15_search.png` a été réenregistrée avec les
  notes, comme la sombre. Vérifié dans les deux ordres d'exécution.
- **Arrêt de l'app PC avec fenêtre** (défaut déjà présent avant cette sous-étape, vu en fermant la synchro à l'arrêt) : après la
  fermeture de la fenêtre, le processus restait bloqué environ une fois sur deux (4 sur 8, avec ou sans synchro), et le code de sortie 1
  d'une capture ratée n'était jamais rendu. Cause, lue avec gdb sur un processus bloqué : Compose arrête le processus dès la fermeture ;
  le fil d'AWT traite encore la destruction de la fenêtre dans Xlib, verrou de l'affichage tenu, la JVM le fige, et la bibliothèque
  OpenGL attend ce verrou en se déchargeant. `Main.kt` arrête maintenant lui-même : synchro fermée, `Toolkit.sync()`, 500 ms d'attente,
  puis sortie avec le bon code. 12 lancements sur 12 se terminent. C'est une attente, pas une garantie : à garder en tête pour la 16.
- **La fenêtre de capture prenait le clavier** de l'utilisateur à chaque lancement (signalé par l'utilisateur pendant la session) :
  avec `--capture`, la fenêtre s'ouvre maintenant sans prendre le focus.
- `uiautomator dump` laisse parfois un ancien fichier quand il échoue : supprimer `/sdcard/ui.xml` avant chaque dump.
- **Dossiers temporaires restés** : un test du PC (`SyncServiceTest.aPortAlreadyTakenIsToldNotThrown`) ne supprimait pas son dossier ;
  corrigé dans le commit suivant. Sept dossiers `/tmp/notes-sync-test2<chiffres>` (une clé d'essai chacun, rien d'autre) sont restés :
  leur suppression a été refusée par le garde-fou de la session, ils partiront au prochain nettoyage de `/tmp` ou à la main.

### Vérifications

Commande (JBR) : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
:desktop:verifyRoborazziJvm --continue` → **BUILD SUCCESSFUL (11 min 26 s)** : Android **737 tests** (714 avant, 23 nouveaux), `:shared`
**160 tests sur la JVM et 160 sur Android** (124 avant), `:desktop` **41 tests** (12 avant), `ktfmtCheck` vert sur les trois modules,
images de référence Android et desktop vérifiées.

Images de référence : nouvelles `android/src/screenshots/DevicesScreenTest/*.png` (11) et `desktop/src/screenshots/Devices_*.png` (6) ;
modifiées `ScreenshotTests/settings/01_page_01.png` et `01_page_02.png` (nouvelle section « Synchronisation ») et
`ScreenshotTests/redesign_light/15_search.png` (voir « Problèmes rencontrés »). Les autres images de `ScreenshotTests` ne sont pas
touchées.

### Ce que la suite doit savoir

- **08b (fusion avec la 08)** : ce que la 05 a ajouté à l'interface du PC tient en trois endroits : `desktop/…/sync/DevicesScreen.kt`
  (écran, composants Material provisoires, étiquettes de test `DevicesTags`), `desktop/…/Strings.kt` (tous les textes, anglais et
  français, fournis par `LocalStrings`) et `App.kt` (bouton « Appareils » en haut à droite de la fenêtre vide, paramètres `sync`,
  `strings`, `showDevices` de `NotesApp`). Les images `desktop/src/screenshots/Devices_*.png` seront à réenregistrer. `Main.kt` a
  changé aussi (arrêt, synchro, fenêtre de capture sans focus) : à garder tel quel dans la fusion.
- **Aucune dépendance ajoutée**, aucune version changée : `gradle/libs.versions.toml` et `settings.gradle.kts` ne sont pas touchés ;
  `shared/build.gradle.kts` gagne seulement les dossiers `jvmCommonMain` / `jvmCommonTest`.
- `android/translations.xlsx` est régénéré par le build avec les nouveaux textes (il est committé).
- Les tests Android qui ouvrent l'écran remplacent `SyncDevices` et `DeviceDiscovery` dans Koin (`DevicesScreenTest.testModule`) puis
  rechargent `syncModule` ; le contexte gardé par Koin est celui du premier test lancé, d'où le `context` du test passé à la main.
- Rien n'a été installé sur le laptop. `avahi-browse` (déjà présent) a servi à vérifier l'annonce.

### Statut

`done` côté sous-agent, commit `eb3e8916` « feat: transport et appairage entre le téléphone et le PC (découverte, canal chiffré, écran
Appareils) », suivi d'un commit « test: … » (dossier temporaire d'un test, ce statut), non poussés. Reste l'action de l'utilisateur ci-dessous (appairage à la main), que l'orchestrateur lui
transmet.

### Action de l'utilisateur : faire un appairage soi-même

Préparé pour être transmis tel quel. Le Pixel 7 a déjà le build debug de cette sous-étape, ses autorisations sont données
(`INTERNET` par adb, « appareils à proximité » à l'écran) et l'essai l'a laissé **non appairé**. Le Pixel 7 est en anglais ; l'app PC
suit la langue de la session (anglais sur ce laptop : les libellés anglais sont donnés, le français entre parenthèses).

1. **Sur le laptop**, lancer l'app PC avec un dossier de données d'essai, sur l'écran des appareils :
   `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --devices"`
   → une fenêtre « Notes » s'ouvre sur « Devices » (« Appareils ») : « Visible on the local network as “laptop” », et sous « Paired
   devices » : « No paired device ».
2. **Sur le Pixel 7**, ouvrir Notes, menu ⋮ › « Settings », descendre à la section « SYNCHRONISATION », toucher « Devices »
   → l'écran « Devices » s'ouvre ; sous « NEARBY DEVICES », la ligne « laptop — Tap to pair » apparaît en quelques secondes.
3. **Sur le Pixel 7**, toucher « laptop »
   → le téléphone affiche « Pair with laptop » et un code à six chiffres ; la fenêtre du PC affiche « “Pixel 7” asks to be paired »
   avec **le même code**.
4. **Sur le Pixel 7**, toucher « Pair » → « Waiting for the other device… ». **Sur le PC**, cliquer « Pair » (« Appairer »)
   → téléphone : le dialogue se ferme, message « Paired with laptop », et « laptop — Available » passe sous « PAIRED DEVICES » ;
   PC : « Pairing done », et « Pixel 7 » apparaît sous « Paired devices » (« Connected » un instant, le temps que le téléphone vérifie,
   puis « Not connected » : rien ne se synchronise encore).
5. **Oubli** : sur le PC, cliquer « Forget » (« Oublier ») en face de « Pixel 7 », puis « Forget » pour confirmer
   → le PC affiche de nouveau « No paired device ». Sur le Pixel 7, revenir en arrière puis rouvrir « Devices »
   → message « laptop has forgotten this phone: pair it again », et « laptop » revient sous « NEARBY DEVICES ».
6. Fermer la fenêtre du PC (le processus s'arrête en une seconde). Dire ce qui s'est passé à chaque point, ou seulement « tout est
   bon ».

À savoir pendant l'essai : **l'écran du Pixel 7 reçoit des appuis fantômes** (voir « Problèmes rencontrés »), à la hauteur de la
première ligne « laptop » : l'appairage peut se lancer tout seul au point 2. C'est sans danger (rien n'est appairé sans la
confirmation sur les deux appareils) ; « Cancel » le referme. Si rien n'apparaît sous « NEARBY DEVICES » : « Add by address », puis
`192.0.2.10` (adresse du laptop sur le Wi-Fi).

### Appairage par l'utilisateur (ajouté par l'orchestrateur)

Le 2026-11-11 vers 23 h, l'utilisateur a suivi la liste en six points (appairage Pixel 7 ↔ app PC avec fenêtre, codes identiques,
confirmation des deux côtés, oubli depuis le PC et message côté téléphone) : « tout est bon ».

## Questions pour l'utilisateur

Aucune question bloquante. Deux constats à lui transmettre (détail dans « Problèmes rencontrés ») :

1. **L'écran du Pixel 7 de test reçoit des appuis fantômes**, toujours au même endroit : à regarder avant les essais par script de la
   07 et de la 18 (nettoyer l'écran, changer de câble ou de chargeur, sinon prévoir un autre téléphone de test).
2. **Sur le système du Pixel 7, la permission Réseau de Notes est restée coupée après la mise à jour** qui ajoute `INTERNET`. Si le
   Pixel 9a a le même système, il faudra l'activer à la main après la mise à jour de Notes, sinon la synchro ne trouvera rien.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants (détail et options écartées dans « Notes du sous-agent ») :

1. **Le téléphone appelle toujours, le PC écoute et s'annonce** ; le PC ne cherche pas les téléphones et ne peut pas lancer un
   appairage. Conséquence de « pas de service permanent sur le téléphone ».
2. **Appairage par code à six chiffres à comparer, confirmé sur les deux appareils**, plutôt qu'un QR code ou un code à taper.
3. **Le PC n'accepte les demandes d'appairage que lorsque son écran « Appareils » est ouvert.** Où le changer :
   `SyncServer.pairingOpen`, posé par `App.kt` (écran) et la commande `pairing open`.
4. **Chiffrement par le TLS 1.3 de la plateforme, certificats auto-signés, confiance par la clé retenue à l'appairage** ; aucune
   bibliothèque ajoutée (ni BouncyCastle, ni JmDNS). Le certificat du PC est écrit par l'app (`SelfSignedCertificate`).
5. **Clé du téléphone dans l'Android Keystore** (jamais lisible, jamais sauvegardée) ; **clé du PC dans un fichier du dossier de
   données**, protégé par les droits du fichier seulement, en attendant la 06.
6. **Répondeur mDNS écrit pour l'app**, à côté d'Avahi, plutôt que de passer par Avahi.
7. **`ACCESS_LOCAL_NETWORK` demandée dès Android 17**, à l'ouverture de l'écran « Appareils », même si l'app cible encore l'API 36 :
   sans elle la découverte ne démarre pas sur le Pixel 7.
8. **Un appareil qui a oublié le téléphone est retiré tout seul de la liste du téléphone** (avec un message), au lieu d'y rester en
   erreur. Où le changer : `DevicesViewModel.forgottenBy`.

Mineurs :

9. Port et type de service : `47231/tcp`, `_notes-sync._tcp` ; identité d'un appareil = 32 caractères hexadécimaux tirés de sa clé
   (`deviceIdOf`). Nom de l'appareil : nom donné au téléphone dans Android (sinon son modèle) ; nom d'hôte pour le PC.
10. Délais : 15 s entre deux « toujours là », canal perdu après 45 s de silence, appairage abandonné après 2 minutes
    (`TransportTimings`). Trames de 16 Mio au plus.
11. Un seul canal par appareil : le nouveau ferme l'ancien.
12. Options de lancement du PC : `--sync-port`, `--no-discovery`, `--no-sync`, `--devices`, `--control "<commande>"` ; codes de
    sortie 3 (aucune app lancée pour `--control`) et 4 (dossier de données déjà utilisé par une autre app).
13. Écran PC minimal dans la fenêtre encore vide : un bouton « Appareils » en haut à droite ouvre l'écran ; thème Material provisoire
    (comme la 02). Demande d'appairage et confirmation d'oubli affichées dans la page, pas dans un dialogue.
14. Textes du PC dans `desktop/…/Strings.kt` (anglais et français, choisis selon la langue de la session) en attendant les traductions
    générées par la 08. Textes Android ajoutés en anglais et en français seulement (les 29 autres langues affichent l'anglais) ;
    le français tutoie, comme les textes récents de l'app (« Vérifie que ce code… »).
15. Écran Android : dans les réglages, nouvelle section « Synchronisation » entre « Restaurer » et « Confidentialité », ligne
    « Appareils » qui nomme les appareils appairés. Toucher un appareil appairé propose de l'oublier ; pas d'icône par appareil
    (ni Notes ni Commons n'en ont).
16. « Ajouter par adresse » sur le téléphone, pour les réseaux qui bloquent la découverte.
17. Récepteur `SyncDebugReceiver` dans les builds debug seulement (`android/src/debug/`), pour envoyer un texte depuis adb.
18. Côté PC, en attendant la 07, les trames reçues sont renvoyées telles quelles (`EchoHandler`) : à retirer par la 07.
19. `android/translations.xlsx` est régénéré par le build (tâche `exportTranslationsToExcel` déjà en place) et committé avec les
    nouveaux textes.
20. Images de référence : `settings/01_page_01.png` et `01_page_02.png` changent (nouvelle section) ; les autres images de
    `ScreenshotTests` n'ont pas été réenregistrées, sauf la suivante.
21. **Test existant modifié** : `ScreenshotTests.redesignHome` attend maintenant les notes de la recherche avant la capture, et
    `redesign_light/15_search.png` montre désormais les notes (comme la version sombre) au lieu de l'écran « Type to search your
    notes ». Sans cela le passage complet des tests échouait dès qu'une classe de tests s'exécutait juste avant.
22. **Arrêt de l'app PC avec fenêtre** : `Main.kt` ferme la synchro, attend 500 ms que la boîte à outils ait fini, puis arrête le
    processus avec le bon code (0, ou 1 si la capture a échoué), au lieu de laisser Compose l'arrêter aussitôt (blocage une fois sur
    deux). Où le changer : `letWindowSystemSettle` et `WINDOW_SETTLE_MILLIS`.
23. **Fenêtre de capture sans focus** : avec `--capture`, la fenêtre ne prend plus le clavier (demande de l'utilisateur pendant la
    session).
