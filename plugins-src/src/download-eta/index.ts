// Download Speed & ETA — port of the exteraGram plugin "download_eta" (@Nedomyzekant v1.0.0).
// Passively hooks document download progress in chats and replaces the default subtitle under
// the file name with a compact telemetry line: `25% • 3.2 MB/s • ~12s` — completion percentage,
// smoothed download speed (EMA) and estimated time remaining, auto-fitted to the bubble width.
// Audit (porting guide §1.2): the original is pure JVM hooking + local math — no network, no
// exec, no self-update. Ported 1:1: same EMA (0.5/0.5 seed, 0.3/0.7 continuation, 15 s reset),
// same 256-entry stats cap, same candidate-and-ellipsize fitting, same
// Theme.chat_infoPaint + StaticLayout output. The byte[]/short[] AudioRecord-style fallbacks
// are irrelevant here (the original only hooks ChatMessageCell).
// Class/field names are verified against stock Telegram sources (ChatMessageCell
// onProgressDownload(String,int,int) / createLoadingProgressLayout(int,int), documentAttach,
// backgroundWidth/infoWidth/docTitleWidth, loadingProgressLayout); they still need an
// on-device check. The original's ru/en settings become the port's en/ru/fa.

import { appLang, loadJson, makeT, saveJson, type Lang, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Download Speed & ETA', ru: 'Скорость и время загрузки', fa: 'سرعت و زمان دانلود' },
  enabled: { en: 'Show download progress', ru: 'Показывать прогресс загрузки', fa: 'نمایش پیشرفت دانلود' },
  enabledSub: { en: 'Percentage, speed and remaining time under the file name', ru: 'Проценты, скорость и оставшееся время под именем файла', fa: 'درصد، سرعت و زمان باقی‌مانده زیر نام فایل' },
  showSpeed: { en: 'Show speed', ru: 'Показывать скорость', fa: 'نمایش سرعت' },
  showSpeedSub: { en: 'Current download speed', ru: 'Текущая скорость скачивания', fa: 'سرعت فعلی دانلود' },
  showEta: { en: 'Show remaining time', ru: 'Показывать оставшееся время', fa: 'نمایش زمان باقی‌مانده' },
  showEtaSub: { en: 'Estimated time to finish', ru: 'Примерное время до завершения', fa: 'زمان تقریبی تا پایان' },
  autoNote: { en: 'Values update automatically while a file is downloading', ru: 'Значения обновляются автоматически во время скачивания файла', fa: 'مقادیر هنگام دانلود فایل خودکار به‌روز می‌شوند' },
  done: { en: 'done', ru: 'готово', fa: 'تمام' },
}

type Settings = { enabled: boolean; showSpeed: boolean; showEta: boolean }

const t = makeT(STRINGS)

const DEFAULTS: Settings = { enabled: true, showSpeed: true, showEta: true }

let cfg: Settings = loadJson<Settings>('xg-download-eta', DEFAULTS)

function saveCfg(): void {
  cfg = { ...cfg }
  saveJson('xg-download-eta', cfg)
}

const lang: Lang = appLang()
function unit(level: 0 | 1 | 2 | 3): string {
  // byte / kilobyte / megabyte / gigabyte per second
  if (lang === 'ru') return level === 0 ? 'Б/с' : level === 1 ? 'КБ/с' : level === 2 ? 'МБ/с' : 'ГБ/с'
  if (lang === 'fa') return level === 0 ? 'B/s' : level === 1 ? 'KB/s' : level === 2 ? 'MB/s' : 'GB/s'
  return level === 0 ? 'B/s' : level === 1 ? 'KB/s' : level === 2 ? 'MB/s' : 'GB/s'
}

function fmtSpeed(bps: number): string {
  if (bps <= 0) return '0 ' + unit(1)
  if (bps < 1024.0) return `${bps.toFixed(0)} ${unit(0)}`
  const kbps = bps / 1024.0
  if (kbps < 1024.0) return `${kbps.toFixed(0)} ${unit(1)}`
  const mbps = kbps / 1024.0
  if (mbps < 1024.0) return `${mbps.toFixed(1)} ${unit(2)}`
  return `${(mbps / 1024.0).toFixed(2)} ${unit(3)}`
}

function fmtEta(seconds: number): string {
  const sec = Math.max(1, Math.round(seconds))
  const s = (n: number) => (lang === 'ru' ? `${n}с` : lang === 'fa' ? `${n}ث` : `${n}s`)
  const m = (n: number) => (lang === 'ru' ? `${n}м` : lang === 'fa' ? `${n}د` : `${n}m`)
  const h = (n: number) => (lang === 'ru' ? `${n}ч` : lang === 'fa' ? `${n}س` : `${n}h`)
  const d = (n: number) => (lang === 'ru' ? `${n}д` : lang === 'fa' ? `${n}روز` : `${n}d`)
  if (sec < 60) return `~${s(sec)}`
  const mins = Math.floor(sec / 60)
  const restS = sec % 60
  if (mins < 60) {
    if (restS === 0 || mins >= 10) return `~${m(mins)}`
    return `~${m(mins)} ${s(restS)}`
  }
  const hours = Math.floor(mins / 60)
  const restM = mins % 60
  if (hours < 24) {
    if (restM === 0) return `~${h(hours)}`
    return `~${h(hours)} ${m(restM)}`
  }
  const days = Math.floor(hours / 24)
  return `~${d(days)} ${h(hours % 24)}`
}

