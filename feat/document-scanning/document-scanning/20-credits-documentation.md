# 20 Crédits et documentation

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `medium`. Dépend de : 16, 19. Statut : tableau de la
> spec.

## Objectif

FairScan est crédité partout où D20 le demande, les licences des nouvelles dépendances sont listées, et la documentation du chantier
est complète : site Docusaurus, `docs/agent/documents-scan.md`, `AGENTS.md`, `CLAUDE.md`.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) en entier : décisions, règles, critères d'acceptation.
3. Ce fichier, puis `docs/agent/documents-scan.md` et les « Notes du sous-agent » des sous-étapes 02 à 19 (survol : ce qui a été fait et
   les choix).
4. `docs/agent/documentation-site.md`, `README.md`, `CONTRIBUTORS.md`, `Privacy-Policy.md`, `documentation/docs/` (dont `linux-app/`).
5. Les écrans « À propos » et licences d'Android et du PC (à trouver dans `presentation/` et `desktop/…/settings/`).

## Contexte utile

- **D19** : départ FairScan v2.4.0, commit `1f0fce5` (2026-11-18), copié une fois, sans suivi de l'amont.
- **D20**, crédits à mettre en place :
  - en-têtes de copyright de FairScan gardés dans chaque fichier repris ;
  - écrans « À propos » et licences, sur Android et sur le PC ;
  - `README.md` et `CONTRIBUTORS.md` ;
  - page Documents du site.
- **Licences à lister** :
  - FairScan (GPLv3), modèle de segmentation (licence notée en 02), `tessdata_fast` (Apache 2.0) ;
  - CameraX, LiteRT, OpenCV, `pdfbox-android`, Apache PDFBox, `tesseract4android` ;
  - `reorderable`, `zoomable`, et toute autre dépendance ajoutée par le chantier (voir les catalogues).

  Les écrans de licences existants de l'app sont la référence : les compléter, ne pas en créer un autre système.
- **Site** :
  - une page Documents : scan, import, partage, export, synchro, langues OCR et ce qui part sur le réseau ;
  - les pages de l'app Linux concernées (`documentation/docs/linux-app/` : utilisation, sauvegardes, dépannage) ;
  - les limites connues, si 06 les a changées ;
  - vérification par `npm run build` dans `documentation/` (les liens cassés font échouer le build).
- **Documentation des agents** : `docs/agent/documents-scan.md` est complète (modèle, API, flux, choix, commandes, pièges). Elle est dans
  la table « Où lire quoi » de `CLAUDE.md` (depuis 02, avec une ligne qui dit quand la lire). `AGENTS.md` décrit les modules, le type
  `DOCUMENT`, la règle réseau et la carte du dépôt. Les autres pages de `docs/agent/` touchées par le chantier sont justes.
- Pas de texte en dur dans les écrans : chaînes dans `android/src/main/res/values*/strings.xml` (clés `desktop_*` pour le PC).

## Tâches

1. Vérifier, par un script ou par `grep`, que chaque fichier repris de FairScan garde son en-tête. Corriger ce qui manque.
2. Compléter les écrans « À propos » et licences d'Android et du PC, `README.md` et `CONTRIBUTORS.md`.
3. Écrire la page Documents du site, et mettre à jour les pages de l'app Linux concernées.
4. Relire et compléter `docs/agent/documents-scan.md`, `AGENTS.md`, la table de `CLAUDE.md`, et les pages de `docs/agent/` touchées.
5. Ajouter les images Roborazzi des écrans de licences s'ils changent.

## Hors périmètre

Le code des fonctions (02–19) ; les essais de bout en bout (21).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :desktop:test :desktop:verifyRoborazziJvm` : vert.
- `npm run build` dans `documentation/` : vert.
- Aucun fichier repris de FairScan sans en-tête (commande et résultat notés).

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour relancer les
  tests touchés et le build du site (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
