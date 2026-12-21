/**
 * Xgram release bot — Cloudflare Workers port of bot/index.ts (the Bun long-poll bot).
 *
 * Architecture on Workers:
 *   • updates arrive via TELEGRAM WEBHOOK (long polling is impossible on Workers),
 *     verified against the secret_token Telegram echoes in X-Telegram-Bot-Api-Secret-Token
 *   • the release watcher + reminder sweep run in a CRON TRIGGER (scheduled handler)
 *   • storage is the KV namespace bound as KV (replaces bot/data/bot.sqlite)
 *   • free-plan safety: at most BATCH subrequests per scheduled tick, so /broadcast and
 *     the reminder sweep run across several cron ticks with a cursor stored in KV
 *   • APK FILE uploads (/apk) are not portable (MTProto/Telethon does not run here);
 *     /release posts the notes with download links instead
 *   • all texts are english-only (channel/bot posts rule)
 *
 * Deploy guide: see DEPLOY.md in this folder.
 */

const REPO = () => env('REPO') || 'CheginiSoroush/Xgram'
const CHANNEL = () => env('CHANNEL_ID') || '@Xgram_hub'
const CHANNEL_LINK = () => `https://t.me/${CHANNEL().replace('@', '')}`
const BOT_HANDLE = () => (env('BOT_HANDLE') || 'xgramci_bot').replace('@', '')
const REPO_PAGE = () => `https://github.com/${REPO()}`

// env plumbing lives at the top because the menu rows below call these at module init
let _env = {}
function bindEnv(e) { _env = e }
function env(k) { return _env[k] }

