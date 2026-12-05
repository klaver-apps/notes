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

## Premier passage (2026-12-04)

Numéros de ce premier passage (la liste ci-dessous est renumérotée).

- **Validés, retirés de la liste** : téléphone 1 à 13 (torche, disposition de la caméra, détection, prise de vue, lignes passagères,
  vrai papier, fermeture aussitôt, gestes à deux doigts, couleur de la page, couleurs des boutons, document masqué, langues, envoi du
  PDF) ; PC 14 (sélecteur de fichiers), 17 (Okular), 18 (gros PDF : la page est grise un très court instant au défilement rapide, « pas
  gênant », gardé tel quel), 19 (barre du mode édition, hors métadonnées), 21 (fenêtre étroite et thème sombre, hors barre d'onglets).
- **Retours, en correction** (puis à refaire ci-dessous) : **A22** erreurs du journal à la fermeture de la caméra (point 4) ; **A23** page
  ouverte : outils cachés, bouton « Edit » qui ouvre la revue sur cette page (demande) ; **P6** glisser-déposer depuis Dolphin refusé
  (points 15, 16, 20 non faits) ; **P7** barre d'onglets du PC sans défilement (point 21) ; **P8** métadonnées (auteur « ImageMagick ») dans
  les PDF et les images exportés (point 19).
- Point 2 : la bande noire en haut de la caméra est gardée (pas de demande d'aperçu plein écran).

## Deuxième passage (2026-12-05)

Numéros du deuxième passage (avant cette renumérotation).

- **Validés, retirés** : 5 (un seul message pour un import mêlé), 6 (aucune métadonnée dans les exports, PC et téléphone) ; 3, 4 et 7
  marchent (glisser-déposer accepté, copie, défilement des onglets) et restent pour les retours ci-dessous.
- **Retours, en correction** : **A24** lignes `ConsumerBase` aussi à l'ouverture de la caméra (point 1) ; **A25** bouton « Edit » dans
  la barre du haut, à gauche de « partager » (point 2) ; **P9** « Delete » sur une page de PDF importé supprime tout le PDF et laisse
  un document vide → ne supprimer que la page, PC et Android (point 3) ; **P10** et **A26** visionneuse de Notes pour un PDF joint à
  une note, PC et Android, et icône du PDF déformée (point 4) ; **P11** couleur de la note, plus foncée, dans les onglets inactifs
  (point 7).

## Troisième passage (2026-12-05)

Numéros du troisième passage (avant cette renumérotation).

- **Validés, retirés** : 2 (« Edit » dans la barre du haut), 3 partie PC (supprimer une page d'un PDF importé), 4 (visionneuse des PDF
  joints, PC et téléphone), 5 (couleur des onglets).
- **Point 1, clos** (A22, A24) : les trois lignes `ConsumerBase … abandonLocked: ConsumerBase is abandoned!` à « Finish » restent ; elles
  viennent d'Android 17 et non de Notes : `system_server` lui-même (pid 1328) écrit la même ligne à chaque fermeture de ses propres
  `ImageReader` (`ImageReader-648x1440f1m1-1328-130`, relevé du 2026-12-05 à 14:06) ; la double liaison de la caméra à l'ouverture
  (A24) est corrigée, plus aucune ligne à l'ouverture.
- **Retours, en correction** : **P12** la synchro reste bloquée après l'appairage (point 6, les points 7 à 10 en dépendent) ; **P13** et
  **A27** taper un numéro de page pour y aller dans les visionneuses (point 4, demande).
- Point 3, partie téléphone : pas encore faite (ci-dessous, point 1).

Ordre : à faire d'une traite, dans l'ordre. Le Pixel 7 et l'app PC sont en anglais : les libellés sont ceux que l'app affiche. Pour
chaque point : l'action, puis « → » le résultat attendu. **Les points 2 et 3 revoient les retours du troisième passage** (P13, A27 ; P12, qui venait du réseau : voir le point 3) ; le point 1 peut se faire tout de suite.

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

1. **Supprimer une page d'un PDF importé, sur le téléphone** (P9, demande ; 21 : 95 ; validé sur le PC) : ouvrir un document qui a
   un PDF importé (sinon « Add pages » › « PDF file » › `essai13-scan.pdf` de `Download/essai-notes-13/`), toucher son bloc › le
   crayon → la revue sur le PDF : la pastille dit « 1 / N » ; faire défiler les pages du PDF vers le haut → la pastille suit la page
   la plus visible (« 2 / N »…) ; « Delete » → « Delete this page? » → **seule cette page part** (N – 1 pages, le nom du PDF garde
   ses pages « 1 to … » moins une) ; sur la dernière page du PDF, « Delete » retire le PDF. Si le PC est appairé et la synchro
   marche (point 3) : le même document y a aussitôt le PDF d'une page de moins.

## PC et téléphone

2. **Aller à une page en tapant son numéro** (P13, A27, demande ; 21c, 21b) :
   - **PC, lecteur d'un document** : Documents › « Contrat d'assurance » (4 pages) → en bas à droite du lecteur, « Page 1 of 4 »
     à gauche du zoom ; le survoler → bulle « Go to page (Ctrl+G) » ; cliquer dessus → un petit champ encadré « Page [1] of 4 »,
     le 1 sélectionné ; taper `3`, Entrée → les pages défilent jusqu'à la page 3, « Page 3 of 4 ». Des lettres ne s'écrivent
     pas, ni plus d'un chiffre ici. Ctrl+G → le champ s'ouvre ; `9`, Entrée → la page 4 (la dernière) ; Ctrl+G, `2`, Échap → le
     champ se ferme, rien ne bouge ; Ctrl+G puis un clic sur la page → le champ se ferme aussi.
   - **PC, mode édition** : « Edit pages » (le crayon en bas à gauche) → « Page 1 of 4 » à gauche du zoom, sous la grande page ;
     Ctrl+G, `3`, Entrée → la page 3 est choisie dans la bande (entourée) et montrée en grand, « Page 3 of 4 ». « Done ».
   - **PC, PDF joint à une note** : une note (par exemple « Bivouac : matériel ») › « Attach… » › « Attach file » ›
     `rapport-60-pages-scanne.pdf` (de `/tmp/notes-essai-manuel-fichiers/essai-notes-21/`) ; un clic sur sa pastille → la
     visionneuse, « Page 1 of 60 » en haut à droite ; clic dessus, `45`, Entrée → la page 45, « Page 45 of 60 » ; Ctrl+G, Échap
     → le champ se ferme et **la visionneuse reste** ; Échap encore → la visionneuse se ferme.
   - **Téléphone, PDF joint à une note** : une note › « + » de la barre du bas › « Attach file » › `rapport-60-pages-scanne.pdf`
     de `Download/essai-notes-21/` ; toucher sa pastille → la visionneuse, le nom et « Page 1 of 60 » en haut ; toucher ce titre
     → dialogue « Go to page », « Page 1 of 60 » au-dessus du champ, le 1 sélectionné, clavier des chiffres ; taper `70`, « Go »
     → « Enter a number from 1 to 60 » en rouge sous le champ, le dialogue reste ; `45`, « Go » (ou la touche de validation du
     clavier) → le dialogue se ferme, la page 45 en haut, « Page 45 of 60 » ; toucher le titre, « Cancel » → rien ne bouge.
   - **Téléphone, page ouverte d'un document** : un document qui a des pages scannées et un PDF importé (celui du point 1, sinon
     « Add pages » › « PDF file » › `essai13-scan.pdf`) ; toucher une page scannée → « Page 1 of N » en haut ; toucher ce titre →
     « Go to page » ; le numéro d'une page du PDF (par exemple la 2e page du PDF), « Go » → la page ouverte passe au PDF, titre
     « essai13-scan.pdf · pages … », et sa colonne a défilé jusqu'à cette page ; toucher le titre → le dialogue dit « Page X of
     N » avec X la page du PDF montrée ; le numéro de la dernière page, « Go » → elle est montrée, « Page N of N ».

## Les deux appareils

3. **Synchro des deux appareils** (P12 ; 21 : 97) : **ne pas refaire l'appairage**. Celui du troisième passage est gardé, et l'agent
   a fini la première synchro : le PC d'essai et le téléphone sont à jour l'un de l'autre (46 notes de chaque côté). P12 n'était
   pas un défaut de Notes : la première synchro après l'appairage envoie environ 50 Mo dans chaque sens (jeu d'exemple, PDF de
   60 pages, documents glissés), et l'**envoi du laptop par le Wi-Fi lâche sous charge** (75 % de `ping` perdus pendant un envoi
   brut, 50 Mo pas passés en 2 min ; le téléphone vers le laptop : 30 Mo en 1 s). La synchro était coupée toutes les minutes et
   aurait fini au bout de 8 min ; par le câble, la même prend 16 s. Les petits changements des points 4 à 7 passent en quelques
   secondes. Lancer l'app PC d'essai (commande 3 de « Avant de commencer »), garder Notes ouverte sur le téléphone, puis :
   - PC, Settings › Synchronisation › Devices → « Pixel 7 » dit à jour ; téléphone, ⋮ › Settings › Synchronisation › Devices
     → le PC (« laptop ») dit à jour, en quelques secondes ;
   - sur le téléphone, une note neuve « Essai synchro » → elle est dans la colonne Notes du PC en quelques secondes ; sur le PC,
     changer son titre en « Essai synchro PC » → le téléphone le montre aussitôt. La supprimer ensuite.

   Si un écran « Devices » reste sans dire « à jour » plus d'une minute (ou montre un pourcentage de fichier qui ne bouge pas),
   mesurer l'envoi du laptop pendant ce temps, dans un autre terminal (envoi brut de 20 Mo vers le téléphone ; le téléphone
   écoute le temps de la mesure) :

   ```bash
   ! IP=$(adb -s $PIXEL7_SERIAL shell ip -4 -o addr show wlan0 | awk '{print $4}' | cut -d/ -f1); (adb -s $PIXEL7_SERIAL shell 'timeout 40 nc -l -p 47400 > /dev/null' &); sleep 2; (ping -c 30 -i 0.5 $IP | tail -2 &); time (head -c 20000000 /dev/zero | timeout 30 nc -q 2 $IP 47400)
   ```

   → sur un réseau sain : quelques secondes et moins de 5 % de paquets perdus. Plus de 20 s, ou plus de 20 % perdus : c'est le
   réseau, le dire dans la réponse (avec les deux chiffres), et refaire le point plus tard ou sur un autre Wi-Fi.

