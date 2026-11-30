// ==XgPlugin==
// @name         Yandex
// @id           xgram.yandex
// @author       Xgram
// @version      1.2.0
// @description  Yandex Cloud Translate and Yandex static maps
// @grant        fetch(translate.api.cloud.yandex.net)
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags  ai integrations
// ==/XgPlugin==


// src/i18n.ts
function appLang() {
  try {
    const LocaleController2 = xg.jvm.cls("org.telegram.messenger.LocaleController");
    const short = String(LocaleController2.callStatic("getInstance").call("getCurrentLocaleInfo").getField("shortName")).toLowerCase();
    if (short.startsWith("uk")) return "uk";
    if (short.startsWith("ru")) return "ru";
    if (short.startsWith("fa")) return "fa";
  } catch {
  }
  try {
    const JLocale2 = xg.jvm.cls("java.util.Locale");
    const lang = String(JLocale2.callStatic("getDefault").call("getLanguage")).toLowerCase();
    if (lang.startsWith("uk")) return "uk";
    if (lang.startsWith("ru")) return "ru";
    if (lang.startsWith("fa")) return "fa";
  } catch {
  }
  return "en";
}
var STRINGS = {
  provider_name: {
    uk: "Yandex Translate",
    ru: "Yandex Translate",
    en: "Yandex Translate",
    fa: "مترجم Yandex"
  },
  key_title: {
    uk: "Ключ API Yandex",
    ru: "API-ключ Yandex",
    en: "Yandex API key",
    fa: "کلید API Yandex"
  },
  not_set: {
    uk: "Не вказано",
    ru: "Не задан",
    en: "Not set",
    fa: "تعیین نشده"
  },
  maps_title: {
    uk: "Yandex",
    ru: "Yandex",
    en: "Yandex",
    fa: "Yandex"
  },
  maps_subtitle: {
    uk: "Використовується, коли додаток створює прев'ю з картографічного сервісу",
    ru: "Используется, когда приложение строит превью из картографического сервиса",
    en: "Used whenever the app builds a preview from a map service",
    fa: "زمانی استفاده می‌شود که برنامه پیش‌نمایشی از سرویس نقشه می‌سازد"
  },
  hook_failed: {
    uk: "Цей пристрій не підтримує перехоплення, необхідні для плагіна",
    ru: "Это устройство не поддерживает перехваты, необходимые для плагина",
    en: "This device does not allow the hooks the plugin needs",
    fa: "این دستگاه از قلاب‌های مورد نیاز این پلاگین پشتیبانی نمی‌کند"
  },
  maps_choice_subtitle: {
    uk: "Прев'ю геопозиції зі статичних карт Yandex",
    ru: "Превью геопозиции со статических карт Yandex",
    en: "Location previews from Yandex static maps",
    fa: "پیش‌نمایش موقعیت مکانی از نقشه‌های ایستای Yandex"
  },
  err_no_key: {
    uk: "Вкажіть API-ключ Yandex у налаштуваннях постачальника перекладу",
    ru: "Укажите API-ключ Yandex в настройках поставщика перевода",
    en: "Set the Yandex API key in the translation provider settings",
    fa: "کلید API Yandex را در تنظیمات ارائه‌دهنده ترجمه وارد کنید"
  },
  err_status: {
    uk: "Yandex Translate відповів зі статусом {0}",
    ru: "Yandex Translate ответил со статусом {0}",
    en: "Yandex Translate answered {0}",
    fa: "مترجم Yandex با وضعیت {0} پاسخ داد"
  },
  err_empty: {
    uk: "Yandex Translate повернув порожній результат",
    ru: "Yandex Translate вернул пустой результат",
    en: "Yandex Translate returned an empty result",
    fa: "مترجم Yandex نتیجه خالی برگرداند"
  }
};
function t(key) {
  const l = appLang();
  const entry = STRINGS[key];
  if (!entry) return key;
  return entry[l] ?? entry.en;
}
function tf(key, ...args) {
  let str = t(key);
  for (let i = 0; i < args.length; i++) {
    str = str.replace(new RegExp(`\\{${i}\\}`, "g"), String(args[i]));
  }
  return str;
}

