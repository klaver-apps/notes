# App Linux synchronisée avec Notes

Une app Linux (Compose Desktop) aux mêmes fonctionnalités et à l'apparence proche de Notes Android, synchronisée sans serveur avec le
téléphone sur le réseau local, à la manière de KDE Connect. Le dépôt contient les deux apps et un module Kotlin partagé.

## Bilan (chantier clos le 2026-11-14)

Chantier terminé et archivé (spec et sous-étapes dans `archive/`, avec `archive/design/`). Les 38 sous-étapes du tableau sont `done`.

- **Fait** : app Linux (Compose Desktop, design commun généré depuis Commons) aux fonctions de Notes Android hors exceptions prévues ; synchro
  sans serveur sur le réseau local (TLS 1.3, appairage par code, fusion à trois voies, synchro de fond sans notification) ; base chiffrée
  du PC, KDE Wallet, notes masquées par polkit, sauvegardes au format d'Android, rappels, barre système, paquet `.deb`, rendu net à
  l'échelle du bureau (réglage KDE « applications X11 : mise à l'échelle par elles-mêmes ») ; documentation Docusaurus, `CLAUDE.md`,
  `AGENTS.md`.
- **Vérifié** : suite complète verte (Android, `:shared`, `:desktop`), `scripts/sync-e2e.sh` (109 vérifications), trois revues sans
  contexte (20, 22, 24) et leurs corrections (21, 23, 25), relecture de la note ouverte avec simulations sur le Pixel 7 (28). Validé à
  la main par l'utilisateur : appairage, synchro complète en Wi-Fi, listes (17c à 17f), rendu net, puis **conditions réelles** sur son
  Pixel 9a (base 13 migrée, toutes les notes synchronisées après la 26) et son PC (paquet installé), note ouverte actualisée (27, 28).
- **Limites connues, documentées** : lignes en double possibles quand deux versions de la même note se croisent (D2 de la 28, jamais de
  perte) ; une copie ancienne de la base du téléphone, ou un PC remis en arrière pendant un message appliqué en partie (24, 25) ; en
  Wayland natif (option), pas de reverrouillage à la réduction et rendu lent en grande fenêtre (24b).
- **Reste à l'utilisateur, à son rythme** : la liste finale de la 18 (`archive/app-linux-synchro/18-tests-bout-en-bout.md`) pour ce
  qu'il n'a pas encore vu (vrai micro, KDE Wallet, rappels des deux côtés, démarrage avec la session, usage sur plusieurs jours) ; les
  « choix à vérifier » des sous-étapes (les plus structurants sont résumés dans les rapports 20, 22 et 24). Rien n'est poussé.
- **Ménage fait** : worktree `Notes-essai` retiré, dossiers d'essai `/tmp/notes-*` supprimés, JBR 25 retiré de `mise`. Gardés :
  l'APK d'avant le chantier (`../Notes-apk-avant-synchro/`, retour en arrière possible), le JBR 21 de `mise` (sert au paquet), les
  dépendances npm du site (`documentation/node_modules`, pour le construire).

## Suivi des sous-étapes

