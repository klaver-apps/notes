# Améliorations inspirées des Human Interface Guidelines d'Apple

> Branche `redesign/dark-first`, état au commit `d036223c` · 2 novembre 2026
> Références : [`maquette.html`](./maquette.html) (v1) · [`maquette-v2.html`](./maquette-v2.html) (nouvelle) · [`ECARTS_MAQUETTE.md`](./ECARTS_MAQUETTE.md) · [`ANALYSE_UX.md`](./ANALYSE_UX.md)
> Pages HIG analysées : [Toolbars](https://developer.apple.com/design/human-interface-guidelines/toolbars) · [Menus](https://developer.apple.com/design/human-interface-guidelines/menus) · [Pop-up buttons](https://developer.apple.com/design/human-interface-guidelines/pop-up-buttons) · [Pull-down buttons](https://developer.apple.com/design/human-interface-guidelines/pull-down-buttons) · [Settings](https://developer.apple.com/design/human-interface-guidelines/settings)

> **Mise à jour du 2 novembre 2026, après tes retours** : H13 (barre du haut fixe) est validé. Quatre décisions s'ajoutent : H18 (horodatage retiré de la barre), H19 (suppression du mode Lecture), H20 (curseur fin sans goutte, clignotement net) et H21 (rappels discrets).

Ce document confronte la maquette v1, l'app telle qu'elle est implémentée et les écarts déjà listés aux conseils d'Apple sur les barres d'outils, les menus, les boutons pop-up et pull-down, et les réglages. Il en tire une liste d'améliorations concrètes, que la maquette v2 illustre.

**Légende** (identique à `ECARTS_MAQUETTE.md`)
- **Impact** : ★ faible → ★★★ fort.
- **Effort** : S = moins d'une demi-journée, M = 1 à 2 jours, L = plus de 2 jours.
- **Avis** : ✅ à faire · 🤔 au choix · ❌ à laisser.

---

## 0. Comment on transpose Apple vers Android

On garde Material 3. On reprend les **principes** d'Apple, pas son apparence (pas de Liquid Glass, pas de majuscules à chaque mot, pas de bouton « Terminé » mis en avant : sur Android, le retour enregistre déjà la note).

| Notion Apple | Équivalent Material 3 dans Notes |
|---|---|
| Toolbar (haut) | `MaterialToolbar` / top app bar |
| Toolbar (bas, iOS) | barre du bas de l'éditeur |
| More menu (`…`) | `⋮` → feuille « Plus d'options » |
| Pull-down button (bouton qui ouvre une liste d'**actions**) | `PopupMenu` / `ListPopupWindow` ancré sur un bouton |
| Pop-up button (bouton qui affiche **le choix courant** et ouvre une liste de choix exclusifs) | menu déroulant ancré (*exposed dropdown*) avec la valeur à droite de la ligne |
| Menu « medium » (3 actions en tuiles en tête de menu) | rangée de 3 boutons tonaux en tête de feuille |
| Menu « small » (4 icônes sans libellé : gras, italique…) | rangée d'`IconButton` à bascule |
| Large title qui se réduit au défilement | `MaterialToolbar` dans un `CollapsingToolbarLayout` (*Medium/Large top app bar*) |
| Scroll edge effect | `liftOnScroll` : la barre ne se distingue du contenu que lorsqu'il défile dessous |

---

## 1. Synthèse

| # | Amélioration | Écran | Source HIG | Impact | Effort | Avis |
|---|---|---|---|---|---|---|
| H1 | Bouton « Affichage » : disposition **et tri** dans un menu ancré | Accueil | Settings · Pull-down | ★★★ | S | ✅ |
| H2 | Énumérations des Paramètres en **menus pop-up ancrés** au lieu de boîtes de dialogue | Paramètres | Pop-up | ★★★ | M | ✅ |
| H3 | **Réduire le nombre de réglages** d'environ 45 à environ 28 | Paramètres | Settings | ★★★ | M | ✅ |
| H4 | **Feuille « Plus »** raccourcie : 3 tuiles + 3 groupes, sans doublons | Éditeur | Menus · Toolbars | ★★★ | S | ✅ |
| H5 | **« Aa » toujours ouvrable** : actions grisées et explication sans sélection | Éditeur | Menus | ★★ | S | ✅ |
| H6 | Libellés de menu : **verbe d'abord, ellipse, bascule** cohérente | Partout | Menus | ★★ | S | ✅ |
| H7 | Barres de l'éditeur **sans fond propre**, séparation au défilement | Éditeur | Toolbars | ★★ | S | ✅ |
| H8 | Respecter les **réglages système** (12/24 h, langue, notifications) | Paramètres | Settings | ★★ | S | ✅ |
| H9 | Sauvegardes : sous-réglages **révélés** seulement si la sauvegarde auto est active | Paramètres | Settings | ★★ | S | ✅ |
| H10 | Paramètres en **5 catégories** (A1 retouché) sans recherche | Paramètres | Settings | ★★★ | M | ✅ |
| H11 | « Autres couleurs… » en **dernière pastille** de la rangée de couleurs | Éditeur | Pop-up (option Custom) | ★★ | S | ✅ |
| H12 | Section « éléments cochés » : **2 boutons visibles** au lieu d'un `⋯` | Éditeur de liste | Pull-down (≥ 3 éléments) | ★ | S | ✅ |
| H13 | Barre du haut de l'éditeur **fixe : ← · 📌 · ⋮** (fin de la personnalisation cachée) | Éditeur | Toolbars | ★★ | S | ✅ validé |
| H14 | **Grand titre** qui se réduit au défilement sur les écrans secondaires | Paramètres, Libellés, Rappels, Archives, Corbeille | Toolbars | ★ | S | 🤔 |
| H15 | « Joindre » (⊕) : **menu ancré** au lieu d'une feuille | Éditeur | Pull-down | ★ | S | 🤔 |
| H16 | Masquer la barre du bas au défilement **quand le clavier est fermé** | Éditeur | Toolbars | ★ | S | 🤔 |
| H17 | Confirmation qui **chiffre l'impact** pour toutes les actions irréversibles | Partout | Pull-down | ★★ | S | ✅ |
| H18 | **Horodatage retiré** de la barre du bas ; dates en tête de la feuille « Plus » | Éditeur | Toolbars (peu d'éléments) | ★★ | S | ✅ validé |
| H19 | **Suppression du mode Lecture** : note ouverte sans clavier, toucher le texte pour écrire | Éditeurs | Toolbars · Menus | ★★★ | M | ✅ validé |
| H20 | **Curseur fin et arrondi, sans goutte d'insertion**, clignotement net (inchangé) | Éditeurs | — | ★★ | S | ✅ validé |
| H21 | **Rappels discrets** : « Rappel… » dans la feuille « Plus », entrée du tiroir seulement s'il existe des rappels | Éditeur, tiroir | Settings (déduire plutôt que demander) | ★★ | S | ✅ validé |

Effet d'ensemble : moins d'écrans intermédiaires (H1, H2, H5, H15), moins de choses à lire (H3, H4, H10, H18), des actions toujours au même endroit (H4, H11, H13) et un éditeur sans mode à comprendre (H19).

---

## 2. Ce que la maquette fait déjà comme Apple le recommande

À conserver tel quel. C'est aussi une bonne grille pour juger les futurs écrans.

- **Pas de titre redondant dans l'éditeur.** Apple cite exactement ce cas : Notes ne titre pas la note ouverte, sa première ligne suffit. Notre top bar d'éditeur est vide. ✓
- **Pas de nom d'app comme titre** : l'accueil commence par la recherche, le tiroir n'a plus d'en-tête « Notes ». ✓
- **Retour et fermeture standards** (`←`, `✕`), sans texte « Retour ». ✓
- **Trois groupes au maximum par barre** : en bas de l'éditeur, joindre/mise en forme/couleur · annuler/rétablir (deux groupes depuis H18). ✓
- **Une seule action principale** : le FAB étendu, qui change selon l'onglet. ✓
- **Choix exclusifs visibles en bouton segmenté** quand il y en a 2 ou 3 (Notes/Listes, Thème, Rappels À venir/Passés/Tous). ✓
- **Interrupteurs** au lieu de boîtes Activé/Désactivé (Apple : utiliser un toggle pour 1 ou 2 choix plutôt qu'un menu). ✓
- **Suppression en rouge, en dernier, séparée** du reste de la feuille. ✓
- **Appui long sur un bouton = raccourci**, jamais seul chemin (Apple cite le bouton Onglets de Safari). C'est le cas du FAB (crée l'autre type) et d'annuler/rétablir (tout annuler). ✓
- **Options de tâche dans leur contexte** : masquer un libellé du tiroir se fait dans l'écran Libellés. ✓

---

## 3. Améliorations détaillées

### 3.1 Barres d'outils

#### H7 · Barres de l'éditeur sans fond propre — ✅
- **HIG** : « *Reduce the use of toolbar backgrounds and tinted controls… use the content layer to inform the color and appearance of the toolbar, and use a scroll edge effect when necessary to distinguish the toolbar area from the content area.* »
- **Actuel** : la barre du bas pose un voile (`--bar-overlay`) sur la couleur de la note. Sur une note colorée, on voit donc deux teintes proches, ce qui fait « bandeau ».
- **Proposition** : barres du haut et du bas **exactement** de la couleur de la note. Une ligne `outlineVariant` (ou une élévation tonale +1) apparaît seulement quand du contenu passe dessous (`liftOnScroll` en haut, et l'équivalent en bas via `canScrollVertically(1)`).
- **Gain** : la note paraît plus grande et plus calme, sans perdre la lisibilité au défilement.

#### H13 · Barre du haut de l'éditeur fixe — ✅ validé
- **HIG** : « *Make sure the meaning of each control is clear. Don't make people guess or experiment.* » La personnalisation des barres est recommandée sur iPad et Mac, pour des apps riches utilisées longtemps. Sur iPhone : « *Prioritize only the most important items* ».
- **Actuel** : les deux emplacements du haut se changent par **appui long**, ce que personne ne découvre. La préférence `editNoteActivityBottomAction` est toujours enregistrée par ce dialogue alors que la barre du bas ne l'affiche plus (`EditActivity.kt:499-516`). C'est un résidu.
- **Décision** : `← · 📌 · ⋮` fixes. Le rappel quitte la barre (voir H21). On supprime le dialogue d'appui long (`showActionSelectionDialog`) et les préférences `editNoteActivityTopActions` / `editNoteActivityBottomAction`, en nettoyant les clés à la migration des préférences et dans l'export/import des paramètres.
- **Conséquence** : épingler n'a plus besoin d'être aussi dans la feuille « Plus » (voir H4). Un emplacement libre en haut n'est pas un problème : la barre est plus calme.

#### H14 · Grand titre qui se réduit — 🤔
- **HIG (iOS)** : « *Use a large title to help people stay oriented as they navigate and scroll* ». Le titre se réduit au défilement et revient en haut de page. Titre court, moins de 15 caractères.
- **Actuel** : seul Paramètres a un grand titre (maquette), les autres écrans ont un titre standard.
- **Proposition** : *Medium top app bar* M3 qui se réduit, sur Paramètres et ses sous-pages, Libellés, Rappels, Archives et Corbeille. L'accueil garde sa barre de recherche.
- **Avis** : cohérence et orientation, sans plus. À faire avec H10.

#### H16 · Lire sans barre — 🤔
- **HIG** : « *Consider temporarily hiding toolbars for a distraction-free experience… offer ways to reliably restore hidden interface elements.* »
- **Proposition** : le mode Lecture disparaît (H19). **Quand le clavier est fermé**, la barre du bas se masque au défilement vers le bas et revient au défilement vers le haut ou au toucher. Clavier ouvert, elle reste toujours visible : les outils doivent rester sous le pouce.

### 3.2 Menus et feuille « Plus »

#### H4 · Feuille « Plus » raccourcie — ✅
- **HIG** :
  - « *Be mindful of menu length. People need more time and attention to read a long menu.* »
  - « *Prefer listing important or frequently used menu items first.* »
  - Menu iOS « medium » : « *Consider using the medium layout if your app has three important actions… Notes uses the medium layout to give people a quick way to perform the Scan, Lock, and Pin actions.* »
  - Toolbars : « *Try to include all actions in the toolbar if possible, and only add this menu if you really need it.* »
- **Actuel** : une rangée de couleurs puis **13 lignes en 4 groupes** (`MoreNoteBottomSheet.createActions`). Épingler, Rappel et Couleur y figurent alors qu'ils ont déjà leur bouton.
- **Proposition** :

```
            ───
   Modifiée il y a 2 min · Créée le 12 oct.   (dates de la note, voir H18)
 ┌──────────┐ ┌──────────┐ ┌──────────┐
 │    🔍    │ │    ↗     │ │    🔔    │     3 tuiles : actions fréquentes
 │Rechercher│ │ Partager…│ │ Rappel…  │     (« Modifier le rappel… » s'il existe)
 └──────────┘ └──────────┘ └──────────┘
 🏷  Libellés…
 ⇄  Convertir en liste
 ⧉  Dupliquer
 ─────────────────────────────────
 ⤓  Exporter…
 📍 Afficher dans la barre d'état         (bascule : « Retirer de la barre d'état »)
 ─────────────────────────────────
 🗄  Archiver
 🗑  Supprimer                             (rouge)
```

- **De 13 lignes + couleurs à 3 tuiles + 7 lignes.** Ce qui disparaît a déjà sa place ou n'existe plus : épingler en haut (H13), couleur en bas (H11), mode Lecture supprimé (H19). Le rappel, peu utilisé, devient une tuile (H21).
- Dans la Corbeille, le dernier groupe devient « Restaurer » et « Supprimer définitivement… ». Dans les Archives, « Désarchiver ».
- Le principe de l'écart volontaire « contenu identique quelle que soit la configuration » reste vrai : avec H13, la configuration n'existe plus, donc plus besoin de dupliquer.
- **Mise en œuvre** : `MoreNoteBottomSheet.createActions` (liste des groupes) + une rangée de 3 `MaterialButton` tonaux verticaux. Le test `MoreNoteBottomSheetTest` (s'il existe) et la capture Roborazzi sont à mettre à jour.

#### H5 · « Aa » toujours ouvrable — ✅ (remplace A7)
- **HIG** : « *Show people when a menu item is unavailable.* » et surtout « *If all of a menu's items are unavailable, the menu itself needs to remain available so people can open it and learn about the commands it contains.* »
- **Actuel** : « Aa » est grisé sans sélection, sans explication. A7 proposait des styles « en attente » (effort L, risque sur l'historique).
- **Proposition** (effort S) : « Aa » est **toujours actif**. Il ouvre le panneau de mise en forme :
  - une rangée compacte de 4 icônes à bascule **Gras · Italique · Barré · Code** (layout « small » d'Apple : actions sœurs, icônes sans libellé) ;
  - puis « Lien… » et « Effacer la mise en forme » (Apple recommande cette commande « *Plain* » qui retire tous les styles d'un coup ; elle existe déjà : `clear_formatting`) ;
  - **sans sélection**, tout est grisé et une ligne dit « Sélectionnez du texte pour le mettre en forme ». Option bonus : un bouton « Sélectionner le mot » qui sélectionne le mot sous le curseur et active le panneau.
- **Gain** : la fonction se découvre et s'explique d'elle-même, pour un coût minime.

#### H6 · Libellés de menu cohérents — ✅
- **HIG** : verbe ou groupe verbal ; pas d'article ; **ellipse (…) quand l'action demande une saisie ou un choix ensuite** ; une entrée à bascule dont le libellé décrit l'action (« Afficher la carte » / « Masquer la carte »), avec un verbe si l'état est ambigu ; même traitement d'icônes dans un groupe.
- **Constat dans `values-fr/strings.xml`** :

| Actuel | Problème | Proposé |
|---|---|---|
| Mode lecture / Modifier | état, pas une action | **supprimé** (H19) |
| Détacher (contraire d'Épingler) | verbe qui ne rappelle pas l'action d'origine | **Désépingler** |
| Épingler à la barre d'état / Désépingler de la barre d'état | se confond avec « Épingler » (la note) | **Afficher dans la barre d'état** / **Retirer de la barre d'état** |
| Restaurer (archives) | même mot que pour la corbeille | **Désarchiver** |
| Exporter | ouvre un choix de format | **Exporter…** |
| Partager | ouvre la feuille système | **Partager…** |
| Libellés / Rappels (dans un menu) | nom, pas une action | **Libellés…** / **Rappel…** en tuile (« Ajouter un rappel… » ou « Modifier le rappel… » pour l'accessibilité) |
| Supprimer définitivement | confirmation demandée | **Supprimer définitivement…** |
| Supprimer les éléments cochés | confirmation demandée | **Supprimer les éléments cochés…** |
| « Étiquettes » (FR) vs « Libellés » (maquette, analyse) | deux termes pour une même notion | un seul : **Libellés** partout, ou **Étiquettes** partout |
| Thème « Lumineux » | maquette et analyse disent « Clair » | **Clair** |

- **Règle à retenir pour les futures chaînes** : action = verbe à l'infinitif ; « … » si un autre écran ou dialogue suit ; jamais « Activer X / Désactiver X » dans un menu quand un interrupteur ou une coche peut afficher l'état.

#### H17 · Confirmations qui chiffrent l'impact — ✅
- **HIG** : « *Let people know when a menu item is destructive, and ask them to confirm their intent.* » Le dialogue de confirmation apparaît **ailleurs** que le menu, ce qui évite un double tap accidentel.
- **Actuel** : déjà vrai pour la suppression d'un libellé (« 15 notes perdront ce libellé »). Pas systématique ailleurs.
- **Proposition** : même modèle pour « Supprimer définitivement… » (« 3 notes et 5 pièces jointes seront supprimées »), « Vider la corbeille… », « Supprimer les éléments cochés… » (« 4 éléments »), « Effacer toutes les données… », « Réinitialiser les paramètres… ». Bouton de confirmation en rouge et nommé par l'action (« Supprimer », pas « OK »).
- « Supprimer » (vers la corbeille) et « Archiver » restent **sans** confirmation : ils sont réversibles et la snackbar « Annuler » suffit.

### 3.3 Boutons pop-up (choisir une valeur)

#### H2 · Énumérations en menus ancrés — ✅
- **HIG** :
  - « *Use a pop-up button to present a flat list of mutually exclusive options or states.* »
  - « *Give people a way to predict a pop-up button's options without opening it* » : un libellé qui décrit l'effet, et la valeur courante affichée.
  - « *Consider using a pop-up button when space is limited and you don't need to display all options all the time.* »
  - (iPadOS) préférer un pop-up à une navigation vers un écran de détail quand l'ensemble d'options est petit et bien défini.
- **Actuel** : toute énumération de plus de 3 valeurs ouvre une **boîte de dialogue à boutons radio** (tri, format de date, période de sauvegarde, vidage auto de la corbeille, écran de démarrage, tri des éléments cochés, mode d'ouverture des listes). Un tap pour ouvrir, un pour choisir, un pour valider ou fermer.
- **Proposition** : la ligne affiche **la valeur courante à droite** avec une petite flèche `▾`. Un tap ouvre un menu **ancré sur la ligne**, la valeur courante cochée ✓. Un tap sur une valeur applique et ferme : **2 taps, sans dialogue**, et le reste de l'écran reste visible.

```
Vider la corbeille                 Après 30 jours ▾
                              ┌──────────────────────┐
                              │   Jamais              │
                              │   Après 7 jours       │
                              │ ✓ Après 30 jours      │
                              │   Après 90 jours      │
                              └──────────────────────┘
```

- On garde le **bouton segmenté** pour 2 ou 3 valeurs toujours visibles (Thème, Liste/Grille), et le **dialogue** quand il faut une saisie ou un avertissement (mot de passe, chiffrement biométrique).
- **Mise en œuvre** : un seul endroit à changer, `PreferenceBindingExtensions.setup(EnumPreference…)`. Un `ListPopupWindow` ancré sur la ligne (ou `PopupMenu` avec `setGroupCheckable(…, true, true)`), plus un `TextView` de valeur et un chevron dans `preference.xml`. Les tests `SettingsFragmentTest` qui cliquent dans le dialogue sont à adapter.

#### H11 · « Autres couleurs… » dans la rangée de couleurs — ✅
- **HIG** : « *If necessary, include a Custom option in a pop-up button's menu* » pour éviter d'encombrer avec des choix occasionnels.
- **Actuel** : la rangée de 12 couleurs s'ouvre au-dessus de la barre du bas (écart volontaire), mais les couleurs personnalisées sont dans `⋮`. La couleur est donc à deux endroits.
- **Proposition** : la rangée commence par « Par défaut » et finit par une pastille **« + » (Autres couleurs…)** qui ouvre le sélecteur actuel. La feuille « Plus » n'a plus de couleur (H4). Appui long sur une pastille : « Utiliser par défaut pour les nouvelles notes » (`defaultNoteColor` existe déjà).

### 3.4 Boutons pull-down (lancer une action)

#### H1 · Bouton « Affichage » avec le tri — ✅ (revient sur A10)
- **HIG** :
  - Settings : « *When possible, prefer letting people modify task-specific options without going to your settings area… showing or hiding parts of the current view, reordering a collection of items, or filtering a list.* »
  - Pull-down : « *A Sort button could use a menu to let people select an attribute on which to sort.* »
- **Actuel** : le basculement liste/grille est une icône dans la barre de recherche, et **le tri est dans Paramètres** (`NotesSortPreference` : titre, création, modification, couleur ; ordre croissant/décroissant). Pour trier, il faut quitter l'écran et on ne voit le résultat qu'en revenant.
- **Pourquoi revenir sur A10** : A10 rejetait **une icône de tri en plus**. Ici on n'ajoute aucune icône : l'icône existante (qui montre la disposition courante) ouvre un menu ancré.

```
 ☰  Rechercher dans vos notes      ▦       ← l'icône montre la disposition
                        ┌────────────────────────────┐
                        │ [ ☰ Liste ] [ ▦ Grille ✓ ] │  rangée « small » à bascule
                        │ ───────────────────────── │
                        │ Trier par                   │
                        │ ✓ Date de modification      │
                        │   Date de création          │
                        │   Titre                     │
                        │   Couleur                   │
                        │ ───────────────────────── │
                        │ ✓ Plus récentes en premier  │  libellé qui suit le critère
                        │   Plus anciennes en premier │  (« A → Z » pour le titre)
                        └────────────────────────────┘
```

- L'en-tête de section rappelle le tri actif : « Autres · par date de modification ». On sait pourquoi les notes sont dans cet ordre.
- **Coût** : changer de disposition passe d'un tap à deux. C'est un réglage qu'on change rarement, et le menu reste sous le pouce.
- **Mise en œuvre** : remplacer le clic de l'icône par un `PopupMenu` (ou une petite `ListPopupWindow` pour la rangée Liste/Grille). Les préférences existent déjà (`notesView`, `notesSorting`). Retirer la ligne « Trier » de Paramètres.

#### H12 · « Éléments cochés » : boutons visibles — ✅
- **HIG** : « *Listing a minimum of three items can help the interaction feel worthwhile. If you need to list only one or two items, consider using alternative components… such as buttons.* »
- **Actuel** : l'en-tête « 3 éléments cochés » porte un `⋯` qui ouvre 2 actions (Décocher tout, Supprimer les cochés).
- **Proposition** : quand la section est dépliée, deux boutons texte sous l'en-tête : **« Tout décocher »** et **« Supprimer… »** (en rouge, avec confirmation H17). Le `⋯` disparaît.

#### H15 · « Joindre » en menu ancré — 🤔
- **HIG** : « *An Add button could present a menu that lets people specify the item they want to add.* »
- **Actuel** : ⊕ ouvre une feuille du bas (Ajouter des images, Joindre un fichier, Enregistrer un audio).
- **Proposition** : menu ancré au-dessus de ⊕ avec les mêmes entrées (+ « Prendre une photo » si l'app le gère). Il s'ouvre plus vite, et le texte reste visible.
- **Avis** : 🤔. Le gain est faible et la feuille fonctionne. À faire seulement si on retouche `AddBottomSheet`.

### 3.5 Paramètres

#### H3 · Moins de réglages — ✅
- **HIG** : « *Minimize the number of settings you offer… too many settings can make the experience feel less approachable, while also making it hard to find a particular setting.* » et « *Aim to provide default settings that give the best experience to the largest number of people.* »
- **Actuel** : environ 45 lignes (`fragment_settings.xml`).
- **Proposition** :

| Réglages actuels | Devient | Lignes |
|---|---|---|
| Format de date (aperçu), Format d'heure (aperçu), Date sur les cartes | **Date sur les cartes** : Aucune · Relative · Complète (pop-up) | 3 → 1 |
| Format de date (éditeur), Format d'heure (éditeur) | **supprimés** : plus d'horodatage dans la barre (H18) ; les dates de la feuille « Plus » et la puce de rappel suivent la langue et le réglage 12/24 h du système (H8) | 2 → 0 |
| Ouverture des listes (Lecture / Modification / Dernière utilisation) | **supprimé** : plus de mode Lecture (H19) | 1 → 0 |
| Max. lignes de titre, Max. lignes de texte, Max. éléments de liste, Libellés masqués sur les cartes, Images masquées sur les cartes | **Densité des cartes** : Compacte · Normale · Détaillée · Personnalisée… (pop-up). « Personnalisée… » ouvre une feuille avec les 3 curseurs et 2 interrupteurs | 5 → 1 |
| Max. libellés dans le tiroir | déplacé dans l'écran **Libellés** (option de contexte) | 1 → 0 |
| Trier les notes | déplacé dans le menu **Affichage** (H1) | 1 → 0 |
| Vue (liste/grille) | déplacé dans le menu **Affichage** (H1) | 1 → 0 |
| Taille du texte (éditeur), Taille du texte (aperçu) | **Taille du texte** : un curseur avec aperçu en direct ; l'aperçu des cartes suit à −2 sp (option « Réglages séparés » dans la feuille si besoin) | 2 → 1 |
| Sauvegarde périodique, Période, Nombre max., Dernière exécution | 1 interrupteur et ses sous-réglages **révélés** (H9) | 4 → 1 visible |
| Envoyer un avis, Noter, Faire un don, Documentation, Code source, Journaux, Plantages | **À propos** : 3 liens + « Aide et diagnostic » (journaux, plantages, avis) | 7 → 4 |

- **Résultat** : environ 27 lignes visibles, réparties en 5 catégories de 2 à 6 lignes. A6 (recherche dans les paramètres) devient inutile.
- **Migration** : sans risque. Les anciennes clés se lisent une fois pour en déduire la nouvelle valeur (par exemple `maxLines=8, maxItems=4, maxTitle=1` → « Normale », toute autre combinaison → « Personnalisée »). On ne supprime pas les clés tant que l'export/import de paramètres les utilise.

#### H8 · Respecter les réglages du système — ✅
- **HIG** : « *Respect people's systemwide settings and avoid including redundant versions of them in your custom settings area.* » et « *Avoid using settings to ask for setup information you can get in other ways.* »
- **Constat** :
  - **Format 12/24 h** (`TimeFormat`) : doublon du réglage Android. On utilise `DateFormat.is24HourFormat(context)`.
  - **Langue de l'app** : sur Android 13+, la langue par app se règle dans le système. On met une ligne « Langue » qui ouvre `Settings.ACTION_APP_LOCALE_SETTINGS` (icône `open_in_new`), plutôt qu'un sélecteur maison.
  - **Notifications des rappels** : une ligne « Notifications » qui ouvre les réglages de notification de l'app, et un bandeau dans Rappels si la permission est refusée.
  - **Thème** : le système sait si le mode sombre est actif. Le choix « dark-first » (Sombre par défaut) est un parti pris produit assumé : on le garde, mais « Système » doit rester à égalité dans le bouton segmenté.
- **HIG** : « *If it makes sense to add your app's settings to the system-provided Settings app, consider providing a button that opens it directly from your interface.* » C'est exactement le rôle de ces lignes `open_in_new`.

#### H9 · Révélation progressive dans Sauvegardes — ✅
- **HIG** : réglages généraux et rarement modifiés, faciles à trouver.
- **Proposition** : la page Sauvegardes commence par l'action la plus utile, **« Sauvegarder maintenant »**, et l'état (« Dernière sauvegarde : hier, 22:00 »). Puis l'interrupteur **« Sauvegarde automatique »**. Ses réglages (fréquence, nombre à conserver, à chaque enregistrement) n'apparaissent **que s'il est activé**. Le dossier et le mot de passe suivent, puis « Restaurer une sauvegarde… » et « Importer d'une autre app… ».

#### H10 · Cinq catégories, sans recherche — ✅ (A1 retouché)
- **HIG** : réglages « *general, infrequently changed* » dans l'écran Paramètres, le reste dans son contexte. Peu de réglages, donc peu de catégories.
- **Proposition** :

| Catégorie | Résumé | Contenu |
|---|---|---|
| Apparence | Thème, texte, cartes | Thème · Noir pur · Couleurs dynamiques · Taille du texte · Densité des cartes · Date sur les cartes |
| Notes & listes | Listes, corbeille, enregistrement | Écran au démarrage · Éléments cochés · Vider la corbeille · Enregistrement auto |
| Sauvegardes | Automatique, restauration | voir H9 |
| Confidentialité | Verrouillage, captures | Verrouillage biométrique · Bloquer les captures d'écran |
| À propos | Aide, code source | Documentation · Code source · Aide et diagnostic · Avancé › |

- **« Avancé »** (en bas d'À propos, ou dernière ligne de la racine en texte secondaire) regroupe ce que presque personne ne touche : données dans un dossier public, exporter/importer/réinitialiser les paramètres, effacer toutes les données (en rouge). C'est l'ancienne catégorie « Données », sortie du premier niveau.
- Une ligne en bas de la racine : « Langue et notifications › Réglages Android » (H8).
- **Pas de recherche** : avec environ 27 lignes, les résumés de catégories suffisent (A6 ❌).

### 3.6 Décisions après retours (H18 à H21)

#### H18 · Horodatage retiré de la barre — ✅ validé
- **Constat** : « Modifié il y a 2 min » occupe le centre de la barre du bas en permanence. Il ne prend pas de hauteur (la barre a une hauteur fixe), mais c'est du texte affiché pour une information rarement utile, alors que l'enregistrement est automatique.
- **HIG** : « *Choose items deliberately to avoid overcrowding* » ; mettre en avant ce qui sert à la tâche principale.
- **Décision** : la barre du bas ne garde que deux groupes, joindre/mise en forme/couleur et annuler/rétablir, séparés par un espace vide. Les dates passent **en tête de la feuille « Plus »**, en petit : « Modifiée il y a 2 min · Créée le 12 oct. ».
- **Mise en œuvre** : supprimer `ModifiedStamp` et `updateModifiedStamp()` de `EditActivity`. Ajouter une ligne d'en-tête dans `MoreNoteBottomSheet`, qui réutilise les chaînes `modified_just_now`, `modified_relative`, `modified_yesterday` et `modified_on`. Supprimer `dateFormatNoteView` / `timeFormatNoteView` : `setupEditNoteReminderChip` passe au format de la langue et au réglage 12/24 h du système (H8).
- **Remplace** l'écart volontaire « Modifié à l'instant, il y a 2 min, hier » d'`ECARTS_MAQUETTE.md` : le format relatif est conservé, mais dans la feuille.

#### H19 · Suppression du mode Lecture — ✅ validé
- **Constat dans le code** : `NoteViewMode.READ_ONLY` est enregistré **par note** (colonne `viewMode`). Il empêche l'ouverture du clavier, bloque la saisie (`setCanEdit(false)`) et masque poignée et ✕ dans les listes (`ListItemVH`). En mode Modifier, `EditActivity` appelle `showKeyboard` **dès l'ouverture**. C'est le vrai irritant que le mode Lecture compense. Le bouton est caché (barre configurable, ou `⋮`), et la préférence `defaultListNoteViewMode` ajoute un réglage pour choisir le mode d'ouverture des listes.
- **HIG** : « *Make sure the meaning of each control is clear. Don't make people guess or experiment.* » Apple Notes n'a pas de mode lecture : la note s'ouvre en lecture, toucher le texte place le curseur.
- **Décision** : comportement **implicite**, sans bouton ni réglage :
  - **ouverture sans clavier** et sans focus, pour toute note existante ;
  - **nouvelle note vide** : clavier ouvert directement sur le titre (note) ou sur le premier élément (liste) ;
  - **toucher le texte** place le curseur et ouvre le clavier ; le retour ou un défilement ferme le clavier ;
  - **listes** : cocher une case n'ouvre jamais le clavier ; poignée et ✕ seulement sur la ligne active (déjà le cas) ;
  - **liens** : un toucher sur un lien hors édition l'ouvre (à vérifier avec le comportement actuel des liens en mode Lecture).
- **Mise en œuvre** :
  - `EditActivity` / `EditNoteActivity` / `EditListActivity` : ne plus appeler `showKeyboard` à l'ouverture, sauf pour une note nouvelle (`id == 0L`) ; toujours `setCanEdit(true)` ;
  - supprimer `EditAction.TOGGLE_VIEW_MODE`, `ReadOnlyChip`, `NoteModel.toggleViewMode` et la préférence `defaultListNoteViewMode` ;
  - **ne pas toucher à la colonne `viewMode`** : elle reste en base, dans les sauvegardes et les imports, mais n'est plus lue. Aucune migration, et les sauvegardes restent compatibles avec les anciennes versions.
- **Ce qu'on perd** : un verrou explicite contre les modifications accidentelles. Annuler (↶, appui long = tout annuler) couvre ce cas.
- **Tests** : adapter les tests instrumentés qui basculent le mode, ajouter un test « ouverture d'une note existante → pas de focus ni de clavier ».

#### H20 · Curseur fin, sans goutte — ✅ validé
- **Constat** : curseur système par défaut (aucun `textCursorDrawable` dans le projet). Après un toucher, Android affiche sous le curseur une **goutte d'insertion** qui sert à le déplacer.
- **Décision** :
  - **curseur** : trait de 2 dp aux coins arrondis, couleur `colorPrimary`, via un drawable `cursor_thin.xml` déclaré dans le thème (`android:textCursorDrawable`), donc appliqué à tous les champs, y compris les lignes de liste ;
  - **goutte masquée** : `android:textSelectHandle` pointe vers un drawable transparent de 1 dp dans le thème. Les poignées **de sélection** (`textSelectHandleLeft/Right`) restent, car elles servent à sélectionner du texte. Pour déplacer le curseur finement, on peut glisser sur la barre d'espace de Gboard ;
  - **clignotement** : inchangé, net (comportement système). Pas de fondu.
- **À vérifier sur appareil** : que la goutte transparente ne laisse pas une zone tactile gênante sous le curseur. Sinon, utiliser `setTextSelectHandle()` (API 29+) avec un drawable de taille nulle.

#### H21 · Rappels discrets — ✅ validé
- **Constat** : la cloche occupe une place de la barre du haut alors que tu n'utilises pas les rappels.
- **HIG (Settings)** : « *Avoid using settings to ask for setup information you can get in other ways.* » Plutôt que d'ajouter un réglage « Activer les rappels », on déduit de l'usage.
- **Décision** :
  - « Rappel… » quitte la barre du haut et devient une **tuile de la feuille « Plus »** (H4) ;
  - si une note a un rappel, la **puce sous le titre** (`EditNoteReminderChip`) reste et y donne accès ;
  - l'entrée **« Rappels » du tiroir n'apparaît que s'il existe au moins un rappel** (à brancher sur `updateNavigationCounts`) ;
  - l'icône 🔔 sur les cartes n'apparaît déjà que pour les notes qui ont un rappel.

---

## 4. Ce que ça change dans `ECARTS_MAQUETTE.md`

| Écart | Avant | Après analyse HIG |
|---|---|---|
| A1 Paramètres en catégories | ✅ 6 catégories | ✅ **5 catégories + Avancé** (H10), à faire **avec H2, H3, H8, H9** |
| A2 Rappels groupés | ✅ | ✅ inchangé (montré dans la maquette v2, écran 03) |
| A3 Container transform | ✅ | ✅ inchangé (hors du champ de ces pages HIG) |
| A4 Aperçu taille du texte | 🤔 | ✅ : Apple insiste sur le fait de voir le résultat d'un réglage. Coût S dans la page Apparence |
| A5 Vrai SearchBar M3 | 🤔 | 🤔 inchangé |
| A6 Recherche dans les paramètres | 🤔 | ❌ : inutile après H3 |
| A7 « Aa » toujours actif (styles en attente) | 🤔 effort L | remplacé par **H5** (effort S) ; les styles en attente restent possibles plus tard |
| A9 Glissement horizontal | ❌ | ❌ inchangé |
| A10 Tri dans la barre de recherche | ❌ | ✅ **sous forme de H1** : pas d'icône en plus, menu sur l'icône existante |
| Écart volontaire « feuille Plus en 4 groupes » | décidé | revu par **H4** (3 tuiles + 3 groupes) si H13 est retenu |
| Écart volontaire « couleurs personnalisées dans ⋮ » | décidé | revu par **H11** (dernière pastille de la rangée) |
| Écart volontaire « Modifié à l'instant / il y a 2 min / hier » dans la barre | décidé | déplacé en tête de la feuille « Plus » (**H18**), format relatif conservé |
| Écart volontaire « appui long FAB » | décidé | conforme (raccourci, pas seul chemin) |
| Écart volontaire « ✕ sur les éléments cochés » | décidé | conforme |

---

## 5. Ce qu'on ne reprend pas d'Apple

- **Liquid Glass, flous et matériaux translucides** : non pertinents en Material 3, et coûteux sur les petits appareils.
- **Majuscules à chaque mot** (« Title Case ») : ne s'applique pas au français.
- **Bouton « Terminé » mis en avant** : sur Android, le retour enregistre et ferme. On garde le FAB comme action principale unique.
- **Barre personnalisable** : Apple la réserve aux apps riches sur iPad et Mac. Sur téléphone, on préfère des barres fixes (H13).
- **Menus contextuels à l'appui long sur une carte** : sur Android, l'appui long sélectionne. On garde la sélection multiple.

---

## 6. Ordre proposé

1. **H1 menu Affichage** (S) et **H6 libellés de menu** (S) : gains immédiats, aucune structure à changer.
2. **Éditeur, décisions validées** : H13 barre fixe → H21 rappels → H18 horodatage → H4 feuille Plus (S chacun, dans cet ordre car chacun libère la place du suivant), puis **H19 suppression du mode Lecture** (M) et **H20 curseur** (S).
3. **H5 « Aa »**, **H11 couleurs**, **H12 éléments cochés**, **H7 barres** (S chacun) : finition de l'éditeur.
4. **Bloc Paramètres** : H3 → H2 → H8 → H9 → H10 (+ A4), en une seule passe (M à L au total). C'est le plus gros chantier et le plus visible.
5. **H17 confirmations** au fil de l'eau, **H14**, **H15**, **H16** si le temps le permet.
6. Avant la release : traductions (A8) des nouvelles chaînes, documentation (A11).

---

## 7. Correspondance avec `maquette-v2.html`

| Écran v2 | Améliorations montrées |
|---|---|
| 01 Accueil | H1 (icône Affichage), en-tête de tri |
| 02 Menu Affichage (interactif) | H1 |
| 03 Rappels | A2, H21 (légende) |
| 04 Éditeur de note (interactif : toucher le texte ouvre le clavier) | H19, H20, H13, H18, H7, H11 |
| 05 Panneau « Aa » sans sélection (interactif) | H5 |
| 06 Feuille « Plus » (interactif) | H4, H6, H18, H21 |
| 07 Éditeur de liste (interactif) | H12, H17, H19, H20 |
| 08 Paramètres : racine | H10, H8, H14 |
| 09 Paramètres : Apparence (interactif) | H3, A4, H2 |
| 10 Menu pop-up « Densité des cartes » | H2, H3 |
| 11 Paramètres : Sauvegardes (interactif) | H9, H17 |

---

## 8. État de l'implémentation (2 novembre 2026)

Implémenté sur la branche `redesign/dark-first` (non commité au moment de la rédaction).

| # | Statut | Où |
|---|---|---|
| H1 | ✅ Menu « Affichage » (Liste/Grille, Trier par, ordre) sur l'icône de la barre de recherche ; « Autres · par … » dans l'en-tête | `MainActivity.showViewOptionsMenu`, `NotesSorting.kt`, `NotesViewModel` |
| H2 | ✅ Menus ancrés pour : écran de démarrage, tri des éléments cochés, vidage auto de la corbeille, densité, date sur les cartes | `ChoicePopup.kt` |
| H3 | ✅ Densité des cartes (4 préréglages + « Personnalisée… »), Date sur les cartes (3 choix), une seule taille de texte avec aperçu, tri et vue dans le menu Affichage, libellés du tiroir dans l'écran Libellés | `CardPreferences.kt`, `SettingsFragment`, `LabelsFragment` |
| H4 | ✅ Dates + 3 tuiles (Rechercher, Partager…, Rappel…) + 3 groupes ; dans la Corbeille : Rechercher, Partager…, Exporter… puis Restaurer / Supprimer définitivement… | `MoreNoteBottomSheet`, `MoreListBottomSheet` |
| H5 | ✅ « Aa » toujours actif ; sans sélection, snackbar « Sélectionnez du texte… » avec l'action « Sélectionner le mot » | `EditNoteActivity` |
| H6 | ✅ Désépingler, Désarchiver, Afficher/Retirer de la barre d'état, « … » sur les actions suivies d'un écran, « Libellés » partout en français, « Clair » | `strings.xml` (EN/FR) |
| H7 | ✅ Filet sous la barre du haut, visible seulement quand le contenu défile dessous ; filet au-dessus de la barre du bas, visible seulement avec la rangée de couleurs | `EditActivity.updateBarDividers`, `EditActivity.toggleColorPalette` |
| H8 | ✅ Heure au format 12/24 h du système, dates au format de la langue ; « Langue et notifications » ouvre la fiche de l'app dans les réglages Android | `systemTimeFormat()`, `DateFormat.MEDIUM`, `SettingsRootFragment` |
| H9 | ✅ Fréquence et nombre de sauvegardes visibles seulement si la sauvegarde périodique est active ; « Sauvegarder maintenant… » en tête | `fragment_settings.xml`, `SettingsFragment.setupPeriodicBackup` |
| H10 | ✅ Page racine (Apparence, Notes et listes, Sauvegardes, Confidentialité, À propos) + « Langue et notifications » + « Avancé » ; une page par catégorie | `SettingsRootFragment`, `SettingsCategory`, `navigation.xml` |
| H11 | ✅ Pastille « Autres couleurs… » en fin de rangée ; la couleur personnalisée courante y apparaît | `EditActivity.bindColorPalette` |
| H12 | ✅ « Tout décocher » et « Supprimer… » sous l'en-tête des éléments cochés | `activity_edit.xml`, `EditListActivity` |
| H13 | ✅ Barre du haut fixe ← · 📌 · ⋮, personnalisation et préférences supprimées (migration du schéma de préférences 2) | `EditActivity`, `NotesPreferences` |
| H14 | ⏳ Non fait (titres standards) | — |
| H15 | ⏳ Non fait (« Joindre » reste une feuille) | — |
| H16 | ⏳ Non fait | — |
| H17 | ✅ Nombre affiché pour : supprimer les éléments cochés, supprimer définitivement la sélection, vider la corbeille ; titre ajouté à « Effacer toutes les données » | `EditListActivity`, `ModelFolderObserver`, `DeletedFragment`, `SettingsFragment` |
| H18 | ✅ Horodatage retiré de la barre, dates en tête de la feuille « Plus » | `EditActivity`, `MoreNoteBottomSheet.formatNoteDates` |
| H19 | ✅ Mode Lecture supprimé : ouverture sans clavier (`stateHidden`), clavier ouvert seulement pour une nouvelle note ; `viewMode` reste en base | `EditActivity.initEditor`, `AndroidManifest.xml` |
| H20 | ✅ Curseur 2 dp arrondi, goutte d'insertion transparente, clignotement système | `themes.xml`, `text_cursor.xml`, `text_select_handle_hidden.xml` |
| H21 | ✅ « Rappel… » dans la feuille ; entrée « Rappels » du tiroir visible seulement s'il existe un rappel (ou si on est dessus) | `MainActivity.updateNavigationCounts`, `NavigationCounts.hasReminders` |
| A2 | ✅ Rappels « À venir » groupés : Aujourd'hui, Demain, Cette semaine, Plus tard | `BaseNoteReminderPeriodSort`, `RemindersFragment` |
| A4 | ✅ Aperçu en direct au-dessus du curseur de taille | `SettingsFragment.setupTextSize` |

**Écarts avec la proposition**
- H2 : la valeur courante s'affiche **sous** le titre de la ligne (convention des listes M3 déjà utilisée par l'app), pas à droite.
- H4 : pour une liste dont les éléments cochés ont leur section, la feuille ne garde que « Cocher tous les éléments » ; sinon elle garde aussi « Décocher » et « Supprimer les éléments cochés… ».
- H8 : une seule entrée « Langue et notifications » ouvre la fiche de l'application dans les réglages Android, qui donne accès aux deux.
- H10 : la recherche dans les paramètres n'est pas ajoutée (A6 ❌), et le titre de la page n'est pas un grand titre (H14 non fait).
- « Noter l'app », « Voir les journaux » et « Voir les plantages » sont regroupés dans « Aide et diagnostic », avec les entrées d'avis.

**Tests**
- `NotesPreferencesMigrationTest` : les tests des actions configurables sont remplacés par un test de la migration du schéma 2.
- `ScreenshotTests` : le test des Paramètres capture la page racine puis chaque catégorie ; nouvelles captures du menu Affichage, des couleurs de l'éditeur, de la page Apparence et du menu « Densité ».
- `EditActivityTest` (instrumenté) : mis à jour pour « Libellés… » et la suppression du mode Lecture, non exécuté. `SettingsFragmentTest` (instrumenté) n'est pas adapté à la nouvelle navigation par catégories.

**Deuxième passe après test sur l'appareil (2 novembre 2026)**
- Menu « Affichage » refait comme la maquette : rangée Liste/Grille, « Trier par », coches à gauche (`AnchoredMenu`).
- Panneau « Aa » de la maquette au-dessus de la barre du bas (`TextFormattingPanel`) : 4 styles, indication « Sélectionnez du texte… » avec « Sélectionner le mot », « Lien… », « Effacer la mise en forme ». L'ancienne barre de mise en forme est supprimée.
- Feuille « Plus » : « Dupliquer » retiré (déjà dans la sélection de l'accueil), « Épingler dans les notifications » / « Retirer des notifications », marge haute des grandes tuiles corrigée.
- Recherche : transition en fondu à l'ouverture et au retour, la barre passe de la pilule à la barre normale en douceur, plus de flash de l'état vide au retour.
- H14 : titres dans le contenu sous une barre sans titre (« Paramètres » en grand, catégories et « Rappels » en moyen).
- Rappels en lignes (heure, jour, pastille de couleur, titre, récurrence).
- Paramètres : valeur des choix à droite avec ▾, aperçu de carte (densité et date), sauvegarde automatique en interrupteur avec Fréquence, Conserver et « En quittant une note » révélés, repères A/A autour du curseur de taille.
- En-têtes « Épinglées » et « Autres » avec leur icône, pastille « Par défaut » avec son icône dans la rangée de couleurs.
