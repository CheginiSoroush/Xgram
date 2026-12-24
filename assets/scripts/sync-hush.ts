#!/usr/bin/env bun
/**
 * sync-hush — keep the HushTelegram porting registry in step with upstream.
 *
 * Upstream: SysAdminDoc/HushTelegram (GPL-3.0); this registry is the ledger.
 *
 * Usage:
 *   bun assets/scripts/sync-hush.ts           # check upstream, update state + registry
 *   bun assets/scripts/sync-hush.ts --check   # report only, write nothing
 *
 * What it does when upstream moved:
 *   1. updates .sync/hush-state.json (latest release tag sha + per-patch fingerprints)
 *   2. updates patches/hush/hush-map.json (new upstream patches become "pending",
 *      content changes flag existing entries with needsReview)
 *   3. writes .sync/last-change.md, a human-readable changelog of the diff
 *   4. on CI (GITHUB_OUTPUT set) publishes step outputs for the workflow
 *
 * Tracking model (reworked 2026-12-22, audit round 11):
 *   - the ledger tracks the latest RELEASE TAG, not master HEAD. Master churn
 *     between releases (metadata rewrites, added-then-removed dev patches,
 *     v0.0.30 prep) must not churn the porting ledger; a release is upstream's
 *     own checkpoint.
 *   - a fingerprint hashes the port-relevant metadata: description, category,
 *     dependencies, and the user-facing options (key/title/description/values).
 *     Morphe build internals (option type labels, required/default flags) are
 *     deliberately excluded — they churn on every patcher bump without touching
 *     the feature surface (v0.0.28/29 evidence: only "kotlin.String" ->
 *     "java.lang.String" reflection labels + a required flag moved). Version
 *     bumps inside compatiblePackages/compatibility are excluded too: they go
 *     81/81 on every base move and carry no porting signal beyond the release
 *     version we already record.
 *   - a version/sha move with ZERO patch diffs still updates the ledger and
 *     emits changed=true. The old logic skipped exactly that case, which froze
 *     the ledger at v0.0.27 for ten days of daily green runs (bug found and
 *     fixed 2026-12-22).
 */

import fs from 'node:fs'
import path from 'node:path'
import { execSync } from 'node:child_process'
import { createHash } from 'node:crypto'

const ROOT = path.resolve(import.meta.dir, '..', '..')
const STATE_FILE = path.join(ROOT, '.sync', 'hush-state.json')
const MAP_FILE = path.join(ROOT, 'patches', 'hush', 'hush-map.json')
const CHANGE_FILE = path.join(ROOT, '.sync', 'last-change.md')

const UPSTREAM_REPO = 'SysAdminDoc/HushTelegram'
const UPSTREAM_URL = `https://github.com/${UPSTREAM_REPO}.git`
const RAW_BASE = `https://raw.githubusercontent.com/${UPSTREAM_REPO}`

const checkOnly = process.argv.includes('--check')

interface UpstreamPatch {
  name: string
  description?: string
  category?: string
  dependencies?: string[]
  options?: unknown[]
  [key: string]: unknown
}

interface UpstreamList {
  version: string
  patches: UpstreamPatch[]
}

interface StatePatch {
  fingerprint: string
}

interface SyncState {
  upstream: string
  sha: string
  version: string
  syncedAt: string
  fpVersion?: number
  patches: Record<string, StatePatch>
}

/**
 * Bump when fingerprintOf changes shape. A state written by an older scheme
 * cannot be diffed against the new one — the first run re-baselines silently
 * (no needsReview flags) instead of flagging scheme noise as content changes.
 */
const FP_VERSION = 2

interface MapEntry {
  name: string
  category: string
  status: 'native' | 'patch' | 'pending' | 'skip' | 'removed-upstream'
  note?: string
  needsReview?: boolean
}

interface MapFile {
  upstream: string
  upstreamVersion: string
  license: string
  updatedAt: string
  statuses: Record<string, number>
  legend: Record<string, string>
  patches: MapEntry[]
}

interface ReleaseRef {
  tag: string
  sha: string
}

function sha256(data: string): string {
  return createHash('sha256').update(data).digest('hex')
}

/** user-facing option surface only — Morphe internals (type/required/default) excluded */
function optionSurface(options: unknown[] | undefined): unknown[] {
  if (!Array.isArray(options)) return []
  return options.map((o) => {
    const rec = (o ?? {}) as Record<string, unknown>
    return {
      key: rec.key ?? '',
      title: rec.title ?? '',
      description: rec.description ?? '',
      values: rec.values ?? null,
    }
  })
}

