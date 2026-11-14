# 28 Relecture par fable de la note ouverte actualisée, et défaut de « simultane »

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-14 (demande de l'utilisateur :
> « fable devra vérifier le code et les commits de l'agent opus » et « faire des simulations avec le Pixel 7 pour s'assurer qu'aucune
> donnée ne soit perdue »). Modèle : `fable` / `high`. Dépend de : 27. Statut : tableau de la spec.

## Objectif

1. **Relire le code et chaque commit de la [27](27-note-ouverte-actualisee.md)** (`git log 3fd729e2..a705c33a`, de `df4950df` à
   `a705c33a`), ligne à ligne. La 27 fait que l'éditeur ne tient sa note que s'il a des changements non enregistrés, que la synchro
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

### Avancement (2026-11-14, après une coupure de l'API)

- [x] Relecture, rapport [28-relecture.md](28-relecture.md) commité avant les corrections (`5f2776cb`), avec les tests de
  preuve ignorés.
- [x] Cause du défaut de `simultane` trouvée (D1, moteur) et corrigée ; D2 en partie (fusion de texte), D3, D4, D5, D6
  corrigés : commit intermédiaire `wip` (`47dfade3`), tests des trois modules concernés verts.
- [ ] Simulations sur le Pixel 7 avec le build corrigé (vrais éditeurs, `simultane` 50 passages), suite complète deux fois,
  bout en bout, `.deb`, documentation, fin de sous-étape.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
