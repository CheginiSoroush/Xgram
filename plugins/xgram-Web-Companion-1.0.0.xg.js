// ==XgPlugin==
// @name         Web Companion
// @id           xgram.web-companion
// @author       Xgram
// @version      1.0.0
// @description  The stage-C ship-proof demo: opens a browser page with a bridge echo, registers a persistent web tab, and logs every message the page posts — needs web.open, web.tabs, web.bridge and web.script
// @description:fa نمونهٔ آزمایشی مرحلهٔ C: باز کردن صفحهٔ مرورگر با پل پیام، ثبت یک زبانهٔ وب ماندگار و ثبت همهٔ پیام‌هایی که صفحه می‌فرستد — به web.open، web.tabs، web.bridge و web.script نیاز دارد
// @icon         xg://link
// @plugin-api   1
// @platform     android
// @grant        web.open
// @grant        web.tabs
// @grant        web.bridge
// @grant        web.script
// @xg-tags      demo web
// ==/XgPlugin==


// src/shared/util.ts
function appLang() {
  try {
    const short = xg.info().language.toLowerCase();
    if (short.startsWith("fa")) return "fa";
  } catch {
  }
  return "en";
}
function makeT(strings) {
  const lang = appLang();
  return (key) => strings[key]?.[lang] ?? strings[key]?.en ?? key;
}

// src/web-companion/index.ts
var STRINGS = {
  title: { en: "Web Companion", fa: "همراه وب" },
  needsNewer: { en: "This build of Xgram predates the web API (xg.web). Update the app.", fa: "این نسخهٔ Xgram قدیمی‌تر از رابط وب است (xg.web). برنامه را به‌روز کنید." },
  openPage: { en: "Open the demo page", fa: "باز کردن صفحهٔ نمونه" },
  openPageSub: { en: "A browser page with an injected button that pings this plugin", fa: "یک صفحهٔ مرورگر با دکمه‌ای تزریقی که به این پلاگین پینگ می‌زند" },
  registerTab: { en: "Register the web tab", fa: "ثبت زبانهٔ وب" },
  registerTabSub: { en: "A persistent tab that survives restarts until you remove it", fa: "زبانه‌ای ماندگار که تا پاک کردنش، از راه‌اندازی‌ها جان به در می‌برد" },
  openTab: { en: "Open the tab now", fa: "باز کردن زبانه در همین حال" },
  unregisterTab: { en: "Unregister the tab", fa: "پاک کردن زبانه" },
  messages: { en: "Message log", fa: "گزارش پیام‌ها" },
  messagesSub: { en: "What the demo page posted over the bridge", fa: "چیزی که صفحهٔ نمونه از پل فرستاده" },
  logEmpty: { en: "No messages yet — open the demo page and tap the injected button", fa: "هنوز پیامی نیست — صفحهٔ نمونه را باز کنید و روی دکمهٔ تزریقی بزنید" },
  clearLog: { en: "Clear the log", fa: "پاک کردن گزارش" },
  registered: { en: "The tab is registered. It re-registers with fresh metadata whenever this plugin starts.", fa: "زبانه ثبت شد. با هر بار روشن شدن پلاگین، با اطلاعات تازه ثبت می‌شود." },
  removed: { en: "The tab is gone.", fa: "زبانه پاک شد." },
  help: { en: "Everything runs through the stage-C web API: https-only pages, a token-checked bridge, and no app access from the page. Treat anything a page sends as untrusted input.", fa: "همه‌چیز از رابط وب مرحلهٔ C می‌گذرد: صفحه‌های فقط-https، پل با توکن بررسی‌شده، و بدون دسترسی برنامه از صفحه. هرچه صفحه می‌فرستد، ورودی نامعتبر فرض کنید." },
  msgHello: { en: "page says hello (title: {t})", fa: "صفحه سلام گفت (عنوان: {t})" },
  msgPing: { en: "page pinged at {t}", fa: "صفحه در {t} پینگ زد" },
  pageError: { en: "the page sent something odd: {j}", fa: "صفحه چیز عجیبی فرستاد: {j}" },
};

var t = makeT(STRINGS);
var WEB_API = typeof xg.web === "object" && typeof xg.web.open === "function";
var TAB_KEY = "demo";
var DEMO_URL = "https://example.com/";
var log = [];

