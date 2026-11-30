// ==XgPlugin==
// @name         Voice Changer
// @id           xgram.voice-changer
// @author       Xgram
// @version      1.2.0
// @description  Changes your voice in voice messages, video messages and calls
// @description:uk Змінює ваш голос у голосових, відеоповідомленнях і дзвінках
// @description:ru Меняет ваш голос в голосовых, видеосообщениях и звонках
// @icon         xg://mute
// @grant        unsafe.jvm
// @grant        unsafe.xposed
// @plugin-api   1
// @platform     android
// @xg-tags  media calls
// ==/XgPlugin==


// src/i18n.ts
function appLang() {
  try {
    const LocaleController = xg.jvm.cls("org.telegram.messenger.LocaleController");
    const short = String(LocaleController.callStatic("getInstance").call("getCurrentLocaleInfo").getField("shortName")).toLowerCase();
    if (short.startsWith("uk")) return "uk";
    if (short.startsWith("ru")) return "ru";
  } catch {
  }
  return "en";
}
var STRINGS = {
  title: { en: "Voice changer", uk: "Зміна голосу", ru: "Смена голоса" },
  info: {
    en: "Applies to voice messages, video messages and calls.",
    uk: "Діє у голосових, відеоповідомленнях і дзвінках.",
    ru: "Действует в голосовых, видеосообщениях и звонках."
  },
  off: { en: "Off", uk: "Вимкнено", ru: "Выключено" },
  deep: { en: "Deep", uk: "Низький", ru: "Низкий" },
  high: { en: "High", uk: "Високий", ru: "Высокий" },
  girl: { en: "Girl", uk: "Дівчина", ru: "Девушка" },
  where: { en: "Change voice in", uk: "Змінювати голос у", ru: "Менять голос в" },
  everywhere: { en: "Messages and calls", uk: "Повідомленнях і дзвінках", ru: "Сообщениях и звонках" },
  messages: { en: "Messages only", uk: "Лише повідомленнях", ru: "Только сообщениях" },
  calls: { en: "Calls only", uk: "Лише дзвінках", ru: "Только звонках" },
  robot: { en: "Robot", uk: "Робот", ru: "Робот" }
};
function t(key) {
  return STRINGS[key][appLang()];
}