function fingerprintOf(patch: UpstreamPatch): string {
  // content identity: everything a port needs to re-check its work
  return sha256(JSON.stringify({
    description: patch.description ?? '',
    category: patch.category ?? '',
    dependencies: patch.dependencies ?? [],
    options: optionSurface(patch.options),
  }))
}

function semverKey(tag: string): [number, number, number] {
  const m = /^v(\d+)\.(\d+)\.(\d+)$/.exec(tag)
  if (!m) return [-1, -1, -1]
  return [Number(m[1]), Number(m[2]), Number(m[3])]
}

/**
 * Resolve the latest release tag and the commit it points at.
 * Uses git protocol only (no API rate limits on CI runners).
 * Prefers the peeled (^{}) sha of annotated tags so we always track a commit.
 */
function resolveLatestRelease(): ReleaseRef {
  const out = execSync(`git ls-remote --tags ${UPSTREAM_URL}`, { encoding: 'utf8' })
  const peeled = new Map<string, string>()
  const plain = new Map<string, string>()
  for (const line of out.split('\n')) {
    const [sha, ref] = line.trim().split(/\s+/)
    if (!sha || !ref) continue
    const m = /^refs\/tags\/(v\d+\.\d+\.\d+)(\^\{\})?$/.exec(ref)
    if (!m) continue
    if (m[2]) peeled.set(m[1], sha)
    else plain.set(m[1], sha)
  }
  const tags = [...new Set([...peeled.keys(), ...plain.keys()])]
  if (!tags.length) throw new Error(`no vX.Y.Z tags found on ${UPSTREAM_REPO}`)
  tags.sort((a, b) => {
    const [a0, a1, a2] = semverKey(a)
    const [b0, b1, b2] = semverKey(b)
    return (b0 - a0) || (b1 - a1) || (b2 - a2)
  })
  const tag = tags[0]
  const sha = peeled.get(tag) ?? plain.get(tag)!
  if (!/^[0-9a-f]{40}$/.test(sha)) throw new Error(`unexpected sha for ${tag}: ${sha}`)
  return { tag, sha }
}

async function fetchPatchList(sha: string): Promise<UpstreamList> {
  const url = `${RAW_BASE}/${sha}/patches-list.json`
  const res = await fetch(url)
  if (!res.ok) throw new Error(`fetching patches-list.json at ${sha}: HTTP ${res.status}`)
  return await res.json() as UpstreamList
}

function loadState(): { state: SyncState | null; schemeMismatch: boolean } {
  try {
    const s = JSON.parse(fs.readFileSync(STATE_FILE, 'utf8')) as SyncState
    if (s.fpVersion !== FP_VERSION) {
      console.log(`sync-hush: fingerprint scheme ${s.fpVersion ?? 1} -> ${FP_VERSION}; re-baselining without needsReview flags`)
      return { state: s, schemeMismatch: true }
    }
    return { state: s, schemeMismatch: false }
  } catch {
    return { state: null, schemeMismatch: false }
  }
}

function loadMap(): MapFile {
  return JSON.parse(fs.readFileSync(MAP_FILE, 'utf8')) as MapFile
}

function saveMap(map: MapFile) {
  fs.mkdirSync(path.dirname(MAP_FILE), { recursive: true })
  fs.writeFileSync(MAP_FILE, JSON.stringify(map, null, 2) + '\n')
}

function writeOutputs(fields: Record<string, string>) {
  const out = process.env.GITHUB_OUTPUT
  if (!out) return
  const blob = Object.entries(fields).map(([k, v]) => `${k}=${v}`).join('\n') + '\n'
  fs.appendFileSync(out, blob)
}