// the injected script: the page context runs it on load; the fixed bridge exposes exactly
// one function (window.xgWeb.postMessage), so this is the whole page → plugin channel
var DEMO_SCRIPT = "(function(){" +
  "if (window.__xgDemo) return; window.__xgDemo = true;" +
  "var b = document.createElement('button');" +
  "b.textContent = 'Ping Web Companion';" +
  "b.style.cssText = 'position:fixed;bottom:16px;left:16px;right:auto;margin-left:auto;padding:12px 18px;font-size:15px;z-index:9999;border-radius:10px;border:none;background:#2AABEE;color:#fff;font-weight:600;';" +
  "b.onclick = function(){ if (window.xgWeb) window.xgWeb.postMessage({kind:'ping', at: Date.now()}); };" +
  "document.body.appendChild(b);" +
  "if (window.xgWeb) window.xgWeb.postMessage({kind:'hello', title: document.title});" +
  "})();";

function stamp() {
  try {
    const d = new Date();
    return ("0" + d.getHours()).slice(-2) + ":" + ("0" + d.getMinutes()).slice(-2) + ":" + ("0" + d.getSeconds()).slice(-2);
  } catch {
    return "";
  }
}

function describe(m) {
  if (m && typeof m === "object") {
    if (m.kind === "hello") return t("msgHello").replace("{t}", String(m.title ?? "?"));
    if (m.kind === "ping") return t("msgPing").replace("{t}", stamp());
  }
  try {
    return t("pageError").replace("{j}", JSON.stringify(m)?.slice(0, 120) ?? "?");
  } catch {
    return t("pageError").replace("{j}", "?");
  }
}

function onWebMessage(m) {
  log.push(describe(m));
  if (log.length > 50) log.shift();
  logSurface?.invalidate();
}

function ensureTab() {
  if (!WEB_API) return;
  // re-registering the same id replaces the entry: fresh metadata each engine start
  tab = xg.web.registerTab({
    id: TAB_KEY,
    title: t("title"),
    url: DEMO_URL,
    icon: "link",
    scope: { type: "global" },
    onMessage: onWebMessage,
    script: DEMO_SCRIPT,
  });
}

function openDemoPage() {
  xg.web.open({
    url: DEMO_URL,
    title: t("title"),
    onMessage: onWebMessage,
    script: DEMO_SCRIPT,
  });
}

var tab = null;
var logSurface = null;

if (WEB_API) {
  ensureTab();

  logSurface = xg.ui.surface({
    title: t("messages"),
    content: () => {
      const children = [];
      if (log.length === 0) {
        children.push(xg.ui.header(t("logEmpty")));
      } else {
        for (let i = log.length - 1; i >= 0; i--) {
          children.push(xg.ui.text({ id: `msg-${i}`, text: log[i] }));
        }
      }
      return xg.ui.column({ id: "log", scroll: true, spacing: 8, children });
    },
  });
}

var settingsPage = xg.ui.settingsPage({
  title: t("title"),
  items: () => {
    if (!WEB_API) {
      return [xg.ui.header(t("needsNewer"))];
    }
    return [
      xg.ui.button({
        id: "open-page",
        text: t("openPage"),
        subtitle: t("openPageSub"),
        icon: xg.icons.common("link"),
        onClick: openDemoPage,
      }),
      xg.ui.button({
        id: "register-tab",
        text: t("registerTab"),
        subtitle: t("registerTabSub"),
        icon: xg.icons.common("plus"),
        onClick: () => {
          ensureTab();
          xg.ui.toast(t("registered"));
        },
      }),
      xg.ui.button({
        id: "open-tab",
        text: t("openTab"),
        icon: xg.icons.common("eye"),
        onClick: () => tab?.open(),
      }),
      xg.ui.button({
        id: "unregister-tab",
        text: t("unregisterTab"),
        icon: xg.icons.common("delete"),
        onClick: () => {
          xg.web.unregisterTab(TAB_KEY);
          tab = null;
          xg.ui.toast(t("removed"));
        },
      }),
      xg.ui.button({
        id: "log",
        text: t("messages"),
        subtitle: t("messagesSub"),
        icon: xg.icons.common("archive"),
        onClick: () => logSurface?.open(),
      }),
      xg.ui.button({
        id: "clear-log",
        text: t("clearLog"),
        icon: xg.icons.common("close"),
        onClick: () => {
          log = [];
          logSurface?.invalidate();
        },
      }),
      xg.ui.separator(t("help")),
    ];
  },
});
xg.registerSettings(settingsPage);
console.log("web-companion ready");