4. **Documents du téléphone dans la colonne du PC** (21 : 63, partie non vue) : Documents du PC → « Essai manuel » et les autres
   documents du téléphone, avec la page 1, le nombre de pages, « PDF » quand il y en a un ; bascule en liste → une ligne par
   document. Ouvrir « Essai manuel » → ses pages ; son texte reconnu dans le panneau ; la recherche du PC trouve le mot rare.
5. **Page ajoutée par le téléphone, onglet du PC ouvert** (21 : 99, partie non vue) : laisser « Essai manuel » ouvert sur le PC ;
   sur le téléphone, « Add pages » › « Scan », une photo, « Finish · 1 », « Done » → la page apparaît dans l'onglet du PC sans le
   fermer, en quelques secondes.
6. **Notes masquées des deux côtés** (21 : 104, parties non vues) : sur le téléphone, masquer « Essai manuel » (⋮ › « Hide ») ; sur
   le PC, menu de gauche › « Hidden notes », mot de passe de la session › onglet Documents → « Essai manuel » y est, et nulle part
   ailleurs (Documents, recherche). Ouvrir « Carnet de santé de Moka », puis réduire la fenêtre → au retour, les notes masquées
   sont reverrouillées et son onglet est fermé. Dans les notes masquées du PC › Documents, « Import… » › `page-paysage.jpg` →
   un document masqué ; sur le téléphone il est dans Settings › « Hidden notes » › Documents. Démasquer les deux (⋮ › « Unhide »
   de chaque côté) → listés de nouveau des deux côtés.
