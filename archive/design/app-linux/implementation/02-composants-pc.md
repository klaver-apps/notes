# 02 Composants du PC

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 01. Statut : tableau de la spec.

## Objectif

Les composants `Ardoise*` dont la maquette a besoin existent sur le PC, construits sur les jetons de 01, montrés dans la galerie
(`ArdoiseGallery`) et couverts par des images Roborazzi en clair et en sombre. Aucun écran ne change encore.

## À lire avant de commencer

1. `CLAUDE.md` (« App Linux (desktop) », « Design commun sur le PC »), `AGENTS.md` (« Linux app UI »).
2. Ce fichier, `archive/design/app-linux/implementation.md`, `archive/design/app-linux/implementation/correspondance-jetons.md` (écrit par 01).
3. `archive/design/app-linux/maquette.html` (classes `.nav`, `.lblhead`, `.mini`, `.nav.dev`, `.seg`, `.btn.filled`, `.ibtn`, `.ibtn.on`,
   `.ibtn.fmt`, `.tab`, `.x`, `.edbar`, `.vsep`, `.chip`, `.chip.add`, `.tag`, `.pill`, `.cap`, `.search`, `.kbd`).
4. `desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/` (composants existants : `ArdoiseButtons.kt`, `ArdoiseBars.kt`,
   `ArdoiseControls.kt`, `ArdoiseLists.kt`, `ArdoiseFields.kt`, `ArdoiseGallery.kt`) et
   `desktop/src/test/kotlin/com/klaver/notes/desktop/ardoise/ArdoiseGalleryScreenshotTest.kt`.

## Contexte utile

- Réutiliser ou étendre un composant existant avant d'en créer un (bouton plein, bouton icône, champ de recherche, puce existent
  peut-être déjà sous un autre nom).
- Les composants de Commons (`../commons/commons/src/main/kotlin/com/klaver/commons/compose/components/ardoise/`) sont la référence quand
  ils existent ; ceux du PC en sont le portage (`checkArdoiseSources`).
- Onglet : **pas d'état « modifié »** (pas de disquette ni d'italique, décision de l'utilisateur) ; icône du type de note, titre coupé
  avec des points de suspension, bouton de fermeture, états actif / inactif / survol, largeur maximale de la maquette (240 px).
- Accessibilité : rôles et descriptions (`semantics`), focus visible (`ardoiseFocusRing` ou équivalent), cibles assez grandes.

## Tâches

1. Ligne de navigation : icône, texte, compteur à droite, état actif (fond `accentSoft`), survol ; variante « appareil » (petite icône,
   texte secondaire, état à droite).
2. En-tête de section du menu : texte en capitales (`.cap`) avec petits boutons (`.mini` : ajouter, replier).
3. Sélecteur segmenté à deux boutons icônes (grille / liste), état pressé.
4. Bouton plein avec icône (« Nouvelle note ») si l'existant ne le fait pas ; bouton icône « actif » (`.ibtn.on`) et bouton de mise en
   forme (`.ibtn.fmt`), séparateur vertical de barre d'outils.
5. Onglet et barre d'onglets (défilement ou repli quand ils dépassent : à choisir), bouton de fermeture.
6. Puce d'étiquette du document (`.chip`) et puce d'ajout en pointillés (`.chip.add`) ; pastille (`.pill`) et étiquette de carte (`.tag`)
   si elles manquent.
7. Les montrer dans `ArdoiseGallery`, refaire ses images (`./gradlew :desktop:recordRoborazziJvm --tests '*ArdoiseGalleryScreenshotTest*'`).

## Hors périmètre