const esc = (s) => String(s == null ? '' : s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')

function kb(rows) { return { inline_keyboard: rows } }

/* ───────────────────────── texts (kept identical to bot/texts.ts, english-only) ─── */

const COFFEE_TIERS = [
  { stars: 100, title: '☕ 1 Coffee', label: '☕ 1 coffee' },
  { stars: 250, title: '☕☕ 2 Coffees', label: '☕☕ 2 coffees' },
  { stars: 500, title: '☕☕☕ 5 Coffees', label: '☕☕☕ 5 coffees' },
]

const CHAT_ROW = [{ text: '⬇️ Download', callback_data: 'menu:download' }, { text: '✨ Features', callback_data: 'menu:features' }]
const CHAT_ROW2 = [{ text: '🆕 Updates', callback_data: 'menu:updates' }, { text: '❓ FAQ', callback_data: 'menu:faq' }]
const CHAT_ROW3 = [{ text: '📣 Channel', url: CHANNEL_LINK() }, { text: 'ℹ️ About', callback_data: 'menu:about' }]
const CHAT_ROW4 = [{ text: '☕ Support', callback_data: 'menu:support' }, { text: '🧭 Help', callback_data: 'menu:help' }]
const menuKb = () => kb([CHAT_ROW, CHAT_ROW2, CHAT_ROW3, CHAT_ROW4])
const gateKb = () => kb([[{ text: `📣 Join ${CHANNEL()}`, url: CHANNEL_LINK() }], [{ text: '✅ I joined', callback_data: 'gate:check' }]])

const WELCOME = `👋 Welcome to the Xgram bot!

Xgram is an independent, professional Telegram client — no ads and noise, no premium nags, full control over your chats, privacy and speed.

<b>What this bot does</b>
 • Walks you through the app and its settings
 • Brings every new release with full release notes
 • Answers frequently asked questions
 • Passes your feedback straight to the team

Tap one of the buttons below or send /help anytime.`

const JOINED_FIRST = `✅ Thanks for joining!

Everything is ready. Send /help to see everything the bot can do and /download to grab the latest build.`

const GATE = () => `🔒 One step left

This bot is connected to the Xgram channel — new releases, full update notes and APK files land there first.

Join ${CHANNEL()} first, then hit the button below and I will let you through.`

const STILL_NOT_JOINED = () => `I still cannot see you in the channel 🤔

Tap 📣 Join ${CHANNEL()} first, then tap ✅ I joined and I will check again.`

const REMINDER = () => `👋 Hi there!

You started the Xgram bot but have not joined ${CHANNEL()} yet. New releases, full update notes and APK files land there first — do not miss the next one.`

const HELP = `🧭 Xgram bot — help

<b>Commands</b>
 • /start — main menu
 • /features — what Xgram adds to Telegram
 • /download — latest APK links
 • /updates — latest release notes
 • /faq — frequently asked questions
 • /channel — open the Xgram channel
 • /support — support the project (Telegram Stars)
 • /feedback &lt;text&gt; — message the team
 • /about — about the app

<b>Quick app tips</b>
 • All Xgram settings live in Settings → Xgram
 • Long-press any chat or message to see the extra actions
 • The message text menu has translation, text cleanup and direction tools
 • Bot-token login, test servers and free proxies are on the login screen and in Settings → Xgram → Proxy

<b>Feedback</b>
 • Anything you type here goes straight to the team.`

const FEATURES = `✨ Xgram highlights

<b>Chats</b>
 • Sortable message menu, chat menu and swipe actions
 • Built-in translator, regex filters and text cleanup
 • Captions survive album photo edits
 • Sticker size from 50% to 200%, text direction tools, easy paste and mention-by-ID
 • Search only your own messages in a group, hideable translate bar

<b>Chat list</b>
 • Local folders with no server limit, add to folder from anywhere
 • Unread-first chats, chat list sections, profile opens on avatar tap
 • No accidental swipes, no contacts-on-Telegram block

<b>Privacy</b>
 • Screenshots allowed everywhere, anti-delete for removed messages
 • Ghost mode, silent notifications for non-contacts, no analytics, no call debug logs
 • Emulator integrity check bypass

<b>Proxy and network</b>
 • Free proxy list that keeps 10 fast proxies
 • WebSocket tunnel and V2Ray-style VMess/VLESS/Trojan/SS servers in-app
 • Proxy test page with ping-all and rotation

<b>Declutter</b>
 • Hide premium clutter, banners, channel bar buttons, popular apps and AI features
 • Welcome stickers and intros off, corners off

<b>Media</b>
 • HD photos, square camera tile, customizable attach menu, rear lens first
 • osmdroid maps instead of maplibre, smaller APK, faster start

<b>Accounts</b>
 • Bot-token login, login on Telegram test servers
 • Unlimited local folders and pinned chats

Full list: ${REPO_PAGE()} → FEATURES.md`

const FAQ = () => `❓ Frequently asked questions

<b>What is Xgram?</b>
An independent Telegram client for Android with extra privacy, chat and speed features on top of the official app.

<b>Is my account safe?</b>
The app talks straight to Telegram servers — no middle servers, no analytics, no call log uploads. Source is open: ${REPO_PAGE()}

<b>How do I update?</b>
When a new release ships, the bot posts it with the APK in ${CHANNEL()}. /download works anytime. In-app: Settings → Xgram → Check updates.

<b>Is joining the channel required?</b>
The bot works best for channel members — releases, notes and APK files land there first. Not joining just means you miss the announcements.

<b>A feature is missing or broken?</b>
Send feedback right here (plain text is fine) or use /feedback &lt;text&gt;. It goes straight to the team.

<b>Where are all the settings?</b>
Settings → Xgram. The full list is documented in FEATURES.md on GitHub.`

const ABOUT = () => `ℹ️ About Xgram

Xgram is an open-source, independent Telegram client for Android.

 • Source: ${REPO_PAGE()}
 • Releases and news: ${CHANNEL()}
 • In-app settings: Settings → Xgram
 • Feature list: FEATURES.md in the repo

No ads, no premium nags, no telemetry. Your chats stay between you and Telegram.`

function supportText(card) {
  return `☕ Support Xgram

Xgram is free, open-source and built by one developer — no ads, no trackers, no paid features.

You can support it right here in Telegram with <b>Stars</b> — no website, no account, no middleman:
 • Tap a ☕ button below
 • Confirm the payment in this chat
 • Done — the whole amount goes into development

Every coffee becomes faster fixes, new features and regular updates.

${card ? `💳 Prefer a direct transfer?
Card number: <code>${esc(card)}</code>

` : ''}Even a single coffee means a lot. ❤️`
}

const PAYMENT_THANKS = (stars) => `❤️ Thank you for the coffee!

Your ${stars} ⭐ went straight into Xgram development. New features, fixes and updates are on the way.`

const FEEDBACK_HINT = `💬 Just type your message right here — plain text is fine.

It goes straight to the team, and you will get a reply as soon as possible.`

const FEEDBACK_OK = '✅ Your message reached the team. Thanks!'

const ADMIN_HELP = `🛠 Admin commands
 • /stats — user counters
 • /broadcast &lt;text&gt; — send to all members
 • /remind — run the membership reminder sweep now
 • /post &lt;text&gt; — publish an update post to the channel
 • /release — publish the latest GitHub release to the channel
 • /preview — same post, but only to you
 • /setcard &lt;number|off&gt; — set or remove the card shown in /support
 • /payments — recent Stars payments
 • /refund &lt;charge id&gt; — refund a payment
 • /init — (re)register the bot command list

On Workers, /broadcast and /remind run across several cron ticks (free-plan subrequest limit). APK FILE uploads are not available here — /release posts notes with download links.

Anything you type here counts as feedback — start with / to run a command.`

const NOT_ADMIN = '🚫 This command is for bot admins only.'
const ADMIN_CLAIMED = (id) => `🛠 You are now a bot admin (id ${id}).\n\n${ADMIN_HELP}`

/* ─────────────────────────────────────── tiny helpers ─── */

const ADMIN_ID = () => Number(_env.ADMIN_ID || _meta.admin_id || 0)
const isadmin = (id) => ADMIN_ID() > 0 && id === ADMIN_ID()

const BATCH = () => Math.max(5, Math.min(45, Number(_env.BATCH_SIZE || 30)))
const NO_AUTOPOST = () => (_env.XG_NO_AUTOPOST ?? '1') === '1'

class TgError extends Error {
  constructor(message, code) { super(message); this.code = code }
}

async function tg(method, body) {
  const res = await fetch(`https://api.telegram.org/bot${_env.BOT_TOKEN}/${method}`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify(body || {}),
  })
  const data = await res.json().catch(() => ({ ok: false, error_code: res.status, description: `HTTP ${res.status}` }))
  if (!data.ok) throw new TgError(data.description || 'telegram api error', data.error_code || res.status)
  return data.result
}

const sendMessage = (chatId, text, replyMarkup) =>
  tg('sendMessage', { chat_id: chatId, text, parse_mode: 'HTML', disable_web_page_preview: true, ...(replyMarkup ? { reply_markup: replyMarkup } : {}) })

