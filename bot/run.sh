#!/bin/bash
set -a
source "$(dirname "$0")/.env"
set +a
mkdir -p "$(dirname "$0")/data"
cd "$(dirname "$0")"
exec bun run index.ts
