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

Cinq passages (2026-12-04 et 05) : tout le reste est validé ; le détail des retours est dans les anomalies A22 à A31 de
[21b](document-scanning/21b-essais-interface-android.md) et P6 à P16 de [21c](document-scanning/21c-essais-app-pc.md). Les lignes
`ConsumerBase … abandoned!` à la fermeture de la caméra sont attendues (bogue d'Android 17, `system_server` a les mêmes).

Format : **titre**, action, « → » résultat attendu.

## Avant de commencer

1. Config Pixel 7 :

   ```bash
   D=/tmp/notes-essai-manuel-fichiers && mkdir -p $D && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-13 $D/ && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-21 $D/ && printf 'Un fichier texte\n' > $D/notes.txt && head -c 3000 $D/essai-notes-13/essai13-scan.pdf > $D/abime.pdf && cp $D/essai-notes-21/page-paysage.jpg $D/ && ls -R $D && \
   export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug && \
   clear && echo "Prêt" && adb -s $PIXEL7_SERIAL logcat -T 1 --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'
   ```

2. Lancer l'app PC :

   ```bash
   export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-manuel --trial --sample-data"
   ```

## Téléphone (Pixel 7)

1. **Panneau du texte reconnu** (A30) : page ouverte d'un document, puis visionneuse d'un PDF joint (nom long) → texte reconnu replié ;
   le déplier, défiler du doigt n'importe où dans le panneau ; barre de défilement discrète (pages et panneau) ; « Page X of N »
   lisible malgré le nom long.
2. **Clavier fermé au scan** (A31) : clavier ouvert dans l'éditeur d'un document › « Add pages » › « Scan » → plus de clavier.

## PC

3. **Pas de numéro sur la page** (P14) : visionneuse d'un PDF (document et PDF joint) → aucun numéro posé sur la page.
4. **Taille du document et panneau** (P15) : fenêtre plein écran (21:9) ; ouvrir un document → la page ne dépasse pas la taille
   d'une page A4 ; bouton du zoom → pleine largeur ; texte reconnu replié ; tirer le bord du panneau de droite → il change de
   largeur.

## Les deux appareils

5. **Mesure de 20 pages en Wi-Fi** (P16) : app PC d'essai fermée ; `ping -c 20 $(adb -s $PIXEL7_SERIAL shell ip -4 -o addr show
   wlan0 | awk '{print $4}' | cut -d/ -f1)` → moins de 5 % perdus ; puis `cd ~/projects/android-apps/Notes && export
   JAVA_HOME=~/android-studio/jbr && scripts/sync-e2e.sh --build appairage document-20-pages` → appairage `ok`, recopier
   les deux lignes `MESURE`.

## Design

6. **Téléphone contre la maquette** : `! xdg-open ~/projects/android-apps/Notes/feat/document-scanning/design/maquette.html` ;
   écrans M1 à M11, sombre puis clair → noter ce qui gêne.
7. **PC contre la maquette** : écrans P1 à P7 → noter ce qui gêne.

Pas des écarts (décidé) : accent du thème, pas de ⋮ dans la revue, segments de couleur sans aperçu, un PDF importé = une place dans
la bande, recadrage toujours sombre, zoom du PC à la largeur (sans dépasser une A4 depuis P15), « Ask for the quality at each export » activé.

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
  n'a pas besoin d'être cité ; un point passé, le dire (« 6 : pas fait »).
- **Les deux mesures** du point 5 (ou « réseau pas sain » avec la perte du `ping`).
- **Ce qui gêne dans le design** (points 6 et 7), écran par écran.
- **Les réponses aux questions**, par leur numéro et la lettre choisie : « Q1 : A, Q2 : A, Q9 : B… », ou une phrase quand aucune
  lettre ne convient.