Leur emploi dans les écrans (04 à 06) ; les textes (les composants reçoivent leurs textes en paramètre).

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`).
- Images `ArdoiseGallery_*` nouvelles en clair et en sombre, regardées une à une (rendu fidèle à la maquette).
- Aucune valeur de couleur, de dimension ou d'icône écrite en dur dans `desktop/`.

## Actions de l'utilisateur

Aucune.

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

Fait le 16/11/2026. Aucun écran ne change : les composants ne sont montrés que dans la galerie.

**Fichiers ajoutés** (`desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/`) :

- `ArdoiseNavigation.kt` : `ArdoiseNavRow` (icône, texte, compteur ; actif `accentSoft` / `onAccentSoft` en semibold, survol `hover`),
  `ArdoiseDeviceRow` (variante appareil : icône `iconXs`, texte secondaire, état `caption` à droite), `ArdoiseNavSectionHeader`
  (texte en capitales annoncé comme titre + emplacement `actions`), `ArdoiseMiniButton` (24 dp, sert aussi de bouton de fermeture
  d'onglet), et `TextStyle.withWeight` (interne).
- `ArdoiseToolbar.kt` : `ArdoiseToolbar` (`toolbarHeight`, trait en bas), `ArdoiseToolButton` (32 dp, forme `Round` = `.ibtn` ou
  `Format` = `.ibtn.fmt`, `selected = null/true/false` pour l'état actif `.ibtn.on`, icône `selectedIcon`, désactivé à 0,38),
  `ArdoiseToolbarSeparator` (`.vsep`), `ArdoiseIconSegmented` (`.seg`, deux boutons icônes grille / liste, `Role.RadioButton`),
  `ardoiseBottomLine` (interne).
- `ArdoiseTabs.kt` : `ArdoiseTab` (icône du type, titre coupé par des points de suspension, fermeture, actif / inactif / survol,
  `first`, `containerColor` pour la couleur de la note) et `ArdoiseTabBar` (barre `tabBarHeight`, fond `surfaceTabs`, trait en bas que
  l'onglet actif recouvre ; **défile** quand les onglets dépassent : molette, glissement, l'onglet actif vient se montrer).
- `ArdoiseTags.kt` : `ArdoiseLabelChip` (`.chip`), `ArdoiseAddChip` (`.chip.add`, pointillé tracé ici), `ArdoiseTag` (`.tag`),
  `ArdoisePill` (`.pill`).
- `ArdoiseButtons.kt` modifié : paramètre `compact` d'`ArdoiseButton` (marges `space4` au lieu de `space5`, pour « Nouvelle note » de
  la colonne ; sans effet sur les écrans existants, leurs images n'ont pas changé).
- `ArdoiseGallery.kt` : 4 sections ajoutées (`Navigation`, `Tabs`, `Toolbar`, `Tags`, titres suffixés « (PC) »).
- Tests : `ArdoiseDesktopComponentsTest.kt` (10 tests : clics, états annoncés, hauteurs = jetons, titre coupé à `tabMaxWidth`, onglet
  inactif au même emplacement, molette et onglet actif visible, segment, bouton désactivé, puces) ; `ArdoiseGalleryScreenshotTest`
  (4 sections, clair et sombre, + `hover` : 4 images de survol clair et sombre).
- Images : `ArdoiseGallery_{Navigation,Tabs,Toolbar,Tags}_{light,dark}.png` et `ArdoiseGallery_{Navigation,Tabs,Toolbar,Tags}_hover_{light,dark}.png`
  (16 images, regardées une à une). Les images existantes n'ont pas changé.

**Pour la suite (04 à 08)** : les composants ne prennent que des textes en paramètre. Exemple d'emploi : `ArdoiseTab(title, icon, selected,
onSelect, onClose, closeLabel, containerColor = couleur de la note, first = (index == 0))` dans `ArdoiseTabBar { … }` ; le texte de
`closeLabel` (« Fermer … ») n'existe pas encore dans les chaînes : 06 / 07 l'ajoutent (clé `desktop_*`). Les noms accessibles des boutons
(`label`) servent aussi d'infobulle. Rien d'Android ni de Commons n'a changé dans cette sous-étape.

**Échecs hors de cette sous-étape** (non corrigés, le 16/11/2026 pendant le travail de 03) : `:desktop:ktfmtCheckScripts` sur
`desktop/build.gradle.kts` (déjà mal formaté avant) ; `ktfmtCheck` sur `Main.kt`, `NoteEditor.kt` (fichiers de 03 en cours) et
`SyncSynchronisationTest.kt` ; 4 tests de `MainModelTest` / `MainModelSettingsTest` (`MainModel.kt` modifié par 03). Dans la dernière
exécution complète de `:desktop:test` (736 tests), aucun échec ne vient des fichiers de cette sous-étape.

**Vérifications** : `:desktop:test --tests '*ArdoiseDesktopComponentsTest*'` vert (10 tests) ; `recordRoborazziJvm` puis
`verifyRoborazziJvm --tests '*ArdoiseGalleryScreenshotTest*'` verts. Formatage : `ktfmtPrecommit --include-only=` sur mes seuls
fichiers (pas `ktfmtFormat` : il aurait reformaté les fichiers de la sous-étape 03 en cours).

## Questions pour l'utilisateur

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Barre d'onglets qui déborde : elle défile** (molette, glissement, l'onglet actif vient se montrer) au lieu de rétrécir les onglets
   comme le fait la maquette en CSS (`min-width: 0`). Raison : un titre garde sa largeur jusqu'à 240 dp, on lit plus de titres, et la
   fermeture reste atteignable. Où changer : `ArdoiseTabBar` / `ArdoiseTab` (`ArdoiseTabs.kt`).
2. **Cibles de souris, pas de 48 dp** : ligne du menu 36 dp, bouton icône de barre d'outils 32 dp, petit bouton et fermeture d'onglet
   24 dp, comme la maquette (`correspondance-jetons.md`). Les composants tactiles existants (`ArdoiseIconButton`, 48 dp) restent pour
   les autres écrans. Où changer : `ArdoiseMiniButton`, `ArdoiseToolButton`.
3. **Séparateur de barre d'outils** : marge de `space1` de chaque côté (la table 01 disait `space2`) parce que l'écart entre boutons est
   déjà de `space1` (4 dp au lieu de 2 de la maquette) ; la distance totale (17 dp) est celle de la maquette.
4. **Bouton « Nouvelle note »** : `ArdoiseButton` existant (40 dp, icône + texte) avec un nouveau paramètre `compact` (marges `space4`
   au lieu de `space5`), plutôt qu'un nouveau composant.
5. **`.chip` et `.pill` : composants nouveaux** (`ArdoiseLabelChip`, `ArdoisePill`) et non `ArdoiseInfoChip` : leur texte est en
   `subtext` medium / `caption`, pas `label`, et le fond de `.pill` est `hover`. Changer `ArdoiseInfoChip` aurait modifié des écrans
   actuels, ce que cette sous-étape s'interdit.
6. **Survol dessiné à la main** (`hoverable` + fond `hover`, sans onde Material) pour les lignes, onglets, boutons de barre et puces :
   un fond de survol net comme sur la maquette. Les nouveaux composants gardent l'anneau de focus (`ardoiseFocusRing`) et les rôles
   (`Role.Tab` pour l'onglet, `Role.Button` + `selected` pour la ligne de menu et les boutons à deux états, `Role.RadioButton` pour le
   sélecteur grille / liste).
7. **Pas faits, hors liste de tâches** : le champ de recherche de la maquette (`.search`, 38 dp, `ArdoiseSearchField` existe en 48 dp) et
   `.kbd` (indication de raccourci). À reprendre en 05 / 06 s'ils sont voulus ; je ne les ai pas ajoutés pour ne pas modifier un champ
   que d'autres écrans utilisent.
8. **Pointillé de « + Étiquette »** : trait de 1 dp, tirets de 3 dp, tracés dans `ArdoiseTags.kt` (pas de jeton : la table 01 le laissait à
   cette sous-étape).
9. **Le bord de l'onglet** est dessiné à la main (haut et côtés, sans bord bas) ; l'onglet actif, de 36 dp, recouvre le trait du bas de la
   barre (42 dp) ; l'inactif (35 dp) le laisse visible. Un onglet actif de la couleur de la note se fait avec `containerColor`.
10. **Rayon de l'onglet** : `radiusSm` (8 dp) au lieu de 10 dp de la maquette (écart accepté de la table 01).

