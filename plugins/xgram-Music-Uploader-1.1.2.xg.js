// ==XgPlugin==
// @name         Music Uploader
// @id           xgram.music-uploader
// @author       @Kaktus_A (original), Xgram port
// @version      1.1.2
// @description  Sends the device music to a chat: a track picker with cover art, search and select-all, and four modes — plain send, clear-then-send, only-new and full sync with the chat
// @description:fa موسیقی دستگاه را به چت می‌فرستد: انتخابگر ترک با کاور، جستجو و انتخاب همه، و چهار حالت — ارسال ساده، پاک‌سازی و ارسال، فقط جدید و همگام‌سازی کامل با چت
// @icon         xg://star
// @grant        unsafe.jvm
// @grant        account.read(history, peers)
// @grant        account.write(send, delete)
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

// src/music-uploader/index.ts
var STRINGS = {
  menu: { en: "Upload music", ru: "Выгрузить музыку", fa: "آپلود موسیقی" },
  title: { en: "Music Uploader", ru: "Music Uploader", fa: "آپلودر موسیقی" },
  defaultChat: { en: "Default chat", ru: "Чат по умолчанию", fa: "چت پیش‌فرض" },
  defaultChatSub: { en: "Picking this every time gets old fast", ru: "Чтобы не выбирать чат каждый раз", fa: "تا هر بار چت را انتخاب نکنید" },
  chooseChat: { en: "Choose chat", ru: "Выбрать чат", fa: "انتخاب چت" },
  selectedIs: { en: "Selected: {name}", ru: "Выбран: {name}", fa: "انتخاب‌شده: {name}" },
  notSelected: { en: "Not selected", ru: "Не выбран", fa: "انتخاب نشده" },
  sendMusic: { en: "Send music", ru: "Отправить музыку", fa: "ارسال موسیقی" },
  sendMusicSub: { en: "Pick tracks and send them to a chat", ru: "Выбрать треки и отправить в чат", fa: "ترک‌ها را انتخاب و به چت بفرستید" },
  reset: { en: "Reset default chat", ru: "Сбросить чат по умолчанию", fa: "بازنشانی چت پیش‌فرض" },
  resetDone: { en: "Default chat reset", ru: "Чат по умолчанию сброшен", fa: "چت پیش‌فرض بازنشانی شد" },
  help: { en: "The chat menu button opens the same picker for that chat. The mode (plain send / clear + send / only new / sync) is chosen inside the picker.", ru: "Кнопка в меню чата открывает тот же выбор для этого чата. Режим (обычная отправка / очистка + всё / только новое / синхронизация) выбирается в окне.", fa: "دکمهٔ منوی چت همین انتخاب‌گر را برای همان چت باز می‌کند. حالت (ارسال ساده / پاک‌سازی + ارسال / فقط جدید / همگام‌سازی) داخل انتخاب‌گر تعیین می‌شود." },
  scanning: { en: "Scanning device music…", ru: "Сканирую музыку на устройстве…", fa: "در حال اسکن موسیقی دستگاه…" },
  readingMeta: { en: "Reading metadata {i}/{n}…", ru: "Читаю метаданные {i}/{n}…", fa: "خواندن فراداده {i}/{n}…" },
  noFiles: { en: "No audio files found on the device", ru: "Аудиофайлы на устройстве не найдены", fa: "هیچ فایل صوتی روی دستگاه پیدا نشد" },
  searchingChat: { en: "Checking what the chat already has…", ru: "Проверяю, что уже есть в чате…", fa: "بررسی اینکه چت از قبل چه دارد…" },
  clearing: { en: "Clearing chat music…", ru: "Очищаю историю…", fa: "در حال پاک‌سازی موسیقی چت…" },
  cleared: { en: "Cleared {n} music messages", ru: "История очищена ({n} сообщ.)", fa: "{n} پیام موسیقی پاک شد" },
  clearFailed: { en: "Could not clear the chat: {e}", ru: "Не удалось очистить историю: {e}", fa: "پاک‌سازی چت ناموفق بود: {e}" },
  deletingExtra: { en: "Deleting extra tracks: {n}…", ru: "Удаляю лишних треков: {n}…", fa: "حذف ترک‌های اضافی: {n}…" },
  syncDone: { en: "Sync finished, nothing new to send", ru: "Синхронизация завершена, новых треков нет", fa: "همگام‌سازی تمام شد، ترک جدیدی برای ارسال نیست" },
  confirmClearTitle: { en: "Clear the chat first?", ru: "Сначала очистить историю?", fa: "اول چت پاک شود؟" },
  confirmClear: { en: "Delete every music message in this chat for all members, then send the selected tracks? This cannot be undone.", ru: "Удалить все музыкальные сообщения в этом чате для всех участников, затем отправить выбранные треки? Это необратимо.", fa: "همهٔ پیام‌های موسیقی این چت برای همهٔ اعضا حذف شود و بعد ترک‌های انتخاب‌شده ارسال شوند؟ این کار برگشت‌پذیر نیست." },
  confirmSyncTitle: { en: "Synchronize?", ru: "Синхронизировать?", fa: "همگام‌سازی؟" },
  confirmSync: { en: "Delete the chat tracks that are no longer on this device, then send what is missing?", ru: "Удалить треки чата, которых больше нет на устройстве, и отправить недостающие?", fa: "ترک‌های چت که دیگر روی دستگاه نیستند حذف شوند و مفقودها ارسال شود؟" },
  proceed: { en: "Continue", ru: "Продолжить", fa: "ادامه" },
  cancel: { en: "Cancel", ru: "Отмена", fa: "لغو" },
  skippedPresent: { en: "{n} tracks skipped — already in the chat", ru: "{n} треков пропущено — уже есть в чате", fa: "{n} ترک رد شد — از قبل در چت هست" },
  sending: { en: "Sending {i} of {n}…", ru: "Отправка {i} из {n}…", fa: "ارسال {i} از {n}…" },
  done: { en: "Sent {ok}, failed {bad}", ru: "Отправлено: {ok}, ошибок: {bad}", fa: "ارسال‌شده: {ok}، ناموفق: {bad}" },
  nothingSelected: { en: "Nothing selected", ru: "Ничего не выбрано", fa: "چیزی انتخاب نشده" },
  mode: { en: "Send mode", ru: "Режим отправки", fa: "حالت ارسال" },
  mode0: { en: "Plain send — just send the selected tracks", ru: "Просто отправить — отправить выбранные треки", fa: "ارسال ساده — فقط ترک‌های انتخاب‌شده را می‌فرستد" },
  mode1: { en: "Clear + send — delete every music message in the chat first", ru: "Очистка + отправка — сначала удалить все музыкальные сообщения чата", fa: "پاک‌سازی + ارسال — اول همهٔ پیام‌های موسیقی چت حذف می‌شوند" },
  mode2: { en: "Only new — skip tracks the chat already has", ru: "Только новое — пропустить треки, уже имеющиеся в чате", fa: "فقط جدید — ترک‌های موجود در چت رد می‌شوند" },
  mode3: { en: "Sync — also delete chat tracks missing on the device", ru: "Синхронизация — также удалить треки чата, которых нет на устройстве", fa: "همگام‌سازی — ترک‌های چت که روی دستگاه نیستند هم حذف می‌شوند" },
  search: { en: "Search", ru: "Поиск", fa: "جستجو" },
  searchHint: { en: "Filter by title, artist or file name; empty clears", ru: "Фильтр по названию, исполнителю или файлу; пусто — сброс", fa: "فیلتر بر اساس عنوان، هنرمند یا نام فایل؛ خالی یعنی حذف فیلتر" },
  searchOff: { en: "off", ru: "выкл", fa: "خاموش" },
  selectAll: { en: "Select all", ru: "Выбрать все", fa: "انتخاب همه" },
  selectNone: { en: "Select none", ru: "Снять все", fa: "حذف انتخاب‌ها" },
  sendSelected: { en: "Send selected tracks", ru: "Отправить выбранные треки", fa: "ارسال ترک‌های انتخاب‌شده" },
  forChat: { en: "for {name}", ru: "для {name}", fa: "برای {name}" },
  counts: { en: "{n} tracks — {k} selected", ru: "{n} треков — выбрано {k}", fa: "{n} ترک — {k} انتخاب‌شده" },
  noMatches: { en: "No matches", ru: "Ничего не найдено", fa: "موردی پیدا نشد" },
  busy: { en: "A job is already running, wait for it", ru: "Загрузка уже идёт, подождите…", fa: "یک کار در حال اجراست، صبر کنید" },
  scanFailed: { en: "Device scan failed", ru: "Не удалось просканировать устройство", fa: "اسکن دستگاه ناموفق بود" }
};
var t = makeT(STRINGS);
var DEFAULT_CHAT = "defaultChat";
var DEFAULT_CHAT_NAME = "defaultChatName";
var META_CAP = 500;
var SCAN_LIMIT = 2e3;
var running = false;
var SURFACE_API = typeof xg.ui.surface === "function";
var COVER_DIR = "covers";
var COVER_CAP = 250;
function coverHash(path) {
  let h = 2166136261;
  for (let i = 0; i < path.length; i++) {
    h ^= path.charCodeAt(i);
    h = Math.imul(h, 16777619) >>> 0;
  }
  return h.toString(16).padStart(8, "0");
}
function appContext() {
  return xg.jvm.cls("org.telegram.messenger.ApplicationLoader").getStaticField("applicationContext");
}
function fileNameOf(path) {
  const cut = path.lastIndexOf("/");
  return cut >= 0 ? path.slice(cut + 1) : path;
}
function baseName(path) {
  const name = fileNameOf(path);
  const dot = name.lastIndexOf(".");
  return dot > 0 ? name.slice(0, dot) : name;
}
function fmtDuration(sec) {
  if (!(sec > 0)) return "";
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${String(s).padStart(2, "0")}`;
}
function scanMediaStore() {
  try {
    const audioMedia = xg.jvm.cls("android.provider.MediaStore$Audio$Media");
    const uri = audioMedia.getStaticField("EXTERNAL_CONTENT_URI");
    const cursor = appContext().call("getContentResolver").call("query", uri, null, null, null, null);
    if (cursor === null || cursor === void 0) return [];
    const files = [];
    try {
      const col = Number(cursor.call("getColumnIndex", "_data"));
      if (col < 0) return [];
      while (cursor.call("moveToNext")) {
        try {
          const path = String(cursor.call("getString", col));
          if (path !== "") files.push(path);
        } catch {
        }
      }
    } finally {
      try {
        cursor.call("close");
      } catch {
      }
    }
    return files;
  } catch (error) {
    console.warn("mediastore scan failed", error);
    return [];
  }
}
var AUDIO_EXTS = /* @__PURE__ */ new Set([".mp3", ".flac", ".aac", ".ogg", ".m4a", ".wav", ".opus", ".wma"]);
function scanFilesystem() {
  const dirs = ["/storage/emulated/0/Music", "/storage/emulated/0/Download", "/sdcard/Music", "/sdcard/Download"];
  const out = [];
  const File = xg.jvm.cls("java.io.File");
  const walk = (dirPath, depth) => {
    if (depth > 4 || out.length > 5e3) return;
    try {
      const dir = new File(dirPath);
      if (!dir.call("exists") || !dir.call("isDirectory")) return;
      const list = dir.call("listFiles");
      if (list === null || list === void 0) return;
      const size = Number(list.call("length"));
      for (let i = 0; i < size; i++) {
        const f = list.call("get", i);
        try {
          if (f.call("isDirectory")) {
            walk(String(f.call("getPath")), depth + 1);
          } else {
            const name = String(f.call("getName")).toLowerCase();
            for (const ext of AUDIO_EXTS) {
              if (name.endsWith(ext)) {
                out.push(String(f.call("getPath")));
                break;
              }
            }
          }
        } catch {
        }
      }
    } catch {
    }
  };
  for (const d of dirs) walk(d, 0);
  return out;
}
function fileExists(path) {
  try {
    return new (xg.jvm.cls("java.io.File"))(path).call("exists");
  } catch {
    return false;
  }
}
function fileSize(path) {
  try {
    return Number(new (xg.jvm.cls("java.io.File"))(path).call("length"));
  } catch {
    return 0;
  }
}
async function scanTracks() {
  let paths = scanMediaStore().filter(fileExists);
  if (paths.length === 0) paths = scanFilesystem();
  paths = Array.from(new Set(paths)).sort((a, b) => fileNameOf(a).toLowerCase().localeCompare(fileNameOf(b).toLowerCase()));
  const tracks = paths.map((path) => ({ path, title: baseName(path), artist: "", durationSec: 0 }));
  const cap = Math.min(tracks.length, META_CAP);
  let coversDone = 0;
  if (cap > 0) {
    const Mmr = xg.jvm.cls("android.media.MediaMetadataRetriever");
    for (let i = 0; i < cap; i++) {
      const tr = tracks[i];
      let mmr = null;
      if (i > 0 && i % 25 === 0) await new Promise((resolve) => setTimeout(resolve, 0));
      try {
        mmr = new Mmr();
        mmr.call("setDataSource", tr.path);
        const title = mmr.call("extractMetadata", 7);
        const artist = mmr.call("extractMetadata", 2);
        const durationMs = mmr.call("extractMetadata", 9);
        if (typeof title === "string" && title !== "") tr.title = title;
        if (typeof artist === "string" && artist !== "") tr.artist = artist;
        const ms = Number(durationMs);
        if (ms > 0) tr.durationSec = Math.round(ms / 1e3);
        if (coversDone < COVER_CAP) {
          const pic = mmr.call("getEmbeddedPicture");
          if (pic instanceof Uint8Array && pic.length > 0) {
            try {
              try {
                xg.fs.mkdir(COVER_DIR);
              } catch {
              }
              const coverPath = `${COVER_DIR}/${coverHash(tr.path)}.jpg`;
              xg.fs.write(coverPath, pic);
              tr.cover = coverPath;
              coversDone++;
            } catch (coverError) {
              console.warn("cover cache failed", coverError);
            }
          }
        }
      } catch {
      } finally {
        try {
          mmr?.call("release");
        } catch {
        }
      }
      if ((i + 1) % 100 === 0 || i === cap - 1) {
        void xg.ui.bulletin({
          text: t("readingMeta").replace("{i}", String(i + 1)).replace("{n}", String(cap)),
          icon: xg.icons.animation("loading"),
          duration: 1200
        }).catch(() => {
        });
      }
    }
  }
  return tracks;
}
async function deleteAllMessages(peer, ids) {
  const account = xg.account();
  for (let i = 0; i < ids.length; i += 100) {
    await account.deleteMessages(peer, ids.slice(i, i + 100), { revoke: true });
  }
}
async function collectChatAudio(peer) {
  const out = [];
  const account = xg.account();
  for await (const message of account.iterHistory(peer, { limit: SCAN_LIMIT, batchSize: 100 })) {
    if (message.mediaType !== "music") continue;
    const doc = message.document;
    if (doc === null || doc === void 0) continue;
    const size = Number(doc.size ?? 0);
    let name = "";
    const attrs = doc.attributes;
    if (Array.isArray(attrs)) {
      for (const attr of attrs) {
        if (attr !== null && typeof attr === "object" && attr._ === "documentAttributeFilename") {
          name = String(attr.file_name ?? "").toLowerCase();
        }
      }
    }
    out.push({ id: message.id, size, name });
  }
  return out;
}
function isMissing(path, sizes, names) {
  const size = fileSize(path);
  if (size > 0 && sizes.has(size)) return false;
  const name = fileNameOf(path).toLowerCase();
  if (name !== "" && names.has(name)) return false;
  return true;
}
async function chatNameOf(peer) {
  try {
    const account = xg.account();
    const chat = account.getChat(peer);
    if (chat !== null && typeof chat.title === "string" && chat.title !== "") return chat.title;
    const user = account.getUser(peer);
    if (user !== null) {
      const joined = `${user.first_name ?? ""} ${user.last_name ?? ""}`.trim();
      if (joined !== "") return joined;
      if (typeof user.username === "string" && user.username !== "") return `@${user.username}`;
    }
  } catch {
  }
  return String(peer);
}
async function upload(peer, paths) {
  const account = xg.account();
  let ok = 0;
  let bad = 0;
  for (const path of paths) {
    try {
      await account.sendMedia(peer, { path }, { fileName: fileNameOf(path) });
      ok++;
    } catch (error) {
      bad++;
      console.warn("music upload failed", path, error);
    }
    if ((ok + bad) % 3 === 0 || ok + bad === paths.length) {
      void xg.ui.bulletin({
        text: t("sending").replace("{i}", String(ok + bad)).replace("{n}", String(paths.length)),
        icon: xg.icons.animation("loading"),
        duration: 1500
      }).catch(() => {
      });
    }
  }
  void xg.ui.bulletin({
    text: t("done").replace("{ok}", String(ok)).replace("{bad}", String(bad)),
    icon: xg.icons.animation("success")
  }).catch(() => {
  });
}
function openPicker(peer, chatName) {
  if (SURFACE_API) {
    openSurfacePicker(peer, chatName);
  } else {
    openLegacyPicker(peer, chatName);
  }
}
function openSurfacePicker(peer, chatName) {
  if (running) {
    void xg.ui.bulletin({ text: t("busy"), icon: xg.icons.animation("error") }).catch(() => {
    });
    return;
  }
  running = true;
  let tracks = [];
  const selected = /* @__PURE__ */ new Set();
  let selectAll = true;
  let query = "";
  let mode = 0;
  let scanned = false;
  let jobStarted = false;
  let closed = false;
  const matchesQuery = (tr) => {
    if (query === "") return true;
    const q = query.toLowerCase();
    return tr.title.toLowerCase().includes(q) || tr.artist.toLowerCase().includes(q) || fileNameOf(tr.path).toLowerCase().includes(q);
  };
  const trackRow = (tr) => {
    const dur = fmtDuration(tr.durationSec);
    const children = [];
    if (tr.cover !== void 0 && tr.cover !== "") {
      children.push(xg.ui.image({ source: tr.cover, height: 44, corner: 8 }));
    }
    const subtitle = dur === "" ? tr.artist : `${tr.artist}${tr.artist === "" ? "" : " — "}${dur}`;
    children.push(xg.ui.column({
      grow: 1,
      spacing: 2,
      children: [
        xg.ui.text({ text: " " + tr.title, ellipsize: true }),
        ...subtitle === "" ? [] : [xg.ui.text({ text: " " + subtitle, style: "caption", ellipsize: true })]
      ]
    }));
    if (selected.has(tr.path)) {
      children.push(xg.ui.text({ text: "✓ ", style: "title", weight: 600 }));
    }
    return xg.ui.row({
      align: "center",
      grow: 1,
      onClick: () => {
        if (selected.has(tr.path)) selected.delete(tr.path);
        else selected.add(tr.path);
        selectAll = filtered().every((x) => selected.has(x.path));
        surface.invalidate();
      },
      children
    });
  };
  const filtered = () => tracks.filter(matchesQuery);
  const surface = xg.ui.surface({
    title: t("title"),
    transient: true,
    content: () => {
      if (!scanned) {
        return xg.ui.column({
          spacing: 14,
          children: [
            xg.ui.spacer({ height: 120 }),
            xg.ui.progress({ indeterminate: true }),
            xg.ui.text({ text: t("scanning"), style: "caption", align: "center" })
          ]
        });
      }
      const list = filtered();
      const children = [
        xg.ui.header(t("forChat").replace("{name}", chatName)),
        xg.ui.separator(t("counts").replace("{n}", String(tracks.length)).replace("{k}", String(selected.size))),
        xg.ui.select({
          id: "mode",
          text: t("mode"),
          items: [
            { text: "1", subtitle: t("mode0") },
            { text: "2", subtitle: t("mode1") },
            { text: "3", subtitle: t("mode2") },
            { text: "4", subtitle: t("mode3") }
          ],
          selected: mode,
          onChange: (index) => {
            mode = index;
          }
        }),
        xg.ui.button({
          id: "search",
          text: t("search"),
          value: query === "" ? t("searchOff") : query,
          icon: xg.icons.common("search"),
          onClick: () => {
            void (async () => {
              const value = await xg.ui.prompt({
                title: t("search"),
                hint: t("searchHint"),
                value: query
              });
              if (value === null) return;
              query = value.trim();
              surface.invalidate();
            })();
          }
        }),
        ...list.length > 0 ? [
          xg.ui.button({
            id: "select-all",
            text: selectAll ? t("selectNone") : t("selectAll"),
            onClick: () => {
              selectAll = !selectAll;
              selected.clear();
              if (selectAll) for (const tr of list) selected.add(tr.path);
              surface.invalidate();
            }
          }),
          ...list.map(trackRow)
        ] : [xg.ui.separator(query === "" ? t("noFiles") : t("noMatches"))]
      ];
      return xg.ui.column({ scroll: true, spacing: 6, children });
    },
    bottomButton: {
      text: t("sendSelected"),
      onClick: () => {
        const chosen = tracks.filter((tr) => selected.has(tr.path)).map((tr) => tr.path);
        if (chosen.length === 0) {
          void xg.ui.bulletin({ text: t("nothingSelected"), icon: xg.icons.animation("error") }).catch(() => {
          });
          return;
        }
        jobStarted = true;
        surface.dispose();
        void (async () => {
          try {
            await runMode(peer, tracks.map((tr) => tr.path), mode, chosen);
          } catch (error) {
            console.warn("music uploader mode failed", error);
          } finally {
            running = false;
          }
        })();
      }
    },
    onClose: () => {
      closed = true;
      if (!jobStarted) running = false;
    }
  });
  surface.open();
  void (async () => {
    let scannedTracks = null;
    try {
      scannedTracks = await scanTracks();
    } catch (error) {
      console.warn("device scan failed", error);
    }
    tracks = scannedTracks ?? [];
    scanned = true;
    if (closed) {
      running = false;
      return;
    }
    if (tracks.length === 0) {
      surface.dispose();
      void xg.ui.bulletin({ text: t("noFiles"), icon: xg.icons.animation("error") }).catch(() => {
      });
      running = false;
      return;
    }
    for (const tr of tracks) selected.add(tr.path);
    surface.invalidate();
  })();
}
function openLegacyPicker(peer, chatName) {
  if (running) {
    void xg.ui.bulletin({ text: t("busy"), icon: xg.icons.animation("error") }).catch(() => {
    });
    return;
  }
  running = true;
  let tracks = [];
  const selected = /* @__PURE__ */ new Set();
  let selectAll = true;
  let query = "";
  let mode = 0;
  let scanned = false;
  let jobStarted = false;
  let pageClosed = false;
  const matchesQuery = (tr) => {
    if (query === "") return true;
    const q = query.toLowerCase();
    return tr.title.toLowerCase().includes(q) || tr.artist.toLowerCase().includes(q) || fileNameOf(tr.path).toLowerCase().includes(q);
  };
  const page = xg.ui.settingsPage({
    title: t("title"),
    transient: true,
    items: () => {
      if (!scanned) return [xg.ui.separator(t("scanning"))];
      const filtered = tracks.filter(matchesQuery);
      const items = [
        xg.ui.header(t("forChat").replace("{name}", chatName)),
        xg.ui.separator(t("counts").replace("{n}", String(tracks.length)).replace("{k}", String(selected.size))),
        xg.ui.select({
          id: "mode",
          text: t("mode"),
          items: [
            { text: "1", subtitle: t("mode0") },
            { text: "2", subtitle: t("mode1") },
            { text: "3", subtitle: t("mode2") },
            { text: "4", subtitle: t("mode3") }
          ],
          selected: mode,
          onChange: (index) => {
            mode = index;
          }
        }),
        xg.ui.button({
          id: "search",
          text: t("search"),
          value: query === "" ? t("searchOff") : query,
          icon: xg.icons.common("search"),
          onClick: () => {
            void (async () => {
              const value = await xg.ui.prompt({
                title: t("search"),
                hint: t("searchHint"),
                value: query
              });
              if (value === null) return;
              query = value.trim();
              page.invalidate();
            })();
          }
        })
      ];
      if (filtered.length > 0) {
        items.push(xg.ui.check({
          id: "select-all",
          text: selectAll ? t("selectNone") : t("selectAll"),
          checked: selectAll,
          onChange: (checked) => {
            selectAll = checked;
            selected.clear();
            if (checked) for (const tr of filtered) selected.add(tr.path);
            page.invalidate();
          }
        }));
        for (const tr of filtered) {
          const dur = fmtDuration(tr.durationSec);
          items.push(xg.ui.check({
            id: `track:${tr.path}`,
            text: tr.title,
            subtitle: dur === "" ? tr.artist : `${tr.artist}${tr.artist === "" ? "" : " — "}${dur}`,
            checked: selected.has(tr.path),
            onChange: (checked) => {
              if (checked) selected.add(tr.path);
              else selected.delete(tr.path);
              selectAll = filtered.every((x) => selected.has(x.path));
            }
          }));
        }
      } else {
        items.push(xg.ui.separator(query === "" ? t("noFiles") : t("noMatches")));
      }
      return items;
    },
    bottomButton: {
      text: t("sendSelected"),
      onClick: () => {
        const chosen = tracks.filter((tr) => selected.has(tr.path)).map((tr) => tr.path);
        if (chosen.length === 0) {
          void xg.ui.bulletin({ text: t("nothingSelected"), icon: xg.icons.animation("error") }).catch(() => {
          });
          return;
        }
        jobStarted = true;
        page.dispose();
        void (async () => {
          try {
            await runMode(peer, tracks.map((tr) => tr.path), mode, chosen);
          } catch (error) {
            console.warn("music uploader mode failed", error);
          } finally {
            running = false;
          }
        })();
      }
    },
    onClose: () => {
      pageClosed = true;
      if (!jobStarted) running = false;
    }
  });
  xg.ui.openPage(page);
  void (async () => {
    let scannedTracks = null;
    try {
      scannedTracks = await scanTracks();
    } catch (error) {
      console.warn("device scan failed", error);
    }
    tracks = scannedTracks ?? [];
    scanned = true;
    if (pageClosed) {
      running = false;
      return;
    }
    if (tracks.length === 0) {
      page.dispose();
      void xg.ui.bulletin({ text: t("noFiles"), icon: xg.icons.animation("error") }).catch(() => {
      });
      running = false;
      return;
    }
    for (const tr of tracks) selected.add(tr.path);
    page.invalidate();
  })();
}
async function runMode(peer, allPaths, mode, chosen) {
  if (mode === 1) {
    const answer = await xg.ui.dialog({
      title: t("confirmClearTitle"),
      message: t("confirmClear"),
      positive: t("proceed"),
      negative: t("cancel")
    });
    if (answer !== "positive") return;
    void xg.ui.bulletin({ text: t("clearing"), icon: xg.icons.animation("loading") }).catch(() => {
    });
    const existing = await collectChatAudio(peer);
    try {
      await deleteAllMessages(peer, existing.map((e) => e.id));
      void xg.ui.bulletin({ text: t("cleared").replace("{n}", String(existing.length)), icon: xg.icons.animation("success") }).catch(() => {
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      void xg.ui.bulletin({ text: t("clearFailed").replace("{e}", message), icon: xg.icons.animation("error") }).catch(() => {
      });
      return;
    }
    await upload(peer, chosen);
    return;
  }
  if (mode === 2 || mode === 3) {
    if (mode === 3) {
      const answer = await xg.ui.dialog({
        title: t("confirmSyncTitle"),
        message: t("confirmSync"),
        positive: t("proceed"),
        negative: t("cancel")
      });
      if (answer !== "positive") return;
    }
    void xg.ui.bulletin({ text: t("searchingChat"), icon: xg.icons.animation("loading") }).catch(() => {
    });
    const existing = await collectChatAudio(peer);
    const sizes = new Set(existing.map((e) => e.size).filter((s) => s > 0));
    const names = new Set(existing.map((e) => e.name).filter((n) => n !== ""));
    if (mode === 3) {
      const localSizes = new Set(allPaths.map((p) => fileSize(p)).filter((s) => s > 0));
      const localNames = new Set(allPaths.map((p) => fileNameOf(p).toLowerCase()).filter((n) => n !== ""));
      const extraIds = existing.filter((e) => !(e.size > 0 && localSizes.has(e.size) || e.name !== "" && localNames.has(e.name))).map((e) => e.id);
      if (extraIds.length > 0) {
        void xg.ui.bulletin({ text: t("deletingExtra").replace("{n}", String(extraIds.length)), icon: xg.icons.animation("loading") }).catch(() => {
        });
        try {
          await deleteAllMessages(peer, extraIds);
        } catch (error) {
          console.warn("sync delete failed", error);
        }
      }
    }
    const missing = chosen.filter((p) => isMissing(p, sizes, names));
    const skipped = chosen.length - missing.length;
    if (missing.length === 0) {
      void xg.ui.bulletin({ text: t("syncDone"), icon: xg.icons.animation("success") }).catch(() => {
      });
      return;
    }
    if (skipped > 0) {
      void xg.ui.bulletin({ text: t("skippedPresent").replace("{n}", String(skipped)), icon: xg.icons.animation("info") }).catch(() => {
      });
    }
    await upload(peer, missing);
    return;
  }
  await upload(peer, chosen);
}
xg.registerChatAction({
  id: "music-upload",
  text: t("menu"),
  icon: xg.android.resourceIcon("msg_filled_data_music"),
  callback: (ctx) => {
    void (async () => {
      const name = await chatNameOf(ctx.dialogId);
      openPicker(ctx.dialogId, name);
    })();
  }
});
var settingsPage = xg.ui.settingsPage({
  title: t("title"),
  items: () => {
    const stored = localStorage.getItem(DEFAULT_CHAT);
    const storedName = localStorage.getItem(DEFAULT_CHAT_NAME) ?? "";
    const hasDefault = stored !== null && stored !== "";
    const items = [
      xg.ui.button({
        id: "default-chat",
        text: t("defaultChat"),
        subtitle: t("defaultChatSub"),
        value: hasDefault ? t("selectedIs").replace("{name}", storedName === "" ? stored : storedName) : t("notSelected"),
        icon: xg.icons.common("settings"),
        onClick: () => {
          void (async () => {
            const picked = await xg.ui.selectPeers({ title: t("chooseChat"), limit: 1 });
            if (picked === null || picked.length === 0) return;
            localStorage.setItem(DEFAULT_CHAT, String(picked[0]));
            localStorage.setItem(DEFAULT_CHAT_NAME, await chatNameOf(picked[0]));
            settingsPage.invalidate();
          })();
        }
      }),
      xg.ui.button({
        id: "send",
        text: t("sendMusic"),
        subtitle: t("sendMusicSub"),
        icon: xg.android.resourceIcon("msg_filled_data_music"),
        onClick: () => {
          void (async () => {
            let peer;
            if (hasDefault) {
              peer = Number(stored);
            } else {
              const picked = await xg.ui.selectPeers({ title: t("chooseChat"), limit: 1 });
              if (picked === null || picked.length === 0) return;
              peer = picked[0];
            }
            const name = hasDefault && storedName !== "" ? storedName : await chatNameOf(peer);
            openPicker(peer, name);
          })();
        }
      })
    ];
    if (hasDefault) {
      items.push(xg.ui.button({
        id: "reset",
        text: t("reset"),
        danger: true,
        icon: xg.icons.common("delete"),
        onClick: () => {
          localStorage.removeItem(DEFAULT_CHAT);
          localStorage.removeItem(DEFAULT_CHAT_NAME);
          settingsPage.invalidate();
          void xg.ui.bulletin({ text: t("resetDone"), icon: xg.icons.animation("success") }).catch(() => {
          });
        }
      }));
    }
    items.push(xg.ui.separator(t("help")));
    return items;
  }
});
xg.registerSettings(settingsPage);
console.log("music-uploader ready");
