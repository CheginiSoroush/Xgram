// Randomizer — port of the exteraGram plugin "Randomizer" (rand_choice 1.0.0 by @Kaktusik_A & AI).
// Intercepts the .rand / .ранд command and sends only the result: a random number from a range
// (whole or decimal, preserving decimal places) or a random pick from "/" or "or" choices.
// The original's ru/en output switch became the app language (fa added); "یا" joins choices in fa.

import { makeT, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  result: { en: 'Result: {v}', ru: 'Результат: {v}', fa: 'نتیجه: {v}' },
  resultLabel: { en: '"{l}", Result: {v}', ru: '"{l}", Результат: {v}', fa: '"{l}"، نتیجه: {v}' },
  invalid: {
    en: 'Invalid input. Examples:\n.rand 1-10\n.rand cat/dog/fox\n.rand Label  1-10\n.rand Label  cat/dog/fox\n.rand apple or banana',
    ru: 'Неверный ввод. Примеры:\n.ранд 1-10\n.ранд кот/пёс/ёж\n.ранд Подпись  1-10\n.ранд Подпись  кот/пёс/ёж\n.ранд яблоко или огурец',
    fa: 'ورودی نامعتبر است. نمونه‌ها:\n.rand 1-10\n.rand گربه/سگ/روباه\n.rand عنوان  1-10\n.rand عنوان  گربه/سگ/روباه\n.rand سیب یا موز',
  },
  errorChat: { en: 'Could not determine chat', ru: 'Не удалось определить чат', fa: 'چت مشخص نشد' },
  how: { en: 'How to use', ru: 'Как пользоваться', fa: 'طریقه استفاده' },
  range: { en: '.rand 1-100 — random number from a range', ru: '.ранд 1-100 — случайное число из диапазона', fa: '.rand 1-100 — عدد تصادفی از یک بازه' },
  float: { en: '.rand 0.5-2.5 — decimal range', ru: '.ранд 0.5-2.5 — диапазон с дробными числами', fa: '.rand 0.5-2.5 — بازه اعشاری' },
  slash: { en: '.rand cat/dog/fox — random choice via /', ru: '.ранд кот/пёс/ёж — случайный вариант через /', fa: '.rand گربه/سگ/روباه — انتخاب تصادفی با /' },
  or: { en: '.rand apple or banana — choice via "or"', ru: '.ранд яблоко или огурец — вариант через «или»', fa: '.rand سیب یا موز — انتخاب با «یا»' },
  labelNote: { en: 'Label — double space before the spec', ru: 'Подпись — двойной пробел перед параметром', fa: 'عنوان — دو فاصله قبل از پارامتر' },
  label1: { en: '.rand Question  1-10', ru: '.ранд Вопрос  1-10', fa: '.rand سوال  1-10' },
  label2: { en: '.rand What to eat  pizza/burger/sushi', ru: '.ранд Что съесть  пицца/бургер/суши', fa: '.rand چی بخورم  پیتزا/برگر/سوشی' },
  footer: { en: 'The command is intercepted — only the result is sent to the chat', ru: 'Команда перехватывается — в чат отправляется только результат', fa: 'دستور گرفته می‌شود — فقط نتیجه به چت فرستاده می‌شود' },
}

const t = makeT(STRINGS)

const RANGE = /^[+-]?\d+(?:[.,]\d+)?\s*-\s*[+-]?\d+(?:[.,]\d+)?$/
const RANGE_SCAN = /([+-]?\d+(?:[.,]\d+)?)\s*-\s*([+-]?\d+(?:[.,]\d+)?)\s*$/
const CHOICE_SPLIT = /\s+(?:или|or|یا)\s+/i

function decimals(text: string): number {
  const dot = text.indexOf('.')
  const comma = text.indexOf(',')
  const point = Math.max(dot, comma)
  return point === -1 ? 0 : text.length - point - 1
}

