// ==XgPlugin==
// @name         Chat Analytics
// @id           xgram.chat-analytics
// @author       Xgram
// @version      1.0.1
// @description  Per-chat message statistics: totals, top senders, activity by hour and day, with optional history backfill
// @description:fa آمار پیام هر چت: مجموع‌ها، فعال‌ترین افراد، فعالیت ساعتی و روزانه، با امکان تحلیل تاریخچه
// @icon         xg://star
// @grant        onUpdate(new_message)
// @grant        account.read(history, peers)
// @grant        sqlite
// @plugin-api   1
// @platform     android
// @xg-tags      chat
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
function dialogName(account, dialogId) {
  try {
    const peer = account.getPeer(dialogId);
    if (peer !== null) {
      if (peer._ === "user") {
        const name = [peer.first_name, peer.last_name].filter(Boolean).join(" ").trim();
        if (name !== "") return name;
      } else if ("title" in peer && typeof peer.title === "string" && peer.title !== "") {
        return peer.title;
      }
    }
  } catch {
  }
  return String(dialogId);
}

// src/chat-analytics/index.ts
var STRINGS = {
  settingsTitle: { en: "Chat Analytics", fa: "آمار چت" },
  general: { en: "General", fa: "عمومی" },
  liveIngest: { en: "Count new messages automatically", fa: "شمارش خودکار پیام‌های جدید" },
  liveIngestInfo: {
    en: "Every new message in every chat lands in the local database, nothing leaves the device.",
    fa: "هر پیام جدید در هر چت در پایگاه داده محلی ثبت می‌شود؛ هیچ چیزی از دستگاه خارج نمی‌شود."
  },
  backfill: { en: "Backfill limit", fa: "سقف تحلیل تاریخچه" },
  backfillInfo: {
    en: 'How many past messages "Analyze history" may read when you run it in a chat.',
    fa: "«تحلیل تاریخچه» حداکثر چند پیام قدیمی را هنگام اجرا در چت بررسی می‌کند."
  },
  backfill500: { en: "500 messages", fa: "۵۰۰ پیام" },
  backfill2000: { en: "2000 messages", fa: "۲۰۰۰ پیام" },
  backfill5000: { en: "5000 messages", fa: "۵۰۰۰ پیام" },
  retention: { en: "Keep stats for", fa: "نگه‌داری آمار" },
  retention30: { en: "30 days", fa: "۳۰ روز" },
  retention90: { en: "90 days", fa: "۹۰ روز" },
  retention365: { en: "1 year", fa: "۱ سال" },
  retentionForever: { en: "Forever", fa: "برهمیشه" },
  resetData: { en: "Erase all statistics", fa: "پاک‌کردن همه آمار" },
  resetConfirm: { en: "Delete every counted message from the local database?", fa: "همه پیام‌های شمرده‌شده از پایگاه داده محلی پاک شود؟" },
  erased: { en: "Statistics erased", fa: "آمار پاک شد" },
  actionAnalyze: { en: "Analyze history", fa: "تحلیل تاریخچه" },
  actionStats: { en: "Chat stats", fa: "آمار چت" },
  scanning: { en: "Reading history…", fa: "خواندن تاریخچه…" },
  analyzed: { en: "%d messages stored (%d new)", fa: "%d پیام ثبت شد (%d جدید)" },
  scanFailed: { en: "History read failed: %s", fa: "خواندن تاریخچه ناموفق بود: %s" },
  statsTitle: { en: "Chat stats", fa: "آمار چت" },
  noData: { en: 'No data yet. Use "Analyze history" in this chat first.', fa: "هنوز داده‌ای نیست. اول در این چت «تحلیل تاریخچه» را اجرا کنید." },
  totalMessages: { en: "Messages", fa: "پیام‌ها" },
  mine: { en: "Mine", fa: "من" },
  chars: { en: "Characters", fa: "حروف" },
  media: { en: "With media", fa: "دارای مدیا" },
  topSenders: { en: "Most active", fa: "فعال‌ترین‌ها" },
  activityByHour: { en: "Activity by hour (UTC+0)", fa: "فعالیت ساعتی" },
  lastDays: { en: "Last 7 days", fa: "۷ روز گذشته" },
  close: { en: "Close", fa: "بستن" }
};
var t = makeT(STRINGS);
var SET_LIVE = "live";
var SET_BACKFILL = "backfill";
var SET_RETENTION = "retentionDays";
var DB_TABLE = `
  CREATE TABLE IF NOT EXISTS stats (
    dialog_id INTEGER NOT NULL,
    msg_id INTEGER NOT NULL,
    sender_id INTEGER,
    out INTEGER NOT NULL,
    date INTEGER NOT NULL,
    chars INTEGER NOT NULL,
    media INTEGER NOT NULL,
    PRIMARY KEY (dialog_id, msg_id)
  )`;
