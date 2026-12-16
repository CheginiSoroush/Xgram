// ==XgPlugin==
// @name         Timers & Stopwatches
// @id           xgram.timers
// @author       @Kaktusik_A & AI (original), Xgram port
// @version      1.0.0
// @description  Timers and stopwatches from the chat menu or the .tm command, with optional chat notifications
// @description:fa تایمر و کرنومتر از منوی چت یا دستور .tm، با اعلام اختیاری در چت
// @icon         xg://bookmark
// @grant        interceptSendMessage
// @grant        account.write(send)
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

// src/timers/index.ts
var STRINGS = {
  newTimer: { en: "New timer", ru: "Новый таймер", fa: "تایمر جدید" },
  newStopwatch: { en: "New stopwatch", ru: "Новый секундомер", fa: "کرنومتر جدید" },
  timerName: { en: "Timer name", ru: "Название таймера", fa: "نام تایمر" },
  timerNameHint: { en: "Tea", ru: "Чай", fa: "چای" },
  timerDuration: { en: "Duration (1h 5m 30s or 90s)", ru: "Длительность (1ч 5м 30с или 90с)", fa: "مدت (1س 5د 30ث یا 90ث)" },
  stopwatchName: { en: "Stopwatch name", ru: "Название секундомера", fa: "نام کرنومتر" },
  stopwatchNameHint: { en: "Workout", ru: "Тренировка", fa: "تمرین" },
  pause: { en: "Pause", ru: "Пауза", fa: "توقف" },
  resume: { en: "Resume", ru: "Продолжить", fa: "ادامه" },
  reset: { en: "Reset", ru: "Сброс", fa: "صفر کردن" },
  notify: { en: "Notify in the chat it was started from", ru: "Сообщить в чате, где запущен", fa: "اعلام در چتی که از آن اجرا شده" },
  delete: { en: "Delete", ru: "Удалить", fa: "حذف" },
  empty: { en: "No timers or stopwatches yet.", ru: "Пока нет таймеров и секундомеров.", fa: "هنوز تایمر یا کرنومتری ندارید." },
  durationInvalid: { en: "Could not read the duration. Use 1h 5m 30s or 90s.", ru: "Не удалось прочитать длительность. Используйте 1ч 5м 30с или 90с.", fa: "مدت را متوجه نشدم. از 1س 5د 30ث یا 90ث استفاده کنید." },
  finished: { en: "Timer finished: {n}", ru: "Таймер завершён: {n}", fa: "تایمر تمام شد: {n}" },
  openMenu: { en: "Timers & Stopwatches", ru: "Таймеры и секундомеры", fa: "تایمرها و کرنومترها" },
  help: { en: "Also opens from the chat menu, or by sending .tm in a chat.", ru: "Также открывается из меню чата или командой .tm в чате.", fa: "از منوی چت یا با فرستادن .tm در چت هم باز می‌شود." }
};
var t = makeT(STRINGS);
var SET_ENTRIES = "entries";
function entries() {
  return loadJson(SET_ENTRIES, []);
}
function saveEntries(list) {
  saveJson(SET_ENTRIES, list.map((entry) => ({ ...entry, savedAt: Date.now() })));
}
function liveMs(entry) {
  const live = entry.elapsedMs + (entry.running && entry.lastStart !== null ? Date.now() - entry.lastStart : 0);
  if (entry.kind === "timer" && !entry.finished) return Math.min(live, entry.totalMs);
  return live;
}
function fmt(ms) {
  const total = Math.max(0, Math.floor(ms / 1e3));
  const d = Math.floor(total / 86400);
  const h = Math.floor(total % 86400 / 3600);
  const m = Math.floor(total % 3600 / 60);
  const s = total % 60;
  const pad = (value) => String(value).padStart(2, "0");
  return d > 0 ? `${d}d ${pad(h)}:${pad(m)}:${pad(s)}` : `${pad(h)}:${pad(m)}:${pad(s)}`;
}
function display(entry) {
  const icon = entry.kind === "timer" ? "⏱" : "⏲";
  if (entry.kind === "timer" && entry.finished) return `${icon} ${entry.name}  [+${fmt(liveOvertime(entry))}]`;
  if (entry.kind === "timer" && !entry.running) return `${icon} ${entry.name}  [${fmt(liveMs(entry))}] ⏸`;
  if (entry.kind === "timer") return `${icon} ${entry.name}  [${fmt(Math.max(0, entry.totalMs - liveMs(entry)))}]`;
  return `${icon} ${entry.name}  [${fmt(liveMs(entry))}]`;
}
function liveOvertime(entry) {
  return entry.overtimeMs + (entry.running && entry.lastStart !== null ? Date.now() - entry.lastStart : 0);
}
function parseDuration(text) {
  const trimmed = text.trim().toLowerCase();
  const full = trimmed.match(/^(?:(\d+)\s*(?:h|س|ч)\s*)?(?:(\d+)\s*(?:m|د|м|min)\s*)?(?:(\d+)\s*(?:s|ث|с|sec)?\s*)$/);
  if (full === null) {
    const plain = trimmed.match(/^\d+$/);
    if (plain === null) return null;
    return Number(trimmed) * 1e3;
  }
  const hours = Number(full[1] ?? 0);
  const minutes = Number(full[2] ?? 0);
  const seconds = Number(full[3] ?? 0);
  const total = hours * 3600 + minutes * 60 + seconds;
  return total > 0 ? total * 1e3 : null;
}
var currentChat = null;
async function notifyFinished(entry) {
  const message = t("finished").replace("{n}", entry.name);
  void xg.ui.bulletin({ text: message, icon: xg.icons.common("star") });
  if (!entry.notifyChat || entry.dialogId === null) return;
  try {
    await xg.account().sendMessage(entry.dialogId, message, {
      topicId: entry.topicId ?? void 0,
      silent: true
    });
  } catch (error) {
    console.warn("timers notify failed", error);
  }
}
var lastSave = 0;
setInterval(() => {
  const now = Date.now();
  const list = entries();
  let changed = false;
  const finishedNow = [];
  for (const entry of list) {
    if (entry.lastStart === null || !entry.running) continue;
    const delta = now - entry.lastStart;
    entry.lastStart = now;
    if (entry.kind === "timer" && entry.finished) {
      entry.overtimeMs += delta;
    } else {
      entry.elapsedMs += delta;
      if (entry.kind === "timer" && entry.elapsedMs >= entry.totalMs) {
        entry.finished = true;
        entry.elapsedMs = entry.totalMs;
        entry.overtimeMs = 0;
        finishedNow.push(entry);
      }
    }
    changed = true;
  }
  if (changed && now - lastSave > 5e3) {
    lastSave = now;
    saveEntries(list);
  }
  for (const entry of finishedNow) void notifyFinished(entry);
  page.invalidate();
}, 1e3);
async function createTimer() {
  const name = await xg.ui.prompt({ title: t("timerName"), hint: t("timerNameHint"), value: "" });
  if (name === null) return;
  const duration = await xg.ui.prompt({ title: t("timerDuration"), hint: "1h 5m 30s", value: "" });
  if (duration === null) return;
  const totalMs = parseDuration(duration);
  if (totalMs === null) {
    void xg.ui.bulletin({ text: t("durationInvalid"), icon: xg.icons.animation("error") });
    return;
  }
  const list = entries();
  list.push({
    id: `t-${Date.now()}`,
    kind: "timer",
    name: name.trim() === "" ? String(list.length + 1) : name.trim(),
    notifyChat: currentChat !== null,
    dialogId: currentChat?.dialogId ?? null,
    topicId: currentChat?.topicId ?? null,
    running: true,
    finished: false,
    elapsedMs: 0,
    lastStart: Date.now(),
    totalMs,
    overtimeMs: 0,
    savedAt: Date.now()
  });
  saveEntries(list);
  page.invalidate();
}
async function createStopwatch() {
  const name = await xg.ui.prompt({ title: t("stopwatchName"), hint: t("stopwatchNameHint"), value: "" });
  if (name === null) return;
  const list = entries();
  list.push({
    id: `s-${Date.now()}`,
    kind: "stopwatch",
    name: name.trim() === "" ? String(list.length + 1) : name.trim(),
    notifyChat: false,
    dialogId: null,
    topicId: null,
    running: true,
    finished: false,
    elapsedMs: 0,
    lastStart: Date.now(),
    totalMs: 0,
    overtimeMs: 0,
    savedAt: Date.now()
  });
  saveEntries(list);
  page.invalidate();
}
var page = xg.ui.settingsPage({
  title: t("openMenu"),
  items: () => {
    const items = [
      xg.ui.button({ id: "new-timer", text: t("newTimer"), icon: xg.icons.common("plus"), onClick: () => void createTimer() }),
      xg.ui.button({ id: "new-stopwatch", text: t("newStopwatch"), icon: xg.icons.common("plus"), onClick: () => void createStopwatch() }),
      xg.ui.separator(t("help"))
    ];
    const list = entries();
    if (list.length === 0) items.push(xg.ui.separator(t("empty")));
    for (const entry of list) {
      items.push(xg.ui.button({
        id: entry.id,
        text: entry.name,
        subtitle: display(entry),
        icon: xg.icons.common(entry.kind === "timer" ? "star" : "more"),
        onClick: (anchor) => {
          anchor.openMenu([
            {
              text: entry.running ? t("pause") : t("resume"),
              onClick: () => {
                const fresh = entries().find((item) => item.id === entry.id);
                if (fresh === void 0) return;
                const now = Date.now();
                if (fresh.running) {
                  if (fresh.lastStart !== null) fresh.elapsedMs += now - fresh.lastStart;
                  fresh.running = false;
                  fresh.lastStart = null;
                } else {
                  fresh.running = true;
                  fresh.lastStart = now;
                }
                saveEntries(entries().map((item) => item.id === fresh.id ? fresh : item));
                page.invalidate();
              }
            },
            {
              text: t("reset"),
              onClick: () => {
                const fresh = entries().find((item) => item.id === entry.id);
                if (fresh === void 0) return;
                fresh.finished = false;
                fresh.elapsedMs = 0;
                fresh.overtimeMs = 0;
                fresh.running = true;
                fresh.lastStart = Date.now();
                saveEntries(entries().map((item) => item.id === fresh.id ? fresh : item));
                page.invalidate();
              }
            },
            {
              text: t("notify"),
              onClick: () => {
                const fresh = entries().find((item) => item.id === entry.id);
                if (fresh === void 0) return;
                fresh.notifyChat = !fresh.notifyChat;
                if (fresh.notifyChat && currentChat !== null) {
                  fresh.dialogId = currentChat.dialogId;
                  fresh.topicId = currentChat.topicId;
                }
                saveEntries(entries().map((item) => item.id === fresh.id ? fresh : item));
                page.invalidate();
              }
            },
            "separator",
            {
              text: t("delete"),
              danger: true,
              onClick: () => {
                saveEntries(entries().filter((item) => item.id !== entry.id));
                page.invalidate();
              }
            }
          ]);
        }
      }));
    }
    return items;
  }
});
xg.registerSettings(page);
xg.registerChatAction({
  id: "open",
  text: t("openMenu"),
  icon: xg.icons.common("star"),
  callback: (ctx) => {
    currentChat = { dialogId: ctx.dialogId, topicId: ctx.topicId ?? null };
    xg.ui.openPage(page);
  }
});
xg.interceptSendMessage({ text: /^\.tm$/i }, (ctx) => {
  currentChat = { dialogId: ctx.message.peer, topicId: ctx.message.topicId };
  xg.ui.openPage(page);
  return "drop";
});
console.log("timers ready");
