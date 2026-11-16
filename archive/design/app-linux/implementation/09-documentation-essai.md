# 09 Documentation et essai

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 08. Statut : tableau de la spec.

## Objectif

La documentation décrit le nouveau cadre, et l'utilisateur a de quoi l'essayer sur son vrai bureau : app compilée, liste numérotée de
vérifications.

## À lire avant de commencer

1. `CLAUDE.md` (en entier pour les sections du PC), `AGENTS.md` (carte du dépôt).
2. Ce fichier, `archive/design/app-linux/implementation.md`, notes et « Choix à vérifier » de 01 à 08.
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
3. Faire de `archive/design/app-linux/` l'historique du chantier (spec, sous-étapes, maquette) : rien à déplacer, liens vérifiés.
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

- Mettre à jour : sa ligne du tableau de la spec (`archive/design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Documentation (faite le 16/11/2026)

- **`CLAUDE.md`** : les sections « Écran principal » et « Éditeur » citées par ce fichier sont depuis `1bc9bc97` des pages de
  `docs/agent/`, déjà mises à jour par 03 à 08 (cadre, menu, onglets, barre d'outils, raccourcis, mise à jour en direct : relues,
  justes). Dans `CLAUDE.md` : deux lignes de la table « Où lire quoi » (« Cadre du PC : menu de gauche, colonne des notes, cartes,
  raccourcis, mise à jour en direct » ; « Éditeur de texte du PC (onglets, barre d'outils…) ») au lieu de « puces », et une ligne dans
  « Dépôt » qui dit que `archive/design/app-linux/` est l'historique du chantier.
- **`AGENTS.md`** : carte du dépôt (`main/` : `NavigationMenu`, `ColumnHeader` ; `editor/` : `EditorTabs`, `EditorPane`) ; la règle
  de la mise à jour en direct (rien rafraîchi à la main : un flux de la base ou `SyncService.state`) ajoutée à l'écran principal.
- **Site** (`documentation/docs/linux-app/`) : `using-the-app.mdx` réécrit pour la fenêtre (menu, colonne, éditeur), les onglets (nouvelle
  section), la fenêtre étroite, la barre d'outils et les raccourcis (Échap ne ferme plus l'éditeur ; Ctrl+W, Ctrl+Tab…, clic du milieu,
  menu d'une étiquette, repli, mise à jour en direct). `hidden-notes.mdx`, `reminders.mdx`, `backups.mdx`, `pairing-and-sync.mdx` :
  les chemins « ⋮ › Settings », « ⋮ › Hidden notes », la puce Rappels et « ⋮ › Reminder… » ne sont plus ceux de l'app. `installation`,
  `troubleshooting` et `README.md` : rien à changer. Aucune image ajoutée : le site n'en a aucune pour l'app Linux.
- **Vérifications** (`JAVA_HOME` d'Android Studio) : `npm ci && npm run build` dans `documentation/` : succès, aucun lien cassé
  (`yarn.lock` remis) ; `./gradlew :desktop:launcher ktfmtCheck :desktop:check --continue` : vert ; `captureWindow` (rendu de l'app,
  jeu d'essai, clair) regardée : menu, colonne, onglet, barre d'outils et document comme attendu ; liens relatifs de `archive/design/app-linux/`,
  `docs/agent/`, `CLAUDE.md` et `AGENTS.md` vérifiés par script (aucun cassé). `archive/design/app-linux/` n'a rien à déplacer.
- `android/translations.xlsx` (modifié par un outil de build) n'est pas commité.

### Préparation de l'essai

- Lanceur construit : `desktop/build/launcher/notes-desktop`. **Le port 47231 est déjà pris** par l'app installée de l'utilisateur
  (`/usr/bin/notes-desktop`, pid 204112 au moment de la préparation) : pour l'essai avec synchro, l'utilisateur doit d'abord la quitter
  (Ctrl+Q, ou « Quitter Notes » dans la barre système) ; sans cela l'essai ne se synchronise pas (autre port : seulement avec son accord).
- Le téléphone (Pixel 7, `$PIXEL7_SERIAL`) est piloté par adb (récepteur `SyncDebugReceiver`, sans toucher à l'écran) : appairage,
  renommage d'une étiquette, modification d'une note. Commandes dans le rapport intermédiaire.

### Résultat de l'essai sur le vrai bureau (16/11/2026)

- L'utilisateur a validé tout ce qui a été essayé, les choix par défaut de la spec (écrans secondaires dans la zone de contenu,
  fenêtre étroite) et les choix des sous-étapes de la liste (c) du rapport intermédiaire.
- **Deux retouches demandées**, pour une sous-étape à part (09b, autre sous-agent ; non faites ici) : 1. les anneaux de focus
  (« encadrés avec tab ») apparaissent dès qu'on clique sur un élément, ce qui n'est pas joli ; 2. sur les enregistrements audio du
  document : une icône de forme d'onde dans l'encadré avant le clic, et un bouton lecture visible.
- **Points 25 à 28** (synchro avec le Pixel 7) : non faits en vrai, couverts par les tests (`SyncSynchronisationTest`,
  `LiveUpdateModelTest`, `LiveUpdateScreenTest`, `EditorTabsTest`).

## Questions pour l'utilisateur

1. (Sans objet après l'essai.) L'app installée occupe le port 47231 : peut-on, pour l'essai avec le Pixel 7, soit la quitter pendant l'essai (le plus simple),
   soit lancer l'essai sur un autre port (`--sync-port 47300`, avec le câble : `adb reverse`, comme `sync-e2e.sh --usb`) ? Non bloquant :
   les points sans téléphone se font dans les deux cas.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Site sans captures** : les pages de l'app Linux n'ont aucune image, on n'en ajoute pas ; le texte décrit les zones. Une capture du
   rendu de l'app (`captureWindow`) pourrait être ajoutée dans `documentation/static/img/` si l'utilisateur le veut.
2. **Onglets non gardés d'un lancement à l'autre** : dit tel quel sur le site (hors périmètre de la spec).
3. **Page `using-the-app`** : « Tabs » en section propre, fenêtre étroite décrite en sous-section de « The main window » (1 280 × 680 à
   l'ouverture, menu replié sous environ 1 070 px).
4. **Validés par l'utilisateur** à l'essai : les choix par défaut de la spec, ceux de 03 à 08 vus dans la liste (c) (Échap, onglet
   fermé, focus d'une note neuve, boutons de style sans sélection, fond sans couleur, étiquette renommée, pas de limite d'onglets, onglets
   non gardés au lancement) et les 3 choix ci-dessus (site sans captures, onglets non gardés, page `using-the-app`) n'ont pas été
   contestés.
