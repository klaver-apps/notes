# 06 Base de données desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 04. Statut : tableau de la spec.

## Objectif

L'app PC stocke les notes de façon durable et chiffrée (les notes masquées y sont), garde sa clé de façon sûre, range les pièces jointes
sur disque, et offre une couche d'accès aux données (lectures observables, écritures) utilisée par l'interface (09 et suivantes) et par la
synchro (07). Le suivi des changements y a la même signification que sur Android (03), pour que la synchro soit symétrique.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Décisions prises », « Règles communes » (règle 2 : dossier de données isolé)
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md) et de la [04](04-shared-modeles-fusion.md)
4. `android/src/main/java/com/klaver/notes/data/dao/` pour les requêtes dont l'interface aura besoin

## Contexte utile

- Room fonctionne sur JVM desktop avec `BundledSQLiteDriver` (Room KMP) ; SQLCipher n'y est pas fourni d'office : à évaluer.
- Sur le laptop : KDE Wallet (`kwallet-query` présent ; Plasma 6 expose aussi l'API Secret Service), pas de `secret-tool`.
- Besoins de l'interface (09 à 17) : notes par dossier, par étiquette, sans étiquette, épinglées, recherche, tris ; création, modification,
  déplacement, suppression ; étiquettes ; pièces jointes ; notes masquées accessibles seulement une fois déverrouillées (13).
- Besoins de la synchro (07) : ceux listés par la 03 pour Android, côté PC.

## Tâches

1. Base PC chiffrée, clé stockée de façon sûre, schéma versionné avec migrations.
2. Stockage des pièces jointes sur disque.
3. Couche d'accès aux données pour l'interface et pour la synchro, travail hors du fil de l'interface.
4. Jeu de données de test réutilisable par les sous-étapes d'interface (notes, listes, étiquettes, pièces jointes, notes masquées).
5. Tests.

## Choix techniques

À la charge du sous-agent : moteur et bibliothèque de base, chiffrement, stockage de la clé (et repli si le portefeuille est indisponible),
partage ou non de code avec la base Android, organisation des pièces jointes, forme de l'API. Les exposer dans « Notes du sous-agent »
(choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans « Choix à vérifier avec l'utilisateur en fin
d'étape ».

## Hors périmètre

Interface (09 et suivantes), déverrouillage par mot de passe de session (13), synchro (07), sauvegardes (15).

## Conditions de succès

- Tests de `:desktop` et `:shared` verts ; `ktfmtCheck` vert.
- Le fichier de base n'est pas lisible sans la clé (test).
- API documentée pour la 07 et pour les sous-étapes d'interface.

## Actions de l'utilisateur

Aucune (si l'accès au portefeuille KDE demande une confirmation de l'utilisateur, le noter dans « Questions pour l'utilisateur » et
utiliser un repli pendant les tests).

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
