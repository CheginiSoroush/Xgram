# UI

Most of the time, plugins don't need to manually manage Android views directly.
Instead, Xgram provides a declarative UI layer, keeping the plugin UI consistent
with the rest of the app

Most of these don't require any grants.

## Elements and icons are values

There are three main building blocks for the UI:
- `UIElement` - an opaque descriptor of a widget, such as a button or a switch
- `UIIcon` - an opaque descriptor of an icon, such as a built-in one or a custom SVG
- `UIPage` - an actual custom page

Most of these can be built with the `xg.ui.*` and `xg.icons.*` functions respectively.

## Settings pages

A settings page is a title plus an `items` function that returns the rows to show:

```ts
let enabled = false
let mode = 0

const page /* UIPage */ = xg.ui.settingsPage({
  title: 'Dog',
  items: () => [
    xg.ui.header('General'), // UIElement
    xg.ui.check({
      id: 'enabled',
      text: 'Show the dog',
      icon: xg.icons.common('check'), // UIIcon
      checked: enabled,
      onChange: (checked) => {
        enabled = checked
      },
    }), // UIElement
    xg.ui.select({
      id: 'mode',
      text: 'Mode',
      items: ['Small', 'Large'],
      selected: mode,
      onChange: (index) => {
        mode = index
      },
    }), // UIElement
    xg.ui.separator('Changes apply right away'), // UIElement
  ],
})

xg.registerSettings(page)
```

### How rendering works

The pages are declarative - `items()` function, returning `UIElement[]`.
You can think of it as a very simplified React.

The `items()` function is called to build the UI when:
- the page opens
- the user interacts with the UI
- you explicitly call `page.invalidate()`

Since the UI automatically invalidates after interactions, you only really need `invalidate()`
when the state changes from outside the page, for example after a timer or a network request.

**Controls do not hold their own state.** Think of it as "controlled" inputs in React.
For example, a switch value shows whatever `checked` the last `items()` returned.
If `onChange` does not store the new value, the switch flips back on the next render.

> Note: a subtle exception to this is `xg.ui.slider`: re-running `items()` on every change
> would be too expensive, so the new value is only reported on release.

If `items()` throws, the error goes to the plugin log and the page keeps its last good render.

### Row identity

Every row in the page has an `id`, used to identify it across renders.
Think of it as a `key` in React.

In simple cases, you don't really need row IDs, and it is automatically derived from other parameters
(namely, row type + text + occurrence index). However, when you have dynamic rows (e.g. a section only visible when a switch is on), it is highly recommended to use explicit `id`-s for them to properly match.

### Available elements

| Function | Description |
| --- | --- |
| `header(text)` | Section title. |
| `button` | A simple button row, optionally with a subtitle, icon and value (shown on the trailing side) |
| `check` | A `button` with a switch on the trailing side |
| `select` | A `button` with `<select>` semantics - on tap, a selection menu (or a dialog) is shown |
| `slider` | A slider with an optional title, value formatter and reset button. As mentioned above, `onChange` is only fired on release, to avoid too many re-renders |
| `separator(text?)` | A divider with optional footer text. |

See [elements.md](elements.md) for screenshots of every element, menus and dialogs.

### Menus

Every callback on a row gets a `UIAnchor` as its last argument, allowing you to open a popup menu
next to the row, using `anchor.openMenu(items)`:

```ts
// contrived example, in real code you would use `xg.ui.select`
xg.ui.button({
  id: 'size',
  text: 'Size',
  onClick: (anchor) => {
    anchor.openMenu([
      { text: 'Small', onClick: () => console.log('small') },
      { text: 'Large', onClick: () => console.log('large') },
      'separator',
      { text: 'Reset', danger: true, onClick: () => console.log('reset') },
    ])
  },
})
```

`'separator'` draws a gap between the items.

### Opening pages

`xg.ui.openPage(page)` opens one of your pages. `openPage` also takes a stock target:

```ts
xg.ui.openPage({ type: 'chat', dialogId: 777000 })
xg.ui.openPage({ type: 'settings' })
```

