#!/bin/bash
# single supervisor guarantee — a second copy of this script exits instantly
cd "$(dirname "$0")"
exec 9>/tmp/xgram-bot-supervisor.lock
flock -n 9 || { echo "[supervise] another supervisor already owns the lock, exiting" >> bot.log; exit 0; }
while true; do
  ./run.sh >> bot.log 2>&1
  echo "[$(date -u +%FT%TZ)] bot exited, restarting in 3s" >> bot.log
  sleep 3
done