// --- the EMA tracker, ported 1:1 from the original's DownloadStats ---
class DownloadStats {
  startTs: number
  lastTs: number
  startBytes: number
  lastBytes: number
  emaBps: number
  totalBytes: number

  constructor(now: number, loaded: number, total: number) {
    this.startTs = now
    this.lastTs = now
    this.startBytes = loaded
    this.lastBytes = loaded
    this.emaBps = 0.0
    this.totalBytes = total
  }

  update(now: number, loaded: number, total: number): void {
    if (total > 0) this.totalBytes = total
    if (loaded < this.lastBytes || now - this.lastTs > 15.0) {
      this.startTs = now
      this.lastTs = now
      this.startBytes = loaded
      this.lastBytes = loaded
      this.emaBps = 0.0
      return
    }
    const dt = now - this.lastTs
    const db = loaded - this.lastBytes
    if (dt >= 0.25 && db >= 0) {
      const instBps = db / dt
      if (this.emaBps <= 0.0) {
        const totalDt = Math.max(0.1, now - this.startTs)
        const avgBps = Math.max(0.0, (loaded - this.startBytes) / totalDt)
        this.emaBps = avgBps <= 0.0 ? instBps : 0.5 * instBps + 0.5 * avgBps
      } else {
        this.emaBps = 0.3 * instBps + 0.7 * this.emaBps
      }
      this.lastTs = now
      this.lastBytes = loaded
    } else if (db > 0 && this.emaBps <= 0.0) {
      const totalDt = now - this.startTs
      if (totalDt >= 0.35) this.emaBps = (loaded - this.startBytes) / totalDt
    }
  }

  etaSeconds(loaded: number, total: number): number {
    if (this.emaBps <= 1.0 || total <= loaded) return -1.0
    return (total - loaded) / this.emaBps
  }
}

const stats = new Map<string, DownloadStats>()
const cellKeys = new Map<number, string>()

function identityOf(obj: JavaObject): number {
  try {
    return System.callStatic('identityHashCode', obj) as number
  } catch {
    return 0
  }
}

function keyForCell(cell: JavaObject): string {
  const cid = identityOf(cell)
  const known = cellKeys.get(cid)
  if (known !== undefined) return known
  try {
    const doc = cell.getField('documentAttach')
    if (doc !== null) {
      const name = FileLoader.callStatic('getDocumentFileName', doc)
      if (typeof name === 'string' && name !== '') {
        setCellKey(cid, name)
        return name
      }
      return `doc:${String(doc.getField('id'))}`
    }
  } catch {
  }
  return `cell:${cid}`
}

// cellKeys maps cell identities to names and must not grow unbounded while the user scrolls
// media-heavy chats; evict the oldest half alongside the stats cap
function setCellKey(cid: number, name: string): void {
  cellKeys.set(cid, name)
  if (cellKeys.size > 256) {
    for (const [key] of [...cellKeys.entries()].slice(0, 128)) cellKeys.delete(key)
  }
}

function trackProgress(key: string, downloaded: number, total: number): void {
  const now = Date.now() / 1000.0
  let st = stats.get(key)
  if (st === undefined) {
    stats.set(key, new DownloadStats(now, downloaded, total))
    if (stats.size > 256) {
      const oldest = [...stats.entries()]
        .sort((a, b) => a[1].lastTs - b[1].lastTs)
        .slice(0, 128)
      for (const [k] of oldest) stats.delete(k)
    }
  } else {
    st.update(now, downloaded, total)
  }
}

function buildLabel(loaded: number, total: number, bps: number, etaSec: number): string[] {
  const pct = total > 0 ? Math.min(100, Math.floor((loaded / total) * 100.0)) : 0
  const parts: string[] = [`${pct}%`]
  if (cfg.showSpeed && bps > 0) parts.push(fmtSpeed(bps))
  if (cfg.showEta) {
    if (etaSec > 0) parts.push(fmtEta(etaSec))
    else if (loaded >= total && total > 0) parts.push(STRINGS.done[lang] ?? 'done')
    else parts.push(bps <= 0 ? '...' : fmtEta(1.0))
  }
  const full = parts.join(' • ')
  if (parts.length >= 3) return [full, `${parts[0]} • ${parts[2]}`, parts[0]]
  return [full, parts[0]]
}

