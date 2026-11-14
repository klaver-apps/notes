# 13 Notes masquées et verrouillage desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 06, 09. Statut : tableau de la spec.

## Objectif

L'app PC a les notes masquées comme Android : elles n'apparaissent nulle part (listes, recherche, étiquettes, rappels, notifications) hors
de leur section, qui s'ouvre avec le **mot de passe de la session Linux** (décision de l'utilisateur). Le verrouillage de l'app suit la même
logique qu'Android (option des réglages, verrouillage après inactivité ou mise en arrière-plan).

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Décisions prises », « Règles communes » (règle 1 : rien sur la configuration système)
3. Ce fichier, puis les notes du sous-agent de la [06](06-desktop-base-donnees.md) (chiffrement, accès aux notes masquées) et de la
   [09](09-desktop-ecran-principal.md) (emplacement prévu dans la navigation)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `data/model/BaseNote.kt` (commentaire de `hidden`), `presentation/activity/LockedActivity.kt`, `utils/security/`, les
   requêtes qui filtrent `hidden` dans `data/dao/BaseNoteDao.kt`

## Contexte utile

- Déverrouillage par le mot de passe de session : par polkit ou PAM (KDE Plasma 6). L'app ne stocke jamais le mot de passe et ne
  l'affiche pas. Ne pas installer de règle polkit système (règle 1) : si une action polkit propre à l'app est nécessaire, la préparer et la
  donner à l'utilisateur comme action.
- Tests : jamais avec le vrai mot de passe de l'utilisateur ; un authentificateur simulé pour les tests automatiques.
- Les réglages (14) tournent en parallèle : les options de verrouillage s'ajoutent par le point d'extension de l'écran de réglages (voir
  les notes de la 14) ou, s'il n'existe pas encore, dans un fichier à part que la 14 branchera.

## Tâches

1. Section des notes masquées et son déverrouillage par le mot de passe de session.
2. Masquer et démasquer une note depuis l'éditeur et les actions groupées.
3. Vérifier que les notes masquées n'apparaissent nulle part ailleurs.
4. Verrouillage de l'app (option, délai, reverrouillage).
5. Tests (authentificateur simulé) et images de référence.

## Hors périmètre

Chiffrement de la base (06), synchro des notes masquées (07).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert.
- Tests prouvant qu'aucune liste, recherche ou étiquette ne montre une note masquée tant que la section n'est pas déverrouillée.

## Actions de l'utilisateur

En fin d'étape, préparer une liste numérotée : ouvrir les notes masquées avec le vrai mot de passe, se tromper de mot de passe, constater
le reverrouillage ; et, si besoin, les commandes d'installation d'une action polkit à lancer par l'utilisateur.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

### Ce qui a été fait (2026-11-12)

