// ==XgPlugin==
// @name         GoogleThat+
// @id           xgram.google-that
// @author       @shareui/@doctashare & @zwylair (original), Xgram port
// @version      1.0.0
// @description  Turns any query into a search-engine link with the .search command: Google, Bing, DuckDuckGo, Yandex and more
// @description:fa هر عبارتی را با دستور search. به لینک موتور جستجو تبدیل می‌کند: گوگل، بینگ، داک‌داک‌گو، یاندکس و بیشتر
// @icon         xg://search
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

// src/google-that/index.ts
var STRINGS = {
  engine: { en: "Search engine", ru: "Поисковая система", fa: "موتور جستجو" },
  command: { en: "Command", ru: "Команда", fa: "دستور" },
  commandInfo: {
    en: "The word that triggers the link, e.g. .search cats",
    ru: "Слово, запускающее ссылку, например .search cats",
    fa: "واژه‌ای که لینک را می‌سازد، مثلا search. cats"
  },
  suffix: { en: 'Add a "click" hint to the link', ru: "Добавлять «жми» к ссылке", fa: "افزودن راهنمای «کلیک کنید» به لینک" },
  query: { en: "Query", ru: "Запрос", fa: "جستجو" },
  result: { en: "Result", ru: "Результат", fa: "نتیجه" },
  click: { en: " <- click", ru: " <-- жми", fa: " <- کلیک کنید" },
  emptyCommand: { en: "Command must not be empty", ru: "Команда не может быть пустой", fa: "دستور نمی‌تواند خالی باشد" },
  enterQuery: { en: "Enter a query after the command", ru: "Введите запрос после команды", fa: "بعد از دستور عبارت جستجو را بنویسید" }
};
var t = makeT(STRINGS);
var SET_COMMAND = "command";
var SET_ENGINE = "engine";
var SET_SUFFIX = "suffix";
var ENGINES = [
  { name: "Google", url: "https://www.google.com/search?q=" },
  { name: "Bing", url: "https://www.bing.com/search?q=" },
  { name: "Yahoo", url: "https://search.yahoo.com/search?p=" },
  { name: "DuckDuckGo", url: "https://duckduckgo.com/?q=" },
  { name: "Baidu", url: "https://www.baidu.com/s?wd=" },
  { name: "Yandex", url: "https://yandex.com/search/?text=" },
  { name: "Ecosia", url: "https://www.ecosia.org/search?q=" },
  { name: "LetMeGoogleThatForYou", url: "https://letmegooglethat.com/?q=" }
];
function command() {
  const value = (localStorage.getItem(SET_COMMAND) ?? ".search").trim();
  return value === "" ? ".search" : value;
}
function suffixOn() {
  return (localStorage.getItem(SET_SUFFIX) ?? "1") === "1";
}
function engineIndex() {
  const raw = Number(localStorage.getItem(SET_ENGINE) ?? "0");
  return Number.isInteger(raw) && raw >= 0 && raw < ENGINES.length ? raw : 0;
}
xg.interceptSendMessage({}, (ctx) => {
  const text = ctx.message.text.text.trim();
  const cmd = command();
  const lower = text.toLowerCase();
  if (!lower.startsWith(cmd.toLowerCase() + " ")) return "send";
  const query = text.slice(cmd.length).trim();
  if (query === "") {
    void xg.ui.bulletin({ text: t("enterQuery"), icon: xg.icons.common("search") });
    return "drop";
  }
  const engine = ENGINES[engineIndex()];
  const url = engine.url + encodeURIComponent(query);
  const parts = [
    xg.utils.md`**${t("query")}:** \`${query}\``,
    xg.utils.md`**${t("engine")}:** ${engine.name}`,
    xg.utils.md`[${t("result")}](${url})${suffixOn() ? t("click") : ""}`
  ];
  ctx.message.text = xg.utils.joinTextWithEntities(parts, "\n");
  return "send";
});
var page = xg.ui.settingsPage({
  title: "GoogleThat+",
  items: () => {
    const engine = ENGINES[engineIndex()];
    const items = [
      xg.ui.header(t("command")),
      xg.ui.button({
        id: "command",
        text: t("command"),
        subtitle: command(),
        icon: xg.icons.common("edit"),
        onClick: () => {
          void (async () => {
            const value = await xg.ui.prompt({ title: t("command"), hint: t("commandInfo"), value: command() });
            if (value === null) return;
            if (value.trim() === "") {
              void xg.ui.bulletin({ text: t("emptyCommand"), icon: xg.icons.animation("error") });
              return;
            }
            localStorage.setItem(SET_COMMAND, value.trim());
            page.invalidate();
          })();
        }
      }),
      xg.ui.select({
        id: "engine",
        text: t("engine"),
        icon: xg.icons.common("search"),
        items: ENGINES.map((e) => e.name),
        selected: engineIndex(),
        onChange: (index) => {
          localStorage.setItem(SET_ENGINE, String(index));
          page.invalidate();
        }
      }),
      xg.ui.check({
        id: "suffix",
        text: t("suffix"),
        icon: xg.icons.common("link"),
        checked: suffixOn(),
        onChange: (checked) => {
          localStorage.setItem(SET_SUFFIX, checked ? "1" : "0");
        }
      })
    ];
    return items;
  }
});
void xg.registerSettings(page);
