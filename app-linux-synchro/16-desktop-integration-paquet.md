# 16 Intégration au bureau et paquet

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 07, 09. Statut : tableau de la spec.

## Objectif

L'app PC s'intègre à KDE Plasma : icône dans la barre système, fenêtre qui se ferme sans arrêter la synchro (l'app continue en fond),
une seule instance, lancement au démarrage de la session (préparé, posé par l'utilisateur), fichier `.desktop` et icône, et un paquet
installable.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Synchro attendue », « Règles communes » (règles 1, 2 et 5)
3. Ce fichier, puis les notes du sous-agent de la [02](02-squelettes-shared-desktop.md) (mode sans fenêtre) et de la
   [07](07-synchro-bidirectionnelle.md)

## Contexte utile

- Plasma 6 sous Wayland : l'icône de la barre système de Compose (AWT `SystemTray`) peut mal fonctionner ; le standard de KDE est
  StatusNotifierItem par D-Bus. À évaluer.
- Règle 2 : rien dans `~/.config/autostart` ni `~/.local/share/applications` sans l'accord de l'utilisateur ; préparer les fichiers et les
  commandes, l'utilisateur les pose.
- Format de paquet à choisir et justifier (AppImage, `.deb`, Flatpak…) ; la construction du paquet ne l'installe pas.
- Une option des réglages pour le démarrage automatique passe par le point d'extension de la 14.

## Tâches

1. Icône dans la barre système (ouvrir, nouvelle note, état de la synchro, quitter).
2. Fermeture de la fenêtre sans arrêt de la synchro ; une seule instance (un second lancement ouvre la fenêtre existante).
3. Fichier `.desktop`, icône de l'app (depuis les ressources du projet ou de Commons, pas une copie modifiée à la main), fichier de
   démarrage automatique.
4. Paquet construit par Gradle.
5. Tests de ce qui est testable ; essai réel de l'icône dans la barre système (puis arrêt de l'app).

## Hors périmètre

Le fonctionnement de la synchro elle-même (07).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert.
- Le paquet se construit ; son contenu est listé dans les notes.
- L'app lancée puis fenêtre fermée : le processus reste et la synchro avec le Pixel 7 fonctionne encore (essai de la 07 rejoué).

## Actions de l'utilisateur

En fin d'étape, donner les commandes pour installer le paquet et poser le démarrage automatique, puis une liste numérotée : redémarrer la
session, constater l'icône dans la barre système, modifier une note sur le Pixel 7, la retrouver sur le PC.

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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
