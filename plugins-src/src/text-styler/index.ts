// Text Styler — port of the core of the exteraGram plugin "Prefixfy" (@sadatirnen).
// Rewrites outgoing text into one of ~29 Unicode styles (bold, italic, monospace, gothic,
// circled, vaporwave, upside down, morse, ...) via the `.st` command.
// Split from the original per the porting guide: the schedule/rotation engine, per-chat rules,
// edit-message processing, image fonts, word-only styling, config packs and the promotion links
// are not ported. Non-ASCII input (emoji, Persian, CJK) passes through untouched, like the
// original's protected spans. Styles 1:1 from the original's tables (minus the Cyrillic-only
// translit style).

import { loadJson, makeT, saveJson, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Text Styler', ru: 'Стили текста', fa: 'استایل‌دهندهٔ متن' },
  defaultStyle: { en: 'Default style', ru: 'Стиль по умолчанию', fa: 'استایل پیش‌فرض' },
  defaultStyleSub: { en: 'Used when .st is called without a style name', ru: 'Применяется, когда .st вызван без имени стиля', fa: 'وقتی .st بدون نام استایل صدا زده شود، از این استفاده می‌شود' },
  usage: { en: 'Usage: .st [style] text — .st alone opens the style picker', ru: 'Использование: .st [стиль] текст — один .st открывает выбор стиля', fa: 'شکل دستور: st. [استایل] متن — st. تنها انتخابگر استایل را باز می‌کند' },
  pick: { en: 'Pick a style', ru: 'Выберите стиль', fa: 'استایل را انتخاب کنید' },
  saved: { en: 'Default style: {s}', ru: 'Стиль по умолчанию: {s}', fa: 'استایل پیش‌فرض: {s}' },
  unknown: { en: 'Unknown style "{s}". Use .st alone to see the list', ru: 'Неизвестный стиль «{s}». Вызовите .st без параметров для списка', fa: 'استایل «{s}» ناشناخته است. st. را تنها صدا بزنید تا فهرست را ببینید' },
  empty: { en: 'Nothing to style', ru: 'Нечего стилизовать', fa: 'متنی برای استایل‌دهی نیست' },
}

const t = makeT(STRINGS)

const SET_DEFAULT = 'text-styler:default'
const DEFAULT_STYLE = 'bold'

// ---- Unicode alphabets (values from the original Prefixfy tables) ----

function math(char: string, upperStart: number, lowerStart: number, digitStart?: number): string {
  const code = char.charCodeAt(0)
  if (code >= 65 && code <= 90) return String.fromCodePoint(upperStart + code - 65)
  if (code >= 97 && code <= 122) return String.fromCodePoint(lowerStart + code - 97)
  if (digitStart !== undefined && code >= 48 && code <= 57) return String.fromCodePoint(digitStart + code - 48)
  return char
}

const GOTHIC_EXCEPTIONS: Record<string, string> = { C: 'ℂ', H: 'ℌ', I: 'ℑ', R: 'ℜ', Z: 'ℨ' }
const DOUBLE_EXCEPTIONS: Record<string, string> = { C: 'ℂ', H: 'ℍ', N: 'ℕ', P: 'ℙ', Q: 'ℚ', R: 'ℝ', Z: 'ℤ' }
const ITALIC_EXCEPTIONS: Record<string, string> = { h: 'ℎ' }
const SMALL_CAPS_SOURCE = 'ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ'
const SMALL_CAPS: Record<string, string> = {}
for (let i = 0; i < SMALL_CAPS_SOURCE.length; i++) {
  SMALL_CAPS[String.fromCharCode(97 + i)] = SMALL_CAPS_SOURCE[i]
}

const LEET: Record<string, string> = { E: '3', Е: '3', Ё: '3', Є: '3', I: '1', И: '1', І: '1', Ї: '1', A: '4', А: '4', O: '0', О: '0' }

