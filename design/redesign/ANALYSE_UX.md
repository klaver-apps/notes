# NotallyX — Analyse UX & proposition de redesign « dark-first »

> Document de travail · novembre 2026
> Maquette associée : [`maquette.html`](./maquette.html) (à ouvrir dans un navigateur ; un sélecteur permet de basculer Sombre / AMOLED / Clair).

---

## 0. Contexte, objectifs et méthode

**Objectif.** Rendre l'app plus jolie et plus intuitive, en mode sombre par défaut, tout en restant simple et fidèle à Material 3 : pas d'effets « IA » (dégradés néon, verre dépoli, glow), pas de rupture avec les conventions Android.

**Méthode.** L'analyse repose sur le **code actuel** (les captures Roborazzi et celles de la doc sont antérieures aux derniers changements, notamment les onglets Notes/Listes) :

- layouts : `activity_main.xml`, `fragment_notes.xml`, `recycler_base_note.xml`, `activity_edit.xml`, `recycler_list_item.xml`, `recycler_label.xml`, `fragment_settings.xml`, `drawer_header.xml` ;
- thème : `values/themes.xml`, `values/colors.xml`, `values-night/colors.xml` ;
- logique d'affichage : `MainActivity.kt`, `NotesOverviewFragment.kt`, `BaseNoteVH.kt`, `EditActivity.kt`, `MoreNoteBottomSheet.kt`, `ModelFolderObserver.kt`, `PreferenceBindingExtensions.kt`, `UiExtensions.kt`, `data/model/Color.kt`, `Preference.kt`.

**Périmètre.** Écran principal, cartes, navigation, éditeurs (note et liste), feuilles d'actions, libellés, rappels, paramètres, thème et accessibilité. Les widgets et les activités secondaires (audio, images) ne sont abordés qu'en marge.

---

## 1. Synthèse

### 1.1 Les 10 problèmes qui pèsent le plus

| # | Problème | Où |
|---|----------|----|
| P1 | **Les couleurs de notes sont des pastels clairs appliqués tels quels en mode sombre.** Une note « Corail » affiche une carte `#FAAFA9` sur un fond `#121318`, et l'éditeur entier (barres + barre d'état) devient rose vif. C'est le principal frein au « dark-first ». | `Color.kt`, `UiExtensions.extractColor()`, `EditActivity.setColor()` |
| P2 | Le thème est conçu en clair d'abord (`Theme.Material3.Light`, primaire `#7285D0` peu contrasté). Le sombre est une surcharge `values-night` et le thème par défaut est `FOLLOW_SYSTEM`. | `themes.xml`, `NotallyXPreferences.theme` |
| P3 | **Deux FAB empilés de même taille et même couleur** (« Faire une liste » au-dessus de « Prendre une note ») : aucune hiérarchie, ils masquent le contenu, et ils font doublon avec les nouveaux onglets Notes/Listes. | `activity_main.xml` |
| P4 | **Les cartes sont surchargées** : la date (« Créée le … ») s'intercale entre le titre et le contenu, les libellés sont de grandes puces contournées, le « + 2 » des listes utilise l'icône *ajouter*, le compteur d'images utilise l'icône *ajouter des images*. | `recycler_base_note.xml`, `BaseNoteVH.kt` |
| P5 | La recherche est une icône qui ouvre un autre fragment. Il existe une préférence « Toujours afficher la barre de recherche » pour compenser. | `MainActivity.onCreateOptionsMenu`, `fragment_notes.xml` |
| P6 | **Éditeur : actions éparpillées et ambiguës.** En haut des actions configurables (recherche, rappel, épingle…), en bas : `+`, `A`, annuler, rétablir, un **œil** (lecture/édition, sens peu clair) et `⋮`. Le menu « Plus » est une liste plate d'une douzaine d'actions. | `EditActivity.kt`, `MoreNoteBottomSheet.kt` |
| P7 | **Éditeur de liste bruyant** : poignée de glissement visible sur chaque ligne, corbeille sur chaque élément coché, éléments cochés affichés en entier. | `recycler_list_item.xml` |
| P8 | **Les paramètres booléens passent par une boîte de dialogue « Activé / Désactivé »** au lieu d'un interrupteur, dans une longue page plate d'environ 36 entrées. | `PreferenceBindingExtensions.setup(BooleanPreference)` |
| P9 | **Écran Libellés** : quatre contrôles par ligne (poignée, œil, crayon, corbeille). Il est facile de supprimer par erreur et on ne voit pas combien de notes portent chaque libellé. | `recycler_label.xml` |
| P10 | **Incohérences Material** : mélange d'apparences de texte M2 (`Headline6`, `Subtitle2`, `Body1`) et M3, feuilles du bas sans coins arrondis (`Corner.None`), tiroir à angles droits (`drawerLayoutCornerSize=0dp`), `contentDescription` en dur et non traduits (« Toolbar », « Background »). | `themes.xml`, layouts |

### 1.2 Les propositions en un coup d'œil

