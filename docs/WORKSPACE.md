# Workspace

The droid runs under WSL2 on Windows. The workspace root — the parent that holds every sibling project the droid touches (`pki`, `logs`, `saber`, the `jedi-server` repo itself) — is the shared filesystem location above all repos. No `JEDI_WS` variable is tracked; sibling paths are resolved by climbing the directory tree from the launcher's own location, not from a hardcoded absolute path.

`./tools/jws <name>` is the only sanctioned way to name a sibling directory. It derives the workspace root from its own location (`tools/` is four levels under the workspace root: `jedi-server/bin/jedi-server/tools` → `jedi/`), then joins it with the given `<name>`, asserts the result is an existing directory, and prints the path. Anywhere a droid or a tracked script needs the path to `pki`, `logs`, `saber`, or another sibling, it resolves it via `./tools/jws <name>` — never by spelling out `/mnt/c/Users/lawfu/...`.

`tools/jedi.env` (gitignored, mode `0600`) holds `JAVA_EXE` — the path to the Windows JVM used to launch Gradle. It is sourced by all three launchers (`./tools/gw`, `./tools/jws`, `./tools/jdk-shim/java`) via a path relative to the launcher, so they work from any cwd. It is never committed and never hardcoded in any tracked file. A fresh clone fails with a clear `missing tools/jedi.env` until the file is created.

`JEDI_PKI` — absolute path to the CA directory, Windows form with forward slashes (`C:/Users/lawfu/jedi/pki`). Never `/mnt/c/...`: the JVM reads it through `FileInputStream` and cannot resolve a POSIX path, even though the shell can.

The CA is per-machine and never committed — regenerate it with the Stage 3 commands on a new box.

Invoke Gradle via `./tools/gw`; `./gradlew` cannot resolve the POSIX classpath its wrapper computes when the launching JVM is a Windows `java.exe`.

`saber` is the droid-owned working clone of the primary Saber tree at `/mnt/c/Users/lawfu/AndroidStudioProjects/Saber`. Its `origin` remote points at that primary tree, so pushes from the clone flow back to the primary. The clone is the droid's work surface; the primary is the source of truth.
