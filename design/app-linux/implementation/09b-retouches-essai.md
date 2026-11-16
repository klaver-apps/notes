# 09b Retouches après l'essai

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 09. Statut : tableau de la spec.
> Ajoutée par l'orchestrateur le 16/11/2026, après l'essai de l'utilisateur sur son bureau (le reste est validé).

## Objectif

Deux retouches demandées par l'utilisateur après l'essai du nouveau design de l'app PC :

1. **Encadrés de focus au clic.** Les encadrés (anneaux de focus) autour des éléments, ceux qu'on voit en naviguant avec Tab,
   s'affichent aussi dès qu'on **clique** sur un élément (bouton, ligne du menu, carte, onglet…). Ce n'est pas joli : ils ne doivent
   plus apparaître au clic de la souris.
2. **Enregistrements audio du document.** L'encadré d'un enregistrement (dans le document de l'éditeur, sous le texte) doit montrer,
   **avant qu'on clique dessus**, une **icône de forme d'onde** (waveform) et un **bouton lecture visible**.

## À lire avant de commencer

1. `CLAUDE.md` (règle « Ardoise sur le PC » : jamais de valeur de token, d'icône, de chaîne ou de police recopiée dans `desktop/`),
   `docs/agent/desktop-regles.md`, `docs/agent/desktop-commandes.md` (captures autorisées : `captureWindow` / `--capture`, Roborazzi).
2. `docs/agent/desktop-pieces-jointes.md` (enregistrements, lecteur) et `docs/agent/desktop-editeur.md`.
3. Les « Notes du sous-agent » de 02 (composants), 06 (panneau de l'éditeur) et 09 (essai) dans ce dossier.
4. La maquette `design/app-linux/maquette.html` pour l'enregistrement (classe `.rec` ou voisine), si elle en montre un.

## Tâches

1. **Focus au clic.** Trouver où les anneaux de focus sont dessinés (composants Ardoise du PC dans `desktop/.../ardoise/`, ou
   indication de focus de Compose : `indication`, `focusable`, `onFocusChanged`, bordure de focus…). Comportement voulu, par défaut :
   **l'anneau ne s'affiche qu'après une navigation au clavier** (Tab, flèches), jamais après un clic de souris (principe du
   `:focus-visible` du web), pour garder l'accessibilité au clavier. Si ce n'est pas faisable proprement, retirer l'anneau au clic sur
   tous les éléments touchés et le noter dans « Choix à vérifier ». Le comportement doit être le même sur tous les éléments, pas au cas
   par cas.
2. **Enregistrement audio.** Avant le clic, l'encadré montre une icône de forme d'onde et un bouton lecture bien visible (plus la durée
   si elle y est déjà). Le clic sur le bouton lance la lecture comme aujourd'hui. Icônes : celles d'Ardoise / Notes ; si l'icône de forme
   d'onde manque, l'ajouter dans Commons (`../commons`, branche `klaver`, commit à part), comme la sous-étape 01 l'a fait pour les jetons,
   jamais recopiée dans `desktop/`. Si le composant touché est aussi celui d'Android, ne pas changer Android (hors périmètre).
3. Tests : un test par retouche (focus non montré après un clic, montré après Tab ; encadré d'enregistrement avec l'icône et le bouton
   lecture avant le clic), images Roborazzi refaites et regardées (clair et sombre).
4. Documentation : `docs/agent/` concernées et, si besoin, le site (`documentation/docs/linux-app/`).

## Hors périmètre

- L'app Android, les données, la synchro.
- Toute autre retouche du design : l'utilisateur a validé le reste.

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- Aucun anneau de focus après un clic de souris ; un anneau après Tab (ou retrait complet, noté dans les choix).
- L'encadré d'un enregistrement montre la forme d'onde et le bouton lecture avant tout clic (test et image Roborazzi).

## Actions de l'utilisateur

Aucune pendant la sous-étape. Il constatera les deux retouches lors de la revue finale (liste de vérifications courte dans les notes).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (`design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers (pas `android/translations.xlsx`, modifié par un outil de build) :
  message en français au format du dépôt (`feat: …`, `fix: …`, `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées
  par l'environnement ; un changement de Commons se committe à part dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape
