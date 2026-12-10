# 25 Évaluation par fable du rapport de la troisième revue, puis corrections

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (règle de l'utilisateur : la
> revue d'opus est un rapport seul, évalué ensuite par fable ; seules les anomalies confirmées sont corrigées, **par fable dans cette
> même sous-étape**, décision de l'utilisateur du 2026-11-13). Ensuite : essai en conditions réelles sur le vrai téléphone. Modèle : `fable` /
> `high`. Dépend de : 24. Statut : tableau de la spec.

## Objectif

Évaluer, sans le croire sur parole, le [rapport de la troisième revue](24-rapport-revue.md) (opus) : pour chaque anomalie et chaque
remarque, **rejouer la preuve** donnée en annexe (ou en construire une), lire le code concerné, et conclure :

- **confirmée** (preuve rejouée, gravité juste ou à revoir, et pourquoi) ;
- **écartée** (preuve fausse, scénario impossible, déjà corrigé ; dire pourquoi) ;
- **incertaine** (ce qui manque pour trancher).

Puis **corriger** tout ce qui est confirmé, en tenant compte des **décisions de
l'utilisateur** déjà prises (section « Reprise de l'orchestration » de la spec) : **pas de migration Room 16** (les deux cas de
l'anomalie 1 deviennent des limites connues, documentées, et le texte du site qui promet « rien n'est perdu » est corrigé ; la
simulation de la 23 peut jouer un téléphone comme Notes Android si c'est utile pour documenter ces limites) ; **retrait des conseils
FolderSync / Syncthing** hérités de NotallyX (app et site) ; **correction de `devices.json` illisible** (anomalie 2).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier, dont « Reprise de l'orchestration »
3. [24-rapport-revue.md](24-rapport-revue.md) (en entier, avec ses annexes), [24-revue-3.md](24-revue-3.md),
   [23-corrections-revue-2.md](23-corrections-revue-2.md), [22-rapport-revue.md](22-rapport-revue.md)
4. Le code concerné par chaque point

## Tâches

1. Pour chaque point du rapport (anomalies 1 et 2, remarques 3 à 8, avec leurs sous-points) : rejouer la preuve, lire le code,
   conclure comme ci-dessus.
2. Donner un avis sur la question de la 24 : traiter les remarques 3 et 4 dans la prochaine correction ?
3. Écrire `app-linux-synchro/25-evaluation.md` : tableau des points (verdict, gravité retenue, preuve rejouée et résultat, commande)
   et la liste des corrections décidées (quoi, où, test rouge de départ, critère de succès), décisions de l'utilisateur comprises ;
   **committer cette évaluation avant de toucher au code**.
4. **Corriger** chaque point confirmé et appliquer les décisions de l'utilisateur, avec un test qui échoue avant et passe après (règle
   en tête de `CLAUDE.md`) ; un commit par point ou groupe ; commits intermédiaires `wip: …` réguliers.
5. Vérifier : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check
   :desktop:verifyRoborazziJvm` vert deux fois de suite ; `scripts/sync-e2e.sh --usb --window` complet ; site Docusaurus et `.deb`
   construits ; build installé sur le Pixel 7.
6. Préparer, pour l'**essai en conditions réelles** qui suivra (l'utilisateur, sur son vrai téléphone et l'app PC), une liste numérotée
   courte des points les plus utiles à vérifier, en reprenant la liste finale de la 18 (`18-tests-bout-en-bout.md`) sans ce qui a déjà
   été validé, et les précautions avant d'installer sur un téléphone avec de vraies notes (sauvegarde d'abord, base 13 → 15, permission
   Réseau à activer).

## Règles

- Pendant l'évaluation (tâches 1 à 3), aucun code modifié : les preuves s'écrivent hors du dépôt ou sans être committées. Les
  corrections (tâche 4) viennent après le commit de l'évaluation.
- Téléphones : Pixel 7 (`$PIXEL7_SERIAL`) permis en gardant « Essai17d », ses notes et l'appairage « laptop » ; **Pixel 9a
  (`$PIXEL9A_SERIAL`) : aucune commande**. Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL`. Pas d'app avec icône sur le bus de la
  session.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous.
- Mettre à jour `CLAUDE.md`, `AGENTS.md` et la documentation si un comportement change. Messages en français, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. évaluation et corrections terminées (points confirmés, écartés, incertains ; chaque correction avec
  « échoue avant / passe après ») ; 2. documentation faite ; 3. liste pour l'essai en conditions réelles.
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

