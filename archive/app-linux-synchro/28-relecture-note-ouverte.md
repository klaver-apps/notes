# 28 Relecture par fable de la note ouverte actualisée, et défaut de « simultane »

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-14 (demande de l'utilisateur :
> « fable devra vérifier le code et les commits de l'agent opus » et « faire des simulations avec le Pixel 7 pour s'assurer qu'aucune
> donnée ne soit perdue »). Modèle : `fable` / `high`. Dépend de : 27. Statut : tableau de la spec.

## Objectif

1. **Relire le code et chaque commit de la [27](27-note-ouverte-actualisee.md)** (`git log f38e0577..1b27fff9`, de `39bb564f` à
   `1b27fff9`), ligne à ligne. La 27 fait que l'éditeur ne tient sa note que s'il a des changements non enregistrés, que la synchro
   écrit la version reçue, et que l'éditeur ouvert la fusionne (`mergeNote`).
   - PC : `NoteEditorState` (`changed`, `releaseIfSaved`, `onStored`).
   - Android : `EditActivity.showStoredChange`, `ListManager.load`, `NoteModel.write` (fusion avec une version écrite entre-temps),
     pièces jointes et rappels, enregistrement qui continue après la fermeture.

   Chercher toute perte ou tout doublon de contenu, les courses entre l'enregistrement, la tenue de la note et l'écriture par la synchro,
   les fusions fausses (texte, mise en forme, listes et sous-tâches, cases cochées, pièces jointes, rappels, étiquettes, dossiers), l'écho
   infini, l'historique d'annulation, le curseur, et toute régression des preuves des 22, 23, 25 et 26.
2. **Simulations réelles sur le Pixel 7** (`$PIXEL7_SERIAL`) avec une app PC d'essai, en plus des tests :
   - note ouverte des deux côtés ;
   - modifications simultanées ;
   - changements non enregistrés au moment où une version arrive ;
   - texte et listes ;
   - coupures réseau pendant l'échange ;
   - fermeture de l'éditeur pendant un enregistrement ;
   - app tuée.

   À chaque fois, comparer le contenu final des deux côtés et prouver qu'**aucune donnée n'est perdue**. Répéter assez de fois pour voir
   les cas rares : au moins 50 passages des scénarios sensibles.