const FLIP: Record<string, string> = {}
for (const pair of 'aɐ bq cɔ dp eǝ fɟ gƃ hɥ iᴉ jɾ kʞ ll mɯ nu oo pd qb rɹ ss tʇ un vʌ wʍ xx yʎ zz A∀ Bᗺ CƆ Dᗡ EƎ FℲ G⅁ HH II Jſ K⋊ L⅂ MW NN OO PԀ QΌ Rᴚ SS T⊥ U∩ VΛ WM XX Y⅄ ZZ 00 1Ɩ 2ᄅ 3Ɛ 4ㄣ 5ϛ 69 7ㄥ 88 96 !¡ ?¿ &⅋ .˙ _‾'.split(' ')) {
  if (pair.length === 2) FLIP[pair[0]] = pair[1]
}
Object.assign(FLIP, { '(': ')', ')': '(', '[': ']', ']': '[', '{': '}', '}': '{', '<': '>', '>': '<', ',': "'", "'": ',', '"': '„' })

const MIRROR: Record<string, string> = {}
for (const pair of 'bd db pq qp a\u0252 c\u0254 e\u0258 n\u1D0E r\u027F s\u01A8 z\u01B9 B\u15FA D\u15E1 E\u018E F\uA7FB J\u10B1 K\uA4D8 L\u2143 N\u0418 P\uA7FC Q\u03D8 R\u042F S\u01A7 Z\u01B8 C\u0186 3\u0190 зэ эз е\u0258 Е\u018E ЗЭ ЭЗ'.split(' ')) {
  if (pair.length === 2) MIRROR[pair[0]] = pair[1]
}
Object.assign(MIRROR, { '(': ')', ')': '(', '[': ']', ']': '[', '{': '}', '}': '{', '<': '>', '>': '<', '/': '\\', '\\': '/', '«': '»', '»': '«' })

function buildScript(letters: string, marks: string, digits: string, digitMarks: string, extra: string, extraMarks: string): Record<string, string> {
  const table: Record<string, string> = {}
  for (let i = 0; i < letters.length; i++) table[letters[i]] = marks[i]
  for (let i = 0; i < digits.length; i++) table[digits[i]] = digitMarks[i]
  for (let i = 0; i < extra.length; i++) table[extra[i]] = extraMarks[i]
  return table
}

const SUPERSCRIPT = buildScript(
  'abcdefghijklmnoprstuvwxyz',
  'ᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ',
  '0123456789',
  '⁰¹²³⁴⁵⁶⁷⁸⁹',
  '+-=()',
  '⁺⁻⁼⁽⁾',
)
for (const c of 'CFSXYZ') SUPERSCRIPT[c] = SUPERSCRIPT[c.toLowerCase()]
const SUBSCRIPT = buildScript(
  'aehijklmnoprstuvx',
  'ₐₑₕᵢⱼₖₗₘₙₒₚᵣₛₜᵤᵥₓ',
  '0123456789',
  '₀₁₂₃₄₅₆₇₈₉',
  '+-=()',
  '₊₋₌₍₎',
)
for (const c of 'AEHIJKLMNOPRSTUVX') SUBSCRIPT[c] = SUBSCRIPT[c.toLowerCase()]

const MORSE: Record<string, string> = {
  A: '.-', B: '-...', C: '-.-.', D: '-..', E: '.', F: '..-.', G: '--.', H: '....', I: '..', J: '.---',
  K: '-.-', L: '.-..', M: '--', N: '-.', O: '---', P: '.--.', Q: '--.-', R: '.-.', S: '...', T: '-',
  U: '..-', V: '...-', W: '.--', X: '-..-', Y: '-.--', Z: '--..',
  '0': '-----', '1': '.----', '2': '..---', '3': '...--', '4': '....-', '5': '.....',
  '6': '-....', '7': '--...', '8': '---..', '9': '----.',
  '.': '.-.-.-', ',': '--..--', '?': '..--..', '!': '-.-.--', '/': '-..-.', ':': '---...',
  '-': '-....-', '(': '-.--.', ')': '-.--.-', "'": '.----.', '"': '.-..-.', '=': '-...-', '+': '.-.-.', '@': '.--.-.',
}
const MORSE_LETTERS = new Set(Object.keys(MORSE))

