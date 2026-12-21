/// <reference path="../manifest.d.ts" />
import type { CatalogGrant, Vocabulary } from './catalog.js'
import * as v from 'valibot'
import { oneLineString } from './schema.js'
import { CliError } from './log.js'

export const ManifestSchema = v.strictObject({
  /** shown everywhere the plugin is named; the only required field */
  name: v.pipe(oneLineString, v.minLength(1)),
  /**
   * Identifies updates to an installed plugin. Compared verbatim; conventionally a reverse
   * domain name such as `com.github.you.my-plugin`.
   *
   * If omitted, derived from [author] and [name]. Changing either then installs a separate
   * plugin instead of updating the existing one.
   */
  id: v.optional(v.pipe(
    v.string(),
    // the app compares it verbatim, so it may hold nothing invisible: `PluginManifest.readDeclaredId`
    // eslint-disable-next-line no-control-regex
    v.regex(/^[^\s\u0000-\u001F\u007F-\u009F]+$/, 'Must be a single token with nothing invisible in it'),
  )),
  /** Shown next to the name; also used with [name] to derive an omitted [id]. */
  author: v.optional(oneLineString),
  version: v.optional(oneLineString),
  /** one string, or a language map whose `en` (or first entry) is the untagged description */
  description: v.optional(v.union([
    oneLineString,
    v.record(oneLineString, oneLineString),
  ])),
  /**
   * `xg://{name}` for one of the app's own glyphs, `tg://emoji?id={id}` for a custom emoji, or
   * `tg://addstickers?set={slug}` for a sticker. Anything else draws the placeholder.
   */
  icon: v.optional(v.custom<string>((it) => {
    if (typeof it !== 'string') return false
    if (/[\r\n]/.test(it)) return false
    if (it.startsWith('xg://')) return true
    return it.startsWith('tg://addstickers?') || it.startsWith('tg://emoji?')
  }, 'Must be xg://{name}, tg://emoji?id={id} or tg://addstickers?set={slug}')),
  /** `@grant` tokens, e.g. `account.read(peers)`. `xg check` validates them */
  grants: v.optional(v.array(oneLineString)),
  /** defaults to the api level of the installed `@xgram/plugin-types` */
  pluginApi: v.optional(v.number()),
  platform: v.optional(oneLineString),
  /** Additional directives, preserved verbatim in `xg.info().header`. */
  extra: v.optional(v.record(
    oneLineString,
    v.union([oneLineString, v.array(oneLineString)]),
  )),
}, issue => (issue.expected === 'never' ? 'Unknown key' : `Expected an object but received ${issue.received}`)) satisfies v.GenericSchema<xg.Manifest>
export type Manifest = v.InferInput<typeof ManifestSchema>

/**
 * Directive keys the renderer emits from structured manifest fields (or that the app gives
 * security meaning to). An `extra` key with one of these names would render as that directive
 * verbatim — `extra: { grant: 'unsafe.jvm' }` would ship a real grant that no validation ever
 * saw. Reserved keys must go through their structured field instead.
 */
const RESERVED_DIRECTIVES = new Set(['name', 'id', 'author', 'version', 'icon', 'grant', 'plugin-api', 'platform', 'description'])

/** Returns the reserved directive an extra key would inject, or null when it is safe to render. */
export function reservedExtraDirective(key: string): string | null {
  const normalized = key.trim().toLowerCase()
  if (normalized === 'description' || normalized.startsWith('description:')) return 'description'
  return RESERVED_DIRECTIVES.has(normalized) ? normalized : null
}

/** one layer of a manifest: the config's defaults, a plugin's config, or the entry's inline export */
export const PartialManifestSchema = v.partial(ManifestSchema)

const BLOCK_OPEN = '// ==XgPlugin=='
const BLOCK_CLOSE = '// ==/XgPlugin=='
const VALUE_COLUMN = 14

function directive(key: string, value: string): string {
  const padded = key.length + 1 >= VALUE_COLUMN ? `@${key} ` : `@${key}`.padEnd(VALUE_COLUMN)
  return `// ${padded}${value}`.trimEnd()
}

/**
 * Lowercase words of letters and digits joined by dashes. Must match `PluginManifest.slug`
 * so IDs written by the CLI match IDs the app derives for older plugins without `@id`.
 */
export function slugify(value: string): string {
  return value.toLowerCase().replace(/[^\p{L}\p{Nd}]+/gu, '-').replace(/^-|-$/g, '')
}

