#!/usr/bin/env bash
# Xgram sandbox restore — token-free by design (2026-12-25).
# The PAT is NOT stored here or anywhere public. It must exist locally at
# /home/z/my-project/xgram-token.txt (that path survives sandbox wipes).
set -euo pipefail
TOKEN_FILE="${TOKEN_FILE:-/home/z/my-project/xgram-token.txt}"
[ -s "$TOKEN_FILE" ] || { echo "missing PAT at $TOKEN_FILE"; exit 1; }
TOKEN="$(tr -d '[:space:]' < "$TOKEN_FILE")"
git config --global user.name "Soroushchq"
git config --global user.email "81967465+Soroushchq@users.noreply.github.com"
printf 'https://Soroushchq:%s@github.com\n' "$TOKEN" > ~/.git-credentials
git config --global credential.helper store
rm -rf /home/z/Xgram
git clone "https://Soroushchq:${TOKEN}@github.com/CheginiSoroush/Xgram.git" /home/z/Xgram
cd /home/z/Xgram && git fetch origin && git reset --hard origin/main
echo "RESTORED OK — /home/z/Xgram"
# follow-ups after a wipe (see PROJECT_STATE.md sections 13/17):
#   bun install  (repo root)
#   stgit 2.7.x  -> ~/.local/bin/stg (needed for patch commits; markdown-only commits use --no-verify)
#   rustup default 1.99.1 + pip3 install libclang (LIBCLANG_PATH into the venv site-packages) for cargo
