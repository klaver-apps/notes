# 26 Dépannage : synchro partielle « à jour » sur le vrai téléphone

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-14 (demande de l'utilisateur).
> Modèle : `fable` / `high` (choix de l'utilisateur). Dépend de : 25. Statut : tableau de la spec.

## Le bug

Essai en conditions réelles, liste de la [25](25-evaluation-revue-3.md) :

- **Pixel 9a de l'utilisateur** (`$PIXEL9A_SERIAL`, ses vraies notes) : ancienne version `7.11.4-DEBUG` du 2026-11-11 (base 13, avant le
  chantier) mise à jour par `adb install -r` le 2026-11-14 à 09:00 vers le build de `main` (base 15). Toutes les autorisations sont
  accordées. L'APK d'avant est sauvegardé dans `~/projects/android-apps/Notes-apk-avant-synchro/`, et l'utilisateur a fait une
  sauvegarde de ses notes.
- **PC** : l'app de l'utilisateur, avec son vrai dossier de données, installée par le `.deb` ou lancée depuis
  le dépôt : à vérifier sans rien changer.
- Après l'appairage, le PC n'a reçu qu'une partie des notes et des listes du téléphone, et pourtant les deux écrans
  « Appareils » disent **« Up to date »**. Tuer l'app du téléphone ou relancer celle du PC n'y change rien. Les notes reçues ne suivent
  **pas d'ordre particulier**.
- Piste évidente à vérifier d'abord : les notes **créées avant la migration 13 → 14 → 15** n'entrent pas dans les changements envoyés.
  Les essais n'ont jamais porté sur une vraie base ancienne avec beaucoup de notes jamais modifiées depuis. Révisions, `NoteSync`,
  identités et `since` sont à regarder (03, 07, 23, 25). D'autres causes restent possibles : dossiers, archives, notes masquées,
  étiquettes, lot de messages coupé, `acknowledged` ou `sent` faux, limite de taille.

## Règles de confidentialité (strictes, demandées par l'utilisateur)

- **Ne jamais afficher, citer, résumer ni écrire le contenu des notes** : ni titre, ni texte, ni éléments de liste, ni étiquettes, ni
  noms de fichiers. Cela vaut dans le terminal, les notes, le rapport et les commits. Seuls sont permis les nombres, les identités
  (`syncId`), les révisions, les dates, les types (note ou liste), les dossiers (Notes, Archives, Corbeille), les drapeaux (masquée,
  épinglée) et les longueurs.
- **Aucune capture d'écran ni dump d'interface** (`screencap`, `uiautomator`, `dumpsys` qui montre l'écran), sur le 9a comme sur le
  PC. Si tu as besoin de savoir ce qu'affiche un écran, arrête-toi avec un rapport intermédiaire « en attente de l'utilisateur » qui lui
  demande de le **décrire** (questions précises et numérotées) ; l'orchestrateur relaie.
- **Pixel 9a : lecture seule par défaut.** Permis : `logcat` filtré sur le paquet, dans un fichier temporaire, d'où tu ne lis que des
  lignes techniques (jamais de texte de note), et `dumpsys jobscheduler` ou `package`. La base peut être lue par `run-as
  com.klaver.notes` (build débogable), **seulement avec des requêtes SQL qui ne sélectionnent que des colonnes techniques** (comptes,
  `syncId`, révisions, `folder`, `type`, `isHidden`, dates). Jamais `SELECT *`, jamais `title`, `body`, `items`, `spans`, `labels`,
  `images`, `files`, `audios`. La base est-elle chiffrée (SQLCipher) ? Si oui, ne cherche pas à la déchiffrer : passe par le récepteur
  de debug ou les journaux, ou demande. Toute copie temporaire est supprimée à la fin.
- **Interdit sur le 9a sans accord explicite de l'utilisateur** (demande-le par un rapport intermédiaire) : installer, désinstaller,
  effacer les données, arrêter ou lancer l'app, commandes du récepteur de debug qui écrivent, `pm`, `input`.
- **PC, vrai dossier de données de l'utilisateur** (`~/.local/share/com.klaver.notes`) : lecture technique seulement (`--control
  "data status"`, `sync status`, journal filtré). `data dump` y est refusé : ne le contourne pas. N'écris rien dans ce dossier ni dans
  le stockage de sa clé, ne supprime rien, et ne remets pas la synchro à zéro sans son accord.

## Reproduire sans ses données

Reproduis sur le **Pixel 7 de test** (`$PIXEL7_SERIAL`, tout permis), avec le même chemin :

1. installer l'APK d'avant le chantier, qui se trouve dans `Notes-apk-avant-synchro/` (base 13). Il faut désinstaller la version
   actuelle du Pixel 7, ce qui est permis ; ses notes d'essai seront perdues, et c'est accepté ;
2. y créer une vingtaine de notes et de listes ;
3. mettre à jour vers le build actuel (`install -r`) ;
4. appairer avec une app PC d'essai (`--trial`, dossier neuf, par le câble ou en Wi-Fi) et compter les notes reçues.

Puis : **test rouge** qui reproduit le défaut (migration d'une vraie base 13 avec des notes jamais modifiées, puis synchro), correction,
test vert, suite complète.

## Après la correction

- Préparer pour l'utilisateur la façon de **réparer son cas sans perte** : par exemple, la nouvelle version qui renvoie tout ce qui
  manque au prochain échange. Décrire précisément ce qu'elle fera sur son téléphone et son PC. **Il décidera lui-même** de l'installer sur
  le 9a, et sur son PC si c'est le paquet installé.
- Une courte liste numérotée pour qu'il constate le résultat (des nombres seulement : notes et listes de chaque côté).

## Conditions de succès

- Cause établie et prouvée par un test rouge puis vert, reproduite sur le Pixel 7 à partir d'une base 13.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`
  vert ; `scripts/sync-e2e.sh --usb --window` vert.
- Aucune donnée de l'utilisateur lue au-delà des colonnes techniques ; rien n'est écrit sur le 9a ni dans son dossier PC sans son accord.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous,
  `CLAUDE.md` et `AGENTS.md` si une règle change.
- Commits intermédiaires réguliers ; messages en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. cause et correction (« échoue avant / passe après ») ; 2. documentation faite ; 3. ce que
  l'utilisateur doit faire, avec ce qui demande son accord.
- Ne jamais poser de question directement à l'utilisateur : passer par un rapport intermédiaire.

### Statut (2026-11-14)

`done`. Commits, non poussés : `0a1bbf9c` « fix(synchro): les notes migrées d'une base 13 partent toutes, une révision par note
(26) » (code et tests), puis « docs: sous-étape 26 (cause, correction, réparation du vrai téléphone) » (celui qui contient ce
fichier).

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` : **BUILD SUCCESSFUL** (14 min 32 s) ; Android 817 tests (+2), `:shared`
  241 + 241 (+4 sur chaque cible), `:desktop` 738, aucun échec.
- `scripts/sync-e2e.sh --usb --window` (Pixel 7, build corrigé, ses 62 notes migrées gardées) : **102 vérifications réussies, 0 en
  échec**.
- Conditions de confidentialité tenues : sur le 9a, deux copies temporaires de la base lues par des requêtes techniques puis
  supprimées, aucune écriture, aucun lancement ni arrêt de l'app, ni capture ni dump d'interface ; sur le vrai dossier du PC, la seule
  commande `--control "data status"`. Aucun contenu de note dans les sorties, les notes, le rapport ni les commits.
- Reste à l'utilisateur : installer le build corrigé sur le 9a (« Réparer le cas de l'utilisateur » ci-dessous), puis la liste de
  constat.

## Notes du sous-agent

### Cause (2026-11-14)

**La migration 13 → 14 donnait la même révision (1) à toutes les notes d'avant le suivi, et la synchro envoie les notes par révision,
un message de 50 notes au plus après l'autre.** La suite d'un message est lue « après la révision de la dernière note envoyée »
(`SyncSession.nextChanges` : `upTo = notes.last().revision`, puis `changesSince(upTo)`). Avec plus de 50 notes à la révision 1 : le premier
message prend 50 notes, dit « jusqu'à la révision 1 », la question suivante (« après la révision 1 ») ne trouve rien, le PC accuse la
révision 1, et les deux appareils se disent à jour. Les autres notes ne sont jamais envoyées, ni par cette session ni par les
suivantes. La piste du fichier était la bonne, à ceci près : ce ne sont pas les notes d'avant qui manquent, mais celles qui ne tiennent
pas dans le premier message. Ce n'est ni les dossiers, ni les notes masquées, ni les étiquettes, ni une limite de taille.

Pourquoi les essais ne l'ont pas vu : les triggers et `NotesWriter` donnent une révision par écriture, donc deux notes ne partagent
une révision qu'après cette migration ; et aucun essai n'a migré plus de 50 notes (le Pixel 7 de la 03 en avait 5).

### Constat sur le vrai téléphone et le vrai PC (colonnes techniques seulement)

Pixel 9a, lecture seule : la base n'est **pas chiffrée** (en-tête SQLite) ; elle a été copiée (`run-as … cat`, base et WAL) dans un
dossier temporaire privé du laptop, lue par `sqlite3 -readonly`, puis **supprimée** aussitôt (deux fois : pour le constat, puis pour
la répartition des notes non envoyées). Requêtes : comptes, `type`, `folder`, `hidden`, révisions, identités tronquées. Aucun titre,
texte, élément, étiquette ni nom de fichier n'a été sélectionné ni affiché. Rien n'a été écrit sur le téléphone, l'app n'a été ni
lancée ni arrêtée.

Constat : toutes les notes d'avant le suivi étaient à la révision 1, et le PC avait accusé cette révision (« à jour ») ; il
n'avait reçu que les 50 premières notes par identifiant, dossiers confondus (l'ordre des identifiants, pas celui de l'écran).
Les nombres relevés sur le téléphone et le PC de l'utilisateur ne sont pas gardés dans le dépôt.

PC : l'app qui tourne est celle du **paquet installé**. Seule commande envoyée à son vrai dossier : `--control "data status"` ;
l'identité de sa base est bien celle que le téléphone garde. Rien n'y a été écrit.

### Reproduction sur le Pixel 7 (base 13, 62 notes)

1. Notes désinstallée ; APK d'avant le chantier installé (`Notes-apk-avant-synchro/`), lancé une fois (base 13 vide).
2. L'ancienne app n'a pas de récepteur de debug : sa base a été reprise (`run-as`), remplie par `sqlite3` de **62 notes** au format
   de la version 13 (31 notes et 31 listes « Essai26 … », dont 4 archivées, 6 à la corbeille, 1 masquée, 1 étiquette), puis remise.
   L'ancienne app l'ouvre sans erreur (base toujours en version 13, 62 notes).
3. `adb install -r` du build de `main` (9f4b461f) : base 15, **62 notes à la révision 1**.
4. Appairage par le câble (`adb reverse`, port 47300) avec une app PC d'essai (`--headless --trial`, dossier neuf) : **le PC reçoit
   50 notes sur 62, « à jour » des deux côtés** ; un seul message `changes` ; sur le téléphone `acknowledgedRevision` 1, 50 bases.
   Le défaut du vrai téléphone, avec la même signature.
5. Build corrigé installé par-dessus cet état (`install -r`), Notes ouverte : les 62 notes prennent les révisions 2 à 63, deux
   messages `changes` (50 puis 12), **62 notes sur le PC**, mêmes notes des deux côtés (contenus comparés), 62 bases, révision
   accusée 63. La révision du PC passe de 51 à 63 : les 50 notes qu'il avait ne sont pas réécrites. **L'app PC de cet essai était
   celle du paquet installé (`/usr/bin/notes-desktop`, code d'avant la correction)**, sur le dossier d'essai : le PC n'a pas besoin
   d'être mis à jour pour la réparation.
6. Chemin complet avec la correction (ancienne app et base 13 de 62 notes, puis build corrigé, puis appairage neuf) : 62 notes sur le
   PC, deux messages.

Écart avec le fichier : il demandait « une vingtaine de notes » ; il en faut plus de 50 pour voir le défaut.

### Correction

Trois parties, chacune avec son test (rouge sans elle) :

1. **Android, `SyncTracking.heal`** (`spread`) : chaque note qui partage sa révision avec une autre en reçoit une à elle, dans l'ordre
   qu'elles avaient. Appelé à la migration 13 → 14 (les notes d'avant le suivi ont maintenant les révisions 2 à N + 1) et **avant
   chaque session** (`AndroidSyncStore.prepare`, déjà en place) : c'est ce qui **répare une base déjà migrée** par une version d'avant.
   Les notes qui reprennent une révision sont vues comme changées et repartent ; l'appareil qui en a déjà une la fusionne avec la base
   gardée pour elle, sans rien changer. Aucune note n'est modifiée (`BaseNote` intact) : seules `NoteSync.revision` et
   `SyncState.revision` sont écrites. Pas de migration Room, pas de version 16.
2. **`:shared`, `SyncSession.wholeRevisions`** : un message de notes n'est jamais coupé entre deux notes de même révision (la session
   lit une note de plus que le message n'en prend, recule à la limite de révision précédente, ou prend la révision entière si elle ne
   tient pas). Le moteur ne suppose plus que les révisions sont uniques ; comportement inchangé quand elles le sont (mêmes messages).
   Le format d'échange ne change pas : un appareil d'avant la correction lit ces messages.
3. **`SyncSession.acknowledgeLost`** (accusés perdus par une coupure) : même lecture par révisions entières, sinon les bases des notes
   de même révision restées hors de la page n'étaient pas gardées.

Tests :

- `SyncOfMigratedNotesTest` (Android, Robolectric, vraie base Room en fichier) : une base 13 de 120 notes migrée puis synchronisée
  donne 120 notes à l'autre appareil ; l'état laissé par la version d'avant (toutes les notes à la révision 1, 50 reçues, « à jour » à
  la révision 1 : celui lu sur le 9a et le Pixel 7) est réparé au lancement suivant, une note changée entre-temps sur le PC est
  fusionnée et non écrasée, et rien ne repart au lancement d'après. **Avant la correction : 2 échecs, `expected:<120> but was:<50>`.**
  Sans la partie 1 (partie 2 gardée) : le second échoue encore (50), le premier échoue sur « une révision par note ».
- `SyncSharedRevisionTest` (`:shared`, 4 tests) : 120 notes de même révision, mélange de révisions partagées et uniques avec des
  messages de 3 notes, coupure par la taille, coupure du canal avant les accusés. **Avant la correction : 4 échecs** (dont
  `expected:<120> but was:<50>`). Sans la partie 3 : le test de la coupure échoue (bases manquantes).
- `Migration14Test` : deux attentes mises à jour (les notes migrées n'ont plus toutes la révision 1, elles ont 2 à N + 1 ; les
  étiquettes gardent la révision 1).
- `MemorySyncStore.putTogether` : des notes de même révision, pour ces tests.

### Vérifications

- Suite complète et bout en bout : voir « Fin de la sous-étape », « Statut ». La première synchro du bout en bout a envoyé les 62
  notes migrées du Pixel 7 (plus d'un message).
- Pixel 7 : reproduction et réparation ci-dessus ; laissé avec le build corrigé et les 62 notes « Essai26 », sans appairage.

### Réparer le cas de l'utilisateur, sans perte

Il suffit d'installer le build corrigé **sur le téléphone**. Le PC peut rester tel quel (le paquet installé convient, essai 5).

Ce que la nouvelle version fera, à la première synchro après son installation (Notes ouverte sur le téléphone, app PC lancée, même
Wi-Fi), sans rien demander :

- **sur le téléphone** : chaque note qui partageait sa révision en reçoit une à elle (le compteur avance d'autant). Aucune
  note n'est modifiée, ni son texte ni ses dates ; la base reste en version 15 ;
- **vers le PC** : ces notes partent en plusieurs messages de 50 au plus. Le PC ajoute celles qui lui manquent, et leurs pièces
  jointes. Pour celles qu'il a déjà, il compare avec ce que les deux appareils avaient : rien ne change, sauf pour une note
  modifiée entre-temps d'un côté, qui est fusionnée comme d'habitude (la modification est gardée) ;
- rien n'est supprimé, rien n'est doublé, l'appairage est gardé (pas besoin d'oublier le PC ni de réappairer). Quelques secondes.

Commande (par l'utilisateur, sur son téléphone, quand il le décide ; la sauvegarde est déjà faite) :

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew assembleDebug
adb -s $PIXEL9A_SERIAL install -r android/build/outputs/apk/debug/Notes-7.11.4.apk
```

Liste de constat, une fois Notes ouverte sur le téléphone à côté du PC :

1. Écran « Appareils » du téléphone et du PC : « Synchronisation… » puis « À jour » (« Up to date ») en quelques secondes.
2. PC : autant de notes et de listes que sur le téléphone dans chaque dossier (Notes, Archives, Corbeille, notes masquées).
3. Téléphone : rien de changé.

### À savoir pour la suite

- Une recompilation de `:shared` ou `:desktop` pendant qu'une app PC d'essai lancée par `desktop/build/launcher/notes-desktop`
  tourne la casse (`ClassNotFoundException` : ses classes sont remplacées sous elle) ; le canal reste « ouvert » et rien ne passe.
  Relancer l'app d'essai après chaque compilation (vu ici, sans rapport avec le défaut).
- L'app PC du paquet installé peut servir d'« ancienne version » dans un essai : `/usr/bin/notes-desktop --headless --data-dir
  <dossier d'essai> --trial --sync-port 47300 --no-discovery` (clé en fichier, pas de portefeuille, pas d'icône).
- Un dump d'interface du Pixel 7 (`uiautomator dump`) a été refusé par les permissions de la session ; il n'était pas nécessaire
  (comptes lus dans la base et par le récepteur de debug).

## Questions pour l'utilisateur

Aucune question bloquante.

**Résultat (ajouté par l'orchestrateur, 2026-11-14, 10:15)** : build corrigé installé sur le Pixel 9a avec l'accord de
l'utilisateur (`adb install -r`, autorisations gardées) ; l'utilisateur constate : « ça fonctionne maintenant ». Suites demandées dans
la [27](27-note-ouverte-actualisee.md).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Réparation par de nouvelles révisions, sans réappairage** : toutes les notes qui partageaient une révision repartent une fois,
   plutôt que de remettre la synchro à zéro (« tout recomparer » se ferait sans base, et une note modifiée d'un côté
   garderait ses deux versions). Où le changer : `SyncTracking.spread`.
2. **Les notes migrées ont les révisions 2 à N + 1** (plus la révision 1 pour toutes) : `Migration14Test` mis à jour.
3. **Un message de notes peut dépasser 50 notes** quand des notes partagent une révision (jamais après `prepare` sur Android, jamais
   sur le PC) : la révision part entière plutôt qu'en morceaux. Où le changer : `SyncSession.wholeRevisions`.
4. **La base du 9a a été copiée** dans un dossier temporaire privé du laptop pour y lancer des requêtes techniques (le téléphone n'a
   pas `sqlite3`), puis supprimée ; permis par ce fichier, à savoir quand même.
5. **Le binaire du paquet installé** a servi d'app PC d'essai (dossier d'essai, sans fenêtre, clé en fichier) pour prouver que le PC
   n'a pas à être mis à jour. Le vrai dossier n'a reçu que `--control "data status"`.
6. **Pas de page ajoutée au site** : le défaut n'a existé que dans les builds du chantier, jamais publiés.
7. **Pixel 7** : notes d'essai d'avant perdues (accepté), 62 notes « Essai26 » laissées, build corrigé installé.