L'app PC a les notes masquées comme Android, ouvertes par le **mot de passe de la session Linux**, et un verrouillage de l'app
(désactivé par défaut). Le mot de passe est demandé par **polkit** : l'app lance `pkcheck --action-id … --process
<pid,début,uid> --allow-user-interaction`, l'agent d'authentification du bureau (polkit-kde-agent sur Plasma, il tourne sur ce
laptop) affiche son propre dialogue avec l'utilisateur de la session ; l'app apprend seulement si le mot de passe a été tapé. Elle
ne le voit, ne le garde et ne l'affiche jamais. Les deux actions de Notes (`auth_self` sans `_keep` : polkit redemande à chaque
fois et ne garde rien) sont dans `desktop/polkit/com.klaver.notes.policy`, **à installer par l'utilisateur** (voir « Actions de
l'utilisateur ») puis par le paquet (16). Sans elles, polkit refuse aussitôt sans rien demander : l'app le dit dans un dialogue.

Fichiers (`desktop/src/main/kotlin/com/klaver/notes/desktop/`) :

| Fichier | Contenu |
| --- | --- |
| `lock/SessionAuthenticator.kt` | L'interface (`availability`, `authenticate(purpose)`), les réponses (`AuthResult`), `UnavailableAuthenticator` |
| `lock/PolkitAuthenticator.kt` | La question à polkit (`pkcheck`, `pkaction` pour savoir si l'action est installée), sens de chaque code de sortie, `ProcessSubject` (ce processus lu dans `/proc`), `CommandRunner` (remplacé dans les tests ; la commande s'arrête avec sa coroutine) |
| `lock/NotesLock.kt` | Les deux verrous : notes masquées (verrouillées au départ, `unlockHiddenNotes`, `lockHiddenNotes`), app (`appLocked`, `unlockApp`, `lockApp`), une question à la fois, `checkCanHide`, `setAppLock` (demande le mot de passe pour l'activer), usage de la fenêtre (`onActivity`, `onWindowFocus`, `onWindowMinimized`, `check` chaque seconde), `problems` |
| `lock/LockSettings.kt` | `LockSettings(appLock, delay)`, `LockDelay` (dès que la fenêtre est quittée, 1, 5, 15 min, 1 h), `FileLockSettingsStore` (`<dossier de données>/lock.properties`, écrit hors du fil de l'interface) |
| `lock/LockScreen.kt` | Écran de l'app verrouillée (cadenas, « Déverrouiller ») et dialogue « Mot de passe de session indisponible » |
| `lock/LockSettingsSection.kt` | Section « Sécurité » des réglages (interrupteur, délai, pied sur les notes masquées) et `ProvisionalSettingsScreen` |
| `main/MainModel.kt` | `Screen.HiddenNotes(folder)`, `hiddenType`, `hiddenSummary`, `openHiddenNotes`, `showHiddenFolder`, `hide(hidden)`, sortie des écrans masqués quand ils se verrouillent, note neuve masquée, corbeille des notes masquées, `lock` |
| `main/MainScreen.kt`, `main/SelectionBar.kt` | Écran des notes masquées (barre « Retour » + titre, recherche, onglets, puces, vide), entrée du menu ⋮, « Masquer » / « Ne plus masquer » dans le menu de la sélection |
| `editor/NoteEditor.kt`, `editor/NoteEditorState.kt` | « Masquer » / « Ne plus masquer » dans le menu ⋮ de l'éditeur (`setHidden`, événement `HiddenChanged` avec « Annuler ») |
| `App.kt`, `Main.kt` | Écran verrouillé à la place du contenu (raccourcis coupés), usage suivi (touches, souris), focus, tic d'une seconde (hors horloge des tests), réduction de la fenêtre ; `NotesLock` créé par `Main.kt` avec `PolkitAuthenticator` |

Ailleurs : `desktop/polkit/com.klaver.notes.policy` (actions polkit) ; `android/src/main/res/values{,-fr}/strings.xml` (18 chaînes
PC `desktop_*`, bloc commenté « Notes masquées et verrouillage de l'app PC ») ; `CLAUDE.md` (section « Notes masquées et
verrouillage (desktop) »), `AGENTS.md` (une ligne).

### Comportement, comme Android

- **Section des notes masquées** : menu ⋮ → « Notes masquées » (toujours là, qu'il y en ait ou non) → dialogue de polkit → écran
  « Notes masquées » : barre avec « Retour », recherche à elles (« Rechercher dans les notes masquées », puces de dossier), onglets
  Notes / Listes à elles (`hiddenType`, l'onglet de l'accueil ne bouge pas), puces « Archivées » / « Corbeille » quand elles en ont
  (retouchée : retour à leurs notes), « Nouvelle note » / « Nouvelle liste » (la note créée là est masquée), corbeille avec « Vider
  la corbeille… » (la leur seulement ; celle des notes visibles garde les notes masquées). Raccourcis : Ctrl+F, Ctrl+N, Ctrl+1/2,
  Ctrl+A, Échap.
- **Masquer, ne plus masquer** : menu de la sélection (notes et archives, pas la corbeille, comme Android) et menu ⋮ de l'éditeur
  (qui se ferme alors) ; snackbar « N notes masquées » / « N notes de nouveau visibles » avec « Annuler ». Masquer ne change pas la
  date (un déplacement, `datedForSave`). Comme `HiddenNotes.checkCanHide` d'Android : masquer n'est possible que si le mot de passe
  peut être demandé ici (action polkit installée), sinon un dialogue dit pourquoi et rien n'est masqué.
- **Jamais ailleurs** : les listes, recherches, étiquettes, nombres des onglets et des étiquettes, « Lier une note », les liens et
  `--open-note` ne les voient pas tant qu'elles sont verrouillées (requêtes `hidden = false` partout ; `NoteQuery(hidden = true)`
  seulement dans `hiddenNotesOf` et `hiddenSummary`, qui ne lisent rien verrouillées, même si leur écran était ouvert autrement).
  Les rappels (17) passent par `notesWithReminders()`, qui les exclut déjà.
- **Reverrouillage des notes masquées** (pas d'option, comme Android) : en quittant leurs écrans (« Retour »), fenêtre réduite, 2 min
  sans usage de la fenêtre (`NotesLock.HIDDEN_NOTES_IDLE_MILLIS`), app verrouillée. Verrouillées pendant qu'elles sont affichées :
  leurs écrans et l'éditeur ouvert depuis eux sont quittés (l'éditeur enregistre en se fermant) ; il faut les rouvrir par le menu.
- **Verrouillage de l'app** (option, désactivée par défaut comme Android) : section « Sécurité » — « Verrouiller l'app avec le mot de
  passe de session » (l'activer demande le mot de passe : il marche ici, sinon l'app ne pourrait plus s'ouvrir), « Verrouiller
  après » : dès que la fenêtre est quittée, 1, 5 (défaut), 15 min, 1 h sans utilisation. L'app démarre verrouillée, puis se
  verrouille après le délai sans touche ni mouvement de souris dans la fenêtre (fenêtre quittée ou non), ou aussitôt la fenêtre
  quittée ou réduite avec « dès que… ». Verrouillée : la fenêtre ne montre que l'écran « Notes est verrouillée » (aucun raccourci ne
  répond), les notes masquées sont reverrouillées ; le dialogue de polkit ne s'ouvre qu'au clic sur « Déverrouiller » (Entrée ou
  Espace : le bouton a le focus). Le dialogue de polkit prend le focus : ce n'est pas « quitter la fenêtre ».

### Tests (`desktop/src/test/kotlin/com/klaver/notes/desktop/`)

| Classe | Ce qui est vérifié |
| --- | --- |
| `lock/NotesLockTest` (12) | Faux mot de passe (`FakeAuthenticator`), horloge de test : déverrouillage, dialogue fermé (rien dit), action absente / pas d'agent / échec (dialogue), une question à la fois, app non verrouillée par défaut, démarrage verrouillé, notes masquées refusées app verrouillée, délai de l'app (à la milliseconde) et des notes masquées, fenêtre réduite, « dès que la fenêtre est quittée » mais pas pour le dialogue du mot de passe, activation qui demande le mot de passe, options gardées dans le dossier (fichier illisible : valeurs par défaut) |
| `lock/PolkitAuthenticatorTest` (9) | Faux `pkcheck` : commande exacte (action, processus `pid,début,uid`, interaction), sens de chaque code (0, 1, 2, 3, 127 action absente ou autre, outil absent, processus illisible), `pkaction` ; heure de démarrage lue après un nom avec espaces et parenthèses ; le fichier `.policy` déclare exactement les actions du code, toutes `auth_self`. **Vrai système, sans rien demander** : ce processus lu dans `/proc`, `pkaction` (action installée ou non), `pkcheck` **sans** `--allow-user-interaction` sur une action du système qui ne demande jamais de mot de passe (le processus est accepté), une commande arrêtée avec sa coroutine |
| `main/HiddenNotesModelTest` (11) | **Verrouillées : aucune liste (onglets, étiquette « Maison/Jardin » d'une note masquée), aucune recherche (leurs mots, dans les trois dossiers), aucun nombre, aucun lien ne montre une note masquée, même leur écran ouvert sans mot de passe** ; ouverture, onglets et puces à elles, recherche à elles (étiquettes comprises), dialogue fermé, « Retour » qui reverrouille et redemande, verrouillées pendant l'affichage (écrans et éditeur quittés), app verrouillée, masquer avec « Annuler » (date gardée), ne plus masquer, rien masqué sans action polkit, note neuve masquée, leur corbeille vidée seule |
| `main/HiddenNotesScreenTest` (6) | À la souris et au clavier : menu ⋮ → mot de passe → écran, puce « Archivées », « Retour » ; clic droit → menu → « Masquer » → snackbar → « Annuler » ; dialogue sans action polkit ; « Masquer » de l'éditeur ; app verrouillée (aucune carte, Ctrl+N sans effet, « Déverrouiller », reverrouillage qui quitte les notes masquées) ; réglages (interrupteur qui demande le mot de passe, délai) |
| `main/HiddenNotesScreenshotTest` (7) | Images `Hidden_notes_{light,dark}`, `Hidden_lists_light`, `Lock_screen_{light,dark}`, `Lock_settings_{light,dark}` |
| `editor/NoteEditorStateTest` (+1) | Masquer puis ne plus masquer depuis l'éditeur : date gardée, événements |

### Pour la suite

- **14 (réglages)** : remplacer `ProvisionalSettingsScreen` (`lock/LockSettingsSection.kt`, ouvert par `Screen.Settings` dans
  `App.kt`) par l'écran des réglages, qui appelle `LockSettingsSection(model.lock)` ; `DesktopFeatures.settings` est déjà à `true`.
  Les options du verrouillage sont dans `lock.properties` (`LockSettingsStore`) : les reprendre dans le stockage des réglages ou
  garder ce fichier.
- **16 (barre système, fond)** : une fenêtre cachée dans la barre système doit le dire au verrou comme une fenêtre réduite
  (`lock.onWindowMinimized(true)`) ; le `NotesLock` est créé dans `MainWindow` (`Main.kt`) : s'il doit survivre à la fermeture de
  la fenêtre, le créer dans `main()` (recréé, il repart verrouillé, ce qui est sûr). Le paquet installe
  `desktop/polkit/com.klaver.notes.policy` dans `/usr/share/polkit-1/actions/` et peut dépendre de `polkitd` et d'un agent
  (polkit-kde-agent-1 sur Plasma).
- **17 (rappels)** : une note masquée ne donne aucun rappel visible (`notesWithReminders()` les exclut ; Android : jamais de
  notification qui montre son contenu).
- **18 (bout en bout)** : les notes masquées passent déjà par la synchro (07, scénario `masquees`) ; le reste est l'essai à la main
  ci-dessous.

### Limites connues

- Les miniatures déchiffrées des images d'une note masquée restent dans le cache en mémoire (`Thumbnails`, 96 dernières) après le
  reverrouillage, sans être affichées ; un fichier joint d'une note masquée ouvert avec une autre application reste en clair dans
  `PrivateTemp` (en mémoire, `rwx------`) jusqu'à l'arrêt de l'app, comme les autres (12).
- Le verrouillage de la session (écran de verrouillage de Plasma) n'est pas suivi : il fait perdre le focus, ce qui compte comme
  « fenêtre quittée » (délai, ou aussitôt avec « dès que… »).
- L'app verrouillée garde sa pile d'écrans ; un éditeur ouvert (note visible) se ferme en enregistrant et se rouvre au déverrouillage
  depuis la base (son historique « Annuler » est perdu).

### Actions de l'utilisateur (essai réel, avec le vrai mot de passe)

Les agents n'ont jamais tapé ni demandé le mot de passe, ni installé l'action polkit (règle 1) : l'essai réel est à faire par
l'utilisateur, dans un terminal de la session graphique.

1. Installer l'action polkit de Notes (une fois ; le paquet de la 16 le fera ensuite) :
   `sudo install -m 644 ~/projects/android-apps/Notes/desktop/polkit/com.klaver.notes.policy /usr/share/polkit-1/actions/`
   puis `pkaction --action-id com.klaver.notes.show-hidden-notes` → affiche l'action (aucun mot de passe demandé).
2. Lancer l'app sur un dossier d'essai : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr &&
   ./gradlew :desktop:run --args="--data-dir /tmp/notes-revue-13 --sample-data --no-sync"` → l'accueil ne montre ni « Codes de la
   maison » ni « Idées de cadeaux » ; taper « Codes » dans la recherche → aucun résultat.
