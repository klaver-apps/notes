# 19 PC : retravail des pages

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high`. Dépend de : 03, 18. Statut : tableau de la spec.

## Objectif

Sur l'app PC, on retravaille les pages d'un document, selon le design : ordre, suppression, rotation, mode de couleur, et recadrage
manuel avec loupe sur la photo d'origine. Une page recadrée ou filtrée garde son texte et reçoit la marque « OCR à refaire ». Pour les
mêmes réglages, le résultat est le même qu'Android.

## À lire avant de commencer

1. `CLAUDE.md` (règles impératives du PC), `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D9, D10, D13, D25, « Règles du chantier » (comportement des deux côtés,
   PC), « Risques » (rendu Android / PC).
3. Ce fichier, puis `feat/document-scanning/design/design.md` et `maquette.html` (retravail d'une page sur le PC),
   `docs/agent/documents-scan.md` (module de 03 et versions d'OpenCV, API du PC de 04, fusion des pages de 06, recadrage Android de 11,
   onglet de 18).
4. FairScan, `app/…/ui/screens/crop/` : `CropScreen`, `CropScreenState`, `QuadOverlay`, `MagnifyingGlass`, `QuadEditingHandler`,
   `QuadCoordinateUtils`, et leurs tests. Ce sont des Compose Android, en grande partie portables vers Compose Desktop. Le recadrage
   Android repris en 11 est la référence.
5. `desktop/…/desktop/editor/` (onglet de document de 18), `docs/agent/desktop-bureau-paquet.md`.

## Contexte utile

- **D10** : recadrage **manuel** et filtres avec le module de 03 (OpenCV sur JVM, chargé hors de `/tmp`). Le quadrilatère proposé est
  l'image entière, ou la détection OpenCV classique ; pas de TFLite sur le PC.
- **D25** : une page recadrée ou filtrée garde son ancien texte (la recherche la trouve encore) et reçoit la marque « OCR à refaire ».
  Le téléphone refait l'OCR (12) et renvoie le texte par la synchro (06).
- **Comportement des deux côtés** : la logique du recadrage et des filtres (état du quadrilatère, coordonnées, traitement) est dans le
  code commun, ou portée avec ses tests et testée des deux côtés. Le choix revient au sous-agent : par exemple, la logique sans Compose
  partagée par le module de 03 ou par `:shared`, et l'interface propre à chaque app.
- **Même résultat qu'Android** : les tests comparent, sur des images de référence, Android (Robolectric ou tests JVM du module) et le PC,
  pour les mêmes réglages. OpenCV peut différer entre Android et JVM (voir les notes de 03) : si le résultat n'est pas identique au bit
  près, définir et documenter une tolérance.
- **Écritures** : par `NotesWriter` (API du PC de 04) ; un enregistrement fusionne (`EditorStore`). Fichiers chiffrés par
  `AttachmentStore`, images en clair seulement dans `PrivateTemp`.
- **Paquet** : OpenCV natif est dans le `.deb` depuis 03 ; vérifier que `:desktop:packageDebian` le contient toujours. L'installation du
  paquet reste à l'utilisateur.
- Ardoise, chaînes `desktop_*`, `SystemFormats`.

## Tâches

1. Faire le retravail des pages dans l'onglet de document de 18, selon le design : ordre, suppression, rotation, mode de couleur,
   recadrage manuel avec loupe sur l'original.
2. Enregistrer une page changée : page traitée recalculée, réglages, texte gardé, marque « OCR à refaire ».
3. Partager ou porter la logique du recadrage et des filtres, et la tester des deux côtés.
4. Écrire les tests : modèle sans interface, comparaison Android / PC sur des images de référence, page changée marquée, images
   Roborazzi en clair et en sombre.
5. Mettre à jour `docs/agent/documents-scan.md` et `desktop-editeur.md`.
6. Préparer l'essai PC ↔ Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

L'OCR sur le PC (D13, hors périmètre du chantier) ; le scanner à plat (D23).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck :shared:allTests :desktop:test :desktop:verifyRoborazziJvm :desktop:check` :
  vert.
- Les tests de comparaison Android / PC passent (tolérance documentée s'il y en a une).
- `./gradlew :desktop:packageDebian` : le `.deb` contient toujours OpenCV natif (`dpkg-deb -c`).

## Actions de l'utilisateur

Le sous-agent prépare l'essai. L'app debug est installée sur le Pixel 7 ; l'app PC tourne sur un dossier d'essai neuf, appairée au
Pixel 7 comme le fait `sync-e2e.sh`, avec les commandes pour la lancer et pour effacer le dossier ensuite. Un document scanné sur le
téléphone est synchronisé. Le sous-agent s'arrête ensuite avec une liste numérotée de vérifications : pour chaque point, l'action à faire
et le résultat attendu.

Exemples de points :

- sur le PC, changer l'ordre, tourner une page, changer le mode de couleur ;
- recadrer une page avec la loupe, supprimer une page ;
- synchroniser : le téléphone montre les pages changées ;
- après l'OCR refait en fond, chercher un mot de la page recadrée sur les deux appareils ;
- même rendu sur les deux appareils.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour l'essai à la
  main (dossier d'essai, installation sur le Pixel 7, effacement) et pour relancer les tests touchés (`CLAUDE.md`, « Après une
  modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
