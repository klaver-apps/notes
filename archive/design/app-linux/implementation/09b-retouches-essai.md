# 09b Retouches après l'essai

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 09. Statut : `done` (tableau de la spec).
> Ajoutée par l'orchestrateur le 16/11/2026, après l'essai de l'utilisateur sur son bureau (le reste est validé).

## Objectif

Deux retouches demandées par l'utilisateur après l'essai du nouveau design de l'app PC :

1. **Encadrés de focus au clic.** Les encadrés (anneaux de focus) autour des éléments, ceux qu'on voit en naviguant avec Tab,
   s'affichent aussi dès qu'on **clique** sur un élément (bouton, ligne du menu, carte, onglet…). Ce n'est pas joli : ils ne doivent
   plus apparaître au clic de la souris.
2. **Enregistrements audio du document.** L'encadré d'un enregistrement (dans le document de l'éditeur, sous le texte) doit montrer,
   **avant qu'on clique dessus**, une **icône de forme d'onde** (waveform) et un **bouton lecture visible**.

## À lire avant de commencer

1. `CLAUDE.md` (règle « Design commun sur le PC » : jamais de valeur de token, d'icône, de chaîne ou de police recopiée dans `desktop/`),
   `docs/agent/desktop-regles.md`, `docs/agent/desktop-commandes.md` (captures autorisées : `captureWindow` / `--capture`, Roborazzi).
2. `docs/agent/desktop-pieces-jointes.md` (enregistrements, lecteur) et `docs/agent/desktop-editeur.md`.
3. Les « Notes du sous-agent » de 02 (composants), 06 (panneau de l'éditeur) et 09 (essai) dans ce dossier.
4. La maquette `archive/design/app-linux/maquette.html` pour l'enregistrement (classe `.rec` ou voisine), si elle en montre un.

## Tâches

1. **Focus au clic.** Trouver où les anneaux de focus sont dessinés (composants du design du PC dans `desktop/.../ardoise/`, ou
   indication de focus de Compose : `indication`, `focusable`, `onFocusChanged`, bordure de focus…). Comportement voulu, par défaut :
   **l'anneau ne s'affiche qu'après une navigation au clavier** (Tab, flèches), jamais après un clic de souris (principe du
   `:focus-visible` du web), pour garder l'accessibilité au clavier. Si ce n'est pas faisable proprement, retirer l'anneau au clic sur
   tous les éléments touchés et le noter dans « Choix à vérifier ». Le comportement doit être le même sur tous les éléments, pas au cas
   par cas.
2. **Enregistrement audio.** Avant le clic, l'encadré montre une icône de forme d'onde et un bouton lecture bien visible (plus la durée
   si elle y est déjà). Le clic sur le bouton lance la lecture comme aujourd'hui. Icônes : celles du design commun / Notes ; si l'icône de forme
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

- Mettre à jour : sa ligne du tableau de la spec (`archive/design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers (pas `android/translations.xlsx`, modifié par un outil de build) :
  message en français au format du dépôt (`feat: …`, `fix: …`, `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées
  par l'environnement ; un changement de Commons se committe à part dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

- **Focus.** Cause : `FocusRingNode` (`ardoise/ArdoiseTheme.kt`, derrière `Modifier.ardoiseFocusRing`, utilisé par tous les composants
  communs cliquables, cartes et barre de sélection) dessinait l'anneau dès que l'élément avait le focus, et un clic de souris donne le
  focus sur le bureau. Correction centrale, donc identique partout : l'anneau n'est dessiné que si l'élément a le focus **et** que
  `LocalInputModeManager.inputMode` est `Keyboard` (le bureau passe en `Touch` à un geste de souris et en `Keyboard` à une touche :
  principe de `:focus-visible`). Un clic après Tab cache de nouveau l'anneau.
- **Test d'abord.** `ArdoiseFocusRingTest` (3 tests, clé de sémantique `FocusRingShownKey` posée sur le noeud pour pouvoir le lire) : sur
  le code d'avant, les 3 échouaient (« après un clic sur row expected:<false> but was:<true> », idem après un clic suivant Tab) ; ils
  passent après. Une seule partie à la correction, rien à retirer une à une.
- **Images Roborazzi** refaites : les 5 qui montraient un anneau après un clic (`Attachments_add_menu_light`, `Attachments_record_light`,
  `Editor_attach_light`, `Editor_menu_dark`, `Settings_language_light`), vues pour `Editor_menu_dark` (l'anneau du bouton « ⋮ » a disparu,
  rien d'autre ne change).
- **Enregistrement.** `AudioRow` (`editor/EditorAttachments.kt`) : même encadré arrondi que le lecteur (fond encre à 8 %), icône de forme
  d'onde, date, durée en dessous, bouton lecture rond (anneau de 2 dp et triangle en accent, l'encre sur une note colorée), grisé si le
  fichier n'est pas là. Le clic sur la rangée entière, bouton compris, ouvre le lecteur qui joue aussitôt (comme avant). Icône : aucune
  forme d'onde dans le design commun, ajoutée dans Commons (`ardoise_ic_waveform`, cinq barres arrondies dessinées pour l'occasion, pas copiée de
  Material), commit `0cb40d680` sur `klaver`. Test `aRecordingShowsAWaveformAndAPlayButtonBeforeItIsClicked` ; images
  `Attachments_recording_light` et `_dark` (vues) ; galerie d'icônes refaite.
- Vérifications finales : `:desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts. Un passage a vu `MainScreenScreenshotTest > selectionLight` échouer une fois (sans rapport avec les retouches : elle passe seule et au passage suivant, image inchangée) : fragile à surveiller.
- Pas de changement pour Android (le composant est celui du PC).
- Vérifications pour l'utilisateur : 1. cliquer sur un bouton, une ligne du menu, une carte, un onglet : aucun anneau ne s'affiche.
  2. Appuyer sur Tab : un anneau apparaît sur l'élément suivant ; recliquer ailleurs le fait disparaître. 3. Ouvrir une note avec un
  enregistrement : l'encadré montre la forme d'onde à gauche, date et durée, et un bouton lecture rond à droite. 4. Cliquer sur le bouton :
  le lecteur s'ouvre et la lecture démarre.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Anneau gardé au clavier** (au lieu de le retirer partout) : il reste après Tab / flèches, pour l'accessibilité.
2. **Calque d'état « focus » du ripple** (voile à 10 %, `stateFocus`) : non touché ; un élément cliqué peut rester un peu plus sombre
   tant qu'il a le focus, comme au survol. À dire si cela gêne aussi. Les champs de texte gardent le bord accent de leur focus.
3. **Bouton lecture** : rond à anneau (accent), plutôt qu'un rond plein ; même action que le clic sur la rangée (pas un second arrêt Tab).
4. **Icône** : forme d'onde à cinq barres, dessinée pour le design commun (rien de tel dans Material Symbols local).