const MARKS: Record<string, string> = {
  strikethrough: '\u0336',
  underline: '\u0332',
  double_underline: '\u0333',
  overline: '\u0305',
  dotted: '\u0323',
  wavy: '\u0330',
  slashed: '\u0338',
}

// ---- The styles ----

function fullwidth(char: string): string {
  const code = char.charCodeAt(0)
  if (code >= 0x21 && code <= 0x7E) return String.fromCharCode(code + 0xFEE0)
  return char === ' ' ? '\u3000' : char
}

function isAsciiAlpha(char: string): boolean {
  const code = char.charCodeAt(0)
  return (code >= 65 && code <= 90) || (code >= 97 && code <= 122)
}

function isAsciiAlnum(char: string): boolean {
  const code = char.charCodeAt(0)
  return isAsciiAlpha(char) || (code >= 48 && code <= 57)
}

function stateless(char: string, style: StyleKey): string {
  switch (style) {
    case 'fullwidth':
      return fullwidth(char)
    case 'upside_down':
      return FLIP[char] ?? char
    case 'script':
      return math(char, 0x1D4D0, 0x1D4EA)
    case 'bold':
      return math(char, 0x1D400, 0x1D41A, 0x1D7CE)
    case 'squared':
      return isAsciiAlpha(char) ? String.fromCodePoint(0x1F170 + char.toUpperCase().charCodeAt(0) - 65) : char
    case 'gothic': {
      const ex = GOTHIC_EXCEPTIONS[char]
      return ex ?? math(char, 0x1D504, 0x1D51E)
    }
    case 'double_struck': {
      const ex = DOUBLE_EXCEPTIONS[char]
      return ex ?? math(char, 0x1D538, 0x1D552, 0x1D7D8)
    }
    case 'monospace':
      return math(char, 0x1D670, 0x1D68A, 0x1D7F6)
    case 'italic': {
      const ex = ITALIC_EXCEPTIONS[char]
      return ex ?? math(char, 0x1D434, 0x1D44E)
    }
    case 'bold_fraktur':
      return math(char, 0x1D56C, 0x1D586)
    case 'small_caps':
      return isAsciiAlpha(char) ? (SMALL_CAPS[char.toLowerCase()] ?? char) : char
    case 'circled': {
      if (char >= 'A' && char <= 'Z') return String.fromCodePoint(0x24B6 + char.charCodeAt(0) - 65)
      if (char >= 'a' && char <= 'z') return String.fromCodePoint(0x24D0 + char.charCodeAt(0) - 97)
      if (char >= '1' && char <= '9') return String.fromCodePoint(0x2460 + char.charCodeAt(0) - 49)
      if (char === '0') return '\u24EA'
      return char
    }
    case 'bubbles': {
      if (isAsciiAlpha(char)) return String.fromCodePoint(0x1F150 + char.toUpperCase().charCodeAt(0) - 65)
      if (char >= '1' && char <= '9') return String.fromCodePoint(0x2776 + char.charCodeAt(0) - 49)
      if (char === '0') return '\u24FF'
      return char
    }
    case 'superscript':
      return SUPERSCRIPT[char] ?? char
    case 'subscript':
      return SUBSCRIPT[char] ?? char
    case 'leet':
      return isAsciiAlnum(char) ? (LEET[char.toUpperCase()] ?? char.toUpperCase()) : char
    default:
      return char
  }
}

function combine(char: string, mark: string): string {
  return isAsciiAlnum(char) || (char.charCodeAt(0) < 128 && char !== ' ') ? char + mark : char
}

// Deterministic small hash (the original used crc32) for the mixed style.
function hash(text: string): number {
  let crc = 0xFFFFFFFF
  for (let i = 0; i < text.length; i++) {
    crc ^= text.charCodeAt(i)
    for (let bit = 0; bit < 8; bit++) {
      crc = (crc >>> 1) ^ (0xEDB88320 & -(crc & 1))
    }
  }
  return (crc ^ 0xFFFFFFFF) >>> 0
}

