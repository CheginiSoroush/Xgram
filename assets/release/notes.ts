import fs from 'node:fs/promises'
import { join, resolve } from 'node:path'
import { changelogsDir, commitLines, emptySections, flat, GROUP_TITLE, GROUPS, parseChangelog, stripLinks, type Commit, type Lang, type Sections, type Track } from './lib'

/**
 * Builds `release-notes.json` for a build.
 *   beta    - the commit list since the previous build, English
 *   release - hand-written `changelogs/<buildDate>.md` (the draft when the dated file is missing),
 *             commit list only as a warned fallback
 *
 * Usage: bun assets/release/notes.ts [out dir]   (reads build-info.json, PRERELEASE=true for beta)
 */

interface BuildInfo { buildDate?: string, commits?: Commit[] }

const outDir = resolve(process.argv[2] ?? 'out')
const info: BuildInfo = JSON.parse(await fs.readFile(join(outDir, 'build-info.json'), 'utf8'))
const track: Track = process.env.PRERELEASE === 'true' ? 'beta' : 'release'
const lines = commitLines(info.commits ?? [])

async function readChangelog(): Promise<Sections | null> {
  // the changelog run and the CI build can straddle UTC midnight: the run stamps the file with
  // its own UTC date, so a build after midnight finds no file for its own date and an already
  // reset (empty) draft - fall back to the newest dated changelog at or before the build date
  const candidates = [info.buildDate, 'unreleased', ...(await datedChangelogsBefore(info.buildDate))]
  for (const name of candidates) {
    if (!name) continue
    try {
      const found = parseChangelog(await fs.readFile(join(changelogsDir, `${name}.md`), 'utf8'))
      if (flat(found.fa).length || flat(found.en).length) {
        console.log(`notes: using changelogs/${name}.md`)
        return found
      }
    } catch {}
  }
  return null
}

async function datedChangelogsBefore(date: string | undefined): Promise<string[]> {
  if (!date) return []
  try {
    const entries = await fs.readdir(changelogsDir)
    return entries
      .filter(name => /^\d{8}\.md$/.test(name) && name.slice(0, 8) <= date)
      .sort()
      .reverse()
      .map(name => name.slice(0, 8))
  } catch {
    return []
  }
}

/** Markdown for GitHub and the site: bullets, with group headings only when a language uses more than new. */
function markdown(s: Sections[Lang], lang: Lang, links: boolean): string {
  const used = GROUPS.filter(g => s[g].length)
  const text = (b: string) => (links ? b : stripLinks(b))
  if (used.length <= 1 && used[0] !== 'fixed' && used[0] !== 'removed') return s.new.map(b => `- ${text(b)}`).join('\n')
  return used.map(g => `**${GROUP_TITLE[lang][g]}**\n${s[g].map(b => `- ${text(b)}`).join('\n')}`).join('\n\n')
}

// codepoint-aware cut (Array.from splits astral pairs): a UTF-16 slice mid-surrogate would ship a
// replacement character to the site card
const card = (bullets: string[]) => ({ headline: '', highlights: [], fixes: bullets.slice(0, 8).map(b => Array.from(stripLinks(b).replace(/[*_`]/g, '')).slice(0, 80).join('')) })

let sections = track === 'release' ? await readChangelog() : null
if (track === 'release' && !sections) {
  console.warn('notes: no changelog with bullets for this build, falling back to the commit list')
  sections = emptySections()
  sections.fa.new = lines
  sections.en.new = lines
}
sections ??= emptySections()
if (!flat(sections.fa).length) sections.fa = sections.en
if (!flat(sections.en).length) sections.en = sections.fa

const notes = {
  track,
  commits: lines,
  fa: sections.fa,
  en: sections.en,
  md: { fa: markdown(sections.fa, 'fa', false), en: markdown(sections.en, 'en', false) },
  site: { en: card(flat(sections.en)), fa: card(flat(sections.fa)) },
}

await fs.mkdir(outDir, { recursive: true })
await fs.writeFile(join(outDir, 'release-notes.json'), JSON.stringify(notes, null, 2))
console.log(JSON.stringify(notes, null, 2))
