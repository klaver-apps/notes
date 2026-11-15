# Appairage et transport (desktop et Android)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

L'app PC écoute sur **47231/tcp** et s'annonce sur le réseau local par mDNS (`_notes-sync._tcp`, 5353/udp), avec ou sans fenêtre ;
le téléphone appelle toujours. Pendant les essais qui n'ont pas besoin du téléphone : `--sync-port 0 --no-discovery` (port libre
choisi par le système, aucune annonce) ou `--no-sync` (aucun réseau).

```bash
# Sans fenêtre, comme les tests : port libre, pas d'annonce
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai --trial --sync-port 0 --no-discovery &

# Commandes envoyées à l'app déjà lancée avec ce dossier de données (code 0 : ok, 1 : refus, 3 : aucune app lancée) ;
# « pairing open », « pairing accept » et « data dump » ne sont acceptées que dans un dossier d'essai (--trial, sous-étape 23)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control status        # JSON : port, appairage en cours, appareils
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing open"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing accept 123456"   # le code affiché par status
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing reject"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "pairing close"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "forget <identité>"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "sync wait 30000"      # attend que les appareils connectés soient à jour

# Fenêtre ouverte sur l'écran « Appareils » (les demandes d'appairage ne sont acceptées que tant qu'il est ouvert)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --devices"
./gradlew :desktop:captureWindow -Pcapture.devices        # capture de cet écran (port libre, pas d'annonce)

# Vérifier l'annonce mDNS depuis le laptop (avahi-utils)
avahi-browse -rt _notes-sync._tcp
```

- **Pare-feu** : règles ufw de 47231/tcp et 5353/udp en place (spec, « Pare-feu ») ; un autre port demande l'accord de
  l'utilisateur. Par le câble, `scripts/sync-e2e.sh --usb` passe par `adb reverse` (port 47300) et ne dépend ni du Wi-Fi ni d'ufw.
- **Côté Android (build debug seulement)**, le récepteur `SyncDebugReceiver` (`android/src/debug`) fait par adb ce qu'un
  utilisateur ferait dans l'app (créer, modifier, supprimer une note, appairer, synchroniser, sauvegarder, tout lister) :
  `adb -s <série> shell am broadcast -n com.klaver.notes/.debug.SyncDebugReceiver -a com.klaver.notes.debug.SYNC --es do dump --es tag t1`,
  réponse dans `adb -s <série> shell run-as com.klaver.notes cat files/sync-debug/result.json`. Ouvrir directement l'écran
  « Appareils » : extra entier `notallyx.intent.extra.FRAGMENT_TO_OPEN` = `R.id.Devices` (valeur dans
  `android/build/intermediates/runtime_symbol_list/debug/*/R.txt`).
- **Permissions Android** : `INTERNET` et `ACCESS_LOCAL_NETWORK` (demandée à l'ouverture de l'écran « Appareils », dès l'API 37) ;
  sur un système où le réseau se coupe app par app, `INTERNET` peut rester coupée après une mise à jour (`pm grant` pour l'essai).
- Détails du protocole et de l'interface : `archive/app-linux-synchro/05-transport-appairage.md`.
