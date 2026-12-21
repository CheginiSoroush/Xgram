// Hooks Demo — the stage-D ship-proof: exercises every xg.ui.hooks view hook
// (sdk/docs/proposals/ui-api.md §9, stage D: selection/search/share/loader/cursor).
//
// The settings page toggles each hook on or off and records the events it receives
// into a bounded log; "View the event log" renders the log on a stage-A surface.
// The loader and cursor hooks carry declarative specs the host draws host-side
// (neon download tint + caret glow), so their effect is visible while a chat's
// media downloads or the caret moves. Events carry shapes only — never message
// content — matching the stage-D contract.

import { loadJson, makeT, saveJson, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Hooks Demo', fa: 'نمونهٔ هوک‌ها' },
  needsNewer: {
    en: 'This build of Xgram predates the stage-D view hooks (xg.ui.hooks). Update the app.',
    fa: 'این نسخهٔ Xgram قدیمی‌تر از هوک‌های view مرحلهٔ D است (xg.ui.hooks). برنامه را به‌روز کنید.',
  },
  help: {
    en: 'Five curated view hooks with one handler slot each. Events carry shapes (counts, kinds, caret positions) — never message content. Loader and cursor draw host-side from the spec.',
    fa: 'پنج هوک view هدفمند با یک اسلات هندلر برای هرکدام. رویدادها شکل می‌برند (شمارش، نوع، مختصات مکان‌نما) — هرگز محتوای پیام نه. loader و cursor از روی spec سمت هاست رسم می‌شوند.',
  },
  selection: { en: 'Selection events', fa: 'رویدادهای انتخاب چندتایی' },
  selectionSub: { en: 'ui.hooks.selection — chat multi-select open/update/exit', fa: 'ui.hooks.selection — باز/به‌روز/بستن انتخاب چندتایی چت' },
  search: { en: 'Search events', fa: 'رویدادهای جستجو' },
  searchSub: { en: 'ui.hooks.search — result metadata when a search lands', fa: 'ui.hooks.search — متادیتای نتیجه‌ها وقتی جستجو می‌رسد' },
  share: { en: 'Share events', fa: 'رویدادهای اشتراک‌گذاری' },
  shareSub: { en: "ui.hooks.share — the shared thing's shape on sheet open", fa: 'ui.hooks.share — شکل چیزِ در حال اشتراک وقتی برگه باز می‌شود' },
  suppress: { en: 'Replace the share sheet', fa: 'جایگزینی برگهٔ اشتراک‌گذاری' },
  suppressSub: { en: 'suppressStock: the stock sheet stays closed; open your own UI from the event', fa: 'suppressStock: برگهٔ اصلی باز نمی‌شود؛ رابط خودتان را از روی رویداد باز کنید' },
  loader: { en: 'Neon media loader', fa: 'لودر نئونی مدیا' },
  loaderSub: { en: 'ui.hooks.loader — percent label + violet arc while media downloads', fa: 'ui.hooks.loader — برچسب درصد + کمان بنفش در دانلود مدیا' },
  cursor: { en: 'Caret events + glow', fa: 'رویدادهای مکان‌نما + درخشش' },
  cursorSub: { en: 'ui.hooks.cursor — 30/s caret moves, host draws the glow line', fa: 'ui.hooks.cursor — ۳۰ حرکت در ثانیهٔ مکان‌نما، هاست خط درخشان را می‌کشد' },
  stopAll: { en: 'Release every hook', fa: 'آزاد کردن همهٔ هوک‌ها' },
  stopAllDone: { en: 'All hooks released', fa: 'همهٔ هوک‌ها آزاد شدند' },
  viewLog: { en: 'View the event log', fa: 'دیدن گزارش رویدادها' },
  viewLogSub: { en: 'The last 20 events every hook received', fa: '۲۰ رویداد آخر که هر هوک گرفته' },
  clearLog: { en: 'Clear the log', fa: 'پاک کردن گزارش' },
  logCleared: { en: 'Log cleared', fa: 'گزارش پاک شد' },
  logTitle: { en: 'Hook events', fa: 'رویدادهای هوک' },
  logEmpty: { en: 'No events yet — toggle a hook, then select a message, search, or share something.', fa: 'هنوز رویدادی نیست — یک هوک را روشن کنید، بعد پیامی را انتخاب یا جستجو یا اشتراک بگذارید.' },
  hookOn: { en: 'on', fa: 'روشن' },
  hookOff: { en: 'off', fa: 'خاموش' },
}

