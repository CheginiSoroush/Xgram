import fs from 'node:fs/promises'
import { join } from 'node:path'
import { TonalPalette, Hct } from '@material/material-color-utilities'

// Generates the static signature themes src/res/assets/xg_day.attheme and xg_night.attheme.
// The monet_* themes resolve tokens at runtime from the wallpaper; the xgram themes bake
// the violet palette into plain ARGB ints so the brand look is fixed on every device.
// Usage: bun assets/scripts/gen-xg-theme.ts

const ASSETS_DIR = join(import.meta.dir, '..', '..', 'src', 'res', 'assets')

const THEMES = [
  { name: 'xg_night', source: 'monet_amoled' },
  { name: 'xg_day', source: 'monet_light' },
]

// violet family, the accent anchor is deep purple 0xFF7C4DFF
const n1 = TonalPalette.fromHueAndChroma(283, 10)
const n2 = TonalPalette.fromHueAndChroma(283, 18)
const a1 = TonalPalette.fromHueAndChroma(297, 79)
const a2 = TonalPalette.fromHueAndChroma(288, 52)
const a3 = TonalPalette.fromHueAndChroma(322, 48)
const PALS: Record<string, TonalPalette> = { n1, n2, a1, a2, a3 }

// framework ladder: system_neutral1_50 is tone 95, system_accent1_1000 is tone 0
const NEUTRAL_TONES: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 90, '200': 80, '300': 70, '400': 60,
  '500': 50, '600': 40, '700': 30, '800': 20, '900': 10, '1000': 0,
}
// accents sit one step deeper so the violet reads rich instead of washed out
const ACCENT_TONES: Record<string, number> = {
  '0': 100, '10': 94, '50': 90, '100': 82, '200': 78, '300': 68, '400': 58,
  '500': 48, '600': 38, '700': 28, '800': 18, '900': 8, '1000': 0,
}

// colors that MonetHelper resolves from customColors or semantic tokens at runtime
const FIXED: Record<string, number> = {
  mWhite: 0xFFFFFFFF, mBlack: 0xFF000000,
  monetAvatarBlue: 0xFF6E8CF7, monetAvatarCyan: 0xFF4FB7D6, monetAvatarGreen: 0xFF5FB26A,
  monetAvatarOrange: 0xFFEFA24C, monetAvatarPink: 0xFFEA7FB4, monetAvatarRed: 0xFFE96F7A,
  monetAvatarViolet: 0xFFA47FF3,
  monetAvatarNameBlue: 0xFFFFFFFF, monetAvatarNameCyan: 0xFFFFFFFF, monetAvatarNameGreen: 0xFFFFFFFF,
  monetAvatarNameOrange: 0xFFFFFFFF, monetAvatarNamePink: 0xFFFFFFFF, monetAvatarNameRed: 0xFFFFFFFF,
  monetAvatarNameViolet: 0xFFFFFFFF,
  monetAvatarNameDarkBlue: 0xFFFFFFFF, monetAvatarNameDarkCyan: 0xFFFFFFFF, monetAvatarNameDarkGreen: 0xFFFFFFFF,
  monetAvatarNameDarkOrange: 0xFFFFFFFF, monetAvatarNameDarkPink: 0xFFFFFFFF, monetAvatarNameDarkRed: 0xFFFFFFFF,
  monetAvatarNameDarkViolet: 0xFFFFFFFF,
  monetCodeKeyword: 0xFFD0A8FF, monetCodeString: 0xFFA8E6A3, monetCodeOperator: 0xFF9AA8D8,
  monetCodeNumber: 0xFFF5B26B, monetCodeConstant: 0xFFF5CF6B, monetCodeFunction: 0xFF8FD4F8,
  monetRedCall: 0xFFFF6B6B, monetGreen: 0xFF38C96F, monetYellow: 0xFFFFD34D,
  monet_error_dark: 0xFFFF8A95, monet_error_light: 0xFFE04858,
  monet_surface_bright_light: 0xFFFDFBFF, monet_surface_container_light: 0xFFF4F0FB,
  monet_on_surface_light: 0xFF221B38, monet_on_surface_variant_light: 0xFF6A6188,
  monet_outline_variant_light: 0xFFDDD6EC, monet_primary_light: 0xFF6E3BE0,
  monet_tertiary_light: 0xFFC25CB8, monet_on_tertiary_light: 0xFFFFFFFF,
  monet_error_light: 0xFFE04858,
}

const OUT_BUBBLE = 0xFF7C4DFF
const OUT_BUBBLE_SELECTED = 0xFF8F66FF
const OUT_ON_COLOR = 0xFFF2EAFF
const OUT_ON_DIM = 0xFFEFE6FF
const ACCENT_TEXT_NIGHT = 0xFFC9AFFF
const ACCENT_TEXT_DAY = 0xFF6833EA

