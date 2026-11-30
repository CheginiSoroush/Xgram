/**
 * Refreshes the compiled-in badge fallback that BadgeRegistry.kt parses on first launch
 * (before its first network fetch) and offline. Run this after adding/removing a badge or
 * holder on the badge server (https://xgram.app/api/xgram/badges), so the bundled copy
 * doesn't drift from the server - it used to be a hand-typed `hashMapOf` in Kotlin, kept
 * in sync with the DB by eyeballing a diff.
 *
 * Standalone tool: nothing imports it, so it never runs in setup/lint/CI flows.
 *   bun run assets/scripts/sync-badges-bundle.ts
 */

import fs from 'node:fs/promises'
import { join } from 'node:path'
import { rootDir } from './config.js'
import { step, success } from './lib.js'

const ENDPOINT = 'https://xgram.app/api/xgram/badges'
const target = join(rootDir, 'src/res/raw/xg_badges_bundled.json')

try {
  step(`Fetching ${ENDPOINT}`)
  // The CDN serves the manifest for up to an hour; a cache-buster keeps the bundle from capturing a stale copy.
  const res = await fetch(`${ENDPOINT}?t=${Date.now()}`, { signal: AbortSignal.timeout(30000) })
  if (!res.ok) {
    throw new Error(`Fetch failed: ${res.status} ${res.statusText}`)
  }
  const manifest = (await res.json()) as { badges?: unknown[], holders?: unknown[] }
  if (!Array.isArray(manifest.badges) || !Array.isArray(manifest.holders)) {
    throw new Error('Response is missing badges[]/holders[] - refusing to overwrite the bundled fallback')
  }

  // Pretty-printed and newline-terminated so the diff stays reviewable.
  await fs.writeFile(target, `${JSON.stringify(manifest, null, 2)}\n`)
  success(`Wrote ${manifest.badges.length} badges / ${manifest.holders.length} holders to src/res/raw/xg_badges_bundled.json`)
} catch (e) {
  // Network/parse failures must not look like a broken checkout: report and exit non-zero.
  console.error(`sync-badges-bundle: could not refresh ${target} from ${ENDPOINT}: ${e}`)
  console.error('sync-badges-bundle: the bundled fallback was left untouched; run this again when the server is reachable')
  process.exit(1)
}
