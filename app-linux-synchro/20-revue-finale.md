# 20 Revue finale

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : toutes. Statut : tableau de la spec.

## Objectif

Une revue complète et indépendante de tout le travail, par un agent **sans le contexte des autres sous-agents** (c'est voulu). Elle ne
corrige rien et ne committe rien de code : elle écrit le rapport `20-rapport-revue.md` dans ce dossier.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier
3. Ce fichier, puis chaque fichier de sous-étape de ce dossier (consignes, notes, choix à vérifier)
4. Le code et les tests de `android/`, `shared/`, `desktop/` concernés (`git log` depuis le début du chantier)

## Contexte utile

- Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis. Pixel 9a : jamais.
- Règles de la spec : pas de capture de l'écran entier, dossier de données isolé, pas de micro.

## Tâches

1. Pour **chaque** sous-étape : vérifier point par point ses tâches et ses conditions de succès, **en relançant les commandes**.
2. Vérifier le code contre la spec et les règles du projet (`AGENTS.md`) : intégrité des données, migrations non destructives, pas de
   travail lourd sur le fil principal, pas de texte en dur, Commons et Ardoise non recopiés (tokens générés), identifiants hérités de
   NotallyX intacts, dépendances justifiées, permissions Android minimales.
3. Vérifier les points de sécurité : appairage, refus des appareils inconnus, chiffrement des données sur le PC, notes masquées absentes de
   partout, mot de passe de session jamais stocké.
4. Rejouer la suite de bout en bout de la 18.
5. Vérifier la documentation et la section « Outils installés sur le laptop » de la spec.
6. Pour chaque « choix à vérifier » : correspond-il au code ? Avis : garder, changer, à discuter.

## Hors périmètre

Toute correction.

## Conditions de succès

`20-rapport-revue.md` écrit, avec : en-tête (commit vérifié, date, méthode), synthèse, tableau des vérifications relancées et de leurs
résultats, anomalies (`fichier:ligne`, constat, règle violée, gravité `bloquant` / `à corriger` / `remarque`, correctif proposé), avis sur
les choix.

## Actions de l'utilisateur

Aucune (la revue avec l'utilisateur est menée ensuite par l'orchestrateur).

## Fin de la sous-étape

- Mettre à jour sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref) ; committer seulement le rapport et
  cette mise à jour (`docs: rapport de revue de l'app Linux synchronisée`), lignes d'attribution demandées par l'environnement. Ne jamais
  pousser.
- Rapport final en trois points : 1. revue terminée (oui / non / en partie) ; 2. rapport écrit ; 3. nombre d'anomalies par gravité.
- Ne jamais poser de question directement à l'utilisateur : l'écrire dans le rapport.