/* ─────────────────────────────────────────── KV store ─── */
// users live in ONE key (id → record) so sweeps/broadcasts read the whole set in a
// single subrequest; payments live in their own key; meta in a third. KV is
// eventually consistent — fine at this bot's scale (documented in DEPLOY.md).

const USERS_KEY = 'users'
const PAYS_KEY = 'pays'

async function kvGet(key) { return (await _env.KV.get(key)) ?? null }
async function kvPut(key, val) { await _env.KV.put(key, val) }
async function getJSON(key, fallback) {
  const raw = await kvGet(key)
  if (!raw) return fallback
  try { return JSON.parse(raw) } catch { return fallback }
}

const getUsers = () => getJSON(USERS_KEY, {})
const putUsers = (u) => kvPut(USERS_KEY, JSON.stringify(u))
const getPays = () => getJSON(PAYS_KEY, {})
const putPays = (p) => kvPut(PAYS_KEY, JSON.stringify(p))

let _meta = {}
const getMeta = (key) => _meta[key] ?? null
async function loadMeta() { _meta = await getJSON('meta', {}) }
async function saveMeta() { await kvPut('meta', JSON.stringify(_meta)) }
function setMeta(key, val) { _meta[key] = String(val) }

function userName(m) {
  const u = m.from
  return [u.first_name, u.last_name].filter(Boolean).join(' ') || u.username || String(u.id)
}

async function touchUser(id, name, username) {
  const users = await getUsers()
  let u = users[id]
  if (!u) {
    u = users[id] = { id, name, username: username || '', started_at: Math.floor(Date.now() / 1000), joined: null, blocked: false, reminded_at: 0, reminders: 0 }
  } else {
    u.name = name || u.name
    u.username = username || u.username
  }
  await putUsers(users)
  return u
}

async function mutateUser(id, fn) {
  const users = await getUsers()
  const u = users[id]
  if (!u) return
  fn(u)
  await putUsers(users)
}
const setJoined = (id, joined) => mutateUser(id, (u) => { u.joined = joined })
const markBlocked = (id, blocked = true) => mutateUser(id, (u) => { u.blocked = blocked })
const markReminded = (id) => mutateUser(id, (u) => { u.reminded_at = Math.floor(Date.now() / 1000); u.reminders = (u.reminders || 0) + 1 })

async function recordPayment(chargeId, userId, name, stars) {
  const pays = await getPays()
  pays[chargeId] = { charge_id: chargeId, user_id: userId, name, stars, ts: Math.floor(Date.now() / 1000) }
  await putPays(pays)
}
const getPayment = async (chargeId) => (await getPays())[chargeId]
async function deletePayment(chargeId) {
  const pays = await getPays()
  delete pays[chargeId]
  await putPays(pays)
}

function statsObj(users, pays) {
  const all = Object.values(users)
  const ps = Object.values(pays)
  return {
    total: all.length,
    blocked: all.filter((u) => u.blocked).length,
    joined: all.filter((u) => u.joined === true).length,
    pending: all.filter((u) => u.joined === false && !u.blocked).length,
    reminders: all.reduce((n, u) => n + (u.reminders || 0), 0),
    payCount: ps.length,
    payStars: ps.reduce((n, p) => n + (p.stars || 0), 0),
  }
}

/* ─────────────────────────────────────── github releases ─── */

const MB = 1024 * 1024
const fmtSize = (b) => (b >= MB ? `${(b / MB).toFixed(1)} MB` : `${Math.round(b / 1024)} KB`)
const fmtDate = (iso) => (iso ? new Date(iso).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : '')

function ghHeaders() {
  const h = { 'user-agent': 'xgram-release-bot', accept: 'application/vnd.github+json' }
  if (_env.GITHUB_TOKEN) h.authorization = `Bearer ${_env.GITHUB_TOKEN}`
  return h
}

async function fetchRelease() {
  try {
    const res = await fetch(`https://api.github.com/repos/${REPO()}/releases/latest`, { headers: ghHeaders() })
    if (res.ok) {
      const r = await res.json()
      return {
        tag: r.tag_name, name: r.name || '', date: (r.published_at || '').slice(0, 10),
        body: r.body || '', url: r.html_url,
        assets: (r.assets || []).filter((a) => /\.apk$/i.test(a.name))
          .map((a) => ({ name: a.name, size: a.size, url: a.browser_download_url })),
      }
    }
  } catch (e) { /* fall through to the atom feed */ }
  try {
    const res = await fetch(`https://github.com/${REPO()}/releases.atom`, { headers: ghHeaders() })
    if (res.ok) {
      const xml = await res.text()
      const m = xml.match(/<entry>[\s\S]*?<id>[^<]*releases\/tag\/([^<]+)<\/id>/)
      if (m) return { tag: m[1], name: '', date: '', body: '', url: `https://github.com/${REPO()}/releases/tag/${m[1]}`, assets: [] }
    }
  } catch (e) { /* give up */ }
  return null
}

