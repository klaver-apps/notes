# 27 Note ouverte actualisée en direct ; trait à gauche des poignées (PC)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-14 (demande de l'utilisateur).
> Modèle : `opus` / `high` (choix de l'utilisateur). Dépend de : 26. Statut : tableau de la spec.

## Objectif

Retours de l'utilisateur pendant l'essai en conditions réelles, une fois la 26 réparée (« ça fonctionne maintenant ») :

1. **Une note ouverte ne se met pas à jour** : quand il modifie une note sur un appareil alors qu'elle est **ouverte** dans l'éditeur de
   l'autre, il doit la fermer puis la rouvrir pour voir le changement. Attendu : la note ouverte **s'actualise d'elle-même** (environ une
   seconde, comme le reste de la synchro), sur le **téléphone** comme sur le **PC**, pour les notes de texte comme pour les listes.
   - Ce que l'utilisateur est en train d'écrire n'est **jamais perdu** : fusion avec ses changements non enregistrés (la fusion à trois
     voies existe déjà : 04, 10, 23), curseur et sélection gardés au mieux, clavier inchangé sur Android, pas de saut de défilement.
   - L'annulation reste cohérente : décider si un changement reçu entre dans l'historique d'annulation, et le noter dans les choix.
   - Le contexte : aujourd'hui l'éditeur **tient** la note (`database.editing.begin/end` sur le PC, `hold` et `getForEditing` sur
     Android, 10 et 23) et la synchro refuse ou diffère l'écriture d'une note tenue (`applyIncoming`, 23). Il faut que la version reçue
     arrive jusqu'à l'éditeur ouvert et y soit fusionnée, sans rouvrir les pertes corrigées par les 22, 23 et 25 (note reçue pendant que
     l'éditeur s'ouvre, copie ancienne, widget).
2. **PC, éditeur de listes** : un **petit trait coloré clair** apparaît à gauche des poignées de glisser des sous-tâches (« boutons pour
   slider les sous items »). Le retirer. Le trait qui relie les sous-tâches à leur tâche, s'il en est un autre, n'est pas en cause : à
   identifier précisément, au besoin en comparant avec les images Roborazzi d'Android.

## À lire avant de commencer

1. `CLAUDE.md` (en tête : **corriger un bug commence par un test qui échoue**), `AGENTS.md`
2. La spec, dont « Reprise de l'orchestration » et « Règles communes à tous les sous-agents »
3. Ce fichier, puis les « Notes du sous-agent » de [07](07-synchro-bidirectionnelle.md), [10](10-desktop-editeur-texte.md),
   [11](11-desktop-editeur-listes.md), [22-rapport-revue.md](22-rapport-revue.md) (anomalie 2), [23](23-corrections-revue-2.md),
   [25-evaluation.md](25-evaluation.md) et [26](26-depannage-synchro-partielle.md)

## Tâches

1. Tests rouges d'abord : (a) Android, éditeur ouvert sur une note, une version reçue par la synchro → l'éditeur doit la montrer sans
   réouverture (texte, puis liste) ; (b) idem sur le PC ; (c) avec des changements locaux non enregistrés des deux côtés → rien perdu ;
   (d) image Roborazzi ou test d'interface qui montre le trait du PC puis son absence.
2. Corriger, au plus simple et au plus sûr ; garder vertes toutes les preuves des 22, 23, 25 et 26.
3. Essai réel Pixel 7 ↔ PC d'essai (`--trial`, dossier neuf) : note ouverte des deux côtés, modification de l'autre côté, actualisation
   constatée (par le récepteur de debug et les commandes `--control`, sans capture si le garde-fou refuse).
4. Installer le build sur le Pixel 7 ; préparer une courte liste numérotée pour l'utilisateur (Pixel 7 et PC d'essai, puis, **s'il le
   décide**, son Pixel 9a et son PC).

## Téléphones et données

- **Pixel 9a (`$PIXEL9A_SERIAL`) : aucune commande.** Rien sur le vrai dossier de données du PC de l'utilisateur
  (`~/.local/share/com.klaver.notes`) ni sur l'app installée par le paquet.
- Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis. Toujours `adb -s` et `ANDROID_SERIAL=$PIXEL7_SERIAL` (les deux téléphones peuvent être
  branchés).
- Réseau parfois instable : mesurer avant d'accuser l'app ; sinon le câble (`--usb`). Pas d'app avec icône sur le bus de la session
  (`--window` du script utilise un bus privé). Une app PC d'essai lancée depuis le dépôt casse si on recompile : la relancer.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Tests rouges avant, verts après (Android et PC) ; preuves des 22 à 26 toujours vertes.
- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:check :desktop:verifyRoborazziJvm`
  vert ; `scripts/sync-e2e.sh --usb --window` vert ; build installé sur le Pixel 7 ; `.deb` reconstruit.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous,
  `CLAUDE.md`, `AGENTS.md` et la documentation si un comportement change.
- Commits intermédiaires réguliers ; messages en français, lignes d'attribution demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (« échoue avant / passe après ») ; 2. documentation faite ; 3. ce que
  l'utilisateur doit faire (dont ce qui demande son accord).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous.

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
