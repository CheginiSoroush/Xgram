import { sendDocumentFile, sendMessage, tg, esc, TgError, sleep } from './api'
import { setMeta, getMeta } from './db'
import { CHANNEL, CHANNEL_LINK, REPO_PAGE, BOT_HANDLE } from './texts'
import { rmSync } from 'node:fs'
import { spawnSync } from 'node:child_process'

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
export const MAX_UPLOAD = 49 * MB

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
    const res = await fetch(`https://github.com/${process.env.REPO || 'CheginiSoroush/Xgram'}/releases.atom`, { headers: ghHeaders() })
    if (res.ok) {
      const xml = await res.text()
      const m = xml.match(/<entry>[\s\S]*?<id>[^<]*releases\/tag\/([^<]+)<\/id>/)
      if (m) {
        return { tag: m[1], name: '', date: '', body: '', url: `https://github.com/${process.env.REPO}/releases/tag/${m[1]}`, assets: [] }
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

export function buildReleaseText(rel: Release, apkAttached: boolean) {
  const lines: string[] = []
  lines.push(`🚀 <b>Xgram ${esc(rel.tag)}</b> released!`)
  if (rel.name && rel.name !== rel.tag) lines.push(esc(rel.name))
  if (rel.date) lines.push(`📅 ${fmtDate(rel.date)}`)
  const body = rel.body ? md2html(rel.body) : ''
  if (body) lines.push('', '📝 <b>What\'s new</b>', body)
  lines.push('', '⬇️ <b>Downloads</b>')
  if (apkAttached && rel.assets.length) {
    lines.push('The APK files below are attached 👇')
  } else if (rel.assets.length) {
    for (const a of rel.assets) lines.push(` • <a href="${a.url}">${esc(a.name)}</a> — ${fmtSize(a.size)}`)
  } else {
    lines.push(`Grab the APK files from the <a href="${rel.url || REPO_PAGE + '/releases'}">release page</a>.`)
  }
  lines.push('', `🔗 <a href="${rel.url || REPO_PAGE + '/releases'}">Release page</a> • ${CHANNEL_LINK.replace('https://t.me/', '@')} • 🤖 <a href="https://t.me/${BOT_HANDLE}">@${BOT_HANDLE}</a>`)
  return lines.join('\n')
}

async function downloadAsset(asset: Asset, dest: string) {
  // private repos: the html download link rejects api tokens, so pull the asset
  // through the releases/assets api endpoint with an octet-stream accept header
  const headers: Record<string, string> = { 'user-agent': 'xgram-release-bot', accept: 'application/octet-stream' }
  if (process.env.GITHUB_TOKEN) headers.authorization = `Bearer ${process.env.GITHUB_TOKEN}`
  const res = await fetch(asset.apiUrl || asset.url, { headers, redirect: 'follow' })
  if (!res.ok) throw new Error(`download HTTP ${res.status}`)
  const buf = await res.arrayBuffer()
  await Bun.write(dest, buf)
  return buf
}

export async function uploadApks(rel: Release, log: (m: string) => void) {
  const ok: string[] = []
  const skipped: string[] = []
  const tmpDir = `${import.meta.dir}/tmp`
  await Bun.write(`${tmpDir}/.keep`, '')
  for (const asset of rel.assets) {
    const dest = `${tmpDir}/${asset.name}`
    const caption = `📦 <b>Xgram ${esc(rel.tag)}</b>\n🤖 ${esc(variantOf(asset.name))}\n@${CHANNEL.replace('@', '')} • Support: @${BOT_HANDLE}`
    try {
      log(`downloading ${asset.name}…`)
      const buf = await downloadAsset(asset, dest)
      log(`downloaded ${fmtSize(buf.byteLength)}`)
      if (buf.byteLength <= MAX_UPLOAD) {
        await sendDocumentFile(CHANNEL, buf, asset.name, caption)
        log(`uploaded via Bot API: ${asset.name}`)
      } else {
        log(`${asset.name} is ${fmtSize(buf.byteLength)} — over the Bot API limit, uploading via MTProto`)
        const py = spawnSync('python3', [`${import.meta.dir}/apk_upload.py`, CHANNEL, dest, caption], {
          cwd: import.meta.dir,
          env: process.env,
          encoding: 'utf8',
          timeout: 10 * 60 * 1000,
        })
        if (py.status !== 0) throw new Error(`mtproto upload failed: ${(py.stderr || py.stdout || '').slice(-400)}`)
        log(`uploaded via MTProto: ${asset.name}`)
      }
      ok.push(asset.name)
    } catch (e) {
      log(`upload failed for ${asset.name}: ${(e as Error).message}`)
      skipped.push(` • ${asset.name} — upload failed, use the <a href="${asset.url}">direct link</a> instead`)
    } finally {
      try {
        rmSync(dest, { force: true })
      } catch {}
    }
    await sleep(800)
  }
  return { ok, skipped }
}

export async function postRelease(rel: Release, log: (m: string) => void) {
  const text = buildReleaseText(rel, rel.assets.length > 0)
  await sendMessage(CHANNEL, text)
  log('posted release notes')
  const upload = await uploadApks(rel, log)
  if (upload.skipped.length) {
    await sendMessage(CHANNEL, `⚠️ Some APK files could not be attached:\n${upload.skipped.join('\n')}`)
  }
  if (!upload.ok.length && !rel.assets.length) {
    await sendMessage(CHANNEL, `ℹ️ No APK files were seen on this release — check the <a href="${rel.url}">release page</a>.`)
  }
  return upload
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
  // unless XG_NO_AUTOPOST is unset — flip it off to fall back to bot posting.
  if (process.env.XG_NO_AUTOPOST === '1') {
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
