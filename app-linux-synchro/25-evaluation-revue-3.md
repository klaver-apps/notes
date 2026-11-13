# 25 Évaluation par fable du rapport de la troisième revue

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-13 (règle de l'utilisateur : la
> revue d'opus est un rapport seul, évalué ensuite par fable ; seules les anomalies confirmées seront corrigées). Modèle : `fable` /
> `high`. Dépend de : 24. Statut : tableau de la spec.

## Objectif

Évaluer, sans le croire sur parole, le [rapport de la troisième revue](24-rapport-revue.md) (opus) : pour chaque anomalie et chaque
remarque, **rejouer la preuve** donnée en annexe (ou en construire une), lire le code concerné, et conclure :

- **confirmée** (preuve rejouée, gravité juste ou à revoir, et pourquoi) ;
- **écartée** (preuve fausse, scénario impossible, déjà corrigé ; dire pourquoi) ;
- **incertaine** (ce qui manque pour trancher).

Puis préparer la liste exacte de ce que la prochaine sous-étape de corrections devra faire, en tenant compte des **décisions de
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
3. Écrire `app-linux-synchro/25-evaluation.md` : tableau des points (verdict, gravité retenue, preuve rejouée et résultat, commande) ;
   puis la **liste des corrections à faire**, prête à être reprise telle quelle dans le fichier de la sous-étape de corrections (point
   par point : quoi, où, test rouge de départ, critère de succès), décisions de l'utilisateur comprises.

## Règles

- **Aucun code modifié** (app, tests, scripts, documentation). Les preuves s'écrivent hors du dépôt ou sans être committées, et le dépôt
  est remis exactement dans son état. Seuls changements permis : `25-evaluation.md`, les sections de ce fichier, sa ligne du tableau.
- Téléphones : Pixel 7 (`$PIXEL7_SERIAL`) permis en gardant « Essai17d », ses notes et l'appairage « laptop » ; **Pixel 9a
  (`$PIXEL9A_SERIAL`) : aucune commande**. Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL`. Pas d'app avec icône sur le bus de la
  session.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous.
- Committer l'évaluation et ce fichier : message en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. évaluation terminée ; 2. fichier écrit ; 3. points confirmés, écartés, incertains (résumé), et
  liste des corrections proposées.
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
