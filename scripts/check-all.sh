#!/usr/bin/env bash
# 一键校验：Python 契约测试 → RAG 检索测试 → 后端编译 → 前端构建
# 用法：scripts/check-all.sh [--smoke]   （--smoke 会额外请求本地已启动的服务）
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VENV="$ROOT/agent-center/.venv"
if [ -x "$VENV/Scripts/python.exe" ]; then
  PY="$VENV/Scripts/python.exe"
else
  PY="$VENV/bin/python"
fi

step() { printf '\n\033[1m==> %s\033[0m\n' "$1"; }

step "1/5 agent-center：契约 / 意图 / 两段式下单 / 治理测试"
(cd "$ROOT/agent-center" && "$PY" -m pytest -q)

step "2/5 rag：分块与混合检索测试"
(cd "$ROOT/rag" && "$PY" -m pytest -q)

step "3/5 rag：召回评估（Recall@k / MRR）"
"$PY" "$ROOT/rag/scripts/evaluate.py"

step "4/5 backend：Maven 编译、单测与打包"
(cd "$ROOT/backend" && mvn -q package)

step "5/5 web：TypeScript 与 Vite 构建"
(cd "$ROOT/web" && npm run build)

if [ "${1:-}" = "--smoke" ]; then
  step "smoke：端到端联调（需要本地服务已启动）"
  "$PY" "$ROOT/scripts/smoke_e2e.py"
fi

printf '\n\033[32m全部校验通过\033[0m\n'