- `account` defaults to the active account.
- `chat` and `profile` need the dialog to be known to the app, or they throw `not-found`.
- Secret chats are refused with `forbidden`.
- `topicId` is only valid for `chat`.


### Page lifetime

A page lives until you call `page.dispose()`, the reference is GC-ed, or the plugin unloads.
As long as the page is live, you can open it using `xg.ui.openPage`.

For pages you rebuild on each open, pass `transient: true`.
This is pretty much a shorthand for `onClose: () => page.dispose()`.

`registerSettings(page)` makes `page` the plugin's settings entry in the plugin list,
showing a "Settings" button next to the plugin's name in the app's list.


## Icons

Many of the UI rows accept an `icon` parameter, which is an `UIIcon`. You can get one using:

| Function | Description |
| --- | --- |
| `common(name)` | A built-in icon from a fixed list |
| `animation(name)` | A built-in animated icon |
| `customEmoji(id, options?)` | A Telegram custom emoji by its ID |
| `sticker(options)` | A Telegram sticker from a specified set |
| `svg(source)` | Custom SVG |
| `avatar(dialogId, options?)` | A user's or chat's profile photo, initials while it loads; `dialogId` is a marked peer id (`-100…` for channels) |

Additionally, you can use some of the less-safe APIs:

| Function | Description |
| --- | --- |
| `resourceIcon(id)` | An icon from `R.drawable.{name}` |
| `rawAnimation(name)` | A Lottie animation from `R.raw.{name}` |
| `drawableIcon(drawable)` | A custom "icon" backed by a Java `Drawable` handle (needs `unsafe.jvm`) |

## Actions

Using actions APIs, you can expand the app's built-in menus with custom actions:

| Function | Where | Context |
| --- | --- | --- |
| `registerGlobalAction` | Drawer or main activity's ⋮ |
| `registerChatAction` | Chat activity's ⋮ |
| `registerProfileAction` | Profile activity's ⋮ |
| `registerMessageAction` | Message context menu |

```ts
xg.registerMessageAction({
  id: 'count-words',
  text: 'Count words',
  icon: xg.icons.common('info'),
  // bubble = on bubble tap
  // selection = multiple messages selected -> ⋮ menu
  // sharedMedia = files selected in profile's shared media -> ⋮ menu
  placements: ['bubble', 'selection'],
  callback: (ctx) => {
    const words = ctx.messages.reduce((n, m) => n + m.text.split(/\s+/).length, 0)
    xg.ui.toast(`${words} words`)
  },
  // long tap
  secondaryCallback: (ctx) => {
    xg.ui.toast(`${ctx.messages.length} messages`)
  },
})
```

### Static and dynamic rows

`text` and `icon` can be plain values or getters. `visible` is always a getter.

Prefer static `text` and `icon` values, as they are cheaper to compute,
and if you can't - keep the getters fast.

Getters may return promises, e.g. to `await` a cached database read. The whole menu has a 150 ms
budget: rows still pending by then are not shown, and late answers are ignored. Network requests
will usually miss it.

### Other rules

- `id` must be stable. The ID is used to actually dispatch the event, as well as to keep the
  user's hide/pin/order settings for the row.
- At most 8 rows per menu per plugin. Registering past that throws `quota-exceeded`.
- Users can hide, pin and reorder chat and message actions in the app's menu settings. That
  screen calls your `text` and `icon` getters with `null` instead of a context, and never calls
  `visible`. The typings reflect this: those getters take `Ctx | null`.
- Unpinned rows go into an "Actions" submenu, unless only one row is visible: then it shows inline.
- Actions never show in secret chats.
- `callback` handles taps. Optional `secondaryCallback` handles long taps.

## Dialogs

| Function | Decsription |
| --- | --- |
| `toast(text)` | Shows a native Android toast |
| `bulletin(options)` | Shows a customizable bulletin, resolves with `'button'`, `'clicked'` or `'dismissed'` |
| `dialog(options)` | Shows a customizable dialog, resolves with `'positive'`, `'negative'`, `'neutral'` or `'dismissed'` |
| `chooser(options)` | Shows a select-style picked, resolves with the selected index, the list of indices with `multiple`, or `null` |
| `prompt(options)` | Shows a text input dialog, resolves with the entered text, or `null` |

