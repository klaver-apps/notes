# 24 Troisième revue sans contexte (opus, rapport seul)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (boucle revue puis corrections
> voulue par l'utilisateur). Modèle : `opus` / `high`. Dépend de : 23. Statut : tableau de la spec.
> **Règle de l'utilisateur : cette revue ne modifie aucun code (ni de l'app, ni des tests, ni des scripts).** Elle écrit seulement un
> rapport, qui sera ensuite évalué par `fable` (sous-étape 25) : seules les anomalies confirmées par fable seront corrigées.

## Objectif

Relire sans contexte l'état du chantier après les corrections de la [23](23-corrections-revue-2.md), qui a beaucoup changé la synchro
et les bases (format d'échange 2, schéma 3 du PC, `sentRevision` / `seenRevision`, une session à la fois par appareil, éditeur Android
qui tient la note avant de la lire, restauration du PC en transaction, canal `FORGET`, expiration d'un appareil oublié après 3 mois,
marque `.notes-trial` des dossiers d'essai).

Priorités :

1. La synchro et les bases, ligne à ligne, en commençant par ce que la 23 désigne : `SyncSession.onHello` (les quatre conditions de
   remise à zéro), `SyncManager.onceWith` et `sessionLocks`, `NotesRestore.restore`, `SyncClient.tell` et la branche `FORGET` du
   serveur, `expiredForgotten` ; puis `applyIncoming` des trois magasins, `BaseNoteDao.getForEditing`, `NoteModel.prefetch` /
   `setState`, migrations du PC (schéma 3) et compatibilité avec le format 1.
2. Les 12 corrections de la 23 : vraiment corrigées, sans régression ni nouvelle perte de contenu ?
3. Les deux cas laissés ouverts par la 23 (pas de migration Room 16) : gravité réelle.
4. Le reste à grands traits, comme la [20](20-revue-finale.md).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier, dont « Reprise de l'orchestration »
3. [20-revue-finale.md](20-revue-finale.md) (méthode), [22-rapport-revue.md](22-rapport-revue.md), [23-corrections-revue-2.md](23-corrections-revue-2.md)
4. Le code. **Juger le code et les preuves, pas les rapports.**

## Tâches

1. Relecture et vérification. Pour démontrer un défaut, tu peux écrire un test ou une simulation **dans un dossier temporaire hors du
   dépôt** ou dans le dépôt **sans le committer**, puis **remettre le dépôt exactement dans son état** (`git status` propre à la fin,
   hors ton rapport) ; décrire dans le rapport le test, sa commande et sa sortie, pour que fable puisse le rejouer.
2. Relancer : suite complète (deux fois), `scripts/sync-e2e.sh --usb --window` (avec `--trial` si les scripts le demandent),
   construction du site et du `.deb`.
3. Rapport `app-linux-synchro/24-rapport-revue.md` sur le modèle de `22-rapport-revue.md` : synthèse ; anomalies par gravité (bloquant, à
   corriger, remarque), chacune avec titre court, fichier et ligne, scénario concret, preuve rejouable (ou « suspicion ») ; avis sur les
   12 choix de la 23 ; ce qui n'a pas été vérifié.

## Téléphones

Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis, mais garder « Essai17d », ses notes et l'appairage « laptop ». **Pixel 9a
(`$PIXEL9A_SERIAL`) : aucune commande.** Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL`. Réseau parfois instable : mesurer avant
d'accuser l'app. Pas d'app avec icône sur le bus de la session.

## Conditions de succès

- Rapport écrit et commité ; **aucun autre fichier modifié** (le seul autre changement permis est sa ligne du tableau et les sections de
  ce fichier).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous.
- Committer le rapport et ce fichier : message en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. revue terminée (oui / en partie) ; 2. rapport écrit (chemin) ; 3. anomalies par gravité, résumées.
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

Rapport complet : [24-rapport-revue.md](24-rapport-revue.md) (en-tête, synthèse, vérifications relancées, anomalies avec
`fichier:ligne`, verdict sur les 12 points de la 23, gravité des deux cas ouverts, avis sur les 12 choix, ce qui n'a pas été
vérifié, annexe avec la source de chaque test de preuve et sa commande).

- **Aucun code modifié.** Les tests de preuve ont été copiés dans le dépôt le temps de les lancer, puis retirés ; les corrections
  de la 23 retirées une à une le temps d'un essai, puis remises (`git checkout`). `git status` propre après chaque essai ; seuls ce
  fichier, le rapport et la ligne du tableau sont commités.
- **Relancé** : suite complète deux fois (vert : Android 810, `:shared` 227 + 227, `:desktop` 725) ; bout en bout
  `sync-e2e.sh --build --usb --window` ; site ; paquet (résultats dans le rapport).
- **Corrections de la 23 prouvées** : retirer `if (!again)`, le contrôle de la note tenue dans la transaction d'Android, la tenue
  avant lecture ou le contrôle des identités de la restauration fait échouer chaque fois le test de la 23.
- **Anomalies** : 0 bloquant ; 2 à corriger : (1) les deux cas laissés ouverts par la 23 perdent du contenu (3 tests rouges, 2
  témoins verts avec un téléphone qui garde `sentRevision` / `seenRevision`, simulation de la 23 rouge 2 fois sur 6 000 avec le
  téléphone réel) et le site promet le contraire ; (2) `devices.json` du PC illisible au lancement : le téléphone s'entend dire
  « oublié » et retire le PC. 6 remarques (message d'oubli seulement sur l'écran « Appareils », charge de `TransportReview22Test`
  pendant la suite parallèle, tenue de `setState` sans test, widgets, `VACUUM` à chaque sauvegarde en quittant une note, divers).
- Commit `980cac52` de l'orchestrateur arrivé pendant la revue (décision : migration Room 16) : documentation seulement, pris en
  compte dans le rapport.
- Pixel 7 seulement (par `sync-e2e.sh`) ; aucune capture d'écran ; rien sur le Pixel 9a.

## Questions pour l'utilisateur

Aucune question bloquante. À décider avec le rapport (après l'évaluation par fable) : faut-il traiter dans la même correction que la
migration Room 16 les remarques 3 (message d'oubli hors de l'écran « Appareils ») et 4 (`TransportReview22Test` hors de la suite
parallèle) ?

## Choix à vérifier avec l'utilisateur en fin d'étape

1. Gravité de l'anomalie 1 : « à corriger » et non « bloquant », parce qu'il faut une copie ancienne de la base du téléphone (données
   dans le dossier public, outil de synchronisation de fichiers) ou du PC, et une suite d'événements rare ; la migration Room 16 est
   déjà décidée.
2. Les tests de preuve ne sont pas commités (règle de l'utilisateur) : leur source est dans l'annexe du rapport, à reprendre comme
   tests rouges de la correction suivante.

### Statut

`done` : revue terminée, rapport [24-rapport-revue.md](24-rapport-revue.md) ; seuls ce fichier, le rapport et la ligne du tableau
de la spec sont commités (commit « docs: rapport de la troisième revue (sous-étape 24) »), rien n'est poussé.
