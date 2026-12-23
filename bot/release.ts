import { sendMessage, esc } from './api'
import { setMeta, getMeta } from './db'
import { CHANNEL, CHANNEL_LINK, REPO_PAGE, BOT_LINK, BOT_HANDLE } from './texts'
import { kb } from './api'

const GH_API = () => `https://api.github.com/repos/${process.env.REPO || 'CheginiSoroush/Xgram'}`
const ghHeaders = (): Record<string, string> => {
  const h: Record<string, string> = { 'user-agent': 'xgram-release-bot', accept: 'application/vnd.github+json' }
  if (process.env.GITHUB_TOKEN) h.authorization = `Bearer ${process.env.GITHUB_TOKEN}`
  return h
}

export interface Asset {
  name: string
  size: number
  url: string
  apiUrl: string
}
export interface Release {
  tag: string
  name: string
  date: string
  body: string
  url: string
  assets: Asset[]
}

const MB = 1024 * 1024
export function fmtSize(bytes: number) {
  if (bytes >= MB) return `${(bytes / MB).toFixed(1)} MB`
  return `${Math.round(bytes / 1024)} KB`
}

export async function fetchRelease(): Promise<Release | null> {
  try {
    const res = await fetch(`${GH_API()}/releases/latest`, { headers: ghHeaders() })
    if (res.ok) {
      const r: any = await res.json()
      return {
        tag: r.tag_name,
        name: r.name || '',
        date: (r.published_at || '').slice(0, 10),
        body: r.body || '',
        url: r.html_url,
        assets: (r.assets || [])
          .filter((a: any) => a.name.toLowerCase().endsWith('.apk'))
          .map((a: any) => ({ name: a.name, size: a.size, url: a.browser_download_url, apiUrl: a.url })),
      }
    }
  } catch (e) {
    console.log('[release] api fetch failed:', (e as Error).message)
  }
  try {
    const repo = process.env.REPO || 'CheginiSoroush/Xgram'
    const res = await fetch(`https://github.com/${repo}/releases.atom`, { headers: ghHeaders() })
    if (res.ok) {
      const xml = await res.text()
      const m = xml.match(/<entry>[\s\S]*?<id>[^<]*releases\/tag\/([^<]+)<\/id>/)
      if (m) {
        return { tag: m[1], name: '', date: '', body: '', url: `https://github.com/${repo}/releases/tag/${m[1]}`, assets: [] }
      }
    }
  } catch (e) {
    console.log('[release] atom fallback failed:', (e as Error).message)
  }
  return null
}

