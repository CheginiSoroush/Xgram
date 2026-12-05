#!/bin/bash
set -a
source "$(dirname "$0")/.env"
set +a
mkdir -p "$(dirname "$0")/data"
cd "$(dirname "$0")"
# kill any stray bot instance left over from a previous supervisor so the
# new one never fights it over getUpdates (the classic 409 Conflict)
pkill -f "bun run index.ts" 2>/dev/null
sleep 1
exec bun run index.ts
