# 01 Jetons de la maquette

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : —. Statut : tableau de la spec.

## Objectif

Chaque valeur visuelle de la maquette (couleur, dimension, rayon, style de texte, icône) correspond à un jeton ou une icône d'Ardoise
généré pour le PC. Ce qui manque est ajouté **dans Commons** (décision de l'utilisateur), puis généré par `:desktop:generateArdoise`. La
table de correspondance écrite ici sert à toutes les sous-étapes d'interface.

## À lire avant de commencer

1. `CLAUDE.md` (section « App Linux (desktop) », « Ardoise sur le PC »), `AGENTS.md` (Commons, Ardoise, règle « jamais de valeur
   recopiée »).
2. Ce fichier, puis `design/app-linux/implementation.md`.
3. `design/app-linux/maquette.html` (le `<style>` en tête : variables `--…` des thèmes clair et sombre, des accents, classes).
4. `archive/app-linux-synchro/08-ardoise-compose.md` (comment Ardoise est généré pour le PC).
5. Les sources des jetons : `../commons/commons/src/main/res/values*/` (couleurs et dimensions `ardoise_*`),
   `../commons/commons/src/main/kotlin/com/klaver/commons/compose/theme/ardoise/ArdoiseColors.kt`, le générateur
   `desktop/src/ardoiseGenerator/`, et ce qu'il produit : `desktop/build/generated/ardoise/kotlin/…/ardoise/` (`ArdoiseColorTokens.kt`,
   `ArdoiseDimens.kt`, `ArdoiseTypeTokens.kt`, `ArdoiseIcons.kt`, `NotesIcons.kt`).

## Contexte utile

- Déjà constaté : `--bg`, `--surface`, `--high` (`surfaceHigh`), `--line`, `--line-strong`, `--ink*`, `--accent*`, `--success` existent ;
  `--side` (menu, `#e9e9ee` en clair, `#18181b` en sombre), `--title`, `--tabs` (barre d'onglets), `--hover` (survol, `ink` à environ
  6 %) et `--well` (fond de la colonne, `= bg` ?) ne sont pas des jetons de la palette claire normale. Les couleurs des notes `--n-*` sont
  celles des notes de Notes (déjà dans l'app : `noteColor`). Vérifier les quatre palettes (clair, sombre, contrastes élevés).
- `--title` sert à une barre de titre que la maquette dessine mais n'utilise pas (la fenêtre a la barre du système) : ne pas l'ajouter
  si rien ne s'en sert.
- Icônes de la maquette (Material Symbols de Commons) : `sticky_note_2`, `checklist`, `notifications`, `label`, `archive`, `delete`,
  `visibility_off`, `settings`, `search`, `sort`, `grid_view`, `view_agenda`, `edit`, `add`, `keep`, `keep_fill`, `more_vert`, `palette`,
  `attach_file`, `play_arrow_fill`, `undo`, `redo`, `format_bold`, `format_italic`, `format_strikethrough`, `code`, `link`,
  `check_circle`, `mobile`, `close`, `check_box_outline_blank`, `keyboard_arrow_down`. `save` n'est plus utile (pas d'indicateur
  d'enregistrement, décision de l'utilisateur).
- Les icônes du PC sont tirées de ce qui est utilisé (`ardoiseScanDirs` de `desktop/build.gradle.kts`) : une icône de Commons pas encore
  utilisée apparaît dès qu'un code du PC la cite ; une icône absente de Commons s'y ajoute.
- Un changement des composants Ardoise de Commons fait échouer `:desktop:checkArdoiseSources` : `updateArdoiseSources` seulement après
  avoir reporté le changement dans les composants du PC (ici, on ajoute des jetons : en principe sans effet sur les composants).

## Tâches

1. Inventorier les valeurs du `<style>` de la maquette (couleurs, hauteurs, rayons, espacements, tailles et graisses de texte) et les
   icônes, et pour chacune trouver le jeton d'Ardoise qui correspond (même valeur, ou valeur la plus proche si l'écart ne se voit pas).
2. Ajouter dans Commons (`../commons`, branche `klaver`) les jetons qui manquent, pour les quatre palettes, avec des noms dans le style
   d'Ardoise (par rôle : par exemple fond de navigation, barre d'onglets, survol), et les icônes manquantes. Les brancher dans le
   générateur du PC si besoin (`desktop/src/ardoiseGenerator/`) pour qu'ils sortent dans `ArdoiseColors` / `ArdoiseDimens`.
3. Écrire la table de correspondance dans `design/app-linux/implementation/correspondance-jetons.md` : variable ou valeur de la maquette →
   jeton Ardoise (nom Kotlin sur le PC), avec les écarts acceptés.
4. Ne rien changer à l'interface du PC (les composants viennent en 02).

## Hors périmètre

Composants et écrans (02 et suivantes) ; Android (un jeton ajouté dans Commons ne doit rien changer à l'apparence de Notes Android).

## Conditions de succès

- `./gradlew :desktop:generateArdoise` : les nouveaux jetons sont dans `desktop/build/generated/ardoise/…`.
- `./gradlew :desktop:test :desktop:check assembleDebug ktfmtCheck` verts (avec `export JAVA_HOME=~/android-studio/jbr`).
- `correspondance-jetons.md` couvre toutes les variables et classes de la maquette.
- Deux commits : un dans `../commons` (jetons, icônes), un dans Notes (générateur s'il change, table de correspondance).

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (`design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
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