```ts
const answer = await xg.ui.dialog({
  title: 'Delete everything?',
  message: 'This cannot be undone.',
  positive: 'Delete',
  negative: 'Cancel',
})
if (answer === 'positive') {
  // ...
}
```

## Files

There are also a few functions to load/save files from a plugin.

`xg.ui.pickFile()` opens the "open" system file picker. The chosen files are copied into the plugin's
private storage, and returned as one or more `File`-s.

`xg.ui.saveFile(content)` opens a "save as" dialog and resolves with `true` if the user saved.
`content` is a `Blob` or `Uint8Array` of up to 32 MB, or `{ path }`grant.

See [io.md](io.md) for more info on blobs and paths.

## Chat history

`openChatHistory` and its data-source and controller types are [experimental](README.md#api-stability).

`xg.ui.openChatHistory(options)` allows plugins to open a chat
history view, with the data fully supplied by the plugin.

```ts
const history = xg.ui.openChatHistory({
  title: 'Edit history',
  synthetic: true,
  loadAround: async (target) => {
    if (typeof target === 'object') return null
    const page = await store.page(null, 'older')
    return {
      entries: page.versions.map(v => ({ key: v.key, message: v.message })),
      older: page.next,
    }
  },
  loadMore: async (cursor, direction) => {
    const page = await store.page(cursor, direction)
    return {
      entries: page.versions.map(v => ({ key: v.key, message: v.message })),
      next: page.next,
    }
  },
})
history.closed.then(() => console.log('left'))
```

The full API is described in the `d.ts` files, but a quick overview:

- `loadAround(target)` loads the page that replaces the screen's content: `'initial'` when it opens, `'newest'` on "jump to bottom",
  or an entry that is not loaded (reply taps, `scrollTo`). It returns `older`/`newer` cursors and the `focus` key
  (the first unread entry for `'initial'`), or `null` for an entry that does not exist.
- `loadMore(cursor, direction)` loads the next page in a direction, returning its `next` cursor.
- Messages are addressed by a string key, which is by default `${dialogId}:${id}` (marked peer id)
- `replyTo` can be used to link a reply to another entry by key, or by an entry (`{ key?, message }`) to draw the header while the target is not loaded
  (regular `reply_to` *usually* works too, if the default key is used).
- Messages can be "synthetic", i.e. not backed by a real server message.
- `onHeaderTap` handles taps on the chat header.
- `button: { text, onClick }` can be used to add a button on the bottom of the screen
- `append`, `replace`, `remove` and `scrollTo` on the handle allow imperative updates to the page

## Current screen

`getCurrentScreen`, `onScreenChanged`, and their screen/event types are [experimental](README.md#api-stability).

`xg.ui.getCurrentScreen()` returns what the user is looking at, and `onScreenChanged` reports
navigation with the whole back stack.

## Web views

`xg.web` opens browser pages inside the app and registers persistent tabs
([proposal](proposals/ui-api.md) §4; rust: `api/ui/web.rs`, host: `PluginWebViewActivity`).
Everything is https-only, runs through the app's own network stack, and the page has **no access
to the app or the plugin sandbox** — there is no `addJavascriptInterface` and no file or content
access anywhere in this family.

**Grants:** `web.open` (browser pages), `web.tabs` (registering tabs), `web.bridge`
(the message exchange), `web.script` (injecting a script). Limits: 1 open page, 2 registered
tabs, 256 KiB bridge messages, 64 KiB scripts and tab metadata.

```ts
// one-off browser page
const view = xg.web.open({
  url: 'https://example.com/player',
  title: 'Player',
  onMessage: (msg) => console.log('page says', msg), // needs web.bridge
})
await view.closed            // resolves when the page is closed
view.postMessage({seek: 30}) // the page gets an `xgWebMessage` DOM event (`event.detail`)

// persistent tab (survives restarts as metadata; re-register to refresh it)
const tab = xg.web.registerTab({
  id: 'docs', title: 'Docs', url: 'https://example.com/docs',
  scope: { type: 'bot', botId: 1234 },       // stored with the tab, host ui may pin it later
  onMessage: (msg) => { ... },               // needs web.bridge
  script: 'document.title = "Docs"',         // needs web.script; runs in the page's own context
})
tab.open()                  // opens the tab's webview with the bridge attached
xg.web.tabs()               // registered metadata
xg.web.unregisterTab('docs')
```

**The bridge.** The host injects a tiny script into every bridged page; it exposes exactly one
function, `window.xgWeb.postMessage(value)`, which carries the value to the plugin over a
canceled `xgbridge://` navigation tagged with a per-view token the page cannot guess. The page
(or the plugin's `web.script`) receives plugin messages by listening for `xgWebMessage` DOM
events. Because everything in the webview is untrusted page content, plugins must treat bridge
messages exactly like `fetch` responses.

**Host tab strip (C.2, implemented).** The app shows a chip row under the chat header for every
registered persistent tab: `scope: {type:'bot', botId}` pins the tab to that bot's chat,
`{type:'chat', chatId}` to that chat, and a `global` (or unset) scope shows it in every chat.
Tapping a chip opens the tab through the plugin's live session, so the bridge stays attached
exactly like a plugin-initiated `tab.open()`. The strip reads the live registry — the engine
re-registers on every boot, and the strip rebuilds on each chat resume. Injected scripts run in
the page's own context (they can read and change the page, like a userscript) — no isolation
boundary yet, and none is needed for app security since no app object is reachable from webview JS.

## View hooks

`xg.ui.hooks` is the third UI API family: five curated interception points the app itself owns.
They are **not** general Xposed (`unsafe.xposed` covers that) — each hook is a documented
contract with its own grant, one handler slot per plugin per hook (re-registering replaces the
handler), discrete events, and host-side drawing driven by a declarative spec. Specs are
validated strictly: unknown keys or styles throw `TypeError`, so a plugin cannot guess at host
internals. Registration returns a hook object with `setSpec(spec)` and `remove()`; removing
settles the host slot. Everything a hook holds dies with the engine.

| Hook | Grant | Event payload | Drawing |
| --- | --- | --- | --- |
| `onSelection` | `ui.hooks.selection` | `{active, count, dialogId}` — batched | none yet (event-only v1; the host's own selection chrome is not plugin-configurable yet) |
| `onSearchResults` | `ui.hooks.search` | `{query, scope, results, done}` — metadata only | none (v1 is informational; editing the list is a separate future contract) |
| `registerShareHandler` | `ui.hooks.share` | `{kind, mime, hasText, fileCount, dialogId}` — the shared thing's shape, never its content | `{suppressStock: true}` hides the stock sheet; the plugin shows its own surface and completes via the send APIs |
| `onMediaLoader` | `ui.hooks.loader` | none (spec-only) | `{style: 'percent' \| 'neon', color}` — the cell's % label and the download arc tint |
| `onCursor` | `ui.hooks.cursor` | `{selStart, selEnd, x, y}` — caret moves in the chat input, throttled to 30/s | `{glow: true, color}` — a soft vertical glow line at the caret |

```js
const selection = xg.ui.hooks.onSelection(
  ({active, count, dialogId}) => console.log('selection', active, count),
)

xg.ui.hooks.onMediaLoader({style: 'neon', color: '#00e5a0'})

xg.ui.hooks.onCursor(
  ({selStart, selEnd, x, y}) => { /* caret moves, throttled to 30/s */ },
  {glow: true, color: '#9e7bff'},
)

// later
selection.remove()  // further setSpec/remove throws handle-expired
```

**What hooks can not do.** A hook never reads message content: selection carries ids and a
count, share carries the payload's shape (kind/mime/counts), search carries the query's shape
and a result count. Every hook's data limits charge the existing budgets (§ "Security model" of
the UI API proposal), and a hook's registration is counted in the manifest's grant list shown
at install time.
