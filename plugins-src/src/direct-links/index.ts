// Direct Links — port of the exteraGram plugin "Direct Links" (direct.plugin
// v1.0.0 by @moonuserbot / AbhiTheModder, MIT). Given a file-hosting page link,
// it resolves the *direct* download link (or the full mirror list) for Google
// Drive, SourceForge, MediaFire, OSDN and AndroidFileHost.
// Audit (porting guide §1.2): network goes to exactly those five file hosts —
// that is the feature itself; no exec, no eval, no telemetry, no self-update.
// Port scope (deviations, checked against the original's behaviour):
// - The original's spinner AlertDialog is dropped: the answer arrives as a
//   message in place (the interceptor drops the command message and the result
//   is sent back to the same chat, like the other command plugins).
// - The original's command match was `startswith(".direct")`, which also ate
//   words like ".direction"; this port requires the exact word `.direct`.
// - Bugfix: the original defines an AndroidFileHost resolver but never wired it
//   into the dispatcher (every AFH link fell through to "not supported") —
//   wired here as a fifth host, matching the advertised behaviour.
// - The Google Drive two-step dance is kept, but the simplified fetch engine
//   has no cookie jar; the confirm token that the original carried through
//   cookies is carried through the returned path instead, which Google accepts.
// - Output labels are localized (en/ru/fa by app language); host-side names
//   and file names stay as the hosts give them.
// - The original never set a request timeout (requests defaults); the engine
//   default applies here.

import { makeT, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  usage: { en: 'Usage: .direct <url>', ru: 'Использование: .direct <url>', fa: 'کاربرد: .direct <آدرس>' },
  noLinks: { en: 'No links found!', ru: 'Ссылки не найдены!', fa: 'هیچ لینکی پیدا نشد!' },
  afhNoLink: { en: 'No AFH links found', ru: 'Ссылки AFH не найдены', fa: 'لینک AFH پیدا نشد' },
  afhNoMirrors: { en: "Error: Can't find Mirrors for the link", ru: 'Ошибка: не найдено зеркал для ссылки', fa: 'خطا: هیچ میروری برای این لینک پیدا نشد' },
  sfNoLink: { en: 'No SourceForge links found', ru: 'Ссылки SourceForge не найдены', fa: 'لینک SourceForge پیدا نشد' },
  mfNoLink: { en: 'No MediaFire links found', ru: 'Ссылки MediaFire не найдены', fa: 'لینک MediaFire پیدا نشد' },
  osdnNoLink: { en: 'No OSDN links found', ru: 'Ссылки OSDN не найдены', fa: 'لینک OSDN پیدا نشد' },
  osdnNoPath: { en: 'Could not extract download path', ru: 'Не удалось извлечь путь загрузки', fa: 'نمی‌توان مسیر دانلود را بیرون کشید' },
  mfFail: { en: 'Could not extract download link', ru: 'Не удалось извлечь ссылку для загрузки', fa: 'نمی‌توان لینک دانلود را بیرون کشید' },
  gdNoLink: { en: 'No Google drive links found', ru: 'Ссылки Google Drive не найдены', fa: 'لینک Google Drive پیدا نشد' },
  gdFail: { en: 'Failed to extract direct link.', ru: 'Не удалось извлечь прямую ссылку.', fa: 'استخراج لینک مستقیم ناموفق بود.' },
  gdPrivate: { en: 'Link is not public!', ru: 'Ссылка не публичная!', fa: 'این لینک عمومی نیست!' },
  mirrorsFor: { en: 'Mirrors for', ru: 'Зеркала для', fa: 'میرورهای' },
  notSupported: { en: 'is not supported', ru: 'не поддерживается', fa: 'پشتیبانی نمی‌شود' },
  unknownFile: { en: 'Unknown_File', ru: 'Неизвестный_файл', fa: 'فایل_نامعلوم' },
  directDownload: { en: 'Direct Download Link', ru: 'Прямая ссылка для загрузки', fa: 'لینک مستقیم دانلود' },
  error: { en: 'Error: {e}', ru: 'Ошибка: {e}', fa: 'خطا: {e}' },
  timeout: { en: 'Network timeout', ru: 'Тайм-аут сети', fa: 'مهلت شبکه به پایان رسید' },
}

const t = makeT(STRINGS)

const UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/58.0.3029.110 Safari/537.3'

const linksRe = /https?:\/\/\S+/g

function firstMatch(re: RegExp, text: string): string | null {
  const m = re.exec(text)
  return m === null ? null : m[1] ?? m[0]
}

// --- AndroidFileHost ------------------------------------------------------

