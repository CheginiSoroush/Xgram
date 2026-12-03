import fs from 'node:fs/promises'
import { join } from 'node:path'
import { TonalPalette, Hct } from '@material/material-color-utilities'

// Generates the static signature themes src/res/assets/xg_day.attheme and xg_night.attheme.
// The monet_* themes resolve tokens at runtime from the wallpaper; the xgram themes bake
// the palette into plain ARGB ints so the brand look is fixed on every device.
// Usage: bun assets/scripts/gen-xg-theme.ts

const ASSETS_DIR = join(import.meta.dir, '..', '..', 'src', 'res', 'assets')

const THEMES = [
  { name: 'xg_night', source: 'monet_amoled', dark: true },
  { name: 'xg_day', source: 'monet_light', dark: false },
]

// navy family, matching the entinyGram reference screenshot
// surfaces: cards 0xFF1D2733 (h253 c14 t15), gaps 0xFF151E28, search 0xFF2D3542, pills 0xFF26303C
// muted counters 0xFF3F5263 (h245 c18 t34), accent 0xFF229AF0 (h251 c58 t61)
const n1 = TonalPalette.fromHueAndChroma(253, 14)
const n2 = TonalPalette.fromHueAndChroma(245, 18)
const a1 = TonalPalette.fromHueAndChroma(251, 58)
const a2 = TonalPalette.fromHueAndChroma(251, 47)
const a3 = TonalPalette.fromHueAndChroma(251, 45)
const PALS: Record<string, TonalPalette> = { n1, n2, a1, a2, a3 }

// framework ladder: system_neutral1_50 is tone 95, system_accent1_1000 is tone 0.
// n1 and n2 get separate ladders per darkness so night surfaces land exactly on the
// reference navy set while the day theme keeps its regular light ladder.
const NEUTRAL1_DAY: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 90, '200': 80, '300': 70, '400': 60,
  '500': 50, '600': 40, '700': 30, '800': 20, '900': 10, '1000': 0,
}
const NEUTRAL2_DAY: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 90, '200': 80, '300': 70, '400': 60,
  '500': 50, '600': 40, '700': 30, '800': 20, '900': 10, '1000': 0,
}
const NEUTRAL1_NIGHT: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 88, '200': 78, '300': 68, '400': 58,
  '500': 48, '600': 40, '700': 30, '800': 21.9, '900': 19.4, '1000': 15.2,
}
const NEUTRAL2_NIGHT: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 88, '200': 78, '300': 56, '400': 34,
  '500': 38, '600': 44, '700': 48, '800': 52.6, '900': 60, '1000': 66,
}
// accents sit one step deeper so the blue reads rich instead of washed out
const ACCENT_TONES: Record<string, number> = {
  '0': 100, '10': 94, '50': 88, '100': 73, '200': 66, '300': 64, '400': 61,
  '500': 55, '600': 46, '700': 36, '800': 24, '900': 14, '1000': 0,
}

// colors that MonetHelper resolves from customColors or semantic tokens at runtime
const FIXED: Record<string, number> = {
  mWhite: 0xFFFFFFFF, mBlack: 0xFF000000,
  monetAvatarBlue: 0xFF68BCF8, monetAvatarCyan: 0xFF4FB7D6, monetAvatarGreen: 0xFF6AC452,
  monetAvatarOrange: 0xFFEFA24C, monetAvatarPink: 0xFFEC6F8F, monetAvatarRed: 0xFFE96F7A,
  monetAvatarViolet: 0xFFA47FF3,
  monetAvatarNameBlue: 0xFFFFFFFF, monetAvatarNameCyan: 0xFFFFFFFF, monetAvatarNameGreen: 0xFFFFFFFF,
  monetAvatarNameOrange: 0xFFFFFFFF, monetAvatarNamePink: 0xFFFFFFFF, monetAvatarNameRed: 0xFFFFFFFF,
  monetAvatarNameViolet: 0xFFFFFFFF,
  monetAvatarNameDarkBlue: 0xFFFFFFFF, monetAvatarNameDarkCyan: 0xFFFFFFFF, monetAvatarNameDarkGreen: 0xFFFFFFFF,
  monetAvatarNameDarkOrange: 0xFFFFFFFF, monetAvatarNameDarkPink: 0xFFFFFFFF, monetAvatarNameDarkRed: 0xFFFFFFFF,
  monetAvatarNameDarkViolet: 0xFFFFFFFF,
  monetCodeKeyword: 0xFF9FC6FF, monetCodeString: 0xFFA8E6A3, monetCodeOperator: 0xFF9AAFD8,
  monetCodeNumber: 0xFFF5B26B, monetCodeConstant: 0xFFF5CF6B, monetCodeFunction: 0xFF8FD4F8,
  monetRedCall: 0xFFFF6B6B, monetGreen: 0xFF38C96F, monetYellow: 0xFFFFD34D,
  monet_error_dark: 0xFFFF8A95, monet_error_light: 0xFFE04858,
  monet_surface_bright_light: 0xFFFBFCFE, monet_surface_container_light: 0xFFF2F4F8,
  monet_on_surface_light: 0xFF1A2130, monet_on_surface_variant_light: 0xFF5F6B7E,
  monet_outline_variant_light: 0xFFD8DEE8, monet_primary_light: 0xFF1673D2,
  monet_tertiary_light: 0xFFB057A8, monet_on_tertiary_light: 0xFFFFFFFF,
  monet_error_light: 0xFFE04858,
}

