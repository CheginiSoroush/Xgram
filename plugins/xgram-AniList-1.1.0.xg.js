// ==XgPlugin==
// @name         AniList
// @id           xgram.anilist
// @author       @Islite (original), Xgram port
// @version      1.1.0
// @description  Searches AniList with the .anime command: a result picker with cover art (tap to send) or a direct card — score, status, episodes, genres, studios, next airing and link
// @description:fa با دستور anime. در AniList جستجو می‌کند: انتخابگر نتیجه با کاور (لمس برای ارسال) یا کارت مستقیم — امتیاز، وضعیت، قسمت‌ها، ژانرها، استودیوها، قسمت بعدی و لینک
// @icon         xg://star
// @grant        interceptSendMessage
// @grant        fetch(graphql.anilist.co)
// @grant        fetch(s4.anilist.co)
// @grant        fetch(img.anili.st)
// @grant        fs
// @grant        account.write(send)
// @plugin-api   1
// @platform     android
// @xg-tags      tools fun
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
  const lang2 = appLang();
  return (key) => strings[key]?.[lang2] ?? strings[key]?.en ?? key;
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

// src/anilist/index.ts
var STRINGS = {
  title: { en: "AniList", ru: "AniList", fa: "AniList" },
  usage: { en: ".anime <query>", ru: ".аниме <запрос>", fa: "anime. <عبارت>" },
  usageHint: {
    en: "Searches AniList for the anime and sends its card. .аниме works too.",
    ru: "Ищет аниме на AniList и отправляет карточку. Работает и .аниме.",
    fa: "در AniList جستجو می‌کند و کارت انیمه را می‌فرستد. دستور anime. هم کار می‌کند."
  },
  searching: { en: "Searching AniList…", ru: "Ищу на AniList…", fa: "در حال جستجو در AniList…" },
  notFound: { en: "Nothing found", ru: "Ничего не найдено", fa: "چیزی پیدا نشد" },
  error: { en: "Search error: {e}", ru: "Ошибка поиска: {e}", fa: "خطای جستجو: {e}" },
  rateLimit: { en: "Too fast — try again in a moment", ru: "Слишком часто — попробуйте чуть позже", fa: "بسیار سریع — کمی بعد تلاش کنید" },
  cover: { en: "Send cover as photo", ru: "Отправлять обложку фото", fa: "ارسال کاور به‌صورت عکس" },
  coverSub: { en: "The card becomes the photo caption; falls back to text when the cover is unavailable", ru: "Карточка становится подписью к фото; без обложки уходит текстом", fa: "کارت به‌عنوان کپشن عکس می‌آید؛ اگر کاور در دسترس نباشد متن فرستاده می‌شود" },
  excludeAdult: { en: "Exclude adult content", ru: "Исключать хентай", fa: "بدون محتوای بزرگسال" },
  excludeAdultSub: { en: "Skips hentai results in the search", ru: "Не показывать хентай-результаты", fa: "نتایج هنتای در جستجو نشان داده نمی‌شوند" },
  showDescription: { en: "Include description", ru: "Показывать описание", fa: "نمایش توضیحات" },
  showDescriptionSub: { en: "Append the anime synopsis to the card", ru: "Добавлять синопсис в карточку", fa: "خلاصهٔ داستان به کارت اضافه می‌شود" },
  episodes: { en: "ep.", ru: "эп.", fa: "قسمت" },
  minutes: { en: "min", ru: "мин", fa: "دقیقه" },
  movie: { en: "movie", ru: "фильм", fa: "فیلم" },
  series: { en: "series", ru: "сериал", fa: "سریال" },
  studios: { en: "Studios", ru: "Студии", fa: "استودیوها" },
  open: { en: "Open on AniList", ru: "Открыть на AniList", fa: "نمایش در AniList" },
  mal: { en: "MAL", ru: "MAL", fa: "MAL" },
  epIn: { en: "EP {n} in {time}", ru: "ЭП {n} через {time}", fa: "قسمت {n} تا {time}" },
  days: { en: "d", ru: "д", fa: "روز" },
  hours: { en: "h", ru: "ч", fa: "ساعت" },
  minutesShort: { en: "m", ru: "м", fa: "دقیقه" },
  picker: { en: "Result picker", ru: "Выбор результата", fa: "انتخابگر نتیجه" },
  pickerSub: {
    en: ".anime opens a picker with the top results (cover art, tap to send) instead of sending the first match; engines without the surface UI always send the first match",
    ru: ".anime открывает выбор из топ-результатов (с обложками, тап — отправить) вместо отправки первого; движки без surface-UI всегда шлют первый результат",
    fa: "دستور anime. انتخابگری با نتایج برتر باز می‌کند (با کاور، با لمس ارسال می‌شود) به‌جای ارسال اولین نتیجه؛ موتورهای بدون رابط سطحی همیشه اولین نتیجه را می‌فرستند"
  },
  pickHint: { en: "Tap a result to send its card", ru: "Нажмите на результат, чтобы отправить карточку", fa: "برای ارسال کارت، یک نتیجه را لمس کنید" }
};
var t = makeT(STRINGS);
var lang = appLang();
var GRAPHQL_URL = "https://graphql.anilist.co";
var LINK_URL = "https://anilist.co/anime/";
var COVER_DIR = "covers";
var MIN_INTERVAL_MS = 700;
var CACHE_MAX = 10;
var STATUS_LABEL = {
  FINISHED: { en: "Completed", ru: "Завершён", fa: "تمام‌شده" },
  RELEASING: { en: "Ongoing", ru: "Онгоинг", fa: "در حال پخش" },
  NOT_YET_RELEASED: { en: "Upcoming", ru: "Анонс", fa: "به‌زودی" },
  CANCELLED: { en: "Cancelled", ru: "Отменён", fa: "لغو‌شده" },
  HIATUS: { en: "Hiatus", ru: "Перерыв", fa: "وقفه" }
};
var FORMAT_LABEL = {
  TV: { en: "TV", ru: "ТВ-сериал", fa: "سریال" },
  TV_SHORT: { en: "TV short", ru: "ТВ-короткометражка", fa: "سریال کوتاه" },
  OVA: { en: "OVA", ru: "OVA", fa: "OVA" },
  ONA: { en: "ONA", ru: "ONA", fa: "ONA" },
  MOVIE: { en: "Movie", ru: "Фильм", fa: "فیلم" },
  SPECIAL: { en: "Special", ru: "Спецвыпуск", fa: "ویژه" },
  SHORT: { en: "Short", ru: "Короткометражка", fa: "کوتاه" },
  MUSIC: { en: "Music", ru: "Музыка", fa: "موزیک" }
};
var SEASON_LABEL = {
  WINTER: { en: "Winter", ru: "зима", fa: "زمستان" },
  SPRING: { en: "Spring", ru: "весна", fa: "بهار" },
  SUMMER: { en: "Summer", ru: "лето", fa: "تابستان" },
  FALL: { en: "Fall", ru: "осень", fa: "پاییز" }
};
var FLAGS = { JP: "🇯🇵", KR: "🇰🇷", CN: "🇰🇳", TW: "🇹🇼" };
var cfg = loadJson("xg-anilist", { cover: true, excludeAdult: true, showDescription: true, picker: true });
function saveCfg() {
  saveJson("xg-anilist", cfg);
}
var lastSearchAt = 0;
var cache = /* @__PURE__ */ new Map();
function localeLabel(table, key) {
  if (typeof key !== "string") return "";
  const entry = table[key];
  return entry ? entry[lang] ?? entry.en ?? key : key;
}
function stripHtml(text) {
  const raw = String(text ?? "");
  return raw.replace(/<br\s*\/?>/gi, "\n").replace(/<[^>]+>/g, "").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&#039;/g, "'").replace(/\n{3,}/g, "\n\n").trim();
}
function truncate(text, max) {
  if (text.length <= max) return text;
  const cut = text.slice(0, Math.max(0, max - 1));
  const lastSpace = cut.lastIndexOf(" ");
  return (lastSpace > max * 0.6 ? cut.slice(0, lastSpace) : cut).trimEnd() + "…";
}
function countdown(unix) {
  const diff = Math.max(0, unix - Date.now() / 1e3);
  const days = Math.floor(diff / 86400);
  const hours = Math.floor(diff % 86400 / 3600);
  const minutes = Math.floor(diff % 3600 / 60);
  const parts = [];
  if (days > 0) parts.push(`${days}${t("days")}`);
  if (hours > 0) parts.push(`${hours}${t("hours")}`);
  if (days === 0 && minutes > 0) parts.push(`${minutes}${t("minutesShort")}`);
  return parts.join(" ") || "0" + t("minutesShort");
}
var SURFACE_API = typeof xg.ui.surface === "function";
var POPUP_RESULTS = 6;
var POPUP_QUERY = `query($search:String,$adult:Boolean){Page(perPage:${POPUP_RESULTS}){media(search:$search,type:ANIME,sort:SEARCH_MATCH,isAdult:$adult){id idMal title{romaji english native userPreferred} format status episodes duration averageScore season seasonYear countryOfOrigin genres description(asHtml:false) coverImage{extraLarge large} studios(isMain:true){nodes{name}} nextAiringEpisode{episode airingAt} trailer{id site}}}}`;
async function searchAnimeList(query) {
  const variables = { search: query, adult: cfg.excludeAdult ? false : null };
  const response = await fetch(GRAPHQL_URL, {
    method: "POST",
    headers: { "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({ query: POPUP_QUERY, variables }),
    timeout: 1e4
  });
  if (!response.ok) throw new Error(`http-${response.status}`);
  const data = await response.json();
  return data.data?.Page?.media ?? [];
}
function metaLine(m) {
  const score = Number(m.averageScore);
  const parts = [];
  if (Number.isFinite(score) && score > 0) parts.push(`⭐ ${(score / 10).toFixed(1)}`);
  const episodes = Number(m.episodes);
  if (Number.isFinite(episodes) && episodes > 0) parts.push(`${episodes} ${t("episodes")}`);
  const format = localeLabel(FORMAT_LABEL, m.format);
  if (format !== "") parts.push(format);
  const status = STATUS_LABEL[String(m.status ?? "")];
  if (status) parts.push(status[lang] ?? status.en ?? "");
  return parts.join(" · ");
}
function openResultPicker(query, send) {
  const titleOf = (m) => {
    const title = m.title ?? {};
    const preferred = String(title.userPreferred ?? title.romaji ?? title.english ?? "?");
    const native = String(title.native ?? "");
    return native !== "" && native !== preferred ? `${preferred} · ${native}` : preferred;
  };
  let results = null;
  let errorText = "";
  const covers = /* @__PURE__ */ new Map();
  const surface = xg.ui.surface({
    title: `${t("title")} — ${query}`.slice(0, 80),
    transient: true,
    content: () => {
      if (errorText !== "") {
        return xg.ui.column({
          spacing: 10,
          children: [
            xg.ui.spacer({ height: 80 }),
            xg.ui.text({ text: t("error").replace("{e}", errorText), align: "center" }),
            xg.ui.text({ text: t("pickHint"), style: "caption", align: "center" })
          ]
        });
      }
      if (results === null) {
        return xg.ui.column({
          spacing: 14,
          children: [
            xg.ui.spacer({ height: 120 }),
            xg.ui.progress({ indeterminate: true }),
            xg.ui.text({ text: t("searching"), style: "caption", align: "center" })
          ]
        });
      }
      if (results.length === 0) {
        return xg.ui.column({
          spacing: 10,
          children: [xg.ui.spacer({ height: 80 }), xg.ui.text({ text: t("notFound"), align: "center" })]
        });
      }
      const rows = results.map((m) => {
        const id = String(m.id ?? "x");
        const cover = covers.get(id);
        const children = [];
        if (cover !== void 0) {
          children.push(xg.ui.image({ source: cover, height: 56, aspect: 0.68, corner: 10 }));
        }
        children.push(xg.ui.column({
          grow: 1,
          spacing: 3,
          children: [
            xg.ui.text({ text: " " + titleOf(m), ellipsize: true, weight: 600 }),
            ...metaLine(m) === "" ? [] : [xg.ui.text({ text: " " + metaLine(m), style: "caption", ellipsize: true })]
          ]
        }));
        return xg.ui.row({
          align: "center",
          grow: 1,
          onClick: () => {
            void (async () => {
              surface.dispose();
              try {
                await send(m);
              } catch (sendError) {
                console.warn("anilist: send failed", sendError);
                void xg.ui.bulletin({ text: t("error").replace("{e}", sendError instanceof Error ? sendError.message : String(sendError)), icon: xg.icons.animation("error") }).catch(() => {
                });
              }
            })();
          },
          children
        });
      });
      return xg.ui.column({
        scroll: true,
        spacing: 4,
        children: [...rows, xg.ui.spacer({ height: 8 }), xg.ui.text({ text: t("pickHint"), style: "caption", align: "center" })]
      });
    }
  });
  surface.open();
  void (async () => {
    try {
      results = await searchAnimeList(query);
      surface.invalidate();
      for (const m of results) {
        const id = String(m.id ?? "x");
        const bytes = await fetchCoverBytes(m);
        if (bytes !== null) {
          try {
            try {
              xg.fs.mkdir(COVER_DIR);
            } catch {
            }
            const path = coverPath(m);
            xg.fs.write(path, bytes);
            covers.set(id, path);
            surface.invalidate();
          } catch (coverError) {
            console.warn("anilist: popup cover cache failed", coverError);
          }
        }
      }
    } catch (searchError) {
      console.warn("anilist: search failed", searchError);
      errorText = searchError instanceof Error ? searchError.message : String(searchError);
      surface.invalidate();
    }
  })();
}
function buildCardParts(m) {
  const title = m.title ?? {};
  const preferred = String(title.userPreferred ?? title.romaji ?? title.english ?? "?");
  const native = String(title.native ?? "");
  const titleLine = native !== "" && native !== preferred ? `${preferred} · ${native}` : preferred;
  const meta = [];
  const score = Number(m.averageScore);
  const parts1 = [];
  if (Number.isFinite(score) && score > 0) parts1.push(`⭐ ${(score / 10).toFixed(1)}/10`);
  const format = localeLabel(FORMAT_LABEL, m.format);
  if (format !== "") parts1.push(format);
  if (parts1.length > 0) meta.push(parts1.join(" · "));
  const parts2 = [];
  const status = STATUS_LABEL[String(m.status ?? "")];
  if (status) parts2.push(status[lang] ?? status.en ?? "");
  const season = localeLabel(SEASON_LABEL, m.season);
  const year = Number(m.seasonYear);
  const flag = FLAGS[String(m.countryOfOrigin ?? "")] ?? "";
  const when = [season, Number.isFinite(year) && year > 0 ? String(year) : ""].filter(Boolean).join(" ");
  if (when !== "") parts2.push(`${flag}${when}`.trim());
  if (parts2.length > 0) meta.push(parts2.join(" · "));
  const parts3 = [];
  const episodes = Number(m.episodes);
  if (Number.isFinite(episodes) && episodes > 0) parts3.push(`${episodes} ${t("episodes")}`);
  const duration = Number(m.duration);
  if (Number.isFinite(duration) && duration > 0) parts3.push(`${duration} ${t("minutes")}`);
  if (parts3.length > 0) meta.push(parts3.join(" · "));
  const genres = Array.isArray(m.genres) ? m.genres.map(String).filter(Boolean) : [];
  if (genres.length > 0) meta.push(genres.slice(0, 6).join(", "));
  const studios = m.studios?.nodes?.map((n) => String(n.name ?? "")).filter(Boolean) ?? [];
  if (studios.length > 0) meta.push(`${t("studios")}: ${studios.slice(0, 3).join(", ")}`);
  const next = m.nextAiringEpisode;
  if (next && typeof next.airingAt === "number" && typeof next.episode === "number") {
    meta.push(`▶ ${t("epIn").replace("{n}", String(next.episode)).replace("{time}", countdown(next.airingAt))}`);
  }
  const links = [];
  const id = String(m.id ?? "");
  links.push(`[${t("open")}](${LINK_URL}${id})`);
  const malId = Number(m.idMal);
  if (Number.isFinite(malId) && malId > 0) links.push(`[${t("mal")}](https://myanimelist.net/anime/${malId})`);
  return {
    titleLine,
    metaLines: meta,
    linkLine: links.join(" · "),
    description: cfg.showDescription ? stripHtml(m.description) : ""
  };
}
function cardText(m, captionLimit) {
  const p = buildCardParts(m);
  const base = xg.utils.joinTextWithEntities(
    [p.titleLine, ...p.metaLines, xg.utils.md(p.linkLine)],
    "\n"
  );
  if (p.description === "") return base;
  const budget = (captionLimit ? 1024 : 4096) - base.text.length - 2;
  if (budget < 40) return base;
  return xg.utils.joinTextWithEntities([base, "\n\n" + truncate(p.description, Math.min(budget, 900))], "");
}
function coverPath(m) {
  return `${COVER_DIR}/${String(m.id ?? "x")}.jpg`;
}
async function fetchCoverBytes(m) {
  const url = String(m.coverImage?.extraLarge ?? m.coverImage?.large ?? "");
  if (!url.startsWith("http")) return null;
  try {
    const response = await fetch(url, { timeout: 15e3 });
    if (!response.ok) return null;
    const buffer = await response.arrayBuffer();
    const bytes = new Uint8Array(buffer);
    return bytes.length > 0 && bytes.length <= 16 * 1024 * 1024 ? bytes : null;
  } catch {
    return null;
  }
}
async function sendCard(m, peer, replyTo, topicId) {
  if (cfg.cover) {
    const bytes = await fetchCoverBytes(m);
    if (bytes !== null) {
      try {
        try {
          xg.fs.mkdir(COVER_DIR);
        } catch {
        }
        const path = coverPath(m);
        xg.fs.write(path, bytes);
        await xg.account().sendMedia(peer, { path }, {
          caption: cardText(m, true),
          replyToMessageId: replyTo ?? void 0,
          topicId: topicId ?? void 0,
          fileName: `${String(m.id ?? "anime")}.jpg`
        });
        return;
      } catch (error) {
        console.warn("anilist: cover send failed, falling back to text", error);
      }
    }
  }
  await xg.account().sendMessage(peer, cardText(m, false), {
    replyToMessageId: replyTo ?? void 0,
    topicId: topicId ?? void 0
  });
}
xg.interceptSendMessage({ text: /^(?:\.anime|\.аниме)(?:\s|$)/i }, (ctx) => {
  const text = ctx.message.text.text.trim();
  const lower = text.toLowerCase();
  const isAnime = lower.startsWith(".anime") || lower.startsWith(".аниме");
  if (!isAnime) return "send";
  const command = lower.startsWith(".anime") ? ".anime" : ".аниме";
  const query = text.slice(command.length).trim();
  void (async () => {
    try {
      if (query === "") {
        void xg.ui.bulletin({ text: t("usage"), icon: xg.icons.animation("error") });
        return;
      }
      const now = Date.now();
      if (now - lastSearchAt < MIN_INTERVAL_MS) {
        void xg.ui.bulletin({ text: t("rateLimit"), icon: xg.icons.animation("error") });
        return;
      }
      lastSearchAt = now;
      const cached = cache.get(query.toLowerCase());
      if (cached !== void 0) {
        await sendCard(cached, ctx.message.peer, ctx.message.reply?.messageId ?? null, ctx.message.topicId);
        return;
      }
      void xg.ui.bulletin({ text: t("searching"), icon: xg.icons.animation("info") });
      if (cfg.picker && SURFACE_API) {
        openResultPicker(query, (m) => sendCard(m, ctx.message.peer, ctx.message.reply?.messageId ?? null, ctx.message.topicId));
        return;
      }
      const media = await searchAnimeList(query);
      const first = media.length > 0 ? media[0] : null;
      if (first === null) {
        void xg.ui.bulletin({ text: t("notFound"), icon: xg.icons.animation("error") });
        return;
      }
      cache.set(query.toLowerCase(), first);
      if (cache.size > CACHE_MAX) {
        const first2 = cache.keys().next();
        if (!first2.done) cache.delete(first2.value);
      }
      await sendCard(first, ctx.message.peer, ctx.message.reply?.messageId ?? null, ctx.message.topicId);
    } catch (error) {
      console.warn("anilist: search failed", error);
      const detail = error instanceof Error ? error.message : String(error);
      void xg.ui.bulletin({ text: t("error").replace("{e}", detail), icon: xg.icons.animation("error") });
    }
  })();
  return "drop";
});
var page = xg.ui.settingsPage({
  title: "AniList",
  items: () => [
    xg.ui.header(t("usage")),
    xg.ui.separator(t("usageHint")),
    xg.ui.check({
      text: t("cover"),
      subtitle: t("coverSub"),
      icon: xg.icons.common("download"),
      checked: cfg.cover,
      onChange: () => {
        cfg = { ...cfg, cover: !cfg.cover };
        saveCfg();
        page.invalidate();
      }
    }),
    xg.ui.check({
      text: t("picker"),
      subtitle: t("pickerSub"),
      icon: xg.icons.common("search"),
      checked: cfg.picker,
      onChange: () => {
        cfg = { ...cfg, picker: !cfg.picker };
        saveCfg();
        page.invalidate();
      }
    }),
    xg.ui.check({
      text: t("excludeAdult"),
      subtitle: t("excludeAdultSub"),
      icon: xg.icons.common("info"),
      checked: cfg.excludeAdult,
      onChange: () => {
        cfg = { ...cfg, excludeAdult: !cfg.excludeAdult };
        saveCfg();
        page.invalidate();
      }
    }),
    xg.ui.check({
      text: t("showDescription"),
      subtitle: t("showDescriptionSub"),
      icon: xg.icons.common("info"),
      checked: cfg.showDescription,
      onChange: () => {
        cfg = { ...cfg, showDescription: !cfg.showDescription };
        saveCfg();
        page.invalidate();
      }
    })
  ]
});
xg.registerSettings(page);
console.log("anilist ready");
