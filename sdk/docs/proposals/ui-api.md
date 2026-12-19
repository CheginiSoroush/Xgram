# Plugin UI API — Design Proposal (surfaces, web views, view hooks)

Status: **Stages A+B+C(v1) implemented** — stage A shipped the surfaces core (engine factories + `PluginSurfaceActivity`), stage B the motion vocabulary (`pager`/`grid`/drag/`onLoadMore`). Stage C v1 ships `xg.web` open + tabs + bridge: `web.open`/`registerTab`/`unregisterTab`/`tabs`/`openTab` with per-function grants (`web.open`, `web.tabs`, `web.bridge`, `web.script`), a `PluginWebViewActivity` browser host (https-only, no file/content access, no `addJavascriptInterface`), a URL-channel bridge with per-view tokens (`xgWeb.postMessage` page→plugin, `xgWebMessage` DOM events plugin→page), host-persisted tab metadata, and 19 rust tests (suite 831 pass / 3 pre-existing host-env failures). Deliberate v1 deferrals: the host tab-strip UI (tabs open via `openTab`/`registerTab().open()`), bot/chat scope binding, and true script isolation (injected scripts run in page context — no app objects are reachable from any webview JS). Stage D remains design-only. Date: 2026-12-18.
Owner: Xgram plugin platform. Discussion: the "UI API" mission locked behind the
remaining Tier B plugin backlog.

This document is the design step agreed before any implementation. It defines the
problem, the API shape, the rendering architecture, security model, quotas, and a
staged rollout. Implementation happens later, one stage per CI-verified mission.

---

## 1. Why now — the ceiling of the current API

The plugin platform ships **45 catalog entries** (17 initial bundles + 28 exteraGram
ports, batches 1–7). Batches 1–6 exhausted every plugin that the current API can
express completely. What remains is blocked for the *same* structural reason:

| Blocked plugin | What it needs that the API lacks |
| --- | --- |
| Telegram Kanban | full-screen board: horizontal columns + vertical card lists, drag between columns |
| video_feed | full-screen vertical snap pager (TikTok-style), media cells with overlay controls |
| Music Uploader picker (rich) | multi-select list with thumbnails, search, sticky action bar — approximated in batch 7 with check-rows (no covers) |
| AniList popup/template editor | free-form card layout, popup over content |
| Bot Web Tabs | persistent WebView tabs bound to bot web-app buttons |
| Chat Web Tabs | persistent WebView tabs bound to chats/topics |
| AniList web player/editor | WebView embedded in a plugin surface |
| UiTweaks, IOS-like selection, Cursor Glide, ShareUI, Neon Loader, Better Search | view-level interception (selection effect, cursor animation, share sheet replacement, media loader, search results overlay) |

Today the only escape hatch is `xg.android.nativeView(view)` (requires `unsafe.jvm`):
the plugin hand-builds a real Android `View` through raw JVM reflection. It works but
is hostile — no theming, no declarative re-render, no diffing, a wall of reflection,
and "unsafe" grant optics that the market UI surfaces to users. It is a pressure
release valve, not a platform.

**One new API family unlocks three groups at once**: structured full-screen UI
(Kanban, video_feed, rich pickers, AniList popups), embedded web content (Web Tabs,
AniList player), and targeted view interception (selection/cursor/share/loader/search).
The platform's next growth level is bounded UI authorship, not more single-purpose
escape hatches.

## 2. Design principles

These follow the existing engine's laws; anything violating them is out of scope.

