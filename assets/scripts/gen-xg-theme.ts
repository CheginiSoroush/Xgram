import fs from 'node:fs/promises'
import { join } from 'node:path'
import { TonalPalette, Hct } from '@material/material-color-utilities'

// Generates the static signature themes src/res/assets/xg_*.attheme.
// The monet_* themes resolve tokens at runtime from the wallpaper; the xgram themes bake
// the palette into plain ARGB ints so the brand look is fixed on every device.
// Each family is one hue: day (soft tinted light) + night (pure black amoled).
// The violet family reproduces the release.6 signature purple exactly.
// Usage: bun assets/scripts/gen-xg-theme.ts

const ASSETS_DIR = join(import.meta.dir, '..', '..', 'src', 'res', 'assets')

interface Family {
  n1: [number, number]
  n2: [number, number]
  a1: [number, number]
  a2: [number, number]
  a3: [number, number]
  outBubble: number
  outBubbleSelected: number
  outOnColor: number
  outOnDim: number
  accentTextNight: number
  accentTextDay: number
  messageLinkOutNight: number
  messageLinkOutDay: number
  outLinkSelectNight: number
  outLinkSelectDay: number
  chatsActionBackground: number
  surfaceBrightLight: number
  surfaceContainerLight: number
  onSurfaceLight: number
  onSurfaceVariantLight: number
  outlineVariantLight: number
  primaryLight: number
  tertiaryLight: number
  codeKeyword: number
  codeOperator: number
  avatarBlue: number
  avatarPink: number
  avatarGreen: number
  fixedNight?: Record<string, number>
  fixedLight?: Record<string, number>
  pinsNight?: Record<string, number>
}

