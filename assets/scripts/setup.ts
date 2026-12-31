import fs from 'node:fs/promises'
import { join } from 'node:path'
import { $ } from 'zx'
import { worktreeDir as defaultWorktreeDir, ICON_SETS, loadIconPack, patchesDir, rootDir } from './config.js'
import { generateGrants } from './generate-grants.js'
import { generateTl } from './generate-tl.js'
import {
  applySubmodulePatches,
  cd,
  cloneUpstream,
  configureGitLineEndings,
  ensureDir,
  ensureGitExclude,
  ensureUpstreamRemote,
  getAllPatchNames,
  getAppliedPatchNames,
  hasGitRepo,
  hasLocalBranch,
  hasStgitStack,
  linkForkSource,
  patchNameFromSeriesEntry,
  prepareVendoredCrates,
  readPinnedUpstreamCommit,
  readSeries,
  step,
  success,
  syncSubmodules,
  warn,
} from './lib.js'
import { svgBodyToVectorDrawable } from './svg-to-vector.js'

const BRANCH = 'xgram'
const args = process.argv.slice(2)
const force = args.includes('--force')
const ci = args.includes('--ci')
const noSubmodules = args.includes('--no-submodules')
const pluginless = args.includes('--pluginless')
const worktreeDir = pluginless ? join(rootDir, 'worktree-pluginless') : defaultWorktreeDir
const excludedSubmodules = pluginless ? ['TMessagesProj_App/jni/lsplant'] : []

const seriesPath = (entry: string) => join(patchesDir, entry).replaceAll('\\', '/')

function sameOrder(actual: string[], expected: string[]) {
  return actual.length === expected.length && actual.every((value, index) => value === expected[index])
}

async function ensureWorktree(commit: string) {
  if (!hasGitRepo(worktreeDir)) {
    await cloneUpstream(worktreeDir, commit)
    return
  }
  step(`Reusing existing checkout in ${worktreeDir}`)
  await configureGitLineEndings(worktreeDir)
  await ensureUpstreamRemote(worktreeDir)
}

async function ensureBranch(commit: string) {
  const repo = cd(worktreeDir)
  const existed = await hasLocalBranch(worktreeDir, BRANCH)

  if (existed) {
    step(`Checking out ${BRANCH}`)
    await repo`git checkout ${BRANCH}`
  } else {
    step(`Creating local work branch at ${commit}`)
    await repo`git checkout -B ${BRANCH} ${commit}`
  }

  return existed
}

async function assertCleanWorktree(action: string) {
  const repo = cd(worktreeDir)
  const dirty = (await repo`git status --porcelain`).stdout.trim()
  if (dirty) {
    throw new Error(`Refusing to ${action}: worktree is dirty: ${dirty}`)
  }
}

async function ensureStgitStack(commit: string, branchExisted: boolean, force: boolean) {
  const repo = cd(worktreeDir)
  await repo`git config stgit.namelength 120`
  await repo`git config commit.gpgsign false`
  await repo`git config tag.gpgsign false`
  // stg checks the worktree on every op; scanning every submodule for dirty content dominates that
  await repo`git config diff.ignoreSubmodules dirty`
  await repo`git config core.untrackedCache true`

  if (await hasStgitStack(worktreeDir, BRANCH)) {
    step('Stgit stack already initialized')
    // reconcile metadata in case the branch was moved by a plain git op
    if (force) await repo`stg repair`
    return
  }

  if (branchExisted) {
    const head = (await repo`git rev-parse HEAD`).stdout.trim()
    if (head !== commit) {
      if (!force) {
        throw new Error(
          `Branch ${BRANCH} exists without StGit metadata and is not at ${commit} (re-run with --force to reset it)`,
        )
      }
      await assertCleanWorktree(`reset ${BRANCH}`)
      step(`Resetting ${BRANCH} to ${commit}`)
      await repo`git reset --hard ${commit}`
    }
  }

  step('Initializing stgit')
  await repo`stg init`
}

async function generateIconDrawables(repoDir: string) {
  const outDir = join(repoDir, 'TMessagesProj/src/main/res/drawable')
  await ensureDir(outDir)
  let dirty = false
  for (const [prefix, { options, icons, filePrefix }] of Object.entries(ICON_SETS)) {
    const pack = loadIconPack(prefix)
    for (const name of icons) {
      const icon = pack.icons[name]
      if (!icon) throw new Error(`Icon not found: ${prefix}:${name}`)

      const xml = svgBodyToVectorDrawable(icon.body, icon.width ?? pack.width ?? 16, icon.height ?? pack.height ?? 16, options)
      const fileName = `${filePrefix ?? `xg_${prefix.replaceAll('-', '_')}`}_${name.replaceAll('-', '_')}.xml`
      const absPath = join(outDir, fileName)
      const stat = await fs.lstat(absPath).catch(() => null)

      if (stat?.isSymbolicLink()) {
        await fs.unlink(absPath)
      }

      const current = stat?.isFile() ? await fs.readFile(absPath, 'utf8').catch(() => null) : null
      if (current !== xml) {
        step(`Generating ${fileName}`)
        await fs.writeFile(absPath, xml)
        dirty = true
      }
      await ensureGitExclude(repoDir, `TMessagesProj/src/main/res/drawable/${fileName}`)
    }
  }
  return dirty
}

