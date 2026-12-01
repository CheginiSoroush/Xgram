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
 *   1. updates .sync/hush-state.json (known head sha + per-patch fingerprints)
 *   2. updates patches/hush/hush-map.json (new upstream patches become "pending",
 *      content changes flag existing entries with needsReview)
 *   3. writes .sync/last-change.md, a human-readable changelog of the diff
 *   4. on CI (GITHUB_OUTPUT set) publishes step outputs for the workflow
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
  patches: Record<string, StatePatch>
}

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

function sha256(data: string): string {
  return createHash('sha256').update(data).digest('hex')
}

function fingerprintOf(patch: UpstreamPatch): string {
  // content identity: everything a port needs to re-check its work
  return sha256(JSON.stringify({
    description: patch.description ?? '',
    category: patch.category ?? '',
    dependencies: patch.dependencies ?? [],
  }))
}

function fetchUpstreamHead(): string {
  const out = execSync(`git ls-remote ${UPSTREAM_URL} HEAD`, { encoding: 'utf8' })
  const sha = out.trim().split(/\s+/)[0]
  if (!/^[0-9a-f]{40}$/.test(sha)) throw new Error(`unexpected ls-remote output: ${out.trim()}`)
  return sha
}

async function fetchPatchList(sha: string): Promise<UpstreamList> {
  const url = `${RAW_BASE}/${sha}/patches-list.json`
  const res = await fetch(url)
  if (!res.ok) throw new Error(`fetching patches-list.json at ${sha}: HTTP ${res.status}`)
  return await res.json() as UpstreamList
}

function loadState(): SyncState | null {
  try {
    return JSON.parse(fs.readFileSync(STATE_FILE, 'utf8')) as SyncState
  } catch {
    return null
  }
}

function loadMap(): MapFile {
  return JSON.parse(fs.readFileSync(MAP_FILE, 'utf8')) as MapFile
}

function writeOutputs(fields: Record<string, string>) {
  const out = process.env.GITHUB_OUTPUT
  if (!out) return
  const blob = Object.entries(fields).map(([k, v]) => `${k}=${v}`).join('\n') + '\n'
  fs.appendFileSync(out, blob)
}

function main() {
  const head = fetchUpstreamHead()
  const state = loadState()
  const prevSha = state?.sha ?? 'none'
  const unchanged = prevSha === head

  if (unchanged && !checkOnly) {
    console.log(`sync-hush: upstream unchanged at ${head.slice(0, 12)}; nothing to do`)
    writeOutputs({ changed: 'false', sha: head })
    return
  }

  const list = {
    version: '',
    patches: [] as UpstreamPatch[],
  } as UpstreamList & { version: string }

  // --check still needs the list to summarize; fetch it either way
  return Promise.resolve(fetchPatchList(head)).then((fetched) => {
    Object.assign(list, fetched)

    const upstreamFps = new Map<string, string>()
    for (const p of list.patches) upstreamFps.set(p.name, fingerprintOf(p))

    const prevFps = new Map(Object.entries(state?.patches ?? {}).map(([name, v]) => [name, v.fingerprint]))
    const added = [...upstreamFps.keys()].filter(n => !prevFps.has(n))
    const removed = [...prevFps.keys()].filter(n => !upstreamFps.has(n))
    const changed = [...upstreamFps.keys()].filter(n => prevFps.has(n) && prevFps.get(n) !== upstreamFps.get(n))

    if (checkOnly) {
      report(prevSha, head, list, added, removed, changed)
      writeOutputs({ changed: String(added.length + removed.length + changed.length > 0), sha: head })
      return
    }

    // 1. state
    const patches: Record<string, StatePatch> = {}
    for (const [name, fp] of upstreamFps) patches[name] = { fingerprint: fp }
    const next: SyncState = {
      upstream: UPSTREAM_REPO,
      sha: head,
      version: list.version,
      syncedAt: new Date().toISOString(),
      patches,
    }
    fs.mkdirSync(path.dirname(STATE_FILE), { recursive: true })
    fs.writeFileSync(STATE_FILE, JSON.stringify(next, null, 2) + '\n')

    // 2. registry
    const map = loadMap()
    map.upstreamVersion = list.version
    map.updatedAt = new Date().toISOString().slice(0, 10)
    const byName = new Map(map.patches.map(p => [p.name, p]))

    for (const name of added) {
      const up = list.patches.find(p => p.name === name)!
      if (byName.has(name)) {
        // re-appeared upstream: restore as pending unless it is already handled
        const entry = byName.get(name)!
        if (entry.status === 'removed-upstream') entry.status = 'pending'
        entry.category = up.category ?? entry.category
        entry.note = 're-added upstream; waiting to be ported'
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
      entry.note = 'removed from upstream on ' + head.slice(0, 12)
    }
    for (const name of changed) {
      const entry = byName.get(name)
      if (!entry) continue
      if (entry.status === 'native' || entry.status === 'patch') {
        entry.needsReview = true
        entry.note = `${entry.note ?? ''} upstream changed (${list.version}); re-check the port`.trim()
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
    fs.mkdirSync(path.dirname(MAP_FILE), { recursive: true })
    fs.writeFileSync(MAP_FILE, JSON.stringify(map, null, 2) + '\n')

    // 3. changelog for the tracking issue
    const md = changeMarkdown(prevSha, head, list, added, removed, changed)
    fs.writeFileSync(CHANGE_FILE, md)

    report(prevSha, head, list, added, removed, changed)
    writeOutputs({
      changed: String(added.length + removed.length + changed.length > 0),
      sha: head,
      prevSha,
      version: list.version,
      added: added.length ? added.join(', ') : '',
      removed: removed.length ? removed.join(', ') : '',
      changedPatches: changed.length ? changed.join(', ') : '',
    })
  })
}

function report(
  prevSha: string,
  head: string,
  list: UpstreamList,
  added: string[],
  removed: string[],
  changed: string[],
) {
  console.log(`sync-hush: upstream ${prevSha === 'none' ? '(first check)' : prevSha.slice(0, 12)} -> ${head.slice(0, 12)} (${list.version})`)
  console.log(`  patches upstream: ${list.patches.length}`)
  console.log(`  new: ${added.length}${added.length ? ' -> ' + added.join(', ') : ''}`)
  console.log(`  removed: ${removed.length}${removed.length ? ' -> ' + removed.join(', ') : ''}`)
  console.log(`  changed: ${changed.length}${changed.length ? ' -> ' + changed.join(', ') : ''}`)
}

function changeMarkdown(
  prevSha: string,
  head: string,
  list: UpstreamList,
  added: string[],
  removed: string[],
  changed: string[],
): string {
  const lines = [
    `## HushTelegram upstream changed`,
    '',
    `- upstream: [${UPSTREAM_REPO}](${UPSTREAM_URL.replace('.git', '')})`,
    `- head: \`${prevSha === 'none' ? 'first check' : prevSha.slice(0, 12)}\` -> \`${head.slice(0, 12)}\``,
    `- bundle version: ${list.version}`,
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
  lines.push('_registry: `patches/hush/hush-map.json` — statuses: native / patch / pending / skip_')
  return lines.join('\n') + '\n'
}

main()
