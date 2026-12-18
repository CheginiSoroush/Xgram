// Kanban — a port of the "Telegram Kanban" ship-proof for the stage-B UI API
// (sdk/docs/proposals/ui-api.md §9, stage B: grid + drag reorder).
//
// The board is a 3-column kanban (To do / Doing / Done) rendered as one flat grid:
// grid column j holds kanban column j, so a card's column is simply its flat index
// modulo 3. Long-pressing a card starts a native drag with a visual lift; the drop
// dispatches onReorder({from,to}) once, the plugin splices its model in that order,
// persists the board and invalidates. The board survives restarts via localStorage.

import { loadJson, makeT, saveJson, type Strings } from '../shared/util.js'

const STRINGS: Strings = {
  title: { en: 'Kanban', fa: 'کانبان' },
  openBoard: { en: 'Open the board', fa: 'باز کردن برد' },
  openBoardSub: { en: 'Long-press a card and drag it — the drop reorders the model', fa: 'کارت را لمس طولانی کنید و بکشید — رها کردن مدل را جابه‌جا می‌کند' },
  reset: { en: 'Reset the board', fa: 'بازنشانی برد' },
  resetDone: { en: 'Board reset', fa: 'برد بازنشانی شد' },
  help: { en: 'Three columns × three cards on the stage-B grid node; drag works within and across columns. The board persists in plugin storage.', fa: 'سه ستون × سه کارت روی نود شبکهٔ مرحلهٔ B؛ کشیدن درون و بین ستون‌ها کار می‌کند. برد در حافظهٔ پلاگین می‌ماند.' },
  needsNewer: { en: 'This build of Xgram predates the stage-B UI API (grid). Update the app.', fa: 'این نسخهٔ Xgram قدیمی‌تر از رابط پلاگین مرحلهٔ B است (grid). برنامه را به‌روز کنید.' },
  col0: { en: 'To do', fa: 'انجام نشده' },
  col1: { en: 'Doing', fa: 'در حال انجام' },
  col2: { en: 'Done', fa: 'انجام شده' },
  boardTitle: { en: 'Xgram board', fa: 'برد Xgram' },
  dragHint: { en: 'Long-press a card to drag; its column = index % 3', fa: 'برای کشیدن کارت را لمس طولانی کنید؛ ستون آن = اندیس ٪ ۳' },
  tagDesign: { en: 'design', fa: 'طراحی' },
  tagEngine: { en: 'engine', fa: 'موتور' },
  tagDocs: { en: 'docs', fa: 'مستندات' },
  card1: { en: 'Prism logo variants', fa: 'واریانت‌های لوگوی Prism' },
  card2: { en: 'Stage B renderer', fa: 'رندرکنندهٔ مرحلهٔ B' },
  card3: { en: 'Catalog entries', fa: 'مدخل‌های کاتالوگ' },
  card4: { en: 'User guide tables', fa: 'جدول‌های راهنما' },
  card5: { en: 'Snap pager wiring', fa: 'سیم‌کشی پیچ‌خور' },
  card6: { en: 'ItemTouchHelper drag', fa: 'کشیدن با ItemTouchHelper' },
  card7: { en: 'onLoadMore guard', fa: 'نگهبان onLoadMore' },
  card8: { en: 'Board persistence', fa: 'ماندگاری برد' },
  card9: { en: 'Stage C web views', fa: 'وب‌ویوهای مرحلهٔ C' },
}

const t = makeT(STRINGS)

// surface-capable engines expose the stage-A UI API; stage-B nodes need the newer factories
const UI = xg.ui as unknown as Record<string, unknown>
const SURFACE_API = typeof UI.surface === 'function'
const GRID_API = typeof UI.grid === 'function'

const BOARD_KEY = 'board'

interface Card {
  id: string
  title: string
  tag: string
}

