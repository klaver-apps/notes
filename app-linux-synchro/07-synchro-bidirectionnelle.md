# 07 Synchro bidirectionnelle

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 03, 04, 05, 06. Statut : tableau de la
> spec.

## Objectif

Les notes se synchronisent dans les deux sens comme décrit dans « Synchro attendue » de la spec : en direct quand Notes est ouverte, dès la
sortie de l'app après une modification, périodiquement quand elle est fermée, immédiatement à l'ouverture ; le PC accepte la synchro même
sans fenêtre. Les conflits suivent la politique de la 04, les pièces jointes passent par empreinte, les traces de suppression sont
purgées, l'heure de la dernière synchro est visible des deux côtés. Aucune notification permanente sur le téléphone.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Synchro attendue », « Critères d'acceptation globaux », « Environnement de test », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md), [04](04-shared-modeles-fusion.md),
   [05](05-transport-appairage.md) et [06](06-desktop-base-donnees.md)
4. Côté Android : `utils/AutoRemoveDeletedNotesWorker.kt` et `utils/backup/AutoBackupWorker.kt` (WorkManager), les widgets
   (`android/src/main/res/xml/widget.xml` et leur fournisseur)

## Contexte utile

- Pas de service au premier plan permanent ni de serveur : une modification faite sur le PC arrive sur le téléphone à l'ouverture de Notes
  ou à la synchro périodique suivante. Les widgets doivent refléter les changements reçus.
- Pixel 7 de test (`$PIXEL7_SERIAL`) : tout est permis (forcer des tâches planifiées, tuer l'app, couper le Wi-Fi, captures). Pixel 9a :
  jamais.
- L'interface PC complète n'existe pas encore (09 en parallèle) : tester avec l'app PC en mode sans fenêtre et la couche de données (06).

## Tâches

1. Moteur de synchro commun (dans `:shared` autant que possible) et son branchement des deux côtés.
2. Déclencheurs Android selon le tableau « Synchro attendue ».
3. Côté PC : synchro dans l'app et en mode sans fenêtre ; envoi immédiat des modifications locales quand le téléphone est connecté.
4. Transfert des pièces jointes (seulement si l'autre côté ne les a pas), reprise après interruption.
5. Heure de la dernière synchro et erreurs visibles (Android : écran « Appareils » de la 05 ; PC : emplacement minimal en attendant la 09).
6. Scripts d'essai de bout en bout Pixel 7 ↔ PC, rejouables par la 18 : création, modification, suppression, conflit, pièces jointes,
   notes masquées, app tuée en pleine synchro, app en arrière-plan, synchro périodique forcée.

## Choix techniques

À la charge du sous-agent : protocole de session de synchro, ordre et regroupement des échanges, gestion des interruptions, choix précis des
tâches Android (prioritaire, périodique, contraintes), purge des traces de suppression, politique en cas d'appareil absent longtemps. Les
exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans « Choix
à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Interface PC complète (09 et suivantes), barre système et démarrage automatique (16), rappels (17).

## Conditions de succès

- Android vert : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` ; tests de `:shared` et `:desktop` verts.
- Les scripts d'essai passent sur le Pixel 7 et le PC ; résultats et commandes notés.
- Aucune notification permanente sur le Pixel 7 pendant et après les essais (`adb -s $PIXEL7_SERIAL shell dumpsys notification`).

## Actions de l'utilisateur

En fin d'étape, préparer une liste numérotée de vérifications (Pixel 7 et app PC) : modifier d'un côté, constater de l'autre, avec le
délai attendu à chaque point.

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