// src/index.ts
var PRESETS = [
  { id: "off", mode: 0, step: 0 },
  // step is how far the delay moves per sample in 1/256 sample: (1 - pitch ratio) * 256
  { id: "deep", mode: 1, step: 51 },
  { id: "high", mode: 1, step: -102 },
  { id: "girl", mode: 1, step: -77 },
  { id: "robot", mode: 2, step: 0 }
];
var SCOPES = ["everywhere", "messages", "calls"];
var RING_SIZE = 2048;
var WINDOW = 1024 * 256;
var HALF = WINDOW / 2;
var CARRIER_HZ = 50;
var JArray = xg.jvm.cls("java.lang.reflect.Array");
var intType = xg.jvm.cls("java.lang.Integer").getStaticField("TYPE");
var AudioRecord = xg.jvm.cls("android.media.AudioRecord");
var ByteOrder = xg.jvm.cls("java.nio.ByteOrder");
var LITTLE = ByteOrder.getStaticField("LITTLE_ENDIAN");
var Log = xg.jvm.cls("android.util.Log");
var TAG = "VoiceChanger";
var JThread = xg.jvm.cls("java.lang.Thread");
var CALL_THREAD = "AudioRecordJavaThread";
var STATE = JArray.callStatic("newInstance", intType, 8);
var RING = JArray.callStatic("newInstance", intType, RING_SIZE);
var MASK = RING_SIZE - 1;
var process = xg.xposed.routine({
  v: 1,
  source: `
  (ctx: any) => {
    const bytes = ctx.returnValue
    if (bytes === null || bytes <= 0) return
    const mode = STATE[0]
    if (mode === 0) return
    const thread = JThread.currentThread().getName()
    const call = thread.startsWith(CALL_THREAD)
    const scope = STATE[6]
    if (scope === 1 && call) return
    if (scope === 2 && !call) return
    const calls = STATE[5]
    STATE[5] = calls + 1
    if (calls % 200 === 0) Log.d(TAG, 'chunk ' + calls + ' bytes=' + bytes + ' mode=' + mode + ' thread=' + thread)
    const buf = ctx.args[0]
    const base = buf.position()
    const count = bytes / 2
    const order = buf.order()
    buf.order(LITTLE)
    try {
      let w = STATE[1]
      if (mode === 1) {
        let d1 = STATE[2]
        const step = STATE[3]
        for (let i = 0; i < count; i++) {
          const at = base + i * 2
          const x = buf.getShort(at)
          RING[w & MASK] = x
          let d2 = d1 + HALF
          if (d2 >= WINDOW) d2 -= WINDOW
          const x1 = RING[(w - (d1 >> 8)) & MASK]
          const x2 = RING[(w - (d2 >> 8)) & MASK]
          let a = d1
          if (a > HALF) a = WINDOW - a
          let out = (x1 * a + x2 * (HALF - a)) / HALF
          if (out > 32767) out = 32767
          if (out < -32768) out = -32768
          buf.putShort(at, out)
          w++
          d1 += step
          if (d1 >= WINDOW) d1 -= WINDOW
          if (d1 < 0) d1 += WINDOW
        }
        STATE[2] = d1
      } else {
        let ph = STATE[4]
        const rate = ctx.thisObject.getSampleRate()
        const inc = CARRIER_HZ * 65536 / rate
        for (let i = 0; i < count; i++) {
          const at = base + i * 2
          const x = buf.getShort(at)
          let d = ph - 32768
          if (d < 0) d = -d
          buf.putShort(at, x * (d - 16384) * 2 / 32768)
          ph += inc
          if (ph >= 65536) ph -= 65536
        }
        STATE[4] = ph
      }
      STATE[1] = w & MASK
    } catch (e) {
      Log.d(TAG, 'process failed: ' + (e as any).toString())
    } finally {
      buf.order(order)
    }
  }`,
  captures: ["STATE", "JThread", "CALL_THREAD", "Log", "TAG", "LITTLE", "RING", "MASK", "HALF", "WINDOW", "CARRIER_HZ"],
  slots: 10,
  code: [
    ["capture", 0],
    ["capture", 1],
    ["capture", 2],
    ["capture", 3],
    ["capture", 4],
    ["capture", 5],
    ["capture", 6],
    ["capture", 7],
    ["capture", 8],
    ["capture", 9],
    ["capture", 10],
    ["result"],
    ["eq", 11, [null]],
    ["setSlot", 0, 12],
    ["jumpIfTruthy", 12, 17],
    ["le", 11, [0]],
    ["setSlot", 0, 15],
    ["getSlot", 0],
    ["jumpIfFalsy", 17, 20],
    ["return"],
    ["get", 0, [0]],
    ["eq", 20, [0]],
    ["jumpIfFalsy", 21, 24],
    ["return"],
    ["call", 1, ["currentThread"], []],
    ["call", 24, ["getName"], []],
    ["call", 25, ["startsWith"], [2]],
    ["get", 0, [6]],
    ["eq", 27, [1]],
    ["setSlot", 0, 28],
    ["jumpIfFalsy", 28, 32],
    ["setSlot", 0, 26],
    ["getSlot", 0],
    ["jumpIfFalsy", 32, 35],
    ["return"],
    ["eq", 27, [2]],
    ["setSlot", 0, 35],
    ["jumpIfFalsy", 35, 40],
    ["not", 26],
    ["setSlot", 0, 38],
    ["getSlot", 0],
    ["jumpIfFalsy", 40, 43],
    ["return"],
    ["get", 0, [5]],
    ["add", 43, [1]],
    ["set", 0, [5], 44],
    ["rem", 43, [200]],
    ["eq", 46, [0]],
    ["jumpIfFalsy", 47, 57],
    ["add", ["chunk "], 43],
    ["add", 49, [" bytes="]],
    ["add", 50, 11],
    ["add", 51, [" mode="]],
    ["add", 52, 20],
    ["add", 53, [" thread="]],
    ["add", 54, 25],
    ["call", 3, ["d"], [4, 55]],
    ["arg", [0]],
    ["call", 57, ["position"], []],
    ["div", 11, [2]],
    ["call", 57, ["order"], []],
    ["call", 57, ["order"], [5]],
    ["get", 0, [1]],
    ["setSlot", 1, 62],
    ["eq", 20, [1]],
    ["jumpIfFalsy", 64, 152],
    ["get", 0, [2]],
    ["setSlot", 2, 66],
    ["get", 0, [3]],
    ["setSlot", 3, [0]],
    ["getSlot", 3],
    ["lt", 70, 59],
    ["jumpIfFalsy", 71, 149],
    ["getSlot", 3],
    ["mul", 73, [2]],
    ["add", 58, 74],
    ["call", 57, ["getShort"], [75]],
    ["getSlot", 1],
    ["bitAnd", 77, 7],
    ["set", 6, 78, 76],
    ["getSlot", 2],
    ["add", 80, 8],
    ["setSlot", 4, 81],
    ["getSlot", 4],
    ["ge", 83, 9],
    ["jumpIfFalsy", 84, 89],
    ["getSlot", 4],
    ["sub", 86, 9],
    ["setSlot", 4, 87],
    ["getSlot", 1],
    ["getSlot", 2],
    ["shr", 90, [8]],
    ["sub", 89, 91],
    ["bitAnd", 92, 7],
    ["get", 6, 93],
    ["getSlot", 1],
    ["getSlot", 4],
    ["shr", 96, [8]],
    ["sub", 95, 97],
    ["bitAnd", 98, 7],
    ["get", 6, 99],
    ["getSlot", 2],
    ["setSlot", 5, 101],
    ["getSlot", 5],
    ["gt", 103, 8],
    ["jumpIfFalsy", 104, 109],
    ["getSlot", 5],
    ["sub", 9, 106],
    ["setSlot", 5, 107],
    ["getSlot", 5],
    ["mul", 94, 109],
    ["getSlot", 5],
    ["sub", 8, 111],
    ["mul", 100, 112],
    ["add", 110, 113],
    ["div", 114, 8],
    ["setSlot", 6, 115],
    ["getSlot", 6],
    ["gt", 117, [32767]],
    ["jumpIfFalsy", 118, 121],
    ["setSlot", 6, [32767]],
    ["getSlot", 6],
    ["lt", 121, [-32768]],
    ["jumpIfFalsy", 122, 125],
    ["setSlot", 6, [-32768]],
    ["getSlot", 6],
    ["call", 57, ["putShort"], [75, 125]],
    ["getSlot", 1],
    ["add", 127, [1]],
    ["setSlot", 1, 128],
    ["getSlot", 2],
    ["add", 130, 68],
    ["setSlot", 2, 131],
    ["getSlot", 2],
    ["ge", 133, 9],
    ["jumpIfFalsy", 134, 139],
    ["getSlot", 2],
    ["sub", 136, 9],
    ["setSlot", 2, 137],
    ["getSlot", 2],
    ["lt", 139, [0]],
    ["jumpIfFalsy", 140, 145],
    ["getSlot", 2],
    ["add", 142, 9],
    ["setSlot", 2, 143],
    ["getSlot", 3],
    ["add", 145, [1]],
    ["setSlot", 3, 146],
    ["loop", 70],
    ["getSlot", 2],
    ["set", 0, [2], 149],
    ["jump", 196],
    ["get", 0, [4]],
    ["setSlot", 7, 152],
    ["this"],
    ["call", 154, ["getSampleRate"], []],
    ["mul", 10, [65536]],
    ["div", 156, 155],
    ["setSlot", 8, [0]],
    ["getSlot", 8],
    ["lt", 159, 59],
    ["jumpIfFalsy", 160, 194],
    ["getSlot", 8],
    ["mul", 162, [2]],
    ["add", 58, 163],
    ["call", 57, ["getShort"], [164]],
    ["getSlot", 7],
    ["sub", 166, [32768]],
    ["setSlot", 9, 167],
    ["getSlot", 9],
    ["lt", 169, [0]],
    ["jumpIfFalsy", 170, 175],
    ["getSlot", 9],
    ["neg", 172],
    ["setSlot", 9, 173],
    ["getSlot", 9],
    ["sub", 175, [16384]],
    ["mul", 165, 176],
    ["mul", 177, [2]],
    ["div", 178, [32768]],
    ["call", 57, ["putShort"], [164, 179]],
    ["getSlot", 7],
    ["add", 181, 157],
    ["setSlot", 7, 182],
    ["getSlot", 7],
    ["ge", 184, [65536]],
    ["jumpIfFalsy", 185, 190],
    ["getSlot", 7],
    ["sub", 187, [65536]],
    ["setSlot", 7, 188],
    ["getSlot", 8],
    ["add", 190, [1]],
    ["setSlot", 8, 191],
    ["loop", 159],
    ["getSlot", 7],
    ["set", 0, [4], 194],
    ["getSlot", 1],
    ["bitAnd", 196, 7],
    ["set", 0, [1], 197],
    ["jump", 204],
    ["catch"],
    ["call", 200, ["toString"], []],
    ["add", ["process failed: "], 201],
    ["call", 3, ["d"], [4, 202]],
    ["call", 57, ["order"], [60]],
    ["jump", 209],
    ["catch"],
    ["call", 57, ["order"], [60]],
    ["throw", 206]
  ],
  tries: [[62, 199, 200], [62, 204, 206]]
}, [STATE, JThread, CALL_THREAD, Log, TAG, LITTLE, RING, MASK, HALF, WINDOW, CARRIER_HZ]);
var unhook = [];
function install() {
  if (unhook.length > 0) return;
  console.log("voice-changer: hooking AudioRecord.read");
  for (const sig of ["read(Ljava/nio/ByteBuffer;I)I", "read(Ljava/nio/ByteBuffer;II)I"]) {
    try {
      unhook.push(xg.xposed.hookMethod(AudioRecord.getDeclaredMethod(sig), { after: process }));
      console.log(`voice-changer: hooked ${sig}`);
    } catch (e) {
      console.warn(`voice-changer: could not hook ${sig}`, e);
    }
  }
}
function uninstall() {
  if (unhook.length > 0) console.log("voice-changer: unhooked");
  for (const off of unhook) off();
  unhook = [];
}
function chosen() {
  const index = PRESETS.findIndex((p) => p.id === localStorage.getItem("preset"));
  return index < 0 ? 0 : index;
}
function scopeIndex() {
  const index = SCOPES.indexOf(localStorage.getItem("scope") ?? "");
  return index < 0 ? 0 : index;
}
function apply() {
  const preset = PRESETS[chosen()];
  JArray.callStatic("setInt", STATE, 3, preset.step);
  JArray.callStatic("setInt", STATE, 6, scopeIndex());
  JArray.callStatic("setInt", STATE, 0, preset.mode);
  if (preset.mode === 0) uninstall();
  else install();
}
apply();
var titles = () => PRESETS.map((p) => t(p.id));
var scopeTitles = () => SCOPES.map((id) => t(id));
xg.registerSettings(xg.ui.settingsPage({
  title: t("title"),
  items: () => [
    xg.ui.select({
      id: "preset",
      text: t("title"),
      items: titles(),
      selected: chosen(),
      onChange: (index) => {
        localStorage.setItem("preset", PRESETS[index]?.id ?? "off");
        apply();
      }
    }),
    xg.ui.select({
      id: "scope",
      text: t("where"),
      items: scopeTitles(),
      selected: scopeIndex(),
      onChange: (index) => {
        localStorage.setItem("scope", SCOPES[index] ?? "everywhere");
        apply();
      }
    })
  ]
}));