3. **Le défaut de `simultane`**, relevé par la 27 et antérieur à elle : la note est tenue par `edit-begin` / `edit begin` des deux côtés,
   modifiée des deux côtés, puis rendue au même instant. On l'a vu 3 fois sur 17 avec le build de la 27 et 1 fois sur 16 avec celui
   d'avant. Une fois, l'état final divergeait alors que les deux côtés étaient « à jour » : le téléphone avait perdu sa ligne. Le moteur en
   mémoire ne le reproduit pas (`SyncBothHeldTest`). Trouver la cause (Android, commandes d'essai, ou moteur).
4. **Corriger** tout défaut confirmé par une preuve, avec un test ou une simulation qui échoue avant et passe après (règle en tête de
   `CLAUDE.md`). Si une cause relève des commandes d'essai et non de l'app, le prouver, puis corriger l'outil d'essai.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier, dont « Reprise de l'orchestration »
3. [27-note-ouverte-actualisee.md](27-note-ouverte-actualisee.md) en entier, puis [22-rapport-revue.md](22-rapport-revue.md),
   [23-corrections-revue-2.md](23-corrections-revue-2.md), [25-evaluation.md](25-evaluation.md), [26](26-depannage-synchro-partielle.md)
4. Les commits de la 27 (`git show`) et le code concerné. **Juge le code et les preuves, pas le rapport de la 27.**

## Téléphones et données

- **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande.** N'utilise pas le vrai dossier de données du PC de l'utilisateur
  (`~/.local/share/com.klaver.notes`), ni l'app installée par le paquet, ni son port 47231. L'utilisateur s'en sert.
- Pixel 7 : tout est permis. Toujours `adb -s $PIXEL7_SERIAL` et `ANDROID_SERIAL=$PIXEL7_SERIAL`, car les deux téléphones peuvent être
  branchés.
- App PC d'essai : `--trial` sur un dossier neuf, par le câble (`--usb`, port 47300, sans mDNS). Pas d'app avec icône sur le bus de la
  session (`--window` du script utilise un bus privé). Une app d'essai lancée depuis le dépôt casse si on recompile : la relancer.
- Réseau parfois instable : mesurer avant d'accuser l'app.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Rapport `app-linux-synchro/28-relecture.md`. Pour chaque point douteux : verdict (sans défaut, défaut corrigé, limite connue), preuve,
  et commande pour la rejouer. Il donne aussi les nombres des simulations sur le Pixel 7 (passages et pertes : 0 attendu).
- `simultane` stable : au moins 50 passages sans échec après correction, alors qu'il échouait avant.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`
  vert deux fois ; `scripts/sync-e2e.sh --build --usb --window` complet vert ; build installé sur le Pixel 7 ; `.deb` reconstruit.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  `CLAUDE.md`, `AGENTS.md` et la documentation si un comportement change.
- Commits intermédiaires réguliers, rapport committé avant les corrections. Messages en français, lignes d'attribution demandées par
  l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. relecture et simulations, avec les verdicts, les nombres et les corrections (« échoue avant /
  passe après ») ; 2. documentation faite ; 3. ce que l'utilisateur doit faire, dont ce qui demande son accord (Pixel 9a, `.deb`).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

Rapport complet : [28-relecture.md](28-relecture.md) (défauts D1 à D8, points vérifiés sans défaut, simulations, corrections).

### Relecture

Le code propre à la 27 tient : un enregistrement de l'éditeur fusionne dans sa transaction au lieu d'écraser, l'éditeur ouvert
fusionne ce qui est écrit sous lui avec une base juste, et la sûreté ne dépend pas de la tenue de la note. Huit défauts ont été
trouvés et prouvés, dont deux dans le moteur commun, antérieurs à la 27 :

| | Défaut | Gravité | État |
| --- | --- | --- | --- |
| D1 | Note rendue par son éditeur pendant que la session regarde ce qui l'attend : fusion dans le désordre, un appareil perd sa modification, les deux « à jour » | **perte silencieuse** (rare) ; **cause du défaut de `simultane`** | corrigé |
| D2 | Versions qui se croisent : des lignes en double (jamais de perte) | doublon | corrigé en partie, **limite connue** |
| D3 | PC : après une version reçue, le curseur d'une liste est dans un autre élément | usage | corrigé |
| D4 | Android : l'élément vide en cours d'écriture disparaît quand une version arrive | usage | corrigé |
| D5 | Le PC enregistrait un élément encore vide ; l'éditeur ouvert du téléphone le retirait et redatait la note | usage | corrigé (PC comme Android) |
| D6 | PC : version annoncée après l'enregistrement qui l'a fusionnée (ligne doublée, improbable) | doublon | corrigé |
| D7 | Android : une ligne commencée là où le PC en ajoute une est collée à la sienne (vu sur le Pixel 7) | usage | corrigé |
| D8 | Tests Android : un test d'éditeur relancé en premier fait échouer 76 tests | tests | corrigé |

### Le défaut de `simultane`

Cause : **D1, dans le moteur** (`SyncSession.processReceived` relisait `isEditing` message par message). Ni les commandes
d'essai, ni Android. Preuve : `SyncReleaseOrderTest`, rouge avant (« phone: début/milieu » au lieu de « début/milieu/fin », l'état
exact relevé par la 27), vert après. Sur le téléphone, la fenêtre est de l'ordre de la milliseconde : **0 échec sur 150 passages
avant la correction**, 50 sur 50 après. La condition « alors qu'il échouait avant » est donc tenue par le test, pas par le
téléphone : je n'ai pas réussi à le faire échouer à la demande sur l'appareil, et je le dis tel quel. Les échecs d'attente de
la 27 (« rien après 10 s ») ne se reproduisent pas ; l'explication la plus probable est le téléphone chargé de 300 notes
laissées par des passages `--keep` (`dump` de 4 à 7 s pour une attente de 10 s) : supprimées.

### Simulations sur le Pixel 7 (build corrigé `91d65e54`)

