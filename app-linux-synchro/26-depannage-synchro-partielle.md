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

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