function main() {
  const release = resolveLatestRelease()
  const { state, schemeMismatch } = loadState()
  const prevSha = state?.sha ?? 'none'
  const prevVersion = state?.version ?? 'none'
  const unchanged = prevSha === release.sha && prevVersion === release.tag

  if (unchanged && !checkOnly) {
    console.log(`sync-hush: upstream unchanged at ${release.tag} (${release.sha.slice(0, 12)}); nothing to do`)
    writeOutputs({ changed: 'false', patchDiffs: 'false', sha: release.sha, version: release.tag })
    return
  }

  const list = {
    version: '',
    patches: [] as UpstreamPatch[],
  } as UpstreamList & { version: string }

  // --check still needs the list to summarize; fetch it either way
  return Promise.resolve(fetchPatchList(release.sha)).then((fetched) => {
    Object.assign(list, fetched)

    const upstreamFps = new Map<string, string>()
    for (const p of list.patches) upstreamFps.set(p.name, fingerprintOf(p))

    const prevFps = new Map(Object.entries(state?.patches ?? {}).map(([name, v]) => [name, v.fingerprint]))
    const added = [...upstreamFps.keys()].filter(n => !prevFps.has(n))
    const removed = [...prevFps.keys()].filter(n => !upstreamFps.has(n))
    const changed = [...upstreamFps.keys()].filter(n => prevFps.has(n) && prevFps.get(n) !== upstreamFps.get(n))
    const moved = prevSha !== release.sha || prevVersion !== release.tag
    const hasPatchDiffs = added.length + removed.length + changed.length > 0

    if (checkOnly) {
      report(prevVersion, prevSha, release, list, added, removed, changed)
      writeOutputs({
        changed: String(moved || hasPatchDiffs),
        patchDiffs: String(hasPatchDiffs),
        sha: release.sha,
        prevSha,
        version: release.tag,
        prevVersion,
      })
      return
    }

    // 1. state — always refreshed on a move, even with zero patch diffs
    const patches: Record<string, StatePatch> = {}
    for (const [name, fp] of upstreamFps) patches[name] = { fingerprint: fp }
    const next: SyncState = {
      upstream: UPSTREAM_REPO,
      sha: release.sha,
      version: release.tag,
      syncedAt: new Date().toISOString(),
      fpVersion: FP_VERSION,
      patches,
    }
    // xgram: load the registry BEFORE persisting the state — if hush-map.json is unreadable the
    // script must die with the old state intact, otherwise the next run sees the new sha and
    // "nothing to do"-skips the stale map forever
    const map = loadMap()
    fs.mkdirSync(path.dirname(STATE_FILE), { recursive: true })
    fs.writeFileSync(STATE_FILE, JSON.stringify(next, null, 2) + '\n')

    // 2. registry
    map.upstreamVersion = release.tag
    map.updatedAt = new Date().toISOString().slice(0, 10)
    const byName = new Map(map.patches.map(p => [p.name, p]))

    if (schemeMismatch) {
      // fingerprint scheme migration: old fingerprints are not comparable with
      // the new ones, so the whole diff is meaningless — re-baseline silently.
      // statuses/notes stay untouched; only the recorded version moves.
      console.log(`sync-hush: re-baselined ${upstreamFps.size} patch fingerprints (scheme ${FP_VERSION}), no status changes`)
      writeOutputs({
        changed: String(true),
        patchDiffs: String(false),
        sha: release.sha,
        prevSha,
        version: release.tag,
        prevVersion,
        migration: 'true',
      })
      saveMap(map)
      fs.writeFileSync(CHANGE_FILE, migrationMarkdown(prevVersion, prevSha, release, list))
      return
    }

    for (const name of added) {
      const up = list.patches.find(p => p.name === name)!
      if (byName.has(name)) {
        // only a re-appeared (removed-upstream) entry is reclassified: on a lost/unreadable state
        // file every patch looks "added", and this loop must not rewrite the notes and categories
        // of entries it did not actually classify (native/patch/skip included)
        const entry = byName.get(name)!
        if (entry.status === 'removed-upstream') {
          entry.status = 'pending'
          entry.category = up.category ?? entry.category
          entry.note = 're-added upstream; waiting to be ported'
        }
      } else {
        const entry: MapEntry = {
          name,
          category: up.category ?? '',
          status: 'pending',
          note: 'new upstream patch, waiting to be ported',
        }
        byName.set(name, entry)
        map.patches.push(entry)
      }
    }
    for (const name of removed) {
      const entry = byName.get(name)
      if (!entry) continue
      entry.status = 'removed-upstream'
      entry.note = 'removed from upstream in ' + release.tag
    }
    for (const name of changed) {
      const entry = byName.get(name)
      if (!entry) continue
      if (entry.status === 'native' || entry.status === 'patch') {
        entry.needsReview = true
        entry.note = `${entry.note ?? ''} upstream changed (${release.tag}); re-check the port`.trim()
      } else if (entry.status === 'pending') {
        entry.note = 'upstream content changed; port when picked up'
      }
    }
    const count = (status: string) => map.patches.filter(p => p.status === status).length
    map.statuses = {
      native: count('native'),
      patch: count('patch'),
      pending: count('pending'),
      skip: count('skip'),
      'removed-upstream': count('removed-upstream'),
    }
    map.patches.sort((a, b) => a.category.localeCompare(b.category) || a.name.localeCompare(b.name))
    saveMap(map)

    // 3. changelog for the tracking issue
    const md = changeMarkdown(prevVersion, prevSha, release, list, added, removed, changed)
    fs.writeFileSync(CHANGE_FILE, md)

    report(prevVersion, prevSha, release, list, added, removed, changed)
    writeOutputs({
      changed: String(true),
      patchDiffs: String(hasPatchDiffs),
      sha: release.sha,
      prevSha,
      version: release.tag,
      prevVersion,
      added: added.length ? added.join(', ') : '',
      removed: removed.length ? removed.join(', ') : '',
      changedPatches: changed.length ? changed.join(', ') : '',
    })
  })
}