const FAMILIES: Record<string, Family> = {
  // navy family, matching the entinyGram reference screenshot
  // surfaces: cards 0xFF1D2733 (h253 c14 t15), gaps 0xFF151E28, search 0xFF2D3542, pills 0xFF26303C
  blue: {
    n1: [253, 14],
    n2: [245, 18],
    a1: [251, 58],
    a2: [251, 47],
    a3: [251, 45],
    outBubble: 0xFF229AF0,
    outBubbleSelected: 0xFF3FA8F2,
    outOnColor: 0xFFFFFFFF,
    outOnDim: 0xFFD7EBFF,
    accentTextNight: 0xFF5BAAEE,
    accentTextDay: 0xFF1976D2,
    messageLinkOutNight: 0xFFEAF5FF,
    messageLinkOutDay: 0xFF1565C0,
    outLinkSelectNight: 0xFF1F7BD0,
    outLinkSelectDay: 0xFF8FC4F5,
    chatsActionBackground: 0xFF2196F3,
    surfaceBrightLight: 0xFFFBFCFE,
    surfaceContainerLight: 0xFFF2F4F8,
    onSurfaceLight: 0xFF1A2130,
    onSurfaceVariantLight: 0xFF5F6B7E,
    outlineVariantLight: 0xFFD8DEE8,
    primaryLight: 0xFF1673D2,
    tertiaryLight: 0xFFB057A8,
    codeKeyword: 0xFF9FC6FF,
    codeOperator: 0xFF9AAFD8,
    avatarBlue: 0xFF68BCF8,
    avatarPink: 0xFFEC6F8F,
    avatarGreen: 0xFF6AC452,
    pinsNight: {
      windowBackgroundGray: 0xFF0D1420,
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
    },
  },
  // signature purple from release.6, h283 n1/n2, h297 a1, h288 a2, h322 a3
  violet: {
    n1: [283, 12],
    n2: [283, 18],
    a1: [297, 79],
    a2: [288, 52],
    a3: [322, 48],
    outBubble: 0xFF7C4DFF,
    outBubbleSelected: 0xFF8F66FF,
    outOnColor: 0xFFF2EAFF,
    outOnDim: 0xFFEFE6FF,
    accentTextNight: 0xFFC9AFFF,
    accentTextDay: 0xFF6833EA,
    messageLinkOutNight: 0xFFEFE0FF,
    messageLinkOutDay: 0xFFEFE0FF,
    outLinkSelectNight: 0xFFA98BFF,
    outLinkSelectDay: 0xFFA98BFF,
    chatsActionBackground: 0xFF8250F2,
    surfaceBrightLight: 0xFFFDFBFF,
    surfaceContainerLight: 0xFFF4F0FB,
    onSurfaceLight: 0xFF221B38,
    onSurfaceVariantLight: 0xFF6A6188,
    outlineVariantLight: 0xFFDDD6EC,
    primaryLight: 0xFF6E3BE0,
    tertiaryLight: 0xFFC25CB8,
    codeKeyword: 0xFFD0A8FF,
    codeOperator: 0xFF9AA8D8,
    avatarBlue: 0xFF6E8CF7,
    avatarPink: 0xFFEA7FB4,
    avatarGreen: 0xFF5FB26A,
  },
  // emerald family, deep green 0xFF10B778
  emerald: {
    n1: [152, 11],
    n2: [152, 16],
    a1: [145, 70],
    a2: [150, 48],
    a3: [168, 44],
    outBubble: 0xFF10B778,
    outBubbleSelected: 0xFF2BC58A,
    outOnColor: 0xFFE4FAEF,
    outOnDim: 0xFFDDF6EA,
    accentTextNight: 0xFF8FE0B6,
    accentTextDay: 0xFF0E8F5B,
    messageLinkOutNight: 0xFFDFF7EC,
    messageLinkOutDay: 0xFF0B7A4F,
    outLinkSelectNight: 0xFF1B9B67,
    outLinkSelectDay: 0xFF9BDCC1,
    chatsActionBackground: 0xFF12A86D,
    surfaceBrightLight: 0xFFFAFEFB,
    surfaceContainerLight: 0xFFF0F7F2,
    onSurfaceLight: 0xFF172720,
    onSurfaceVariantLight: 0xFF5D6E63,
    outlineVariantLight: 0xFFD5E3D9,
    primaryLight: 0xFF0F8A56,
    tertiaryLight: 0xFF3D6B54,
    codeKeyword: 0xFFA0E8C8,
    codeOperator: 0xFF96B4A4,
    avatarBlue: 0xFF5BA8E0,
    avatarPink: 0xFFE77FA6,
    avatarGreen: 0xFF58B26A,
  },
  // rose family, 0xFFEF5680
  rose: {
    n1: [355, 11],
    n2: [355, 14],
    a1: [350, 70],
    a2: [358, 46],
    a3: [340, 44],
    outBubble: 0xFFEF5680,
    outBubbleSelected: 0xFFF26B92,
    outOnColor: 0xFFFEE5EC,
    outOnDim: 0xFFFDDCE5,
    accentTextNight: 0xFFF6A2BC,
    accentTextDay: 0xFFC93661,
    messageLinkOutNight: 0xFFFDE7EE,
    messageLinkOutDay: 0xFFC93661,
    outLinkSelectNight: 0xFFC94A6E,
    outLinkSelectDay: 0xFFF5B3C6,
    chatsActionBackground: 0xFFD94F77,
    surfaceBrightLight: 0xFFFDFBFC,
    surfaceContainerLight: 0xFFF8F1F3,
    onSurfaceLight: 0xFF2B1A1F,
    onSurfaceVariantLight: 0xFF6E5F64,
    outlineVariantLight: 0xFFE8D6DB,
    primaryLight: 0xFFB0405E,
    tertiaryLight: 0xFF7C4E8F,
    codeKeyword: 0xFFFFB8D0,
    codeOperator: 0xFFB49AA2,
    avatarBlue: 0xFF6E8CF7,
    avatarPink: 0xFFEA7FB4,
    avatarGreen: 0xFF5FB26A,
  },
  // gold family, 0xFFD19A00
  gold: {
    n1: [80, 10],
    n2: [80, 12],
    a1: [76, 60],
    a2: [86, 44],
    a3: [60, 40],
    outBubble: 0xFFD19A00,
    outBubbleSelected: 0xFFDCA812,
    outOnColor: 0xFFFFF8E0,
    outOnDim: 0xFFFDF4D2,
    accentTextNight: 0xFFEFD27E,
    accentTextDay: 0xFF9A7A0A,
    messageLinkOutNight: 0xFFFDF3CF,
    messageLinkOutDay: 0xFF9A7A0A,
    outLinkSelectNight: 0xFFA87F08,
    outLinkSelectDay: 0xFFEBD18F,
    chatsActionBackground: 0xFFC79510,
    surfaceBrightLight: 0xFFFEFCF8,
    surfaceContainerLight: 0xFFF8F4EA,
    onSurfaceLight: 0xFF221E14,
    onSurfaceVariantLight: 0xFF6B6455,
    outlineVariantLight: 0xFFE6DFCE,
    primaryLight: 0xFF8F7008,
    tertiaryLight: 0xFF6E6244,
    codeKeyword: 0xFFF5D67E,
    codeOperator: 0xFFB0A98F,
    avatarBlue: 0xFF68BCF8,
    avatarPink: 0xFFEC6F8F,
    avatarGreen: 0xFF6AC452,
  },
  // cyan family, 0xFF00B5CB
  cyan: {
    n1: [200, 11],
    n2: [200, 14],
    a1: [197, 60],
    a2: [205, 42],
    a3: [185, 40],
    outBubble: 0xFF00B5CB,
    outBubbleSelected: 0xFF1FC2D6,
    outOnColor: 0xFFE0F8FA,
    outOnDim: 0xFFDAF5F7,
    accentTextNight: 0xFF86DBE8,
    accentTextDay: 0xFF008A9E,
    messageLinkOutNight: 0xFFDDF6F9,
    messageLinkOutDay: 0xFF008A9E,
    outLinkSelectNight: 0xFF0A93A5,
    outLinkSelectDay: 0xFFA3DFE8,
    chatsActionBackground: 0xFF0E9BB0,
    surfaceBrightLight: 0xFFFAFEFF,
    surfaceContainerLight: 0xFFF0F6F7,
    onSurfaceLight: 0xFF161F22,
    onSurfaceVariantLight: 0xFF5C6B6E,
    outlineVariantLight: 0xFFD4E4E6,
    primaryLight: 0xFF0E7C8D,
    tertiaryLight: 0xFF47708F,
    codeKeyword: 0xFFA5E6EE,
    codeOperator: 0xFF94AAB0,
    avatarBlue: 0xFF4FB7D6,
    avatarPink: 0xFFEC6F8F,
    avatarGreen: 0xFF6AC452,
  },
}

