// ==XgPlugin==
// @name         Round Enhancer
// @id           xgram.round-enhancer
// @author       @R1AACO (original), Xgram port
// @version      1.0.0
// @description  Round video camera power: EIS/OIS stabilization, direct physical lens selection (ultrawide, telephoto, manual ID) and a live lens switcher bar while recording
// @description:fa قدرت دوربین ویدیو گرد: لرزش‌گیر EIS/OIS، انتخاب مستقیم لنز فیزیکی (اولتراواید، تله‌فوتو، شناسهٔ دستی) و سوییچر زندهٔ لنز حین ضبط
// @icon         xg://eye
// @grant        unsafe.jvm
// @grant        unsafe.xposed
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

// src/round-enhancer/index.ts
var STRINGS = {
  title: { en: "Round Enhancer", ru: "Round Enhancer", fa: "بهبوددهندهٔ ویدیو پیام گرد" },
  switcher: { en: "Live lens switcher", ru: "Переключатель линз", fa: "سوییچر زندهٔ لنز" },
  switcherSub: { en: "Lens pills at the top during a round video: switch physical cameras while recording", ru: "Пилюли линз сверху при записи круглого видео: переключение физических камер прямо во время записи", fa: "دکمه‌های لنز در بالای ضبط ویدیو گرد: تعویض دوربین فیزیکی حین ضبط" },
  liveIds: { en: "Live switcher cameras", ru: "Камеры переключателя", fa: "دوربین‌های سوییچر" },
  liveIdsHint: { en: 'Comma-separated "ID:label" pairs, max 5. Example: 4:0.68x, 2:1x, 3:3.76x', ru: "Пары «ID:метка» через запятую, максимум 5. Пример: 4:0.68x, 2:1x, 3:3.76x", fa: "جفت‌های «شناسه:برچسب» با کاما، حداکثر ۵. مثال: 4:0.68x, 2:1x, 3:3.76x" },
  lensMode: { en: "Default rear lens", ru: "Основная задняя линза", fa: "لنز پیش‌فرض پشت" },
  customZoom: { en: "Custom zoom ratio", ru: "Своё отношение зума", fa: "نسبت زوم دلخواه" },
  customZoomHint: { en: "Used only by the custom zoom mode", ru: "Используется только режимом своего зума", fa: "فقط در حالت زوم دلخواه استفاده می‌شود" },
  manualIds: { en: "Manual camera IDs (reference)", ru: "ID камер вручную (справка)", fa: "شناسه دوربین‌ها (مرجع)" },
  manualId: { en: "Active manual camera ID", ru: "Активный ID камеры", fa: "شناسه فعال دوربین" },
  manualIdHint: { en: "One ID only, for the manual lens mode", ru: "Только один ID, для ручного режима", fa: "فقط یک شناسه، برای حالت دستی" },
  convertCrop: { en: "Convert crop to zoom ratio on ID 0", ru: "Превращать кроп в zoom ratio на ID 0", fa: "تبدیل برش به نسبت زوم روی شناسهٔ ۰" },
  convertCropSub: { en: "Forces CONTROL_ZOOM_RATIO instead of digital crop on the logical camera", ru: "Использует CONTROL_ZOOM_RATIO вместо цифрового кропа на логической камере", fa: "به‌جای برش دیجیتال روی دوربین منطقی از CONTROL_ZOOM_RATIO استفاده می‌کند" },
  rearOnly: { en: "Rear camera only", ru: "Только задняя камера", fa: "فقط دوربین پشت" },
  rearOnlySub: { en: "Keeps the front camera untouched", ru: "Не трогает фронтальную камеру", fa: "دوربین جلو دست نمی‌خورد" },
  ois: { en: "OIS — optical stabilization", ru: "OIS — оптическая стабилизация", fa: "OIS — لرزش‌گیر نوری" },
  oisSub: { en: "Applied when the lens supports it", ru: "Применяется, если линза это поддерживает", fa: "در صورت پشتیبانی لنز اعمال می‌شود" },
  eis: { en: "EIS — electronic stabilization", ru: "EIS — электронная стабилизация", fa: "EIS — لرزش‌گیر الکترونیکی" },
  eisMode: { en: "EIS stabilization mode", ru: "Режим EIS", fa: "حالت EIS" },
  hevc: { en: "HEVC (H.265) for round videos", ru: "HEVC (H.265) для круглых видео", fa: "HEVC (H.265) برای ویدیوهای گرد" },
  hevcWarn: { en: "Warning: HEVC may not work reliably on some devices!", ru: "Внимание: HEVC может нестабильно работать на некоторых устройствах!", fa: "هشدار: HEVC ممکن است روی بعضی دستگاه‌ها درست کار نکند!" },
  nativeQuality: { en: "Resolution and bitrate for round videos are already built in: Settings → Xgram → Round video", ru: "Разрешение и битрейт круглых видео уже встроены: Настройки → Xgram → Round video", fa: "رزولوشن و بیت‌ریت ویدیو گرد از قبل داخلی است: تنظیمات → Xgram → ویدیو گرد" },
  device: { en: "Device", ru: "Устройство", fa: "دستگاه" },
  cameras: { en: "Cameras", ru: "Камеры", fa: "دوربین‌ها" },
  probeFail: { en: "Probe unavailable", ru: "Недоступно", fa: "در دسترس نیست" },
  applied: { en: "Lens set: {n}", ru: "Линза установлена: {n}", fa: "لنز تنظیم شد: {n}" }
};
var t = makeT(STRINGS);
var cfg = normalize(loadJson("xg-round-enhancer", {}));
function normalize(raw) {
  return {
    lensMode: clampInt(raw.lensMode, 0, 7, 0),
    manualIds: typeof raw.manualIds === "string" ? raw.manualIds : "",
    manualActiveId: typeof raw.manualActiveId === "string" ? raw.manualActiveId : "",
    liveIds: typeof raw.liveIds === "string" && raw.liveIds.trim() !== "" ? raw.liveIds : "4:0.68x, 2:1x, 3:3.76x",
    liveSwitcher: raw.liveSwitcher !== false,
    convertCrop: raw.convertCrop !== false,
    rearOnly: raw.rearOnly !== false,
    ois: raw.ois !== false,
    eis: raw.eis !== false,
    eisMode: clampInt(raw.eisMode, 0, 2, 0),
    hevc: raw.hevc === true,
    customZoom: clampFloat(raw.customZoom, 0.1, 100, 3.76)
  };
}
function clampInt(v, lo, hi, dflt) {
  const n = Math.round(Number(v));
  if (Number.isNaN(n)) return dflt;
  return Math.min(hi, Math.max(lo, n));
}
function clampFloat(v, lo, hi, dflt) {
  const n = Number(v);
  if (Number.isNaN(n)) return dflt;
  return Math.min(hi, Math.max(lo, n));
}
function saveCfg() {
  saveJson("xg-round-enhancer", cfg);
}
var CameraManagerCls = xg.jvm.cls("android.hardware.camera2.CameraManager");
var CameraCharacteristics = xg.jvm.cls("android.hardware.camera2.CameraCharacteristics");
var CaptureRequest = xg.jvm.cls("android.hardware.camera2.CaptureRequest");
var CaptureRequestBuilder = xg.jvm.cls("android.hardware.camera2.CaptureRequest$Builder");
var InstantCameraView2 = xg.jvm.cls("org.telegram.ui.Components.InstantCameraView2");
var SharedConfig = xg.jvm.cls("org.telegram.messenger.SharedConfig");
var ApplicationLoader = xg.jvm.cls("org.telegram.messenger.ApplicationLoader");
var AndroidUtilities = xg.jvm.cls("org.telegram.messenger.AndroidUtilities");
var BuildCls = xg.jvm.cls("android.os.Build");
var MediaFormatCls = xg.jvm.cls("android.media.MediaFormat");
var MediaCodecCls = xg.jvm.cls("android.media.MediaCodec");
var ReflectArray = xg.jvm.cls("java.lang.reflect.Array");
var IntegerCls = xg.jvm.cls("java.lang.Integer");
var FloatCls = xg.jvm.cls("java.lang.Float");
var LinearLayoutCls = xg.jvm.cls("android.widget.LinearLayout");
var TextViewCls = xg.jvm.cls("android.widget.TextView");
var FrameLayoutLpCls = xg.jvm.cls("android.widget.FrameLayout$LayoutParams");
var LinearLayoutLpCls = xg.jvm.cls("android.widget.LinearLayout$LayoutParams");
var GravityCls = xg.jvm.cls("android.view.Gravity");
var GradientDrawableCls = xg.jvm.cls("android.graphics.drawable.GradientDrawable");
var OnClickListenerCls = xg.jvm.cls("android.view.View$OnClickListener");
var MIME_AVC = "video/avc";
var MIME_HEVC = "video/hevc";
var minZoom = 0.68;
var maxZoom = 10;
var activeCameraId = null;
var activeIsBack = true;
var activeOisModes = null;
var activeEisModes = null;
var activeArrayRect = null;
var activeFpsRanges = null;
var convertedZoomRatio = null;
var livePhysicalId = null;
var forceBackAt = 0;
var roundTriggerAt = 0;
var inProbe = false;
var currentView = null;
var barButtons = [];
function jstr(v) {
  return v === null || v === void 0 ? "" : String(v);
}
function boxInt(v) {
  return IntegerCls.callStatic("valueOf", v);
}
function boxFloat(v) {
  return FloatCls.callStatic("valueOf", v);
}
function arrLen(a) {
  return Number(ReflectArray.callStatic("getLength", a));
}
function arrGet(a, i) {
  return ReflectArray.callStatic("get", a, i);
}
function arrGetInt(a, i) {
  return Number(ReflectArray.callStatic("getInt", a, i));
}
function intArrHas(a, target) {
  if (a === null) return false;
  try {
    const n = arrLen(a);
    for (let i = 0; i < n; i++) {
      if (arrGetInt(a, i) === target) return true;
    }
  } catch {
  }
  return false;
}
function runOnUi(fn) {
  try {
    AndroidUtilities.callStatic("runOnUIThread", xg.jvm.runnable(fn));
  } catch {
    try {
      fn();
    } catch {
    }
  }
}
function lensMode() {
  return cfg.lensMode;
}
function featureActive() {
  return lensMode() !== 0 || cfg.liveSwitcher;
}
function targetPhysicalId() {
  if (livePhysicalId !== null) return livePhysicalId;
  const m = lensMode();
  if (m === 1) return "4";
  if (m === 2) return "3";
  if (m === 7) return "2";
  if (m === 3) {
    for (const val of [cfg.manualActiveId, cfg.manualIds]) {
      const first = jstr(val).split(",")[0].trim();
      if (first !== "") return first;
    }
  }
  return null;
}
function zoomOverrideActive() {
  const target = targetPhysicalId();
  if (target !== null) return false;
  const m = lensMode();
  if (m === 4 || m === 5 || m === 6) {
    if (cfg.rearOnly && !activeIsBack) return false;
    return true;
  }
  return false;
}
function targetZoom() {
  const m = lensMode();
  let target = null;
  if (m === 4) target = 0.68;
  else if (m === 5) target = 3.76;
  else if (m === 6) target = cfg.customZoom;
  if (target === null) return null;
  const lo = minZoom > 0 ? minZoom : 0.1;
  const hi = maxZoom >= lo ? maxZoom : 100;
  return Math.min(hi, Math.max(lo, target));
}
function updateCharsCache(cameraId, chars) {
  if (chars === null || chars === void 0) return;
  try {
    if (cameraId !== null) activeCameraId = String(cameraId);
    try {
      const facing = chars.call("get", CameraCharacteristics.getStaticField("LENS_FACING"));
      if (facing !== null && facing !== void 0) activeIsBack = Number(facing) === 1;
    } catch {
    }
    try {
      const zr = chars.call("get", CameraCharacteristics.getStaticField("CONTROL_ZOOM_RATIO_RANGE"));
      if (zr !== null && zr !== void 0) {
        minZoom = Number(zr.call("getLower"));
        maxZoom = Number(zr.call("getUpper"));
      }
    } catch {
    }
    try {
      activeOisModes = chars.call("get", CameraCharacteristics.getStaticField("LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION")) ?? null;
    } catch {
      activeOisModes = null;
    }
    try {
      activeEisModes = chars.call("get", CameraCharacteristics.getStaticField("CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES")) ?? null;
    } catch {
      activeEisModes = null;
    }
    try {
      activeArrayRect = chars.call("get", CameraCharacteristics.getStaticField("SENSOR_INFO_ACTIVE_ARRAY_SIZE")) ?? null;
    } catch {
      activeArrayRect = null;
    }
    try {
      activeFpsRanges = chars.call("get", CameraCharacteristics.getStaticField("CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES")) ?? null;
    } catch {
      activeFpsRanges = null;
    }
  } catch {
  }
}
function probeCameras() {
  inProbe = true;
  try {
    const ctx = ApplicationLoader.getStaticField("applicationContext");
    if (ctx === null) return t("probeFail");
    const mgr = ctx.call("getSystemService", "camera");
    if (mgr === null || mgr === void 0) return t("probeFail");
    const ids = mgr.call("getCameraIdList");
    const parts = [];
    const n = arrLen(ids);
    for (let i = 0; i < n; i++) {
      const id = String(arrGet(ids, i));
      try {
        const chars = mgr.call("getCameraCharacteristics", id);
        const facing = Number(chars.call("get", CameraCharacteristics.getStaticField("LENS_FACING")));
        const fStr = facing === 1 ? "BACK" : facing === 0 ? "FRONT" : "EXT";
        let desc = `ID ${id} (${fStr}`;
        try {
          const fls = chars.call("get", CameraCharacteristics.getStaticField("LENS_INFO_AVAILABLE_FOCAL_LENGTHS"));
          const fl = Number(arrGet(fls, 0));
          if (!Number.isNaN(fl)) desc += `, ${fl.toFixed(2)}mm`;
        } catch {
        }
        try {
          const zr = chars.call("get", CameraCharacteristics.getStaticField("CONTROL_ZOOM_RATIO_RANGE"));
          const lo = Number(zr.call("getLower"));
          const hi = Number(zr.call("getUpper"));
          if (!Number.isNaN(lo)) desc += `, ${lo.toFixed(2)}-${hi.toFixed(1)}x`;
        } catch {
        }
        try {
          const pids = chars.call("getPhysicalCameraIds");
          const arr = pids.call("toArray");
          const pn = arrLen(arr);
          if (pn > 0) {
            const list = [];
            for (let j = 0; j < pn; j++) list.push(String(arrGet(arr, j)));
            desc += `, phys:[${list.join(",")}]`;
          }
        } catch {
        }
        parts.push(`${desc})`);
      } catch {
        parts.push(`ID ${id}`);
      }
    }
    return parts.length > 0 ? parts.join(" | ") : t("probeFail");
  } catch {
    return t("probeFail");
  } finally {
    inProbe = false;
  }
}
function pickOis() {
  if (activeOisModes === null) return null;
  const wantOn = cfg.ois;
  if (wantOn && intArrHas(activeOisModes, 1)) return 1;
  if (!wantOn && intArrHas(activeOisModes, 0)) return 0;
  if (intArrHas(activeOisModes, 1)) return 1;
  if (intArrHas(activeOisModes, 0)) return 0;
  return null;
}
function pickEis() {
  const idx = cfg.eisMode;
  if ((idx === 0 || idx === 2) && intArrHas(activeEisModes, 2)) return 2;
  if (intArrHas(activeEisModes, 1)) return 1;
  return null;
}
function clampFpsRange(range) {
  if (range === null || range === void 0 || activeFpsRanges === null) return null;
  try {
    const upper = Number(range.call("getUpper"));
    let maxUpper = 0;
    let best = null;
    const n = arrLen(activeFpsRanges);
    for (let i = 0; i < n; i++) {
      const r = arrGet(activeFpsRanges, i);
      const ru = Number(r.call("getUpper"));
      const rl = Number(r.call("getLower"));
      if (ru > maxUpper || ru === maxUpper && best !== null && rl > Number(best.call("getLower"))) {
        maxUpper = ru;
        best = r;
      }
    }
    if (maxUpper > 0 && upper > maxUpper && best !== null) return best;
  } catch {
  }
  return null;
}
try {
  xg.xposed.hookAllOverloads(SharedConfig, "getDevicePerformanceClass", {
    before(ctx) {
      try {
        if (featureActive()) ctx.setReturnValue(2);
      } catch {
      }
    }
  });
} catch (error) {
  console.warn("round-enhancer: perf class hook unavailable", error);
}
try {
  xg.xposed.hookAllOverloads(CameraManagerCls, "getCameraCharacteristics", {
    before(ctx) {
      if (inProbe) return;
      try {
        const id = jstr(ctx.args[0]);
        if (id === "") return;
        const target = targetPhysicalId();
        if (target === null || target === id) return;
        if (id === "0" || !cfg.rearOnly) ctx.args[0] = target;
      } catch {
      }
    }
  });
} catch (error) {
  console.warn("round-enhancer: characteristics hook unavailable", error);
}
try {
  xg.xposed.hookAllOverloads(CameraManagerCls, "openCamera", {
    before(ctx) {
      try {
        const req = jstr(ctx.args[0]);
        if (req === "") return;
        const mgr = ctx.thisObject;
        if (mgr === null) return;
        updateCharsCache(req, mgr.call("getCameraCharacteristics", req));
        let actual = req;
        if (forceBackAt > 0 && Date.now() - forceBackAt <= 3e3 && req === "1") {
          ctx.args[0] = "0";
          actual = "0";
          forceBackAt = 0;
        }
        const target = targetPhysicalId();
        if (target !== null && target !== actual) {
          if (!cfg.rearOnly || activeIsBack) {
            try {
              const mChars = mgr.call("getCameraCharacteristics", target);
              ctx.args[0] = target;
              actual = target;
              updateCharsCache(actual, mChars);
            } catch {
            }
          }
        }
        runOnUi(() => updateBarHighlight());
      } catch {
      }
    }
  });
} catch (error) {
  console.warn("round-enhancer: openCamera hook unavailable", error);
}
function applyBuilderSet(ctx) {
  try {
    const key = ctx.args[0];
    if (key === null || key === void 0) return;
    const name = jstr(key.call("getName"));
    if (name === "") return;
    if (name.includes("scaler.cropRegion")) {
      if (zoomOverrideActive()) {
        if (activeArrayRect !== null) ctx.args[1] = activeArrayRect;
        else ctx.setReturnValue(null);
        return;
      }
      if (activeCameraId === "0" && cfg.convertCrop && ctx.args[1] !== null && ctx.args[1] !== void 0 && activeArrayRect !== null) {
        try {
          const aw = Number(activeArrayRect.call("width"));
          const cw = Number(ctx.args[1].call("width"));
          if (cw > 0 && aw > 0) {
            const ratio = aw / cw;
            const lo = Math.max(0.1, minZoom || 1);
            const hi = Math.max(lo, maxZoom || 10);
            convertedZoomRatio = Math.min(hi, Math.max(lo, ratio));
            ctx.args[1] = activeArrayRect;
          }
        } catch {
        }
      }
    } else if (name.includes("control.zoomRatio")) {
      if (zoomOverrideActive()) {
        const tz = targetZoom();
        if (tz !== null) ctx.args[1] = boxFloat(tz);
      } else if (ctx.args[1] !== null && ctx.args[1] !== void 0) {
        const v = Number(ctx.args[1]);
        if (!Number.isNaN(v)) {
          const lo = Math.max(0.1, minZoom || 1);
          const hi = Math.max(lo, maxZoom || 10);
          ctx.args[1] = boxFloat(Math.min(hi, Math.max(lo, v)));
          convertedZoomRatio = null;
        }
      }
    } else if (name.includes("control.aeTargetFpsRange")) {
      const clamped = clampFpsRange(ctx.args[1]);
      if (clamped !== null) ctx.args[1] = clamped;
    } else if (name.includes("lens.opticalStabilizationMode")) {
      const mode = pickOis();
      if (mode !== null) ctx.args[1] = boxInt(mode);
    } else if (name.includes("control.videoStabilizationMode")) {
      if (cfg.eis) {
        const mode = pickEis();
        if (mode !== null) ctx.args[1] = boxInt(mode);
      }
    }
  } catch {
  }
}
try {
  const setDesc = "set(Landroid/hardware/camera2/CaptureRequest$Key;Ljava/lang/Object;)V";
  try {
    const SetMethod = CaptureRequestBuilder.getDeclaredMethod(setDesc);
    xg.xposed.hookMethod(SetMethod, {
      before(ctx) {
        applyBuilderSet(ctx);
      }
    });
  } catch {
    xg.xposed.hookAllOverloads(CaptureRequestBuilder, "set", {
      before(ctx) {
        if (ctx.args.length === 2) applyBuilderSet(ctx);
      }
    });
  }
} catch (error) {
  console.warn("round-enhancer: builder set hook unavailable", error);
}
try {
  xg.xposed.hookAllOverloads(CaptureRequestBuilder, "build", {
    before(ctx) {
      const builder = ctx.thisObject;
      if (builder === null) return;
      try {
        const zoomKey = CaptureRequest.getStaticField("CONTROL_ZOOM_RATIO");
        if (zoomOverrideActive()) {
          const tz = targetZoom();
          if (tz !== null && zoomKey !== null) builder.call("set", zoomKey, boxFloat(tz));
        } else if (activeCameraId === "0" && convertedZoomRatio !== null && zoomKey !== null) {
          builder.call("set", zoomKey, boxFloat(convertedZoomRatio));
        }
        const ois = pickOis();
        if (ois !== null) {
          builder.call("set", CaptureRequest.getStaticField("LENS_OPTICAL_STABILIZATION_MODE"), boxInt(ois));
        }
        if (cfg.eis) {
          const eis = pickEis();
          if (eis !== null) {
            builder.call("set", CaptureRequest.getStaticField("CONTROL_VIDEO_STABILIZATION_MODE"), boxInt(eis));
          }
        }
      } catch {
      }
    }
  });
} catch (error) {
  console.warn("round-enhancer: builder build hook unavailable", error);
}
function parseLiveIds() {
  const defaults = { "0": "Auto", "2": "1x", "3": "3.76x", "4": "0.68x", "5": "Aux" };
  const items = [];
  for (const part of cfg.liveIds.split(",")) {
    const p = part.trim();
    if (p === "") continue;
    let id = p;
    let label = "";
    if (p.includes(":")) {
      const idx = p.indexOf(":");
      id = p.slice(0, idx).trim();
      label = p.slice(idx + 1).trim();
    }
    if (id !== "") items.push({ id, label: label !== "" ? label : defaults[id] ?? `ID ${id}` });
  }
  if (items.length === 0) items.push({ id: "4", label: "0.68x" }, { id: "2", label: "1x" }, { id: "3", label: "3.76x" });
  return items.slice(0, 5);
}
var LensClick = xg.jvm.defineClass({
  interfaces: [OnClickListenerCls],
  fields: { target: "int" },
  methods: {
    onClick: {
      params: ["android.view.View"],
      returns: "void",
      body(self) {
        onLensTap(Number(self.getField("target")));
      }
    }
  }
});
function onLensTap(slot) {
  const items = parseLiveIds();
  const item = items[slot];
  if (item === void 0) return;
  livePhysicalId = item.id === "0" ? null : item.id;
  forceBackAt = livePhysicalId === null ? 0 : Date.now();
  if (currentView !== null) {
    try {
      currentView.call("switchCamera");
    } catch {
    }
  }
  runOnUi(() => updateBarHighlight());
  try {
    void xg.ui.bulletin({ text: t("applied").replace("{n}", item.label), icon: xg.icons.common("check") }).catch(() => {
    });
  } catch {
  }
}
function densityOf(context) {
  try {
    const metrics = context.call("getResources").call("getDisplayMetrics");
    return Number(metrics.getField("density")) || 3;
  } catch {
    return 3;
  }
}
function updateBarHighlight() {
  if (barButtons.length === 0) return;
  try {
    const activeId = targetPhysicalId() ?? activeCameraId;
    for (const { btn, id } of barButtons) {
      try {
        const bg = new GradientDrawableCls();
        bg.call("setCornerRadius", 22);
        bg.call("setColor", activeId !== null && String(activeId) === id ? 4281569516 | 0 : 3423670545 | 0);
        btn.call("setBackground", bg);
      } catch {
      }
    }
  } catch {
  }
}
function buildBar(view) {
  try {
    const tag = "rvce_live_lens_bar";
    const existing = view.call("findViewWithTag", tag);
    if (existing !== null && existing !== void 0) {
      existing.call("setVisibility", 0);
      existing.call("bringToFront");
      updateBarHighlight();
      return;
    }
    const context = view.call("getContext");
    const density = densityOf(context);
    const dp = (v) => Math.round(v * density);
    const bar = new LinearLayoutCls(context);
    bar.call("setTag", tag);
    bar.call("setOrientation", 0);
    bar.call("setGravity", GravityCls.getStaticField("CENTER"));
    try {
      bar.call("setElevation", 32 * density);
    } catch {
    }
    const items = parseLiveIds();
    barButtons = [];
    items.forEach((item, index) => {
      const btn = new TextViewCls(context);
      btn.call("setText", item.label);
      btn.call("setTextColor", -1);
      btn.call("setTextSize", 1, 13);
      btn.call("setPadding", dp(14), dp(8), dp(14), dp(8));
      btn.call("setClickable", true);
      const bg = new GradientDrawableCls();
      bg.call("setCornerRadius", 22 * density);
      bg.call("setColor", 3423670545 | 0);
      btn.call("setBackground", bg);
      const lp = new LinearLayoutLpCls(-2, -2);
      lp.call("setMargins", dp(5), 0, dp(5), 0);
      btn.call("setLayoutParams", lp);
      const listener = new LensClick();
      listener.setField("target", index);
      btn.call("setOnClickListener", listener);
      bar.call("addView", btn);
      barButtons.push({ btn, id: item.id });
    });
    const lpBar = new FrameLayoutLpCls(-2, -2);
    lpBar.setField("gravity", Number(GravityCls.getStaticField("TOP")) | Number(GravityCls.getStaticField("CENTER_HORIZONTAL")));
    lpBar.setField("topMargin", dp(84));
    view.call("addView", bar, lpBar);
    bar.call("bringToFront");
    updateBarHighlight();
  } catch (error) {
    console.warn("round-enhancer: lens bar build failed", error);
  }
}
try {
  xg.xposed.hookAllConstructors(InstantCameraView2, {
    after(ctx) {
      const view = ctx.thisObject;
      if (view === null) return;
      if (currentView !== view) {
        currentView = null;
        barButtons = [];
      }
      currentView = view;
      if (!cfg.liveSwitcher) return;
      runOnUi(() => buildBar(view));
    }
  });
} catch (error) {
  console.warn("round-enhancer: camera view hook unavailable", error);
}
xg.onUnload(() => {
  currentView = null;
  barButtons = [];
});
try {
  const CreateVideoFormat = MediaFormatCls.getDeclaredMethod("createVideoFormat(Ljava/lang/String;II)Landroid/media/MediaFormat;");
  xg.xposed.hookMethod(CreateVideoFormat, {
    before(ctx) {
      try {
        const w = Number(ctx.args[1]);
        const h = Number(ctx.args[2]);
        if (w > 0 && w === h) roundTriggerAt = Date.now();
        if (cfg.hevc && jstr(ctx.args[0]) === MIME_AVC && w > 0 && w === h) {
          ctx.args[0] = MIME_HEVC;
        }
      } catch {
      }
    }
  });
} catch (error) {
  console.warn("round-enhancer: createVideoFormat hook unavailable", error);
}
try {
  const CreateEncoder = MediaCodecCls.getDeclaredMethod("createEncoderByType(Ljava/lang/String;)Landroid/media/MediaCodec;");
  xg.xposed.hookMethod(CreateEncoder, {
    before(ctx) {
      if (!cfg.hevc) return;
      try {
        if (jstr(ctx.args[0]) !== MIME_AVC) return;
        if (Date.now() - roundTriggerAt < 300) ctx.args[0] = MIME_HEVC;
      } catch {
      }
    }
  });
} catch (error) {
  console.warn("round-enhancer: createEncoderByType hook unavailable", error);
}
try {
  xg.xposed.hookAllOverloads(MediaCodecCls, "configure", {
    before(ctx) {
      if (!cfg.hevc) return;
      try {
        const fmt = ctx.args[0];
        if (fmt === null || fmt === void 0) return;
        const fresh = Date.now() - roundTriggerAt < 300;
        let active = fresh;
        if (!active) {
          try {
            const w = Number(fmt.call("getInteger", "width"));
            const h = Number(fmt.call("getInteger", "height"));
            if (w > 0 && w === h) {
              roundTriggerAt = Date.now();
              active = true;
            }
          } catch {
          }
        }
        if (!active) return;
        if (jstr(fmt.call("getString", "mime")) === MIME_AVC) {
          fmt.call("setString", "mime", MIME_HEVC);
        }
      } catch {
      }
    }
  });
} catch (error) {
  console.warn("round-enhancer: configure hook unavailable", error);
}
var LENS_MODES = [
  "Default (logical ID 0 / Auto)",
  "Ultrawide direct (physical ID 4)",
  "Telephoto direct (physical ID 3)",
  "Manual camera ID",
  "Ultrawide (0.68x zoom ratio)",
  "Telephoto (3.76x zoom ratio)",
  "Custom zoom ratio",
  "Main direct (physical ID 2)"
];
var EIS_MODES = [
  { en: "Auto (preview + video if supported)", ru: "Авто (превью + видео, если поддерживается)", fa: "خودکار (پیش‌نمایش + ویدیو در صورت پشتیبانی)" },
  { en: "Video stabilization ON", ru: "Стабилизация видео вкл.", fa: "لرزش‌گیر ویدیو روشن" },
  { en: "Preview stabilization (Android 13+)", ru: "Стабилизация превью (Android 13+)", fa: "لرزش‌گیر پیش‌نمایش (اندروید ۱۳+)" }
];
function eisModeLabel(i) {
  const m = EIS_MODES[i];
  const lang = (() => {
    try {
      const s = xg.info().language.toLowerCase();
      if (s.startsWith("fa")) return "fa";
      if (s.startsWith("ru")) return "ru";
    } catch {
    }
    return "en";
  })();
  return m[lang] ?? m.en;
}
function deviceName() {
  try {
    const model = jstr(BuildCls.getStaticField("MODEL"));
    const device = jstr(BuildCls.getStaticField("DEVICE"));
    if (model !== "") return device !== "" ? `${model} (${device})` : model;
  } catch {
  }
  return "—";
}
function promptNumber(title, hint, value, apply) {
  void (async () => {
    const answer = await xg.ui.prompt({ title, hint, value });
    if (answer === null) return;
    apply(answer);
    saveCfg();
    page.invalidate();
  })();
}
var page = xg.ui.settingsPage({
  title: t("title"),
  items: () => {
    const m = lensMode();
    const items = [
      xg.ui.separator(`${t("device")}: ${deviceName()}`),
      xg.ui.separator(`${t("cameras")}: ${probeCameras()}`),
      xg.ui.check({
        text: t("switcher"),
        subtitle: t("switcherSub"),
        icon: xg.icons.common("eye"),
        checked: cfg.liveSwitcher,
        onChange: () => {
          cfg.liveSwitcher = !cfg.liveSwitcher;
          saveCfg();
          page.invalidate();
        }
      }),
      xg.ui.button({
        text: t("liveIds"),
        subtitle: cfg.liveIds,
        icon: xg.icons.common("group"),
        onClick: () => promptNumber(t("liveIds"), t("liveIdsHint"), cfg.liveIds, (v) => {
          cfg.liveIds = v.trim() === "" ? "4:0.68x, 2:1x, 3:3.76x" : v;
        })
      }),
      xg.ui.select({
        text: t("lensMode"),
        items: LENS_MODES,
        selected: m,
        icon: xg.icons.common("settings"),
        onChange: (index) => {
          cfg.lensMode = index;
          livePhysicalId = null;
          forceBackAt = 0;
          saveCfg();
          page.invalidate();
        }
      })
    ];
    if (m === 6) {
      items.push(
        xg.ui.button({
          text: t("customZoom"),
          subtitle: String(cfg.customZoom),
          icon: xg.icons.common("refresh"),
          onClick: () => promptNumber(t("customZoom"), t("customZoomHint"), String(cfg.customZoom), (v) => {
            cfg.customZoom = clampFloat(v.replace(",", "."), 0.1, 100, 3.76);
          })
        })
      );
    } else if (m === 3) {
      items.push(
        xg.ui.button({
          text: t("manualIds"),
          subtitle: cfg.manualIds === "" ? "0, 1, 2, 3, 4, 5" : cfg.manualIds,
          icon: xg.icons.common("info"),
          onClick: () => promptNumber(t("manualIds"), t("liveIdsHint"), cfg.manualIds, (v) => {
            cfg.manualIds = v;
          })
        }),
        xg.ui.button({
          text: t("manualId"),
          subtitle: cfg.manualActiveId === "" ? "2" : cfg.manualActiveId,
          icon: xg.icons.common("pin"),
          onClick: () => promptNumber(t("manualId"), t("manualIdHint"), cfg.manualActiveId, (v) => {
            cfg.manualActiveId = v.trim().split(",")[0].trim();
          })
        })
      );
    }
    items.push(
      xg.ui.check({
        text: t("convertCrop"),
        subtitle: t("convertCropSub"),
        icon: xg.icons.common("refresh"),
        checked: cfg.convertCrop,
        onChange: () => {
          cfg.convertCrop = !cfg.convertCrop;
          saveCfg();
          page.invalidate();
        }
      }),
      xg.ui.check({
        text: t("rearOnly"),
        subtitle: t("rearOnlySub"),
        icon: xg.icons.common("eyeOff"),
        checked: cfg.rearOnly,
        onChange: () => {
          cfg.rearOnly = !cfg.rearOnly;
          saveCfg();
          page.invalidate();
        }
      }),
      xg.ui.check({
        text: t("ois"),
        subtitle: t("oisSub"),
        icon: xg.icons.common("check"),
        checked: cfg.ois,
        onChange: () => {
          cfg.ois = !cfg.ois;
          saveCfg();
          page.invalidate();
        }
      }),
      xg.ui.check({
        text: t("eis"),
        icon: xg.icons.common("star"),
        checked: cfg.eis,
        onChange: () => {
          cfg.eis = !cfg.eis;
          saveCfg();
          page.invalidate();
        }
      }),
      xg.ui.select({
        text: t("eisMode"),
        items: EIS_MODES.map((_, i) => eisModeLabel(i)),
        selected: cfg.eisMode,
        icon: xg.icons.common("settings"),
        onChange: (index) => {
          cfg.eisMode = index;
          saveCfg();
          page.invalidate();
        }
      }),
      xg.ui.check({
        text: t("hevc"),
        icon: xg.icons.common("forward"),
        checked: cfg.hevc,
        onChange: () => {
          cfg.hevc = !cfg.hevc;
          saveCfg();
          page.invalidate();
        }
      }),
      xg.ui.separator(t("hevcWarn")),
      xg.ui.separator(t("nativeQuality"))
    );
    return items;
  }
});
xg.registerSettings(page);
console.log("round-enhancer ready");
