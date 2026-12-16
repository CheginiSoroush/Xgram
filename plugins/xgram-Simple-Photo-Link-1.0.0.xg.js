// ==XgPlugin==
// @name         Simple Photo Link
// @id           xgram.simple-photo-link
// @author       @shrdevv/@doctashare (original), Xgram port
// @version      1.0.0
// @description  Replies to a media message with .x0 to upload it to x0.at hosting and send the direct link here
// @description:fa با پاسخ دادن به پیام رسانه‌دار و ارسال x0. فایل در x0.at بارگذاری می‌شود و لینک مستقیمش همین‌جا می‌آید
// @icon         xg://share
// @grant        interceptSendMessage
// @grant        fetch(x0.at)
// @grant        account.read(messages)
// @grant        account.write(send)
// @plugin-api   1
// @platform     android
// @xg-tags      tools media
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

// src/simple-photo-link/index.ts
var STRINGS = {
  title: { en: "x0.at Uploader", ru: "Загрузчик x0.at", fa: "بارگذاری به x0.at" },
  about: {
    en: "Reply to a message with a media file and send .x0 — the file is uploaded to x0.at and its direct link is sent here. Photos, videos, GIFs, documents, voices and video notes are supported.",
    ru: "Ответьте на сообщение с медиафайлом командой .x0 — файл загрузится на x0.at, а прямая ссылка придёт в чат. Поддерживаются фото, видео, гифки, документы, голосовые и видеосообщения.",
    fa: "به پیامی که رسانه دارد پاسخ دهید و x0. را بفرستید — فایل در x0.at بارگذاری می‌شود و لینک مستقیمش به همین چت می‌آید. عکس، ویدیو، گیف، سند، ویس و ویدیو‌نوت پشتیبانی می‌شوند."
  },
  mono: { en: "Code block for the link", ru: "Ссылка в моноформате", fa: "لینک در قالب کد" },
  monoSub: { en: "Send the link inside a code block so it is easy to copy", ru: "Отправлять ссылку блоком кода, чтобы её удобно было копировать", fa: "لینک داخل بلوک کد فرستاده می‌شود تا راحت کپی شود" },
  processing: { en: "Uploading to x0.at…", ru: "Загружаю на x0.at…", fa: "در حال بارگذاری به x0.at…" },
  busy: { en: "Another file is already being uploaded", ru: "Уже идёт загрузка другого файла", fa: "بارگذاری فایل دیگری در جریان است" },
  noReply: { en: "Reply to a message with a media file", ru: "Ответьте на сообщение с медиафайлом", fa: "به پیامی با رسانه پاسخ دهید" },
  noMedia: { en: "That message has no supported media file", ru: "В сообщении нет поддерживаемого медиафайла", fa: "این پیام رسانهٔ پشتیبانی‌شده ندارد" },
  notFound: { en: "The replied message is not available", ru: "Сообщение, на которое вы ответили, недоступно", fa: "پیام موردنظر در دسترس نیست" },
  failed: { en: "Upload failed: {e}", ru: "Ошибка загрузки: {e}", fa: "بارگذاری ناموفق بود: {e}" },
  connection: { en: "Could not connect to x0.at — check your internet", ru: "Не удалось подключиться к x0.at — проверьте интернет", fa: "اتصال به x0.at ممکن نشد — اینترنت را بررسی کنید" },
  timeout: { en: "Request to x0.at timed out — try again", ru: "Запрос к x0.at превысил время ожидания — попробуйте ещё", fa: "درخواست به x0.at زمان زیادی برد — دوباره تلاش کنید" },
  tooBig: { en: "The file exceeds the engine request limit (32 MB)", ru: "Файл больше лимита запроса движка (32 МБ)", fa: "حجم فایل از سقف درخواست موتور (۳۲ مگابایت) بیشتر است" },
  yourLink: { en: "Your link:", ru: "Ваша ссылка:", fa: "لینک شما:" },
  sent: { en: "Link sent", ru: "Ссылка отправлена", fa: "لینک ارسال شد" }
};
var t = makeT(STRINGS);
var X0_URL = "https://x0.at";
var SUPPORTED = /* @__PURE__ */ new Set(["photo", "video", "roundVideo", "voice", "music", "gif", "document"]);
var cfg = loadJson("xg-x0", { mono: true });
function saveCfg() {
  saveJson("xg-x0", cfg);
}
function bulletin(text, kind = "info") {
  void xg.ui.bulletin({ text, icon: xg.icons.animation(kind) }).catch(() => {
  });
}
function multipartBody(bytes, fileName) {
  const boundary = `----xgramx0${Math.random().toString(36).slice(2)}`;
  const encoder = new TextEncoder();
  const head = encoder.encode(
    `--${boundary}\r
Content-Disposition: form-data; name="file"; filename="${fileName.replace(/["\r\n]/g, "_")}"\r
Content-Type: application/octet-stream\r
\r
`
  );
  const tail = encoder.encode(`\r
--${boundary}--\r
`);
  const body = new Uint8Array(head.length + bytes.length + tail.length);
  body.set(head, 0);
  body.set(bytes, head.length);
  body.set(tail, head.length + bytes.length);
  return { body, contentType: `multipart/form-data; boundary=${boundary}` };
}
async function uploadFile(message) {
  const file = await xg.account().downloadMedia(message);
  const buffer = await file.arrayBuffer();
  const bytes = new Uint8Array(buffer);
  if (bytes.length > 32 * 1024 * 1024) throw new Error("too-big");
  const fileName = file.name && file.name !== "" ? file.name : `media-${message.id}`;
  const { body, contentType } = multipartBody(bytes, fileName);
  const response = await fetch(X0_URL, {
    method: "POST",
    headers: { "Content-Type": contentType },
    body,
    timeout: 12e4
  });
  if (!response.ok) throw new Error(`http-${response.status}`);
  const link = (await response.text()).trim();
  if (link === "" || !link.startsWith("http")) throw new Error("bad-response");
  return link;
}
function isAbortLike(error, kind) {
  const text = String(error instanceof Error ? error.message : error).toLowerCase();
  if (kind === "timeout") return text.includes("timeout") || text.includes("abort") || text.includes("timed out");
  return text.includes("network") || text.includes("connect") || text.includes("dns") || text.includes("fetch");
}
xg.interceptSendMessage({}, (ctx) => {
  const text = ctx.message.text.text.trim().toLowerCase();
  if (text !== ".x0") return "send";
  const replyId = ctx.message.reply?.messageId;
  if (replyId === void 0 || replyId === null) {
    bulletin(t("noReply"), "error");
    return "drop";
  }
  void (async () => {
    try {
      const replied = await ctx.account.getMessages(ctx.message.peer, replyId);
      if (replied === null) {
        bulletin(t("notFound"), "error");
        return;
      }
      const mediaType = replied.mediaType;
      if (mediaType === null || !SUPPORTED.has(mediaType)) {
        bulletin(t("noMedia"), "error");
        return;
      }
      bulletin(t("processing"));
      const link = await uploadFile(replied);
      const body = cfg.mono ? xg.utils.joinTextWithEntities([xg.utils.md`${t("yourLink")} \`${link}\``], "\n") : `${t("yourLink")} ${link}`;
      await ctx.account.sendMessage(ctx.message.peer, body, {
        replyToMessageId: replyId,
        topicId: ctx.message.topicId ?? void 0
      });
      bulletin(t("sent"), "success");
    } catch (error) {
      console.warn("x0: upload failed", error);
      const message = error instanceof Error ? error.message : String(error);
      const text2 = message === "too-big" ? t("tooBig") : message.startsWith("http-") ? t("failed").replace("{e}", message) : message === "bad-response" ? t("failed").replace("{e}", message) : isAbortLike(error, "timeout") ? t("timeout") : isAbortLike(error, "connection") ? t("connection") : t("failed").replace("{e}", message);
      bulletin(text2, "error");
    }
  })();
  return "drop";
});
var page = xg.ui.settingsPage({
  title: "Simple Photo Link",
  items: () => [
    xg.ui.header(t("title")),
    xg.ui.check({
      text: t("mono"),
      subtitle: t("monoSub"),
      icon: xg.icons.common("copy"),
      checked: cfg.mono,
      onChange: () => {
        cfg = { ...cfg, mono: !cfg.mono };
        saveCfg();
        page.invalidate();
      }
    }),
    xg.ui.separator(t("about"))
  ]
});
xg.registerSettings(page);
console.log("simple-photo-link ready");