140 passages, **0 perte, 0 double** : éditeurs 50 (459 lignes ; vrais éditeurs des deux côtés, frappe réelle sur le téléphone,
écritures simultanées, changements non enregistrés quand une version arrive, liaison coupée, éditeur fermé aussitôt après une
frappe, app quittée puis tuée), `simultane` 50, listes 20 (126 éléments), flux 20. Détail et séries d'avant : rapport.

### Vérifications

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check
  :desktop:verifyRoborazziJvm --continue` : **vert deux fois de suite** (14 min 05 s puis 15 min 09 s, résultats de tests
  effacés entre les deux) : Android **829** tests, `:shared` **250 + 250** (3 ignorés de chaque côté : `SyncOnceSimulationTest`,
  la limite connue), `:desktop` **744**, 0 échec ; images inchangées. Un premier passage avait 76 échecs en cascade (D8).
- `ANDROID_SERIAL=$PIXEL7_SERIAL scripts/sync-e2e.sh --build --usb --window` : 109 vérifications réussies, 0 en échec.
- Build installé sur le Pixel 7 ; `.deb` reconstruit ; site construit (voir « Statut »).
- Pixel 7 remis en état : 62 notes « Essai26 », aucun appairage ; les notes et les 2 300 étiquettes d'essai sont supprimées.
  Il lui reste trois étiquettes « Taf … » d'essais d'avant. Aucune commande sur le Pixel 9a (débranché en cours de route),
  rien sur le vrai dossier du PC, ni sur l'app du paquet, ni sur le port 47231.

### À savoir pour la suite

- **Les deux apps sont à mettre à jour ensemble** : D1 et D7 sont dans le code commun (chaque appareil se protège lui-même),
  D5 est côté PC : un PC d'avant enregistre encore l'élément vide, que l'éditeur ouvert du téléphone retire.
- Gradle relance en premier les classes de test qui ont échoué au passage d'avant : l'ordre des tests change donc après un
  test rouge. D8 retire la cascade que cela causait.
- `scripts/sync-e2e.sh --keep` laisse ses notes sur le téléphone : au-delà de 200 notes, `dump` dépasse plusieurs secondes
  et les attentes du script (5 à 10 s) deviennent justes. Supprimer les notes d'essai entre deux séries.
- Une app PC d'essai lancée depuis le dépôt casse dès qu'on recompile `:shared` ou `:desktop` : ne rien compiler pendant une
  simulation (les tests seuls ne recompilent pas le code principal).

## Questions pour l'utilisateur

Aucune question bloquante. À décider par l'orchestrateur et l'utilisateur :

1. **D2, lignes en double quand des versions se croisent** : ouvrir une sous-étape (moteur : garder pour chaque note un ancêtre
   commun juste, ou une fusion qui reconnaît les lignes déjà communes où qu'elles soient) ? Rien n'est perdu, mais du texte peut
   être doublé quand les deux appareils écrivent la même note au même moment. Preuve et mesure prêtes
   (`SyncOnceSimulationTest`, ignoré). Le site le dit maintenant en une ligne.
2. **Installer la nouvelle version sur le Pixel 9a et le PC** (les deux ensemble) : voir la liste ci-dessous.

**Liste pour l'utilisateur** (vérification humaine, après installation sur ses appareils s'il le décide) :

0. Installer : `adb -s $PIXEL9A_SERIAL install -r android/build/outputs/apk/debug/Notes-7.11.4.apk` puis
   `sudo apt install ./desktop/build/package/notes-desktop_7.11.4_amd64.deb` (quitter Notes sur le PC avant, la relancer après).
1. Ouvrir la même note sur le téléphone et sur le PC. Taper une ligne sur le PC → elle apparaît sur le téléphone en 1 à 2 s,
   sans rien fermer.
2. Sur le téléphone, placer le curseur à la fin du texte, appuyer sur Entrée, et au même moment ajouter une ligne sur le PC →
   la ligne du PC apparaît, **le curseur reste sur la ligne vide** ; ce qu'on tape ensuite est une ligne à part.
3. Taper en même temps des deux côtés pendant une dizaine de secondes, puis attendre 10 s → même texte des deux côtés, aucune
   ligne perdue. (Une ligne en double est possible : c'est la limite connue, la signaler si elle se produit.)
4. Liste ouverte des deux côtés. Sur le PC, « Ajouter un élément » et attendre 10 s sans rien taper → l'élément vide reste
   sous le curseur du PC ; puis taper « Sel » → il apparaît sur le téléphone.
5. Sur le téléphone, « Ajouter un élément » (élément vide, clavier ouvert), puis ajouter un élément sur le PC → l'élément du PC
   apparaît, **l'élément vide du téléphone reste**, avec le curseur.
6. Sur le PC, écrire dans un élément du milieu d'une liste ; sur le téléphone, ajouter deux éléments en tête → sur le PC, le
   curseur est **toujours dans le même élément**.
7. Dire ce qui ne va pas à chaque point, ou « tout est bon ».

**Résultat (ajouté par l'orchestrateur, 2026-11-14)** : build installé sur le Pixel 9a (avec son accord) et `.deb` installé par
l'utilisateur sur le PC ; il a fait la liste de vérification : « ça fonctionne ». D2 reste une limite connue (sa décision).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **D2 laissé en limite connue** plutôt que de refaire le choix de la base des fusions dans le moteur : changement profond
   (bases par note, accusés croisés), à faire avec ses simulations dans une sous-étape à part. Corrigé ici : le cas des lignes
   ajoutées au même endroit. `SyncOnceSimulationTest` est commité ignoré, comme mesure.
2. **Fusion de texte** (`TextMerge`) : deux changements de règle. (a) Des lignes que les deux versions ont ajoutées au même
   endroit ne sont gardées qu'une fois quand elles sont communes (avant : seulement si les deux ajouts étaient identiques en
   entier). (b) Une ligne vide ajoutée par une version là où l'autre ajoute une ligne est gardée (avant : absorbée). Les
   56 000 simulations de la 04 et celles de la session restent vertes.
3. **Le PC n'enregistre plus un élément de liste vide** (comme Android) : une liste qui en contenait un le perd au prochain
   enregistrement de l'éditeur du PC. Une tâche vide qui a des sous-tâches est gardée.
4. **Curseur du téléphone** : ce que l'autre appareil ajoute exactement au curseur va après le curseur (avant : devant, le
   curseur se retrouvait à la fin de la ligne de l'autre).
5. **Élément vide remis après une fusion** : seulement celui qui a le curseur ; un élément vide laissé sans curseur disparaît
   quand une version arrive (il n'aurait pas été enregistré).
6. **`getTestDatabase`** (code principal, branche des tests seulement) refait la base de test si elle est fermée.
7. **Site** : une ligne ajoutée à `pairing-and-sync.mdx` sur la ligne en double possible.
8. **Simulations** : scripts gardés dans le dossier de travail de la session, non commités (le rapport décrit leur principe) ;
   2 000 étiquettes d'essai ont été créées puis supprimées sur le Pixel 7 pour un essai de charge.

### Statut (2026-11-14)

`done`. Commits, non poussés : `619369aa` (rapport de relecture et tests de preuve, avant toute correction), `32d08f2c` et
`ac6dd44c` (corrections D1 à D6), `91d65e54` (D7, D8, documentation), puis celui de la fin de sous-étape (rapport complété,
ce fichier, tableau de la spec).

- Suite complète verte deux fois de suite (829 + 250 + 250 + 744, 0 échec).
- `ANDROID_SERIAL=$PIXEL7_SERIAL scripts/sync-e2e.sh --build --usb --window` : **109 vérifications réussies, 0 en échec**,
  code 0 (scénarios `simultane`, `editeur` et `ouverte` compris).
- Simulations sur le Pixel 7 : 140 passages après correction, 0 perte, 0 double ; `simultane` 50 sur 50.
- Build de `91d65e54` installé sur le Pixel 7 (14 novembre, 15:02) ; `.deb` reconstruit
  (`desktop/build/package/notes-desktop_7.11.4_amd64.deb`, 63 Mo, non installé) ; site Docusaurus construit sans lien cassé.
- Reste ouvert : D2 (lignes en double quand des versions se croisent), limite connue documentée, à décider (question 1).
