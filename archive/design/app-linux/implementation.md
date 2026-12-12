# Nouveau design de l'app PC (menu à gauche, onglets d'éditeurs)

> Mise en œuvre de la maquette `archive/design/app-linux/maquette.html` (piste G, commit `a4416725`) dans l'app Linux (`:desktop`, Compose
> Desktop sur le design commun). `maquette.dc.html` est la même maquette au format du canevas Design de claude.ai, d'où elle vient.

## Suivi des sous-étapes

Découpage du 14/11/2026 (skill `diviser-taches`, validé par l'utilisateur). Orchestration : `/orchestrateur archive/design/app-linux/implementation.md`,
dans une nouvelle session ; un sous-agent à la fois (seul parallélisme sûr : 03 à côté de 01-02, fichiers disjoints). Statuts : `todo`,
`ongoing`, `done`, `canceled`.

| Sous-étape                                                          | Description                                                                                              | Statut | Commentaire | Modèle            |
| ------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------- | ------ | ----------- | ----------------- |
| [01 Jetons de la maquette](implementation/01-jetons-maquette.md)    | inventaire maquette → design commun, jetons et icônes manquants ajoutés dans Commons, table de correspondance  | `done` | 3 couleurs et 11 mesures ajoutées dans Commons (`574228a87`), table `correspondance-jetons.md` | `sonnet` / `high` |
| [02 Composants du PC](implementation/02-composants-pc.md)           | ligne de menu, sélecteur grille/liste, onglet, bouton plein à icône, barre d'outils, puces ; galerie     | `done` | 14 composants (menu, onglets, barre d'outils, puces) et 4 sections de galerie, 16 images ; tests verts | `sonnet` / `high` |
| [03 Onglets d'éditeurs](implementation/03-modele-onglets.md)        | plusieurs notes ouvertes : modèle hors composition, enregistrement, note tenue, synchro, verrous         | `done` | `MainModel.editors` (`EditorTabs`), `Screen.Editor` retiré ; 10 choix à vérifier | `fable` / `high`  |
| [04 Cadre et menu latéral](implementation/04-cadre-menu-lateral.md) | trois zones, menu à gauche, nouvelle navigation, écrans secondaires dans la zone de contenu              | `done` | `NavigationMenu`, cadre `FrameLayout` (menu replié, éditeur à la place de la colonne), `back()` sans onglets ; 12 choix à vérifier | `opus` / `high`   |
| [05 Colonne des notes](implementation/05-colonne-notes.md)          | en-tête, sections, cartes, grille et liste, carte ouverte, sélection multiple                            | `done` | `ColumnHeader` (en-tête fixe, bouton, recherche, grille / liste, tri), cartes réécrites (pastilles, miniatures, carte ouverte), `ArdoiseSearchBox` / `ArdoiseSectionCaption` ; 61 images ; 12 choix à vérifier | `sonnet` / `high` |
| [06 Panneau de l'éditeur](implementation/06-panneau-editeur.md)     | barre d'onglets, barre d'outils du haut, document (dates, titre, étiquettes), listes, pièces jointes     | `done` | `EditorPane` (barre d'onglets), barre d'outils du haut (barres du haut, du bas et « Aa » retirées, chaque fonction replacée), document centré (dates, titre, étiquettes) ; 34 images ; 15 choix à vérifier | `opus` / `high`   |
| [07 Boutons et raccourcis](implementation/07-boutons-raccourcis.md) | chaque bouton branché, raccourcis des onglets, ouvertures externes dans un onglet                        | `done` | menu (« + », repli, menu d'étiquette), Ctrl+W / Ctrl+Tab / clic du milieu, Échap ne ferme plus l'onglet, focus, ouvertures externes sans `back()` ; 63 images ; 10 choix à vérifier | `sonnet` / `high` |
| [08 Mise à jour en direct](implementation/08-mise-a-jour-direct.md) | compteurs, état des appareils, onglets, carte ouverte et dates qui suivent la base et la synchro         | `done` | suivi des étiquettes renommées / supprimées par le téléphone (écran et réglage), dates qui se relisent (`rememberNow`), état court des appareils (`deviceShortStatus`) ; 15 tests ; 6 choix à vérifier | `sonnet` / `high` |
| [09 Documentation et essai](implementation/09-documentation-essai.md) | CLAUDE.md, site, captures, liste de vérifications sur le vrai bureau (action de l'utilisateur)         | `done` | `CLAUDE.md`, `AGENTS.md` et site à jour ; essai du bureau validé, 2 retouches (focus, audio) à part (09b) | `sonnet` / `high` |
| [09b Retouches après l'essai](implementation/09b-retouches-essai.md) | anneaux de focus seulement au clavier, enregistrements audio avec forme d'onde et bouton lecture | `done` | anneau de focus seulement après Tab (`LocalInputModeManager`, `ArdoiseFocusRingTest`), enregistrement avec forme d'onde (`ardoise_ic_waveform` dans Commons) et bouton lecture ; 4 choix à vérifier | `sonnet` / `high` |
| [10 Revue finale](implementation/10-revue-finale.md)                | revue complète sans contexte, rapport                                                                    | `done` | [rapport](implementation/10-rapport-revue.md) : tout vert (850 tests, 113 images inchangées, site) ; aucun bloquant, 2 à corriger (`translations.xlsx` à committer, course de `Thumbnails`), 7 remarques | `opus` / `high`   |
| [11 Corrections de la revue](implementation/11-corrections-revue.md) | translations.xlsx, Ctrl+W en fenêtre étroite, anneau audio, onglet fermé à la corbeille, titre à 30 sp | `done` | Ctrl+W sans effet quand l'éditeur est caché, anneau de focus de la rangée audio, onglet fermé à la corbeille faite par l'utilisateur, titre à 30 sp (`DocumentTitle` dans Commons `362f3acad`) ; 858 tests, 34 images ; 5 choix à vérifier | `sonnet` / `high` |

## Bilan final (17/11/2026)

Chantier clos : sous-étapes 01 à 11 faites (09b et 11 ajoutées après l'essai et la revue), essai validé par l'utilisateur sur son
bureau, revue sans anomalie bloquante (`implementation/10-rapport-revue.md`), corrections décidées avec lui faites en 11. Documents
archivés ici (`archive/design/app-linux/`) le 17/11/2026 ; la documentation vivante est dans `docs/agent/` et le site.

- **Non essayé en vrai** : la synchro avec le Pixel 7 sur le nouveau cadre (points 25 à 28 de l'essai), couverte par les tests.
- **Laissé de côté, décision de l'utilisateur** : miniature gardée après `forget` dans `main/Thumbnails.kt` (défaut ancien, vu à la
  lecture, sans test) ; fragilité de `MainScreenScreenshotTest > selectionLight` ; barre d'outils de l'éditeur qui défile dans un
  panneau étroit.

## Objectif

Rendre l'app PC moins « Android » : un **menu de navigation à gauche** (Notes, Listes, Rappels, étiquettes, Archives, Corbeille, Notes
masquées, Paramètres, état du téléphone), une **colonne de cartes** au centre (grille ou liste, un seul bouton de création dans
l'en-tête) et un **éditeur à droite avec des onglets** (plusieurs notes ouvertes à la fois). Les données, la synchro et les règles des
notes ne changent pas : c'est le cadre et la façon d'ouvrir les notes qui changent.

## Décisions de l'utilisateur (14/11/2026)

- **Enregistrement** : 1 s après le dernier changement (comme aujourd'hui), par Ctrl+S, **et en quittant un onglet** (autre onglet
  activé, onglet fermé, autre écran, fenêtre fermée). Puisque tout est enregistré en permanence, **aucun indicateur « non enregistré »**
  dans les onglets : la disquette et le titre en italique de la maquette (`.tab.dirty`) sont **retirés**. L'onglet montre l'icône du
  type de note (note ou liste).
- **Jetons** : les couleurs (et autres valeurs) de la maquette absentes du design commun sont **ajoutées dans Commons** (commit à part dans
  `../commons`, branche `klaver`), jamais recopiées dans `desktop/`.
- **Fond de l'éditeur** : le panneau de l'éditeur **garde la couleur de la note** (comme aujourd'hui et comme Android), contrairement à la
  maquette qui le montre neutre.
- **Découpage** : validé ; `sonnet` toujours en effort `high`.
- **Par défaut, à confirmer en fin de chantier** : Paramètres, Appareils et la gestion des étiquettes s'ouvrent à la place de la colonne et
  de l'éditeur, le menu de gauche restant visible ; le comportement en fenêtre étroite est choisi par la sous-étape 04.

## Correspondance maquette → app (vue d'ensemble)

| Zone de la maquette                         | Aujourd'hui dans l'app                                         | Sous-étapes |
| ------------------------------------------- | -------------------------------------------------------------- | ----------- |
| Menu à gauche (`.side`)                     | onglets Notes / Listes, puces d'étiquettes, menu ⋮ principal   | 04, 07, 08  |
| En-tête de la colonne (titre, bouton, recherche, grille/liste, tri) | grand titre repliable, barre de recherche, menu d'affichage | 05, 07 |
| Cartes (`.card`, sections Épinglées / Autres) | `NoteCard.kt`, `NoteSections.kt`                             | 05          |
| Onglets (`.tabs`)                           | aucun : un éditeur plein écran (`Screen.Editor`, pile)         | 03, 06, 07  |
| Barre d'outils du haut (`.edbar`)           | barre du bas de l'éditeur (« Aa », couleurs, « + », annuler…)  | 06, 07      |
| Document (`.doc` : dates, titre, étiquettes, texte) | dates dans le menu ⋮ de l'éditeur, titre, étiquettes, texte | 06, 08     |
| Appareil en bas du menu (`.nav.dev`)        | écran « Appareils » seulement                                  | 04, 07, 08  |

## Critères d'acceptation globaux

- Toutes les fonctions d'aujourd'hui restent atteignables (chaque entrée du menu ⋮ principal, de la barre du bas de l'éditeur et du
  panneau « Aa » a une place), au clavier comme à la souris.
- Aucune modification perdue avec plusieurs onglets ouverts, y compris quand la synchro écrit une note ouverte dans un onglet inactif,
  quand une note ouverte est supprimée ou masquée, et quand l'app est quittée (Ctrl+Q, fenêtre fermée, barre système).
- Règles du PC respectées (`CLAUDE.md`, « Règles et repères (desktop) », `AGENTS.md`) : jetons, icônes et textes du design commun et de Notes
  (`stringResource`), textes propres au PC dans `android/src/main/res/values*/strings.xml` (blocs « app PC », clés `desktop_*`), état dans
  un modèle testé sans interface, composables qui lisent ses `StateFlow`, aucun travail lourd sur le fil de l'interface.
- Vérifications vertes (avec `export JAVA_HOME=~/android-studio/jbr`) :
  `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` ; images Roborazzi refaites en clair et en sombre.
- Documentation à jour (`CLAUDE.md`, site `documentation/docs/linux-app/`), essai validé par l'utilisateur sur son bureau (09).

## Hors périmètre

- L'app Android (aucun changement, sauf les chaînes `desktop_*` ajoutées dans ses `strings.xml`, inutilisées sur le téléphone).
- Les données, le schéma, la synchro, les sauvegardes : aucun changement de format ni de protocole.
- Onglets gardés d'un lancement à l'autre, onglets réordonnés à la souris, plusieurs fenêtres.

## Liens

- Maquette : [maquette.html](maquette.html) (`?theme=light`, `?accent=ocean|lavande|corail|ambre`).
- Spec de l'app Linux et sous-étapes passées : `archive/app-linux-synchro.md`, `archive/app-linux-synchro/` (09 écran principal, 10
  éditeur, 11 listes, 12 pièces jointes, 13 notes masquées, 14 réglages, 27-28 éditeur et synchro, 08 Design commun en Compose).