/** Derives the same ID, or null, as the app when [Manifest.id] is omitted. */
export function resolveManifestId(manifest: Manifest): string | null {
  if (manifest.id !== undefined) return manifest.id
  if (manifest.author === undefined) return null
  const author = slugify(manifest.author)
  const name = slugify(manifest.name)
  if (author === '' || name === '') return null
  return `${author}.${name}`
}

export function renderManifestHeader(manifest: Manifest, defaultPluginApi: number): string {
  const {
    name,
    author,
    version,
    description,
    icon,
    grants = [],
    pluginApi = defaultPluginApi,
    platform = 'android',
    extra = {},
  } = manifest
  const lines = [
    BLOCK_OPEN,
    directive('name', name),
  ]
  const id = resolveManifestId(manifest)
  if (id !== null) lines.push(directive('id', id))
  if (author) lines.push(directive('author', author))
  if (version) lines.push(directive('version', version))

  if (description) {
    if (typeof description === 'string') {
      lines.push(directive('description', description))
    } else {
      const entries = Object.entries(description)
      const untagged = entries.find(([lang]) => lang === 'en') ?? entries[0]
      if (untagged !== undefined) lines.push(directive('description', untagged[1]))
      for (const [lang, text] of entries) {
        if (lang !== untagged?.[0]) lines.push(directive(`description:${lang}`, text))
      }
    }
  }

  if (icon) lines.push(directive('icon', icon))
  for (const grant of grants) lines.push(directive('grant', grant))

  lines.push(directive('plugin-api', String(pluginApi)))
  lines.push(directive('platform', platform))

  for (const [key, value] of Object.entries(extra)) {
    const reserved = reservedExtraDirective(key)
    if (reserved !== null) {
      throw new CliError(`'${key}' in extra would render as an @${reserved} directive; set it through its structured manifest field instead`)
    }
    for (const one of Array.isArray(value) ? value : [value]) lines.push(directive(key, one))
  }

  lines.push(BLOCK_CLOSE)
  return `${lines.join('\n')}\n`
}

export interface Grant {
  name: string
  scopes: string[]
}

/** Matches `PluginPermissions.parseGrant`: null means the token is not a grant. */
export function parseGrant(token: string): Grant | null {
  const t = token.trim()
  if (t === '') return null
  const open = t.indexOf('(')
  if (open < 0) return { name: t, scopes: [] }
  const name = t.slice(0, open).trim()
  if (name === '') return null
  if (!t.endsWith(')')) return null
  const inner = t.slice(open + 1, t.length - 1)
  if (inner.split(',').every(part => part.trim() === '')) return null
  return { name, scopes: inner.split(',').map(s => s.trim()).filter(s => s !== '') }
}

/** Matches `PluginManifestParser.splitTopLevelCommas`: commas not inside `(...)` separate grants. */
function splitTopLevelCommas(s: string): string[] {
  const out: string[] = []
  let current = ''
  let depth = 0
  for (const c of s) {
    if (c === '(') depth++
    else if (c === ')') { if (depth > 0) depth-- }
    if (c === ',' && depth === 0) { out.push(current); current = '' }
    else current += c
  }
  out.push(current)
  return out
}

/**
 * Flattens rendered `@grant` lines into grant tokens the way the app does: each line is
 * split on top-level commas first, then each token is trimmed/deduplicated (`none` dropped).
 * Without this, `grants: ['fetch(a.com), fetch(b.com)']` is valid to the app but the CLI
 * parsed it as one malformed grant.
 */
function flattenGrantTokens(tokens: string[]): string[] {
  const out: string[] = []
  for (const token of tokens) {
    for (const part of splitTopLevelCommas(token)) {
      const trimmed = part.trim()
      if (trimmed === '' || trimmed.toLowerCase() === 'none') continue
      if (!out.includes(trimmed)) out.push(trimmed)
    }
  }
  return out
}

function isTakeoverMethod(name: string, vocabulary: Vocabulary): boolean {
  const { prefixes, names } = vocabulary.catalog.takeoverMethods
  return prefixes.some(prefix => name.startsWith(prefix)) || names.includes(name)
}

