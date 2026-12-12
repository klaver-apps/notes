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
   travail lourd sur le fil principal, pas de texte en dur, Commons et son design non recopiés (tokens générés), identifiants hérités de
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

## Notes du sous-agent

Rapport complet : [20-rapport-revue.md](20-rapport-revue.md) (en-tête, synthèse, vérifications relancées, anomalies avec
`fichier:ligne`, avis sur les choix, points ouverts, ce qui n'a pas été vérifié).

- **Relancé** : suite complète (Android 795, `:shared` 210 + 210, `:desktop` 706 : vert du premier coup, 13 min 25 s) ;
  `scripts/sync-e2e.sh --build --usb --window` sur le Pixel 7 (102/102) ; site Docusaurus ; paquet `.deb` ; tests sensibles au
  temps, trois fois chacun ; conditions de succès de la 01 ; identifiants NotallyX ; migrations ; permissions.
- **Essais faits pour prouver deux anomalies** : app PC sans fenêtre sur un dossier que l'app prend pour le vrai
  (`XDG_DATA_HOME` du scratchpad, `--key-store file`, jamais le portefeuille ni le vrai dossier), supprimé ensuite ; récepteur de
  debug du Pixel 7 avec un nom en `../` (fichier écrit puis supprimé). Aucun écran capturé, rien sur le Pixel 9a.
- **Anomalies** : 1 bloquant (récepteur de debug d'Android ouvert à toutes les apps : appairage forcé, suppressions, chemins `../` ;
  bloquant pour le Pixel 9a, où va le build debug), 2 à corriger (`--control` `data dump` / `pairing` sur le vrai dossier du PC,
  qui contournent les notes masquées et l'écran « Appareils » ; tests sensibles au temps), 6 remarques (la dernière regroupe cinq points mineurs).
- **Rien corrigé** (revue seulement) ; seuls ce fichier, le rapport et la ligne du tableau sont commités.

## Questions pour l'utilisateur

Aucune question bloquante. À trancher à la revue (détail dans le rapport) : corriger les anomalies 1 et 2 avant d'installer la
nouvelle version sur le Pixel 9a et d'utiliser l'app PC sur les vraies données ; les choix « à discuter » (éditeur du PC qui tient sa
note pendant toute l'édition, sauvegardes sans mot de passe qui contiennent les notes masquées, imports offerts sur le PC seulement,
corbeille jamais vidée seule, HiDPI, titre en demi-gras, liens amont du site).

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Gravité « bloquant » de l'anomalie 1** : le récepteur n'existe que dans le build debug ; il est classé bloquant parce que la
   mémoire de l'agent principal dit que c'est le build debug qui va sur le Pixel 9a personnel. Si seul un build release y va, c'est
   « à corriger ».
2. **Tests instrumentés Android et `backup-e2e.sh` non relancés** : ils désinstallent ou vident l'app du Pixel 7 (la liste « Essai17d »
   et l'appairage « laptop » seraient perdus) ; leur code n'a pas changé depuis la 16b et la 15.
3. **Le Pixel 7 garde le build de `3426f4fc`** (installé par `--build` de la suite de bout en bout), ses 7 notes et ses appairages.

### Statut

`done`, commit « docs: rapport de revue de l'app Linux synchronisée » (rapport et ligne du tableau seulement), non poussé.