function transform(text: string, style: StyleKey): string {
  if (text === '') return text

  if (style === 'mixed') {
    return text.split(/(\s+)/).map(part => {
      if (part === '' || /^\s+$/.test(part)) return part
      const pick = MIXED_POOL[hash(part.toLowerCase()) % MIXED_POOL.length]
      return transform(part, pick)
    }).join('')
  }

  // Per-character transforms.
  let out = ''
  const chars = [...text]
  let alphaIndex = 0
  for (let i = 0; i < chars.length; i++) {
    const char = chars[i]
    const code = char.charCodeAt(0)
    // Non-ASCII input (emoji, Persian, CJK...) and surrogates pass through untouched.
    if (code >= 0x80) {
      out += char
      continue
    }
    switch (style) {
      case 'alternating': {
        if (isAsciiAlpha(char)) {
          out += alphaIndex % 2 === 0 ? char.toLowerCase() : char.toUpperCase()
          alphaIndex++
        } else {
          out += char
        }
        break
      }
      case 'vaporwave': {
        const converted = fullwidth(char)
        const next = chars[i + 1] ?? ''
        out += converted + (char !== ' ' && next !== '' && next !== ' ' && next.charCodeAt(0) < 0x80 ? ' ' : '')
        break
      }
      case 'morse': {
        const codeMorse = MORSE[char.toUpperCase()]
        if (codeMorse !== undefined) {
          const next = (chars[i + 1] ?? '').toUpperCase()
          out += codeMorse + (next !== '' && MORSE_LETTERS.has(next) ? ' ' : '')
        } else if (char === ' ') {
          out += ' / '
        } else {
          out += char
        }
        break
      }
      case 'mirrored':
        out += MIRROR[char] ?? char
        break
      case 'smiley': {
        if (char === ' ' || char === '\n') {
          out += char
          break
        }
        const before = i > 0 ? chars[i - 1] : ''
        const after = chars[i + 1] ?? ''
        const opens = before === '' || before === ' ' || before === '\n'
        const closes = after === '' || after === ' ' || after === '\n'
        out += (opens ? '☺' : '') + char + (closes ? '☺' : '')
        break
      }
      default: {
        if (MARKS[style] !== undefined) {
          out += combine(char, MARKS[style])
        } else {
          out += stateless(char, style)
        }
      }
    }
  }

  if (style === 'upside_down') {
    out = [...out].reverse().join('')
  } else if (style === 'mirrored') {
    // Mirror reverses every line, not the whole text.
    out = out.split('\n').map(line => [...line].reverse().join('')).join('\n')
  }
  return out
}

// ---- Command + settings ----

const LABELS = {
  bold: '𝐛𝐨𝐥𝐝',
  italic: '𝘪𝘵𝘢𝘭𝘪𝑐',
  bold_italic: '𝙗𝙤𝙡𝙙 𝙞𝙩𝙖𝙡𝙞𝙘',
  script: '𝓯𝓪𝓷𝓬𝔂',
  gothic: '𝔊𝔬𝔱𝔥𝔦𝔠',
  bold_fraktur: '𝖇𝖔𝖑𝖉 𝖋𝖗𝖆𝖐𝖙𝖚𝖗',
  double_struck: '𝕕𝕠𝕦𝕓𝕝𝕖-𝕤𝕥𝕣𝕦𝕔𝕜',
  monospace: '𝙼𝚘𝚗𝚘𝚜𝚙𝚊𝚌𝚎',
  small_caps: 'sᴍᴀʟʟ ᴄᴀᴘs',
  fullwidth: 'Ｆｕｌｌｗｉｄｔｈ',
  vaporwave: 'Ｖ ａ ｐ ｏ ｒ',
  upside_down: 'uʍop ǝpısdn',
  mirrored: 'ɿoɿɿiM',
  alternating: 'aLtErNaTiNg',
  leet: 'L33T',
  circled: 'ⓒⓘⓡⓒⓛⓔⓓ',
  squared: '🅲🅸🆁🅲🅻🅴🅳',
  bubbles: '🅑🅤🅑🅑🅛🅔',
  superscript: 'ˢᵘᵖᵉʳ',
  subscript: 'ₐₛᵤₑₐ',
  morse: 'Morse -- --- .-. ... .',
  mixed: 'mIxEd 𝓼𝓽𝔶𝓵𝓮',
  smiley: '☺Smile☺',
  strikethrough: 's̶t̶r̶i̶k̶e̶',
  underline: 'u̲n̲d̲e̲r̲l̲i̲n̲e̲',
  double_underline: 'd̳o̳u̳b̳l̳e̳',
  overline: 'o̅v̅e̅r̅',
  dotted: 'ḍọṭṣ',
  wavy: 'w̰a̰v̰y̰',
  slashed: 's̸l̸a̸s̸h̸',
} as const

