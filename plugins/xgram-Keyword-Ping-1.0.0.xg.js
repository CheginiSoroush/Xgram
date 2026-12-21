// ==XgPlugin==
// @name         Keyword Ping
// @id           xgram.keyword-ping
// @author       @piganet (original), Xgram port
// @version      1.0.0
// @description  Pops a bulletin the moment an incoming message contains one of your keywords, with a button to open the chat
// @description:fa به‌محض اینکه پیامی یکی از کلیدواژه‌های شما را داشته باشد هشدار می‌دهد، با دکمهٔ باز کردن چت
// @icon         xg://pin
// @grant        onUpdate(new_message)
// @grant        account.read(dialogs, peers)
// @plugin-api   1
// @platform     android
// @xg-tags      chat tools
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
function dialogName(account, dialogId) {
  try {
    const peer = account.getPeer(dialogId);
    if (peer !== null) {
      if (peer._ === "user") {
        const name = [peer.first_name, peer.last_name].filter(Boolean).join(" ").trim();
        if (name !== "") return name;
      } else if ("title" in peer && typeof peer.title === "string" && peer.title !== "") {
        return peer.title;
      }
    }
  } catch {
  }
  return String(dialogId);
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

// src/keyword-ping/index.ts
var STRINGS = {
  title: { en: "Keyword ping", ru: "Напоминания о словах", fa: "هشدار کلیدواژه" },
  keywords: { en: "Keywords", ru: "Ключевые слова", fa: "کلیدواژه‌ها" },
  addKeyword: { en: "Add keyword", ru: "Добавить слово", fa: "افزودن کلیدواژه" },
  keywordHint: { en: "e.g. release", ru: "напр. релиз", fa: "مثلاً انتشار" },
  ignoreCase: { en: "Ignore case", ru: "Без учёта регистра", fa: "بی‌توجهی به بزرگ/کوچکی حروف" },
  ignoreCaseSub: { en: "Hello and hello count as the same keyword", ru: "Hello и hello считаются одним словом", fa: "Hello و hello یکی شمرده می‌شوند" },
  alertInCurrent: { en: "Alert in the open chat too", ru: "Напоминать и в открытом чате", fa: "هشدار در چت باز هم بده" },
  alertInCurrentSub: { en: "Off: the chat you are looking at stays quiet", ru: "Выкл: чат на экране не беспокоится", fa: "خاموش: چتی که داخلش هستید ساکت می‌ماند" },
  delete: { en: "Delete", ru: "Удалить", fa: "حذف" },
  empty: { en: "No keywords yet. Add the words you want to be pinged for.", ru: "Слов пока нет. Добавьте те, за которыми хотите следить.", fa: "هنوز کلیدواژه‌ای ندارید. واژه‌هایی را که منتظرشان هستید اضافه کنید." },
  hit: { en: 'Keyword "{k}"', ru: "Слово «{k}»", fa: "کلیدواژه «{k}»" },
  open: { en: "Open chat", ru: "Открыть чат", fa: "باز کردن چت" },
  invalidKeyword: { en: "The keyword cannot be empty", ru: "Слово не может быть пустым", fa: "کلیدواژه نمی‌تواند خالی باشد" },
  duplicate: { en: "This keyword already exists", ru: "Такое слово уже есть", fa: "این کلیدواژه از قبل هست" }
};
var t = makeT(STRINGS);
var SET_KEYWORDS = "keyword-ping:keywords";
var SET_IGNORE_CASE = "keyword-ping:ignore-case";
var SET_ALERT_IN_CURRENT = "keyword-ping:alert-in-current";
var MAX_SEEN = 300;
var SNIPPET = 80;
var seen = /* @__PURE__ */ new Set();
function keywords() {
  return loadJson(SET_KEYWORDS, []);
}
function snippet(text) {
  return text.length <= SNIPPET ? text : `${text.slice(0, SNIPPET)}…`;
}
function isCurrentScreen(dialogId) {
  try {
    const screen = xg.ui.getCurrentScreen();
    return screen !== null && screen.type === "chat" && screen.dialogId === dialogId;
  } catch {
    return false;
  }
}
var page = xg.ui.settingsPage({
  title: t("title"),
  items: () => {
    const items = [
      xg.ui.check({
        id: "ignore-case",
        text: t("ignoreCase"),
        subtitle: t("ignoreCaseSub"),
        checked: loadJson(SET_IGNORE_CASE, true),
        onChange: (value) => saveJson(SET_IGNORE_CASE, value)
      }),
      xg.ui.check({
        id: "alert-in-current",
        text: t("alertInCurrent"),
        subtitle: t("alertInCurrentSub"),
        checked: loadJson(SET_ALERT_IN_CURRENT, true),
        onChange: (value) => saveJson(SET_ALERT_IN_CURRENT, value)
      }),
      xg.ui.header(t("keywords")),
      xg.ui.button({
        id: "add",
        text: t("addKeyword"),
        icon: xg.icons.common("plus"),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t("addKeyword"), hint: t("keywordHint") });
            if (value === null) return;
            const keyword = value.trim();
            if (keyword === "") {
              void xg.ui.bulletin({ text: t("invalidKeyword"), icon: xg.icons.animation("error") });
              return;
            }
            const list2 = keywords();
            const same = list2.some((item) => item.toLowerCase() === keyword.toLowerCase());
            if (same) {
              void xg.ui.bulletin({ text: t("duplicate"), icon: xg.icons.animation("error") });
              return;
            }
            saveJson(SET_KEYWORDS, [...list2, keyword]);
            page.invalidate();
          })();
        }
      })
    ];
    const list = keywords();
    if (list.length === 0) items.push(xg.ui.separator(t("empty")));
    for (const keyword of list) {
      items.push(xg.ui.button({
        id: `kw-${keyword}`,
        text: keyword,
        icon: xg.icons.common("pin"),
        onClick: (anchor) => {
          anchor.openMenu([
            {
              text: t("delete"),
              danger: true,
              onClick: () => {
                saveJson(SET_KEYWORDS, keywords().filter((item) => item !== keyword));
                page.invalidate();
              }
            }
          ]);
        }
      }));
    }
    return items;
  }
});
xg.registerSettings(page);
xg.onNewMessage((message, account) => {
  if (message.out || message.isService || message.dialogId === null) return;
  const text = message.text;
  if (typeof text !== "string" || text === "") return;
  const ignoreCase = loadJson(SET_IGNORE_CASE, true);
  const needle = ignoreCase ? text.toLowerCase() : text;
  const hit = keywords().find((keyword) => needle.includes(ignoreCase ? keyword.toLowerCase() : keyword));
  if (hit === void 0) return;
  const dialogId = message.dialogId;
  const key = (message.id ?? 0) + dialogId;
  if (seen.has(key)) return;
  seen.add(key);
  while (seen.size > MAX_SEEN) {
    seen.delete(seen.values().next().value);
  }
  if (!loadJson(SET_ALERT_IN_CURRENT, true) && isCurrentScreen(dialogId)) return;
  void (async () => {
    const result = await xg.ui.bulletin({
      text: `${dialogName(account, dialogId)} — ${t("hit").replace("{k}", hit)}`,
      subtitle: snippet(text),
      icon: xg.icons.animation("info"),
      button: t("open")
    });
    if (result === "button") xg.ui.openPage({ type: "chat", dialogId });
  })().catch(() => {
  });
});
console.log("keyword-ping ready");
