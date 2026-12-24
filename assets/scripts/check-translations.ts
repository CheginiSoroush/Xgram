import fs from 'node:fs/promises'
import { join } from 'node:path'
import { rootDir } from './config.js'

/**
 * Compares src/res/values/strings_xg.xml with every values-<iso>/strings_xg.xml and prints one line per problem.
 *   missing      key is in the base, not in the locale
 *   same as en   the value matches the base and is not a known shared term or spelling
 *   extra        key is in the locale, not in the base
 *   placeholders %s / %1$d differ from the base
 *   broken       the file has unbalanced <string> tags
 *
 * Usage: bun run check-translations [iso ...]   exits 1 when anything is reported
 */

const resDir = join(rootDir, 'src/res')
const only = new Set(process.argv.slice(2))

const PLURAL = /_(zero|one|two|few|many|other)$/
const stem = (key: string) => key.replace(PLURAL, '')

const sharedTerms = new Set([
  'XgAppIconAurora', 'XgAppIconAvatar', 'XgAppIconBlush', 'XgAppIconLunar',
  'XgAppIconMono', 'XgAppIconNothing', 'XgAppIconRadar', 'XgChatExportMb',
  'XgDeletedMessageIdFormat', 'XgDialogsFab', 'XgLiquidGlass',
  'XgMapProviderGoogle', 'XgMessageDesignForwardSender', 'XgMsgDetailFps',
  'XgPillStack', 'XgPillStackDcPingValue', 'XgPillStackProxyPing', 'XgPillStackRam',
  'XgProfileId', 'XgProfileIdModeBotApi', 'XgProfileIdModeTelegram',
  'XgTranslateProviderGoogle', 'XgTranslateProviderTelegram', 'XgVersion',
])

const sameSpelling: Partial<Record<string, ReadonlySet<string>>> = {
  es: new Set([
    'XgAiProviderTagChat', 'XgAiRoleDefaultEditor', 'XgAiRoles', 'XgBetaPill',
    'XgChats', 'XgClownAvatarEmoji', 'XgCommunityDisplayModeInvisible', 'XgContactFieldBio',
    'XgGhostPresenceModeNormal', 'XgLocalNameWas', 'XgMarketTagChat', 'XgMd3PlayerInstrumental',
    'XgMsgDetailMono', 'XgNo', 'XgParanoiaCount', 'XgPillStackProxy',
    'XgPillStackRateBase', 'XgPluginsDevChip', 'XgSystemFolderBots', 'XgTextSpoilerModeSimple',
    'XgTypingSpoofChats', 'XgVersionBetaSuffix',
  ]),
  it: new Set([
    'XgAiProviderTagChat', 'XgAiRoleDefaultEditor', 'XgBetaPill', 'XgChatExportMediaProgress',
    'XgChatExportSectionMedia', 'XgClownAvatarEmoji', 'XgClownAvatarEmojiClown', 'XgContactFieldBio',
    'XgEditFieldMedia', 'XgEditFieldTimer', 'XgLayout', 'XgLogs', 'XgMarketTagMedia',
    'XgMarketTagPrivacy', 'XgMsgDetailBitrate', 'XgMsgDetailMono', 'XgMsgDetailStereo',
    'XgMsgDetailVideoStandard', 'XgNo', 'XgPillStackProxy', 'XgPillStackRateBase',
    'XgPluginAssetsCount_one', 'XgPluginGrantSqlite', 'XgPluginsDevChip',
    'XgRoundAudioSourceStandard', 'XgUnifiedPushGateway', 'XgVersionBetaSuffix',
  ]),
  ru: new Set(['XgPluginsDevChip']),
  tr: new Set([
    'XgAiTranscribeModel', 'XgBetaPill', 'XgClownAvatarEmoji', 'XgEditFieldSpoiler',
    'XgFontScriptLatin', 'XgGhostPresenceModeNormal', 'XgMsgDetailMono', 'XgMsgDetailStereo',
    'XgMsgDetailVideoStandard', 'XgPillStackProxy', 'XgTranslateLlmModel', 'XgVersionBetaSuffix',
  ]),
  uk: new Set(['XgPluginsDevChip']),
}

interface Strings {
  values: Map<string, string>
  brand: Set<string>
  broken: boolean
}

async function parse(file: string): Promise<Strings> {
  const text = await fs.readFile(file, 'utf8')
  const values = new Map<string, string>()
  const brand = new Set<string>()
  for (const m of text.matchAll(/<string\s+name="([^"]+)"([^>]*)>([\s\S]*?)<\/string>/g)) {
    values.set(m[1], m[3])
    if (/translatable="false"/.test(m[2])) brand.add(m[1])
  }
  const opened = (text.match(/<string[\s>]/g) ?? []).length
  const closed = (text.match(/<\/string>/g) ?? []).length
  return { values, brand, broken: opened !== closed || !text.includes('</resources>') }
}

