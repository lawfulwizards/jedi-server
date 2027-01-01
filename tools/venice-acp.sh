#!/bin/sh
set -eu
here=$(cd -- "$(dirname -- "$0")" && pwd -P)
bin=$here/../../jedi-acp-bridge/target/release/acp-bridge.exe
[ -x "$bin" ] || { echo "no bridge at $bin; run tools/bootstrap.sh" >&2; exit 1; }
case ${LLM_API_KEY:-} in '${vault:'*) LLM_API_KEY= ;; esac
export LLM_BASE_URL=${LLM_BASE_URL:-https://api.venice.ai/api/v1}
export LLM_MODEL=${LLM_MODEL:-zai-org-glm-5-2}
export LLM_API_KEY=${LLM_API_KEY:-${JEDI_VENICE_KEY:?LLM_API_KEY and JEDI_VENICE_KEY both unset}}
export LLM_MODEL_CONTEXT=${LLM_MODEL_CONTEXT:-128000}
export LLM_TIMEOUT=${LLM_TIMEOUT:-900}
export LLM_ARTIFACT_CHARS=${LLM_ARTIFACT_CHARS:-100000}
export LLM_TURN_TOOL_CHARS=${LLM_TURN_TOOL_CHARS:-400000}
export LLM_SUMMARIZE_AT=${LLM_SUMMARIZE_AT:-0.75}
exec "$bin" "$@" 2>>/c/Users/lawfu/bridge.log
