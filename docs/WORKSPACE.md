# Workspace

`JEDI_WS` is the absolute path to the `/mnt/c/Users/lawfu/jedi` workspace root — the parent directory that holds every sibling project the droid touches (`pki`, `logs`, `saber`, the `jedi-server` repo itself, and any future ones). It is not a repo-relative concept; it is the shared filesystem location above all repos.

`JEDI_WS` lives in `~/.jedi.env` (mode `0600`, outside every repo by design) and is sourced by `./tools/jws`. It is never committed and never hardcoded in any tracked file.

`./tools/jws <name>` is the only sanctioned way to name a sibling directory. It sources `~/.jedi.env`, joins `JEDI_WS` with the given `<name>`, asserts the result is an existing directory, and prints the absolute path. Anywhere a droid or a tracked script needs the path to `pki`, `logs`, `saber`, or another sibling, it resolves it via `./tools/jws <name>` — never by spelling out `/mnt/c/Users/lawfu/...`.

`saber` is the droid-owned working clone of the primary Saber tree at `/mnt/c/Users/lawfu/AndroidStudioProjects/Saber`. Its `origin` remote points at that primary tree, so pushes from the clone flow back to the primary. The clone is the droid's work surface; the primary is the source of truth.