type StyleKey = keyof typeof LABELS

const MIXED_EXCLUDED = new Set<StyleKey>(['upside_down', 'mirrored', 'morse', 'mixed', 'subscript', 'smiley'])
const MIXED_POOL = (Object.keys(LABELS) as StyleKey[]).filter(style => !MIXED_EXCLUDED.has(style))

function styleKeyFromLabel(label: string): StyleKey {
  const keys = Object.keys(LABELS) as StyleKey[]
  return keys.find(key => LABELS[key] === label) ?? DEFAULT_STYLE
}

function applyStyle(text: string, key: StyleKey): string {
  if (key === 'bold_italic') {
    // Bold italic shares no contiguous math range; per-char with the letter offsets of the range.
    let out = ''
    for (const char of text) {
      const code = char.charCodeAt(0)
      if (code >= 0x80) { out += char; continue }
      out += math(char, 0x1D468, 0x1D482, 0x1D7CE)
    }
    return out
  }
  return transform(text, key)
}

const page = xg.ui.settingsPage({
  title: t('title'),
  items: () => [
    xg.ui.select({
      id: 'default-style',
      text: t('defaultStyle'),
      items: (Object.keys(LABELS) as StyleKey[]).map(key => ({ text: LABELS[key] })),
      selected: Math.max(0, (Object.keys(LABELS) as StyleKey[]).indexOf(loadJson<string>(SET_DEFAULT, DEFAULT_STYLE) as StyleKey)),
      onChange: (index) => {
        const keys = Object.keys(LABELS) as StyleKey[]
        saveJson(SET_DEFAULT, keys[index] ?? DEFAULT_STYLE)
      },
    }),
    xg.ui.separator(t('defaultStyleSub')),
    xg.ui.separator(t('usage')),
  ],
})

xg.registerSettings(page)

const COMMAND = /^\.st(?:yle)?(?:\s+(.*))?$/

xg.interceptSendMessage({ text: COMMAND }, async ({ message }): Promise<'send' | 'drop'> => {
  const match = COMMAND.exec(message.text.text)
  if (match === null) return 'send'
  const rest = (match[1] ?? '').trim()
  const keys = Object.keys(LABELS) as StyleKey[]

  // `.st` with no argument: open the picker and remember the choice as the default.
  // the command itself must never reach the chat, whichever way the picker closes
  if (rest === '') {
    const index = await xg.ui.chooser({
      title: t('pick'),
      items: keys.map(key => ({ text: LABELS[key] })),
    })
    if (index === null) return 'drop'
    const key = keys[index] ?? DEFAULT_STYLE
    saveJson(SET_DEFAULT, key)
    void xg.ui.bulletin({ text: t('saved').replace('{s}', LABELS[key]), icon: xg.icons.animation('success') }).catch(() => {})
    return 'drop'
  }

  // `.st <style> <text>` when the first word names a style; otherwise the default style on all of it.
  let style = loadJson<string>(SET_DEFAULT, DEFAULT_STYLE) as StyleKey
  let text = rest
  const space = rest.search(/\s/)
  if (space > 0) {
    const word = rest.slice(0, space)
    const body = rest.slice(space + 1).trim()
    const named = keys.find(key => key === word || LABELS[key] === word)
    if (named !== undefined && body !== '') {
      style = named
      text = body
    }
  }

  if (text === '') {
    void xg.ui.bulletin({ text: t('empty'), icon: xg.icons.animation('error') }).catch(() => {})
    return 'send'
  }
  message.text = applyStyle(text, style)
  return 'send'
})

console.log('text-styler ready')
