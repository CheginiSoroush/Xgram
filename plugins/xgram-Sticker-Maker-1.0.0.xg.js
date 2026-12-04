// ==XgPlugin==
// @name         Sticker Maker
// @id           xgram.sticker-maker
// @author       Xgram
// @version      1.0.0
// @description  Turns any photo into a ready-to-send 512px sticker file from the message menu
// @description:fa هر عکسی را از منوی پیام به فایل استیکر آماده ارسال با اندازه ۵۱۲ پیکسل تبدیل می‌کند
// @icon         xg://share
// @grant        account.read(messages, peers)
// @grant        account.write(send)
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

// src/sticker-maker/index.ts
var STRINGS = {
  settingsTitle: { en: "Sticker Maker", fa: "استیکرساز" },
  about: { en: "How it works", fa: "روش کار" },
  aboutInfo: {
    en: 'Long-press any photo, pick "Make sticker" and a ready 512x512 sticker file is sent as a document. Forward it to @Stickers to build a pack.',
    fa: "روی هر عکس نگه دارید و «ساخت استیکر» را بزنید؛ فایل استیکر آماده ۵۱۲×۵۱۲ به‌صورت سند ارسال می‌شود. برای ساخت پک، آن را به @Stickers فوروارد کنید."
  },
  actionText: { en: "Make sticker", fa: "ساخت استیکر" },
  styleTitle: { en: "Sticker style", fa: "سبک استیکر" },
  stylePadded: { en: "Padded square, transparent edges", fa: "مربع با حاشیه، لبه‌های شفاف" },
  styleFull: { en: "Full square, center crop", fa: "مربع کامل، برش از مرکز" },
  destTitle: { en: "Send where", fa: "ارسال به کجا" },
  destHere: { en: "This chat", fa: "همین چت" },
  destSaved: { en: "Saved Messages", fa: "پیام‌های ذخیره‌شده" },
  working: { en: "Preparing the sticker…", fa: "در حال آماده‌سازی استیکر…" },
  done: { en: "Sticker file sent", fa: "فایل استیکر ارسال شد" },
  failed: { en: "Sticker failed: %s", fa: "ساخت استیکر ناموفق بود: %s" },
  notImage: { en: "This message has no image", fa: "این پیام عکس ندارد" }
};
var t = makeT(STRINGS);
var STICKER_SIZE = 512;
function isImageMessage(message) {
  if (message.mediaType === "photo") return true;
  if (message.mediaType === "sticker") return false;
  const document = message.document;
  if (document !== null && typeof document.mime_type === "string") {
    return document.mime_type.startsWith("image/");
  }
  return false;
}
async function renderSticker(file, padded) {
  const bitmap = await xg.canvas.decode(file);
  try {
    const canvas = xg.canvas.create(STICKER_SIZE, STICKER_SIZE);
    try {
      const ctx = canvas.getContext("2d");
      if (padded) {
        const margin = 16;
        const box = STICKER_SIZE - margin * 2;
        const scale = Math.min(box / bitmap.width, box / bitmap.height);
        const width = Math.max(1, Math.round(bitmap.width * scale));
        const height = Math.max(1, Math.round(bitmap.height * scale));
        const dx = Math.round((STICKER_SIZE - width) / 2);
        const dy = Math.round((STICKER_SIZE - height) / 2);
        ctx.drawImage(bitmap, dx, dy, width, height);
      } else {
        const scale = Math.max(STICKER_SIZE / bitmap.width, STICKER_SIZE / bitmap.height);
        const srcW = Math.min(bitmap.width, STICKER_SIZE / scale);
        const srcH = Math.min(bitmap.height, STICKER_SIZE / scale);
        const srcX = (bitmap.width - srcW) / 2;
        const srcY = (bitmap.height - srcH) / 2;
        ctx.drawImage(bitmap, srcX, srcY, srcW, srcH, 0, 0, STICKER_SIZE, STICKER_SIZE);
      }
      return await canvas.convertToBlob({ type: "image/png" });
    } finally {
      canvas.dispose();
    }
  } finally {
    bitmap.dispose();
  }
}
xg.registerMessageAction({
  id: "make-sticker",
  text: t("actionText"),
  icon: xg.icons.common("share"),
  visible: (ctx) => ctx.messages.length > 0 && isImageMessage(ctx.messages[0]),
  callback: (ctx) => {
    void (async () => {
      const account = xg.account();
      const message = ctx.messages[0];
      if (!isImageMessage(message)) {
        xg.ui.toast(t("notImage"));
        return;
      }
      const style = await xg.ui.chooser({
        title: t("styleTitle"),
        items: [{ text: t("stylePadded") }, { text: t("styleFull") }]
      });
      if (style === null) return;
      const dest = await xg.ui.chooser({
        title: t("destTitle"),
        items: [{ text: t("destHere") }, { text: t("destSaved") }]
      });
      if (dest === null) return;
      try {
        xg.ui.toast(t("working"));
        const file = await account.downloadMedia(message);
        const png = await renderSticker(file, style === 0);
        const peer = dest === 0 ? ctx.dialogId : "me";
        await account.sendMedia(peer, png, {
          fileName: "sticker.png",
          asDocument: true,
          silent: dest !== 0
        });
        xg.ui.toast(t("done"));
      } catch (error) {
        console.warn("sticker-maker failed", error);
        xg.ui.toast(t("failed").replace("%s", error instanceof Error ? error.message : String(error)));
      }
    })();
  }
});
var page = xg.ui.settingsPage({
  title: t("settingsTitle"),
  items: () => [
    xg.ui.header(t("about")),
    xg.ui.separator(t("aboutInfo"))
  ]
});
xg.registerSettings(page);
console.log("sticker-maker ready");
