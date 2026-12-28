import { tg, sendMessage, answerCallback, kb, esc, TgError, sleep } from './api'
import { touchUser, getUser, setJoined, markBlocked, markReminded, allUsers, pendingUsers, stats, getMeta, setMeta, recordPayment, getPayment, deletePayment, recentPayments, paymentStats } from './db'
import {
  WELCOME, JOINED_FIRST, GATE, STILL_NOT_JOINED, REMINDER, HELP, FEATURES, FAQ, ABOUT, supportText, PAYMENT_THANKS, FEEDBACK_HINT,
  FEEDBACK_OK, ADMIN_HELP, NOT_ADMIN, ADMIN_CLAIMED, COFFEE_TIERS, menuKb, gateKb, CHANNEL, CHANNEL_LINK,
} from './texts'
import { checkReleases, fetchRelease, postRelease, buildReleaseText, buildDownloadLinksText, releaseKeyboard, fmtSize, md2html } from './release'
import { resolveAdminClaim } from './admin'

const ADMIN_ID = Number(process.env.ADMIN_ID || 0)
// xgram: /admin stores a claim in meta so the worker port honors it; the fly port must honor it
// too, otherwise the claim is a dead write and the user is told they became an admin without
// ever being one
const isadmin = (id: number) => (ADMIN_ID > 0 && id === ADMIN_ID) || Number(getMeta('admin_id') || 0) === id

// never let a stray rejection or exception kill the whole bot — log and keep polling
process.on('uncaughtException', (e) => console.log('[crash-guard] uncaughtException:', e?.stack || e))
process.on('unhandledRejection', (e: any) => console.log('[crash-guard] unhandledRejection:', e?.stack || e?.message || e))
process.on('SIGTERM', () => { console.log('[bot] SIGTERM'); process.exit(0) })
process.on('SIGINT', () => { console.log('[bot] SIGINT'); process.exit(0) })

function userName(m: any) {
  const u = m.from
  return [u.first_name, u.last_name].filter(Boolean).join(' ') || u.username || String(u.id)
}

async function checkMembership(userId: number): Promise<'joined' | 'left' | 'unknown'> {
  try {
    const res = await tg('getChatMember', { chat_id: CHANNEL, user_id: userId })
    const status = res.status as string
    if (status === 'creator' || status === 'administrator' || status === 'member') return 'joined'
    if (status === 'restricted') return res.is_member ? 'joined' : 'left'
    return 'left'
  } catch (e) {
    console.log(`[gate] membership check failed for ${userId}: ${(e as Error).message}`)
    return 'unknown'
  }
}

async function sendDownload(chatId: number) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(chatId, `⬇️ Latest Xgram build\n\nI cannot reach the releases feed right now — check the <a href="https://github.com/CheginiSoroush/Xgram/releases">releases page</a> directly.`)
    return
  }
  const lines = [`⬇️ <b>Latest Xgram build</b>`, `🏷 ${esc(rel.tag)}${rel.date ? `   |   🗓 ${rel.date}` : ''}`, '']
  if (rel.assets.length) {
    lines.push('<b>APK files</b>')
    for (const a of rel.assets) lines.push(` • <a href="${a.url}">${esc(a.name)}</a> — ${fmtSize(a.size)}`)
    lines.push('', 'arm64 works on most phones; the plugins build ships the plugin market inside.', 'The same files are posted to ' + CHANNEL_LINK.replace('https://t.me/', '@') + ' right after every release.')
  } else {
    lines.push(`Grab the APK links from the <a href="${rel.url}">release page</a> — arm64 works on most phones; the plugins build ships the plugin market inside.`)
  }
  await sendMessage(chatId, lines.join('\n'))
}

async function sendUpdates(chatId: number) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(chatId, `🆕 I cannot reach the releases feed right now — check the <a href="https://github.com/CheginiSoroush/Xgram/releases">releases page</a> directly.`)
    return
  }
  await sendMessage(chatId, buildReleaseText(rel))
}

function supportCard() {
  const card = getMeta('support_card')
  return card && card.trim() ? card.trim() : undefined
}

