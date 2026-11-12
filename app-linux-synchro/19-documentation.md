# 19 Documentation

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high` (changé par l'utilisateur le 2026-11-12). Dépend de : 18. Statut : tableau de la spec.

## Objectif

La documentation du dépôt décrit les deux apps et la synchro : site Docusaurus (installation de l'app PC, appairage, synchro, dépannage
dont le pare-feu), `README.md`, `CLAUDE.md` et `AGENTS.md` (arborescence `android/`, `desktop/`, `shared/`, conventions du code partagé,
commandes), politique de confidentialité (Notes utilise désormais le réseau local).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier
3. Ce fichier, puis les notes de tous les sous-agents (choix retenus, commandes, ports, formats)
4. `documentation/` (Docusaurus : `docs/`, `docusaurus.config.*`, `sidebars.*`), `README.md`, `Privacy-Policy.md`,
   `documentation/docs/security-privacy.mdx`

## Contexte utile

- Ports : 47231/tcp (synchro), 5353/udp (mDNS) ; commandes ufw dans la spec.
- Node est disponible via nvm (`~/.nvm`) pour construire le site ; sinon `mise` (règle 5).
- Ne pas recopier le contenu des fichiers de sous-étapes : la doc s'adresse aux utilisateurs et aux contributeurs.

## Tâches

1. Pages Docusaurus : app PC (installation, démarrage automatique), appairage, synchro (comportement attendu, limites : réseau local,
   délai quand Notes est fermée), notes masquées sur PC, dépannage (pare-feu, découverte, appareil oublié).
2. `README.md` : les deux apps, liens vers la doc.
3. `CLAUDE.md` et `AGENTS.md` : arborescence, commandes desktop et `:shared`, règles du code partagé, tests.
4. `Privacy-Policy.md` et `security-privacy.mdx` : réseau local seulement, aucun serveur, chiffrement, données sur le PC.
5. Construire le site pour vérifier qu'il n'y a pas de lien cassé.

## Hors périmètre

Code de l'app.

## Conditions de succès

- Le site Docusaurus se construit sans erreur ni lien cassé.
- `git grep -n 'app/src'` ne renvoie que des textes historiques.
- Chaque commande citée dans `CLAUDE.md` a été lancée au moins une fois avec succès (liste dans les notes).

## Actions de l'utilisateur

Aucune.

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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
