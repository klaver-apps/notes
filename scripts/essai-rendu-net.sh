#!/usr/bin/env bash
# Essai à l'œil du rendu de la fenêtre de l'app PC (sous-étape 24b) : une variante par commande,
# chacune sur son propre dossier d'essai neuf (/tmp/notes-net-<variante>, jeu de notes d'essai,
# sans réseau), avec le JBR 21.0.11 du paquet (celui de `mise`), sinon celui d'Android Studio.
#
#   scripts/essai-rendu-net.sh <variante> [options de notes-desktop…]
#
#   0  sans échelle (avant la 24b) : X11 par XWayland à l'échelle 1 (agrandie et floue si KWin agrandit
#      les applications X11, petite et nette sinon)
#   1  Wayland natif (WLToolkit du JBR, --window-system wayland) : dessinée ×2, réduite par KWin, barre
#      de titre de KWin ; Compose dessiné par le processeur dans une fenêtre Swing (lent en grand)
#   3  l'app par défaut : X11 par XWayland, contenu agrandi à l'échelle du bureau (XSETTINGS) quand KDE
#      laisse les applications X11 « se mettre à l'échelle elles-mêmes » (réglage du bureau, changé
#      par l'utilisateur, pas par ce script) ; sinon comme la 0
#
# Deux variantes peuvent tourner en même temps (dossiers différents) pour les comparer côte à
# côte. Quitter avec Ctrl+Q (fermer la fenêtre laisse l'app dans la barre système). Le journal
# de chaque variante : /tmp/notes-net-<variante>/logs/notes-desktop.log.
set -euo pipefail

cd "$(dirname "$0")/.."
variant=${1:-}
shift || true

case "$variant" in
    0) args=(--window-system x11 --ui-scale 1) ;;
    1) args=(--window-system wayland) ;;
    3) args=(--window-system x11) ;;
    *)
        sed -n '2,18p' "$0" | sed 's/^# \{0,1\}//'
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

# Variante 3 : le réglage de KDE est-il actif ? Actif, l'écran X a la taille réelle de l'écran
# (3440×1440) et Xft.dpi devrait valoir 96 × l'échelle (110) ; sinon 2991×1252 et 96
if [[ $variant == 3 ]] && command -v xdpyinfo >/dev/null; then
    screen=$(xdpyinfo | awk '/dimensions:/ {print $2}')
    dpi=$(xrdb -query 2>/dev/null | awk '/Xft.dpi/ {print $2}')
    echo "Écran X : $screen, Xft.dpi : ${dpi:-?}"
    if [[ ${dpi:-96} == 96 ]]; then
        echo "Attention : KWin agrandit encore les applications X11 (réglage pas actif, ou pas encore" >&2
        echo "pris en compte : rouvrir la session) ; la variante 3 sera comme la 0." >&2
    fi
fi

echo "Variante $variant : ${args[*]} (JVM : ${jbr:-$JAVA_HOME}) ; quitter avec Ctrl+Q"
"$script" --data-dir "$dir" --trial --sample-data --no-sync "${args[@]}" "$@"
