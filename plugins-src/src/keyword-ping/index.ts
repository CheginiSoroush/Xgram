// Keyword Ping — port of the exteraGram plugin "keyword_ping" (@piganet).
// Watches every incoming message and pops a bulletin when one contains one of your keywords.
// The original registered TL_updateNewMessage/TL_updateNewChannelMessage hooks; here the
// high-level xg.onNewMessage covers both, so one handler suffices. The keyword list and the
// toggles are kept; the master enable switch is dropped (the plugin list is the toggle).
// A bulletin button opens the chat where the keyword was hit.

import { dialogName, loadJson, makeT, saveJson, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Keyword ping', ru: 'Напоминания о словах', fa: 'هشدار کلیدواژه' },
  keywords: { en: 'Keywords', ru: 'Ключевые слова', fa: 'کلیدواژه‌ها' },
  addKeyword: { en: 'Add keyword', ru: 'Добавить слово', fa: 'افزودن کلیدواژه' },
  keywordHint: { en: 'e.g. release', ru: 'напр. релиз', fa: 'مثلاً انتشار' },
  ignoreCase: { en: 'Ignore case', ru: 'Без учёта регистра', fa: 'بی‌توجهی به بزرگ/کوچکی حروف' },
  ignoreCaseSub: { en: 'Hello and hello count as the same keyword', ru: 'Hello и hello считаются одним словом', fa: 'Hello و hello یکی شمرده می‌شوند' },
  alertInCurrent: { en: 'Alert in the open chat too', ru: 'Напоминать и в открытом чате', fa: 'هشدار در چت باز هم بده' },
  alertInCurrentSub: { en: 'Off: the chat you are looking at stays quiet', ru: 'Выкл: чат на экране не беспокоится', fa: 'خاموش: چتی که داخلش هستید ساکت می‌ماند' },
  delete: { en: 'Delete', ru: 'Удалить', fa: 'حذف' },
  empty: { en: 'No keywords yet. Add the words you want to be pinged for.', ru: 'Слов пока нет. Добавьте те, за которыми хотите следить.', fa: 'هنوز کلیدواژه‌ای ندارید. واژه‌هایی را که منتظرشان هستید اضافه کنید.' },
  hit: { en: 'Keyword "{k}"', ru: 'Слово «{k}»', fa: 'کلیدواژه «{k}»' },
  open: { en: 'Open chat', ru: 'Открыть чат', fa: 'باز کردن چت' },
  invalidKeyword: { en: 'The keyword cannot be empty', ru: 'Слово не может быть пустым', fa: 'کلیدواژه نمی‌تواند خالی باشد' },
  duplicate: { en: 'This keyword already exists', ru: 'Такое слово уже есть', fa: 'این کلیدواژه از قبل هست' },
}

const t = makeT(STRINGS)

const SET_KEYWORDS = 'keyword-ping:keywords'
const SET_IGNORE_CASE = 'keyword-ping:ignore-case'
const SET_ALERT_IN_CURRENT = 'keyword-ping:alert-in-current'
const MAX_SEEN = 300
const SNIPPET = 80

const seen = new Set<string>()

function keywords(): string[] {
  return loadJson<string[]>(SET_KEYWORDS, [])
}

function snippet(text: string): string {
  return text.length <= SNIPPET ? text : `${text.slice(0, SNIPPET)}…`
}

function isCurrentScreen(dialogId: number): boolean {
  try {
    const screen = xg.ui.getCurrentScreen()
    return screen !== null && screen.type === 'chat' && screen.dialogId === dialogId
  } catch {
    return false
  }
}

const page = xg.ui.settingsPage({
  title: t('title'),
  items: () => {
    const items: xg.UIElement[] = [
      xg.ui.check({
        id: 'ignore-case',
        text: t('ignoreCase'),
        subtitle: t('ignoreCaseSub'),
        checked: loadJson<boolean>(SET_IGNORE_CASE, true),
        onChange: value => saveJson(SET_IGNORE_CASE, value),
      }),
      xg.ui.check({
        id: 'alert-in-current',
        text: t('alertInCurrent'),
        subtitle: t('alertInCurrentSub'),
        checked: loadJson<boolean>(SET_ALERT_IN_CURRENT, true),
        onChange: value => saveJson(SET_ALERT_IN_CURRENT, value),
      }),
      xg.ui.header(t('keywords')),
      xg.ui.button({
        id: 'add',
        text: t('addKeyword'),
        icon: xg.icons.common('plus'),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t('addKeyword'), hint: t('keywordHint') })
            if (value === null) return
            const keyword = value.trim()
            if (keyword === '') {
              void xg.ui.bulletin({ text: t('invalidKeyword'), icon: xg.icons.animation('error') })
              return
            }
            const list = keywords()
            const same = list.some(item => item.toLowerCase() === keyword.toLowerCase())
            if (same) {
              void xg.ui.bulletin({ text: t('duplicate'), icon: xg.icons.animation('error') })
              return
            }
            saveJson(SET_KEYWORDS, [...list, keyword])
            page.invalidate()
          })()
        },
      }),
    ]
    const list = keywords()
    if (list.length === 0) items.push(xg.ui.separator(t('empty')))
    for (const keyword of list) {
      items.push(xg.ui.button({
        id: `kw-${keyword}`,
        text: keyword,
        icon: xg.icons.common('pin'),
        onClick: (anchor) => {
          anchor.openMenu([
            {
              text: t('delete'),
              danger: true,
              onClick: () => {
                saveJson(SET_KEYWORDS, keywords().filter(item => item !== keyword))
                page.invalidate()
              },
            },
          ])
        },
      }))
    }
    return items
  },
})

xg.registerSettings(page)

xg.onNewMessage((message, account) => {
  if (message.out || message.isService || message.dialogId === null) return
  const text = message.text
  if (typeof text !== 'string' || text === '') return

  const ignoreCase = loadJson<boolean>(SET_IGNORE_CASE, true)
  const needle = ignoreCase ? text.toLowerCase() : text
  const hit = keywords().find(keyword => needle.includes(ignoreCase ? keyword.toLowerCase() : keyword))
  if (hit === undefined) return

  const dialogId = message.dialogId
  // string (dialog, id) pair key: a numeric sum collides across dialogs (adjacent marked channel
  // ids advance together with message ids), silently swallowing a legitimate alert
  const key = `${dialogId}:${message.id ?? 0}`
  if (seen.has(key)) return
  seen.add(key)
  while (seen.size > MAX_SEEN) {
    seen.delete(seen.values().next().value as string)
  }

  if (!loadJson<boolean>(SET_ALERT_IN_CURRENT, true) && isCurrentScreen(dialogId)) return

  void (async () => {
    const result = await xg.ui.bulletin({
      text: `${dialogName(account, dialogId)} — ${t('hit').replace('{k}', hit)}`,
      subtitle: snippet(text),
      icon: xg.icons.animation('info'),
      button: t('open'),
    })
    if (result === 'button') xg.ui.openPage({ type: 'chat', dialogId })
  })().catch(() => {})
})

console.log('keyword-ping ready')
