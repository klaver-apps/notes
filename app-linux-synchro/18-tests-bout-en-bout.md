# 18 Tests de bout en bout

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 07, 11 à 17. Statut : tableau de la
> spec.

## Objectif

Une suite de scénarios automatisés Pixel 7 ↔ PC prouve que l'ensemble tient les critères d'acceptation de la spec, et l'utilisateur reçoit
une liste de vérifications finale. Les anomalies trouvées sont corrigées si elles sont petites et sûres, sinon décrites précisément.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec en entier (surtout « Synchro attendue », « Critères d'acceptation globaux », « Environnement de test »)
3. Ce fichier, puis les notes de tous les sous-agents précédents (scripts d'essai de la 07, commandes de lancement)

## Contexte utile

- Pixel 7 (`$PIXEL7_SERIAL`) : tout est permis, réinstallation propre comprise. Pixel 9a : jamais.
- L'app PC tourne avec un dossier de données isolé (règle 2) et, autant que possible, en mode sans fenêtre.
- Les scripts d'essai de la 07 sont la base : les compléter plutôt que les réécrire.

## Tâches

1. Partir d'une installation propre des deux côtés (Pixel 7 : désinstaller puis installer ; PC : dossier de données neuf), appairer.
2. Scénarios : notes et listes créées, modifiées, déplacées, supprimées de chaque côté ; étiquettes (dont renommage) ; pièces jointes
   (image, fichier, audio) ; notes masquées ; modifications simultanées ; app Android en arrière-plan, fermée, rouverte ; PC fenêtre
   fermée ; coupure réseau en pleine synchro ; sauvegarde restaurée sur un appareil synchronisé ; rappels.
3. Vérifier les critères d'acceptation globaux un par un ; tableau des résultats dans « Notes du sous-agent ».
4. Corriger les petites anomalies sûres (avec test) ; décrire les autres (`fichier:ligne`, scénario qui les reproduit).
5. Préparer la liste de vérifications de l'utilisateur.

## Hors périmètre

Refonte d'une partie : une anomalie lourde est décrite, pas corrigée.

## Conditions de succès

- Tous les tests du dépôt verts : Android (`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug`), `:shared`,
  `:desktop`.
- Suite de bout en bout rejouable par une commande documentée ; résultats notés.

## Actions de l'utilisateur

Préparer : APK installé sur le Pixel 7, app PC prête à lancer (commande), puis une liste numérotée couvrant l'usage réel (appairage,
écriture sur chaque appareil, listes, pièces jointes, notes masquées avec le mot de passe de session, synchro après fermeture de Notes, au
réveil du téléphone), avec action et résultat attendu à chaque point. S'arrêter et le rapporter.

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
