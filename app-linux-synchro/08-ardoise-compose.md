# 08 Ardoise en Compose

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 02. Statut : tableau de la spec.

## Objectif

L'app PC dispose du design system Ardoise en Compose, **généré depuis les sources de `../commons`** (jamais recopié à la main) : couleurs
(clair et sombre), couleurs d'accent, dimensions, typographie, valeurs entières et booléennes utiles, icônes, et les traductions de Notes.
Les composants de base utilisés par Notes Android ont leur équivalent Compose. Une modification d'Ardoise dans Commons se retrouve sur le
PC après régénération.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md` (« UI Framework & Conventions » : règle de non-copie de Commons)
2. La spec : « Objectif », « Règles communes » (règle 3 : captures)
3. Ce fichier, puis les notes du sous-agent de la [02](02-squelettes-shared-desktop.md)
4. `../commons/ardoise-next-steps.md`, puis les ressources ci-dessous

## Contexte utile

- Tokens dans `../commons/commons/src/main/res/` : `values/ardoise_colors.xml`, `values-night/ardoise_colors.xml`,
  `ardoise_accent_seeds.xml`, `ardoise_dimens.xml`, `ardoise_type.xml`, `ardoise_components.xml`, `ardoise_themes.xml`,
  `ardoise_integers.xml`, `ardoise_bools.xml`, `ardoise_icon_aliases.xml` ; 169 icônes `ardoise_ic_*.xml` (vector drawables, symboles
  blancs teintés à l'usage).
- Notes a ses propres ressources (`android/src/main/res/` : chaînes en 31 langues, couleurs de notes, alias d'icônes) et les styles
  `Widget.Ardoise.*`, `TextAppearance.Ardoise.*`, `SettingsHolder*` de Commons.
- Les polices d'Ardoise, si `ardoise_type.xml` en cite, doivent venir de Commons, pas d'une copie.
- Maquettes de l'app : `design/redesign/maquette-v2.html` et les analyses du même dossier.
- Les captures de la fenêtre passent par le mécanisme de la 02 ou les tests hors écran ; le Pixel 7 peut servir de référence visuelle
  (captures permises).

## Tâches

1. Générateur (tâche Gradle ou script appelé par Gradle) : tokens, icônes (vers `ImageVector` ou ressources Compose), chaînes et
   traductions de Notes (et de Commons quand Notes s'en sert). Sortie générée non modifiée à la main, et une vérification qui détecte un
   écart avec Commons.
2. Thème Compose Ardoise (clair, sombre, suivi du thème du système, couleur d'accent).
3. Composants de base équivalents à ceux de Notes Android : barre du haut, boutons, bouton flottant, lignes de liste, puces, cartes,
   dialogues de confirmation, snackbar avec annulation, lignes de réglages, champs de saisie, menus.
4. Une galerie (écran de debug ou tests) qui montre tous les composants en clair et en sombre, avec images de référence.

## Hors périmètre

Les écrans de l'app (09 et suivantes). Toute modification de `../commons` : si un manque dans Commons bloque, le noter dans « Questions
pour l'utilisateur » (le changement se ferait dans une sous-étape à part, commit séparé dans `../commons`, branche `klaver`).

## Conditions de succès

- La génération tourne depuis Gradle ; aucune valeur de token écrite à la main dans `desktop/` ou `shared/`.
- Tests de `:desktop` verts, images de référence de la galerie (clair et sombre) enregistrées et vérifiées.
- Démonstration notée : un token modifié temporairement dans Commons (sans commit) change la sortie générée.
- `ktfmtCheck` vert ; Android toujours vert (`./gradlew assembleDebug testDebugUnitTest`).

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
