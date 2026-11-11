# 03 Préparation de la synchro (Android)

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Les données de Notes Android permettent une synchro fiable entre appareils : chaque note a une identité valable sur tous les appareils,
tout changement est repérable (y compris ceux qui ne touchent pas `modifiedTimestamp`), les suppressions définitives laissent une trace,
une étiquette garde son identité quand on la renomme, et chaque pièce jointe a une empreinte de contenu. Une migration Room non
destructive y amène les bases existantes, chiffrées ou non. Rien ne change pour l'utilisateur.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (surtout « Database & Storage Patterns » et les identifiants hérités de NotallyX)
2. La spec : « Objectif », « Décisions prises », « Synchro attendue », « Environnement de test », « Règles communes »
3. Ce fichier
4. Le code cité ci-dessous (chemins sous `android/src/main/java/com/klaver/notes/`)

## Contexte utile

Constats du 2026-11-11 (à vérifier) :

- `data/model/BaseNote.kt` : `id` `Long` auto-incrémenté, propre à chaque appareil ; `modifiedTimestamp` ; `hidden` (notes masquées).
- `modifiedTimestamp` est volontairement conservé quand une note est seulement déplacée (archive, corbeille) :
  `presentation/viewmodel/edit/NoteModel.kt` (`modifiedTimestampWithoutMove`, vers la ligne 460),
  `presentation/activity/main/fragment/NotesFragment.kt` (`moveBaseNoteBack`).
- Suppressions définitives : `data/dao/BaseNoteDao.kt` (`delete`, `deleteFrom`), `utils/AutoRemoveDeletedNotesWorker.kt`.
- `data/model/Label.kt` : clé primaire = texte de l'étiquette ; renommage par `data/dao/CommonDao.kt` (`updateLabel`) qui réécrit les
  notes.
- `data/model/ListItem.kt` : `id` `Int` propre à la note ; sous-tâches dans `children`.
- `data/model/FileAttachment.kt`, `Audio.kt` : fichiers dans le stockage de l'app (`localName`).
- `data/model/Converters.kt` : JSON des types complexes. `data/NotesDatabase.kt` : version 13, schémas dans `android/schemas/`, SQLCipher
  optionnel, remplacement de base dans `presentation/activity/DatabaseTransitionActivity.kt`.
- Sauvegardes : `utils/backup/ExportExtensions.kt`, `ImportExtensions.kt` (noms de fichiers hérités `NotallyX_Backup_*`, à garder).
- Les vraies notes de l'utilisateur (Pixel 9a, plus tard) passeront par cette migration : elle doit être sûre sur des données réelles et
  anciennes.

Interfaces avec les autres sous-étapes :

- **04** définit les modèles communs et le format d'échange à partir de ces champs.
- **07** a besoin, côté Android, de : lister ce qui a changé depuis un point donné, appliquer un changement reçu sans qu'il soit compté
  comme un changement local (pas d'écho), lire et purger les traces de suppression.

## Tâches

1. Ajouter ce qu'il faut au modèle et à la base pour les besoins de l'objectif, avec la migration 13 → 14 et le schéma exporté.
2. Faire en sorte que **tous** les chemins de modification (éditeur, actions groupées, étiquettes, couleur, épinglage, masquage,
   déplacements, corbeille vidée, nettoyage automatique, import, restauration de sauvegarde) mettent à jour ces informations.
3. Garder la compatibilité des sauvegardes : les nouvelles contiennent ces informations, les anciennes s'importent toujours.
4. Exposer pour la 07 une interface claire (documentée dans « Notes du sous-agent »).
5. Tests : migration sur des données réalistes (y compris une base chiffrée si c'est testable), chemins de modification, sauvegarde et
   import.
6. Installer sur le Pixel 7, créer des notes et listes, vérifier que tout marche comme avant.

## Choix techniques

À la charge du sous-agent : forme de l'identité globale, stratégie de suivi des changements (compteur, horloge logique, autre), rétention
des traces de suppression, identité des étiquettes, algorithme et moment du calcul des empreintes (hors du fil principal), migration et
remplissage des données existantes, format des sauvegardes. Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et
pourquoi, risques) ; les plus structurants vont aussi dans « Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Modèles communs et format d'échange (04), réseau (05), moteur de synchro (07). Aucun changement visible dans l'interface.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` verts, nouveaux tests compris.
- Schéma `android/schemas/…/14.json` exporté ; test de migration 13 → 14 vert.
- Sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`) : l'app s'installe, les notes créées avant et après une mise à
  jour sont intactes.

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