function md2html(src, cap = 3200) {
  const out = []
  for (const line of esc(src).split('\n')) {
    let l = line.replace(/\*\*(.+?)\*\*/g, '<b>$1</b>')
    const h = l.match(/^#{1,6}\s+(.*)$/)
    if (h) { out.push(`<b>${h[1]}</b>`); continue }
    const b = l.match(/^\s*[-*]\s+(.*)$/)
    if (b) { out.push(` • ${b[1]}`); continue }
    l = l.replace(/(https?:\/\/[^\s<]+)/g, (u) => `<a href="${u}">${u.replace(/^https:\/\//, '')}</a>`)
    out.push(l)
  }
  let text = out.join('\n').replace(/\n{3,}/g, '\n\n').trim()
  if (text.length > cap) text = `${text.slice(0, cap).replace(/\s+\S*$/, '')}\n…full notes at the release page`
  return text
}

function variantOf(name) {
  const lower = name.toLowerCase()
  const parts = []
  if (lower.includes('arm64') || lower.includes('v8a')) parts.push('arm64-v8a (most phones)')
  else if (lower.includes('armv7') || lower.includes('armeabi') || lower.includes('v7a')) parts.push('armeabi-v7a (older devices)')
  if (lower.includes('plugin')) parts.push('plugins build — ships the plugin market inside')
  return parts.join(' + ') || name
}

function buildReleaseText(rel) {
  const lines = []
  lines.push(`🚀 <b>Xgram ${esc(rel.tag)}</b> is out!`)
  if (rel.name && rel.name !== rel.tag) lines.push(esc(rel.name))
  if (rel.date) lines.push(`📅 ${fmtDate(rel.date)}`)
  const body = rel.body ? md2html(rel.body) : ''
  if (body) lines.push('', "📝 <b>What's new</b>", body)
  // download links only — the bot never attaches APK files
  lines.push('', '⬇️ <b>Download</b>')
  if (rel.assets.length) {
    for (const a of rel.assets) lines.push(` • <a href="${a.url}">${esc(a.name)}</a> — ${fmtSize(a.size)} · ${esc(variantOf(a.name))}`)
    lines.push(`All files and checksums: <a href="${rel.url}">release page</a>`)
  } else {
    lines.push(`Grab the APK files from the <a href="${rel.url || REPO_PAGE() + '/releases'}">release page</a>.`)
  }
  lines.push('', `🔗 <a href="${rel.url || REPO_PAGE() + '/releases'}">Release page</a> • ${CHANNEL_LINK().replace('https://t.me/', '@')} • 🤖 <a href="https://t.me/${BOT_HANDLE()}">@${BOT_HANDLE()}</a>`)
  return lines.join('\n')
}

function releaseKeyboard(rel) {
  const url = rel.url || REPO_PAGE() + '/releases'
  return { inline_keyboard: [
    [{ text: '⬇️ Download APK', url }, { text: '⭐ Star on GitHub', url: REPO_PAGE() }],
    [{ text: '📣 Channel', url: CHANNEL_LINK() }, { text: '🤖 Bot', url: `https://t.me/${BOT_HANDLE()}` }],
  ] }
}

/* ─────────────────────────────────────────── gate flow ─── */

async function checkMembership(userId) {
  try {
    const res = await tg('getChatMember', { chat_id: CHANNEL(), user_id: userId })
    const status = res.status
    if (status === 'creator' || status === 'administrator' || status === 'member') return 'joined'
    if (status === 'restricted') return res.is_member ? 'joined' : 'left'
    return 'left'
  } catch (e) {
    console.log(`[gate] membership check failed for ${userId}: ${e.message}`)
    return 'unknown'
  }
}

async function startFlow(chatId, userId, isNew) {
  const state = await checkMembership(userId)
  if (state === 'joined') {
    await setJoined(userId, true)
    if (isNew) await sendMessage(chatId, JOINED_FIRST)
    await sendMessage(chatId, WELCOME, menuKb())
    return
  }
  if (state === 'unknown') {
    await sendMessage(chatId, WELCOME, menuKb())
    return
  }
  await setJoined(userId, false)
  await sendMessage(chatId, GATE(), gateKb())
}

async function gateCheck(chatId, userId, messageId) {
  const state = await checkMembership(userId)
  if (state === 'joined') {
    await setJoined(userId, true)
    if (messageId) await tg('deleteMessage', { chat_id: chatId, message_id: messageId }).catch(() => {})
    await sendMessage(chatId, JOINED_FIRST)
    await sendMessage(chatId, WELCOME, menuKb())
  } else if (state === 'left') {
    await sendMessage(chatId, STILL_NOT_JOINED(), gateKb())
  } else {
    await sendMessage(chatId, WELCOME, menuKb())
  }
}

async function relayFeedback(from, text) {
  const label = [userName({ from }), from.username ? `@${from.username}` : '', `id ${from.id}`].filter(Boolean).join(' — ')
  const admin = ADMIN_ID()
  if (!admin) return
  await sendMessage(admin, `📥 Feedback\nFrom: ${esc(label)}\n\n${esc(text)}`).catch((e) => console.log('[feedback] relay failed:', e.message))
}

/* ──────────────────────────────────────── download/updates ─── */

async function sendDownload(chatId) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(chatId, `⬇️ Latest Xgram build\n\nI cannot reach the releases feed right now — check the <a href="${REPO_PAGE()}/releases">releases page</a> directly.`)
    return
  }
  const lines = [`⬇️ <b>Latest Xgram build</b>`, `🏷 ${esc(rel.tag)}${rel.date ? `   |   🗓 ${rel.date}` : ''}`, '']
  if (rel.assets.length) {
    lines.push('<b>APK files</b>')
    for (const a of rel.assets) lines.push(` • <a href="${a.url}">${esc(a.name)}</a> — ${fmtSize(a.size)}`)
    lines.push('', 'arm64 works on most phones; the plugins build ships the plugin market inside.', 'The same files are posted to ' + CHANNEL_LINK().replace('https://t.me/', '@') + ' right after every release.')
  } else {
    lines.push(`Grab the APK links from the <a href="${rel.url}">release page</a> — arm64 works on most phones; the plugins build ships the plugin market inside.`)
  }
  await sendMessage(chatId, lines.join('\n'))
}