3. Menu ⋮ → « Notes masquées » → le dialogue de KDE « Authentification requise pour afficher les notes masquées », à votre nom →
   taper **le bon mot de passe** → écran « Notes masquées » : « Codes de la maison », onglets « Notes 1 » / « Listes 1 », puces
   « Archivées » et « Corbeille ».
4. « Retour » (flèche en haut à gauche) → l'accueil ; menu ⋮ → « Notes masquées » → le dialogue revient (demandé à chaque fois).
5. **Se tromper de mot de passe** : dans ce dialogue, taper un mauvais mot de passe → le dialogue de KDE le dit et laisse
   réessayer ; le fermer (« Annuler ») → Notes reste sur l'accueil, sans message.
6. Clic droit sur « Réunion d'équipe » → ⋮ de la barre de sélection → « Masquer » → la carte disparaît, snackbar « 1 note masquée ·
   Annuler » ; rouvrir les notes masquées (mot de passe) → elle y est ; la sélectionner → ⋮ → « Ne plus masquer ».
7. **Reverrouillage** : dans les notes masquées, réduire la fenêtre puis la rouvrir → retour à l'accueil (il faut redonner le mot de
   passe) ; de même après 2 minutes sans toucher la fenêtre.
8. **Verrouillage de l'app** : ⋮ → « Paramètres » → activer « Verrouiller l'app avec le mot de passe de session » → le dialogue
   « Authentification requise pour déverrouiller Notes » → mot de passe → l'interrupteur reste activé ; « Verrouiller après » →
   « Dès que la fenêtre est quittée ». Cliquer une autre fenêtre puis revenir → « Notes est verrouillée » ; « Déverrouiller » → mot
   de passe → retour à l'écran laissé.