1. **Thème sombre par défaut**, palette neutre légèrement froide, primaire indigo conservé (`#B7C4FF`) ; option **AMOLED** (noir pur) sous forme d'interrupteur ; le thème clair reste disponible.
2. **Double palette de couleurs de notes** : chaque couleur a une variante sombre désaturée. Le choix se fait **au rendu**, donc aucune migration de données.
3. **Barre de recherche permanente** façon M3 (*Search bar*) qui intègre le menu et le basculement liste/grille. La préférence « toujours afficher » disparaît.
4. **Un seul FAB étendu, contextuel à l'onglet** : « Nouvelle note » sur l'onglet Notes, « Nouvelle liste » sur l'onglet Listes. Il se réduit au défilement.
5. **Cartes épurées** : titre puis contenu, puis libellés en petits *tags* tonaux (deux au maximum, ensuite « +N »), puis une ligne de métadonnées en icônes (rappel, pièces jointes). Les listes affichent une **progression « 3/8 »**.
6. **Éditeur recentré sur l'écriture** : en haut ← · épingler · rappel · ⋮ ; en bas une barre d'outils compacte (joindre, mise en forme, couleur, libellés | annuler, rétablir) et l'heure de modification. Le mode lecture devient un bouton explicite (« Lecture » / « Modifier »).
7. **Feuille « Plus d'options » structurée** : rangée de couleurs en tête, puis groupes Organiser / Partager / Supprimer, avec coins arrondis et poignée.
8. **Éditeur de liste allégé** : poignée et ✕ visibles seulement sur la ligne active, section repliable « 3 éléments cochés », barre de progression fine.
9. **Paramètres en catégories** (Apparence, Notes & listes, Sauvegardes, Sécurité, À propos) avec des **interrupteurs** pour les booléens et des **boutons segmentés** pour les petites énumérations.
10. **Tiroir modernisé** : sans en-tête, « Accueil » au lieu de « Notes » (ambigu avec les listes), coins arrondis, compteurs, section « Libellés » avec action « Modifier », Archives et Corbeille regroupées en bas.

### 1.3 Priorisation

| Proposition | Impact UX | Effort | Priorité |
|-------------|-----------|--------|----------|
| Couleurs de notes sombres (P1) | ★★★★★ | Faible (1 fonction centrale + table) | **P0** |
| Thème sombre par défaut + tokens (P2) | ★★★★ | Faible | **P0** |
| FAB unique contextuel (P3) | ★★★★ | Faible | **P0** |
| Cartes épurées (P4) | ★★★★ | Moyen | **P1** |
| Interrupteurs dans les paramètres (P8) | ★★★ | Faible | **P1** |
| Barre de recherche permanente (P5) | ★★★ | Moyen | **P1** |
| Éditeur : barres et feuille « Plus » (P6) | ★★★★ | Moyen | **P1** |
| Éditeur de liste allégé (P7) | ★★★ | Moyen | **P2** |
| Libellés (P9) | ★★ | Faible | **P2** |
| Paramètres en catégories | ★★★ | Moyen à élevé | **P2** |
| Cohérence Material et accessibilité (P10) | ★★ | Faible, au fil de l'eau | **continu** |

---

## 2. Principes directeurs

1. **Le contenu d'abord.** Le texte des notes est l'élément le plus contrasté de l'écran, le « chrome » (barres, puces, icônes) passe en `onSurfaceVariant`.
2. **Sombre par défaut, clair à égalité.** Les choix de couleurs se font d'abord en sombre puis sont vérifiés en clair. Rien ne doit rendre moins bien en clair qu'aujourd'hui.
3. **Material 3, sans fantaisie.** Uniquement des composants M3 standard (Search bar, Tabs, Extended FAB, Docked toolbar, Modal bottom sheet, Navigation drawer, Switch, Segmented button). Pas d'ombres portées dramatiques ni de dégradés : la profondeur passe par les **niveaux de surface tonals**.
4. **Une action, un endroit.** Une même action ne doit pas apparaître dans deux barres à la fois ni changer de place selon la configuration.
5. **Révéler progressivement.** Les contrôles d'édition fins (glisser, supprimer un élément, indentation) n'apparaissent que sur l'élément actif.
6. **Rien de destructif à un tap.** Les suppressions passent par un menu, un geste avec annulation (snackbar) ou une confirmation, jamais par une icône exposée en permanence.

---

## 3. Analyse détaillée

Chaque point suit le schéma **Constat → Pourquoi c'est gênant → Proposition → Mise en œuvre**.

### 3.1 Thème et palette

**Constat.**
- `AppTheme` hérite de `Theme.Material3.Light.NoActionBar`, et le sombre arrive via `values-night/colors.xml` et `values-night/themes.xml`. Le défaut est `Theme.FOLLOW_SYSTEM`.
- Primaire clair `#7285D0` : sur blanc (`#FAF8FF`), le contraste vaut environ 3,6:1, ce qui est **insuffisant pour du texte** (titres de section des paramètres, titre du tiroir).
- Sombre : `surface #121318`, avec des conteneurs bien étagés (`#1A1B21` → `#34343A`), une bonne base. Mais `secondaryContainer #424659` est utilisé pour la barre de recherche et paraît « violet-gris » terne.
- « Super sombre » est un **thème à part** dans l'énumération (Clair / Sombre / Super sombre / Système) alors que c'est une variante du sombre.

