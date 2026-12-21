import { makeT, type Strings } from '../shared/util'

const STRINGS: Strings = {
  settingsTitle: { en: 'Persian Typography', fa: 'فارسی‌ساز متن' },
  general: { en: 'Rules', fa: 'قواعد' },
  master: { en: 'Fix outgoing Persian text', fa: 'اصلاح متن فارسی خروجی' },
  masterInfo: {
    en: 'Runs when you send a message containing Persian letters. Commands like /start stay untouched.',
    fa: 'زمانی که پیامی حاوی حروف فارسی بفرستید اجرا می‌شود. دستورهایی مثل /start دست‌نخورده می‌مانند.',
  },
  arabicChars: { en: 'Arabic letters to Persian', fa: 'تبدیل حروف عربی به فارسی' },
  arabicCharsInfo: {
    en: 'ي to ی and ك to ک so searches and tags match.',
    fa: 'تبدیل «ي» به «ی» و «ك» به «ک» تا جست‌وجو و تگ‌ها درست کار کنند.',
  },
  halfSpace: { en: 'Half-space (ZWNJ)', fa: 'نیم‌فاصله' },
  halfSpaceInfo: {
    en: 'میروم becomes می‌روم, کتاب ها becomes کتاب‌ها.',
    fa: 'میروم به «می‌روم» و کتاب ها به «کتاب‌ها» تبدیل می‌شود.',
  },
  gluedVerbs: { en: 'Glued verbs', fa: 'افعال چسبیده' },
  gluedVerbsInfo: {
    en: 'A curated list of common verb forms written without their half-space, like میروم to می‌روم.',
    fa: 'فهرست پرکاربرد افعالی که بدون نیم‌فاصله تایپ می‌شوند، مثل میروم به «می‌روم».',
  },
  punctuation: { en: 'Space before punctuation', fa: 'فاصله پیش از علائم نگارشی' },
  punctuationInfo: {
    en: 'Removes a stray space before ، ؛ ؟ ! .',
    fa: 'فاصله اضافه پیش از «، ؛ ؟ ! .» را حذف می‌کند.',
  },
  persianDigits: { en: 'Latin digits to Persian', fa: 'تبدیل ارقام لاتین به فارسی' },
  persianDigitsInfo: {
    en: '123 becomes ۱۲۳. Links and phone numbers are left alone.',
    fa: '۱۲۳ به‌جای 123 نوشته می‌شود. لینک‌ها و شماره تلفن‌ها دست‌نخورده می‌مانند.',
  },
  testTitle: { en: 'Preview', fa: 'پیش‌نمایش' },
  testPrompt: { en: 'Text to preview', fa: 'متن برای پیش‌نمایش' },
  testBefore: { en: 'Before', fa: 'قبل' },
  testAfter: { en: 'After', fa: 'بعد' },
}

const t = makeT(STRINGS)

const SET_ENABLED = 'enabled'
const SET_ARABIC = 'arabicChars'
const SET_HALFSAPCE = 'halfSpace'
const SET_GLUED = 'gluedVerbs'
const SET_PUNCT = 'punctuation'
const SET_DIGITS = 'persianDigits'

function isOn(key: string, fallback: boolean): boolean {
  const raw = localStorage.getItem(key)
  if (raw === null) return fallback
  return raw === '1'
}

interface Edit {
  start: number
  end: number
  replacement: string
}

const ZWNJ = '\u200C'

const ARABIC_TO_PERSIAN: Record<string, string> = {
  'ي': 'ی',
  'ك': 'ک',
}

const DIGIT_MAP = ['۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹']

const SUFFIXES = ['ها', 'های', 'هایی', 'تر', 'ترین']
const PREFIXES = ['نمی', 'می']

/**
 * Common verb forms people type without the half-space, mapped to their fixed spelling.
 * Built from verb stems so the list stays auditable.
 */
