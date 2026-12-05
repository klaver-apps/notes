# Tests manuels : documents et scan

> Document de fin de la sous-étape 21 de [Documents et scan](document-scanning.md). Il rassemble **seulement ce qui reste à
> l'utilisateur** : ce qu'un agent n'a pas pu faire (vraie caméra, vrai papier, gestes réels, glisser-déposer, outils du bureau), le
> jugement du design et les questions à trancher.
>
> Sources : [21](document-scanning/21-essais-bout-en-bout.md) (liste finale), [21b](document-scanning/21b-essais-interface-android.md)
> (anomalies A…), [21c](document-scanning/21c-essais-app-pc.md) (anomalies P…), [21d](document-scanning/21d-conformite-maquette.md)
> ([écarts Android](document-scanning/21d-ecarts-android.md), [écarts PC](document-scanning/21d-ecarts-pc.md)),
> [20b](document-scanning/20b-credits-licences-apps.md). Entre parenthèses, après chaque point : son numéro dans la liste de 21 et
> l'anomalie ou l'écart qu'il revoit.

## Déjà fait

Quatre passages (2026-12-04 et 05) : tout le reste est validé ; le détail des retours est dans les anomalies A22 à A29 de
[21b](document-scanning/21b-essais-interface-android.md) et P6 à P13 de [21c](document-scanning/21c-essais-app-pc.md). Les lignes
`ConsumerBase … abandoned!` à la fermeture de la caméra sont attendues (bogue d'Android 17, `system_server` a les mêmes).

Format : **titre**, action, « → » résultat attendu.

## Avant de commencer

- **Pixel 7** : déverrouillé, branché au PC, sur le Wi-Fi du laptop ; accès à l'appareil photo permis (réglages rapides ›
  « Camera access » allumé ; il l'était au troisième passage de 21). Thème sombre au départ.
- **Une vraie feuille imprimée** (texte net, fond clair), sur une table bien éclairée, avec au moins **un mot rare** qui n'est que
  sur elle (par exemple « Ornithorynque » écrit à la main en gros), et si possible quelques lignes en anglais et en français.
- **App Notes installée sur le PC : fermée** pendant toute la liste (icône de la barre système › « Quit ») : l'app d'essai écoute
  sur le même port (47231).

Commandes, à copier dans l'ordre (dans Claude Code avec `!`, ou dans un terminal sans le `!`) :

1. Installer la dernière version sur le Pixel 7 (jamais sur le Pixel 9a : la série est donnée) :

   ```bash
   ! export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug
   ```

2. Copier les fichiers d'essai du Pixel 7 sur le PC (ceux de 21 dans `/tmp` ont été effacés), et fabriquer un fichier texte et un
   PDF abîmé :

   ```bash
   ! D=/tmp/notes-essai-manuel-fichiers && mkdir -p $D && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-13 $D/ && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-21 $D/ && printf 'Un fichier texte\n' > $D/notes.txt && head -c 3000 $D/essai-notes-13/essai13-scan.pdf > $D/abime.pdf && cp $D/essai-notes-21/page-paysage.jpg $D/ && ls -R $D
   ```

   → `essai-notes-13/` (`essai13-quittance.jpg`, `essai13-scan.pdf`, `essai13-texte.pdf`), `essai-notes-21/` (`page-paysage.jpg`,
   `rapport-60-pages-scanne.pdf`, `seite-deutsch.jpg`, `Document.pdf`), et à la racine `notes.txt`, `abime.pdf`, `page-paysage.jpg`.

3. Lancer l'app PC d'essai sur le dossier des passages précédents (`/tmp/notes-essai-manuel`, gardé : jeu d'exemple, documents
   glissés, appairé au Pixel 7 et à jour ; `--sample-data` n'y fait rien), dans un terminal à part (la commande rend la main
   quand on ferme la fenêtre) :

   ```bash
   ! export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-manuel --trial --sample-data"
   ```

4. Facultatif, pendant la partie téléphone, dans un autre terminal : le journal des erreurs de Notes → aucune ligne, sauf les
   trois lignes `ConsumerBase … abandonLocked: ConsumerBase is abandoned!` à chaque fermeture de la caméra, rien à son
   ouverture (Android 17, voir le point 1). À relancer si Notes a été réinstallée ou arrêtée (le journal suit le numéro du processus).

   ```bash
   adb -s $PIXEL7_SERIAL logcat -T 1 --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'
   ```

La commande pour tout effacer est à la fin (« Après les tests »).

## Téléphone (Pixel 7)

1. **Supprimer une page d'un PDF importé** (A28) : journal de la commande 4 ouvert ; revue d'un PDF importé › « Delete » → seule
   cette page part ; aucune ligne `Parse Document failed`.
2. **Aller à une page d'un PDF joint** (A29) : visionneuse d'un PDF joint, défiler jusqu'à la page 45 puis revenir en haut ; titre ›
   `45` › « Go » → la page 45 s'affiche nette tout de suite, sans fond gris.

## Les deux appareils

Wi-Fi du laptop : son envoi lâche sous charge (pilote `mt7921e`, économie d'énergie active par défaut). Si la synchro reste bloquée
(téléphone « Synchronising… », PC « 0% »), couper l'économie d'énergie du Wi-Fi puis réessayer (`powersave 0` pour revenir au
réglage d'avant) :

```bash
! nmcli con mod "<Wi-Fi de la maison>" 802-11-wireless.powersave 2 && nmcli con up "<Wi-Fi de la maison>"
```

3. **Synchro** (P12) : ne pas refaire l'appairage ; note « Essai synchro » créée sur le téléphone → sur le PC en quelques secondes ;
   la renommer sur le PC → renommée sur le téléphone. La supprimer.
4. **Documents du téléphone sur le PC** : colonne Documents du PC → « Essai manuel » (page 1, nombre de pages, « PDF ») ; recherche
   du mot rare → trouvé.
5. **Page ajoutée par le téléphone** : « Essai manuel » ouvert sur le PC ; sur le téléphone, scanner une page → elle apparaît dans
   l'onglet du PC.
6. **Notes masquées des deux côtés** : masquer « Essai manuel » sur le téléphone → sur le PC, seulement dans « Hidden notes » ›
   Documents ; réduire la fenêtre → reverrouillé. Démasquer → revenu des deux côtés.
7. **Réglages du PC vers le téléphone** : PC, Settings › Documents › « Default export quality » › High, puis « Export settings » ;
   `! adb -s $PIXEL7_SERIAL push <fichier>.json /sdcard/Download/` ; téléphone, « Import settings… » → « High ». Remettre
   « Balanced ».
8. **Mesure de 20 pages en Wi-Fi** : app PC d'essai fermée ; `! ping -c 20 $(adb -s $PIXEL7_SERIAL shell ip -4 -o addr show wlan0 |
   awk '{print $4}' | cut -d/ -f1)` → moins de 5 % perdus, sinon s'arrêter ; puis
   `! cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && scripts/sync-e2e.sh --build appairage document-20-pages`
   → recopier les deux lignes `MESURE`.

## Design

9. **Téléphone contre la maquette** : `! xdg-open ~/projects/android-apps/Notes/feat/document-scanning/design/maquette.html` ;
   écrans M1 à M11, sombre puis clair → noter ce qui gêne.
10. **PC contre la maquette** : écrans P1 à P7 → noter ce qui gêne.

Pas des écarts (décidé) : accent du thème, pas de ⋮ dans la revue, segments de couleur sans aperçu, un PDF importé = une place dans
la bande, recadrage toujours sombre, zoom du PC à la largeur, « Ask for the quality at each export » activé.

## Questions à trancher

Écarts à la maquette ou choix laissés ouverts. « Recommandation » : celle de l'agent qui a posé la question, quand il en a écrit une.

- **Q1 · Boutons secondaires en contour** (Q5 de 21b, MA2 ; PC : « Detect », « Whole image », « Left », « Right » du retravail) :
  la maquette les dessine en contour (fond transparent, bord gris) ; Ardoise n'a pas de bouton en contour, l'app met le bouton
  `Secondary` (plein gris). A : garder `Secondary` ; B : ajouter une variante « en contour » à Ardoise (Commons et PC, pour toutes
  les apps). Pas de recommandation écrite (le texte a déjà la couleur de la maquette, seul le fond diffère).
- **Q2 · Icône de la torche** (MA6) : A : contour, comme toutes les autres icônes (aujourd'hui) ; B : pleine, comme la maquette.
  Recommandation : A (la maquette a sans doute un défaut de dessin : c'est sa seule icône pleine).
- **Q3 · Éditeur d'un document** (MA15) : la maquette a un titre en gras, pas de puce « + Label », pas de bouton « Tт » (mise en forme)
  dans la barre du bas ; l'app reprend l'éditeur des notes. A : garder l'éditeur des notes ; B : suivre la maquette pour les
  documents ; C : pour les trois types. Pas de recommandation.
- **Q4 · Feuille « Add pages »** (MA16) : elle a la couleur de l'éditeur (se fond dans la page en sombre), la maquette la veut
  `raised` (blanche, ou gris levé en sombre) comme la feuille « New document ». A : garder la convention des feuilles de l'éditeur ;
  B : suivre la maquette. Pas de recommandation.
- **Q5 · Sélecteurs à segments** (MA17 : PDF | JPEG, Notes | Lists | Documents) : piste pleine grise (Ardoise) ou contour à
  séparateurs (maquette) ? A : garder Ardoise ; B : changer le composant (toutes les apps). Pas de recommandation.
- **Q6 · Écran des langues** (MA18) : groupes en cartes arrondies (comme l'écran « Devices ») ou lignes à plat (maquette) ?
  Recommandation : garder les cartes (parti pris d'Ardoise).
- **Q7 · Cadenas des notes masquées du téléphone** (MA22) : la maquette met un cadenas (verrouiller) dans la barre du haut ; vu au
  premier passage (point 11, validé sans dire s'il y a un cadenas). S'il manque : A : l'ajouter ; B : s'en passer. Pas de recommandation.
- **Q8 · Pastille du nombre de pages sur Android** (MA23) : légère (32 %, comme le badge des images des notes, choix de 08) ou
  sombre (64 %, comme la maquette et comme le PC depuis MP4) ? Pas de recommandation (la décision de 08 a été prise par l'agent).
- **Q9 · Refus « mettez à jour » de la synchro** (MA21 et MP16, les deux apps) : la maquette (M11, P7) a un bandeau `warning` « Mettez à
  jour Notes sur … » avec « Rien n'est perdu… », et l'état « À mettre à jour » dans le menu du PC ; les apps n'ont qu'une ligne de
  texte (« Update Notes on the other device to synchronise », choix 6 de 06) et « To check » dans le menu. A : faire le bandeau et l'état sur les deux apps ; B : garder les messages actuels. Pas de
  recommandation.
- **Q10 · Document épinglé sur le PC** (MP18) : épingle pleine sur une pastille d'accent (maquette) ou icône « Unpin » sans pastille
  (éditeur des notes du PC, aujourd'hui) ? Pas de recommandation.
- **Q11 · Menu replié du PC avec un onglet ouvert** (MP19) : entrée Documents surlignée, sans étiquettes (maquette P6), ou menu replié
  actuel (bouton « colonne » avec son badge, étiquettes listées, commun aux notes) ? Pas de recommandation.
- **Q12 · Notes masquées du PC** (MP20) : documents mêlés aux notes sans onglets (maquette P7, comme la réponse Q6 du design) ou onglets
  Notes | Lists | Documents (aujourd'hui) ? Et faut-il le bouton « Lock » de l'en-tête de la maquette ? Pas de recommandation.
- **Q13 · Liste des documents du PC** (MP21) : pleine largeur (maquette) ou centrée à 640 dp comme l'écran Notes (aujourd'hui) ? Pas
  de recommandation.
- **Q14 · Séparateurs Ardoise de Commons à reporter sur le PC** (`:desktop:checkArdoiseSources` rouge depuis les commits de Commons
  `2be9c188d` et `c628f3c51`, « Ardoise separators », d'une autre session) : A : un agent de ce chantier reporte le changement sur
  les composants du PC puis lance `:desktop:updateArdoiseSources` (en y prenant aussi `ArdoiseButton.kt` et `ArdoiseFeedback.kt` de
  `d5c30fab8`, que le PC suit déjà) ; B : la session qui a fait ces commits s'en charge ; C : plus tard, la tâche reste rouge. Pas
  de recommandation.
- **Q15 · `backup-e2e.sh --reset-phone`** (Q2 de 21) : refusé aux agents (il fait `pm clear` sur le Pixel 7). A : tu le lances toi-même
  à la fin (commande dans « Après les tests ») ; B : on s'en passe (ces essais ont passé en 07, le code des sauvegardes n'a pas changé
  depuis). Recommandation : A, facultatif.
- **Q16 · Titre d'un import mêlé** (21c, vu au point 67) : le document prend le nom du premier fichier donné, même s'il est laissé de
  côté (« notes.txt »), comme sur Android. A : garder ; B : prendre le premier fichier importé. Pas de recommandation.
- **Q17 · Adresse du code source** (20b) : `Credits.SOURCE_URL` est vide, donc l'écran « Credits and licences » n'a pas de ligne
  « Source code ». À remplir avant de publier l'app : quelle adresse, et quand ?

Les « Choix à vérifier avec l'utilisateur en fin d'étape » des sous-étapes 04 à 21 seront présentés par la revue finale (22).

## Après les tests

1. Fermer l'app PC d'essai, puis vérifier que le PDF ouvert dans Okular au premier passage (et au point 6) est effacé → rien ne s'affiche (ou « No such file ») :

   ```bash
   ! ls -R $XDG_RUNTIME_DIR/com.klaver.notes/
   ```

2. Sur le téléphone : ⋮ › Settings › Synchronisation › Devices › le PC d'essai › « Forget » (s'il est encore là). Supprimer les
   documents d'essai si tu le souhaites (« Essai manuel », « essai13-quittance »…).
3. Effacer les dossiers d'essai :

   ```bash
   ! rm -rf /tmp/notes-essai-manuel /tmp/notes-essai-manuel-fichiers /tmp/notes-essai-manuel-copie-p12
   ```

4. Facultatif (Q15) : les essais de sauvegarde qui remettent Notes à neuf sur le Pixel 7 (il les remet ensuite dans l'état de
   départ, sans les appairages) :

   ```bash
   ! cd ~/projects/android-apps/Notes && scripts/backup-e2e.sh --reset-phone
   ```

5. Relancer l'app Notes installée sur le PC.

## Comment répondre

- **Les numéros qui diffèrent**, avec ce qui a été vu (« 4 : le badge est décalé de 2 cm vers la droite »). Un point qui va
  n'a pas besoin d'être cité ; un point passé, le dire (« 9 : pas fait »).
- **Les deux mesures** du point 8 (ou « réseau pas sain » avec la perte du `ping`).
- **Ce qui gêne dans le design** (points 9 et 10), écran par écran.
- **Les réponses aux questions**, par leur numéro et la lettre choisie : « Q1 : A, Q2 : A, Q9 : B… », ou une phrase quand aucune
  lettre ne convient.
