# 02 Squelettes shared et desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Le dépôt compile trois modules : `android/` (existant), `shared/` (Kotlin Multiplatform, cibles Android et JVM) et `desktop/` (app Compose
Desktop qui ouvre une fenêtre vide intitulée Notes). Les outils dont toutes les sous-étapes desktop ont besoin sont en place : tests
d'interface rendus hors écran, capture de la fenêtre de l'app seule, dossier de données isolé, mode sans fenêtre, formatage ktfmt.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : « Décisions prises », « Environnement de test », « Règles communes » (surtout les règles 2, 3 et 6)
3. Ce fichier
4. `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `../commons/gradle/libs.versions.toml` (catalogue
   `commonsLibs` : versions Kotlin, AGP, KSP), `android/build.gradle.kts`, `.scripts/pre-commit`

## Contexte utile

- Kotlin 2.4.20 et AGP 9.4.1 viennent de `commonsLibs` : choisir une version de Compose Multiplatform compatible. Avec AGP 9, la cible
  Android d'un module KMP passe par le plugin `com.android.kotlin.multiplatform.library` (à vérifier dans la documentation).
- JDK : le JBR d'Android Studio (`~/android-studio/jbr`, JDK 21).
- Bureau : KDE Plasma 6 sous Wayland. Compose Desktop peut tourner via XWayland : vérifier le rendu, la mise à l'échelle (HiDPI) et noter
  le résultat.
- Règle 3 de la spec : aucune capture système de l'écran. La capture de la fenêtre doit venir de l'app elle-même (rendu de son propre
  contenu en PNG) ou des tests Compose (rendu hors écran) ; outils système interdits pour ça (`spectacle`, `grim`, `import`…).
- Le hook `.scripts/pre-commit` lance `ktfmtPrecommit` avec des chemins relatifs au module Android (adapté par la 01).

## Tâches

1. Créer `shared/` (KMP, cibles Android et JVM, un test commun d'exemple) et `desktop/` (Compose Desktop, dépend de `:shared`). Le module
   Android dépend de `:shared`. Les versions passent par les catalogues.
2. **Dossier de données** : chemin par défaut selon XDG (`$XDG_DATA_HOME`), remplaçable par une variable d'environnement et une option de
   ligne de commande (noms au choix, documentés). Les tests utilisent toujours un dossier temporaire.
3. **Mode sans fenêtre** : une option de lancement qui démarre l'app sans fenêtre (la 05 et la 07 y brancheront la synchro, la 16 la barre
   système). Pour l'instant, elle démarre, écrit dans le journal et s'arrête proprement sur signal.
4. **Tests d'interface** : infrastructure de tests Compose Desktop avec image de référence rendue hors écran (Roborazzi pour Compose
   Desktop si compatible, sinon `captureToImage`), thème clair et sombre, un test d'exemple. Une tâche pour enregistrer et une pour
   vérifier, comme `recordRoborazziDebug` / `verifyRoborazziDebug`.
5. **Capture de la fenêtre de l'app** : un mécanisme utilisable par les agents (option de lancement, tâche Gradle ou outil de debug) qui
   produit un PNG du contenu de la fenêtre de l'app réellement lancée, et rien d'autre.
6. **ktfmt** sur `shared/` et `desktop/` (`ktfmtCheck`, `ktfmtFormat`), et le hook pre-commit pour les trois modules.
7. Ajouter dans `CLAUDE.md` une section « Desktop » : compiler, lancer, lancer sans fenêtre, tests, captures, dossier de données isolé.
8. Lancer l'app une fois sous Wayland, vérifier rendu et HiDPI par la capture de l'app, fermer la fenêtre.

## Hors périmètre

Modèles et fusion (04), base de données (06), réseau (05), Ardoise (08) : la fenêtre reste vide, le thème est celui par défaut.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- Android toujours vert : `./gradlew assembleDebug testDebugUnitTest verifyRoborazziDebug`.
- `ktfmtCheck` vert sur les trois modules ; tests de `:shared` (JVM et Android) et de `:desktop` verts ; vérification des images desktop
  verte.
- Lancement de l'app desktop : la fenêtre s'ouvre ; le mécanisme de capture produit un PNG de la fenêtre seule ; le mode sans fenêtre
  démarre et s'arrête proprement.
- `CLAUDE.md` décrit toutes ces commandes.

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
