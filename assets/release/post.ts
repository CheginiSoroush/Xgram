import { html } from '@mtcute/node'
import { joinTextWithEntities } from '@mtcute/node/utils.js'
import { flat, esc, GROUP_TITLE, GROUPS, stripLinks, type Lang, type Sections, type Track } from './lib'

type Rich = ReturnType<typeof html>

export interface PostInfo {
  base: string
  label: string
  track: Track
  repo: string
  prevTag?: string
  tag?: string
}

/** The updater (UpdateHelper.kt) searches for these exact tags and clips its dialog to the first blockquote. */
export const TAG = { beta: '#prerelease', release: '#release' } as const

const BETA_WARNING = html`<i>نسخه‌ی پیش‌انتشار برای تست است؛ ناپایدار است و ممکن است کرش کند یا درست کار نکند.</i>`
const MD_BETA_WARNING_TEXT = 'نسخه‌ی پیش‌انتشار برای تست است؛ ناپایدار است و ممکن است کرش کند یا درست کار نکند.'
const MAIN_HANDLE = (process.env.TELEGRAM_MAIN_CHANNEL || '@xgramapp').replace('@', '')
/** The support bot gets a visible mention in every channel post: updates, downloads and support live there. */
const BOT_HANDLE = (process.env.TELEGRAM_BOT_HANDLE || 'xgramci_bot').replace('@', '')

const join = (parts: (Rich | null)[], sep: string) => joinTextWithEntities(parts.filter((p): p is Rich => p !== null), sep)

/** `[text](url)` becomes a link, `**text**` bold, everything else is escaped. */
export function rich(text: string): Rich {
  const lines = text.split('\n').map(l => l.trim()).filter(Boolean).map((line) => {
    const parts: Rich[] = []
    let last = 0
    for (const m of line.matchAll(/\[([^\]]+)\]\(([^)]+)\)|\*\*([^*]+)\*\*/g)) {
      if (m.index > last) parts.push(html`${esc(line.slice(last, m.index))}`)
      parts.push(m[1] !== undefined ? html`<a href="${m[2]}">${esc(m[1])}</a>` : html`<b>${esc(m[3])}</b>`)
      last = m.index + m[0].length
    }
    if (last < line.length) parts.push(html`${esc(line.slice(last))}`)
    return parts.length === 1 ? parts[0] : joinTextWithEntities(parts, '')
  })
  return joinTextWithEntities(lines, '\n')
}

/** Note lines for one language: bold group title only when the language uses more than `new`. */
export function noteLines(s: Sections[Lang], lang: Lang, links: boolean): string[] {
  const used = GROUPS.filter(g => s[g].length)
  const text = (b: string) => `– ${links ? b : stripLinks(b)}`
  if (used.length === 1 && used[0] === 'new') return s.new.map(text)
  return used.flatMap(g => [`**${GROUP_TITLE[lang][g]}**`, ...s[g].map(text)])
}

/** Both release-note languages in one block: persian first, english right after, each with its own flag header. */
export function bilingualNoteLines(notes: Sections, links: boolean): string[] {
  const header: Record<Lang, string> = { fa: '**🇮🇷 تغییرات این نسخه**', en: '**🇬🇧 What’s new**' }
  return (['fa', 'en'] as Lang[]).flatMap(lang => {
    const lines = flat(notes[lang])
    if (!lines.length) return []
    return [header[lang], ...noteLines(notes[lang], lang, links)]
  })
}

const title = (info: PostInfo) => html`<b>Xgram ${info.base} · ${info.label}</b>`

function footer(info: PostInfo): Rich {
  return join([html`${TAG[info.track]} · @${MAIN_HANDLE} · 🤖 <a href="https://t.me/${BOT_HANDLE}">@${BOT_HANDLE}</a>`], '\n')
}

/** Caption under the APK. The notes sit in the first blockquote, which is what the updater shows. */
export function captionFor(info: PostInfo, notes: string[]): Rich {
  const build = (lines: string[]) => join([
    title(info),
    info.track === 'beta' ? BETA_WARNING : null,
    html`<blockquote expandable>${rich(lines.join('\n'))}</blockquote>`,
    footer(info),
  ], '\n\n')
  return build(notes)
}

/** Telegram caps a caption at 1024 characters: keep the first and last N lines until it fits. */
export function fitCaption(info: PostInfo, notes: string[], limit = 1000): Rich {
  const full = captionFor(info, notes)
  if (full.text.length <= limit) return full
  for (let n = Math.floor(notes.length / 2); n >= 1; n--) {
    const cut = captionFor(info, [...notes.slice(0, n), '...', ...notes.slice(-n)])
    if (cut.text.length <= limit) return cut
  }
  return captionFor(info, [`به‌روزرسانی ${info.base} / Update ${info.base}`])
}

export interface MainPost {
  first: Rich
  reply: Rich | null
}

