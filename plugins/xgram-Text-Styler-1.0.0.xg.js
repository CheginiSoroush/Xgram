// ==XgPlugin==
// @name         Text Styler
// @id           xgram.text-styler
// @author       @sadatirnen (Prefixfy, original), Xgram port
// @version      1.0.0
// @description  Sends any text in one of 30 Unicode styles through the .st command: bold, italic, monospace, gothic, circled, upside down and more
// @description:fa هر متنی را با دستور st. در یکی از ۳۰ استایل یونیکد می‌فرستد: بولد، ایتالیک، مونواسپیس، گوتیک، حلقوی، وارونه و بیشتر
// @icon         xg://edit
// @grant        interceptSendMessage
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

// src/text-styler/index.ts
var STRINGS = {
  title: { en: "Text Styler", ru: "Стили текста", fa: "استایل‌دهندهٔ متن" },
  defaultStyle: { en: "Default style", ru: "Стиль по умолчанию", fa: "استایل پیش‌فرض" },
  defaultStyleSub: { en: "Used when .st is called without a style name", ru: "Применяется, когда .st вызван без имени стиля", fa: "وقتی .st بدون نام استایل صدا زده شود، از این استفاده می‌شود" },
  usage: { en: "Usage: .st [style] text — .st alone opens the style picker", ru: "Использование: .st [стиль] текст — один .st открывает выбор стиля", fa: "شکل دستور: st. [استایل] متن — st. تنها انتخابگر استایل را باز می‌کند" },
  pick: { en: "Pick a style", ru: "Выберите стиль", fa: "استایل را انتخاب کنید" },
  saved: { en: "Default style: {s}", ru: "Стиль по умолчанию: {s}", fa: "استایل پیش‌فرض: {s}" },
  unknown: { en: 'Unknown style "{s}". Use .st alone to see the list', ru: "Неизвестный стиль «{s}». Вызовите .st без параметров для списка", fa: "استایل «{s}» ناشناخته است. st. را تنها صدا بزنید تا فهرست را ببینید" },
  empty: { en: "Nothing to style", ru: "Нечего стилизовать", fa: "متنی برای استایل‌دهی نیست" }
};
var t = makeT(STRINGS);
var SET_DEFAULT = "text-styler:default";
var DEFAULT_STYLE = "bold";
function math(char, upperStart, lowerStart, digitStart) {
  const code = char.charCodeAt(0);
  if (code >= 65 && code <= 90) return String.fromCodePoint(upperStart + code - 65);
  if (code >= 97 && code <= 122) return String.fromCodePoint(lowerStart + code - 97);
  if (digitStart !== void 0 && code >= 48 && code <= 57) return String.fromCodePoint(digitStart + code - 48);
  return char;
}
var GOTHIC_EXCEPTIONS = { C: "ℂ", H: "ℌ", I: "ℑ", R: "ℜ", Z: "ℨ" };
var DOUBLE_EXCEPTIONS = { C: "ℂ", H: "ℍ", N: "ℕ", P: "ℙ", Q: "ℚ", R: "ℝ", Z: "ℤ" };
var ITALIC_EXCEPTIONS = { h: "ℎ" };
var SMALL_CAPS_SOURCE = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
var SMALL_CAPS = {};
for (let i = 0; i < SMALL_CAPS_SOURCE.length; i++) {
  SMALL_CAPS[String.fromCharCode(97 + i)] = SMALL_CAPS_SOURCE[i];
}
var LEET = { E: "3", Е: "3", Ё: "3", Є: "3", I: "1", И: "1", І: "1", Ї: "1", A: "4", А: "4", O: "0", О: "0" };
var FLIP = {};
for (const pair of "aɐ bq cɔ dp eǝ fɟ gƃ hɥ iᴉ jɾ kʞ ll mɯ nu oo pd qb rɹ ss tʇ un vʌ wʍ xx yʎ zz A∀ Bᗺ CƆ Dᗡ EƎ FℲ G⅁ HH II Jſ K⋊ L⅂ MW NN OO PԀ QΌ Rᴚ SS T⊥ U∩ VΛ WM XX Y⅄ ZZ 00 1Ɩ 2ᄅ 3Ɛ 4ㄣ 5ϛ 69 7ㄥ 88 96 !¡ ?¿ &⅋ .˙ _‾".split(" ")) {
  if (pair.length === 2) FLIP[pair[0]] = pair[1];
}
Object.assign(FLIP, { "(": ")", ")": "(", "[": "]", "]": "[", "{": "}", "}": "{", "<": ">", ">": "<", ",": "'", "'": ",", '"': "„" });
var MIRROR = {};
for (const pair of "bd db pq qp aɒ cɔ eɘ nᴎ rɿ sƨ zƹ Bᗺ Dᗡ EƎ Fꟻ JႱ Kꓘ L⅃ NИ Pꟼ QϘ RЯ SƧ ZƸ CƆ 3Ɛ зэ эз еɘ ЕƎ ЗЭ ЭЗ".split(" ")) {
  if (pair.length === 2) MIRROR[pair[0]] = pair[1];
}
Object.assign(MIRROR, { "(": ")", ")": "(", "[": "]", "]": "[", "{": "}", "}": "{", "<": ">", ">": "<", "/": "\\", "\\": "/", "«": "»", "»": "«" });
function buildScript(letters, marks, digits, digitMarks, extra, extraMarks) {
  const table = {};
  for (let i = 0; i < letters.length; i++) table[letters[i]] = marks[i];
  for (let i = 0; i < digits.length; i++) table[digits[i]] = digitMarks[i];
  for (let i = 0; i < extra.length; i++) table[extra[i]] = extraMarks[i];
  return table;
}
var SUPERSCRIPT = buildScript(
  "abcdefghijklmnoprstuvwxyz",
  "ᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐⁿᵒᵖʳˢᵗᵘᵛʷˣʸᶻ",
  "0123456789",
  "⁰¹²³⁴⁵⁶⁷⁸⁹",
  "+-=()",
  "⁺⁻⁼⁽⁾"
);
for (const c of "CFSXYZ") SUPERSCRIPT[c] = SUPERSCRIPT[c.toLowerCase()];
var SUBSCRIPT = buildScript(
  "aehijklmnoprstuvx",
  "ₐₑₕᵢⱼₖₗₘₙₒₚᵣₛₜᵤᵥₓ",
  "0123456789",
  "₀₁₂₃₄₅₆₇₈₉",
  "+-=()",
  "₊₋₌₍₎"
);
for (const c of "AEHIJKLMNOPRSTUVX") SUBSCRIPT[c] = SUBSCRIPT[c.toLowerCase()];
var MORSE = {
  A: ".-",
  B: "-...",
  C: "-.-.",
  D: "-..",
  E: ".",
  F: "..-.",
  G: "--.",
  H: "....",
  I: "..",
  J: ".---",
  K: "-.-",
  L: ".-..",
  M: "--",
  N: "-.",
  O: "---",
  P: ".--.",
  Q: "--.-",
  R: ".-.",
  S: "...",
  T: "-",
  U: "..-",
  V: "...-",
  W: ".--",
  X: "-..-",
  Y: "-.--",
  Z: "--..",
  "0": "-----",
  "1": ".----",
  "2": "..---",
  "3": "...--",
  "4": "....-",
  "5": ".....",
  "6": "-....",
  "7": "--...",
  "8": "---..",
  "9": "----.",
  ".": ".-.-.-",
  ",": "--..--",
  "?": "..--..",
  "!": "-.-.--",
  "/": "-..-.",
  ":": "---...",
  "-": "-....-",
  "(": "-.--.",
  ")": "-.--.-",
  "'": ".----.",
  '"': ".-..-.",
  "=": "-...-",
  "+": ".-.-.",
  "@": ".--.-."
};
var MORSE_LETTERS = new Set(Object.keys(MORSE));
var MARKS = {
  strikethrough: "̶",
  underline: "̲",
  double_underline: "̳",
  overline: "̅",
  dotted: "̣",
  wavy: "̰",
  slashed: "̸"
};
function fullwidth(char) {
  const code = char.charCodeAt(0);
  if (code >= 33 && code <= 126) return String.fromCharCode(code + 65248);
  return char === " " ? "　" : char;
}
function isAsciiAlpha(char) {
  const code = char.charCodeAt(0);
  return code >= 65 && code <= 90 || code >= 97 && code <= 122;
}
function isAsciiAlnum(char) {
  const code = char.charCodeAt(0);
  return isAsciiAlpha(char) || code >= 48 && code <= 57;
}
function stateless(char, style) {
  switch (style) {
    case "fullwidth":
      return fullwidth(char);
    case "upside_down":
      return FLIP[char] ?? char;
    case "script":
      return math(char, 120016, 120042);
    case "bold":
      return math(char, 119808, 119834, 120782);
    case "squared":
      return isAsciiAlpha(char) ? String.fromCodePoint(127344 + char.toUpperCase().charCodeAt(0) - 65) : char;
    case "gothic": {
      const ex = GOTHIC_EXCEPTIONS[char];
      return ex ?? math(char, 120068, 120094);
    }
    case "double_struck": {
      const ex = DOUBLE_EXCEPTIONS[char];
      return ex ?? math(char, 120120, 120146, 120792);
    }
    case "monospace":
      return math(char, 120432, 120458, 120822);
    case "italic": {
      const ex = ITALIC_EXCEPTIONS[char];
      return ex ?? math(char, 119860, 119886);
    }
    case "bold_fraktur":
      return math(char, 120172, 120198);
    case "small_caps":
      return isAsciiAlpha(char) ? SMALL_CAPS[char.toLowerCase()] ?? char : char;
    case "circled": {
      if (char >= "A" && char <= "Z") return String.fromCodePoint(9398 + char.charCodeAt(0) - 65);
      if (char >= "a" && char <= "z") return String.fromCodePoint(9424 + char.charCodeAt(0) - 97);
      if (char >= "1" && char <= "9") return String.fromCodePoint(9312 + char.charCodeAt(0) - 49);
      if (char === "0") return "⓪";
      return char;
    }
    case "bubbles": {
      if (isAsciiAlpha(char)) return String.fromCodePoint(127312 + char.toUpperCase().charCodeAt(0) - 65);
      if (char >= "1" && char <= "9") return String.fromCodePoint(10102 + char.charCodeAt(0) - 49);
      if (char === "0") return "⓿";
      return char;
    }
    case "superscript":
      return SUPERSCRIPT[char] ?? char;
    case "subscript":
      return SUBSCRIPT[char] ?? char;
    case "leet":
      return isAsciiAlnum(char) ? LEET[char.toUpperCase()] ?? char.toUpperCase() : char;
    default:
      return char;
  }
}
function combine(char, mark) {
  return isAsciiAlnum(char) || char.charCodeAt(0) < 128 && char !== " " ? char + mark : char;
}
function hash(text) {
  let crc = 4294967295;
  for (let i = 0; i < text.length; i++) {
    crc ^= text.charCodeAt(i);
    for (let bit = 0; bit < 8; bit++) {
      crc = crc >>> 1 ^ 3988292384 & -(crc & 1);
    }
  }
  return (crc ^ 4294967295) >>> 0;
}
function transform(text, style) {
  if (text === "") return text;
  if (style === "mixed") {
    return text.split(/(\s+)/).map((part) => {
      if (part === "" || /^\s+$/.test(part)) return part;
      const pick = MIXED_POOL[hash(part.toLowerCase()) % MIXED_POOL.length];
      return transform(part, pick);
    }).join("");
  }
  let out = "";
  const chars = [...text];
  let alphaIndex = 0;
  for (let i = 0; i < chars.length; i++) {
    const char = chars[i];
    const code = char.charCodeAt(0);
    if (code >= 128) {
      out += char;
      continue;
    }
    switch (style) {
      case "alternating": {
        if (isAsciiAlpha(char)) {
          out += alphaIndex % 2 === 0 ? char.toLowerCase() : char.toUpperCase();
          alphaIndex++;
        } else {
          out += char;
        }
        break;
      }
      case "vaporwave": {
        const converted = fullwidth(char);
        const next = chars[i + 1] ?? "";
        out += converted + (char !== " " && next !== "" && next !== " " && next.charCodeAt(0) < 128 ? " " : "");
        break;
      }
      case "morse": {
        const codeMorse = MORSE[char.toUpperCase()];
        if (codeMorse !== void 0) {
          const next = (chars[i + 1] ?? "").toUpperCase();
          out += codeMorse + (next !== "" && MORSE_LETTERS.has(next) ? " " : "");
        } else if (char === " ") {
          out += " / ";
        } else {
          out += char;
        }
        break;
      }
      case "mirrored":
        out += MIRROR[char] ?? char;
        break;
      case "smiley": {
        if (char === " " || char === "\n") {
          out += char;
          break;
        }
        const before = i > 0 ? chars[i - 1] : "";
        const after = chars[i + 1] ?? "";
        const opens = before === "" || before === " " || before === "\n";
        const closes = after === "" || after === " " || after === "\n";
        out += (opens ? "☺" : "") + char + (closes ? "☺" : "");
        break;
      }
      default: {
        if (MARKS[style] !== void 0) {
          out += combine(char, MARKS[style]);
        } else {
          out += stateless(char, style);
        }
      }
    }
  }
  if (style === "upside_down") {
    out = [...out].reverse().join("");
  } else if (style === "mirrored") {
    out = out.split("\n").map((line) => [...line].reverse().join("")).join("\n");
  }
  return out;
}
var LABELS = {
  bold: "𝐛𝐨𝐥𝐝",
  italic: "𝘪𝘵𝘢𝘭𝘪𝑐",
  bold_italic: "𝙗𝙤𝙡𝙙 𝙞𝙩𝙖𝙡𝙞𝙘",
  script: "𝓯𝓪𝓷𝓬𝔂",
  gothic: "𝔊𝔬𝔱𝔥𝔦𝔠",
  bold_fraktur: "𝖇𝖔𝖑𝖉 𝖋𝖗𝖆𝖐𝖙𝖚𝖗",
  double_struck: "𝕕𝕠𝕦𝕓𝕝𝕖-𝕤𝕥𝕣𝕦𝕔𝕜",
  monospace: "𝙼𝚘𝚗𝚘𝚜𝚙𝚊𝚌𝚎",
  small_caps: "sᴍᴀʟʟ ᴄᴀᴘs",
  fullwidth: "Ｆｕｌｌｗｉｄｔｈ",
  vaporwave: "Ｖ ａ ｐ ｏ ｒ",
  upside_down: "uʍop ǝpısdn",
  mirrored: "ɿoɿɿiM",
  alternating: "aLtErNaTiNg",
  leet: "L33T",
  circled: "ⓒⓘⓡⓒⓛⓔⓓ",
  squared: "🅲🅸🆁🅲🅻🅴🅳",
  bubbles: "🅑🅤🅑🅑🅛🅔",
  superscript: "ˢᵘᵖᵉʳ",
  subscript: "ₐₛᵤₑₐ",
  morse: "Morse -- --- .-. ... .",
  mixed: "mIxEd 𝓼𝓽𝔶𝓵𝓮",
  smiley: "☺Smile☺",
  strikethrough: "s̶t̶r̶i̶k̶e̶",
  underline: "u̲n̲d̲e̲r̲l̲i̲n̲e̲",
  double_underline: "d̳o̳u̳b̳l̳e̳",
  overline: "o̅v̅e̅r̅",
  dotted: "ḍọṭṣ",
  wavy: "w̰a̰v̰y̰",
  slashed: "s̸l̸a̸s̸h̸"
};
var MIXED_EXCLUDED = /* @__PURE__ */ new Set(["upside_down", "mirrored", "morse", "mixed", "subscript", "smiley"]);
var MIXED_POOL = Object.keys(LABELS).filter((style) => !MIXED_EXCLUDED.has(style));
function applyStyle(text, key) {
  if (key === "bold_italic") {
    let out = "";
    for (const char of text) {
      const code = char.charCodeAt(0);
      if (code >= 128) {
        out += char;
        continue;
      }
      out += math(char, 119912, 119938, 120782);
    }
    return out;
  }
  return transform(text, key);
}
var page = xg.ui.settingsPage({
  title: t("title"),
  items: () => [
    xg.ui.select({
      id: "default-style",
      text: t("defaultStyle"),
      items: Object.keys(LABELS).map((key) => ({ text: LABELS[key] })),
      selected: Math.max(0, Object.keys(LABELS).indexOf(loadJson(SET_DEFAULT, DEFAULT_STYLE))),
      onChange: (index) => {
        const keys = Object.keys(LABELS);
        saveJson(SET_DEFAULT, keys[index] ?? DEFAULT_STYLE);
      }
    }),
    xg.ui.separator(t("defaultStyleSub")),
    xg.ui.separator(t("usage"))
  ]
});
xg.registerSettings(page);
var COMMAND = /^\.st(?:yle)?(?:\s+(.*))?$/;
xg.interceptSendMessage({ text: COMMAND }, async ({ message }) => {
  const match = COMMAND.exec(message.text.text);
  if (match === null) return "send";
  const rest = (match[1] ?? "").trim();
  const keys = Object.keys(LABELS);
  if (rest === "") {
    const index = await xg.ui.chooser({
      title: t("pick"),
      items: keys.map((key2) => ({ text: LABELS[key2] }))
    });
    if (index === null) return "send";
    const key = keys[index] ?? DEFAULT_STYLE;
    saveJson(SET_DEFAULT, key);
    void xg.ui.bulletin({ text: t("saved").replace("{s}", LABELS[key]), icon: xg.icons.animation("success") }).catch(() => {
    });
    return "send";
  }
  let style = loadJson(SET_DEFAULT, DEFAULT_STYLE);
  let text = rest;
  const space = rest.search(/\s/);
  if (space > 0) {
    const word = rest.slice(0, space);
    const body = rest.slice(space + 1).trim();
    const named = keys.find((key) => key === word || LABELS[key] === word);
    if (named !== void 0 && body !== "") {
      style = named;
      text = body;
    }
  }
  if (text === "") {
    void xg.ui.bulletin({ text: t("empty"), icon: xg.icons.animation("error") }).catch(() => {
    });
    return "send";
  }
  message.text = applyStyle(text, style);
  return "send";
});
console.log("text-styler ready");