**Proposition.**
- Thème par défaut : **Sombre** pour les nouvelles installations, sans toucher aux réglages existants.
- Sélecteur de thème en **bouton segmenté** `Clair | Sombre | Système` plus un interrupteur **« Noir pur (AMOLED) »** actif seulement en sombre.
- Palette sombre resserrée et neutre (voir §4.1), primaire inchangé `#B7C4FF` pour garder l'identité.
- Primaire clair assombri à `#4E5C92` (contraste d'environ 6,4:1 sur `#FAF8FF`).

**Mise en œuvre.** `values/themes.xml` passe à `Theme.Material3.DayNight.NoActionBar`. On ajuste quelques valeurs de `values-night/colors.xml`. On ajoute la préférence `amoledBlack` (en migrant `SUPER_DARK` vers `DARK` + `amoledBlack=true`) et un overlay `ThemeOverlay.App.Amoled` appliqué dans `NotallyXApplication` à la place du traitement actuel de `SUPER_DARK`.

### 3.2 Couleurs des notes en mode sombre (P1, le point le plus important)

**Constat.** `Color.kt` définit 11 pastels clairs (`#FAAFA9`, `#FFCC80`, `#FFF8B9`…). `Context.extractColor()` (`UiExtensions.kt:1057`) les renvoie **sans tenir compte du thème**. Ensuite :
- `BaseNoteVH.setColor()` peint la carte avec ce pastel et passe le texte en sombre (`setControlsContrastColorForAllViews`) ;
- `EditActivity.setColor()` peint **toute la fenêtre**, la liste, la barre du bas, et bascule la barre d'état en icônes sombres (`setLightStatusAndNavBar`).

En sombre, on obtient des **rectangles lumineux** au milieu d'un écran noir, et un éditeur plein écran pastel : éblouissant de nuit, et contraire à l'intention même du mode sombre.

**Proposition.** Une **variante sombre** pour chaque couleur, de même teinte mais à faible luminance (ton HCT ≈ 25–30). Le texte reste `onSurface` (clair), comme pour une carte sans couleur.

| Couleur | Clair (actuel) | Sombre (proposé) |
|---------|----------------|------------------|
| CORAL | `#FAAFA9` | `#5C2B29` |
| ORANGE | `#FFCC80` | `#5E4419` |
| SAND | `#FFF8B9` | `#5A4F2C` |
| STORM | `#AFCCDC` | `#2A4152` |
| FOG | `#D3E4EC` | `#2E3C44` |
| SAGE | `#B4DED4` | `#244640` |
| MINT | `#E2F6D3` | `#33452A` |
| DUSK | `#D3BFDB` | `#41334D` |
| FLOWER | `#F8BBD0` | `#5A2A44` |
| BLOSSOM | `#F5E2DC` | `#4A3833` |
| CLAY | `#E9E3D3` | `#3F3A2F` |

Toutes ces teintes offrent un contraste supérieur à 6:1 avec `#E3E2E9` (environ 6,3:1 pour Sand, 7:1 pour Orange, davantage pour les autres), au-delà du seuil AA de 4,5:1. En AMOLED, on garde les mêmes valeurs : le noir pur autour suffit à faire ressortir les cartes.

**Couleurs personnalisées** (`dialog_color_picker.xml` permet un hex libre) : on calcule la variante au rendu, soit par `ColorUtils.blendARGB(color, colorSurface, 0.72f)`, soit mieux en ton HCT 30 via `com.google.android.material.color.utilities.Hct` (déjà embarqué par Material Components).

**Mise en œuvre (sans migration).** La couleur stockée reste le hex clair. On ajoute dans `Color.kt` une table `lightToDark: Map<String, String>`, et `extractColor()` devient :

```kotlin
@ColorInt
fun Context.extractColor(color: String): Int {
    if (color == BaseNote.COLOR_DEFAULT) return getColorFromAttr(R.attr.colorSurfaceContainerLow)
    val light = android.graphics.Color.parseColor(color)
    return if (isNightMode()) darkVariantOf(color, light) else light
}
```

Cela suffit à corriger cartes, éditeur, sélecteur de couleur et widgets en un seul endroit. À vérifier ensuite : `setLightStatusAndNavBar(colorInt.isLightColor())` se comportera correctement puisque la couleur sera sombre.

### 3.3 Typographie, formes, espacements

**Constat.**
- Mélange M2/M3 : `textAppearanceHeadline6` (titre éditeur), `Subtitle2` (en-têtes, « Ajouter un élément »), `Body1`, `Body2` (widget) cohabitent avec `BodyLarge` et `LabelSmall`.
- Titre de carte forcé via `fontFamily="sans-serif-medium"` au lieu d'une apparence de texte.
- Feuilles du bas : `ShapeAppearance.Material3.Corner.None`, donc pas de coins arrondis ni de poignée, ce qui leur donne l'air d'un panneau collé en bas.
- Tiroir : `drawerLayoutCornerSize="0dp"`.
- Marges : cartes à 4 dp + 4 dp de padding du `RecyclerView`, soit 8 dp aux bords et 8 dp entre cartes. C'est serré à côté des 16 dp de la barre d'outils.

**Proposition.**

| Rôle | Apparence M3 |
|------|--------------|
| Titre éditeur | `TitleLarge` (22 sp) |
| Corps éditeur | `BodyLarge` (16 sp, interligne 1,5) |
| Titre carte | `TitleMedium` (16 sp, 500) |
| Corps carte | `BodyMedium` (14 sp) |
| En-têtes de section (« Épinglées ») | `LabelLarge`, `onSurfaceVariant` |
| Tags et métadonnées | `LabelMedium` / `LabelSmall` |

Formes : cartes 16 dp, feuilles du bas 28 dp en haut, tiroir 16 dp à droite, puces et tags 8 dp, barre de recherche 28 dp (pilule).
Grille d'espacement : 4 dp de base, **16 dp de marge d'écran**, 8 dp entre les cartes.

### 3.4 Écran principal : barre supérieure et recherche (P5)

**Constat.** `MaterialToolbar` classique avec hamburger, titre (désormais masqué sur Notes) et icône loupe. La loupe navigue vers `SearchFragment`. Une préférence `alwaysShowSearchBar` affiche à la place un champ `RoundedTextInput` sur `secondaryContainer`. Résultat : deux comportements à maintenir et une recherche à deux taps.

**Proposition.** Une **Search bar M3 permanente** en haut de l'écran Notes, de 56 dp de haut, 28 dp de rayon et fond `surfaceContainerHigh`, qui contient :
- à gauche : le menu (ouvre le tiroir) ;
- au centre : le texte d'invite « Rechercher dans vos notes » ;
- à droite : le basculement **liste/grille** (aujourd'hui caché dans les paramètres) et, en option, le tri.

Au tap, elle s'étend en `SearchView` plein écran : on garde le `SearchFragment` existant et la transition M3 est fournie par `SearchBar`/`SearchView`.
Les autres écrans (Archives, Corbeille, un libellé) gardent une *Top app bar* classique avec une loupe, puisque la recherche y est secondaire.

**Bénéfice.** La recherche passe à un tap, le changement de vue devient visible, la préférence `alwaysShowSearchBar` peut être supprimée, et l'écran prend un aspect familier (Keep, Gmail, Files).

### 3.5 Onglets Notes / Listes

**Constat.** Le `TabLayout` récemment ajouté (fixe, plein largeur, `colorSurface`) fonctionne bien. Il manque un repère de volume, et la ligne de séparation sous les onglets se confond avec les cartes.

**Proposition.**
- Garder les onglets **Primary tabs** M3, avec un indicateur arrondi de 3 dp sous le libellé (`tabIndicatorFullWidth=false`).
- Ajouter un **compteur discret** (« Notes 24 », « Listes 8 ») en `onSurfaceVariant`.
- Pas de ligne de séparation : la barre de recherche et les onglets reposent sur `surface`, les cartes sur leur propre fond.
- Les onglets **pilotent le FAB** (voir §3.6) et l'état vide (voir §3.9).

### 3.6 Bouton d'action flottant (P3)

**Constat.** Deux `FloatingActionButton` de 56 dp empilés (`MakeList` au-dessus de `TakeNote`), même style `FloatingActionButtonPrimary`. Ils occupent environ 150 dp de hauteur à droite en permanence et recouvrent la fin des cartes (le `RecyclerView` n'a pas de padding bas dédié).

**Proposition.** Un seul **Extended FAB** (`primaryContainer`) :
- onglet Notes : icône crayon et libellé **« Nouvelle note »** ;
- onglet Listes : icône case à cocher et libellé **« Nouvelle liste »** ;
- il se rétracte en FAB simple au défilement vers le bas (`shrink()` / `extend()`) ;
- un appui long ouvre un petit menu avec l'autre type, pour qui veut créer une liste depuis l'onglet Notes ;
- ajouter `paddingBottom` d'environ 88 dp et `clipToPadding=false` au `RecyclerView` pour que la dernière carte ne soit jamais masquée.

**Mise en œuvre.** Dans `activity_main.xml`, un seul `ExtendedFloatingActionButton`. Dans `NotesOverviewFragment`, on écoute `notesViewModel.selectedType` et on met à jour texte, icône et action. Ailleurs (Archives, Corbeille, Rappels, Paramètres), le FAB reste masqué comme aujourd'hui.

### 3.7 Cartes de notes (P4)

**Constat** (dans l'ordre vertical de `recycler_base_note.xml`) :
1. image en 4:3, avec une puce « nombre d'images » qui utilise l'icône `add_images` (on lit « ajouter ») ;
2. en cas d'erreur, un message de 2 lignes centré (« Impossible de charger l'image… ») dans la carte ;
3. titre, puis **date + puce de rappel** *entre le titre et le contenu* ;
4. pièces jointes en puces contournées ;
5. corps ou éléments de liste, avec **« + N » utilisant l'icône `add_16`** ;
6. libellés : `ChipGroup` de grandes puces contournées sur plusieurs lignes ;
7. carte sans couleur : contour 1 dp. Carte sélectionnée : contour 3 dp.

L'œil doit traverser les métadonnées pour atteindre le contenu, les libellés pèsent visuellement autant que le titre, et plusieurs icônes ont un sens trompeur.

**Proposition.**

```
┌──────────────────────────────┐
│ [image 16:9, coins 16 dp]     │  ← « 🖼 3 » en badge sombre semi-opaque
│ Titre (TitleMedium)           │
│ Contenu… (BodyMedium, n lignes)│
│ ☐ Élément                     │  ← listes : 4 éléments max
│ ☑ Élément coché (barré, 60 %) │
│ ▬▬▬▬▬▭▭▭  3/8                 │  ← listes : progression fine
│ [Perso] [Travail] +2          │  ← tags tonaux 8 dp, LabelSmall
│ 🔔 sam. 9:00 · 📎 2            │  ← métadonnées en icônes, onSurfaceVariant
└──────────────────────────────┘
```

- **Date masquée par défaut** sur les cartes (elle reste dans l'éditeur). Si l'utilisateur l'active, elle passe sur la ligne de métadonnées, en relatif (« il y a 2 j »).
- Le rappel devient une **icône et une heure** dans la ligne de métadonnées, et non plus une puce de 20 dp de haut (cible tactile trop petite).
- Image introuvable : un simple **pictogramme barré** dans un bloc de 48 dp, plus de phrase dans la carte.
- « + N » devient **« +N éléments »** sans icône d'ajout, ou bien est remplacé par la progression.
- Carte sans couleur : fond `surfaceContainerLow` **sans contour** en sombre (la différence de ton suffit), contour `outlineVariant` en clair.
- Sélection : contour de 2 dp `primary` **et** pastille ✓ en haut à droite. Ainsi la sélection ne dépend pas uniquement de la couleur.

**Mise en œuvre.** Réordonner les contraintes dans `recycler_base_note.xml` (Title → Note/LinearLayout → Labels → Meta). Ajouter un `LinearProgressIndicator` (4 dp, rayon 2 dp) pour les listes. Créer un style `LabelTag` (fond `secondaryContainer`, rayon 8 dp, hauteur 24 dp) utilisé par `ChipGroup.bindLabels()` à la place de `getOutlinedDrawable()`.

### 3.8 Sélection multiple

**Constat.** Une seconde `MaterialToolbar` (`ActionMode`) remplace la barre principale, sur fond `colorSurface` identique. Le changement de mode passe facilement inaperçu, et l'action principale n'est pas mise en avant.

**Proposition.**
- *Contextual top app bar* sur fond `surfaceContainerHigh`, avec ✕ et le **compteur « 3 »** en `TitleLarge` (convention M3 ; « 3 sélectionnées » est annoncé à TalkBack).
- Actions visibles : épingler, couleur, libellés, archiver. Dans `⋮` : dupliquer, partager, exporter, supprimer.
- Masquer le FAB pendant la sélection (déjà le cas) et assombrir légèrement les cartes non sélectionnées (alpha 0,6) pour faire ressortir la sélection.

### 3.9 États vides et chargement

**Constat.** Une icône de 96 dp teintée `primary` au centre (`notebook` ou `checkbox`), sans texte.

**Proposition.** Icône de 64 dp en `onSurfaceVariant` avec une phrase et une invite :
- Notes : « Aucune note pour l'instant » / « Touchez *Nouvelle note* pour commencer. »
- Listes : « Aucune liste » / « Courses, valise, tâches… »
- Corbeille : « La corbeille est vide » / « Les notes supprimées y restent jusqu'à ce que vous la vidiez. »
- Recherche : « Aucun résultat pour “xyz” ».

Les chaînes passent dans `strings.xml` et sont donc traduisibles.

### 3.10 Tiroir de navigation

**Constat.**
- En-tête = une `MaterialToolbar` contenant « NotallyX » en `colorPrimary`, ce qui est volumineux et ne sert à rien.
- Ordre actuel : Notes │ *Sans libellé*, *Libellés* (gestion), libellés… │ Corbeille, Archives │ Rappels, Paramètres.
- « Libellés » (écran de gestion) et « Sans libellé » sont **avant** la liste des libellés et présentés comme des destinations au même niveau. L'entrée de gestion se confond avec un filtre.
- Aucun compteur, angles droits.

De plus, l'entrée **« Notes »** est ambiguë depuis l'ajout des onglets Notes/Listes : elle mène à un écran qui contient aussi les listes, et porte le même nom que l'un des deux onglets.

**Proposition.**

```
● Accueil                                 (actif : secondaryContainer, pilule ; icône home)
  Rappels                             3
──────────────────────────────────────────
LIBELLÉS                         Modifier  (en-tête + action texte)
  Cuisine                            12
  Perso                               8
  Travail                            15
  Sans libellé                        4
──────────────────────────────────────────
  Archives
  Corbeille
──────────────────────────────────────────
  Paramètres
```

- **Pas d'en-tête** : on supprime `drawer_header.xml` (le nom de l'app n'apporte rien dans l'app elle-même) et on garde seulement la marge haute des insets système.
- **« Accueil » au lieu de « Notes »**, avec l'icône `home` déjà utilisée (`R.drawable.home`). Le nom est neutre vis-à-vis du type de contenu et ne double plus l'onglet « Notes ». Pas de compteur : chaque onglet affiche déjà le sien, et un total combiné ne correspondrait à aucun d'eux. Variantes écartées :
  - « Notes & listes » : trop long dans certaines langues (allemand notamment) ;
  - « Tout » : laisse croire que l'entrée inclut aussi Archives et Corbeille ;
  - « Notes » (comme Google Keep) : reste ambigu.

  Mise en œuvre : nouvelle chaîne `R.string.home` (« Accueil ») dans `MainActivity` (`add(0, R.id.Notes, 0, R.string.home)`). `R.string.notes` reste utilisé pour l'onglet. Il faut traduire la chaîne dans les 30+ langues.
- Coins à 16 dp, largeur maximale de 320 dp.
- L'action « Modifier » ouvre l'écran Libellés, qui sort ainsi de la liste des destinations.
- Les compteurs sont alignés à droite (`LabelLarge`, `onSurfaceVariant`).

### 3.11 Éditeur : structure générale (P6)

**Constat** (`activity_edit.xml` + `EditActivity.kt`) :
- **Haut** : ← et des actions configurables (`editNoteActivityTopActions`), par exemple recherche, rappel, épingle.
- **Corps** : images, titre (`Headline6`), date et puce de rappel, fichiers, libellés (alpha secondaire, ils ressemblent à du texte désactivé), **séparateur 1 dp**, corps du texte.
- **Bas** : `BottomAppBar` en trois zones : à gauche `+` (fichiers), au centre « haut de page », annuler, rétablir, « bas de page » (selon le défilement), à droite l'action configurable (par défaut l'**œil** lecture/édition) et `⋮`.
- Le **bouton de mise en forme `A`** n'est actif que pendant une sélection, et rien ne l'indique.
- Toute la fenêtre prend la couleur de la note (voir §3.2).

Les actions sont configurables en haut **et** en bas, donc leur position change d'un utilisateur à l'autre. L'œil se lit « afficher » alors qu'il signifie « passer en lecture seule ». Le séparateur coupe la note en deux.

**Proposition.**

```
←                               📌  🔔  ⋮      (top bar, couleur de la note)
Titre de la note                              (TitleLarge)
[Perso] [Travail] [+ ]                        (tags tonaux, cliquables)
Corps du texte…                                (BodyLarge, interligne 1,5)

──────────────────────────────────────────────
 ⊕  Aa  🎨  🏷        Modifié 14:32     ↶  ↷   (barre du bas)
```

- **Haut fixe** : retour, épingler, rappel, `⋮`. On conserve la personnalisation de ces emplacements si on veut, mais avec 2 emplacements au maximum.
- **Bas fixe** : joindre (`+` → feuille « Image, Fichier, Enregistrement audio »), **Aa** (mise en forme, toujours actif ; sans sélection, il applique le style au texte tapé ensuite), couleur, libellés, puis à droite annuler et rétablir. Au centre, **« Modifié à 14:32 »** en `LabelSmall`, qui remplace la ligne de date sous le titre.
- **Lecture seule** : proposée via `⋮` → « Mode lecture ». Quand elle est active, une **puce « Lecture · Modifier »** s'affiche sous la barre du haut. On supprime l'icône œil ambiguë.
- « Haut/Bas de page » : ils sortent de la barre et deviennent la **barre de défilement rapide** déjà présente (`FastScrollNestedScrollView`).
- Plus de séparateur entre en-tête et corps : un espace de 8 dp suffit.
- Libellés **cliquables**, ce qui ouvre le sélecteur, avec une puce « + » pour en ajouter.
- Clavier ouvert : la barre du bas remonte au-dessus du clavier (`WindowInsets.ime`). C'est **l'endroit où se trouvent déjà les outils de mise en forme**.

### 3.12 Éditeur de liste (P7)

**Constat** (`recycler_list_item.xml`, `ListItemVH.kt`) :
- poignée de glissement **affichée en permanence** sur chaque élément non coché ;
- corbeille sur chaque élément coché ;
- « Ajouter un élément » en `Subtitle2` couleur d'invite, qui ressemble à un texte désactivé ;
- éléments cochés affichés en entier sous la liste (`CheckedListView`), sans repli.

**Proposition.**
- Poignée et ✕ **visibles uniquement sur la ligne qui a le focus** (et pendant un glissement). En lecture, aucune poignée.
- **Barre de progression** fine sous le titre (« 3 sur 8 »).
- « ＋ Ajouter un élément » en `BodyLarge` `primary`, aligné sur les cases.
- Section **« ▸ 3 éléments cochés »** repliable, repliée par défaut, avec l'état mémorisé par note. Dans son menu : « Tout décocher » et « Supprimer les éléments cochés » (aujourd'hui dans `EditListAction`).
- Indentation : décalage de 32 dp plus un trait vertical `outlineVariant` de 1 dp pour les sous-éléments, ce qui rend la hiérarchie lisible.
- Case cochée : `primary` en sombre, texte barré et opacité 60 %.

### 3.13 Feuille « Plus d'options »

**Constat.** `MoreNoteBottomSheet` liste **toutes** les `EditAction` qui ne sont pas déjà en haut ou en bas : jusqu'à 13 lignes plates (Rechercher, Épingler, Rappels, Libellés, Couleur, Dupliquer, Exporter, Partager, Supprimer, Archiver, Convertir, Supprimer définitivement, Restaurer, Épingler dans la barre d'état). Le contenu change selon la configuration de l'utilisateur, il n'y a pas de groupes et les coins sont droits.