export function md2html(src: string, cap = 3200) {
  let out: string[] = []
  for (const line of esc(src).split('\n')) {
    let l = line.replace(/\*\*(.+?)\*\*/g, '<b>$1</b>')
    const h = l.match(/^#{1,6}\s+(.*)$/)
    if (h) {
      out.push(`<b>${h[1]}</b>`)
      continue
    }
    const b = l.match(/^\s*[-*]\s+(.*)$/)
    if (b) {
      out.push(` • ${b[1]}`)
      continue
    }
    l = l.replace(/(https?:\/\/[^\s<]+)/g, (u) => `<a href="${u}">${u.replace(/^https:\/\//, '')}</a>`)
    out.push(l)
  }
  let text = out.join('\n').replace(/\n{3,}/g, '\n\n').trim()
  if (text.length > cap) text = `${text.slice(0, cap).replace(/\s+\S*$/, '')}\n…full notes at the release page`
  return text
}

function fmtDate(iso: string) {
  if (!iso) return ''
  const d = new Date(iso)
  return d.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' })
}

function variantOf(name: string) {
  const lower = name.toLowerCase()
  const parts: string[] = []
  if (lower.includes('arm64') || lower.includes('v8a')) parts.push('arm64-v8a (most phones)')
  else if (lower.includes('armv7') || lower.includes('armeabi') || lower.includes('v7a')) parts.push('armeabi-v7a (older devices)')
  if (lower.includes('plugin')) parts.push('plugins build — ships the plugin market inside')
  return parts.join(' + ') || name
}

export function buildReleaseText(rel: Release) {
  const lines: string[] = []
  lines.push(`🚀 <b>Xgram ${esc(rel.tag)}</b> is out!`)
  if (rel.name && rel.name !== rel.tag) lines.push(esc(rel.name))
  if (rel.date) lines.push(`📅 ${fmtDate(rel.date)}`)
  const body = rel.body ? md2html(rel.body) : ''
  if (body) lines.push('', '📝 <b>What\'s new</b>', body)
  // download links only — the bot never attaches APK files; the in-app updater
  // pulls documents from the CI channel (@XgramCI), this is the humans' feed
  lines.push('', '⬇️ <b>Download</b>')
  if (rel.assets.length) {
    for (const a of rel.assets) lines.push(` • <a href="${a.url}">${esc(a.name)}</a> — ${fmtSize(a.size)} · ${esc(variantOf(a.name))}`)
    lines.push(`All files and checksums: <a href="${rel.url}">release page</a>`)
  } else {
    lines.push(`Grab the APK files from the <a href="${rel.url || REPO_PAGE + '/releases'}">release page</a>.`)
  }
  lines.push('', `🔗 <a href="${rel.url || REPO_PAGE + '/releases'}">Release page</a> • ${CHANNEL_LINK.replace('https://t.me/', '@')} • 🤖 <a href="${BOT_LINK}">@${BOT_HANDLE}</a>`)
  return lines.join('\n')
}

export function releaseKeyboard(rel: Release) {
  const url = rel.url || REPO_PAGE + '/releases'
  return kb([
    [{ text: '⬇️ Download APK', url }, { text: '⭐ Star on GitHub', url: REPO_PAGE }],
    [{ text: '📣 Channel', url: CHANNEL_LINK }, { text: '🤖 Bot', url: BOT_LINK }],
  ])
}

/** Attractive download-links post for the main channel — never attaches files. */
export async function postRelease(rel: Release, log: (m: string) => void) {
  const text = buildReleaseText(rel)
  await sendMessage(CHANNEL, text, releaseKeyboard(rel))
  log('posted notes with download links (no file uploads)')
}

export function buildDownloadLinksText(rel: Release) {
  const lines: string[] = []
  lines.push(`📦 <b>Xgram ${esc(rel.tag)}</b> — direct APK links`)
  for (const a of rel.assets) lines.push(` • <a href="${a.url}">${esc(a.name)}</a> — ${fmtSize(a.size)} · ${esc(variantOf(a.name))}`)
  lines.push('', `🔗 <a href="${rel.url}">Release page</a> • ${CHANNEL_LINK.replace('https://t.me/', '@')} • 🤖 <a href="${BOT_LINK}">@${BOT_HANDLE}</a>`)
  return lines.join('\n')
}

export async function checkReleases(notifyAdmin?: (m: string) => Promise<unknown>) {
  const rel = await fetchRelease()
  if (!rel) {
    console.log('[watcher] no release info available right now')
    return
  }
  const seen = getMeta('last_release_tag')
  if (!seen) {
    setMeta('last_release_tag', rel.tag)
    console.log(`[watcher] first run, stored ${rel.tag} without posting`)
    return
  }
  if (rel.tag === seen) return
  // CI (apk.yml -> send.ts) posts releases to the channel itself since the
  // TELEGRAM_* secrets were configured. The watcher only notifies the admin
  // unless XG_NO_AUTOPOST=0 opts back into bot posting — the fail-safe default
  // matches the cloudflare port and keeps the bot from ever double-posting over CI.
  if (process.env.XG_NO_AUTOPOST !== '0') {
    setMeta('last_release_tag', rel.tag)
    console.log(`[watcher] new release ${rel.tag} — CI posts it, auto-post disabled`)
    notifyAdmin?.(`🚀 New release ${rel.tag} is out (CI posts it to ${CHANNEL}).`)
    return
  }
  console.log(`[watcher] new release ${rel.tag} — posting to channel`)
  try {
    await postRelease(rel, (m) => console.log(`[watcher] ${m}`))
    setMeta('last_release_tag', rel.tag)
    setMeta('last_posted_tag', rel.tag)
    notifyAdmin?.(`🚀 New release ${rel.tag} was posted automatically to ${CHANNEL}.`)
  } catch (e) {
    console.log(`[watcher] posting ${rel.tag} failed: ${(e as Error).message}`)
    notifyAdmin?.(`⚠️ Auto-posting ${rel.tag} failed: ${esc((e as Error).message)}`)
  }
}