Découpage du 2026-11-11 (skill `diviser-taches`, validé par l'utilisateur). Orchestration : terminée (voir « Bilan »). Les sous-étapes d'une même vague (voir [Feuille de route](#feuille-de-route)) peuvent tourner en parallèle, chacune
dans son worktree ; sinon, un sous-agent à la fois. Statuts : `todo`, `ongoing`, `done`, `canceled`. **Chaque sous-agent met à jour sa
ligne** (statut, commentaire bref). Choix de l'utilisateur (2026-11-11) : si une sous-étape `sonnet` échoue ou
fait des erreurs, l'orchestrateur la reprend ou la relance en `opus`.

| Sous-étape                                                                                 | Description                                                                                         | Dépend de          | Statut | Commentaire | Modèle              |
| ------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------- | ------------------ | ------ | ----------- | ------------------- |
| [01 Restructuration du dépôt](app-linux-synchro/01-restructuration-depot.md)               | `app/` → `android/`, références mises à jour, build et tests Android verts                           | —                  | `done` | Module Gradle `:android` ; 5 tests Roborazzi déjà rouges avant (voir fichier) | `sonnet` / `high`   |
| [02 Squelettes shared et desktop](app-linux-synchro/02-squelettes-shared-desktop.md)       | Module KMP `:shared`, app Compose Desktop vide, tests hors écran, capture de la fenêtre de l'app     | 01                 | `done` | `:shared` (KMP), `:desktop` (Compose 1.12.2), `captureWindow`, `--headless`, `--data-dir`, `verifyRoborazziJvm` ; HiDPI : échelle 1 sous XWayland (voir fichier) | `opus` / `high`     |
| [02b Tests Roborazzi Android rouges](app-linux-synchro/02b-roborazzi-android.md)          | Les 5 tests Roborazzi rouges avant la 01 : changement voulu, régression ou test cassé ; garde-fou au vert | 01 | `done` | Ajoutée par l'orchestrateur ; `hiddenNotes` dépendait de l'ordre des tests (test corrigé), éditeur et sous-tâches : changements voulus (`e5f648cf`, `7ccd5343`…), références réenregistrées ; garde-fou vert | `opus` / `high`   |
| [03 Préparation de la synchro (Android)](app-linux-synchro/03-android-preparation-synchro.md) | Migration Room : identifiants globaux, suivi des changements, suppressions, empreintes             | 01                 | `done` | Base 14 : tables à côté des notes (`NoteSync`, `LabelSync`, `DeletedNote`, `DeletedLabel`, `SyncState`, `AttachmentHash`) tenues par triggers, `BaseNote` et `Label` intacts ; interface `SyncDao` + `applyRemoteChanges` ; 704 tests verts, migration vérifiée sur le Pixel 7 (base chiffrée comprise) ; `androidTest` ne compile pas (déjà avant, voir fichier) | `fable` / `high`    |
| [04 Modèles communs et fusion](app-linux-synchro/04-shared-modeles-fusion.md)              | Modèles dans `:shared`, format d'échange, logique de fusion et des conflits                         | 02, 03             | `done` | `Note` et ses parties dans `:shared` (`BaseNote` intact, correspondance `toNote` / `toBaseNote`), format JSON versionné (`SyncFormat`, `SyncMessage`), fusion à trois voies avec une base par appareil (`mergeNote`, `mergeLabels`) : rien de perdu, les deux versions d'un conflit de texte restent dans la note ; déroulé pour la 07 dans le fichier ; 124 tests `:shared` (JVM et Android) dont 56 000 simulations | `fable` / `high`    |
| [05 Transport et appairage](app-linux-synchro/05-transport-appairage.md)                   | Découverte, canal chiffré, appairage, écran « Appareils » Android, permission réseau                | 02                 | `done` | Code commun `shared.transport` : TLS 1.3 de la plateforme, clé par appareil, appairage par code à six chiffres confirmé sur les deux appareils, trames de texte et d'octets ; PC : écoute 47231, annonce mDNS, commandes `--control`, écran minimal ; Android : écran « Appareils », clé dans le Keystore, `NsdManager`, permissions ; essai réel Pixel 7 ↔ PC réussi (appairage, message, oubli) ; 737 + 160 + 41 tests verts ; à voir : appuis fantômes sur l'écran du Pixel 7, permission Réseau coupée après mise à jour (fichier) ; appairage à la main par l'utilisateur à faire | `fable` / `high`    |
| [06 Base de données desktop](app-linux-synchro/06-desktop-base-donnees.md)                 | Base chiffrée sur le PC, clé, couche d'accès aux données pour l'interface                           | 04                 | `done` | Base SQLite chiffrée en entier (format SQLCipher 4, pilote `io.github.willena:sqlite-jdbc`), clé dans KDE Wallet par D-Bus (fichier `rw-------` en repli et pour les essais), pièces jointes chiffrées, `Note` de `:shared` en JSON sous son identité de synchro, suivi des changements comme la 03 (dans `NotesWriter`), bases de fusion et repères par appareil, `Flow` et fonctions `suspend` pour l'interface, jeu d'essai (`--sample-data`), `--control "data status / dump"` ; `sync/identity.p12` fermé par la clé des données, appareils appairés laissés à part ; 155 tests `:desktop` verts ; le vrai KDE Wallet reste à essayer par l'utilisateur (fichier) | `fable` / `high`    |
| [07 Synchro bidirectionnelle](app-linux-synchro/07-synchro-bidirectionnelle.md)            | Synchro fluide dans les deux sens, conflits, pièces jointes, essais Pixel 7 ↔ PC                    | 03, 04, 05, 06     | `done` | Moteur commun dans `:shared` (`SyncSession`, testé par 15 000 simulations), branché sur Room (`AndroidSyncStore`, base 15) et sur la base du PC (schéma 2) ; téléphone : en direct app ouverte, à la sortie, tâche périodique 15 min en Wi-Fi, sans notification ; essais Pixel 7 ↔ PC par `scripts/sync-e2e.sh` : tout passe sauf le gros fichier (60 Mo) qui se fige par moments et reprend (non résolu, voir fichier) ; `ACCESS_NETWORK_STATE` de retour ; vérification à la main par l'utilisateur à faire | `fable` / `high`    |
| [07b Dépannage : synchro lente ou figée](app-linux-synchro/07b-depannage-synchro-lente.md) | Synchro « en cours » sans fin à l'essai de l'utilisateur et gros fichiers figés : réseau (partage de connexion) ou code | 07 | `done` | Cause : le réseau seul (partage de connexion : pertes, débit 5,5 Mbit/s vers le laptop, clients coupés) ; même code par le câble : 232 Mio en 9,5 s. Correctifs : envoi lent ≠ blocage, avancement « fichier : N % », `sync-e2e.sh --usb`. Branche sous-etape-07b (610d33cb), à fusionner après la 11 ; essai Wi-Fi à refaire sur le vrai point d'accès | `fable` / `high`   |
| [08 Design commun en Compose](app-linux-synchro/08-design-compose.md)                      | Tokens, icônes et traductions générés depuis Commons, composants de base                            | 02                 | `done` | Branche sous-etape-08 (c250de8b, cdab9e79), à fusionner par la 08b : généré depuis Commons à chaque compilation (tokens, 174 icônes, chaînes 31 langues, Figtree), thème M3 + composants, galerie 18 images ; checkArdoiseSources | `opus` / `high`     |
| [08b Fusion des sous-étapes 05 et 08](app-linux-synchro/08b-fusion-05-08.md)              | Fusion de la branche de la 08 dans main, écran « Appareils » desktop passé au design commun | 05, 08 | `done` | Ajoutée par l'orchestrateur (parallèle 05 ∥ 08) ; fusion `--no-ff` (conflit `App.kt` seul), écran « Appareils » du PC avec le design commun (barre, groupes, carte, dialogue d'oubli), `Strings.kt` remplacé par 11 chaînes `sync_*` dans Notes Android (en, fr) ; course de `PairingSession` corrigée ; tout vert | `opus` / `high`   |
| [09 Écran principal desktop](app-linux-synchro/09-desktop-ecran-principal.md)              | Liste des notes, dossiers, étiquettes, tris, recherche, actions groupées                            | 06, 08             | `done` | Structure de l'accueil Android (grand titre repliable, recherche, Notes / Listes, puces, sections) en grille adaptative ; `MainModel` sur les `Flow` de la 06 ; sélection (clic droit, Ctrl/Maj+clic) et actions avec « Annuler », gestion des étiquettes, raccourcis, éditeur provisoire ; places 13/14/17 dans `DesktopFeatures` ; options d'affichage en mémoire (14) ; 206 tests `:desktop` (+39), 15 images `Main_*` ; Android 737 vert | `opus` / `high`     |
| [10 Éditeur de texte desktop](app-linux-synchro/10-desktop-editeur-texte.md)               | Cadre de l'éditeur, mise en forme, annuler et rétablir, modes lecture et édition                    | 09                 | `done` | Cadre de l'éditeur d'Android (barres, titre compact, étiquettes, couleurs, menu avec dates, archiver / supprimer avec « Annuler ») ; mise en forme (5 styles, panneau « Aa », raccourcis, liens web et vers une note avec bulle et Ctrl+clic, collage), annuler / rétablir, recherche dans la note ; dates d'Android dans `:shared` (`datedForSave`) ; note tenue pendant l'édition, changements de la base fusionnés, enregistrement qui n'écrase jamais ; listes provisoires (11) ; pas de côte à côte (choix) ; :desktop 270 tests (+56), :shared 198 (+5), Android 753 vert ; 10 images `Editor_*` | `opus` / `xhigh`    |
| [11 Éditeur de listes desktop](app-linux-synchro/11-desktop-editeur-listes.md)             | Sous-tâches, glisser-déposer, repli, tâches cochées en bas, comme sur Android                        | 10                 | `done` | `ListManager` d'Android porté dans `:desktop` (lié aux vues d'Android : pas dans `:shared`), ses tests portés (125) + cohérence aléatoire ; écran : sous-tâches, cochées en bas (section et sous-tâches cochées repliées), replis gardés avec la note, glisser-déposer à la souris (décalage latéral = indentation), Tab, Entrée, Alt+↑↓, annuler / rétablir, recherche, collage de lignes, convertir ; :desktop 442 tests (+172), 10 images `List_*` ; Android à jour et vert (non touché) | `opus` / `xhigh`    |
| [12 Pièces jointes desktop](app-linux-synchro/12-desktop-pieces-jointes.md)                | Images, fichiers, lecture et enregistrement audio                                                   | 10                 | `done` | « + » de l'éditeur, images au-dessus du titre (visionneuse), fichiers (ouvrir par `xdg-open`, enregistrer sous, supprimer), enregistrements (lecteur dans la ligne, dialogue d'enregistrement), glisser-déposer ; AAC/MPEG-4 comme Android par `ffmpeg` (WAV sans), copies en clair seulement en mémoire (`PrivateTemp`) ; tests sans micro ni haut-parleurs ; Pixel 7 par le câble : enregistrement du PC lu par Android et inversement (13/13) ; :desktop 483 (+41), 6 images `Attachments_*` ; vrai micro à essayer par l'utilisateur | `opus` / `high`     |
| [13 Notes masquées et verrouillage](app-linux-synchro/13-desktop-notes-masquees-verrouillage.md) | Déverrouillage par le mot de passe de session, notes masquées, verrouillage de l'app           | 06, 09             | `done` | Mot de passe de session demandé par polkit (`pkcheck`, dialogue de KDE, l'app ne voit jamais le mot de passe ; action `desktop/polkit/com.klaver.notes.policy` à installer par l'utilisateur, puis par le paquet) ; écran « Notes masquées » (onglets, puces, recherche, corbeille à elles), « Masquer » / « Ne plus masquer » (sélection, éditeur, « Annuler ») ; reverrouillées en les quittant, fenêtre réduite, 2 min sans usage ; verrouillage de l'app en option (délai, écran verrouillé) sur un écran « Paramètres » provisoire (14) ; :desktop 529 tests (+46), 7 images ; essai réel avec le vrai mot de passe à faire par l'utilisateur | `opus` / `high`     |
| [14 Réglages desktop](app-linux-synchro/14-desktop-reglages.md)                            | Écran des réglages, options qui ont un sens sur PC                                                  | 09                 | `done` | Écran des réglages d'Android (menu ⋮ → Paramètres) : Apparence (thème, accent), langue (propre au PC, 31 langues, appliquée aussitôt), Synchronisation (Appareils, retiré du menu ⋮), Sécurité (13), dossier des données, exporter / importer / réinitialiser ; `settings.json` aux clés et au format d'Android (fichier échangeable avec le téléphone) ; vue, tri, onglets et « Masquer de l'accueil » gardés ; point d'extension `SettingsSection` (places 15 et 16) ; options retirées d'Android au schéma 4 non reprises (tableau dans le fichier) ; :desktop 559 tests (+30), 8 images | `opus` / `high`     |
| [15 Sauvegarde et import desktop](app-linux-synchro/15-desktop-sauvegarde-import.md)       | Sauvegardes compatibles avec Android, export, import                                                | 06, 09             | `done` | Sauvegardes du PC au format d'Android dans les deux sens (ZIP zip4j / AES, base Room 15 écrite par le PC, identités de synchro comprises) ; restauration qui ajoute sans jamais remplacer (identité gardée si le PC ne la connaît pas, sinon autre note ; doublons vérifiés), testée avec la vraie synchro : rien de supprimé ni de doublé sur l'autre appareil ; sauvegardes automatiques avec ou sans fenêtre (`NotallyX_Backup_*`, `NotallyX_AutoBackup`), mot de passe chiffré hors des réglages ; imports Keep, Evernote, Quillpad, texte / Markdown, JSON, XML de Notally ; exports TXT, MD, HTML, JSON (pas de PDF) ; HTML et Markdown communs dans `:shared`, le reste porté ; correction Android : doublons de listes ; essai réel Pixel 7 ↔ PC dans les deux sens sans perte (`scripts/backup-e2e.sh`, 81 et 20 notes, avec mot de passe) ; :desktop 647 tests (+50), Android 758 (+4) ; question : pièces jointes en double après restauration d'un téléphone remis à neuf (restauration d'Android, voir fichier) | `fable` / `high`    |
| [16 Intégration au bureau et paquet](app-linux-synchro/16-desktop-integration-paquet.md)   | Barre système, fonctionnement en fond, démarrage automatique, paquet                                | 07, 09             | `done` | Barre système par `StatusNotifierItem` (D-Bus écrit dans l'app, menu natif de Plasma : ouvrir, nouvelle note, état par appareil, quitter) ; fenêtre fermée → app en fond, synchro comprise (réglage, sauf sans barre système) ; une instance par dossier (second lancement → fenêtre de la première) ; « Lancer avec la session » dans les réglages (`--background`, attente du portefeuille) ; icône générée depuis celle d'Android ; paquet `.deb` (`:desktop:packageDebian`, JBR 21 de `mise`, dépend de `ffmpeg`, installe l'action polkit, SQLite natif hors de `/tmp`) ; essais réels : icône enregistrée auprès de Plasma, synchro Pixel 7 fenêtre fermée ; :desktop 597 tests (+38), Android 754 ; Pixel 7 désormais avec code de verrouillage (script e2e bloqué) ; installation et vérification par l'utilisateur à faire | `opus` / `high`     |
| [16b Android : tests instrumentés et worker de la corbeille](app-linux-synchro/16b-android-tests-instrumentes-worker.md) | `androidTest` qui ne compile pas ; `AutoRemoveDeletedNotesWorker` peut-être jamais créé (fabrique Koin) | 07 | `done` | A : androidTest compile, 43 tests instrumentés verts sur le Pixel 7. B : défaut réel (WorkManager démarré avant Koin, workers à paramètres et anciens noms NotallyX impossibles à créer), corrigé dans le manifeste, prouvé (Robolectric + Pixel 7). Branche sous-etape-16b fusionnée | `opus` / `high`   |
| [17 Rappels](app-linux-synchro/17-rappels.md)                                              | Rappels sur le PC, sans doublon avec le téléphone (en dernier, choix de l'utilisateur)              | 07, 10, 11–16      | `done` | Rappels dans l'éditeur (dialogue date, heure, répétitions d'Android), écran « Rappels » (à venir par période, passés, tous), rappel des cartes, notifications freedesktop avec ou sans fenêtre (clic → note), dates calculées dans `:shared` comme Android ; politique : chaque appareil notifie, réglage PC pour couper, rattrapage d'un jour, jamais un rappel déjà passé à l'arrivée, retenté si le bureau ne répond pas ; essai réel Pixel 7 → PC : rappel reçu, `Notify` à l'heure exacte (bus privé, faux serveur) ; **plasmashell ne répond plus sur D-Bus** (question) ; affichage par Plasma à vérifier par l'utilisateur ; :desktop +37 tests, 7 images | `opus` / `high`     |
| [17b Enquête : Plasma figé et barre système](app-linux-synchro/17b-enquete-plasma-barre-systeme.md) | `plasmashell` ne répond plus sur D-Bus après un lancement de l'app avec icône : cause dans l'app ou non, correction | 16, 17 | `done` | Ajoutée par l'orchestrateur ; cause très probablement Plasma (mêmes blocages les 2, 6 et 9/11, avant l'app ; « 213 Ko » = tampon du socket plein ; fil D-Bus de Plasma bloqué, appels de Plasma tous asynchrones) ; protocole de l'app vérifié par un faux Plasma sur bus privé ; corrigé : menu limité à 1 changement/s (103 → 4 signaux pour un fichier), infobulle sans image (86 → 43 Ko), rappel jamais empilé vers un serveur figé (Ping d'abord) ; suite verte ; essai réel de l'utilisateur à faire | `opus` / `high`   |
| [17c Android : sortir une sous-tâche de sa tâche](app-linux-synchro/17c-android-liste-sortie-sous-tache.md) | Sous-tâche du milieu glissée à gauche : mauvais placement, éléments disparus, plantage (signalé sur le Pixel 9a) ; Android et PC | 11 | `done` | Plantage du 9a : StackOverflowError dans ListItemVH.rowDrawable (fitRow réentrant), défauts présents dans le code actuel. Corrigés : sortie après la tâche et ses sous-tâches (Android et PC), ligne reliée de nouveau, garde de fitRow ; 5 tests Robolectric rouges avant ; Pixel 7 vérifié. Branche fusionnée | `opus` / `xhigh`  |
| [17d Listes : suivre l'élément sorti, replier en déplaçant une tâche seule](app-linux-synchro/17d-android-liste-defilement-repli.md) | Défilement et mise en évidence après la sortie d'une sous-tâche ; repli de toutes les sous-tâches en glissant une tâche sans sous-tâche ; Android et PC | 17c | `done` | Android : sous-tâche sortie suivie (défilement si hors de vue, mise en évidence 1 s) ; toute tâche saisie replie toutes les sous-tâches ; corrigés au passage : tâche lâchée sur place qui passait les éléments du dessous dans une note courte, ombre restée sur une ligne ; PC : défilement (Maj+Tab, glisser à gauche), même repli et même correction ; 9 tests rouges avant ; Android 776, PC 693 verts ; installé sur le Pixel 7 (liste « Essai17d »), constat à l'écran par l'utilisateur (dump refusé) | `opus` / `high`   |
| [17e Listes : tâche saisie sous le doigt, chevron juste, « Annuler » sans clavier](app-linux-synchro/17e-android-liste-glisser-replie.md) | Défauts relevés par l'utilisateur à la vérification de la 17d sur le Pixel 7 ; Android et PC | 17d | `done` | Android : tâche saisie gardée sous le doigt (place ajoutée au-dessus / au-dessous des éléments repliés, défilement compté sous le doigt), sous-tâches sorties de la liste au lâcher dépliées (chevron juste), « Annuler » sans focus ni clavier ; PC : même place sous le pointeur, même règle d'« Annuler » ; 9 tests Android et 4 PC rouges avant ; Android 786, PC 698 verts ; installé sur le Pixel 7 (« Essai17d » remise à neuf), constat à l'écran par l'utilisateur | `opus` / `xhigh`  |
| [17f Listes : une tâche déplacée ne devient pas sous-tâche](app-linux-synchro/17f-android-liste-tache-pas-sous-tache-au-glisser.md) | Pendant le déplacement d'une tâche, un écart du doigt à droite ne l'indente plus ; Android et PC | 17e | `done` | Ajoutée par l'orchestrateur (demande de l'utilisateur) ; une tâche saisie est indentée seulement sur place : déplacée (moitié de sa hauteur ou élément dépassé), elle reste une tâche et se pose en tâche, même montrée indentée avant ; glissement de la ligne et poignée tirée à droite sur place gardés, sous-tâches inchangées ; même règle sur le PC (Tab inchangé) ; 4 tests Android et 4 PC rouges avant, chaque partie prouvée par un test ; Android 795, PC 706 verts ; installé sur le Pixel 7 (« Essai17d » remise à neuf), constat à l'écran par l'utilisateur | `opus` / `xhigh`  |
| [18 Tests de bout en bout](app-linux-synchro/18-tests-bout-en-bout.md)                     | Scénarios Pixel 7 ↔ PC par script, liste de vérifications pour l'utilisateur                        | 07, 11–17          | `done` | `scripts/sync-e2e.sh` complété : 22 scénarios (listes, déplacements, conflit et éditeurs ouverts des deux côtés, fichiers, sauvegarde restaurée sur un appareil synchronisé, rappels notifiés par le PC à la seconde, réouverture, coupure en plein envoi), `--window` sur bus D-Bus privé (faux Plasma et notifications), le téléphone garde ses notes et appairages ; par le câble 102/102, en Wi-Fi 84/84 ; critères d'acceptation vérifiés ; aucune anomalie de l'app (2 défauts du script corrigés) ; Android 795, `:shared` 210+210, `:desktop` 706 verts ; liste finale de 52 points pour l'utilisateur | `opus` / `high`     |
| [19 Documentation](app-linux-synchro/19-documentation.md)                                  | Docusaurus, README, CLAUDE.md, AGENTS.md                                                            | 18                 | `done` | Docusaurus : rubrique « Linux App » (7 pages : installation du `.deb`, appairage et synchro, utilisation, notes masquées et polkit, sauvegardes, rappels, dépannage), intro, FAQ, confidentialité, import ; `README.md`, `Privacy-Policy.md` ; `CLAUDE.md` réorganisé (tête gardée, section Rappels, commandes vérifiées, `allTests --tests` corrigé) ; `AGENTS.md` (modules, règles du code partagé, carte avec `shared/` et `desktop/`) ; site construit sans lien cassé ; commandes relancées, 3 tests sensibles au temps verts relancés | `opus` / `high`     |
| [20 Revue finale](app-linux-synchro/20-revue-finale.md)                                    | Revue complète sans contexte, rapport                                                               | toutes             | `done` | Rapport `20-rapport-revue.md` ; suite complète verte du premier coup (795 + 210 + 210 + 706), bout en bout Pixel 7 102/102, site et paquet construits ; 1 bloquant (récepteur de debug Android ouvert à toutes les apps : appairage forcé, suppressions, `../`), 2 à corriger (`--control` `data dump` / `pairing` sur le vrai dossier du PC, contourne notes masquées et écran Appareils ; tests sensibles au temps), 6 remarques ; avis sur tous les choix | `opus` / `high`     |
| [21 Corrections de la revue](app-linux-synchro/21-corrections-revue.md) | Toutes les anomalies du rapport de revue (récepteur de debug, `--control`, tests sensibles au temps, aide, liens amont, suppressions sans appareil, clé en fichier, permissions, divers) et les pièces jointes renommées à la restauration Android | 20 | `done` | Les 10 points corrigés, chacun avec un test rouge avant / vert après (récepteur réservé à adb par `DUMP` + noms limités ; `--control` sans `data dump` ni appairage sur le vrai dossier ; aide faite de la liste des commandes ; liens amont retirés ; appareil oublié gardé : réappairé, rien de supprimé ne revient ; clé déplacée vers le portefeuille ; dossier `rwx------` ; miniatures masquées hors cache, visionneuse du design commun, mainteneur neutre, `/dev/shm` ; noms des pièces jointes gardés à la restauration Android) ; tests sensibles au temps : 8 courses corrigées (modèle et tests), `:desktop` 0/20 sous charge, mais `DevicesViewModelTest.forgetting…` et `TransportTest` encore fragiles sous forte charge (à reprendre) ; suite complète verte 2 fois (802 + 210 + 210 + 714), bout en bout 102/102, site et paquet construits | `opus` / `high`   |
| [22 Deuxième revue sans contexte](app-linux-synchro/22-revue-2.md) | Synchro et bases relues ligne à ligne, corrections de la 21, tests encore fragiles ; rapport | 21 | `done` | Rapport `22-rapport-revue.md` ; 0 bloquant, 7 à corriger, 5 remarques ; 3 pertes de contenu prouvées par des tests (base du PC revenue en arrière puis modifiée : écrasée ; note reçue pendant que son éditeur s'ouvre sur le téléphone ; note reçue pendant une restauration sur le PC) ; tests fragiles : 2 vraies courses du transport (appairage accepté des deux côtés et « échec » sur l'un, canal ouvert par un serveur arrêté) et 2 défauts autour de « Oublier » ; les 10 points de la 21 corrigés sauf le 9 en partie ; 8 tests de preuve commités ignorés ; suite verte 2 fois (802 + 210 + 210 + 714), bout en bout 102/102, site et paquet construits ; rien corrigé | `fable` / `high`   |
| [23 Corrections de la deuxième revue](app-linux-synchro/23-corrections-revue-2.md) | 3 pertes de contenu (copie ancienne, éditeur Android qui s'ouvre, restauration PC), 4 courses (appairage, serveur arrêté, « Oublier »), 5 remarques | 22 | `done` | Les 12 points et le choix 2 de la 21 corrigés, chacun avec un test rouge avant / vert après ; point 1 élargi (3 autres chemins du même défaut trouvés par les tests : copie modifiée au-delà de ses anciennes révisions, appareil qui avait accusé ce qu'il n'a plus, message appliqué en partie ; nouvelle simulation avec copies remises en place, 120 000 scénarios) : format d'échange 2, base du PC en schéma 3, une session à la fois par appareil ; éditeur d'Android qui tient la note avant de la lire ; « Oublier » par un canal dédié ; état d'un appareil oublié effacé après 3 mois et absent des sauvegardes Android ; dossier d'essai explicite (`--trial`) ; courses : 20 passages sur 20 verts sous charge ; suite complète verte 2 fois (810 + 227 + 227 + 725), bout en bout 102/102 ; à décider : migration Room 16 pour que le téléphone garde aussi ses repères d'envoi (voir fichier) | `fable` / `high`   |
| [24 Troisième revue (rapport seul)](app-linux-synchro/24-revue-3.md) | Revue sans contexte après la 23, aucun code modifié ; rapport évalué ensuite par fable | 23 | `done` | Ajoutée par l'orchestrateur ; rapport `24-rapport-revue.md`, aucun code modifié ; corrections clés de la 23 retirées une à une : leurs tests échouent ; 0 bloquant, 2 à corriger (les deux cas ouverts par la 23 perdent du contenu, 3 tests rouges et 2 témoins verts avec un téléphone qui garde ses repères, simulation rouge 2/6 000 avec le téléphone réel, site à reprendre ; `devices.json` du PC illisible : le téléphone retire le PC), 6 remarques ; suite verte 2 fois (810 + 227 + 227 + 725), bout en bout 102/102, site et paquet construits | `opus` / `high`   |
| [24b App desktop : rendu flou](app-linux-synchro/24b-desktop-rendu-net.md) | Rendu net à l'échelle réelle de l'écran (1.15 sous Plasma Wayland) au lieu de l'agrandissement par KWin ; constat visuel par l'utilisateur | 16 | `done` | Ajoutée par l'orchestrateur ; choix de l'utilisateur : XWayland + réglage KDE « Applications X11 : mise à l'échelle elles-mêmes », l'app lit l'échelle du bureau (XSETTINGS) et s'agrandit (net, fluide) ; Wayland natif en option (net mais lent en grand) ; liste de vérification finale dans le fichier | `opus` / `high`   |
| [25 Évaluation par fable du rapport de la 24, puis corrections](app-linux-synchro/25-evaluation-revue-3.md) | Chaque point du rapport d'opus rejoué et jugé, puis corrigé s'il est confirmé ; décisions de l'utilisateur ; liste pour l'essai en conditions réelles | 24 | `done` | Ajoutée par l'orchestrateur ; évaluation `25-evaluation.md` commitée avant le code : tous les points du rapport confirmés, deux plus graves qu'annoncé (les deux `hello` jugés à des moments différents et le widget : pertes prouvées par des tests construits ici) ; corrigés avec test rouge avant / vert après : anomalie 2 (`devices.json` illisible → « indisponible »), remarques 3, 5, 6, 8 (hello, export de secours, code mort), ordre des tests (4) ; décisions appliquées : limites connues documentées et gardées comme tests (pas de migration Room 16), conseils FolderSync / Syncthing retirés ; non corrigés par choix : remarques 7 et 8.3 ; trouvé en route : un appairage laissé par un test, antérieur, corrigé ; suite verte 2 fois (815 + 237 + 237 + 738), bout en bout 102/102, site et paquet construits, build sur le Pixel 7 ; non vu sur un écran : le message d'oubli ; liste pour l'essai en conditions réelles dans le fichier | `fable` / `high`   |
| [26 Dépannage : synchro partielle « à jour »](app-linux-synchro/26-depannage-synchro-partielle.md) | Vrai téléphone mis à jour depuis la base 13 : une partie seulement des notes reçue, « Up to date » des deux côtés ; contenu des notes jamais affiché | 25 | `done` | Ajoutée par l'orchestrateur (essai en conditions réelles) ; cause : la migration 13 → 14 donnait la révision 1 à toutes les notes d'avant, et la synchro, qui envoie 50 notes par message puis lit « après la révision de la dernière », n'envoyait que les 50 premières ; corrigé : une révision par note à la migration et avant chaque session (répare seule une base déjà migrée, sans réappairage), et la session ne coupe plus jamais entre deux notes de même révision ; tests rouges avant (« 120 attendu, 50 reçu ») ; reproduit et réparé sur le Pixel 7 (base 13 de 62 notes : 50 puis 62, PC non mis à jour) ; suite verte (817 + 241 + 241 + 738), bout en bout 102/102 ; à faire par l'utilisateur : installer le build corrigé sur le 9a (rien d'autre), liste de constat dans le fichier | `fable` / `high`   |
| [27 Note ouverte actualisée ; trait du PC](app-linux-synchro/27-note-ouverte-actualisee.md) | Une note ouverte s'actualise sans réouverture quand l'autre appareil la modifie (téléphone et PC, sans perte) ; trait clair à gauche des poignées des sous-tâches du PC retiré | 26 | `done` | Ajoutée par l'orchestrateur (demande de l'utilisateur) ; l'éditeur ne tient sa note que tant qu'il a des changements non enregistrés (et à l'ouverture sur Android) : sinon la version reçue est écrite et fusionnée dans l'éditeur ouvert (Android : suivi en base, `showStoredChange`, curseur gardé ; PC : `onStored` existant), historique repris à zéro ; un enregistrement Android fusionne au lieu d'écraser, pièces jointes et rappels appliqués à la base ; trait du PC retiré ; tests rouges avant (Android 7, PC 4) ; suite verte (823 + 241 + 241 + 741), bout en bout 108/108 avec le nouveau scénario `ouverte` ; **défaut antérieur trouvé** : `simultane` perd rarement une modification sur le téléphone (aussi avec le build d'avant, voir fichier) | `opus` / `high`   |
| [28 Relecture par fable de la note ouverte actualisée](app-linux-synchro/28-relecture-note-ouverte.md) | Code et commits de la 27 relus ligne à ligne, simulations réelles sur le Pixel 7 (aucune perte), défaut de « simultane » trouvé et corrigé | 27 | `done` | Ajoutée par l'orchestrateur (demande de l'utilisateur) ; rapport `28-relecture.md` commité avant les corrections ; le code propre à la 27 tient ; 8 défauts prouvés, dont 2 du moteur antérieurs à la 27 : **cause de `simultane`** (note rendue pendant que la session regarde ce qui l'attend : versions fusionnées dans le désordre, perte silencieuse ; ni Android ni les commandes d'essai), corrigée, test rouge avant ; lignes en double quand des versions se croisent, corrigé en partie, **limite connue** à décider ; curseur du PC, élément vide en cours d'écriture (Android et PC), saut de ligne collé à la ligne du PC, tests en cascade : corrigés ; Pixel 7 : 150 passages avant (0 échec : fenêtre d'une milliseconde), 140 après avec les vrais éditeurs (0 perte, 0 double, `simultane` 50 sur 50) ; suite verte 2 fois (829 + 250 + 250 + 744), bout en bout 109/109, `.deb` reconstruit | `fable` / `high`   |

## Reprise de l'orchestration

État au 2026-11-12, 21:35 (session d'orchestration du 11 au 12 novembre, contexte devenu gros) :

- **Faites** (état au 2026-11-12, 22:50) : 01 à 17, plus les sous-étapes ajoutées 02b, 07b, 08b, 16b, 17b (Plasma figé : défaut de
  Plasma, pas de l'app ; trois corrections de charge), 17c (plantage du Pixel 9a dans l'éditeur de listes, corrigé sur Android et PC), 17d, 17e, 17f (glisser et repli des listes,
  demandes de l'utilisateur, toutes validées par lui sur le Pixel 7).
  **Restent** : 18 (opus / high), 19 (**opus / high**, changé par l'utilisateur), 20 (revue finale, opus / high), puis la revue avec
  l'utilisateur et les corrections.
- **Boucle de fin voulue par l'utilisateur (2026-11-13)** : après la 21 (corrections de la revue, « on corrige tout »), refaire une
  revue sans contexte (nouvelle sous-étape sur le modèle de la 20, **`fable` / `high`** : choix de l'utilisateur, parce que la 21,
  faite par opus, touche au code de la synchro et des bases de données ; cette revue relit en priorité et ligne à ligne la synchro
  (`SyncSession`, fusion, transport, `SyncManager`, `SyncService`) et les bases (migrations Room, base du PC, `importZip`)), présenter son rapport, corriger dans une nouvelle
  sous-étape, et ainsi de suite tant qu'il reste des anomalies à corriger. Les points « à discuter » de la revue restent à décider avec
  l'utilisateur. Suite : 22 (revue fable) faite, 23 (corrections, fable / high), puis revue par **opus** qui ne modifie aucun code et
  écrit seulement un rapport ; ce rapport est ensuite **évalué par fable** (chaque anomalie confirmée par une preuve ou écartée), et
  seules les anomalies confirmées par fable vont dans la sous-étape de corrections suivante (choix de l'utilisateur, 2026-11-13).
- **Décisions de l'utilisateur (2026-11-13, après le rapport de la 24)** :
  - **pas de migration Room 16** (décision précédente annulée) : les deux cas laissés ouverts par la 23 sont documentés comme limites
    connues, et le site ne promet plus que rien n'est perdu dans ces cas (`pairing-and-sync.mdx`) ;
  - **retirer les conseils de synchronisation par un outil tiers** (FolderSync, Syncthing) hérités de NotallyX : textes de l'option
    « Store data in public folder » dans l'app (`data_in_public_message`, traductions) et sur le site (`settings.mdx`, `backups.mdx`) ;
    l'option reste ; la seule synchro est celle de Notes ;
  - **corriger `devices.json` illisible** : le PC répond « indisponible » et non « non appairé » ;
  - la 25 (fable) évalue le rapport de la 24 **puis corrige** elle-même ; ensuite, **essai en conditions réelles sur le vrai téléphone**
    de l'utilisateur (avec son accord pour l'installation, sauvegarde d'abord).
- **Après la 27 (opus)** : sous-étape de relecture par **fable / high** du code « note ouverte actualisée en direct » et des commits de la
  27 (demande de l'utilisateur, 2026-11-14), pour s'assurer qu'il est sans erreur (aucune perte de contenu, courses, fusion, annulation), avec des **simulations réelles sur le
  Pixel 7** (note ouverte des deux côtés, modifications simultanées, changements non enregistrés, coupures) en plus des tests.
- **Décision de l'utilisateur (2026-11-14)** : D2 de la 28 (lignes en double quand des versions de la même note se croisent, jamais de
  perte) reste une **limite connue, documentée et non corrigée** (synchro presque instantanée à l'usage, probabilité très faible). Build
  de la 28 installé sur le Pixel 9a avec son accord (15:53) ; le `.deb` est installé par l'utilisateur lui-même (`sudo`).
- **Deux téléphones peuvent être branchés** : toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL` (`installDebug` sans série installe
  partout). Pixel 9a : rien sans l'accord de l'utilisateur ; il décidera lui-même d'y installer la nouvelle version (base 13 → 15).
- **Réponses et règles de l'utilisateur** :
  - un sous-agent à la fois, sauf zéro risque de conflit (ou accord explicite ; les parallèles faits l'ont été en worktree frère
    `../Notes-<id>`, Gradle avec `-x installLocalGitHooks`, tableau tenu par l'orchestrateur) ;
  - autonomie : enchaîner sans attendre ; si une sous-étape `sonnet` fait des erreurs, la passer en `opus` ;
  - pas de bell tmux (terminal sans tmux) ; respecter les heures que l'utilisateur donne pour ne pas lancer d'agent (limites d'usage) ;
  - réseau de l'utilisateur sujet aux pertes de paquets (2026-11-12) : avant d'accuser l'app d'un échec réseau, mesurer (`ping -c 50 1.1.1.1`,
    ping laptop ↔ Pixel 7 dans les deux sens) et noter pertes et latence ; si le réseau perd, essais par le câble (`--usb`) ;
  - toute correction de bug commence par un test qui échoue avant et passe après (section en tête de `CLAUDE.md`, à garder telle
    quelle par la 19) ;
  - Pixel 7 de test : tout permis (captures, dumps, installations), plus de code de verrouillage ; jamais le Pixel 9a.
- **Déjà validé à la main par l'utilisateur** : appairage (05), essai complet de la synchro sur le Wi-Fi stable (07, points 0 à 10).
- **Attend l'utilisateur à la revue** : les listes de vérification des 09, 10, 11, 12 (vrai micro), 13 (installer l'action polkit),
  14, 16 (installer le `.deb`, démarrage avec la session), 17 (notification affichée par Plasma), 17b (essai réel de la barre système) ;
  la question KDE Wallet de la 06 (essai réel du portefeuille) ; la question de la 15 (restauration Android qui renomme les pièces
  jointes) ; les choix à vérifier de chaque fichier.
- **Divers** : worktree `../Notes-essai` (détaché, sur 1b62b3c3) gardé pour les essais de l'utilisateur, à retirer en fin de chantier ;
  `scripts/*.sh` est ignoré par `.gitignore`, les scripts d'essai sont ajoutés de force.

## Feuille de route

Une sous-étape démarre quand toutes celles dont elle dépend sont `done`. Dans une vague, tout peut tourner en parallèle (worktrees
séparés, `isolation: "worktree"`), l'orchestrateur fusionne ensuite. Fichiers communs qui peuvent entrer en conflit : `settings.gradle.kts`,
`gradle/libs.versions.toml`, les chaînes de texte, ce fichier (lignes du tableau).

| Vague | Sous-étapes en parallèle | Attend                                   |
| ----- | ------------------------ | ---------------------------------------- |
| 1     | 01                       | —                                        |
| 2     | 02 ∥ 03                  | 01                                       |
| 3     | 04 ∥ 05 ∥ 08             | 04 : 02 et 03 ; 05 et 08 : 02            |
| 4     | 06 (05 et 08 continuent) | 04                                       |
| 5     | 07 ∥ 09                  | 07 : 03 à 06 ; 09 : 06 et 08             |
| 6     | 10 ∥ 13 ∥ 14 ∥ 15 ∥ 16   | 10, 13, 14, 15 : 09 (et 06) ; 16 : 07 et 09 |
| 7     | 11 ∥ 12                  | 10                                       |
| 8     | 17                       | 07, 10 à 16                              |
| 9     | 18, puis 19, puis 20     | l'étape précédente                       |

```mermaid
graph LR
  S01[01 Restructuration] --> S02[02 Squelettes]
  S01 --> S03[03 Prépa synchro Android]
  S02 --> S04[04 Modèles et fusion]
  S03 --> S04
  S02 --> S05[05 Transport et appairage]
  S02 --> S08[08 Design commun en Compose]
  S04 --> S06[06 Base desktop]
  S03 --> S07[07 Synchro]
  S04 --> S07
  S05 --> S07
  S06 --> S07
  S06 --> S09[09 Écran principal]
  S08 --> S09
  S09 --> S10[10 Éditeur texte]
  S09 --> S13[13 Masquées et verrou]
  S09 --> S14[14 Réglages]
  S09 --> S15[15 Sauvegarde]
  S07 --> S16[16 Bureau et paquet]
  S09 --> S16
  S10 --> S11[11 Éditeur listes]
  S10 --> S12[12 Pièces jointes]
  S11 --> S17[17 Rappels]
  S12 --> S17
  S13 --> S17
  S14 --> S17
  S15 --> S17
  S16 --> S17
  S17 --> S18[18 Bout en bout]
  S18 --> S19[19 Documentation]
  S19 --> S20[20 Revue finale]
```

## Objectif

- Une app Linux avec **les mêmes fonctionnalités** que Notes Android et une **apparence similaire** (design commun), notes masquées
  comprises.
- Une **synchro sans serveur**, directe entre le téléphone et le PC sur le réseau local, **la plus fluide possible sans notification
  permanente** sur le téléphone.
- Un seul dépôt : `android/` (ex `app/`), `desktop/` (Compose Desktop), `shared/` (module Kotlin Multiplatform commun).

## Décisions prises

- **Transport** : protocole maison sur le réseau local, à la manière de KDE Connect (découverte, appairage, canal chiffré direct). Notes
  Android obtient la permission `INTERNET` ; la permission `ACCESS_LOCAL_NETWORK` (Android 17, cible API 37) est prévue. KDE Connect
  lui-même n'est pas utilisé, Syncthing non plus.
- **App Linux** : Kotlin, Compose Desktop, module `:shared` avec les modèles, le format d'échange et la logique de fusion (le même code des
  deux côtés).
- **Base de données** : Notes Android garde sa base Room actuelle (SQLCipher, `DatabaseTransitionActivity`) ; le PC a sa propre base.
  Partager la base Room n'est pas l'objectif (décision finale laissée aux sous-étapes `fable`, avec justification).
- **Port réseau** : **47231/tcp** pour la synchro, **5353/udp** pour mDNS (Avahi tourne sur le laptop). Un autre port demande une nouvelle
  règle ufw, donc l'accord de l'utilisateur.
- **Notes masquées sur PC** : déverrouillage par le **mot de passe de la session Linux** (polkit ou PAM).
- **Rappels** : implémentés **en dernier** (l'utilisateur ne s'en sert pas).
- **Hors PC** : widgets, note épinglée dans la barre d'état, raccourcis, scan de texte (OCR), choix d'une note pour un widget.

### Synchro attendue (comportement, pas la conception)

| Situation                              | Comportement attendu                                                                  |
| -------------------------------------- | ------------------------------------------------------------------------------------- |
| Notes ouverte sur le téléphone         | Échanges en direct dans les deux sens (environ une seconde)                           |
| Sortie de Notes après une modification | Les changements partent aussitôt, sans notification                                   |
| Notes fermée                           | Synchro périodique en Wi-Fi (15 minutes, minimum Android), widgets mis à jour         |
| Ouverture de Notes                     | Synchro immédiate                                                                     |
| PC                                     | L'app tourne en fond (barre système, démarrage avec la session) et accepte la synchro |

Aucun service au premier plan permanent, aucun serveur, aucune notification permanente. Réseau local seulement.

## Environnement de test

- **Pixel 7 de test** : `adb -s $PIXEL7_SERIAL` (modèle `Pixel_7`, `panther`). Réinitialisé, sans données sensibles : **les agents peuvent
  tout y faire**, captures d'écran et dumps d'interface compris (accord explicite de l'utilisateur pour ce téléphone seulement). Il est sur
  le même Wi-Fi que le laptop. **Notes n'y est pas encore installée** : l'app sera vide, les agents créent les notes et listes dont ils ont
  besoin (par l'interface via adb, par un import de sauvegarde de test, etc.).
- **Pixel 9a (`$PIXEL9A_SERIAL`) : ne jamais y toucher** (téléphone personnel, vraies notes) : ni installation, ni commande adb.
- **Installer** : `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`, ou `adb -s $PIXEL7_SERIAL install -r <apk>`. Toujours vérifier
  avec `adb devices -l` que la cible est le Pixel 7.
- **Laptop** : KDE Plasma 6 sous Wayland, interface Wi-Fi `$WIFI_IFACE` (réseau `192.0.2.0/24`), Avahi actif, ufw actif, `mise` installé
  (`~/.local/bin/mise`). Compiler avec `export JAVA_HOME=~/android-studio/jbr`.

## Règles communes à tous les sous-agents

1. **Pas d'action destructrice ou dangereuse sur le laptop** : ne rien supprimer hors des dossiers `build/` du dépôt et des dossiers
   temporaires créés par l'agent ; ne pas modifier la configuration système (pare-feu, services, réseau, `/etc`) ; ne pas toucher aux
   données personnelles de l'utilisateur ; ne jamais pousser, ne jamais réécrire l'historique git (`reset --hard`, `rebase`, `push --force`).
2. **Données de l'app desktop** : pendant les tests, toujours un dossier de données isolé (mécanisme fourni par la 02), jamais le dossier
   réel de l'utilisateur ; rien dans `~/.config/autostart` ou `~/.local/share/applications` sans l'accord de l'utilisateur.
3. **Captures sur le PC** : **jamais l'écran entier** ni une autre fenêtre ; ne pas lister les fenêtres (`xdotool`, `wmctrl`, `kdotool`).
   Seulement la fenêtre de l'app, par le mécanisme de capture de l'app elle-même ou par le rendu hors écran des tests Compose (fournis par
   la 02).
4. **Micro et caméra du laptop** : jamais. L'audio se teste avec des fichiers synthétiques.
5. **Outils** : si un outil manque, l'installer par `mise` (dans le dépôt, si l'outil y est disponible) ; sinon par `apt`, depuis les dépôts
   standard de Debian, seulement s'il n'y a pas de conflit (vérifier avec `apt-get install --simulate`). **Toute installation est notée**
   dans [Outils installés sur le laptop](#outils-installés-sur-le-laptop). Pas de dépôt apt tiers, pas de `curl | sh`.
6. **Pas d'interface ouverte inutilement** : privilégier les tests hors écran et le mode sans fenêtre de l'app desktop ; une fenêtre
   ouverte pour un essai est fermée ensuite.
7. **Projet** : suivre `CLAUDE.md` et `AGENTS.md` (Commons et son design jamais recopiés, identifiants hérités de NotallyX jamais renommés,
   migrations non destructives, pas de travail lourd sur le fil principal, pas de texte en dur). Un changement de `../commons` se committe à
   part, dans ce dépôt-là (branche `klaver`).
8. **Autonomie** : un sous-agent ne pose jamais de question directement ; il tranche seul ce qui est mineur (et le note dans « Choix à
   vérifier ») et ne s'arrête que pour un vrai blocage, écrit dans « Questions pour l'utilisateur ».

## Pare-feu (ufw)

Ports de la synchro à ouvrir par l'utilisateur (les agents n'ont pas le droit de modifier le pare-feu) :

```bash
sudo ufw allow in on $WIFI_IFACE to any port 47231 proto tcp comment 'Notes sync'
sudo ufw allow in on $WIFI_IFACE to any port 5353 proto udp comment 'mDNS'
```

État : **fait** par l'utilisateur le 2026-11-11 (les deux règles sont en place).

## Outils installés sur le laptop

Tenu à jour par les sous-agents (une ligne par installation).

| Outil | Version | Méthode (`mise`, `apt`) | Sous-étape | Pourquoi | Pour le retirer |
| ----- | ------- | ----------------------- | ---------- | -------- | --------------- |
| JBR 21 SDK (JetBrains Runtime, `java@jetbrains-21.0.11-b1163.125`) | 21.0.11 b1163.125 | `mise install` (sans `mise use` : rien d'activé) | 16 | Le paquet de l'app PC : `jlink` (avec les `jmods`) et `jpackage`, absents du JBR d'Android Studio (`./gradlew :desktop:packageDebian` le trouve seul) | `~/.local/bin/mise uninstall java@jetbrains-21.0.11-b1163.125` |
| ~~JBR 25 SDK (`java@jetbrains-25.0.4.1-b635.79`)~~ **retiré le 2026-11-14** | 25.0.4.1 b635.79 | `mise install` (sans `mise use` : rien d'activé) | 24b | Mesurer si un JBR plus récent rend l'app fluide et nette sous Wayland (non : ni échelle fractionnaire, ni Vulkan sous Wayland) ; à retirer si rien ne s'en sert | `~/.local/bin/mise uninstall java@jetbrains-25.0.4.1-b635.79` |
| Dépendances npm du site Docusaurus (`documentation/node_modules`, ignoré par git) | celles de `documentation/package-lock.json` | `npm ci` (Node 24 de nvm, déjà installé) | 19 | Construire le site pour vérifier les liens (`npm run build`) | `rm -r documentation/node_modules` |

## Critères d'acceptation globaux

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` verts pour Android, et les tâches équivalentes de `:shared`
  et `:desktop` (définies par la 02) vertes.
- Une note créée ou modifiée d'un côté apparaît de l'autre selon le tableau « Synchro attendue », sans perte ni doublon, y compris les
  suppressions, les étiquettes, les pièces jointes et les notes masquées.
- Une modification simultanée des deux côtés ne perd aucun contenu.
- Aucune régression sur l'app Android : les données existantes passent la migration sans perte.
- L'app desktop couvre les fonctionnalités d'Android hors exceptions listées, avec l'apparence du design commun.

## Hors périmètre

Synchro par Internet, serveur ou service tiers ; KDE Connect ; Syncthing ; widgets, barre d'état, raccourcis, OCR sur PC ; autres OS que
Linux ; installation sur le Pixel 9a.
