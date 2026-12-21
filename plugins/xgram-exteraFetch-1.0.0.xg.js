// ==XgPlugin==
// @name         exteraFetch
// @id           xgram.extera-fetch
// @author       @shareui/@doctashare (original), Xgram port
// @version      1.0.0
// @description  Sends a system info card with the .efch command: memory, CPU, battery, network, storage and device details
// @description:fa با دستور ef. کارت اطلاعات سیستم می‌فرستد: حافظه، پردازنده، باتری، شبکه، حافظه ذخیره و مشخصات دستگاه
// @icon         xg://info
// @grant        interceptSendMessage
// @grant        account.read(self)
// @grant        account.write(send)
// @grant        unsafe.jvm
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

// src/extera-fetch/index.ts
var STRINGS = {
  help: {
    en: "Sends a system info card with .efch. Rows follow the switches below.",
    ru: "Отправляет карточку информации о системе с .efch. Строки следуют переключателям ниже.",
    fa: "با ef. کارت اطلاعات سیستم می‌فرستد. ردیف‌ها از کلیدهای زیر پیروی می‌کنند."
  },
  enter: { en: "Nothing to show — all rows are off", ru: "Нечего показывать — все строки выключены", fa: "چیزی برای نمایش نیست — همه ردیف‌ها خاموش‌اند" },
  groupApp: { en: "App info", ru: "Приложение", fa: "اطلاعات برنامه" },
  groupMemory: { en: "Memory", ru: "Память", fa: "حافظه" },
  groupCpu: { en: "CPU", ru: "Процессор", fa: "پردازنده" },
  groupSystem: { en: "System", ru: "Система", fa: "سیستم" },
  groupNetwork: { en: "Network", ru: "Сеть", fa: "شبکه" },
  groupStorage: { en: "Storage", ru: "Хранилище", fa: "حافظه ذخیره" },
  groupBattery: { en: "Battery", ru: "Батарея", fa: "باتری" },
  groupDevice: { en: "Device", ru: "Устройство", fa: "دستگاه" },
  groupAccount: { en: "Telegram account", ru: "Аккаунт Telegram", fa: "حساب تلگرام" }
};
var t = makeT(STRINGS);
var CMD = ".efch";
var SET_APP = "group_app";
var SET_MEMORY = "group_memory";
var SET_CPU = "group_cpu";
var SET_SYSTEM = "group_system";
var SET_NETWORK = "group_network";
var SET_STORAGE = "group_storage";
var SET_BATTERY = "group_battery";
var SET_DEVICE = "group_device";
var SET_ACCOUNT = "group_account";
function groupOn(key) {
  const raw = localStorage.getItem(key);
  return raw === null ? true : raw === "1";
}
function getContext() {
  try {
    return xg.jvm.cls("org.telegram.messenger.ApplicationLoader").getStaticField("applicationContext");
  } catch {
    return null;
  }
}
function readFirstLine(path) {
  try {
    const reader = new (xg.jvm.cls("java.io.BufferedReader"))(new (xg.jvm.cls("java.io.FileReader"))(path));
    const line = reader.call("readLine");
    reader.call("close");
    return line ?? null;
  } catch {
    return null;
  }
}
function fileExists(path) {
  try {
    return new (xg.jvm.cls("java.io.File"))(path).call("exists");
  } catch {
    return false;
  }
}
var NETWORK_TYPES = {
  0: "Unknown",
  1: "GPRS",
  2: "EDGE",
  3: "UMTS",
  4: "CDMA",
  5: "EVDO_0",
  6: "EVDO_A",
  7: "1xRTT",
  8: "HSDPA",
  9: "HSUPA",
  10: "HSPA",
  11: "iDen",
  12: "EVDO_B",
  13: "LTE",
  14: "eHRPD",
  15: "HSPA+",
  16: "GSM",
  17: "TD_SCDMA",
  18: "IWLAN",
  19: "LTE_CA",
  20: "NR"
};
var TRANSPORTS = [
  [1, "WiFi"],
  [0, "Mobile"],
  [3, "Ethernet"],
  [4, "VPN"]
];
var lastCpuTotal = -1;
var lastCpuIdle = -1;
function cpuUsage() {
  const line = readFirstLine("/proc/stat");
  if (line === null || !line.startsWith("cpu ")) return "N/A";
  const parts = line.trim().split(/\s+/).slice(1).map(Number);
  if (parts.some(Number.isNaN) || parts.length < 4) return "N/A";
  const total = parts.reduce((sum, value) => sum + value, 0);
  const idle = parts[3];
  if (lastCpuTotal >= 0) {
    const totalDelta = total - lastCpuTotal;
    const idleDelta = idle - lastCpuIdle;
    if (totalDelta > 0) {
      lastCpuTotal = total;
      lastCpuIdle = idle;
      return (100 * (1 - idleDelta / totalDelta)).toFixed(1);
    }
  }
  lastCpuTotal = total;
  lastCpuIdle = idle;
  return "N/A";
}
function mb(bytes) {
  return Math.floor(bytes / (1024 * 1024));
}
function collect(group, label, value, rows) {
  if (value !== null && value !== "") rows.push({ key: group, label, value });
}
function collectInfo(account) {
  const rows = [];
  const context = getContext();
  if (groupOn(SET_APP)) {
    collect("app", "app version", xg.info().appVersion, rows);
    collect("app", "pkg name", context ? String(context.call("getPackageName")) : null, rows);
    try {
      const Process = xg.jvm.cls("android.os.Process");
      collect("app", "pid", String(Process.callStatic("myPid")), rows);
      collect("app", "uid", String(Process.callStatic("myUid")), rows);
    } catch {
    }
    try {
      const runtime = xg.jvm.cls("java.lang.Runtime").callStatic("getRuntime");
      const heap = Number(runtime.call("totalMemory")) - Number(runtime.call("freeMemory"));
      collect("app", "app RAM", `${mb(heap)}`, rows);
    } catch {
    }
  }
  if (groupOn(SET_MEMORY)) {
    try {
      const am = context?.call("getSystemService", "activity");
      const memInfo = new (xg.jvm.cls("android.app.ActivityManager$MemoryInfo"))();
      am.call("getMemoryInfo", memInfo);
      const total = Number(memInfo.getField("totalMem"));
      const avail = Number(memInfo.getField("availMem"));
      collect("mem", "RAM", `${mb(total)}`, rows);
      collect("mem", "used RAM", `${mb(total - avail)}`, rows);
      collect("mem", "available RAM", `${mb(avail)}`, rows);
    } catch {
    }
  }
  if (groupOn(SET_CPU)) {
    try {
      const cores = xg.jvm.cls("java.lang.Runtime").callStatic("getRuntime").call("availableProcessors");
      collect("cpu", "CPU cores", String(cores), rows);
    } catch {
    }
    const freqLine = readFirstLine("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq");
    if (freqLine !== null) {
      const freq = Math.floor(Number(freqLine.trim()) / 1e3);
      if (Number.isFinite(freq) && freq > 0) collect("cpu", "CPU frequency", `${freq}`, rows);
    }
    collect("cpu", "CPU usage", cpuUsage(), rows);
  }
  if (groupOn(SET_SYSTEM)) {
    try {
      const Version = xg.jvm.cls("android.os.Build$VERSION");
      const release = Version.getStaticField("RELEASE");
      const sdk = Version.getStaticField("SDK_INT");
      collect("sys", "android version", `${release} (API ${sdk})`, rows);
    } catch {
    }
    let rooted = "No";
    for (const path of ["/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/app/Superuser.apk"]) {
      if (fileExists(path)) {
        rooted = "Yes";
        break;
      }
    }
    collect("sys", "root status", rooted, rows);
    try {
      const ms = Number(xg.jvm.cls("android.os.SystemClock").callStatic("elapsedRealtime"));
      const minutes = Math.floor(ms / 6e4) % 60;
      const hours = Math.floor(ms / 36e5);
      collect("sys", "system uptime", `${hours}h ${minutes}m`, rows);
    } catch {
    }
    try {
      collect("sys", "JVM", String(xg.jvm.cls("java.lang.System").callStatic("getProperty", "java.vm.name")), rows);
    } catch {
    }
    try {
      collect("sys", "kernel version", String(xg.jvm.cls("java.lang.System").callStatic("getProperty", "os.version")), rows);
    } catch {
    }
  }
  if (groupOn(SET_NETWORK) && context) {
    try {
      const cm = context.call("getSystemService", "connectivity");
      const network = cm.call("getActiveNetwork");
      if (network === null) collect("net", "network type", "Disconnected", rows);
      else {
        const caps = cm.call("getNetworkCapabilities", network);
        let type = "Unknown";
        for (const [transport, name] of TRANSPORTS) {
          if (caps.call("hasTransport", transport)) {
            type = name;
            break;
          }
        }
        collect("net", "network type", type, rows);
      }
    } catch {
    }
    try {
      const wifi = context.call("getSystemService", "wifi").call("getConnectionInfo");
      const rssi = Number(wifi.call("getRssi"));
      collect("net", "WiFi signal", rssi !== -127 ? String(rssi) : "Not connected", rows);
    } catch {
    }
    try {
      const tm = context.call("getSystemService", "phone");
      const type = Number(tm.call("getNetworkType"));
      collect("net", "mobile network", NETWORK_TYPES[type] ?? "Unknown", rows);
      collect("net", "SIM operator", String(tm.call("getSimOperatorName")), rows);
    } catch {
    }
    try {
      const interfaces = xg.jvm.cls("java.net.NetworkInterface").callStatic("getNetworkInterfaces");
      let ip = null;
      while (ip === null && interfaces.call("hasMoreElements")) {
        const ni = interfaces.call("nextElement");
        if (!ni.call("isLoopback") && !ni.call("isUp")) continue;
        const addresses = ni.call("getInetAddresses");
        while (addresses.call("hasMoreElements")) {
          const addr = addresses.call("nextElement");
          const host = String(addr.call("getHostAddress"));
          if (host.includes(":")) continue;
          if (host === "127.0.0.1") continue;
          ip = host;
          break;
        }
      }
      collect("net", "IP address", ip, rows);
    } catch {
    }
  }
  if (groupOn(SET_STORAGE)) {
    try {
      const dataDir = xg.jvm.cls("android.os.Environment").callStatic("getDataDirectory");
      const stat = new (xg.jvm.cls("android.os.StatFs"))(dataDir.call("getPath"));
      const total = (Number(stat.call("getTotalBytes")) / 1024 ** 3).toFixed(1);
      const available = (Number(stat.call("getAvailableBytes")) / 1024 ** 3).toFixed(1);
      collect("sto", "storage usage", `${(Number(total) - Number(available)).toFixed(1)}/${total}`, rows);
    } catch {
    }
  }
  if (groupOn(SET_BATTERY) && context) {
    try {
      const filter = new (xg.jvm.cls("android.content.IntentFilter"))("android.intent.action.BATTERY_CHANGED");
      const intent = context.call("registerReceiver", null, filter);
      const level = Number(intent.call("getIntExtra", "level", -1));
      const scale = Number(intent.call("getIntExtra", "scale", -1));
      if (level >= 0 && scale > 0) collect("bat", "battery lvl", String(Math.floor(level / scale * 100)), rows);
      const status = Number(intent.call("getIntExtra", "status", -1));
      collect("bat", "charging", status === 2 || status === 5 ? "Yes" : "No", rows);
      const plugged = Number(intent.call("getIntExtra", "plugged", 0));
      collect("bat", "power source", plugged === 1 ? "AC" : plugged === 2 ? "USB" : plugged === 4 ? "Wireless" : "Battery", rows);
      const health = Number(intent.call("getIntExtra", "health", -1));
      collect("bat", "battery health", health === 2 ? "Good" : health === 3 ? "Overheat" : health === 4 ? "Dead" : health === 5 ? "Voltage" : health === 6 ? "Failure" : health === 7 ? "Cold" : "Unknown", rows);
      const temp = Number(intent.call("getIntExtra", "temperature", -1));
      if (temp > 0) collect("bat", "battery temp", `${(temp / 10).toFixed(1)}`, rows);
    } catch {
    }
  }
  if (groupOn(SET_DEVICE)) {
    try {
      const Build = xg.jvm.cls("android.os.Build");
      collect("dev", "model", String(Build.getStaticField("MODEL")), rows);
      collect("dev", "manufacturer", String(Build.getStaticField("MANUFACTURER")), rows);
      collect("dev", "board", String(Build.getStaticField("BOARD")), rows);
      collect("dev", "hardware", String(Build.getStaticField("HARDWARE")), rows);
      collect("dev", "build fingerprint", String(Build.getStaticField("FINGERPRINT")), rows);
    } catch {
    }
    try {
      collect("dev", "ABI", String(xg.jvm.cls("java.lang.System").callStatic("getProperty", "os.arch")), rows);
    } catch {
    }
    try {
      const security = xg.jvm.cls("android.os.Build$VERSION").getStaticField("SECURITY_PATCH");
      collect("dev", "security patch", String(security), rows);
    } catch {
    }
    if (context) {
      try {
        const dm = context.call("getResources").call("getDisplayMetrics");
        collect("dev", "screen resolution", `${Number(dm.getField("widthPixels"))}x${Number(dm.getField("heightPixels"))}`, rows);
        collect("dev", "density DPI", String(Number(dm.getField("densityDpi"))), rows);
      } catch {
      }
      try {
        const display = context.call("getSystemService", "window").call("getDefaultDisplay");
        collect("dev", "refresh rate", `${Number(display.call("getRefreshRate")).toFixed(0)}`, rows);
      } catch {
      }
      try {
        const am = context.call("getSystemService", "activity");
        collect("dev", "OpenGL ES", String(am.call("getDeviceConfigurationInfo").call("getGlEsVersion")), rows);
      } catch {
      }
    }
  }
  if (groupOn(SET_ACCOUNT)) {
    try {
      const me = account.getMe();
      if (me !== null) {
        const user = me;
        collect("acc", "userID", String(account.userId), rows);
        collect("acc", "username", user.username ?? null, rows);
        collect("acc", "name", [user.first_name, user.last_name].filter(Boolean).join(" "), rows);
        collect("acc", "premium", account.isPremium() ? "Yes" : "No", rows);
      }
    } catch {
    }
  }
  return rows;
}
function formatCard(rows) {
  const parts = [xg.utils.md("**exteraFetch**")];
  for (const row of rows) parts.push(`${row.label}: ${row.value}`);
  return xg.utils.joinTextWithEntities(parts, "\n");
}
function readThreadCount() {
  try {
    const pid = String(xg.jvm.cls("android.os.Process").callStatic("myPid"));
    const reader = new (xg.jvm.cls("java.io.BufferedReader"))(new (xg.jvm.cls("java.io.FileReader"))(`/proc/${pid}/status`));
    for (let i = 0; i < 400; i++) {
      const line = reader.call("readLine");
      if (line === null) break;
      if (line.startsWith("Threads:")) {
        reader.call("close");
        return line.split(/\s+/)[1];
      }
    }
    reader.call("close");
  } catch {
  }
  return null;
}
xg.interceptSendMessage({}, (ctx) => {
  const text = ctx.message.text.text.trim().toLowerCase();
  if (text !== CMD && !text.startsWith(CMD + " ")) return "send";
  void (async () => {
    try {
      const rows = collectInfo(ctx.account);
      const threads = readThreadCount();
      if (threads !== null) rows.push({ key: "cpu", label: "threads", value: threads });
      const card = formatCard(rows);
      const replyTo = ctx.message.reply?.messageId;
      await ctx.account.sendMessage(ctx.message.peer, card, {
        replyToMessageId: replyTo,
        topicId: ctx.message.topicId ?? void 0
      });
    } catch (error) {
      void xg.ui.bulletin({ text: `extera-fetch: ${String(error)}`, icon: xg.icons.animation("error") }).catch(() => {
      });
    }
  })();
  return "drop";
});
var page = xg.ui.settingsPage({
  title: "exteraFetch",
  items: () => {
    const toggle = (id, label, key) => xg.ui.check({
      id,
      text: label,
      checked: groupOn(key),
      onChange: (checked) => {
        localStorage.setItem(key, checked ? "1" : "0");
      }
    });
    const items = [
      xg.ui.header(t("help")),
      toggle("g-app", t("groupApp"), SET_APP),
      toggle("g-mem", t("groupMemory"), SET_MEMORY),
      toggle("g-cpu", t("groupCpu"), SET_CPU),
      toggle("g-sys", t("groupSystem"), SET_SYSTEM),
      toggle("g-net", t("groupNetwork"), SET_NETWORK),
      toggle("g-sto", t("groupStorage"), SET_STORAGE),
      toggle("g-bat", t("groupBattery"), SET_BATTERY),
      toggle("g-dev", t("groupDevice"), SET_DEVICE),
      toggle("g-acc", t("groupAccount"), SET_ACCOUNT)
    ];
    return items;
  }
});
void xg.registerSettings(page);
