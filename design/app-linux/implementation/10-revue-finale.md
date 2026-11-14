# 10 Revue finale

> Sous-étape de [implementation](../implementation.md). Modèle : `opus` / `high`. Dépend de : 01 à 09. Statut : tableau de la spec.

## Objectif

Une relecture indépendante de tout le chantier, **sans le contexte des autres sous-agents** (c'est voulu), qui relance les vérifications
et écrit un rapport. **Ne corrige rien et ne committe rien** (sauf son rapport et la mise à jour du tableau). Les corrections seront une
sous-étape ajoutée par l'orchestrateur après la revue avec l'utilisateur.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. Ce fichier, `design/app-linux/implementation.md`, puis chaque fichier de `design/app-linux/implementation/` (consignes, notes, choix à
   vérifier), `correspondance-jetons.md`.
3. `design/app-linux/maquette.html`.
4. Le diff du chantier : `git log --oneline` depuis le commit du découpage, `git diff <commit du découpage>..HEAD`, et dans `../commons`
   le ou les commits de 01.

## Tâches

1. Pour **chaque** sous-étape : vérifier point par point ses tâches et conditions de succès, **en relançant les commandes** (avec
   `export JAVA_HOME=~/android-studio/jbr`) : `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck
   assembleDebug`, `captureWindow` (accueil, note ouverte, clair et sombre), build du site.
2. Le code contre la spec : décisions de l'utilisateur (enregistrement 1 s + Ctrl+S + en quittant un onglet, aucun indicateur « non
   enregistré », jetons dans Commons, couleur de la note dans le panneau), critères d'acceptation globaux, chaque fonction d'avant
   atteignable.
3. Intégrité des notes avec plusieurs onglets : relire le modèle de 03 (note tenue, fusion dans un onglet inactif, `PendingWrites` à
   l'arrêt, notes masquées, verrouillage, note supprimée) et ses tests ; chercher un chemin qui perd une modification.
4. Règles du projet : pas de valeur de jeton, d'icône, de chaîne ou de police recopiée dans `desktop/` ; textes par `stringResource`,
   clés `desktop_*` dans `values` et `values-fr` ; état dans un modèle testé, composables qui lisent des `StateFlow` ; pas de travail lourd
   sur le fil de l'interface ; pas de SQL hors de la couche de données ; Commons changé dans son dépôt (branche `klaver`) ; tests sans
   presse-papiers, navigateur, dialogues, micro ni vraie notification ; images Roborazzi en clair et en sombre ; images regardées
   (échantillon).
5. La documentation (`CLAUDE.md`, site) contre le code.
6. Les « Choix à vérifier » de chaque sous-étape : correspondent-ils au code ? Avis : garder, changer, à discuter.
7. Écrire `design/app-linux/implementation/10-rapport-revue.md` : en-tête (commit vérifié, date, méthode), synthèse, tableau des
   vérifications relancées (commande, résultat), anomalies (`fichier:ligne`, constat, règle violée, gravité `bloquant` / `à corriger` /
   `remarque`, correctif proposé), avis sur les choix.

## Hors périmètre

Toute correction.

## Conditions de succès

Rapport écrit, chaque sous-étape vérifiée, chaque commande relancée avec son résultat.

## Actions de l'utilisateur

Aucune (la revue du rapport avec l'utilisateur est faite par l'orchestrateur).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (`design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- Committer seulement le rapport et la ligne du tableau (`docs: rapport de revue du nouveau design de l'app PC`), lignes
  d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
