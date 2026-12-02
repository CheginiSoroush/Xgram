#!/bin/bash
cd "$(dirname "$0")"
while true; do
  ./run.sh >> bot.log 2>&1
  echo "[$(date -u +%FT%TZ)] bot exited, restarting in 3s" >> bot.log
  sleep 3
done
