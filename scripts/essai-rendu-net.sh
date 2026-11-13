#!/usr/bin/env bash
# Essai à l'œil du rendu de la fenêtre de l'app PC (sous-étape 24b) : une variante par commande,
# chacune sur son propre dossier d'essai neuf (/tmp/notes-net-<variante>, jeu de notes d'essai,
# sans réseau), avec le JBR 21.0.11 du paquet (celui de `mise`), sinon celui d'Android Studio.
#
#   scripts/essai-rendu-net.sh <variante> [options de notes-desktop…]
#
#   0  actuelle : X11 par XWayland, à l'échelle 1, agrandie ×1,15 par KWin (floue)
#   1  Wayland natif (WLToolkit du JBR) : dessinée ×2, réduite à ×1,15 par KWin, barre de titre de
#      KWin ; Compose dessiné par le processeur dans une fenêtre Swing
#   3  X11 par XWayland, contenu agrandi par l'app (--ui-scale 1.15) : nette seulement si KDE laisse
#      les applications X11 « se mettre à l'échelle elles-mêmes » (réglage du bureau, changé par
#      l'utilisateur, pas par ce script) ; sinon trop grande et floue
#
# Deux variantes peuvent tourner en même temps (dossiers différents) pour les comparer côte à
# côte. Quitter avec Ctrl+Q (fermer la fenêtre laisse l'app dans la barre système). Le journal
# de chaque variante : /tmp/notes-net-<variante>/logs/notes-desktop.log.
set -euo pipefail

cd "$(dirname "$0")/.."
variant=${1:-}
shift || true

case "$variant" in
    0) args=(--window-system x11) ;;
    1) args=(--window-system wayland) ;;
    3) args=(--window-system x11 --ui-scale 1.15) ;;
    *)
        sed -n '2,17p' "$0" | sed 's/^# \{0,1\}//'
        exit 2
        ;;
esac

export JAVA_HOME=${JAVA_HOME:-$HOME/android-studio/jbr}
launcher=desktop/build/launcher/notes-desktop
if [[ ! -x $launcher ]]; then
    ./gradlew -q :desktop:launcher
fi

# Le JBR du paquet si `mise` l'a (barre de titre de KWin et glisser-déposer sous Wayland)
jbr=$(ls -d "$HOME"/.local/share/mise/installs/java/jetbrains-21.0.11-* 2>/dev/null | head -1 || true)
script=$launcher
if [[ -n $jbr && -x $jbr/bin/java ]]; then
    script=$(mktemp "${TMPDIR:-/tmp}/notes-net-launcher.XXXXXX")
    trap 'rm -f "$script"' EXIT
    sed "s#exec '[^']*/bin/java'#exec '$jbr/bin/java'#" "$launcher" >"$script"
    chmod +x "$script"
fi

# Un dossier d'essai neuf à chaque fois (seulement s'il porte la marque d'un dossier d'essai)
dir=/tmp/notes-net-$variant
if [[ -e $dir ]]; then
    if [[ -f $dir/.notes-trial ]]; then
        rm -rf "$dir"
    else
        echo "$dir existe sans être un dossier d'essai : rien n'est fait" >&2
        exit 1
    fi
fi

echo "Variante $variant : ${args[*]} (JVM : ${jbr:-$JAVA_HOME}) ; quitter avec Ctrl+Q"
"$script" --data-dir "$dir" --trial --sample-data --no-sync "${args[@]}" "$@"