const t = makeT(STRINGS)

// the stage-D hooks namespace ships with the engine; its absence means an older build
const HOOKS = (xg.ui as unknown as Record<string, unknown>).hooks as
  | Record<string, (...args: unknown[]) => { setSpec(spec: Record<string, unknown>): void, remove(): void }>
  | undefined

const STATE_KEY = 'hooks'
const LOG_KEY = 'log'

type HookName = 'selection' | 'search' | 'share' | 'loader' | 'cursor'
const HOOK_NAMES: HookName[] = ['selection', 'search', 'share', 'loader', 'cursor']

type State = Record<HookName, boolean> & { suppress?: boolean }
const DEFAULT_STATE: State = { selection: false, search: false, share: false, loader: false, cursor: false, suppress: false }

interface LogEntry {
  hook: string
  at: number
  text: string
}

function loadState(): State {
  return { ...DEFAULT_STATE, ...(loadJson<State>(STATE_KEY, DEFAULT_STATE) ?? {}) }
}

let state = loadState()
const live: Partial<Record<HookName, { setSpec(spec: Record<string, unknown>): void, remove(): void }>> = {}

// assigned once the settings page exists below; the helpers above call page.invalidate()
let page: { invalidate(): void } | null = null

function loadLog(): LogEntry[] {
  return loadJson<LogEntry[]>(LOG_KEY, [])
}

function saveLog(entries: LogEntry[]): void {
  saveJson(LOG_KEY, entries.slice(-20))
}

function appendLog(hook: string, text: string): void {
  saveLog([...loadLog(), { hook, at: Date.now(), text }])
}

function describe(event: unknown): string {
  if (typeof event !== 'object' || event === null) return String(event)
  const parts: string[] = []
  for (const [key, value] of Object.entries(event as Record<string, unknown>)) {
    const shown = typeof value === 'number' ? Number(value.toFixed(0)) : value
    parts.push(`${key}=${shown}`)
  }
  return parts.join(' ')
}

function onEvent(hook: HookName, event: unknown): void {
  appendLog(hook, describe(event))
}

function specFor(hook: HookName): Record<string, unknown> | undefined {
  if (hook === 'share' && state.suppress) return { suppressStock: true }
  if (hook === 'loader') return { style: 'neon', color: '#9e7bff' }
  if (hook === 'cursor') return { glow: true, color: '#9e7bff' }
  return undefined
}

// explicit engine names — the naive `on${Capitalize}` mapping produced `onSearch`/`onLoader`,
// which do not exist (engine: onSearchResults, onMediaLoader), so toggling either threw TypeError
const REGISTRATION_NAME: Record<HookName, string> = {
  selection: 'onSelection',
  search: 'onSearchResults',
  share: 'registerShareHandler',
  loader: 'onMediaLoader',
  cursor: 'onCursor',
}

function registerHook(hook: HookName): void {
  if (!HOOKS) return
  const register = HOOKS[REGISTRATION_NAME[hook]]
  if (typeof register !== 'function') return
  const spec = specFor(hook)
  // onMediaLoader is spec-only (the host draws the neon loader from the spec); every other
  // hook takes the event handler first
  const registration = hook === 'loader'
    ? register(spec)
    : register((event: unknown) => onEvent(hook, event), spec)
  live[hook] = registration
}

function setHook(hook: HookName, on: boolean): void {
  state[hook] = on
  saveJson(STATE_KEY, state)
  if (on) {
    registerHook(hook)
  } else {
    live[hook]?.remove()
    delete live[hook]
  }
  page?.invalidate()
}