async function writeExcludedFile(name: string, contents: string) {
  await ensureGitExclude(worktreeDir, name)
  const target = join(worktreeDir, name)
  if (await fs.readFile(target, 'utf8').catch(() => null) === contents) return false
  await fs.writeFile(target, contents)
  return true
}

async function ensureAdGuardFilter() {
  // AdGuard URL Tracking filter (list 17). Bundled as an asset; gitignored.
  const target = join(rootDir, 'src/res/assets/adguard_url_tracking.txt')
  if (await fs.stat(target).then(() => true, () => false)) return
  const url = 'https://filters.adtidy.org/android/filters/17.txt'
  step(`Downloading AdGuard URL Tracking filter -> ${target}`)
  const res = await fetch(url)
  if (!res.ok) throw new Error(`Failed to download ${url}: ${res.status} ${res.statusText}`)
  await ensureDir(join(rootDir, 'src/res/assets'))
  await fs.writeFile(target, await res.text())
}

async function importSeries(seriesEntries: string[]) {
  const repo = cd(worktreeDir)
  await repo`git config core.autocrlf false`
  for (const entry of seriesEntries) {
    const patchName = patchNameFromSeriesEntry(entry)
    step(`Importing ${entry} as ${patchName}`)
    await repo`stg import --3way -n ${patchName} ${seriesPath(entry)}`
  }
}

function isPrefix(prefix: string[], full: string[]) {
  return prefix.length <= full.length && prefix.every((name, i) => name === full[i])
}

async function isStackOnCommit(commit: string) {
  const base = (await cd(worktreeDir)`stg id {base}`).stdout.trim()
  return base.startsWith(commit)
}

async function ensurePatches(expected: string[], seriesEntries: string[], commit: string) {
  const repo = cd(worktreeDir)
  const existing = await getAllPatchNames(worktreeDir)
  if (!await isStackOnCommit(commit)) {
    throw new Error(`Stack base is not the pinned upstream ${commit} (use --force to reset)`)
  }

  if (existing.length === 0) {
    await importSeries(seriesEntries)
  } else if (sameOrder(existing, expected)) {
    // up to date
  } else if (isPrefix(existing, expected)) {
    const applied = await getAppliedPatchNames(worktreeDir)
    if (!sameOrder(applied, existing)) {
      step('Pushing existing patches before import')
      await repo`stg push -a`
    }
    await importSeries(seriesEntries.slice(existing.length))
  } else {
    throw new Error('Existing StGit stack diverges from series (use --force to reset)')
  }

  const applied = await getAppliedPatchNames(worktreeDir)
  if (!sameOrder(applied, expected)) {
    step('Pushing remaining patches')
    await repo`stg push -a`
  }
}

async function forceReimportPatches(seriesEntries: string[], commit: string) {
  const repo = cd(worktreeDir)

  await assertCleanWorktree('force-reimport')

  const existing = await getAllPatchNames(worktreeDir)
  const applied = await getAppliedPatchNames(worktreeDir)

  if (applied.length > 0) {
    step(`Popping ${existing.length} patch(es)`)
    await repo`stg pop -a`
  }
  for (const name of existing.reverse()) {
    step(`Deleting ${name}`)
    await repo`stg delete ${name}`
  }

  if (!await isStackOnCommit(commit)) {
    const known = await $({ cwd: worktreeDir, nothrow: true })`git cat-file -e ${commit}^{commit}`
    if (known.exitCode !== 0) {
      step(`Fetching upstream ${commit}`)
      await repo`git fetch upstream ${commit}`
    }
    step(`Moving stack base to ${commit}`)
    await repo`stg rebase ${commit}`
  }

  await importSeries(seriesEntries)
}

