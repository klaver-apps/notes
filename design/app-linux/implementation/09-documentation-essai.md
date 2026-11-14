# 09 Documentation et essai

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 08. Statut : tableau de la spec.

## Objectif

La documentation décrit le nouveau cadre, et l'utilisateur a de quoi l'essayer sur son vrai bureau : app compilée, liste numérotée de
vérifications.

## À lire avant de commencer

1. `CLAUDE.md` (en entier pour les sections du PC), `AGENTS.md` (carte du dépôt).
2. Ce fichier, `design/app-linux/implementation.md`, notes et « Choix à vérifier » de 01 à 08.
3. `documentation/docs/linux-app/` (`using-the-app.mdx` surtout, `hidden-notes.mdx`, `reminders.mdx`, `pairing-and-sync.mdx`,
   `troubleshooting.mdx`), `README.md`.

## Contexte utile

- Le site est en anglais ; `CLAUDE.md` en français. Vérifier le site : `cd documentation && npm ci && NO_UPDATE_NOTIFIER=1 npm run build`
  puis `git checkout -- yarn.lock` (Node par nvm).
- Captures pour le site ou les notes : seulement `captureWindow` / `--capture` ou Roborazzi, jamais un outil de capture du système.
- L'essai réel de l'utilisateur se fait sur un dossier d'essai (`--data-dir /tmp/notes-essai-design --trial --sample-data`), jamais sur
  ses données, sauf s'il le choisit lui-même.

## Tâches

1. `CLAUDE.md` : sections « Écran principal (desktop) » (navigation par le menu, plus de puces ni d'onglets Notes / Listes), « Éditeur
   (desktop) » (onglets, barre d'outils du haut, enregistrement en quittant un onglet, raccourcis), et toute autre section qui décrit
   l'ancien cadre. `AGENTS.md` : carte du dépôt si des fichiers sont apparus.
2. Site : pages de l'app Linux qui décrivent l'interface ; build du site sans lien cassé.
3. Faire de `design/app-linux/` l'historique du chantier (spec, sous-étapes, maquette) : rien à déplacer, liens vérifiés.
4. Préparer l'essai : `./gradlew :desktop:launcher`, la commande de lancement sur un dossier d'essai, et une **liste numérotée de
   vérifications** (action à faire, résultat attendu) qui couvre : menu (chaque ligne, compteurs, repli, « + », menu contextuel, Rappels
   qui apparaît), colonne (grille, liste, tri, recherche, sélection multiple, corbeille vidée), onglets (ouvrir trois notes, changer,
   fermer, Ctrl+W, Ctrl+Tab, une note ouverte une seule fois, enregistrement en changeant d'onglet), barre d'outils (chaque bouton),
   document (dates, étiquettes, couleur de la note), notes masquées (mot de passe, onglets fermés au reverrouillage), Paramètres et
   Appareils dans la zone de contenu, fenêtre étroite, thèmes clair et sombre, accents, quitter avec des onglets ouverts puis relancer
   (tout est enregistré). Avec le téléphone (Pixel 7 seulement) : une note modifiée sur le téléphone pendant qu'elle est ouverte dans un
   onglet inactif.
5. S'arrêter et rendre la liste dans le rapport (l'orchestrateur la donne à l'utilisateur et attend son retour).

## Hors périmètre

Corrections de défauts trouvés par l'essai (sous-étape ajoutée par l'orchestrateur).

## Conditions de succès

- `./gradlew ktfmtCheck :desktop:check` verts (avec `export JAVA_HOME=~/android-studio/jbr`) ; site construit sans lien cassé.
- Liste de vérifications prête, launcher construit.

## Actions de l'utilisateur

L'essai sur le vrai bureau avec la liste numérotée ; l'utilisateur dit ce qui va et ce qui ne va pas. Confirmer aussi les choix par défaut
de la spec (écrans secondaires dans la zone de contenu, fenêtre étroite) et les « Choix à vérifier » des sous-étapes.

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
