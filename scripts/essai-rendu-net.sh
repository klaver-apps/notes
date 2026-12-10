#!/usr/bin/env bash
# Eye check of the rendering of the Linux app's window (sous-étape 24b): one variant per command,
# each on its own fresh trial folder (/tmp/notes-net-<variant>, trial note set, no network), with
# the JBR 21.0.11 of the package (the one from `mise`), otherwise Android Studio's.
#
#   scripts/essai-rendu-net.sh <variant> [notes-desktop options…]
#
#   0  no scaling (before 24b): X11 through XWayland at scale 1 (enlarged and blurry if KWin scales
#      X11 applications, small and sharp otherwise)
#   1  native Wayland (the JBR's WLToolkit, --window-system wayland): drawn ×2, shrunk by KWin, KWin
#      title bar; Compose drawn by the CPU in a Swing window (slow when large)
#   3  the default app: X11 through XWayland, content enlarged to the desktop scale (XSETTINGS) when
#      KDE lets X11 applications "scale themselves" (desktop setting, changed by the user, not by
#      this script); otherwise like 0
#
# Two variants can run at the same time (different folders) to compare them side by side.
# Quit with Ctrl+Q (closing the window leaves the app in the system tray). The log of each
# variant: /tmp/notes-net-<variant>/logs/notes-desktop.log.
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

# The package's JBR if `mise` has it (KWin title bar and drag and drop under Wayland)
jbr=$(ls -d "$HOME"/.local/share/mise/installs/java/jetbrains-21.0.11-* 2>/dev/null | head -1 || true)
script=$launcher
if [[ -n $jbr && -x $jbr/bin/java ]]; then
    script=$(mktemp "${TMPDIR:-/tmp}/notes-net-launcher.XXXXXX")
    trap 'rm -f "$script"' EXIT
    sed "s#exec '[^']*/bin/java'#exec '$jbr/bin/java'#" "$launcher" >"$script"
    chmod +x "$script"
fi

# A fresh trial folder every time (only if it carries the mark of a trial folder)
dir=/tmp/notes-net-$variant
if [[ -e $dir ]]; then
    if [[ -f $dir/.notes-trial ]]; then
        rm -rf "$dir"
    else
        echo "$dir existe sans être un dossier d'essai : rien n'est fait" >&2
        exit 1
    fi
fi

# Variant 3: is the KDE setting active? When active, the X screen has the real size of the screen
# (3440×1440) and Xft.dpi should be 96 × the scale (110); otherwise 2991×1252 and 96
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