function supportKb() {
  const rows = COFFEE_TIERS.map((t) => [{ text: `${t.title} — ${t.stars} ⭐`, callback_data: `pay:${t.stars}` }])
  rows.push([{ text: '📣 Channel', url: CHANNEL_LINK }, { text: '💬 Contact the team', callback_data: 'menu:feedback' }])
  return kb(rows)
}

async function sendSupport(chatId: number) {
  await sendMessage(chatId, supportText(supportCard()), supportKb())
}

async function sendCoffeeInvoice(chatId: number, stars: number) {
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

function formatCard(raw: string) {
  const s = raw.replace(/[\s-]/g, '').toUpperCase()
  if (/^IR\d{24}$/.test(s)) return s.replace(/(IR|\d{4})(?=\d)/g, '$1-')
  if (/^\d{16}$/.test(s) || /^\d{24}$/.test(s)) return s.replace(/(\d{4})(?=\d)/g, '$1-')
  return s
}

function adminClaimedText(id: number) {
  return ADMIN_CLAIMED(id)
}

async function startFlow(chatId: number, userId: number, isNew: boolean) {
  const state = await checkMembership(userId)
  if (state === 'joined') {
    setJoined(userId, true)
    if (isNew) {
      await sendMessage(chatId, JOINED_FIRST)
    }
    await sendMessage(chatId, WELCOME, menuKb)
    return
  }
  if (state === 'unknown') {
    await sendMessage(chatId, WELCOME, menuKb)
    return
  }
  setJoined(userId, false)
  await sendMessage(chatId, GATE, gateKb)
}

async function gateCheck(chatId: number, userId: number, messageId?: number) {
  const state = await checkMembership(userId)
  if (state === 'joined') {
    setJoined(userId, true)
    if (messageId) await tg('deleteMessage', { chat_id: chatId, message_id: messageId }).catch(() => {})
    await sendMessage(chatId, JOINED_FIRST)
    await sendMessage(chatId, WELCOME, menuKb)
  } else if (state === 'left') {
    await sendMessage(chatId, STILL_NOT_JOINED, gateKb)
  } else {
    await sendMessage(chatId, WELCOME, menuKb)
  }
}

async function relayFeedback(from: any, text: string) {
  const label = [userName({ from }), from.username ? `@${from.username}` : '', `id ${from.id}`].filter(Boolean).join(' — ')
  console.log(`[feedback] from ${label}: ${text}`)
  await sendMessage(ADMIN_ID, `📥 Feedback\nFrom: ${esc(label)}\n\n${esc(text)}`).catch((e) => console.log('[feedback] relay failed:', (e as Error).message))
}

async function runReminderSweep(chatId: number | null, force = false) {
  const minInterval = force ? 0 : 20 * 3600
  const targets = pendingUsers(minInterval).filter((u) => !isadmin(u.id))
  for (const u of targets) {
    try {
      await sendMessage(u.id, REMINDER, gateKb)
      markReminded(u.id)
    } catch (e) {
      if (e instanceof TgError && e.code === 403) markBlocked(u.id)
    }
    await sleep(60)
  }
  const msg = `🔔 Reminder sweep done — ${targets.length} users were reminded to join ${CHANNEL}.`
  console.log(`[remind] ${msg}`)
  if (chatId) await sendMessage(chatId, msg)
}

async function doBroadcast(m: any, args: string) {
  const reply = m.reply_to_message
  if (!args.trim() && !reply) {
    await sendMessage(m.chat.id, 'Usage: /broadcast text — or reply to a message with /broadcast')
    return
  }
  const users = allUsers().filter((u) => !u.blocked && !isadmin(u.id))
  let sent = 0
  let failed = 0
  for (const u of users) {
    try {
      if (reply) {
        await tg('copyMessage', { chat_id: u.id, from_chat_id: m.chat.id, message_id: reply.message_id })
      } else {
        await sendMessage(u.id, md2html(args, 3800))
      }
      sent++
    } catch (e) {
      if (e instanceof TgError && e.code === 403) markBlocked(u.id)
      failed++
    }
    await sleep(55)
  }
  await sendMessage(m.chat.id, `📣 Broadcast finished — ${sent} sent, ${failed} failed.`)
}

async function adminPost(m: any, args: string) {
  if (!args.trim()) {
    await sendMessage(m.chat.id, 'Usage: /post update text — markdown (**bold**, ## heading, - bullet, link) is supported.')
    return
  }
  await sendMessage(CHANNEL, md2html(args, 3800))
  await sendMessage(m.chat.id, `✅ Posted to ${CHANNEL}.`)
}

async function adminRelease(m: any) {
  await sendMessage(m.chat.id, `🚀 Fetching the latest GitHub drop and posting it to ${CHANNEL}…`)
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(m.chat.id, '⚠️ Could not fetch the latest GitHub data (API limit?). Try again later.')
    return
  }
  await postRelease(rel, (msg) => console.log(`[release] ${msg}`))
  setMeta('last_posted_tag', rel.tag)
  await sendMessage(m.chat.id, `✅ ${rel.tag} posted to ${CHANNEL} — download links only, no file uploads.`)
}

