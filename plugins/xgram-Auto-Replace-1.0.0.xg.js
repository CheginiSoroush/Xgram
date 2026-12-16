// ==XgPlugin==
// @name         Auto Replace
// @id           xgram.auto-replace
// @author       @piganet (original), Xgram port
// @version      1.0.0
// @description  Rewrites your outgoing text before it is sent, rule by rule: fix typos or expand abbreviations automatically
// @description:fa متن خروجی شما را پیش از ارسال قاعده‌به‌قاعده بازنویسی می‌کند: اصلاح غلط تایپی یا بازکردن مخفف‌ها به‌صورت خودکار
// @icon         xg://edit
// @grant        interceptSendMessage
// @plugin-api   1
// @platform     android
// @xg-tags      tools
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

// src/auto-replace/index.ts
var STRINGS = {
  title: { en: "Auto Replace", ru: "Автозамена", fa: "جایگزینی خودکار" },
  rules: { en: "Rules", ru: "Правила", fa: "قواعد" },
  add: { en: "Add rule", ru: "Добавить правило", fa: "افزودن قاعده" },
  find: { en: "Find", ru: "Найти", fa: "جست‌وجو" },
  findHint: { en: "The text to replace (case-sensitive)", ru: "Текст для замены (с учётом регистра)", fa: "متنی که باید جایگزین شود (به بزرگی و کوچکی حروف توجه می‌شود)" },
  replaceWith: { en: "Replace with", ru: "Заменить на", fa: "جایگزین با" },
  replaceHint: { en: "Leave empty to delete the found text", ru: "Оставьте пустым, чтобы удалить найденный текст", fa: "برای حذف متنِ پیداشده خالی بگذارید" },
  editFind: { en: "Edit find", ru: "Изменить «найти»", fa: "ویرایش جست‌وجو" },
  editReplace: { en: "Edit replace", ru: "Изменить «заменить»", fa: "ویرایش جایگزین" },
  delete: { en: "Delete", ru: "Удалить", fa: "حذف" },
  empty: { en: "No rules yet. Add one to fix a typo or expand an abbreviation every time you send it.", ru: "Правил пока нет. Добавьте одно — и опечатка будет правиться при каждой отправке.", fa: "هنوز قاعده‌ای ندارید. یکی بسازید تا هر بار که می‌فرستید، خودکار اصلاح شود." },
  invalidFind: { en: 'The "find" text cannot be empty', ru: "«Найти» не может быть пустым", fa: "متن جست‌وجو نمی‌تواند خالی باشد" },
  duplicate: { en: "A rule with this text already exists", ru: "Правило с таким текстом уже есть", fa: "قاعده‌ای با این متن از قبل هست" },
  note: { en: "Rules apply to every message you send, in the order listed", ru: "Правила применяются к каждому отправленному сообщению, в порядке списка", fa: "قواعد روی هر پیامی که می‌فرستید و به ترتیب همین فهرست اعمال می‌شوند" }
};
var t = makeT(STRINGS);
var SET_RULES = "auto-replace:rules";
var MAX_RULES = 200;
function rules() {
  return loadJson(SET_RULES, []);
}
function save(next) {
  saveJson(SET_RULES, next.slice(0, MAX_RULES));
}
var page = xg.ui.settingsPage({
  title: t("title"),
  items: () => {
    const items = [
      xg.ui.button({
        id: "add",
        text: t("add"),
        icon: xg.icons.common("plus"),
        onClick: () => {
          void (async () => {
            const from = await xg.ui.prompt({ title: t("find"), hint: t("findHint") });
            if (from === null) return;
            const find = from.trim();
            if (find === "") {
              void xg.ui.bulletin({ text: t("invalidFind"), icon: xg.icons.animation("error") });
              return;
            }
            if (rules().some((rule) => rule.from === find)) {
              void xg.ui.bulletin({ text: t("duplicate"), icon: xg.icons.animation("error") });
              return;
            }
            const to = await xg.ui.prompt({ title: t("replaceWith"), hint: t("replaceHint"), value: "" });
            if (to === null) return;
            save([...rules(), { from: find, to }]);
            page.invalidate();
          })();
        }
      }),
      xg.ui.header(t("rules"))
    ];
    const list = rules();
    if (list.length === 0) {
      items.push(xg.ui.separator(t("empty")));
    } else {
      items.push(xg.ui.separator(t("note")));
    }
    list.forEach((rule, index) => {
      items.push(xg.ui.button({
        id: `rule-${index}`,
        text: rule.from,
        subtitle: rule.to === "" ? "⌫" : rule.to,
        icon: xg.icons.common("edit"),
        onClick: (anchor) => {
          anchor.openMenu([
            {
              text: t("editFind"),
              onClick: () => {
                void (async () => {
                  const value = await xg.ui.prompt({ title: t("find"), value: rule.from });
                  if (value === null) return;
                  const find = value.trim();
                  if (find === "") return;
                  const next = rules().map((item, i) => i === index ? { ...item, from: find } : item);
                  save(next);
                  page.invalidate();
                })();
              }
            },
            {
              text: t("editReplace"),
              onClick: () => {
                void (async () => {
                  const value = await xg.ui.prompt({ title: t("replaceWith"), value: rule.to });
                  if (value === null) return;
                  const next = rules().map((item, i) => i === index ? { ...item, to: value } : item);
                  save(next);
                  page.invalidate();
                })();
              }
            },
            "separator",
            {
              text: t("delete"),
              danger: true,
              onClick: () => {
                save(rules().filter((_, i) => i !== index));
                page.invalidate();
              }
            }
          ]);
        }
      }));
    });
    return items;
  }
});
xg.registerSettings(page);
xg.interceptSendMessage({}, ({ message }) => {
  const list = rules();
  if (list.length === 0) return "send";
  const text = message.text;
  if (typeof text !== "string" || text === "") return "send";
  let replaced = text;
  for (const rule of list) {
    if (rule.from === "") continue;
    replaced = replaced.split(rule.from).join(rule.to);
  }
  if (replaced === text) return "send";
  message.text = replaced;
  return "send";
});
console.log("auto-replace ready");
