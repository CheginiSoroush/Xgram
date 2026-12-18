// ==XgPlugin==
// @name         Kanban
// @id           xgram.kanban
// @author       Xgram
// @version      1.0.0
// @description  A 3-column kanban board on the stage-B UI API: cards live on a grid, long-press drag reorders them (within and across columns) and the board persists
// @description:fa برد کانبان سه‌ستونه روی رابط مرحلهٔ B: کارت‌ها روی شبکه‌اند، لمس طولانی و کشیدن آن‌ها را جابه‌جا می‌کند (درون و بین ستون‌ها) و برد می‌ماند
// @icon         xg://group
// @plugin-api   1
// @platform     android
// @xg-tags      demo productivity
// ==/XgPlugin==


// src/shared/util.ts
function appLang() {
  try {
    const short = xg.info().language.toLowerCase();
    if (short.startsWith("fa")) return "fa";
    if (short.startsWith("uk")) return "uk";
    if (short.startsWith("ru")) return "ru";
  } catch {
  }
  return "en";
}
function makeT(strings) {
  const lang = appLang();
  return (key) => strings[key]?.[lang] ?? strings[key]?.en ?? key;
}
function loadJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    if (raw === null) return fallback;
    return JSON.parse(raw);
  } catch {
    return fallback;
  }
}
function saveJson(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch (error) {
    console.warn("saveJson failed", key, error);
  }
}

