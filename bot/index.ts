import { tg, sendMessage, answerCallback, kb, esc, TgError, sleep } from './api'
import { touchUser, getUser, setJoined, markBlocked, markReminded, allUsers, pendingUsers, stats, getMeta, setMeta } from './db'
import {
  WELCOME, JOINED_FIRST, GATE, STILL_NOT_JOINED, REMINDER, HELP, FEATURES, FAQ, ABOUT,
  FEEDBACK_OK, ADMIN_HELP, NOT_ADMIN, ADMIN_CLAIMED, menuKb, gateKb, CHANNEL, CHANNEL_LINK,
} from './texts'
import { checkReleases, fetchRelease, postRelease, buildReleaseText, fmtSize, md2html } from './release'

const ADMIN_ID = Number(process.env.ADMIN_ID || 0)
const isadmin = (id: number) => ADMIN_ID > 0 && id === ADMIN_ID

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
    await sendMessage(chatId, `⬇️ آخرین بیلد Xgram\n\nالان نمی‌توانم به فید نسخه‌ها دسترسی داشته باشم — مستقیم <a href="https://github.com/CheginiSoroush/Xgram/releases">صفحه‌ی نسخه‌ها</a> را بررسی کنید.`)
    return
  }
  const lines = [`⬇️ <b>آخرین بیلد Xgram</b>`, `🏷 ${esc(rel.tag)}${rel.date ? `   |   🗓 ${rel.date}` : ''}`, '']
  if (rel.assets.length) {
    lines.push('<b>فایل‌های APK</b>')
    for (const a of rel.assets) lines.push(` • <a href="${a.url}">${esc(a.name)}</a> — ${fmtSize(a.size)}`)
    lines.push('', 'arm64 برای اکثر گوشی‌ها؛ بیلد پلاگین‌ها مارکت پلاگین را هم داخل خودش دارد.', `همین فایل‌ها بلافاصله بعد از انتشار هر نسخه در ${CHANNEL_LINK.replace('https://t.me/', '@')} هم قرار می‌گیرند.`)
  } else {
    lines.push(`لینک‌های APK را از <a href="${rel.url}">صفحه‌ی نسخه</a> بگیرید — arm64 برای اکثر گوشی‌ها؛ بیلد پلاگین‌ها مارکت پلاگین را هم دارد.`)
  }
  await sendMessage(chatId, lines.join('\n'))
}

async function sendUpdates(chatId: number) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(chatId, `🆕 الان نمی‌توانم به فید نسخه‌ها دسترسی داشته باشم — مستقیم <a href="https://github.com/CheginiSoroush/Xgram/releases">نسخه‌ها</a> را بررسی کنید.`)
    return
  }
  await sendMessage(chatId, buildReleaseText(rel, false))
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
  await sendMessage(ADMIN_ID, `📥 بازخورد\nاز: ${esc(label)}\n\n${esc(text)}`).catch((e) => console.log('[feedback] relay failed:', (e as Error).message))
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
  const msg = `🔔 یادآوری انجام شد — ${targets.length} کاربر برای عضویت در ${CHANNEL} یادآوری شدند.`
  console.log(`[remind] ${msg}`)
  if (chatId) await sendMessage(chatId, msg)
}

async function doBroadcast(m: any, args: string) {
  const reply = m.reply_to_message
  if (!args.trim() && !reply) {
    await sendMessage(m.chat.id, 'روش استفاده: /broadcast متن — یا روی یک پیام ریپلای کنید و /broadcast را بزنید')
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
  await sendMessage(m.chat.id, `📣 ارسال همگانی تمام شد — موفق ${sent}، ناموفق ${failed}.`)
}

async function adminPost(m: any, args: string) {
  if (!args.trim()) {
    await sendMessage(m.chat.id, 'روش استفاده: /post متن به‌روزرسانی — مارک‌داون (**بولد**، ## تیتر، - بولت، لینک) پشتیبانی می‌شود.')
    return
  }
  await sendMessage(CHANNEL, md2html(args, 3800))
  await sendMessage(m.chat.id, `✅ در ${CHANNEL} منتشر شد.`)
}

async function adminRelease(m: any) {
  await sendMessage(m.chat.id, `🚀 در حال گرفتن آخرین نسخه و انتشار آن در ${CHANNEL}…`)
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(m.chat.id, '⚠️ گرفتن آخرین نسخه ممکن نشد (محدودیت API گیت‌هاب؟). بعداً دوباره امتحان کنید.')
    return
  }
  const res = await postRelease(rel, (msg) => console.log(`[release] ${msg}`))
  setMeta('last_posted_tag', rel.tag)
  await sendMessage(m.chat.id, `✅ ${rel.tag} منتشر شد — توضیحات + ${res.ok.length} فایل APK${res.skipped.length ? ` (${res.skipped.length} تا رد شد)` : ''}.`)
}