const VERB_BODIES = [
  // رفتن
  'روم', 'روی', 'رویم', 'روید', 'روند', 'ره', 'رن', 'ریم', 'رید', 'رفتم', 'رفتی', 'رفت', 'رفتیم', 'رفتید', 'رفتن',
  // شدن
  'شوم', 'شود', 'شم', 'شی', 'شه', 'شیم', 'شید', 'شن', 'شوند', 'شدم', 'شدی', 'شد', 'شدیم', 'شدن',
  // کردن
  'کنم', 'کنی', 'کنه', 'کنیم', 'کنید', 'کنن', 'کنند', 'کردم', 'کردی', 'کرد', 'کردیم', 'کردن',
  // دادن
  'دم', 'دی', 'ده', 'دن', 'دهم', 'دهی', 'دهد', 'دهیم', 'دهید', 'دهند', 'دادم', 'دادی', 'داد', 'دادیم', 'دادن',
  // دیدن
  'بینم', 'بینی', 'بینه', 'بینیم', 'بینید', 'بینن', 'بینند', 'دیدم', 'دیدی', 'دید', 'دیدیم', 'دیدن',
  // گفتن
  'گم', 'گی', 'گه', 'گن', 'گفتم', 'گفتی', 'گفت', 'گفتیم', 'گفتن', 'گویم', 'گویی', 'گوید', 'گوییم', 'گویند',
  // دانستن / دونستن
  'دونم', 'دونی', 'دونه', 'دونن', 'دونستم', 'دونست', 'دانم', 'دانی', 'داند',
  // خواستن
  'خوام', 'خوای', 'خواد', 'خوایم', 'خواید', 'خوان', 'خواهم', 'خواهی', 'خواهد', 'خواهیم', 'خواهند',
  // خواندن
  'خونم', 'خونی', 'خونه', 'خونن', 'خوانم', 'خوانی', 'خواند',
  // نوشتن
  'نویسم', 'نویسی', 'نویسه', 'نویسن', 'نوشتم', 'نوشت',
  // شنیدن
  'شنوم', 'شنوی', 'شنوه', 'شنون', 'شنیدم', 'شنید',
  // توانستن
  'تونم', 'تونی', 'تونه', 'تونن', 'تونستم', 'تونست', 'توانم', 'توانی', 'تواند', 'توانیم', 'توانند',
  // گرفتن
  'گیرم', 'گیری', 'گیره', 'گیرن', 'گیرد', 'گرفتم', 'گرفت',
  // زدن
  'زنم', 'زنی', 'زنه', 'زنن', 'زدم', 'زدی', 'زد',
  // فهمیدن
  'فهمیدم', 'فهمیدی', 'فهمید',
  // گذاشتن
  'ذارم', 'ذاری', 'ذاره', 'ذارن', 'گذارم', 'گذاری', 'گذارد',
  // ساختن
  'سازم', 'سازی', 'سازه', 'سازن',
]

function buildGluedVerbs(): Record<string, string> {
  const map: Record<string, string> = {}
  for (const body of VERB_BODIES) {
    map[`می${body}`] = `می${ZWNJ}${body}`
    map[`نمی${body}`] = `نمی${ZWNJ}${body}`
  }
  // آمدن, whose colloquial forms do not split cleanly into prefix + body
  for (const form of ['میام', 'میای', 'میاد', 'میاین', 'نمیام', 'نمیای', 'نمیاد']) {
    map[form] = `${form.slice(0, form.startsWith('نمی') ? 3 : 2)}${ZWNJ}${form.slice(form.startsWith('نمی') ? 3 : 2)}`
  }
  return map
}

const GLUED_VERBS = buildGluedVerbs()

/** Character-for-character replacements (length preserving). */
function charEdits(text: string, map: Record<string, string>): Edit[] {
  const edits: Edit[] = []
  for (let i = 0; i < text.length; i++) {
    const replacement = map[text[i]!]
    if (replacement !== undefined) edits.push({ start: i, end: i + 1, replacement })
  }
  return edits
}

function isPersianLetter(ch: string | undefined): boolean {
  return ch !== undefined && ch >= '\u0621' && ch <= '\u06FF'
}

/** Prefix and suffix half-space fixes separated by a plain space. */
function halfSpaceEdits(text: string): Edit[] {
  const edits: Edit[] = []

  // می / نمی glue to the verb that follows when separated by a plain space
  for (const prefix of PREFIXES) {
    let searchFrom = 0
    for (;;) {
      const at = text.indexOf(prefix, searchFrom)
      if (at < 0) break
      searchFrom = at + prefix.length
      const before = at === 0 ? ' ' : text[at - 1]!
      if (before !== ' ' && before !== '\n') continue
      if (text[at + prefix.length] !== ' ') continue
      if (!isPersianLetter(text[at + prefix.length + 1])) continue
      edits.push({ start: at + prefix.length, end: at + prefix.length + 1, replacement: ZWNJ })
    }
  }

  // noun suffixes: کتاب ها -> کتاب‌ها, بزرگ تر -> بزرگ‌تر
  for (const suffix of SUFFIXES) {
    let searchFrom = 0
    for (;;) {
      const at = text.indexOf(suffix, searchFrom)
      if (at < 0) break
      searchFrom = at + suffix.length
      if (at < 2) continue
      if (text[at - 1] !== ' ') continue
      if (!isPersianLetter(text[at - 2])) continue
      const after = text[at + suffix.length]
      const afterOk = after === undefined || ' \n،؛.؟!()"»«'.includes(after)
      if (!afterOk) continue
      edits.push({ start: at - 1, end: at, replacement: ZWNJ })
    }
  }

  return edits
}

