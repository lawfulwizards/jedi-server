#!/bin/bash
# smoke.sh: run the Certs smoke test with the resolved runtime classpath.
# Reads build/runtime.classpath verbatim (Windows backslash paths, ;-separated,
# no trailing newline) and prepends the kotlin output dir, then execs the
# jdk-shim java. Uses `read -d ''` to read the whole file even without a
# trailing newline, and `set +e` around it because read returns nonzero when
# it hits EOF without the delimiter.
set -eu
here=$(dirname -- "$0")
cd "$here/.."

cp_file=build/runtime.classpath
[ -f "$cp_file" ] || { echo "missing $cp_file (run printClasspath first)" >&2; exit 1; }

set +e
IFS= read -r -d '' file_cp < "$cp_file"
set -e
full_cp="build/classes/kotlin/main;${file_cp}"

exec ./tools/jdk-shim/java -cp "$full_cp" com.hibernicus.jedi.proxy.CertsKt --smoke