async function adminApk(m: any) {
  await sendMessage(m.chat.id, '📦 در حال گرفتن فایل‌های APK…')
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(m.chat.id, '⚠️ گرفتن فایل‌های نسخه ممکن نشد (محدودیت API گیت‌هاب؟). بعداً دوباره امتحان کنید.')
    return
  }
  if (!rel.assets.length) {
    await sendMessage(m.chat.id, `⚠️ هیچ فایل APK روی ${rel.tag} نیست — صفحه‌ی نسخه را بررسی کنید.`)
    return
  }
  const res = await postRelease(rel, (msg) => console.log(`[apk] ${msg}`))
  await sendMessage(m.chat.id, `✅ ${res.ok.length} فایل APK آپلود شد${res.skipped.length ? ` (${res.skipped.length} تا رد شد)` : ''}.`)
}

async function adminPreview(m: any) {
  const rel = await fetchRelease()
  if (!rel) {
    await sendMessage(m.chat.id, '⚠️ گرفتن آخرین نسخه ممکن نشد.')
    return
  }
  let text = buildReleaseText(rel, false).replace(`@${CHANNEL.replace('@', '')}`, '(پیش‌نمایش — خط کانال در پیام خصوصی حذف شد)')
  if (rel.assets.length) {
    text += `\n\n<b>فایل‌هایی که ضمیمه می‌شوند</b>\n` + rel.assets.map((a) => ` • ${esc(a.name)} — ${fmtSize(a.size)}`).join('\n')
  }
  await sendMessage(m.chat.id, text)
}

function adminStatsText() {
  const s = stats()
  const posted = getMeta('last_posted_tag')
  return `📊 آمار ربات
 • کاربران: ${s.total} (${s.blocked} مسدود)
 • عضو کانال شده: ${s.joined}
 • در انتظار عضویت: ${s.pending}
 • مجموع یادآوری‌های ارسال‌شده: ${s.reminders}${posted ? `\n • آخرین نسخه‌ی منتشرشده: ${posted}` : ''}`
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
      await sendMessage(chatId, `📣 کانال Xgram\n\n${CHANNEL_LINK}`, kb([[{ text: '📣 باز کردن کانال', url: CHANNEL_LINK }]]))
      return
    case '/feedback':
      if (!args.trim()) {
        await sendMessage(chatId, 'روش استفاده: /feedback پیام شما — یا فقط متن را بدون اسلش بفرستید.')
        return
      }
      await relayFeedback(m.from, args)
      await sendMessage(chatId, FEEDBACK_OK)
      return
    case '/admin':
      if (admin) await sendMessage(chatId, adminClaimedText(userId))
      else if (!ADMIN_ID) {
        setMeta('admin_id', String(userId))
        await sendMessage(chatId, adminClaimedText(userId))
      } else await sendMessage(chatId, NOT_ADMIN)
      return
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

async function handleUpdate(u: any) {
  try {
    if (u.message) await onMessage(u.message)
    else if (u.callback_query) await onCallback(u.callback_query)
    else if (u.my_chat_member) {
      const s = u.my_chat_member.new_chat_member.status
      const uid = u.my_chat_member.from.id
      if (s === 'kicked') markBlocked(uid)
      if (s === 'member') markBlocked(uid, false)
    }
  } catch (e) {
    console.log('[update] handler error:', (e as Error).message)
  }
}

async function setCommands() {
  const base = [
    { command: 'start', description: 'منوی اصلی' },
    { command: 'help', description: 'راهنمای ربات' },
    { command: 'features', description: 'امکانات Xgram' },
    { command: 'download', description: 'لینک‌های آخرین APK' },
    { command: 'updates', description: 'توضیحات آخرین نسخه' },
    { command: 'faq', description: 'سوالات پرتکرار' },
    { command: 'channel', description: 'باز کردن کانال' },
    { command: 'about', description: 'درباره‌ی برنامه' },
    { command: 'feedback', description: 'پیام به تیم' },
  ]
  await tg('setMyCommands', { commands: base }).catch(() => {})
  if (ADMIN_ID) {
    await tg('setMyCommands', {
      commands: [
        { command: 'stats', description: 'شمارنده‌های کاربر' },
        { command: 'broadcast', description: 'ارسال به همه‌ی اعضا' },
        { command: 'remind', description: 'اجرای یادآوری عضویت' },
        { command: 'post', description: 'انتشار به‌روزرسانی در کانال' },
        { command: 'release', description: 'انتشار آخرین نسخه در کانال' },
        { command: 'apk', description: 'آپلود APKهای آخرین نسخه در کانال' },
        { command: 'preview', description: 'پیش‌نمایش پست نسخه' },
      ],
      scope: { type: 'chat', chat_id: ADMIN_ID },
    }).catch(() => {})
  }
}

async function main() {
  const me = await tg('getMe')
  console.log(`[bot] starting as @${me.username} (id ${me.id})`)
  await setCommands()
  checkReleases(async (msg) => {
    if (ADMIN_ID) await sendMessage(ADMIN_ID, msg).catch(() => {})
  }).catch((e) => console.log('[watcher] error:', (e as Error).message))
  let offset = 0
  setInterval(() => {
    checkReleases(async (msg) => {
      if (ADMIN_ID) await sendMessage(ADMIN_ID, msg).catch(() => {})
    }).catch((e) => console.log('[watcher] error:', (e as Error).message))
  }, 3600 * 1000)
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
        allowed_updates: ['message', 'callback_query', 'my_chat_member', 'channel_post'],
      })
      for (const u of updates) {
        offset = u.update_id + 1
        if (u.channel_post || u.edited_message) continue
        await handleUpdate(u)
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