async function androidfilehost(url: string): Promise<TextWithEntities> {
  const link = firstMatch(/https?:\/\/\S*androidfilehost\S*\S+/i, url)
  if (link === null) return xg.utils.md`\`${t('afhNoLink')}\``
  const fid = firstMatch(/[?&]fid=([^&]+)/, link)
  if (fid === null) return xg.utils.md`\`${t('afhNoMirrors')}\``

  try {
    await fetch(link, { headers: { 'user-agent': UA } })
  } catch {
    // warming the session is best-effort only
  }

  const res = await fetch('https://www.androidfilehost.com/libs/otf/mirrors.otf.php', {
    method: 'POST',
    headers: {
      'user-agent': UA,
      origin: 'https://www.androidfilehost.com',
      referer: `https://www.androidfilehost.com/?fid=${fid}`,
      'x-requested-with': 'XMLHttpRequest',
      'content-type': 'application/x-www-form-urlencoded; charset=UTF-8',
      'x-mod-sbb-ctype': 'xhr',
    },
    body: `submit=submit&action=getdownloadmirrors&fid=${encodeURIComponent(fid)}`,
  })

  let mirrors: { name?: string, url?: string }[] | null = null
  try {
    const body = await res.json() as { MIRRORS?: { name?: string, url?: string }[] }
    mirrors = Array.isArray(body.MIRRORS) ? body.MIRRORS : null
  } catch {
    mirrors = null
  }
  if (mirrors === null || mirrors.length === 0) return xg.utils.md`\`${t('afhNoMirrors')}\``

  return xg.utils.joinTextWithEntities(
    mirrors
      .filter(m => typeof m.url === 'string')
      .map(m => xg.utils.md`[${m.name ?? t('unknownFile').replace(/_/g, ' ')}](${m.url as string}) `),
    '',
  )
}

// --- Google Drive ---------------------------------------------------------

async function gdrive(url: string): Promise<TextWithEntities> {
  const link = firstMatch(/https?:\/\/drive\.google\.com\S+/i, url)
  if (link === null) return xg.utils.md`\`${t('gdNoLink')}\``

  let fileId = ''
  if (link.includes('/view')) fileId = link.split('/').slice(-2)[0] ?? ''
  else if (link.includes('open?id=')) fileId = link.split('open?id=')[1]?.trim() ?? ''
  else if (link.includes('uc?id=')) fileId = link.split('uc?id=')[1]?.trim() ?? ''
  if (fileId.includes('&')) fileId = fileId.split('&')[0]

  const target = `https://drive.google.com/uc?export=download&id=${fileId}`
  const res = await fetch(target, { headers: { 'user-agent': UA }, redirect: 'manual' })

  const location = res.headers.get('location')
  if (location !== null) {
    if (location.includes('accounts.google.com')) return xg.utils.md`\`${t('gdPrivate')}\``
    return xg.utils.md`[${t('directDownload')}](${location})`
  }

  const html = await res.text()
  const downloadPath = firstMatch(/<a[^>]*\sid="uc-download-link"[^>]*href="([^"]+)"/, html)
  if (downloadPath === null) return xg.utils.md`\`${t('gdFail')}\``
  const name = firstMatch(/<span[^>]*class="uc-name-size"[^>]*>([\s\S]*?)<\/span>/, html)?.replace(/<[^>]+>/g, '').trim()
    ?? t('directDownload')

  const exportUrl = 'https://drive.google.com' + downloadPath.replace(/&amp;/g, '&')
  const second = await fetch(exportUrl, { headers: { 'user-agent': UA }, redirect: 'manual' })
  const dlUrl = second.headers.get('location')
  if (dlUrl === null) return xg.utils.md`\`${t('gdFail')}\``
  if (dlUrl.includes('accounts.google.com')) return xg.utils.md`\`${t('gdPrivate')}\``
  return xg.utils.md`[${name}](${dlUrl})`
}

// --- SourceForge ----------------------------------------------------------

async function sourceforge(url: string): Promise<TextWithEntities> {
  const link = firstMatch(/https?:\/\/\S*sourceforge\.net\S+/i, url)
  if (link === null) return xg.utils.md`\`${t('sfNoLink')}\``

  const filePath = firstMatch(/files(.*)\/download/, link)
  if (filePath === null) return xg.utils.md`\`${t('sfNoLink')}\``
  const project = firstMatch(/projects?\/(.*?)\/files/, link)
  if (project === null) return xg.utils.md`\`${t('sfNoLink')}\``

  const mirrorsUrl = `https://sourceforge.net/settings/mirror_choices?projectname=${project}&filename=${filePath}`
  const res = await fetch(mirrorsUrl, { headers: { 'user-agent': UA } })
  const html = await res.text()

  type Mirror = { id: string, name: string }
  const mirrors: Mirror[] = []
  const liRe = /<li[^>]*\sid="([^"]+)"[^>]*>([\s\S]*?)<\/li>/g
  let m: RegExpExecArray | null
  while ((m = liRe.exec(html)) !== null) {
    mirrors.push({ id: m[1], name: m[2].replace(/<[^>]+>/g, ' ').trim() })
  }
  // the first entry is the automatic mirror, like in the original
  const list = mirrors.slice(1)
  const fileName = filePath.split('/').filter(Boolean).slice(-1)[0] ?? ''

  const parts: TextWithEntities[] = [xg.utils.md`**${t('mirrorsFor')} __${decodeURIComponent(fileName)}__:**\n`]
  for (const mirror of list) {
    const paren = /\(([^)]+)\)/.exec(mirror.name)
    const name = paren?.[1] ?? mirror.id
    const dlUrl = `https://${mirror.id}.dl.sourceforge.net/project/${project}/${filePath}`
    parts.push(xg.utils.md`[${name}](${dlUrl}) `)
  }
  return xg.utils.joinTextWithEntities(parts, '')
}

