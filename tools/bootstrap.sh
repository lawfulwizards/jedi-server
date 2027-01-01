#!/bin/sh
set -eu
here=$(cd -- "$(dirname -- "$0")" && pwd -P)
root=$here/..
sha=900ccf5c758b818fbcabe0c175e4a99d473df918
dest=$root/../jedi-acp-bridge
command -v cargo >/dev/null || { echo "cargo not found; install rustup first" >&2; exit 1; }
if [ ! -d "$dest/.git" ]; then
  git clone --quiet https://github.com/lawfulwizards/jedi-acp-bridge.git "$dest"
fi
git -C "$dest" fetch --quiet origin
git -C "$dest" checkout --quiet "$sha"
(cd "$dest" && cargo build --release)
printf "bridge: %s\n" "$dest/target/release/acp-bridge.exe"
