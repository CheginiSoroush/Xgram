// ==XgPlugin==
// @name         Custom marks
// @id           xgram.custom-marks
// @author       Xgram
// @version      1.0.0
// @description  Your own text for the "edited" and "deleted" marks on messages
// @description:uk Власний текст для міток «змінено» і «видалено» на повідомленнях
// @description:ru Свой текст для меток «изменено» и «удалено» на сообщениях
// @icon         xg://edit
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags  ui chat
// ==/XgPlugin==


// src/i18n.ts
function appLang() {
  try {
    const LocaleController2 = xg.jvm.cls("org.telegram.messenger.LocaleController");
    const short = String(LocaleController2.callStatic("getInstance").call("getCurrentLocaleInfo").getField("shortName")).toLowerCase();
    if (short.startsWith("uk")) return "uk";
    if (short.startsWith("ru")) return "ru";
  } catch {
  }
  return "en";
}
var STRINGS = {
  header: { en: "Marks", uk: "Мітки", ru: "Метки" },
  edited: { en: "Edited mark", uk: "Мітка редагування", ru: "Метка редактирования" },
  deleted: { en: "Deleted mark", uk: "Мітка видалення", ru: "Метка удаления" },
  prompt: { en: "Leave empty for the default text", uk: "Порожнє поле повертає стандартний текст", ru: "Пустое поле вернёт стандартный текст" },
  default: { en: "default", uk: "стандартна", ru: "стандартная" },
  note: {
    en: 'Applies to messages drawn after the change: reopen the chat. The deleted text shows when the deleted mark style is "text".',
    uk: "Застосовується до повідомлень, які малюються після зміни: перевідкрийте чат. Текст видалення видно, коли стиль мітки видалення — «текст».",
    ru: "Применяется к сообщениям, которые рисуются после изменения: переоткройте чат. Текст удаления виден, когда стиль метки удаления — «текст»."
  },
  unsupported: {
    en: "Hooking is not available on this device.",
    uk: "Хуки недоступні на цьому пристрої.",
    ru: "Хуки недоступны на этом устройстве."
  }
};
function t(key) {
  return STRINGS[key][appLang()];
}

// src/index.ts
var ConcurrentHashMap = xg.jvm.cls("java.util.concurrent.ConcurrentHashMap");
var LocaleController = xg.jvm.cls("org.telegram.messenger.LocaleController");
var MARKS = [
  { id: "edited", key: "EditedMessage" },
  { id: "deleted", key: "InuDeletedMarkText" }
];
var texts = new ConcurrentHashMap();
var ids = /* @__PURE__ */ new Map();
function resId(key) {
  try {
    return Number(xg.jvm.cls("org.telegram.messenger.R$string").getStaticField(key));
  } catch (error) {
    console.warn(`no resource ${key}`, error);
    return null;
  }
}
var stored = (id) => localStorage.getItem(id) ?? "";
function apply(mark) {
  const text = stored(mark.id).trim();
  const res = ids.get(mark.key);
  for (const key of [mark.key, ...res ? [res] : []]) {
    if (text === "") texts.remove(key);
    else texts.put(key, text);
  }
}
for (const mark of MARKS) {
  const id = resId(mark.key);
  if (id !== null) ids.set(mark.key, `#${id}`);
  apply(mark);
}
var hooked = true;
try {
  xg.xposed.hookMethod(
    LocaleController.getDeclaredMethod("getStringInternal(Ljava/lang/String;I)Ljava/lang/String;"),
    {
      after: xg.xposed.routine({
        v: 1,
        source: `
        (ctx: any) => {
                const key = ctx.args[0] === null ? '#' + ctx.args[1] : ctx.args[0]
                const text = texts.get(key)
                if (text !== null) ctx.setReturnValue(text)
              }`,
        captures: ["texts"],
        slots: 1,
        code: [
          ["capture", 0],
          ["arg", [0]],
          ["eq", 1, [null]],
          ["jumpIfFalsy", 2, 8],
          ["arg", [1]],
          ["add", ["#"], 4],
          ["setSlot", 0, 5],
          ["jump", 10],
          ["arg", [0]],
          ["setSlot", 0, 8],
          ["getSlot", 0],
          ["call", 0, ["get"], [10]],
          ["ne", 11, [null]],
          ["jumpIfFalsy", 12, 15],
          ["setResult", 11]
        ],
        tries: []
      }, [texts])
    }
  );
} catch (error) {
  hooked = false;
  console.warn("cannot hook LocaleController.getStringInternal", error);
}
var page = xg.ui.settingsPage({
  title: "Custom marks",
  items: () => [
    xg.ui.header(t("header")),
    ...MARKS.map((mark) => xg.ui.button({
      id: mark.id,
      text: t(mark.id),
      value: stored(mark.id) === "" ? t("default") : stored(mark.id),
      onClick: async () => {
        const value = await xg.ui.prompt({ title: t(mark.id), hint: t("prompt"), value: stored(mark.id), selectAll: true });
        if (value === null) return;
        localStorage.setItem(mark.id, value.trim());
        apply(mark);
        page.invalidate();
      }
    })),
    xg.ui.separator(hooked ? t("note") : t("unsupported"))
  ]
});
xg.registerSettings(page);
