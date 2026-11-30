// ==XgPlugin==
// @name         update intercept test
// @description  asserts xg.interceptUpdate narrows to its constructor list, rewrites in place and that a 'drop' verdict is what the host is actually told
// @grant        interceptUpdate(updateNewMessage,updateEditMessage)
// ==/XgPlugin==

check('interceptUpdate exists', typeof xg.interceptUpdate === 'function')
check('the observation form is still its own api', typeof xg.onUpdate === 'function')

const disposer = xg.interceptUpdate('updateNewMessage', () => 'deliver')
check('registering hands back a disposer', typeof disposer === 'function')
disposer()
disposer()
pass('disposing twice is a no-op')

// @ts-expect-error
expectThrow('a middleware has to be a function', TypeError, () => xg.interceptUpdate('updateNewMessage', 'not a callback'))
expectThrow('a constructor outside the grant is refused', 'not-granted', () => xg.interceptUpdate('updateDeleteMessages', () => 'deliver'))

let neverRan = 0
xg.interceptUpdate('updateNewMessage', () => { neverRan += 1; return 'drop' })()

// the harness pushes two updateNewMessage (the second asking to be dropped) and one
// updateEditMessage, then hands back the verdicts the host recorded

const seen = []
// read back off `update`, not the local, so deleting the rewrite is visible
const rewritten = []

xg.interceptUpdate(['updateNewMessage', 'updateEditMessage'], ({ update, account }) => {
  const arrived = update.message.message
  seen.push({
    type: update._,
    id: update.message.id,
    text: arrived,
    account: typeof account === 'object' && account !== null && typeof account.id === 'number',
  })
  if (arrived === 'drop me') return 'drop'
  update.message.message = `[${arrived}]`
  rewritten.push(update.message.message)
  return 'deliver'
})

globalThis.__report = (verdicts) => {
  check('the disposed middleware never ran', neverRan === 0, String(neverRan))
  check('every named update reached the middleware', seen.length === 3, String(seen.length))
  check('the account handle comes with it', seen.every(s => s.account))
  check(
    'both constructors reach the wide registration',
    seen.map(s => s.type).join(',') === 'updateNewMessage,updateNewMessage,updateEditMessage',
    seen.map(s => s.type).join(','),
  )
  check('a middleware is handed the update as it arrived', seen[0].text === 'hi', seen[0].text)
  check('a rewrite is what the update reads back as afterwards', rewritten.join(',') === '[hi],[edited]', rewritten.join(','))

  check('the host got one verdict per dispatch', verdicts.length === 3, JSON.stringify(verdicts))
  check('an ordinary update is delivered', verdicts[0][0] === 1 && verdicts[0][1] === true, JSON.stringify(verdicts[0]))
  check('a dropped update is reported as dropped', verdicts[1][0] === 2 && verdicts[1][1] === false, JSON.stringify(verdicts[1]))
  check('a drop does not spill onto the next update', verdicts[2][1] === true, JSON.stringify(verdicts[2]))

  console.log('update intercept test done')
}
