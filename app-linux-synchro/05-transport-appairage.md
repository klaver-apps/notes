# 05 Transport et appairage

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 02. Statut : tableau de la spec.

## Objectif

Le téléphone et le PC se trouvent sur le réseau local, s'appairent une fois de façon sûre (confirmation sur les deux appareils), puis
ouvrent à la demande un canal authentifié et chiffré pour échanger des messages. Côté Android : un écran « Appareils » (appairer, lister,
oublier un appareil) selon Ardoise et Commons. Côté PC : l'écoute sur le réseau (y compris en mode sans fenêtre) et une interface minimale
d'appairage.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md` (Commons et Ardoise pour l'écran Android)
2. La spec : « Décisions prises » (port, permissions), « Synchro attendue », « Environnement de test », « Pare-feu », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [02](02-squelettes-shared-desktop.md)
4. `android/src/main/AndroidManifest.xml`, un écran de réglages Android existant comme modèle
   (`presentation/activity/main/fragment/settings/`)

## Contexte utile

- Port **47231/tcp** pour la synchro, **5353/udp** pour mDNS. Avahi est actif sur le laptop ; KDE Connect écoute déjà sur 1716 (pas de
  conflit). ufw est actif : les règles sont ajoutées par l'utilisateur (section « Pare-feu » de la spec). Si elles ne le sont pas encore
  et que la connexion du téléphone vers le PC échoue, s'arrêter et le dire.
- Notes Android n'a aujourd'hui **aucune** permission réseau (`ACCESS_NETWORK_STATE` est même retirée par `tools:node="remove"`). Ajouter
  `INTERNET` ; prévoir `ACCESS_LOCAL_NETWORK` (obligatoire en ciblant l'API 37, Android 17).
- Contraintes de la synchro attendue : pas de service au premier plan permanent, pas de notification permanente ; le téléphone ne peut pas
  écouter quand Notes est fermée.
- Pixel 7 de test : sur le même Wi-Fi ; les agents peuvent tout y faire (interface via adb, captures). Pixel 9a : jamais.
- Pendant les tests, les clés et l'état côté PC vont dans le dossier de données isolé (02).
- Interfaces : la **04** (en parallèle) définit le contenu des messages ; la **07** construit la synchro sur ce canal (connexion,
  envoi et réception, identité de l'appareil, événements de connexion et de perte). Documenter l'interface pour elle.

## Tâches

1. Découverte des appareils sur le réseau local, des deux côtés.
2. Appairage avec confirmation sur les deux appareils ; refus de tout appareil non appairé ; possibilité d'oublier un appareil.
3. Canal authentifié et chiffré, avec négociation de version du protocole.
4. Écran Android « Appareils » (chaînes de texte dans les ressources, au moins anglais et français), accessible depuis les réglages.
5. Côté PC : écoute dans l'app et en mode sans fenêtre ; interface minimale d'appairage.
6. Permissions Android et leur demande au bon moment.
7. Tests automatisés, dont un essai réel : le Pixel 7 s'appaire avec une instance PC en mode sans fenêtre et échange un message ; un
   appareil inconnu est refusé ; un appareil oublié ne peut plus se connecter.

## Choix techniques

À la charge du sous-agent : découverte, cryptographie et certificats, déroulé de l'appairage (code à comparer, QR code, autre), stockage
des clés des deux côtés, format des trames, versionnage du protocole, cycle de vie de la connexion sur Android. Les exposer dans « Notes du
sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans « Choix à vérifier avec
l'utilisateur en fin d'étape ».

## Hors périmètre

Le contenu des messages et la fusion (04), l'orchestration de la synchro et ses déclencheurs (07), la barre système (16).

## Conditions de succès

- Android vert : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` (images de référence du nouvel écran
  comprises).
- Tests de `:shared` et `:desktop` verts.
- Essai réel Pixel 7 ↔ PC réussi et décrit dans les notes (commandes pour le rejouer).

## Actions de l'utilisateur

Ouvrir les ports dans ufw si ce n'est pas fait (section « Pare-feu » de la spec). En fin d'étape, préparer une courte liste numérotée pour
que l'utilisateur fasse un appairage lui-même (Pixel 7 et app PC ouverte) : action et résultat attendu à chaque point.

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
