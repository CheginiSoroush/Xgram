// Advanced Calculator — port of the exteraGram plugin "Advanced Calculator" (shareui_advcalc 2.0.0
// by @shareui/@doctashare). .calc evaluates math (constants, functions, fractions, superscripts,
// √, ^), .calcbmi computes BMI, "100 usd to eur" converts currency.
// The original evaluated Python via mpmath + eval; this port uses a small recursive-descent parser
// instead (no eval). Complex numbers and the mpmath precision setting are not ported; zeta is not
// implemented. Commands are fixed (.calc / .calcbmi); the original's configurable prefixes are
// dropped because the send filter matches on fixed prefixes.

import { makeT, type Strings } from '../shared/util.js'
const STRINGS: Strings = {
  onlyAnswer: { en: 'Send only the answer', ru: 'Отправлять только ответ', fa: 'فقط جواب را بفرست' },
  onlyAnswerInfo: { en: 'Sends "4" instead of "2+2 = 4"', ru: 'Отправляет «4» вместо «2+2=4»', fa: 'به‌جای «2+2 = 4» فقط «4» می‌فرستد' },
  help: {
    en: 'Currencies: 100 usd to eur. BMI: .calcbmi weight height. Functions: sqrt, gamma, ln, log, exp, sin, cos, tan, floor, ceil, round, fact… Constants: pi, e, tau, phi. √, ^, ×, ÷ and fractions ½ work too.',
    ru: 'Валюты: 100 usd to eur. BMI: .calcbmi вес рост. Функции: sqrt, gamma, ln, log, exp, sin, cos, tan, floor, ceil, round, fact… Константы: pi, e, tau, phi. Работают √, ^, ×, ÷ и дроби ½.',
    fa: 'ارز: 100 usd to eur. BMI: وزن و قد با .calcbmi. توابع: sqrt، gamma، ln، log، exp، sin، cos، tan، floor، ceil، round، fact… ثابت‌ها: pi، e، tau، phi. √ و ^ و × و ÷ و کسرهای مثل ½ هم کار می‌کنند.',
  },
  enterExpression: { en: 'Enter an expression', ru: 'Введите выражение', fa: 'عبارت را وارد کنید' },
  notValid: { en: 'Not a valid expression', ru: 'Не является математическим выражением', fa: 'عبارت ریاضی معتبری نیست' },
  bmiUsage: { en: 'Syntax: .calcbmi weight(kg) height(cm)', ru: 'Синтаксис: .calcbmi вес(кг) рост(см)', fa: 'نحو: وزن(کیلوگرم) و قد(سانتی‌متر) با .calcbmi' },
  bmiWhole: { en: 'Weight and height must be whole numbers', ru: 'Вес и рост должны быть целыми числами', fa: 'وزن و قد باید عدد صحیح باشند' },
  bmiResult: { en: 'Your BMI: **{b}**\nHeight: *{h}*cm\nWeight: *{w}*kg', ru: 'Ваш ИМТ: **{b}**\nРост: *{h}*см\nВес: *{w}*кг', fa: 'BMI شما: **{b}**\nقد: *{h}* سانتی‌متر\nوزن: *{w}* کیلوگرم' },
  bmiError: { en: 'BMI error', ru: 'Ошибка BMI', fa: 'خطای BMI' },
  rateNotFound: { en: 'Exchange rate not found', ru: 'Курс не найден', fa: 'نرخ ارز پیدا نشد' },
  rateError: { en: 'Currency API error', ru: 'Ошибка API валют', fa: 'خطای سرویس نرخ ارز' },
  copied: { en: 'Expression copied to the clipboard', ru: 'Выражение скопировано в буфер обмена', fa: 'عبارت در کلیپ‌بورد کپی شد' },
  copy: { en: 'Copy', ru: 'Копировать', fa: 'کپی' },
}

const t = makeT(STRINGS)

const SET_ONLY_ANSWER = 'only_answer'
const CMD_CALC = '.calc'
const CMD_BMI = '.calcbmi'

function isOnlyAnswer(): boolean {
  return localStorage.getItem(SET_ONLY_ANSWER) === '1'
}

// ── expression preprocessing ────────────────────────────────────────────────

