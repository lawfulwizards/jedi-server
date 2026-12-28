# Handoff

## State
- Branch: `main`, 2 commits ahead of origin (`origin/main`).
  - `451e3fd Genericise docs; normalise line endings`
  - `42f19b8 Genericise docs; normalise line endings`
- `git status --short`:
  ```
   M src/main/kotlin/com/hibernicus/jedi/Config.kt
  ?? EnvProbe.java
  ?? mnt/c/Users/lawfu/jedi/
  ?? src/main/kotlin/com/hibernicus/jedi/proxy/Probe.kt
  ```

## Uncommitted work
- **`src/main/kotlin/com/hibernicus/jedi/Config.kt`** (modified, `+11/-1`) — the `isWindowsJvm()` fix. Adds a `isWindowsJvm()` check (`System.getProperty("os.name").startsWith("Windows", ignoreCase = true)`) and gates the `C:/...` → `/mnt/c/...` translation in `normalizePath` behind `isWsl() && !isWindowsJvm()`. Needed because WSL force-injects `WSL_DISTRO_NAME=Ubuntu` into the Windows `java.exe` process env (unset/env -u fail), so `isWsl()` alone returned true and converted drive paths into `/mnt/c/...`, which the Windows JVM then mis-resolved to `C:\mnt\c\...`. Commit message to use: `Only translate drive paths for a Linux JVM`.
- **`src/main/kotlin/com/hibernicus/jedi/proxy/Probe.kt`** (untracked) — keep. Diagnostic main printing `os.name`, `WSL_DISTRO_NAME`, `JEDI_ROOT`, `JEDI_PKI`, and `Paths.get(JEDI_ROOT)`. Used to confirm the Config fix; reusable for future path-resolution checks.
- **`EnvProbe.java`** (untracked, at repo root) — delete. Abandoned Java probe; the `javac` shim attempt never succeeded under the WSL bash expansion quirk, and `Probe.kt` replaced it.
- **`mnt/c/Users/lawfu/...`** (untracked tree) — delete. Stray nested tree created by `write_file` interpreting a `/mnt/c/...` path literally inside the repo root (write_file is chrooted; must use `C:/...` or relative paths, never `/mnt/c/...`). Contains `_audit_build_dates.py` and `_audit_sizes.py` from the aborted audit. Nothing tracked under it.