1. **Elements are values, not handles.** A plugin describes UI as plain tagged objects
   (today's `UIElement`, `__xgUi`). The engine owns identity; the host renders. The
   plugin never touches a live `View` — except the existing `nativeView` escape hatch.
2. **Controlled components.** The renderer draws whatever the last `items()`/`content()`
   returned. State lives in the plugin. Same mental model as settings pages, unchanged.
3. **One-way data flow, JSON at the boundary.** Rust produces the tree as JSON; the
   Kotlin host maps it onto views. The existing `requestRender` → `fillItems` pipeline
   generalizes.
4. **Event-driven re-renders only.** No per-frame JS. Scroll position, drag and
   gestures are surfaced as discrete, throttled events — a continuous callback would
   burn the 2 s turn budget and starve other plugins (all engines share one thread).
5. **No raw pixel access, no self-measured layout loops.** Sizes are declarative
   (weight, span, aspect); text measurement stays on the host (as today).
6. **Grants stay explicit.** Surfaces reuse the no-grant UI rule; web content gets its
   own grant family; interception hooks get per-hook grants.
7. **Quotas before denial-of-service.** Node counts, open surfaces, tabs, and media
   memory charged against existing budgets.

## 3. API family 1 — surfaces (`xg.ui.surface`)

A *surface* is a plugin-authored full-screen page built from a nested element tree,
replacing the flat row list of settings pages with real layout.

### 3.1 Creating and controlling a surface

```ts
const board = xg.ui.surface({
  title: 'Kanban',
  content: () => root(),          // () => UINode, re-run on invalidate/interaction
  bottomButton: { text: 'Add card', onClick: addCard },
  onClose: () => console.log('closed'),
})

board.open()                       // pushes the surface onto the nav stack
board.invalidate()                 // re-runs content()
board.dispose()
board.closed.then(() => …)
```

`xg.ui.openSurfacePage` is not introduced; `board.open()` mirrors
`openChatHistory`'s handle shape. A surface can also be registered as the
plugin's settings page via the existing `xg.registerSettings` — a settings page and
a surface are both pages; rows and nodes are both element values.

### 3.2 Node types

**Containers**

| Function | Maps to | Notes |
| --- | --- | --- |
| `column({ children, scroll?, spacing? })` | vertical LinearLayout / RecyclerView | the workhorse; `scroll: false` nests non-scrolling |
| `row({ children, weight?, align? })` | horizontal LinearLayout | |
| `grid({ children, minSpan, itemSpan })` | spannable grid | media pickers |
| `pager({ children, orientation, snap? })` | ViewPager2 | `vertical + snap` is the video feed |
| `stack({ children })` | FrameLayout z-order | overlay controls on media |
| `tabs({ tabs })` | stock tab strip + content switch | Kanban alternative for wide boards |

**Leaves**

| Function | Notes |
| --- | --- |
| `text({ text, style?, weight?, align?, ellipsize? })` | style = title/body/caption/mono; themed colors |
| `image({ source, aspect?, span?, corner? })` | `Blob`, `fs` path, http(s) url, `UIIcon`, or `customEmoji` id |
| `video({ source, poster?, autoplay?, muted?, loop?, aspect? })` | media reference via the account API, like chat history media |
| `check`, `button`, `select`, `slider`, `separator` | today's row elements as nodes — identical semantics |
| `progress({ indeterminate?, value? })` | linear progress |
| `avatar` slot inside rows/nodes | reuses `xg.icons.avatar` |
| `nativeView(view)` | the existing escape hatch, as a node |
| `spacer({ height })`, `divider()` | layout glue |

`id`-s generalize row identity: every node that carries callbacks or dynamic
content gets a stable `id`, used for diffing, menus, gestures, and drag targets.

### 3.3 Gestures and selection

```ts
xg.ui.card({
  id: 'card-17',
  onLongPress: (anchor) => anchor.openMenu([ … ]),
  onDoubleTap: (ctx) => xg.ui.toast('liked'),
  onClick: (ctx) => …,
})
```

- `onClick`, `onLongPress`, `onDoubleTap`, `onSecondaryClick` on every node — the
  `UIAnchor` pattern carries over for menus.
- `drag: { group, data }` on a node + `dropZone: { accepts: [group] }` on a
  container. The host runs the drag visuals natively; JS only receives
  `onDragOver(targetId)`-style discrete events and the terminal
  `onDrop(nodeId, zoneId, index)` — no continuous pointer events cross the bridge.
- `selection: { mode: 'multiple' }` on a `column` turns children with
  `selectable: true` into a native multi-select list (the Music Uploader picker's
  missing half).

### 3.4 Overlays and chrome

- `xg.ui.surface({ overlays: () => [ node, … ] })` draws above the content — video
  feed side rail (like/comment counters), Kanban FAB.
- `bottomButton` and a new `toolbar: { actions: [ menu items ] }` map to the stock
  action bar; the surface title defaults to the plugin name.

### 3.5 Event budget

- Scrolling never calls back into JS. `onVisibleRange(nodeIds)` fires at most every
  500 ms with visible ids — enough for lazy `content()` windows without per-frame work.
- `onLoadMore` on a `column`/`pager` when the end is reached (chat history's
  `loadMore` precedent, same shape).
- Media loading/caching/decoding is fully host-side (existing ImageReceiver stack);
  JS only names the source.

### 3.6 Example mappings (the acceptance tests of the design)

**Music Uploader picker** (the deferred "real" picker):
`column({ scroll: true, selection: { mode: 'multiple' } })` of `row` nodes:
`image` (cover, span 56dp) + `column` (title + artist/duration) + `check`; a
`toolbar` with search; `bottomButton` = the mode action. No more missing covers.

**video_feed**: `pager({ orientation: 'vertical', snap: true })` of
`stack`([ `video`, `column` overlay rail ]) with `onDoubleTap` = like,
`onLoadMore` at the end, `progress` as the buffered bar.

**Kanban**: `row` of `column`s (drop zones) with `tabs` for too many lists; cards =
`row` nodes with `avatar` + `text` + `drag: { group: 'card' }`; `onDrop` mutates the
board model; `invalidate()` re-renders. FAB overlay = `stack` + `overlays`.

**AniList popup**: `stack` + `overlays` over a result card, or a plain
`surface` opened with `modal: true` — popups are just small surfaces.

## 4. API family 2 — web views (`xg.web`)

A WebView inside a surface, plus persistent tabs (the exteraGram "Web Tabs" model).

```ts
// one-off browser page (AniList player/editor)
const view = xg.web.open({ url, title })
view.closed.then(…)

// persistent tabs
xg.web.registerTab({
  id: 'docs', title: 'Docs', icon: xg.icons.common('link'),
  url: 'https://…',
  scope: { type: 'bot', botId: 1234 },     // or { type: 'chat', dialogId } or global
  onMessage: (msg) => …,                    // bridge, see below
})
```

- **Tabs survive restarts** (persisted like plugin storage), rendered by the host as
  real tab UI; the market shows them like a plugin capability.
- **Bridge**: `webview → plugin` messages via a small JS bridge the host injects;
  `plugin → webview` via `tab.postMessage`. The bridge script is plugin-supplied
  **only with the `web.script` grant** and runs isolated from page JS.
- **Egress**: WebView requests go through the app's own stack (not the plugin `fetch`
  bypass); host-side filtering reuses `EgressPolicy` semantics — the page may navigate
  anywhere a browser could, but the *bridge* and any `fetch` from plugin code still
  obey fetch grants.