/** Curated glued verb forms: میروم -> می‌روم. Whole-word matches only. */
function gluedVerbsEdits(text: string): Edit[] {
  const edits: Edit[] = []
  for (const [glued, fixed] of Object.entries(GLUED_VERBS)) {
    let searchFrom = 0
    for (;;) {
      const at = text.indexOf(glued, searchFrom)
      if (at < 0) break
      searchFrom = at + glued.length
      const beforeOk = at === 0 || !isPersianLetter(text[at - 1])
      const afterAt = at + glued.length
      const afterOk = afterAt >= text.length || !isPersianLetter(text[afterAt])
      if (beforeOk && afterOk) {
        edits.push({ start: at, end: afterAt, replacement: fixed })
      }
    }
  }
  return edits
}

/** Remove stray spaces right before sentence punctuation. */
function punctuationEdits(text: string): Edit[] {
  const edits: Edit[] = []
  const marks = ['،', '؛', '؟', '!', '.', ',']
  for (let i = 0; i < text.length; i++) {
    if (!marks.includes(text[i]!)) continue
    let start = i
    while (start > 0 && text[start - 1] === ' ') start--
    if (start === i || start === 0) continue
    edits.push({ start, end: i, replacement: '' })
  }
  return edits
}

/** Latin digits to Persian digits, skipping anything that looks like a link, handle, id, time or phone-like group. */
function digitEdits(text: string): Edit[] {
  const edits: Edit[] = []
  const run = /[0-9]+/g
  let m: RegExpExecArray | null
  while ((m = run.exec(text)) !== null) {
    const start = m.index
    const end = start + m[0].length
    const before = start > 0 ? text[start - 1]! : ' '
    const after = end < text.length ? text[end]! : ' '
    if (/[A-Za-z@._\-/:+]/.test(`${before}${after}`)) continue
    // phone-like groups ("0912 345 6789"): a space gap into another digit run means the run is
    // part of a spaced number, not prose — converting only the neighbour-checked digits split
    // such groups into half-converted numbers
    let back = start - 1
    while (back >= 0 && text[back] === ' ') back--
    let fwd = end
    while (fwd < text.length && text[fwd] === ' ') fwd++
    const gapBefore = back >= 0 && back !== start - 1
    const gapAfter = fwd < text.length && fwd !== end
    const acrossBack = back >= 0 ? text[back]! : ' '
    const acrossFwd = fwd < text.length ? text[fwd]! : ' '
    if ((gapBefore && /[0-9]/.test(acrossBack)) || (gapAfter && /[0-9]/.test(acrossFwd))) continue
    for (let j = start; j < end; j++) {
      edits.push({ start: j, end: j + 1, replacement: DIGIT_MAP[Number(text[j])]! })
    }
  }
  return edits
}

/** Keep non-overlapping edits only, earliest wins. */
function mergeEdits(groups: Edit[][]): Edit[] {
  const accepted: Edit[] = []
  for (const edit of groups.flat().sort((a, b) => a.start - b.start || a.end - b.end)) {
    const overlaps = accepted.some(kept => edit.start < kept.end && kept.start < edit.end)
    if (!overlaps) accepted.push(edit)
  }
  return accepted.sort((a, b) => a.start - b.start)
}

export interface TransformOptions {
  arabic: boolean
  halfSpace: boolean
  gluedVerbs: boolean
  punctuation: boolean
  digits: boolean
}

export interface TransformResult<E = Record<string, unknown>> {
  text: string
  entities: E[]
}

/**
 * Apply the enabled rules to a message text and remap entity offsets.
 * Entities keep their formatting; ranges that would collapse get dropped.
 * Generic over the entity shape — callers pass their own tl entities through untouched.
 */