function releaseAll(): void {
  for (const hook of HOOK_NAMES) {
    live[hook]?.remove()
    delete live[hook]
  }
  state = { ...DEFAULT_STATE }
  saveJson(STATE_KEY, state)
  page?.invalidate()
}

function toggleSuppress(): void {
  state.suppress = !state.suppress
  saveJson(STATE_KEY, state)
  if (live.share) live.share.setSpec({ suppressStock: state.suppress })
  page?.invalidate()
}

function labelFor(hook: string): string {
  const index = HOOK_NAMES.indexOf(hook as HookName)
  return index >= 0 ? HOOK_NAMES[index] : hook
}

const BUTTON_ICON: Record<HookName, string> = {
  selection: 'group',
  search: 'search',
  share: 'link',
  loader: 'download',
  cursor: 'edit',
}

function hookButton(hook: HookName) {
  const on = state[hook]
  return xg.ui.button({
    id: `hook-${hook}`,
    text: `${labelFor(hook)} — ${on ? t('hookOn') : t('hookOff')}`,
    subtitle: t(`${hook}Sub`),
    icon: xg.icons.common(BUTTON_ICON[hook] as Parameters<typeof xg.icons.common>[0]),
    onClick: () => setHook(hook, !on),
  })
}

function openLog(): void {
  if (!HOOKS || typeof (xg.ui as unknown as Record<string, unknown>).surface !== 'function') return
  const entries = loadLog()
  const rows = entries.length === 0
    ? [xg.ui.text({ id: 'log-empty', text: t('logEmpty'), grow: 1 })]
    : entries.slice().reverse().map((entry, index) =>
        xg.ui.row({
          id: `log-${index}`,
          children: [
            xg.ui.text({ id: `log-hook-${index}`, text: `[${labelFor(entry.hook)}]`, grow: 0 }),
            xg.ui.text({ id: `log-text-${index}`, text: entry.text, grow: 1 }),
          ],
        }),
      )
  const surface = xg.ui.surface({
    title: t('logTitle'),
    content: () =>
      xg.ui.column({
        id: 'log-column',
        children: [...rows, xg.ui.spacer({ height: 16 })],
      }),
  })
  surface.open()
}

const KNOWN = Boolean(HOOKS)

const settingsPage = xg.ui.settingsPage({
  title: t('title'),
  items: () => [
    ...(KNOWN
      ? (HOOK_NAMES as HookName[]).map(hookButton)
      : [xg.ui.separator(t('needsNewer'))]),
    ...(KNOWN
      ? [
          xg.ui.button({
            id: 'suppress',
            text: `${t('suppress')} — ${state.suppress ? t('hookOn') : t('hookOff')}`,
            subtitle: t('suppressSub'),
            icon: xg.icons.common('eyeOff'),
            onClick: toggleSuppress,
          }),
          xg.ui.button({
            id: 'view-log',
            text: t('viewLog'),
            subtitle: t('viewLogSub'),
            icon: xg.icons.common('eye'),
            onClick: openLog,
          }),
          xg.ui.button({
            id: 'clear-log',
            text: t('clearLog'),
            danger: true,
            icon: xg.icons.common('refresh'),
            onClick: () => {
              saveLog([])
              void xg.ui.bulletin({ text: t('logCleared'), icon: xg.icons.animation('success') }).catch(() => {})
            },
          }),
          xg.ui.button({
            id: 'release-all',
            text: t('stopAll'),
            danger: true,
            icon: xg.icons.common('refresh'),
            onClick: () => {
              releaseAll()
              void xg.ui.bulletin({ text: t('stopAllDone'), icon: xg.icons.animation('success') }).catch(() => {})
            },
          }),
        ]
      : []),
    xg.ui.separator(t('help')),
  ],
})

xg.registerSettings(settingsPage)
page = settingsPage

// re-register what the user left on after an engine restart
if (KNOWN) {
  for (const hook of HOOK_NAMES) {
    if (state[hook]) registerHook(hook)
  }
}

console.log('hooks-demo ready')
