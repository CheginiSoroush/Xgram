// ==XgPlugin==
// @name         Hooks Demo
// @id           xgram.hooks-demo
// @author       Xgram
// @version      1.0.0
// @description  The stage-D ship-proof demo: toggles each xg.ui.hooks view hook (selection, search, share, loader, cursor), logs every event into a browsable log, and draws host-side specs — neon media loader and caret glow
// @description:fa نمونهٔ آزمایشی مرحلهٔ D: هر هوک view (انتخاب، جستجو، اشتراک، لودر، مکان‌نما) را روشن/خاموش می‌کند، همهٔ رویدادها را در گزارشی مرورکردنی ثبت می‌کند و specهای سمت هاست را می‌کشد — لودر نئونی مدیا و درخشش مکان‌نما
// @icon         xg://eyeOff
// @grant        ui.hooks.selection
// @grant        ui.hooks.search
// @grant        ui.hooks.share
// @grant        ui.hooks.loader
// @grant        ui.hooks.cursor
// @plugin-api   1
// @platform     android
// @xg-tags      demo hooks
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

// src/hooks-demo/index.ts
var STRINGS = {
  title: { en: "Hooks Demo", fa: "نمونهٔ هوک‌ها" },
  needsNewer: {
    en: "This build of Xgram predates the stage-D view hooks (xg.ui.hooks). Update the app.",
    fa: "این نسخهٔ Xgram قدیمی‌تر از هوک‌های view مرحلهٔ D است (xg.ui.hooks). برنامه را به‌روز کنید."
  },
  help: {
    en: "Five curated view hooks with one handler slot each. Events carry shapes (counts, kinds, caret positions) — never message content. Loader and cursor draw host-side from the spec.",
    fa: "پنج هوک view هدفمند با یک اسلات هندلر برای هرکدام. رویدادها شکل می‌برند (شمارش، نوع، مختصات مکان‌نما) — هرگز محتوای پیام نه. loader و cursor از روی spec سمت هاست رسم می‌شوند."
  },
  selection: { en: "Selection events", fa: "رویدادهای انتخاب چندتایی" },
  selectionSub: { en: "ui.hooks.selection — chat multi-select open/update/exit", fa: "ui.hooks.selection — باز/به‌روز/بستن انتخاب چندتایی چت" },
  search: { en: "Search events", fa: "رویدادهای جستجو" },
  searchSub: { en: "ui.hooks.search — result metadata when a search lands", fa: "ui.hooks.search — متادیتای نتیجه‌ها وقتی جستجو می‌رسد" },
  share: { en: "Share events", fa: "رویدادهای اشتراک‌گذاری" },
  shareSub: { en: "ui.hooks.share — the shared thing's shape on sheet open", fa: "ui.hooks.share — شکل چیزِ در حال اشتراک وقتی برگه باز می‌شود" },
  suppress: { en: "Replace the share sheet", fa: "جایگزینی برگهٔ اشتراک‌گذاری" },
  suppressSub: { en: "suppressStock: the stock sheet stays closed; open your own UI from the event", fa: "suppressStock: برگهٔ اصلی باز نمی‌شود؛ رابط خودتان را از روی رویداد باز کنید" },
  loader: { en: "Neon media loader", fa: "لودر نئونی مدیا" },
  loaderSub: { en: "ui.hooks.loader — percent label + violet arc while media downloads", fa: "ui.hooks.loader — برچسب درصد + کمان بنفش در دانلود مدیا" },
  cursor: { en: "Caret events + glow", fa: "رویدادهای مکان‌نما + درخشش" },
  cursorSub: { en: "ui.hooks.cursor — 30/s caret moves, host draws the glow line", fa: "ui.hooks.cursor — ۳۰ حرکت در ثانیهٔ مکان‌نما، هاست خط درخشان را می‌کشد" },
  stopAll: { en: "Release every hook", fa: "آزاد کردن همهٔ هوک‌ها" },
  stopAllDone: { en: "All hooks released", fa: "همهٔ هوک‌ها آزاد شدند" },
  viewLog: { en: "View the event log", fa: "دیدن گزارش رویدادها" },
  viewLogSub: { en: "The last 20 events every hook received", fa: "۲۰ رویداد آخر که هر هوک گرفته" },
  clearLog: { en: "Clear the log", fa: "پاک کردن گزارش" },
  logCleared: { en: "Log cleared", fa: "گزارش پاک شد" },
  logTitle: { en: "Hook events", fa: "رویدادهای هوک" },
  logEmpty: { en: "No events yet — toggle a hook, then select a message, search, or share something.", fa: "هنوز رویدادی نیست — یک هوک را روشن کنید، بعد پیامی را انتخاب یا جستجو یا اشتراک بگذارید." },
  hookOn: { en: "on", fa: "روشن" },
  hookOff: { en: "off", fa: "خاموش" }
};
var t = makeT(STRINGS);
var HOOKS = xg.ui.hooks;
var STATE_KEY = "hooks";
var LOG_KEY = "log";
var HOOK_NAMES = ["selection", "search", "share", "loader", "cursor"];
var DEFAULT_STATE = { selection: false, search: false, share: false, loader: false, cursor: false, suppress: false };
function loadState() {
  return { ...DEFAULT_STATE, ...loadJson(STATE_KEY, DEFAULT_STATE) ?? {} };
}
var state = loadState();
var live = {};
var page = null;
function loadLog() {
  return loadJson(LOG_KEY, []);
}
function saveLog(entries) {
  saveJson(LOG_KEY, entries.slice(-20));
}
function appendLog(hook, text) {
  saveLog([...loadLog(), { hook, at: Date.now(), text }]);
}
function describe(event) {
  if (typeof event !== "object" || event === null) return String(event);
  const parts = [];
  for (const [key, value] of Object.entries(event)) {
    const shown = typeof value === "number" ? Number(value.toFixed(0)) : value;
    parts.push(`${key}=${shown}`);
  }
  return parts.join(" ");
}
function onEvent(hook, event) {
  appendLog(hook, describe(event));
}
function specFor(hook) {
  if (hook === "share" && state.suppress) return { suppressStock: true };
  if (hook === "loader") return { style: "neon", color: "#9e7bff" };
  if (hook === "cursor") return { glow: true, color: "#9e7bff" };
  return void 0;
}
var REGISTRATION_NAME = {
  selection: "onSelection",
  search: "onSearchResults",
  share: "registerShareHandler",
  loader: "onMediaLoader",
  cursor: "onCursor"
};
function registerHook(hook) {
  if (!HOOKS) return;
  const register = HOOKS[REGISTRATION_NAME[hook]];
  if (typeof register !== "function") return;
  const spec = specFor(hook);
  const registration = hook === "loader" ? register(spec) : register((event) => onEvent(hook, event), spec);
  live[hook] = registration;
}
function setHook(hook, on) {
  state[hook] = on;
  saveJson(STATE_KEY, state);
  if (on) {
    registerHook(hook);
  } else {
    live[hook]?.remove();
    delete live[hook];
  }
  page?.invalidate();
}
function releaseAll() {
  for (const hook of HOOK_NAMES) {
    live[hook]?.remove();
    delete live[hook];
  }
  state = { ...DEFAULT_STATE };
  saveJson(STATE_KEY, state);
  page?.invalidate();
}
function toggleSuppress() {
  state.suppress = !state.suppress;
  saveJson(STATE_KEY, state);
  if (live.share) live.share.setSpec({ suppressStock: state.suppress });
  page?.invalidate();
}
function labelFor(hook) {
  const index = HOOK_NAMES.indexOf(hook);
  return index >= 0 ? HOOK_NAMES[index] : hook;
}
var BUTTON_ICON = {
  selection: "group",
  search: "search",
  share: "link",
  loader: "download",
  cursor: "edit"
};
function hookButton(hook) {
  const on = state[hook];
  return xg.ui.button({
    id: `hook-${hook}`,
    text: `${labelFor(hook)} — ${on ? t("hookOn") : t("hookOff")}`,
    subtitle: t(`${hook}Sub`),
    icon: xg.icons.common(BUTTON_ICON[hook]),
    onClick: () => setHook(hook, !on)
  });
}
function openLog() {
  if (!HOOKS || typeof xg.ui.surface !== "function") return;
  const entries = loadLog();
  const rows = entries.length === 0 ? [xg.ui.text({ id: "log-empty", text: t("logEmpty"), grow: 1 })] : entries.slice().reverse().map(
    (entry, index) => xg.ui.row({
      id: `log-${index}`,
      children: [
        xg.ui.text({ id: `log-hook-${index}`, text: `[${labelFor(entry.hook)}]`, grow: 0 }),
        xg.ui.text({ id: `log-text-${index}`, text: entry.text, grow: 1 })
      ]
    })
  );
  const surface = xg.ui.surface({
    title: t("logTitle"),
    content: () => xg.ui.column({
      id: "log-column",
      children: [...rows, xg.ui.spacer({ height: 16 })]
    })
  });
  surface.open();
}
var KNOWN = Boolean(HOOKS);
var settingsPage = xg.ui.settingsPage({
  title: t("title"),
  items: () => [
    ...KNOWN ? HOOK_NAMES.map(hookButton) : [xg.ui.separator(t("needsNewer"))],
    ...KNOWN ? [
      xg.ui.button({
        id: "suppress",
        text: `${t("suppress")} — ${state.suppress ? t("hookOn") : t("hookOff")}`,
        subtitle: t("suppressSub"),
        icon: xg.icons.common("eyeOff"),
        onClick: toggleSuppress
      }),
      xg.ui.button({
        id: "view-log",
        text: t("viewLog"),
        subtitle: t("viewLogSub"),
        icon: xg.icons.common("eye"),
        onClick: openLog
      }),
      xg.ui.button({
        id: "clear-log",
        text: t("clearLog"),
        danger: true,
        icon: xg.icons.common("refresh"),
        onClick: () => {
          saveLog([]);
          void xg.ui.bulletin({ text: t("logCleared"), icon: xg.icons.animation("success") }).catch(() => {
          });
        }
      }),
      xg.ui.button({
        id: "release-all",
        text: t("stopAll"),
        danger: true,
        icon: xg.icons.common("refresh"),
        onClick: () => {
          releaseAll();
          void xg.ui.bulletin({ text: t("stopAllDone"), icon: xg.icons.animation("success") }).catch(() => {
          });
        }
      })
    ] : [],
    xg.ui.separator(t("help"))
  ]
});
xg.registerSettings(settingsPage);
page = settingsPage;
if (KNOWN) {
  for (const hook of HOOK_NAMES) {
    if (state[hook]) registerHook(hook);
  }
}
console.log("hooks-demo ready");
