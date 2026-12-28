# Running the Xgram release bot on Cloudflare Workers

Research verdict: **yes, it works well.** A Telegram bot cannot long-poll from a Worker
(no persistent process), so the bot runs in **webhook mode**: Telegram POSTs every update
to a Worker URL, and a **cron trigger** replaces the watcher/reminder timers. State moves
from SQLite into **Workers KV**. The free plan is enough for this bot's traffic.

`worker.js` in this folder is a faithful, dependency-free port of `bot/index.ts` — the
same commands, gate, Stars payments, feedback relay and release watcher, english-only texts.
Deploy it via the dashboard (paste one file) or wrangler (CLI).

## What ports cleanly, what does not

| local bot (Bun, long poll) | Workers port |
| --- | --- |
| long polling `getUpdates` loop | webhook + `X-Telegram-Bot-Api-Secret-Token` check |
| `bot/data/bot.sqlite` | KV keys: `users`, `pays`, `meta`, `broadcast` |
| hourly watcher + daily sweep timers | cron trigger every 15 min (internally rate-limited: sweep every 23h) |
| `/release` posts notes + APK files (Bot API ≤ 49 MB, MTProto above) | `/release` posts notes + download links (no MTProto on Workers) |
| `/apk` file uploads | **not available** — CI already posts the APKs to the channel, so this is rarely needed |
| `/broadcast`, `/remind` run immediately | queued and executed ~`BATCH_SIZE` users per cron tick (free-plan subrequest cap) |
| everything else (`/start`, gate, `/help`, `/features`, `/faq`, `/about`, `/channel`, `/support`, Stars payments + refunds, `/post`, `/preview`, `/stats`, `/setcard`) | identical |

## Free-plan limits that matter (checked 2026-12)

- 100,000 worker requests/day — webhook updates: a private bot uses a tiny fraction
- 50 subrequests/invocation — why broadcasts/reminders are batched (`BATCH_SIZE` var, default 30)
- 10 ms CPU/invocation — webhook handling is far below this
- KV: 100,000 reads + 1,000 writes/day — fine at this scale; note KV is eventually
  consistent (last write wins), acceptable for counters and user records
- Cron triggers are included in the free plan

## Deploy — path A: dashboard only (no CLI)

1. Cloudflare dashboard → **Workers & Pages → Create application → Create Worker**, name it e.g. `xgramci-bot`, deploy the default hello-world first.
2. **Storage & Databases → KV → Create namespace**, name `BOTSTATE`, copy its ID.
3. Worker → **Settings → Variables & Secrets**:
   - KV binding: `KV` → namespace `BOTSTATE`
   - plain vars: `REPO=CheginiSoroush/Xgram`, `CHANNEL_ID=@Xgram_hub`, `BOT_HANDLE=xgramci_bot`, `XG_NO_AUTOPOST=1`, `BATCH_SIZE=30`
   - secrets (type *Secret*): `BOT_TOKEN` (the @xgramci_bot token), `WEBHOOK_SECRET` (any long random string), `ADMIN_ID` (your numeric Telegram user id — never commit a real one), optionally `GITHUB_TOKEN`
4. Worker → **Settings → Cron Triggers → Add**: `*/15 * * * *`
5. **Edit code** → paste the whole `worker.js` → Deploy. Open the worker URL in a browser — you should see `xgram bot worker is live`.
6. Register the webhook (one curl, replace placeholders):
   ```sh
   curl -s "https://api.telegram.org/bot<BOT_TOKEN>/setWebhook" \
        -d "url=https://xgramci-bot.<your-subdomain>.workers.dev" \
        -d "secret_token=<WEBHOOK_SECRET>" \
        -d 'allowed_updates=["message","callback_query","my_chat_member","pre_checkout_query"]'
   ```
7. In the bot chat: send `/start` (menu + channel gate work), then as admin `/init` to register the command list, `/stats` and `/preview` to smoke-test.

## Deploy — path B: wrangler CLI

```sh
cd bot/cloudflare
npm i -g wrangler && wrangler login
wrangler kv namespace create BOTSTATE        # put the printed id into wrangler.toml
wrangler secret put BOT_TOKEN
wrangler secret put WEBHOOK_SECRET
wrangler secret put ADMIN_ID
wrangler deploy
# then run the same setWebhook curl as above
```

## Switching production between the local bot and the Worker

Only one receive mode can be active — flipping it is explicit and reversible:

- **local → Worker**: stop the local bot (`pkill -f supervise.sh; pkill -f 'bun run index.ts'`), deploy + `setWebhook` as above.
- **Worker → local**: `curl "https://api.telegram.org/bot<BOT_TOKEN>/deleteWebhook"`, then restart the local supervisor. The local sqlite DB and the Worker KV are separate stores — user records from one do not appear in the other.

## Operational notes

- `XG_NO_AUTOPOST=1` keeps the watcher in notify-admin-only mode (CI posts to the channel). Set `0` to make the Worker post release notes + links itself.
- `GET` on the worker URL is a plain health page with no secrets.
- To inspect state: `wrangler kv key get --binding KV users` (or dashboard → KV → BOTSTATE).
- The Worker reads the same GitHub release feed; `GITHUB_TOKEN` raises rate limits but is optional (the repo is public).
