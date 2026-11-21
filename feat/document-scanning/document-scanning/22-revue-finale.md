# 22 Revue finale

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 21. Statut : tableau de la spec.

## Objectif

Une revue complète et indépendante du chantier. Le relecteur n'a aucun contexte des autres sous-agents, et c'est voulu : il relit les
consignes, la spec, le code, les tests et la documentation, et relance les vérifications. Il **ne corrige rien** et **ne committe
rien**, sauf son rapport. Il écrit `22-rapport-revue.md` dans ce dossier.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`, en entier.
2. La spec [`../document-scanning.md`](../document-scanning.md), en entier : suivi, critères d'acceptation, décisions D1 à D37, règles du
   chantier.
3. Ce fichier, puis **chaque** fichier de sous-étape (01 à 21) : tâches, conditions de succès, « Notes du sous-agent », « Choix à
   vérifier ».
4. `feat/document-scanning/design/design.md`, `docs/agent/documents-scan.md` et les pages de `docs/agent/` touchées par le chantier.
5. Le code : `git log` depuis le commit `f758618b` (la spec) dans Notes, et sur `klaver` dans `../commons` pour la même période ; puis les
   fichiers changés.

## Contexte utile

- Le relecteur est seul : il ne pose aucune question pendant la revue et ne demande rien à l'utilisateur. Ses doutes vont dans le rapport.
- Pixel 7 (D35) : utilisable pour relancer les tests instrumentés et les essais, toujours avec `adb devices -l` et la série. Jamais le
  Pixel 9a, aucune capture.
- Les corrections éventuelles feront une sous-étape ajoutée par l'orchestrateur, après la revue avec l'utilisateur.

## Tâches

1. Pour **chaque** sous-étape (01 à 21), vérifier point par point les tâches et les conditions de succès, **en relançant les
   commandes**. Avec `export JAVA_HOME=~/android-studio/jbr`, au moins :
   - la commande « Tout vérifier » de `CLAUDE.md` et les tests du module de 03 ;
   - `npm run build` dans `documentation/` ;
   - `:desktop:packageDebian` et le contenu du `.deb` (`dpkg-deb -c`, sans l'installer) ;
   - les tests instrumentés ajoutés, sur le Pixel 7 ;
   - `sync-e2e.sh` et `backup-e2e.sh` si le temps le permet.
2. Vérifier le code contre la spec : chaque décision D1 à D37, les critères d'acceptation globaux et les règles du chantier.
3. Vérifier les règles du projet (`CLAUDE.md`, `AGENTS.md`) :
   - intégrité des données : migrations non destructives et testées, base chiffrée comprise ; restauration qui ajoute ; fusion sans
     perte ;
   - jamais `INSERT OR REPLACE` ; pas de SQL hors de `NotesWriter` sur le PC ; tables de synchro par `SyncDao` seulement ;
     `SyncSessionSimulationTest` vert et non affaibli ;
   - pas de travail lourd sur le fil principal ;
   - pas de texte en dur, Ardoise sur le PC (aucun token, icône, chaîne ni police recopiés), `SystemFormats` pour les dates et nombres ;
   - Commons non recopié dans Notes, composants ajoutés à Commons dans des commits à part ;
   - identifiants hérités de NotallyX intacts ;
   - dépendances ajoutées justifiées et listées dans les crédits ;
   - règle réseau (téléchargement des langues seulement à la demande, HTTPS, SHA-256, aucun test sur le vrai réseau) ;
   - notes masquées (jamais listées hors de leur écran, `Thumbnails` `keep = false`) ;
   - `PrivateTemp` seul lieu du clair sur le PC ; OpenCV hors de `/tmp` ;
   - en-têtes de FairScan gardés ;
   - un test rouge avant chaque correction de bug notée.
4. Vérifier la documentation : `docs/agent/documents-scan.md` dans la table de `CLAUDE.md`, `AGENTS.md`, le site, les crédits (D20),
   `Privacy-Policy.md`.
5. Relire les « Choix à vérifier » de chaque sous-étape : correspondent-ils au code ? Donner un avis pour chacun : garder, changer, ou à
   discuter.
6. Écrire `22-rapport-revue.md` :
   - en-tête : commit vérifié (Notes et Commons), date, méthode ;
   - synthèse ;
   - tableau des vérifications relancées (commande, résultat) ;
   - anomalies : `fichier:ligne`, constat, règle violée, gravité (`bloquant` / `à corriger` / `remarque`), correctif proposé ;
   - avis sur les choix à vérifier.

## Hors périmètre

Toute correction du code, de la documentation ou des tests ; tout commit autre que celui du rapport.

## Conditions de succès

- `22-rapport-revue.md` existe et suit le plan de la tâche 6.
- Chaque sous-étape et chaque décision a été vérifiée, et le rapport le montre.
- Les commandes relancées et leurs résultats sont dans le rapport.

## Actions de l'utilisateur

Aucune pendant la revue. L'orchestrateur présente ensuite le rapport à l'utilisateur et décide avec lui des corrections.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous.
- Committer seulement le rapport, sa ligne du tableau et ce fichier : `docs: rapport de revue du chantier Documents et scan`, message en
  français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. rapport écrit
  (chemin, nombre d'anomalies par gravité) ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