- **No file scheme, no `addJavascriptInterface` to app objects**; external links to
  non-listed domains open in the system browser.
- Quota: ≤ 2 live tabs per plugin, ≤ 1 open web view; tab storage ≤ 1 MB metadata.

The full WebView surface unlocks Bot/Chat Web Tabs and the AniList web player/editor
without a single unsafe grant.

## 5. API family 3 — view hooks (`xg.ui.hooks`)

Targeted interception of specific app view roles, each with its own grant and event
shape. These are *not* general Xposed (that exists as `unsafe.xposed`); they are
curated, narrow, documented hooks the platform itself owns:

| Hook | Grant | Event | Unlocks |
| --- | --- | --- | --- |
| `onSelection` (chat multi-select enter/exit + selected ids) | `ui.hooks.selection` | discrete | IOS-like selection (effect drawn by host flag or canvas overlay) |
| `onSearchResults` (global/local search results render) | `ui.hooks.search` | results list may be appended/replaced | Better Search (needs interceptRpc too) |
| `registerShareHandler` | `ui.hooks.share` | replaces the outgoing share-sheet entries | ShareUI |
| `onMediaLoader` (media cell loading state) | `ui.hooks.loader` | loader spec (progress style/placeholder image) | Neon Loader |
| `onCursor` (text input caret frames) | `ui.hooks.cursor` | throttled 30/s max, gesture-level only | Cursor Glide |

Rules: every hook is a *documented* contract with a quota (usually 1 handler per
plugin per hook), events are discrete, and drawing effects happens host-side from a
declarative spec (not per-frame JS). UiTweaks-style deep theming stays **out of
scope** for this family — it remains `unsafe.xposed` territory or a native feature.

## 6. Rendering architecture

```
plugin JS ──value factories──▶ Rust UiState (surface defs, callback slots, ids)
   ▲                                  │  UiHost trait ops (JSON trees + event slots)
   │ callback dispatch                ▼
   └────────────── Kotlin PluginSurfaceActivity / PluginWebView / hook wiring
```

- **Rust** (`src/native/src/api/ui/surface.rs`, `web.rs`, `hooks.rs`): value
  constructors validate and tag nodes (`__xgUi`), store callback slots, serialize the
  tree to JSON on `requestRender`. Identical structure to `pages.rs` — `UiHost`
  gains `ui_open_surface`, `ui_surface_invalidate`, and hook registration ops.