async function sendUpdates(chatId) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(chatId, `🆕 I cannot reach the releases feed right now — check the <a href="${REPO_PAGE()}/releases">releases page</a> directly.`)
    return
  }
  await sendMessage(chatId, buildReleaseText(rel))
}

/* ─────────────────────────────────────────────── support ─── */

function supportCard() {
  const card = getMeta('support_card')
  return card && card.trim() ? card.trim() : undefined
}

function supportKb() {
  const rows = COFFEE_TIERS.map((t) => [{ text: `${t.title} — ${t.stars} ⭐`, callback_data: `pay:${t.stars}` }])
  rows.push([{ text: '📣 Channel', url: CHANNEL_LINK() }, { text: '💬 Contact the team', callback_data: 'menu:feedback' }])
  return kb(rows)
}

const sendSupport = async (chatId) => sendMessage(chatId, supportText(supportCard()), supportKb())

async function sendCoffeeInvoice(chatId, stars) {
  const tier = COFFEE_TIERS.find((t) => t.stars === stars)
  await tg('sendInvoice', {
    chat_id: chatId,
    title: tier?.title || '☕ Xgram coffee',
    description: 'Support Xgram development with Telegram Stars — right inside this chat.',
    payload: `coffee:${stars}`,
    currency: 'XTR',
    provider_token: '',
    prices: [{ label: tier?.label || '☕ Xgram coffee', amount: stars }],
  })
}

function formatCard(raw) {
  const s = raw.replace(/[\s-]/g, '').toUpperCase()
  if (/^IR\d{24}$/.test(s)) return s.replace(/(IR|\d{4})(?=\d)/g, '$1-')
  if (/^\d{16}$/.test(s) || /^\d{24}$/.test(s)) return s.replace(/(\d{4})(?=\d)/g, '$1-')
  return s
}

/* ─────────────────────────────────────── sweeps (cron-tick batched) ─── */
// Free Workers allow ~50 subrequests per invocation. Reminders and broadcasts
// therefore advance a stored cursor by BATCH users per scheduled tick.

async function sweepTick(chatId) {
  const users = await getUsers()
  const minInterval = chatId ? 0 : 20 * 3600
  const now = Math.floor(Date.now() / 1000)
  const pending = Object.values(users)
    .filter((u) => !u.blocked && u.joined === false && !isadmin(u.id) && now - (u.reminded_at || 0) >= minInterval)
    .sort((a, b) => a.id - b.id)
    .map((u) => u.id)
  const total = pending.length
  if (!total) {
    setMeta('sweep_force', '')
    if (chatId) await sendMessage(chatId, `🔔 Reminder sweep done — nobody needs a reminder to join ${CHANNEL()}.`)
    return
  }
  const chunk = pending.slice(0, BATCH())
  let sent = 0
  for (const id of chunk) {
    const u = users[id]
    if (!u) continue
    try {
      await sendMessage(id, REMINDER(), gateKb())
      u.reminded_at = Math.floor(Date.now() / 1000)
      u.reminders = (u.reminders || 0) + 1
      sent++
    } catch (e) {
      if (e instanceof TgError && e.code === 403) u.blocked = true
    }
  }
  await putUsers(users)
  const left = total - chunk.length
  setMeta('sweep_force', left > 0 ? '1' : '')
  if (chatId) {
    await sendMessage(chatId, `🔔 Reminder sweep — ${sent} reminded, ${left} left.${left ? ' The cron trigger sends the rest over the next ticks.' : ''}`)
  }
}

async function broadcastTick() {
  const state = await getJSON('broadcast', null)
  if (!state) return
  const users = await getUsers()
  const ids = Object.values(users)
    .filter((u) => !u.blocked && !isadmin(u.id) && u.id > (state.cursor || 0))
    .sort((a, b) => a.id - b.id)
  const chunk = ids.slice(0, BATCH())
  let sent = state.sent || 0
  let failed = state.failed || 0
  for (const u of chunk) {
    try {
      if (state.copy) {
        await tg('copyMessage', { chat_id: u.id, from_chat_id: state.copy.from_chat_id, message_id: state.copy.message_id })
      } else {
        await sendMessage(u.id, state.text)
      }
      sent++
    } catch (e) {
      if (e instanceof TgError && e.code === 403) {
        const users2 = await getUsers()
        if (users2[u.id]) { users2[u.id].blocked = true; await putUsers(users2) }
      }
      failed++
    }
  }
  if (ids.length > chunk.length) {
    state.cursor = chunk.length ? chunk[chunk.length - 1].id : state.cursor
    state.sent = sent
    state.failed = failed
    await kvPut('broadcast', JSON.stringify(state))
  } else {
    await _env.KV.delete('broadcast')
    const admin = ADMIN_ID()
    if (admin) await sendMessage(admin, `📣 Broadcast finished — ${sent} sent, ${failed} failed.`).catch(() => {})
  }
}

/* ──────────────────────────────────────────── commands ─── */

function adminStatsText(users, pays) {
  const s = statsObj(users, pays)
  const posted = getMeta('last_posted_tag')
  return `📊 Bot stats
 • Users: ${s.total} (${s.blocked} blocked)
 • Joined the channel: ${s.joined}
 • Pending membership: ${s.pending}
 • Total reminders sent: ${s.reminders}
 • Coffees bought: ${s.payCount} (${s.payStars} ⭐)${posted ? `\n • Last posted release tag: ${posted}` : ''}`
}