7. **Réglages du PC importés sur le téléphone** (21 : 105, partie non vue) : PC, Settings › Documents › « Default export quality »
    › High ; Settings › « Export settings » → un fichier `.json` ; le pousser sur le téléphone :

    ```bash
    ! adb -s $PIXEL7_SERIAL push <fichier exporté>.json /sdcard/Download/
    ```

    Téléphone, Settings › « Import settings… » › ce fichier → Settings › Documents › « Default export quality » dit « High ».
    Remettre « Balanced » des deux côtés.

8. **Mesure du document de 20 pages en Wi-Fi** (06 et 21 : à refaire sur un réseau sain) : fermer d'abord l'app PC d'essai (et
    garder celle du PC installée fermée). Contrôle du réseau → moins de 5 % de paquets perdus (sinon, ne pas lancer la mesure et le
    dire) :

    ```bash
    ! ping -c 20 $(adb -s $PIXEL7_SERIAL shell ip -4 -o addr show wlan0 | awk '{print $4}' | cut -d/ -f1)
    ```

    Puis la mesure (environ 5 min ; le script appaire un PC d'essai à lui, puis l'oublie et range) :

    ```bash
    ! cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && scripts/sync-e2e.sh --build appairage document-20-pages
    ```

    → toutes les lignes `ok`, et deux lignes `MESURE téléphone → PC : … s` et `MESURE PC → téléphone : … s` à recopier dans ta
    réponse. Repère : par le câble, 12 s et 9 s de synchro (38 s et 9 s avec la création).

