// ==XgPlugin==
// @name         Templates
// @id           xgram.templates
// @author       @mr_Vestr (original), Xgram port
// @version      1.0.0
// @description  Reusable message templates: save any text you send often and send it to the current chat or any chats
// @description:fa قالب پیام قابل‌استفاده مجدد: هر متنی را که زیاد می‌فرستید ذخیره کنید و به چت فعلی یا هر چت دیگری بفرستید
// @icon         xg://copy
// @grant        account.write(send)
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

// src/templates/index.ts
var STRINGS = {
  title: { en: "Templates", ru: "Шаблоны", fa: "قالب‌ها" },
  newTemplate: { en: "New template", ru: "Новый шаблон", fa: "قالب جدید" },
  sendHere: { en: "Send template", ru: "Отправить шаблон", fa: "ارسال قالب" },
  sendToChats: { en: "Send to chats…", ru: "Отправить в чаты…", fa: "ارسال به چت‌ها…" },
  name: { en: "Name", ru: "Название", fa: "نام" },
  nameHint: { en: "Meeting address", ru: "Адрес встречи", fa: "آدرس جلسه" },
  text: { en: "Text", ru: "Текст", fa: "متن" },
  textHint: { en: "The message to send. **markdown** works.", ru: "Текст сообщения. Работает **markdown**.", fa: "متن پیام. **مارک‌داون** هم کار می‌کند." },
  editName: { en: "Rename", ru: "Переименовать", fa: "تغییر نام" },
  editText: { en: "Edit text", ru: "Изменить текст", fa: "ویرایش متن" },
  delete: { en: "Delete", ru: "Удалить", fa: "حذف" },
  deleteConfirm: { en: "Delete this template?", ru: "Удалить этот шаблон?", fa: "این قالب حذف شود؟" },
  empty: { en: "No templates yet. Add one to reuse any text you send often.", ru: "Шаблонов пока нет. Добавьте текст, который часто отправляете.", fa: "هنوز قالبی ندارید. متنی که زیاد می‌فرستید را به‌عنوان قالب ذخیره کنید." },
  nameTaken: { en: "A template with this name already exists", ru: "Шаблон с таким названием уже есть", fa: "قالبی با این نام از قبل هست" },
  invalidName: { en: "The name cannot be empty", ru: "Название не может быть пустым", fa: "نام نمی‌تواند خالی باشد" },
  invalidText: { en: "The text cannot be empty", ru: "Текст не может быть пустым", fa: "متن نمی‌تواند خالی باشد" },
  sent: { en: "Sent to {n} chat(s)", ru: "Отправлено в чатов: {n}", fa: "به {n} چت فرستاده شد" },
  sendFailed: { en: "Could not send: {e}", ru: "Не удалось отправить: {e}", fa: "ارسال نشد: {e}" },
  noTargets: { en: "No chats selected", ru: "Чаты не выбраны", fa: "چتی انتخاب نشد" },
  cancel: { en: "Cancel", ru: "Отмена", fa: "لغو" }
};
var t = makeT(STRINGS);
var SET_TEMPLATES = "templates";
function list() {
  return loadJson(SET_TEMPLATES, []);
}
function save(next) {
  saveJson(SET_TEMPLATES, next);
}
function preview(template) {
  const line = template.text.split("\n", 1)[0] ?? "";
  return line.length > 80 ? `${line.slice(0, 80)}…` : line;
}
async function sendToPeers(template, peers, options) {
  if (peers.length === 0) {
    void xg.ui.bulletin({ text: t("noTargets"), icon: xg.icons.animation("info") });
    return;
  }
  const silent = options?.silent ?? false;
  const topicId = options?.topicId ?? void 0;
  let ok = 0;
  let failure = null;
  for (const peer of peers) {
    try {
      await xg.account().sendMessage(peer, xg.utils.md(template.text), { silent, topicId });
      ok++;
    } catch (error) {
      failure = String(error).slice(0, 80);
      console.warn("templates send failed", error);
    }
  }
  if (ok > 0) {
    void xg.ui.bulletin({ text: t("sent").replace("{n}", String(ok)), icon: xg.icons.animation("success") });
  } else if (failure !== null) {
    void xg.ui.bulletin({ text: t("sendFailed").replace("{e}", failure), icon: xg.icons.animation("error") });
  }
}
async function pickTemplate() {
  const items = list();
  if (items.length === 0) return null;
  const index = await xg.ui.chooser({
    title: t("title"),
    items: items.map((item) => ({ text: item.name, subtitle: preview(item) }))
  });
  return index === null ? null : items[index] ?? null;
}
async function promptNew() {
  const name = await xg.ui.prompt({ title: t("name"), hint: t("nameHint"), value: "" });
  if (name === null) return;
  const trimmedName = name.trim();
  if (trimmedName === "") {
    void xg.ui.bulletin({ text: t("invalidName"), icon: xg.icons.animation("error") });
    return;
  }
  if (list().some((item) => item.name === trimmedName)) {
    void xg.ui.bulletin({ text: t("nameTaken"), icon: xg.icons.animation("error") });
    return;
  }
  const text = await xg.ui.prompt({ title: t("text"), hint: t("textHint"), value: "" });
  if (text === null) return;
  if (text.trim() === "") {
    void xg.ui.bulletin({ text: t("invalidText"), icon: xg.icons.animation("error") });
    return;
  }
  save([...list(), { id: `tpl-${Date.now()}`, name: trimmedName, text }]);
  page.invalidate();
}
var page = xg.ui.settingsPage({
  title: t("title"),
  items: () => {
    const items = [
      xg.ui.button({ id: "new", text: t("newTemplate"), icon: xg.icons.common("plus"), onClick: () => void promptNew() })
    ];
    const items0 = list();
    if (items0.length === 0) items.push(xg.ui.separator(t("empty")));
    for (const template of items0) {
      items.push(xg.ui.button({
        id: template.id,
        text: template.name,
        subtitle: preview(template),
        icon: xg.icons.common("copy"),
        onClick: (anchor) => {
          anchor.openMenu([
            {
              text: t("sendToChats"),
              onClick: () => {
                void (async () => {
                  const peers = await xg.ui.selectPeers({ title: t("sendToChats") });
                  if (peers === null) return;
                  await sendToPeers(template, peers, { silent: true });
                })();
              }
            },
            {
              text: t("editName"),
              onClick: () => {
                void (async () => {
                  const value = await xg.ui.prompt({ title: t("name"), value: template.name });
                  if (value === null || value.trim() === "") return;
                  const name = value.trim();
                  if (list().some((item) => item.id !== template.id && item.name === name)) {
                    void xg.ui.bulletin({ text: t("nameTaken"), icon: xg.icons.animation("error") });
                    return;
                  }
                  save(list().map((item) => item.id === template.id ? { ...item, name } : item));
                  page.invalidate();
                })();
              }
            },
            {
              text: t("editText"),
              onClick: () => {
                void (async () => {
                  const value = await xg.ui.prompt({ title: t("text"), value: template.text });
                  if (value === null) return;
                  if (value.trim() === "") {
                    void xg.ui.bulletin({ text: t("invalidText"), icon: xg.icons.animation("error") });
                    return;
                  }
                  save(list().map((item) => item.id === template.id ? { ...item, text: value } : item));
                  page.invalidate();
                })();
              }
            },
            "separator",
            {
              text: t("delete"),
              danger: true,
              onClick: () => {
                void (async () => {
                  const answer = await xg.ui.dialog({
                    title: t("delete"),
                    message: t("deleteConfirm"),
                    positive: t("delete"),
                    negative: t("cancel")
                  });
                  if (answer !== "positive") return;
                  save(list().filter((item) => item.id !== template.id));
                  page.invalidate();
                })();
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
xg.registerGlobalAction({
  id: "open",
  text: t("title"),
  icon: xg.icons.common("copy"),
  callback: () => {
    xg.ui.openPage(page);
  }
});
xg.registerChatAction({
  id: "send-here",
  text: t("sendHere"),
  icon: xg.icons.common("reply"),
  callback: (ctx) => {
    void (async () => {
      const template = await pickTemplate();
      if (template === null) return;
      await sendToPeers(template, [ctx.dialogId], { topicId: ctx.topicId ?? null });
    })();
  }
});
console.log("templates ready");
