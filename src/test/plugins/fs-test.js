// ==XgPlugin==
// @name         fs test
// @description  asserts xg.fs: the scoped directory, path normalization before containment, the quota
// @grant        fs(64kb)
// ==/XgPlugin==

const text = new TextDecoder()
const bytes = new TextEncoder()

function main() {
  for (const name of xg.fs.readdir('.')) xg.fs.rm(name, { recursive: true })
  check('the directory starts empty', xg.fs.readdir('.').length === 0 && xg.fs.usage() === 0)

  xg.fs.write('notes.txt', bytes.encode('hello'))
  check('a file reads back', text.decode(xg.fs.read('notes.txt')) === 'hello', text.decode(xg.fs.read('notes.txt')))
  xg.fs.append('notes.txt', bytes.encode(' world'))
  check('append adds to the end', text.decode(xg.fs.read('notes.txt')) === 'hello world')
  xg.fs.append('fresh.txt', bytes.encode('made by append'))
  check('append creates what is missing', text.decode(xg.fs.read('fresh.txt')) === 'made by append')

  const raw = xg.fs.read('notes.txt')
  check('read hands back bytes', raw instanceof Uint8Array && raw.length === 11, raw.length)

  xg.fs.write('blob.bin', new Blob(['abc', new Uint8Array([100, 101]), 'f']))
  xg.fs.append('blob.bin', new Blob(['!']))
  check('a Blob writes and appends as its content', text.decode(xg.fs.read('blob.bin')) === 'abcdef!', text.decode(xg.fs.read('blob.bin')))
  xg.fs.write('slice.bin', new Blob(['0123456789']).slice(3, 6))
  check('and a slice writes its own range', text.decode(xg.fs.read('slice.bin')) === '345')

  const dead = new Blob(['gone'])
  dead.dispose()
  expectThrow('a disposed Blob cannot be written', 'handle-expired', () => xg.fs.write('dead.bin', dead))
  check('and nothing was left behind', !xg.fs.exists('dead.bin'))

  // @ts-expect-error
  expectThrow('a string is not content', TypeError, () => xg.fs.write('x', 'a string'))
  // @ts-expect-error
  expectThrow('nor is an array', TypeError, () => xg.fs.write('x', [1, 2, 3]))

  xg.fs.mkdir('a/b/c')
  check('mkdir makes parents too', xg.fs.stat('a/b').isDirectory)
  xg.fs.write('a/b/c/two.txt', bytes.encode('2'))
  xg.fs.write('a/b/c/one.txt', bytes.encode('1'))
  xg.fs.mkdir('a/b/c/d')
  const listed = JSON.stringify(xg.fs.readdir('a/b/c'))
  check('readdir gives names, sorted, without . or ..', listed === '["d","one.txt","two.txt"]', listed)

  const stat = xg.fs.stat('a/b/c/one.txt')
  check('stat tells a file from a directory', stat.isFile && !stat.isDirectory && stat.size === 1, stat.size)
  check('and carries times', stat.mtime > 0 && stat.ctime > 0, `${stat.mtime}/${stat.ctime}`)
  check('a directory says so', xg.fs.stat('a/b').isDirectory && !xg.fs.stat('a/b').isFile)

  expectThrow('a directory is not a file', TypeError, () => xg.fs.read('a/b'))
  expectThrow('removing a directory needs the flag', TypeError, () => xg.fs.rm('a'))
  xg.fs.rm('a', { recursive: true })
  check('and with it the whole tree goes', !xg.fs.exists('a'))
  xg.fs.rm('a')
  xg.fs.rm('never-existed')
  pass('rm is idempotent')

  xg.fs.copy('notes.txt', 'copy.txt')
  check('copy leaves both', xg.fs.exists('notes.txt') && text.decode(xg.fs.read('copy.txt')) === 'hello world')
  xg.fs.move('copy.txt', 'moved.txt')
  check('move leaves one', !xg.fs.exists('copy.txt') && text.decode(xg.fs.read('moved.txt')) === 'hello world')
  expectThrow('copying what is not there is not-found', 'not-found', () => xg.fs.copy('nope.txt', 'x.txt'))
  expectThrow('moving what is not there is not-found', 'not-found', () => xg.fs.move('nope.txt', 'x.txt'))
  expectThrow('reading what is not there is not-found', 'not-found', () => xg.fs.read('nope.txt'))
  expectThrow('stat on what is not there is not-found', 'not-found', () => xg.fs.stat('nope.txt'))
  check('exists answers instead of throwing', xg.fs.exists('nope.txt') === false)

  xg.fs.mkdir('deep')
  xg.fs.write('deep/x.txt', bytes.encode('deep'))
  check("'..' that comes back resolves", text.decode(xg.fs.read('deep/../deep/x.txt')) === 'deep')
  check('doubled separators collapse', text.decode(xg.fs.read('deep//x.txt')) === 'deep')
  check("'.' segments collapse", text.decode(xg.fs.read('./deep/./x.txt')) === 'deep')

  for (const escape of ['../outside.txt', 'deep/../../outside.txt', '../../etc/hosts', 'deep/../deep/../../x']) {
    expectThrow(`'${escape}' cannot leave the directory`, 'not-granted', () => xg.fs.read(escape))
  }
  expectThrow('and neither can a write', 'not-granted', () => xg.fs.write('../outside.txt', bytes.encode('x')))
  expectThrow('nor a copy out', 'not-granted', () => xg.fs.copy('notes.txt', '../outside.txt'))
  expectThrow('nor a move out', 'not-granted', () => xg.fs.move('notes.txt', '../outside.txt'))
  expectThrow('nor an exists, which would be an oracle by itself', 'not-granted', () => xg.fs.exists('../'))

  for (const absolute of ['/etc/hosts', '/data/data/org.telegram.messenger/databases/cache4.db', '/']) {
    expectThrow(`'${absolute}' is refused as absolute`, 'not-granted', () => xg.fs.read(absolute))
  }

  expectThrow('an empty path names nothing', TypeError, () => xg.fs.read(''))
  expectThrow('and neither does one with a NUL', TypeError, () => xg.fs.read('a\u0000b'))
  expectThrow('the directory itself cannot be removed', TypeError, () => xg.fs.rm('.', { recursive: true }))
  check('so it is still there', xg.fs.stat('.').isDirectory)

  const quota = xg.fs.quota()
  check('quota is what the manifest asked for', quota === 64 * 1024, quota)
  const before = xg.fs.usage()
  check('usage counts what is stored', before > 0 && before < quota, `${before}/${quota}`)

  xg.fs.write('sized.bin', new Uint8Array(1000))
  check('and follows a write', xg.fs.usage() === before + 1000, xg.fs.usage())
  xg.fs.write('sized.bin', new Uint8Array(10))
  check('a rewrite is charged for its difference', xg.fs.usage() === before + 10, xg.fs.usage())
  xg.fs.rm('sized.bin')
  check('and a remove gives it back', xg.fs.usage() === before, xg.fs.usage())

  let quotaError
  try {
    xg.fs.write('huge.bin', new Uint8Array(quota + 1))
  } catch (e) {
    quotaError = e
  }
  check('a write past the cap is refused', quotaError instanceof xg.PluginError && quotaError.code === 'quota-exceeded', `${quotaError}`)
  check('having written nothing', !xg.fs.exists('huge.bin') && xg.fs.usage() === before, xg.fs.usage())
  check('and it names the numbers', quotaError.usage === before + quota + 1 && quotaError.quota === quota, `${quotaError.usage}/${quotaError.quota}`)

  expectThrow('an append past the cap is refused too', 'quota-exceeded', () => {
    xg.fs.append('notes.txt', new Uint8Array(quota))
  })
  check('and appended nothing', xg.fs.stat('notes.txt').size === 11, xg.fs.stat('notes.txt').size)

  // absolute paths outside the plugin root: refused on the string, `fs` buys none of them
  for (const call of [() => xg.android.getPluginsDir(), () => xg.android.getCacheDir(), () => xg.android.getMediaDir('images')]) {
    expectThrow('an app directory needs unsafe.fs', 'not-granted', call)
  }

  const marker = String(Date.now())
  xg.fs.write('marker.txt', bytes.encode(marker))
  check('what was written stays written', text.decode(xg.fs.read('marker.txt')) === marker)
  check('and shows up in the listing', xg.fs.readdir('.').includes('marker.txt'), JSON.stringify(xg.fs.readdir('.')))
}

try {
  main()
  console.log('fs test done')
} catch (e) {
  fail('fs test', (e && e.stack) || String(e))
}