## Design

9. **Écrans du téléphone contre la maquette** : ouvrir la maquette (`! xdg-open
~/projects/android-apps/Notes/feat/document-scanning/design/maquette.html`) et comparer, en sombre puis en clair, les
    écrans M1 à M11 : M1 onglet Documents et feuille « New document », M2 caméra, M3 recadrage avec loupe, M4 revue des pages, M5
    éditeur (bande des pages, page ouverte, feuille « Add pages »), M6 Export (menu « Quality » ouvert compris), M7 « Text
    recognition languages », M8 Settings › Documents et le dialogue « Default export quality », M9 document vide et PDF importé, M10
    lignes sous les pages et lecture du texte, M11 caméra refusée, langue en échec, notes masquées. Noter ce qui gêne (espacement,
    couleurs, libellés, tailles, ce qui manque).
10. **Écrans du PC contre la maquette** : P1 menu et colonne Documents (grille et liste), P2 visionneuse en lecture et en édition,
    P3 « Rework page » (Edit pages › une page scannée › Entrée), P4 import et dépôt, P5 dialogue « Export as PDF » et Settings ›
    Documents, P6 fenêtre étroite, P7 états (document vide, PDF importé, notes masquées, appareils). Noter ce qui gêne.

Ne sont pas des écarts (décisions déjà prises, inutile de les signaler) : l'accent suit celui du thème (la maquette est en menthe) ;
pas de menu ⋮ dans la revue ni la page ouverte ; segments de couleur sans aperçu ; un PDF importé tient une seule place dans la
bande ; libellé « Search your documents » ; poids par page 200 / 400 / 800 kB ; recadrage toujours sombre ; zoom du PC ajusté à la
largeur ; « Ask for the quality at each export » activé par défaut (détail : « Conforme à une décision » de
[21d-ecarts-android.md](document-scanning/21d-ecarts-android.md) et [21d-ecarts-pc.md](document-scanning/21d-ecarts-pc.md)).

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