// embedded chat wallpapers: deep family gradient with the X lettermark field, appended
// after the WPS marker so the stock loader treats it as the theme wallpaper bitmap
const WALLPAPER_DIR = join(import.meta.dir, '..', 'theme-wallpapers')
const WALLPAPER_KEYS = new Set([
  'chat_wallpaper',
  'chat_wallpaper_gradient',
  'chat_wallpaper_gradient_to1',
  'chat_wallpaper_gradient_to2',
  'chat_wallpaper_gradient_to3',
  'chat_wallpaper_gradient_rotation',
  'chat_wallpaper_motion',
])

const THEMES = [
  { name: 'xg_night', family: 'blue', source: 'monet_amoled', dark: true },
  { name: 'xg_day', family: 'blue', source: 'monet_light', dark: false },
  { name: 'xg_violet_night', family: 'violet', source: 'monet_amoled', dark: true },
  { name: 'xg_violet_day', family: 'violet', source: 'monet_light', dark: false },
  { name: 'xg_emerald_night', family: 'emerald', source: 'monet_amoled', dark: true },
  { name: 'xg_emerald_day', family: 'emerald', source: 'monet_light', dark: false },
  { name: 'xg_rose_night', family: 'rose', source: 'monet_amoled', dark: true },
  { name: 'xg_rose_day', family: 'rose', source: 'monet_light', dark: false },
  { name: 'xg_gold_night', family: 'gold', source: 'monet_amoled', dark: true },
  { name: 'xg_gold_day', family: 'gold', source: 'monet_light', dark: false },
  { name: 'xg_cyan_night', family: 'cyan', source: 'monet_amoled', dark: true },
  { name: 'xg_cyan_day', family: 'cyan', source: 'monet_light', dark: false },
]

// framework ladder: system_neutral1_50 is tone 95, system_accent1_1000 is tone 0.
// blue keeps separate n1/n2 ladders per darkness so night surfaces land exactly on the
// reference navy set while the day theme keeps its regular light ladder.
const NEUTRAL1_DAY: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 90, '200': 80, '300': 70, '400': 60,
  '500': 50, '600': 40, '700': 30, '800': 20, '900': 10, '1000': 0,
}
const NEUTRAL2_DAY: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 90, '200': 80, '300': 70, '400': 60,
  '500': 50, '600': 40, '700': 30, '800': 20, '900': 10, '1000': 0,
}
// darker night ladders: surfaces sit 3-4 tones deeper than the layered look so the
// whole palette reads blacker and classier while the lightness ladder stays intact
const NEUTRAL1_NIGHT: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 84, '200': 72, '300': 58, '400': 48,
  '500': 40, '600': 34, '700': 26, '800': 18.5, '900': 15.5, '1000': 11.5,
}
const NEUTRAL2_NIGHT: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 84, '200': 70, '300': 50, '400': 30,
  '500': 34, '600': 40, '700': 44, '800': 47, '900': 54, '1000': 60,
}
// accents sit one step deeper so the blue reads rich instead of washed out
const ACCENT_TONES: Record<string, number> = {
  '0': 100, '10': 94, '50': 88, '100': 73, '200': 66, '300': 64, '400': 61,
  '500': 55, '600': 46, '700': 36, '800': 24, '900': 14, '1000': 0,
}
// violet-family ladder (release.6): one neutral ladder, deeper accent ladder
const HUE_NEUTRAL_TONES: Record<string, number> = {
  '0': 100, '10': 99, '50': 95, '100': 90, '200': 80, '300': 70, '400': 60,
  '500': 50, '600': 40, '700': 30, '800': 20, '900': 10, '1000': 0,
}
const HUE_ACCENT_TONES: Record<string, number> = {
  '0': 100, '10': 94, '50': 90, '100': 82, '200': 78, '300': 68, '400': 58,
  '500': 48, '600': 38, '700': 28, '800': 18, '900': 8, '1000': 0,
}

