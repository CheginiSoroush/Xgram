// Modrinth Search — port of the exteraGram plugin "shareui_modrinth" (@shareui/@doctashare v1.2.0).
// Five dot commands search modrinth.com for Minecraft content and send the top hit as a card:
// .srcmod (mods), .srctp (resource packs), .srcplug (plugins), .srcdata (datapacks), .srcshd (shaders).
// Audit (porting guide §1.2): the original is clean — its only network host is
// api.modrinth.com/v2/search; no exec, no self-update, no telemetry. Ported 1:1: same commands,
// same single-result limit, same markdown card shape (title, author, downloads, description,
// download link). Port changes:
// - The custom "exteraGram-SearchByShareui" User-Agent is dropped; the engine sends its own UA.
// - The ru/en locale switch becomes en/ru/fa driven by the app language.

import { makeT, type Strings } from '../shared/util.js'
const STRINGS: Strings = {
  title: { en: 'Modrinth Search', ru: 'Поиск Modrinth', fa: 'جستجوی Modrinth' },
  usageTitle: { en: 'Commands', ru: 'Команды', fa: 'دستورها' },
  usage: {
    en: '.srcmod — mods\n.srctp — resource packs\n.srcplug — plugins\n.srcdata — datapacks\n.srcshd — shaders',
    ru: '.srcmod — моды\n.srctp — ресурспаки\n.srcplug — плагины\n.srcdata — датапаки\n.srcshd — шейдеры',
    fa: 'srcmod. — مادها\nsrctp. — پک منابع\nsrcplug. — پلاگین‌ها\nsrcdata. — دیتاپک‌ها\nsrcshd. — شیدرها',
  },
  usageHint: { en: 'Append the query, e.g. .srcmod sodium', ru: 'Добавьте запрос, например: .srcmod sodium', fa: 'عبارت را در انتهای دستور بنویسید، مثلاً srcmod. sodium' },
  searching: { en: 'Searching modrinth.com…', ru: 'Ищу на modrinth.com…', fa: 'در حال جستجو در modrinth.com…' },
  usageCmd: { en: 'Usage: {cmd} <query>', ru: 'Пример: {cmd} <запрос>', fa: 'قالب درست: {cmd} <عبارت>' },
  notFound: { en: 'Nothing found', ru: 'Ничего не найдено', fa: 'چیزی پیدا نشد' },
  unreachable: { en: 'modrinth.com is not responding — try again later', ru: 'modrinth.com не отвечает — попробуйте позже', fa: 'modrinth.com پاسخ نمی‌دهد — بعداً تلاش کنید' },
  connection: { en: 'Network error — check your internet', ru: 'Ошибка сети — проверьте интернет', fa: 'خطای شبکه — اینترنت را بررسی کنید' },
  error: { en: 'Search error: {e}', ru: 'Ошибка поиска: {e}', fa: 'خطای جستجو: {e}' },
  downloads: { en: 'Downloads', ru: 'Загрузки', fa: 'دانلودها' },
  description: { en: 'Description', ru: 'Описание', fa: 'توضیح' },
  download: { en: 'Download', ru: 'Скачать', fa: 'دانلود' },
}
const t = makeT(STRINGS)

const API_URL = 'https://api.modrinth.com/v2/search'

const COMMANDS: Record<string, string> = {
  '.srcmod': 'mod',
  '.srctp': 'resourcepack',
  '.srcplug': 'plugin',
  '.srcdata': 'datapack',
  '.srcshd': 'shader',
}

interface Hit {
  title?: unknown
  author?: unknown
  downloads?: unknown
  description?: unknown
  slug?: unknown
}

async function searchOnce(query: string, projectType: string): Promise<Hit | null> {
  const facets = JSON.stringify([[`project_type:${projectType}`]])
  const url = `${API_URL}?query=${encodeURIComponent(query)}&facets=${encodeURIComponent(facets)}&limit=1`
  const response = await fetch(url, { timeout: 10000 })
  if (response.status >= 500) throw new Error('hosting')
  if (response.status >= 400) throw new Error(response.status === 404 ? 'not-found' : `api-${response.status}`)
  if (!response.ok) throw new Error('general')
  const data = (await response.json()) as { hits?: Hit[] }
  const hits = data.hits ?? []
  return hits.length > 0 ? hits[0]! : null
}

function fmtNumber(value: unknown): string {
  const n = Number(value)
  if (!Number.isFinite(n) || n <= 0) return '0'
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(1)}M`
  if (n >= 1_000) return `${(n / 1_000).toFixed(1)}K`
  return String(Math.round(n))
}

// every line goes through the md tag as a parameter, so user-visible strings from the API
// cannot inject markdown formatting into the card
function cardOf(hit: Hit, projectType: string): TextWithEntities {
  const name = String(hit.title ?? '')
  const author = String(hit.author ?? '')
  const authorUrl = `https://modrinth.com/user/${encodeURIComponent(author)}`
  const slug = String(hit.slug ?? '')
  const url = `https://modrinth.com/${projectType}/${slug}`
  const downloads = fmtNumber(hit.downloads)
  const desc = String(hit.description ?? '').trim()
  const head = author === ''
    ? xg.utils.md`**${name}**`
    : xg.utils.md`**${name}** by [${author}](${authorUrl})`
  return xg.utils.joinTextWithEntities([
    head,
    xg.utils.md`${t('downloads')}: ${downloads}`,
    xg.utils.md`${t('description')}: ${desc}`,
    xg.utils.md`[${t('download')}](${url})`,
  ], '\n')
}

xg.interceptSendMessage({}, ctx => {
  const text = ctx.message.text.text.trim()
  const lower = text.toLowerCase()
  let projectType: string | null = null
  let command = ''
  for (const cmd of Object.keys(COMMANDS)) {
    if (lower.startsWith(cmd)) {
      command = cmd
      projectType = COMMANDS[cmd]!
      break
    }
  }
  if (projectType === null) return 'send'

  const query = text.slice(command.length).trim()
  if (query === '') {
    void xg.ui.bulletin({ text: t('usageCmd').replace('{cmd}', command), icon: xg.icons.animation('error') })
    return 'drop'
  }

  void (async () => {
    try {
      void xg.ui.bulletin({ text: t('searching'), icon: xg.icons.animation('info') })
      const hit = await searchOnce(query, projectType!)
      if (hit === null) {
        await ctx.account.sendMessage(ctx.message.peer, t('notFound'), {
          replyToMessageId: ctx.message.reply?.messageId,
          topicId: ctx.message.topicId ?? undefined,
        })
        return
      }
      await ctx.account.sendMessage(ctx.message.peer, cardOf(hit, projectType!), {
        replyToMessageId: ctx.message.reply?.messageId,
        topicId: ctx.message.topicId ?? undefined,
      })
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error)
      const text = message === 'hosting' ? t('unreachable')
        : message === 'not-found' ? t('notFound')
        : message === 'general' || message.startsWith('api-') ? t('error').replace('{e}', message)
        : t('connection')
      void xg.ui.bulletin({ text, icon: xg.icons.animation('error') })
    }
  })()
  return 'drop'
})

const page = xg.ui.settingsPage({
  title: 'Modrinth Search',
  items: () => [
    xg.ui.header(t('usageTitle')),
    xg.ui.separator(t('usage')),
    xg.ui.separator(t('usageHint')),
  ],
})

xg.registerSettings(page)

console.log('modrinth-search ready')

export {}