async function adminApk(m: any) {
  await sendMessage(m.chat.id, '📦 Fetching APK download links…')
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(m.chat.id, '⚠️ Could not fetch the GitHub data (API limit?). Try again later.')
    return
  }
  if (!rel.assets.length) {
    await sendMessage(m.chat.id, `⚠️ No APK files on ${rel.tag} — check the GitHub page.`)
    return
  }
  await sendMessage(CHANNEL, buildDownloadLinksText(rel), releaseKeyboard(rel))
  await sendMessage(m.chat.id, `✅ ${rel.assets.length} download link(s) posted to ${CHANNEL}.`)
}

async function adminPreview(m: any) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(m.chat.id, '⚠️ Could not fetch the latest GitHub drop.')
    return
  }
  const text = buildReleaseText(rel).replace(`@${CHANNEL.replace('@', '')}`, '(preview)')
  await sendMessage(m.chat.id, text, releaseKeyboard(rel))
}

function adminStatsText() {
  const s = stats()
  const posted = getMeta('last_posted_tag')
  const p = paymentStats()
  return `📊 Bot stats
 • Users: ${s.total} (${s.blocked} blocked)
 • Joined the channel: ${s.joined}
 • Pending membership: ${s.pending}
 • Total reminders sent: ${s.reminders}
 • Coffees bought: ${p.count} (${p.stars} ⭐)${posted ? `\n • Last posted release: ${posted}` : ''}`
}

