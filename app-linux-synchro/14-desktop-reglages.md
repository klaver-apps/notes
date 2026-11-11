# 14 Réglages desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 09. Statut : tableau de la spec.

## Objectif

L'app PC a un écran de réglages fidèle à celui d'Android pour toutes les options qui ont un sens sur un PC, enregistrées dans le dossier de
données de l'app, et un point d'extension qui permet aux sous-étapes parallèles (13 verrouillage, 15 sauvegardes, 16 démarrage
automatique, 05/07 appareils et synchro) d'ajouter leurs sections dans leurs propres fichiers.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Décisions prises » (fonctions hors PC), « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [09](09-desktop-ecran-principal.md) et de la [08](08-ardoise-compose.md)
4. Android : `presentation/activity/main/fragment/settings/SettingsFragment.kt` et son dossier, la classe des préférences
   (`presentation/viewmodel/preference/NotesPreferences.kt`), `documentation/docs/settings.mdx`

## Contexte utile

- Options sans objet sur PC : données dans un dossier public, biométrie (remplacée par le mot de passe de session, 13), widgets, barre
  d'état. Toute autre exclusion est notée dans « Choix à vérifier ».
- Les sous-étapes 13, 15 et 16 tournent en même temps : le point d'extension doit leur éviter de modifier les fichiers de la 14.
- Une option propre au PC à prévoir : thème (clair, sombre, celui du système), langue (traductions de la 08).

## Tâches

1. Stockage des réglages côté PC (lecture observable, écriture hors du fil de l'interface).
2. Écran de réglages avec sections et lignes Ardoise (composants de la 08), et le point d'extension pour les autres sous-étapes.
3. Toutes les options Android pertinentes, avec le même effet sur l'app PC (tri par défaut, affichage, aperçus, thème, langue, etc.).
4. Section « Appareils et synchro » branchée sur ce que la 05 et la 07 exposent (liste des appareils, dernière synchro), si elles sont
   terminées ; sinon, emplacement prévu.
5. Tests et images de référence.

## Hors périmètre

Le contenu des sections verrouillage (13), sauvegardes (15), démarrage automatique (16).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert.
- Tableau dans « Notes du sous-agent » : chaque option Android, reprise ou non sur PC, et pourquoi.
- Captures de la fenêtre de l'app jointes au rapport.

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
