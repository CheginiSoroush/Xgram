/**
 * Deploys worker.js to Cloudflare Workers via the REST API — no wrangler needed.
 *
 * Usage:
 *   CF_TOKEN=... CF_ACCOUNT_ID=... bun run deploy.mjs
 *
 * BOT_TOKEN / ADMIN_ID / GITHUB_TOKEN are read from ../.env (the local bot config).
 * A KV namespace named BOTSTATE is created or reused; cron triggers and the
 * workers.dev route are enabled in the same run. Nothing secret is printed.
 */
import { readFileSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const here = dirname(fileURLToPath(import.meta.url))
const botDir = join(here, '..')

// ---- inputs -------------------------------------------------------------
const CF_TOKEN = process.env.CF_TOKEN
const ACCOUNT_ID = process.env.CF_ACCOUNT_ID
if (!CF_TOKEN || !ACCOUNT_ID) {
  console.error('deploy: set CF_TOKEN and CF_ACCOUNT_ID in the environment')
  process.exit(1)
}

const envFile = {}
try {
  for (const line of readFileSync(join(botDir, '.env'), 'utf8').split('\n')) {
    const m = line.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*)\s*$/)
    if (m && !m[2].startsWith('[')) envFile[m[1]] = m[2]
  }
} catch {}
const BOT_TOKEN = process.env.BOT_TOKEN || envFile.BOT_TOKEN
const ADMIN_ID = process.env.ADMIN_ID || envFile.ADMIN_ID || ''
const GITHUB_TOKEN = process.env.GITHUB_TOKEN || envFile.GITHUB_TOKEN || ''
if (!BOT_TOKEN) {
  console.error('deploy: BOT_TOKEN missing (set it or add it to bot/.env)')
  process.exit(1)
}

const NAME = process.env.WORKER_NAME || 'xgramci-bot'
const mask = (s) => (s ? `${String(s).slice(0, 6)}…${String(s).slice(-4)}` : '(none)')

const api = async (path, init = {}) => {
  const res = await fetch(`https://api.cloudflare.com/client/v4${path}`, {
    ...init,
    headers: { Authorization: `Bearer ${CF_TOKEN}`, ...(init.headers || {}) },
  })
  let data = null
  try { data = await res.json() } catch {}
  return { status: res.status, ok: !!data?.success, data, errors: data?.errors || [] }
}
const bail = (step, r) => {
  console.error(`deploy: ${step} failed (HTTP ${r.status}):`, JSON.stringify(r.errors))
  process.exit(1)
}

// ---- 1. KV namespace ----------------------------------------------------
let kvId = process.env.KV_ID || ''
if (!kvId) {
  const list = await api(`/accounts/${ACCOUNT_ID}/storage/kv/namespaces`)
  if (!list.ok) bail('list KV namespaces', list)
  const found = (list.data.result || []).find((n) => n.title === 'BOTSTATE')
  if (found) {
    kvId = found.id
    console.log('kv: reusing BOTSTATE', kvId)
  } else {
    const created = await api(`/accounts/${ACCOUNT_ID}/storage/kv/namespaces`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ title: 'BOTSTATE' }),
    })
    if (!created.ok) bail('create KV namespace', created)
    kvId = created.data.result.id
    console.log('kv: created BOTSTATE', kvId)
  }
}

// ---- 2. upload the worker ------------------------------------------------
const WEBHOOK_SECRET = process.env.WEBHOOK_SECRET || crypto.randomUUID().replace(/-/g, '') + crypto.randomUUID().replace(/-/g, '')
const meta = {
  main_module: 'worker.js',
  compatibility_date: '2026-12-01',
  bindings: [
    { type: 'kv_namespace', name: 'KV', namespace_id: kvId },
    { type: 'plain_text', name: 'REPO', text: 'CheginiSoroush/Xgram' },
    { type: 'plain_text', name: 'CHANNEL_ID', text: '@Xgram_hub' },
    { type: 'plain_text', name: 'BOT_HANDLE', text: 'xgramci_bot' },
    { type: 'plain_text', name: 'XG_NO_AUTOPOST', text: '1' },
    { type: 'plain_text', name: 'BATCH_SIZE', text: '30' },
    { type: 'secret_text', name: 'BOT_TOKEN', text: BOT_TOKEN },
    { type: 'secret_text', name: 'WEBHOOK_SECRET', text: WEBHOOK_SECRET },
    ...(ADMIN_ID ? [{ type: 'secret_text', name: 'ADMIN_ID', text: ADMIN_ID }] : []),
    ...(GITHUB_TOKEN ? [{ type: 'secret_text', name: 'GITHUB_TOKEN', text: GITHUB_TOKEN }] : []),
  ],
}
const form = new FormData()
form.append('metadata', new Blob([JSON.stringify(meta)], { type: 'application/json' }))
form.append('worker.js', new Blob([readFileSync(join(here, 'worker.js'), 'utf8')], { type: 'application/javascript+module' }), 'worker.js')
const upload = await api(`/accounts/${ACCOUNT_ID}/workers/scripts/${NAME}`, { method: 'PUT', body: form })
if (!upload.ok) bail('upload worker script', upload)
console.log(`worker: uploaded "${NAME}" (module worker.js, ${meta.bindings.length} bindings)`)

// ---- 3. cron trigger -----------------------------------------------------
// the schedules endpoint expects a raw array, not a {schedules:[]} wrapper
const sched = await api(`/accounts/${ACCOUNT_ID}/workers/scripts/${NAME}/schedules`, {
  method: 'PUT',
  headers: { 'content-type': 'application/json' },
  body: JSON.stringify([{ cron: '*/15 * * * *' }]),
})
console.log(sched.ok ? 'cron: */15 * * * * registered' : `cron: skipped (HTTP ${sched.status}) ${JSON.stringify(sched.errors)}`)

// ---- 4. workers.dev route ------------------------------------------------
const sub = await api(`/accounts/${ACCOUNT_ID}/workers/subdomain`)
let subdomain = sub.ok ? sub.data.result?.subdomain : null
if (!subdomain) {
  const enable = await api(`/accounts/${ACCOUNT_ID}/workers/subdomain`, {
    method: 'PUT',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ enable: true, subdomain: 'xgram' }),
  })
  subdomain = enable.ok ? enable.data.result?.subdomain : null
  console.log('subdomain: enabled on account level ->', subdomain || '(failed, see above)')
}
if (subdomain) {
  const route = await api(`/accounts/${ACCOUNT_ID}/workers/scripts/${NAME}/subdomain`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ enabled: true, previews_enabled: true }),
  })
  console.log(route.ok ? 'subdomain: worker enabled' : `subdomain: enable failed (HTTP ${route.status}) ${JSON.stringify(route.errors)}`)
}

// ---- 5. summary (secrets masked) -----------------------------------------
console.log('\n--- deploy summary ---')
console.log(`worker url : https://${NAME}.${subdomain || '<account-subdomain>'}.workers.dev`)
console.log('BOT_TOKEN  :', mask(BOT_TOKEN))
console.log('WEBHOOK_SECRET saved in Cloudflare:', mask(WEBHOOK_SECRET))
if (process.env.KEEP_SECRET !== '1') console.log('note: the webhook secret is stored in the worker; pass WEBHOOK_SECRET next time to reuse it')