**Proposition.**

```
            ───                            (poignée)
 ● ● ● ● ● ● ● ● ● ● ● ●                   (rangée de couleurs, la note courante cerclée)
─────────────────────────────────────────
 🔍 Rechercher dans la note
 📖 Mode lecture
 ⇄  Convertir en liste
─────────────────────────────────────────
 ⧉  Dupliquer
 ↗  Partager
 ⤓  Exporter…
 📍 Épingler dans la barre d'état
─────────────────────────────────────────
 🗄  Archiver
 🗑  Supprimer                             (couleur error)
```

- Contenu **fixe** quelle que soit la configuration : une action déjà présente dans une barre reste aussi dans la feuille, ce qui facilite la mémorisation.
- Coins de 28 dp, fond `surfaceContainerLow`, poignée M3.
- Dans la Corbeille, le dernier groupe devient « Restaurer » et « Supprimer définitivement ».

### 3.14 Écran Libellés (P9)

**Constat.** Chaque ligne affiche poignée, nom, œil (masquer du tiroir), crayon et corbeille, avec un séparateur entre chaque ligne. Il y a beaucoup d'icônes identiques à l'écran, la corbeille est exposée et aucun compteur n'est affiché.

**Proposition.**
- Ligne M3 sur deux niveaux : icône libellé, **nom** et « 12 notes » en dessous, puis `⋮` (Renommer, Masquer du tiroir, Supprimer). Un tap sur la ligne ouvre le libellé, un appui long active la réorganisation.
- Libellé masqué : icône `visibility_off` et nom à 60 %.
- Création : FAB étendu **« Nouveau libellé »**.
- Suppression : confirmation qui rappelle le nombre de notes concernées (« Supprimer “Travail” ? 15 notes perdront ce libellé. »).

