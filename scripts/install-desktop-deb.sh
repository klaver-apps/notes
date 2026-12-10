#!/usr/bin/env bash
# Builds the .deb package of the Linux app from the current repository, then installs it with apt
# (sudo asked by apt). To be run by yourself: never by an agent (package installation).
#
# The running app is closed before the installation, then restarted after, as it was (with its
# window, or only in the system tray).
#
# Usage: scripts/install-desktop-deb.sh [--no-build] [--no-quit] [--no-restart]
#   --no-build    installs the latest .deb already built, without running Gradle again
#   --no-quit     does not close the running app before the installation (nor restart it)
#   --no-restart  closes the running app but does not restart it after the installation
set -euo pipefail

build=1
quit=1
restart=1
for arg in "$@"; do
  case "$arg" in
    --no-build) build=0 ;;
    --no-quit) quit=0 ;;
    --no-restart) restart=0 ;;
    -h | --help)
      sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "Option inconnue : $arg" >&2
      exit 2
      ;;
  esac
done

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root"

if [ "$build" = 1 ]; then
  # Android Studio's JDK for Gradle; the package finds the JDK with jlink/jpackage by itself (mise),
  # or NOTES_PACKAGE_JDK if it is set.
  export JAVA_HOME="${JAVA_HOME_GRADLE:-$HOME/android-studio/jbr}"
  echo "==> Construction du paquet (./gradlew :desktop:packageDebian)"
  ./gradlew :desktop:packageDebian
fi

# The most recent of the built .deb files (the version is the one of `app.versionName`)
deb="$(ls -t desktop/build/package/notes-desktop_*_amd64.deb 2>/dev/null | head -n 1 || true)"
if [ -z "$deb" ]; then
  echo "Aucun .deb dans desktop/build/package/ (lancer sans --no-build)." >&2
  exit 1
fi
deb="$root/$deb"
echo "==> Paquet : $deb"
dpkg-deb --field "$deb" Package Version

# Close the running app (without touching anything else) so that the files are replaced cleanly,
# noting whether it was running and whether its window was open, to restart it the same way after
was_running=0
had_window=0
if [ "$quit" = 1 ] && command -v notes-desktop > /dev/null 2>&1; then
  if status="$(notes-desktop --control "window status" 2> /dev/null)"; then
    was_running=1
    if printf '%s' "$status" | grep -q '"window": *true'; then
      had_window=1
    fi
    echo "==> Fermeture de l'app en cours"
    notes-desktop --control quit > /dev/null 2>&1 || true
    # Wait until it has really stopped (data folder released), 15 s at most
    for _ in $(seq 30); do
      notes-desktop --control ping > /dev/null 2>&1 || break
      sleep 0.5
    done
  fi
fi

# --reinstall: also reinstalls when the version is the same as the one already installed
echo "==> Installation (sudo apt install)"
sudo apt install --reinstall -y "$deb"

echo "==> Installé : $(dpkg-query -W -f='${Package} ${Version}\n' notes-desktop)"

# Restart the app if it was running before, detached from the terminal: with its window if it was
# open, otherwise in the system tray only (--background, as at session startup)
if [ "$was_running" = 1 ] && [ "$restart" = 1 ]; then
  if [ "$had_window" = 1 ]; then
    echo "==> Relance de l'app (avec sa fenêtre)"
    setsid -f notes-desktop > /dev/null 2>&1 < /dev/null
  else
    echo "==> Relance de l'app (barre système)"
    setsid -f notes-desktop --background > /dev/null 2>&1 < /dev/null
  fi
fi
