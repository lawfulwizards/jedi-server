#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

CONF="${JEDI_CONFIG:-jedi.properties}"
[ -f "$CONF" ] || { echo "no $CONF - copy jedi.properties.example" >&2; exit 1; }

conf_root="$(sed -n 's/^[[:space:]]*root[[:space:]]*=[[:space:]]*//p' "$CONF" | head -n1)"
raw="${1:-${JEDI_ROOT:-$conf_root}}"
[ -n "$raw" ] || { echo "no root configured" >&2; exit 1; }

norm="${raw%\"}"; norm="${norm#\"}"
norm="$(printf '%s' "$norm" | sed 's|\\|/|g')"
case "$norm" in
  [A-Za-z]:/*)
    if grep -qi microsoft /proc/version 2>/dev/null; then
      norm="/mnt/$(printf '%s' "${norm:0:1}" | tr 'A-Z' 'a-z')${norm:2}"
    fi ;;
esac
case "$norm" in "~") norm="$HOME" ;; "~/"*) norm="$HOME/${norm:2}" ;; esac
norm="${norm%/}"
export JEDI_ROOT="$norm"

[ -d "$JEDI_ROOT" ] || { echo "root=$JEDI_ROOT is not a directory" >&2; exit 1; }
echo "root: $JEDI_ROOT"

[ -x ./gradlew ] || { command -v gradle >/dev/null || { echo "no gradle" >&2; exit 1; }; gradle wrapper --gradle-version 8.9; }

./gradlew shadowJar --console=plain -q
exec java -jar build/libs/jedi-server-all.jar
