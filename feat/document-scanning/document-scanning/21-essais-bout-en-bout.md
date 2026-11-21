# 21 Essais de bout en bout

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 20. Statut : tableau de la spec.

## Objectif

Les essais de bout en bout des documents entre le Pixel 7 et le PC passent : synchro, sauvegardes, et refus d'une ancienne version de
l'autre app. L'utilisateur a ensuite fait la liste de vérifications finale du chantier, et ses résultats sont notés.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : critères d'acceptation globaux, D15, D25, D35, « Règles du chantier »
   (Pixel 7).
3. Ce fichier, puis `docs/agent/documents-scan.md`, `docs/agent/synchronisation.md`, `docs/agent/desktop-sauvegardes.md`, et les
   « Notes du sous-agent » de [06](06-synchronisation.md) et de [07](07-sauvegardes.md) (comment lancer les essais étendus).
4. `scripts/sync-e2e.sh`, `scripts/backup-e2e.sh`, `docs/agent/desktop-commandes.md`.

## Contexte utile

- **Pixel 7 (D35)** : branché, utilisable sans demander ; toujours `adb devices -l` et la série. Jamais le Pixel 9a. Pas de capture
  d'écran ni de dump d'interface. Si l'écran est verrouillé, le dire dans le rapport : l'orchestrateur demande le geste.
- **Ancienne version qui refuse (D15)** : construire l'app PC d'avant la montée du format (commit d'avant 06), dans un worktree à côté
  du dépôt pour que `../commons` reste juste. Si Commons a changé depuis et que l'ancien commit ne compile plus, prendre aussi un
  worktree de Commons au commit qui correspond. Lancer cette ancienne app sur un dossier d'essai neuf (`--data-dir … --trial`), appairée
  au Pixel 7 qui a la nouvelle app. Les deux écrans « Appareils » doivent dire « mettez à jour l'app », et rien ne se perd. Ne jamais
  installer une ancienne app sur le téléphone par-dessus la nouvelle : sa base est plus récente.
- **Un bug trouvé** : d'abord un test rouge, puis la correction. Si la correction touche une partie critique (synchro, bases,
  sauvegardes) et n'est pas petite, ne pas la faire : l'écrire dans « Questions pour l'utilisateur » et s'arrêter. L'orchestrateur
  ajoutera une sous-étape pour `fable`.
- Toujours des dossiers de données d'essai ; jamais le vrai dossier de l'utilisateur ; refermer les fenêtres lancées.

## Tâches

1. Lancer `scripts/sync-e2e.sh` et `scripts/backup-e2e.sh` avec des documents (Pixel 7 ↔ PC), et noter les commandes et les sorties.
2. Faire l'essai de l'ancienne app PC qui refuse la session, et noter le résultat.
3. Lancer la commande « Tout vérifier » de `CLAUDE.md`, avec les tests du module de 03.
4. Préparer la liste de vérifications finale pour l'utilisateur (voir « Actions de l'utilisateur ») : app installée sur le Pixel 7, app
   PC sur un dossier d'essai neuf, appairée, avec les commandes pour la lancer et pour effacer le dossier ensuite.
5. Noter les résultats de l'utilisateur et ce qui reste ouvert, dans ce fichier et dans `docs/agent/documents-scan.md`.

## Hors périmètre

Les nouvelles fonctions ; les corrections d'une partie critique (sous-étape ajoutée par l'orchestrateur).

## Conditions de succès

- `sync-e2e.sh` et `backup-e2e.sh` passent avec des documents.
- L'ancienne app PC refuse la session avec le message attendu, et rien ne se perd.
- La commande « Tout vérifier » de `CLAUDE.md` est verte (avec `export JAVA_HOME=~/android-studio/jbr`).
- L'utilisateur a rendu ses résultats sur la liste finale, et ils sont notés.

## Actions de l'utilisateur

Une liste numérotée de vérifications, sur le Pixel 7 et le PC, avec pour chaque point l'action à faire et le résultat attendu. Elle
couvre au moins :

1. scanner un vrai document de plusieurs pages ;
2. OCR et recherche, sur les deux appareils ;
3. export du PDF et son ouverture, sur les deux appareils ;
4. retravail d'une page sur le PC, puis retour sur le téléphone (OCR refait) ;
5. document masqué, sur les deux appareils ;
6. sauvegarde puis restauration, dans les deux sens ;
7. ancienne version de l'autre app qui refuse la session.

Le sous-agent s'arrête avec cette liste. L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser. Supprimer les worktrees d'essai créés (`git worktree remove`).
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  essais (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
