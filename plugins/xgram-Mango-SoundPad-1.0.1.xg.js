// ==XgPlugin==
// @name         Mango SoundPad
// @id           xgram.mango-soundpad
// @author       @Mango_mango_mango_mango (original), Xgram port
// @version      1.0.1
// @description  A 32-slot soundboard with a floating panel: sounds are mixed into the microphone so they are heard in voice notes, video notes and calls
// @description:fa ساند‌بورد ۳۲ اسلاتی با پنل شناور: صداها داخل میکروفون می‌ریزند تا در ویس، ویدیو‌نوت و تماس شنیده شوند
// @icon         xg://star
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @grant        unsafe.fs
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

// src/mango-soundpad/index.ts
var STRINGS = {
  title: { en: "Mango SoundPad", ru: "Mango SoundPad", fa: "مانگو ساند‌پد" },
  enabled: { en: "Enable the soundboard", ru: "Включить саундборд", fa: "فعال‌سازی ساند‌بورد" },
  enabledSub: { en: "Mixes slot sounds into the microphone while recording or in calls", ru: "Смешивает звуки слотов в микрофон при записи или в звонках", fa: "صدای اسلات‌ها را هنگام ضبط یا تماس داخل میکروفون می‌سازد" },
  panelMode: { en: "Floating panel: show during recording", ru: "Плавающая панель: показывать при записи", fa: "پنل شناور: نمایش هنگام ضبط" },
  panelAlways: { en: "Floating panel: always show", ru: "Плавающая панель: показывать всегда", fa: "پنل شناور: همیشه نمایش" },
  panelHidden: { en: "No floating panel", ru: "Без плавающей панели", fa: "بدون پنل شناور" },
  permission: { en: "Grant the “draw over other apps” permission", ru: "Выдать разрешение «поверх других приложений»", fa: "دادن دسترسی «نمایش روی برنامه‌های دیگر»" },
  permissionHint: { en: "The floating panel needs an Android permission to appear over Telegram", ru: "Плавающей панели нужно разрешение Android, чтобы появляться поверх Telegram", fa: "پنل شناور برای نمایش روی تلگرام به یک دسترسی اندروید نیاز دارد" },
  slots: { en: "Slots", ru: "Слоты", fa: "اسلات‌ها" },
  slotHint: { en: "Tap a slot to assign an audio file; tap the slot in the floating panel while recording or in a call to play it into the mic", ru: "Нажмите на слот, чтобы выбрать аудиофайл; нажмите на слот в плавающей панели во время записи или звонка, чтобы проиграть его в микрофон", fa: "برای انتخاب فایل صوتی روی اسلات بزنید؛ هنگام ضبط یا تماس، اسلات را در پنل شناور بزنید تا صدا داخل میکروفون برود" },
  pick: { en: "Assign audio…", ru: "Выбрать аудио…", fa: "انتخاب فایل صوتی…" },
  clear: { en: "Clear", ru: "Очистить", fa: "پاک کردن" },
  noFile: { en: "Pick an audio file for this slot first", ru: "Сначала выберите аудиофайл для этого слота", fa: "اول برای این اسلات فایل صوتی انتخاب کنید" },
  imported: { en: "Audio assigned: {n}", ru: "Аудио назначено: {n}", fa: "فایل صوتی انتخاب شد: {n}" },
  importFailed: { en: "Could not read the audio file", ru: "Не удалось прочитать аудиофайл", fa: "خواندن فایل صوتی ممکن نشد" },
  decodeFailed: { en: "No audio track found in the file", ru: "Аудиодорожка в файле не найдена", fa: "در فایل تراک صوتی پیدا نشد" },
  page: { en: "{n}/4", ru: "{n}/4", fa: "{n}/۴" },
  stop: { en: "Stop", ru: "Стоп", fa: "توقف" },
  close: { en: "Close", ru: "Закрыть", fa: "بستن" },
  open: { en: "SoundPad", ru: "SoundPad", fa: "ساند‌پد" }
};
var t = makeT(STRINGS);
var SLOTS = 32;
var PAGES = 4;
var PAGE_SIZE = 8;
var cfg = normalize(loadJson("xg-soundpad", {}));
function normalize(raw) {
  const slots = [];
  for (let i = 0; i < SLOTS; i++) {
    const s = raw.slots?.[i];
    slots.push({ file: typeof s?.file === "string" ? s.file : "", label: typeof s?.label === "string" ? s.label : "" });
  }
  return {
    enabled: raw.enabled !== false,
    panelMode: raw.panelMode === 1 ? 1 : raw.panelMode === 2 ? 2 : 0,
    slots
  };
}
function saveCfg() {
  saveJson("xg-soundpad", cfg);
}
var BASE_DIR = xg.android.getMediaDir("audios") + "/soundpad_sounds";
var CACHE_DIR = xg.android.getCacheDir() + "/soundpad_pcm";
try {
  xg.fs.mkdir(BASE_DIR);
} catch {
}
try {
  xg.fs.mkdir(CACHE_DIR);
} catch {
}
function slotAudioPath(i) {
  return `${CACHE_DIR}/slot_${i + 1}`;
}
var streams = /* @__PURE__ */ new Map([
  ["8000", []],
  ["16000", []],
  ["32000", []],
  ["44100", []],
  ["48000", []]
]);
var recordFrameSeen = false;
var webrtcSeen = false;
function mixInto(bytes, stream) {
  const voices = streams.get(stream);
  if (voices === void 0 || voices.length === 0) return false;
  const n = bytes.length - bytes.length % 2;
  if (n <= 0) return false;
  const view = new DataView(bytes.buffer, bytes.byteOffset, n);
  for (let v = voices.length - 1; v >= 0; v--) {
    const voice = voices[v];
    const count = Math.min(n >> 1, voice.data.length - voice.pos);
    for (let i = 0; i < count; i++) {
      const mixed = Math.max(-32768, Math.min(32767, Math.round(view.getInt16(i * 2, true) + voice.data[voice.pos + i] * voice.gain)));
      view.setInt16(i * 2, mixed, true);
    }
    voice.pos += count;
    if (voice.pos >= voice.data.length) voices.splice(v, 1);
  }
  return true;
}
var Reflect = xg.jvm.cls("java.lang.reflect.Array");
var ByteCls = xg.jvm.cls("java.lang.Byte");
var byteType = null;
function getByteType() {
  if (byteType === null) byteType = ByteCls.getStaticField("TYPE");
  return byteType;
}
function newJavaByteArray(length) {
  try {
    return Reflect.callStatic("newInstance", getByteType(), length);
  } catch {
    return null;
  }
}
function readBufferRange(buf, length) {
  try {
    const arr = newJavaByteArray(length);
    if (arr === null) return null;
    buf.call("position", 0);
    buf.call("limit", length);
    buf.call("get", arr, 0, length);
    return arr.call("clone");
  } catch (error) {
    console.warn("mango-soundpad: buffer read failed", error);
    return null;
  }
}
function writeBufferBytes(buf, bytes) {
  try {
    if (bytes.length > 1048576) return false;
    buf.call("position", 0);
    buf.call("put", bytes, 0, bytes.length);
    return true;
  } catch (error) {
    console.warn("mango-soundpad: buffer write failed", error);
    return false;
  }
}
var MediaController = xg.jvm.cls("org.telegram.messenger.MediaController");
var ApplicationLoader = xg.jvm.cls("org.telegram.messenger.ApplicationLoader");
var AndroidUtilities = xg.jvm.cls("org.telegram.messenger.AndroidUtilities");
var SettingsCls = xg.jvm.cls("android.provider.Settings");
var IntentCls = xg.jvm.cls("android.content.Intent");
var UriCls = xg.jvm.cls("android.net.Uri");
var BuildVersion = xg.jvm.cls("android.os.Build$VERSION");
var TextViewCls = xg.jvm.cls("android.widget.TextView");
var LinearLayoutCls = xg.jvm.cls("android.widget.LinearLayout");
var WindowParamsCls = xg.jvm.cls("android.view.WindowManager$LayoutParams");
var GradientDrawableCls = xg.jvm.cls("android.graphics.drawable.GradientDrawable");
var GravityCls = xg.jvm.cls("android.view.Gravity");
var OnClickListenerCls = xg.jvm.cls("android.view.View$OnClickListener");
var MediaExtractorCls = xg.jvm.cls("android.media.MediaExtractor");
var MediaCodecCls = xg.jvm.cls("android.media.MediaCodec");
var MediaFormatCls = xg.jvm.cls("android.media.MediaFormat");
var BufferInfoCls = xg.jvm.cls("android.media.MediaCodec$BufferInfo");
function findFirstClass(names) {
  for (const name of names) {
    try {
      return xg.jvm.cls(name);
    } catch {
    }
  }
  return null;
}
function dp(value) {
  return AndroidUtilities.callStatic("dp", value);
}
function runOnUi(fn) {
  try {
    AndroidUtilities.callStatic("runOnUIThread", xg.jvm.runnable(fn));
  } catch {
    fn();
  }
}
var ClickAction = xg.jvm.defineClass({
  interfaces: [OnClickListenerCls],
  fields: { kind: "int", slot: "int" },
  methods: {
    onClick: {
      params: ["android.view.View"],
      returns: "void",
      body(self) {
        const kind = Number(self.getField("kind"));
        const slot = Number(self.getField("slot"));
        if (kind === 0) playSlot(slot);
        else if (kind === 1) stopAll();
        else if (kind === 2) runOnUi(() => panel.flip(-1));
        else if (kind === 3) runOnUi(() => panel.flip(1));
        else if (kind === 4) runOnUi(() => panel.collapse());
        else if (kind === 5) runOnUi(() => panel.hide());
        else if (kind === 6) runOnUi(() => panel.expand());
      }
    }
  }
});
function makeButton(context, text, kind, slot) {
  const btn = new TextViewCls(context);
  btn.call("setText", text);
  btn.call("setTextSize", 1, 14);
  btn.call("setPadding", dp(14), dp(10), dp(14), dp(10));
  const shape = new GradientDrawableCls();
  shape.call("setColor", 4029035064);
  shape.call("setCornerRadius", dp(10));
  btn.call("setBackground", shape);
  btn.call("setTextColor", 4294967295);
  const action = new ClickAction();
  action.setField("kind", kind);
  action.setField("slot", slot);
  btn.call("setOnClickListener", action);
  return btn;
}
function truncate(text, max) {
  return text.length > max ? text.slice(0, max - 1) + "…" : text;
}
var OVERLAY_TYPE_SDK = 26;
var TYPE_APPLICATION_OVERLAY = 2038;
var TYPE_PHONE = 2002;
var FLAG_NOT_FOCUSABLE = 8;
var FLAG_NOT_TOUCH_MODAL = 32;
var PIXEL_FORMAT_TRANSLUCENT = -3;
var WRAP_CONTENT = -2;
function windowParams() {
  const sdk = Number(BuildVersion.getStaticField("SDK_INT"));
  const type = sdk >= OVERLAY_TYPE_SDK ? TYPE_APPLICATION_OVERLAY : TYPE_PHONE;
  const params = new WindowParamsCls(WRAP_CONTENT, WRAP_CONTENT, type, FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL, PIXEL_FORMAT_TRANSLUCENT);
  params.setField("gravity", GravityCls.getStaticField("END") | 80);
  params.setField("x", dp(12));
  params.setField("y", dp(120));
  return params;
}
var panel = {
  root: null,
  visible: false,
  page: 0,
  allowed() {
    try {
      return SettingsCls.callStatic("canDrawOverlays", ApplicationLoader.getStaticField("applicationContext"));
    } catch {
      return false;
    }
  },
  makeGrid() {
    try {
      const context = ApplicationLoader.getStaticField("applicationContext");
      const root = new LinearLayoutCls(context);
      root.call("setOrientation", 1);
      const bg = new GradientDrawableCls();
      bg.call("setColor", 3759217442);
      bg.call("setCornerRadius", dp(14));
      root.call("setBackground", bg);
      root.call("setPadding", dp(10), dp(10), dp(10), dp(10));
      const header = new LinearLayoutCls(context);
      header.call("setOrientation", 0);
      header.call("addView", makeButton(context, "◀", 2, -1));
      header.call("addView", makeButton(context, `${t("page").replace("{n}", String(this.page + 1))}`, 7, -1));
      header.call("addView", makeButton(context, "▶", 3, -1));
      header.call("addView", makeButton(context, "–", 4, -1));
      root.call("addView", header);
      const grid = new LinearLayoutCls(context);
      grid.call("setOrientation", 1);
      for (let row = 0; row < PAGE_SIZE / 2; row++) {
        const line = new LinearLayoutCls(context);
        line.call("setOrientation", 0);
        for (let col = 0; col < 2; col++) {
          const index = this.page * PAGE_SIZE + row * 2 + col;
          const slot = cfg.slots[index];
          const label = slot.label !== "" ? slot.label : slot.file !== "" ? slot.file.replace(/\.[a-z0-9]+$/i, "") : `${index + 1}`;
          line.call("addView", makeButton(context, `${index + 1}. ${truncate(label, 12)}`, 0, index));
        }
        grid.call("addView", line);
      }
      root.call("addView", grid);
      const footer = new LinearLayoutCls(context);
      footer.call("setOrientation", 0);
      footer.call("addView", makeButton(context, `■ ${t("stop")}`, 1, -1));
      footer.call("addView", makeButton(context, `✕ ${t("close")}`, 5, -1));
      root.call("addView", footer);
      return root;
    } catch (error) {
      console.warn("mango-soundpad: panel build failed", error);
      return null;
    }
  },
  makeBar() {
    try {
      const context = ApplicationLoader.getStaticField("applicationContext");
      const root = new LinearLayoutCls(context);
      const bg = new GradientDrawableCls();
      bg.call("setColor", 3759217442);
      bg.call("setCornerRadius", dp(12));
      root.call("setBackground", bg);
      root.call("setPadding", dp(8), dp(8), dp(8), dp(8));
      root.call("addView", makeButton(context, `🔊 ${t("open")}`, 6, -1));
      return root;
    } catch (error) {
      console.warn("mango-soundpad: bar build failed", error);
      return null;
    }
  },
  addWindow(view) {
    try {
      const context = ApplicationLoader.getStaticField("applicationContext");
      const wm = context.call("getSystemService", "window");
      wm.call("addView", view, windowParams());
      this.root = view;
      this.visible = true;
      return true;
    } catch (error) {
      console.warn("mango-soundpad: addView failed", error);
      return false;
    }
  },
  show() {
    if (this.visible || !this.allowed()) return;
    const root = this.makeGrid();
    if (root === null) return;
    this.addWindow(root);
  },
  hide() {
    if (!this.visible || this.root === null) return;
    try {
      const context = ApplicationLoader.getStaticField("applicationContext");
      const wm = context.call("getSystemService", "window");
      wm.call("removeView", this.root);
    } catch {
    }
    this.root = null;
    this.visible = false;
  },
  flip(dir) {
    this.page = (this.page + dir + PAGES) % PAGES;
    if (this.visible) {
      this.hide();
      this.show();
    }
  },
  collapse() {
    if (!this.visible) return;
    this.hide();
    const bar = this.makeBar();
    if (bar === null) return;
    this.addWindow(bar);
  },
  expand() {
    if (!this.visible) return;
    this.hide();
    this.show();
  }
};
function playSlot(slotIndex) {
  if (!cfg.enabled) return;
  const slot = cfg.slots[slotIndex];
  const srcPath = `${BASE_DIR}/${slot.file}`;
  if (slot.file === "" || !xg.fs.exists(srcPath)) {
    void xg.ui.bulletin({ text: t("noFile"), icon: xg.icons.common("info") }).catch(() => {
    });
    return;
  }
  void (async () => {
    try {
      const missing = [16e3, 48e3].filter((rate) => !xg.fs.exists(`${slotAudioPath(slotIndex)}.${rate}.pcm`));
      if (missing.length > 0) {
        const raw = decodeFile(srcPath);
        for (const rate of missing) {
          const target = raw.rate === rate ? raw.data : resample(raw.data, raw.rate, rate);
          const bytes = new Uint8Array(target.length * 2);
          const view = new DataView(bytes.buffer);
          for (let i = 0; i < target.length; i++) view.setInt16(i * 2, target[i], true);
          xg.fs.write(`${slotAudioPath(slotIndex)}.${rate}.pcm`, bytes);
        }
      }
      for (const rate of [16e3, 48e3]) {
        const bytes = xg.fs.read(`${slotAudioPath(slotIndex)}.${rate}.pcm`);
        const usable = bytes.length - bytes.length % 2;
        if (usable <= 0) continue;
        const data = new Int16Array(usable >> 1);
        const view = new DataView(bytes.buffer, bytes.byteOffset, usable);
        for (let i = 0; i < data.length; i++) data[i] = view.getInt16(i * 2, true);
        const voices = streams.get(String(rate));
        if (voices !== void 0) voices.push({ data, pos: 0, gain: 1 });
      }
    } catch (error) {
      console.warn("mango-soundpad: play failed", error);
      void xg.ui.bulletin({ text: t("decodeFailed"), icon: xg.icons.animation("error") }).catch(() => {
      });
    }
  })();
}
function stopAll() {
  for (const voices of streams.values()) voices.length = 0;
}
function decodeFile(path) {
  const extractor = new MediaExtractorCls();
  let codec = null;
  try {
    extractor.call("setDataSource", path);
    let track = -1;
    let format = null;
    const count = extractor.call("getTrackCount");
    for (let i = 0; i < count; i++) {
      const f = extractor.call("getTrackFormat", i);
      const mime2 = f.call("getString", MediaFormatCls.getStaticField("KEY_MIME"));
      if (typeof mime2 === "string" && mime2.startsWith("audio/")) {
        track = i;
        format = f;
        break;
      }
    }
    if (track < 0 || format === null) throw new Error("no audio track");
    let rate = Number(format.call("getInteger", MediaFormatCls.getStaticField("KEY_SAMPLE_RATE")));
    let channels = Number(format.call("getInteger", MediaFormatCls.getStaticField("KEY_CHANNEL_COUNT")));
    extractor.call("selectTrack", track);
    const mime = format.call("getString", MediaFormatCls.getStaticField("KEY_MIME"));
    const decoder = MediaCodecCls.callStatic("createDecoderByType", mime);
    codec = decoder;
    decoder.call("configure", format, null, null, 0);
    decoder.call("start");
    const info = new BufferInfoCls();
    const EOS = MediaCodecCls.getStaticField("BUFFER_FLAG_END_OF_STREAM");
    const INFO_FORMAT_CHANGED = MediaCodecCls.getStaticField("INFO_OUTPUT_FORMAT_CHANGED");
    const chunks = [];
    let encoding = 2;
    let inputDone = false;
    let outputDone = false;
    while (!outputDone) {
      if (!inputDone) {
        const ix = decoder.call("dequeueInputBuffer", 1e4);
        if (ix >= 0) {
          const ib = decoder.call("getInputBuffer", ix);
          ib.call("clear");
          const n = extractor.call("readSampleData", ib, 0);
          if (n < 0) {
            decoder.call("queueInputBuffer", ix, 0, 0, 0, EOS);
            inputDone = true;
          } else {
            decoder.call("queueInputBuffer", ix, 0, n, extractor.call("getSampleTime"), 0);
            extractor.call("advance");
          }
        }
      }
      const ox = decoder.call("dequeueOutputBuffer", info, 1e4);
      if (ox >= 0) {
        const size = Number(info.getField("size"));
        if (size > 0) {
          const ob = decoder.call("getOutputBuffer", ox);
          const bytes = readBufferRange(ob, size);
          if (bytes !== null) chunks.push(bytes);
        }
        if ((Number(info.getField("flags")) & EOS) !== 0) outputDone = true;
        decoder.call("releaseOutputBuffer", ox, false);
      } else if (ox === INFO_FORMAT_CHANGED) {
        const of = decoder.call("getOutputFormat");
        rate = Number(of.call("getInteger", MediaFormatCls.getStaticField("KEY_SAMPLE_RATE")));
        channels = Number(of.call("getInteger", MediaFormatCls.getStaticField("KEY_CHANNEL_COUNT")));
        try {
          encoding = Number(of.call("getInteger", MediaFormatCls.getStaticField("KEY_PCM_ENCODING")));
        } catch {
          encoding = 2;
        }
      }
    }
    let total = 0;
    for (const c of chunks) total += c.length;
    if (total === 0) throw new Error("empty decode");
    const merged = new Uint8Array(total);
    let off = 0;
    for (const c of chunks) {
      merged.set(c, off);
      off += c.length;
    }
    let samples;
    if (encoding === 4) {
      const floats = new Float32Array(merged.buffer, 0, merged.length - merged.length % 4);
      const frameCount = Math.floor(floats.length / channels);
      samples = new Int16Array(frameCount);
      for (let i = 0; i < frameCount; i++) {
        let sum = 0;
        for (let c = 0; c < channels; c++) sum += floats[i * channels + c];
        samples[i] = Math.max(-32768, Math.min(32767, Math.round(sum / channels)));
      }
    } else {
      const usable = merged.length - merged.length % (2 * channels);
      const view = new DataView(merged.buffer, 0, usable);
      const frameCount = Math.floor(usable / (2 * channels));
      samples = new Int16Array(frameCount);
      for (let i = 0; i < frameCount; i++) {
        let sum = 0;
        for (let c = 0; c < channels; c++) sum += view.getInt16((i * channels + c) * 2, true);
        samples[i] = Math.max(-32768, Math.min(32767, Math.round(sum / channels)));
      }
    }
    return { data: samples, rate };
  } finally {
    try {
      if (codec !== null) {
        codec.call("stop");
        codec.call("release");
      }
    } catch {
    }
    try {
      extractor.call("release");
    } catch {
    }
  }
}
function resample(data, from, to) {
  if (from === to || data.length === 0) return data;
  const ratio = from / to;
  const count = Math.max(1, Math.floor(data.length / ratio));
  const out = new Int16Array(count);
  for (let i = 0; i < count; i++) {
    const p = i * ratio;
    const a = Math.min(Math.floor(p), data.length - 1);
    const b = Math.min(a + 1, data.length - 1);
    out[i] = Math.round(data[a] + (data[b] - data[a]) * (p - a));
  }
  return out;
}
try {
  const WriteFrame = MediaController.getDeclaredMethod("writeFrame(Ljava/nio/ByteBuffer;I)V");
  xg.xposed.hookMethod(WriteFrame, {
    before(ctx) {
      if (!cfg.enabled) return;
      const buf = ctx.args[0];
      if (buf === null || buf === void 0 || buf instanceof Uint8Array) return;
      try {
        recordFrameSeen = true;
        const requested = Number(ctx.args[1]);
        const capacity = Number(buf.call("capacity"));
        const rawLen = Math.min(requested, capacity);
        const length = rawLen - rawLen % 2;
        if (length <= 0) return;
        const oldPos = Number(buf.call("position"));
        const oldLimit = Number(buf.call("limit"));
        try {
          const bytes = readBufferRange(buf, length);
          if (bytes !== null && mixInto(bytes, "16000")) writeBufferBytes(buf, bytes);
        } finally {
          try {
            buf.call("limit", oldLimit);
            buf.call("position", oldPos);
          } catch {
          }
        }
      } catch (error) {
        console.warn("mango-soundpad: writeFrame hook error", error);
      }
    }
  });
} catch (error) {
  console.warn("mango-soundpad: writeFrame hook unavailable", error);
}
try {
  xg.xposed.hookAllOverloads(MediaController, "startRecord", {
    after() {
      if (cfg.enabled && cfg.panelMode !== 2) runOnUi(() => panel.show());
    }
  });
  xg.xposed.hookAllOverloads(MediaController, "stopRecord", {
    before() {
      stopAll();
      runOnUi(() => {
        if (cfg.panelMode === 0) panel.hide();
      });
    }
  });
} catch (error) {
  console.warn("mango-soundpad: record lifecycle hooks unavailable", error);
}
if (cfg.enabled && cfg.panelMode === 1) {
  runOnUi(() => panel.show());
}
var WebRtcAudioRecord = findFirstClass([
  "org.webrtc.voiceengine.WebRtcAudioRecord",
  "org.webrtc.audio.WebRtcAudioRecord",
  "org.webrtc.audio.JavaAudioDeviceModule$WebRtcAudioRecord"
]);
if (WebRtcAudioRecord !== null) {
  let NativeDataIsRecorded = null;
  for (const desc of ["nativeDataIsRecorded(IJ)Z", "nativeDataIsRecorded(IJ)V"]) {
    try {
      NativeDataIsRecorded = WebRtcAudioRecord.getDeclaredMethod(desc);
      break;
    } catch {
    }
  }
  if (NativeDataIsRecorded !== null) {
    xg.xposed.hookMethod(NativeDataIsRecorded, {
      before(ctx) {
        if (!cfg.enabled) return;
        try {
          webrtcSeen = true;
          const size = Number(ctx.args[0]);
          if (size <= 0) return;
          const self = ctx.thisObject;
          if (self === null) return;
          const buf = self.getField("byteBuffer");
          if (buf === null) return;
          const capacity = Number(buf.call("capacity"));
          const rawLen = Math.min(size, capacity);
          const length = rawLen - rawLen % 2;
          if (length <= 0) return;
          const oldPos = Number(buf.call("position"));
          const oldLimit = Number(buf.call("limit"));
          try {
            const bytes = readBufferRange(buf, length);
            if (bytes !== null && mixInto(bytes, "48000")) writeBufferBytes(buf, bytes);
          } finally {
            try {
              buf.call("limit", oldLimit);
              buf.call("position", oldPos);
            } catch {
            }
          }
        } catch (error) {
          console.warn("mango-soundpad: webrtc hook error", error);
        }
      }
    });
  }
}
var AudioRecord = findFirstClass(["android.media.AudioRecord"]);
if (AudioRecord !== null) {
  try {
    xg.xposed.hookAllOverloads(AudioRecord, "read", {
      after(ctx) {
        if (!cfg.enabled) return;
        if (recordFrameSeen || webrtcSeen) return;
        const read = Number(ctx.returnValue);
        if (!(read > 0)) return;
        const self = ctx.thisObject;
        if (self === null) return;
        const target = ctx.args[0];
        if (target === null || target === void 0 || target instanceof Uint8Array) return;
        try {
          let rate = 48e3;
          try {
            rate = Number(self.call("getSampleRate"));
          } catch {
          }
          let stream = "48000";
          let bestDiff = Number.MAX_VALUE;
          for (const key of streams.keys()) {
            const diff = Math.abs(Number(key) - rate);
            if (diff < bestDiff) {
              bestDiff = diff;
              stream = key;
            }
          }
          const capacity = Number(target.call("capacity"));
          const rawLen = Math.min(read, capacity);
          const length = rawLen - rawLen % 2;
          if (length <= 0) return;
          const dup = target.call("duplicate");
          const bytes = readBufferRange(dup, length);
          if (bytes !== null && mixInto(bytes, stream)) writeBufferBytes(dup, bytes);
        } catch (error) {
          console.warn("mango-soundpad: AudioRecord hook error", error);
        }
      }
    });
  } catch (error) {
    console.warn("mango-soundpad: AudioRecord hook unavailable", error);
  }
}
var VoIPService = findFirstClass(["org.telegram.messenger.voip.VoIPService"]);
if (VoIPService !== null) {
  try {
    const STATE_ESTABLISHED = Number(VoIPService.getStaticField("STATE_ESTABLISHED")) || 3;
    const endStates = /* @__PURE__ */ new Set();
    for (const [name, fallback] of [["STATE_ENDED", 11], ["STATE_FAILED", 4], ["STATE_BUSY", 17], ["STATE_HANGING_UP", 10]]) {
      try {
        endStates.add(Number(VoIPService.getStaticField(name)));
      } catch {
        endStates.add(fallback);
      }
    }
    const DispatchStateChanged = VoIPService.getDeclaredMethod("dispatchStateChanged(I)V");
    xg.xposed.hookMethod(DispatchStateChanged, {
      after(ctx) {
        const state = ctx.args[0];
        if (typeof state !== "number") return;
        if (state === STATE_ESTABLISHED) {
          if (cfg.enabled && cfg.panelMode !== 2) runOnUi(() => panel.show());
        } else if (endStates.has(state)) {
          stopAll();
          runOnUi(() => {
            if (cfg.panelMode === 0) panel.hide();
          });
        }
      }
    });
  } catch (error) {
    console.warn("mango-soundpad: VoIP state hook unavailable", error);
  }
}
async function assignSlot(slotIndex) {
  try {
    const file = await xg.ui.pickFile({ accept: ["audio/*"] });
    if (file === null) return;
    const name = typeof file.name === "string" && file.name !== "" ? file.name : `slot_${slotIndex + 1}.audio`;
    const safe = name.replace(/[^A-Za-z0-9._-]/g, "_");
    const bytes = new Uint8Array(await file.arrayBuffer());
    const dest = `${BASE_DIR}/${safe}`;
    xg.fs.write(dest, bytes);
    for (const rate of [16e3, 48e3]) {
      try {
        if (xg.fs.exists(`${slotAudioPath(slotIndex)}.${rate}.pcm`)) xg.fs.rm(`${slotAudioPath(slotIndex)}.${rate}.pcm`);
      } catch {
      }
    }
    cfg.slots[slotIndex] = { file: safe, label: safe.replace(/\.[a-z0-9]+$/i, "").slice(0, 24) };
    saveCfg();
    page.invalidate();
    void xg.ui.bulletin({ text: t("imported").replace("{n}", safe), icon: xg.icons.common("download") }).catch(() => {
    });
  } catch (error) {
    console.warn("mango-soundpad: import failed", error);
    void xg.ui.bulletin({ text: t("importFailed"), icon: xg.icons.animation("error") }).catch(() => {
    });
  }
}
function openOverlayPermissionSettings() {
  try {
    const context = ApplicationLoader.getStaticField("applicationContext");
    const intent = new IntentCls(SettingsCls.getStaticField("ACTION_MANAGE_OVERLAY_PERMISSION"), UriCls.callStatic("parse", `package:${context.call("getPackageName")}`));
    intent.call("addFlags", 268435456);
    context.call("startActivity", intent);
  } catch (error) {
    console.warn("mango-soundpad: permission screen failed", error);
  }
}
var page = xg.ui.settingsPage({
  title: t("title"),
  items: () => {
    const items = [
      xg.ui.check({
        text: t("enabled"),
        subtitle: t("enabledSub"),
        icon: xg.icons.common("star"),
        checked: cfg.enabled,
        onChange: () => {
          cfg.enabled = !cfg.enabled;
          if (!cfg.enabled) stopAll();
          saveCfg();
          page.invalidate();
        }
      })
    ];
    if (cfg.panelMode === 1 && !panel.allowed()) {
      items.push(xg.ui.button({ text: t("permission"), icon: xg.icons.common("lock"), onClick: () => openOverlayPermissionSettings() }));
    }
    items.push(
      xg.ui.select({
        text: cfg.panelMode === 0 ? t("panelMode") : cfg.panelMode === 1 ? t("panelAlways") : t("panelHidden"),
        items: [t("panelMode"), t("panelAlways"), t("panelHidden")],
        selected: cfg.panelMode,
        icon: xg.icons.common("eye"),
        onChange: (index) => {
          cfg.panelMode = index;
          if (index === 1 && !panel.allowed()) {
            saveCfg();
            void xg.ui.bulletin({ text: t("permissionHint"), icon: xg.icons.common("lock") }).catch(() => {
            });
            openOverlayPermissionSettings();
            return;
          }
          saveCfg();
          runOnUi(() => {
            if (cfg.panelMode === 1) panel.show();
            else panel.hide();
          });
          page.invalidate();
        }
      }),
      xg.ui.header(t("slots")),
      xg.ui.separator(t("slotHint"))
    );
    for (let i = 0; i < SLOTS; i++) {
      const index = i;
      const slot = cfg.slots[index];
      items.push(xg.ui.button({
        text: `${index + 1}. ${slot.file === "" ? "—" : slot.label}`,
        subtitle: slot.file === "" ? void 0 : slot.file,
        icon: xg.icons.common(index % 2 === 0 ? "bookmark" : "star"),
        onClick: (anchor) => {
          anchor.openMenu([
            { text: t("pick"), onClick: () => void assignSlot(index) },
            {
              text: t("clear"),
              danger: true,
              onClick: () => {
                cfg.slots[index] = { file: "", label: "" };
                saveCfg();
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
xg.onUnload(() => {
  panel.hide();
});
console.log("mango-soundpad ready");
