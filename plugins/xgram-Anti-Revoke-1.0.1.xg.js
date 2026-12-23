// ==XgPlugin==
// @name         Anti Revoke
// @id           xgram.anti-revoke
// @author       Xgram
// @version      1.0.1
// @description  Keeps a local copy of messages so deleted ones stay readable, with a history on the plugin page
// @description:fa از پیام‌ها نسخه محلی نگه می‌دارد تا پیام‌های حذف‌شده خوانا بمانند، با تاریخچه در صفحه پلاگین
// @icon         xg://eyeOff
// @grant        onUpdate(new_message, delete_message)
// @grant        account.read(peers, messages)
// @grant        account.write(send)
// @grant        sqlite
// @grant        clipboard.write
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

// src/anti-revoke/index.ts
var STRINGS = {
  settingsTitle: { en: "Anti Revoke", fa: "ضد حذف پیام" },
  general: { en: "General", fa: "عمومی" },
  enabled: { en: "Keep copies of new messages", fa: "نگه‌داشتن نسخه پیام‌های جدید" },
  enabledInfo: {
    en: "Text and media kind of every incoming message, stored locally on this device only.",
    fa: "متن و نوع مدیای هر پیام دریافتی، فقط روی همین دستگاه ذخیره می‌شود."
  },
  keepOwn: { en: "Also keep my own messages", fa: "نگه‌داشتن پیام‌های خودم" },
  notifySaved: { en: "Copy deleted messages to Saved Messages", fa: "ارسال پیام‌های حذف‌شده به پیام‌های ذخیره‌شده" },
  notifySavedInfo: {
    en: "When something is deleted, a copy with the chat name arrives in Saved Messages.",
    fa: "وقتی پیامی حذف شود، نسخه‌ای همراه نام چت به پیام‌های ذخیره‌شده ارسال می‌شود."
  },
  retention: { en: "Keep copies for", fa: "مدت نگه‌داری نسخه‌ها" },
  retention7: { en: "7 days", fa: "۷ روز" },
  retention30: { en: "30 days", fa: "۳۰ روز" },
  retention90: { en: "90 days", fa: "۹۰ روز" },
  retentionForever: { en: "Forever", fa: "برهمیشه" },
  deletedHeader: { en: "Deleted messages", fa: "پیام‌های حذف‌شده" },
  deletedEmpty: { en: "Nothing deleted yet. Messages that disappear show up here.", fa: "هنوز چیزی حذف نشده. پیام‌هایی که حذف شوند اینجا ظاهر می‌شوند." },
  deletedFooter: { en: "Tap a message to open the chat, copy its text or drop the copy.", fa: "روی پیام بزنید تا چت باز شود، متنش کپی شود یا نسخه پاک شود." },
  openChat: { en: "Open chat", fa: "بازکردن چت" },
  copyText: { en: "Copy text", fa: "کپی متن" },
  forget: { en: "Forget this copy", fa: "پاک‌کردن این نسخه" },
  forgetConfirm: { en: "Drop this saved copy?", fa: "این نسخه ذخیره‌شده پاک شود؟" },
  clearHistory: { en: "Clear deleted history", fa: "پاک‌کردن تاریخچه حذف‌شده‌ها" },
  clearConfirm: { en: "Forget every saved deleted message?", fa: "همه پیام‌های ذخیره‌شده پاک شوند؟" },
  cleared: { en: "History cleared", fa: "تاریخچه پاک شد" },
  copied: { en: "Text copied", fa: "متن کپی شد" },
  noText: { en: "(no text)", fa: "(بدون متن)" },
  deletedIn: { en: "Deleted in", fa: "حذف‌شده در" },
  statsFooter: { en: "Copies", fa: "نسخه‌ها" },
  ownTag: { en: "you", fa: "شما" }
};
var t = makeT(STRINGS);
var SET_ENABLED = "enabled";
var SET_KEEP_OWN = "keepOwn";
var SET_NOTIFY = "notifySaved";
var SET_RETENTION = "retentionDays";
function isOn(key, fallback = false) {
  const raw = localStorage.getItem(key);
  if (raw === null) return fallback;
  return raw === "1";
}
function retentionDays() {
  const raw = localStorage.getItem(SET_RETENTION);
  if (raw === null) return 30;
  const days = Number(raw);
  if (!Number.isFinite(days) || days < 0) return 30;
  return days;
}
var db = xg.sqlite.open();
db.exec(`
  CREATE TABLE IF NOT EXISTS kept (
    dialog_id INTEGER NOT NULL,
    msg_id INTEGER NOT NULL,
    out INTEGER NOT NULL,
    date INTEGER NOT NULL,
    text TEXT,
    preview TEXT,
    media TEXT,
    deleted INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (dialog_id, msg_id)
  )`);
