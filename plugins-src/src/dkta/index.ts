// Don't kill the download! — port of the exteraGram plugin "shareui_dkta" (@shareui/@doctashare v1.0.0).
// Keeps file downloads running after you leave the chat: the stock loader lowers a running
// operation's priority to LOW when its chat closes and cancels operations whose owner fragment
// is gone; both behaviours are neutralised with two before-hooks that drop the call.
// Audit (porting guide §1.2): the original is pure JVM hooking — no network, no exec, no
// self-update, no telemetry. Class/field/method names are verified against stock Telegram
// sources (FileLoader.changePriority(int), FileLoadOperation.cancel()); the `parentObject`
// field of FileLoadOperation is an exteraGram addition and needs an on-device check — the
// hook degrades to a no-op (cancel passes through) when the field is missing, matching the
// original's try/except behaviour.

const FileLoader = xg.jvm.cls('org.telegram.messenger.FileLoader')
const FileLoadOperation = xg.jvm.cls('org.telegram.messenger.FileLoadOperation')

const PRIORITY_LOW = 0

// Keep the priority: when the chat closes the loader calls changePriority(LOW) to make the
// download yield; we swallow exactly that call, any other priority still goes through.
xg.xposed.hookAllOverloads(FileLoader, 'changePriority', {
  before(ctx) {
    if (ctx.args[0] === PRIORITY_LOW) ctx.setReturnValue(null)
  },
})

// Keep the operation alive: cancel() from a leaving fragment is dropped while the download
// itself has not been cancelled by the user (parentObject.loadingCancelled).
xg.xposed.hookAllOverloads(FileLoadOperation, 'cancel', {
  before(ctx) {
    const self = ctx.thisObject
    if (self === null) return
    try {
      const parent = self.getField('parentObject')
      if (parent !== null && !parent.getField('loadingCancelled')) ctx.setReturnValue(null)
    } catch {
    }
  },
})

// --- settings: a short explanation page; nothing to configure ---

const page = xg.ui.settingsPage({
  title: 'Don\u2019t kill the download!',
  items: () => [
    xg.ui.separator('Downloads keep running in the background after you leave the chat'),
    xg.ui.separator('Works for every file type; cancel it explicitly to stop one'),
  ],
})

xg.registerSettings(page)

console.log('dkta ready')

// (module marker: keeps this file’s scope isolated from other plugins)
export {}
