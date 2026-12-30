#!/bin/sh
set -eu
cd "$(dirname -- "$0")/.."
if git grep -nE 'VENICE_(ADMIN|INFERENCE)_KEY_[A-Za-z0-9_]{10,}' -- . ':!*.example'; then
  echo "FAIL: live key in tracked files"; exit 1
fi
echo "ok: no tracked keys"