const FRACTIONS: Record<string, string> = {
  '½': '(1/2)', '⅓': '(1/3)', '⅔': '(2/3)', '¼': '(1/4)', '¾': '(3/4)',
  '⅕': '(1/5)', '⅖': '(2/5)', '⅗': '(3/5)', '⅘': '(4/5)', '⅙': '(1/6)', '⅚': '(5/6)',
  '⅛': '(1/8)', '⅜': '(3/8)', '⅝': '(5/8)', '⅞': '(7/8)',
}

const SUPERSCRIPTS: Record<string, string> = {
  '⁰': '0', '¹': '1', '²': '2', '³': '3', '⁴': '4', '⁵': '5', '⁶': '6', '⁷': '7', '⁸': '8', '⁹': '9', '⁻': '-',
}

function preprocess(raw: string): string {
  let expr = raw
  for (const [char, value] of Object.entries(FRACTIONS)) expr = expr.replaceAll(char, value)
  expr = expr.replace(/√\s*\(/g, 'sqrt(')
  expr = expr.replace(/√\s*(\d+(?:\.\d*)?)/g, 'sqrt($1)')
  expr = expr.replaceAll('**', '^').replaceAll('^', '**').replaceAll('×', '*').replaceAll('÷', '/')
  expr = expr.replace(/(\d):(\d)/g, '$1/$2').replace(/,/g, '.')
  expr = expr.replace(/[⁰¹²³⁴⁵⁶⁷⁸⁹⁻]+/g, match => `**${[...match].map(c => SUPERSCRIPTS[c] ?? '').join('')}`)
  return expr
}

const IDENT = /\b(?:sqrt|cbrt|abs|sign|exp|ln|log|log10|log2|sin|cos|tan|asin|acos|atan|sinh|cosh|tanh|floor|ceil|round|gamma|fact|pi|e|tau|phi)\b/

function isValidExpression(raw: string): boolean {
  const text = raw.trim()
  if (text === '') return false
  if (/\d/.test(text) === false) return false
  const hasOperator = /[+\-*/()√^×÷%]/.test(text)
  const hasIdent = IDENT.test(text)
  const hasSpecial = /[½⅓⅔¼¾⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞⁰¹²³⁴⁵⁶⁷⁸⁹⁻]/.test(text)
  const currency = /^\d+(?:\.\d+)?\s+[a-z]{3}\s+to\s+[a-z]{3}$/i.test(text)
  if (currency) return true
  const cleaned = text.replace(IDENT, '').replace(/\b[a-z]{3}\s+to\s+[a-z]{3}\b/gi, '')
    // scientific notation is a valid number token: exempt its exponent before rejecting letters
    .replace(/\d+\.?\d*e[+-]?\d+/gi, '')
  const badLetters = /[a-z]/i.test(cleaned)
  return (hasOperator || hasIdent || hasSpecial) && !badLetters
}

// ── the safe evaluator (recursive descent; no eval) ─────────────────────────

function gamma(x: number): number {
  if (x < 0.5) return Math.PI / (Math.sin(Math.PI * x) * gamma(1 - x))
  x -= 1
  const g = 7
  const table = [0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
    -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7]
  let acc = table[0]
  const t2 = x + g + 0.5
  for (let i = 1; i < g + 2; i++) acc += table[i] / (x + i)
  return Math.sqrt(2 * Math.PI) * (t2 ** (x + 0.5)) * Math.exp(-t2) * acc
}

const CONSTANTS: Record<string, number> = { pi: Math.PI, e: Math.E, tau: Math.PI * 2, phi: (1 + Math.sqrt(5)) / 2 }

const FUNCTIONS: Record<string, (...args: number[]) => number> = {
  sqrt: x => Math.sqrt(x), cbrt: x => Math.cbrt(x), abs: Math.abs, sign: Math.sign,
  exp: Math.exp, ln: Math.log, log: x => Math.log10(x), log10: x => Math.log10(x), log2: x => Math.log2(x),
  sin: Math.sin, cos: Math.cos, tan: Math.tan, asin: Math.asin, acos: Math.acos, atan: Math.atan,
  sinh: Math.sinh, cosh: Math.cosh, tanh: Math.tanh, floor: Math.floor, ceil: Math.ceil, round: Math.round,
  gamma, fact: x => gamma(x + 1),
}

class Parser {
  private pos = 0

  constructor(private readonly source: string) {}

  private fail(): never {
    throw new Error('bad expression')
  }

  private peek(): string {
    return this.source[this.pos] ?? ''
  }

  private skip(): void {
    while (/\s/.test(this.peek())) this.pos++
  }

  run(): number {
    const value = this.expr()
    this.skip()
    if (this.pos !== this.source.length) this.fail()
    return value
  }

  private expr(): number {
    let left = this.term()
    this.skip()
    while (this.peek() === '+' || this.peek() === '-') {
      const op = this.source[this.pos++]
      const right = this.term()
      left = op === '+' ? left + right : left - right
      this.skip()
    }
    return left
  }

  private term(): number {
    let left = this.unary()
    this.skip()
    while (true) {
      const char = this.peek()
      if (char === '*' || char === '/' || char === '%') {
        const op = this.source[this.pos++]
        const right = this.unary()
        if (op === '*') left *= right
        else if (op === '/') left /= right
        else left %= right
      } else if (/[a-z(]/i.test(char)) {
        // implicit multiplication, like mpmath's 2pi
        left *= this.unary()
      } else {
        break
      }
      this.skip()
    }
    return left
  }

  private unary(): number {
    this.skip()
    if (this.peek() === '-') {
      this.pos++
      return -this.unary()
    }
    if (this.peek() === '+') {
      this.pos++
      return this.unary()
    }
    return this.power()
  }

  private power(): number {
    const base = this.postfix()
    this.skip()
    if (this.peek() === '*' && this.source[this.pos + 1] === '*') {
      this.pos += 2
      return base ** this.unary()
    }
    return base
  }

  private postfix(): number {
    let value = this.primary()
    this.skip()
    while (this.peek() === '!') {
      this.pos++
      value = gamma(value + 1)
      this.skip()
    }
    return value
  }

  private primary(): number {
    this.skip()
    const char = this.peek()
    if (char === '(') {
      this.pos++
      const value = this.expr()
      this.skip()
      if (this.peek() !== ')') this.fail()
      this.pos++
      return value
    }
    if (char === '|') {
      this.pos++
      const value = this.expr()
      this.skip()
      if (this.peek() !== '|') this.fail()
      this.pos++
      return Math.abs(value)
    }
    const rest = this.source.slice(this.pos)
    const numberMatch = rest.match(/^\d+(?:\.\d+)?(?:[eE][+-]?\d+)?/)
    if (numberMatch) {
      this.pos += numberMatch[0].length
      return Number(numberMatch[0])
    }
    const identMatch = rest.match(/^[a-z]+/i)
    if (identMatch) {
      const name = identMatch[0].toLowerCase()
      this.pos += identMatch[0].length
      this.skip()
      if (this.peek() === '(') {
        const fn = FUNCTIONS[name]
        if (fn === undefined) this.fail()
        this.pos++
        const args: number[] = [this.expr()]
        this.skip()
        while (this.peek() === ',') {
          this.pos++
          args.push(this.expr())
          this.skip()
        }
        if (this.peek() !== ')') this.fail()
        this.pos++
        return fn(...args)
      }
      const constant = CONSTANTS[name]
      if (constant === undefined) this.fail()
      return constant
    }
    this.fail()
  }
}

function evaluate(expr: string): number {
  return new Parser(expr).run()
}

function format(value: number): string {
  if (Number.isNaN(value)) return 'NaN'
  if (!Number.isFinite(value)) return value > 0 ? '∞' : '-∞'
  if (Number.isInteger(value) && Math.abs(value) < 1e15) return String(value)
  let text = value.toPrecision(12)
  // exponential notation (|value| >= 1e15 or tiny): strip only the mantissa's trailing zeros -
  // the plain `\.?0+$` regex eats exponent digits (10**20 displayed as 1e+2)
  if (/[eE]/.test(text)) {
    const [mantissa, exp] = text.split(/[eE]/)
    if (mantissa.includes('.')) text = `${mantissa.replace(/\.?0+$/, '')}e${exp}`
  } else if (text.includes('.')) {
    text = text.replace(/\.?0+$/, '')
  }
  return text
}

// ── currency ────────────────────────────────────────────────────────────────

const CURRENCY = /^(\d+(?:\.\d+)?)\s+([a-z]{3})\s+to\s+([a-z]{3})$/i

async function convertCurrency(raw: string): Promise<string | null> {
  const match = raw.trim().match(CURRENCY)
  if (!match) return null
  const amount = Number(match[1])
  const base = match[2].toUpperCase()
  const target = match[3].toUpperCase()
  try {
    const response = await fetch(`https://api.exchangerate-api.com/v4/latest/${base}`, { timeout: 5000 })
    const data = await response.json()
    const rate = (data as { rates?: Record<string, number> }).rates?.[target]
    if (typeof rate !== 'number' || Number.isNaN(rate)) return t('rateNotFound')
    return `${amount} ${base} = ${Math.round(amount * rate * 100) / 100} ${target}`
  } catch (error) {
    console.warn('advcalc currency fetch failed', error)
    return `${t('rateError')}: ${base} → ${target}`
  }
}

// ── the interceptor ─────────────────────────────────────────────────────────

const HELP_ICON = () => xg.icons.common('search')

xg.interceptSendMessage({ text: /^\.calc(?:bmi)?(?:\s|$)/i }, async ctx => {
  const trimmed = ctx.message.text.text.trim()
  const lower = trimmed.toLowerCase()

  if (lower === CMD_BMI || lower.startsWith(CMD_BMI + ' ')) {
    const parts = trimmed.slice(CMD_BMI.length).trim().split(/\s+/)
    const weight = Number(parts[0])
    const height = Number(parts[1])
    if (parts.length !== 2 || !Number.isFinite(weight) || !Number.isFinite(height)
      || !Number.isInteger(weight) || !Number.isInteger(height)) {
      void xg.ui.bulletin({
        text: parts.length !== 2 || parts[0] === '' ? t('bmiUsage') : t('bmiWhole'),
        icon: HELP_ICON(),
      })
      return 'drop'
    }
    const value = Math.round((weight / (height / 100) ** 2) * 100) / 100
    // the BMI template carries markdown, so it must be parsed, not sent as plain text
    ctx.message.text = xg.utils.md(t('bmiResult').replace('{b}', String(value)).replace('{h}', String(height)).replace('{w}', String(weight)))
    return 'send'
  }

  // any whitespace after .calc separates the expression (the filter above lets tabs through too)
  if (lower !== CMD_CALC && !/^\s/.test(lower.slice(CMD_CALC.length))) return 'send'
  const expression = trimmed.slice(CMD_CALC.length).trim()
  if (expression === '') {
    void xg.ui.bulletin({ text: t('enterExpression'), icon: HELP_ICON() })
    return 'drop'
  }

  const currency = await convertCurrency(expression)
  if (currency !== null) {
    ctx.message.text = currency
    return 'send'
  }

  if (!isValidExpression(expression)) {
    void xg.ui.bulletin({ text: t('notValid'), icon: xg.icons.animation('error') })
    return 'drop'
  }

  try {
    const value = evaluate(preprocess(expression))
    const formatted = format(value)
    if (isOnlyAnswer()) {
      ctx.message.text = xg.utils.md`\`${formatted}\``
    } else {
      ctx.message.text = xg.utils.joinTextWithEntities([
        xg.utils.md`\`${expression}\` = `,
        xg.utils.md`**${formatted}**`,
      ])
    }
    return 'send'
  } catch (error) {
    void xg.ui.bulletin({
      text: `Error: ${String(error).slice(0, 120)}`,
      icon: xg.icons.animation('error'),
      button: t('copy'),
    }).then(result => {
      if (result === 'button') {
        xg.clipboard.write(expression)
        void xg.ui.bulletin({ text: t('copied'), icon: xg.icons.common('copy') })
      }
    })
    return 'drop'
  }
})

// ── settings ────────────────────────────────────────────────────────────────

const page = xg.ui.settingsPage({
  title: 'Advanced Calculator',
  items: () => {
    const items: xg.UIElement[] = [
      xg.ui.check({
        id: 'only-answer',
        text: t('onlyAnswer'),
        subtitle: t('onlyAnswerInfo'),
        icon: xg.icons.common('info'),
        checked: isOnlyAnswer(),
        onChange: checked => localStorage.setItem(SET_ONLY_ANSWER, checked ? '1' : '0'),
      }),
      xg.ui.separator(t('help')),
    ]
    return items
  },
})

xg.registerSettings(page)
console.log('advcalc ready')
