# jedi-server

Local MCP server for the saber project. Binds `127.0.0.1` only. Every path is
resolved and checked against the configured root; subprocesses run without a
shell.

The saber app is not in this repo yet. Tools that target it (`saber_tune`,
`common_main_leak_check`, `expect_actual_completeness`) report a missing module
until it lands, and the git/build tools work regardless.

## Setup

    cp jedi.properties.example jedi.properties
    # edit root= to the project root, absolute
    ./run.sh

The bearer token prints on startup and is written back to `jedi.properties` so
it stays stable. Register it in Android Studio:

**Settings > Tools > AI > MCP Servers > Add via JSON**

    {
      "mcpServers": {
        "jedi": {
          "httpUrl": "http://127.0.0.1:8777/mcp",
          "headers": { "Authorization": "Bearer <TOKEN>" }
        }
      }
    }

Then type `/mcp` in the chat pane.

## Tools

| tool | mutates | needs saber |
|---|---|---|
| `saber_tune` | yes | yes |
| `common_main_leak_check` | no | yes |
| `expect_actual_completeness` | no | yes |
| `git_status` | no | no |
| `git_diff` | no | no |
| `git_commit_intent` | yes | no |
| `gradle_task` | no | no |

## Config

`jedi.properties`:

| key | default | meaning |
|---|---|---|
| `root` | required | project root, absolute |
| `module` | `app` | KMP module for the saber tools |
| `package` | `com.hibernicus.saber` | package holding the engine |
| `port` | `8777` | listen port |
| `readOnly` | `false` | block mutating tools |
| `token` | generated | bearer token |

Env vars override the file: `JEDI_ROOT`, `JEDI_MODULE`, `JEDI_PACKAGE`,
`JEDI_PORT`, `JEDI_READ_ONLY`, `JEDI_TOKEN`.

## Release

    ./gradlew shadowJar

Produces `build/libs/jedi-server-all.jar`. Requires Java 17+.
