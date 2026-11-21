# 16 Android : langues OCR

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high` (choisi par l'utilisateur à la place de `fable`
> malgré la partie réseau). Dépend de : 12. Statut : tableau de la spec.

## Objectif

Un réglage Android des langues OCR, selon le design :

- les langues embarquées (`fra`, `eng`), qu'on ne peut pas supprimer ;
- la liste des langues téléchargeables (nom, taille) ;
- le téléchargement avec progression et annulation, et la suppression ;
- le choix des langues utilisées par l'OCR.

Le téléchargement est sûr et se fait seulement à la demande de l'utilisateur. La politique de confidentialité et le site disent ce qui
part sur le réseau.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (la phrase « only reaches paired devices of the local network » sera à compléter).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D12, D18, « Règles du chantier » (**Réseau**), D17 (langues hors des
   sauvegardes, voir 07).
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (réglage des langues, erreurs), `docs/agent/documents-scan.md` (interface
   des langues de 12).
4. FairScan :
   - `app/…/data/OcrLanguageRepository.kt` (téléchargement depuis `raw.githubusercontent.com/tesseract-ocr/tessdata_fast`),
     `data/OcrLanguage.kt` et son test ;
   - `ui/screens/settings/OcrLanguagesScreen.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`.
5. `Privacy-Policy.md`, `docs/agent/documentation-site.md`, les pages de confidentialité et de sécurité du site
   (`documentation/docs/`), les réglages Android et `NotesPreferences`.

## Contexte utile

- **Règle réseau du chantier** :
  - le seul accès hors du réseau local de l'app est ce téléchargement ;
  - **à la demande** de l'utilisateur, jamais automatique, ni en fond, ni au démarrage ;
  - en HTTPS, vers des URL fixées (commit de `tessdata_fast` épinglé, le même que pour `fra` et `eng` en 02) ;
  - SHA-256 vérifié : un fichier faux est jeté et jamais utilisé.
- **Empreintes** : il faut une table des SHA-256 de chaque langue proposée, au commit épinglé. Le sous-agent choisit comment la faire :
  par exemple, télécharger une fois chaque fichier pendant le développement et committer la table (jamais de binaire dans le dépôt). Il
  choisit aussi quelles langues proposer (toutes celles de `tessdata_fast`, ou une liste). Les deux choix sont à noter.
- **Tests** : avec un faux serveur local, **jamais le vrai réseau dans les tests**. Cas à couvrir : téléchargement réussi, empreinte
  fausse, coupure, annulation, reprise ou non selon le choix fait.
- **Stockage** : les langues téléchargées sont dans les fichiers de l'app, à côté des langues embarquées (12), hors des sauvegardes.
  Préférences par `NotesPreferences`, pas de DataStore.
- **Interface** : l'écran des langues est un écran des documents (Compose, D18). Son entrée se trouve dans les réglages de l'app (Views).
- **Confidentialité** : `Privacy-Policy.md` et le site disent ce qui part sur le réseau (une requête à GitHub, donc l'adresse IP), quand
  (seulement à la demande), et que rien d'autre ne sort. La phrase d'`AGENTS.md` sur le réseau est complétée. Le site se vérifie avec
  `npm run build` dans `documentation/`.

## Tâches

1. Reprendre et adapter le dépôt des langues de FairScan, avec les empreintes et les URL épinglées.
2. Faire l'écran des langues selon le design : embarquées, téléchargeables avec leur taille, progression, annulation, suppression, choix
   des langues utilisées, erreurs (réseau, empreinte).
3. Brancher le choix des langues sur l'OCR (12).
4. Écrire les tests : faux serveur, empreintes, annulation, langues embarquées non supprimables, choix des langues, Roborazzi de l'écran
   (clair et sombre, états du design).
5. Mettre à jour `Privacy-Policy.md`, les pages du site concernées et `AGENTS.md`.
6. Mettre à jour `docs/agent/documents-scan.md`.
7. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

L'OCR lui-même (12) ; les crédits (20).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert, aucun test qui sort sur le réseau.
- `npm run build` dans `documentation/` : vert.
- Le code relu ne lance aucun téléchargement sans geste de l'utilisateur.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`).

## Actions de l'utilisateur

Le sous-agent installe l'app, puis s'arrête avec une liste numérotée de vérifications sur le Pixel 7 : pour chaque point, l'action à faire
et le résultat attendu.

Exemples de points :

- ouvrir le réglage des langues : `fra` et `eng` embarquées, sans bouton de suppression ;
- télécharger une langue (par exemple l'allemand), avec sa progression ;
- annuler un téléchargement ;
- supprimer une langue téléchargée ;
- choisir les langues utilisées ;
- scanner une page en allemand et chercher un de ses mots ;
- en mode avion, tenter un téléchargement : le message d'erreur s'affiche.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour installer sur
  le Pixel 7 et relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
