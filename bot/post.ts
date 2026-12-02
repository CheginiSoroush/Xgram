import { fetchRelease, postRelease } from './release'
import { setMeta } from './db'
import { CHANNEL } from './texts'

const rel = await fetchRelease()
if (!rel) {
  console.error('[post] could not fetch latest release')
  process.exit(1)
}
console.log(`[post] latest release: ${rel.tag} (${rel.assets.length} apk assets)`)
const res = await postRelease(rel, (m) => console.log(`[post] ${m}`))
setMeta('last_posted_tag', rel.tag)
console.log(`[post] done — uploaded ${res.ok.length}, skipped ${res.skipped.length}, channel ${CHANNEL}`)
process.exit(0)