// --- JVM surface ---
const ChatMessageCell = xg.jvm.cls('org.telegram.ui.Cells.ChatMessageCell')
const FileLoader = xg.jvm.cls('org.telegram.messenger.FileLoader')
const Theme = xg.jvm.cls('org.telegram.ui.ActionBar.Theme')
const AndroidUtilities = xg.jvm.cls('org.telegram.messenger.AndroidUtilities')
const TextUtils = xg.jvm.cls('android.text.TextUtils')
const TruncateAt = xg.jvm.cls('android.text.TextUtils$TruncateAt')
const StaticLayout = xg.jvm.cls('android.text.StaticLayout')
const LayoutAlignment = xg.jvm.cls('android.text.Layout$Alignment')
const System = xg.jvm.cls('java.lang.System')

function dp(value: number): number {
  return AndroidUtilities.callStatic('dp', value) as number
}

// before: record progress for the EMA
xg.xposed.hookAllOverloads(ChatMessageCell, 'onProgressDownload', {
  before(ctx) {
    if (!cfg.enabled) return
    if (ctx.args.length !== 3) return
    const cell = ctx.thisObject
    if (cell === null) return
    const fileName = typeof ctx.args[0] === 'string' ? ctx.args[0] : ''
    const downloaded = Number(ctx.args[1])
    const total = Number(ctx.args[2])
    if (!(total > 0)) return
    const key = fileName !== '' ? fileName : keyForCell(cell)
    setCellKey(identityOf(cell), key)
    trackProgress(key, downloaded, total)
  },
})

// after: replace the "X of Y" subtitle layout with the telemetry line
xg.xposed.hookAllOverloads(ChatMessageCell, 'createLoadingProgressLayout', {
  after(ctx) {
    if (!cfg.enabled) return
    if (ctx.args.length !== 2) return
    const cell = ctx.thisObject
    if (cell === null) return
    const loaded = Number(ctx.args[0])
    const total = Number(ctx.args[1])
    if (!(total > 0)) return

    let doc: JavaObject | null = null
    try {
      doc = cell.getField('documentAttach')
    } catch {
    }
    if (doc === null) return

    const key = keyForCell(cell)
    const now = Date.now() / 1000.0
    let st = stats.get(key)
    if (st === undefined) {
      st = new DownloadStats(now, loaded, total)
      stats.set(key, st)
    } else if (st.lastBytes !== loaded) {
      st.update(now, loaded, total)
    }

    let paint: JavaObject | null = null
    try {
      paint = Theme.getStaticField('chat_infoPaint')
    } catch {
    }
    if (paint === null) return

    let bgW = 0
    let infoW = 0
    let docW = 0
    try {
      bgW = Number(cell.getField('backgroundWidth')) || 0
      infoW = Number(cell.getField('infoWidth')) || 0
      docW = Number(cell.getField('docTitleWidth')) || 0
    } catch {
    }
    let maxW = Math.max(infoW, docW, bgW > dp(100) ? bgW - dp(68) : dp(160))
    if (bgW > dp(68)) maxW = Math.min(maxW, bgW - dp(48))
    maxW = Math.max(dp(72), maxW)

    const candidates = buildLabel(loaded, total, st.emaBps, st.etaSeconds(loaded, total))
    let chosen = candidates[candidates.length - 1]
    for (const cand of candidates) {
      try {
        if ((paint.call('measureText', cand) as number) <= maxW) {
          chosen = cand
          break
        }
      } catch {
      }
    }

    try {
      const ellipsized = String(
        TextUtils.callStatic('ellipsize', chosen, paint, maxW, TruncateAt.getStaticField('END')),
      )
      const measured = Math.ceil(paint.call('measureText', ellipsized) as number) + dp(2)
      const w = Math.max(dp(16), Math.min(maxW + dp(4), measured))
      const layout = new StaticLayout(
        ellipsized,
        paint,
        w,
        LayoutAlignment.getStaticField('ALIGN_NORMAL'),
        1.0,
        0.0,
        false,
      )
      cell.setField('loadingProgressLayout', layout)
    } catch (error) {
      console.warn('download-eta: layout build failed', error)
    }
  },
})

// --- settings ---

const page = xg.ui.settingsPage({
  title: STRINGS.title[lang] ?? 'Download Speed & ETA',
  items: () => [
    xg.ui.check({
      text: t('enabled'),
      subtitle: t('enabledSub'),
      icon: xg.icons.common('download'),
      checked: cfg.enabled,
      onChange: () => {
        cfg.enabled = !cfg.enabled
        saveCfg()
        page.invalidate()
      },
    }),
    xg.ui.check({
      text: t('showSpeed'),
      subtitle: t('showSpeedSub'),
      icon: xg.icons.common('refresh'),
      checked: cfg.showSpeed,
      onChange: () => {
        cfg.showSpeed = !cfg.showSpeed
        saveCfg()
        page.invalidate()
      },
    }),
    xg.ui.check({
      text: t('showEta'),
      subtitle: t('showEtaSub'),
      icon: xg.icons.common('star'),
      checked: cfg.showEta,
      onChange: () => {
        cfg.showEta = !cfg.showEta
        saveCfg()
        page.invalidate()
      },
    }),
    xg.ui.separator(t('autoNote')),
  ],
})

xg.registerSettings(page)

console.log('download-eta ready')