const OVERRIDES: Record<string, Record<string, number>> = {
  xg_night: {
    chat_outBubble: OUT_BUBBLE,
    chat_outBubbleGradientSelectedOverlay: OUT_BUBBLE_SELECTED,
    chat_outBubbleSelected: OUT_BUBBLE_SELECTED,
    chat_outSentCheck: OUT_ON_COLOR,
    chat_outSentCheckRead: OUT_ON_DIM,
    chat_outSentCheckReadSelected: OUT_ON_DIM,
    chat_outSentCheckSelected: OUT_ON_COLOR,
    chat_outTimeText: OUT_ON_DIM,
    chat_outReplyLine: OUT_ON_COLOR,
    chat_messageLinkOut: 0xFFEFE0FF,
    chat_outLinkSelectBackground: 0xFFA98BFF,
    chat_outInstant: OUT_ON_COLOR,
    chat_outInstantSelected: OUT_ON_COLOR,
    chat_outMediaIcon: OUT_ON_COLOR,
    chat_outMediaIconSelected: OUT_ON_COLOR,
    chat_compact_outAccentIcon: OUT_ON_COLOR,
    windowBackgroundWhiteBlueText: ACCENT_TEXT_NIGHT,
    windowBackgroundWhiteBlueHeader: ACCENT_TEXT_NIGHT,
    windowBackgroundWhiteBlueButton: ACCENT_TEXT_NIGHT,
    windowBackgroundWhiteValueText: ACCENT_TEXT_NIGHT,
    actionBarDefaultIcon: ACCENT_TEXT_NIGHT,
    progressCircle: ACCENT_TEXT_NIGHT,
  },
  xg_day: {
    chat_outBubble: OUT_BUBBLE,
    chat_outBubbleGradientSelectedOverlay: OUT_BUBBLE_SELECTED,
    chat_outBubbleSelected: OUT_BUBBLE_SELECTED,
    chat_outSentCheck: OUT_ON_COLOR,
    chat_outSentCheckRead: OUT_ON_DIM,
    chat_outSentCheckReadSelected: OUT_ON_DIM,
    chat_outSentCheckSelected: OUT_ON_COLOR,
    chat_outTimeText: OUT_ON_DIM,
    chat_outReplyLine: OUT_ON_COLOR,
    chat_messageLinkOut: 0xFFEFE0FF,
    chat_outLinkSelectBackground: 0xFFA98BFF,
    chat_outInstant: OUT_ON_COLOR,
    chat_outInstantSelected: OUT_ON_COLOR,
    chat_outMediaIcon: OUT_ON_COLOR,
    chat_outMediaIconSelected: OUT_ON_COLOR,
    chat_compact_outAccentIcon: OUT_ON_COLOR,
    chats_actionBackground: 0xFF8250F2,
    windowBackgroundWhiteBlueText: ACCENT_TEXT_DAY,
    windowBackgroundWhiteBlueHeader: ACCENT_TEXT_DAY,
    windowBackgroundWhiteBlueButton: ACCENT_TEXT_DAY,
  },
}

function blend(from: number, to: number, ratio: number): number {
  const r = (from >> 16 & 0xff) + ((to >> 16 & 0xff) - (from >> 16 & 0xff)) * ratio
  const g = (from >> 8 & 0xff) + ((to >> 8 & 0xff) - (from >> 8 & 0xff)) * ratio
  const b = (from & 0xff) + ((to & 0xff) - (from & 0xff)) * ratio
  return (0xff0000 & Math.round(r) << 16 | 0xff00 & Math.round(g) << 8 | 0xff & Math.round(b)) | 0xff000000
}

function withAlpha(color: number, percent: number): number {
  return color & 0xffffff | Math.round(percent * 255 / 100) << 24
}

function resolveToken(token: string): number {
  const m = token.match(/^(n1|n2|a1|a2|a3)_(\d+)$/)
  if (m) {
    const tone = (PALS[m[1]] === n1 || PALS[m[1]] === n2 ? NEUTRAL_TONES : ACCENT_TONES)[m[2]]
    if (tone === undefined) throw new Error(`unknown tone ${token}`)
    return PALS[m[1]].tone(tone)
  }
  const fixed = FIXED[token]
  if (fixed !== undefined) return fixed
  throw new Error(`unknown token ${token}`)
}

function applyModifiers(base: number, mods: Record<string, number>): number {
  let color = base
  if (mods.t !== undefined || mods.c !== undefined) {
    const hct = Hct.fromInt(color)
    color = Hct.from(hct.hue, hct.chroma * (mods.c ?? 100) / 100, mods.t ?? hct.tone).toInt()
  }
  if (mods.s !== undefined) color = blend(0xFFFFFFFF, color, mods.s / 100)
  if (mods.l !== undefined) color = blend(0xFF000000, color, mods.l / 100)
  if (mods.a !== undefined) color = withAlpha(color, mods.a)
  return color
}

function toSigned(value: number): string {
  return String(value | 0)
}

async function generate(theme: (typeof THEMES)[number]) {
  const source = await fs.readFile(join(ASSETS_DIR, `${theme.source}.attheme`), 'utf8')
  const overrides = OVERRIDES[theme.name] ?? {}
  const lines: string[] = []
  for (const raw of source.split('\n')) {
    const line = raw.trim()
    if (!line) continue
    const eq = line.indexOf('=')
    if (eq <= 0) throw new Error(`malformed line: ${line}`)
    const key = line.slice(0, eq)
    const param = line.slice(eq + 1).trim()
    let value: number
    const modifierMatch = param.match(/^([^-0-9][^(]*)\(([^)]+)\)?$/)
    if (modifierMatch) {
      const mods: Record<string, number> = {}
      for (const part of modifierMatch[2].split(',')) {
        const kv = part.split('=')
        if (kv.length !== 2) continue
        mods[kv[0].trim()] = Number(kv[1].trim())
      }
      value = applyModifiers(resolveToken(modifierMatch[1].trim()), mods)
    } else if (/^-?[0-9]+h?$/.test(param)) {
      value = Number(param.replace(/h$/, ''))
    } else {
      value = resolveToken(param)
    }
    const final = overrides[key] ?? value
    lines.push(`${key}=${toSigned(final)}`)
  }
  await fs.writeFile(join(ASSETS_DIR, `${theme.name}.attheme`), lines.join('\n') + '\n')
  console.log(`${theme.name}: ${lines.length} colors`)
}

for (const theme of THEMES) await generate(theme)
