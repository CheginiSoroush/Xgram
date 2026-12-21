// ==XgPlugin==
// @name         Message Cleaner
// @id           xgram.message-cleaner
// @author       Xgram
// @version      1.0.0
// @description  Bulk delete your own messages in any chat by amount or age, from the chat menu
// @description:fa حذف گروهی پیام‌های خودتان در هر چت بر اساس تعداد یا بازه زمانی، از منوی چت
// @icon         xg://delete
// @grant        account.read(history)
// @grant        account.write(delete)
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

// src/message-cleaner/index.ts
var STRINGS = {
  settingsTitle: { en: "Message Cleaner", fa: "پاکسازی پیام‌ها" },
  about: { en: "How it works", fa: "روش کار" },
  aboutInfo: {
    en: 'Open any chat, tap the chat menu and pick "Clean my messages". Choose how far back to go, confirm, and every message you sent in that window is deleted for everyone.',
    fa: "چت موردنظر را باز کنید، از منوی چت گزینه «پاکسازی پیام‌های من» را بزنید، بازه را انتخاب و تأیید کنید. همه پیام‌هایی که در آن بازه فرستاده‌اید برای همه حذف می‌شود."
  },
  actionText: { en: "Clean my messages", fa: "پاکسازی پیام‌های من" },
  scopeTitle: { en: "Which messages", fa: "کدام پیام‌ها" },
  scope100: { en: "My last 100 messages", fa: "۱۰۰ پیام آخر من" },
  scope500: { en: "My last 500 messages", fa: "۵۰۰ پیام آخر من" },
  scopeDay: { en: "Sent in the last 24 hours", fa: "ارسال‌شده در ۲۴ ساعت گذشته" },
  scopeWeek: { en: "Sent in the last 7 days", fa: "ارسال‌شده در ۷ روز گذشته" },
  scopeMonth: { en: "Sent in the last 30 days", fa: "ارسال‌شده در ۳۰ روز گذشته" },
  scopeAll: { en: "Everything I sent here", fa: "همه پیام‌های من در این چت" },
  capTitle: { en: "Safety cap", fa: "سقف ایمنی" },
  capInfo: {
    en: "A run never deletes more than this many messages, so a wrong tap cannot wipe years in one go.",
    fa: "هر اجرا بیشتر از این تعداد پیام حذف نمی‌کند تا یک انتخاب اشتباه، سال‌ها تاریخچه را یک‌جا پاک نکند."
  },
  cap1000: { en: "1000 messages", fa: "۱۰۰۰ پیام" },
  cap3000: { en: "3000 messages", fa: "۳۰۰۰ پیام" },
  cap5000: { en: "5000 messages", fa: "۵۰۰۰ پیام" },
  confirmTitle: { en: "Delete messages", fa: "حذف پیام‌ها" },
  confirmMessage: { en: "%d of your messages in this chat will be deleted for everyone. Continue?", fa: "%d پیام شما در این چت برای همه حذف می‌شود. ادامه می‌دهید؟" },
  delete: { en: "Delete", fa: "حذف" },
  cancel: { en: "Cancel", fa: "لغو" },
  working: { en: "Deleting… %d done", fa: "در حال حذف… %d انجام شد" },
  done: { en: "Deleted %d messages", fa: "%d پیام حذف شد" },
  partial: { en: "Deleted %d, %d failed — try again", fa: "%d حذف شد، %d ناموفق — دوباره تلاش کنید" },
  noneFound: { en: "No messages of yours found in that range", fa: "در آن بازه پیامی از شما پیدا نشد" },
  cancelled: { en: "Cancelled", fa: "لغو شد" },
  scanning: { en: "Scanning… %d messages seen", fa: "بررسی… %d پیام دیده شد" }
};
var t = makeT(STRINGS);
var SET_CAP = "cap";
function cap() {
  const raw = Number(localStorage.getItem(SET_CAP));
  return raw === 3e3 || raw === 5e3 ? raw : 1e3;
}
async function runClean(dialogId, scopeIndex) {
  const account = xg.account();
  const now = Math.floor(Date.now() / 1e3);
  const specs = [
    { count: 100, since: 0, scanLimit: 5e3 },
    { count: 500, since: 0, scanLimit: 1e4 },
    { count: cap(), since: now - 86400, scanLimit: cap() * 4 },
    { count: cap(), since: now - 7 * 86400, scanLimit: cap() * 4 },
    { count: cap(), since: now - 30 * 86400, scanLimit: cap() * 4 },
    { count: cap(), since: 0, scanLimit: 2e4 }
  ];
  const spec = specs[scopeIndex];
  const ids = [];
  let scanned = 0;
  let lastReport = 0;
  for await (const message of account.iterHistory(dialogId, { limit: spec.scanLimit })) {
    if (message.isService) continue;
    scanned++;
    const nowMs = Date.now();
    if (nowMs - lastReport > 1500) {
      xg.ui.toast(t("scanning").replace("%d", String(scanned)));
      lastReport = nowMs;
    }
    if (spec.since > 0 && message.date < spec.since) break;
    if (message.out) ids.push(message.id);
    if (ids.length >= spec.count) break;
  }
  if (ids.length === 0) {
    xg.ui.toast(t("noneFound"));
    return;
  }
  const answer = await xg.ui.dialog({
    title: t("confirmTitle"),
    message: t("confirmMessage").replace("%d", String(ids.length)),
    positive: t("delete"),
    negative: t("cancel")
  });
  if (answer !== "positive") {
    xg.ui.toast(t("cancelled"));
    return;
  }
  let deleted = 0;
  let failed = 0;
  let batch = [];
  const deleteBatch = async () => {
    try {
      await account.deleteMessages(dialogId, batch, { revoke: true });
      deleted += batch.length;
    } catch (error) {
      console.warn("message-cleaner batch failed", error);
      failed += batch.length;
    }
    batch = [];
  };
  for (const id of ids) {
    batch.push(id);
    if (batch.length >= 100) {
      await deleteBatch();
      xg.ui.toast(t("working").replace("%d", String(deleted)));
    }
  }
  if (batch.length > 0) {
    await deleteBatch();
  }
  if (failed > 0) xg.ui.toast(t("partial").replace("%d", String(deleted)).replace("%d", String(failed)));
  else xg.ui.toast(t("done").replace("%d", String(deleted)));
}
var SCOPES = ["scope100", "scope500", "scopeDay", "scopeWeek", "scopeMonth", "scopeAll"];
xg.registerChatAction({
  id: "clean-my-messages",
  text: t("actionText"),
  icon: xg.icons.common("delete"),
  callback: (ctx) => {
    void (async () => {
      const pick = await xg.ui.chooser({
        title: t("scopeTitle"),
        items: SCOPES.map((key) => ({ text: t(key) }))
      });
      if (pick === null) return;
      await runClean(ctx.dialogId, pick);
    })();
  }
});
var page = xg.ui.settingsPage({
  title: t("settingsTitle"),
  items: () => [
    xg.ui.header(t("about")),
    xg.ui.separator(t("aboutInfo")),
    xg.ui.header(t("capTitle")),
    xg.ui.select({
      id: "cap",
      text: t("capTitle"),
      icon: xg.icons.common("lock"),
      items: [t("cap1000"), t("cap3000"), t("cap5000")],
      selected: cap() === 1e3 ? 0 : cap() === 3e3 ? 1 : 2,
      onChange: (index) => {
        localStorage.setItem(SET_CAP, String([1e3, 3e3, 5e3][index]));
      }
    }),
    xg.ui.separator(t("capInfo"))
  ]
});
xg.registerSettings(page);
console.log("message-cleaner ready");