var db = xg.sqlite.open();
db.exec(DB_TABLE);
db.exec("CREATE INDEX IF NOT EXISTS stats_date ON stats (dialog_id, date)");
function liveOn() {
  return localStorage.getItem(SET_LIVE) !== "0";
}
function backfillLimit() {
  const raw = Number(localStorage.getItem(SET_BACKFILL));
  return raw === 500 || raw === 5e3 ? raw : 2e3;
}
function retentionDays() {
  const raw = localStorage.getItem(SET_RETENTION);
  const days = raw === null ? 90 : Number(raw);
  return days === 0 || days === 30 || days === 365 ? days : 90;
}
function prune() {
  const days = retentionDays();
  if (days > 0) {
    db.prepare("DELETE FROM stats WHERE date < ?").run(Math.floor(Date.now() / 1e3) - days * 86400);
  }
}
prune();
function store(message) {
  if (message.isService || message.dialogId === null) return 0;
  const insert = db.prepare(
    "INSERT OR IGNORE INTO stats (dialog_id, msg_id, sender_id, out, date, chars, media) VALUES (?, ?, ?, ?, ?, ?, ?)"
  );
  const result = insert.run(
    message.dialogId,
    message.id,
    message.senderId,
    message.out ? 1 : 0,
    message.date,
    message.text.length,
    message.mediaType !== null ? 1 : 0
  );
  return result.changes;
}
xg.onNewMessage((message) => {
  if (!liveOn()) return;
  try {
    store(message);
  } catch (error) {
    console.warn("chat-analytics ingest failed", error);
  }
});
function statsFor(dialogId, account) {
  const one = (sql, ...params) => {
    const row = db.prepare(sql).get(...params);
    return Number(row?.n ?? 0);
  };
  const total = one("SELECT COUNT(*) AS n FROM stats WHERE dialog_id = ?", dialogId);
  if (total === 0) return t("noData");
  const mine = one("SELECT COUNT(*) AS n FROM stats WHERE dialog_id = ? AND out = 1", dialogId);
  const chars = one("SELECT COALESCE(SUM(chars), 0) AS n FROM stats WHERE dialog_id = ?", dialogId);
  const media = one("SELECT COUNT(*) AS n FROM stats WHERE dialog_id = ? AND media = 1", dialogId);
  const senders = db.prepare("SELECT sender_id, COUNT(*) AS n FROM stats WHERE dialog_id = ? AND sender_id IS NOT NULL GROUP BY sender_id ORDER BY n DESC LIMIT 5").all(dialogId);
  const senderLines = senders.map((row) => {
    const senderId = Number(row.sender_id);
    const name = dialogName(account, senderId);
    return `• ${name}: ${row.n}`;
  });
  const hours = db.prepare("SELECT (date / 3600) % 24 AS hour, COUNT(*) AS n FROM stats WHERE dialog_id = ? GROUP BY hour ORDER BY n DESC LIMIT 4").all(dialogId);
  const hourLines = hours.map((row) => `• ${String(Number(row.hour)).padStart(2, "0")}:00 — ${row.n}`);
  const days = db.prepare(`SELECT date(date, 'unixepoch') AS day, COUNT(*) AS n
    FROM stats WHERE dialog_id = ? AND date > ? GROUP BY day ORDER BY day DESC LIMIT 7`).all(dialogId, Math.floor(Date.now() / 1e3) - 7 * 86400);
  const maxDay = Math.max(1, ...days.map((row) => Number(row.n)));
  const dayLines = days.map((row) => {
    const count = Number(row.n);
    const bar = "█".repeat(Math.max(1, Math.round(count / maxDay * 10)));
    return `• ${String(row.day).slice(5)} ${bar} ${count}`;
  });
  return [
    `${t("totalMessages")}: ${total} (${t("mine")}: ${mine})`,
    `${t("chars")}: ${chars} · ${t("media")}: ${media}`,
    "",
    `${t("topSenders")}:`,
    ...senderLines,
    "",
    `${t("activityByHour")}:`,
    ...hourLines,
    "",
    `${t("lastDays")}:`,
    ...dayLines
  ].join("\n");
}
var page = xg.ui.settingsPage({
  title: t("settingsTitle"),
  items: () => [
    xg.ui.header(t("general")),
    xg.ui.check({
      id: "live",
      text: t("liveIngest"),
      icon: xg.icons.common("star"),
      checked: liveOn(),
      onChange: (checked) => {
        localStorage.setItem(SET_LIVE, checked ? "1" : "0");
      }
    }),
    xg.ui.separator(t("liveIngestInfo")),
    xg.ui.select({
      id: "backfill",
      text: t("backfill"),
      icon: xg.icons.common("search"),
      items: [t("backfill500"), t("backfill2000"), t("backfill5000")],
      selected: backfillLimit() === 500 ? 0 : backfillLimit() === 2e3 ? 1 : 2,
      onChange: (index) => {
        localStorage.setItem(SET_BACKFILL, String([500, 2e3, 5e3][index]));
      }
    }),
    xg.ui.separator(t("backfillInfo")),
    xg.ui.select({
      id: "retention",
      text: t("retention"),
      icon: xg.icons.common("refresh"),
      items: [t("retention30"), t("retention90"), t("retention365"), t("retentionForever")],
      selected: retentionDays() === 30 ? 0 : retentionDays() === 90 ? 1 : retentionDays() === 365 ? 2 : 3,
      onChange: (index) => {
        localStorage.setItem(SET_RETENTION, String([30, 90, 365, 0][index]));
        prune();
      }
    }),
    xg.ui.button({
      id: "reset",
      text: t("resetData"),
      icon: xg.icons.common("delete"),
      onClick: async () => {
        const answer = await xg.ui.dialog({
          title: t("resetData"),
          message: t("resetConfirm"),
          positive: t("resetData"),
          negative: t("close")
        });
        if (answer !== "positive") return;
        db.exec("DELETE FROM stats");
        xg.ui.toast(t("erased"));
        page.invalidate();
      }
    }),
    xg.ui.separator()
  ]
});
xg.registerSettings(page);
xg.registerChatAction({
  id: "analyze-history",
  text: t("actionAnalyze"),
  icon: xg.icons.common("search"),
  callback: (ctx) => {
    void (async () => {
      try {
        xg.ui.toast(t("scanning"));
        const account = xg.account();
        let stored = 0;
        let fresh = 0;
        for await (const message of account.iterHistory(ctx.dialogId, { limit: backfillLimit() })) {
          if (message.isService) continue;
          stored++;
          fresh += store(message);
        }
        xg.ui.toast(t("analyzed").replace("%d", String(stored)).replace("%d", String(fresh)));
      } catch (error) {
        const message = error instanceof Error ? error.message : String(error);
        xg.ui.toast(t("scanFailed").replace("%s", message));
      }
    })();
  }
});
xg.registerChatAction({
  id: "chat-stats",
  text: t("actionStats"),
  icon: xg.icons.common("info"),
  callback: (ctx) => {
    void (async () => {
      const account = xg.account();
      await xg.ui.dialog({
        title: t("statsTitle"),
        message: statsFor(ctx.dialogId, account),
        positive: t("close")
      });
    })();
  }
});
console.log("chat-analytics ready");