export function transform<E extends { offset?: unknown, length?: unknown }>(
  input: string,
  entities: E[],
  opts: TransformOptions,
): TransformResult<E> {
  const groups: Edit[][] = []
  if (opts.arabic) groups.push(charEdits(input, ARABIC_TO_PERSIAN))
  if (opts.halfSpace) groups.push(halfSpaceEdits(input))
  if (opts.gluedVerbs) groups.push(gluedVerbsEdits(input))
  if (opts.punctuation) groups.push(punctuationEdits(input))
  if (opts.digits) groups.push(digitEdits(input))

  const edits = mergeEdits(groups)
  if (edits.length === 0) return { text: input, entities }

  // apply back to front so the indexes of the remaining edits stay valid
  let text = input
  for (const edit of [...edits].sort((a, b) => b.start - a.start)) {
    text = text.slice(0, edit.start) + edit.replacement + text.slice(edit.end)
  }

  // map an old index to its new position, walking the ascending edit list
  const mapIndex = (index: number): number => {
    let mapped = index
    for (const edit of edits) {
      if (index > edit.start && index < edit.end) {
        // inside a replaced range: land on the end of the replacement, keeping the deltas
        // of the earlier edits already accumulated into `mapped` (dropping them mis-offsets
        // an entity boundary that sits inside a later edit after an earlier length change)
        return mapped + (edit.start + edit.replacement.length - index)
      }
      if (index >= edit.end) {
        mapped += edit.replacement.length - (edit.end - edit.start)
      }
      else {
        break
      }
    }
    return mapped
  }

  const remapped: E[] = []
  for (const entity of entities) {
    const offset = Number(entity.offset ?? 0)
    const length = Number(entity.length ?? 0)
    const newOffset = mapIndex(offset)
    const newEnd = mapIndex(offset + length)
    if (newEnd <= newOffset) continue
    remapped.push({ ...entity, offset: newOffset, length: newEnd - newOffset })
  }

  return { text, entities: remapped }
}

function options(): TransformOptions {
  return {
    arabic: isOn(SET_ARABIC, true),
    halfSpace: isOn(SET_HALFSAPCE, true),
    gluedVerbs: isOn(SET_GLUED, true),
    punctuation: isOn(SET_PUNCT, true),
    digits: isOn(SET_DIGITS, false),
  }
}

export function transformText(input: string): string {
  return transform(input, [], options()).text
}

// Java regex engine compiles the pre-filter: only Persian-bearing sends reach JS
const PERSIAN_CHAR = /[\u0600-\u06FF]/

xg.interceptSendMessage({ text: PERSIAN_CHAR }, ({ message }) => {
  if (!isOn(SET_ENABLED, true)) return 'send'
  const text = message.text?.text ?? ''
  if (text.startsWith('/')) return 'send'
  const entities = Array.isArray(message.text?.entities) ? message.text.entities : []
  const result = transform(text, entities, options())
  if (result.text === text) return 'send'
  message.text = { text: result.text, entities: result.entities }
  return 'send'
})

const page = xg.ui.settingsPage({
  title: t('settingsTitle'),
  items: () => [
    xg.ui.header(t('general')),
    xg.ui.check({
      id: 'master',
      text: t('master'),
      icon: xg.icons.common('edit'),
      checked: isOn(SET_ENABLED, true),
      onChange: (checked) => {
        localStorage.setItem(SET_ENABLED, checked ? '1' : '0')
      },
    }),
    xg.ui.separator(t('masterInfo')),
    xg.ui.check({
      id: 'arabic',
      text: t('arabicChars'),
      checked: options().arabic,
      onChange: (checked) => {
        localStorage.setItem(SET_ARABIC, checked ? '1' : '0')
      },
    }),
    xg.ui.separator(t('arabicCharsInfo')),
    xg.ui.check({
      id: 'halfSpace',
      text: t('halfSpace'),
      checked: options().halfSpace,
      onChange: (checked) => {
        localStorage.setItem(SET_HALFSAPCE, checked ? '1' : '0')
      },
    }),
    xg.ui.separator(t('halfSpaceInfo')),
    xg.ui.check({
      id: 'glued',
      text: t('gluedVerbs'),
      checked: options().gluedVerbs,
      onChange: (checked) => {
        localStorage.setItem(SET_GLUED, checked ? '1' : '0')
      },
    }),
    xg.ui.separator(t('gluedVerbsInfo')),
    xg.ui.check({
      id: 'punct',
      text: t('punctuation'),
      checked: options().punctuation,
      onChange: (checked) => {
        localStorage.setItem(SET_PUNCT, checked ? '1' : '0')
      },
    }),
    xg.ui.separator(t('punctuationInfo')),
    xg.ui.check({
      id: 'digits',
      text: t('persianDigits'),
      checked: options().digits,
      onChange: (checked) => {
        localStorage.setItem(SET_DIGITS, checked ? '1' : '0')
      },
    }),
    xg.ui.separator(t('persianDigitsInfo')),
    xg.ui.header(t('testTitle')),
    xg.ui.button({
      id: 'test',
      text: t('testTitle'),
      icon: xg.icons.common('search'),
      onClick: async () => {
        const raw = await xg.ui.prompt({ title: t('testPrompt'), value: 'میروم 123 کتاب ها.' })
        if (raw === null || raw === '') return
        await xg.ui.dialog({
          title: t('testTitle'),
          message: `${t('testBefore')}:\n${raw}\n\n${t('testAfter')}:\n${transformText(raw)}`,
          positive: 'OK',
        })
      },
    }),
    xg.ui.separator(),
  ],
})

xg.registerSettings(page)
console.log('persian-typography ready')