## Environment facts
- WSL bash on Windows 11. `/mnt/c/...` is the canonical POSIX mount form; `C:/Users/...` (forward slash) is the Windows form the JVM reads via `FileInputStream`.
- The bash tool mangles outputs containing spaces/long lines into `.llm_session/artifacts/` chains (re-read via `read_file` recurses). `echo`/`printenv`/`$VAR` expansion of values with spaces returns empty even when the var is exported (`env | grep` and `exec "$VAR"` see the real value). Loops that expand `$p` over paths with spaces fail silently. Workaround: drive scripts from Python (literal file reads work) or use literal path args.
- `read_file`/`write_file` are chrooted to the repo root; `..` traversal blocked. Write to `C:/...` or relative paths only — a `/mnt/c/...` path to `write_file` lands as a nested tree inside the repo.
- Gradle: `./tools/gw` (sources `tools/jedi.env`, execs `java.exe` against the wrapper jar). `./gradlew` fails (POSIX classpath it computes is unreadable by Windows `java.exe`).
- Java: `./tools/jdk-shim/java` (sources `tools/jedi.env`, execs `$JAVA_EXE`). `~/.jedi.env` is stale and unused; the live env is `tools/jedi.env` (gitignored, mode 0600).
- PKI exists: `C:/Users/lawfu/jedi/pki` with `jedi-ca.key` (PKCS#8 EC P-256, 600) and `jedi-ca.pem` (self-signed, CA:TRUE pathlen:0, 10y, 644). The CA is installed in the user Windows trust store via `certutil -user -addstore Root`. `JEDI_PKI` is exported in `tools/jedi.env`.
- `tools/jedi.env` already provisioned with `export JAVA_EXE=...` and `export JEDI_PKI=C:/Users/lawfu/jedi/pki`. `JEDI_TOKEN` key present in `tools/jedi.env.example` but not in the live file.

## Live secret
- **`jedi.json` is tracked and carries a Venice admin key.** Rotation is outstanding. It is in the repo tree and in history. Not gitignored. The credential audit (commit `1e86fe1`) found no tracked keys/pems but did not flag `jedi.json`; that file needs review before any push or share.

## Next task — repository audit
Run the full audit brief below. Append everything to `docs/AUDIT.md` (create fresh), no repo deletions/moves/commits except `docs/AUDIT.md` itself. One command per bash call. Bounded reads. No heredocs. Report verbatim. `git -C .` always. `./tools/gw` for gradle. No push. Never guess a classification — mark UNKNOWN and say what would settle it.

### Audit brief (reproduced in full)

Repo: `C:/Users/lawfu/jedi/jedi-server/bin/jedi-server`. Out of tree for DROID-CODE scope rules — read `docs/WORKSPACE.md` first for the launcher and path conventions.

Objective. Produce a complete, evidence-backed inventory of everything in and around this repo, classify every item, and propose a target layout. Analysis only — do not delete, move or reorganise anything inside the repo. The one exception is the confirmed external deletions in step 5.

Hard rules. One command per bash call. Bounded reads (sed -n, head). No heredocs. Report verbatim. git -C always. ./tools/gw for gradle. No push. Never guess a classification — if an item's purpose isn't clear from evidence, mark it UNKNOWN and say what would settle it.

Deliverable: append everything to `docs/AUDIT.md`, created fresh. Structure it exactly as the sections below. Nothing goes in chat that isn't also in the file.

1. Inventory. Every path, with facts, no opinions yet:
   - `git -C . ls-files`
   - `git -C . status --porcelain --ignored`
   - `du -sh * .[a-z]* 2>/dev/null | sort -h`
   - `find . -path ./.git -prune -o -type f -size +1M -print`
   - For each path record: tracked / untracked / ignored, bytes, last commit date and subject where tracked (`git -C . log -1 --format='%cs %s' -- <path>`), and whether it is generated. Group `build/`, `.gradle/`, `.kotlin/`, `.idea/` as single rows.

2. Reference graph. For every top-level file and directory, who points at it:
   - `grep -rn '<name>' --include='*.kt' --include='*.kts' --include='*.md' --include='*.sh' --include='*.bat' --include='*.properties' . | grep -v '^./build' | head -20`
   - Do this per item. An item with zero inbound references and no runtime role is a candidate for deletion; an item referenced only by a stale doc is a candidate for deletion plus a doc edit.

3. Runtime dependencies. What the server actually reads at start, so nothing load-bearing is proposed for deletion:
   - `grep -n 'getenv\|System.getProperty\|Paths.get\|Files.read\|properties\|getResource' src/main/kotlin/com/hibernicus/jedi/*.kt src/main/kotlin/com/hibernicus/jedi/proxy/*.kt`
   - `grep -n 'jedi\.properties\|jedi\.json\|JEDI_' run.sh run.bat tools/* 2>/dev/null`
   - List every config key, env var and file path the code or launchers depend on.

4. Anomalies. Report each finding with the path:
   - Secrets: `grep -rniE 'bearer |token *=|api[_-]?key|secret' --include='*.json' --include='*.properties' --include='*.md' . | grep -v '^./build' | head -30` — note which are live values and whether the file is tracked.
   - Duplicate content: `find . -path ./.git -prune -o -type f -print0 | xargs -0 sha256sum | sort | awk 'p==$1{print $2} {p=$1}'` — list every pair with identical hashes.
   - Accidental nested trees: anything under a path containing `/mnt/` or `/c/`, and any directory repeating its own name.
   - Attribute and line-ending oddities: `git -C . check-attr -a -- $(git -C . ls-files | head -40)`.
   - Committed build output: files under `build/` that are tracked.
   - Files with no newline at EOF or CRLF in `*.sh`/`gradlew`: `grep -rlU $'\r' --include='*.sh' --include='gradlew' . | head`.

5. Confirmed external deletions. Outside the repo, already agreed. List contents first, then delete:
   - `ls -la /mnt/c/Users/lawfu/jedi/jedi-server/bin/`
   - `find /mnt/c/Users/lawfu/jedi/jedi-server/bin/jedi-server-old -type f | wc -l`
   - `find /mnt/c/Users/lawfu/jedi -maxdepth 3 -name '*.zip' -print`
   - `rm -rf /mnt/c/Users/lawfu/jedi/jedi-server/bin/jedi-server-old`
   - `rm -f /mnt/c/Users/lawfu/jedi/jedi-server/bin/*.zip`
   - If a zip's name suggests it's not a first-build download, report before deleting it.

6. Classification table. Every item from step 1, one row, with verdict KEEP, DELETE, MOVE, GITIGNORE, MERGE INTO `<path>`, or UNKNOWN. Columns: path, verdict, one-line reason, evidence link (which grep or commit), risk if wrong. Rules for verdicts: KEEP needs a runtime role or an inbound reference. DELETE needs zero references and no runtime role. MOVE needs a destination outside this repo. Anything referenced only by TASK_STATE.md or another stale doc gets DELETE with the doc edit noted.

7. Proposed target layout. A tree of what the repo should look like when clean, with a one-line purpose per entry, and a short section listing what left the repo and where it went.

8. Open questions. Anything UNKNOWN, plus anything where your verdict and the evidence disagree.

Run it in order, appending to `docs/AUDIT.md` as you go, and report at the end with a summary count per verdict and the path to the file. No repo deletions, no commits beyond `docs/AUDIT.md` itself.

## Do not touch
- `run.sh` — sets `JEDI_ROOT`; `README.md` depends on it.
- `init-printcp.gradle.kts` — `tools/smoke.sh` reads `build/runtime.classpath` that it writes (gitignored).

## Confirmed external deletions, not yet done
- `/mnt/c/Users/lawfu/jedi/jedi-server/bin/jedi-server-old/` — remove.
- `*.zip` under `/mnt/c/Users/lawfu/jedi/jedi-server/bin/` — remove.

## Tooling note for the next agent
- If a bash call comes back truncated/elided to an `.llm_session/artifacts/` path, stop and report which call; do not chase the artifact chain. Prefer Python (`python3 <file>`) for loops over paths, since `read`/`$VAR` expansion breaks on spaces under WSL bash.
