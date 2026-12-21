// ==XgPlugin==
// @name         Modrinth Search
// @id           xgram.modrinth-search
// @author       @shareui/@doctashare (original), Xgram port
// @version      1.0.0
// @description  Searches modrinth.com from the chat with the .srcmod/.srctp/.srcplug/.srcdata/.srcshd commands and sends the top hit as a card
// @description:fa با دستورهای srcmod. و srctp. و srcplug. و srcdata. و srcshd. از گفتگو در modrinth.com جستجو می‌کند و بهترین نتیجه را به‌شکل کارت می‌فرستد
// @icon         xg://search
// @grant        interceptSendMessage
// @grant        account.write(send)
// @grant        fetch(api.modrinth.com)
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

// src/modrinth-search/index.ts
var STRINGS = {
  title: { en: "Modrinth Search", ru: "Поиск Modrinth", fa: "جستجوی Modrinth" },
  usageTitle: { en: "Commands", ru: "Команды", fa: "دستورها" },
  usage: {
    en: ".srcmod — mods\n.srctp — resource packs\n.srcplug — plugins\n.srcdata — datapacks\n.srcshd — shaders",
    ru: ".srcmod — моды\n.srctp — ресурспаки\n.srcplug — плагины\n.srcdata — датапаки\n.srcshd — шейдеры",
    fa: "srcmod. — مادها\nsrctp. — پک منابع\nsrcplug. — پلاگین‌ها\nsrcdata. — دیتاپک‌ها\nsrcshd. — شیدرها"
  },
  usageHint: { en: "Append the query, e.g. .srcmod sodium", ru: "Добавьте запрос, например: .srcmod sodium", fa: "عبارت را در انتهای دستور بنویسید، مثلاً srcmod. sodium" },
  searching: { en: "Searching modrinth.com…", ru: "Ищу на modrinth.com…", fa: "در حال جستجو در modrinth.com…" },
  usageCmd: { en: "Usage: {cmd} <query>", ru: "Пример: {cmd} <запрос>", fa: "قالب درست: {cmd} <عبارت>" },
  notFound: { en: "Nothing found", ru: "Ничего не найдено", fa: "چیزی پیدا نشد" },
  unreachable: { en: "modrinth.com is not responding — try again later", ru: "modrinth.com не отвечает — попробуйте позже", fa: "modrinth.com پاسخ نمی‌دهد — بعداً تلاش کنید" },
  connection: { en: "Network error — check your internet", ru: "Ошибка сети — проверьте интернет", fa: "خطای شبکه — اینترنت را بررسی کنید" },
  error: { en: "Search error: {e}", ru: "Ошибка поиска: {e}", fa: "خطای جستجو: {e}" },
  downloads: { en: "Downloads", ru: "Загрузки", fa: "دانلودها" },
  description: { en: "Description", ru: "Описание", fa: "توضیح" },
  download: { en: "Download", ru: "Скачать", fa: "دانلود" }
};
var t = makeT(STRINGS);
var API_URL = "https://api.modrinth.com/v2/search";
var COMMANDS = {
  ".srcmod": "mod",
  ".srctp": "resourcepack",
  ".srcplug": "plugin",
  ".srcdata": "datapack",
  ".srcshd": "shader"
};
async function searchOnce(query, projectType) {
  const facets = JSON.stringify([[`project_type:${projectType}`]]);
  const url = `${API_URL}?query=${encodeURIComponent(query)}&facets=${encodeURIComponent(facets)}&limit=1`;
  const response = await fetch(url, { timeout: 1e4 });
  if (response.status >= 500) throw new Error("hosting");
  if (response.status >= 400) throw new Error(response.status === 404 ? "not-found" : `api-${response.status}`);
  if (!response.ok) throw new Error("general");
  const data = await response.json();
  const hits = data.hits ?? [];
  return hits.length > 0 ? hits[0] : null;
}
function fmtNumber(value) {
  const n = Number(value);
  if (!Number.isFinite(n) || n <= 0) return "0";
  if (n >= 1e6) return `${(n / 1e6).toFixed(1)}M`;
  if (n >= 1e3) return `${(n / 1e3).toFixed(1)}K`;
  return String(Math.round(n));
}
function cardOf(hit, projectType) {
  const name = String(hit.title ?? "");
  const author = String(hit.author ?? "");
  const authorUrl = `https://modrinth.com/user/${encodeURIComponent(author)}`;
  const slug = String(hit.slug ?? "");
  const url = `https://modrinth.com/${projectType}/${slug}`;
  const downloads = fmtNumber(hit.downloads);
  const desc = String(hit.description ?? "").trim();
  const head = author === "" ? xg.utils.md`**${name}**` : xg.utils.md`**${name}** by [${author}](${authorUrl})`;
  return xg.utils.joinTextWithEntities([
    head,
    xg.utils.md`${t("downloads")}: ${downloads}`,
    xg.utils.md`${t("description")}: ${desc}`,
    xg.utils.md`[${t("download")}](${url})`
  ], "\n");
}
xg.interceptSendMessage({}, (ctx) => {
  const text = ctx.message.text.text.trim();
  const lower = text.toLowerCase();
  let projectType = null;
  let command = "";
  for (const cmd of Object.keys(COMMANDS)) {
    if (lower.startsWith(cmd)) {
      command = cmd;
      projectType = COMMANDS[cmd];
      break;
    }
  }
  if (projectType === null) return "send";
  const query = text.slice(command.length).trim();
  if (query === "") {
    void xg.ui.bulletin({ text: t("usageCmd").replace("{cmd}", command), icon: xg.icons.animation("error") });
    return "drop";
  }
  void (async () => {
    try {
      void xg.ui.bulletin({ text: t("searching"), icon: xg.icons.animation("info") });
      const hit = await searchOnce(query, projectType);
      if (hit === null) {
        await ctx.account.sendMessage(ctx.message.peer, t("notFound"), {
          replyToMessageId: ctx.message.reply?.messageId,
          topicId: ctx.message.topicId ?? void 0
        });
        return;
      }
      await ctx.account.sendMessage(ctx.message.peer, cardOf(hit, projectType), {
        replyToMessageId: ctx.message.reply?.messageId,
        topicId: ctx.message.topicId ?? void 0
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      const text2 = message === "hosting" ? t("unreachable") : message === "not-found" ? t("notFound") : message === "general" || message.startsWith("api-") ? t("error").replace("{e}", message) : t("connection");
      void xg.ui.bulletin({ text: text2, icon: xg.icons.animation("error") });
    }
  })();
  return "drop";
});
var page = xg.ui.settingsPage({
  title: "Modrinth Search",
  items: () => [
    xg.ui.header(t("usageTitle")),
    xg.ui.separator(t("usage")),
    xg.ui.separator(t("usageHint"))
  ]
});
xg.registerSettings(page);
console.log("modrinth-search ready");