function report(
  prevVersion: string,
  prevSha: string,
  release: ReleaseRef,
  list: UpstreamList,
  added: string[],
  removed: string[],
  changed: string[],
) {
  console.log(`sync-hush: upstream ${prevVersion === 'none' ? '(first check)' : `${prevVersion} ${prevSha.slice(0, 12)}`} -> ${release.tag} ${release.sha.slice(0, 12)}`)
  console.log(`  patches upstream: ${list.patches.length}`)
  console.log(`  new: ${added.length}${added.length ? ' -> ' + added.join(', ') : ''}`)
  console.log(`  removed: ${removed.length}${removed.length ? ' -> ' + removed.join(', ') : ''}`)
  console.log(`  changed: ${changed.length}${changed.length ? ' -> ' + changed.join(', ') : ''}`)
  if (!added.length && !removed.length && !changed.length) {
    console.log('  metadata-only release; no porting action required')
  }
}

function changeMarkdown(
  prevVersion: string,
  prevSha: string,
  release: ReleaseRef,
  list: UpstreamList,
  added: string[],
  removed: string[],
  changed: string[],
): string {
  const lines = [
    `## HushTelegram upstream changed`,
    '',
    `- upstream: [${UPSTREAM_REPO}](${UPSTREAM_URL.replace('.git', '')})`,
    `- release: \`${prevVersion === 'none' ? 'first check' : `${prevVersion} (${prevSha.slice(0, 12)})`}\` -> \`${release.tag} (${release.sha.slice(0, 12)})\``,
    `- patches upstream: ${list.patches.length}`,
    '',
  ]
  const section = (title: string, names: string[]) => {
    lines.push(`### ${title} (${names.length})`)
    if (!names.length) lines.push('_none_')
    for (const n of names) {
      const p = list.patches.find(x => x.name === n)
      lines.push(`- **${n}**${p?.category ? ` — ${p.category}` : ''}${p?.description ? `\n  ${p.description}` : ''}`)
    }
    lines.push('')
  }
  section('New patches to port', added)
  section('Patches whose content changed (re-check ports)', changed)
  section('Patches removed upstream', removed)
  if (!added.length && !removed.length && !changed.length) {
    lines.push('**Metadata-only release** — no patch content moved; the porting ledger needed the version bump only.')
    lines.push('')
  }
  lines.push('_registry: `patches/hush/hush-map.json` — statuses: native / patch / pending / skip_')
  return lines.join('\n') + '\n'
}

function migrationMarkdown(
  prevVersion: string,
  prevSha: string,
  release: ReleaseRef,
  list: UpstreamList,
): string {
  return [
    '## HushTelegram ledger re-baselined',
    '',
    `- upstream: [${UPSTREAM_REPO}](${UPSTREAM_URL.replace('.git', '')})`,
    `- release: \`${prevVersion === 'none' ? 'first check' : `${prevVersion} (${prevSha.slice(0, 12)})`}\` -> \`${release.tag} (${release.sha.slice(0, 12)})\``,
    `- patches upstream: ${list.patches.length}`,
    '',
    'The fingerprint scheme moved to v2 (options-aware). Old fingerprints are not',
    'comparable with the new ones, so the whole diff is meaningless — the ledger',
    're-baselined silently: statuses and notes are untouched, only the recorded',
    'version/sha moved. Content changes will be detected from this baseline on.',
    '',
    '_registry: `patches/hush/hush-map.json` — statuses: native / patch / pending / skip_',
  ].join('\n') + '\n'
}

main()