// src/index.ts
var KEY = "apiKey";
var MAPS = "maps";
var ENDPOINT = "https://translate.api.cloud.yandex.net/translate/v2/translate";
function apiKey() {
  return localStorage.getItem(KEY) ?? "";
}
function normalize(code) {
  const lower = code.toLowerCase();
  if (["zh-cn", "zh-hans", "zh-hant", "zh-tw"].includes(lower)) return "zh";
  return lower === "iw" ? "he" : lower;
}
xg.registerTranslationProvider({
  id: "yandex",
  name: "Yandex Translate",
  async translate({ texts, to, signal }) {
    const key = apiKey();
    if (key === "") throw new Error(t("err_no_key"));
    const response = await fetch(ENDPOINT, {
      method: "POST",
      headers: { "Content-Type": "application/json", "Authorization": `Api-Key ${key}` },
      body: JSON.stringify({ targetLanguageCode: normalize(to), texts }),
      signal
    });
    if (!response.ok) throw new Error(tf("err_status", response.status));
    const data = await response.json();
    const translations = data.translations ?? [];
    if (translations.length !== texts.length) throw new Error(t("err_empty"));
    return translations.map((item) => item.text ?? "");
  }
});
var AtomicBoolean = xg.jvm.cls("java.util.concurrent.atomic.AtomicBoolean");
var AndroidUtilities = xg.jvm.cls("org.telegram.messenger.AndroidUtilities");
var LocaleController = xg.jvm.cls("org.telegram.messenger.LocaleController");
var JMath = xg.jvm.cls("java.lang.Math");
var JString = xg.jvm.cls("java.lang.String");
var JLocale = xg.jvm.cls("java.util.Locale");
var useMaps = new AtomicBoolean(localStorage.getItem(MAPS) === "1");
var LANGS = ["ru_RU", "tr_TR"];
var WITH_MARKER = "https://static-maps.yandex.ru/1.x/?ll=%.6f,%.6f&z=%d&size=%d,%d&l=map&scale=%d&pt=%.6f,%.6f,vkbkm&lang=%s";
var PLAIN = "https://static-maps.yandex.ru/1.x/?ll=%.6f,%.6f&z=%d&size=%d,%d&l=map&scale=%d&lang=%s";
var hooked = true;
try {
  xg.xposed.hookMethod(AndroidUtilities.getDeclaredMethod("formapMapUrl(IDDIIZII)Ljava/lang/String;"), {
    before: xg.xposed.routine({
      v: 1,
      source: `
      (ctx: any) => {
            if (!useMaps.get()) return
            const scale = JMath.round(JMath.min(2.0, JMath.ceil(AndroidUtilities.density)))
            const short = LocaleController.getInstance().getCurrentLocaleInfo().shortName
            let lang = 'en_US'
            for (const candidate of LANGS) {
              const lowered: any = candidate.toLowerCase()
              if (lowered.contains(short)) lang = candidate
            }
            const lat = ctx.args[1]
            const lon = ctx.args[2]
            const width = ctx.args[3] * scale
            const height = ctx.args[4] * scale
            if (ctx.args[5]) {
              ctx.setReturnValue(JString.format(JLocale.US, WITH_MARKER, [lon, lat, ctx.args[6], width, height, scale, lon, lat, lang]))
            } else {
              ctx.setReturnValue(JString.format(JLocale.US, PLAIN, [lon, lat, ctx.args[6], width, height, scale, lang]))
            }
          }`,
      captures: ["useMaps", "JMath", "AndroidUtilities", "LocaleController", "LANGS", "JString", "JLocale", "WITH_MARKER", "PLAIN"],
      slots: 1,
      code: [
        ["capture", 0],
        ["capture", 1],
        ["capture", 2],
        ["capture", 3],
        ["capture", 4],
        ["capture", 5],
        ["capture", 6],
        ["capture", 7],
        ["capture", 8],
        ["call", 0, ["get"], []],
        ["not", 9],
        ["jumpIfFalsy", 10, 13],
        ["return"],
        ["get", 2, ["density"]],
        ["call", 1, ["ceil"], [13]],
        ["call", 1, ["min"], [[2], 14]],
        ["call", 1, ["round"], [15]],
        ["call", 3, ["getInstance"], []],
        ["call", 17, ["getCurrentLocaleInfo"], []],
        ["get", 18, ["shortName"]],
        ["setSlot", 0, ["en_US"]],
        ["iterate", 4],
        ["advance", 21, 28],
        ["call", 22, ["toLowerCase"], []],
        ["call", 23, ["contains"], [19]],
        ["jumpIfFalsy", 24, 27],
        ["setSlot", 0, 22],
        ["loop", 22],
        ["arg", [1]],
        ["arg", [2]],
        ["arg", [3]],
        ["mul", 30, 16],
        ["arg", [4]],
        ["mul", 32, 16],
        ["arg", [5]],
        ["jumpIfFalsy", 34, 43],
        ["get", 6, ["US"]],
        ["arg", [6]],
        ["getSlot", 0],
        ["array", [29, 28, 37, 31, 33, 16, 29, 28, 38]],
        ["call", 5, ["format"], [36, 7, 39]],
        ["setResult", 40],
        ["jump", 49],
        ["get", 6, ["US"]],
        ["arg", [6]],
        ["getSlot", 0],
        ["array", [29, 28, 44, 31, 33, 16, 45]],
        ["call", 5, ["format"], [43, 8, 46]],
        ["setResult", 47]
      ],
      tries: []
    }, [useMaps, JMath, AndroidUtilities, LocaleController, LANGS, JString, JLocale, WITH_MARKER, PLAIN])
  });
} catch (error) {
  hooked = false;
  console.warn("hooking is not available", error);
}
var page = xg.ui.settingsPage({
  title: "Yandex",
  items: () => [
    xg.ui.button({
      id: "key",
      text: t("key_title"),
      value: apiKey() === "" ? t("not_set") : "••••••••",
      onClick: async () => {
        const value = await xg.ui.prompt({ title: t("key_title"), value: apiKey(), selectAll: true });
        if (value === null) return;
        localStorage.setItem(KEY, value.trim());
        page.invalidate();
      }
    }),
    xg.ui.check({
      id: "maps",
      text: t("maps_title"),
      subtitle: hooked ? t("maps_subtitle") : t("hook_failed"),
      checked: useMaps.call("get"),
      onChange: (checked) => {
        useMaps.call("set", checked);
        localStorage.setItem(MAPS, checked ? "1" : "0");
      }
    })
  ]
});
xg.registerSettings(page);