async function adminRelease(chatId) {
  await sendMessage(chatId, `🚀 Fetching the latest release and posting it to ${CHANNEL()}…`)
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(chatId, '⚠️ Could not fetch the latest release (GitHub API limit?). Try again later.')
    return
  }
  await sendMessage(CHANNEL(), buildReleaseText(rel), releaseKeyboard(rel))
  setMeta('last_posted_tag', rel.tag)
  await saveMeta()
  await sendMessage(chatId, `✅ ${rel.tag} posted — notes + ${rel.assets.length} download links (Workers post links instead of APK files).`)
}

async function adminPreview(chatId) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(chatId, '⚠️ Could not fetch the latest release.')
    return
  }
  // xgram: `const text` reassigned below crashed /preview with a TypeError whenever the release
  // had APK assets — i.e. always — and handleUpdate swallowed it, so the admin just got silence
  let text = buildReleaseText(rel).replace(`@${CHANNEL().replace('@', '')}`, '(preview — channel line removed from the private message)')
  if (rel.assets.length) {
    text += `\n\n<b>Files on the release</b>\n` + rel.assets.map((a) => ` • ${esc(a.name)} — ${fmtSize(a.size)}`).join('\n')
  }
  await sendMessage(chatId, text)
}

async function setCommands() {
  const base = [
    { command: 'start', description: 'Main menu' },
    { command: 'help', description: 'Bot help' },
    { command: 'features', description: 'Xgram features' },
    { command: 'download', description: 'Latest APK links' },
    { command: 'updates', description: 'Latest release notes' },
    { command: 'faq', description: 'Frequently asked questions' },
    { command: 'channel', description: 'Open the channel' },
    { command: 'support', description: 'Support the project (Stars)' },
    { command: 'about', description: 'About the app' },
    { command: 'feedback', description: 'Message the team' },
  ]
  await tg('setMyCommands', { commands: base }).catch(() => {})
  const admin = ADMIN_ID()
  if (admin) {
    await tg('setMyCommands', {
      commands: [
        { command: 'stats', description: 'User counters' },
        { command: 'broadcast', description: 'Send to all members' },
        { command: 'remind', description: 'Run membership reminder' },
        { command: 'post', description: 'Post an update to the channel' },
        { command: 'release', description: 'Post the latest release to the channel' },
        { command: 'preview', description: 'Preview the release post' },
        { command: 'setcard', description: 'Set or remove the transfer card' },
        { command: 'payments', description: 'Recent Stars payments' },
        { command: 'refund', description: 'Refund a payment' },
        { command: 'init', description: 'Re-register the command list' },
      ],
      scope: { type: 'chat', chat_id: admin },
    }).catch(() => {})
  }
}

