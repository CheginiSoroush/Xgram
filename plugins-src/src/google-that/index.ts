// GoogleThat+ — port of the exteraGram plugin "GoogleThat+" (shareui_gtht 1.0.5 by
// @shareui/@doctashare, original by @zwylair). Builds a search-engine link for a query
// and sends it back into the chat. The original showed a spinner dialog and re-sent the
// message through the client queue; building the link is instant, so this port answers
// in place through the send interceptor instead. The Russian-only output is localized
// (en/fa/ru by app language) and the configurable command is kept (the interceptor runs
// unfiltered and matches the configured command itself). No network access at all.

import { makeT, type Strings } from '../shared/util.js'
const STRINGS: Strings = {
  engine: { en: 'Search engine', ru: 'Поисковая система', fa: 'موتور جستجو' },
  command: { en: 'Command', ru: 'Команда', fa: 'دستور' },
  commandInfo: {
    en: 'The word that triggers the link, e.g. .search cats',
    ru: 'Слово, запускающее ссылку, например .search cats',
    fa: 'واژه‌ای که لینک را می‌سازد، مثلا search. cats',
  },
  suffix: { en: 'Add a "click" hint to the link', ru: 'Добавлять «жми» к ссылке', fa: 'افزودن راهنمای «کلیک کنید» به لینک' },
  query: { en: 'Query', ru: 'Запрос', fa: 'جستجو' },
  result: { en: 'Result', ru: 'Результат', fa: 'نتیجه' },
  click: { en: ' <- click', ru: ' <-- жми', fa: ' <- کلیک کنید' },
  emptyCommand: { en: 'Command must not be empty', ru: 'Команда не может быть пустой', fa: 'دستور نمی‌تواند خالی باشد' },
  enterQuery: { en: 'Enter a query after the command', ru: 'Введите запрос после команды', fa: 'بعد از دستور عبارت جستجو را بنویسید' },
}

const t = makeT(STRINGS)

const SET_COMMAND = 'command'
const SET_ENGINE = 'engine'
const SET_SUFFIX = 'suffix'

const ENGINES: { name: string; url: string }[] = [
  { name: 'Google', url: 'https://www.google.com/search?q=' },
  { name: 'Bing', url: 'https://www.bing.com/search?q=' },
  { name: 'Yahoo', url: 'https://search.yahoo.com/search?p=' },
  { name: 'DuckDuckGo', url: 'https://duckduckgo.com/?q=' },
  { name: 'Baidu', url: 'https://www.baidu.com/s?wd=' },
  { name: 'Yandex', url: 'https://yandex.com/search/?text=' },
  { name: 'Ecosia', url: 'https://www.ecosia.org/search?q=' },
  { name: 'LetMeGoogleThatForYou', url: 'https://letmegooglethat.com/?q=' },
]

function command(): string {
  const value = (localStorage.getItem(SET_COMMAND) ?? '.search').trim()
  return value === '' ? '.search' : value
}

function suffixOn(): boolean {
  return (localStorage.getItem(SET_SUFFIX) ?? '1') === '1'
}

function engineIndex(): number {
  const raw = Number(localStorage.getItem(SET_ENGINE) ?? '0')
  return Number.isInteger(raw) && raw >= 0 && raw < ENGINES.length ? raw : 0
}

xg.interceptSendMessage({}, ctx => {
  const text = ctx.message.text.text.trim()
  const cmd = command()
  const lower = text.toLowerCase()
  if (!lower.startsWith(cmd.toLowerCase() + ' ')) return 'send'

  const query = text.slice(cmd.length).trim()
  if (query === '') {
    void xg.ui.bulletin({ text: t('enterQuery'), icon: xg.icons.common('search') })
    return 'drop'
  }

  const engine = ENGINES[engineIndex()]
  const url = engine.url + encodeURIComponent(query)
  const parts = [
    xg.utils.md`**${t('query')}:** \`${query}\``,
    xg.utils.md`**${t('engine')}:** ${engine.name}`,
    xg.utils.md`[${t('result')}](${url})${suffixOn() ? t('click') : ''}`,
  ]
  ctx.message.text = xg.utils.joinTextWithEntities(parts, '\n')
  return 'send'
})

const page = xg.ui.settingsPage({
  title: 'GoogleThat+',
  items: () => {
    const engine = ENGINES[engineIndex()]
    const items: xg.UIElement[] = [
      xg.ui.header(t('command')),
      xg.ui.button({
        id: 'command',
        text: t('command'),
        subtitle: command(),
        icon: xg.icons.common('edit'),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t('command'), hint: t('commandInfo'), value: command() })
            if (value === null) return
            if (value.trim() === '') {
              void xg.ui.bulletin({ text: t('emptyCommand'), icon: xg.icons.animation('error') })
              return
            }
            localStorage.setItem(SET_COMMAND, value.trim())
            page.invalidate()
          })()
        },
      }),
      xg.ui.select({
        id: 'engine',
        text: t('engine'),
        icon: xg.icons.common('search'),
        items: ENGINES.map(e => e.name),
        selected: engineIndex(),
        onChange: index => {
          localStorage.setItem(SET_ENGINE, String(index))
          page.invalidate()
        },
      }),
      xg.ui.check({
        id: 'suffix',
        text: t('suffix'),
        icon: xg.icons.common('link'),
        checked: suffixOn(),
        onChange: checked => {
          localStorage.setItem(SET_SUFFIX, checked ? '1' : '0')
        },
      }),
    ]
    return items
  },
})

void xg.registerSettings(page)