// xgram: same format grammar as xgramchecker's FORMAT_RE — the narrow [sdf]-only pattern let a
// locale silently drop precision/width forms like %.2f or %-5s without any mismatch being raised
const placeholders = (v: string) => (v.match(/%(\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]/g) ?? []).map(p => p.replace(/^%\d+\$/, '%')).sort().join(' ')

const base = await parse(join(resDir, 'values/strings_xg.xml'))
let problems = 0
const locales = new Map<string, Strings>()
const localelessDirs: string[] = []
// A `values-<iso>` dir is a locale candidate when every qualifier component looks like a
// language tag (2-3 letter code, `r<region>` or BCP-47 `b+…`) — platform qualifier dirs like
// values-night / values-v31 never carry translations and are not locales, so their absence
// of strings_xg.xml is normal and must not count as a dropped locale.
const localeShaped = (iso: string) =>
  iso.split('-').every(q => /^[a-z]{2,3}$/.test(q) || /^r[A-Z]{2}$/.test(q) || q.startsWith('b+'))
for (const e of await fs.readdir(resDir, { withFileTypes: true })) {
  const iso = e.name.match(/^values-(.+)$/)?.[1]
  if (!iso || !e.isDirectory() || !localeShaped(iso)) continue
  try {
    locales.set(iso, await parse(join(resDir, e.name, 'strings_xg.xml')))
  } catch {
    // a values-<iso> dir without a parseable strings_xg.xml would otherwise silently shrink
    // the locale matrix — an accidental deletion or rename would pass with fewer checks
    localelessDirs.push(iso)
  }
}
for (const iso of localelessDirs) {
  console.error(`check-translations: values-${iso} has no parseable strings_xg.xml — locale dropped from the matrix`)
  problems++
}
const PINNED_LOCALES = ['ru', 'uk', 'ja', 'zh-rCN', 'tr', 'ar', 'fa', 'es', 'it']
for (const pinned of PINNED_LOCALES) {
  if (!locales.has(pinned)) {
    console.error(`check-translations: pinned locale values-${pinned} is missing from the matrix`)
    problems++
  }
}
const isoList = [...locales.keys()].filter(iso => !only.size || only.has(iso)).sort()
if (!isoList.length) {
  console.error('check-translations: no locales found')
  process.exit(1)
}

const keys = [...base.values.keys()].filter(k => !base.brand.has(k))
const baseStems = new Set(keys.map(stem))

// a value that no locale translates is a brand name or a code, not a missing translation
const sharedEverywhere = (key: string) => [...locales.values()].every(l => !l.values.has(key) || l.values.get(key) === base.values.get(key))

for (const iso of isoList) {
  const l = locales.get(iso)!
  const lines: string[] = []
  if (l.broken) lines.push('broken       unbalanced <string> tags or no </resources>')

  for (const key of keys) {
    const value = l.values.get(key)
    if (value === undefined) {
      // a non-`other` plural form is optional only when the stem's `_other` exists — it is the
      // fallback category the runtime uses for unmatched plural rules, so it must never be absent
      const optionalPlural = PLURAL.test(key) && !key.endsWith('_other') && l.values.has(`${stem(key)}_other`)
      if (!optionalPlural) lines.push(`missing      ${key}`)
      continue
    }
    const en = base.values.get(key)!
    if (value === en && !sharedTerms.has(key) && !sameSpelling[iso]?.has(key) && !sharedEverywhere(key)) {
      lines.push(`same as en   ${key}`)
    }
    // xgram: plural forms other than `other` may spell the number out, so only `other` is compared
    const checkable = !PLURAL.test(key) || key.endsWith('_other')
    if (checkable && placeholders(value) !== placeholders(en)) lines.push(`placeholders ${key}: "${placeholders(en)}" in en, "${placeholders(value)}" here`)
  }
  for (const key of l.values.keys()) {
    if (!base.values.has(key) && !(PLURAL.test(key) && baseStems.has(stem(key)))) lines.push(`extra        ${key}`)
  }

  problems += lines.length
  console.log(`${iso}: ${lines.length ? `${lines.length} problem${lines.length === 1 ? '' : 's'}` : 'ok'}`)
  for (const line of lines) console.log(`  ${line}`)
}

console.log(`\n${isoList.length} locales, ${keys.length} keys, ${problems} problem${problems === 1 ? '' : 's'}`)
process.exit(problems ? 1 : 0)
