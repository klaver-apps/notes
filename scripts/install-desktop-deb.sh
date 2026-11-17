#!/usr/bin/env bash
# Construit le paquet .deb de l'app PC à partir du dépôt actuel, puis l'installe avec apt
# (sudo demandé par apt). À lancer soi-même : jamais par un agent (installation du paquet).
#
# Usage : scripts/install-desktop-deb.sh [--no-build] [--no-quit]
#   --no-build  installe le dernier .deb déjà construit, sans relancer Gradle
#   --no-quit   ne ferme pas l'app en cours avant l'installation
set -euo pipefail

build=1
quit=1
for arg in "$@"; do
  case "$arg" in
    --no-build) build=0 ;;
    --no-quit) quit=0 ;;
    -h | --help)
      sed -n '2,8p' "$0" | sed 's/^# \{0,1\}//'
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
  # JDK d'Android Studio pour Gradle ; le paquet cherche seul le JDK avec jlink/jpackage (mise),
  # ou NOTES_PACKAGE_JDK s'il est défini.
  export JAVA_HOME="${JAVA_HOME_GRADLE:-$HOME/android-studio/jbr}"
  echo "==> Construction du paquet (./gradlew :desktop:packageDebian)"
  ./gradlew :desktop:packageDebian
fi

# Le plus récent des .deb construits (la version est celle d'`app.versionName`)
deb="$(ls -t desktop/build/package/notes-desktop_*_amd64.deb 2>/dev/null | head -n 1 || true)"
if [ -z "$deb" ]; then
  echo "Aucun .deb dans desktop/build/package/ (lancer sans --no-build)." >&2
  exit 1
fi
deb="$root/$deb"
echo "==> Paquet : $deb"
dpkg-deb --field "$deb" Package Version

# Fermer l'app en cours (sans toucher à rien d'autre) pour que les fichiers soient remplacés proprement
if [ "$quit" = 1 ] && command -v notes-desktop > /dev/null 2>&1; then
  echo "==> Fermeture de l'app en cours"
  notes-desktop --control quit > /dev/null 2>&1 || true
fi

# --reinstall : réinstalle aussi quand la version est la même que celle déjà installée
echo "==> Installation (sudo apt install)"
sudo apt install --reinstall -y "$deb"

echo "==> Installé : $(dpkg-query -W -f='${Package} ${Version}\n' notes-desktop)"
