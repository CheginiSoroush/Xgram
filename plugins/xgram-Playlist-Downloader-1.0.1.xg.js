// ==XgPlugin==
// @name         Playlist Downloader
// @id           xgram.playlist-downloader
// @author       @ameerchik6 (original), Xgram port
// @version      1.0.1
// @description  Downloads every music track in a chat in one tap, through the built-in downloader
// @description:fa همه ترک‌های موسیقی یک چت را با یک لمس و از طریق دانلودر خود برنامه دانلود می‌کند
// @icon         xg://download
// @grant        account.read(history, messages)
// @grant        unsafe.fs
// @plugin-api   1
// @platform     android
// @xg-tags      media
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

// src/playlist-downloader/index.ts
var STRINGS = {
  menu: { en: "Download playlist", ru: "Скачать плейлист", fa: "دانلود پلی‌لیست" },
  alreadyRunning: { en: "A download is already running", ru: "Загрузка уже идёт", fa: "یک دانلود در حال اجراست" },
  scanning: { en: "Scanning the chat…", ru: "Проверка чата…", fa: "بررسی چت…" },
  noTracks: { en: "No tracks found in this chat", ru: "В этом чате нет треков", fa: "در این چت ترکی پیدا نشد" },
  foundTitle: { en: "Download playlist", ru: "Скачать плейлист", fa: "دانلود پلی‌لیست" },
  found: { en: "{n} tracks found. Download them all?", ru: "Найдено треков: {n}. Скачать все?", fa: "{n} ترک پیدا شد. همه دانلود شوند؟" },
  download: { en: "Download", ru: "Скачать", fa: "دانلود" },
  cancel: { en: "Cancel", ru: "Отмена", fa: "لغو" },
  progress: { en: "Downloading {i} of {n}…", ru: "Загрузка {i} из {n}…", fa: "دانلود {i} از {n}…" },
  summary: { en: "Downloaded {ok}, failed {bad}", ru: "Скачано: {ok}, ошибок: {bad}", fa: "دانلودشده: {ok}، ناموفق: {bad}" },
  scanFailed: { en: "Scan failed: {e}", ru: "Ошибка сканирования: {e}", fa: "اسکن ناموفق: {e}" },
  help: { en: "Runs from the chat menu: it lists every music message in the chat and saves each track with the built-in downloader. Files that are already on the device arrive instantly.", ru: "Запускается из меню чата: собирает все музыкальные сообщения чата и сохраняет каждый трек встроенным загрузчиком. Уже скачанные файлы приходят мгновенно.", fa: "از منوی چت اجرا می‌شود: همه پیام‌های موسیقی چت را جمع می‌کند و هر ترک را با دانلودر خود برنامه ذخیره می‌کند. فایل‌هایی که از قبل روی دستگاه هستند بی‌درنگ تمام می‌شوند." }
};
var t = makeT(STRINGS);
var SCAN_LIMIT = 2e3;
var running = false;
function trackFileName(track) {
  const attributes = track.document?.attributes ?? [];
  for (const attribute of attributes) {
    if (attribute._ === "documentAttributeFilename" && typeof attribute.file_name === "string" && attribute.file_name !== "") {
      return sanitizeName(attribute.file_name);
    }
    if (attribute._ === "documentAttributeAudio" && typeof attribute.title === "string" && attribute.title !== "") {
      const performer = typeof attribute.performer === "string" ? attribute.performer : "";
      return sanitizeName(`${performer !== "" ? `${performer} - ` : ""}${attribute.title}.mp3`);
    }
  }
  return `track-${track.id}.mp3`;
}
function sanitizeName(name) {
  return name.replace(/[/\\\x00-\x1f]/g, "_").slice(0, 120);
}
async function run(dialogId) {
  if (running) {
    void xg.ui.bulletin({ text: t("alreadyRunning"), icon: xg.icons.animation("error") });
    return;
  }
  running = true;
  try {
    void xg.ui.bulletin({ text: t("scanning"), icon: xg.icons.animation("loading") });
    const account = xg.account();
    const tracks = [];
    for await (const message of account.iterHistory(dialogId, { limit: SCAN_LIMIT, batchSize: 100 })) {
      if (message.mediaType === "music") tracks.push(message);
    }
    if (tracks.length === 0) {
      void xg.ui.bulletin({ text: t("noTracks"), icon: xg.icons.animation("info") });
      return;
    }
    const answer = await xg.ui.dialog({
      title: t("foundTitle"),
      message: t("found").replace("{n}", String(tracks.length)),
      positive: t("download"),
      negative: t("cancel")
    });
    if (answer !== "positive") return;
    let done = 0;
    let failed = 0;
    const mediaDir = (() => {
      try {
        return xg.android.getMediaDir("audios");
      } catch {
        return null;
      }
    })();
    for (const track of tracks) {
      done++;
      try {
        if (mediaDir === null) throw new Error("no media dir");
        const { path } = await account.downloadMediaToFile(track);
        const bytes = xg.fs.read(path);
        xg.fs.write(`${mediaDir}/${trackFileName(track)}`, bytes);
      } catch (error) {
        failed++;
        console.warn("playlist download failed", error);
      }
      if (done % 5 === 0 || done === tracks.length) {
        void xg.ui.bulletin({
          text: t("progress").replace("{i}", String(done)).replace("{n}", String(tracks.length)),
          icon: xg.icons.animation("loading"),
          duration: 1500
        });
      }
    }
    void xg.ui.bulletin({
      text: t("summary").replace("{ok}", String(done - failed)).replace("{bad}", String(failed)),
      icon: xg.icons.animation("success")
    });
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    void xg.ui.bulletin({ text: t("scanFailed").replace("{e}", message), icon: xg.icons.animation("error") }).catch(() => {
    });
  } finally {
    running = false;
  }
}
xg.registerChatAction({
  id: "download-playlist",
  text: t("menu"),
  icon: xg.icons.common("download"),
  callback: (ctx) => {
    void run(ctx.dialogId);
  }
});
var page = xg.ui.settingsPage({
  title: t("menu"),
  items: () => [
    xg.ui.separator(t("help"))
  ]
});
xg.registerSettings(page);
console.log("playlist-downloader ready");