### 3.15 Rappels

**Constat.** Puces filtres « À venir / Passés / Tous » puis cartes contournées. C'est fonctionnel.

**Proposition.** Garder les puces mais en **bouton segmenté**, puisque la sélection est exclusive et obligatoire. Regrouper par **en-têtes temporels** (« Aujourd'hui », « Demain », « Cette semaine », « Plus tard »). Mettre l'heure du rappel en premier, en `TitleMedium`, et le titre de la note en dessous.

### 3.16 Paramètres (P8)

**Constat.**
- Une seule page d'environ 36 entrées sous 7 en-têtes (Apparence, Comportement, Densité du contenu, Sauvegarde, Sécurité, Paramètres, À propos).
- **Booléens** affichés « Activé / Désactivé » en sous-titre, avec ouverture d'une **boîte de dialogue à deux boutons radio** (`dialog_preference_boolean.xml`). C'est l'anti-pattern le plus visible de l'app.
- Les énumérations courtes (Vue : Liste/Grille, Thème) passent aussi par une boîte de dialogue.
- Les tailles de texte utilisent des `Slider` à graduations (une vingtaine de points) visuellement chargés.

**Proposition.**
1. **Page racine en catégories**, avec une icône dans un cercle tonal, un titre et un résumé :
   - Apparence (« Thème, couleurs, affichage ») ;
   - Notes & listes (« Tri, comportement, densité ») ;
   - Sauvegardes (« Auto-sauvegarde, import, export ») ;
   - Sécurité (« Verrouillage, chiffrement ») ;
   - Données (« Importer, exporter et réinitialiser les paramètres, effacer ») ;
   - À propos.
2. **`MaterialSwitch`** en fin de ligne pour tous les booléens : un tap sur la ligne bascule directement, sans boîte de dialogue. On garde la boîte de dialogue uniquement quand il faut une confirmation ou un avertissement (ex. activation du chiffrement biométrique).
3. **Bouton segmenté** en ligne pour les énumérations de 2 ou 3 valeurs (Thème, Vue, Mode d'ouverture des listes).
4. Tailles de texte : un slider **sans graduations** avec un **aperçu en direct** (« Aa Exemple de note ») au-dessus.
5. Actions destructrices (« Effacer les données », « Réinitialiser ») en `error`, regroupées en bas de « Données ».

**Mise en œuvre.** `PreferenceBinding.setup(BooleanPreference, …)` : ajouter un `MaterialSwitch` dans `preference.xml` (masqué par défaut) et brancher `root.setOnClickListener { switch.toggle() }`. La navigation en catégories peut se faire avec des fragments enfants ou, plus simplement dans un premier temps, avec des **sections repliables** dans le fragment existant.

### 3.17 Accessibilité

| Constat | Correction |
|---------|-----------|
| `contentDescription="Toolbar"`, `"Background"`, `"ToolbarCollapse"` en dur et en anglais | Chaînes traduites ou `importantForAccessibility="no"` pour le décor |
| `ReminderChip` : `chipMinTouchTargetSize=20dp` | 48 dp minimum, ou bien rappel non interactif sur la carte |
| Texte secondaire via `alpha_secondary` sur fond coloré : contraste variable | `onSurfaceVariant` (couleur, pas alpha) |
| Primaire clair `#7285D0` utilisé pour du texte | `#4E5C92` |
| Sélection de carte signalée uniquement par l'épaisseur du contour | Ajouter la pastille ✓ et annoncer « sélectionnée » (`stateDescription`) |
| Cases à cocher des listes dans les cartes : `TextView` + drawable | `contentDescription` « coché / non coché » |

### 3.18 Mouvements et micro-interactions

- **Container transform** (`MaterialContainerTransform`) de la carte vers l'éditeur, et du FAB vers l'éditeur. Material Components est déjà inclus et `MaterialFade` est déjà utilisé dans `MainActivity`.
- FAB : `shrink`/`extend` au défilement.
- Cocher un élément : léger fondu et déplacement vers la section cochée (250 ms, `emphasized`).
- Archiver ou supprimer : snackbar « Annuler » (déjà présente). On peut proposer un **glissement horizontal** sur les cartes en mode liste, désactivable.
- Respect de `Settings.Global.ANIMATOR_DURATION_SCALE` : aucune animation décorative obligatoire.

---

## 4. Design system proposé

### 4.1 Tokens — Sombre (défaut)

| Token | Valeur | Usage |
|-------|--------|-------|
| `surface` / `background` | `#111318` | Fond des écrans |
| `surfaceContainerLowest` | `#0C0E12` | Fond de la feuille sous scrim |
| `surfaceContainerLow` | `#191B21` | Cartes sans couleur, feuilles du bas |
| `surfaceContainer` | `#1D2026` | Tiroir, barre du bas |
| `surfaceContainerHigh` | `#272A31` | Barre de recherche, barre contextuelle |
| `surfaceContainerHighest` | `#32353C` | Champs, puces inactives |
| `onSurface` | `#E3E2E9` | Texte principal |
| `onSurfaceVariant` | `#C5C6D0` | Texte secondaire, icônes |
| `outline` | `#8F9099` | Contours actifs |
| `outlineVariant` | `#3A3C44` | Séparateurs |
| `primary` / `onPrimary` | `#B7C4FF` / `#1E2D61` | Accents, cases cochées |
| `primaryContainer` / `onPrimaryContainer` | `#364479` / `#DCE1FF` | FAB |
| `secondaryContainer` / `onSecondaryContainer` | `#3B4058` / `#DEE1F9` | Élément actif du tiroir, tags |
| `error` | `#FFB4AB` | Actions destructrices |

**AMOLED** (interrupteur) : `surface #000000`, `containerLow #0D0E11`, `container #131418`, `containerHigh #1B1D22`, `containerHighest #24262C`, `outlineVariant #2A2C32`. Le reste est identique.

**Clair** : les valeurs actuelles sont conservées, avec `primary #4E5C92` (au lieu de `#7285D0`) et des cartes sans couleur sur `surfaceContainerLow #F4F2FA` bordées de `outlineVariant`.

### 4.2 Couleurs de notes

Voir le tableau du §3.2. La sélection de couleur affiche toujours les **deux variantes** en compte : la pastille montre la variante du thème courant.

### 4.3 Typographie

Roboto (police système), échelle M3 uniquement. Interligne du corps de l'éditeur : 1,5. Aucun `fontFamily` en dur.

### 4.4 Formes et espacements

| Élément | Rayon |
|---------|-------|
| Cartes | 16 dp |
| Barre de recherche | 28 dp (pilule) |
| Feuilles du bas | 28 dp (haut) |
| Tiroir | 16 dp (bord droit) |
| Tags / puces | 8 dp |
| FAB étendu | 16 dp |
| Images dans les cartes | 12 dp (rognées dans la carte) |

Marge d'écran 16 dp, espacement entre cartes 8 dp, padding interne des cartes 16 dp (12 dp en mode compact).

### 4.5 Élévation

Aucune ombre sur les cartes : la profondeur vient du ton de surface. Ombre M3 de niveau 3 uniquement sur le FAB et les menus, et scrim à 32 % sous les feuilles et le tiroir.

---

## 5. Feuille de route d'implémentation

### Phase 1 — Dark-first rapide (≈ 1–2 jours)
1. `Color.kt` : table des variantes sombres. `UiExtensions.extractColor()` : sélection selon le thème et dérivation HCT pour les couleurs personnalisées.
2. `themes.xml` → `DayNight`. Ajustement de `values-night/colors.xml` (§4.1). Thème par défaut `DARK` pour les nouvelles installations.
3. `SUPER_DARK` → préférence `amoledBlack` avec migration de la valeur.
4. `activity_main.xml` : un seul `ExtendedFloatingActionButton`, lié à l'onglet. Padding bas du `RecyclerView`.
5. Tests Roborazzi : captures **en sombre** de l'accueil, de l'éditeur coloré et du tiroir. Mettre les références à jour, car les actuelles sont obsolètes.

### Phase 2 — Cartes et accueil (≈ 2–3 jours)
1. `recycler_base_note.xml` : nouvel ordre, tags `LabelTag`, ligne de métadonnées, progression des listes, badge d'images corrigé.
2. Date masquée par défaut sur les cartes (nouvelle préférence `showDateOnCards`, `false`).
3. Search bar M3 sur l'écran Notes. Suppression de `alwaysShowSearchBar` (avec migration silencieuse).
4. Barre contextuelle de sélection teintée, avec compteur.
5. États vides avec texte.

### Phase 3 — Éditeur (≈ 3–4 jours)
1. Nouvelle répartition haut/bas. Suppression de l'œil au profit de « Mode lecture » dans `⋮` et de la puce d'état.
2. `MoreNoteBottomSheet` : groupes fixes et rangée de couleurs. `ModalBottomSheet` en 28 dp avec poignée.
3. « Modifié à … » dans la barre du bas. Libellés cliquables. Suppression du séparateur.
4. Éditeur de liste : poignée et ✕ sur la ligne active, section cochés repliable, progression.

### Phase 4 — Navigation et paramètres (≈ 3–5 jours)
1. Tiroir : suppression de l'en-tête, « Notes » renommé « Accueil », compteurs, section Libellés + « Modifier », coins de 16 dp.
2. Écran Libellés : lignes à deux niveaux + `⋮`, FAB « Nouveau libellé ».
3. Paramètres : interrupteurs (gain immédiat), boutons segmentés, puis catégories.
4. Rappels : bouton segmenté et regroupement temporel.

### Phase 5 — Finitions continues
Typographie M3 partout, `contentDescription`, cibles tactiles, transitions *container transform*, documentation Docusaurus (captures sombres).

---

## 6. Garde-fous : ce qu'on ne change pas

- **Aucune migration de base de données** : les couleurs restent stockées en hex clair, et la variante sombre est calculée.
- Les fonctionnalités existantes restent toutes accessibles : rien n'est supprimé, certaines entrées sont seulement déplacées.
- Le thème clair et les couleurs dynamiques (Material You, `useDynamicColors`) restent disponibles. Avec les couleurs dynamiques, seules les surfaces et le primaire changent, et les couleurs de notes suivent la même règle clair/sombre.
- Les 30+ langues : toutes les nouvelles chaînes vont dans `strings.xml`. On évite les libellés longs dans les boutons segmentés (prévoir l'allemand).
- Pas de nouvelle dépendance : tout est disponible dans `com.google.android.material`.

---

## 7. Correspondance avec la maquette

| Écran de la maquette | Sections |
|----------------------|----------|
| 1 · Accueil — Notes (grille) | §3.4, §3.5, §3.6, §3.7 |
| 2 · Accueil — Listes | §3.5, §3.6, §3.7 (progression) |
| 3 · Sélection multiple | §3.8 |
| 4 · Tiroir | §3.10 |
| 5 · Éditeur de note (couleur sombre) | §3.2, §3.11 |
| 6 · Éditeur de liste | §3.12 |
| 7 · Feuille « Plus d'options » | §3.13 |
| 8 · Libellés | §3.14 |
| 9 · Paramètres — racine | §3.16 |
| 10 · Paramètres — Apparence | §3.1, §3.16 |
| Palette | §4.1, §4.2 |
