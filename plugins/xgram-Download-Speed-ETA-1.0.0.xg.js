// ==XgPlugin==
// @name         Download Speed & ETA
// @id           xgram.download-eta
// @author       @Nedomyzekant (original), Xgram port
// @version      1.0.0
// @description  Replaces the download subtitle under file names with percentage, smoothed speed and estimated time remaining
// @description:fa زیرنویس دانلود زیر نام فایل‌ها را با درصد، سرعت هموارشده و زمان باقی‌ماندهٔ تخمینی عوض می‌کند
// @icon         xg://refresh
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags      media tools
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

// src/download-eta/index.ts
var STRINGS = {
  title: { en: "Download Speed & ETA", ru: "Скорость и время загрузки", fa: "سرعت و زمان دانلود" },
  enabled: { en: "Show download progress", ru: "Показывать прогресс загрузки", fa: "نمایش پیشرفت دانلود" },
  enabledSub: { en: "Percentage, speed and remaining time under the file name", ru: "Проценты, скорость и оставшееся время под именем файла", fa: "درصد، سرعت و زمان باقی‌مانده زیر نام فایل" },
  showSpeed: { en: "Show speed", ru: "Показывать скорость", fa: "نمایش سرعت" },
  showSpeedSub: { en: "Current download speed", ru: "Текущая скорость скачивания", fa: "سرعت فعلی دانلود" },
  showEta: { en: "Show remaining time", ru: "Показывать оставшееся время", fa: "نمایش زمان باقی‌مانده" },
  showEtaSub: { en: "Estimated time to finish", ru: "Примерное время до завершения", fa: "زمان تقریبی تا پایان" },
  autoNote: { en: "Values update automatically while a file is downloading", ru: "Значения обновляются автоматически во время скачивания файла", fa: "مقادیر هنگام دانلود فایل خودکار به‌روز می‌شوند" },
  done: { en: "done", ru: "готово", fa: "تمام" }
};
var t = makeT(STRINGS);
var DEFAULTS = { enabled: true, showSpeed: true, showEta: true };
var cfg = loadJson("xg-download-eta", DEFAULTS);
function saveCfg() {
  cfg = { ...cfg };
  saveJson("xg-download-eta", cfg);
}
var lang = appLang();
function unit(level) {
  if (lang === "ru") return level === 0 ? "Б/с" : level === 1 ? "КБ/с" : level === 2 ? "МБ/с" : "ГБ/с";
  if (lang === "fa") return level === 0 ? "B/s" : level === 1 ? "KB/s" : level === 2 ? "MB/s" : "GB/s";
  return level === 0 ? "B/s" : level === 1 ? "KB/s" : level === 2 ? "MB/s" : "GB/s";
}
function fmtSpeed(bps) {
  if (bps <= 0) return "0 " + unit(1);
  if (bps < 1024) return `${bps.toFixed(0)} ${unit(0)}`;
  const kbps = bps / 1024;
  if (kbps < 1024) return `${kbps.toFixed(0)} ${unit(1)}`;
  const mbps = kbps / 1024;
  if (mbps < 1024) return `${mbps.toFixed(1)} ${unit(2)}`;
  return `${(mbps / 1024).toFixed(2)} ${unit(3)}`;
}
function fmtEta(seconds) {
  const sec = Math.max(1, Math.round(seconds));
  const s = (n) => lang === "ru" ? `${n}с` : lang === "fa" ? `${n}ث` : `${n}s`;
  const m = (n) => lang === "ru" ? `${n}м` : lang === "fa" ? `${n}د` : `${n}m`;
  const h = (n) => lang === "ru" ? `${n}ч` : lang === "fa" ? `${n}س` : `${n}h`;
  const d = (n) => lang === "ru" ? `${n}д` : lang === "fa" ? `${n}روز` : `${n}d`;
  if (sec < 60) return `~${s(sec)}`;
  const mins = Math.floor(sec / 60);
  const restS = sec % 60;
  if (mins < 60) {
    if (restS === 0 || mins >= 10) return `~${m(mins)}`;
    return `~${m(mins)} ${s(restS)}`;
  }
  const hours = Math.floor(mins / 60);
  const restM = mins % 60;
  if (hours < 24) {
    if (restM === 0) return `~${h(hours)}`;
    return `~${h(hours)} ${m(restM)}`;
  }
  const days = Math.floor(hours / 24);
  return `~${d(days)} ${h(hours % 24)}`;
}
var DownloadStats = class {
  startTs;
  lastTs;
  startBytes;
  lastBytes;
  emaBps;
  totalBytes;
  constructor(now, loaded, total) {
    this.startTs = now;
    this.lastTs = now;
    this.startBytes = loaded;
    this.lastBytes = loaded;
    this.emaBps = 0;
    this.totalBytes = total;
  }
  update(now, loaded, total) {
    if (total > 0) this.totalBytes = total;
    if (loaded < this.lastBytes || now - this.lastTs > 15) {
      this.startTs = now;
      this.lastTs = now;
      this.startBytes = loaded;
      this.lastBytes = loaded;
      this.emaBps = 0;
      return;
    }
    const dt = now - this.lastTs;
    const db = loaded - this.lastBytes;
    if (dt >= 0.25 && db >= 0) {
      const instBps = db / dt;
      if (this.emaBps <= 0) {
        const totalDt = Math.max(0.1, now - this.startTs);
        const avgBps = Math.max(0, (loaded - this.startBytes) / totalDt);
        this.emaBps = avgBps <= 0 ? instBps : 0.5 * instBps + 0.5 * avgBps;
      } else {
        this.emaBps = 0.3 * instBps + 0.7 * this.emaBps;
      }
      this.lastTs = now;
      this.lastBytes = loaded;
    } else if (db > 0 && this.emaBps <= 0) {
      const totalDt = now - this.startTs;
      if (totalDt >= 0.35) this.emaBps = (loaded - this.startBytes) / totalDt;
    }
  }
  etaSeconds(loaded, total) {
    if (this.emaBps <= 1 || total <= loaded) return -1;
    return (total - loaded) / this.emaBps;
  }
};
var stats = /* @__PURE__ */ new Map();
var cellKeys = /* @__PURE__ */ new Map();
function identityOf(obj) {
  try {
    return System.callStatic("identityHashCode", obj);
  } catch {
    return 0;
  }
}
function keyForCell(cell) {
  const cid = identityOf(cell);
  const known = cellKeys.get(cid);
  if (known !== void 0) return known;
  try {
    const doc = cell.getField("documentAttach");
    if (doc !== null) {
      const name = FileLoader.callStatic("getDocumentFileName", doc);
      if (typeof name === "string" && name !== "") {
        setCellKey(cid, name);
        return name;
      }
      return `doc:${String(doc.getField("id"))}`;
    }
  } catch {
  }
  return `cell:${cid}`;
}
function setCellKey(cid, name) {
  cellKeys.set(cid, name);
  if (cellKeys.size > 256) {
    for (const [key] of [...cellKeys.entries()].slice(0, 128)) cellKeys.delete(key);
  }
}
function trackProgress(key, downloaded, total) {
  const now = Date.now() / 1e3;
  let st = stats.get(key);
  if (st === void 0) {
    stats.set(key, new DownloadStats(now, downloaded, total));
    if (stats.size > 256) {
      const oldest = [...stats.entries()].sort((a, b) => a[1].lastTs - b[1].lastTs).slice(0, 128);
      for (const [k] of oldest) stats.delete(k);
    }
  } else {
    st.update(now, downloaded, total);
  }
}
function buildLabel(loaded, total, bps, etaSec) {
  const pct = total > 0 ? Math.min(100, Math.floor(loaded / total * 100)) : 0;
  const parts = [`${pct}%`];
  if (cfg.showSpeed && bps > 0) parts.push(fmtSpeed(bps));
  if (cfg.showEta) {
    if (etaSec > 0) parts.push(fmtEta(etaSec));
    else if (loaded >= total && total > 0) parts.push(STRINGS.done[lang] ?? "done");
    else parts.push(bps <= 0 ? "..." : fmtEta(1));
  }
  const full = parts.join(" • ");
  if (parts.length >= 3) return [full, `${parts[0]} • ${parts[2]}`, parts[0]];
  return [full, parts[0]];
}
var ChatMessageCell = xg.jvm.cls("org.telegram.ui.Cells.ChatMessageCell");
var FileLoader = xg.jvm.cls("org.telegram.messenger.FileLoader");
var Theme = xg.jvm.cls("org.telegram.ui.ActionBar.Theme");
var AndroidUtilities = xg.jvm.cls("org.telegram.messenger.AndroidUtilities");
var TextUtils = xg.jvm.cls("android.text.TextUtils");
var TruncateAt = xg.jvm.cls("android.text.TextUtils$TruncateAt");
var StaticLayout = xg.jvm.cls("android.text.StaticLayout");
var LayoutAlignment = xg.jvm.cls("android.text.Layout$Alignment");
var System = xg.jvm.cls("java.lang.System");
function dp(value) {
  return AndroidUtilities.callStatic("dp", value);
}
xg.xposed.hookAllOverloads(ChatMessageCell, "onProgressDownload", {
  before(ctx) {
    if (!cfg.enabled) return;
    if (ctx.args.length !== 3) return;
    const cell = ctx.thisObject;
    if (cell === null) return;
    const fileName = typeof ctx.args[0] === "string" ? ctx.args[0] : "";
    const downloaded = Number(ctx.args[1]);
    const total = Number(ctx.args[2]);
    if (!(total > 0)) return;
    const key = fileName !== "" ? fileName : keyForCell(cell);
    setCellKey(identityOf(cell), key);
    trackProgress(key, downloaded, total);
  }
});
xg.xposed.hookAllOverloads(ChatMessageCell, "createLoadingProgressLayout", {
  after(ctx) {
    if (!cfg.enabled) return;
    if (ctx.args.length !== 2) return;
    const cell = ctx.thisObject;
    if (cell === null) return;
    const loaded = Number(ctx.args[0]);
    const total = Number(ctx.args[1]);
    if (!(total > 0)) return;
    let doc = null;
    try {
      doc = cell.getField("documentAttach");
    } catch {
    }
    if (doc === null) return;
    const key = keyForCell(cell);
    const now = Date.now() / 1e3;
    let st = stats.get(key);
    if (st === void 0) {
      st = new DownloadStats(now, loaded, total);
      stats.set(key, st);
    } else if (st.lastBytes !== loaded) {
      st.update(now, loaded, total);
    }
    let paint = null;
    try {
      paint = Theme.getStaticField("chat_infoPaint");
    } catch {
    }
    if (paint === null) return;
    let bgW = 0;
    let infoW = 0;
    let docW = 0;
    try {
      bgW = Number(cell.getField("backgroundWidth")) || 0;
      infoW = Number(cell.getField("infoWidth")) || 0;
      docW = Number(cell.getField("docTitleWidth")) || 0;
    } catch {
    }
    let maxW = Math.max(infoW, docW, bgW > dp(100) ? bgW - dp(68) : dp(160));
    if (bgW > dp(68)) maxW = Math.min(maxW, bgW - dp(48));
    maxW = Math.max(dp(72), maxW);
    const candidates = buildLabel(loaded, total, st.emaBps, st.etaSeconds(loaded, total));
    let chosen = candidates[candidates.length - 1];
    for (const cand of candidates) {
      try {
        if (paint.call("measureText", cand) <= maxW) {
          chosen = cand;
          break;
        }
      } catch {
      }
    }
    try {
      const ellipsized = String(
        TextUtils.callStatic("ellipsize", chosen, paint, maxW, TruncateAt.getStaticField("END"))
      );
      const measured = Math.ceil(paint.call("measureText", ellipsized)) + dp(2);
      const w = Math.max(dp(16), Math.min(maxW + dp(4), measured));
      const layout = new StaticLayout(
        ellipsized,
        paint,
        w,
        LayoutAlignment.getStaticField("ALIGN_NORMAL"),
        1,
        0,
        false
      );
      cell.setField("loadingProgressLayout", layout);
    } catch (error) {
      console.warn("download-eta: layout build failed", error);
    }
  }
});
var page = xg.ui.settingsPage({
  title: STRINGS.title[lang] ?? "Download Speed & ETA",
  items: () => [
    xg.ui.check({
      text: t("enabled"),
      subtitle: t("enabledSub"),
      icon: xg.icons.common("download"),
      checked: cfg.enabled,
      onChange: () => {
        cfg.enabled = !cfg.enabled;
        saveCfg();
        page.invalidate();
      }
    }),
    xg.ui.check({
      text: t("showSpeed"),
      subtitle: t("showSpeedSub"),
      icon: xg.icons.common("refresh"),
      checked: cfg.showSpeed,
      onChange: () => {
        cfg.showSpeed = !cfg.showSpeed;
        saveCfg();
        page.invalidate();
      }
    }),
    xg.ui.check({
      text: t("showEta"),
      subtitle: t("showEtaSub"),
      icon: xg.icons.common("star"),
      checked: cfg.showEta,
      onChange: () => {
        cfg.showEta = !cfg.showEta;
        saveCfg();
        page.invalidate();
      }
    }),
    xg.ui.separator(t("autoNote"))
  ]
});
xg.registerSettings(page);
console.log("download-eta ready");