### Évaluation (tâches 1 à 3)

Fichier : [25-evaluation.md](25-evaluation.md), commité **avant toute modification du code** (`6a172ee8`, sur le code de
`9fad1fbc`).

- **Tous les points du rapport sont confirmés**, aucun écarté, aucun incertain. Les quatre preuves de l'annexe du rapport ont été
  rejouées et échouent avec les messages annoncés ; le retrait du `hold(id)` de `setState` laisse bien tout vert.
- **Deux points sont plus graves que le rapport ne le dit**, preuves construites ici : la remarque 8.2 (les deux `hello` jugés à
  des moments différents : « théorique » selon le rapport, un test perd ce que le téléphone a écrit) et la remarque 6 (widget :
  « suspicion » selon le rapport, un test perd l'élément ajouté sur le PC, des deux côtés).
- **Fait ajouté** : sans copie remise en place, le téléphone réel (qui ne garde ni `sentRevision` ni `seenRevision`) passe les
  15 000 scénarios des simulations.
- **Avis sur la question de la 24** : oui, traiter les remarques 3 et 4 (fait).

### Corrections (tâche 4)

Chaque correction de bug a son test, vu rouge avant et vert après. Quand le test demandait une API nouvelle, l'API a d'abord été
ajoutée sans le comportement, le temps de voir le test échouer.

| # | Point | Correction | Test : rouge avant → vert après | Commit |
| --- | --- | --- | --- | --- |
| C8 | Remarque 8.2 | Chaque appareil juge avec la révision dite dans son `hello` (`SyncSession.toldRevision`) | `SyncReview24Test.aDeviceJudgesWithTheRevisionItToldInItsHello` : rouge (« The devices don't hold the same notes », les deux appareils à jour) → vert ; moteur 39 tests verts | `c663578f` |
| C2 | Anomalie 2 et remarque 8.4 | Liste du PC illisible : refus `Refusal.UNAVAILABLE` (canaux `CONNECT` et `FORGET`), `PairedDeviceStore.canBeRead()` ; même réponse quand un oubli ne peut pas être écrit ; journal du PC ; l'écran « Appareils » du PC dit que la liste est illisible | `TransportReview24Test` (3 tests, dont la preuve du rapport) : rouge (« expected UNAVAILABLE but was UNPAIRED », « Nothing happened in 10 s ») → vert ; `SyncManagerTest` « a computer that can't read its paired devices now… » : rouge avec l'ancienne réponse → vert ; `SyncServiceTest.aListOfDevicesThatCanNotBeRead…` : rouge → vert ; image `Devices_unreadable_light` | `c6d2aaaf` |
| C6 | Remarque 6 | `WidgetProvider.checkItem` : lecture, calcul et écriture dans une transaction | `AndroidSyncStoreTest` « an item checked in a widget while the list is received loses nothing » : rouge avant, et de nouveau rouge transaction retirée (« Confiture » perdu des deux côtés) → vert | `9fe30284` |
| C5 | Remarque 5 | Test du chemin `setState` seul, éditeur joué pas à pas | « a note received while its editor made again reads it is not written over » : rouge sans le `hold(id)` de `setState` (« Trois » perdu) → vert avec | `6aba3372` |
| C7 | Remarque 8.1 | `Cache` retiré (code mort) | Aucun test rouge possible (code jamais exécuté) ; tests de l'éditeur verts | `febd1f96` |
| C3 | Remarque 3 | L'oubli est gardé (`SyncManager.forgottenBy`, d'un lancement à l'autre) jusqu'à ce qu'un écran l'ait dit (`tellForgottenBy`, sur tout écran) | `SyncManagerTest` « a computer that forgot the phone while no screen was there is told once a screen is » : rouge (« expected [Computer] but was [] ») → vert | `0bfea63f` |
| C9 | Remarque 8.5 | `exportRawDatabase` exporte la base telle quelle quand elle ne peut pas être préparée | `BackupWithoutDeviceStateTest` « the export of the screen of errors copies a damaged database as it is » : rouge (`SQLITE_CORRUPT`) → vert | `d614dd76` |
| C10 | Décision de l'utilisateur | Phrase sur les apps de synchronisation de fichiers retirée de `data_in_public_message` (29 langues), `settings.mdx`, `backups.mdx` | Textes : pas de test | `9e2bc70a` |
| C1 | Anomalie 1, décision de l'utilisateur | Limites connues documentées (site, `CLAUDE.md`, `AGENTS.md`) ; `SyncKnownLimitsTest` (les deux cas et leurs témoins) ; simulations avec le téléphone tel qu'il est | Pas de test rouge (limite documentée) ; 120 000 scénarios de copies du PC lancés une fois sans échec | `bff65ba8` |
| C4 | Remarque 4 | Les tests de `:shared` passent après ceux des apps (`mustRunAfter`) | Constat sur une suite réelle : tests d'Android finis à 00:26:15, du PC à 00:16:40, puis `:shared:jvmTest` (00:27:28) et `testAndroidHostTest` (00:28:41) | `be3a6f9b` |

Sans correction, comme annoncé dans l'évaluation : remarque 7 (`VACUUM`, coût mesuré négligeable) et remarque 8.3 (théorique,
issue sûre).

Ce que la partie non testée de C3 laisse à voir : le branchement dans `NotesApplication` (message dit quand un écran démarre)
n'est couvert par aucun test unitaire ; `tellForgottenBy` et `forgottenBy` le sont.

### Trouvé en vérifiant

- **Un appairage laissé par un test s'affichait dans une image d'un autre.** Dans la tâche complète des tests d'Android, l'image
  des réglages (`ScreenshotTests.settings`) montrait « laptop » sous « Appareils » au lieu de « Aucun appareil appairé ». Le seul
  test qui laisse « laptop » appairé est `DevicesScreenTest.aComputerHiddenByTheNetworkIsAddedByItsAddress`, qui tourne juste
  avant. La différence est trop petite pour le seuil de 5 % des images : elle n'est apparue que parce que le texte retiré par C10
  a fait échouer l'image. Une vérification du texte a été ajoutée à `ScreenshotTests.settings` : **rouge dans la tâche complète**
  (« Got: view.getText() was "laptop" », 814 autres tests verts) ; `DevicesScreenTest` oublie maintenant en fin de test ce qu'il
  a appairé : **verte** (815 tests). Commit `b2fb513b`.
  - **Ce défaut est antérieur à cette sous-étape**, vérifié et non supposé : le code de `9fad1fbc`, avec la seule vérification
    ajoutée, dans un worktree frère créé pour cela puis retiré (`../Notes-25fuite`), donne 810 tests, 1 échec, le même (« Got:
    view.getText() was "laptop" »). Les suites « vertes deux fois » des sous-étapes précédentes le contenaient donc, sous le seuil.
  - Le chemin exact entre les deux tests (dossier de fichiers partagé ou instance gardée par Koin) **n'est pas établi** : mon
    hypothèse de départ (Koin relancé par le premier test de `DevicesScreenTest`) ne colle pas avec le code de
    `WorkerFactoryTest`, qui relance Koin lui-même. La correction ne dépend pas de ce chemin : le test ne laisse plus rien.
  - Sans effet sur l'app : seuls des tests sont concernés.
- **Une erreur de ma part, corrigée** : ma première comparaison d'images comparait le canal alpha seul et concluait « identique »
  à tort. Les images des réglages changent bien avec C10 (pages 01 et 02 réenregistrées) ; les deux autres ne diffèrent que par un
  nom de dossier temporaire, déjà toléré par le seuil, et sont laissées telles quelles.
- Le dossier `proofs/` du dossier de travail de la session contenait les journaux de la 24. J'y ai réécrit trois fichiers
  (`mutations.sh`, `simulation_phone_keeps_less.py`, les deux tests de preuve) avec le même contenu, extrait de l'annexe du
  rapport ; ses journaux ne sont pas touchés. Mes essais sont dans `eval25/`.

### Vérifications finales (tâche 5)

Sur le code de `b2fb513b` (dernier commit de code ; seuls ce fichier et le tableau de la spec changent ensuite).

- **Suite complète, verte deux fois de suite** : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug
  :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check --continue`, résultats de tests effacés avant chaque
  passage : 13 min 39 s puis 13 min 28 s, `BUILD SUCCESSFUL` les deux fois. Android **815** tests, `:shared` **237 + 237**, PC
  **738**, 0 échec, 0 ignoré (lu dans les fichiers de résultats, pas seulement le code de sortie). Dépôt inchangé après chaque
  passage (aucune image réécrite).
- **Avant ces deux passages**, trois passages rouges, tous expliqués : la suite complète une fois (format ktfmt du script Gradle
  de `:shared`, image des réglages changée par C10 : les deux de mon fait) ; la tâche d'Android une fois avec la vérification
  ajoutée seule (l'appairage laissé par un test, ci-dessus) ; le code d'avant la sous-étape une fois, exprès, pour dater ce défaut.
- **Bout en bout** : `ANDROID_SERIAL=$PIXEL7_SERIAL scripts/sync-e2e.sh --build --usb --window` : **102 vérifications réussies,
  0 en échec**, code 0, les 22 scénarios, en 3 min 50 s (bien moins que les 15 min annoncées dans `CLAUDE.md` : tout était déjà
  compilé ; je n'ai pas cherché plus loin). App PC sur un dossier d'essai et un bus D-Bus privé.
- **Pixel 7** : build de cette sous-étape installé par `--build` (01:39:50, après le dernier commit de code). État relevé avant
  et après par le récepteur de debug : 7 notes, mêmes titres et mêmes nombres d'éléments, « Essai17d » avec ses 24 éléments,
  appairage « laptop » seul. Le script laisse une étiquette « Taf <numéro> » de plus à chaque passage (c'est écrit dans le
  script) : il y en a 9 sur ce téléphone. Je ne les ai pas retirées.
- **Site** : `NO_UPDATE_NOTIFIER=1 npm run build` (sans `npm ci`) : construit, aucun lien ni ancre cassés ; seul avertissement,
  l'option `onBrokenMarkdownLinks` dépréciée, comme avant. Les textes changés sont dans les pages construites ; plus aucune
  mention de FolderSync ni de Syncthing.
- **Paquet** : `:desktop:packageDebian` : `desktop/build/package/notes-desktop_7.11.4_amd64.deb` reconstruit (67 Mo), ouvert
  sans l'installer : il contient le code de cette sous-étape (`Refusal.UNAVAILABLE`, le texte de la liste illisible), `UiScale`
  de la 24b, le lanceur, l'entrée de menu, l'icône, l'action polkit et l'entrée de démarrage.
- **24b** : ses tests sont dans la suite du PC, verte ; rien de son code n'est touché.
- Pixel 9a : non branché, aucune commande. Aucune capture d'écran, aucune app sur le bus de la session. Les dossiers
  `/tmp/notes-net-*` de l'utilisateur n'ont pas été touchés ; aucun processus de l'app PC ne tournait pendant mes essais.

### Ce qui n'a pas été vérifié

- **Le message d'oubli vu sur un vrai écran** : `forgottenBy` et `tellForgottenBy` ont leur test, les deux lignes qui les
  branchent dans `NotesApplication` n'en ont pas, et je ne l'ai pas regardé sur le Pixel 7. C'est le point 19 de la liste
  ci-dessous. S'il ne s'affichait pas, on retrouverait l'ancien comportement (aucun message), sans perte.
- Le chemin par lequel l'appairage d'un test arrivait dans l'image d'un autre (corrigé à sa source, daté d'avant la sous-étape).
- Le coût du `VACUUM` sur un téléphone (remarque 7 : mesuré sur le laptop seulement).
- L'anomalie 2 de bout en bout avec un vrai fichier illisible sur le PC installé : prouvée par les tests du transport, du
  téléphone et du service du PC.
- Tests instrumentés d'Android, `backup-e2e.sh`, essai en Wi-Fi, tout ce qui demande le vrai bureau.

### Statut

`done` : évaluation commitée avant le code (`6a172ee8`), corrections de `c663578f` à `b2fb513b`, rien n'est poussé.

## Questions pour l'utilisateur

Aucune question bloquante à ce stade.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Conseils FolderSync / Syncthing (C10)** : dans `backups.mdx`, la section retirée conseillait de synchroniser le **dossier des
   sauvegardes** (des ZIP, sans danger pour la synchro) ; elle est retirée parce que la décision nomme ce fichier. La section
   WebDAV reste. Dans `settings.mdx`, j'ai fait un peu plus que retirer : une phrase dit de ne pas synchroniser le dossier public
   par un outil de fichiers. À enlever si ce n'est pas voulu.
2. **Limites connues gardées comme tests (C1)** : `SyncKnownLimitsTest` constate la perte telle qu'elle est aujourd'hui ; ces deux
   tests échoueront le jour où la limite sera fermée (c'est voulu, le commentaire le dit). L'encadré « Known limits » du site dit
   de ne jamais remplacer la base du téléphone par une copie plus ancienne.
3. **Liste du PC illisible (C2)** : nouveau refus `UNAVAILABLE` ; le téléphone affiche « injoignable » (pas de texte à lui) ;
   l'écran « Appareils » du PC a un texte nouveau, en anglais et en français seulement (les autres langues prennent l'anglais).
4. **Message d'oubli (C3)** : un toast sur l'écran affiché, ou au prochain écran ouvert ; les noms d'appareils à dire sont gardés
   dans un petit fichier de préférences (`sync_notices`), hors des réglages exportés.
5. **Widget (C6)** : seule la fonction du widget est en transaction. Je n'ai pas ajouté `@Transaction` aux deux fonctions du DAO :
   le widget est leur seul appelant, et cette partie n'aurait eu aucun test.
6. **Charge de `TransportReview22Test` (C4)** : le test reste dans la suite ; les tests de `:shared` passent après ceux des apps.
   La suite complète dure autant (13 min 30 s environ).
7. **Export de secours (C9)** : une base abîmée est exportée telle quelle, donc avec ce qui est gardé pour les appareils appairés
   (que les sauvegardes n'ont plus depuis la 23). Choix : ne pas perdre de notes passe avant.
8. **Non corrigé, par choix** : remarque 7 (`VACUUM`, quelques dizaines de millisecondes mesurées sur le laptop, non mesuré sur
   un téléphone) ; remarque 8.3 (théorique, issue sûre).
9. **Idée non réalisée** : la limite (a) pourrait sans doute être fermée sans migration, en gardant hors de la base (un fichier
   de l'app) la plus haute révision connue, pour voir au lancement qu'une base est revenue en arrière. Non fait : la décision est
   de documenter, et un faux positif ferait tout recomparer avant l'essai en conditions réelles. À décider.
10. **Défaut de tests trouvé en route** (appairage laissé par un test, corrigé) : hors du rapport de la 24, traité parce qu'il
    faisait échouer la suite dès que l'image des réglages changeait.

## Liste pour l'essai en conditions réelles

Pour l'utilisateur, sur son vrai téléphone et l'app PC installée. Reprend la liste finale de la
[18](18-tests-bout-en-bout.md#action-de-lutilisateur--liste-de-vérifications-finale) sans ce qui est déjà validé (appairage de
la 05, synchro sur Wi-Fi stable de la 07, listes des 17c à 17f, netteté de la 24b). **Aucun agent n'installe rien sur le Pixel
9a** : les commandes ci-dessous sont à lancer par l'utilisateur. Libellés en français.

### Précautions, avant d'installer

1. **Sauvegarde d'abord, avec l'app actuelle du téléphone** : Paramètres › Sauvegarde › « Exporter la sauvegarde » → un fichier
   ZIP. Le copier hors du téléphone (sur le PC) et vérifier qu'il n'est pas vide. Faire aussi « Exporter les paramètres… ».
2. **Noter les nombres de l'accueil** (« Notes N », « Listes M ») et le nombre de notes masquées : ils servent au point 5.
3. **Garder de quoi revenir en arrière** : la base passe de la version 13 à la 15 au premier lancement, et l'app d'avant ne
   rouvre pas une base 15. Revenir en arrière, c'est désinstaller Notes (ses données sont effacées), réinstaller l'ancienne
   version, puis « Importer une sauvegarde » avec le ZIP du point 1. Garder donc l'APK actuel :
   `adb -s $PIXEL9A_SERIAL shell pm path com.klaver.notes`, puis `adb -s $PIXEL9A_SERIAL pull <chemin affiché> notes-avant.apk`.
4. **Installer** : `adb -s $PIXEL9A_SERIAL install -r android/build/outputs/apk/debug/Notes-7.11.4.apk` (depuis le dépôt).
   Je n'ai pas vérifié ce qui est installé sur ce téléphone (aucune commande dessus) : si Android refuse la mise à jour
   (signature différente de celle du build debug), **ne pas désinstaller** pour forcer, cela effacerait les notes ; le signaler.
   Puis, si le système du téléphone coupe le réseau app par app, réglages du téléphone, Applications › Notes › Autorisations :
   **activer « Réseau »** (elle peut rester coupée après une mise à jour). À la première ouverture de l'écran « Appareils »,
   accepter l'accès au réseau local s'il est demandé.
5. **Premier lancement** : Notes s'ouvre sans erreur ; les nombres du point 2 sont les mêmes ; ouvrir une note avec image, une
   liste avec sous-tâches, les notes masquées, une note avec rappel → tout est là. Un widget de liste affiche toujours sa liste.
6. **Ne pas** activer « Stocker les données sur le dossier public » pour le synchroniser avec un autre outil, et ne jamais
   remettre une ancienne copie du fichier de la base : c'est la limite connue (les deux appareils peuvent diverger).
7. **Sur le PC** : `sudo apt install ./desktop/build/package/notes-desktop_7.11.4_amd64.deb`, lancer « Notes » ; si KDE Wallet
   demande l'accès, accepter. Téléphone et PC sur le vrai point d'accès Wi-Fi (pas un partage de connexion).

### Essai

8. **Appairage et première synchro** : PC, Paramètres › Synchronisation › Appareils (écran laissé ouvert) ; téléphone,
   Paramètres › Synchronisation › Appareils › l'ordinateur › « Appairer » ; même code des deux côtés, accepter des deux côtés →
   « Connecté », puis « À jour » (avec des photos, « fichier : N % » avance d'abord). Les nombres de notes et de listes du PC
   sont ceux du téléphone ; aucune note en double.
9. **Écrire des deux côtés** : une note sur le PC, une sur le téléphone (Notes ouverte) → chacune de l'autre côté en 2 s environ.
10. **Même note modifiée des deux côtés** : couper le Wi-Fi du téléphone, ajouter une ligne à une note sur le téléphone et une
    autre ligne à la même note sur le PC, remettre le Wi-Fi → les deux lignes sont dans la note, des deux côtés.
11. **Note ouverte pendant qu'elle change** : ouvrir une liste sur le téléphone ; sur le PC, y ajouter un élément ; cocher un
    élément sur le téléphone, fermer la liste → l'élément du PC et la coche sont là des deux côtés.
12. **Widget** (corrigé ici) : Notes fermée, cocher une case d'une liste dans son widget, juste après avoir ajouté un élément à
    cette liste sur le PC → après la synchro, la coche **et** l'élément ajouté sont là des deux côtés.
13. **Pièces jointes** : une photo ajoutée sur le téléphone s'affiche sur le PC ; un PDF glissé sur une note du PC s'ouvre sur
    le téléphone.
14. **Suppressions** : mettre une note à la corbeille sur le PC → elle est dans la corbeille du téléphone ; la supprimer
    définitivement sur le téléphone → elle disparaît du PC ; elle ne revient pas ensuite.
15. **Notes masquées** : masquer une note sur le téléphone → elle quitte l'accueil du PC, et se retrouve dans « Notes masquées »
    du PC après le mot de passe de session.
16. **Notes fermée** : modifier une note sur le téléphone puis appuyer aussitôt sur Accueil → le PC l'a en quelques secondes.
    Modifier une note sur le PC, téléphone verrouillé 20 min → à l'ouverture de Notes, elle est déjà là ou arrive en 2 s.
17. **PC en fond** : fermer la fenêtre du PC → l'icône reste dans la barre système, une note écrite sur le téléphone arrive
    quand même. Après un redémarrage de session, l'icône est là sans rien lancer.
18. **Rappel** : un rappel posé sur le téléphone dans 3 min → les deux appareils notifient à l'heure.
19. **Oublier puis réappairer** (corrigé ici) : Notes ouverte sur l'accueil du téléphone ; sur le PC, « Oublier » le téléphone →
    le téléphone affiche « <ordinateur> a oublié ce téléphone : appaire-le à nouveau », sans être sur l'écran « Appareils ».
    Supprimer définitivement une note sur le PC, réappairer → la synchro reprend, la note supprimée ne revient pas, aucun doublon.
20. **Sur la durée** (quelques jours d'usage normal) : les nombres de notes et de listes restent les mêmes des deux côtés,
    l'écran « Appareils » dit « À jour », aucune note en double ni manquante.
21. **Retour** : dire, point par point, ce qui ne va pas (ou « tout est bon »). En cas de doute sur une note : ne rien supprimer,
    faire une sauvegarde des deux côtés et le signaler.