/** Release post in the main channel: bilingual notes, links and tags. Falls back to whichever language has content. */
export function mainPost(info: PostInfo, notes: Sections, downloadUrl: string, extra: string, maxChars = 3800): MainPost {
  const head = html`<b>Xgram ${info.base} · ${info.label}</b> — <a href="${downloadUrl}">دانلود / Download</a>`
  const tags = html`${TAG.release} · @${MAIN_HANDLE} · 🤖 <a href="https://t.me/${BOT_HANDLE}">@${BOT_HANDLE}</a>`
  const main = rich(bilingualNoteLines(notes, true).join('\n'))
  const note = extra ? html`${esc(extra)}` : null

  const whole = join([head, note, main, tags], '\n\n')
  if (whole.text.length <= maxChars) return { first: whole, reply: null }
  return {
    first: whole,
    reply: null,
  }
}

export const RICH_LIMIT = 32000

const MD_BETA_WARNING = `*${MD_BETA_WARNING_TEXT} / Pre-release build for testing — unstable and may crash.*`

export interface RichSection { title: string, lines: string[] }
export interface RichApk { id: string, file: string, variant: string }

const mdEsc = (s: string) => s.replace(/</g, '&lt;').replace(/>/g, '&gt;')

export function richSections(s: Sections[Lang], lang: Lang, links: boolean): RichSection[] {
  return GROUPS.filter(g => s[g]?.length).map(g => ({ title: GROUP_TITLE[lang][g], lines: s[g].map(b => (links ? b : stripLinks(b))) }))
}

export function apkVariant(file: string): string {
  const m = file.match(/-(plugins-)?(arm64|armeabi-v7a)-/)
  if (!m) return file
  return `${m[2] === 'arm64' ? 'arm64' : 'arm7'}${m[1] ? ' · plugins' : ''}`
}

export const richApks = (files: string[]): RichApk[] => files.map((file, i) => ({ id: `apk${i}`, file, variant: apkVariant(file) }))

const mdHeadings = (sections: RichSection[]) => sections
  .filter(s => s.lines.length)
  .map(s => `### ${s.title}\n${s.lines.map(l => `- ${mdEsc(l)}`).join('\n')}`)
  .join('\n\n')

const changelog = (title: string, sections: RichSection[], open = false) => `<details${open ? ' open' : ''}><summary><strong>${title}</strong></summary>\n\n${mdHeadings(sections) || '- ...'}\n\n</details>`

function cutSections(sections: RichSection[], n: number): RichSection[] {
  return sections.map(s => ({ ...s, lines: s.lines.length > n * 2 ? [...s.lines.slice(0, n), '...', ...s.lines.slice(-n)] : s.lines }))
}

function fitRich(render: (cut: (s: RichSection[]) => RichSection[]) => string, longest: number, limit: number): string {
  const full = render(s => s)
  if (full.length <= limit) return full
  for (let n = Math.floor(longest / 2); n >= 1; n--) {
    const cut = render(s => cutSections(s, n))
    if (cut.length <= limit) return cut
  }
  return render(s => s.map(x => ({ ...x, lines: ['...'] })))
}

const richTitle = (info: PostInfo) => `##### Xgram ${info.base} · ${info.label}`
const richTags = (tag: string) => `<footer>${tag} · @${MAIN_HANDLE} · 🤖 [@${BOT_HANDLE}](https://t.me/${BOT_HANDLE})</footer>`
const richFiles = (apks: RichApk[]) => apks.map(a => `![](tg://document?id=${a.id} "${a.variant}")`).join('\n')
const richHead = (...items: (string | null)[]) => items.filter(Boolean).map(i => `- ${i}`).join('\n')
const longestOf = (...groups: RichSection[][]) => Math.max(0, ...groups.flat().map(s => s.lines.length))

export function richCiPost(info: PostInfo, sections: RichSection[], apks: RichApk[], limit = RICH_LIMIT): string {
  return fitRich(cut => [
    richTitle(info),
    richHead(info.track === 'beta' ? MD_BETA_WARNING : null),
    richFiles(apks),
    changelog('چه چیزهایی تازه / What’s new', cut(sections), true),
    richTags(TAG[info.track]),
  ].filter(Boolean).join('\n\n'), longestOf(sections), limit)
}

/** Both release-note languages as rich sections: persian first, english after, each heading carrying its flag. */
export function richBilingualSections(notes: Sections, links: boolean): RichSection[] {
  const out: RichSection[] = []
  for (const lang of ['fa', 'en'] as Lang[]) {
    const flag = lang === 'fa' ? '🇮🇷' : '🇬🇧'
    for (const section of richSections(notes[lang], lang, links)) {
      out.push({ title: `${flag} ${section.title}`, lines: section.lines })
    }
  }
  return out
}

/** Rich release post for the main channel: one collapsible block with both languages. */
export function richMainPost(info: PostInfo, notes: Sections, apks: RichApk[], extra: string, limit = RICH_LIMIT): string {
  const main: RichSection[] = richBilingualSections(notes, true)
  return fitRich(cut => [
    richTitle(info),
    richHead(info.track === 'beta' ? MD_BETA_WARNING : null),
    extra ? mdEsc(extra) : null,
    richFiles(apks),
    changelog('چه چیزهایی تازه / What’s new', cut(main), true),
    richTags(TAG.release),
  ].filter(Boolean).join('\n\n'), longestOf(main), limit)
}
