# 08b Fusion des sous-étapes 05 et 08

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-11 (accord de l'utilisateur).
> Modèle : `opus` / `high`. Dépend de : 05, 08. Statut : tableau de la spec.

## Objectif

La 05 (transport et appairage) a été faite sur `main` et la 08 (Ardoise en Compose) en parallèle, dans le worktree
`~/projects/android-apps/Notes-08`, branche `sous-etape-08`. Fusionner la branche dans `main`, régler les conflits en gardant les
deux côtés, et rendre cohérent ce que la 05 a fait côté desktop avec Ardoise : l'écran « Appareils » et ses textes passent au thème, aux
composants et aux chaînes générées de la 08.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : sections « Règles communes à tous les sous-agents », « Environnement de test »
3. Ce fichier, puis en entier les « Notes du sous-agent » et « Choix à vérifier » de [05](05-transport-appairage.md) et
   [08](08-ardoise-compose.md) (la 08 y décrit comment un écran existant passe à Ardoise)

## Tâches

1. Dans `~/projects/android-apps/Notes` (branche `main`, arbre propre) : `git merge --no-ff sous-etape-08`. Régler chaque conflit
   en gardant les deux apports (dépendances, versions, `App.kt` / `Main.kt`, `CLAUDE.md`, `AGENTS.md`). Si les deux côtés ont choisi deux
   versions d'une même bibliothèque, prendre la plus récente et le noter. Le fichier de la 08 est à prendre tel que la branche l'a laissé.
   Pas de `rebase`, pas de `reset --hard`, pas de réécriture d'historique.
2. Côté desktop, passer l'écran « Appareils » de la 05 (et tout autre élément d'interface desktop qu'elle a ajouté) au thème Ardoise, aux
   composants de la 08 et aux chaînes générées ; supprimer le `Strings.kt` provisoire de la 05 si les chaînes générées le remplacent (ses
   textes vont là où la 08 range les chaînes du desktop, en français et en anglais au moins). Réenregistrer les images de référence desktop
   concernées et les regarder.
   Points signalés par la 08 : les chaînes de l'écran vont dans `android/src/main/res/values/strings.xml` (et traductions), source des
   chaînes générées ; Commons n'a pas d'icône « appareils » : l'ajouter dans `../commons` (commit à part, branche `klaver`, selon
   `AGENTS.md`), ou à défaut réutiliser une icône Ardoise existante et le noter dans « Choix à vérifier ».
3. Le comportement de la 05 ne change pas (transport, appairage, port, mDNS) : seulement l'apparence et l'origine des textes.
4. Si la 08 a laissé un outil installé ou une note pour le tableau, le reporter dans la spec.

## Hors périmètre

Toute nouvelle fonctionnalité (l'option `--gallery` évoquée par la 08 attendra) ; la base desktop (06) ; la synchro (07) ; Android, sauf conflit à régler.

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test :desktop:verifyRoborazziJvm
  --continue` vert.
- `git log --graph` montre le commit de fusion ; `git status` propre.
- L'écran « Appareils » desktop utilise Ardoise (images de référence regardées), et aucun texte en dur ne reste côté desktop.
- Lancement réel de l'app desktop (`:desktop:captureWindow`, données isolées) : pas d'erreur, capture de la fenêtre regardée.

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref) et la ligne 08 (`done`, commit de
  la branche, si l'orchestrateur ne l'a pas fait), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement. Ne jamais pousser. Ne pas supprimer le
  worktree ni la branche (l'orchestrateur s'en charge).
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