// src/kanban/index.ts
var STRINGS = {
  title: { en: "Kanban", fa: "کانبان" },
  openBoard: { en: "Open the board", fa: "باز کردن برد" },
  openBoardSub: { en: "Long-press a card and drag it — the drop reorders the model", fa: "کارت را لمس طولانی کنید و بکشید — رها کردن مدل را جابه‌جا می‌کند" },
  reset: { en: "Reset the board", fa: "بازنشانی برد" },
  resetDone: { en: "Board reset", fa: "برد بازنشانی شد" },
  help: { en: "Three columns × three cards on the stage-B grid node; drag works within and across columns. The board persists in plugin storage.", fa: "سه ستون × سه کارت روی نود شبکهٔ مرحلهٔ B؛ کشیدن درون و بین ستون‌ها کار می‌کند. برد در حافظهٔ پلاگین می‌ماند." },
  needsNewer: { en: "This build of Xgram predates the stage-B UI API (grid). Update the app.", fa: "این نسخهٔ Xgram قدیمی‌تر از رابط پلاگین مرحلهٔ B است (grid). برنامه را به‌روز کنید." },
  col0: { en: "To do", fa: "انجام نشده" },
  col1: { en: "Doing", fa: "در حال انجام" },
  col2: { en: "Done", fa: "انجام شده" },
  boardTitle: { en: "Xgram board", fa: "برد Xgram" },
  dragHint: { en: "Long-press a card to drag; its column = index % 3", fa: "برای کشیدن کارت را لمس طولانی کنید؛ ستون آن = اندیس ٪ ۳" },
  tagDesign: { en: "design", fa: "طراحی" },
  tagEngine: { en: "engine", fa: "موتور" },
  tagDocs: { en: "docs", fa: "مستندات" },
  card1: { en: "Prism logo variants", fa: "واریانت‌های لوگوی Prism" },
  card2: { en: "Stage B renderer", fa: "رندرکنندهٔ مرحلهٔ B" },
  card3: { en: "Catalog entries", fa: "مدخل‌های کاتالوگ" },
  card4: { en: "User guide tables", fa: "جدول‌های راهنما" },
  card5: { en: "Snap pager wiring", fa: "سیم‌کشی پیچ‌خور" },
  card6: { en: "ItemTouchHelper drag", fa: "کشیدن با ItemTouchHelper" },
  card7: { en: "onLoadMore guard", fa: "نگهبان onLoadMore" },
  card8: { en: "Board persistence", fa: "ماندگاری برد" },
  card9: { en: "Stage C web views", fa: "وب‌ویوهای مرحلهٔ C" }
};
var t = makeT(STRINGS);
var UI = xg.ui;
var SURFACE_API = typeof UI.surface === "function";
var GRID_API = typeof UI.grid === "function";
var BOARD_KEY = "board";
var DEFAULT_CARDS = [
  { id: "c1", title: "card1", tag: "tagDesign" },
  { id: "c2", title: "card2", tag: "tagEngine" },
  { id: "c3", title: "card3", tag: "tagDocs" },
  { id: "c4", title: "card4", tag: "tagDocs" },
  { id: "c5", title: "card5", tag: "tagEngine" },
  { id: "c6", title: "card6", tag: "tagEngine" },
  { id: "c7", title: "card7", tag: "tagEngine" },
  { id: "c8", title: "card8", tag: "tagDocs" },
  { id: "c9", title: "card9", tag: "tagEngine" }
];
var COLUMNS = 3;
var COLUMN_KEYS = ["col0", "col1", "col2"];
function loadBoard() {
  const board = loadJson(BOARD_KEY, DEFAULT_CARDS);
  if (!Array.isArray(board) || board.length !== DEFAULT_CARDS.length) return [...DEFAULT_CARDS];
  return board;
}
function columnName(flatIndex) {
  return t(COLUMN_KEYS[(flatIndex % COLUMNS + COLUMNS) % COLUMNS]);
}
function openBoard() {
  if (!SURFACE_API || !GRID_API) {
    void xg.ui.bulletin({ text: t("needsNewer"), icon: xg.icons.animation("error") }).catch(() => {
    });
    return;
  }
  let cards = loadBoard();
  const cardNode = (card, index) => xg.ui.row({
    id: `card:${card.id}`,
    align: "center",
    children: [
      xg.ui.column({
        grow: 1,
        spacing: 2,
        children: [
          xg.ui.text({ text: " " + t(card.title), ellipsize: true, weight: 600 }),
          xg.ui.text({ text: " " + columnName(index) + " · " + t(card.tag), style: "caption", ellipsize: true })
        ]
      }),
      xg.ui.text({ text: " ⠿ ", style: "caption" })
    ]
  });
  const surface = xg.ui.surface({
    title: t("title"),
    transient: true,
    content: () => xg.ui.column({
      id: "root",
      spacing: 4,
      children: [
        xg.ui.header(t("dragHint")),
        xg.ui.row({
          id: "column-headers",
          align: "center",
          children: COLUMN_KEYS.map((key, index) => xg.ui.text({
            id: `header-${index}`,
            text: t(key),
            style: "title",
            align: "center",
            grow: 1
          }))
        }),
        xg.ui.grid({
          id: "board",
          columns: COLUMNS,
          spacing: 8,
          dragEnabled: true,
          onReorder: (move) => {
            const { from, to } = move;
            if (from === to || from < 0 || from >= cards.length || to < 0 || to >= cards.length) return;
            const [card] = cards.splice(from, 1);
            if (card !== void 0) cards.splice(to, 0, card);
            saveJson(BOARD_KEY, cards);
            surface.invalidate();
          },
          children: cards.map(cardNode)
        }),
        xg.ui.spacer({ height: 16 })
      ]
    })
  });
  surface.open();
}
var settingsPage = xg.ui.settingsPage({
  title: t("title"),
  items: () => [
    xg.ui.button({
      id: "open-board",
      text: t("openBoard"),
      subtitle: t("openBoardSub"),
      icon: xg.icons.common("group"),
      onClick: openBoard
    }),
    xg.ui.button({
      id: "reset",
      text: t("reset"),
      danger: true,
      icon: xg.icons.common("refresh"),
      onClick: () => {
        saveJson(BOARD_KEY, [...DEFAULT_CARDS]);
        void xg.ui.bulletin({ text: t("resetDone"), icon: xg.icons.animation("success") }).catch(() => {
        });
      }
    }),
    xg.ui.separator(t("help"))
  ]
});
xg.registerSettings(settingsPage);
console.log("kanban ready");