- **Kotlin** (`PluginSurfaceActivity`): a real screen hosting a tree renderer —
  `column` maps to `UniversalRecyclerView` (reuse the differ), `pager` to a snap
  ViewPager, `stack` to FrameLayout; themed cells like `PluginSettingsActivity`.
  Node `id`-s drive the existing stable-key differ.
- **WebView**: a `BaseFragment`-based browser page (the fork already ships one for
  help/privacy links) + a tabs store; the tab strip is host UI.
- **Hooks**: thin listeners in the relevant fork files, each gated by the grant and
  dispatched through the existing `EngineDispatch` host-dispatcher pattern.

No new engine concepts: same thread model (JS turns on the shared plugin thread,
UI hops on the UI thread), same `Persistent<Function>` slot lifecycle, same disposal
rules (surfaces/tabs/hooks are `SessionResource`s — engine stop releases them).

## 7. Security model

- Surfaces: **no grant** (UI stays grant-free, like settings pages/actions). Their
  data sources already demand their own grants (`account.read`, `fetch(host)`, …).
- Web: `web.open`, `web.tabs`, `web.script` (bridge injection), `web.bridge`
  (receiving messages). The webview itself is network-capable like any browser page,
  but *plugin-mediated* network stays behind `fetch` grants + `EgressPolicy`.
- Hooks: per-hook grants (`ui.hooks.*`); each hook's doc must state the exact event
  payload and what it can *not* read.
- All limits charge existing budgets: image/video decode memory counts against the
  64 MB native budget; JSON tree serialization counts against the 32 MB heap.

## 8. Quotas and limits (initial proposal, tunable in CI)

| Limit | Value |
| --- | --- |
| Open surfaces per plugin | 3 (global per-user modal cap stays) |
| Nodes per surface tree | 2 000 (`TypeError` past it) |
| Drag events | terminal `onDrop` only, plus ≤ 1 `onDragOver` per zone per second |
| `onVisibleRange` throttle | 500 ms |
| Live tabs per plugin | 2 |
| Hook handlers | 1 per hook per plugin |
| Cursor hook throttle | 30 events/s, gesture-scoped |

## 9. Rollout — staged, each stage CI-verified and independently shippable

Implementation is one mission per stage; each ends with a `[release]` build so the
stage is testable on device before the next begins. (CI is manual-dispatch-only and
the sandbox has no local Rust/Kotlin compilers — stages are scoped so one CI run
covers one stage's tests.)

| Stage | Scope | Ship proof |
| --- | --- | --- |
| **A — surfaces core** | `surface/column/row/text/image/check/button/progress/overlays/toolbar/bottomButton`, gestures tap family, multi-select columns; Rust tests + `PluginSurfaceActivity` | Music Uploader picker v2 (covers, real multi-select) + AniList popup |
| **B — motion (implemented)** | `pager` + snap, `grid`, drag & drop zones, `onLoadMore` | video_feed port + Telegram Kanban port |
| **C — web (implemented)** | `xg.web` open + tabs + bridge | web-companion plugin (open + bridged tab + script echo); host tab strip with bot/chat scope pinning shipped as C.2 |
| **D — view hooks** | selection/search/share/loader/cursor hooks + their native wiring | the remaining Tier B view-family ports, judged case by case |

Stage A alone retires the largest block (pickers/popups) without touching WebView
or pager — the lowest-risk first step.

## 10. Testing

- Rust: unit tests per module (`surface_tests.rs` …) following `pages_tests.rs`
  (host trait mocked, JSON trees asserted).
- Kotlin: render smoke of every node type in the existing plugin test harness.
- Device: one sandbox plugin per stage exercising every node/gesture, run via
  `xg dev` before the stage's release build.

## 11. Non-goals

- A browser: no downloads, history, multi-window, or URL bar APIs beyond `web.open`.
- General view patching (UiTweaks) — not a plugin API; native feature or nothing.
- Continuous/animated JS drawing at frame rate — `xg.canvas` stays the answer for
  authored media; hosts draw effects from declarative specs.
- HTML UI inside surfaces — WebView is a separate family by design (process,
  security and egress reasons).

## 12. Open questions for the next review

1. Surface-in-surface (nested modal surfaces) — needed by nothing in the backlog; defer.
2. Whether `video` nodes may autoplay unmuted (audio focus) — default muted, like feeds.
3. Tab strip placement (top bar vs drawer item) for persistent web tabs.
4. Whether `onSearchResults` should be data-only (interceptRpc) instead of a view hook.