async function handleCommand(m, cmd, args) {
  const chatId = m.chat.id
  const userId = m.from.id
  const admin = isadmin(userId)
  const users = await getUsers()
  const pays = await getPays()
  switch (cmd) {
    case '/start': {
      const user = await touchUser(userId, userName(m), m.from.username || '')
      const isNew = !!user && user.started_at > 0 && ((m.date || Math.floor(Date.now() / 1000)) - user.started_at <= 5)
      await startFlow(chatId, userId, isNew)
      return
    }
    case '/help':
    case 'menu:help':
      await sendMessage(chatId, HELP)
      return
    case '/features':
      await sendMessage(chatId, FEATURES)
      return
    case '/download':
      await sendDownload(chatId)
      return
    case '/updates':
      await sendUpdates(chatId)
      return
    case '/faq':
      await sendMessage(chatId, FAQ())
      return
    case '/about':
      await sendMessage(chatId, ABOUT())
      return
    case '/channel':
      await sendMessage(chatId, `📣 Xgram channel\n\n${CHANNEL_LINK()}`, kb([[{ text: '📣 Open channel', url: CHANNEL_LINK() }]]))
      return
    case '/support':
      await sendSupport(chatId)
      return
    case '/init':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await setCommands()
      await sendMessage(chatId, '✅ Command list registered.')
      return
    case '/setcard': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      const raw = args.trim()
      if (!raw || raw.toLowerCase() === 'off') {
        setMeta('support_card', '')
        await saveMeta()
        await sendMessage(chatId, '💳 Card number removed — /support now shows only the Stars options.')
        return
      }
      const card = formatCard(raw)
      if (!/^IR(?:\d{4}-){6}\d{4}$/.test(card) && !/^(?:\d{4}-){3}\d{4}$/.test(card) && !/^(?:\d{4}-){5}\d{4}$/.test(card)) {
        await sendMessage(chatId, 'Usage: /setcard &lt;16-digit card or IR sheba&gt; — or /setcard off to remove it.')
        return
      }
      setMeta('support_card', card)
      await saveMeta()
      await sendSupport(chatId)
      return
    }
    case '/payments': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      const rows = Object.values(pays).sort((a, b) => b.ts - a.ts).slice(0, 10)
      if (!rows.length) {
        await sendMessage(chatId, '☕ No payments yet.')
        return
      }
      const list = rows
        .map((r) => ` • ${r.stars} ⭐ — ${esc(r.name)} (id ${r.user_id}) — ${new Date(r.ts * 1000).toISOString().slice(0, 10)} — <code>${esc(r.charge_id)}</code>`)
        .join('\n')
      await sendMessage(chatId, `☕ Recent payments\n\n${list}`)
      return
    }
    case '/refund': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      const charge = args.trim()
      const rec = charge ? await getPayment(charge) : undefined
      if (!rec) {
        await sendMessage(chatId, 'Usage: /refund <charge id> — copy the id from /payments or from the payment notification.')
        return
      }
      try {
        await tg('refundStarPayment', { user_id: rec.user_id, telegram_payment_charge_id: rec.charge_id })
        await deletePayment(rec.charge_id)
        await sendMessage(chatId, `↩️ Refunded ${rec.stars} ⭐ to ${esc(rec.name)} (id ${rec.user_id}).`)
      } catch (e) {
        await sendMessage(chatId, `⚠️ Refund failed: ${esc(e.message)}`)
      }
      return
    }
    case '/feedback':
      if (!args.trim()) {
        await sendMessage(chatId, 'Usage: /feedback your message — or just send the text without a slash.')
        return
      }
      await relayFeedback(m.from, args)
      await sendMessage(chatId, FEEDBACK_OK)
      return
    case '/admin':
      if (admin) await sendMessage(chatId, ADMIN_CLAIMED(userId))
      else if (!ADMIN_ID()) {
        setMeta('admin_id', String(userId))
        await saveMeta()
        await sendMessage(chatId, ADMIN_CLAIMED(userId))
      } else await sendMessage(chatId, NOT_ADMIN)
      return
    case '/stats':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await sendMessage(chatId, adminStatsText(users, pays))
      return
    case '/broadcast': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      const reply = m.reply_to_message
      if (!args.trim() && !reply) {
        await sendMessage(chatId, 'Usage: /broadcast text — or reply to a message with /broadcast')
        return
      }
      const state = reply
        ? { copy: { from_chat_id: m.chat.id, message_id: reply.message_id }, cursor: 0, sent: 0, failed: 0 }
        : { text: md2html(args, 3800), cursor: 0, sent: 0, failed: 0 }
      await kvPut('broadcast', JSON.stringify(state))
      await sendMessage(chatId, `📣 Broadcast queued — it sends to ~${BATCH()} users per cron tick (free-plan subrequest limit) and reports when done.`)
      return
    }
    case '/remind':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      setMeta('last_sweep', '0') // force the sweep to run on the next tick now
      setMeta('sweep_force', '1')
      await saveMeta()
      await sendMessage(chatId, `🔔 Reminder sweep queued — it sends to ~${BATCH()} users per cron tick and reports when done.`)
      return
    case '/post': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      if (!args.trim()) {
        await sendMessage(chatId, 'Usage: /post update text — markdown (**bold**, ## heading, - bullet, link) is supported.')
        return
      }
      await sendMessage(CHANNEL(), md2html(args, 3800))
      await sendMessage(chatId, `✅ Posted to ${CHANNEL()}.`)
      return
    }
    case '/release':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await adminRelease(chatId)
      return
    case '/preview':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await adminPreview(chatId)
      return
    default:
      if (admin) await sendMessage(chatId, ADMIN_HELP)
      else {
        await relayFeedback(m.from, m.text)
        await sendMessage(chatId, FEEDBACK_OK)
      }
  }
}

/* ─────────────────────────────────────────── update routing ─── */

const CALLBACK_ROUTES = {
  'menu:download': '/download',
  'menu:features': '/features',
  'menu:updates': '/updates',
  'menu:faq': '/faq',
  'menu:about': '/about',
  'menu:help': '/help',
  'menu:support': '/support',
}

async function onCallback(q) {
  tg('answerCallbackQuery', { callback_query_id: q.id }).catch(() => {})
  const data = q.data || ''
  const chatId = q.message?.chat?.id
  if (!chatId) return
  const userId = q.from.id
  await touchUser(userId, userName({ from: q.from }), q.from.username || '')
  try {
    if (data === 'gate:check') {
      await gateCheck(chatId, userId, q.message?.message_id)
    } else if (data.startsWith('pay:')) {
      await sendCoffeeInvoice(chatId, Number(data.slice(4)))
    } else if (data === 'menu:feedback') {
      await sendMessage(chatId, FEEDBACK_HINT)
    } else if (CALLBACK_ROUTES[data]) {
      await handleCommand({ chat: { id: chatId }, from: q.from, text: CALLBACK_ROUTES[data] }, CALLBACK_ROUTES[data], '')
    } else {
      console.log(`[callback] unhandled data "${data}" from ${userId}`)
    }
  } catch (e) {
    console.log(`[callback] error on "${data}": ${e.message}`)
  }
}

async function onMessage(m) {
  if (!m.from || m.from.is_bot) return
  if (m.chat.type !== 'private') return
  await touchUser(m.from.id, userName(m), m.from.username || '')
  const text = (m.text || m.caption || '').trim()
  if (!text) return
  const admin = isadmin(m.from.id)

  if (text.startsWith('/')) {
    const [rawCmd, ...rest] = text.split(/\s+/)
    const cmd = rawCmd.replace(/@[\w_]+$/, '').toLowerCase()
    const args = text.slice(rawCmd.length).trim()
    await handleCommand(m, cmd, args)
    return
  }
  if (admin) {
    await sendMessage(m.chat.id, ADMIN_HELP)
    return
  }
  await relayFeedback(m.from, text)
  await sendMessage(m.chat.id, FEEDBACK_OK)
}