9. Fermer la fenêtre, relancer la commande du point 2 → l'app s'ouvre verrouillée.
10. Fermer la fenêtre, puis `rm -r /tmp/notes-revue-13`. Garder l'action polkit installée pour la suite (pour la retirer :
    `sudo rm /usr/share/polkit-1/actions/com.klaver.notes.policy`).
11. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- `./gradlew ktfmtCheck :desktop:verifyRoborazziJvm :desktop:checkArdoiseSources --continue` : vert ; `:desktop` **529 tests, 0
  échec, 0 ignoré** (483 avant, +46), images desktop vérifiées (7 nouvelles `Hidden_*`, `Lock_*`), `ktfmtCheck` des trois modules
  vert. Les tests « vrai système » ont tourné (pas ignorés) : `pkaction` (action de Notes non installée sur ce laptop), `pkcheck`
  sans interaction sur `org.freedesktop.login1.inhibit-block-idle` (processus accepté, code 0), lecture de `/proc`.
- `./gradlew assembleDebug` : vert (seules les chaînes Android ont changé, rien d'autre côté téléphone ; tests Android non relancés).
- À la main, sans mot de passe : `pkaction --action-id com.klaver.notes.unlock` → « No action » (code 1) ; `pkcheck` sur cette action
  non installée → code 127 « is not registered », aussitôt, sans dialogue (cas `NOT_INSTALLED`).
- Vraie fenêtre : lanceur avec un dossier de données isolé (dans le dossier temporaire de l'agent), jeu d'essai, `--no-sync`,
  `lock.properties` avec `appLock=true`, `--capture` → l'écran « Notes is locked » (langue de la session), aucune note visible,
  fenêtre refermée par l'app (code 0), journal sans erreur ; dossier supprimé ensuite. Jamais `--key-store wallet`, jamais de
  mot de passe tapé, rien installé ni modifié dans `/etc` ou `/usr`, Pixel 7 et Pixel 9a non utilisés (rien à synchroniser de
  nouveau : les notes masquées passent déjà par la synchro, 07).

### Statut

`done`, commit « feat: notes masquées et verrouillage de l'app desktop (mot de passe de session par polkit) », non poussé. Reste
l'essai réel de l'utilisateur ci-dessus (action polkit à installer).

## Questions pour l'utilisateur

Aucune question bloquante. L'essai réel (installer l'action polkit, vrai mot de passe) est l'action de l'utilisateur : liste dans
« Actions de l'utilisateur (essai réel, avec le vrai mot de passe) » ci-dessus.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants :

1. **polkit plutôt que PAM** : le dialogue est celui du bureau (polkit-kde-agent), l'app ne voit jamais le mot de passe, rien de
   natif à ajouter (PAM depuis la JVM demanderait JNA ou le programme interne `unix_chkpwd`, et un dialogue de mot de passe dans
   l'app). Prix : une action polkit à installer (une fois, par `sudo`, puis par le paquet). Sans elle, les notes masquées ne
   s'ouvrent pas sur le PC (elles restent lisibles sur le téléphone) et masquer est refusé avec une explication. Un repli PAM avec
   un dialogue de l'app est possible si l'utilisateur préfère ne rien installer. Où : `lock/PolkitAuthenticator.kt`.
2. **Reverrouillage des notes masquées** : en quittant leurs écrans, fenêtre réduite, **2 minutes sans usage** de la fenêtre
   (Android : dès que l'app passe en arrière-plan ; sur un bureau, passer à une autre fenêtre un instant ne les reverrouille pas).
   Verrouillées pendant l'affichage, leurs écrans sont quittés (Android redemande sur place). Où : `NotesLock.HIDDEN_NOTES_IDLE_MILLIS`,
   `MainModel.leaveHiddenNotes`.
3. **Verrouillage de l'app** : désactivé par défaut (comme Android) ; délais « dès que la fenêtre est quittée », 1, **5 (défaut)**, 15
   min, 1 h « sans utilisation » (ni touche ni souris dans la fenêtre, quittée ou non) ; Android n'a pas de délai (il verrouille à
   l'extinction de l'écran). Où : `LockDelay`, `LockSettings`.
4. **Pas de dialogue automatique** à l'écran verrouillé : il s'ouvre au clic sur « Déverrouiller » (sinon le dialogue reviendrait à
   chaque retour sur la fenêtre). Où : `lock/LockScreen.kt`.

Mineurs :

5. **Activer le verrouillage demande le mot de passe**, le désactiver non (l'app est déjà ouverte). Où : `NotesLock.setAppLock`.
6. **Écran « Paramètres » provisoire** (section « Sécurité » seule) et entrée « Paramètres » du menu ⋮ activée, en attendant la 14.
7. Les options du verrouillage dans un petit fichier du dossier de données, `lock.properties` (pas dans la base).
8. **Lien vers une note masquée** : ouvert seulement quand les notes masquées sont déverrouillées ; sinon « note introuvable » (son
   existence n'est pas dite). `--open-note` d'une note masquée : refusé.
9. Deux actions polkit (`com.klaver.notes.show-hidden-notes`, `com.klaver.notes.unlock`) pour deux messages différents dans le
   dialogue ; `auth_self` aussi pour une session inactive ou distante (le mot de passe est demandé quoi qu'il arrive).
10. Écran des notes masquées : barre « Retour » + titre « Notes masquées », puis la pilule de recherche (avec « Affichage et tri », sans
    menu ⋮) ; puces « Archivées » / « Corbeille » toujours au-dessus de leurs notes (retouchées : retour), comme Android.
11. « Masquer » dans le menu ⋮ de la sélection (pas en icône), comme Android ; dans l'éditeur, après « Archiver ».
12. 18 chaînes PC ajoutées aux chaînes de Notes Android (anglais, français), bloc commenté.