function validateScope(
  entry: CatalogGrant,
  scope: string,
  bypassesFilter: boolean,
  vocabulary: Vocabulary,
): string | null {
  const name = entry.name
  switch (entry.scopes) {
    case 'none':
      return null
    case 'list':
      return entry.values?.includes(scope) ? null : `unknown ${name} scope '${scope}'`
    case 'domain':
      return vocabulary.domain.test(scope) ? null : `'${scope}' is not a domain in @grant ${name}`
    case 'fsSize':
      return vocabulary.fsSize.test(scope.trim()) ? null : `invalid ${name} scope '${scope}' (expected e.g. '200mb')`
    case 'rpcMethod':
      if (!vocabulary.rpcMethods.has(scope)) return `unknown rpc method '${scope}' in @grant ${name}`
      if (entry.refusesTakeover && isTakeoverMethod(scope, vocabulary) && !bypassesFilter) {
        return `'${scope}' is a takeover method and cannot be granted`
      }
      return null
    case 'updateType':
      if (vocabulary.catalog.undeliverableUpdates.names.includes(scope) && !bypassesFilter) {
        return `'${scope}' is never delivered to plugins and cannot be granted`
      }
      if (vocabulary.updateTypes.has(scope) || entry.extraValues?.includes(scope)) return null
      return `unknown update type '${scope}' in @grant ${name}`
  }
}

/** Matches `GrantValidator.validateGrants`, including all errors that reject installation. */
export function validateGrants(rawTokens: string[], vocabulary: Vocabulary): string[] {
  const tokens = flattenGrantTokens(rawTokens)
  const problems: string[] = []
  const bypassesFilter = tokens.some(token => parseGrant(token)?.name === 'unsafe.disableApiFiltering')

  for (const token of tokens) {
    const grant = parseGrant(token)
    if (!grant) {
      if (token.includes('(')) problems.push(`malformed grant '${token.trim()}'`)
      continue
    }
    const entry = vocabulary.byName.get(grant.name)
    if (!entry) continue
    if (entry.scopes === 'none') {
      if (grant.scopes.length > 0) problems.push(`grant '${grant.name}' takes no scopes`)
      continue
    }
    for (const scope of grant.scopes) {
      const problem = validateScope(entry, scope, bypassesFilter, vocabulary)
      if (problem !== null) problems.push(problem)
    }
  }
  return problems
}

/**
 * Validates [ManifestSchema] against the installed grant catalogue and API level,
 * using the same rules as the app.
 */
export function createManifestSchema(vocabulary: Vocabulary) {
  return v.pipe(
    ManifestSchema,
    v.rawCheck<Manifest>(({ dataset, addIssue }) => {
      if (!dataset.typed) return
      const { grants = [], pluginApi, platform, extra } = dataset.value

      for (const problem of validateGrants(grants, vocabulary)) addIssue({ message: problem })
      if (pluginApi !== undefined && pluginApi > vocabulary.catalog.pluginApi) {
        addIssue({ message: `@plugin-api ${pluginApi} is newer than the installed types (${vocabulary.catalog.pluginApi}); the app would refuse to run it` })
      }
      if (platform !== undefined && platform.trim().toLowerCase() !== 'android') {
        addIssue({ message: `@platform ${platform} — the app only installs 'android' plugins` })
      }
      if (extra !== undefined) {
        for (const key of Object.keys(extra)) {
          const reserved = reservedExtraDirective(key)
          if (reserved !== null) {
            addIssue({ message: `'${key}' in extra would render as an @${reserved} directive; set it through its structured manifest field instead` })
          }
        }
      }
    }),
  )
}

/**
 * Warnings for manifests the app accepts but that may not work as intended.
 * Separate from [createManifestSchema] because Valibot issues always reject the input.
 */
export function collectManifestWarnings(manifest: Manifest, vocabulary: Vocabulary): string[] {
  const warnings: string[] = []

  if (resolveManifestId(manifest) === null) {
    warnings.push('no id and no author: a plugin with neither can never be updated in place, only installed again')
  }
  if (manifest.version === undefined) {
    warnings.push('no version: the update sheet has nothing to show the user')
  }
  // the app ignores an unknown grant name rather than refusing, so a typo here costs the plugin
  // the whole api it meant to ask for, silently, at runtime
  for (const token of flattenGrantTokens(manifest.grants ?? [])) {
    const grant = parseGrant(token)
    if (grant && !vocabulary.byName.has(grant.name)) {
      warnings.push(`'${grant.name}' is not a grant this api level knows; it will be ignored`)
    }
  }
  return warnings
}