// the accent anchor is telegram blue 0xFF229AF0
const OUT_BUBBLE = 0xFF229AF0
const OUT_BUBBLE_SELECTED = 0xFF3FA8F2
const OUT_ON_COLOR = 0xFFFFFFFF
const OUT_ON_DIM = 0xFFD7EBFF
const ACCENT_TEXT_NIGHT = 0xFF5BAAEE
const ACCENT_TEXT_DAY = 0xFF1976D2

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
    chat_messageLinkOut: 0xFFEAF5FF,
    chat_outLinkSelectBackground: 0xFF1F7BD0,
    chat_outInstant: OUT_ON_COLOR,
    chat_outInstantSelected: OUT_ON_COLOR,
    chat_outMediaIcon: OUT_ON_COLOR,
    chat_outMediaIconSelected: OUT_ON_COLOR,
    chat_compact_outAccentIcon: OUT_ON_COLOR,
    // exact reference-screenshot pins
    windowBackgroundGray: 0xFF151E28,
    chats_name: 0xFFFFFFFF,
    chats_date: 0xFF737F8B,
    chats_muteIcon: 0xFF8B97A3,
    chats_attachMessage: 0xFF68ADE4,
    chats_sentCheck: 0xFF4FA0DF,
    chats_unreadCounter: 0xFF229AF0,
    chats_unreadCounterText: 0xFFFFFFFF,
    chats_unreadCounterMuted: 0xFF3F5263,
    chats_tabUnreadActiveBackground: 0xFF229AF0,
    chats_tabUnreadUnactiveBackground: 0xFF3F5263,
    chats_verifiedBackground: 0xFF229AF0,
    chats_verifiedCheck: 0xFFFFFFFF,
    checkboxCheck: 0xFFFFFFFF,
    actionBarDefaultIcon: 0xFFF2F5F7,
    actionBarDefaultSearch: 0xFF959AA0,
    actionBarDefaultSubtitle: 0xFF8B98A5,
    windowBackgroundWhiteBlueText: ACCENT_TEXT_NIGHT,
    windowBackgroundWhiteBlueHeader: ACCENT_TEXT_NIGHT,
    windowBackgroundWhiteBlueButton: ACCENT_TEXT_NIGHT,
    windowBackgroundWhiteValueText: ACCENT_TEXT_NIGHT,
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
    chat_messageLinkOut: 0xFF1565C0,
    chat_outLinkSelectBackground: 0xFF8FC4F5,
    chat_outInstant: OUT_ON_COLOR,
    chat_outInstantSelected: OUT_ON_COLOR,
    chat_outMediaIcon: OUT_ON_COLOR,
    chat_outMediaIconSelected: OUT_ON_COLOR,
    chat_compact_outAccentIcon: OUT_ON_COLOR,
    chats_actionBackground: 0xFF2196F3,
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

function toneLadder(dark: boolean, pal: string): Record<string, number> {
  if (pal === 'n1') return dark ? NEUTRAL1_NIGHT : NEUTRAL1_DAY
  if (pal === 'n2') return dark ? NEUTRAL2_NIGHT : NEUTRAL2_DAY
  return ACCENT_TONES
}

function resolveToken(token: string, dark: boolean): number {
  const m = token.match(/^(n1|n2|a1|a2|a3)_(\d+)$/)
  if (m) {
    const tone = toneLadder(dark, m[1])[m[2]]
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
      value = applyModifiers(resolveToken(modifierMatch[1].trim(), theme.dark), mods)
    } else if (/^-?[0-9]+h?$/.test(param)) {
      value = Number(param.replace(/h$/, ''))
    } else {
      value = resolveToken(param, theme.dark)
    }
    const final = overrides[key] ?? value
    lines.push(`${key}=${toSigned(final)}`)
  }
  await fs.writeFile(join(ASSETS_DIR, `${theme.name}.attheme`), lines.join('\n') + '\n')
  console.log(`${theme.name}: ${lines.length} colors`)
}

for (const theme of THEMES) await generate(theme)