async function handleCommand(m: any, cmd: string, args: string) {
  const chatId: number = m.chat.id
  const userId: number = m.from.id
  const admin = isadmin(userId)
  switch (cmd) {
    case '/start': {
      const user = getUser(userId)
      const isNew = !!user && user.started_at > 0 && (m.date || Math.floor(Date.now() / 1000)) - user.started_at <= 5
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
      await sendMessage(chatId, FAQ)
      return
    case '/about':
      await sendMessage(chatId, ABOUT)
      return
    case '/channel':
      await sendMessage(chatId, `📣 Xgram channel\n\n${CHANNEL_LINK}`, kb([[{ text: '📣 Open channel', url: CHANNEL_LINK }]]))
      return
    case '/support':
      await sendSupport(chatId)
      return
    case '/setcard': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      const raw = args.trim()
      if (!raw || raw.toLowerCase() === 'off') {
        setMeta('support_card', '')
        await sendMessage(chatId, '💳 Card number removed — /support now shows only the Stars options.')
        return
      }
      const card = formatCard(raw)
      if (!/^IR(?:\d{4}-){6}\d{4}$/.test(card) && !/^(?:\d{4}-){3}\d{4}$/.test(card) && !/^(?:\d{4}-){5}\d{4}$/.test(card)) {
        await sendMessage(chatId, 'Usage: /setcard &lt;16-digit card or IR sheba&gt; — or /setcard off to remove it.')
        return
      }
      setMeta('support_card', card)
      await sendSupport(chatId)
      return
    }
    case '/payments': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      const rows = recentPayments(10)
      if (!rows.length) {
        await sendMessage(chatId, '☕ No payments yet.')
        return
      }
      const list = rows
        .map((r) => ` • ${r.stars} ⭐ — ${r.name} (id ${r.user_id}) — ${new Date(r.ts * 1000).toISOString().slice(0, 10)} — <code>${esc(r.charge_id)}</code>`)
        .join('\n')
      await sendMessage(chatId, `☕ Recent payments\n\n${list}`)
      return
    }
    case '/refund': {
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      const charge = args.trim()
      const rec = charge ? getPayment(charge) : undefined
      if (!rec) {
        await sendMessage(chatId, 'Usage: /refund <charge id> — copy the id from /payments or from the payment notification.')
        return
      }
      try {
        await tg('refundStarPayment', { user_id: rec.user_id, telegram_payment_charge_id: rec.charge_id })
        deletePayment(rec.charge_id)
        await sendMessage(chatId, `↩️ Refunded ${rec.stars} ⭐ to ${rec.name} (id ${rec.user_id}).`)
      } catch (e) {
        await sendMessage(chatId, `⚠️ Refund failed: ${esc((e as Error).message)}`)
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
    case '/admin': {
      // xgram: never overwrite a stored admin_id (see bot/admin.ts); env ADMIN_ID wins outright
      const verdict = resolveAdminClaim(ADMIN_ID, getMeta('admin_id'), userId)
      if (verdict === 'already') await sendMessage(chatId, adminClaimedText(userId))
      else if (verdict === 'claim') {
        setMeta('admin_id', String(userId))
        await sendMessage(chatId, adminClaimedText(userId))
      } else await sendMessage(chatId, NOT_ADMIN)
      return
    }
    case '/stats':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await sendMessage(chatId, adminStatsText())
      return
    case '/broadcast':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await doBroadcast(m, args)
      return
    case '/remind':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await runReminderSweep(chatId, true)
      return
    case '/post':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await adminPost(m, args)
      return
    case '/release':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await adminRelease(m)
      return
    case '/apk':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await adminApk(m)
      return
    case '/preview':
      if (!admin) return void (await sendMessage(chatId, NOT_ADMIN))
      await adminPreview(m)
      return
    default:
      if (admin) await sendMessage(chatId, ADMIN_HELP)
      else {
        await relayFeedback(m.from, m.text)
        await sendMessage(chatId, FEEDBACK_OK)
      }
  }
}

const CALLBACK_ROUTES: Record<string, string> = {
  'menu:download': '/download',
  'menu:features': '/features',
  'menu:updates': '/updates',
  'menu:faq': '/faq',
  'menu:about': '/about',
  'menu:help': '/help',
  'menu:support': '/support',
}

async function onCallback(q: any) {
  answerCallback(q.id).catch(() => {})
  const data: string = q.data || ''
  const chatId = q.message?.chat?.id
  if (!chatId) return
  const userId = q.from.id
  touchUser(userId, userName({ from: q.from }), q.from.username || '')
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
    console.log(`[callback] error on "${data}":`, (e as Error).message)
  }
}