const DEFAULT_CARDS: Card[] = [
  { id: 'c1', title: 'card1', tag: 'tagDesign' },
  { id: 'c2', title: 'card2', tag: 'tagEngine' },
  { id: 'c3', title: 'card3', tag: 'tagDocs' },
  { id: 'c4', title: 'card4', tag: 'tagDocs' },
  { id: 'c5', title: 'card5', tag: 'tagEngine' },
  { id: 'c6', title: 'card6', tag: 'tagEngine' },
  { id: 'c7', title: 'card7', tag: 'tagEngine' },
  { id: 'c8', title: 'card8', tag: 'tagDocs' },
  { id: 'c9', title: 'card9', tag: 'tagEngine' },
]

const COLUMNS = 3
const COLUMN_KEYS = ['col0', 'col1', 'col2']

function loadBoard(): Card[] {
  const board = loadJson<Card[]>(BOARD_KEY, DEFAULT_CARDS)
  if (!Array.isArray(board) || board.length !== DEFAULT_CARDS.length) return [...DEFAULT_CARDS]
  return board
}

function columnName(flatIndex: number): string {
  return t(COLUMN_KEYS[((flatIndex % COLUMNS) + COLUMNS) % COLUMNS])
}

function openBoard(): void {
  if (!SURFACE_API || !GRID_API) {
    void xg.ui.bulletin({ text: t('needsNewer'), icon: xg.icons.animation('error') }).catch(() => {})
    return
  }

  let cards = loadBoard()

  const cardNode = (card: Card, index: number): xg.UIElement => xg.ui.row({
    id: `card:${card.id}`,
    align: 'center',
    children: [
      xg.ui.column({
        grow: 1,
        spacing: 2,
        children: [
          xg.ui.text({ text: ' ' + t(card.title), ellipsize: true, weight: 600 }),
          xg.ui.text({ text: ' ' + columnName(index) + ' · ' + t(card.tag), style: 'caption', ellipsize: true }),
        ],
      }),
      xg.ui.text({ text: ' ⠿ ', style: 'caption' }),
    ],
  })

  const surface = xg.ui.surface({
    title: t('title'),
    transient: true,
    content: () => xg.ui.column({
      id: 'root',
      spacing: 4,
      children: [
        xg.ui.header(t('dragHint')),
        xg.ui.row({
          id: 'column-headers',
          align: 'center',
          children: COLUMN_KEYS.map((key, index) => xg.ui.text({
            id: `header-${index}`,
            text: t(key),
            style: 'title',
            align: 'center',
            grow: 1,
          })),
        }),
        xg.ui.grid({
          id: 'board',
          columns: COLUMNS,
          spacing: 8,
          dragEnabled: true,
          onReorder: move => {
            const { from, to } = move
            if (from === to || from < 0 || from >= cards.length || to < 0 || to >= cards.length) return
            // the host moved one child from `from` to `to` after the drop — mirror it exactly
            const [card] = cards.splice(from, 1)
            if (card !== undefined) cards.splice(to, 0, card)
            saveJson(BOARD_KEY, cards)
            surface.invalidate()
          },
          children: cards.map(cardNode),
        }),
        xg.ui.spacer({ height: 16 }),
      ],
    }),
  })

  surface.open()
}

const settingsPage = xg.ui.settingsPage({
  title: t('title'),
  items: () => [
    xg.ui.button({
      id: 'open-board',
      text: t('openBoard'),
      subtitle: t('openBoardSub'),
      icon: xg.icons.common('group'),
      onClick: openBoard,
    }),
    xg.ui.button({
      id: 'reset',
      text: t('reset'),
      danger: true,
      icon: xg.icons.common('refresh'),
      onClick: () => {
        saveJson(BOARD_KEY, [...DEFAULT_CARDS])
        void xg.ui.bulletin({ text: t('resetDone'), icon: xg.icons.animation('success') }).catch(() => {})
      },
    }),
    xg.ui.separator(t('help')),
  ],
})

xg.registerSettings(settingsPage)

console.log('kanban ready')
