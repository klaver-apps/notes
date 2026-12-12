# 21d Conformité à la maquette

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-03 à la demande de l'utilisateur
> (« en parallèle des tests, utilise des agents pour vérifier que l'app correspond bien à la maquette »). Modèle : `sonnet` / `high`
> pour la comparaison (un agent pour Android, un pour le PC), corrections ensuite par les tours de correction `opus` / `high` de 21b
> (Android) et 21c (PC). Statut : tableau de la spec.

## Objectif

Chaque écran des documents, sur Android (M1 à M11) et sur le PC (P1 à P7), est comparé à la maquette validée, élément par élément :
disposition, ordre et place des boutons, couleurs (fond, icône, texte : blanc, accent, gris…), tailles, espacements, libellés, icônes,
états (vide, en cours, erreur), thèmes clair et sombre. Les écarts sont écrits, classés, puis corrigés.

## Comment comparer (agents de comparaison, lecture seule)

- **Maquette** : `archive/document-scanning/design/maquette.html` et `design.md`. Rendre la maquette en images avec chromium headless (dans
  le scratchpad), section par section, et lire son CSS pour les valeurs exactes (couleurs, tailles). Les tokens du design commun sont dans
  Commons (`commons/…/compose/theme`) et dans le design du PC.
- **App** : les images Roborazzi du dépôt (`android/src/screenshots/`, `desktop/src/screenshots/`) d'abord ; pour un écran ou un état
  sans image, une capture du Pixel 7 (Android, seulement si l'orchestrateur dit dans le prompt que le téléphone est libre) ou
  `:desktop:captureWindow` sur un dossier d'essai neuf `--trial` (PC). Le code des écrans pour les valeurs exactes.
- **Ne rien modifier** dans le code ni dans les images : seulement le fichier d'écarts. **Jamais `./gradlew --stop`** (d'autres agents
  buildent). Pas d'outil de capture du système sur le PC (règle de `CLAUDE.md`).
- Ce qui est écrit dans « Choix à vérifier » d'une sous-étape, ou décidé par l'utilisateur après la maquette (réponses Q1 à Q6, R1 à
  R3 de `design.md`, réponses des sous-étapes, retours A1 à A20 de 21b), n'est pas un écart : le noter « conforme à une décision ».

## Fichiers d'écarts

- Android : [`21d-ecarts-android.md`](21d-ecarts-android.md), écarts `MA1`, `MA2`…
- PC : [`21d-ecarts-pc.md`](21d-ecarts-pc.md), écarts `MP1`, `MP2`…

Chaque écart : écran de la maquette (M3 B…), élément, maquette (valeur exacte), app (valeur exacte), images (chemins du scratchpad ou du
dépôt), gravité (visible, discret), fichier de code probable. Statuts : `ouvert`, `corrigé (commit)`, `vérifié`, `conforme à une
décision`, `question`.

## Suite

L'orchestrateur confie les écarts `ouvert` aux tours de correction : Android à un tour de correction de 21b, PC à un tour de correction
de 21c. Les tours d'essai suivants vérifient aussi ces écarts.

## Clôture (2026-12-10)

Tous les écarts sont tranchés : les statuts `question` et `ouvert` des deux fichiers d'écarts ont reçu la réponse de l'utilisateur
(Q1 à Q13 de la validation du 2026-12-06 : corrigés par [21e](21e-corrections-choix.md), ou « conforme à une décision » quand il
garde l'app d'aujourd'hui). Voir la section « Clôture » de chaque fichier d'écarts.