async function onMessage(m: any) {
  if (!m.from || m.from.is_bot) return
  if (m.chat.type !== 'private') return
  const user = touchUser(m.from.id, userName(m), m.from.username || '')
  if (!user) return
  const text: string = (m.text || m.caption || '').trim()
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

async function onSuccessfulPayment(m: any) {
  const sp = m.successful_payment
  const stars = Number(sp.total_amount) || 0
  recordPayment(sp.telegram_payment_charge_id, m.from.id, userName(m), stars)
  await sendMessage(m.chat.id, PAYMENT_THANKS(stars))
  if (ADMIN_ID) {
    const label = [userName(m), m.from.username ? `@${m.from.username}` : '', `id ${m.from.id}`].filter(Boolean).join(' — ')
    await sendMessage(ADMIN_ID, `☕ New support — ${stars} ⭐ from ${esc(label)}\ncharge: <code>${esc(sp.telegram_payment_charge_id)}</code>`).catch(() => {})
  }
}

async function handleUpdate(u: any) {
  try {
    if (u.pre_checkout_query) {
      await tg('answerPreCheckoutQuery', { pre_checkout_query_id: u.pre_checkout_query.id, ok: true })
      return
    }
    if (u.message) {
      if (u.message.successful_payment) await onSuccessfulPayment(u.message)
      await onMessage(u.message)
    }
    else if (u.callback_query) await onCallback(u.callback_query)
    else if (u.my_chat_member) {
      const mcm = u.my_chat_member
      const s = mcm.new_chat_member.status
      // xgram: only a private-chat block means the user blocked the bot themselves. In a group,
      // `from` is the acting admin — marking them blocked would silently exclude an innocent
      // user from broadcasts/reminders
      if (mcm.chat.type === 'private' && mcm.new_chat_member.user.id === mcm.from.id) {
        const uid = mcm.from.id
        if (s === 'kicked') markBlocked(uid)
        if (s === 'member') markBlocked(uid, false)
      }
    }
  } catch (e) {
    console.log('[update] handler error:', (e as Error).message)
  }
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
  if (ADMIN_ID) {
    await tg('setMyCommands', {
      commands: [
        { command: 'stats', description: 'User counters' },
        { command: 'broadcast', description: 'Send to all members' },
        { command: 'remind', description: 'Run membership reminder' },
        { command: 'post', description: 'Post an update to the channel' },
        { command: 'release', description: 'Post the latest release to the channel' },
        { command: 'apk', description: 'Post the latest APK download links' },
        { command: 'preview', description: 'Preview the release post' },
        { command: 'setcard', description: 'Set or remove the transfer card' },
        { command: 'payments', description: 'Recent Stars payments' },
        { command: 'refund', description: 'Refund a payment' },
      ],
      scope: { type: 'chat', chat_id: ADMIN_ID },
    }).catch(() => {})
  }
}

async function main() {
  const me = await tg('getMe')
  console.log(`[bot] starting as @${me.username} (id ${me.id})`)
  await setCommands()
  // in-flight guard: fetchRelease has no timeout, so a hung connection lets the next hourly tick
  // start a second watcher and both can post the same new release in opt-in autopost mode
  let watcherRunning = false
  const watchReleases = () => {
    if (watcherRunning) return
    watcherRunning = true
    checkReleases(async (msg) => {
      if (ADMIN_ID) await sendMessage(ADMIN_ID, msg).catch(() => {})
    })
      .catch((e) => console.log('[watcher] error:', (e as Error).message))
      .finally(() => { watcherRunning = false })
  }
  watchReleases()
  let offset = 0
  setInterval(watchReleases, 3600 * 1000)
  setInterval(() => {
    const last = Number(getMeta('last_sweep') || 0)
    if (Date.now() / 1000 - last > 23 * 3600) {
      setMeta('last_sweep', String(Math.floor(Date.now() / 1000)))
      runReminderSweep(null).catch((e) => console.log('[remind] error:', (e as Error).message))
    }
  }, 3600 * 1000)
  console.log('[bot] polling…')
  for (;;) {
    try {
      const updates = await tg('getUpdates', {
        offset,
        timeout: 25,
        allowed_updates: ['message', 'callback_query', 'my_chat_member', 'channel_post', 'pre_checkout_query'],
      })
      for (const u of updates) {
        offset = u.update_id + 1
        if (u.channel_post || u.edited_message) continue
        // fire-and-forget: slow handlers (broadcast, /apk links, /release post)
        // must never block the getUpdates loop or the bot looks dead
        handleUpdate(u).catch((e) => console.log('[update] handler error:', (e as Error).message))
      }
    } catch (e) {
      const msg = (e as Error).message
      console.log('[poll] error:', msg)
      if (msg.includes('Conflict')) await sleep(15000)
      else await sleep(3000)
    }
  }
}

main()
