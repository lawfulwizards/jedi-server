#!/bin/sh
set -eu
here=$(cd -- "$(dirname -- "$0")" && pwd -P)
root=$here/..
sha=29888f93dbd29e4d3bfe02980bab593db92a98fe
dest=$root/../jedi-acp-bridge
command -v cargo >/dev/null || { echo "cargo not found; install rustup first" >&2; exit 1; }
if [ ! -d "$dest/.git" ]; then
  git clone --quiet https://github.com/lawfulwizards/jedi-acp-bridge.git "$dest"
fi
git -C "$dest" fetch --quiet origin
git -C "$dest" checkout --quiet "$sha"
(cd "$dest" && cargo build --release)
printf "bridge: %s\n" "$dest/target/release/acp-bridge.exe"
