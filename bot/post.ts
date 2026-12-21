import { fetchRelease, postRelease } from './release'
import { setMeta } from './db'
import { CHANNEL } from './texts'

const rel = await fetchRelease()
if (!rel) {
  console.error('[post] could not fetch latest release')
  process.exit(1)
}
console.log(`[post] latest release: ${rel.tag} (${rel.assets.length} apk assets)`)
await postRelease(rel, (m) => console.log(`[post] ${m}`))
setMeta('last_posted_tag', rel.tag)
// xgram: postRelease posts notes with download links only (no file uploads since the
// links-only change) and returns nothing — the old "uploaded N" line read properties off
// undefined and crashed the script after its side effects were done
console.log(`[post] done — posted notes with download links, channel ${CHANNEL}`)
process.exit(0)
