# Listes : état « en cours » (proposition 6)

> Maquette : `design/listes-en-cours.html`, proposition 6 (« Appui long, demi-case »). Plan du 20/11/2026, décisions de
> l'utilisateur intégrées le même jour. À découper avec `/diviser-taches design/listes-en-cours-plan.md`.

## Objectif

Un item de liste (tâche ou sous-tâche) a trois états au lieu de deux : **à faire**, **en cours**, **coché**. Cocher reste un
seul geste. Le nouvel état se pose par un geste à part, sur Android et sur le PC, et se synchronise.

## Comportement attendu

### Transitions

| État de départ | Toucher / clic sur la case | Appui long (Android) / clic droit (PC) sur la case |
| --- | --- | --- |
| À faire | coché | en cours |
| En cours | coché | à faire |
| Coché | **en cours** (décocher ramène à « en cours ») | à faire (décoché totalement) |

L'appui long est donc le geste « remettre à zéro » d'un item commencé ou coché, et le seul moyen de passer d'à faire à en cours.

> **Changé le 11/12/2026 (décision de l'utilisateur)** : toucher ou cliquer la case d'un item coché le remet **à faire**
> (`startedTimestamp = null`), plus jamais en cours, tâche comme sous-tâche (éditeurs d'Android et du PC, widget). La
> ligne « Coché » du tableau devient « à faire | à faire ». Voir les notes des règles 2 et 6.

### Affichage et gestes

| | Android | PC |
| --- | --- | --- |
| Gestes | toucher la case ; **appui long sur la case** (retour haptique) | clic sur la case ; **clic droit sur la case** ; Ctrl+Entrée coche toujours (existant) |
| Raccourci clavier pour « en cours » | — | **aucun** (décision de l'utilisateur) |
| Case en cours | contour d'accent, moitié inférieure gauche remplie en diagonale (demi-case de la maquette) | même dessin |
| Texte en cours | graisse 600, pas barré | idem |
| Sous le texte | « En cours depuis 9:40 » (`subtext`, accent) | idem, heure par `SystemFormats` |
| Accessibilité | état « En cours » annoncé ; actions « Marquer en cours » / « Remettre à faire » (TalkBack) | `stateDescription` et action personnalisée pour le lecteur d'écran (pas un raccourci) |
| Découverte | une ligne d'aide la première fois qu'on coche un item d'une liste (une seule fois par appareil) | infobulle de la case : « Clic droit : en cours / à faire » |

« Depuis » : l'heure si c'est aujourd'hui, « hier », sinon la date courte. Pas de « depuis » quand l'heure est inconnue (import).

> **Changé le 11/12/2026 (décision de l'utilisateur)** : sous une **sous-tâche** en cours, « En cours depuis » ne s'affiche que
> quand elle a le curseur (Android) ou quand elle a le curseur ou le pointeur (PC) ; une tâche le montre toujours. La case et le
> gras ne changent pas ; la case dit toujours l'état aux lecteurs d'écran.

## Règles (les deux côtés, mêmes tests)

1. **Modèle** : un champ `startedTimestamp: Long?` sur l'item. En cours ⇔ `startedTimestamp != null && !checked`. `0` = en cours
   sans heure connue (import texte).
2. **Cocher garde l'heure de début** : `startedTimestamp` n'est pas effacé quand on coche (l'item coché n'est pas « en cours »
   puisque `checked` l'emporte). Décocher par la case ramène l'item à « en cours » : `startedTimestamp` gardé s'il existait, sinon
   l'heure du décochage.
   *11/12/2026, décision de l'utilisateur : décocher par la case remet à faire (`startedTimestamp = null`). Cocher garde
   toujours l'heure de début.*
3. **Appui long / clic droit** : à faire → en cours (`startedTimestamp` = maintenant) ; en cours → à faire (`null`) ; coché → à faire
   (`checked = false`, `checkedTimestamp = null`, `startedTimestamp = null`).
4. **Plusieurs items en cours** à la fois, sans limite.
5. **Parent et sous-tâches** : chaque niveau a son propre état enregistré. Cocher une tâche coche ses sous-tâches ; les gestes de
   la règle 3 sur une tâche ne touchent qu'elle, sauf « coché → à faire » qui décoche aussi ses sous-tâches (comme aujourd'hui) en
   les mettant à faire. **Affichage calculé** (décision du 20/11/2026) : une tâche non cochée dont au moins une sous-tâche est en
   cours s'**affiche** en cours (case, gras, « depuis » = la plus ancienne heure connue entre la sienne et celles de ses sous-tâches
   en cours), sans que rien ne soit enregistré sur elle ; elle redevient à faire à l'affichage dès qu'aucune sous-tâche n'est plus en
   cours (sauf si elle est elle-même en cours). Les exports écrivent l'état enregistré de chaque item.
6. **Décochages qui ne sont pas un geste sur la case** → à faire (`startedTimestamp = null`) : « Tout décocher »
   (`changeCheckedForAll(false)`), les sous-tâches décochées en cascade avec leur tâche par la case (seule la tâche touchée passe
   en cours), la tâche décochée par la fusion parce qu'une sous-tâche non cochée y a été ajoutée.
   Exception (décision du 20/11/2026) : une tâche cochée décochée parce qu'on décoche une de ses sous-tâches **par sa case** garde
   son `startedTimestamp` (elle s'affiche en cours par sa sous-tâche, règle 5). Décochée par l'appui long sur une sous-tâche
   cochée, elle passe à faire.
   *11/12/2026, décision de l'utilisateur : exception supprimée. Tout décochage remet à faire, la case comprise : la sous-tâche
   décochée par sa case et sa tâche décochée à cause d'elle passent à faire (la tâche reste affichée en cours si une autre de
   ses sous-tâches l'est, règle 5).*
7. **Tri** (décision du 20/11/2026) : avec le tri automatique (réglage par défaut), les **sous-tâches en cours remontent en tête
   de leur tâche** (entre elles, leur ordre est gardé), puis les sous-tâches à faire, puis les cochées (la dernière cochée
   d'abord, comme avant) : `sortChildrenByState`, des deux côtés, à chaque changement d'état d'une sous-tâche. Vraie
   réorganisation (`order` enregistré, synchronisé, annulable). Une sous-tâche remise à faire reste sous celles encore en cours.
   Les tâches ne bougent pas ; sans tri automatique, rien ne bouge.
8. **Historique** : passer en cours ou à faire est une modification (date de la note, annuler / rétablir), contrairement au repli.
9. **Fusion** (`ItemsMerge`) : `startedTimestamp` en trois voies comme `collapsed`, indépendamment de `checked` ; si les deux côtés
   l'ont changé, le plus ancien non nul gagne ; un côté qui l'a mis à `null` (règle 3) l'emporte sur l'autre resté inchangé.

## Décisions (20/11/2026, validées par l'utilisateur)

- Décocher par la case → « en cours » ; appui long sur un item en cours → décoché totalement (à faire).
  *Remplacé le 11/12/2026 (décision de l'utilisateur) : décocher par la case → à faire.*
- Appui long sur un item **coché** → à faire aussi (règle 3) : un seul geste « remettre à zéro ».
- Décocher une tâche par la case : elle passe en cours, ses sous-tâches décochées avec elle reviennent à faire (règles 5 et 6).
- « Tout décocher » et la tâche décochée par la fusion → à faire (règle 6).
- Plusieurs items en cours à la fois : oui.
- Une tâche dont une sous-tâche est en cours s'affiche en cours : calculé à l'affichage, pas enregistré (règle 5).
- PC : pas de raccourci clavier pour « en cours », seulement le clic droit sur la case.
- Exports texte : marque `[/]` (convention Obsidian). L'import lit `[/]` et `[~]`.

## Compatibilité

- **Base Android** : les items sont du JSON dans une colonne texte (`Converters.itemsToJson`) : **pas de migration Room**. Écrire
  `startedTimestamp` seulement quand il est non nul (comme `collapsed`) : les autres notes restent identiques octet pour octet.
- **Synchro** : `SyncFormat.json` a `encodeDefaults = false` et `ignoreUnknownKeys = true` : champ ajouté sans changer
  `SyncFormat.VERSION`. Limite connue : une **ancienne version** qui réécrit la note l'envoie sans le champ, et la fusion en trois
  voies efface alors l'état en cours. Rien ne casse ; à noter dans `docs/agent/synchronisation.md` (limites connues).
- **Sauvegardes** : le champ passe dans le format d'Android, lu et écrit par le PC (`AndroidDatabase`). Une ancienne sauvegarde
  s'ouvre sans item en cours.

## Étapes

Ordre imposé : 01 → 02 → (03, 06 en parallèle possible) ; 04 après 03 ; 07 après 06 ; 05 et 08 en fin de chaque côté ; 09 en
dernier. Règle du dépôt : un changement des listes se fait des deux côtés, test compris.

### 01 Modèle commun et fusion (`:shared`)

- `shared/.../model/Note.kt` : `NoteItem.startedTimestamp: Long? = null`, KDoc (règles 1 et 2).
- `shared/.../merge/ItemsMerge.kt` : règle 9, à côté de `checkedTimestamp` ; la ligne qui décoche une tâche cochée ayant une
  sous-tâche non cochée met aussi `startedTimestamp = null` (règle 6).
- `shared/.../model/NoteItems.kt` : vérifier que rien ne compare les items champ par champ sans le nouveau champ.
- Tests : `ItemsMergeTest` (un côté met en cours, l'autre coche ; les deux mettent en cours à des heures différentes ; un côté remet
  à faire ; ancien côté sans le champ ; tâche décochée par la fusion), `NoteItemsTest`, `SyncFormatTest` (message sans le champ lu,
  champ nul non écrit).

### 02 Données d'Android

- `data/model/ListItem.kt` : champ, `clone`, `equals`, `toString` (marque `~`).
- `data/model/ListItemExtensions.kt` : `check()` garde `startedTimestamp` (règle 2) ; un décochage qui doit remettre à faire le
  dit explicitement (paramètre ou fonction à part, règles 3 et 6).
- `data/model/Converters.kt` : lecture (`getSafeLong`) et écriture seulement si non nul.
- `data/sync/SharedModels.kt` : les deux sens (`NoteItem` ↔ `ListItem`).
- `data/imports/DuplicateNotes.kt` : inclure le champ dans l'empreinte des items.
- `debug/SyncDebugReceiver.kt` : si l'état des items y est lu, l'afficher.
- Tests : `ConvertersTest` (aller-retour, champ absent, item coché avec heure de début, note existante inchangée),
  `ConvertersFuzzTest`, `SharedModelsTest`, `DesktopBackupCompatibilityTest`, `AndroidSyncStoreTest`.

### 03 Logique de liste d'Android (`ListManager`)

- `presentation/view/note/listitem/ListManager.kt` : `cycleInProgress(position, inCheckedList, pushChange)` qui applique la règle 3
  (à faire ↔ en cours, coché → à faire avec ses sous-tâches) ; `changeChecked` / `changeCheckedChild` / `changeCheckedParent`
  appliquent les règles 2 et 6 au décochage (item touché en cours, sous-tâches en cascade à faire) ; `changeCheckedForAll(false)`
  remet tout à faire ; nouvelle `Change` pour l'historique, à côté de `ListCheckedChange`.
- Un item décoché depuis la section des cochés (`inCheckedList`, tri automatique) revient parmi les décochés en cours.
- `ListManager.toString` de débogage (ligne 161) : marque `~`.
- Tests : nouveau `ListManagerInProgressTest` (chaque case du tableau des transitions, tâche et sous-tâche ; décocher une tâche :
  elle en cours, ses sous-tâches à faire ; « Tout décocher » ; heure de début gardée après cocher puis décocher ; plusieurs items en
  cours ; tri automatique), `ListManagerWithChangeHistoryTest` (annuler / rétablir), `ListManagerFuzzTest` /
  `ListManagerConsistencyTest` (le nouveau geste dans les opérations tirées au hasard, règle 1 vérifiée à chaque pas).

### 04 Éditeur d'Android

- Dessin de la case : drawable vectoriel `ardoise_ic_check_box_in_progress.xml` dans `android/src/main/res/drawable` (le préfixe
  `ardoise_ic_` le rend disponible au PC par `IconsGenerator`, sans copie dans `desktop/`). Couleurs par les attributs du thème
  (accent), pas de valeur en dur.
- `ListItemVH.updateCheckBox` : en cours = `MaterialCheckBox.checkedState = STATE_INDETERMINATE` avec ce dessin (un toucher sur
  une case indéterminée la coche, ce qu'on veut) ; `stateDescription` « En cours » au lieu de « partiellement coché ».
  Repli si le dessin de Material ne se laisse pas remplacer : `ImageView` à la place de la case pour cet état.
- Appui long sur la case : `setOnLongClickListener` → `listManager.cycleInProgress`, `performHapticFeedback(LONG_PRESS)`, sans
  déclencher `checkBoxListener` ; aussi sur un item coché (règle 3). Actions d'accessibilité (`ViewCompat.addAccessibilityAction`) :
  « Marquer en cours » sur un item à faire, « Remettre à faire » sur un item en cours ou coché.
- `ListItemVH.updateEditText` : graisse 600 pour en cours.
- `layout/recycler_list_item.xml` : `TextView` « depuis » sous `EditText` (style `TextAppearance.Ardoise.Subtext`, couleur
  accent), `GONE` sauf en cours avec heure connue. Formatage : `DateUtils.isToday`, `DateFormat.getTimeFormat(context)`, « hier »,
  sinon date courte.
- Ligne d'aide unique : préférence booléenne « aide en cours vue », affichée par un `Snackbar` au premier item coché.
- Chaînes (`values/strings.xml`, `values-fr/strings.xml`) : `list_item_in_progress`, `list_item_in_progress_since`,
  `mark_in_progress`, `mark_not_started`, `list_item_in_progress_hint`.
- Tests : Roborazzi (clair, sombre) d'une liste avec items et sous-items en cours, à côté de `EditListCheckedSubtasksTest` ;
  test d'éditeur (appui long : en cours puis à faire ; toucher un item en cours le coche ; toucher un coché le met en cours ; appui
  long sur un coché le remet à faire ; annuler) ; test de chaîne « depuis » (aujourd'hui, hier, date, heure inconnue).

### 05 Android hors éditeur

- Carte de l'écran principal (`presentation/view/main/BaseNoteVH.kt`, `handleChecked`) : case demi et texte gras pour un item en
  cours ; la barre de progression ne compte que les cochés (inchangé). Image Roborazzi de la carte.
- Widget (`presentation/widget/WidgetFactory.kt`) : une `RemoteViews` ne sait pas montrer une case indéterminée → icône à la place
  de la case pour cet état ; toucher suit le tableau des transitions (un coché touché passe en cours) ; pas d'appui long depuis le
  widget.
- Exports (`data/model/ModelExtensions.kt`) : texte `[/]`, Markdown `- [/]`, HTML case vide suivie de « (en cours) ».
- Import texte (`data/imports/txt/PlainTextExtensions.kt`) : `MARKER` lit `/` et `~` comme « en cours », `startedTimestamp = 0`.
- Rappels (`presentation/activity/note/reminders/RemindersUtils.kt`) : marque `▶️` pour un item en cours dans le texte de la
  notification.
- Tests : exports et import (tests existants de `ModelExtensions` / import texte), widget si un test existe.

### 06 Données du PC

- `desktop/.../editor/list/ListItem.kt` : champ, `clone`, `equals`, `check` (règles 2 et 6, comme en 02).
- `desktop/.../editor/list/ListText.kt` : les deux sens (`NoteItem` ↔ `ListItem`).
- `desktop/.../backup/AndroidDatabase.kt` : lecture et écriture (seulement si non nul), comme `checkedTimestamp`.
- `desktop/.../backup/NoteExport.kt` : mêmes marques que 05 ; `NoteDuplicates.kt` : empreinte.
- `desktop/.../data/SampleData.kt` : un item et une sous-tâche en cours dans la liste d'exemple (`--sample-data`).
- Tests : `AndroidDatabaseTest`, `AndroidBackupFixtureTest`, `NoteExportTest`, `NotesDatabaseTest`.

### 07 Éditeur de listes du PC

- `editor/list/ListManager.kt` : portage de 03, mêmes noms ; tests portés (`ListManagerInProgressTest`, historique,
  `ListManagerConsistencyTest`).
- `editor/list/ListEditorState.kt` : `cycleInProgress(row)`, état exposé à l'écran, `ListStep` d'historique ; `check(row, false)`
  suit la règle 2.
- `editor/list/ListEditor.kt` : case dessinée à part pour l'état en cours (le `Checkbox` de Material n'a pas ce dessin : icône
  générée de 04 dans `NotesIcons` / `ArdoiseIcons`), clic droit sur la case (`PointerButton.Secondary`, sans ouvrir le menu du
  texte), aussi sur un item coché ; **pas de raccourci clavier** ; infobulle, texte gras, ligne « depuis »
  (`SystemFormats.timeFormat` / `dateFormat`), sémantique (état et action personnalisée).
- Chaînes propres au PC (`desktop_*`) aussi dans `android/src/main/res/values*/strings.xml`.
- Tests : `ListEditorStateTest`, `ListEditorScreenTest` (clic droit : en cours puis à faire ; clic sur un coché : en cours ; clic
  droit sur un coché : à faire), `NoteEditorListTest` (enregistré, rouvert), images `ListEditorScreenshotTest` (clair, sombre).

### 08 Carte du PC

- `desktop/.../main/NoteCard.kt` : même rendu que 05 (case demi, gras), description d'accessibilité « en cours ».
- Images Roborazzi de la carte.

### 09 Documentation et essai

- `docs/agent/desktop-editeur-listes.md` (clic droit sur la case, pas de raccourci), `docs/agent/synchronisation.md` (limite des
  anciennes versions), `CLAUDE.md` si une règle change.
- Site : `documentation/docs/features/task-lists.mdx`, `documentation/docs/linux-app/using-the-app.mdx` (tableau des transitions).
- Essai à la main : liste de vérifications numérotée pour l'utilisateur, Pixel 7 et app PC sur un dossier d'essai, synchro
  comprise (en cours posé d'un côté, vu de l'autre ; coché de l'autre côté puis décoché : en cours avec la même heure).

## Commandes

```bash
export JAVA_HOME=~/android-studio/jbr
./gradlew :shared:allTests
./gradlew testDebugUnitTest --tests '*ListManager*' --tests '*Converters*' --tests '*SharedModels*'
./gradlew verifyRoborazziDebug
./gradlew :desktop:test --tests '*editor.list*' --tests '*NoteEditorListTest*' --tests '*backup*'
./gradlew :desktop:verifyRoborazziJvm
./gradlew ktfmtCheck

# Essai à la main
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-en-cours --trial --sample-data"   # puis rm -rf /tmp/notes-essai-en-cours
ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug
```