function pickRange(spec: string): string {
  const match = spec.match(RANGE)
  if (!match) return ''
  const left = match[1].replace(',', '.')
  const right = match[2].replace(',', '.')
  let lo = Number(left)
  let hi = Number(right)
  if (!Number.isFinite(lo) || !Number.isFinite(hi)) return ''
  if (lo > hi) [lo, hi] = [hi, lo]
  const digits = Math.min(9, Math.max(decimals(left), decimals(right)))
  if (digits === 0) return String(Math.floor(Math.random() * (Math.floor(hi) - Math.ceil(lo) + 1)) + Math.ceil(lo))
  const scale = 10 ** digits
  const loScaled = Math.round(lo * scale)
  const hiScaled = Math.round(hi * scale)
  const value = Math.floor(Math.random() * (hiScaled - loScaled + 1)) + loScaled
  return (value / scale).toFixed(digits)
}

function pickChoices(spec: string): string {
  const parts = (spec.includes('/') ? spec.split(/\/+/) : spec.split(CHOICE_SPLIT))
    .map(part => part.trim())
    .filter(part => part !== '')
  if (parts.length === 0) return ''
  return parts[Math.floor(Math.random() * parts.length)]
}

function parseInput(args: string): { label: string, spec: string } {
  const input = args.trim()
  if (input === '') return { label: '', spec: '1-100' }
  // "label  spec" — the label ends at a double space
  const doubleSpace = input.indexOf('  ')
  if (doubleSpace > 0) {
    const label = input.slice(0, doubleSpace).trim()
    const spec = input.slice(doubleSpace).trim()
    if (spec !== '') return { label, spec }
  }
  // "label 1-10" where the range trails the text
  const rangeEnd = input.match(RANGE_SCAN)
  if (rangeEnd && rangeEnd.index !== undefined && rangeEnd.index > 0 && RANGE.test(rangeEnd[0].trim())) {
    return { label: input.slice(0, rangeEnd.index).trim(), spec: rangeEnd[0].trim() }
  }
  // "label cat/dog" — the spec is the last slash group
  const slash = input.lastIndexOf('/')
  if (slash !== -1) {
    const space = input.lastIndexOf(' ', slash)
    if (space !== -1) {
      const label = input.slice(0, space).trim()
      const spec = input.slice(space + 1).trim()
      if (label !== '' && spec.includes('/')) return { label, spec }
    }
    return { label: '', spec: input }
  }
  if (CHOICE_SPLIT.test(input)) return { label: '', spec: input }
  return { label: '', spec: input }
}

xg.interceptSendMessage({ text: /^(?:\.rand|\.ранд)(?:\s|$)/i }, ctx => {
  const raw = ctx.message.text.text.trim()
  const args = raw.replace(/^(?:\.rand|\.ранд)/i, '').trim()
  const { label, spec } = parseInput(args)
  let result = ''
  if (RANGE.test(spec)) result = pickRange(spec)
  if (result === '') {
    // a range-looking spec that pickRange rejected (e.g. "1-10 extra") must surface the
    // invalid-input message, not be echoed back as a single bogus choice
    result = /\d\s*-\s*\d/.test(spec) ? '' : pickChoices(spec)
  }
  const out = result === ''
    ? t('invalid')
    : label === ''
      ? t('result').replace('{v}', result)
      : t('resultLabel').replace('{l}', label).replace('{v}', result)
  ctx.message.text = out
  return 'send'
})

const page = xg.ui.settingsPage({
  title: 'Randomizer',
  items: () => [
    xg.ui.header(t('how')),
    xg.ui.separator(t('range')),
    xg.ui.separator(t('float')),
    xg.ui.separator(t('slash')),
    xg.ui.separator(t('or')),
    xg.ui.separator(t('labelNote')),
    xg.ui.separator(t('label1')),
    xg.ui.separator(t('label2')),
    xg.ui.separator(t('footer')),
  ],
})

xg.registerSettings(page)
console.log('randomizer ready')
