# Écarts entre la maquette et l'implémentation

> État au commit `d036223c` (branche `redesign/dark-first`) · novembre 2026
> Références : [`maquette.html`](./maquette.html) · [`ANALYSE_UX.md`](./ANALYSE_UX.md)

Ce document liste ce qui diffère entre la maquette HTML (et l'analyse associée) et l'app telle qu'elle est implémentée. Il sert à choisir ce qui mérite encore d'être fait.

**Légende**
- **Impact** : gain visible pour l'utilisateur (★ faible → ★★★ fort).
- **Effort** : S = moins d'une demi-journée, M = 1 à 2 jours, L = plus de 2 jours.
- **Avis** : ✅ à faire · 🤔 au choix · ❌ à laisser tel quel.

---

## 1. Synthèse

| # | Écart | Écran | Impact | Effort | Avis |
|---|-------|-------|--------|--------|------|
| A1 | Paramètres : pas de page racine en catégories | 09 | ★★★ | M | ✅ |
| A2 | Rappels : pas de regroupement par période | (doc §3.15) | ★★ | S | ✅ |
| A3 | Pas de transition animée carte → éditeur | (doc §3.18) | ★★ | M | ✅ |
| A4 | Paramètres : pas d'aperçu en direct de la taille du texte | 10 | ★ | S | 🤔 |
| A5 | Barre de recherche : pas un vrai SearchBar/SearchView M3 | 01 | ★ | M | 🤔 |
| A6 | Pas de recherche dans les paramètres | 09 | ★★ | M | 🤔 |
| A7 | « Aa » inactif sans sélection de texte | 05 | ★★ | L | 🤔 |
| A8 | Traductions : nouvelles chaînes en EN/FR uniquement | — | ★★★ | M | ✅ avant release |
| A9 | Pas de glissement horizontal sur les cartes | (doc §3.18) | ★ | M | ❌ |
| A10 | Pas de tri dans la barre de recherche | (doc §3.4) | ★ | S | ❌ |
| A11 | Documentation Docusaurus non mise à jour | — | ★ | S | ✅ avant release |

Il existe aussi des écarts **volontaires**, décidés après tests sur l'appareil ou pour préserver une fonction existante (§3). Il n'y a rien à faire pour eux, sauf si tu changes d'avis.

---

## 2. Écarts non implémentés

### A1 · Paramètres en catégories — ✅ recommandé
- **Maquette (écran 09)** : une page racine avec 6 catégories. Chacune a une icône dans un cercle tonal, un titre et un résumé (Apparence, Notes & listes, Sauvegardes, Sécurité, Données, À propos), et chacune ouvre sa propre page.
- **Actuel** : une seule longue page de 7 sections repliables. Elles sont toutes dépliées par défaut, et l'état replié est mémorisé.
- **Pourquoi le faire** : c'est l'écran qui ressemble le plus à l'ancienne app. Les catégories rendent les réglages faciles à trouver. Elles allègent aussi l'ouverture des Paramètres : l'inflation actuelle prend environ 120 ms en debug et bloque brièvement l'interface, alors que chaque sous-page ne chargerait que ses propres lignes.
- **Mise en œuvre** : une destination par catégorie dans `navigation.xml`, et un découpage de `fragment_settings.xml` et de `SettingsFragment` (environ 1 200 lignes) en fragments plus petits. Les fonctions `setupAppearance`, `setupBackup`, etc. sont déjà séparées. Les tests instrumentés `SettingsFragmentTest` sont à adapter.
- **Risque** : faible, si la navigation de retour (← vers la racine) est bien gérée.

### A2 · Rappels groupés par période — ✅ recommandé
- **Analyse (§3.15)** : des en-têtes « Aujourd'hui », « Demain », « Cette semaine », « Plus tard », et l'heure du rappel mise en avant.
- **Actuel** : le filtre À venir / Passés / Tous est en bouton segmenté (c'est fait), mais la liste est plate et la carte reste la carte de note standard.
- **Pourquoi** : on voit d'un coup d'œil ce qui arrive bientôt. C'est peu coûteux, car l'adapter gère déjà des en-têtes (« Épinglées » / « Autres »).
- **Mise en œuvre** : calculer les en-têtes dans le flow de `RemindersFragment` / du ViewModel, en réutilisant `recycler_header.xml`.

### A3 · Transition carte → éditeur (*container transform*) — ✅ recommandé
- **Analyse (§3.18)** : la carte « s'ouvre » en éditeur, et le FAB se transforme en éditeur.
- **Actuel** : la transition d'activité par défaut. Les transitions *fade through* courtes ne concernent que la navigation entre fragments.
- **Pourquoi** : c'est le détail qui donne le plus une impression de fluidité et de finition.
- **Mise en œuvre** : `MaterialContainerTransform` avec des transitions d'éléments partagés entre activités (`ActivityOptions.makeSceneTransitionAnimation` + `transitionName` sur la carte et la racine de l'éditeur).
- **Risque** : moyen. Il y a des pièges connus avec les activités (insets, barre d'état colorée, retour). À tester en sombre, en clair et avec une note colorée.

### A4 · Aperçu en direct de la taille du texte — 🤔
- **Maquette (écran 10)** : une mini-carte « Pâte à crêpes » au-dessus du curseur, qui se met à jour en direct.
- **Actuel** : les curseurs (sans graduations) sont là, sans aperçu.
- **Mise en œuvre** : une vue d'aperçu au-dessus de chaque curseur, dont la taille change sur `addOnChangeListener`. Effort S.
- **Avis** : agréable mais secondaire. Ce serait plus naturel une fois A1 fait (dans la page Apparence).

### A5 · Vrai composant SearchBar / SearchView M3 — 🤔
- **Maquette (écran 01) et analyse (§3.4)** : une Search bar M3 qui s'étend en SearchView plein écran au toucher.
- **Actuel** : une `MaterialToolbar` mise en forme de pilule (même rendu visuel), qui ouvre le `SearchFragment` existant avec la transition *fade through*.
- **Avis** : le visuel est déjà conforme. Le vrai composant n'apporterait que l'animation d'expansion, au prix d'une réécriture de la recherche. À laisser, sauf si l'animation te manque.

### A6 · Recherche dans les paramètres — 🤔
- **Maquette (écran 09)** : une loupe dans la barre des Paramètres.
- **Actuel** : absente.
- **Avis** : utile seulement si A1 est fait (il faut alors pouvoir retrouver un réglage sans connaître sa catégorie). Sinon, la page unique se parcourt facilement.

### A7 · « Aa » toujours actif — 🤔
- **Analyse (§3.11)** : sans sélection, la mise en forme choisie s'appliquerait au texte tapé ensuite (comme dans un traitement de texte).
- **Actuel** : « Aa » n'est actif qu'avec du texte sélectionné, et il est grisé sinon.
- **Mise en œuvre** : il faut gérer des styles « en attente » dans `StylableEditTextWithHistory` (spans à appliquer au texte inséré) et dans l'historique annuler/rétablir. Effort L, risque de régressions sur l'historique.
- **Avis** : à faire seulement si tu utilises beaucoup la mise en forme.

### A8 · Traductions des nouvelles chaînes — ✅ avant une release
- **Actuel** : 64 nouvelles chaînes (Accueil, états vides, « Modifié… », paramètres, etc.) existent en anglais et en français. Les 30+ autres langues retombent sur l'anglais.
- **Mise en œuvre** : passer par le flux de traduction du projet (`android/translations.xlsx`, mis à jour au build).

### A9 · Glissement horizontal sur les cartes — ❌
- **Analyse (§3.18)** : glisser une carte pour l'archiver (option désactivable).
- **Avis** : risque d'archivage accidentel, conflit possible avec le geste retour d'Android et avec la grille. Le menu de sélection suffit.

### A10 · Tri dans la barre de recherche — ❌
- **Analyse (§3.4)** : une icône de tri à côté du basculement liste/grille.
- **Avis** : la barre serait chargée pour un réglage rarement modifié, qui reste dans les Paramètres.

### A11 · Documentation — ✅ avant une release
- Captures Docusaurus (`documentation/static/img/phoneScreenshots/`) et pages de réglages (thème, AMOLED, sélecteur Notes/Listes) à mettre à jour.

---

## 3. Écarts volontaires (déjà décidés)

| Maquette | Implémentation | Raison |
|----------|----------------|--------|
| Onglets Notes / Listes soulignés (01, 02) | **Bouton segmenté** avec coche | Choisi après test : l'effet au toucher des onglets rendait mal en AMOLED |
| « Modifié à 14:32 » (05, 06) | **« Modifié à l'instant », « il y a 2 min », « hier »**, puis la date | Demandé après test |
| Bouton couleur de la barre du bas sans comportement défini | **Rangée de 12 couleurs prédéfinies** qui s'ouvre au-dessus de la barre | Demandé après test. Les couleurs personnalisées restent dans ⋮ |
| Feuille « Plus d'options » (07) avec 3 groupes | **4 groupes** : Épingler / Rappel / Libellés y sont aussi | Contenu toujours identique quelle que soit la configuration des barres |
| Toucher un libellé dans l'éditeur → sélecteur (doc §3.11) | Toucher un libellé → **ouvre ce libellé**, le « + » ouvre le sélecteur | Conserve la fonction existante « voir les notes de ce libellé » |
| Éditeur de liste (06) : ✕ seulement sur la ligne active | ✕ aussi sur les **éléments cochés** | Sinon il est impossible de supprimer un élément coché seul |
| Libellé « Système » | « Système » au lieu de « Suivre le système » | Trop long pour un bouton segmenté |
| Contraste des couleurs de notes annoncé > 9:1 | 6,3:1 (Sand) à > 9:1 | Erreur dans l'analyse, corrigée. Reste au-dessus du seuil AA (4,5:1) |
| — (absent de la maquette) | Appui long sur le FAB → crée l'autre type (liste/note) | Raccourci sans coût visuel |
| — | Marge de 40 dp entre le curseur et la barre du bas | Demandé après test |

---

## 4. Proposition d'ordre

1. **A2 Rappels groupés** (S) : gain rapide.
2. **A1 Paramètres en catégories** (M) : le plus gros écart restant et un gain de fluidité. À faire avec **A4** (aperçu taille du texte) dans la nouvelle page Apparence.
3. **A3 Container transform** (M) : finition, à tester soigneusement.
4. Avant une release : **A8 traductions** et **A11 documentation**.
5. Optionnel selon l'usage : A6, A7, A5.