const commit = await readPinnedUpstreamCommit()
// patches that touch classes excluded from the pluginless source set (helpers/plugins/**):
// they must not land in the pluginless worktree or the java side cannot resolve them
const pluginsOnlySeriesEntries = ['feature/plugins.patch', 'feature/plugin-web-tab-strip.patch',
  // stage D view hooks: the listeners call `PluginHooks` from helpers/plugins/** (xg.ui.hooks)
  'hooks/ui-hooks-selection.patch', 'hooks/ui-hooks-search.patch', 'hooks/ui-hooks-share.patch',
  'hooks/ui-hooks-loader.patch', 'hooks/ui-hooks-cursor.patch']
const seriesEntries = (await readSeries()).filter(entry => !pluginless || !pluginsOnlySeriesEntries.includes(entry))

if (pluginless) {
  // xgram: the exclusion list above must stay exhaustive — a future patch referencing the plugin
  // surface would land in the pluginless tree and break only its java build, so fail loudly here.
  // xg-build-support is allowed: it injects helpers/plugins/** itself and the build excludes that
  // source set (this is the wiring, not a reference into it)
  const pluginSurface = /PluginHooks|helpers\.plugins|helpers\/plugins/
  const wiringOk = new Set(['xgram/xg-build-support.patch'])
  const leaked: string[] = []
  for (const entry of seriesEntries) {
    if (!wiringOk.has(entry) && pluginSurface.test(await fs.readFile(seriesPath(entry), 'utf8'))) leaked.push(entry)
  }
  if (leaked.length > 0) {
    throw new Error(`pluginless build: patches referencing the plugin surface must join pluginsOnlySeriesEntries in setup.ts: ${leaked.join(', ')}`)
  }
}

if (ci) {
  if (hasGitRepo(worktreeDir)) {
    throw new Error(`--ci needs a fresh worktree (${worktreeDir} already exists)`)
  }
  await cloneUpstream(worktreeDir, commit, true)
  const repo = cd(worktreeDir)
  for (const entry of seriesEntries) {
    step(`Applying ${entry}`)
    await repo`git apply --index --allow-empty ${seriesPath(entry)}`
  }
} else {
  await ensureWorktree(commit)
  const branchExisted = await ensureBranch(commit)
  await ensureStgitStack(commit, branchExisted, force)
  if (force) {
    await forceReimportPatches(seriesEntries, commit)
  } else {
    await ensurePatches(seriesEntries.map(patchNameFromSeriesEntry), seriesEntries, commit)
  }
}

const configuredBuild = await writeExcludedFile('xg-build.properties', `xg.pluginless=${pluginless}\n`)
const taggedCache = await writeExcludedFile('CACHEDIR.TAG', [
  'Signature: 8a477f597d28d172789f06886806bc55',
  '# This file is a cache directory tag created by xgram setup.',
  '# For information about cache directory tags, see:',
  '#\thttps://bford.info/cachedir/',
  '',
].join('\n'))
const syncedSubmodules = noSubmodules ? false : await syncSubmodules(worktreeDir, excludedSubmodules, ci)
const patchedSubmodules = noSubmodules ? false : await applySubmodulePatches(worktreeDir, excludedSubmodules)
const vendoredCrates = await prepareVendoredCrates()
await ensureAdGuardFilter()
await ensureGitExclude(worktreeDir, '.kotlin')
await ensureGitExclude(worktreeDir, '.cxx')
if (!pluginless) await cd(worktreeDir)`git config submodule.TMessagesProj_App/jni/lsplant.ignore dirty`
await cd(worktreeDir)`git config submodule.TMessagesProj/jni/wallet-engine.ignore dirty`
const linkedAny = await linkForkSource(worktreeDir, pluginless)
const generatedAny = await generateIconDrawables(worktreeDir)
// xgram: upstream 13.5.0 replaced the hand-written TL classes with build-time codegen
// (TMessagesProj/src/main/tlgen + the buildSrc tlgen plugin reading TMessagesProj_AppTests/tlscheme
// dumps). generate-tl still parses the legacy java sources, which now hold almost nothing, so it
// would fail its sanity floors on every setup. Until it learns the tlscheme dumps, skip it and
// keep the committed sdk tables instead of failing the whole setup.
const tlgenCodegen = await fs.stat(join(worktreeDir, 'TMessagesProj/src/main/tlgen/README.md')).catch(() => null)
let generatedTl = false
if (!pluginless) {
  if (tlgenCodegen) {
    warn('generate-tl skipped: upstream 13.5.0 generates the TL classes at build time (src/main/tlgen); the committed sdk tables are shipped as-is until generate-tl learns the tlscheme dumps')
  } else {
    generatedTl = await generateTl()
  }
}
const generatedGrants = pluginless ? false : await generateGrants()
success(configuredBuild || taggedCache || linkedAny || generatedAny || generatedTl || generatedGrants || syncedSubmodules || patchedSubmodules || vendoredCrates ? 'Setup complete' : 'Up to date')