async function onSuccessfulPayment(m) {
  const sp = m.successful_payment
  const stars = Number(sp.total_amount) || 0
  await recordPayment(sp.telegram_payment_charge_id, m.from.id, userName(m), stars)
  await sendMessage(m.chat.id, PAYMENT_THANKS(stars))
  const admin = ADMIN_ID()
  if (admin) {
    const label = [userName(m), m.from.username ? `@${m.from.username}` : '', `id ${m.from.id}`].filter(Boolean).join(' — ')
    await sendMessage(admin, `☕ New support — ${stars} ⭐ from ${esc(label)}\ncharge: <code>${esc(sp.telegram_payment_charge_id)}</code>`).catch(() => {})
  }
}

async function handleUpdate(u) {
  try {
    if (u.pre_checkout_query) {
      await tg('answerPreCheckoutQuery', { pre_checkout_query_id: u.pre_checkout_query.id, ok: true })
      return
    }
    if (u.message) {
      if (u.message.successful_payment) await onSuccessfulPayment(u.message)
      await onMessage(u.message)
    } else if (u.callback_query) {
      await onCallback(u.callback_query)
    } else if (u.my_chat_member) {
      const mcm = u.my_chat_member
      const s = mcm.new_chat_member.status
      // xgram: only a private-chat block means the user blocked the bot themselves; in a group
      // `from` is the acting admin and must not be marked blocked (matches the fly port)
      if (mcm.chat.type === 'private' && mcm.new_chat_member.user.id === mcm.from.id) {
        const uid = mcm.from.id
        if (s === 'kicked') await markBlocked(uid)
        if (s === 'member') await markBlocked(uid, false)
      }
    }
  } catch (e) {
    console.log('[update] handler error:', e.message)
  }
}

/* ─────────────────────────────────────── release watcher (cron) ─── */

async function checkReleases() {
  const rel = await fetchRelease()
  if (!rel) {
    console.log('[watcher] no release info available right now')
    return
  }
  const seen = getMeta('last_release_tag')
  if (!seen) {
    setMeta('last_release_tag', rel.tag)
    await saveMeta()
    console.log(`[watcher] first run, stored ${rel.tag} without posting`)
    return
  }
  if (rel.tag === seen) return
  // CI (apk.yml -> send.ts) posts releases to the channel itself. The watcher only
  // notifies the admin unless XG_NO_AUTOPOST is set to 0 — flip it to fall back
  // to bot posting (notes + download links on Workers, no file uploads).
  if (NO_AUTOPOST()) {
    setMeta('last_release_tag', rel.tag)
    await saveMeta()
    console.log(`[watcher] new release ${rel.tag} — CI posts it, auto-post disabled`)
    const admin = ADMIN_ID()
    if (admin) await sendMessage(admin, `🚀 New release ${rel.tag} is out (CI posts it to ${CHANNEL()}).`).catch(() => {})
    return
  }
  console.log(`[watcher] new release ${rel.tag} — posting to channel`)
  try {
    await sendMessage(CHANNEL(), buildReleaseText(rel), releaseKeyboard(rel))
    setMeta('last_release_tag', rel.tag)
    setMeta('last_posted_tag', rel.tag)
    await saveMeta()
    const admin = ADMIN_ID()
    if (admin) await sendMessage(admin, `🚀 New release ${rel.tag} was posted automatically to ${CHANNEL()}.`).catch(() => {})
  } catch (e) {
    console.log(`[watcher] posting ${rel.tag} failed: ${e.message}`)
    const admin = ADMIN_ID()
    if (admin) await sendMessage(admin, `⚠️ Auto-posting ${rel.tag} failed: ${esc(e.message)}`).catch(() => {})
  }
}

async function scheduledTick() {
  await loadMeta()
  await checkReleases()

  // reminder sweep: at most once per 23h (or forced via /remind / sweep_force)
  const now = Math.floor(Date.now() / 1000)
  const last = Number(getMeta('last_sweep') || 0)
  const forced = getMeta('sweep_force') === '1'
  if (forced || now - last > 23 * 3600) {
    await sweepTick(null)
    setMeta('last_sweep', String(now))
    await saveMeta()
  }

  // continue an active broadcast
  await broadcastTick()
}

/* ─────────────────────────────────────────── worker entry ─── */

export default {
  async fetch(request, cfEnv, ctx) {
    bindEnv(cfEnv)
    await loadMeta()

    const url = new URL(request.url)
    if (request.method === 'GET') {
      return new Response(`xgram bot worker is live\nrepo: ${REPO()}\nchannel: ${CHANNEL()}\n`, {
        headers: { 'content-type': 'text/plain; charset=utf-8' },
      })
    }
    if (request.method !== 'POST') return new Response('method not allowed', { status: 405 })

    // webhook authenticity: Telegram echoes the secret_token we pass to setWebhook.
    // xgram: fail closed — without a configured secret any internet POST would be processed as
    // a Telegram update (forged blocks, KV pollution, feedback spam)
    const secret = _env.WEBHOOK_SECRET
    if (!secret || request.headers.get('x-telegram-bot-api-secret-token') !== secret) {
      return new Response('forbidden', { status: 403 })
    }

    let update
    try {
      update = await request.json()
    } catch {
      return new Response('bad request', { status: 400 })
    }

    ctx.waitUntil(handleUpdate(update))
    return new Response('ok')
  },

  async scheduled(event, cfEnv, ctx) {
    bindEnv(cfEnv)
    try {
      await scheduledTick()
    } catch (e) {
      console.log('[scheduled] error:', e.message)
    }
  },
}
