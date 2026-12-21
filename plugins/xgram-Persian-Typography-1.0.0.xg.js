// ==XgPlugin==
// @name         Persian Typography
// @id           xgram.persian-typography
// @author       Xgram
// @version      1.0.0
// @description  Fixes outgoing Persian text: half-spaces, Arabic to Persian letters, punctuation spacing and optional Persian digits
// @description:fa متن فارسی خروجی را اصلاح می‌کند: نیم‌فاصله، حروف عربی به فارسی، فاصله علائم نگارشی و ارقام فارسی اختیاری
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

// src/persian-typography/index.ts
var STRINGS = {
  settingsTitle: { en: "Persian Typography", fa: "فارسی‌ساز متن" },
  general: { en: "Rules", fa: "قواعد" },
  master: { en: "Fix outgoing Persian text", fa: "اصلاح متن فارسی خروجی" },
  masterInfo: {
    en: "Runs when you send a message containing Persian letters. Commands like /start stay untouched.",
    fa: "زمانی که پیامی حاوی حروف فارسی بفرستید اجرا می‌شود. دستورهایی مثل /start دست‌نخورده می‌مانند."
  },
  arabicChars: { en: "Arabic letters to Persian", fa: "تبدیل حروف عربی به فارسی" },
  arabicCharsInfo: {
    en: "ي to ی and ك to ک so searches and tags match.",
    fa: "تبدیل «ي» به «ی» و «ك» به «ک» تا جست‌وجو و تگ‌ها درست کار کنند."
  },
  halfSpace: { en: "Half-space (ZWNJ)", fa: "نیم‌فاصله" },
  halfSpaceInfo: {
    en: "میروم becomes می‌روم, کتاب ها becomes کتاب‌ها.",
    fa: "میروم به «می‌روم» و کتاب ها به «کتاب‌ها» تبدیل می‌شود."
  },
  gluedVerbs: { en: "Glued verbs", fa: "افعال چسبیده" },
  gluedVerbsInfo: {
    en: "A curated list of common verb forms written without their half-space, like میروم to می‌روم.",
    fa: "فهرست پرکاربرد افعالی که بدون نیم‌فاصله تایپ می‌شوند، مثل میروم به «می‌روم»."
  },
  punctuation: { en: "Space before punctuation", fa: "فاصله پیش از علائم نگارشی" },
  punctuationInfo: {
    en: "Removes a stray space before ، ؛ ؟ ! .",
    fa: "فاصله اضافه پیش از «، ؛ ؟ ! .» را حذف می‌کند."
  },
  persianDigits: { en: "Latin digits to Persian", fa: "تبدیل ارقام لاتین به فارسی" },
  persianDigitsInfo: {
    en: "123 becomes ۱۲۳. Links and phone numbers are left alone.",
    fa: "۱۲۳ به‌جای 123 نوشته می‌شود. لینک‌ها و شماره تلفن‌ها دست‌نخورده می‌مانند."
  },
  testTitle: { en: "Preview", fa: "پیش‌نمایش" },
  testPrompt: { en: "Text to preview", fa: "متن برای پیش‌نمایش" },
  testBefore: { en: "Before", fa: "قبل" },
  testAfter: { en: "After", fa: "بعد" }
};
var t = makeT(STRINGS);
var SET_ENABLED = "enabled";
var SET_ARABIC = "arabicChars";
var SET_HALFSAPCE = "halfSpace";
var SET_GLUED = "gluedVerbs";
var SET_PUNCT = "punctuation";
var SET_DIGITS = "persianDigits";
function isOn(key, fallback) {
  const raw = localStorage.getItem(key);
  if (raw === null) return fallback;
  return raw === "1";
}
var ZWNJ = "‌";
var ARABIC_TO_PERSIAN = {
  "ي": "ی",
  "ك": "ک"
};
var DIGIT_MAP = ["۰", "۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹"];
var SUFFIXES = ["ها", "های", "هایی", "تر", "ترین"];
var PREFIXES = ["نمی", "می"];
var VERB_BODIES = [
  // رفتن
  "روم",
  "روی",
  "رویم",
  "روید",
  "روند",
  "ره",
  "رن",
  "ریم",
  "رید",
  "رفتم",
  "رفتی",
  "رفت",
  "رفتیم",
  "رفتید",
  "رفتن",
  // شدن
  "شوم",
  "شود",
  "شم",
  "شی",
  "شه",
  "شیم",
  "شید",
  "شن",
  "شوند",
  "شدم",
  "شدی",
  "شد",
  "شدیم",
  "شدن",
  // کردن
  "کنم",
  "کنی",
  "کنه",
  "کنیم",
  "کنید",
  "کنن",
  "کنند",
  "کردم",
  "کردی",
  "کرد",
  "کردیم",
  "کردن",
  // دادن
  "دم",
  "دی",
  "ده",
  "دن",
  "دهم",
  "دهی",
  "دهد",
  "دهیم",
  "دهید",
  "دهند",
  "دادم",
  "دادی",
  "داد",
  "دادیم",
  "دادن",
  // دیدن
  "بینم",
  "بینی",
  "بینه",
  "بینیم",
  "بینید",
  "بینن",
  "بینند",
  "دیدم",
  "دیدی",
  "دید",
  "دیدیم",
  "دیدن",
  // گفتن
  "گم",
  "گی",
  "گه",
  "گن",
  "گفتم",
  "گفتی",
  "گفت",
  "گفتیم",
  "گفتن",
  "گویم",
  "گویی",
  "گوید",
  "گوییم",
  "گویند",
  // دانستن / دونستن
  "دونم",
  "دونی",
  "دونه",
  "دونن",
  "دونستم",
  "دونست",
  "دانم",
  "دانی",
  "داند",
  // خواستن
  "خوام",
  "خوای",
  "خواد",
  "خوایم",
  "خواید",
  "خوان",
  "خواهم",
  "خواهی",
  "خواهد",
  "خواهیم",
  "خواهند",
  // خواندن
  "خونم",
  "خونی",
  "خونه",
  "خونن",
  "خوانم",
  "خوانی",
  "خواند",
  // نوشتن
  "نویسم",
  "نویسی",
  "نویسه",
  "نویسن",
  "نوشتم",
  "نوشت",
  // شنیدن
  "شنوم",
  "شنوی",
  "شنوه",
  "شنون",
  "شنیدم",
  "شنید",
  // توانستن
  "تونم",
  "تونی",
  "تونه",
  "تونن",
  "تونستم",
  "تونست",
  "توانم",
  "توانی",
  "تواند",
  "توانیم",
  "توانند",
  // گرفتن
  "گیرم",
  "گیری",
  "گیره",
  "گیرن",
  "گیرد",
  "گرفتم",
  "گرفت",
  // زدن
  "زنم",
  "زنی",
  "زنه",
  "زنن",
  "زدم",
  "زدی",
  "زد",
  // فهمیدن
  "فهمیدم",
  "فهمیدی",
  "فهمید",
  // گذاشتن
  "ذارم",
  "ذاری",
  "ذاره",
  "ذارن",
  "گذارم",
  "گذاری",
  "گذارد",
  // ساختن
  "سازم",
  "سازی",
  "سازه",
  "سازن"
];
function buildGluedVerbs() {
  const map = {};
  for (const body of VERB_BODIES) {
    map[`می${body}`] = `می${ZWNJ}${body}`;
    map[`نمی${body}`] = `نمی${ZWNJ}${body}`;
  }
  for (const form of ["میام", "میای", "میاد", "میاین", "نمیام", "نمیای", "نمیاد"]) {
    map[form] = `${form.slice(0, form.startsWith("نمی") ? 3 : 2)}${ZWNJ}${form.slice(form.startsWith("نمی") ? 3 : 2)}`;
  }
  return map;
}
var GLUED_VERBS = buildGluedVerbs();
function charEdits(text, map) {
  const edits = [];
  for (let i = 0; i < text.length; i++) {
    const replacement = map[text[i]];
    if (replacement !== void 0) edits.push({ start: i, end: i + 1, replacement });
  }
  return edits;
}
function isPersianLetter(ch) {
  return ch !== void 0 && ch >= "ء" && ch <= "ۿ";
}
function halfSpaceEdits(text) {
  const edits = [];
  for (const prefix of PREFIXES) {
    let searchFrom = 0;
    for (; ; ) {
      const at = text.indexOf(prefix, searchFrom);
      if (at < 0) break;
      searchFrom = at + prefix.length;
      const before = at === 0 ? " " : text[at - 1];
      if (before !== " " && before !== "\n") continue;
      if (text[at + prefix.length] !== " ") continue;
      if (!isPersianLetter(text[at + prefix.length + 1])) continue;
      edits.push({ start: at + prefix.length, end: at + prefix.length + 1, replacement: ZWNJ });
    }
  }
  for (const suffix of SUFFIXES) {
    let searchFrom = 0;
    for (; ; ) {
      const at = text.indexOf(suffix, searchFrom);
      if (at < 0) break;
      searchFrom = at + suffix.length;
      if (at < 2) continue;
      if (text[at - 1] !== " ") continue;
      if (!isPersianLetter(text[at - 2])) continue;
      const after = text[at + suffix.length];
      const afterOk = after === void 0 || ' \n،؛.؟!()"»«'.includes(after);
      if (!afterOk) continue;
      edits.push({ start: at - 1, end: at, replacement: ZWNJ });
    }
  }
  return edits;
}
function gluedVerbsEdits(text) {
  const edits = [];
  for (const [glued, fixed] of Object.entries(GLUED_VERBS)) {
    let searchFrom = 0;
    for (; ; ) {
      const at = text.indexOf(glued, searchFrom);
      if (at < 0) break;
      searchFrom = at + glued.length;
      const beforeOk = at === 0 || !isPersianLetter(text[at - 1]);
      const afterAt = at + glued.length;
      const afterOk = afterAt >= text.length || !isPersianLetter(text[afterAt]);
      if (beforeOk && afterOk) {
        edits.push({ start: at, end: afterAt, replacement: fixed });
      }
    }
  }
  return edits;
}
function punctuationEdits(text) {
  const edits = [];
  const marks = ["،", "؛", "؟", "!", ".", ","];
  for (let i = 0; i < text.length; i++) {
    if (!marks.includes(text[i])) continue;
    let start = i;
    while (start > 0 && text[start - 1] === " ") start--;
    if (start === i || start === 0) continue;
    edits.push({ start, end: i, replacement: "" });
  }
  return edits;
}
function digitEdits(text) {
  const edits = [];
  const run = /[0-9]+/g;
  let m;
  while ((m = run.exec(text)) !== null) {
    const start = m.index;
    const end = start + m[0].length;
    const before = start > 0 ? text[start - 1] : " ";
    const after = end < text.length ? text[end] : " ";
    if (/[A-Za-z@._\-/:+]/.test(`${before}${after}`)) continue;
    let back = start - 1;
    while (back >= 0 && text[back] === " ") back--;
    let fwd = end;
    while (fwd < text.length && text[fwd] === " ") fwd++;
    const gapBefore = back >= 0 && back !== start - 1;
    const gapAfter = fwd < text.length && fwd !== end;
    const acrossBack = back >= 0 ? text[back] : " ";
    const acrossFwd = fwd < text.length ? text[fwd] : " ";
    if (gapBefore && /[0-9]/.test(acrossBack) || gapAfter && /[0-9]/.test(acrossFwd)) continue;
    for (let j = start; j < end; j++) {
      edits.push({ start: j, end: j + 1, replacement: DIGIT_MAP[Number(text[j])] });
    }
  }
  return edits;
}
function mergeEdits(groups) {
  const accepted = [];
  for (const edit of groups.flat().sort((a, b) => a.start - b.start || a.end - b.end)) {
    const overlaps = accepted.some((kept) => edit.start < kept.end && kept.start < edit.end);
    if (!overlaps) accepted.push(edit);
  }
  return accepted.sort((a, b) => a.start - b.start);
}
function transform(input, entities, opts) {
  const groups = [];
  if (opts.arabic) groups.push(charEdits(input, ARABIC_TO_PERSIAN));
  if (opts.halfSpace) groups.push(halfSpaceEdits(input));
  if (opts.gluedVerbs) groups.push(gluedVerbsEdits(input));
  if (opts.punctuation) groups.push(punctuationEdits(input));
  if (opts.digits) groups.push(digitEdits(input));
  const edits = mergeEdits(groups);
  if (edits.length === 0) return { text: input, entities };
  let text = input;
  for (const edit of [...edits].sort((a, b) => b.start - a.start)) {
    text = text.slice(0, edit.start) + edit.replacement + text.slice(edit.end);
  }
  const mapIndex = (index) => {
    let mapped = index;
    for (const edit of edits) {
      if (index > edit.start && index < edit.end) {
        return mapped + (edit.start + edit.replacement.length - index);
      }
      if (index >= edit.end) {
        mapped += edit.replacement.length - (edit.end - edit.start);
      } else {
        break;
      }
    }
    return mapped;
  };
  const remapped = [];
  for (const entity of entities) {
    const offset = Number(entity.offset ?? 0);
    const length = Number(entity.length ?? 0);
    const newOffset = mapIndex(offset);
    const newEnd = mapIndex(offset + length);
    if (newEnd <= newOffset) continue;
    remapped.push({ ...entity, offset: newOffset, length: newEnd - newOffset });
  }
  return { text, entities: remapped };
}
function options() {
  return {
    arabic: isOn(SET_ARABIC, true),
    halfSpace: isOn(SET_HALFSAPCE, true),
    gluedVerbs: isOn(SET_GLUED, true),
    punctuation: isOn(SET_PUNCT, true),
    digits: isOn(SET_DIGITS, false)
  };
}
function transformText(input) {
  return transform(input, [], options()).text;
}
var PERSIAN_CHAR = /[\u0600-\u06FF]/;
xg.interceptSendMessage({ text: PERSIAN_CHAR }, ({ message }) => {
  if (!isOn(SET_ENABLED, true)) return "send";
  const text = message.text?.text ?? "";
  if (text.startsWith("/")) return "send";
  const entities = Array.isArray(message.text?.entities) ? message.text.entities : [];
  const result = transform(text, entities, options());
  if (result.text === text) return "send";
  message.text = { text: result.text, entities: result.entities };
  return "send";
});
var page = xg.ui.settingsPage({
  title: t("settingsTitle"),
  items: () => [
    xg.ui.header(t("general")),
    xg.ui.check({
      id: "master",
      text: t("master"),
      icon: xg.icons.common("edit"),
      checked: isOn(SET_ENABLED, true),
      onChange: (checked) => {
        localStorage.setItem(SET_ENABLED, checked ? "1" : "0");
      }
    }),
    xg.ui.separator(t("masterInfo")),
    xg.ui.check({
      id: "arabic",
      text: t("arabicChars"),
      checked: options().arabic,
      onChange: (checked) => {
        localStorage.setItem(SET_ARABIC, checked ? "1" : "0");
      }
    }),
    xg.ui.separator(t("arabicCharsInfo")),
    xg.ui.check({
      id: "halfSpace",
      text: t("halfSpace"),
      checked: options().halfSpace,
      onChange: (checked) => {
        localStorage.setItem(SET_HALFSAPCE, checked ? "1" : "0");
      }
    }),
    xg.ui.separator(t("halfSpaceInfo")),
    xg.ui.check({
      id: "glued",
      text: t("gluedVerbs"),
      checked: options().gluedVerbs,
      onChange: (checked) => {
        localStorage.setItem(SET_GLUED, checked ? "1" : "0");
      }
    }),
    xg.ui.separator(t("gluedVerbsInfo")),
    xg.ui.check({
      id: "punct",
      text: t("punctuation"),
      checked: options().punctuation,
      onChange: (checked) => {
        localStorage.setItem(SET_PUNCT, checked ? "1" : "0");
      }
    }),
    xg.ui.separator(t("punctuationInfo")),
    xg.ui.check({
      id: "digits",
      text: t("persianDigits"),
      checked: options().digits,
      onChange: (checked) => {
        localStorage.setItem(SET_DIGITS, checked ? "1" : "0");
      }
    }),
    xg.ui.separator(t("persianDigitsInfo")),
    xg.ui.header(t("testTitle")),
    xg.ui.button({
      id: "test",
      text: t("testTitle"),
      icon: xg.icons.common("search"),
      onClick: async () => {
        const raw = await xg.ui.prompt({ title: t("testPrompt"), value: "میروم 123 کتاب ها." });
        if (raw === null || raw === "") return;
        await xg.ui.dialog({
          title: t("testTitle"),
          message: `${t("testBefore")}:
${raw}

${t("testAfter")}:
${transformText(raw)}`,
          positive: "OK"
        });
      }
    }),
    xg.ui.separator()
  ]
});
xg.registerSettings(page);
console.log("persian-typography ready");
