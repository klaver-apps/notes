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
4. `archive/document-scanning/design/design.md`, `docs/agent/documents-scan.md` et les pages de `docs/agent/` touchées par le chantier.
5. Le code : `git log` depuis le commit `b6285c23` (la spec) dans Notes, et sur `klaver` dans `../commons` pour la même période ; puis les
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
   - pas de texte en dur, design commun sur le PC (aucun token, icône, chaîne ni police recopiés), `SystemFormats` pour les dates et nombres ;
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

- Rapport : [`22-rapport-revue.md`](22-rapport-revue.md), à `a8dc0c22` (Commons `d5c30fab8`), le 2026-12-09.
- Méthode : huit relecteurs sans contexte, en lecture seule, un lot de sous-étapes chacun. Le relecteur principal a vérifié
  lui-même dans le code les anomalies les plus lourdes, puis relancé les commandes une à une (`--max-workers=1`).
- Relancé : build du site (vert) ; `:desktop:packageDebian` (vert) et contenu du `.deb` (OpenCV natif dans le paquet, hors de
  `/tmp`) ; `assembleDebug assembleDebugAndroidTest` ; sur le Pixel 7, par `am instrument`, les classes sans `UiTestBase` ni
  écriture dans la vraie base : 5 vertes, **`Migration14EncryptedTest` rouge** ; trois fois les tests instables du PC (verts) ;
  tests ciblés d'Android : **`NoteModelLifecycleFuzzTest` rouge une fois sur quatre** (graine 24).
- Non relancé : `sync-e2e.sh`, `backup-e2e.sh` et `connectedDebugAndroidTest`. Les scripts appairent puis oublient un PC d'essai,
  et `connectedDebugAndroidTest` efface les données de l'app ; or la consigne interdisait de toucher à l'appairage. Ni « Tout
  vérifier » en entier : il était vert juste avant, et la consigne demandait de ne relancer que l'utile.
- Le Pixel 7 garde l'app debug de `a8dc0c22` et l'APK de test (`com.klaver.notes.test`), installés par `adb install -r`, données
  gardées.
- Bilan : 0 bloquant ; 20 à corriger, dont 3 défauts de l'app (« Détecter » sur le fil principal, PDF signé moins une page exporté
  tel quel, dossier affiché ou enregistré selon le minutage), des tests et des textes, et 9 points de documentation ; 31 remarques.

## Questions pour l'utilisateur

1. Lancer une sous-étape de corrections pour les 20 points « à corriger » du rapport ? Et lesquelles des 31 remarques y joindre ?
   (Recommandé : `deleteLabel` et les écritures du PC par `PendingWrites`, journaux de debug, composants vers Commons.)
2. `sync-e2e.sh --usb` et `backup-e2e.sh` complets : à faire dans cette sous-étape de corrections, avec l'appairage d'un PC
   d'essai sur le Pixel 7 (A11) ?
3. Les choix « à discuter » du rapport : 16.5, 18.6, 19 (seuils), A30 et G2, 21g.10, 21f C.

## Choix à vérifier avec l'utilisateur en fin d'étape

- Gravités : une anomalie de l'app sans perte de données ni plantage est classée « à corriger », jamais « bloquant ». Le défaut
  des écritures non attendues à la fermeture (`deleteLabel` et les autres, antérieur au chantier, au pire un geste perdu) est classé
  « remarque ».
- Les tests à délai réel (A3, remarque 13) sont jugés sur 4 et 3 passages : c'est peu pour conclure.