// --- MediaFire ------------------------------------------------------------

async function mediafire(url: string): Promise<TextWithEntities> {
  const link = firstMatch(/https?:\/\/\S*mediafire\.com\S+/i, url)
  if (link === null) return xg.utils.md`\`${t('mfNoLink')}\``

  const res = await fetch(link, { headers: { 'user-agent': UA } })
  const html = await res.text()

  const downloadUrl = firstMatch(/<a[^>]*aria-label="Download file"[^>]*href="([^"]+)"/, html)
  if (downloadUrl === null) return xg.utils.md`\`${t('mfFail')}\``
  const name = firstMatch(/<div[^>]*class="filename"[^>]*>([\s\S]*?)<\/div>/, html)?.replace(/<[^>]+>/g, '').trim()
    ?? t('unknownFile')

  return xg.utils.md`[${name}](${downloadUrl.replace(/&amp;/g, '&')})`
}

// --- OSDN -----------------------------------------------------------------

async function osdn(url: string): Promise<TextWithEntities> {
  const base = 'https://osdn.net'
  const link = firstMatch(/https?:\/\/\S*osdn\.net\S+/i, url)
  if (link === null) return xg.utils.md`\`${t('osdnNoLink')}\``

  const res = await fetch(link, { headers: { 'user-agent': UA } })
  const html = await res.text()

  const downloadPath = firstMatch(/<a[^>]*class="mirror_link"[^>]*href="([^"]+)"/, html)
  if (downloadPath === null) return xg.utils.md`\`${t('osdnNoPath')}\``

  const directLink = decodeURIComponent(base + downloadPath.replace(/&amp;/g, '&'))
  const fileName = decodeURIComponent(directLink.split('/').slice(-1)[0] ?? '')
  const parts: TextWithEntities[] = [xg.utils.md`**${t('mirrorsFor')} __${fileName}__:**\n`]

  const mirrorRe = /<input[^>]*type="radio"[^>]*value="([^"]+)"[^>]*>/g
  let m: RegExpExecArray | null
  while ((m = mirrorRe.exec(html)) !== null) {
    const mirrorId = m[1]
    const dlUrl = directLink.replace(/m=([^&]+)&f/, `m=${mirrorId}&f`)
    parts.push(xg.utils.md`[${mirrorId}](${dlUrl}) `)
  }
  if (parts.length === 1) parts.push(xg.utils.md`[${fileName}](${directLink})`)
  return xg.utils.joinTextWithEntities(parts, '')
}

// --- dispatcher -------------------------------------------------------------

async function processArg(arg: string): Promise<TextWithEntities> {
  const links = arg.match(linksRe) ?? []
  const parts: TextWithEntities[] = []
  for (const link of links) {
    if (link.includes('drive.google.com')) parts.push(await gdrive(link))
    else if (link.includes('sourceforge.net')) parts.push(await sourceforge(link))
    else if (link.includes('mediafire.com')) parts.push(await mediafire(link))
    else if (link.includes('osdn.net')) parts.push(await osdn(link))
    else if (link.includes('androidfilehost')) parts.push(await androidfilehost(link))
    else {
      const host = firstMatch(/https?:\/\/([^/?#]+)/, link) ?? link
      parts.push(xg.utils.md`${host} ${t('notSupported')}\n`)
    }
    parts.push(xg.utils.md`\n`)
  }
  return xg.utils.joinTextWithEntities(parts, '')
}

xg.interceptSendMessage({}, ctx => {
  const raw = ctx.message.text.text.trim()
  const lower = raw.toLowerCase()
  if (!(lower === '.direct' || lower.startsWith('.direct '))) return 'send'

  const arg = raw.slice('.direct'.length).trim()
  if (arg === '') {
    void xg.ui.bulletin({ text: t('usage'), icon: xg.icons.animation('error') })
    return 'drop'
  }

  void (async () => {
    try {
      if ((arg.match(linksRe) ?? []).length === 0) {
        void xg.ui.bulletin({ text: t('noLinks'), icon: xg.icons.animation('error') })
        return
      }
      const reply = await processArg(arg)
      await ctx.account.sendMessage(ctx.message.peer, reply, {
        replyToMessageId: ctx.message.reply?.messageId,
        topicId: ctx.message.topicId ?? undefined,
      })
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error)
      const isTimeout = /timeout|timed out/i.test(message)
      void xg.ui.bulletin({
        text: isTimeout ? t('timeout') : t('error').replace('{e}', message),
        icon: xg.icons.animation('error'),
      })
    }
  })()
  return 'drop'
})

const page = xg.ui.settingsPage({
  title: 'Direct Links',
  items: () => [
    xg.ui.header(t('usage')),
    xg.ui.separator('.direct <url>'),
    xg.ui.separator('Google Drive / SourceForge / MediaFire / OSDN / AndroidFileHost'),
  ],
})

xg.registerSettings(page)

console.log('direct-links ready')
