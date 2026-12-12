# 18 Tests de bout en bout

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 07, 11 à 17. Statut : tableau de la
> spec.

## Objectif

Une suite de scénarios automatisés Pixel 7 ↔ PC prouve que l'ensemble tient les critères d'acceptation de la spec, et l'utilisateur reçoit
une liste de vérifications finale. Les anomalies trouvées sont corrigées si elles sont petites et sûres, sinon décrites précisément.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier (surtout « Synchro attendue », « Critères d'acceptation globaux », « Environnement de test »)
3. Ce fichier, puis les notes de tous les sous-agents précédents (scripts d'essai de la 07, commandes de lancement)

## Contexte utile

- Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis, réinstallation propre comprise. Pixel 9a : jamais.
- L'app PC tourne avec un dossier de données isolé (règle 2) et, autant que possible, en mode sans fenêtre.
- Les scripts d'essai de la 07 sont la base : les compléter plutôt que les réécrire.

## Tâches

1. Partir d'une installation propre des deux côtés (Pixel 7 : désinstaller puis installer ; PC : dossier de données neuf), appairer.
2. Scénarios : notes et listes créées, modifiées, déplacées, supprimées de chaque côté ; étiquettes (dont renommage) ; pièces jointes
   (image, fichier, audio) ; notes masquées ; modifications simultanées ; app Android en arrière-plan, fermée, rouverte ; PC fenêtre
   fermée ; coupure réseau en pleine synchro ; sauvegarde restaurée sur un appareil synchronisé ; rappels.
3. Vérifier les critères d'acceptation globaux un par un ; tableau des résultats dans « Notes du sous-agent ».
4. Corriger les petites anomalies sûres (avec test) ; décrire les autres (`fichier:ligne`, scénario qui les reproduit).
5. Préparer la liste de vérifications de l'utilisateur.

## Hors périmètre

Refonte d'une partie : une anomalie lourde est décrite, pas corrigée.

## Conditions de succès

- Tous les tests du dépôt verts : Android (`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug`), `:shared`,
  `:desktop`.
- Suite de bout en bout rejouable par une commande documentée ; résultats notés.

## Actions de l'utilisateur

Préparer : APK installé sur le Pixel 7, app PC prête à lancer (commande), puis une liste numérotée couvrant l'usage réel (appairage,
écriture sur chaque appareil, listes, pièces jointes, notes masquées avec le mot de passe de session, synchro après fermeture de Notes, au
réveil du téléphone), avec action et résultat attendu à chaque point. S'arrêter et le rapporter.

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

### Ce qui a été fait (2026-11-13)

La suite de bout en bout est `scripts/sync-e2e.sh` (de la 07), complétée plutôt que réécrite : 22 scénarios, rejouables un par un.

| Fichier | Changement |
| --- | --- |
| `scripts/sync-e2e.sh` | 9 scénarios nouveaux (`listes`, `deplacement`, `simultane`, `fichier`, `sauvegarde`, `rappels`, `reouverture`, `coupure`, et `conflit` qui marche aussi par le câble), `masquees` dans les deux sens ; `--window` sur un bus D-Bus privé avec un faux Plasma et un faux serveur de notifications (jamais le bus de la session) ; `--big-files` ; `XDG_CONFIG_HOME` d'essai ; **le téléphone garde ses appairages** (avant : `unpair` oubliait tous les appareils, dont l'appairage « laptop » de l'utilisateur) et ses notes (les notes faites par le passage sont supprimées à la fin, avec leurs fichiers) ; état du PC d'essai lu par son identité (le téléphone peut avoir plusieurs appareils) ; Wi-Fi mesuré reconnu (la tâche de fond n'y tourne pas : attendu, la note part à l'ouverture) |
| `scripts/e2e-desktop/fake_plasma.py`, `fake_notifications.py` | Repris des sous-étapes 17 et 17b (scratchpad) ; le serveur de notifications prend l'adresse du bus en argument |
| `android/src/debug/…/SyncDebugReceiver.kt` (debug seulement) | `create` : `file` + `mime` (fichier joint), `folder`, `pinned`, lignes de liste « [x] » (cochée) ; `update` : `items`, `folder`, `hidden`, `pinned` ; `dump` : `documents` (empreinte des fichiers joints) ; `delete` fait comme l'app (alarmes retirées, fichiers supprimés) |
| `CLAUDE.md` | Commandes de la suite (`--usb --window`, 22 scénarios, ce que le script garde) |

Commande documentée (la suite complète, ~15 min, par le câble : ne dépend pas du Wi-Fi) :

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew assembleDebug :desktop:launcher && adb -s $PIXEL7_SERIAL install -r android/build/outputs/apk/debug/Notes-7.11.4.apk
scripts/sync-e2e.sh --usb --window          # ou --build à la place des deux lignes du dessus
scripts/sync-e2e.sh appairage listes rappels  # quelques scénarios ; en Wi-Fi sans --usb (port 47231)
```

Séparer les appareils par le câble (`conflit`, `coupure`) : retirer le renvoi `adb reverse` ne coupe pas un canal déjà ouvert
(essayé : le canal reste ouvert et les notes passent) ; le script refait donc la liaison adb du téléphone (`adb -s … reconnect`),
ce qui ferme le canal des deux côtés aussitôt, puis remet le renvoi. En Wi-Fi, c'est toujours le Wi-Fi du téléphone coupé.

### Réseau (mesuré avant les essais, 11:33)

Le Pixel 7 n'était connecté à aucun Wi-Fi (Wi-Fi de la maison hors de portée, connexion automatique désactivée pour le partage
de connexion où est le laptop) : sans réseau local, Notes ne cherche pas le PC, même par le câble. Connecté au partage de connexion en touchant le
réseau enregistré dans les réglages Wi-Fi (adb, `uiautomator dump` accepté) ; l'utilisateur l'a confirmé pendant l'étape et a
demandé de ne pas envoyer de gros fichiers en Wi-Fi. Mesures, 50 pings : laptop → 1.1.1.1 0 % de pertes, 78 ms en moyenne
(200 ms au plus) ; laptop → Pixel 7 0 %, 49 ms (312 ms au plus) ; Pixel 7 → laptop 0 %, 36 ms (193 ms au plus). Avant la
passe en Wi-Fi (20 pings) : 0 % de pertes dans les deux sens. Réseau mesuré (`Metered hint: true`).

### Résultats

| Passage | Scénarios | Résultat |
| --- | --- | --- |
| `--usb --window` (app PC en fond, fenêtre fermée, faux bureau) | les 22 | **102 vérifications, 0 échec** |
| `--usb` (app PC sans fenêtre), premier passage | les 22 | 2 défauts du script trouvés (ci-dessous), corrigés, rejoués |
| Wi-Fi, port 47231, sans gros fichier ni coupure du Wi-Fi | 19 (sans `conflit`, `app-tuee`, `coupure`) | **84 vérifications, 0 échec** |

Chaque vérification en direct passe en 0 à 2 s. Points marquants : liste créée et changée de chaque côté (ordre, sous-tâches,
coches) identique de l'autre ; conflit pendant une séparation et note ouverte des deux côtés en même temps : les deux
modifications des deux côtés ; sauvegarde du PC restaurée sur le PC synchronisé : `{"inserted":2,"duplicates":32}` (la note
supprimée depuis et l'ancienne version de la note modifiée reviennent comme notes nouvelles, rien de supprimé ni de doublé sur le
téléphone, la note modifiée n'est pas remplacée) ; sauvegarde du téléphone restaurée sur le téléphone : 0 note ajoutée, rien de
changé sur le PC ; rappel du téléphone notifié par le PC **à la seconde** (faux serveur : application « Notes », titre, actions
`default` et `open`), une seule fois ; rappel du PC : alarme posée sur le téléphone, retirée quand la note est supprimée sur le
PC ; coupure en plein envoi (120 Mo, coupé à ~14 Mo) : morceau gardé, envoi repris où il s'était arrêté, même empreinte ; app
tuée en plein envoi (60 Mo) : même chose ; aucune notification ni service au premier plan sur le téléphone.

Défauts trouvés au premier passage (du script, pas de l'app) :

1. `simultane`, première version : la modification du téléphone était perdue. Cause : la commande d'essai du PC `note update`
   réécrit la note entière (lue puis écrite par deux lancements du lanceur, ~1 s) ; la modification du téléphone arrivée entre les
   deux était écrasée. L'éditeur du PC, lui, fusionne (`EditorStore.save`) et tient la note (`database.editing`) : le scénario fait
   maintenant ce que font les deux éditeurs (note tenue des deux côtés, modifiée, refermée en même temps) et passe. Les commandes
   d'essai `note update` du PC et `update` / `append` du téléphone ne fusionnent pas : à ne pas prendre pour l'éditeur.
2. `rappels` : l'alarme restait après `phone delete` (le récepteur de debug supprimait la note sans retirer ses alarmes, ce que
   l'app fait). Le scénario supprime maintenant sur le PC (le téléphone retire l'alarme en recevant la suppression :
   `AndroidSyncStore.afterWrites`) et `delete` du récepteur fait comme l'app.

### Critères d'acceptation globaux

| Critère | Résultat | Preuve |
| --- | --- | --- |
| Tests verts : Android (`assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug`), `:shared`, `:desktop` | Oui : Android 795 tests, `:shared` 210 + 210, `:desktop` 706, 0 échec | Passage complet ci-dessous |
| Note créée ou modifiée d'un côté, de l'autre selon « Synchro attendue », sans perte ni doublon, suppressions, étiquettes, pièces jointes, notes masquées comprises | Oui | `creation`, `modification`, `suppression`, `listes`, `deplacement`, `etiquettes`, `pieces-jointes`, `fichier`, `audio`, `masquees`, `sauvegarde` |
| · Notes ouverte : en direct, ~1 s | Oui (0 à 2 s) | toutes les vérifications « en direct » |
| · Sortie de Notes : les changements partent aussitôt, sans notification | Oui (≤ 1 s) | `arriere-plan`, `notifications` |
| · Notes fermée : synchro périodique en Wi-Fi (15 min) | Oui pour la tâche (planifiée, réseau non mesuré, reçue par la tâche en 13 s) ; l'attente réelle de 15 min a été validée par l'utilisateur (07, point 9). Widgets : non vérifiés par le script | `periodique` ; liste C ci-dessous |
| · Ouverture de Notes : synchro immédiate | Oui (2 s) | `reouverture` |
| · PC : en fond (barre système), accepte la synchro | Oui, fenêtre fermée, sur faux bureau ; démarrage avec la session : à l'utilisateur | `--window` ; liste C |
| Modification simultanée des deux côtés : aucun contenu perdu | Oui | `conflit` (séparés), `simultane` (en direct, les deux éditeurs ouverts, rafales croisées) |
| Aucune régression Android, données existantes migrées sans perte | Oui pour les tests (`Migration15Test`, `DesktopBackupCompatibilityTest`…) et le Pixel 7 (03, 07) ; le Pixel 9a (base 13 → 15) n'est pas encore passé : décision de l'utilisateur | Passage complet |
| App PC : fonctionnalités d'Android hors exceptions, apparence du design commun | Couvert par les tests et images des 09 à 17 ; l'apparence est à constater par l'utilisateur | liste B |

### Ce que les essais ne prouvent pas (laissé à l'utilisateur)

- Le vrai bureau : icône et menu dans le panneau de Plasma, notification affichée par Plasma, polkit avec le vrai mot de passe,
  KDE Wallet, micro, dialogues de fichiers, paquet installé, démarrage avec la session (règles du dépôt : jamais par un agent).
- La synchro de fond sur un Wi-Fi non mesuré (ici, partage de connexion mesuré : la tâche ne tourne pas, c'est voulu) et
  l'attente réelle de 15 min, le téléphone endormi.
- Ce que montrent les écrans (l'interface des deux apps n'a pas été pilotée ici : le script passe par le récepteur de debug et
  les commandes `--control`, ce que font les écrans est couvert par les tests Robolectric, Compose et Roborazzi).

### Anomalies

Aucune anomalie de l'app trouvée par les essais. Écarts notés, non corrigés (hors périmètre ou voulus) :

- `scripts/sync-e2e.sh` en Wi-Fi : `conflit` coupe puis rallume le Wi-Fi du téléphone ; le Pixel 7 ne se reconnecte pas seul à
  un réseau dont la connexion automatique est désactivée (cas du partage de connexion). Par le câble, pas de souci.
- La commande de debug `sync` du téléphone répond parfois `ok:false` alors que la synchro est faite (relevé par la 17b) : non
  utilisée par la suite, non creusé.

### Pour la suite (19, 20)

- **19** : documenter la suite (`scripts/sync-e2e.sh --usb --window`, ce qu'elle garde sur le téléphone, `--big-files`), la
  politique de la synchro de fond sur un Wi-Fi mesuré, et la liste finale ci-dessous comme guide de vérification.
- **20** : `SyncDebugReceiver` n'existe que dans le build debug (`src/debug`) ; les commandes `--control` d'essai sont refusées sur
  le dossier de données réel.

### Vérifications

- Passage complet (JBR) : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests
  :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue` → **BUILD SUCCESSFUL (13 min 20 s)** : Android **795 tests,
  0 échec** (inchangé : seul le récepteur de debug a changé), `:shared` **210 JVM + 210 Android**, `:desktop` **706**, images
  Android et PC vérifiées, `ktfmtCheck` et `checkArdoiseSources` verts. Tests sensibles au temps relancés seuls
  (`EditListCheckedSubtasksTest`, `DevicesViewModelTest`, `MainModelTest`, transport de `:shared`) : verts.
- Bout en bout : voir « Résultats » (journaux des passages dans le scratchpad de la session, non commités).
- Aucun test unitaire ajouté : aucun défaut de l'app trouvé ; les changements sont dans le script et dans le récepteur de debug
  (build debug seulement), éprouvés par les passages réels.

### État laissé

Pixel 7 : build debug de cette sous-étape installé, ses 7 notes et l'appairage « laptop » (`eb0060f3…`) gardés, aucun appairage
d'essai, aucun `adb reverse`, « rester allumé » remis à 0, autorisation des alarmes exactes de Notes donnée (`appops`), connecté
au partage de connexion. Laptop : aucune app PC lancée, dossiers d'essai supprimés, Plasma répond (`Peer.Ping`, avant et après), rien
d'installé. Pixel 9a : jamais touché (pas branché).

### Action de l'utilisateur : liste de vérifications finale

Reprend, sans doublon, les listes des sous-étapes 09 à 17b, moins ce qui est déjà validé (appairage de la 05, essai de la synchro
de la 07 sur le Wi-Fi stable, listes des 17c à 17f). Ce que les essais automatiques ont déjà prouvé (tableau ci-dessus) n'est
pas redemandé : il reste ce qui se voit, ce qui demande le vrai bureau (Plasma, KDE Wallet, polkit, micro, paquet) et l'usage
réel sur la durée. Le Pixel 7 est en anglais (libellés anglais, le français entre parenthèses) ; ses appuis fantômes peuvent
ouvrir une note toute seule : la refermer.

**État préparé** : le Pixel 7 a le build debug de cette sous-étape (installé par adb, ses 7 notes et l'appairage « laptop »
gardés), connecté au partage de connexion ; aucune app PC ne tourne. Pour les parties A et C, **le laptop et le Pixel 7 sur le vrai point d'accès Wi-Fi** (pas un partage de connexion : il
perd des paquets et compte comme réseau mesuré, la synchro de fond n'y tourne pas).

Témoin de Plasma (17b), à lancer à chaque point marqué (T) : `busctl --user call org.kde.plasmashell /PlasmaShell
org.freedesktop.DBus.Peer Ping` → rend la main aussitôt, sans rien afficher (une attente de ~25 s puis « Connection timed out » =
Plasma bloqué : noter l'heure et le point, voir la question de la 17b, puis `systemctl --user restart plasma-plasmashell`).

#### A. Préparation (une fois)

1. Paquet et action polkit (13, 16) : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr &&
   ./gradlew :desktop:packageDebian && sudo apt install ./desktop/build/package/notes-desktop_7.11.4_amd64.deb` → installé sans
   erreur ; `pkaction --action-id com.klaver.notes.show-hidden-notes` affiche l'action (aucun mot de passe demandé).

#### B. App PC seule, jeu d'essai (dossier d'essai, sans téléphone)

Lancer : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run
--args="--data-dir /tmp/notes-revue --sample-data --no-sync"`. À la fin de la partie : menu de l'icône › « Quitter Notes », puis
`rm -r /tmp/notes-revue`.

Écran principal (09)

2. La fenêtre s'ouvre sur « Notes » : grand titre, recherche, « Notes 9 / Listes 3 », puces Travail, Voyage, Idées, Maison/Jardin,
   Sans libellé, « Épinglé » (Réunion d'équipe, en bleu, mise en forme visible) puis « Autres » → ressemble à l'accueil du
   téléphone. (T)
3. Molette vers le bas → le grand titre se replie, la recherche reste ; en haut → il revient. Fenêtre élargie puis rétrécie au
   plus étroit → les colonnes suivent, rien ne déborde.
4. « Listes 3 » → cases, sous-tâches décalées, « +6 éléments », barre « 2/10 » ; le bouton devient « Nouvelle liste ». Puce
   « Voyage » → ses notes (image « 3 », trombone « 2 »), puis « Éléments archivés » ; recliquer → toutes les notes.
5. Recherche « jardin » → deux résultats, mot surligné, puces Notes / Archivées / Corbeille ; Échap → retour.
6. Clic droit sur une carte puis clic sur une autre → « 2 », les autres pâlissent ; « Archiver » → snackbar « 2 notes archivées ·
   Annuler » → « Annuler » (ou Ctrl+Z) → elles reviennent. Une note, touche Suppr → question → « Supprimer » ; ⋮ › « Éléments
   supprimés » → elle y est → « Restaurer ».
7. Deux notes sélectionnées → palette → une couleur (les cartes changent) ; étiquette → cocher « À trier » → les deux l'affichent.
   Icône de tri → « Liste » puis « Titre » → une colonne centrée, ordre alphabétique.
8. ⋮ › « Modifier les libellés » → nombres de notes ; « Nouveau libellé » ; glisser une étiquette par sa poignée → les puces
   suivent ; renommer, supprimer (dialogue en rouge).

Éditeur de texte (10)

9. Ouvrir « Réunion d'équipe » → fond bleu, titre, pastille « Travail », « + Libellé », texte mis en forme, barre du bas « Aa »,
   palette, flèches → ressemble à l'éditeur du téléphone. Taper un mot après « Budget », « ← » → la carte le montre.
10. Double-clic sur un mot, Ctrl+B, Ctrl+I, Ctrl+E, Ctrl+Maj+X → gras, italique, chasse fixe, barré ; Ctrl+M → plus rien. Taper
    au milieu d'un mot gras → gras, juste après → normal. « Aa » sans sélection : styles grisés, « Sélectionner le mot » ; Échap.
11. Ctrl+Z plusieurs fois → annulé mot par mot (mise en forme comprise), Ctrl+Maj+Z refait ; flèches grisées quand il n'y a rien.
12. Cliquer dans le lien → bulle (ouvrir : le navigateur sur example.org ; copier ; modifier ; supprimer) ; Ctrl+clic l'ouvre.
    Un mot sélectionné, Ctrl+K → « Éditer le lien » → le mot devient un lien. Copier du gras puis coller → collé en gras ; coller
    une adresse copiée dans le navigateur → un lien.
13. « Aa » › « Lier une note » › « Lectures » → lien ; bulle › « Ouvrir la note » → « Lectures » ; « ← » → retour.
14. Palette › une couleur → fond et barres changent ; punaise → désépinglée ; « + Libellé » › « Voyage » → pastille ; pastille
    « Travail » › « Retirer » → snackbar › « Annuler » → revient. ⋮ → dates en haut ; « Archiver » › « Annuler » → revient.
15. Ouvrir « Lectures », défiler → le titre passe dans la barre du haut ; clic au milieu → la vue ne saute pas ; Ctrl+F
    « défiler » → « 1/40 », Entrée → suivante, Échap.
16. Ctrl+N → note neuve, une ligne, Échap → carte créée ; Ctrl+N puis Échap sans rien → aucune note. Vider titre et texte d'une
    note, « ← » → supprimée. Corbeille › « Brouillon à jeter » › ⋮ › « Supprimer définitivement… » → disparaît.

Listes (11)

17. « Listes » › « Courses de la semaine » → progression « 2 sur 10 », sous-tâches avec trait vertical, « Épicerie » repliée
    (« 2 sous-tâches »), « Carottes » cochée barrée, « + Sous-tâche », « + Ajouter un élément », « 1 élément coché » replié.
    Survol → poignée à gauche, croix à droite.
18. Cocher « Pommes » → elle passe sous « 2 sous-tâches cochées » de sa tâche, progression 3 ; cocher « Café en grains » → dans
    « 2 éléments cochés » en bas ; le décocher dans la section → revient à sa place.
19. Dans « Pain complet » : fin, Entrée → élément vide ; « Beurre », Tab → sous-tâche ; Maj+Tab → tâche ; Entrée puis Retour
    arrière dans le vide → disparaît. Ctrl+Z / Ctrl+Maj+Z → un changement à la fois.
20. Glisser « Fruits et légumes » par sa poignée vers le bas → sous-tâches repliées pendant le glisser, les autres s'écartent ;
    lâcher sous « Café en grains » → posée avec ses sous-tâches dépliées. Glisser « Pain complet » un peu vers la droite **sur
    place** → sous-tâche de la tâche au-dessus ; déplacé plus loin, il reste une tâche (17f). Une sous-tâche glissée à gauche →
    sort de sa tâche.
21. Alt+↓ / Alt+↑ dans une tâche → elle passe avec ses sous-tâches ; dans une sous-tâche → seulement parmi celles de sa tâche.
    Chevron de « Fruits et légumes » → replié ; fermer, rouvrir → toujours replié, la date « Modifié » de la carte n'a pas changé.
22. Ctrl+Entrée → coché ; coller dans un élément vide trois lignes « - lait », « - [x] pain », « - sel » → trois éléments
    (« pain » coché), Ctrl+Z → d'un coup. Ctrl+F « o » → « 1/N », une occurrence dans un groupe replié le déplie.
23. ⋮ › « Cocher tous les éléments » puis « Supprimer… » de la section → question → disparus ; Ctrl+Z → reviennent. ⋮ ›
    « Convertir en note simple » puis « Convertir en liste » → aller-retour. Sur « Listes », Ctrl+N puis Échap → aucune liste.

Réglages (14)

24. ⋮ › « Paramètres » → les groupes, dont « Aspect et comportement », « Sauvegardes », « Synchronisation », « Sécurité »,
    « Rappels », « Bureau », « Avancé » ; « Appareils » n'est plus dans le menu ⋮.
25. « Apparence » › « Sombre » → toute la fenêtre aussitôt ; « Automatique » → suit Plasma ; « Corail » → boutons et
    interrupteurs en corail. « Langue » › « English » → en anglais aussitôt ; « Language of the session » → retour.
26. Quitter (Ctrl+Q), relancer → thème, accent, vue, tri et onglet gardés.
27. ⋮ › « Modifier les libellés » › ⋮ de « Voyage » › « Masquer de l'accueil » → plus de puce « Voyage » sur l'accueil.
28. « Exporter les paramètres… » → dialogue de KDE → fichier JSON aux clés d'Android (`themeMode`, `view`…) ; « Réinitialiser
    les paramètres… » → valeurs par défaut (grille, automatique, Menthe), le verrouillage (Sécurité) ne change pas.

Notes masquées et verrouillage, avec le vrai mot de passe (13)

29. Ni « Codes de la maison » ni « Idées de cadeaux » sur l'accueil ni dans la recherche « Codes ». ⋮ › « Notes masquées » →
    dialogue de KDE « Authentification requise… » à votre nom → bon mot de passe → « Codes de la maison », onglets « Notes 1 » /
    « Listes 1 », puces « Archivées », « Corbeille ». « Retour » puis de nouveau → le mot de passe est redemandé.
30. Mauvais mot de passe → KDE le dit et laisse réessayer ; « Annuler » → Notes reste sur l'accueil, sans message.
31. Clic droit « Réunion d'équipe » › ⋮ › « Masquer » → la carte disparaît, « 1 note masquée · Annuler » ; dans les notes
    masquées (mot de passe) → elle y est ; ⋮ › « Ne plus masquer ». Dans les notes masquées, réduire puis rouvrir la fenêtre →
    retour à l'accueil (mot de passe redemandé) ; de même après 2 min sans toucher la fenêtre.
32. Paramètres › « Verrouiller l'app avec le mot de passe de session » → mot de passe ; « Verrouiller après » › « Dès que la
    fenêtre est quittée » ; cliquer ailleurs puis revenir → « Notes est verrouillée » › « Déverrouiller » → mot de passe → écran
    laissé. Quitter, relancer → l'app s'ouvre verrouillée. Remettre le verrouillage à « non ».

Sauvegardes (15, dialogues réels)

33. Paramètres › Sauvegardes › « Sauvegarder maintenant… » → dialogue de KDE → un `NotallyX_Backup_….zip` ; « Restaurer une
    sauvegarde… » → ce fichier → « 0 note ajoutée » ou équivalent (doublons écartés). ⋮ d'une note › « Exporter… » › « MD » →
    un fichier Markdown lisible.

Rappels et notification de Plasma (17, 17b)

34. Puce « Rappels » → « À venir » avec « Rendez-vous dentiste » sous « Cette semaine » ; « Passé » et « Tous » changent la
    liste. Ouvrir « Réunion d'équipe » › ⋮ › « Rappel… » → heure dans 2 min, « Aucune répétition », « Enregistrer » → pastille
    cloche sous le titre. Fermer la fenêtre (croix) : l'icône reste dans la barre système. (T)
35. À l'heure → **une** notification « Réunion d'équipe » de Notes (texte, icône, bouton « Ouvrir la note ») ; un clic → la
    fenêtre rouvre la note. (T) Pastille du rappel › corbeille › « Supprimer » → la pastille disparaît.
36. Paramètres › « Rappels » › couper « Notifier sur cet ordinateur », refaire le point 34 → aucune notification à l'heure.

#### C. Vrai usage avec le téléphone (app installée, vraies données)

L'app installée utilise vos vraies données (`~/.local/share/com.klaver.notes`). Les 7 notes d'essai du
Pixel 7 y arriveront avec l'appairage (vous pourrez les supprimer ensuite, le téléphone suivra).

37. (T) Lancer « Notes » depuis le menu des applications → la fenêtre s'ouvre ; icône ronde bleue dans la barre des tâches et
    dans la barre système (peut-être sous la flèche ^). Si KDE Wallet demande l'accès pour « Notes » : accepter (question de la
    06 : le vrai portefeuille). (T)
38. Paramètres › Bureau : « Continuer après la fermeture de la fenêtre » actif ; activer « Lancer avec la session ».
39. Paramètres › Synchronisation › Appareils ; sur le Pixel 7 : Notes › ⋮ › Settings › Devices › « laptop » (le nouveau) › Pair,
    même code des deux côtés, « Pair » sur le PC → « Pixel 7 — Connected · Up to date » en moins de 10 s.
40. Fermer la fenêtre → l'icône reste. Clic droit sur l'icône → « Ouvrir Notes », « Nouvelle note », ligne grisée « Pixel 7 — … »,
    « Quitter Notes » ; clic gauche → la fenêtre revient. Lancer « Notes » une seconde fois → la même fenêtre revient. (T)
41. **Écrire des deux côtés** : une note sur le PC (Ctrl+N), une sur le téléphone → chacune de l'autre côté en 2 s, Notes ouverte
    sur le téléphone.
42. **Listes** : sur le PC, une liste avec deux tâches dont une avec deux sous-tâches, en cocher une, glisser une tâche ; ouvrir la
    liste sur le téléphone → même ordre, mêmes sous-tâches, mêmes coches ; la modifier sur le téléphone (cocher, glisser) → le PC
    suit (en rouvrant la liste si elle était ouverte : une note ouverte reçoit les changements à sa fermeture).
43. **Pièces jointes et vrai micro (12)** : sur le PC, une note › « + » › « Enregistrer un audio » (KDE peut demander le micro) ;
    une phrase, « Pause », « Reprendre », une autre, « Arrêter » → « Enregistrements audio » en bas ; cliquer → la voix s'entend,
    sans la pause, la barre avance et se clique. Sur le Pixel 7, cette note → l'enregistrement se lit. Sur le Pixel 7 : + ›
    Record audio, une phrase, Stop → sur le PC il se lit (« En attente de la synchronisation » d'abord, parfois).
44. Sur le PC : « + » › « Ajouter des images » (photo), puis glisser un PDF depuis Dolphin sur la note → photo au-dessus du
    titre, PDF en pastille ; cliquer la pastille → le lecteur de PDF ; clic sur la photo → plein écran, ← → / Échap. Sur le
    Pixel 7 : photo et PDF dans la note. Pendant l'envoi d'une grosse photo du téléphone, menu de l'icône → « fichier : N % »
    change environ une fois par seconde, puis « À jour ». (T)
45. **Notes masquées avec le mot de passe de session** : sur le Pixel 7, masquer une note → elle disparaît de l'accueil du PC ;
    ⋮ › « Notes masquées » › mot de passe de session → elle y est ; « Ne plus masquer » sur le PC → elle revient sur l'accueil
    du téléphone.
46. **Rappel venu du téléphone** : sur le Pixel 7, une note › ⋮ › « Reminder… » dans 3 min (accepter les autorisations) → pastille
    et écran « Rappels » du PC ; à l'heure, les **deux** appareils notifient (choix de la 17). (T)
47. **Après la fermeture de Notes** : sur le Pixel 7, modifier une note puis aussitôt Accueil → sur le PC, la modification en 2 s,
    puis « Pixel 7 — Not connected · Last synchronised … ». Fenêtre du PC fermée, créer une note par le menu de l'icône ›
    « Nouvelle note » ; attendre 15 à 20 min (téléphone sur le vrai Wi-Fi), ouvrir Notes → elle y est déjà.
48. **Au réveil du téléphone** : éteindre l'écran du Pixel 7 au moins 20 min ; pendant ce temps, modifier une note sur le PC ;
    réveiller le téléphone, ouvrir Notes → la modification est là (déjà là par la synchro de fond, ou en 2 s à l'ouverture).
49. Laisser l'app tourner au moins 45 min en travaillant normalement (le blocage de Plasma du 12 est venu après ~40 min) : le
    panneau et les notifications des autres applications répondent. (T) de temps en temps.
50. **Redémarrer la session** (se déconnecter, se reconnecter) → sans rien lancer, l'icône de Notes est dans la barre système, sans
    fenêtre ; une modification faite sur le téléphone arrive (clic sur l'icône pour la voir).
51. Netteté (16) : la fenêtre est-elle floue sur l'écran externe (×1,15) ?
52. Dire ce qui ne va pas à chaque point (ou « tout est bon »). Pour tout retirer plus tard : désactiver « Lancer avec la
    session », puis `sudo apt remove notes-desktop` (les notes restent dans `~/.local/share/com.klaver.notes`).

### Statut

`done` côté sous-agent : suite de bout en bout rejouable (`scripts/sync-e2e.sh --usb --window`, 22 scénarios, 102 vérifications
vertes ; 84 en Wi-Fi), critères d'acceptation vérifiés un par un, tous les tests verts, liste finale prête. Aucune anomalie de
l'app trouvée. Commits `a99157f6`, `10332992`, `39a821cd`, puis « test: essais de bout en bout… » (celui qui contient ce
statut), non poussés. Reste l'action de l'utilisateur (liste ci-dessus).

## Questions pour l'utilisateur

Aucune question bloquante. Les questions encore ouvertes des sous-étapes précédentes restent posées (06 : vrai KDE Wallet,
couvert par le point 37 de la liste ; 15 : pièces jointes en double après la restauration d'un téléphone remis à neuf ; 17b :
commande `gdb` au prochain blocage de Plasma).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Pas de désinstallation de Notes sur le Pixel 7** (tâche 1 : « installation propre ») : elle aurait effacé la liste
   « Essai17d » et l'appairage « laptop » que l'orchestrateur demandait de garder. Le build a été installé par-dessus ; le PC part
   d'un dossier de données neuf à chaque passage. L'installation propre a déjà été faite par les tests instrumentés (16b) et la 07.
2. **Pixel 7 connecté au partage de connexion** (réseau déjà enregistré, touché dans les réglages Wi-Fi), sa connexion
   automatique laissée désactivée. Sans réseau local, Notes ne cherche pas le PC, même par le câble.
3. **Autorisation des alarmes exactes donnée à Notes sur le Pixel 7** (`appops set com.klaver.notes SCHEDULE_EXACT_ALARM allow`,
   comme l'éditeur la demande) pour vérifier l'alarme d'un rappel reçu. Pas l'autorisation des notifications : le téléphone ne
   montre rien pendant les essais.
4. **Le script supprime à la fin les notes qu'il a faites sur le téléphone** (celles qui n'y étaient pas au départ, avec leurs
   fichiers) et n'oublie plus que le PC d'essai. Avant, il oubliait tous les appareils appairés et laissait des notes de 60 Mo.
   Où : `cleanup` de `scripts/sync-e2e.sh`.
5. **`--window` toujours sur un bus D-Bus privé** (faux Plasma, faux serveur de notifications) : la suite ne touche jamais le
   bureau de l'utilisateur ; la vraie barre système et la vraie notification restent dans la liste (points 34 à 40, 44, 46).
6. **Gros fichiers sautés en Wi-Fi** sans `--big-files` (demande de l'utilisateur : réseau sujet aux pertes) ; la suite complète
   passe par le câble.
7. **Wi-Fi mesuré** : la modification faite app fermée qui n'est pas envoyée par la tâche de fond est notée « attendu » (et
   vérifiée à l'ouverture de Notes) au lieu d'un échec ; sur un Wi-Fi non mesuré, le script exige la tâche.
8. **Coupure par le câble** : `adb reconnect` du Pixel 7 (seul moyen trouvé de fermer un canal ouvert par `adb reverse`).
9. Faux Plasma et faux serveur de notifications gardés dans `scripts/e2e-desktop/` (Python et `gi` du système, déjà présents).
10. La liste finale ne redemande pas ce que l'utilisateur a validé (05, 07, 17c à 17f) ni ce que la suite prouve ; elle garde la
    vérification de la synchro réelle sur la durée (points 41 à 50).
