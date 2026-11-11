# 15 Sauvegarde et import desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `fable` / `high`. Dépend de : 06, 09. Statut : tableau de la spec.

## Objectif

L'app PC sauvegarde et restaure les notes dans un format **compatible avec Notes Android dans les deux sens** (une sauvegarde faite sur le
PC se restaure sur le téléphone, et inversement), exporte les notes comme Android, et importe depuis les mêmes sources (Google Keep,
Evernote, Quillpad, JSON, texte). Aucune perte de données, y compris notes masquées, pièces jointes et informations de synchro.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md` (noms de fichiers de sauvegarde hérités `NotallyX_Backup_*`, `NotallyX_AutoBackup*`)
2. La spec : « Critères d'acceptation globaux », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [03](03-android-preparation-synchro.md) (format de sauvegarde mis à jour), de la
   [04](04-shared-modeles-fusion.md) et de la [06](06-desktop-base-donnees.md)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `utils/backup/` (export, import, sauvegarde automatique), `data/imports/`

## Contexte utile

- Restaurer une sauvegarde sur un appareil synchronisé ne doit pas provoquer de suppressions ou de doublons en cascade chez l'autre
  appareil : à concevoir avec les informations de synchro de la 03 et de la 04.
- Les importeurs et exporteurs Android sont du Kotlin en partie indépendant d'Android : les faire passer dans `:shared` est souhaitable si
  le comportement Android ne change pas (tests Android verts).
- Les réglages de sauvegarde s'ajoutent par le point d'extension de l'écran de réglages (14).

## Tâches

1. Sauvegarde et restauration compatibles avec Android, dans les deux sens.
2. Sauvegarde automatique sur PC, si elle a un sens (à justifier).
3. Exports et imports équivalents à ceux d'Android.
4. Réglages de sauvegarde dans l'écran de la 14.
5. Tests : aller-retour Android → PC → Android sur un jeu de données complet ; anciennes sauvegardes ; restauration sur un appareil
   synchronisé.

## Choix techniques

À la charge du sous-agent : partage du code de sauvegarde et d'import avec Android, comportement d'une restauration vis-à-vis de la
synchro, sauvegarde automatique sur PC. Les exposer dans « Notes du sous-agent » (choix retenu, options écartées et pourquoi, risques) ;
les plus structurants vont aussi dans « Choix à vérifier avec l'utilisateur en fin d'étape ».

## Hors périmètre

Le format de sauvegarde Android lui-même (déjà adapté par la 03), sauf correction nécessaire et testée.

## Conditions de succès

- Tests de `:desktop` et `:shared` verts ; Android vert (`./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug`).
- Essai réel : une sauvegarde du Pixel 7 restaurée sur le PC (dossier de données isolé), puis l'inverse, sans perte.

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