function isBlue(family: string): boolean {
  return family === 'blue'
}

function toneLadder(family: string, dark: boolean, pal: string): Record<string, number> {
  if (isBlue(family)) {
    if (pal === 'n1') return dark ? NEUTRAL1_NIGHT : NEUTRAL1_DAY
    if (pal === 'n2') return dark ? NEUTRAL2_NIGHT : NEUTRAL2_DAY
    return ACCENT_TONES
  }
  if (pal === 'a1' || pal === 'a2' || pal === 'a3') return HUE_ACCENT_TONES
  // layered night: every family resolves surfaces on the same lightness levels as the
  // blue reference (cards ~tone 15, gaps ~tone 11, elevated pills ~tone 53) but tinted
  // with its own hue, so chat cards, folder rows and pills read as separated pieces
  if (dark) return pal === 'n2' ? NEUTRAL2_NIGHT : NEUTRAL1_NIGHT
  return HUE_NEUTRAL_TONES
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

const BASE_FIXED_NIGHT: Record<string, number> = {
  monetAvatarCyan: 0xFF4FB7D6, monetAvatarOrange: 0xFFEFA24C, monetAvatarRed: 0xFFE96F7A,
  monetAvatarViolet: 0xFFA47FF3,
}

function fixedFor(family: string, dark: boolean): Record<string, number> {
  const f = FAMILIES[family]
  const values: Record<string, number> = { ...FIXED }
  values.monetAvatarBlue = f.avatarBlue
  values.monetAvatarPink = f.avatarPink
  values.monetAvatarGreen = f.avatarGreen
  values.monetCodeKeyword = f.codeKeyword
  values.monetCodeOperator = f.codeOperator
  if (dark) {
    Object.assign(values, BASE_FIXED_NIGHT)
    Object.assign(values, f.fixedNight ?? {})
  } else {
    values.monet_surface_bright_light = f.surfaceBrightLight
    values.monet_surface_container_light = f.surfaceContainerLight
    values.monet_on_surface_light = f.onSurfaceLight
    values.monet_on_surface_variant_light = f.onSurfaceVariantLight
    values.monet_outline_variant_light = f.outlineVariantLight
    values.monet_primary_light = f.primaryLight
    values.monet_tertiary_light = f.tertiaryLight
    Object.assign(values, f.fixedLight ?? {})
  }
  return values
}

// per-family night pins: blue's reference surfaces re-hued so every family keeps the
// layered look - dark gaps behind lighter cards, elevated pills and readable white text
// on accent badges
function familyNightPins(f: Family): Record<string, number> {
  const tint = (ref: number): number => {
    const hct = Hct.fromInt(ref)
    return Hct.from(f.n1[0], hct.chroma, hct.tone).toInt()
  }
  return {
    windowBackgroundGray: tint(0xFF0D1420),
    chats_name: 0xFFFFFFFF,
    chats_date: tint(0xFF737F8B),
    chats_muteIcon: tint(0xFF8B97A3),
    chats_attachMessage: f.accentTextNight,
    chats_sentCheck: f.accentTextNight,
    chats_unreadCounter: f.outBubble,
    chats_unreadCounterText: 0xFFFFFFFF,
    chats_tabUnreadActiveBackground: f.outBubble,
    chats_tabUnreadUnactiveBackground: tint(0xFF3F5263),
    chats_verifiedBackground: f.outBubble,
    chats_verifiedCheck: 0xFFFFFFFF,
    checkboxCheck: 0xFFFFFFFF,
    actionBarDefaultSubtitle: tint(0xFF8B98A5),
    actionBarDefaultSearch: tint(0xFF959AA0),
  }
}

function overridesFor(family: string, dark: boolean): Record<string, number> {
  const f = FAMILIES[family]
  const o: Record<string, number> = {
    chat_outBubble: f.outBubble,
    chat_outBubbleGradientSelectedOverlay: f.outBubbleSelected,
    chat_outBubbleSelected: f.outBubbleSelected,
    chat_outSentCheck: f.outOnColor,
    chat_outSentCheckRead: f.outOnDim,
    chat_outSentCheckReadSelected: f.outOnDim,
    chat_outSentCheckSelected: f.outOnColor,
    chat_outTimeText: f.outOnDim,
    chat_outReplyLine: f.outOnColor,
    chat_messageLinkOut: dark ? f.messageLinkOutNight : f.messageLinkOutDay,
    chat_outLinkSelectBackground: dark ? f.outLinkSelectNight : f.outLinkSelectDay,
    chat_outInstant: f.outOnColor,
    chat_outInstantSelected: f.outOnColor,
    chat_outMediaIcon: f.outOnColor,
    chat_outMediaIconSelected: f.outOnColor,
    chat_compact_outAccentIcon: f.outOnColor,
    windowBackgroundWhiteBlueText: dark ? f.accentTextNight : f.accentTextDay,
    windowBackgroundWhiteBlueHeader: dark ? f.accentTextNight : f.accentTextDay,
    windowBackgroundWhiteBlueButton: dark ? f.accentTextNight : f.accentTextDay,
  }
  if (dark) {
    o.windowBackgroundWhiteValueText = f.accentTextNight
    o.actionBarDefaultIcon = f.accentTextNight
    o.progressCircle = f.accentTextNight
  } else {
    o.chats_actionBackground = f.chatsActionBackground
  }
  if (dark) {
    if (family === 'blue') Object.assign(o, FAMILIES.blue.pinsNight ?? {})
    else Object.assign(o, familyNightPins(f))
  }
  return o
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

function resolveToken(token: string, family: string, dark: boolean, pals: Record<string, TonalPalette>, fixed: Record<string, number>): number {
  const m = token.match(/^(n1|n2|a1|a2|a3)_(\d+)$/)
  if (m) {
    const tone = toneLadder(family, dark, m[1])[m[2]]
    if (tone === undefined) throw new Error(`unknown tone ${token}`)
    return pals[m[1]].tone(tone)
  }
  const fixedValue = fixed[token]
  if (fixedValue !== undefined) return fixedValue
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
  const wallpaper = await fs.readFile(join(WALLPAPER_DIR, `xg_${theme.family}_${theme.dark ? 'night' : 'day'}.png`))
  const family = FAMILIES[theme.family]
  const pals: Record<string, TonalPalette> = {
    n1: TonalPalette.fromHueAndChroma(family.n1[0], family.n1[1]),
    n2: TonalPalette.fromHueAndChroma(family.n2[0], family.n2[1]),
    a1: TonalPalette.fromHueAndChroma(family.a1[0], family.a1[1]),
    a2: TonalPalette.fromHueAndChroma(family.a2[0], family.a2[1]),
    a3: TonalPalette.fromHueAndChroma(family.a3[0], family.a3[1]),
  }
  const fixed = fixedFor(theme.family, theme.dark)
  const overrides = { ...overridesFor(theme.family, theme.dark), ...(theme.dark ? family.pinsNight ?? {} : {}) }
  const lines: string[] = []
  for (const raw of source.split('\n')) {
    const line = raw.trim()
    if (!line) continue
    const eq = line.indexOf('=')
    if (eq <= 0) throw new Error(`malformed line: ${line}`)
    const key = line.slice(0, eq)
    const param = line.slice(eq + 1).trim()
    if (WALLPAPER_KEYS.has(key)) continue
    let value: number
    const modifierMatch = param.match(/^([^-0-9][^(]*)\(([^)]+)\)?$/)
    if (modifierMatch) {
      const mods: Record<string, number> = {}
      for (const part of modifierMatch[2].split(',')) {
        const kv = part.split('=')
        if (kv.length !== 2) continue
        mods[kv[0].trim()] = Number(kv[1].trim())
      }
      value = applyModifiers(resolveToken(modifierMatch[1].trim(), theme.family, theme.dark, pals, fixed), mods)
    } else if (/^-?[0-9]+h?$/.test(param)) {
      value = Number(param.replace(/h$/, ''))
    } else {
      value = resolveToken(param, theme.family, theme.dark, pals, fixed)
    }
    const final = overrides[key] ?? value
    lines.push(`${key}=${toSigned(final)}`)
  }
  const text = Buffer.from(lines.join('\n') + '\n' + 'WPS\n')
  await fs.writeFile(join(ASSETS_DIR, `${theme.name}.attheme`), Buffer.concat([text, wallpaper]))
  console.log(`${theme.name}: ${lines.length} colors + ${wallpaper.length} wallpaper bytes`)
}

for (const theme of THEMES) await generate(theme)