db.exec("CREATE INDEX IF NOT EXISTS kept_deleted ON kept (deleted, date)");
function prune() {
  const days = retentionDays();
  if (days > 0) {
    const cutoff = Math.floor(Date.now() / 1e3) - days * 86400;
    db.prepare("DELETE FROM kept WHERE date < ?").run(cutoff);
  }
}
function previewOf(account, message) {
  try {
    const preview = account.previewMessage(message);
    const text = typeof preview === "string" ? preview : preview?.text;
    return typeof text === "string" && text !== "" ? text : "";
  } catch {
    return "";
  }
}
prune();
xg.onNewMessage((message, account) => {
  if (!isOn(SET_ENABLED, true)) return;
  if (message.isService || message.dialogId === null) return;
  if (message.out && !isOn(SET_KEEP_OWN)) return;
  try {
    const text = message.text.slice(0, 4e3);
    const media = message.mediaType ?? "";
    const preview = text !== "" ? "" : previewOf(account, message);
    db.prepare("INSERT OR REPLACE INTO kept (dialog_id, msg_id, out, date, text, preview, media, deleted) VALUES (?, ?, ?, ?, ?, ?, ?, 0)").run(message.dialogId, message.id, message.out ? 1 : 0, message.date, text, preview, media);
  } catch (error) {
    console.warn("anti-revoke store failed", error);
  }
});
xg.onMessageDeleted(async (dialogId, messageIds, account) => {
  if (!isOn(SET_ENABLED, true) || dialogId === null) return;
  const notify = isOn(SET_NOTIFY);
  const lines = [];
  try {
    for (const id of messageIds) {
      const row = db.prepare("SELECT out, text, preview, media FROM kept WHERE dialog_id = ? AND msg_id = ?").get(dialogId, id);
      if (row === void 0) continue;
      if (row.out === 1 && !isOn(SET_KEEP_OWN)) continue;
      db.prepare("UPDATE kept SET deleted = 1 WHERE dialog_id = ? AND msg_id = ?").run(dialogId, id);
      if (notify && lines.length < 5) {
        const body = typeof row.text === "string" && row.text !== "" ? row.text : String(row.preview ?? row.media ?? t("noText"));
        lines.push(`• ${body.slice(0, 500)}`);
      }
    }
    if (notify && lines.length > 0) {
      const name = dialogName(account, dialogId);
      await account.sendMessage("me", xg.utils.md`${t("deletedIn")} **${name}**:\n${lines.join("\n")}`, { silent: true });
    }
  } catch (error) {
    console.warn("anti-revoke delete handling failed", error);
  }
});
function deletedRows(limit) {
  return db.prepare("SELECT dialog_id, msg_id, out, date, text, preview, media FROM kept WHERE deleted = 1 ORDER BY date DESC LIMIT ?").all(limit);
}
function deletedCount() {
  const row = db.prepare("SELECT COUNT(*) AS n FROM kept WHERE deleted = 1").get();
  return row?.n ?? 0;
}
function rowLabel(account, row) {
  const body = typeof row.text === "string" && row.text !== "" ? row.text : String(row.preview ?? row.media ?? t("noText"));
  const short = body.length > 60 ? `${body.slice(0, 60)}…` : body;
  const who = row.out === 1 ? t("ownTag") : dialogName(account, row.dialog_id);
  return `${who}: ${short}`;
}
function rowTime(row) {
  return new Date(row.date * 1e3).toLocaleString();
}
var page = xg.ui.settingsPage({
  title: t("settingsTitle"),
  items: () => {
    const account = xg.account();
    const rows = deletedRows(30);
    const items = [
      xg.ui.header(t("general")),
      xg.ui.check({
        id: "enabled",
        text: t("enabled"),
        icon: xg.icons.common("eyeOff"),
        checked: isOn(SET_ENABLED, true),
        onChange: (checked) => {
          localStorage.setItem(SET_ENABLED, checked ? "1" : "0");
        }
      }),
      xg.ui.separator(t("enabledInfo")),
      xg.ui.check({
        id: "keepOwn",
        text: t("keepOwn"),
        icon: xg.icons.common("user"),
        checked: isOn(SET_KEEP_OWN),
        onChange: (checked) => {
          localStorage.setItem(SET_KEEP_OWN, checked ? "1" : "0");
        }
      }),
      xg.ui.check({
        id: "notify",
        text: t("notifySaved"),
        icon: xg.icons.common("forward"),
        checked: isOn(SET_NOTIFY),
        onChange: (checked) => {
          localStorage.setItem(SET_NOTIFY, checked ? "1" : "0");
        }
      }),
      xg.ui.separator(t("notifySavedInfo")),
      xg.ui.select({
        id: "retention",
        text: t("retention"),
        icon: xg.icons.common("refresh"),
        items: [t("retention7"), t("retention30"), t("retention90"), t("retentionForever")],
        selected: retentionDays() === 7 ? 0 : retentionDays() === 30 ? 1 : retentionDays() === 90 ? 2 : 3,
        onChange: (index) => {
          localStorage.setItem(SET_RETENTION, String([7, 30, 90, 0][index]));
          prune();
          page.invalidate();
        }
      }),
      xg.ui.header(t("deletedHeader"))
    ];
    if (rows.length === 0) {
      items.push(xg.ui.separator(t("deletedEmpty")));
    }
    for (const row of rows) {
      items.push(xg.ui.button({
        id: `row-${row.dialog_id}-${row.msg_id}`,
        text: rowLabel(account, row),
        subtitle: rowTime(row),
        icon: xg.icons.avatar(row.dialog_id, { account: account.id }),
        onClick: async () => {
          const answer = await xg.ui.chooser({
            title: t("deletedHeader"),
            items: [
              { text: t("openChat"), subtitle: rowTime(row) },
              { text: t("copyText") },
              { text: t("forget"), danger: true }
            ]
          });
          if (answer === 0) {
            xg.ui.openPage({ type: "chat", dialogId: row.dialog_id, messageId: row.msg_id, account: account.id });
          } else if (answer === 1) {
            await xg.clipboard.write(String(row.text ?? row.preview ?? ""));
            xg.ui.toast(t("copied"));
          } else if (answer === 2) {
            const confirm = await xg.ui.dialog({
              title: t("forgetConfirm"),
              positive: t("forget"),
              negative: "OK"
            });
            if (confirm === "positive") {
              db.prepare("DELETE FROM kept WHERE dialog_id = ? AND msg_id = ?").run(row.dialog_id, row.msg_id);
              page.invalidate();
            }
          }
        }
      }));
    }
    items.push(xg.ui.separator(t("deletedFooter")));
    items.push(xg.ui.button({
      id: "clear",
      text: t("clearHistory"),
      icon: xg.icons.common("delete"),
      onClick: async () => {
        const answer = await xg.ui.dialog({
          title: t("clearHistory"),
          message: t("clearConfirm"),
          positive: t("clearHistory"),
          negative: "OK"
        });
        if (answer === "positive") {
          db.prepare("DELETE FROM kept WHERE deleted = 1").run();
          xg.ui.toast(t("cleared"));
          page.invalidate();
        }
      }
    }));
    items.push(xg.ui.separator(`${t("statsFooter")}: ${deletedCount()}`));
    return items;
  }
});
xg.registerSettings(page);
console.log("anti-revoke ready");
