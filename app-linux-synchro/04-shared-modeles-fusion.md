# 04 Modèles communs et fusion

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 02, 03. Statut : tableau de la spec.

## Objectif

`:shared` contient, en Kotlin pur, ce que les deux apps doivent comprendre de la même façon : les modèles de notes (texte, listes avec
sous-tâches, mise en forme, étiquettes, couleurs, dossiers, pièces jointes, rappels, notes masquées), leur sérialisation, le format
d'échange de la synchro (versionné) et la logique de fusion et des conflits. Le même code sert sur Android et sur le PC, et une batterie de
tests couvre les cas de fusion.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop ajoutée par la 02), `AGENTS.md`
2. La spec : « Objectif », « Décisions prises », « Synchro attendue », « Critères d'acceptation globaux »
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md) et de la
   [02](02-squelettes-shared-desktop.md)
4. `android/src/main/java/com/klaver/notes/data/model/` (modèles, `Converters.kt`, `SpanRepresentation.kt`, `ListItem.kt`)

## Contexte utile

- Exigence de l'utilisateur : une modification simultanée des deux côtés **ne perd aucun contenu**.
- Les modèles Android utilisent `@Parcelize` et Room : l'app Android ne doit pas changer de comportement (sa base reste la sienne).
- Points délicats connus : décalages de la mise en forme (spans) quand le texte change ; listes avec sous-tâches réordonnées des deux côtés
  (voir les derniers commits `fix:`/`feat:` sur les sous-tâches dans `git log`) ; étiquettes renommées ; masquage ; horloges des appareils
  décalées.
- Interfaces : la **05** (en parallèle) transporte des messages entre appareils appairés ; la 04 définit ce que ces messages contiennent. La
  **06** stocke ces modèles côté PC ; la **07** appelle la fusion et applique les résultats des deux côtés.

## Tâches

1. Mettre les modèles communs dans `:shared`, et leur correspondance avec les modèles et la base Android de la 03.
2. Définir le format d'échange (versionné, évolutif) : changements de notes, étiquettes, suppressions, références aux pièces jointes par
   empreinte.
3. Écrire la logique de fusion et la politique de conflit.
4. Tests nombreux : modification d'un seul côté, des deux côtés sur des champs différents et sur le même champ, modification contre
   suppression, double suppression, étiquette renommée des deux côtés, liste réordonnée et cochée des deux côtés, sous-tâches déplacées,
   masquage d'un côté, pièce jointe ajoutée des deux côtés, horloges décalées, message d'une version plus récente du format.
5. Documenter le format et l'interface de fusion pour la 05, la 06 et la 07 (« Notes du sous-agent », ou un fichier de doc dans
   `shared/`).

## Choix techniques

À la charge du sous-agent : partage des modèles (classes communes, correspondances, `expect`/`actual`), format et versionnage, algorithme
de fusion, ce qui est gardé comme base commune par appareil, politique de conflit (fusion de texte ou copie de conflit), fusion des listes.
Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ; les plus structurants vont aussi dans
« Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Le transport (05), la base PC (06), l'orchestration de la synchro (07), toute interface.

## Conditions de succès

- Tests de `:shared` verts (JVM et Android), avec tous les scénarios de la tâche 4.
- Android toujours vert : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug`.
- Format et interface documentés.

## Actions de l'utilisateur

Aucune.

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
