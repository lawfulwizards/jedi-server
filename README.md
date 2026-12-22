# jedi-server

Local MCP server for a project on this machine. Binds `127.0.0.1` only. Every
path resolves and is checked against the configured root; subprocesses run
without a shell.

It exposes git, Gradle, and Kotlin Multiplatform source-set tools to an MCP
client such as Android Studio's agent. The module it operates on is a config
parameter, not a built-in assumption.

## Setup

    cp jedi.properties.example jedi.properties
    # edit root= to the project root, absolute
    ./run.sh

The bearer token prints on startup and is written back to `jedi.properties` so
it stays stable across restarts. Register it in Android Studio:

**Settings > Tools > AI > MCP Servers > Add via JSON**

    {
      "mcpServers": {
        "jedi": {
          "httpUrl": "http://127.0.0.1:8777/mcp",
          "headers": { "Authorization": "Bearer <TOKEN>" }
        }
      }
    }

Then type `/mcp` in the chat pane to confirm the tools are listed.

Start with `readOnly=true`. Mutating tools refuse until you turn it off.

## Tools

| tool | mutates | needs |
|---|---|---|
| `tune_constant` | yes | `module`, `tuneFile`, `tuneParams` |
| `platform_leak_check` | no | `module` |
| `expect_actual_completeness` | no | `module` |
| `git_status` | no | — |
| `git_diff` | no | — |
| `git_commit_intent` | yes | — |
| `gradle_task` | no | — |

`platform_leak_check` reports platform-only imports in `commonMain`.
`expect_actual_completeness` checks every `expect` has an `actual` in each
`*Main` source set other than `commonMain`. Both derive targets from the
filesystem, so new targets need no config.

`gradle_task` is allowlisted to `shadowJar`, `build`, and `test`.

## Config

`jedi.properties`:

| key | default | meaning |
|---|---|---|
| `root` | required | project root, absolute |
| `module` | `app` | module the source tools operate on |
| `package` | `com.hibernicus.saber` | package holding the tune target |
| `tuneFile` | `<module>/src/commonMain/kotlin/<package>/SaberWorld.kt` | file `tune_constant` rewrites |
| `tuneParams` | empty | `NAME:min:max`, comma separated |
| `port` | `8777` | listen port |
| `readOnly` | `false` | block mutating tools |
| `token` | generated | bearer token |

Env overrides: `JEDI_ROOT`, `JEDI_MODULE`, `JEDI_PACKAGE`, `JEDI_TUNE_FILE`,
`JEDI_TUNE_PARAMS`, `JEDI_PORT`, `JEDI_READ_ONLY`, `JEDI_TOKEN`.

With `tuneParams` empty, `tune_constant` reports "no tuneParams configured" —
correct for a module with no tuning constants.

## Security

Loopback only, bearer token, no TLS. `readOnly` is enforced in the dispatch
layer, not per handler, so it covers every mutating tool at once. `git_commit_intent`
stages without showing the diff first — call `git_diff` before it.

## Release

    ./gradlew shadowJar

Produces `build/libs/jedi-server-all.jar`. Requires Java 17+.